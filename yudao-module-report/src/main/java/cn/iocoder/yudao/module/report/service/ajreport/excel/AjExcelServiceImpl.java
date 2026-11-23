package cn.iocoder.yudao.module.report.service.ajreport.excel;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetExpander;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsExportUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjXlsPdfWriter;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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

// TODO @AI：思考下，哪些可以放到 controller，感觉目前有点冗余啊；
/**
 * AJ Excel 报表 Service 实现类，移植自 AJ-Report 的 ReportExcelServiceImpl
 *
 * 与源的差异：
 * 1. 保存：POST 新增、PUT 更新合并为按 reportCode 新增或更新；保存前校验报表目录里存在该编码且类型是 Excel；
 *    set_codes ≤ 255、set_param ≤ 1024、content（源 json_str）≤ 65535 字节（text 列上限）超限拒绝，不截断；content 必须是工作表数组；TODO @AI：是不是去掉这条，不重要？！
 * 2. 预览、导出：数据集编码与工作簿以库里保存的为准（源的预览也是用库里的覆盖请求体，导出也只取库里的工作簿）；
 *    请求体只取 setParam，为空时用库里保存的 setParam（源的导出在为空时不带参数，这里与预览保持一致）；
 *    导出不再使用前端上传的 rowDatas，PDF 的样式取自服务端展开后的工作簿 TODO @AI：这个调整，差异大么？？？
 * 3. 导出 PDF 用 PDFBox，只转第一个工作表，见 {@link AjXlsPdfWriter}；Excel 导出的文件名是 {reportCode}.xlsx，同源  TODO @AI：这个调整，差异大么？？？
 * 4. 预览的 total 为本次用到的各数据集的数据行数之和（源没有设置）  TODO @AI：这个调整，差异大么？？？
 * 5. 分享用的三个内部方法：数据集只取库里保存的 set_codes 里登记过的，模板里引用其他数据集的占位符不展开  TODO @AI：这个调整，差异大么？？？
 * 6. 保存带版本号做乐观锁（源不校验）；保存时锁定报表行，保证一个报表编码只有一条未删除的 Excel 内容 TODO @AI：是不是去掉折行。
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
    static final String EXPORT_TYPE_PDF = "gaea_template_pdf";

    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。
    static final int REPORT_CODE_MAX_LENGTH = 50;
    static final int SET_CODES_MAX_LENGTH = 255;
    static final int SET_PARAM_MAX_LENGTH = 1024;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）
    /**
     * 预览、导出请求里的 setParam 长度上限（访问者可以改参数值，比保存时宽松）
     */
    static final int REQUEST_SET_PARAM_MAX_LENGTH = 8192;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）
    /**
     * MySQL text 列上限：65535 字节
     */
    static final int CONTENT_MAX_BYTES = 65535;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）
    /**
     * 展开后的单元格数上限
     */
    static final int MAX_CELLS = 500_000;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）
    /**
     * 导出 PDF 的单元格数上限
     */
    static final int PDF_MAX_CELLS = 100_000;

    // TODO @AI：spring 有这个枚举值，可以复用么？
    private static final String CONTENT_TYPE_BINARY = "application/octet-stream";

    @Resource
    private AjExcelMapper excelMapper;
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private AjReportProperties properties;

    /**
     * 系统中文字体探测，可替换（测试用）
     */
    // TODO @AI：hutool 有可以替代的么？
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    public void setFontFinder(AjPdfSystemFontFinder fontFinder) {
        this.fontFinder = fontFinder;
    }

    // TODO @AI：方法内注释；
    // TODO @AI：这个为什么不 controller 组装，service 只提供原子的返回噢？其它类似的，是不是也调整下？让 service 更轻；
    @Override
    public AjExcelRespVO getExcel(String reportCode) {
        if (StrUtil.isBlank(reportCode)) {
            return null;
        }
        AjExcelDO excel = excelMapper.selectByReportCode(reportCode);
        if (excel == null) {
            return null;
        }
        AjExcelRespVO respVO = toRespVO(excel);
        AjReportDO report = reportMapper.selectByCode(reportCode);
        if (report != null) {
            respVO.setReportName(report.getName()).setReportType(report.getType());
        }
        return respVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_EXCEL_TYPE, subType = AJ_EXCEL_SAVE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_EXCEL_SAVE_SUCCESS)
    public Integer saveExcel(AjExcelReqVO reqVO) {
        // 1.1 校验报表编码，记录操作日志上下文
        String reportCode = validateReportCode(reqVO.getReportCode());
        // TODO @AI：先查询出来，LogRecordContext.putVariable("report" 放到尾部；
        LogRecordContext.putVariable("report", reportMapper.selectByCode(reportCode));
        // 1.2 校验长度
        validateSaveLength(reqVO);
        // 1.3 校验报表存在且是 Excel：锁定报表行，同一报表的保存串行执行，没有唯一索引也只会有一条未删除的 Excel 内容
        validateExcelReport(reportCode, reportMapper.selectOneForUpdate(AjReportDO::getCode, reportCode));
        // 1.4 校验内容、查询参数
        validateContent(reqVO.getContent());
        if (StrUtil.isNotBlank(reqVO.getSetParam())) {
            parseSetParam(reqVO.getSetParam());
        }

        // 2.1 首次保存：插入 Excel 内容
        // TODO @AI：感觉这个逻辑写的会不会有点复杂？要不还是分成 create 和 update？先讨论下；如果 aj 也是分开，感觉分开 会好点？
        AjExcelDO exists = excelMapper.selectByReportCode(reportCode);
        Integer version = reqVO.getVersion();
        if (exists == null) {
            if (version != null) { // 打开设计器后，原内容被删除（如报表删除后同编码重建）
                throw exception(AJ_DATA_VERSION_CONFLICT);
            }
            AjExcelDO excel = new AjExcelDO().setReportCode(reportCode).setSetCodes(reqVO.getSetCodes())
                    .setSetParam(reqVO.getSetParam()).setContent(reqVO.getContent());
            excelMapper.insert(excel);
            return excelMapper.selectById(excel.getId()).getVersion();
        }
        // 2.2 再次保存：更新 Excel 内容
        if (version == null) { // 打开设计器时还没有内容，期间已被别人首次保存
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        // 带乐观锁，版本号不一致时不更新；null 的字段不更新（同源 PUT）
        AjExcelDO updateObj = new AjExcelDO().setSetCodes(reqVO.getSetCodes()).setSetParam(reqVO.getSetParam())
                .setContent(reqVO.getContent()).setId(exists.getId()).setVersion(version);
        if (excelMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return excelMapper.selectById(exists.getId()).getVersion();
    }

    @Override
    public AjExcelRespVO previewExcel(AjExcelReqVO reqVO) {
        return toPreviewRespVO(expand(reqVO.getReportCode(), reqVO.getSetParam(), false));
    }

    @Override
    @LogRecord(type = AJ_EXCEL_TYPE, subType = AJ_EXCEL_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_EXCEL_EXPORT_SUCCESS)
    public AjExcelExportBO exportExcel(AjExcelReqVO reqVO) {
        LogRecordContext.putVariable("report", reportMapper.selectByCode(reqVO.getReportCode()));
        return export(reqVO.getReportCode(), reqVO.getSetParam(), reqVO.getExportType(), false);
    }

    // TODO @AI：只返回？controller 自己决定怎么处理值，是不是更好噢？其它类似也是i；
    @Override
    public AjExcelRespVO getExcelForShare(String reportCode) {
        AjExcelRespVO respVO = getExcel(reportCode);
        if (respVO != null) { // 不对匿名访问者暴露内部字段
            respVO.setId(null).setVersion(null).setCreateTime(null).setUpdateTime(null);
        }
        return respVO;
    }

    @Override
    public AjExcelRespVO previewExcelForShare(String reportCode, String setParam) {
        // TODO @AI：expand(reportCode, setParam, true)  先变量哈；
        return toPreviewRespVO(expand(reportCode, setParam, true));
    }

    @Override
    public AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType) {
        return export(reportCode, setParam, exportType, true);
    }

    // TODO @AI：是否必要，可以去掉么？或者 controller 翻译呢？
    /**
     * 展开后的报表
     */
    // TODO @AI：lombok
    private static final class Expanded {

        private AjExcelDO excel;
        private AjReportDO report;
        private List<JSONObject> sheets;
        private String setParam;
        private long total;

    }

    /**
     * 读取库里保存的工作簿，把数据集数据展开进去
     *
     * @param forShare 是否匿名分享：是则数据集只取 set_codes 里登记过的
     */
    // TODO @AI：可以放到 controller 么？
    private Expanded expand(String reportCode, String requestSetParam, boolean forShare) {
        // 1. 校验报表、内容存在，查询参数不超长
        reportCode = validateReportCode(reportCode);
        AjReportDO report = validateExcelReport(reportCode);
        AjExcelDO excel = excelMapper.selectByReportCode(reportCode);
        if (excel == null || StrUtil.isBlank(excel.getContent())) {
            throw exception(AJ_EXCEL_CONTENT_NOT_EXISTS);
        }
        if (requestSetParam != null && requestSetParam.length() > REQUEST_SET_PARAM_MAX_LENGTH) {
            throw exception(AJ_PARAM_TOO_LONG, "查询参数 setParam", REQUEST_SET_PARAM_MAX_LENGTH);
        }

        // 2.1 解析查询参数、工作簿：请求带了查询参数就用请求的，否则用库里保存的（同源）
        String setParamText = StrUtil.isNotBlank(requestSetParam) ? requestSetParam : excel.getSetParam();
        JSONObject setParam = parseSetParam(setParamText);
        List<JSONObject> sheets = parseSheets(excel.getContent());

        // 2.2 展开数据集数据
        Predicate<String> filter = null;
        if (forShare) {
            Set<String> allowed = parseSetCodes(excel.getSetCodes());
            filter = allowed::contains;
        }
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, setParam, filter, MAX_CELLS);
        expander.expand(sheets);

        // 3. 组装展开结果
        // TODO @AI：链式调用；
        Expanded expanded = new Expanded();
        expanded.excel = excel;
        expanded.report = report;
        expanded.sheets = sheets;
        expanded.setParam = setParam == null ? "{}" : setParamText;
        expanded.total = expander.getTotal();
        return expanded;
    }

    // TODO @AI：buildXXX？可以放到 controller 么？
    private AjExcelRespVO toPreviewRespVO(Expanded expanded) {
        AjExcelRespVO respVO = toRespVO(expanded.excel);
        respVO.setReportName(expanded.report.getName()).setReportType(expanded.report.getType());
        respVO.setSetParam(expanded.setParam);
        // fastjson $ref 循环引用：合并信息与单元格共用同一个对象
        respVO.setContent(JSON.toJSONString(expanded.sheets, SerializerFeature.DisableCircularReferenceDetect));
        respVO.setTotal(expanded.total);
        return respVO;
    }

    // TODO @AI：notequals？
    // TODO @AI：方法注释、方法内注释噢；
    private AjExcelExportBO export(String reportCode, String requestSetParam, String exportType, boolean forShare) {
        if (!EXPORT_TYPE_EXCEL.equals(exportType) && !EXPORT_TYPE_PDF.equals(exportType)) {
            throw exception(AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
        Expanded expanded = expand(reportCode, requestSetParam, forShare);
        String fileName = expanded.excel.getReportCode();
        try {
            if (EXPORT_TYPE_EXCEL.equals(exportType)) {
                return new AjExcelExportBO(fileName + ".xlsx", AjXlsExportUtil.toXlsxBytes(expanded.sheets),
                        CONTENT_TYPE_BINARY);
            }
            try (XSSFWorkbook workbook = AjXlsExportUtil.buildWorkbook(expanded.sheets, HorizontalAlignment.GENERAL)) {
                byte[] pdf = AjXlsPdfWriter.write(workbook, properties.getExcel().getPdfFontPath(), fontFinder,
                        PDF_MAX_CELLS);
                return new AjExcelExportBO(fileName + ".pdf", pdf, CONTENT_TYPE_BINARY);
            }
        } catch (IOException | RuntimeException ex) {
            // TODO @AI：不用“cn.iocoder.yudao.framework.common.exception.”把。
            if (ex instanceof cn.iocoder.yudao.framework.common.exception.ServiceException) {
                throw (cn.iocoder.yudao.framework.common.exception.ServiceException) ex;
            }
            throw exception(AJ_EXCEL_EXPORT_FAILED, ex.getMessage());
        }
    }

    // TODO @AI：vo 校验？
    private String validateReportCode(String reportCode) {
        if (StrUtil.isBlank(reportCode)) {
            throw exception(AJ_PARAM_REQUIRED, "报表编码");
        }
        if (reportCode.length() > REPORT_CODE_MAX_LENGTH) {
            throw exception(AJ_PARAM_TOO_LONG, "报表编码", REPORT_CODE_MAX_LENGTH);
        }
        return reportCode;
    }

    // TODO @AI：vo 校验？
    private void validateSaveLength(AjExcelReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getContent())) {
            throw exception(AJ_PARAM_REQUIRED, "报表内容");
        }
        if (reqVO.getSetCodes() != null && reqVO.getSetCodes().length() > SET_CODES_MAX_LENGTH) {
            throw exception(AJ_PARAM_TOO_LONG, "数据集编码", SET_CODES_MAX_LENGTH);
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
    private AjReportDO validateExcelReport(String reportCode) {
        // TODO @AI：reportMapper.selectByCode(reportCode) 变量；
        return validateExcelReport(reportCode, reportMapper.selectByCode(reportCode));
    }

    private static AjReportDO validateExcelReport(String reportCode, AjReportDO report) {
        if (report == null) {
            throw exception(AJ_EXCEL_REPORT_NOT_EXISTS);
        }
        // TODO @AI：notequals；
        if (!AjReportTypeEnum.EXCEL.getType().equals(report.getType())) {
            throw exception(AJ_EXCEL_REPORT_TYPE_INVALID, reportCode);
        }
        return report;
    }

    // TODO @AI：方法注释；
    private void validateContent(String content) {
        parseSheets(content);
    }

    /**
     * 工作簿 JSON 必须是工作表（对象）的数组
     */
    // TODO @AI：方法内注释；
    private List<JSONObject> parseSheets(String content) {
        try {
            Object parsed = JSON.parse(content);
            if (!(parsed instanceof List)) {
                throw exception(AJ_EXCEL_JSON_INVALID);
            }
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
    // TODO @AI：方法内注释；
    private JSONObject parseSetParam(String setParam) {
        if (StrUtil.isBlank(setParam)) {
            return null;
        }
        try {
            Object parsed = JSON.parse(setParam);
            if (parsed == null) {
                return null;
            }
            if (!(parsed instanceof Map)) {
                throw exception(AJ_EXCEL_SET_PARAM_INVALID, "不是 JSON 对象");
            }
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

    // TODO @AI：方法内注释；方法注释；
    private Set<String> parseSetCodes(String setCodes) {
        Set<String> result = new HashSet<>();
        if (StrUtil.isNotBlank(setCodes)) {
            for (String code : setCodes.split("\\|")) {
                if (StrUtil.isNotBlank(code)) {
                    result.add(code.trim());
                }
            }
        }
        return result;
    }

    // TODO @AI：buildXXX；
    private AjExcelRespVO toRespVO(AjExcelDO excel) {
        AjExcelRespVO respVO = new AjExcelRespVO();
        respVO.setId(excel.getId()).setReportCode(excel.getReportCode()).setSetCodes(excel.getSetCodes())
                .setSetParam(excel.getSetParam()).setContent(excel.getContent())
                .setVersion(excel.getVersion()).setCreateTime(excel.getCreateTime()).setUpdateTime(excel.getUpdateTime());
        return respVO;
    }

}
