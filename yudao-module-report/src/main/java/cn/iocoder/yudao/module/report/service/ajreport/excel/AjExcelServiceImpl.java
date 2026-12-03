package cn.iocoder.yudao.module.report.service.ajreport.excel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.excel.AjExcelExportTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelChartUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelPreviewUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetExpander;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotReader;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsxSnapshotImporter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsDocxWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsExportUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsPdfWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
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
 * 1. 保存：POST 新增、PUT 更新合并为按 reportCode 新增或更新；保存前校验报表目录里存在该编码且类型是 Excel；超长拒绝，不截断；
 *    content 必须是带格式版本标记的 Univer 工作簿快照，见差异 11
 *    为什么不对齐？源新增时先删掉同编码的旧记录再插入，不查报表目录，任意编码都能写入；设计器只有一个保存入口，长度上限见 VO 与下面的常量
 * 2. 预览、导出：数据集编码与工作簿以库里保存的为准（源的预览也是用库里的覆盖请求体，导出也只取库里的工作簿）；
 *    请求体只取 setParam，缺省规则同源：预览在 setParam 为空（null、空白）时用库里保存的，非空（含 {}）时用请求的；
 *    导出只用请求的 setParam，为空时不带参数（数据集按没有请求参数的语义取数），不回退库里保存的；匿名分享的预览、导出同管理后台
 *    导出不再使用前端上传的 rowDatas，PDF 的样式取自服务端展开后的工作簿
 *    为什么不对齐？源只在导出 PDF 时用 rowDatas 取样式，xlsx 不用；这里 PDF 的样式改从保存的模板取，与预览看到的一致，也不再信任请求里的表格数据
 * 3. 导出 PDF 用 PDFBox，只转第一个工作表，见 {@link AjXlsPdfWriter}；文件名 {reportCode}.xlsx、xlsx 导出同源；
 *    导出类型 exportType 取 excel、pdf、word，见 {@link AjExcelExportTypeEnum}
 *    为什么不对齐？源用 iText 也只转第一个工作表（getSheetAt(0)），差异只在 PDF 库；导出类型源取 gaea_template_excel、gaea_template_pdf，
 *    前后端随 Univer 切换一起改为更直白的取值
 * 4. 分享用的三个内部方法：数据集只取库里保存的 set_codes 里登记过的，模板里引用其他数据集的占位符不展开（只影响匿名分享）
 *    为什么不对齐？源的分享预览会展开模板里引用的任意数据集；限定为设计时登记过的，是匿名访问的数据范围边界
 * 5. 保存带版本号做乐观锁（源不校验）；保存时锁定报表行，保证一个报表编码只有一条未删除的 Excel 内容；
 *    另校验报表编号与设计器打开时详情返回的一致，报表删除后同编码重建时，旧设计器（或晚到的保存请求）不会写进新报表
 *    为什么不对齐？源不校验版本号，并发保存会互相覆盖
 * 6. 预览（含匿名分享）的公式结果按展开后的数据重算，与导出的 xlsx、PDF 走同一条 POI 计算路径，见 {@link AjXlsExportUtil#recalculateFormulas}；图表的 chartData 取重算后的单元格
 *    为什么不对齐？源预览显示设计器保存的旧结果（对着未展开的占位符算出的 0、#VALUE!），与导出文件不一致
 * 7. 芋道新增查看设置（存在工作簿 JSON 里，见 AjExcelSheetConstants#KEY_VIEW_CONFIG）：预览按宿主字典填入查询参数的下拉选项；
 *    导出 xlsx 写入插入的图片、按选定的纸张方向写页面设置，PDF 按同一方向画（上游跟进 UP-F01、UP-06、UP-F03）
 * 8. 导出 xlsx 时，纯表格模板（没有公式、图片、图表、富文本，见 AjXlsExportUtil#isStreamable）不论数据多少都流式写出：
 *    动态单元格延迟生成，写到哪一行才生成（见 AjXlsExportUtil#writeXlsxStreaming），值、样式、合并、边框、隐藏行同内存写出；
 *    有公式、图片、图表、富文本的模板仍在内存里建整本工作簿写出（原因见 AjXlsExportUtil#isStreamable）；它们与 PDF 的动态单元格同样延迟生成，
 *    建工作簿时写到哪一行才生成，不与工作簿同时留着整份展开后的 JSON；预览不变
 *    为什么不对齐？源逐格深拷贝展开结果并在内存里建整个工作簿，十万行级别的导出内存溢出，拖垮整个服务（上游 I9AKF7）
 * 9. 预览（含匿名分享）把单元格里的换行（\r\n、\n、\r）转成富文本并撑高所在行，见 {@link AjExcelPreviewUtil#applyLineBreaks}
 *    为什么不对齐？源预览里普通文本的换行不换行、行高不变，多行内容只显示第一行（上游 ICC9BM），与导出的 xlsx、PDF 不一致
 * 10. 芋道新增导出 Word（exportType 为 word，文件名 {reportCode}.docx）：后台与匿名分享同 xlsx、PDF 的取数、展开与参数校验，
 *    工作簿同 PDF 再写入插入的图片，第一个工作表写成可编辑的表格，见 {@link AjXlsDocxWriter}
 *    为什么不对齐？源没有 Word 导出；产品行为参考积木报表的「导出 Word」，图表等能力边界见 AjXlsDocxWriter
 * 11. 表格引擎由 Luckysheet 换成 Univer（上游跟进 AF.24）：content 落库与接口都是 Univer 工作簿快照（IWorkbookData），
 *    保存、详情是模板快照，预览（含匿名分享）返回展开后的快照，其中公式格只带服务端重算后的值。
 *    展开、公式重算、图表、xlsx、PDF、Word 的算法不变，仍在内部模型（工作表数组）上运行：读模板经 {@link AjUniverSnapshotReader}，
 *    出预览经 {@link AjUniverSnapshotWriter}。保存与读取都只认带格式版本标记的快照，其他内容按格式不正确处理；
 *    另有导入：上传的 xlsx 由服务端用 POI 直接转成快照返回，不落库，见 {@link #importExcel}
 *    为什么不对齐？源的设计器、查看器是 Luckysheet（已停止维护并归档），content 是它的工作表数组
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AjExcelServiceImpl implements AjExcelService {

    /**
     * Word（docx）文件的 Content-Type
     */
    static final String DOCX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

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
        // 1.2 校验报表存在、是 Excel、编号一致：锁定报表行，同一报表的保存串行执行，没有唯一索引也只会有一条未删除的 Excel 内容
        String reportCode = reqVO.getReportCode();
        AjReportDO report = validateExcelReport(reportCode, reqVO.getReportId(),
                reportService.getReportByCodeForUpdate(reportCode));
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
    public AjExcelRespVO previewExcel(AjExcelReqVO reqVO) {
        return buildPreviewRespVO(expand(reqVO.getReportCode(), reqVO.getSetParam(), true, false, null));
    }

    @Override
    @LogRecord(type = AJ_EXCEL_TYPE, subType = AJ_EXCEL_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_EXCEL_EXPORT_SUCCESS)
    public AjExcelExportBO exportExcel(AjExcelReqVO reqVO) {
        // 1. 校验导出类型
        AjExcelExportTypeEnum exportType = validateExportType(reqVO.getExportType());
        // 2. 按库里保存的工作簿重新取数、展开：只用请求的查询参数，为空时不回退库里保存的，见类注释的差异 2
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam(), false, false, exportType);
        // 3. 写成 xlsx、PDF 或 Word（docx）
        AjExcelExportBO file = export(expanded, exportType);
        // 4. 记录操作日志：业务编号为报表编号
        LogRecordContext.putVariable("report", expanded.getReport());
        return file;
    }

    @Override
    public String importExcel(byte[] content) {
        // 1. 校验文件非空；文件本身就超过内容列的容量时，转出的快照也存不下，不必解析
        if (content == null || content.length == 0) {
            throw exception(AJ_PARAM_REQUIRED, "Excel 文件");
        }
        if (content.length > CONTENT_MAX_BYTES) {
            throw exception(AJ_EXCEL_JSON_TOO_LARGE, content.length, CONTENT_MAX_BYTES);
        }
        // 2. 用 POI 把 xlsx 转成 Univer 工作簿快照；不是 xlsx 或结构损坏时统一提示，原因只记日志
        String snapshot;
        try {
            snapshot = AjXlsxSnapshotImporter.importXlsx(content).toJSONString();
        } catch (IOException | RuntimeException ex) {
            log.warn("[importExcel][xlsx 解析失败]", ex);
            throw exception(AJ_EXCEL_IMPORT_FAILED, "不是有效的 xlsx 文件，或内容无法解析");
        }
        // 3. 转出的快照超过内容列的容量时保存不了（图片转成文本后会比文件大）：导入时就提示，不等到编辑完保存才报
        int bytes = snapshot.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_EXCEL_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
        return snapshot;
    }

    @Override
    public AjExcelRespVO previewExcelForShare(String reportCode, String setParam) {
        // 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        Expanded expanded = AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam, true, true, null));
        return buildPreviewRespVO(expanded);
    }

    @Override
    public AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType) {
        // 1. 校验导出类型
        AjExcelExportTypeEnum type = validateExportType(exportType);
        // 2. 按匿名分享取数、展开（数据集只取 set_codes 里登记过的，见类注释的差异 4），再写成文件
        return export(AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam, false, true, type)), type);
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
         * 是否流式写出 xlsx：导出 xlsx 且模板可流式写出时为是，动态单元格已延迟生成，见类注释的差异 8
         */
        private final boolean streaming;

    }

    /**
     * 读取库里保存的工作簿，把数据集数据展开进去
     *
     * @param useSavedSetParam 请求的查询参数为空时是否用库里保存的：预览是，导出否（同源）
     * @param forShare         是否匿名分享：是则数据集只取 set_codes 里登记过的
     * @param exportType       导出类型，调用前已校验；为 null 时是预览。导出时动态单元格延迟生成，xlsx 且模板可流式写出时流式写出，见类注释的差异 8
     */
    private Expanded expand(String reportCode, String requestSetParam, boolean useSavedSetParam, boolean forShare,
                            AjExcelExportTypeEnum exportType) {
        // 1. 校验报表、内容存在；报表编码、查询参数长度已由 VO 校验，匿名分享的报表编码取自分享记录
        AjReportDO report = validateExcelReport(reportCode, reportService.getReportByCode(reportCode));
        AjExcelDO excel = excelMapper.selectByReportCode(reportCode);
        if (excel == null || StrUtil.isBlank(excel.getContent())) {
            throw exception(AJ_EXCEL_CONTENT_NOT_EXISTS);
        }

        // 2.1 解析查询参数、工作簿：请求带了查询参数（含 {}）就用请求的；为空时预览用库里保存的，导出不带参数（同源）
        String setParamText = StrUtil.isNotBlank(requestSetParam) || !useSavedSetParam ? requestSetParam : excel.getSetParam();
        JSONObject setParam = parseSetParam(setParamText);
        List<JSONObject> sheets = readSheets(excel.getContent());

        // 2.2 展开数据集数据：匿名分享只允许 set_codes 里登记过的数据集；单元格数不限制，同源
        //     导出（xlsx、PDF）时动态单元格延迟生成（建工作簿时才逐个生成），xlsx 且模板可流式写出时流式写出，见类注释的差异 8
        Predicate<String> filter = forShare ? new HashSet<>(CollUtil.emptyIfNull(excel.getSetCodes()))::contains : null;
        boolean streaming = exportType == AjExcelExportTypeEnum.EXCEL && AjXlsExportUtil.isStreamable(sheets);
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, setParam, filter)
                .setDeferDynamicCells(exportType != null);
        expander.expand(sheets);

        // 3. 组装展开结果
        return new Expanded(excel, report, sheets, setParam == null ? "{}" : setParamText, streaming);
    }

    /**
     * 组装预览结果：公式结果按展开后的数据重算；单元格里的换行转成富文本并撑高行，见 AjExcelPreviewUtil；
     * 图表的 chartData 取重算后的单元格（在换行之后，同表格里显示的单元格），见 AjExcelChartUtil#refreshCharts；
     * 查询参数的字典选项按宿主字典填入；total 同源不设置，固定为 0（源 preview 里 setTotal 那行被注释）；
     * 最后把内部模型写成 Univer 工作簿快照，公式格只带重算后的值，见类注释的差异 11
     */
    private AjExcelRespVO buildPreviewRespVO(Expanded expanded) {
        AjXlsExportUtil.recalculateFormulas(expanded.getSheets());
        AjExcelPreviewUtil.applyLineBreaks(expanded.getSheets());
        AjExcelChartUtil.refreshCharts(expanded.getSheets());
        fillDictOptions(expanded.getSheets());
        return BeanUtils.toBean(expanded.getExcel(), AjExcelRespVO.class, respVO -> respVO
                .setReportName(expanded.getReport().getName()).setReportType(expanded.getReport().getType())
                .setSetParam(expanded.getSetParam())
                .setContent(AjUniverSnapshotWriter.writePreview(expanded.getSheets()).toJSONString()));
    }

    /**
     * 查看设置里配了字典类型的查询参数（见 AjExcelSheetConstants#KEY_VIEW_CONFIG），按宿主字典填入下拉选项 options，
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
     * 把展开后的工作簿写成 xlsx、PDF 或 Word（docx）文件，文件名为报表编码
     *
     * @param expanded   展开后的报表
     * @param exportType 导出类型，调用前已校验
     * @return 文件
     */
    private AjExcelExportBO export(Expanded expanded, AjExcelExportTypeEnum exportType) {
        String fileName = expanded.getExcel().getReportCode();
        try {
            // 1. Excel：直接把工作簿写成 xlsx；插入的图片除嵌入的外，只读宿主文件服务登记过的文件（同大屏导出），
            //    单张上限同内容列容量（嵌入图片能达到的大小），见 AjXlsExportUtil#writeImages
            if (exportType == AjExcelExportTypeEnum.EXCEL) {
                return new AjExcelExportBO(fileName + ".xlsx", toXlsx(expanded), MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
            // 2. Word：工作簿同 PDF，另写入插入的图片（读取同 xlsx），再把第一个工作表写成表格，见类注释的差异 10
            if (exportType == AjExcelExportTypeEnum.WORD) {
                try (XSSFWorkbook workbook = AjXlsExportUtil.buildDocxWorkbook(expanded.getSheets(),
                        url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES))) {
                    return new AjExcelExportBO(fileName + ".docx", AjXlsDocxWriter.write(workbook), DOCX_CONTENT_TYPE);
                }
            }
            // 3. PDF：先生成 POI 工作簿，再按第一个工作表渲染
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
     * 写 xlsx：纯表格模板一律流式写出，不设单元格数阈值；其他模板在内存里建整本工作簿写出，见类注释的差异 8
     */
    private byte[] toXlsx(Expanded expanded) throws IOException {
        // 1. 纯表格模板：流式写出，延迟生成的单元格写到哪一行才生成
        if (expanded.isStreaming()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AjXlsExportUtil.writeXlsxStreaming(expanded.getSheets(), out);
            return out.toByteArray();
        }
        // 2. 有公式、图片、图表、富文本的模板：在内存里建整本工作簿写出，延迟生成的单元格建到哪一行才生成
        return AjXlsExportUtil.toXlsxBytes(expanded.getSheets(), url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES));
    }

    /**
     * 校验导出类型，见 {@link AjExcelExportTypeEnum}
     *
     * @return 导出类型
     */
    private static AjExcelExportTypeEnum validateExportType(String exportType) {
        AjExcelExportTypeEnum type = AjExcelExportTypeEnum.of(exportType);
        if (type == null) {
            throw exception(AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
        return type;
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
     * 报表目录里必须存在该编码，类型是 Excel，且编号与设计器打开时的一致（同 Word、PDF 报表）
     */
    private static AjReportDO validateExcelReport(String reportCode, Long reportId, AjReportDO report) {
        validateExcelReport(reportCode, report);
        // 打开设计器后，报表被删除并同编码重建；没带编号的（升级前打开的页面）同样拒绝，刷新后即带上
        if (ObjUtil.notEqual(report.getId(), reportId)) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return report;
    }

    /**
     * 报表目录里必须存在该编码，类型是 Excel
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
     * 校验保存的内容是 Univer 工作簿快照，见 {@link #parseSnapshot(String)}
     */
    private static void validateContent(String content) {
        parseSnapshot(content);
    }

    /**
     * 内容必须是带格式版本标记的 Univer 工作簿快照，见类注释的差异 11
     */
    private static JSONObject parseSnapshot(String content) {
        try {
            return AjUniverSnapshotUtil.parse(content);
        } catch (IllegalArgumentException ex) {
            throw exception(AJ_EXCEL_JSON_INVALID);
        }
    }

    /**
     * 库里保存的快照读成内部模型的工作表数组，供展开、重算、导出使用
     */
    private static List<JSONObject> readSheets(String content) {
        return AjUniverSnapshotReader.read(parseSnapshot(content));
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
            // 1. 顶层必须是对象；JSON 的 null 按没有参数处理。同 fastjson 1.x API 的宽松解析，键可以不带引号、可以用单引号
            Object parsed = JSON.parse(setParam, JSONReader.Feature.AllowUnQuotedFieldNames);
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
