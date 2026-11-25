package cn.iocoder.yudao.module.report.service.ajreport.excel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetExpander;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsExportUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsPdfWriter;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

// TODO @AI：思考下，哪些可以放到 controller，感觉目前有点冗余啊；DONE：详情改为只返回 DO，报表名称、类型和匿名访问时去掉内部字段由
// Controller 组装（删除 getExcelForShare）；报表目录改调 AjReportService；只需格式校验的报表编码、数据集编码、请求查询参数长度下沉到 VO。
// 展开、导出仍在 Service：要调用数据集取数，且预览、导出、匿名分享共用
/**
 * AJ Excel 报表 Service 实现类，移植自 AJ-Report 的 ReportExcelServiceImpl
 *
 * 与源的差异：
 * 1. 保存：POST 新增、PUT 更新合并为按 reportCode 新增或更新；保存前校验报表目录里存在该编码且类型是 Excel；超长拒绝，不截断；content 必须是工作表数组
 *    TODO @AI：是不是去掉这条，不重要？！DONE：去掉逐个字段的长度清单，长度上限见 VO 与下面的常量
 * 2. 预览、导出：数据集编码与工作簿以库里保存的为准（源的预览也是用库里的覆盖请求体，导出也只取库里的工作簿）；
 *    请求体只取 setParam，为空时用库里保存的 setParam（源的导出在为空时不带参数，这里与预览保持一致）；
 *    导出不再使用前端上传的 rowDatas，PDF 的样式取自服务端展开后的工作簿 TODO @AI：这个调整，差异大么？？？DONE：不大。
 *    源只在导出 PDF 时用 rowDatas 取样式，xlsx 不用；这里 PDF 的样式改从保存的模板取，与预览看到的一致，也不再信任请求里的表格数据
 * 3. 导出 PDF 用 PDFBox，只转第一个工作表，见 {@link AjXlsPdfWriter}；Excel 导出的文件名是 {reportCode}.xlsx，同源  TODO @AI：这个调整，差异大么？？？
 *    DONE：不大。源用 iText 也只转第一个工作表（getSheetAt(0)），差异只在 PDF 库；文件名、xlsx 导出与源相同
 * 4. 预览的 total 为本次用到的各数据集的数据行数之和（源没有设置）  TODO @AI：这个调整，差异大么？？？DONE：不大。源里设置 total 的代码被注释掉，前端固定拿到 0；这里只多返回一个行数
 * 5. 分享用的三个内部方法：数据集只取库里保存的 set_codes 里登记过的，模板里引用其他数据集的占位符不展开  TODO @AI：这个调整，差异大么？？？
 *    DONE：只影响匿名分享。源的分享预览会展开模板里引用的任意数据集；这里限定为设计时登记过的，是匿名访问的数据范围边界，保留
 * 6. 保存带版本号做乐观锁（源不校验）；保存时锁定报表行，保证一个报表编码只有一条未删除的 Excel 内容 TODO @AI：是不是去掉折行。DONE
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjExcelServiceImpl implements AjExcelService {

    /**
     * 导出类型，同 AJ-Report 的 ExportTypeEnum
     */
    static final String EXPORT_TYPE_EXCEL = "gaea_template_excel";
    /**
     * 导出类型：PDF
     */
    static final String EXPORT_TYPE_PDF = "gaea_template_pdf";

    /**
     * 保存时查询参数的长度上限：set_param 列长度
     */
    static final int SET_PARAM_MAX_LENGTH = 1024;
    /**
     * MySQL text 列上限：65535 字节
     */
    static final int CONTENT_MAX_BYTES = 65535;
    /**
     * 匿名分享展开后的单元格数上限；管理后台不限制，同源
     */
    static final int SHARE_MAX_CELLS = 500_000;
    /**
     * 匿名分享导出 PDF 的单元格数上限；管理后台只校验版面格子数，见 {@link AjXlsPdfWriter#write}
     */
    static final int SHARE_PDF_MAX_CELLS = 100_000;

    @Resource
    private AjExcelMapper excelMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private AjReportProperties properties;

    /**
     * 系统中文字体探测，可替换（测试用）
     */
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    public void setFontFinder(AjPdfSystemFontFinder fontFinder) {
        this.fontFinder = fontFinder;
    }

    @Override
    public AjExcelDO getExcel(String reportCode) {
        return StrUtil.isBlank(reportCode) ? null : excelMapper.selectByReportCode(reportCode);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_EXCEL_TYPE, subType = AJ_EXCEL_SAVE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_EXCEL_SAVE_SUCCESS)
    public Integer saveExcel(AjExcelReqVO reqVO) {
        // 1.1 校验长度：报表编码、数据集编码由 VO 校验
        validateSaveLength(reqVO);
        // 1.2 校验报表存在且是 Excel：锁定报表行，同一报表的保存串行执行，没有唯一索引也只会有一条未删除的 Excel 内容
        String reportCode = reqVO.getReportCode();
        AjReportDO report = validateExcelReport(reportCode, reportService.getReportByCodeForUpdate(reportCode));
        // 1.3 校验内容、查询参数
        validateContent(reqVO.getContent());
        if (StrUtil.isNotBlank(reqVO.getSetParam())) {
            parseSetParam(reqVO.getSetParam());
        }

        // 2. 新增或更新 Excel 内容
        AjExcelDO exists = excelMapper.selectByReportCode(reportCode);
        Long id = exists == null ? createExcel(reportCode, reqVO) : updateExcel(exists, reqVO);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return excelMapper.selectById(id).getVersion();
    }

    /**
     * 首次保存：插入 Excel 内容
     *
     * @return 编号
     */
    private Long createExcel(String reportCode, AjExcelReqVO reqVO) {
        if (reqVO.getVersion() != null) { // 打开设计器后，原内容被删除（如报表删除后同编码重建）
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        AjExcelDO excel = BeanUtils.toBean(reqVO, AjExcelDO.class, o -> o.setReportCode(reportCode).setVersion(null));
        excelMapper.insert(excel);
        return excel.getId();
    }

    /**
     * 再次保存：更新 Excel 内容，带乐观锁，版本号不一致时不更新；null 的字段不更新（同源 PUT）
     *
     * @return 编号
     */
    private Long updateExcel(AjExcelDO exists, AjExcelReqVO reqVO) {
        if (reqVO.getVersion() == null) { // 打开设计器时还没有内容，期间已被别人首次保存
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        AjExcelDO updateObj = BeanUtils.toBean(reqVO, AjExcelDO.class, o -> o.setId(exists.getId()).setReportCode(null));
        if (excelMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return exists.getId();
    }

    @Override
    public AjExcelRespVO previewExcel(AjExcelReqVO reqVO) {
        return buildPreviewRespVO(expand(reqVO.getReportCode(), reqVO.getSetParam(), false));
    }

    @Override
    @LogRecord(type = AJ_EXCEL_TYPE, subType = AJ_EXCEL_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_EXCEL_EXPORT_SUCCESS)
    public AjExcelExportBO exportExcel(AjExcelReqVO reqVO) {
        validateExportType(reqVO.getExportType());
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam(), false);
        AjExcelExportBO file = export(expanded, reqVO.getExportType(), false);
        LogRecordContext.putVariable("report", expanded.getReport());
        return file;
    }

    @Override
    public void deleteExcelByReportCode(String reportCode) {
        excelMapper.deleteByReportCode(reportCode);
    }

    @Override
    public void copyExcel(String sourceReportCode, String targetReportCode) {
        AjExcelDO excel = excelMapper.selectByReportCode(sourceReportCode);
        if (excel == null) {
            return;
        }
        AjExcelDO copy = BeanUtils.toBean(excel, AjExcelDO.class, o -> o.setId(null).setVersion(null)
                .setReportCode(targetReportCode));
        copy.clean();
        excelMapper.insert(copy);
    }

    @Override
    public AjExcelRespVO previewExcelForShare(String reportCode, String setParam) {
        Expanded expanded = expand(reportCode, setParam, true);
        return buildPreviewRespVO(expanded);
    }

    @Override
    public AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType) {
        validateExportType(exportType);
        return export(expand(reportCode, setParam, true), exportType, true);
    }

    /**
     * 展开后的报表
     */
    @Getter
    @AllArgsConstructor
    private static final class Expanded {

        /**
         * 库里保存的 Excel 内容
         */
        private final AjExcelDO excel;
        /**
         * 报表目录
         */
        private final AjReportDO report;
        /**
         * 展开数据集之后的工作表
         */
        private final List<JSONObject> sheets;
        /**
         * 本次实际使用的查询参数 JSON
         */
        private final String setParam;
        /**
         * 本次用到的各数据集的数据行数之和
         */
        private final long total;

    }

    /**
     * 读取库里保存的工作簿，把数据集数据展开进去
     *
     * @param forShare 是否匿名分享：是则数据集只取 set_codes 里登记过的，且限制展开后的单元格数
     */
    private Expanded expand(String reportCode, String requestSetParam, boolean forShare) {
        // 1. 校验报表、内容存在；报表编码、查询参数长度已由 VO 校验，匿名分享的报表编码取自分享记录
        AjReportDO report = validateExcelReport(reportCode, reportService.getReportByCode(reportCode));
        AjExcelDO excel = excelMapper.selectByReportCode(reportCode);
        if (excel == null || StrUtil.isBlank(excel.getContent())) {
            throw exception(AJ_EXCEL_CONTENT_NOT_EXISTS);
        }

        // 2.1 解析查询参数、工作簿：请求带了查询参数就用请求的，否则用库里保存的（同源）
        String setParamText = StrUtil.isNotBlank(requestSetParam) ? requestSetParam : excel.getSetParam();
        JSONObject setParam = parseSetParam(setParamText);
        List<JSONObject> sheets = parseSheets(excel.getContent());

        // 2.2 展开数据集数据：匿名分享只允许 set_codes 里登记过的数据集，并限制单元格数；管理后台不限制，同源
        Predicate<String> filter = forShare ? new HashSet<>(CollUtil.emptyIfNull(excel.getSetCodes()))::contains : null;
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, setParam, filter,
                forShare ? SHARE_MAX_CELLS : 0);
        expander.expand(sheets);

        // 3. 组装展开结果
        return new Expanded(excel, report, sheets, setParam == null ? "{}" : setParamText, expander.getTotal());
    }

    private static AjExcelRespVO buildPreviewRespVO(Expanded expanded) {
        return BeanUtils.toBean(expanded.getExcel(), AjExcelRespVO.class, respVO -> respVO
                .setReportName(expanded.getReport().getName()).setReportType(expanded.getReport().getType())
                .setSetParam(expanded.getSetParam())
                // fastjson $ref 循环引用：合并信息与单元格共用同一个对象
                .setContent(JSON.toJSONString(expanded.getSheets(), SerializerFeature.DisableCircularReferenceDetect))
                .setTotal(expanded.getTotal()));
    }

    /**
     * 把展开后的工作簿写成 xlsx 或 PDF 文件，文件名为报表编码
     *
     * @param expanded   展开后的报表
     * @param exportType 导出类型，调用前已校验
     * @param forShare   是否匿名分享：是则 PDF 限制单元格数
     * @return 文件
     */
    private AjExcelExportBO export(Expanded expanded, String exportType, boolean forShare) {
        String fileName = expanded.getExcel().getReportCode();
        try {
            // 1. Excel：直接把工作簿写成 xlsx
            if (EXPORT_TYPE_EXCEL.equals(exportType)) {
                return new AjExcelExportBO(fileName + ".xlsx", AjXlsExportUtil.toXlsxBytes(expanded.getSheets()),
                        MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
            // 2. PDF：先生成 POI 工作簿，再按第一个工作表渲染
            try (XSSFWorkbook workbook = AjXlsExportUtil.buildWorkbook(expanded.getSheets(), HorizontalAlignment.GENERAL)) {
                byte[] pdf = AjXlsPdfWriter.write(workbook, properties.getExcel().getPdfFontPath(), fontFinder,
                        forShare ? SHARE_PDF_MAX_CELLS : 0);
                return new AjExcelExportBO(fileName + ".pdf", pdf, MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw exception(AJ_EXCEL_EXPORT_FAILED, ex.getMessage());
        }
    }

    private static void validateExportType(String exportType) {
        if (!ObjectUtils.equalsAny(exportType, EXPORT_TYPE_EXCEL, EXPORT_TYPE_PDF)) {
            throw exception(AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
    }

    /**
     * 校验保存的内容非空、查询参数和内容不超过列长度
     */
    private static void validateSaveLength(AjExcelReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getContent())) {
            throw exception(AJ_PARAM_REQUIRED, "报表内容");
        }
        if (reqVO.getSetParam() != null && reqVO.getSetParam().length() > SET_PARAM_MAX_LENGTH) {
            throw exception(AJ_PARAM_TOO_LONG, "数据集查询参数", SET_PARAM_MAX_LENGTH);
        }
        int bytes = reqVO.getContent().getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_EXCEL_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
    }

    /**
     * 报表目录里必须存在该编码，且类型是 Excel
     */
    private static AjReportDO validateExcelReport(String reportCode, AjReportDO report) {
        if (report == null) {
            throw exception(AJ_EXCEL_REPORT_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(AjReportTypeEnum.EXCEL.getType(), report.getType())) {
            throw exception(AJ_EXCEL_REPORT_TYPE_INVALID, reportCode);
        }
        return report;
    }

    /**
     * 校验工作簿 JSON 是工作表的数组，见 {@link #parseSheets(String)}
     */
    private static void validateContent(String content) {
        parseSheets(content);
    }

    /**
     * 工作簿 JSON 必须是工作表（对象）的数组
     */
    @SuppressWarnings("unchecked")
    private static List<JSONObject> parseSheets(String content) {
        try {
            // 1. 顶层必须是数组
            Object parsed = JSON.parse(content);
            if (!(parsed instanceof List)) {
                throw exception(AJ_EXCEL_JSON_INVALID);
            }
            // 2. 每一项必须是对象（工作表），统一转成 JSONObject
            List<JSONObject> sheets = new ArrayList<>();
            for (Object item : (List<?>) parsed) {
                if (!(item instanceof Map)) {
                    throw exception(AJ_EXCEL_JSON_INVALID);
                }
                sheets.add(item instanceof JSONObject ? (JSONObject) item : new JSONObject((Map<String, Object>) item));
            }
            return sheets;
        } catch (JSONException ex) {
            throw exception(AJ_EXCEL_JSON_INVALID);
        }
    }

    /**
     * 查询参数：形如 {数据集编码: {参数名: 值}} 的 JSON 对象
     *
     * @return 为空时返回 null
     */
    @SuppressWarnings("unchecked")
    private static JSONObject parseSetParam(String setParam) {
        if (StrUtil.isBlank(setParam)) {
            return null;
        }
        try {
            // 1. 顶层必须是对象；JSON 的 null 按没有参数处理
            Object parsed = JSON.parse(setParam);
            if (parsed == null) {
                return null;
            }
            if (!(parsed instanceof Map)) {
                throw exception(AJ_EXCEL_SET_PARAM_INVALID, "不是 JSON 对象");
            }
            // 2. 每个数据集的参数也必须是对象
            JSONObject result = parsed instanceof JSONObject ? (JSONObject) parsed : new JSONObject((Map<String, Object>) parsed);
            for (Map.Entry<String, Object> entry : result.entrySet()) {
                if (entry.getValue() != null && !(entry.getValue() instanceof Map)) {
                    throw exception(AJ_EXCEL_SET_PARAM_INVALID, "数据集 " + entry.getKey() + " 的参数不是 JSON 对象");
                }
            }
            return result;
        } catch (JSONException ex) {
            throw exception(AJ_EXCEL_SET_PARAM_INVALID, "不是合法的 JSON");
        }
    }

}
