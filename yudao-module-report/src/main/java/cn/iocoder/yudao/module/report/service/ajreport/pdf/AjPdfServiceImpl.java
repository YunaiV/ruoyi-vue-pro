package cn.iocoder.yudao.module.report.service.ajreport.pdf;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.pdf.AjPdfDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.pdf.AjPdfMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfImporter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfSnapshotFiller;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.bo.AjPdfExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ PDF 报表（套打）Service 实现类
 *
 * 芋道新增（AJ-Report 没有 PDF 报表），保存、删除、复制、预览取数同 {@link cn.iocoder.yudao.module.report.service.ajreport.word.AjWordServiceImpl}，差异：
 * 1. content 是 yudao-univer 的 PDF 快照（IPdfUnitData），保存时只按严格 JSON 校验是一个对象，原样存取；底图（sourceDocumentRef.dataUri）随快照保存
 * 2. 预览、导出（含匿名分享）先只保留实际输出的页面、元素，再取数、填数，用 PDFBox 在底图上叠加业务元素生成 PDF，见 {@link AjPdfSnapshotFiller}、
 *    {@link AjPdfWriter}：预览同次返回生成的 PDF（pdfData），后台另返回填好数据的快照（浏览器处理导出用），匿名只返回 PDF；
 *    导出本身就是 PDF，没有 Word 的打印接口。不支持的元素、写法预览、导出时报错，不悄悄不画
 * 3. 导入 PDF 用 PDFBox 转成快照，原 PDF 去掉活动内容后作为底图，另返回去掉、改动的内容，见 {@link AjPdfImporter}；只做转换，不保存
 * 4. 中文字体同 Excel、Word 导出 PDF（yudao.report.ajreport.excel.pdf-font-path，没有时探测系统字体）；没有文字时不加载字体
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjPdfServiceImpl implements AjPdfService {

    /**
     * 保存时查询参数的长度上限：set_param 列长度
     */
    static final int SET_PARAM_MAX_LENGTH = 1024;
    /**
     * PDF 快照的上限：content 列的容量，MySQL mediumtext 16777215 字节
     */
    static final int CONTENT_MAX_BYTES = 16_777_215;
    /**
     * PDF 的文件类型
     */
    static final String PDF_CONTENT_TYPE = "application/pdf";

    /**
     * 严格 JSON 的解析器工厂：Jackson 默认不接受单引号、不带引号的键、注释、尾逗号、NaN 等非标准写法
     */
    private static final JsonFactory STRICT_JSON_FACTORY = new JsonFactory();

    @Resource
    private AjPdfMapper pdfMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private AjReportProperties properties;

    /**
     * 系统中文字体探测，可替换（测试用），同 AjWordServiceImpl
     */
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    public void setFontFinder(AjPdfSystemFontFinder fontFinder) {
        this.fontFinder = fontFinder;
    }

    @Override
    public AjPdfDO getPdf(String reportCode) {
        return StrUtil.isBlank(reportCode) ? null : pdfMapper.selectByReportCode(reportCode);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_PDF_TYPE, subType = AJ_PDF_SAVE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_PDF_SAVE_SUCCESS)
    public Integer savePdf(AjPdfSaveReqVO reqVO) {
        // 1.1 校验长度：报表编码、数据集编码由 VO 校验
        validateSaveLength(reqVO);
        // 1.2 校验报表存在、是 PDF、编号一致：锁定报表行，同一报表的保存串行执行
        String reportCode = reqVO.getReportCode();
        AjReportDO report = validatePdfReport(reportCode, reqVO.getReportId(), reportService.getReportByCodeForUpdate(reportCode));
        // 1.3 校验内容、查询参数
        validateContent(reqVO.getContent());
        if (StrUtil.isNotBlank(reqVO.getSetParam())) {
            parseSetParam(reqVO.getSetParam());
        }

        // 2. 新增或更新 PDF 内容
        AjPdfDO exists = pdfMapper.selectByReportCode(reportCode);
        Long id = exists == null ? createPdf(reportCode, reqVO) : updatePdf(exists, reqVO);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return pdfMapper.selectById(id).getVersion();
    }

    /**
     * 首次保存：插入 PDF 内容
     *
     * @return 编号
     */
    private Long createPdf(String reportCode, AjPdfSaveReqVO reqVO) {
        if (reqVO.getVersion() != null) { // 打开设计器后，原内容被删除（如报表删除后同编码重建）
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        AjPdfDO pdf = BeanUtils.toBean(reqVO, AjPdfDO.class, o -> o.setReportCode(reportCode).setVersion(null));
        pdfMapper.insert(pdf);
        return pdf.getId();
    }

    /**
     * 再次保存：更新 PDF 内容，带乐观锁，版本号不一致时不更新；null 的字段不更新
     *
     * @return 编号
     */
    private Long updatePdf(AjPdfDO exists, AjPdfSaveReqVO reqVO) {
        if (reqVO.getVersion() == null) { // 打开设计器时还没有内容，期间已被别人首次保存
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        AjPdfDO updateObj = BeanUtils.toBean(reqVO, AjPdfDO.class, o -> o.setId(exists.getId()).setReportCode(null));
        if (pdfMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return exists.getId();
    }

    @Override
    public void deletePdfByReportCode(String reportCode) {
        pdfMapper.deleteByReportCode(reportCode);
    }

    @Override
    public void copyPdf(String sourceReportCode, String targetReportCode) {
        AjPdfDO pdf = pdfMapper.selectByReportCode(sourceReportCode);
        if (pdf == null) {
            return;
        }
        AjPdfDO copy = BeanUtils.toBean(pdf, AjPdfDO.class, o -> o.setId(null).setVersion(null)
                .setReportCode(targetReportCode));
        copy.clean();
        pdfMapper.insert(copy);
    }

    @Override
    public AjPdfRespVO previewPdf(AjPdfPreviewReqVO reqVO) {
        // 取数、填数一次，用同一份快照生成 PDF：查看器显示的就是导出的结果，不再另调导出、不重复取数；
        // pdfData 只随本次预览响应返回，不入库（AjPdfDO 没有该字段）
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam());
        byte[] pdf = export(expanded, false).getContent();
        return buildPreviewRespVO(expanded).setPdfData(Base64.getEncoder().encodeToString(pdf));
    }

    @Override
    @LogRecord(type = AJ_PDF_TYPE, subType = AJ_PDF_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_PDF_EXPORT_SUCCESS)
    public AjPdfExportBO exportPdf(AjPdfPreviewReqVO reqVO) {
        // 1. 按库里保存的快照重新取数、填数，同预览
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam());
        // 2. 在底图上叠加业务元素，生成 PDF
        AjPdfExportBO file = export(expanded, false);
        // 3. 记录操作日志：业务编号为报表编号
        LogRecordContext.putVariable("report", expanded.getReport());
        return file;
    }

    @Override
    public AjPdfImportRespVO importPdf(byte[] content, String fileName) {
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
            log.warn("[importPdf][PDF 解析失败]", ex);
            throw exception(AJ_PDF_IMPORT_FAILED, "不是有效的 PDF 文件，或内容无法解析");
        }
        // 3. 转出的快照超过内容列的容量时保存不了（底图按 base64 存，比文件大约三分之一）：导入时就提示
        String snapshot = result.getSnapshot().toJSONString();
        int bytes = snapshot.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_PDF_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
        AjPdfImportRespVO respVO = new AjPdfImportRespVO();
        respVO.setContent(snapshot);
        respVO.setFileName(StrUtil.blankToDefault(name, "imported.pdf"));
        respVO.setPageCount(result.getPageCount());
        respVO.setWarnings(BeanUtils.toBean(result.getWarnings(), AjPdfImportRespVO.Warning.class));
        return respVO;
    }

    @Override
    public AjPdfRespVO previewPdfForShare(String reportCode, String setParam) {
        // 1. 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        Expanded expanded = AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam));
        // 2. 只返回生成的 PDF（公开输出，底图页为图片）：快照（含底图原文件、设计数据）、查询参数不给匿名访问
        byte[] pdf = export(expanded, true).getContent();
        return new AjPdfRespVO().setReportName(expanded.getReport().getName()).setReportType(expanded.getReport().getType())
                .setPdfData(Base64.getEncoder().encodeToString(pdf));
    }

    @Override
    public AjPdfExportBO exportPdfForShare(String reportCode, String setParam) {
        // 取数按匿名分享；生成 PDF 不取数，在匿名分享取数之外执行；公开输出，同匿名预览
        return export(AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam)), true);
    }

    /**
     * 填好数据的报表
     */
    @Getter
    @AllArgsConstructor
    private static final class Expanded {

        /**
         * 库里保存的 PDF 内容
         */
        private final AjPdfDO pdf;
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
    private Expanded expand(String reportCode, String requestSetParam) {
        // 1. 校验报表、内容存在
        AjReportDO report = validatePdfReport(reportCode, reportService.getReportByCode(reportCode));
        AjPdfDO pdf = pdfMapper.selectByReportCode(reportCode);
        if (pdf == null || StrUtil.isBlank(pdf.getContent())) {
            throw exception(AJ_PDF_CONTENT_NOT_EXISTS);
        }
        // 2. 查询参数：库里保存的，请求带了的按数据集、参数覆盖（同 Word）
        JSONObject setParam = mergeSetParam(parseSetParam(pdf.getSetParam()), parseSetParam(requestSetParam));
        JSONObject snapshot = parseSnapshot(pdf.getContent());
        // 3. 取数：只看实际输出的页面、元素（隐藏、不在绘制顺序里的不取数、不返回）；快照引用、且 set_codes 登记过的数据集，
        //    每个只取一次；没登记的占位符保持原样
        try {
            AjPdfSnapshotFiller.project(snapshot);
        } catch (RuntimeException ex) {
            log.warn("[expand][报表({}) 快照结构无法识别]", reportCode, ex);
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "快照结构无法识别");
        }
        Set<String> allowSetCodes = new HashSet<>(CollUtil.emptyIfNull(pdf.getSetCodes()));
        Map<String, List<JSONObject>> data = new HashMap<>();
        for (String setCode : AjPdfSnapshotFiller.collectSetCodes(snapshot)) {
            if (!allowSetCodes.contains(setCode)) {
                continue;
            }
            Map<String, Object> contextData = setParam == null ? null : new HashMap<>();
            if (setParam != null && setParam.get(setCode) instanceof Map) {
                contextData.putAll(setParam.getJSONObject(setCode));
            }
            PageResult<JSONObject> page = dataSetService.getDataSetDataPage(setCode, contextData);
            data.put(setCode, page == null || page.getList() == null ? Collections.emptyList() : page.getList());
        }
        // 4. 填数：文本、列表、表格、图片等元素的绑定与占位符
        try {
            AjPdfSnapshotFiller.fill(snapshot, data);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("[expand][报表({}) 填数失败]", reportCode, ex);
            throw exception(AJ_PDF_TEMPLATE_UNSUPPORTED, "快照结构无法识别");
        }
        return new Expanded(pdf, report, snapshot, setParam == null ? "{}" : setParam.toJSONString());
    }

    /**
     * 组装预览结果：content 为填好数据的快照，setParam 为本次实际使用的查询参数
     */
    private static AjPdfRespVO buildPreviewRespVO(Expanded expanded) {
        return BeanUtils.toBean(expanded.getPdf(), AjPdfRespVO.class, respVO -> respVO
                .setReportId(expanded.getReport().getId()).setReportName(expanded.getReport().getName())
                .setReportType(expanded.getReport().getType()).setSetParam(expanded.getSetParam())
                .setContent(expanded.getSnapshot().toJSONString()));
    }

    /**
     * 把填好数据的快照生成 PDF，文件名为报表编码；图片除内嵌的外，只读宿主文件服务登记过的文件（同 Word、Excel 导出）
     *
     * @param publicOutput 是否公开输出（匿名分享）：底图页渲染成图片，不带底图的原始对象，见 AjPdfWriter
     */
    private AjPdfExportBO export(Expanded expanded, boolean publicOutput) {
        try {
            String fontPath = properties.getExcel() != null ? properties.getExcel().getPdfFontPath() : null;
            byte[] pdf = AjPdfWriter.write(expanded.getSnapshot(), url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES),
                    fontPath, fontFinder, publicOutput);
            return new AjPdfExportBO(expanded.getPdf().getReportCode() + ".pdf", pdf, PDF_CONTENT_TYPE);
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[export][报表({}) 生成 PDF 失败]", expanded.getPdf().getReportCode(), ex);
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
     * 合并查询参数，同 AjWordServiceImpl：overrides 里的数据集参数逐个覆盖 base 里的；都为空时返回 null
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
     * 校验保存的内容非空、查询参数和内容不超过列长度
     */
    private static void validateSaveLength(AjPdfSaveReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getContent())) {
            throw exception(AJ_PARAM_REQUIRED, "报表内容");
        }
        if (reqVO.getSetParam() != null && reqVO.getSetParam().length() > SET_PARAM_MAX_LENGTH) {
            throw exception(AJ_PARAM_TOO_LONG, "数据集查询参数", SET_PARAM_MAX_LENGTH);
        }
        int bytes = reqVO.getContent().getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_PDF_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
    }

    /**
     * 报表目录里必须存在该编码，类型是 PDF，且编号与设计器打开时的一致
     */
    private static AjReportDO validatePdfReport(String reportCode, Long reportId, AjReportDO report) {
        validatePdfReport(reportCode, report);
        if (ObjUtil.notEqual(report.getId(), reportId)) { // 打开设计器后，报表被删除并同编码重建
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return report;
    }

    /**
     * 报表目录里必须存在该编码，类型是 PDF
     */
    private static AjReportDO validatePdfReport(String reportCode, AjReportDO report) {
        if (report == null) {
            throw exception(AJ_PDF_REPORT_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(AjReportTypeEnum.PDF.getType(), report.getType())) {
            throw exception(AJ_PDF_REPORT_TYPE_INVALID, reportCode);
        }
        return report;
    }

    /**
     * 内容必须是严格 JSON 的一个对象，其后只能有空白，同 AjWordServiceImpl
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
        } catch (IOException ex) {
            throw exception(AJ_PDF_JSON_INVALID);
        }
    }

    /**
     * 解析查询参数：形如 {数据集编码: {参数名: 值}} 的 JSON 对象，解析规则同 Word、Excel
     *
     * @return 为空、JSON 的 null 时返回 null
     */
    @SuppressWarnings("unchecked")
    private static JSONObject parseSetParam(String setParam) {
        if (StrUtil.isBlank(setParam)) {
            return null;
        }
        try {
            // 1. 顶层必须是对象；JSON 的 null 按没有参数处理。同 fastjson 1.x API 的宽松解析，键可以不带引号、可以用单引号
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
