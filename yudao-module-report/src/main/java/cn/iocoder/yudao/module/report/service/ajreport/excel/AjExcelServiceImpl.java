package cn.iocoder.yudao.module.report.service.ajreport.excel;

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
    static final String EXPORT_TYPE_PDF = "gaea_template_pdf";

    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。DONE：报表编码、数据集编码的长度改由 AjExcelReqVO 的 @Size 校验，去掉这两个常量；
    // 查询参数保留：同一个 VO 字段在预览、导出时上限 8192（VO 校验），保存时受 set_param 列长度 1024 限制，只能在保存时校验
    /**
     * 保存时查询参数的长度上限：set_param 列长度
     */
    static final int SET_PARAM_MAX_LENGTH = 1024;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）DONE：去掉，预览、导出的查询参数长度由
    // AjExcelReqVO、AjShareExcelReqVO 的 @Size(max = 8192) 校验。源没有这个限制
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）CANCEL：保留。@Size 按字符数，这里按 UTF-8 字节数比对 MySQL text 列上限，
    // 中文内容按字符数校验会放过超限的内容，落库时才报通用错误。源没有校验
    /**
     * MySQL text 列上限：65535 字节
     */
    static final int CONTENT_MAX_BYTES = 65535;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）CANCEL：保留。这是展开后的资源上限，请求里没有对应字段，validator 管不到；
    // 源没有上限，数据集行数多时会把整个工作簿展开在内存里
    /**
     * 展开后的单元格数上限
     */
    static final int MAX_CELLS = 500_000;
    // TODO @AI：可以去掉么？validator 校验就好了；没必要过度校验呀。（ajreport 有么）CANCEL：保留，理由同上，限制的是 PDF 渲染的单元格数
    /**
     * 导出 PDF 的单元格数上限
     */
    static final int PDF_MAX_CELLS = 100_000;

    // TODO @AI：spring 有这个枚举值，可以复用么？DONE：改用 MediaType.APPLICATION_OCTET_STREAM_VALUE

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
    // TODO @AI：hutool 有可以替代的么？CANCEL：没有。hutool 的 FontUtil 只按文件或名称创建 AWT 字体，不会在系统字体目录里找 PDFBox 可嵌入的中文字体
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    public void setFontFinder(AjPdfSystemFontFinder fontFinder) {
        this.fontFinder = fontFinder;
    }

    // TODO @AI：方法内注释；DONE：只剩查询，无需步骤注释
    // TODO @AI：这个为什么不 controller 组装，service 只提供原子的返回噢？其它类似的，是不是也调整下？让 service 更轻；DONE：只返回 DO，
    // 报表名称、类型由 Controller 组装；匿名访问的详情也改在 Controller 去掉内部字段。预览、导出的结果依赖展开过程，仍由 Service 组装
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
        // TODO @AI：感觉这个逻辑写的会不会有点复杂？要不还是分成 create 和 update？先讨论下；如果 aj 也是分开，感觉分开 会好点？
        // 待人工：AJ 的 Excel 是分开的（GaeaBaseController 的 POST 新增、PUT 更新）。这里已拆成 createExcel、updateExcel 两个方法；
        // 接口仍是一个按 reportCode 保存，拆成两个接口要同时改前端设计器的保存逻辑，请确认后再改
        AjExcelDO exists = excelMapper.selectByReportCode(reportCode);
        Long id = exists == null ? createExcel(reportCode, reqVO) : updateExcel(exists, reqVO);

        // 3. 记录操作日志上下文
        // TODO @AI：先查询出来，LogRecordContext.putVariable("report" 放到尾部；DONE：用 1.2 锁定时查到的报表，放到尾部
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

    // TODO @AI：只返回？controller 自己决定怎么处理值，是不是更好噢？其它类似也是i；DONE：删除 getExcelForShare，
    // 匿名访问的 Controller 调 getExcel 后自己去掉编号、版本号、审计时间

    @Override
    public AjExcelRespVO previewExcelForShare(String reportCode, String setParam) {
        // TODO @AI：expand(reportCode, setParam, true)  先变量哈；DONE
        Expanded expanded = expand(reportCode, setParam, true);
        return buildPreviewRespVO(expanded);
    }

    @Override
    public AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType) {
        validateExportType(exportType);
        return export(expand(reportCode, setParam, true), exportType);
    }

    // TODO @AI：是否必要，可以去掉么？或者 controller 翻译呢？CANCEL：保留为私有结果。预览要拼成 RespVO，导出要写成文件，
    // 两边都用展开后的工作簿和报表，Controller 拿不到展开过程；不对外暴露，避免多一个公开的 BO
    // TODO @AI：lombok DONE：@Getter、@AllArgsConstructor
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
     * @param forShare 是否匿名分享：是则数据集只取 set_codes 里登记过的
     */
    // TODO @AI：可以放到 controller 么？CANCEL：不放。展开要调用数据集取数并套用匿名分享的数据集范围，是业务逻辑，预览、导出、分享共用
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

        // 2.2 展开数据集数据：匿名分享只允许 set_codes 里登记过的数据集
        Predicate<String> filter = forShare ? parseSetCodes(excel.getSetCodes())::contains : null;
        AjExcelSheetExpander expander = new AjExcelSheetExpander(dataSetService, setParam, filter, MAX_CELLS);
        expander.expand(sheets);

        // 3. 组装展开结果
        // TODO @AI：链式调用；DONE：改为构造方法
        return new Expanded(excel, report, sheets, setParam == null ? "{}" : setParamText, expander.getTotal());
    }

    // TODO @AI：buildXXX？可以放到 controller 么？DONE：改名 buildPreviewRespVO；不放 Controller，理由同 Expanded
    private static AjExcelRespVO buildPreviewRespVO(Expanded expanded) {
        return BeanUtils.toBean(expanded.getExcel(), AjExcelRespVO.class, respVO -> respVO
                .setReportName(expanded.getReport().getName()).setReportType(expanded.getReport().getType())
                .setSetParam(expanded.getSetParam())
                // fastjson $ref 循环引用：合并信息与单元格共用同一个对象
                .setContent(JSON.toJSONString(expanded.getSheets(), SerializerFeature.DisableCircularReferenceDetect))
                .setTotal(expanded.getTotal()));
    }

    // TODO @AI：notequals？DONE：导出类型校验抽成 validateExportType，用 ObjectUtils.equalsAny
    // TODO @AI：方法注释、方法内注释噢；DONE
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
            // 1. Excel：直接把工作簿写成 xlsx
            if (EXPORT_TYPE_EXCEL.equals(exportType)) {
                return new AjExcelExportBO(fileName + ".xlsx", AjXlsExportUtil.toXlsxBytes(expanded.getSheets()),
                        MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
            // 2. PDF：先生成 POI 工作簿，再按第一个工作表渲染
            try (XSSFWorkbook workbook = AjXlsExportUtil.buildWorkbook(expanded.getSheets(), HorizontalAlignment.GENERAL)) {
                byte[] pdf = AjXlsPdfWriter.write(workbook, properties.getExcel().getPdfFontPath(), fontFinder,
                        PDF_MAX_CELLS);
                return new AjExcelExportBO(fileName + ".pdf", pdf, MediaType.APPLICATION_OCTET_STREAM_VALUE);
            }
        // TODO @AI：不用“cn.iocoder.yudao.framework.common.exception.”把。DONE：单独 catch ServiceException 原样抛出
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

    // TODO @AI：vo 校验？DONE：报表编码的非空、长度改由 AjExcelReqVO 的 @NotBlank、@Size 校验，删除 validateReportCode

    // TODO @AI：vo 校验？DONE：数据集编码长度移到 VO；内容非空只对保存有效（同一个 VO 的预览、导出不带内容），内容字节数、查询参数 1024 的理由见常量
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

    // TODO @AI：reportMapper.selectByCode(reportCode) 变量；DONE：调用方直接传入报表，去掉只做转发的重载
    /**
     * 报表目录里必须存在该编码，且类型是 Excel
     */
    private static AjReportDO validateExcelReport(String reportCode, AjReportDO report) {
        if (report == null) {
            throw exception(AJ_EXCEL_REPORT_NOT_EXISTS);
        }
        // TODO @AI：notequals；DONE
        if (ObjUtil.notEqual(AjReportTypeEnum.EXCEL.getType(), report.getType())) {
            throw exception(AJ_EXCEL_REPORT_TYPE_INVALID, reportCode);
        }
        return report;
    }

    // TODO @AI：方法注释；DONE
    /**
     * 校验工作簿 JSON 是工作表的数组，见 {@link #parseSheets(String)}
     */
    private static void validateContent(String content) {
        parseSheets(content);
    }

    /**
     * 工作簿 JSON 必须是工作表（对象）的数组
     */
    // TODO @AI：方法内注释；DONE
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
    // TODO @AI：方法内注释；DONE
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

    // TODO @AI：方法内注释；方法注释；DONE：补了注释；不改用 StrUtil.splitTrim，它会连全角空格、NBSP 一起去掉，匿名分享按编码精确匹配会对不上
    /**
     * 解析以竖线分隔的数据集编码，如 set_a|set_b
     *
     * @return 数据集编码；为 null 或空白时返回空集合
     */
    private static Set<String> parseSetCodes(String setCodes) {
        Set<String> result = new HashSet<>();
        if (StrUtil.isBlank(setCodes)) {
            return result;
        }
        for (String code : setCodes.split("\\|")) {
            // 跳过空段；只用 String.trim() 去掉半角空白，编码里的全角空格、NBSP 保留，与保存的数据集编码精确匹配
            if (StrUtil.isNotBlank(code)) {
                result.add(code.trim());
            }
        }
        return result;
    }

    // TODO @AI：buildXXX；DONE：toRespVO 删除，改用 BeanUtils.toBean（预览见 buildPreviewRespVO，详情在 Controller 组装）

}
