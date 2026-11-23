package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.*;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardWidgetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardWidgetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardImageReader.Image;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardZipUtils.ZipContent;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.chart.AjChartStrategy;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_CREATE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_SCRIPT;
import static cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardZipUtils.*;

// TODO @AI：beanutils；
/**
 * AJ 大屏 Service 实现类，移植自 AJ-Report 的 ReportDashboardServiceImpl
 *
 * 与源的差异：
 * 1. 保存前校验报表存在且类型是大屏；各字符串按原列长度校验 TODO @AI：这个差异，有什么么？
 * 2. 时间轴补全：数据为空、起止时间不合法、起点晚于终点、点数超过 {@link #MAX_TIMELINE_POINTS} 时原样返回数据
 *    （源在这些情况下抛下标越界或死循环）  TODO @AI：这个差异，有什么么？
 * 3. 导出：图片只读取属于宿主文件服务的地址；导出的 JSON 里这类图片地址改写为 image/&lt;36 位编号&gt;（源导入时按地址末尾 36 位匹配）；
 *    可附带数据集定义 dataset.json；下载次数同步加一  TODO @AI：这个差异，有什么么？
 * 4. 导入：限制条目数和大小、拒绝路径穿越、校验文件类型；图片重新上传宿主文件服务；带数据集定义时校验导入人的权限  TODO @AI：这个差异，有什么么？
 * 5. 图表策略按竖线拆分后精确匹配图表类型（源用字符串 contains）  TODO @AI：这个差异，有什么么？
 * 6. 设计器保存带主表版本号做乐观锁（源不校验）；保存、导入时锁定报表行，保证一个报表编码只有一条未删除的大屏；
 *    组件整组替换为先逻辑删除再插入 TODO @AI：折行去掉噢；
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjDashboardServiceImpl implements AjDashboardService {

    /**
     * 时间轴最多补全的点数
     */
    // TODO @AI：是对齐 aj 的么？还是我们自己加的设定？
    static final int MAX_TIMELINE_POINTS = 10000;

    // TODO @AI：这个是不是应该放到一个枚举类里？
    private static final String WIDGET_IMAGE = "widget-image";
    /**
     * 大屏背景图：接口、库里叫 backgroundImageUrl，导入导出文件沿用 AJ-Report 的 backgroundImage
     */
    private static final String KEY_BACKGROUND_IMAGE_URL = "backgroundImageUrl";
    private static final String AJ_KEY_BACKGROUND_IMAGE = "backgroundImage";
    private static final String KEY_IMAGE_ADDRESS = "imageAdress"; // 源前端的拼写
    /**
     * 轮播图片组件：源里未启用，迁入时补齐为 image1 ~ image6 六个图片槽位，导出、导入时与图片组件一样处理
     */
    // TODO @AI：这个是不是应该放到一个枚举类里？
    private static final String WIDGET_SLIDER = "widget-slider";
    // TODO @AI：这个是不是应该放到一个枚举类里？
    private static final int SLIDER_IMAGE_COUNT = 6;

    // TODO @AI：这些 key，是不是有地方枚举噢？还有其它类似的，是不是也要弄下？
    private static final String KEY_SET_CODE = "setCode";
    private static final String KEY_DATA_TYPE = "dataType";
    private static final String STATIC_DATA = "staticData";

    // TODO @AI:IMAGE_URL_PREFIX 具体是啥？
    private static final String IMAGE_URL_PREFIX = IMAGE_DIR + "/";
    // TODO @AI：uuid 目前是不是没必要写一个长度？
    private static final int UUID_LENGTH = 36;

    /**
     * dataset.json 的读取器：独立于宿主 Web 的 ObjectMapper，不做 XSS 等请求字符串清理，SQL、脚本等文本逐字保留；
     * 类型严格：不做字符串与数字、布尔之间的转换，小数不截断成整数，末尾不能有多余内容
     */
    // TODO @AI：可以使用我们自己的 jsonutils 里么？是不是全局声明一个 bean 噢？
    private static final ObjectReader DATA_SET_JSON_READER = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build().readerFor(new TypeReference<List<AjDataSetDefinitionBO>>() {});

    // TODO @AI：跨模块，不要调用对方的 mapper，只调用 service；
    @Resource
    private AjDashboardMapper dashboardMapper;
    @Resource
    private AjDashboardWidgetMapper dashboardWidgetMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Resource
    private FileApi fileApi;

    @Resource
    private AjDashboardImageReader imageReader;

    @Autowired
    private List<AjChartStrategy> chartStrategies;

    // TODO @AI：方法内注释；
    @Override
    public AjDashboardObjectVO getDashboard(String reportCode) {
        AjDashboardObjectVO result = new AjDashboardObjectVO();
        AjDashboardDO dashboard = StrUtil.isEmpty(reportCode) ? null : dashboardMapper.selectByReportCode(reportCode);
        if (dashboard == null) {
            return result;
        }
        AjDashboardObjectVO.Dashboard dashboardVO = convertDashboard(dashboard);
        List<AjDashboardObjectVO.Widget> widgets = new ArrayList<>();
        for (AjDashboardWidgetDO widget : dashboardWidgetMapper.selectListByReportCode(reportCode)) {
            widgets.add(convertWidget(widget));
        }
        dashboardVO.setWidgets(widgets);
        result.setDashboard(dashboardVO);
        result.setReportCode(reportCode);
        return result;
    }

    // TODO @AI：build；
    // TODO @AI：链式调用；
    private static AjDashboardObjectVO.Dashboard convertDashboard(AjDashboardDO dashboard) {
        AjDashboardObjectVO.Dashboard vo = new AjDashboardObjectVO.Dashboard();
        vo.setId(dashboard.getId());
        vo.setCreateTime(toDate(dashboard.getCreateTime()));
        vo.setUpdateTime(toDate(dashboard.getUpdateTime()));
        vo.setVersion(dashboard.getVersion());
        vo.setReportCode(dashboard.getReportCode());
        vo.setTitle(dashboard.getTitle());
        vo.setWidth(dashboard.getWidth());
        vo.setHeight(dashboard.getHeight());
        vo.setBackgroundColor(dashboard.getBackgroundColor());
        vo.setBackgroundImageUrl(dashboard.getBackgroundImageUrl());
        vo.setPresetLine(dashboard.getPresetLine());
        vo.setRefreshSeconds(dashboard.getRefreshSeconds());
        return vo;
    }

    // TODO @AI：是不是 localdateutils 有了了？另外，我们应该都尽量使用 LocalDateTime；
    private static Date toDate(LocalDateTime time) {
        return time == null ? null : DateUtil.date(time);
    }

    // TODO @AI：buildXXX；链式调用；
    private static AjDashboardObjectVO.Widget convertWidget(AjDashboardWidgetDO widget) {
        AjDashboardObjectVO.WidgetValue value = new AjDashboardObjectVO.WidgetValue();
        value.setSetup(parseObjectOrEmpty(widget.getSetup()));
        value.setData(parseObjectOrEmpty(widget.getData()));
        value.setPosition(parseObjectOrEmpty(widget.getPosition()));
        value.setCollapse(parseObjectOrEmpty(widget.getCollapse()));
        AjDashboardObjectVO.Widget vo = new AjDashboardObjectVO.Widget();
        vo.setType(widget.getType());
        vo.setValue(value);
        vo.setOptions(StrUtil.isNotBlank(widget.getOptions()) ? JSONObject.parseObject(widget.getOptions()) : null);
        return vo;
    }

    // TODO @AI：有一些 josnutils 或者啥？
    private static JSONObject parseObjectOrEmpty(String json) {
        return StrUtil.isNotBlank(json) ? JSONObject.parseObject(json) : new JSONObject();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DASHBOARD_TYPE, subType = AJ_DASHBOARD_SAVE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DASHBOARD_SAVE_SUCCESS)
    public Integer saveDashboard(AjDashboardObjectVO objectVO) {
        LogRecordContext.putVariable("report", reportService.getReportByCode(objectVO.getReportCode()));
        return doSaveDashboard(objectVO, true);
    }

    /**
     * 保存大屏：更新或新建主记录，再整组替换组件
     *
     * @param checkVersion 是否校验请求里的版本号：设计器保存为 true；导入为 false，按库里当前版本覆盖
     * @return 保存后的大屏版本号
     */
    // TODO @AI：xxx0 更符合项目的风格噢；
    // TODO @AI：validator 不要校验噢；
    // TODO @AI：要拆成 create 和 update 两个么（先讨论，再修改；）
    private Integer doSaveDashboard(AjDashboardObjectVO objectVO, boolean checkVersion) {
        // 1.1 校验报表编码，锁定报表行：同一报表的保存、导入串行执行，没有唯一索引也只会有一条未删除的大屏
        String reportCode = objectVO.getReportCode();
        validateReportCode(reportCode);
        lockDashboardReport(reportCode);
        // 1.2 校验大屏、组件及字段长度
        AjDashboardObjectVO.Dashboard dashboardVO = objectVO.getDashboard();
        if (dashboardVO == null) {
            throw exception(AJ_PARAM_REQUIRED, "dashboard");
        }
        List<AjDashboardObjectVO.Widget> widgets = objectVO.getWidgets();
        if (widgets == null) {
            throw exception(AJ_PARAM_REQUIRED, "widgets");
        }
        validateLength(dashboardVO.getTitle(), "title", 254);
        validateLength(dashboardVO.getBackgroundColor(), "backgroundColor", 24);
        validateLength(dashboardVO.getBackgroundImageUrl(), "backgroundImageUrl", 254);
        validateLength(dashboardVO.getPresetLine(), "presetLine", 4096);
        for (AjDashboardObjectVO.Widget widget : widgets) {
            validateLength(widget.getType(), "type", 50);
        }

        // 2.1 更新或新建大屏主记录：更新带乐观锁，版本号不一致时不更新
        // TODO @AI：beanutils tobean；
        AjDashboardDO dashboard = new AjDashboardDO().setReportCode(reportCode)
                .setTitle(dashboardVO.getTitle()).setWidth(dashboardVO.getWidth()).setHeight(dashboardVO.getHeight())
                .setBackgroundColor(dashboardVO.getBackgroundColor()).setBackgroundImageUrl(dashboardVO.getBackgroundImageUrl())
                .setPresetLine(dashboardVO.getPresetLine()).setRefreshSeconds(dashboardVO.getRefreshSeconds());
        AjDashboardDO existing = dashboardMapper.selectByReportCode(reportCode);
        Integer version = checkVersion ? dashboardVO.getVersion() : (existing != null ? existing.getVersion() : null);
        if (existing == null) {
            if (version != null) { // 打开设计器后，原大屏被删除（如报表删除后同编码重建）
                throw exception(AJ_DATA_VERSION_CONFLICT);
            }
            dashboardMapper.insert(dashboard);
        } else {
            if (version == null) { // 打开设计器时还没有大屏，期间已被别人首次保存
                throw exception(AJ_DATA_VERSION_CONFLICT);
            }
            dashboard.setId(existing.getId()).setVersion(version);
            if (dashboardMapper.updateById(dashboard) == 0) {
                throw exception(AJ_DATA_VERSION_CONFLICT);
            }
        }

        // 2.2 整组替换组件：先逻辑删除该报表的全部组件，再插入；组件不单独做版本校验，由主记录的版本号保护
        dashboardWidgetMapper.deleteByReportCode(reportCode);
        List<AjDashboardWidgetDO> widgetDOs = new ArrayList<>(widgets.size());
        for (int i = 0; i < widgets.size(); i++) {
            AjDashboardObjectVO.Widget widget = widgets.get(i);
            AjDashboardObjectVO.WidgetValue value = widget.getValue() != null ? widget.getValue()
                    : new AjDashboardObjectVO.WidgetValue();
            widgetDOs.add(new AjDashboardWidgetDO().setReportCode(reportCode).setType(widget.getType())
                    .setSetup(value.getSetup() != null ? JSONObject.toJSONString(value.getSetup()) : "")
                    .setData(value.getData() != null ? JSONObject.toJSONString(value.getData()) : "")
                    .setPosition(value.getPosition() != null ? JSONObject.toJSONString(value.getPosition()) : "")
                    .setCollapse(value.getCollapse() != null ? JSONObject.toJSONString(value.getCollapse()) : "")
                    .setOptions(widget.getOptions() != null ? JSONObject.toJSONString(widget.getOptions()) : "")
                    .setSort(i + 1));
        }
        if (!widgetDOs.isEmpty()) {
            dashboardWidgetMapper.insertBatch(widgetDOs);
        }
        return dashboardMapper.selectById(dashboard.getId()).getVersion();
    }

    private static void validateReportCode(String reportCode) {
        if (StrUtil.isBlank(reportCode)) {
            throw exception(AJ_PARAM_REQUIRED, "reportCode");
        }
        validateLength(reportCode, "reportCode", 50);
    }

    private static void validateLength(String value, String name, int max) {
        if (value != null && value.length() > max) {
            throw exception(AJ_PARAM_TOO_LONG, name, max);
        }
    }

    /**
     * 校验报表存在且类型是大屏
     */
    private AjReportDO validateDashboardReport(String reportCode) {
        // TODO @AI：“reportService.getReportByCode(reportCode)”；
        return validateDashboardReport(reportCode, reportService.getReportByCode(reportCode));
    }

    /**
     * 锁定报表行（SELECT ... FOR UPDATE，需在事务内），并校验报表存在且类型是大屏
     */
    private AjReportDO lockDashboardReport(String reportCode) {
        // TODO @AI：“reportMapper.selectOneForUpdate(AjReportDO::getCode, reportCode)”；
        return validateDashboardReport(reportCode, reportMapper.selectOneForUpdate(AjReportDO::getCode, reportCode));
    }

    // TODO @AI：方法注释；
    private static AjReportDO validateDashboardReport(String reportCode, AjReportDO report) {
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        // TODO @AI：notequals；
        if (!AjReportTypeEnum.SCREEN.getType().equals(report.getType())) {
            throw exception(AJ_DASHBOARD_REPORT_TYPE_INVALID, reportCode);
        }
        return report;
    }

    // TODO @AI：getChartDataList
    @Override
    public List<JSONObject> getChartData(AjDashboardChartReqVO reqVO) {
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage(reqVO.getSetCode(), reqVO.getContextData());
        List<JSONObject> data = result == null ? null : result.getList();
        return buildTimeLine(data, reqVO);
    }

    @Override
    public Object transformChartData(AjDashboardChartReqVO reqVO, List<JSONObject> data) {
        return getChartStrategy(reqVO.getChartType()).transform(reqVO, data);
    }

    // TODO @AI：方法注释；方法内优化；
    AjChartStrategy getChartStrategy(String chartType) {
        if (StrUtil.isNotBlank(chartType)) {
            for (AjChartStrategy strategy : chartStrategies) {
                if (Arrays.asList(strategy.type().split("\\|")).contains(chartType)) {
                    return strategy;
                }
            }
        }
        // TODO @AI：不要限制 50；
        throw exception(AJ_DASHBOARD_CHART_TYPE_NOT_SUPPORTED, StrUtil.maxLength(StrUtil.nullToEmpty(chartType), 50));
    }

    /**
     * 按时间粒度补全时间轴，移植自源的 buildTimeLine
     */
    // TODO @AI：方法内注释；
    // TODO @AI：链式调用；
    List<JSONObject> buildTimeLine(List<JSONObject> data, AjDashboardChartReqVO dto) {
        Map<String, String> chartProperties = dto.getChartProperties();
        if (CollUtil.isEmpty(data) || CollUtil.isEmpty(chartProperties)) {
            return data;
        }
        Map<String, Object> contextData = dto.getContextData();
        if (CollUtil.isEmpty(contextData)) {
            return data;
        }
        if (contextData.containsKey("startTime") && contextData.containsKey("endTime")) {
            dto.setStartTime(Objects.toString(contextData.get("startTime"), null));
            dto.setEndTime(Objects.toString(contextData.get("endTime"), null));
        }
        if (StrUtil.isBlank(dto.getStartTime()) || StrUtil.isBlank(dto.getEndTime())) {
            return data;
        }
        // 获取时间轴字段和解析时间颗粒度
        for (Map.Entry<String, String> entry : chartProperties.entrySet()) {
            dto.setParticles(entry.getValue());
            setTimeLineFormat(dto);
            if (StrUtil.isNotBlank(dto.getDataTimeFormat())) {
                dto.setTimeLineFiled(entry.getKey());
                break;
            }
        }
        if (StrUtil.isBlank(dto.getDataTimeFormat())) {
            return data;
        }

        // TODO @AI：看看怎么简化下噢；
        Date beginTime = parseHmsTime(dto.getStartTime());
        Date endTime = parseHmsTime(dto.getEndTime());
        if (beginTime == null || endTime == null) {
            return data;
        }
        // TODO @AI：看看怎么简化下噢；
        SimpleDateFormat showFormat = new SimpleDateFormat(dto.getTimeLineFormat());
        SimpleDateFormat dataFormat = new SimpleDateFormat(dto.getDataTimeFormat());
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(beginTime);
        Calendar calendarEnd = Calendar.getInstance();
        calendarEnd.setTime(endTime);
        String endShow = showFormat.format(calendarEnd.getTime());

        // 添加时间轴数据
        List<String> dataTimeline = new ArrayList<>();
        dataTimeline.add(dataFormat.format(calendar.getTime()));
        while (!showFormat.format(calendar.getTime()).equals(endShow)) {
            calendar.add(dto.getTimeUnit(), 1);
            dataTimeline.add(dataFormat.format(calendar.getTime()));
            if (dataTimeline.size() > MAX_TIMELINE_POINTS) { // 起点晚于终点、或区间过大：不补全
                return data;
            }
        }

        // 根据时间轴生成对应的时间线，数据不存在，补数据
        List<JSONObject> result = new ArrayList<>();
        JSONObject jsonDemo = data.get(0);
        String timeLineFiled = dto.getTimeLineFiled();
        for (String dateFormat : dataTimeline) {
            boolean flag = true;
            for (JSONObject datum : data) {
                if (datum.containsKey(timeLineFiled) && Objects.equals(datum.getString(timeLineFiled), dateFormat)) {
                    result.add(datum);
                    flag = false;
                }
            }
            if (flag) { // 补数据
                JSONObject json = new JSONObject();
                jsonDemo.forEach((s, o) -> {
                    if (s.equals(timeLineFiled)) {
                        json.put(timeLineFiled, dateFormat);
                    } else {
                        json.put(s, 0);
                    }
                });
                result.add(json);
            }
        }
        return result;
    }

    // TODO @AI：是不是使用 hutool？
    private static Date parseHmsTime(String time) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(time);
        } catch (ParseException ex) {
            return null;
        }
    }

    /**
     * 设置时间格式
     */
    // TODO @AI：是不是使用 hutool？
    private static void setTimeLineFormat(AjDashboardChartReqVO dto) {
        String particles = dto.getParticles();
        if ("xAxis-hour".equals(particles)) {
            dto.setDataTimeFormat("yyyy-MM-dd HH");
            dto.setTimeLineFormat("MM-dd HH");
            dto.setTimeUnit(Calendar.HOUR);
        } else if ("xAxis-day".equals(particles)) {
            dto.setDataTimeFormat("yyyy-MM-dd");
            dto.setTimeLineFormat("yyyy-MM-dd");
            dto.setTimeUnit(Calendar.DATE);
        } else if ("xAxis-month".equals(particles)) {
            dto.setDataTimeFormat("yyyy-MM");
            dto.setTimeLineFormat("yyyy-MM");
            dto.setTimeUnit(Calendar.MONTH);
        } else if ("xAxis-year".equals(particles)) {
            dto.setDataTimeFormat("yyyy");
            dto.setTimeLineFormat("yyyy");
            dto.setTimeUnit(Calendar.YEAR);
        }
    }

    // TODO @AI：方法内注释噢；
    @Override
    public Set<String> getReferencedSetCodes(String reportCode) {
        Set<String> setCodes = new LinkedHashSet<>();
        if (StrUtil.isEmpty(reportCode)) {
            return setCodes;
        }
        for (AjDashboardWidgetDO widget : dashboardWidgetMapper.selectListByReportCode(reportCode)) {
            if (StrUtil.isBlank(widget.getData())) {
                continue;
            }
            try {
                String setCode = extractSetCode(JSONObject.parseObject(widget.getData()));
                if (setCode != null) {
                    setCodes.add(setCode);
                }
            } catch (RuntimeException ex) { // 组件数据不是合法 JSON，视为没有引用
                log.warn("[getReferencedSetCodes][大屏({}) 组件({}) 的 data 解析失败]", reportCode, widget.getId());
            }
        }
        return setCodes;
    }

    // TODO @AI：方法内注释噢；
    /**
     * 取组件引用的数据集编码
     *
     * 设计器保存的组件 data 结构（同 AJ-Report 前端）：{dataType, refreshTime, staticData, dynamicData: {setCode, chartProperties, contextData}}，
     * 数据集编码在 dynamicData 里；同时兼容直接放在 data 顶层的写法
     */
    private static String extractSetCode(JSONObject data) {
        if (data == null) {
            return null;
        }
        Object dynamicData = data.get("dynamicData");
        if (dynamicData instanceof JSONObject) {
            Object setCode = ((JSONObject) dynamicData).get(KEY_SET_CODE);
            if (setCode instanceof String && StrUtil.isNotBlank((String) setCode)) {
                return (String) setCode;
            }
        }
        Object setCode = data.get(KEY_SET_CODE);
        return setCode instanceof String && StrUtil.isNotBlank((String) setCode) ? (String) setCode : null;
    }

    // TODO @AI：链式调用；
    @Override
    @LogRecord(type = AJ_DASHBOARD_TYPE, subType = AJ_DASHBOARD_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DASHBOARD_EXPORT_SUCCESS)
    public byte[] exportDashboard(String reportCode, Integer showDataSet) {
        // 1.1 记录操作日志上下文
        LogRecordContext.putVariable("report", reportService.getReportByCode(reportCode));
        // 1.2 校验报表存在且是大屏、已设计
        validateReportCode(reportCode);
        validateDashboardReport(reportCode);
        AjDashboardObjectVO detail = getDashboard(reportCode);
        if (detail.getDashboard() == null) {
            throw exception(AJ_DASHBOARD_NOT_DESIGNED);
        }

        // 2.1 整理导出内容：组件挪到顶层
        List<AjDashboardObjectVO.Widget> widgets = detail.getDashboard().getWidgets();
        detail.setWidgets(widgets);
        detail.getDashboard().setWidgets(null);
        boolean withDataSet = showDataSet == null || showDataSet != 0;

        // TODO @AI：hutool 可以简化这个么？
        Path tmpDir = null;
        try {
            tmpDir = Files.createTempDirectory("aj-dashboard-export-");
            String top = IdUtil.fastSimpleUUID().substring(0, 8);
            Path root = tmpDir.resolve(top);
            Files.createDirectories(root.resolve(IMAGE_DIR));

            // 2.2 导出数据集定义：先于「不含数据集」的改写，按组件引用的数据集导出
            List<AjDataSetDefinitionBO> dataSetDefinitions = Collections.emptyList();
            if (withDataSet) {
                Set<String> setCodes = new LinkedHashSet<>();
                for (AjDashboardObjectVO.Widget widget : widgets) {
                    String setCode = widget.getValue() == null ? null : extractSetCode(widget.getValue().getData());
                    if (setCode != null) {
                        setCodes.add(setCode);
                    }
                }
                if (!setCodes.isEmpty()) {
                    dataSetDefinitions = dataSetService.exportDataSetDefinitionList(setCodes);
                }
            }

            // 2.3 导出图片：将涉及到的图片保存下来（背景图、组件为图片的）
            // TODO @AI：疑问，图片这个是干啥（）
            ImageExporter imageExporter = new ImageExporter(root.resolve(IMAGE_DIR));
            detail.getDashboard().setBackgroundImageUrl(imageExporter.export(detail.getDashboard().getBackgroundImageUrl()));
            for (AjDashboardObjectVO.Widget widget : widgets) {
                JSONObject setup = widget.getValue() == null ? null : widget.getValue().getSetup();
                if (WIDGET_IMAGE.equals(widget.getType()) && setup != null && setup.get(KEY_IMAGE_ADDRESS) instanceof String) {
                    setup.put(KEY_IMAGE_ADDRESS, imageExporter.export(setup.getString(KEY_IMAGE_ADDRESS)));
                }
                if (WIDGET_SLIDER.equals(widget.getType()) && setup != null) {
                    for (String key : sliderImageKeys()) {
                        if (setup.get(key) instanceof String) {
                            setup.put(key, imageExporter.export(setup.getString(key)));
                        }
                    }
                }
            }

            // 2.4 不含数据集：showDataSet == 0 代表不包含数据集，组件数据改为静态数据
            if (!withDataSet) {
                for (AjDashboardObjectVO.Widget widget : widgets) {
                    JSONObject data = widget.getValue() == null ? null : widget.getValue().getData();
                    if (data != null && data.containsKey(KEY_DATA_TYPE)) {
                        data.put(KEY_DATA_TYPE, STATIC_DATA);
                    }
                }
            }

            // 2.5 打包：将大屏设计到的 json 文件保存，再打包
            Files.write(root.resolve(DASHBOARD_JSON), toAjDashboardJson(detail).getBytes(StandardCharsets.UTF_8));
            if (!dataSetDefinitions.isEmpty()) {
                Files.write(root.resolve(DATASET_JSON), JsonUtils.toJsonByte(dataSetDefinitions));
            }
            Path zipFile = tmpDir.resolve("export.zip");
            zip(root, top, zipFile);
            byte[] content = Files.readAllBytes(zipFile);

            // 3. 累加下载次数
            reportService.increaseDownloadCount(reportCode);
            return content;
        } catch (IOException ex) {
            log.error("[exportDashboard][大屏({}) 导出失败]", reportCode, ex);
            throw exception(AJ_DASHBOARD_EXPORT_FAILED, "临时文件读写失败");
        } finally {
            if (tmpDir != null) {
                FileUtil.del(tmpDir.toFile());
            }
        }
    }

    // TODO @AI：hutooll 简化下？
    private static void zip(Path root, String top, Path zipFile) throws IOException {
        List<Path> files;
        try (Stream<Path> stream = Files.walk(root)) {
            files = stream.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
        }
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(zipFile), StandardCharsets.UTF_8)) {
            for (Path file : files) {
                zip.putNextEntry(new ZipEntry(top + "/" + root.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, zip);
                zip.closeEntry();
            }
        }
    }

    /**
     * 导出图片：读取属于宿主文件服务的图片，写入临时目录；其他地址、读不到、超限的保留原地址
     */
    // TODO @AI：hutooll 简化下？
    private class ImageExporter {

        private final Path imageDir;
        /**
         * 原地址 -> 导出后的地址，同一个地址只导出一次
         */
        private final Map<String, String> exported = new HashMap<>();
        private long totalBytes = 0;

        ImageExporter(Path imageDir) {
            this.imageDir = imageDir;
        }

        String export(String address) throws IOException {
            if (StrUtil.isBlank(address)) {
                return address;
            }
            String cached = exported.get(address);
            if (cached != null) {
                return cached;
            }
            String result = address;
            Image image = imageReader.read(address, MAX_ENTRY_BYTES);
            String ext = image == null ? null : detectImageExt(image.content());
            if (ext != null && totalBytes + image.content().length <= MAX_TOTAL_BYTES) {
                totalBytes += image.content().length;
                String id = UUID.randomUUID().toString(); // 36 位，源导入时按地址末尾 36 位匹配
                Files.write(imageDir.resolve(id + "." + ext), image.content());
                result = IMAGE_URL_PREFIX + id;
            }
            exported.put(address, result);
            return result;
        }

    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DASHBOARD_TYPE, subType = AJ_DASHBOARD_IMPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DASHBOARD_IMPORT_SUCCESS)
    public void importDashboard(String reportCode, MultipartFile file) {
        // 1.1 记录操作日志上下文
        LogRecordContext.putVariable("report", reportService.getReportByCode(reportCode));
        // 1.2 校验目标报表存在且是大屏、文件非空
        validateReportCode(reportCode);
        validateDashboardReport(reportCode);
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

            // 3. 解析
            AjDashboardObjectVO detail = parseDashboard(content.dashboardJson());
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

            // 5. 图片重新上传到宿主文件服务，并把配置里的地址替换成新地址
            replaceImages(detail, content.images());

            // 6. 导入数据集定义，再保存大屏；将新的大屏编码赋值
            if (CollUtil.isNotEmpty(dataSetDefinitions)) {
                dataSetService.importDataSetDefinitionList(dataSetDefinitions);
            }
            detail.setReportCode(reportCode);
            doSaveDashboard(detail, false); // 导入是覆盖：忽略文件里的版本号，按库里当前版本更新（版本号照常加一）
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
     * 大屏配置 → 导出文件里的 JSON：沿用 AJ-Report 的键名，backgroundImageUrl 写为 backgroundImage
     */
    static String toAjDashboardJson(AjDashboardObjectVO detail) {
        JSONObject json = (JSONObject) JSON.toJSON(detail);
        JSONObject dashboard = json.getJSONObject("dashboard");
        if (dashboard != null && dashboard.containsKey(KEY_BACKGROUND_IMAGE_URL)) {
            dashboard.put(AJ_KEY_BACKGROUND_IMAGE, dashboard.remove(KEY_BACKGROUND_IMAGE_URL));
        }
        return json.toJSONString();
    }

    private static AjDashboardObjectVO parseDashboard(byte[] json) {
        AjDashboardObjectVO detail;
        try {
            JSONObject root = JSONObject.parseObject(new String(json, StandardCharsets.UTF_8));
            // 导入文件沿用 AJ-Report 的键名：backgroundImage 读为 backgroundImageUrl
            JSONObject dashboard = root == null ? null : root.getJSONObject("dashboard");
            if (dashboard != null && dashboard.containsKey(AJ_KEY_BACKGROUND_IMAGE)
                    && !dashboard.containsKey(KEY_BACKGROUND_IMAGE_URL)) {
                dashboard.put(KEY_BACKGROUND_IMAGE_URL, dashboard.remove(AJ_KEY_BACKGROUND_IMAGE));
            }
            detail = root == null ? null : root.toJavaObject(AjDashboardObjectVO.class);
        } catch (RuntimeException ex) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, DASHBOARD_JSON + " 不是合法的大屏配置");
        }
        if (detail == null || detail.getDashboard() == null) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, DASHBOARD_JSON + " 缺少 dashboard");
        }
        if (detail.getWidgets() == null) { // 兼容组件放在 dashboard 里的写法
            detail.setWidgets(detail.getDashboard().getWidgets());
        }
        if (detail.getWidgets() == null) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, DASHBOARD_JSON + " 缺少 widgets");
        }
        detail.getDashboard().setWidgets(null);
        return detail;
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
     * 将涉及到的图片路径替换（1.背景图，2.组件为图片的）；只上传配置里引用到的图片
     */
    private void replaceImages(AjDashboardObjectVO detail, Map<String, Path> images) throws IOException {
        Map<String, String> uploaded = new HashMap<>(); // 图片编号 -> 新地址
        AjDashboardObjectVO.Dashboard dashboard = detail.getDashboard();
        dashboard.setBackgroundImageUrl(replaceUrl(dashboard.getBackgroundImageUrl(), images, uploaded));
        for (AjDashboardObjectVO.Widget widget : detail.getWidgets()) {
            JSONObject setup = widget.getValue() == null ? null : widget.getValue().getSetup();
            if (WIDGET_SLIDER.equals(widget.getType()) && setup != null) {
                replaceSliderImages(widget, setup, images, uploaded);
                continue;
            }
            if (!WIDGET_IMAGE.equals(widget.getType()) || setup == null || !(setup.get(KEY_IMAGE_ADDRESS) instanceof String)) {
                continue;
            }
            String address = replaceUrl(setup.getString(KEY_IMAGE_ADDRESS), images, uploaded);
            setup.put(KEY_IMAGE_ADDRESS, address);
            // 源还会把 options.setup[4].value 一并改成新地址
            JSONObject options = widget.getOptions();
            JSONArray optionSetup = options == null || !(options.get("setup") instanceof List<?>)
                    ? null : options.getJSONArray("setup");
            if (optionSetup != null && optionSetup.size() > 4 && optionSetup.get(4) instanceof Map<?, ?>) {
                optionSetup.getJSONObject(4).put("value", address);
            }
        }
    }

    private static List<String> sliderImageKeys() {
        List<String> keys = new ArrayList<>(SLIDER_IMAGE_COUNT);
        for (int i = 1; i <= SLIDER_IMAGE_COUNT; i++) {
            keys.add("image" + i);
        }
        return keys;
    }

    /**
     * 轮播图片组件的图片槽位：setup 里的地址换成新地址，options.setup 里同名配置项的默认值一并更新（同图片组件的做法）
     */
    private void replaceSliderImages(AjDashboardObjectVO.Widget widget, JSONObject setup, Map<String, Path> images,
                                     Map<String, String> uploaded) throws IOException {
        JSONObject options = widget.getOptions();
        JSONArray optionSetup = options == null || !(options.get("setup") instanceof List<?>)
                ? null : options.getJSONArray("setup");
        for (String key : sliderImageKeys()) {
            if (!(setup.get(key) instanceof String)) {
                continue;
            }
            String address = replaceUrl(setup.getString(key), images, uploaded);
            setup.put(key, address);
            if (optionSetup == null) {
                continue;
            }
            for (int i = 0; i < optionSetup.size(); i++) {
                if (optionSetup.get(i) instanceof Map<?, ?> && key.equals(optionSetup.getJSONObject(i).getString("name"))) {
                    optionSetup.getJSONObject(i).put("value", address);
                }
            }
        }
    }

    private String replaceUrl(String imageAddress, Map<String, Path> images, Map<String, String> uploaded) throws IOException {
        if (StrUtil.isBlank(imageAddress)) {
            return "";
        }
        String trimmed = imageAddress.trim();
        if (trimmed.length() < UUID_LENGTH) {
            return imageAddress;
        }
        String fileId = trimmed.substring(trimmed.length() - UUID_LENGTH);
        String newUrl = uploaded.get(fileId);
        if (newUrl == null) {
            Path file = images.get(fileId);
            if (file == null) {
                return imageAddress;
            }
            byte[] content = Files.readAllBytes(file);
            String ext = detectImageExt(content);
            if (ext == null) {
                throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "图片 " + fileId + " 不是支持的图片格式");
            }
            newUrl = fileApi.createFile(content, fileId + "." + ext);
            if (StrUtil.isBlank(newUrl)) {
                return imageAddress;
            }
            uploaded.put(fileId, newUrl);
        }
        return newUrl;
    }

}
