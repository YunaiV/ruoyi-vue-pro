package cn.iocoder.yudao.module.report.service.ajreport.document.handler;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.excel.AjExcelExportTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfImporter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfPublicSnapshot;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfSnapshotFiller;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportBO;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.json.JsonFactory;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ PDF 报表（套打）的处理类：只做 PDF 格式自己的内容校验、取数填数、导入导出。
 * 报表的加载、类型与访问权限校验、保存时的编号与版本号核对在 AjDocumentService，对外的入口也只有它
 *
 * 芋道新增（AJ-Report 没有 PDF 报表），保存、预览取数同 {@link AjDocumentWordHandler}，差异：
 * 1. content 是 yudao-univer 的 PDF 快照（IPdfUnitData），保存时只按严格 JSON 校验是一个对象，原样存取；底图（sourceDocumentRef.dataUri）随快照保存
 * 2. 预览、导出（含匿名分享）先只保留实际输出的页面、元素，再取数、填数，见 {@link AjPdfSnapshotFiller}：
 *    预览只返回填好数据的快照，由浏览器生成 PDF；匿名分享返回按渲染白名单组装的公开快照，见 {@link AjPdfPublicSnapshot}；
 *    导出用 PDFBox 在底图上叠加业务元素生成 PDF，见 {@link AjPdfWriter}，没有 Word 的打印接口。不支持的元素、写法导出时报错，不悄悄不画
 * 3. 导入 PDF 用 PDFBox 转成快照，原 PDF 去掉活动内容后作为底图，另返回去掉、改动的内容，见 {@link AjPdfImporter}；只做转换，不保存
 * 4. 中文字体同 Excel、Word 导出 PDF（yudao.report.ajreport.excel.pdf-font-path，没有时探测系统字体）；没有文字时不加载字体
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjDocumentPdfHandler implements AjDocumentHandler {

    /**
     * PDF 快照的上限：16777215 字节；这是本类报表自己的上限，与 content 列的容量无关
     */
    static final int CONTENT_MAX_BYTES = 16_777_215;
    /**
     * 严格 JSON 的解析器工厂：Jackson 默认不接受单引号、不带引号的键、注释、尾逗号、NaN 等非标准写法
     */
    private static final JsonFactory STRICT_JSON_FACTORY = new JsonFactory();

    @Resource
    private AjDataSetService dataSetService;

    @Resource
    private AjReportProperties properties;

    /**
     * 系统中文字体探测，可替换（测试用）
     */
    // TODO DONE @AI：使用 Lombok 生成 setter，供单测替换字体探测
    @Setter
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    @Override
    public String getType() {
        return AjReportTypeEnum.PDF.getType();
    }

    @Override
    public void validateDesign(AjDocumentDesignReqVO reqVO) {
        // 1. 校验保存的内容非空，且 UTF-8 字节数不超过上限
        validateSaveLength(reqVO);

        // 2. 校验内容是合法的 PDF 套打快照
        validateContent(reqVO.getContent());

        // 3. 校验非空的查询参数是 JSON 对象
        parseSetParam(reqVO.getSetParam());
    }

    @Override
    public AjDocumentDesignRespVO preview(AjReportDO report, String setParam, boolean restricted, boolean share) {
        // 预览：取数、填数一次，只返回填好数据的快照，由浏览器生成 PDF（表格超出元素高度时由浏览器分页），服务端不生成 PDF
        // report：报表，含内容；调用方已校验存在、类型、访问权限
        // restricted：取数是否只接受数据集声明的参数：没有设计权限的登录用户为是；匿名分享另按匿名取数，见 expand
        // share：是否匿名分享：是则按匿名取数
        Expanded expanded = expand(report, setParam, restricted, share);
        // 1. 登录预览：填好数据的快照与本次实际使用的查询参数
        if (!share) {
            return buildPreviewRespVO(expanded);
        }
        // 2. 匿名分享：只返回报表名称、类型和按渲染白名单组装的公开快照（底图页为图片），见 AjPdfPublicSnapshot；
        //    快照、查询参数、绑定字段、底图原文件不给匿名访问。公开快照表达不了的写法报错，不改为返回原快照
        JSONObject snapshot = expanded.getSnapshot();
        if (!AjPdfPublicSnapshot.isSupported(snapshot)) {
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "匿名预览不支持水印、书签、起始页码、底图原生文字编辑等写法");
        }
        JSONObject baseOnly = AjPdfPublicSnapshot.baseOnly(snapshot);
        byte[] basePdf = baseOnly != null ? writePdf(report, baseOnly, true) : null;
        return new AjDocumentDesignRespVO().setReportName(report.getName()).setReportType(report.getType())
                .setContent(AjPdfPublicSnapshot.build(snapshot, basePdf).toJSONString());
    }

    @Override
    public AjDocumentExportBO export(AjReportDO report, String setParam, String exportType, boolean restricted, boolean share) {
        // 导出 PDF：在底图上叠加业务元素；匿名分享为公开输出。PDF 报表只导出 PDF，导出类型不传或传 pdf
        if (exportType != null && ObjUtil.notEqual(exportType, AjExcelExportTypeEnum.PDF.getType())) {
            throw exception(AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
        return export(expand(report, setParam, restricted, share), share);
    }

    @Override
    public AjDocumentImportRespVO importFile(byte[] content, String fileName) {
        // 导入 PDF：转成快照返回；只做转换，不写库
        // 1. 校验文件非空；文件大小由宿主的上传配置限制
        if (content == null || content.length == 0) {
            throw exception(AJ_PARAM_REQUIRED, "PDF 文件");
        }
        // 2. 用 PDFBox 把 PDF 转成快照；格式不对时提示原因，结构损坏时统一提示，原因只记日志
        String name = StrUtil.isBlank(fileName) ? null : fileName.trim();
        AjPdfImporter.Result result;
        try {
            result = AjPdfImporter.read(content, name);
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[importFile][PDF 解析失败]", ex);
            throw exception(AJ_PDF_IMPORT_FAILED, "不是有效的 PDF 文件，或内容无法解析");
        }
        // 3. 转出的快照超过内容列的容量时保存不了（底图按 base64 存，比文件大约三分之一）：导入时就提示
        String snapshot = result.getSnapshot().toJSONString();
        int bytes = snapshot.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_PDF_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
        return new AjDocumentImportRespVO().setContent(snapshot)
                .setFileName(StrUtil.blankToDefault(name, "imported.pdf")).setPageCount(result.getPageCount())
                .setWarnings(BeanUtils.toBean(result.getWarnings(), AjDocumentImportRespVO.Warning.class));
    }

    /**
     * 填好数据的报表
     */
    @Getter
    @AllArgsConstructor
    private static final class Expanded {

        /**
         * 报表目录
         */
        private final AjReportDO report;
        /**
         * 填好数据的 PDF 快照
         */
        private final JSONObject snapshot;
        /**
         * 本次实际使用的查询参数 JSON
         */
        private final String setParam;

    }

    /**
     * 读取库里保存的快照，把数据集数据填进去，见类注释的差异 2
     *
     * @param reportCode      报表编码；匿名分享取自分享记录
     * @param requestSetParam 请求的查询参数，可为空
     */
    private Expanded expand(AjReportDO report, String requestSetParam, boolean declaredParamsOnly, boolean share) {
        if (share) { // 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
            return AjShareSecurityUtils.executeAsShare(() -> expand(report, requestSetParam, false, false));
        }
        // 1. 校验内容存在；报表的存在、类型、访问权限已由 AjDocumentService 校验
        if (StrUtil.isBlank(report.getContent())) {
            throw exception(AJ_PDF_CONTENT_NOT_EXISTS);
        }
        // 2. 查询参数：库里保存的，请求带了的按数据集、参数覆盖（同 Word）
        JSONObject setParam = mergeSetParam(parseSetParam(report.getSetParam()), parseSetParam(requestSetParam));
        JSONObject snapshot = parseSnapshot(report.getContent());
        // 3. 取数：只看实际输出的页面、元素（隐藏、不在绘制顺序里的不取数、不返回）；快照引用、且 set_codes 登记过的数据集，
        //   每个只取一次；没登记的占位符保持原样
        try {
            AjPdfSnapshotFiller.project(snapshot);
        } catch (RuntimeException ex) {
            log.warn("[expand][报表({}) 快照结构无法识别]", report.getCode(), ex);
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "快照结构无法识别");
        }
        Set<String> allowSetCodes = new HashSet<>(CollUtil.emptyIfNull(report.getSetCodes()));
        Map<String, List<JSONObject>> data = new HashMap<>();
        for (String setCode : AjPdfSnapshotFiller.collectSetCodes(snapshot)) {
            if (!allowSetCodes.contains(setCode)) {
                continue;
            }
            Map<String, Object> contextData = setParam == null ? null : new HashMap<>();
            if (setParam != null && setParam.get(setCode) instanceof Map) {
                contextData.putAll(setParam.getJSONObject(setCode));
            }
            PageResult<JSONObject> page = declaredParamsOnly
                    ? AjShareSecurityUtils.executeWithDeclaredParams(() -> dataSetService.getDataSetDataPage(setCode, contextData))
                    : dataSetService.getDataSetDataPage(setCode, contextData);
            data.put(setCode, page == null || page.getList() == null ? Collections.emptyList() : page.getList());
        }
        // 4. 填数：文本、列表、表格、图片等元素的绑定与占位符
        try {
            AjPdfSnapshotFiller.fill(snapshot, data);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("[expand][报表({}) 填数失败]", report.getCode(), ex);
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "快照结构无法识别");
        }
        return new Expanded(report, snapshot, setParam == null ? "{}" : setParam.toJSONString());
    }

    /**
     * 组装预览结果：content 为填好数据的快照，setParam 为本次实际使用的查询参数
     */
    private static AjDocumentDesignRespVO buildPreviewRespVO(Expanded expanded) {
        AjReportDO report = expanded.getReport();
        return BeanUtils.toBean(report, AjDocumentDesignRespVO.class, respVO -> respVO
                .setReportCode(report.getCode())
                .setReportId(report.getId()).setReportName(expanded.getReport().getName())
                .setReportType(expanded.getReport().getType()).setSetParam(expanded.getSetParam())
                .setContent(expanded.getSnapshot().toJSONString()));
    }

    /**
     * 把填好数据的快照生成 PDF，文件名为报表编码；图片除内嵌的外，只读宿主文件服务登记过的文件（同 Word、Excel 导出）
     *
     * @param publicOutput 是否公开输出（匿名分享）：底图页渲染成图片，不带底图的原始对象，见 AjPdfWriter
     */
    private AjDocumentExportBO export(Expanded expanded, boolean publicOutput) {
        byte[] pdf = writePdf(expanded.getReport(), expanded.getSnapshot(), publicOutput);
        return new AjDocumentExportBO(expanded.getReport().getCode() + ".pdf", pdf, ContentTypeEnum.PDF.getType());
    }

    /**
     * 把快照生成 PDF，规则见 {@link #export(Expanded, boolean)}
     */
    private byte[] writePdf(AjReportDO report, JSONObject snapshot, boolean publicOutput) {
        try {
            String fontPath = properties.getExcel() != null ? properties.getExcel().getPdfFontPath() : null;
            return AjPdfWriter.write(snapshot, url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES),
                    fontPath, fontFinder, publicOutput);
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[export][报表({}) 生成 PDF 失败]", report.getCode(), ex);
            throw exception(AJ_PDF_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 库里保存的 PDF 快照
     */
    private static JSONObject parseSnapshot(String content) {
        try {
            JSONObject snapshot = JSON.parseObject(content);
            if (snapshot == null) {
                throw exception(AJ_PDF_JSON_INVALID);
            }
            return snapshot;
        } catch (JSONException ex) {
            throw exception(AJ_PDF_JSON_INVALID);
        }
    }

    /**
     * 合并查询参数，同 AjDocumentWordHandler：overrides 里的数据集参数逐个覆盖 base 里的；都为空时返回 null
     */
    private static JSONObject mergeSetParam(JSONObject base, JSONObject overrides) {
        // 1. 只有一方时直接用它
        if (base == null || overrides == null) {
            return base != null ? base : overrides;
        }
        // 2. 按数据集合并：请求里的数据集参数逐个覆盖保存的，没出现的参数沿用保存的
        JSONObject merged = new JSONObject(base);
        for (Map.Entry<String, Object> entry : overrides.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            JSONObject params = new JSONObject();
            if (merged.get(entry.getKey()) instanceof Map) {
                params.putAll(merged.getJSONObject(entry.getKey()));
            }
            params.putAll(overrides.getJSONObject(entry.getKey()));
            merged.put(entry.getKey(), params);
        }
        return merged;
    }

    /**
     * 校验保存的内容非空、不超过内容上限；查询参数的长度由 AjDocumentDesignReqVO 校验
     */
    private static void validateSaveLength(AjDocumentDesignReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getContent())) {
            throw exception(AJ_PARAM_REQUIRED, "报表内容");
        }
        int bytes = reqVO.getContent().getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_PDF_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
    }

    /**
     * 内容必须是严格 JSON 的一个对象，其后只能有空白，同 AjDocumentWordHandler
     */
    private static void validateContent(String content) {
        try (JsonParser parser = STRICT_JSON_FACTORY.createParser(content)) {
            // 1. 顶层必须是对象，逐个读完其中的值（不建对象树）；未闭合时 Jackson 报错
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw exception(AJ_PDF_JSON_INVALID);
            }
            parser.skipChildren();
            // 2. 对象之后不能再有内容
            if (parser.nextToken() != null) {
                throw exception(AJ_PDF_JSON_INVALID);
            }
        } catch (JacksonException ex) {
            throw exception(AJ_PDF_JSON_INVALID);
        }
    }

    /**
     * 解析查询参数：形如 {数据集编码: {参数名: 值}} 的 JSON 对象
     *
     * @return 为空、JSON 的 null 时返回 null
     */
    @SuppressWarnings("unchecked")
    private static JSONObject parseSetParam(String setParam) {
        if (StrUtil.isBlank(setParam)) {
            return null;
        }
        try {
            // 1. 顶层必须是对象，JSON 的 null 按没有参数处理。查询参数允许无引号的键和单引号
            Object parsed = JSON.parse(setParam, JSONReader.Feature.AllowUnQuotedFieldNames);
            if (parsed == null) {
                return null;
            }
            if (!(parsed instanceof Map)) {
                throw exception(AJ_PDF_SET_PARAM_INVALID, "不是 JSON 对象");
            }
            // 2. 每个数据集的参数也必须是对象
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) parsed).entrySet()) {
                if (entry.getValue() != null && !(entry.getValue() instanceof Map)) {
                    throw exception(AJ_PDF_SET_PARAM_INVALID, "数据集 " + entry.getKey() + " 的参数不是 JSON 对象");
                }
            }
            return parsed instanceof JSONObject ? (JSONObject) parsed : new JSONObject((Map<String, Object>) parsed);
        } catch (JSONException ex) {
            throw exception(AJ_PDF_SET_PARAM_INVALID, "不是合法的 JSON");
        }
    }

}
