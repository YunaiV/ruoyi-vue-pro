package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.compress.ZipWriter;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.lang.mutable.MutableLong;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardExportTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardFitModeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardImageWidgetEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardTimeLineEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardZipUtils.ZipContent;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_CREATE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_QUERY;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_SCRIPT;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardZipUtils.*;

/**
 * AJ 大屏 Service 实现类，移植自 AJ-Report 的 ReportDashboardServiceImpl
 *
 * 图表取数同源：直接返回补全时间轴后的数据。源按图表类型取策略的调用是注释掉的，4 个策略也都原样返回数据，
 * 所以不移植图表策略，由前端按图表类型整形
 *
 * 与 AJ 原版的差异：
 * 1. 保存、导入、导出前校验报表存在且类型是大屏
 *    为什么不对齐？源保存时不查报表，任意编码（包括不存在的、Excel 报表的）都能写入大屏数据
 * 2. 时间轴补全：数据为空、起止时间不合法、起点晚于终点时原样返回数据；
 *    匿名分享补全的点数超过 {@link #SHARE_MAX_TIMELINE_POINTS} 时原样返回数据，管理后台不限制，同源；
 *    分钟颗粒度（源没有）管理后台也按该上限
 *    为什么不对齐？源取 data.get(0) 时数据为空抛下标越界，时间解析失败得到 null 后抛空指针；先加一步再比较终点，
 *    起点晚于终点、或起止在同一天（月、年）时永远比不到终点，死循环直到内存溢出。这里先比较再加；
 *    匿名分享的起止时间、颗粒度来自访问者，点数上限是公开链接的资源保护
 * 3. 导出：ZIP 里的 dashboard.json 就是库里的设计内容 {dashboard, widgets}（扩展字段原样保留，不补报表编号、编码、版本号、时间），
 *    不兼容 AJ-Report 的文件结构；图片只读取属于宿主文件服务的地址，dashboard.json 里这类图片地址改写为 image/&lt;编号&gt;；
 *    导出方式见 {@link AjDashboardExportTypeEnum}：0 组件改为静态数据，1 原样，2 是完整包，附带数据集定义 dataset.json，需要数据集查询权限，
 *    其他取值拒绝；下载次数同步加一，导出失败不计数
 *    为什么不对齐？宿主文件服务的地址不带源那样的文件编号，改写后导入时按编号找到 ZIP 里的图片。
 *    dataset.json 是本项目加的，换环境导入后组件仍能取数；它带 SQL、脚本，所以单独一档并要求权限。
 *    源对 0 以外的取值都按 1 处理，这里避免误传的值导出完整包；源的下载次数是异步累加
 * 4. 导入：只接受本项目导出的 ZIP，dashboard.json 必须是设计内容的结构（dashboard 对象、widgets 组件对象数组），原样作为设计内容保存；
 *    限制条目数和大小、拒绝路径穿越、校验文件类型；图片地址是 image/&lt;编号&gt; 且 ZIP 里有该图片时，重新上传宿主文件服务；
 *    带数据集定义时校验导入人的权限
 *    为什么不对齐？源按条目名直接解压到磁盘，没有条目数、大小、路径校验，有 ZIP 炸弹和路径穿越风险；
 *    宿主没有源的文件表，图片要重新上传；数据集定义里有 SQL、脚本，导入等同新建数据集，所以要求数据集的新建权限，含脚本时还要脚本权限
 * 5. 设计器保存带报表版本号做乐观锁（与修改基本信息共用一个版本号），并核对打开时的报表编号；
 *    设计器生成的 {dashboard, widgets} JSON 原样存在报表行里（源分主表、组件表），后端只从组件读出关联的数据集，保存是一次原子更新
 *    为什么不对齐？源不校验版本号，并发保存会互相覆盖
 * 6. 表格组件分页取数（上游跟进 UP-F23，源没有）：数据源分页并返回真实总数，不补全时间轴，见 {@link #getChartDataPage}
 *    为什么不对齐？源的表格一次取回全部行，数据量大时请求慢、前端渲染卡顿
 * 7. 大屏适配方式 fitMode（源没有，对标 DataReport 的 screenMode）：设计内容里大屏的普通字段，由设计器显式保存（后端不校验、不兜底），
 *    原样回读，随设计内容一起 ZIP 导出导入，取值见 {@link AjDashboardFitModeEnum}
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjDashboardServiceImpl implements AjDashboardService {

    /**
     * 匿名分享时间轴最多补全的点数，超过时原样返回数据；管理后台不限制，同源
     *
     * 匿名分享的起止时间、颗粒度来自访问者，保留上限作为公开链接的资源保护
     * 分钟颗粒度（源没有）点数是按小时的 60 倍，管理后台也按这个上限，见 buildTimeLine
     */
    static final int SHARE_MAX_TIMELINE_POINTS = 10000;
    /**
     * 表格组件的图表类型，同前端组件编码；只有它可以分页取数
     */
    private static final String TABLE_CHART_TYPE = "widget-table";
    /**
     * 时间轴起止时间的格式：严格解析，2024-02-30 这类不存在的日期视为不合法，不自动修正
     */
    private static final DateTimeFormatter TIME_LINE_RANGE_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);

    /**
     * 设计内容里的大屏属性字段名
     */
    private static final String KEY_DASHBOARD = "dashboard";
    /**
     * 设计内容里的组件数组字段名
     */
    private static final String KEY_WIDGETS = "widgets";
    /**
     * 组件里的类型、值字段名
     */
    private static final String KEY_TYPE = "type";
    private static final String KEY_VALUE = "value";
    /**
     * 组件值里的渲染属性、数据属性字段名
     */
    private static final String KEY_SETUP = "setup";
    private static final String KEY_DATA = "data";
    /**
     * 大屏属性里的背景图字段名
     */
    private static final String KEY_BACKGROUND_IMAGE_URL = "backgroundImageUrl";

    /**
     * 组件里的数据集编号字段名
     */
    private static final String KEY_SET_CODE = "setCode";
    /**
     * 组件里的数据类型字段名
     */
    private static final String KEY_DATA_TYPE = "dataType";
    /**
     * 组件的静态数据类型值
     */
    private static final String STATIC_DATA = "staticData";

    /**
     * 导出 JSON 里图片地址的前缀：图片打进 ZIP 的 image 目录，地址改写为 image/&lt;图片编号&gt;，导入时按编号找到图片重新上传
     */
    private static final String IMAGE_URL_PREFIX = IMAGE_DIR + "/";

    /**
     * dataset.json 的读取器：独立于宿主 Web 的 ObjectMapper，不做 XSS 等请求字符串清理，SQL、脚本等文本逐字保留；
     * 类型严格：不做字符串与数字、布尔之间的转换，小数不截断成整数，末尾不能有多余内容
     */
    private static final ObjectReader DATA_SET_JSON_READER = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build().readerFor(new TypeReference<List<AjDataSetDefinitionBO>>() {});

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Resource
    private FileApi fileApi;

    @Override
    public AjDashboardDesignRespVO getDashboardDesign(String reportCode) {
        // 登录入口：按编码和大屏类型一次取含内容的报表；不存在、不是大屏时返回空对象（没有报表编号，设计器据此不允许保存）
        AjReportDO report = reportService.getReportWithContentByCode(reportCode, AjReportTypeEnum.SCREEN.getType());
        if (report == null) {
            return new AjDashboardDesignRespVO();
        }
        // 校验状态、可见范围
        reportService.validateReportViewable(report);
        return buildDesignResp(report);
    }

    @Override
    public AjDashboardDesignRespVO getDashboardForShare(Long reportId) {
        AjReportDO report = reportService.getReportWithContent(reportId, AjReportTypeEnum.SCREEN.getType());
        return report == null ? new AjDashboardDesignRespVO() : buildDesignResp(report);
    }

    /**
     * 按编码取大屏报表的元数据，并校验存在且是大屏：保存、导入只用元数据，不读内容
     */
    private AjReportDO getDashboardMeta(String reportCode) {
        AjReportDO report = reportService.getReportByCode(reportCode);
        validateDashboardReport(report, reportCode);
        return report;
    }

    /**
     * 把报表行拼成设计详情：报表编号、编码、版本号取报表行（还没保存过设计时也有）；content 原样返回库里的 {dashboard, widgets}，
     * 还没保存过设计时为空，由前端统一解析（dashboardContent.ts）
     *
     * content 是设计器保存的原文（导入时是文件里的 {dashboard, widgets}，复制报表原样复制），设计者选择随分享公开的快照
     */
    private static AjDashboardDesignRespVO buildDesignResp(AjReportDO report) {
        return new AjDashboardDesignRespVO().setReportId(report.getId()).setReportCode(report.getCode())
                .setVersion(report.getVersion()).setContent(report.getContent());
    }

    /**
     * 解析报表行里保存的设计内容 {dashboard, widgets}：导出时它就是 ZIP 里的 dashboard.json
     *
     * 设计内容由设计器原样保存、不校验字段：结构不对（见 {@link #isDashboardContent(JSONObject)}）时读不出，同未设计
     *
     * @return 设计内容；还没保存过设计、或读不出时返回 null
     */
    private static JSONObject parseContent(AjReportDO report) {
        if (StrUtil.isBlank(report.getContent())) {
            return null;
        }
        try {
            JSONObject root = JSON.parseObject(report.getContent());
            return isDashboardContent(root) ? root : null;
        } catch (JSONException ex) {
            return null;
        }
    }

    /**
     * 是否设计内容的结构：dashboard 是对象，widgets 是数组且每个组件是对象；其他字段不看，ZIP 导入导出只依赖这些
     */
    private static boolean isDashboardContent(JSONObject root) {
        if (root == null || !(root.get(KEY_DASHBOARD) instanceof JSONObject)) {
            return false;
        }
        Object widgets = root.get(KEY_WIDGETS);
        return widgets instanceof JSONArray
                && ((JSONArray) widgets).stream().allMatch(widget -> widget instanceof JSONObject);
    }

    /**
     * 取对象里的子对象：设计内容不校验字段，组件值等可能是任意 JSON，不是对象时返回 null
     */
    private static JSONObject getObject(JSONObject parent, String key) {
        Object value = parent == null ? null : parent.get(key);
        return value instanceof JSONObject ? (JSONObject) value : null;
    }

    /**
     * 设计内容序列化：值为 null 的键也写出，内容原样往返
     */
    private static String toJsonString(JSONObject content) {
        return JSON.toJSONString(content, JSONWriter.Feature.WriteMapNullValue);
    }

    @Override
    @LogRecord(type = AJ_DASHBOARD_TYPE, subType = AJ_DASHBOARD_SAVE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DASHBOARD_SAVE_SUCCESS)
    public Integer designDashboard(AjDashboardDesignReqVO reqVO) {
        // 1. 校验报表存在且是大屏、编号与设计器打开时的一致、当前用户在可见范围内：只读元数据
        AjReportDO report = getDashboardMeta(reqVO.getReportCode());
        if (ObjUtil.notEqual(report.getId(), reqVO.getReportId())) { // 打开设计器后，报表被删除并同编码重建：旧页面带的是旧报表的编号
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        reportService.validateReportReadable(report);

        // 2. 保存：设计内容原样写入；版本号取请求里的，与库里不一致时不保存
        Integer newVersion = saveDashboard(report, reqVO.getContent(), reqVO.getVersion());

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return newVersion;
    }

    /**
     * 保存大屏：设计内容 {dashboard, widgets} 原样写入报表行的 content，一次原子更新；数据集登记由组件推导
     *
     * 内容由设计器决定（可以带自定义字段），这里只读出组件引用的数据集，不校验字段、不补缺省、不过滤。
     * 不拆成 create、update 两个接口：同 AJ-Report 的 POST /reportDashboard。设计器保存、导入都走本方法
     *
     * @param report  报表
     * @param content 设计内容 JSON 串
     * @param version 版本号：设计器保存取请求里的；导入取库里当前的（覆盖）
     * @return 保存后的版本号
     */
    private Integer saveDashboard(AjReportDO report, String content, Integer version) {
        // 1. 数据集登记：组件引用的数据集编码，按组件顺序去重
        Set<String> setCodes = extractSetCodes(content);
        // 2. 按报表编号、版本号更新
        return reportService.updateReportContent(report.getId(), AjReportTypeEnum.SCREEN.getType(), version,
                new AjReportDO().setContent(content).setSetCodes(new ArrayList<>(setCodes)));
    }

    /**
     * 取设计内容里组件引用的数据集编码，按组件顺序去重：组件在 widgets 数组里，数据集编码在组件的 value.data 里（见 {@link #extractSetCode}）；
     * 结构不是这样的组件不引用数据集
     *
     * 内容必须是 JSON 对象：数据集登记依赖能读出组件，读不出时拒绝保存
     */
    private static Set<String> extractSetCodes(String content) {
        JSONObject root;
        try {
            root = JSON.parseObject(content);
        } catch (JSONException ex) {
            throw exception(AJ_DASHBOARD_CONTENT_INVALID);
        }
        if (root == null) {
            throw exception(AJ_DASHBOARD_CONTENT_INVALID);
        }
        Object widgets = root.get(KEY_WIDGETS);
        return widgets instanceof List ? extractSetCodes((List<?>) widgets) : new LinkedHashSet<>();
    }

    /**
     * 取组件引用的数据集编码，按组件顺序去重；保存时的数据集登记、导出完整包的数据集定义共用
     */
    private static Set<String> extractSetCodes(List<?> widgets) {
        Set<String> setCodes = new LinkedHashSet<>();
        for (Object widget : widgets) {
            Object value = widget instanceof Map ? ((Map<?, ?>) widget).get(KEY_VALUE) : null;
            Object data = value instanceof Map ? ((Map<?, ?>) value).get(KEY_DATA) : null;
            String setCode = data instanceof Map ? extractSetCode((Map<?, ?>) data) : null;
            if (setCode != null) {
                setCodes.add(setCode);
            }
        }
        return setCodes;
    }

    /**
     * 校验报表存在且类型是大屏
     *
     * @param report     报表，不存在时为 null
     * @param reportCode 报表编码，用于错误提示
     */
    private static void validateDashboardReport(AjReportDO report, String reportCode) {
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(AjReportTypeEnum.SCREEN.getType(), report.getType())) {
            throw exception(AJ_DASHBOARD_REPORT_TYPE_INVALID, reportCode);
        }
    }

    @Override
    public List<Map<String, Object>> getChartDataList(AjDashboardGetDataReqVO reqVO) {
        // 登录取数：有设计权限的不限参数（设计器要预览未保存的组件）；其余只接受数据集声明的参数和分页参数
        return validateChartDataAccess(reqVO) ? getChartDataList(reqVO, 0)
                : AjShareSecurityUtils.executeWithDeclaredParams(() -> getChartDataList(reqVO, 0));
    }

    @Override
    public List<Map<String, Object>> getChartDataListForShare(AjDashboardGetDataReqVO reqVO) {
        // 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        return AjShareSecurityUtils.executeAsShare(() -> getChartDataList(reqVO, SHARE_MAX_TIMELINE_POINTS));
    }

    private List<Map<String, Object>> getChartDataList(AjDashboardGetDataReqVO reqVO, int maxPoints) {
        PageResult<JSONObject> page = dataSetService.getDataSetDataPage(reqVO.getSetCode(), reqVO.getContextData());
        List<Map<String, Object>> data = new ArrayList<>(page.getList());
        return buildTimeLine(data, reqVO, maxPoints);
    }

    @Override
    public PageResult<Map<String, Object>> getChartDataPage(AjDashboardGetDataReqVO reqVO) {
        return validateChartDataAccess(reqVO) ? getChartDataPage0(reqVO)
                : AjShareSecurityUtils.executeWithDeclaredParams(() -> getChartDataPage0(reqVO));
    }

    @Override
    public PageResult<Map<String, Object>> getChartDataPageForShare(AjDashboardGetDataReqVO reqVO) {
        // 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        return AjShareSecurityUtils.executeAsShare(() -> getChartDataPage0(reqVO));
    }

    /**
     * 校验登录取数：必须带报表编码，报表存在且是大屏，当前用户在可见范围内；
     * 没有大屏设计权限的，报表必须开启，数据集必须是该大屏已登记的
     *
     * 只在登录入口调用。匿名分享与登录共用同一个请求对象，由分享记录确定报表，不走这里
     *
     * @return 当前用户是否有大屏设计权限
     */
    private boolean validateChartDataAccess(AjDashboardGetDataReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getReportCode())) {
            throw exception(AJ_PARAM_REQUIRED, "报表编码");
        }
        AjReportDO report = reportService.getReportByCode(reqVO.getReportCode());
        validateDashboardReport(report, reqVO.getReportCode());
        boolean design = reportService.validateReportViewable(report);
        if (!design && !CollUtil.contains(report.getSetCodes(), reqVO.getSetCode())) {
            throw exception(AJ_DASHBOARD_DATA_SET_NOT_ALLOWED);
        }
        return design;
    }

    private PageResult<Map<String, Object>> getChartDataPage0(AjDashboardGetDataReqVO reqVO) {
        // 1. 只有表格组件分页：其余图表要按全部数据整形、补全时间轴，只取一页会画出不完整的图
        if (ObjUtil.notEqual(TABLE_CHART_TYPE, reqVO.getChartType())) {
            throw exception(AJ_DASHBOARD_DATA_PAGE_TABLE_ONLY);
        }
        // 2. 分页取数：表格的行就是数据集的行，不补全时间轴（补出的行不在总数里）
        PageResult<JSONObject> page = dataSetService.getDataSetDataPageWithTotal(reqVO.getSetCode(), reqVO.getContextData());
        return new PageResult<>(new ArrayList<>(page.getList()), page.getTotal());
    }

    /**
     * 按时间颗粒度补全时间轴，移植自源的 buildTimeLine：区间内缺少的时间点补一行，时间字段为该时间点，其余字段为 0
     *
     * @param maxPoints 最多补全的点数，超过时原样返回数据；小于等于 0 表示不限制（分钟颗粒度除外，按 {@link #SHARE_MAX_TIMELINE_POINTS}）
     */
    List<Map<String, Object>> buildTimeLine(List<Map<String, Object>> data, AjDashboardGetDataReqVO reqVO, int maxPoints) {
        // 1.1 没有数据、图表属性、查询参数时不补全
        Map<String, Object> contextData = reqVO.getContextData();
        if (CollUtil.isEmpty(data) || CollUtil.isEmpty(reqVO.getChartProperties()) || CollUtil.isEmpty(contextData)) {
            return data;
        }
        // 1.2 时间区间：contextData 同时带 startTime、endTime 时以它为准；起止时间不合法时不补全
        LocalDateTime begin = ArrayUtil.get(reqVO.getTimes(), 0);
        LocalDateTime end = ArrayUtil.get(reqVO.getTimes(), 1);
        if (contextData.containsKey("startTime") && contextData.containsKey("endTime")) {
            begin = parseTime(StrUtil.toStringOrNull(contextData.get("startTime")));
            end = parseTime(StrUtil.toStringOrNull(contextData.get("endTime")));
        }
        if (begin == null || end == null) {
            return data;
        }
        // 1.3 时间轴字段：图表属性里第一个属性为时间颗粒度的字段；没有时不补全
        Map.Entry<String, String> timeProperty = CollUtil.findOne(reqVO.getChartProperties().entrySet(),
                entry -> AjDashboardTimeLineEnum.of(entry.getValue()) != null);
        if (timeProperty == null) {
            return data;
        }
        String field = timeProperty.getKey();
        AjDashboardTimeLineEnum timeLine = AjDashboardTimeLineEnum.of(timeProperty.getValue());
        // 分钟颗粒度：管理后台也按匿名分享的点数上限，超过时原样返回数据；时、天、月、年仍同源不限制
        if (timeLine == AjDashboardTimeLineEnum.MINUTE && maxPoints <= 0) {
            maxPoints = SHARE_MAX_TIMELINE_POINTS;
        }

        // 1.4 起点晚于终点（按颗粒度比较）时不补全：源会一直补全到内存溢出
        DateTimeFormatter dataFormatter = timeLine.getDataFormatter();
        if (begin.format(dataFormatter).compareTo(end.format(dataFormatter)) > 0) {
            return data;
        }

        // 2. 生成时间轴：从起点按颗粒度逐步加，直到展示格式与终点相同；有点数上限且超过时不补全
        DateTimeFormatter showFormatter = timeLine.getShowFormatter();
        String endShow = end.format(showFormatter);
        List<String> points = new ArrayList<>();
        points.add(begin.format(dataFormatter));
        for (LocalDateTime time = begin; !time.format(showFormatter).equals(endShow); ) {
            time = time.plus(1, timeLine.getUnit());
            points.add(time.format(dataFormatter));
            if (maxPoints > 0 && points.size() > maxPoints) {
                return data;
            }
        }

        // 3. 按时间点取数据行；数据里没有的时间点，按第一行的字段补一行
        // 分钟颗粒度：数据里的时间常带秒（数据库 datetime/timestamp），先按分钟归桶，见 groupRowsByMinute
        Map<String, List<Map<String, Object>>> minuteRows = timeLine == AjDashboardTimeLineEnum.MINUTE
                ? groupRowsByMinute(data, field) : null;
        Map<String, Object> template = data.get(0);
        List<Map<String, Object>> result = new ArrayList<>();
        for (String point : points) {
            List<Map<String, Object>> rows = minuteRows != null ? minuteRows.get(point)
                    : filterList(data, row -> Objects.equals(StrUtil.toStringOrNull(row.get(field)), point));
            if (CollUtil.isNotEmpty(rows)) {
                result.addAll(rows);
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            template.keySet().forEach(key -> row.put(key, key.equals(field) ? point : 0));
            result.add(row);
        }
        return result;
    }

    /**
     * 分钟颗粒度：数据行按时间字段所在的分钟分组，行内时间字段改为该分钟（yyyy-MM-dd HH:mm，同补的时间点），其余字段不变；
     * 同一分钟的多行都保留，按原顺序；时间认不出的行不参与（同其他颗粒度匹配不上的行）
     *
     * 时间可以是 Date（含 JDBC Timestamp）、LocalDateTime，或带秒、毫秒、ISO 格式的文本，由 hutool 的 Convert 转换（时区不换算，取字面时间）
     */
    private static Map<String, List<Map<String, Object>>> groupRowsByMinute(List<Map<String, Object>> data, String field) {
        Map<String, List<Map<String, Object>>> result = new HashMap<>();
        for (Map<String, Object> row : data) {
            LocalDateTime time = Convert.toLocalDateTime(row.get(field), null);
            if (time == null) {
                continue;
            }
            String minute = time.format(DatePattern.NORM_DATETIME_MINUTE_FORMATTER);
            Map<String, Object> copy = new LinkedHashMap<>(row);
            copy.put(field, minute);
            result.computeIfAbsent(minute, key -> new ArrayList<>()).add(copy);
        }
        return result;
    }

    /**
     * 解析时间轴的起止时间，格式 yyyy-MM-dd HH:mm:ss
     *
     * @return 时间；为空、格式不对或日期不存在时返回 null
     */
    private static LocalDateTime parseTime(String time) {
        try {
            return LocalDateTimeUtil.parse(time, TIME_LINE_RANGE_FORMATTER);
        } catch (DateTimeException ex) {
            return null;
        }
    }

    /**
     * 取组件引用的数据集编码
     *
     * 设计器保存的组件 data 结构（同 AJ-Report 前端）：{dataType, refreshTime, staticData, dynamicData: {setCode, chartProperties, contextData}}，
     * 数据集编码在 dynamicData 里；同时兼容直接放在 data 顶层的写法
     *
     * dynamicData 按 Map 读取，不要求是 JSONObject
     */
    private static String extractSetCode(Map<?, ?> data) {
        if (data == null) {
            return null;
        }
        // 优先取 dynamicData.setCode
        Object dynamicData = data.get("dynamicData");
        if (dynamicData instanceof Map) {
            Object setCode = ((Map<?, ?>) dynamicData).get(KEY_SET_CODE);
            if (setCode instanceof String && StrUtil.isNotBlank((String) setCode)) {
                return (String) setCode;
            }
        }
        // 其次取顶层的 setCode
        Object setCode = data.get(KEY_SET_CODE);
        return setCode instanceof String && StrUtil.isNotBlank((String) setCode) ? (String) setCode : null;
    }

    @Override
    @LogRecord(type = AJ_DASHBOARD_TYPE, subType = AJ_DASHBOARD_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DASHBOARD_EXPORT_SUCCESS)
    public byte[] exportDashboard(String reportCode, Integer showDataSet) {
        // 1.1 校验导出方式：先于读取任何资源；不传按 AJ-Report 默认的「包含数据集」，不认识的取值不按完整包处理
        AjDashboardExportTypeEnum exportType = showDataSet == null ? AjDashboardExportTypeEnum.DYNAMIC
                : AjDashboardExportTypeEnum.of(showDataSet);
        if (exportType == null) {
            throw exception(AJ_DASHBOARD_EXPORT_TYPE_INVALID, showDataSet);
        }
        // 1.2 完整包附带数据集定义（SQL、脚本等），额外要求数据集查询权限，没有时拒绝，不降级为其他方式
        if (exportType == AjDashboardExportTypeEnum.WITH_DATA_SET
                && !securityFrameworkService.hasPermission(AJ_DATA_SET_QUERY)) {
            throw exception(AJ_DASHBOARD_EXPORT_PERMISSION_DENIED, AJ_DATA_SET_QUERY);
        }
        // 1.3 校验报表存在且是大屏（按编码和大屏类型一次取含内容的报表，不是大屏按不存在处理）、状态和可见范围、已设计
        AjReportDO report = reportService.getReportWithContentByCode(reportCode, AjReportTypeEnum.SCREEN.getType());
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        reportService.validateReportViewable(report);
        JSONObject detail = parseContent(report);
        if (detail == null) { // 还没保存过设计，或内容读不出 {dashboard, widgets}
            throw exception(AJ_DASHBOARD_NOT_DESIGNED);
        }
        // dashboard.json 就是设计内容本身，不补报表行的元信息；以下只改写图片地址、静态数据，其余字段原样
        JSONObject dashboard = detail.getJSONObject(KEY_DASHBOARD);
        JSONArray widgets = detail.getJSONArray(KEY_WIDGETS);

        // 2.1 导出数据集定义：只有完整包附带，按组件引用的数据集导出
        List<AjDataSetDefinitionBO> dataSetDefinitions = exportType == AjDashboardExportTypeEnum.WITH_DATA_SET
                ? exportDataSetDefinitions(widgets) : Collections.<AjDataSetDefinitionBO>emptyList();

        Path tmpDir = null;
        try {
            tmpDir = Files.createTempDirectory("aj-dashboard-export-");

            // 2.2 导出图片：将涉及到的图片保存下来（背景图、图片类组件）
            Map<String, File> images = new LinkedHashMap<>(); // ZIP 里的路径 -> 临时文件
            MutableLong totalBytes = new MutableLong(); // 已导出图片的总字节数
            Map<String, String> exported = new HashMap<>(); // 原地址 -> 导出后的地址，同一个地址只导出一次
            File imageRoot = tmpDir.toFile();
            if (dashboard.get(KEY_BACKGROUND_IMAGE_URL) instanceof String) {
                dashboard.put(KEY_BACKGROUND_IMAGE_URL, exportImage(dashboard.getString(KEY_BACKGROUND_IMAGE_URL),
                        imageRoot, images, totalBytes, exported));
            }
            for (Object item : widgets) {
                JSONObject widget = (JSONObject) item;
                AjDashboardImageWidgetEnum imageWidget = AjDashboardImageWidgetEnum.of(widget.getString(KEY_TYPE));
                JSONObject setup = getObject(getObject(widget, KEY_VALUE), KEY_SETUP);
                if (imageWidget == null || setup == null) {
                    continue;
                }
                for (String key : imageWidget.getImageKeys()) {
                    if (setup.get(key) instanceof String) {
                        setup.put(key, exportImage(setup.getString(key), imageRoot, images, totalBytes, exported));
                    }
                }
            }

            // 2.3 不含数据集：showDataSet == 0 代表不包含数据集，组件数据改为静态数据
            if (exportType == AjDashboardExportTypeEnum.STATIC) {
                for (Object item : widgets) {
                    JSONObject data = getObject(getObject((JSONObject) item, KEY_VALUE), KEY_DATA);
                    if (data != null && data.containsKey(KEY_DATA_TYPE)) {
                        data.put(KEY_DATA_TYPE, STATIC_DATA);
                    }
                }
            }

            // 2.4 打包：大屏配置、数据集定义、图片放在同一个随机的顶层目录下；逐条写入临时 ZIP，最后读一次
            String top = IdUtil.fastSimpleUUID().substring(0, 8);
            File zipFile = tmpDir.resolve("export.zip").toFile();
            try (ZipWriter writer = ZipWriter.of(zipFile, StandardCharsets.UTF_8)) {
                writer.add(top + "/" + DASHBOARD_JSON, IoUtil.toUtf8Stream(toJsonString(detail)));
                if (CollUtil.isNotEmpty(dataSetDefinitions)) {
                    writer.add(top + "/" + DATASET_JSON, IoUtil.toStream(JsonUtils.toJsonByte(dataSetDefinitions)));
                }
                images.forEach((path, file) -> writer.add(top + "/" + path, FileUtil.getInputStream(file))); // 写完即关闭输入流
            }
            byte[] content = FileUtil.readBytes(zipFile);

            // 3. 累加下载次数
            reportService.increaseDownloadCount(reportCode);

            // 4. 记录操作日志上下文
            LogRecordContext.putVariable("report", report);
            return content;
        } catch (IOException | IORuntimeException ex) {
            log.error("[exportDashboard][大屏({}) 导出失败]", reportCode, ex);
            throw exception(AJ_DASHBOARD_EXPORT_FAILED, "临时文件读写失败");
        } finally {
            if (tmpDir != null) {
                FileUtil.del(tmpDir.toFile());
            }
        }
    }

    /**
     * 导出组件引用的数据集定义
     */
    private List<AjDataSetDefinitionBO> exportDataSetDefinitions(JSONArray widgets) {
        Set<String> setCodes = extractSetCodes(widgets);
        return setCodes.isEmpty() ? Collections.emptyList() : dataSetService.exportDataSetDefinitionList(setCodes);
    }

    /**
     * 导出图片：读取属于宿主文件服务的图片（见 {@link AjDashboardImageUtils}），写到临时目录的 image/&lt;图片编号&gt;.&lt;扩展名&gt;，
     * 返回改写后的地址 image/&lt;图片编号&gt;；其他地址、读不到、不是图片、超过总大小上限的保留原地址
     *
     * @param address  图片地址
     * @param root     临时目录
     * @param images     已导出的图片：ZIP 里的路径 -> 临时文件
     * @param totalBytes 已导出图片的总字节数，写入成功后累加
     * @param exported 已处理的地址：原地址 -> 导出后的地址
     * @return 导出后的地址
     */
    private String exportImage(String address, File root, Map<String, File> images, MutableLong totalBytes,
                               Map<String, String> exported) {
        if (StrUtil.isBlank(address)) {
            return address;
        }
        return exported.computeIfAbsent(address, key -> {
            byte[] content = AjDashboardImageUtils.read(key, MAX_ENTRY_BYTES);
            String ext = detectImageExt(content);
            if (ext == null || totalBytes.get() + content.length > MAX_TOTAL_BYTES) {
                return key;
            }
            String id = IdUtil.randomUUID();
            String path = IMAGE_URL_PREFIX + id + "." + ext;
            images.put(path, FileUtil.writeBytes(content, new File(root, path)));
            totalBytes.add(content.length);
            return IMAGE_URL_PREFIX + id;
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DASHBOARD_TYPE, subType = AJ_DASHBOARD_IMPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DASHBOARD_IMPORT_SUCCESS)
    public void importDashboard(String reportCode, MultipartFile file) {
        // 1.1 校验目标报表存在且是大屏、当前用户在可见范围内：只读元数据，导入覆盖原内容
        AjReportDO report = getDashboardMeta(reportCode);
        reportService.validateReportReadable(report);
        // 1.2 校验文件非空
        if (file == null || file.isEmpty()) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "文件为空");
        }

        Path tmpDir = null;
        try {
            // 2. 解包：只读预期的条目，图片落在临时目录
            tmpDir = Files.createTempDirectory("aj-dashboard-import-");
            ZipContent content;
            try (InputStream in = file.getInputStream()) {
                content = unzip(in, tmpDir);
            }
            if (content.dashboardJson() == null) {
                throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "缺少 " + DASHBOARD_JSON);
            }

            // 3. 解析：dashboard.json 是设计内容 {dashboard, widgets}，结构不对时整个导入拒绝，此时还没有上传图片，也没有任何写入
            JSONObject detail = parseDashboardJson(content.dashboardJson());
            List<AjDataSetDefinitionBO> dataSetDefinitions = parseDataSetDefinitions(content.dataSetJson());

            // 4. 带数据集定义时，先校验导入人的权限和定义本身（判断含脚本时按导入同一套校验，不合法即抛出）：
            // 没有权限或定义不合法就拒绝整个导入，此时还没有上传图片，也没有任何写入
            if (CollUtil.isNotEmpty(dataSetDefinitions)) {
                if (!securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)) {
                    throw exception(AJ_DASHBOARD_IMPORT_PERMISSION_DENIED, AJ_DATA_SET_CREATE);
                }
                if (dataSetService.containsDataSetDefinitionScript(dataSetDefinitions)
                        && !securityFrameworkService.hasPermission(AJ_DATA_SET_SCRIPT)) {
                    throw exception(AJ_DASHBOARD_IMPORT_PERMISSION_DENIED, AJ_DATA_SET_SCRIPT);
                }
            }

            // 5. 导入数据集定义：在上传图片之前，引用的数据源在当前租户不存在等校验失败时，外部存储还没有写入；
            // 数据集记录与大屏在同一个事务里，之后的步骤失败时一并回滚
            if (CollUtil.isNotEmpty(dataSetDefinitions)) {
                dataSetService.importDataSetDefinitionList(dataSetDefinitions);
            }

            // 6. 图片重新上传到宿主文件服务，并把配置里的地址替换成新地址
            replaceImages(detail, content.images());

            // 7. 保存大屏：替换图片后的 dashboard.json 原样作为设计内容，与设计器保存同一个写入
            saveDashboard(report, toJsonString(detail), report.getVersion()); // 导入是覆盖：按库里当前版本更新（版本号照常加一）

            // 8. 记录操作日志上下文
            LogRecordContext.putVariable("report", report);
        } catch (IOException ex) {
            log.error("[importDashboard][大屏({}) 导入失败]", reportCode, ex);
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "临时文件读写失败");
        } finally {
            if (tmpDir != null) {
                FileUtil.del(tmpDir.toFile());
            }
        }
    }

    /**
     * 解析 dashboard.json：只接受本项目导出的结构，即设计内容 {dashboard, widgets}（见 {@link #isDashboardContent(JSONObject)}），
     * 扩展字段原样保留；不是 JSON 对象、结构不对时按导入文件不合法拒绝
     */
    private static JSONObject parseDashboardJson(byte[] json) {
        JSONObject root;
        try {
            root = JSON.parseObject(new String(json, StandardCharsets.UTF_8));
        } catch (JSONException ex) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, DASHBOARD_JSON + " 不是合法的 JSON 对象");
        }
        if (!isDashboardContent(root)) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, DASHBOARD_JSON + " 需要 dashboard 对象和 widgets 组件数组");
        }
        return root;
    }

    /**
     * 解析 dataset.json：数据集定义是宿主自己的结构，用专用的读取器一次绑定成对象，文本逐字保留。
     * 不是数组、元素不是对象、字段类型不对、末尾有多余内容时整体拒绝；多余的字段忽略；元素为 null 时由导入校验拒绝；
     * 内容为 JSON 的 null 时返回 null，调用方按没有数据集定义处理
     */
    private static List<AjDataSetDefinitionBO> parseDataSetDefinitions(byte[] json) {
        if (json == null || StrUtil.isBlank(new String(json, StandardCharsets.UTF_8))) {
            return Collections.emptyList();
        }
        try {
            return DATA_SET_JSON_READER.readValue(json);
        } catch (IOException ex) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, DATASET_JSON + " 不是合法的数据集定义");
        }
    }

    /**
     * 将涉及到的图片路径替换（1.背景图，2.图片类组件）；只上传配置里引用到的图片
     *
     * 源还会把图片组件 options.setup[4].value 改成新地址，这里不改：该下标在图片组件里是圆角，不是图片地址；
     * 前端加载大屏时按组件定义重建 options，不读保存的 options
     */
    private void replaceImages(JSONObject detail, Map<String, Path> images) throws IOException {
        Map<String, String> uploaded = new HashMap<>(); // 图片编号 -> 新地址
        JSONObject dashboard = detail.getJSONObject(KEY_DASHBOARD);
        if (dashboard.get(KEY_BACKGROUND_IMAGE_URL) instanceof String) {
            dashboard.put(KEY_BACKGROUND_IMAGE_URL, replaceUrl(dashboard.getString(KEY_BACKGROUND_IMAGE_URL), images, uploaded));
        }
        for (Object item : detail.getJSONArray(KEY_WIDGETS)) {
            JSONObject widget = (JSONObject) item;
            AjDashboardImageWidgetEnum imageWidget = AjDashboardImageWidgetEnum.of(widget.getString(KEY_TYPE));
            JSONObject setup = getObject(getObject(widget, KEY_VALUE), KEY_SETUP);
            if (imageWidget == null || setup == null) {
                continue;
            }
            for (String key : imageWidget.getImageKeys()) {
                if (setup.get(key) instanceof String) {
                    setup.put(key, replaceUrl(setup.getString(key), images, uploaded));
                }
            }
        }
    }

    /**
     * 取导出文件里图片地址的图片编号：导出的地址形如 image/&lt;编号&gt;，编号对应 ZIP 里 image 目录下的文件名（不含扩展名）
     *
     * @return 图片编号；不是这种形式时（外部地址）返回 null
     */
    private static String getImageId(String imageAddress) {
        String address = StrUtil.trim(imageAddress);
        return StrUtil.startWith(address, IMAGE_URL_PREFIX)
                ? StrUtil.emptyToNull(StrUtil.removePrefix(address, IMAGE_URL_PREFIX)) : null;
    }

    /**
     * 替换图片地址：地址能取到图片编号（见 {@link #getImageId(String)}）且 ZIP 里有该图片时，上传该图片并返回新地址；否则保留原地址
     *
     * @param imageAddress 配置里的图片地址
     * @param images       ZIP 里的图片：图片编号 -> 解压后的临时文件
     * @param uploaded     本次导入已上传的图片：图片编号 -> 新地址，同一张图片被多处引用时只上传一次
     * @return 新地址
     */
    private String replaceUrl(String imageAddress, Map<String, Path> images, Map<String, String> uploaded) throws IOException {
        // 1.1 取不到图片编号的地址（空、外部地址），保留原样
        String fileId = getImageId(imageAddress);
        if (fileId == null) {
            return imageAddress;
        }
        // 1.2 已上传过的图片，直接用新地址
        String newUrl = uploaded.get(fileId);
        if (newUrl != null) {
            return newUrl;
        }
        // 2.1 ZIP 里没有这张图片：保留原样
        Path file = images.get(fileId);
        if (file == null) {
            return imageAddress;
        }
        // 2.2 按文件头识别图片类型，不认扩展名
        byte[] content = Files.readAllBytes(file);
        String ext = detectImageExt(content);
        if (ext == null) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "图片 " + fileId + " 不是支持的图片格式");
        }
        // 2.3 上传到文件服务；没有返回地址时保留原地址
        newUrl = fileApi.createFile(content, fileId + "." + ext);
        if (StrUtil.isBlank(newUrl)) {
            return imageAddress;
        }
        uploaded.put(fileId, newUrl);
        return newUrl;
    }

}
