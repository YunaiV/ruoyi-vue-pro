package cn.iocoder.yudao.module.report.service.ajreport.excel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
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
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelChartUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelPreviewUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetExpander;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsExportUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsPdfWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ Excel 报表 Service 实现类，移植自 AJ-Report 的 ReportExcelServiceImpl
 *
 * 与 AJ 原版的差异：
 * 1. 保存：POST 新增、PUT 更新合并为按 reportCode 新增或更新；保存前校验报表目录里存在该编码且类型是 Excel；超长拒绝，不截断；content 必须是工作表数组
 *    为什么不对齐？源新增时先删掉同编码的旧记录再插入，不查报表目录，任意编码都能写入；设计器只有一个保存入口，长度上限见 VO 与下面的常量
 * 2. 预览、导出：数据集编码与工作簿以库里保存的为准（源的预览也是用库里的覆盖请求体，导出也只取库里的工作簿）；
 *    请求体只取 setParam，缺省规则同源：预览在 setParam 为空（null、空白）时用库里保存的，非空（含 {}）时用请求的；
 *    导出只用请求的 setParam，为空时不带参数（数据集按没有请求参数的语义取数），不回退库里保存的；匿名分享的预览、导出同管理后台
 *    导出不再使用前端上传的 rowDatas，PDF 的样式取自服务端展开后的工作簿
 *    为什么不对齐？源只在导出 PDF 时用 rowDatas 取样式，xlsx 不用；这里 PDF 的样式改从保存的模板取，与预览看到的一致，也不再信任请求里的表格数据
 * 3. 导出 PDF 用 PDFBox，只转第一个工作表，见 {@link AjXlsPdfWriter}；文件名 {reportCode}.xlsx、xlsx 导出同源
 *    为什么不对齐？源用 iText 也只转第一个工作表（getSheetAt(0)），差异只在 PDF 库
 * 4. 分享用的三个内部方法：数据集只取库里保存的 set_codes 里登记过的，模板里引用其他数据集的占位符不展开（只影响匿名分享）
 *    为什么不对齐？源的分享预览会展开模板里引用的任意数据集；限定为设计时登记过的，是匿名访问的数据范围边界
 * 5. 保存带版本号做乐观锁（源不校验）；保存时锁定报表行，保证一个报表编码只有一条未删除的 Excel 内容
 *    为什么不对齐？源不校验版本号，并发保存会互相覆盖
 * 6. 预览（含匿名分享）的公式结果按展开后的数据重算，与导出的 xlsx、PDF 走同一条 POI 计算路径，见 {@link AjXlsExportUtil#recalculateFormulas}；图表的 chartData 取重算后的单元格
 *    为什么不对齐？源预览显示设计器保存的旧结果（对着未展开的占位符算出的 0、#VALUE!），与导出文件不一致
 * 7. 芋道新增查看设置（存在工作簿 JSON 里，见 AjLuckysheetConstants#KEY_VIEW_CONFIG）：预览按宿主字典填入查询参数的下拉选项；
 *    导出 xlsx 写入插入的图片、按选定的纸张方向写页面设置，PDF 按同一方向画（上游跟进 UP-F01、UP-06、UP-F03）
 * 8. 导出 xlsx 时，纯表格模板（没有公式、图片、图表、富文本，见 AjXlsExportUtil#isStreamable）的动态单元格延迟生成，
 *    展开出的单元格数达到 {@link #STREAM_MIN_CELLS} 时流式写出（见 AjXlsExportUtil#writeXlsxStreaming），不到时原位展开后照旧写出；
 *    其他模板、PDF、预览不变
 *    为什么不对齐？源逐格深拷贝展开结果并在内存里建整个工作簿，十万行级别的导出内存溢出，拖垮整个服务（上游 I9AKF7）
 * 9. 预览（含匿名分享）把单元格里的换行（\r\n、\n、\r）转成富文本并撑高所在行，见 {@link AjExcelPreviewUtil#applyLineBreaks}
 *    为什么不对齐？源预览里普通文本的换行不换行、行高不变，多行内容只显示第一行（上游 ICC9BM），与导出的 xlsx、PDF 不一致
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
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
     * 报表内容的上限：content 列的容量，MySQL mediumtext 16777215 字节（上游跟进 UP-08）
     *
     * 原为 text 的 65535 字节：样式较多、带嵌入图片的模板保存被拒绝；列已放宽为 mediumtext，旧内容原样可读
     */
    static final int CONTENT_MAX_BYTES = 16_777_215;
    /**
     * 导出 xlsx 时改为流式写出的最少单元格数（延迟生成的动态单元格），见类注释的差异 8；不到时与原来的写出完全相同
     */
    static final int STREAM_MIN_CELLS = 20_000;

    @Resource
    private AjExcelMapper excelMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private AjReportProperties properties;
    @Resource
    private DictDataApi dictDataApi;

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
        return buildPreviewRespVO(expand(reqVO.getReportCode(), reqVO.getSetParam(), true, false, false));
    }

    @Override
    @LogRecord(type = AJ_EXCEL_TYPE, subType = AJ_EXCEL_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_EXCEL_EXPORT_SUCCESS)
    public AjExcelExportBO exportExcel(AjExcelReqVO reqVO) {
        validateExportType(reqVO.getExportType());
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam(), false, false,
                EXPORT_TYPE_EXCEL.equals(reqVO.getExportType()));
        AjExcelExportBO file = export(expanded, reqVO.getExportType());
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
        // 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        Expanded expanded = AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam, true, true, false));
        return buildPreviewRespVO(expanded);
    }

    @Override
    public AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType) {
        validateExportType(exportType);
        return export(AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam, false, true,
                EXPORT_TYPE_EXCEL.equals(exportType))), exportType);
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

    }

    /**
     * 读取库里保存的工作簿，把数据集数据展开进去
     *
     * @param useSavedSetParam 请求的查询参数为空时是否用库里保存的：预览是，导出否（同源）
     * @param forShare         是否匿名分享：是则数据集只取 set_codes 里登记过的
     * @param forXlsx          是否导出 xlsx：是且模板可流式写出时，动态单元格延迟生成，见类注释的差异 8
     */
    private Expanded expand(String reportCode, String requestSetParam, boolean useSavedSetParam, boolean forShare,
                            boolean forXlsx) {
        // 1. 校验报表、内容存在；报表编码、查询参数长度已由 VO 校验，匿名分享的报表编码取自分享记录
        AjReportDO report = validateExcelReport(reportCode, reportService.getReportByCode(reportCode));
        AjExcelDO excel = excelMapper.selectByReportCode(reportCode);
        if (excel == null || StrUtil.isBlank(excel.getContent())) {
            throw exception(AJ_EXCEL_CONTENT_NOT_EXISTS);
        }

        // 2.1 解析查询参数、工作簿：请求带了查询参数（含 {}）就用请求的；为空时预览用库里保存的，导出不带参数（同源）
        String setParamText = StrUtil.isNotBlank(requestSetParam) || !useSavedSetParam ? requestSetParam : excel.getSetParam();
        JSONObject setParam = parseSetParam(setParamText);
        List<JSONObject> sheets = parseSheets(excel.getContent());

        // 2.2 展开数据集数据：匿名分享只允许 set_codes 里登记过的数据集；单元格数不限制，同源
        Predicate<String> filter = forShare ? new HashSet<>(CollUtil.emptyIfNull(excel.getSetCodes()))::contains : null;
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, setParam, filter)
                .setDeferDynamicCells(forXlsx && AjXlsExportUtil.isStreamable(sheets));
        expander.expand(sheets);

        // 3. 组装展开结果
        return new Expanded(excel, report, sheets, setParam == null ? "{}" : setParamText);
    }

    /**
     * 组装预览结果：公式结果按展开后的数据重算；单元格里的换行转成 Luckysheet 能显示的富文本并撑高行，见 AjExcelPreviewUtil；
     * 图表的 chartData 取重算后的单元格（在换行之后，同表格里显示的单元格），见 AjExcelChartUtil#refreshCharts；
     * 查询参数的字典选项按宿主字典填入；total 同源不设置，固定为 0（源 preview 里 setTotal 那行被注释）
     */
    private AjExcelRespVO buildPreviewRespVO(Expanded expanded) {
        AjXlsExportUtil.recalculateFormulas(expanded.getSheets());
        AjExcelPreviewUtil.applyLineBreaks(expanded.getSheets());
        AjExcelChartUtil.refreshCharts(expanded.getSheets());
        fillDictOptions(expanded.getSheets());
        return BeanUtils.toBean(expanded.getExcel(), AjExcelRespVO.class, respVO -> respVO
                .setReportName(expanded.getReport().getName()).setReportType(expanded.getReport().getType())
                .setSetParam(expanded.getSetParam())
                // fastjson $ref 循环引用：合并信息与单元格共用同一个对象
                .setContent(JSON.toJSONString(expanded.getSheets(), SerializerFeature.DisableCircularReferenceDetect)));
    }

    /**
     * 查看设置里配了字典类型的查询参数（见 AjLuckysheetConstants#KEY_VIEW_CONFIG），按宿主字典填入下拉选项 options，
     * 只取开启的字典数据（上游跟进 UP-F01）。查看器（含匿名分享，它取不到字典接口）据此渲染下拉框；只改返回给查看器的内容，不改保存的模板。
     * 字典读取失败时不填，查看器按文本框显示
     */
    private void fillDictOptions(List<JSONObject> sheets) {
        // 1. 查看设置里的查询参数：{ 数据集编码: { 参数名: 设置 } }
        JSONObject viewConfig = AjXlsExportUtil.getViewConfig(sheets);
        JSONObject params = viewConfig != null && viewConfig.get("params") instanceof JSONObject
                ? viewConfig.getJSONObject("params") : null;
        if (params == null) {
            return;
        }
        for (Object group : params.values()) {
            if (!(group instanceof JSONObject)) {
                continue;
            }
            for (Object item : ((JSONObject) group).values()) {
                // 2. 只处理配了字典类型的参数
                JSONObject paramConfig = item instanceof JSONObject ? (JSONObject) item : null;
                String dictType = paramConfig != null && paramConfig.get("dictType") instanceof String
                        ? paramConfig.getString("dictType") : null;
                if (StrUtil.isBlank(dictType)) {
                    continue;
                }
                // 3. 填入开启的字典数据；读取失败时不填，查看器按文本框显示
                try {
                    paramConfig.put("options", convertList(dictDataApi.getDictDataList(dictType),
                            dictData -> new JSONObject().fluentPut("label", dictData.getLabel()).fluentPut("value", dictData.getValue()),
                            dictData -> CommonStatusEnum.isEnable(dictData.getStatus())));
                } catch (RuntimeException ex) {
                    log.warn("[fillDictOptions][字典({}) 读取失败，查询参数按文本框显示]", dictType, ex);
                }
            }
        }
    }

    /**
     * 把展开后的工作簿写成 xlsx 或 PDF 文件，文件名为报表编码
     *
     * @param expanded   展开后的报表
     * @param exportType 导出类型，调用前已校验
     * @return 文件
     */
    private AjExcelExportBO export(Expanded expanded, String exportType) {
        String fileName = expanded.getExcel().getReportCode();
        try {
            // 1. Excel：直接把工作簿写成 xlsx；插入的图片除嵌入的外，只读宿主文件服务登记过的文件（同大屏导出），
            //    单张上限同内容列容量（嵌入图片能达到的大小），见 AjXlsExportUtil#writeImages
            if (EXPORT_TYPE_EXCEL.equals(exportType)) {
                return new AjExcelExportBO(fileName + ".xlsx", toXlsx(expanded.getSheets()), MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
            // 2. PDF：先生成 POI 工作簿，再按第一个工作表渲染
            try (XSSFWorkbook workbook = AjXlsExportUtil.buildPdfWorkbook(expanded.getSheets())) {
                byte[] pdf = AjXlsPdfWriter.write(workbook, properties.getExcel().getPdfFontPath(), fontFinder);
                return new AjExcelExportBO(fileName + ".pdf", pdf, MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw exception(AJ_EXCEL_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 写 xlsx：延迟生成的单元格达到 {@link #STREAM_MIN_CELLS} 时流式写出，否则原位展开后按原来的方式写出，见类注释的差异 8
     */
    // TODO @AI：是不是默认就开启流式噢？为什么要有个阈值噢？
    private byte[] toXlsx(List<JSONObject> sheets) throws IOException {
        // TODO @AI：方法注释；
        long deferredCells = AjExcelSheetExpander.countDeferredCells(sheets);
        if (deferredCells >= STREAM_MIN_CELLS) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AjXlsExportUtil.writeXlsxStreaming(sheets, out);
            log.info("[toXlsx][流式写出 xlsx，延迟生成的单元格 {} 个，文件 {} 字节]", deferredCells, out.size());
            return out.toByteArray();
        }
        // TODO @AI：方法注释；
        AjExcelSheetExpander.materialize(sheets);
        return AjXlsExportUtil.toXlsxBytes(sheets, url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES));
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
