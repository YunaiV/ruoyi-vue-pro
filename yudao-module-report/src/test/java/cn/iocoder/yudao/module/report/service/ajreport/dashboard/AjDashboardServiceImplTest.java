package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.io.NullOutputStream;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.xss.config.XssProperties;
import cn.iocoder.yudao.framework.xss.core.clean.JsoupXssCleaner;
import cn.iocoder.yudao.framework.xss.core.json.XssStringJsonDeserializer;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardWidgetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardWidgetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardFitModeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.AntPathMatcher;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_CREATE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_QUERY;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DATA_SET_SCRIPT;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.*;

/**
 * {@link AjDashboardServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({AjDashboardServiceImpl.class, AjReportServiceImpl.class, ValidationAutoConfiguration.class})
public class AjDashboardServiceImplTest extends BaseDbUnitTest {

    private static final String BG_URL = "http://files.test/bg.png";
    private static final String WIDGET_URL = "http://files.test/w.png";
    private static final String EVIL_URL = "http://evil.example/x.png";

    @Resource
    private AjDashboardServiceImpl dashboardService;
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjDashboardMapper dashboardMapper;
    @Resource
    private AjDashboardWidgetMapper widgetMapper;

    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private DataSource dataSource;

    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean // 删除报表时连带删除分享，本类不关心
    private AjShareService shareService;

    /**
     * 图片下载：静态方法，按测试用例打桩
     */
    private MockedStatic<AjDashboardImageUtils> imageUtilsMock;

    @BeforeEach
    public void setUp() {
        imageUtilsMock = mockStatic(AjDashboardImageUtils.class);
    }

    @AfterEach
    public void tearDown() {
        imageUtilsMock.close();
    }

    /**
     * 按报表编码统计行数，绕过逻辑删除过滤
     */
    private int countRows(String table, String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"" + table + "\""
                + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 模拟设计器：带上详情里的版本号保存
     */
    private AjDashboardObjectVO sampleObject(String reportCode, Integer version) {
        AjDashboardObjectVO object = sampleObject(reportCode);
        object.getDashboard().setVersion(version);
        return object;
    }

    // ========== 保存、读取 ==========

    private static AjDashboardObjectVO sampleObject(String reportCode) {
        return JSON.parseObject("{\"reportCode\":\"" + reportCode + "\","
                + "\"dashboard\":{\"title\":\"T\",\"width\":1920,\"height\":1080,\"backgroundColor\":\"#000\","
                + "\"backgroundImageUrl\":\"\",\"presetLine\":\"[]\",\"refreshSeconds\":0},"
                + "\"widgets\":["
                + "{\"type\":\"widget-text\",\"value\":{\"setup\":{\"a\":1},\"data\":{\"setCode\":\"s1\",\"chartType\":\"widget-barchart\"},"
                + "\"position\":{\"x\":1},\"collapse\":{\"c\":true}},\"options\":{\"k\":\"v\"}},"
                + "{\"type\":\"widget-empty\",\"value\":{}}]}", AjDashboardObjectVO.class);
    }

    @Test
    public void testSaveDashboard_create() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);

        // 调用，并断言返回值
        assertEquals(0, dashboardService.saveDashboard(sampleObject("scr"))); // 首次保存不带版本号，返回新版本号

        // 断言：大屏主表、组件表落库内容，组件按顺序排序，JSON 列原样保存
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("scr");
        assertEquals("T", dashboard.getTitle());
        assertEquals(1920, dashboard.getWidth());
        assertEquals(0, dashboard.getVersion());
        assertFalse(dashboard.getDeleted());
        List<AjDashboardWidgetDO> widgets = widgetMapper.selectListByReportCode("scr");
        assertEquals(2, widgets.size());
        assertEquals("widget-text", widgets.get(0).getType());
        assertEquals(1, widgets.get(0).getSort());
        assertEquals(2, widgets.get(1).getSort());
        assertEquals("{\"a\":1}", widgets.get(0).getSetup());
        assertEquals("{\"x\":1}", widgets.get(0).getPosition());
        assertEquals("{\"c\":true}", widgets.get(0).getCollapse());
        assertEquals("{\"k\":\"v\"}", widgets.get(0).getOptions());
        assertFalse(widgets.get(0).getDeleted());
    }

    @Test
    public void testSaveDashboard_emptyJsonStoredAsEmptyString() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);

        // 调用
        dashboardService.saveDashboard(sampleObject("scr"));

        // 断言
        // 第二个组件的 value 为空对象、options 为 null：5 个 JSON 列存空串，不是 NULL
        AjDashboardWidgetDO widget = widgetMapper.selectListByReportCode("scr").get(1);
        assertEquals("", widget.getSetup());
        assertEquals("", widget.getData());
        assertEquals("", widget.getCollapse());
        assertEquals("", widget.getPosition());
        assertEquals("", widget.getOptions());
    }

    @Test
    public void testSaveDashboard_deleteThenInsert() {
        // mock 数据：保存一次，记下旧大屏和旧组件编号
        insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));
        AjDashboardDO first = dashboardMapper.selectByReportCode("scr");
        Set<Long> oldWidgetIds = new HashSet<>();
        widgetMapper.selectListByReportCode("scr").forEach(w -> oldWidgetIds.add(w.getId()));
        // 另一个大屏的组件不受影响
        insertReport(reportMapper, "other", SCREEN);
        insertWidget(widgetMapper, "other", "widget-x", "{}", 1);

        // 第二次保存：只剩一个组件，标题改了
        AjDashboardObjectVO second = sampleObject("scr", first.getVersion());
        second.getDashboard().setTitle("T2");
        second.setWidgets(second.getWidgets().subList(0, 1));
        assertEquals(1, dashboardService.saveDashboard(second));

        // 断言：大屏被更新而不是新建，旧组件逻辑删除、新组件重新插入，其他大屏不受影响
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("scr");
        assertEquals(first.getId(), dashboard.getId());
        assertEquals("T2", dashboard.getTitle());
        assertEquals(1, dashboard.getVersion()); // 更新而不是新建；组件替换不额外改版本号
        List<AjDashboardWidgetDO> widgets = widgetMapper.selectListByReportCode("scr");
        assertEquals(1, widgets.size());
        assertFalse(oldWidgetIds.contains(widgets.get(0).getId())); // 旧组件逻辑删除，新行是新插入的
        for (Long oldId : oldWidgetIds) {
            assertNull(widgetMapper.selectById(oldId));
        }
        assertEquals(2, countRows("report_aj_dashboard_widget", "scr", true));
        assertEquals(1, countRows("report_aj_dashboard_widget", "scr", false));
        assertEquals(1, countRows("report_aj_dashboard", "scr", false));
        assertEquals(1, widgetMapper.selectListByReportCode("other").size());
    }

    @Test
    public void testSaveDashboard_versionConflict_staleVersion() {
        // mock 数据：登记报表，已保存版本 0 的大屏
        insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));
        // 两个人都打开了版本 0：先保存的成功，后保存的冲突，且不改动大屏和组件
        AjDashboardObjectVO first = sampleObject("scr", 0);
        first.getDashboard().setTitle("先保存");
        assertEquals(1, dashboardService.saveDashboard(first));
        AjDashboardObjectVO stale = sampleObject("scr", 0);
        stale.getDashboard().setTitle("后保存");
        stale.setWidgets(stale.getWidgets().subList(0, 1));

        // 调用，并断言异常：带旧版本号保存，冲突
        assertServiceException(() -> dashboardService.saveDashboard(stale), AJ_DATA_VERSION_CONFLICT);

        // 断言：大屏和组件都没有被改动
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("scr");
        assertEquals("先保存", dashboard.getTitle());
        assertEquals(1, dashboard.getVersion());
        assertEquals(2, widgetMapper.selectListByReportCode("scr").size());
        // 带着保存返回的新版本号可以继续保存
        assertEquals(2, dashboardService.saveDashboard(sampleObject("scr", 1)));
    }

    @Test
    public void testSaveDashboard_versionConflict_firstSaveRace() {
        // mock 数据：登记报表，还没有大屏
        insertReport(reportMapper, "scr", SCREEN);
        // 两个人打开时都还没有大屏（版本号为空）：先保存的新建成功，后保存的冲突，不会出现第二条大屏
        dashboardService.saveDashboard(sampleObject("scr"));
        AjDashboardObjectVO late = sampleObject("scr");
        late.getDashboard().setTitle("后保存");

        // 调用，并断言异常：后到的首次保存冲突
        assertServiceException(() -> dashboardService.saveDashboard(late), AJ_DATA_VERSION_CONFLICT);

        // 断言：仍然只有一条大屏，内容是先保存的
        assertEquals(1, countRows("report_aj_dashboard", "scr", false));
        assertEquals("T", dashboardMapper.selectByReportCode("scr").getTitle());
    }

    @Test
    public void testSaveDashboard_versionConflict_dashboardDeleted() {
        // mock 数据：保存版本 0 的大屏，然后删除报表并同编码重建
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));
        // 设计器拿着版本 0 时，报表被删除后同编码重建：旧版本号不能覆盖到新报表上
        reportService.deleteReport(report.getId());
        insertReport(reportMapper, "scr", SCREEN);

        // 调用，并断言异常：旧版本号不能覆盖到新报表，且没有落库
        assertServiceException(() -> dashboardService.saveDashboard(sampleObject("scr", 0)), AJ_DATA_VERSION_CONFLICT);
        assertEquals(0, countRows("report_aj_dashboard", "scr", false));
        assertEquals(0, countRows("report_aj_dashboard_widget", "scr", false));
    }

    @Test
    public void testSaveDashboard_ignoresClientIdAndAudit() {
        // mock 数据：先保存一次
        insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));
        // 伪造的 id、时间：以服务端为准
        AjDashboardObjectVO second = sampleObject("scr", 0);
        second.getDashboard().setId(12345L);
        second.getDashboard().setCreateTime(LocalDateTime.of(1970, 1, 1, 0, 0));
        second.getDashboard().setUpdateTime(LocalDateTime.of(1970, 1, 1, 0, 0));

        // 调用
        dashboardService.saveDashboard(second);

        // 断言：id、时间以服务端为准
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("scr");
        assertNotEquals(12345L, dashboard.getId());
        assertEquals(1, dashboard.getVersion());
        assertTrue(dashboard.getCreateTime().getYear() > 1970);
        assertTrue(dashboard.getUpdateTime().getYear() > 1970);
    }

    @Test
    public void testSaveDashboard_linkageByWidgetId() {
        // mock 数据
        // 联动配置在 setup.componentLinkage 里，按组件的 setup.widgetId 关联，不依赖数据库编号：整组替换后仍然有效
        insertReport(reportMapper, "scr", SCREEN);
        AjDashboardObjectVO object = JSON.parseObject("{\"reportCode\":\"scr\",\"dashboard\":{\"title\":\"T\"},\"widgets\":["
                + "{\"type\":\"widget-select\",\"value\":{\"setup\":{\"widgetId\":\"w-src\",\"componentLinkage\":"
                + "[{\"widgetId\":\"w-dst\",\"paramsConfig\":[{\"originKey\":\"value\",\"targetKey\":\"area\"}]}]}}},"
                + "{\"type\":\"widget-barchart\",\"value\":{\"setup\":{\"widgetId\":\"w-dst\"},"
                + "\"data\":{\"dataType\":\"dynamicData\",\"dynamicData\":{\"setCode\":\"s1\"}}}}]}", AjDashboardObjectVO.class);
        // 调用：保存两次，第二次组件的数据库编号全部更换
        dashboardService.saveDashboard(object);
        Long oldId = widgetMapper.selectListByReportCode("scr").get(0).getId();
        object.getDashboard().setVersion(0);
        dashboardService.saveDashboard(object); // 再保存一次：组件数据库编号全部更换

        // 断言：联动配置按 widgetId 关联，重新保存后仍然有效，数据集引用来自未删除的组件
        List<AjDashboardObjectVO.Widget> widgets = dashboardService.getDashboard("scr").getDashboard().getWidgets();
        assertNotEquals(oldId, widgetMapper.selectListByReportCode("scr").get(0).getId());
        JSONObject linkage = widgets.get(0).getValue().getSetup().getJSONArray("componentLinkage").getJSONObject(0);
        assertEquals("w-dst", linkage.getString("widgetId"));
        assertEquals("area", linkage.getJSONArray("paramsConfig").getJSONObject(0).getString("targetKey"));
        assertEquals("w-dst", widgets.get(1).getValue().getSetup().getString("widgetId"));
        // 数据集引用来自未删除的组件
        assertEquals(Collections.singleton("s1"), dashboardService.getReferencedSetCodes("scr"));
    }

    @Test
    public void testDeleteReport_thenRecreate_noOldDashboard() {
        // mock 数据
        // 报表删除时大屏、组件逻辑删除；同编码重建后读不到旧大屏、旧组件，可以重新首次保存
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));
        reportService.deleteReport(report.getId());
        assertEquals(1, countRows("report_aj_dashboard", "scr", true));
        assertEquals(2, countRows("report_aj_dashboard_widget", "scr", true));

        // mock 数据：同编码重建报表
        insertReport(reportMapper, "scr", SCREEN);

        // 调用，并断言：读不到旧大屏、旧组件，可以重新首次保存
        assertNull(dashboardService.getDashboard("scr").getDashboard());
        assertTrue(dashboardService.getReferencedSetCodes("scr").isEmpty());
        assertServiceException(() -> dashboardService.exportDashboard("scr", 1), AJ_DASHBOARD_NOT_DESIGNED);
        AjDashboardObjectVO object = sampleObject("scr");
        object.setWidgets(object.getWidgets().subList(0, 1));
        assertEquals(0, dashboardService.saveDashboard(object));
        assertEquals(1, dashboardService.getDashboard("scr").getDashboard().getWidgets().size());
        assertEquals(1, countRows("report_aj_dashboard", "scr", false));
    }

    @Test
    public void testSaveDashboard_deletedReportNotExists() {
        // mock 数据：报表已被逻辑删除
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        reportService.deleteReport(report.getId());
        // 调用，并断言异常
        assertServiceException(() -> dashboardService.saveDashboard(sampleObject("scr")), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testSaveDashboard_validation() {
        // 调用，并断言异常：依次校验报表不存在、报表类型不是大屏，失败时不落库
        // 报表不存在
        assertServiceException(() -> dashboardService.saveDashboard(sampleObject("none")), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> dashboardService.saveDashboard(sampleObject("")), AJ_REPORT_NOT_EXISTS);
        // 类型不是大屏
        insertReport(reportMapper, "xls", EXCEL);
        assertServiceException(() -> dashboardService.saveDashboard(sampleObject("xls")),
                AJ_DASHBOARD_REPORT_TYPE_INVALID, "xls");
        // 校验失败不留下任何数据
        assertNull(dashboardMapper.selectByReportCode("xls"));
        assertTrue(widgetMapper.selectListByReportCode("xls").isEmpty());
    }

    @Test
    public void testObjectVO_validation() {
        // 调用，并断言
        // 保存接口的必填由 VO 的校验注解负责（Controller 上 @Valid）
        ValidationUtils.validate(sampleObject("scr"));
        AjDashboardObjectVO noReportCode = sampleObject("");
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(noReportCode));
        AjDashboardObjectVO noDashboard = sampleObject("scr");
        noDashboard.setDashboard(null);
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(noDashboard));
        AjDashboardObjectVO noWidgets = sampleObject("scr");
        noWidgets.setWidgets(null);
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(noWidgets));
        // 字段长度同表列长度：标题、背景图片地址 254，组件类型 50；刚好等于上限可以
        AjDashboardObjectVO atLimit = sampleObject(StrUtil.repeat('a', 50));
        atLimit.getDashboard().setTitle(StrUtil.repeat('t', 254)).setBackgroundImageUrl(StrUtil.repeat('u', 254));
        atLimit.getWidgets().get(0).setType(StrUtil.repeat('w', 50));
        ValidationUtils.validate(atLimit);
        assertViolation(sampleObject(StrUtil.repeat('a', 51)), "报表编码长度不能超过 50 个字符");
        AjDashboardObjectVO longTitle = sampleObject("scr");
        longTitle.getDashboard().setTitle(StrUtil.repeat('t', 255));
        assertViolation(longTitle, "看板标题长度不能超过 254 个字符");
        AjDashboardObjectVO longBackground = sampleObject("scr");
        longBackground.getDashboard().setBackgroundImageUrl(StrUtil.repeat('u', 255));
        assertViolation(longBackground, "背景图片地址长度不能超过 254 个字符");
        AjDashboardObjectVO longType = sampleObject("scr");
        longType.getWidgets().get(1).setType(StrUtil.repeat('w', 51));
        assertViolation(longType, "组件类型长度不能超过 50 个字符");
    }

    private static void assertViolation(AjDashboardObjectVO object, String message) {
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(object));
        assertEquals(1, ex.getConstraintViolations().size());
        assertEquals(message, ex.getConstraintViolations().iterator().next().getMessage());
    }

    @Test
    public void testGetDashboard_notExists_returnsEmptyObject() {
        // 调用，并断言：报表或大屏不存在都返回空对象
        // 报表目录里没有该编码，和大屏主表还没有记录，都返回空对象（同源）
        AjDashboardObjectVO none = dashboardService.getDashboard("none");
        assertNull(none.getReportCode());
        assertNull(none.getDashboard());
        assertNull(none.getWidgets());

        // mock 数据：登记报表，但还没有保存大屏
        insertReport(reportMapper, "scr", SCREEN);
        // 调用，并断言：同样返回空对象
        AjDashboardObjectVO notDesigned = dashboardService.getDashboard("scr");
        assertNull(notDesigned.getReportCode());
        assertNull(notDesigned.getDashboard());
    }

    @Test
    public void testGetDashboard_success() {
        // mock 数据：保存大屏
        insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));

        // 调用
        AjDashboardObjectVO result = dashboardService.getDashboard("scr");

        // 断言
        assertEquals("scr", result.getReportCode());
        assertNull(result.getWidgets()); // 同源：组件在 dashboard.widgets 里
        assertEquals("T", result.getDashboard().getTitle());
        assertEquals(0, result.getDashboard().getVersion());
        assertNotNull(result.getDashboard().getCreateTime());
        assertEquals(2, result.getDashboard().getWidgets().size());
        assertEquals("widget-text", result.getDashboard().getWidgets().get(0).getType());
        assertEquals(1, result.getDashboard().getWidgets().get(0).getValue().getSetup().getIntValue("a"));
        assertEquals("s1", result.getDashboard().getWidgets().get(0).getValue().getData().getString("setCode"));
        assertEquals("v", result.getDashboard().getWidgets().get(0).getOptions().getString("k"));
        // 空串的 JSON 列读成空对象；options 空串读成 null（同源）
        assertTrue(result.getDashboard().getWidgets().get(1).getValue().getSetup().isEmpty());
        assertNull(result.getDashboard().getWidgets().get(1).getOptions());
    }

    @Test
    public void testGetDashboard_jacksonJsonShape() {
        // 接口走 Jackson：内嵌的 Dashboard、Widget、WidgetValue 可绑定，动态 JSON、版本号、时间照常输出
        // mock 数据：登记报表，保存按 Jackson 解析出来的请求
        insertReport(reportMapper, "scr", SCREEN);
        AjDashboardObjectVO request = JsonUtils.parseObject("{\"reportCode\":\"scr\","
                + "\"dashboard\":{\"title\":\"T\",\"backgroundImageUrl\":\"/bg.png\"},"
                + "\"widgets\":[{\"type\":\"widget-text\",\"value\":{\"setup\":{\"a\":1,\"n\":{\"b\":[1,2]}}},"
                + "\"options\":{\"k\":\"v\"}}]}", AjDashboardObjectVO.class);
        assertInstanceOf(JSONObject.class, request.getWidgets().get(0).getValue().getSetup());
        dashboardService.saveDashboard(request);

        // 调用：按接口方式用 Jackson 序列化读取结果
        JSONObject json = JSON.parseObject(JsonUtils.toJsonString(dashboardService.getDashboard("scr")));
        JSONObject dashboard = json.getJSONObject("dashboard");
        // 断言：版本号、时间、动态 JSON 照常输出
        assertEquals(0, dashboard.getIntValue("version"));
        assertNotNull(dashboard.get("createTime"));
        assertEquals("/bg.png", dashboard.getString("backgroundImageUrl"));
        JSONObject widget = dashboard.getJSONArray("widgets").getJSONObject(0);
        assertEquals("widget-text", widget.getString("type"));
        assertEquals(2, widget.getJSONObject("value").getJSONObject("setup").getJSONObject("n").getJSONArray("b").getIntValue(1));
        assertEquals("v", widget.getJSONObject("options").getString("k"));
    }

    // ========== 适配方式 ==========

    @Test
    public void testSaveDashboard_fitModeSavedReadAndCopied() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);
        AjDashboardObjectVO object = sampleObject("scr");
        object.getDashboard().setFitMode(AjDashboardFitModeEnum.HEIGHT.getMode());

        // 调用：保存带适配方式的大屏
        dashboardService.saveDashboard(object);

        // 断言：作为普通字段按整数落库、回读；复制报表时随大屏一起复制
        assertEquals(3, dashboardMapper.selectByReportCode("scr").getFitMode());
        assertEquals(3, dashboardService.getDashboard("scr").getDashboard().getFitMode());
        dashboardService.copyDashboard("scr", "scr_copy");
        assertEquals(3, dashboardService.getDashboard("scr_copy").getDashboard().getFitMode());

        // 调用：再保存，不带适配方式
        dashboardService.saveDashboard(sampleObject("scr", 0));
        // 断言：同其他为空的字段，修改时不更新该列，保留原值
        assertEquals(3, dashboardMapper.selectByReportCode("scr").getFitMode());
    }

    @Test
    public void testSaveDashboard_fitModeNullUsesColumnDefault() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);

        // 调用：首次保存不带适配方式
        dashboardService.saveDashboard(sampleObject("scr"));

        // 断言：由库列默认值写入等比居中，回读即库里的值
        assertEquals(AjDashboardFitModeEnum.CONTAIN.getMode(), dashboardMapper.selectByReportCode("scr").getFitMode());
        assertEquals(AjDashboardFitModeEnum.CONTAIN.getMode(), dashboardService.getDashboard("scr").getDashboard().getFitMode());
    }

    @Test
    public void testObjectVO_validation_fitMode() {
        // 调用，并断言：五种取值、为空都可以保存
        for (Integer fitMode : new Integer[]{1, 2, 3, 4, 5, null}) {
            AjDashboardObjectVO object = sampleObject("scr");
            object.getDashboard().setFitMode(fitMode);
            ValidationUtils.validate(object);
        }
        // 不认识的取值拒绝，不静默改成等比居中
        for (Integer fitMode : new Integer[]{0, 6}) {
            AjDashboardObjectVO invalid = sampleObject("scr");
            invalid.getDashboard().setFitMode(fitMode);
            assertViolation(invalid, "适配方式必须是 [1, 2, 3, 4, 5]");
        }
    }

    @Test
    public void testExportThenImport_fitMode() throws IOException {
        // mock 数据：保存宽度自适应的大屏；目标报表已有拉伸铺满的大屏
        insertReport(reportMapper, "scr", SCREEN);
        AjDashboardObjectVO object = sampleObject("scr");
        object.getDashboard().setFitMode(AjDashboardFitModeEnum.FLUID.getMode());
        dashboardService.saveDashboard(object);
        insertReport(reportMapper, "target", SCREEN);
        AjDashboardObjectVO target = sampleObject("target");
        target.getDashboard().setFitMode(AjDashboardFitModeEnum.FILL.getMode());
        dashboardService.saveDashboard(target);

        // 调用：导出（包含数据集）
        Map<String, byte[]> exported = readZip(dashboardService.exportDashboard("scr", 1));
        // 断言：dashboard.json 的 dashboard 里带整数的 fitMode
        String top = exported.keySet().iterator().next().split("/")[0];
        byte[] dashboardJson = exported.get(top + "/dashboard.json");
        assertEquals(5, JSON.parseObject(new String(dashboardJson, StandardCharsets.UTF_8))
                .getJSONObject("dashboard").get("fitMode"));

        // 调用：导入到目标报表
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", dashboardJson);
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：覆盖为文件里的适配方式
        assertEquals(5, dashboardService.getDashboard("target").getDashboard().getFitMode());

        // 调用：导入 AJ-Report 导出的文件（没有 fitMode）
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "导入的", "")));
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：其他字段已覆盖，适配方式同修改时为空的字段，保留原值
        assertEquals("导入的", dashboardMapper.selectByReportCode("target").getTitle());
        assertEquals(5, dashboardMapper.selectByReportCode("target").getFitMode());

        // 调用：文件里的适配方式不认识，并断言异常：按导入文件不合法拒绝，不写入
        entries.put("top/dashboard.json", utf8("{\"dashboard\":{\"title\":\"坏的\",\"fitMode\":9},\"widgets\":[]}"));
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "dashboard.json 适配方式必须是 [1, 2, 3, 4, 5]");
        // 调用：文件里的适配方式不是整数（如 contain），并断言异常：按导入文件不合法拒绝，不写入
        entries.put("top/dashboard.json", utf8("{\"dashboard\":{\"title\":\"坏的\",\"fitMode\":\"contain\"},\"widgets\":[]}"));
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "dashboard.json 不是合法的大屏配置");
        assertEquals("导入的", dashboardMapper.selectByReportCode("target").getTitle());
    }

    // ========== 取数 ==========

    private void mockData(String setCode, JSONObject... rows) {
        when(dataSetService.getDataSetDataPage(eq(setCode), any())).thenReturn(new PageResult<>(Arrays.asList(rows), (long) rows.length));
    }

    private static JSONObject row(Object... kv) {
        JSONObject row = new JSONObject();
        for (int i = 0; i < kv.length; i += 2) {
            row.put((String) kv[i], kv[i + 1]);
        }
        return row;
    }

    private static AjDashboardChartReqVO chartReq(String chartType, String setCode) {
        AjDashboardChartReqVO reqVO = new AjDashboardChartReqVO();
        reqVO.setChartType(chartType);
        reqVO.setSetCode(setCode);
        return reqVO;
    }

    @Test
    public void testGetChartDataList() {
        // mock 方法：数据集返回两行
        mockData("s1", row("xAxis", "a", "value", 1), row("xAxis", "b", "value", 2));
        // 准备参数
        AjDashboardChartReqVO reqVO = chartReq("widget-barchart", "s1");
        reqVO.setContextData(Collections.singletonMap("p", "v"));

        // 调用
        List<Map<String, Object>> data = dashboardService.getChartDataList(reqVO);

        // 断言
        // 同源：取数结果原样返回，不按图表类型转换
        assertEquals(2, data.size());
        assertEquals("b", data.get(1).get("xAxis"));
        assertEquals(2, data.get(1).get("value"));
        verify(dataSetService).getDataSetDataPage("s1", reqVO.getContextData());
        // 图表类型不认识也照常取数（不再有图表策略）
        mockData("s2", row("value", 50));
        assertEquals(50, dashboardService.getChartDataList(chartReq("widget-unknown", "s2")).get(0).get("value"));
        assertEquals(50, dashboardService.getChartDataList(chartReq(null, "s2")).get(0).get("value"));
    }

    @Test
    public void testGetChartDataList_jacksonJsonShape() {
        // 接口走 Jackson：数据行输出为普通 JSON 对象数组，同改造前
        // mock 方法：数据集返回一行
        mockData("s1", row("xAxis", "a", "value", 1));
        // 调用，并断言：数据行序列化为普通 JSON 对象数组
        assertEquals("[{\"xAxis\":\"a\",\"value\":1}]",
                JsonUtils.toJsonString(dashboardService.getChartDataList(chartReq("widget-barchart", "s1"))));
    }

    private AjDashboardChartReqVO timeLineReq(String particles, String start, String end) {
        AjDashboardChartReqVO reqVO = chartReq("widget-barchart", "t1");
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("day", particles);
        properties.put("cnt", "yAxis");
        reqVO.setChartProperties(properties);
        Map<String, Object> context = new HashMap<>();
        context.put("startTime", start);
        context.put("endTime", end);
        reqVO.setContextData(context);
        return reqVO;
    }

    private static List<Object> column(List<Map<String, Object>> data, String key) {
        List<Object> values = new ArrayList<>();
        data.forEach(row -> values.add(row.get(key)));
        return values;
    }

    @Test
    public void testGetChartDataList_timeLineFilledByDay() {
        // mock 方法：数据集只有 01-01、01-03 两天的数据
        mockData("t1", row("day", "2024-01-01", "cnt", 5), row("day", "2024-01-03", "cnt", 7));
        // 准备参数：按天补全 01-01 到 01-04
        AjDashboardChartReqVO reqVO = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-04 00:00:00");

        // 调用
        List<Map<String, Object>> data = dashboardService.getChartDataList(reqVO);

        // 断言：缺失的日期补行，其余字段为 0
        assertEquals(Arrays.asList("2024-01-01", "2024-01-02", "2024-01-03", "2024-01-04"), column(data, "day"));
        assertEquals(Arrays.asList(5, 0, 7, 0), column(data, "cnt")); // 补数据：其余字段为 0
        assertEquals(data.get(0).keySet(), data.get(1).keySet()); // 补的行字段同第一行
        // 请求对象不被改写
        assertNull(reqVO.getStartTime());
        assertNull(reqVO.getEndTime());
    }

    @Test
    public void testGetChartDataList_timeLineByMonthYearAndHour() {
        // mock 方法：只有 2024-02 有数据
        mockData("t1", row("day", "2024-02", "cnt", 1));
        // 调用：按月补全
        List<Map<String, Object>> months = dashboardService.getChartDataList(
                timeLineReq("xAxis-month", "2024-01-15 10:00:00", "2024-03-20 10:00:00"));
        // 断言
        assertEquals(Arrays.asList("2024-01", "2024-02", "2024-03"), column(months, "day"));
        assertEquals(Arrays.asList(0, 1, 0), column(months, "cnt"));

        // mock 方法：只有 2023 年有数据
        mockData("t1", row("day", "2023", "cnt", 2));
        // 调用：按年补全
        List<Map<String, Object>> years = dashboardService.getChartDataList(
                timeLineReq("xAxis-year", "2022-06-01 00:00:00", "2024-01-01 00:00:00"));
        // 断言
        assertEquals(Arrays.asList("2022", "2023", "2024"), column(years, "day"));
        assertEquals(Arrays.asList(0, 2, 0), column(years, "cnt"));

        // mock 方法：只有 2024-01-01 01 点有数据
        mockData("t1", row("day", "2024-01-01 01", "cnt", 9));
        // 调用：按小时补全
        List<Map<String, Object>> hours = dashboardService.getChartDataList(
                timeLineReq("xAxis-hour", "2024-01-01 00:10:00", "2024-01-01 02:50:00"));
        // 断言
        assertEquals(Arrays.asList("2024-01-01 00", "2024-01-01 01", "2024-01-01 02"), column(hours, "day"));
        assertEquals(Arrays.asList(0, 9, 0), column(hours, "cnt"));
    }

    @Test
    public void testGetChartDataList_timeLineByMinute() {
        // mock 方法：只有 23:59 有数据
        mockData("t1", row("day", "2024-01-01 23:59", "cnt", 4));
        // 调用：按分钟补全，跨天
        List<Map<String, Object>> minutes = dashboardService.getChartDataList(
                timeLineReq("xAxis-minute", "2024-01-01 23:58:30", "2024-01-02 00:01:10"));
        // 断言：秒数不参与，跨天连续
        assertEquals(Arrays.asList("2024-01-01 23:58", "2024-01-01 23:59", "2024-01-02 00:00", "2024-01-02 00:01"),
                column(minutes, "day"));
        assertEquals(Arrays.asList(0, 4, 0, 0), column(minutes, "cnt"));

        // 调用：匿名分享时按分钟补全超过点数上限，原样返回
        List<Map<String, Object>> share = dashboardService.getChartDataListForShare(
                timeLineReq("xAxis-minute", "2024-01-01 00:00:00", "2024-01-08 00:00:00"));
        // 断言
        assertEquals(1, share.size());
    }

    @Test
    public void testGetChartDataList_timeLineMinuteBudget() {
        // mock 方法
        mockData("t1", row("day", "2024-01-01 00:00", "cnt", 1));
        // 调用：管理后台按分钟补全，恰好 10000 个点（00:00 起 9999 分钟后为 01-07 22:39），照常补全
        List<Map<String, Object>> full = dashboardService.getChartDataList(
                timeLineReq("xAxis-minute", "2024-01-01 00:00:00", "2024-01-07 22:39:59"));
        // 断言
        assertEquals(AjDashboardServiceImpl.SHARE_MAX_TIMELINE_POINTS, full.size());
        assertEquals("2024-01-07 22:39", full.get(full.size() - 1).get("day"));

        // 调用：多一个点（10001），超过点数上限，原样返回实际取数
        List<Map<String, Object>> over = dashboardService.getChartDataList(
                timeLineReq("xAxis-minute", "2024-01-01 00:00:00", "2024-01-07 22:40:00"));
        // 断言
        assertEquals(1, over.size());
        assertEquals("2024-01-01 00:00", over.get(0).get("day"));

        // 调用：按天补全超过 10000 个点（1990-01-01 到 2024-01-01），管理后台仍同源不限制
        mockData("t1", row("day", "2000-01-01", "cnt", 1));
        List<Map<String, Object>> days = dashboardService.getChartDataList(
                timeLineReq("xAxis-day", "1990-01-01 00:00:00", "2024-01-01 00:00:00"));
        // 断言：34 年 12418 天，加终点
        assertEquals(12419, days.size());
    }

    @Test
    public void testGetChartDataList_timeLineMinuteWithSeconds() {
        // mock 方法：数据库 datetime 取出的 Timestamp、带秒文本、ISO 文本、已是分钟的文本；同一分钟两行；一行时间认不出
        mockData("t1",
                row("day", Timestamp.valueOf("2024-01-01 10:00:59"), "cnt", 1, "region", "华东"),
                row("day", "2024-01-01 10:00:05", "cnt", 2, "region", "华南"),
                row("day", "2024-01-01 10:02:30.0", "cnt", 3, "region", "华北"),
                row("day", "2024-01-01T10:03:00+08:00", "cnt", 4, "region", "西南"),
                row("day", "2024-01-01 10:04", "cnt", 5, "region", "东北"),
                row("day", "无效时间", "cnt", 9, "region", "坏数据"));
        // 调用：按分钟补全 10:00 到 10:05
        List<Map<String, Object>> data = dashboardService.getChartDataList(
                timeLineReq("xAxis-minute", "2024-01-01 10:00:00", "2024-01-01 10:05:00"));

        // 断言：按分钟归桶，时间字段输出为分钟（同补的点），同一分钟两行都保留、其余字段不变；认不出的行不参与
        assertEquals(Arrays.asList("2024-01-01 10:00", "2024-01-01 10:00", "2024-01-01 10:01", "2024-01-01 10:02",
                "2024-01-01 10:03", "2024-01-01 10:04", "2024-01-01 10:05"), column(data, "day"));
        assertEquals(Arrays.asList(1, 2, 0, 3, 4, 5, 0), column(data, "cnt"));
        assertEquals(Arrays.asList("华东", "华南", 0, "华北", "西南", "东北", 0), column(data, "region"));

        // 调用：超过点数上限时原样返回实际取数（时间字段不改）
        List<Map<String, Object>> over = dashboardService.getChartDataList(
                timeLineReq("xAxis-minute", "2024-01-01 00:00:00", "2024-01-08 00:00:00"));
        // 断言
        assertEquals(6, over.size());
        assertEquals("2024-01-01 10:00:05", over.get(1).get("day"));

        // 调用：其他颗粒度不变，仍按时间字段原值精确匹配（带秒的行匹配不上按天的点）
        List<Map<String, Object>> days = dashboardService.getChartDataList(
                timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-01 00:00:00"));
        // 断言
        assertEquals(Collections.singletonList(0), column(days, "cnt"));
    }

    @Test
    public void testGetChartDataList_timeLineSameUnitAndDuplicateRows() {
        // 起止在同一天：只有一个点（源先加一步再比较，这种情况死循环）
        // mock 方法：同一天有两行数据
        mockData("t1", row("day", "2024-01-01", "cnt", 1), row("day", "2024-01-01", "cnt", 2));
        // 调用：起止在同一天
        List<Map<String, Object>> data = dashboardService.getChartDataList(
                timeLineReq("xAxis-day", "2024-01-01 08:00:00", "2024-01-01 20:00:00"));
        // 同一时间点的多行都保留（同源）
        assertEquals(Arrays.asList(1, 2), column(data, "cnt"));
    }

    @Test
    public void testGetChartDataList_timeLineLeapDay() {
        // 有效的闰日照常补全
        // mock 方法
        mockData("t1", row("day", "2024-02-29", "cnt", 3));
        // 调用
        List<Map<String, Object>> data = dashboardService.getChartDataList(
                timeLineReq("xAxis-day", "2024-02-28 00:00:00", "2024-03-01 00:00:00"));
        // 断言
        assertEquals(Arrays.asList("2024-02-28", "2024-02-29", "2024-03-01"), column(data, "day"));
        assertEquals(Arrays.asList(0, 3, 0), column(data, "cnt"));
    }

    @Test
    public void testGetChartDataList_timeLineRangeFromRequest() {
        // contextData 不带起止时间时，取请求里的 startTime、endTime；contextData 同时带时以 contextData 为准
        // mock 方法
        mockData("t1", row("day", "2024-01-01", "cnt", 5));
        // 准备参数：contextData 不带起止时间，起止取请求里的
        AjDashboardChartReqVO reqVO = timeLineReq("xAxis-day", null, null);
        reqVO.setContextData(Collections.singletonMap("p", "v"));
        reqVO.setStartTime("2024-01-01 00:00:00");
        reqVO.setEndTime("2024-01-02 00:00:00");
        // 调用，并断言：用请求里的起止时间补全
        assertEquals(Arrays.asList("2024-01-01", "2024-01-02"), column(dashboardService.getChartDataList(reqVO), "day"));

        // 准备参数：contextData 与请求都带起止时间
        AjDashboardChartReqVO both = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-03 00:00:00");
        both.setStartTime("2024-01-01 00:00:00");
        both.setEndTime("2024-01-02 00:00:00");
        // 调用，并断言：以 contextData 的 01-01 到 01-03 为准，共 3 个点
        assertEquals(3, dashboardService.getChartDataList(both).size());
    }

    @Test
    public void testGetChartDataListForShare_executesAsShare() {
        // mock 方法：数据集取数时记下是否在执行匿名分享的取数
        List<Boolean> shareFlags = new ArrayList<>();
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenAnswer(invocation -> {
            shareFlags.add(AjShareSecurityUtils.isShareExecution());
            return new PageResult<>(new ArrayList<JSONObject>(), 0L);
        });

        // 调用：匿名分享取数，再后台取数
        dashboardService.getChartDataListForShare(timeLineReq("xAxis-day", null, null));
        dashboardService.getChartDataList(timeLineReq("xAxis-day", null, null));

        // 断言：匿名分享的取数按匿名执行，结束后恢复，随后的后台取数不受影响
        assertEquals(Arrays.asList(true, false), shareFlags);
        assertFalse(AjShareSecurityUtils.isShareExecution());
    }

    // ========== 表格组件分页取数（上游跟进 UP-F23） ==========

    @Test
    public void testGetChartDataPage_tableOnly() {
        // mock 方法：数据集分页返回当页 2 行、总数 25
        when(dataSetService.getDataSetDataPageWithTotal(eq("t1"), any())).thenReturn(
                new PageResult<>(Arrays.asList(row("day", "2024-01-01", "cnt", 1), row("day", "2024-01-05", "cnt", 2)), 25L));
        // 准备参数：表格组件，带分页参数和时间轴属性、起止时间
        AjDashboardChartReqVO reqVO = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-31 00:00:00");
        reqVO.setChartType("widget-table");
        reqVO.getContextData().put("pageNo", 2);
        reqVO.getContextData().put("pageSize", 2);

        // 调用
        PageResult<Map<String, Object>> page = dashboardService.getChartDataPage(reqVO);

        // 断言：当页行、总数原样返回，不补全时间轴；分页参数随查询参数交给数据集
        assertEquals(25L, page.getTotal());
        assertEquals(2, page.getList().size());
        assertEquals("2024-01-05", page.getList().get(1).get("day"));
        verify(dataSetService).getDataSetDataPageWithTotal("t1", reqVO.getContextData());
        // JSON 形状为 {list, total}
        JSONObject json = JSON.parseObject(JsonUtils.toJsonString(page));
        assertEquals(new HashSet<>(Arrays.asList("list", "total")), json.keySet());
        assertEquals(25, json.getIntValue("total"));
        assertEquals(1, json.getJSONArray("list").getJSONObject(0).getIntValue("cnt"));

        // 调用，并断言异常：非表格组件（含空）不能分页取数，也不取数
        for (String chartType : new String[]{"widget-barchart", null, "", "WIDGET-TABLE"}) {
            AjDashboardChartReqVO other = chartReq(chartType, "t1");
            assertServiceException(() -> dashboardService.getChartDataPage(other), AJ_DASHBOARD_DATA_PAGE_TABLE_ONLY);
            assertServiceException(() -> dashboardService.getChartDataPageForShare(other), AJ_DASHBOARD_DATA_PAGE_TABLE_ONLY);
        }
        verify(dataSetService, times(1)).getDataSetDataPageWithTotal(any(), any());
        verify(dataSetService, never()).getDataSetDataPage(any(), any());
    }

    @Test
    public void testGetChartDataPageForShare_executesAsShare() {
        // mock 方法：数据集分页取数时记下是否在执行匿名分享的取数
        List<Boolean> shareFlags = new ArrayList<>();
        when(dataSetService.getDataSetDataPageWithTotal(eq("t1"), any())).thenAnswer(invocation -> {
            shareFlags.add(AjShareSecurityUtils.isShareExecution());
            return new PageResult<>(new ArrayList<JSONObject>(), 0L);
        });

        // 调用：匿名分享分页取数，再后台分页取数
        dashboardService.getChartDataPageForShare(chartReq("widget-table", "t1"));
        dashboardService.getChartDataPage(chartReq("widget-table", "t1"));

        // 断言：匿名分享的取数按匿名执行，结束后恢复
        assertEquals(Arrays.asList(true, false), shareFlags);
        assertFalse(AjShareSecurityUtils.isShareExecution());
    }

    @Test
    public void testGetChartDataList_timeLineNotApplied() {
        // mock 方法：数据集返回一行
        List<JSONObject> rows = Arrays.asList(row("day", "2024-01-01", "cnt", 5));
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(rows, 1L));
        // 调用，并断言
        // 没有起止时间、粒度不认识、起点晚于终点、时间格式不对：原样返回
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", null, null)));
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-week", "2024-01-01 00:00:00", "2024-01-04 00:00:00")));
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-04 00:00:00", "2024-01-01 00:00:00")));
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", "bad", "2024-01-01 00:00:00")));
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01", "2024-01-04 00:00:00")));
        // 形状正确但日期不存在：严格解析，不修正成 2024-02-29
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-02-30 00:00:00")));
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", "2023-02-29 00:00:00", "2023-03-01 00:00:00")));
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01 24:00:00", "2024-01-02 00:00:00")));
        // 数据为空（源会下标越界）、没有 chartProperties、没有 contextData：原样返回
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(new ArrayList<>(), 0L));
        assertTrue(dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-04 00:00:00")).isEmpty());
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(rows, 1L));
        AjDashboardChartReqVO noProperties = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-04 00:00:00");
        noProperties.setChartProperties(null);
        assertEquals(rows, dashboardService.getChartDataList(noProperties));
        AjDashboardChartReqVO noContext = timeLineReq("xAxis-day", null, null);
        noContext.setContextData(null);
        noContext.setStartTime("2024-01-01 00:00:00");
        noContext.setEndTime("2024-01-04 00:00:00");
        assertEquals(rows, dashboardService.getChartDataList(noContext));
    }

    @Test
    public void testGetChartDataList_longRange_adminFilledAndShareLimited() {
        // 2000-01-01 ~ 2030-01-01 按天 10959 个点，超过匿名分享的上限 10000
        // mock 方法：只有 2010-06-15 一行数据
        List<JSONObject> rows = Arrays.asList(row("day", "2010-06-15", "cnt", 5));
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(rows, 1L));

        // 调用，并断言
        // 管理后台：同源，不限制点数，按天补全整个区间
        List<Map<String, Object>> data = dashboardService.getChartDataList(
                timeLineReq("xAxis-day", "2000-01-01 00:00:00", "2030-01-01 00:00:00"));
        assertEquals(10959, data.size());
        assertEquals("2000-01-01", data.get(0).get("day"));
        assertEquals("2030-01-01", data.get(data.size() - 1).get("day"));
        assertEquals(1, data.stream().filter(row -> Objects.equals(5, row.get("cnt"))).count());

        // 匿名分享：超过上限时原样返回数据；上限内照常补全
        assertEquals(rows, dashboardService.getChartDataListForShare(
                timeLineReq("xAxis-day", "2000-01-01 00:00:00", "2030-01-01 00:00:00")));
        assertEquals(Arrays.asList("2010-06-14", "2010-06-15", "2010-06-16"), column(dashboardService.getChartDataListForShare(
                timeLineReq("xAxis-day", "2010-06-14 00:00:00", "2010-06-16 00:00:00")), "day"));
        // 起点晚于终点：两条路径都原样返回（不再依赖点数上限终止）
        assertEquals(rows, dashboardService.getChartDataList(timeLineReq("xAxis-year", "2030-01-01 00:00:00", "2000-01-01 00:00:00")));
        assertEquals(rows, dashboardService.getChartDataListForShare(timeLineReq("xAxis-month", "2030-01-01 00:00:00", "2000-01-01 00:00:00")));
    }

    // ========== 引用的数据集 ==========

    @Test
    public void testGetReferencedSetCodes() {
        // mock 数据：登记大屏，插入各种形态的组件数据（重复、空串、没有 setCode、非法 JSON 等）
        insertReport(reportMapper, "scr", SCREEN);
        insertWidget(widgetMapper, "scr", "widget-a", "{\"setCode\":\"s1\",\"chartType\":\"x\"}", 1);
        insertWidget(widgetMapper, "scr", "widget-b", "{\"setCode\":\"s2\"}", 2);
        insertWidget(widgetMapper, "scr", "widget-c", "{\"setCode\":\"s1\"}", 3); // 重复
        insertWidget(widgetMapper, "scr", "widget-d", "", 4); // 空串
        insertWidget(widgetMapper, "scr", "widget-e", "{\"chartType\":\"x\"}", 5); // 没有 setCode
        insertWidget(widgetMapper, "scr", "widget-f", "{\"setCode\":\"\"}", 6); // 空 setCode
        insertWidget(widgetMapper, "scr", "widget-g", "{\"setCode\":123}", 7); // 不是字符串
        insertWidget(widgetMapper, "scr", "widget-h", "not json", 8); // 非法 JSON
        insertWidget(widgetMapper, "scr", "widget-i", "{\"nested\":{\"setCode\":\"s9\"}}", 9); // 只看顶层
        insertWidget(widgetMapper, "other", "widget-z", "{\"setCode\":\"sz\"}", 1); // 其他大屏

        // 调用，并断言：只取顶层的非空字符串 setCode，去重并保持顺序，其他大屏不计入
        assertEquals(new LinkedHashSet<>(Arrays.asList("s1", "s2")), dashboardService.getReferencedSetCodes("scr"));
        assertTrue(dashboardService.getReferencedSetCodes("none").isEmpty());
        assertTrue(dashboardService.getReferencedSetCodes(null).isEmpty());
    }

    // ========== 导出 ==========

    private void prepareDesignedDashboard(String reportCode) {
        insertReport(reportMapper, reportCode, SCREEN);
        AjDashboardObjectVO object = JSON.parseObject("{\"reportCode\":\"" + reportCode + "\","
                + "\"dashboard\":{\"title\":\"T\",\"backgroundColor\":\"#000\",\"backgroundImageUrl\":\"" + BG_URL + "?sign=1\"},"
                + "\"widgets\":["
                + "{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + WIDGET_URL + "\"},\"data\":{\"dataType\":\"staticData\"}},"
                + "\"options\":{\"setup\":[{},{},{},{},{\"value\":\"" + WIDGET_URL + "\"}]}},"
                + "{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + EVIL_URL + "\"}},\"options\":{}},"
                + "{\"type\":\"widget-barchart\",\"value\":{\"setup\":{},\"data\":{\"dataType\":\"dynamicData\",\"setCode\":\"s1\"}},\"options\":{}}]}",
                AjDashboardObjectVO.class);
        dashboardService.saveDashboard(object);
        imageUtilsMock.when(() -> AjDashboardImageUtils.read(eq(BG_URL + "?sign=1"), anyLong())).thenReturn(PNG);
        imageUtilsMock.when(() -> AjDashboardImageUtils.read(eq(WIDGET_URL), anyLong())).thenReturn(PNG);
        // 其他地址（EVIL_URL）读取器不认，返回 null
    }

    private static Map<String, byte[]> readZip(byte[] zip) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                entries.put(entry.getName(), IoUtil.readBytes(in, false));
            }
        }
        return entries;
    }

    @Test
    public void testExportDashboard_structure() throws IOException {
        // 完整包（2）：在「包含数据集」的基础上附带 dataset.json，需要数据集查询权限
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");
        // mock 方法：有数据集查询权限，数据集定义返回一份
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_QUERY)).thenReturn(true);
        when(dataSetService.exportDataSetDefinitionList(any())).thenReturn(Collections.singletonList(sampleDefinition()));

        // 调用：导出完整包
        byte[] zip = dashboardService.exportDashboard("scr", 2);

        // 断言：zip 的目录结构、图片、dashboard.json、dataset.json 和下载次数
        Map<String, byte[]> entries = readZip(zip);
        // 结构：<顶层目录>/dashboard.json、<顶层目录>/image/<36 位编号>.png、<顶层目录>/dataset.json
        String top = entries.keySet().iterator().next().split("/")[0];
        assertEquals(8, top.length());
        List<String> images = new ArrayList<>();
        for (String name : entries.keySet()) {
            assertTrue(name.startsWith(top + "/"), name);
            if (name.startsWith(top + "/image/")) {
                images.add(name);
            }
        }
        assertEquals(2, images.size()); // 背景图、组件图片各一张；外部地址的图片没有导出
        for (String image : images) {
            assertTrue(image.matches(top + "/image/[0-9a-f\\-]{36}\\.png"), image);
            assertArrayEquals(PNG, entries.get(image));
        }
        assertTrue(entries.containsKey(top + "/dashboard.json"));
        assertTrue(entries.containsKey(top + "/dataset.json"));
        assertEquals(4, entries.size());

        // dashboard.json 的结构同源：顶层 reportCode、dashboard、widgets；dashboard.widgets 为空
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"));
        assertEquals("scr", json.getString("reportCode"));
        assertFalse(json.getJSONObject("dashboard").containsKey("widgets"));
        assertEquals(3, json.getJSONArray("widgets").size());
        // 导出文件沿用 AJ-Report 的键名：backgroundImageUrl 写为 backgroundImage
        assertFalse(json.getJSONObject("dashboard").containsKey("backgroundImageUrl"));
        String bg = json.getJSONObject("dashboard").getString("backgroundImage");
        assertTrue(bg.matches("image/[0-9a-f\\-]{36}"), bg);
        assertTrue(entries.containsKey(top + "/" + bg + ".png"));
        JSONObject widget0 = json.getJSONArray("widgets").getJSONObject(0);
        assertEquals("widget-image", widget0.getString("type"));
        String address0 = widget0.getJSONObject("value").getJSONObject("setup").getString("imageAdress");
        assertTrue(address0.matches("image/[0-9a-f\\-]{36}"), address0);
        // 下载不到的外部地址保留原地址
        JSONObject widget1 = json.getJSONArray("widgets").getJSONObject(1);
        assertEquals(EVIL_URL, widget1.getJSONObject("value").getJSONObject("setup").getString("imageAdress"));
        // 数据集定义
        // 键名同新表字段、按声明顺序；空值不写；状态只有 status，没有 enableFlag
        assertEquals("[{\"code\":\"s1\",\"name\":\"x\",\"type\":\"sql\",\"status\":1,"
                + "\"dataSetParams\":[{\"name\":\"p\",\"required\":false,\"validationScript\":\"x\",\"sort\":1}],"
                + "\"dataSetTransforms\":[]}]", new String(entries.get(top + "/dataset.json"), "UTF-8"));
        verify(dataSetService).exportDataSetDefinitionList(new LinkedHashSet<>(Collections.singletonList("s1")));
        // 导出的地址都经读取器判断；外部地址交给读取器判断后被跳过（读取器是唯一的读取入口，没有别的下载路径）
        imageUtilsMock.verify(() -> AjDashboardImageUtils.read(eq(EVIL_URL), anyLong()));
        // 下载次数加一
        assertEquals(1L, reportMapper.selectByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_withoutDataSet() throws IOException {
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");

        // 调用：导出不含数据集
        byte[] zip = dashboardService.exportDashboard("scr", 0);

        // 断言：没有 dataset.json，也不读数据集定义；动态数据组件改为静态数据；下载次数加一
        Map<String, byte[]> entries = readZip(zip);
        String top = entries.keySet().iterator().next().split("/")[0];
        assertFalse(entries.containsKey(top + "/dataset.json"));
        verify(dataSetService, never()).exportDataSetDefinitionList(any());
        // 源的「不含数据集」：带 dataType 的组件改为静态数据
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"));
        assertEquals("staticData", json.getJSONArray("widgets").getJSONObject(2).getJSONObject("value")
                .getJSONObject("data").getString("dataType"));
        assertEquals(1L, reportMapper.selectByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_withDataSetReference() throws IOException {
        // 包含数据集（1，不传时默认）：同源，保留组件的动态数据集引用和配置，不带 dataset.json，也不读数据集定义
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");

        // 调用，并断言：showDataSet 传 1 或不传，都保留数据集引用且不带 dataset.json
        for (Integer showDataSet : new Integer[]{1, null}) {
            Map<String, byte[]> entries = readZip(dashboardService.exportDashboard("scr", showDataSet));

            String top = entries.keySet().iterator().next().split("/")[0];
            assertFalse(entries.containsKey(top + "/dataset.json"));
            assertEquals(3, entries.size()); // dashboard.json + 背景图 + 组件图片
            JSONObject data = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"))
                    .getJSONArray("widgets").getJSONObject(2).getJSONObject("value").getJSONObject("data");
            assertEquals("dynamicData", data.getString("dataType"));
            assertEquals("s1", data.getString("setCode"));
        }
        // 断言：没有读数据集定义，也没有检查数据集查询权限，下载次数累计 2
        verify(dataSetService, never()).exportDataSetDefinitionList(any());
        verify(securityFrameworkService, never()).hasPermission(AJ_DATA_SET_QUERY); // 不需要数据集查询权限
        assertEquals(2L, reportMapper.selectByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_typeInvalid() {
        // 不认识的导出方式拒绝，不按完整包处理；先于读取任何资源（报表不存在时也是这个错误）
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");
        // mock 方法：有数据集查询权限
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_QUERY)).thenReturn(true);

        // 调用，并断言异常：不认识的导出方式，含报表不存在的情况
        assertServiceException(() -> dashboardService.exportDashboard("scr", 3), AJ_DASHBOARD_EXPORT_TYPE_INVALID, 3);
        assertServiceException(() -> dashboardService.exportDashboard("scr", -1), AJ_DASHBOARD_EXPORT_TYPE_INVALID, -1);
        assertServiceException(() -> dashboardService.exportDashboard("none", 3), AJ_DASHBOARD_EXPORT_TYPE_INVALID, 3);

        // 断言：没有读数据集和图片，下载次数没有增加
        verify(dataSetService, never()).exportDataSetDefinitionList(any());
        imageUtilsMock.verify(() -> AjDashboardImageUtils.read(anyString(), anyLong()), never());
        assertEquals(0L, reportMapper.selectByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_withDataSetPermissionDenied() {
        // 完整包没有数据集查询权限：拒绝，不降级为其他方式；先于读取任何资源（报表不存在时也是这个错误）
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");
        // mock 方法：没有数据集查询权限
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_QUERY)).thenReturn(false);

        // 调用，并断言异常：完整包不降级，含报表不存在的情况
        assertServiceException(() -> dashboardService.exportDashboard("scr", 2),
                AJ_DASHBOARD_EXPORT_PERMISSION_DENIED, AJ_DATA_SET_QUERY);
        assertServiceException(() -> dashboardService.exportDashboard("none", 2),
                AJ_DASHBOARD_EXPORT_PERMISSION_DENIED, AJ_DATA_SET_QUERY);

        // 断言：没有读数据集和图片，下载次数没有增加
        verify(dataSetService, never()).exportDataSetDefinitionList(any());
        imageUtilsMock.verify(() -> AjDashboardImageUtils.read(anyString(), anyLong()), never());
        assertEquals(0L, reportMapper.selectByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_imageTooLargeOrNotAnImageKeepsAddress() throws IOException {
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");
        // mock 方法
        // 读到的内容不是图片：跳过，保留原地址
        imageUtilsMock.when(() -> AjDashboardImageUtils.read(eq(WIDGET_URL), anyLong())).thenReturn(utf8("<svg onload=alert(1)></svg>"));

        // 调用
        Map<String, byte[]> entries = readZip(dashboardService.exportDashboard("scr", 0));

        // 断言：不是图片的组件图保留原地址，zip 里只有 dashboard.json 和背景图
        String top = entries.keySet().iterator().next().split("/")[0];
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"));
        assertEquals(WIDGET_URL, json.getJSONArray("widgets").getJSONObject(0).getJSONObject("value")
                .getJSONObject("setup").getString("imageAdress"));
        assertEquals(2, entries.size()); // dashboard.json + 背景图
    }

    @Test
    public void testExportDashboard_largeImages() throws IOException {
        // 6 张 20 MiB 的图片（单图上限）：前 5 张共 100 MiB 刚好达到总大小上限，打包；第 6 张超过总上限，保留原地址；临时目录导出后删除
        // mock 数据：保存 6 个图片组件的大屏
        insertReport(reportMapper, "big", SCREEN);
        StringBuilder widgets = new StringBuilder();
        for (int i = 1; i <= 6; i++) {
            widgets.append(i > 1 ? "," : "").append("{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"")
                    .append("http://files.test/big").append(i).append(".png\"}}}");
        }
        dashboardService.saveDashboard(JSON.parseObject("{\"reportCode\":\"big\",\"dashboard\":{\"title\":\"T\"},"
                + "\"widgets\":[" + widgets + "]}", AjDashboardObjectVO.class));
        // mock 方法：每张图片都读到 20 MiB
        byte[] big = Arrays.copyOf(PNG, 20 * 1024 * 1024);
        imageUtilsMock.when(() -> AjDashboardImageUtils.read(startsWith("http://files.test/big"), anyLong())).thenReturn(big);
        // 准备：记录导出前的临时目录
        Set<String> tmpDirsBefore = exportTmpDirs();

        // 调用：导出
        byte[] zip = dashboardService.exportDashboard("big", 0);

        // 断言：dashboard.json 在最前，只打包前 5 张图片且大小完整，第 6 张保留原地址，临时目录已清理
        // 逐条读取，只统计大小，不把图片读进内存
        Map<String, Long> sizes = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                byte[] head = IoUtil.readBytes(in, PNG.length); // 最多读 PNG.length 个字节，不足时到条目结尾
                if (entry.getName().contains("/image/")) {
                    assertArrayEquals(PNG, head);
                }
                long size = head.length + IoUtil.copy(in, NullOutputStream.NULL_OUTPUT_STREAM);
                sizes.put(entry.getName(), size);
            }
        }
        String top = sizes.keySet().iterator().next().split("/")[0];
        assertEquals(top + "/dashboard.json", sizes.keySet().iterator().next());
        assertEquals(6, sizes.size()); // dashboard.json + 5 张图片
        sizes.forEach((name, size) -> {
            if (name.startsWith(top + "/image/")) {
                assertEquals((long) big.length, size, name);
            }
        });
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.getName().endsWith(".json")) {
                    entries.put(entry.getName(), IoUtil.readBytes(in, false));
                }
            }
        }
        JSONArray exportedWidgets = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), StandardCharsets.UTF_8))
                .getJSONArray("widgets");
        for (int i = 0; i < 5; i++) {
            String address = exportedWidgets.getJSONObject(i).getJSONObject("value").getJSONObject("setup").getString("imageAdress");
            assertTrue(sizes.containsKey(top + "/" + address + ".png"), address);
        }
        assertEquals("http://files.test/big6.png", exportedWidgets.getJSONObject(5).getJSONObject("value")
                .getJSONObject("setup").getString("imageAdress"));
        assertEquals(tmpDirsBefore, exportTmpDirs());
    }

    private static Set<String> exportTmpDirs() {
        String[] names = new File(System.getProperty("java.io.tmpdir")).list((dir, name) -> name.startsWith("aj-dashboard-export-"));
        return names == null ? Collections.emptySet() : new HashSet<>(Arrays.asList(names));
    }

    @Test
    public void testExportDashboard_validation() {
        // 调用，并断言异常：报表不存在
        assertServiceException(() -> dashboardService.exportDashboard("none", 1), AJ_REPORT_NOT_EXISTS);
        // mock 数据：类型不是大屏的报表
        insertReport(reportMapper, "xls", EXCEL);
        // 调用，并断言异常
        assertServiceException(() -> dashboardService.exportDashboard("xls", 1), AJ_DASHBOARD_REPORT_TYPE_INVALID, "xls");
        // mock 数据：大屏报表，但还没有设计
        insertReport(reportMapper, "scr", SCREEN);
        // 调用，并断言异常，下载次数不变
        assertServiceException(() -> dashboardService.exportDashboard("scr", 1), AJ_DASHBOARD_NOT_DESIGNED);
        assertEquals(0L, reportMapper.selectByCode("scr").getDownloadCount());
    }

    // ========== 导入 ==========

    private static String dashboardJson(String reportCode, String bgAddress, String widgetAddress) {
        return "{\"reportCode\":\"" + reportCode + "\","
                + "\"dashboard\":{\"title\":\"导入的\",\"backgroundColor\":\"#fff\",\"backgroundImage\":\"" + bgAddress + "\"},"
                + "\"widgets\":[{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + widgetAddress + "\"},"
                + "\"data\":{\"setCode\":\"s1\"}},\"options\":{\"setup\":[{},{},{},{},{\"value\":\"" + widgetAddress + "\"}]}}]}";
    }

    private static MockMultipartFile zipFile(Map<String, byte[]> entries) {
        return new MockMultipartFile("file", "dashboard.zip", "application/zip", zip(entries));
    }

    @Test
    public void testImportDashboard_imageDirAndAjReportAddressesReplaced() {
        // mock 数据：目标报表，ZIP 里有背景图和组件图
        insertReport(reportMapper, "target", SCREEN);
        String bgId = "11111111-1111-4111-8111-111111111111";
        String wId = "22222222-2222-4222-8222-222222222222";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        // 背景图是本项目导出的 image/<编号>，组件图是 AJ-Report 导出的原下载地址（末尾 36 位编号）：ZIP 里都有，都重新上传
        entries.put("f3a9c2d1/dashboard.json", utf8(dashboardJson("old_code",
                "image/" + bgId, "http://10.0.0.1:9095/file/download/" + wId)));
        entries.put("f3a9c2d1/image/" + bgId + ".png", PNG);
        entries.put("f3a9c2d1/image/" + wId + ".png", PNG);
        // mock 方法：文件服务上传后返回新地址
        when(fileApi.createFile(any(byte[].class), eq(bgId + ".png"))).thenReturn("http://new.test/bg.png");
        when(fileApi.createFile(any(byte[].class), eq(wId + ".png"))).thenReturn("http://new.test/w.png");

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：用目标报表编码，图片地址换成新上传的地址，options 原样保存，每张图片只上传一次
        AjDashboardObjectVO result = dashboardService.getDashboard("target");
        assertEquals("target", result.getReportCode()); // 用目标报表编码，不用文件里的
        assertEquals("导入的", result.getDashboard().getTitle());
        assertEquals("http://new.test/bg.png", result.getDashboard().getBackgroundImageUrl());
        assertEquals("http://new.test/w.png",
                result.getDashboard().getWidgets().get(0).getValue().getSetup().getString("imageAdress"));
        // options 原样保存：图片组件 options.setup[4] 是圆角，前端也不读保存的 options
        assertEquals("http://10.0.0.1:9095/file/download/" + wId, result.getDashboard().getWidgets().get(0).getOptions()
                .getJSONArray("setup").getJSONObject(4).getString("value"));
        verify(fileApi, times(1)).createFile(any(byte[].class), eq(bgId + ".png"));
        verify(fileApi, times(1)).createFile(any(byte[].class), eq(wId + ".png"));
        verify(fileApi, times(2)).createFile(any(byte[].class), anyString());
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());
        assertNull(dashboardMapper.selectByReportCode("old_code"));
    }

    @Test
    public void testImportDashboard_ajReportExportedZip() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // 结构同 AJ-Report 1.7.1 实际导出的 ZIP（output/ajreport-p2/bs03-image-import/sample/bs03_src_img-showDataSet1.zip）：
        // <短编号>/dashboard.json、<短编号>/image/<文件编号>.png，没有目录条目；背景图在 dashboard.backgroundImage，
        // 组件在根上的 widgets，图片地址是原下载地址 {downloadPath}/<文件编号>；同一张图片多处引用时 ZIP 里只有一份
        String download = "http://127.0.0.1:19095/file/download/";
        String imageA = "51aab235-2235-46b5-8e72-9c15154c85fe";
        String imageB = "476e72d5-598f-498e-91e2-c57017dc6942";
        String missing = "7f0cc7b3-af41-4231-aa36-07e26d387146"; // 原下载地址形式，但 ZIP 里没有这张图片
        String external = "https://cdn.example.com/static/logo.png";
        String json = "{\"dashboard\":{\"backgroundColor\":\"#000\",\"backgroundImage\":\"" + download + imageB + "\","
                + "\"height\":1080,\"id\":379,\"reportCode\":\"bs03_src_img\",\"title\":\"BS03\",\"version\":1,\"width\":1920},"
                + "\"reportCode\":\"bs03_src_img\",\"widgets\":["
                + ajImageWidget(download + imageA) + "," + ajImageWidget(" " + download + imageA + " ") + ","
                + ajImageWidget(external) + "," + ajImageWidget(download + missing) + "]}";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("2BSJyfh2/image/" + imageB + ".png", PNG);
        entries.put("2BSJyfh2/image/" + imageA + ".png", PNG);
        entries.put("2BSJyfh2/dashboard.json", utf8(json));
        // mock 方法：文件服务上传后返回新地址
        when(fileApi.createFile(any(byte[].class), eq(imageA + ".png"))).thenReturn("http://new.test/a.png");
        when(fileApi.createFile(any(byte[].class), eq(imageB + ".png"))).thenReturn("http://new.test/b.png");

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：背景图、同一图片的多处引用换成新地址，外链和 ZIP 里没有的图片保留原地址，每张图只上传一次
        AjDashboardObjectVO result = dashboardService.getDashboard("target");
        assertEquals("http://new.test/b.png", result.getDashboard().getBackgroundImageUrl());
        List<AjDashboardObjectVO.Widget> widgets = result.getDashboard().getWidgets();
        assertEquals(4, widgets.size());
        // 同一张图片的两处引用（含首尾空白）都换成同一个新地址，只上传一次
        assertEquals("http://new.test/a.png", widgets.get(0).getValue().getSetup().getString("imageAdress"));
        assertEquals("http://new.test/a.png", widgets.get(1).getValue().getSetup().getString("imageAdress"));
        // 外链、ZIP 里没有的图片：保留原地址，不上传
        assertEquals(external, widgets.get(2).getValue().getSetup().getString("imageAdress"));
        assertEquals(download + missing, widgets.get(3).getValue().getSetup().getString("imageAdress"));
        verify(fileApi, times(1)).createFile(any(byte[].class), eq(imageA + ".png"));
        verify(fileApi, times(1)).createFile(any(byte[].class), eq(imageB + ".png"));
        verify(fileApi, times(2)).createFile(any(byte[].class), anyString());
    }

    @Test
    public void testImportDashboard_imageAddressNotMatched() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        String id = "33333333-3333-4333-8333-333333333333";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        // 末尾不是「/36 位文件编号」的地址不按源的格式匹配：编号后还有内容、编号前没有斜杠
        entries.put("top/dashboard.json", utf8(dashboardJson("old_code",
                "http://10.0.0.1:9095/file/download/" + id + ".png", "http://10.0.0.1:9095/file/download/x" + id)));
        entries.put("top/image/" + id + ".png", PNG);

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：地址格式不匹配，保留原地址，不上传
        AjDashboardObjectVO result = dashboardService.getDashboard("target");
        assertEquals("http://10.0.0.1:9095/file/download/" + id + ".png", result.getDashboard().getBackgroundImageUrl());
        assertEquals("http://10.0.0.1:9095/file/download/x" + id,
                result.getDashboard().getWidgets().get(0).getValue().getSetup().getString("imageAdress"));
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
    }

    private static String ajImageWidget(String imageAddress) {
        return "{\"options\":{\"setup\":[],\"position\":[]},\"type\":\"widget-image\",\"value\":{\"collapse\":{},\"data\":{},"
                + "\"position\":{\"top\":10,\"left\":10,\"width\":100,\"height\":100,\"zIndex\":0},"
                + "\"setup\":{\"imageAdress\":\"" + imageAddress + "\",\"transparency\":100,\"layerName\":\"图片\"}}}";
    }

    @Test
    public void testImportDashboard_exportThenImportRoundTrip() {
        // mock 数据：保存带图片的大屏，登记目标报表
        prepareDesignedDashboard("scr");
        insertReport(reportMapper, "copy", SCREEN);
        AjDataSetDefinitionBO definition = sampleDefinition();
        // mock 方法：数据集定义、权限和文件服务上传
        when(dataSetService.exportDataSetDefinitionList(any())).thenReturn(Collections.singletonList(definition));
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(false);
        when(fileApi.createFile(any(byte[].class), anyString())).thenReturn("http://new.test/1.png", "http://new.test/2.png");
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_QUERY)).thenReturn(true);
        // 调用：导出
        byte[] zip = dashboardService.exportDashboard("scr", 2); // 完整包，带数据集定义

        // 调用：导入到 copy
        dashboardService.importDashboard("copy", new MockMultipartFile("file", "x.zip", "application/zip", zip));

        // 断言
        AjDashboardObjectVO result = dashboardService.getDashboard("copy");
        assertEquals("http://new.test/1.png", result.getDashboard().getBackgroundImageUrl());
        assertEquals("http://new.test/2.png", result.getDashboard().getWidgets().get(0).getValue().getSetup().getString("imageAdress"));
        assertEquals(EVIL_URL, result.getDashboard().getWidgets().get(1).getValue().getSetup().getString("imageAdress"));
        assertEquals(3, result.getDashboard().getWidgets().size());
        // 数据集定义经 ZIP 往返：判断含脚本、导入拿到的是同一份定义，与导出的一致（含 status、参数的 required、sort、校验脚本）
        verify(dataSetService).containsDataSetDefinitionScript(Collections.singletonList(definition));
        verify(dataSetService).importDataSetDefinitionList(Collections.singletonList(definition));
    }

    @Test
    public void testImportDashboard_dataSetImportFailed_noImageUploaded() {
        // mock 数据：带图片和数据集定义的完整包，登记目标报表
        prepareDesignedDashboard("scr");
        insertReport(reportMapper, "copy", SCREEN);
        when(dataSetService.exportDataSetDefinitionList(any())).thenReturn(Collections.singletonList(sampleDefinition()));
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_QUERY)).thenReturn(true);
        byte[] zip = dashboardService.exportDashboard("scr", 2);
        // mock 方法：权限通过；导入数据集定义时，引用的数据源在当前租户不存在
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(false);
        doThrow(exception(AJ_DATA_SOURCE_NOT_EXISTS)).when(dataSetService).importDataSetDefinitionList(anyList());

        // 调用，并断言异常
        assertServiceException(() -> dashboardService.importDashboard("copy",
                new MockMultipartFile("file", "x.zip", "application/zip", zip)), AJ_DATA_SOURCE_NOT_EXISTS);
        // 断言：数据集导入在上传图片之前，失败时外部存储没有写入；大屏也没有保存
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
        assertNull(dashboardMapper.selectByReportCode("copy"));
    }

    private static AjDataSetDefinitionBO sampleDefinition() {
        return new AjDataSetDefinitionBO().setCode("s1").setName("x").setType("sql")
                .setStatus(CommonStatusEnum.DISABLE.getStatus())
                .setDataSetParams(Collections.singletonList(new AjDataSetDefinitionBO.Param().setName("p")
                        .setRequired(false).setValidationScript("x").setSort(1)))
                .setDataSetTransforms(Collections.emptyList());
    }

    @Test
    public void testExportDashboard_noLegacyFields() throws IOException {
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");

        // 调用
        Map<String, byte[]> entries = readZip(dashboardService.exportDashboard("scr", 0));

        // 断言：导出的 dashboard.json 不含旧版字段，保留原版契约字段
        String top = entries.keySet().iterator().next().split("/")[0];
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"));
        JSONObject dashboard = json.getJSONObject("dashboard");
        for (String removed : new String[]{"createBy", "createByView", "updateBy", "updateByView", "enableFlag", "deleteFlag",
                "creator", "updater", "deleted"}) {
            assertFalse(dashboard.containsKey(removed), removed);
        }
        // 原版契约的字段仍在
        assertEquals("T", dashboard.getString("title"));
        assertEquals("scr", dashboard.getString("reportCode"));
        assertTrue(dashboard.containsKey("version"));
        JSONObject value = json.getJSONArray("widgets").getJSONObject(0).getJSONObject("value");
        assertFalse(value.containsKey("enableFlag"));
        assertFalse(value.containsKey("deleteFlag"));
        assertTrue(value.containsKey("setup"));
    }

    @Test
    public void testImportDashboard_overwriteIgnoresFileVersionAndLegacyFields() {
        // mock 数据：已保存两次，当前版本 1
        insertReport(reportMapper, "target", SCREEN);
        dashboardService.saveDashboard(sampleObject("target"));
        dashboardService.saveDashboard(sampleObject("target", 0)); // 当前版本 1
        // AJ 原版导出的文件：带过期的 version、审计字段、enableFlag=0、deleteFlag=1，组件值里也有这些字段
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8("{\"reportCode\":\"old\",\"dashboard\":{\"id\":99,\"version\":7,"
                + "\"createBy\":\"admin\",\"updateBy\":\"admin\",\"createTime\":\"2021-01-01 00:00:00\","
                + "\"enableFlag\":0,\"deleteFlag\":1,\"title\":\"导入的\"},"
                + "\"widgets\":[{\"type\":\"widget-text\",\"value\":{\"setup\":{\"text\":\"x\"},\"enableFlag\":0,\"deleteFlag\":1}}]}"));

        // 调用：覆盖导入
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：忽略文件里的版本和旧版字段，按库里版本更新，版本号加一
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("target");
        assertEquals("导入的", dashboard.getTitle());
        assertEquals(2, dashboard.getVersion()); // 覆盖导入：按库里版本更新，版本号加一
        assertFalse(dashboard.getDeleted());
        assertEquals(1, countRows("report_aj_dashboard", "target", false));
        List<AjDashboardWidgetDO> widgets = widgetMapper.selectListByReportCode("target");
        assertEquals(1, widgets.size());
        assertFalse(widgets.get(0).getDeleted());
        assertEquals(4, countRows("report_aj_dashboard_widget", "target", true)); // 两次保存各 2 个组件，被后一次保存、导入逻辑删除
        // 导入前打开设计器的人（版本 1）再保存：冲突，不会覆盖导入的内容
        assertServiceException(() -> dashboardService.saveDashboard(sampleObject("target", 1)), AJ_DATA_VERSION_CONFLICT);
        assertEquals("导入的", dashboardMapper.selectByReportCode("target").getTitle());
    }

    @Test
    public void testImportDashboard_firstTimeCreates() {
        // 目标报表还没有大屏：导入即首次创建，版本号为 0；设计器重新加载后带 0 继续保存
        // mock 数据：目标报表还没有大屏
        insertReport(reportMapper, "target", SCREEN);
        // 准备参数
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：版本号为 0，带 0 可以继续保存
        assertEquals(0, dashboardService.getDashboard("target").getDashboard().getVersion());
        assertEquals(1, dashboardService.saveDashboard(sampleObject("target", 0)));
    }

    @Test
    public void testImportDashboard_lenientJson() {
        // 同迁移前 fastjson 1.x API：dashboard.json 可以是键不带引号、单引号的宽松写法，字段名智能匹配
        // mock 数据：目标报表还没有大屏
        insertReport(reportMapper, "target", SCREEN);
        // 准备参数
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8("{reportCode:'x',dashboard:{title:'宽松',background_color:'#000'},"
                + "widgets:[{type:'widget-text',value:{setup:{text:'hi'},data:{setCode:'s1'}}}]}"));

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：大屏配置、组件按宽松写法读出
        AjDashboardObjectVO.Dashboard dashboard = dashboardService.getDashboard("target").getDashboard();
        assertEquals("宽松", dashboard.getTitle());
        assertEquals("#000", dashboard.getBackgroundColor());
        assertEquals("hi", dashboard.getWidgets().get(0).getValue().getSetup().getString("text"));
        assertEquals(Collections.singleton("s1"), dashboardService.getReferencedSetCodes("target"));
    }

    @Test
    public void testGetDashboard_lenientWidgetJson() {
        // mock 数据：库里的组件 JSON 是宽松写法（如从 AJ-Report 迁移来的）
        insertReport(reportMapper, "scr", SCREEN);
        dashboardService.saveDashboard(sampleObject("scr"));
        AjDashboardWidgetDO widget = widgetMapper.selectListByReportCode("scr").get(0);
        widgetMapper.updateById(new AjDashboardWidgetDO().setId(widget.getId())
                .setSetup("{text:'hi'}").setData("{setCode:'s9'}").setOptions("{setup:[]}"));

        // 调用，并断言：同迁移前 fastjson 1.x API 的宽松解析，组件配置、数据集引用照常读出
        AjDashboardObjectVO.Widget result = dashboardService.getDashboard("scr").getDashboard().getWidgets().get(0);
        assertEquals("hi", result.getValue().getSetup().getString("text"));
        assertEquals("s9", result.getValue().getData().getString("setCode"));
        assertTrue(result.getOptions().getJSONArray("setup").isEmpty());
        assertEquals(Collections.singleton("s9"), dashboardService.getReferencedSetCodes("scr"));
    }

    @Test
    public void testExportThenImport_sliderImages() throws IOException {
        // 轮播图片组件：image1 是文件服务的图片（打包并在导入时重新上传），image2 是前端自带的本地默认图（原样保留）；
        // options 原样保存，不随图片地址改写
        // mock 数据：保存带轮播图的大屏
        insertReport(reportMapper, "sld", SCREEN);
        AjDashboardObjectVO object = JSON.parseObject("{\"reportCode\":\"sld\",\"dashboard\":{\"title\":\"T\"},"
                + "\"widgets\":[{\"type\":\"widget-slider\",\"value\":{\"setup\":{\"image1\":\"" + WIDGET_URL + "\","
                + "\"image2\":\"/ajreport/slider/default-2.svg\",\"image3\":\"\",\"tabTime\":2500}},"
                + "\"options\":{\"setup\":[{\"name\":\"layerName\"},{\"name\":\"image1\",\"value\":\"" + WIDGET_URL + "\"},"
                + "{\"name\":\"image2\",\"value\":\"/ajreport/slider/default-2.svg\"}]}}]}", AjDashboardObjectVO.class);
        dashboardService.saveDashboard(object);
        // mock 方法：图片读取
        imageUtilsMock.when(() -> AjDashboardImageUtils.read(eq(WIDGET_URL), anyLong())).thenReturn(PNG);

        // 调用：导出
        byte[] zip = dashboardService.exportDashboard("sld", 0);

        // 断言：image1 打包并改写为 image/<编号>，image2 本地默认图原样保留
        Map<String, byte[]> entries = readZip(zip);
        String top = entries.keySet().iterator().next().split("/")[0];
        JSONObject setup = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"))
                .getJSONArray("widgets").getJSONObject(0).getJSONObject("value").getJSONObject("setup");
        assertTrue(setup.getString("image1").matches("image/[0-9a-f\\-]{36}"), setup.getString("image1"));
        assertTrue(entries.containsKey(top + "/" + setup.getString("image1") + ".png"));
        assertEquals("/ajreport/slider/default-2.svg", setup.getString("image2"));
        assertEquals("", setup.getString("image3"));

        // mock 数据：另一个目标报表
        insertReport(reportMapper, "sld2", SCREEN);
        // mock 方法：文件服务上传后返回新地址
        when(fileApi.createFile(any(byte[].class), anyString())).thenReturn("http://new.test/s1.png");
        // 调用：导入
        dashboardService.importDashboard("sld2", new MockMultipartFile("file", "x.zip", "application/zip", zip));

        // 断言：image1 换成新地址，image2 原样，options 原样保存，只上传一次
        AjDashboardObjectVO.Widget widget = dashboardService.getDashboard("sld2").getDashboard().getWidgets().get(0);
        assertEquals("http://new.test/s1.png", widget.getValue().getSetup().getString("image1"));
        assertEquals("/ajreport/slider/default-2.svg", widget.getValue().getSetup().getString("image2"));
        assertEquals(WIDGET_URL, widget.getOptions().getJSONArray("setup").getJSONObject(1).getString("value"));
        assertEquals("/ajreport/slider/default-2.svg", widget.getOptions().getJSONArray("setup").getJSONObject(2).getString("value"));
        verify(fileApi, times(1)).createFile(any(byte[].class), anyString());
    }

    @Test
    public void testImportDashboard_dataSetPermissionBranches() {
        // mock 数据：目标报表，ZIP 带 dashboard.json 和 dataset.json
        insertReport(reportMapper, "target", SCREEN);
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        entries.put("top/dataset.json", utf8("[{\"code\":\"s1\",\"status\":0}]"));

        // 1. 没有数据集新增权限：拒绝整个导入，什么都不写
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(false);
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_PERMISSION_DENIED, AJ_DATA_SET_CREATE);
        assertNull(dashboardMapper.selectByReportCode("target"));
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());

        // 2. 有新增权限，但定义含脚本、没有脚本权限：拒绝
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_SCRIPT)).thenReturn(false);
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_PERMISSION_DENIED, AJ_DATA_SET_SCRIPT);
        assertNull(dashboardMapper.selectByReportCode("target"));
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());

        // 3. 两个权限都有：导入数据集定义，并保存大屏
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_SCRIPT)).thenReturn(true);
        dashboardService.importDashboard("target", zipFile(entries));
        verify(dataSetService).importDataSetDefinitionList(anyList());
        assertNotNull(dashboardMapper.selectByReportCode("target"));

        // 4. 不含脚本时只需要新增权限，不检查脚本权限
        reset(securityFrameworkService, dataSetService);
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(false);
        dashboardService.importDashboard("target", zipFile(entries));
        verify(securityFrameworkService, never()).hasPermission(AJ_DATA_SET_SCRIPT);
    }

    @Test
    public void testImportDashboard_invalidDataSetDefinitionBeforeAnyWrite() {
        // 数据集定义不合法（如仍是 AJ 的键名）：在判断含脚本时就抛出，图片还没上传，数据集、大屏都没有写入
        // mock 数据：目标报表，ZIP 带图片和旧键名的 dataset.json
        insertReport(reportMapper, "target", SCREEN);
        String wId = "22222222-2222-4222-8222-222222222222";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "http://10.0.0.1:9095/file/download/" + wId)));
        entries.put("top/image/" + wId + ".png", PNG);
        entries.put("top/dataset.json", utf8("[{\"setCode\":\"s1\",\"setName\":\"x\",\"setType\":\"sql\"}]"));
        // mock 方法：权限通过，判断含脚本时抛出数据集定义不合法
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList()))
                .thenThrow(exception(AJ_DATA_SET_DEFINITION_INVALID, "数据集编码不能为空"));

        // 调用，并断言异常
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DATA_SET_DEFINITION_INVALID, "数据集编码不能为空");
        // 断言：没有上传图片，没有导入数据集，大屏没有写入
        verify(dataSetService).containsDataSetDefinitionScript(Collections.singletonList(new AjDataSetDefinitionBO())); // 旧键名不读
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());
        assertNull(dashboardMapper.selectByReportCode("target"));
    }

    @Test
    public void testImportDashboard_dataSetJsonInvalidShape() {
        // dataset.json 的形状不对：解析时整体拒绝，权限还没判断，图片还没上传，数据集、大屏都没有写入
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        String wId = "22222222-2222-4222-8222-222222222222";
        // 准备参数：各种形状不对的 dataset.json
        String[] invalids = {
                "{\"code\":\"s1\"}", // 顶层不是数组
                "\"x\"", "[1]", "[\"x\"]", "[[1]]", // 数组元素不是对象
                "[{\"code\":\"s1\",\"dataSetParams\":\"oops\"}]", // 参数、转换不是数组
                "[{\"code\":\"s1\",\"dataSetParams\":{\"name\":\"p\"}}]",
                "[{\"code\":\"s1\",\"dataSetTransforms\":[\"x\"]}]", // 参数、转换的元素不是对象
                "[{\"code\":\"s1\",\"dataSetParams\":[1]}]",
                "[{\"code\":\"s1\",\"query\":{\"apiUrl\":\"http://a\"}}]", // 字段类型不对
                "[{\"code\":\"s1\",\"status\":\"x\"}]",
                "[{\"code\":\"s1\",\"dataSetParams\":[{\"name\":\"p\",\"sort\":\"x\"}]}]",
                // 不做标量转换：字符串数字、小数、数字布尔、数字写成字符串字段都拒绝
                "[{\"code\":\"s1\",\"status\":\"1\"}]",
                "[{\"code\":\"s1\",\"status\":1.5}]",
                "[{\"code\":\"s1\",\"dataSetParams\":[{\"name\":\"p\",\"required\":0}]}]",
                "[{\"code\":\"s1\",\"dataSetParams\":[{\"name\":\"p\",\"required\":\"true\"}]}]",
                "[{\"code\":123}]",
                "[{\"code\":\"s1\"}] x", // 末尾有多余内容
                "[{'code':'s1'}]", // 非标准语法
                "[{\"code\":\"s1\"}",
        };
        // mock 方法：权限全部通过（但不应被检查）
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
        for (String invalid : invalids) {
            // 准备参数：每个不合法的 dataset.json 配一个 dashboard.json 和图片
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "http://10.0.0.1:9095/file/download/" + wId)));
            entries.put("top/image/" + wId + ".png", PNG);
            entries.put("top/dataset.json", utf8(invalid));

            // 调用，并断言异常
            assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                    AJ_DASHBOARD_IMPORT_FILE_INVALID, "dataset.json 不是合法的数据集定义");
        }
        // 断言：没有检查权限，没有碰数据集和文件服务，大屏没有写入
        verify(securityFrameworkService, never()).hasPermission(anyString());
        verifyNoInteractions(dataSetService);
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
        assertNull(dashboardMapper.selectByReportCode("target"));
    }

    @Test
    public void testImportDashboard_dataSetJsonBinding() {
        // 合法 JSON 绑定成数据集定义：键名区分大小写，旧键名、多余字段不读；null 元素原样交给数据集校验（拒绝），
        // 空数组、空文件当成没有数据集定义
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // mock 方法
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(false);
        // 准备参数：dataset.json 里有 null 元素、旧键名和多余字段
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        entries.put("top/dataset.json", utf8("[null,{\"CODE\":\"c1\",\"setCode\":\"c2\",\"code\":\"s1\",\"name\":\"x\","
                + "\"type\":\"sql\",\"id\":9,\"version\":3,\"enableFlag\":0,\"status\":1,"
                + "\"dataSetParamDtoList\":[{\"paramName\":\"q\"}],\"dataSetParams\":[null,{\"name\":\"p\",\"paramName\":\"q\",\"sort\":2}],"
                + "\"dataSetTransforms\":[]}]"));

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：只绑定新键名，其余忽略，null 元素原样交给数据集 Service
        AjDataSetDefinitionBO expected = new AjDataSetDefinitionBO().setCode("s1").setName("x").setType("sql").setStatus(1)
                .setDataSetParams(Arrays.asList(null, new AjDataSetDefinitionBO.Param().setName("p").setSort(2)))
                .setDataSetTransforms(Collections.emptyList());
        verify(dataSetService).containsDataSetDefinitionScript(Arrays.asList(null, expected));
        verify(dataSetService).importDataSetDefinitionList(Arrays.asList(null, expected));

        // 空数组、空白：没有数据集定义，不需要权限
        for (String empty : new String[]{"[]", " ", "null"}) {
            reset(securityFrameworkService, dataSetService);
            entries.put("top/dataset.json", utf8(empty));
            dashboardService.importDashboard("target", zipFile(entries));
            verifyNoInteractions(securityFrameworkService, dataSetService);
        }
    }

    @Test
    public void testImportDashboard_dataSetJsonTextKeptWithXss() {
        // 宿主开启 XSS（yudao.xss.enable）时，JsonUtils 的 ObjectMapper 会清理字符串；dataset.json 用专用读取器，查询、脚本逐字保留
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // mock 方法
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(false);
        // 准备参数：查询和脚本里带会被 XSS 清理的字符
        String query = "select amount from sales where amount < 10 and label = 'A&B'";
        String script = "function dataTransform(data){return data.filter(d => d.a < 1 && d.b > 0)}";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        entries.put("top/dataset.json", JsonUtils.toJsonByte(Collections.singletonList(new AjDataSetDefinitionBO()
                .setCode("s1").setName("x").setType("sql").setQuery(query)
                .setDataSetTransforms(Collections.singletonList(new AjDataSetDefinitionBO.Transform().setType("js").setTransformScript(script))))));
        // 准备：临时把 JsonUtils 换成带 XSS 清理的 ObjectMapper，结束后还原
        ObjectMapper original = JsonUtils.getObjectMapper();
        JsonUtils.init(new ObjectMapper().registerModule(new SimpleModule().addDeserializer(String.class,
                new XssStringJsonDeserializer(new XssProperties(), new AntPathMatcher(), new JsoupXssCleaner()))));
        try {
            assertNotEquals(query, JsonUtils.parseObject(JsonUtils.toJsonString(query), String.class)); // 前提：XSS 生效

            // 调用：导入
            dashboardService.importDashboard("target", zipFile(entries));
        } finally {
            JsonUtils.init(original);
        }

        // 断言：查询、脚本逐字保留，没有被 XSS 清理
        verify(dataSetService).importDataSetDefinitionList(argThat(list -> query.equals(list.get(0).getQuery())
                && script.equals(list.get(0).getDataSetTransforms().get(0).getTransformScript())));
    }

    @Test
    public void testImportDashboard_withoutDataSet_noPermissionNeeded() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // 准备参数：ZIP 里没有 dataset.json
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("dashboard.json", utf8(dashboardJson("x", "", "")));

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：大屏已保存，没有检查任何权限
        assertNotNull(dashboardMapper.selectByReportCode("target"));
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    @Test
    public void testImportDashboard_limitsAndInvalidFiles() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // 调用，并断言异常：逐个构造非法 ZIP（条目数、路径穿越、文件类型、缺文件、dashboard.json、图片内容），都被拒绝且不写入
        // 条目数
        Map<String, byte[]> many = new LinkedHashMap<>();
        many.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        for (int i = 0; i < 500; i++) {
            many.put("top/image/i" + i + ".png", PNG);
        }
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(many)),
                AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "条目数超过 500");
        // 路径穿越
        Map<String, byte[]> traversal = new LinkedHashMap<>();
        traversal.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        traversal.put("../../evil.png", PNG);
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(traversal)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "条目名不合法：../../evil.png");
        // 不是预期的文件类型
        Map<String, byte[]> badType = new LinkedHashMap<>();
        badType.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        badType.put("top/evil.jsp", utf8("<% %>"));
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(badType)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "不支持的文件：top/evil.jsp");
        // 缺 dashboard.json、不是 ZIP、空文件
        Map<String, byte[]> noJson = new LinkedHashMap<>();
        noJson.put("top/image/a.png", PNG);
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(noJson)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "缺少 dashboard.json");
        assertServiceException(() -> dashboardService.importDashboard("target",
                new MockMultipartFile("file", "a.zip", "application/zip", utf8("plain text"))),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "缺少 dashboard.json");
        assertServiceException(() -> dashboardService.importDashboard("target",
                new MockMultipartFile("file", "a.zip", "application/zip", new byte[0])),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "文件为空");
        // dashboard.json 不合法、缺 dashboard、缺 widgets
        for (String json : new String[]{"not json", "{}", "{\"dashboard\":{\"title\":\"t\"}}"}) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("top/dashboard.json", utf8(json));
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> dashboardService.importDashboard("target", zipFile(entries)));
        }
        // 引用的图片不是图片：拒绝，且没有上传
        String id = "33333333-3333-4333-8333-333333333333";
        Map<String, byte[]> fakeImage = new LinkedHashMap<>();
        fakeImage.put("top/dashboard.json", utf8(dashboardJson("x", "image/" + id, "")));
        fakeImage.put("top/image/" + id + ".png", utf8("<script>alert(1)</script>"));
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(fakeImage)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "图片 " + id + " 不是支持的图片格式");
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
        // 以上都没有写入
        assertNull(dashboardMapper.selectByReportCode("target"));
    }

    @Test
    public void testImportDashboard_fieldConstraints() {
        // 导入复用保存接口的 VO 字段约束：标题、背景图片地址、组件类型超长时拒绝整个导入，图片还没上传，大屏没有写入
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        String id = "55555555-5555-4555-8555-555555555555";
        // 准备参数：标题、背景图片地址、组件类型各一种超长的情况
        String[][] cases = {
                {dashboardJson("x", StrUtil.repeat('t', 255), "image/" + id, "widget-image"), "看板标题长度不能超过 254 个字符"},
                {dashboardJson("x", "导入的", StrUtil.repeat('u', 255), "widget-image"), "背景图片地址长度不能超过 254 个字符"},
                {dashboardJson("x", "导入的", "image/" + id, StrUtil.repeat('w', 51)), "组件类型长度不能超过 50 个字符"},
        };
        for (String[] item : cases) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("top/dashboard.json", utf8(item[0]));
            entries.put("top/image/" + id + ".png", PNG);
            // 调用，并断言异常
            assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                    AJ_DASHBOARD_IMPORT_FILE_INVALID, "dashboard.json " + item[1]);
        }
        // 断言：没有上传图片，大屏没有写入
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
        assertNull(dashboardMapper.selectByReportCode("target"));
    }

    @Test
    public void testImportDashboard_backgroundInZip_replacedUrlTooLong() {
        // 文件服务返回的新地址超过 254（如带签名的地址）：按导入参数错误拒绝，大屏没有写入
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        String id = "77777777-7777-4777-8777-777777777777";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "导入的", "image/" + id, "widget-image")));
        entries.put("top/image/" + id + ".png", PNG);
        // mock 方法：文件服务返回超长的新地址
        when(fileApi.createFile(any(byte[].class), anyString())).thenReturn("http://s3.test/bg.png?X-Amz-Signature=" + StrUtil.repeat('s', 250));

        // 调用，并断言异常
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "dashboard.json 背景图片地址长度不能超过 254 个字符");
        // 断言：图片已上传一次，但大屏、组件都没有写入
        verify(fileApi).createFile(any(byte[].class), anyString());
        assertNull(dashboardMapper.selectByReportCode("target"));
        assertTrue(widgetMapper.selectListByReportCode("target").isEmpty());
    }

    private static String dashboardJson(String reportCode, String title, String bgAddress, String widgetType) {
        return "{\"reportCode\":\"" + reportCode + "\",\"dashboard\":{\"title\":\"" + title + "\",\"backgroundImage\":\"" + bgAddress + "\"},"
                + "\"widgets\":[{\"type\":\"" + widgetType + "\",\"value\":{\"setup\":{}}}]}";
    }

    @Test
    public void testImportDashboard_unreferencedImageNotUploaded() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // 准备参数：ZIP 里有一张没被引用的图片
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        entries.put("top/image/44444444-4444-4444-8444-444444444444.png", PNG);

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));

        // 断言：没被引用的图片不上传
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
    }

    @Test
    public void testImportDashboard_targetValidation() {
        // 准备参数
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("x", "", "")));
        // 调用，并断言异常：目标报表不存在
        assertServiceException(() -> dashboardService.importDashboard("none", zipFile(entries)), AJ_REPORT_NOT_EXISTS);
        // mock 数据：类型不是大屏的报表
        insertReport(reportMapper, "xls", EXCEL);
        // 调用，并断言异常
        assertServiceException(() -> dashboardService.importDashboard("xls", zipFile(entries)),
                AJ_DASHBOARD_REPORT_TYPE_INVALID, "xls");
    }

    private static final String SCREEN = "screen";
    private static final String EXCEL = "excel";
    /**
     * 最小的合法 PNG 文件头（识别格式只看文件头）
     */
    private static final byte[] PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0, 1, 2, 3};

    private static AjReportDO insertReport(AjReportMapper mapper, String code, String type) {
        AjReportDO report = new AjReportDO().setName("名称-" + code).setCode(code).setType(type)
                .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L);
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        mapper.insert(report);
        return report;
    }

    private static AjDashboardWidgetDO insertWidget(AjDashboardWidgetMapper mapper, String code, String type, String data, int sort) {
        AjDashboardWidgetDO widget = new AjDashboardWidgetDO().setReportCode(code).setType(type).setSetup("{}")
                .setData(data).setCollapse("{}").setPosition("{}").setOptions("{}").setSort(sort);
        mapper.insert(widget);
        return widget;
    }

    /**
     * @param entries 条目名 -> 内容，按迭代顺序写入；条目名以 / 结尾为目录条目
     */
    private static byte[] zip(Map<String, byte[]> entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                if (!entry.getKey().endsWith("/")) {
                    zip.write(entry.getValue());
                }
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

}
