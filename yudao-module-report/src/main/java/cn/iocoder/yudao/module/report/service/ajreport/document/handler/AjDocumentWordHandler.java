package cn.iocoder.yudao.module.report.service.ajreport.document.handler;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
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
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocxImporter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocxWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordPdfWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordSnapshotFiller;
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
 * AJ Word 报表的处理类：只做 Word 格式自己的内容校验、取数展开、导入导出。
 * 报表的加载、类型与访问权限校验、保存时的编号与版本号核对在 AjDocumentService，对外的入口也只有它
 *
 * 芋道新增（AJ-Report 没有 Word 报表），保存同 {@link AjDocumentExcelHandler}（内容与报表在同一行，删除、复制由 AjReportService 一行完成），差异：
 * 1. 保存另校验报表编号（Excel 现已同样校验）：报表删除后同编码重建时，拒绝旧设计器的保存（新内容的版本号也从 0 开始，只靠版本号区分不了）
 * 2. 保存按报表编号和版本号条件更新：报表被删除后，晚到的保存更新不到任何行，按报表不存在处理
 * 3. content 是 Univer 文档快照（IDocumentData），只按严格 JSON（浏览器 JSON.parse 能解析）校验是一个对象，不解读内部结构，原样存取；
 *    setParam 同 Excel 宽松解析
 * 4. 预览、导出（含匿名分享）用同一份填好数据的快照：预览返回它，导出把它写成 docx，见 {@link AjWordSnapshotFiller}、{@link AjWordDocxWriter}。
 *    数据集只取文档引用、且 set_codes 登记过的（Excel 只在匿名分享时限定）；查询参数为库里保存的，请求带了的按数据集、参数覆盖，
 *    预览、导出相同（Excel 导出不用库里保存的）
 *    为什么不对齐？Word 的导出要与预览一致；后台与匿名分享按同一范围取数
 * 5. 导入 docx 用 POI 转成快照，另返回不保留、降级的元素清单，见 {@link AjWordDocxImporter}；只做转换，不保存
 * 6. 打印（含匿名分享）用同一份填好数据的快照排版成 PDF，见 {@link AjWordPdfWriter}；取数同导出。
 *    中文字体同 Excel 导出 PDF（yudao.report.ajreport.excel.pdf-font-path，没有时探测系统字体）
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjDocumentWordHandler implements AjDocumentHandler {

    /**
     * 文档内容的上限：16777215 字节；这是本类报表自己的上限，与 content 列的容量无关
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
    @Setter
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    @Override
    public String getType() {
        return AjReportTypeEnum.WORD.getType();
    }

    @Override
    public void validateDesign(AjDocumentDesignReqVO reqVO) {
        // 1. 校验保存的内容非空，且 UTF-8 字节数不超过上限
        validateSaveLength(reqVO);

        // 2. 校验内容是合法的 Univer 文档快照
        validateContent(reqVO.getContent());

        // 3. 校验非空的查询参数是 JSON 对象
        parseSetParam(reqVO.getSetParam());
    }

    @Override
    public AjDocumentDesignRespVO preview(AjReportDO report, String setParam, boolean restricted, boolean share) {
        Expanded expanded = expand(report, setParam, restricted, share);
        if (share) {
            return new AjDocumentDesignRespVO().setReportName(report.getName()).setReportType(report.getType())
                    .setContent(expanded.getSnapshot().toJSONString());
        }
        return buildPreviewRespVO(expanded);
    }

    @Override
    public AjDocumentExportBO export(AjReportDO report, String setParam, String exportType, boolean restricted, boolean share) {
        // 导出 docx：内容同预览；Word 报表只导出 docx，导出类型不传或传 word
        if (exportType != null && ObjUtil.notEqual(exportType, AjExcelExportTypeEnum.WORD.getType())) {
            throw exception(AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
        return export(expand(report, setParam, restricted, share));
    }

    @Override
    public AjDocumentExportBO print(AjReportDO report, String setParam, boolean restricted, boolean share) {
        return print(expand(report, setParam, restricted, share));
    }

    @Override
    public AjDocumentImportRespVO importFile(byte[] content, String fileName) {
        // 导入 docx：转成文档快照返回；只做转换，不写库
        // 1. 校验文件非空；文件大小由宿主的上传配置限制，docx 里可能有不导入的部件，不按快照容量拦文件本身
        if (content == null || content.length == 0) {
            throw exception(AJ_PARAM_REQUIRED, "Word 文件");
        }
        // 2. 用 POI 把 docx 转成 Univer 文档快照；格式不对时提示原因，结构损坏时统一提示，原因只记日志
        AjWordDocxImporter.Result result;
        try {
            result = AjWordDocxImporter.read(content, StrUtil.isBlank(fileName) ? null : FileNameUtil.mainName(fileName));
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[importFile][docx 解析失败]", ex);
            throw exception(AJ_WORD_IMPORT_FAILED, "不是有效的 docx 文件，或内容无法解析");
        }
        // 3. 转出的快照超过内容列的容量时保存不了（图片转成文本后会比文件大）：导入时就提示，不等到编辑完保存才报
        String snapshot = result.getSnapshot().toJSONString();
        int bytes = snapshot.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_WORD_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
        return new AjDocumentImportRespVO().setContent(snapshot)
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
         * 填好数据的文档快照
         */
        private final JSONObject snapshot;
        /**
         * 本次实际使用的查询参数 JSON
         */
        private final String setParam;

    }

    /**
     * 读取库里保存的文档，把数据集数据填进去，见类注释的差异 4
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
            throw exception(AJ_WORD_CONTENT_NOT_EXISTS);
        }
        // 2. 查询参数：库里保存的，请求带了的按数据集、参数覆盖
        JSONObject setParam = mergeSetParam(parseSetParam(report.getSetParam()), parseSetParam(requestSetParam));
        JSONObject snapshot = parseSnapshot(report.getContent());
        // 3. 取数：文档引用、且 set_codes 登记过的数据集，每个只取一次；没登记的占位符保持原样
        Set<String> allowSetCodes = new HashSet<>(CollUtil.emptyIfNull(report.getSetCodes()));
        Map<String, List<JSONObject>> data = new HashMap<>();
        for (String setCode : AjWordSnapshotFiller.collectSetCodes(snapshot)) {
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
        // 4. 填数：明细行循环、内容控件、文字占位符、页眉页脚
        try {
            AjWordSnapshotFiller.fill(snapshot, data);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("[expand][报表({}) 填数失败]", report.getCode(), ex);
            throw exception(AJ_WORD_TEMPLATE_UNSUPPORTED, "文档结构无法识别");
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
     * 把填好数据的快照写成 docx，文件名为报表编码；插入的图片除嵌入的外，只读宿主文件服务登记过的文件（同 Excel 导出）
     */
    private static AjDocumentExportBO export(Expanded expanded) {
        try {
            byte[] docx = AjWordDocxWriter.write(expanded.getSnapshot(), url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES));
            return new AjDocumentExportBO(expanded.getReport().getCode() + ".docx", docx, ContentTypeEnum.DOCX.getType());
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw exception(AJ_WORD_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 把填好数据的快照排版成 PDF，文件名为报表编码；图片读取同 docx 导出；找不到中文字体时报错（同 Excel 导出 PDF）
     */
    private AjDocumentExportBO print(Expanded expanded) {
        try {
            String fontPath = properties.getExcel() != null ? properties.getExcel().getPdfFontPath() : null;
            byte[] pdf = AjWordPdfWriter.write(expanded.getSnapshot(), url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES),
                    fontPath, fontFinder);
            return new AjDocumentExportBO(expanded.getReport().getCode() + ".pdf", pdf, ContentTypeEnum.PDF.getType());
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[print][报表({}) 排版 PDF 失败]", expanded.getReport().getCode(), ex);
            throw exception(AJ_WORD_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 库里保存的文档快照
     */
    private static JSONObject parseSnapshot(String content) {
        try {
            JSONObject snapshot = JSON.parseObject(content);
            if (snapshot == null) {
                throw exception(AJ_WORD_JSON_INVALID);
            }
            return snapshot;
        } catch (JSONException ex) {
            throw exception(AJ_WORD_JSON_INVALID);
        }
    }

    /**
     * 合并查询参数：overrides 里的数据集参数逐个覆盖 base 里的；都为空时返回 null（按没有查询参数取数，同 Excel）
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
            throw exception(AJ_WORD_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
    }

    /**
     * 内容必须是严格 JSON 的一个对象，其后只能有空白，见类注释的差异 3
     */
    private static void validateContent(String content) {
        try (JsonParser parser = STRICT_JSON_FACTORY.createParser(content)) {
            // 1. 顶层必须是对象，逐个读完其中的值（不建对象树）；未闭合时 Jackson 报错
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw exception(AJ_WORD_JSON_INVALID);
            }
            parser.skipChildren();
            // 2. 对象之后不能再有内容
            if (parser.nextToken() != null) {
                throw exception(AJ_WORD_JSON_INVALID);
            }
        } catch (JacksonException ex) {
            throw exception(AJ_WORD_JSON_INVALID);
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
                throw exception(AJ_WORD_SET_PARAM_INVALID, "不是 JSON 对象");
            }
            // 2. 每个数据集的参数也必须是对象
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) parsed).entrySet()) {
                if (entry.getValue() != null && !(entry.getValue() instanceof Map)) {
                    throw exception(AJ_WORD_SET_PARAM_INVALID, "数据集 " + entry.getKey() + " 的参数不是 JSON 对象");
                }
            }
            return parsed instanceof JSONObject ? (JSONObject) parsed : new JSONObject((Map<String, Object>) parsed);
        } catch (JSONException ex) {
            throw exception(AJ_WORD_SET_PARAM_INVALID, "不是合法的 JSON");
        }
    }

}
