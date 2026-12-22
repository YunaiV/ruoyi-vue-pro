package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.io.NullOutputStream;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.xss.config.XssProperties;
import cn.iocoder.yudao.framework.xss.core.clean.JsoupXssCleaner;
import cn.iocoder.yudao.framework.xss.core.json.XssStringJsonDeserializer;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardFitModeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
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
import org.mockito.AdditionalAnswers;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_DESIGN;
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
    private AjReportServiceImpl reportService;
    @Resource
    private DataSource dataSource;

    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean // 删除报表时撤销分享，用例里验证被调用
    private AjShareService shareService;
    // 报表可见范围校验、修改基本信息时用到
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;

    /**
     * 图片下载：静态方法，按测试用例打桩
     */
    private MockedStatic<AjDashboardImageUtils> imageUtilsMock;

    @BeforeEach
    public void setUp() {
        imageUtilsMock = mockStatic(AjDashboardImageUtils.class);
        // 原来隐含「后台不受限」的取数用例，需要显式有大屏设计权限；没有设计权限的用例自己改成 false
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(true);
        // 登录取数必须带报表编码：取数用例默认用这张大屏报表（还没有保存过设计）
        insertReport(reportMapper, CHART_REPORT_CODE, SCREEN);
    }

    @AfterEach
    public void tearDown() {
        imageUtilsMock.close();
        SecurityContextHolder.clearContext();
    }

    /**
     * 按报表编码统计报表行数，绕过逻辑删除过滤
     */
    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 模拟设计器：带上详情里的版本号保存
     */
    private JSONObject sampleObject(String reportCode, Integer version) {
        return sampleObject(reportCode).fluentPut("version", version);
    }

    private static JSONObject sampleObject(String reportCode) {
        return JSON.parseObject("{\"reportCode\":\"" + reportCode + "\","
                + "\"dashboard\":{\"title\":\"T\",\"width\":1920,\"height\":1080,\"backgroundColor\":\"#000\","
                + "\"backgroundImageUrl\":\"\",\"presetLine\":\"[]\",\"refreshSeconds\":0,\"fitMode\":1},"
                + "\"widgets\":["
                + "{\"type\":\"widget-text\",\"value\":{\"setup\":{\"a\":1},\"data\":{\"setCode\":\"s1\",\"chartType\":\"widget-barchart\"},"
                + "\"position\":{\"x\":1},\"collapse\":{\"c\":true}},\"options\":{\"k\":\"v\"}},"
                + "{\"type\":\"widget-empty\",\"value\":{}}]}");
    }

    @Test
    public void testSaveDashboard_create() {
        // mock 数据：登记大屏报表，还没有保存过设计
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        assertEquals(0, meta("scr").getVersion());
        assertNull(contentOf("scr"));

        // 调用：从未保存过的大屏也用报表当前版本 0 保存
        Integer version = save(sampleObject("scr"));
        // 断言：返回新版本 1
        assertEquals(1, version);
        // 断言：版本号加一，数据集登记由组件推导
        AjReportDO saved = meta("scr");
        assertEquals(1, saved.getVersion());
        assertEquals(Collections.singletonList("s1"), saved.getSetCodes());
        // 断言：请求里的设计内容原样存在 content 里，组件按顺序，JSON 属性原样保存
        assertEquals(designContent(sampleObject("scr")), contentOf("scr"));
        JSONObject content = contentJson("scr");
        assertEquals(new HashSet<>(Arrays.asList("dashboard", "widgets")), content.keySet());
        JSONObject dashboard = content.getJSONObject("dashboard");
        assertEquals("T", dashboard.getString("title"));
        assertEquals(1920, dashboard.getIntValue("width"));
        assertEquals(1080, dashboard.getIntValue("height"));
        assertEquals("#000", dashboard.getString("backgroundColor"));
        assertEquals(AjDashboardFitModeEnum.CONTAIN.getMode(), dashboard.getInteger("fitMode")); // 请求带的适配方式原样保存
        JSONArray widgets = content.getJSONArray("widgets");
        assertEquals(2, widgets.size());
        assertEquals("widget-text", widgets.getJSONObject(0).getString("type"));
        assertEquals("widget-empty", widgets.getJSONObject(1).getString("type"));
        JSONObject value = widgets.getJSONObject(0).getJSONObject("value");
        assertEquals(new JSONObject().fluentPut("a", 1), value.getJSONObject("setup"));
        assertEquals(new JSONObject().fluentPut("x", 1), value.getJSONObject("position"));
        assertEquals(new JSONObject().fluentPut("c", true), value.getJSONObject("collapse"));
        assertEquals(new JSONObject().fluentPut("k", "v"), widgets.getJSONObject(0).getJSONObject("options"));

        // 断言：经详情读回，编号、编码、版本号在顶层，取报表行的；content 原样是库里的内容
        AjDashboardDesignRespVO result = dashboardService.getDashboardDesign("scr");
        assertEquals(report.getId(), result.getReportId());
        assertEquals("scr", result.getReportCode());
        assertEquals(1, result.getVersion());
        assertEquals(contentOf("scr"), result.getContent());
    }

    @Test
    public void testSaveDashboard_emptyValueReadBackAsIs() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);

        // 调用
        save(sampleObject("scr"));
        // 断言：第二个组件的 value 为空对象、options 为空：后端原样读回，不补空对象（缺省值由前端 dashboardContent.ts 统一补）
        JSONObject widget = widgetsOf(readContent("scr")).getJSONObject(1);
        assertEquals("widget-empty", widget.getString("type"));
        assertEquals(new JSONObject(), widget.getJSONObject("value"));
        assertFalse(widget.containsKey("options"));
    }

    @Test
    public void testSaveDashboard_replacesWholeContent() {
        // mock 数据：保存一次；另一个大屏也有内容
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);

        // 调用，并断言
        assertEquals(1, save(sampleObject("scr")));
        insertReport(reportMapper, "other", SCREEN);
        assertEquals(1, save(sampleObject("other")));
        String otherContent = contentOf("other");

        // 第二次保存：只剩一个组件，标题改了
        JSONObject second = sampleObject("scr", 1);
        dashboardOf(second).put("title", "T2");
        second.put("widgets", new JSONArray(widgetsOf(second).subList(0, 1)));
        assertEquals(2, save(second));
        // 断言：报表行被更新而不是新建，内容整体替换，其他大屏不受影响
        AjReportDO row = meta("scr");
        assertEquals(report.getId(), row.getId());
        assertEquals(2, row.getVersion());
        JSONObject content = readContent("scr");
        assertEquals("T2", dashboardOf(content).getString("title"));
        assertEquals(1, widgetsOf(content).size());
        assertEquals(1, countRows("scr", false));
        assertEquals(otherContent, contentOf("other"));
        assertEquals(1, meta("other").getVersion());
    }

    @Test
    public void testSaveDashboard_widgetOrderKept() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);
        // 准备参数：组件顺序反过来保存
        JSONObject object = sampleObject("scr");
        Collections.reverse(widgetsOf(object));

        // 调用
        save(object);
        // 断言：读回的组件顺序与保存时一致
        JSONArray widgets = widgetsOf(readContent("scr"));
        assertEquals("widget-empty", widgets.getJSONObject(0).getString("type"));
        assertEquals("widget-text", widgets.getJSONObject(1).getString("type"));
    }

    @Test
    public void testSaveDashboard_versionRequired() {
        // mock 数据：登记大屏报表，请求带着报表编号
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        JSONObject noVersion = sampleObject("scr").fluentPut("reportId", report.getId());

        // 调用，并断言异常：顶层没有版本号；dashboard 里的版本号不作数
        assertServiceException(() -> dashboardService.designDashboard(designReq(noVersion)), AJ_REPORT_VERSION_REQUIRED);
        // 断言
        dashboardOf(noVersion).put("version", 0);
        assertServiceException(() -> dashboardService.designDashboard(designReq(noVersion)), AJ_REPORT_VERSION_REQUIRED);
        assertNull(contentOf("scr"));
        assertEquals(0, meta("scr").getVersion());

        // 顶层 version
        noVersion.put("version", 0);
        assertEquals(1, dashboardService.designDashboard(designReq(noVersion)));
    }

    @Test
    public void testSaveDashboard_reportIdMismatch() {
        // mock 数据：登记大屏报表
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        JSONObject object = sampleObject("scr", 0);

        // 调用，并断言异常：没带 reportId
        assertServiceException(() -> dashboardService.designDashboard(designReq(object)), AJ_REPORT_NOT_EXISTS);
        // 与库里不一致
        object.put("reportId", report.getId() + 1000);
        assertServiceException(() -> dashboardService.designDashboard(designReq(object)), AJ_REPORT_NOT_EXISTS);
        // 断言：没有落库
        assertNull(contentOf("scr"));
        assertEquals(0, meta("scr").getVersion());
        // 带对了可以保存
        object.put("reportId", report.getId());
        assertEquals(1, dashboardService.designDashboard(designReq(object)));
    }

    @Test
    public void testSaveDashboard_versionConflict_staleVersion() {
        // mock 数据：登记报表，已保存过一次（版本 1）
        insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        // 两个人都打开了版本 1：先保存的成功，后保存的冲突，且不改动已保存的内容
        JSONObject first = sampleObject("scr", 1);
        dashboardOf(first).put("title", "先保存");
        assertEquals(2, save(first));
        JSONObject stale = sampleObject("scr", 1);
        dashboardOf(stale).put("title", "后保存");
        stale.put("widgets", new JSONArray(widgetsOf(stale).subList(0, 1)));

        // 调用，并断言异常：带旧版本号保存，冲突
        assertServiceException(() -> save(stale), AJ_DATA_VERSION_CONFLICT);
        // 断言：第一个人保存的内容没有被覆盖
        JSONObject content = readContent("scr");
        assertEquals("先保存", dashboardOf(content).getString("title"));
        assertEquals(2, dashboardService.getDashboardDesign("scr").getVersion());
        assertEquals(2, widgetsOf(content).size());
        // 带着保存返回的新版本号可以继续保存
        assertEquals(3, save(sampleObject("scr", 2)));
    }

    @Test
    public void testSaveDashboard_versionConflict_firstSaveRace() {
        // mock 数据：登记报表，还没有保存过设计
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        // 两个人打开时都还没有设计（版本 0）：先保存的成功，后保存的冲突
        JSONObject first = sampleObject("scr", 0).fluentPut("reportId", report.getId());
        JSONObject late = sampleObject("scr", 0).fluentPut("reportId", report.getId());
        dashboardOf(late).put("title", "后保存");
        assertEquals(1, dashboardService.designDashboard(designReq(first)));

        // 调用，并断言异常：后到的保存冲突
        assertServiceException(() -> dashboardService.designDashboard(designReq(late)), AJ_DATA_VERSION_CONFLICT);
        // 断言：仍然只有一行，内容是先保存的，版本号只加了一次
        assertEquals(1, countRows("scr", false));
        assertEquals("T", dashboardOf(readContent("scr")).getString("title"));
        assertEquals(1, meta("scr").getVersion());
    }

    @Test
    public void testSaveDashboard_oldPageRejectedAfterDeleteAndRecreate() {
        // mock 数据：保存大屏（版本 1）；设计器打开时带着旧报表的编号和版本号
        AjReportDO old = insertReport(reportMapper, "scr", SCREEN);
        assertEquals(1, save(sampleObject("scr")));
        JSONObject stale = sampleObject("scr", 1).fluentPut("reportId", old.getId());
        JSONObject sameVersion = sampleObject("scr", 0).fluentPut("reportId", old.getId());
        // 页面打开后，报表被删除，同编码重建
        reportService.deleteReport(old.getId(), AjReportTypeEnum.SCREEN_TYPES);
        verify(shareService).deleteShareListByReportCode("scr");
        AjReportDO recreated = insertReport(reportMapper, "scr", SCREEN);
        assertNotEquals(old.getId(), recreated.getId());

        // 调用，并断言异常：旧页面（旧 reportId）保存被拒，即使版本号碰巧与新报表一致也一样
        assertServiceException(() -> dashboardService.designDashboard(designReq(stale)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> dashboardService.designDashboard(designReq(sameVersion)), AJ_REPORT_NOT_EXISTS);
        // 断言：新报表没有被写入；带新报表编号的页面可以保存
        assertNull(contentOf("scr"));
        assertEquals(0, meta("scr").getVersion());
        JSONObject fresh = sampleObject("scr", 0).fluentPut("reportId", recreated.getId());
        assertEquals(1, dashboardService.designDashboard(designReq(fresh)));
    }

    @Test
    public void testSaveDashboard_copiedDashboardCanBeSaved() {
        // mock 数据：保存带适配方式的大屏，再复制报表
        AjReportDO source = insertReport(reportMapper, "scr", SCREEN);
        JSONObject object = sampleObject("scr");
        dashboardOf(object).put("fitMode", AjDashboardFitModeEnum.HEIGHT.getMode());

        // 调用，并断言
        assertEquals(1, save(object));
        AjReportCopyReqVO copyReq = new AjReportCopyReqVO();
        copyReq.setId(source.getId());
        copyReq.setCode("scr_copy");
        copyReq.setName("副本");
        Long copyId = reportService.copyReport(copyReq, AjReportTypeEnum.SCREEN_TYPES);
        // 断言：副本有内容和数据集登记，版本 0
        AjReportDO copy = meta("scr_copy");
        assertEquals(0, copy.getVersion());
        assertEquals(Collections.singletonList("s1"), copy.getSetCodes());
        assertEquals(contentOf("scr"), contentOf("scr_copy"));
        AjDashboardDesignRespVO detail = dashboardService.getDashboardDesign("scr_copy");
        assertEquals(copyId, detail.getReportId());
        assertEquals(0, detail.getVersion());
        assertEquals(2, widgetsOf(readContent("scr_copy")).size());

        // 调用：复制出的大屏（有内容、版本 0）可以保存；适配方式取保存请求里的（等比居中），不取原内容
        JSONObject copySave = sampleObject("scr_copy", 0).fluentPut("reportId", copyId);
        dashboardOf(copySave).put("title", "副本标题");
        assertEquals(1, dashboardService.designDashboard(designReq(copySave)));
        // 断言：副本已更新，源大屏不受影响
        JSONObject copyDashboard = dashboardOf(readContent("scr_copy"));
        assertEquals("副本标题", copyDashboard.getString("title"));
        assertEquals(AjDashboardFitModeEnum.CONTAIN.getMode(), copyDashboard.getInteger("fitMode"));
        assertEquals("T", dashboardOf(readContent("scr")).getString("title"));
        assertEquals(1, meta("scr").getVersion());
    }

    @Test
    public void testSaveDashboard_staleAfterUpdateReportInfo() {
        // mock 数据：已保存设计的报表（版本 1）和从未保存设计的报表（版本 0）；设计器各自打开
        AjReportDO designed = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        AjReportDO empty = insertReport(reportMapper, "scr2", SCREEN);
        JSONObject designedPage = sampleObject("scr", 1).fluentPut("reportId", designed.getId());
        JSONObject emptyPage = sampleObject("scr2", 0).fluentPut("reportId", empty.getId());

        // 调用：另一个人修改两张报表的基本信息，版本号各加一
        reportService.updateReport(updateInfoReq(designed.getId(), "scr", 1), AjReportTypeEnum.SCREEN_TYPES);
        reportService.updateReport(updateInfoReq(empty.getId(), "scr2", 0), AjReportTypeEnum.SCREEN_TYPES);
        assertEquals(2, meta("scr").getVersion());
        assertEquals(1, meta("scr2").getVersion());
        // 断言：两个旧页面保存都冲突，内容没有被改动
        assertServiceException(() -> dashboardService.designDashboard(designReq(designedPage)), AJ_DATA_VERSION_CONFLICT);
        assertServiceException(() -> dashboardService.designDashboard(designReq(emptyPage)), AJ_DATA_VERSION_CONFLICT);
        assertEquals("T", dashboardOf(readContent("scr")).getString("title"));
        assertNull(contentOf("scr2"));
        // 重新打开（取详情里新的版本号）后可以保存；从未保存过设计的报表用它当前的版本号 1
        assertEquals(3, save(sampleObject("scr", dashboardService.getDashboardDesign("scr").getVersion())));
        assertEquals(2, save(sampleObject("scr2", dashboardService.getDashboardDesign("scr2").getVersion())));
    }

    private static AjReportSaveReqVO updateInfoReq(Long id, String code, Integer version) {
        AjReportSaveReqVO reqVO = new AjReportSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode(code);
        reqVO.setName("新名称-" + code);
        reqVO.setType(SCREEN);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setVersion(version);
        return reqVO;
    }

    @Test
    public void testSaveDashboard_contentStoredAsIs() {
        // 设计内容由设计器决定：自定义字段（含组件、组件值上的）原样保存，后端不过滤、不补缺省、不合并请求顶层的编号、版本号
        // mock 数据：登记大屏报表
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        String content = "{\"dashboard\":{\"title\":\"T\",\"custom\":{\"theme\":\"dark\"},\"id\":12345},"
                + "\"widgets\":[{\"type\":\"widget-text\",\"ext\":[1,2],\"value\":{\"setup\":{\"a\":1},\"widgetId\":\"w1\","
                + "\"data\":{\"dynamicData\":{\"setCode\":\"s1\"}}}}],\"designerVersion\":2}";

        // 调用
        assertEquals(1, dashboardService.designDashboard(designReq(report.getId(), "scr", 0, content)));
        // 断言：库里、登录详情、匿名分享都是请求里的原文；编号、版本号只在详情顶层，取报表行
        assertEquals(content, contentOf("scr"));
        AjDashboardDesignRespVO result = dashboardService.getDashboardDesign("scr");
        assertEquals(content, result.getContent());
        assertEquals(report.getId(), result.getReportId());
        assertEquals(1, result.getVersion());
        assertEquals(content, dashboardService.getDashboardForShare(report.getId()).getContent());
        // 数据集登记照常从组件读出
        assertEquals(Collections.singletonList("s1"), meta("scr").getSetCodes());
    }

    @Test
    public void testSaveDashboard_contentNotJsonObject() {
        // 设计内容不是 JSON 对象时拒绝：数据集登记要能读出组件；不写入，版本号不变
        // mock 数据：登记大屏报表
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);

        // 调用，并断言异常
        for (String content : new String[]{"not json", "[1,2]", "123", "null", "{\"dashboard\":", "{}x"}) {
            assertServiceException(() -> dashboardService.designDashboard(designReq(report.getId(), "scr", 0, content)),
                    AJ_DASHBOARD_CONTENT_INVALID);
        }
        // 断言
        assertNull(contentOf("scr"));
        assertEquals(0, meta("scr").getVersion());

        // 调用：是 JSON 对象但组件结构不认识（没有 widgets、widgets 不是数组、组件或组件值不是对象）时照常保存，不登记数据集
        assertEquals(1, dashboardService.designDashboard(designReq(report.getId(), "scr", 0, "{\"dashboard\":{}}")));
        assertEquals(2, dashboardService.designDashboard(designReq(report.getId(), "scr", 1, "{\"widgets\":{}}")));
        assertEquals(3, dashboardService.designDashboard(designReq(report.getId(), "scr", 2,
                "{\"widgets\":[1,\"x\",null,{\"value\":[]},{\"value\":{\"data\":\"s1\"}}]}")));
        assertTrue(meta("scr").getSetCodes().isEmpty());
    }

    @Test
    public void testSaveDashboard_linkageByWidgetId() {
        // mock 数据
        // 联动配置在 setup.componentLinkage 里，按组件的 setup.widgetId 关联：整体保存两次后仍然有效
        insertReport(reportMapper, "scr", SCREEN);
        JSONObject object = JSON.parseObject("{\"reportCode\":\"scr\",\"dashboard\":{\"title\":\"T\"},\"widgets\":["
                + "{\"type\":\"widget-select\",\"value\":{\"setup\":{\"widgetId\":\"w-src\",\"componentLinkage\":"
                + "[{\"widgetId\":\"w-dst\",\"paramsConfig\":[{\"originKey\":\"value\",\"targetKey\":\"area\"}]}]}}},"
                + "{\"type\":\"widget-barchart\",\"value\":{\"setup\":{\"widgetId\":\"w-dst\"},"
                + "\"data\":{\"dataType\":\"dynamicData\",\"dynamicData\":{\"setCode\":\"s1\"}}}}]}");

        // 调用：保存两次
        assertEquals(1, save(object));
        object.put("version", 1);
        assertEquals(2, save(object));
        // 断言：联动配置按 widgetId 关联，重新保存后仍然有效
        JSONArray widgets = widgetsOf(readContent("scr"));
        JSONObject linkage = setupOf(widgets, 0).getJSONArray("componentLinkage").getJSONObject(0);
        assertEquals("w-dst", linkage.getString("widgetId"));
        assertEquals("area", linkage.getJSONArray("paramsConfig").getJSONObject(0).getString("targetKey"));
        assertEquals("w-dst", setupOf(widgets, 1).getString("widgetId"));
        // 数据集引用来自 dynamicData
        assertEquals(Collections.singletonList("s1"), meta("scr").getSetCodes());
    }

    @Test
    public void testSaveDashboard_setCodesDerivedFromWidgets() {
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);
        // 准备参数：各种形态的组件数据
        JSONObject object = JSON.parseObject("{\"reportCode\":\"scr\",\"dashboard\":{\"title\":\"T\"},\"widgets\":["
                // 先取 dynamicData.setCode，顶层 setCode 被忽略
                + "{\"type\":\"w1\",\"value\":{\"data\":{\"setCode\":\"ignored\",\"dynamicData\":{\"setCode\":\"d1\"}}}},"
                // 只有顶层 setCode：含逗号的编码原样
                + "{\"type\":\"w2\",\"value\":{\"data\":{\"setCode\":\"a,b\"}}},"
                // dynamicData.setCode 为空白时回退顶层
                + "{\"type\":\"w3\",\"value\":{\"data\":{\"setCode\":\"top\",\"dynamicData\":{\"setCode\":\" \"}}}},"
                // 重复
                + "{\"type\":\"w4\",\"value\":{\"data\":{\"dynamicData\":{\"setCode\":\"d1\"}}}},"
                // 空串、不是字符串、没有 value、更深一层的不计
                + "{\"type\":\"w5\",\"value\":{\"data\":{\"setCode\":\"\"}}},"
                + "{\"type\":\"w6\",\"value\":{\"data\":{\"setCode\":123}}},"
                + "{\"type\":\"w7\"},"
                + "{\"type\":\"w8\",\"value\":{\"data\":{\"nested\":{\"setCode\":\"s9\"}}}}]}");

        // 调用
        assertEquals(1, save(object));
        // 断言：登记按组件顺序去重，含逗号的编码原样往返
        List<String> expected = Arrays.asList("d1", "a,b", "top");
        assertEquals(expected, meta("scr").getSetCodes());

        // 调用：再保存，只剩一个组件、一个没有引用数据集的组件
        JSONObject second = sampleObject("scr", 1);
        second.put("widgets", JSONArray.of(widgetsOf(object).get(1), widgetsOf(object).get(6)));
        assertEquals(2, save(second));
        // 断言：登记随之更新
        assertEquals(Collections.singletonList("a,b"), meta("scr").getSetCodes());

        // 调用：所有组件都没有引用数据集
        second = sampleObject("scr", 2);
        second.put("widgets", JSONArray.of(widgetsOf(object).get(6)));
        assertEquals(3, save(second));
        // 断言：登记清空
        assertTrue(meta("scr").getSetCodes().isEmpty());
    }

    @Test
    public void testSaveDashboard_largeContentOver16MiB() {
        // 大屏没有新增的容量限额：序列化后超过 16 MiB 也能保存并完整读回（content 列不带长度）
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "big_scr", SCREEN);
        // 准备参数：一个组件的属性里有 17 MiB 的字符串
        String big = StrUtil.repeat('x', 17 * 1024 * 1024);
        JSONObject object = sampleObject("big_scr");
        setupOf(widgetsOf(object), 0).put("big", big);

        // 调用
        assertEquals(1, save(object));
        // 断言：库里的内容超过 16 MiB，完整读回
        assertTrue(contentOf("big_scr").length() > 16 * 1024 * 1024);
        JSONArray widgets = widgetsOf(readContent("big_scr"));
        assertEquals(2, widgets.size());
        assertTrue(big.equals(setupOf(widgets, 0).getString("big")));
        assertEquals(1, setupOf(widgets, 0).getIntValue("a"));

        // 调用：很多组件拼出 17 MiB 以上（1800 个，每个约 10 KiB 的属性），覆盖保存
        JSONObject many = sampleObject("big_scr", 1);
        String chunk = StrUtil.repeat('y', 10 * 1024);
        JSONArray manyWidgets = new JSONArray();
        for (int i = 0; i < 1800; i++) {
            manyWidgets.add(new JSONObject().fluentPut("type", "widget-text").fluentPut("value",
                    new JSONObject().fluentPut("setup", new JSONObject().fluentPut("i", i).fluentPut("text", chunk))));
        }
        many.put("widgets", manyWidgets);
        assertEquals(2, save(many));
        assertTrue(contentOf("big_scr").length() > 16 * 1024 * 1024);
        JSONArray readBack = widgetsOf(readContent("big_scr"));
        assertEquals(1800, readBack.size());
        assertEquals(1799, setupOf(readBack, 1799).getIntValue("i"));
        assertTrue(chunk.equals(setupOf(readBack, 1799).getString("text")));
    }

    @Test
    public void testDeleteReport_thenRecreate_noOldDashboard() {
        // mock 数据
        // 报表删除后同编码重建：读不到旧大屏，可以重新首次保存
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        reportService.deleteReport(report.getId(), AjReportTypeEnum.SCREEN_TYPES);
        assertEquals(1, countRows("scr", true));

        // mock 数据：同编码重建报表
        AjReportDO recreated = insertReport(reportMapper, "scr", SCREEN);

        // 调用
        AjDashboardDesignRespVO empty = dashboardService.getDashboardDesign("scr");
        // 断言：读不到旧设计（content 为空，版本号是新报表的 0），可以重新首次保存
        assertNull(empty.getContent());
        assertEquals(recreated.getId(), empty.getReportId());
        assertEquals(0, empty.getVersion());
        assertNull(meta("scr").getSetCodes()); // 新报表没有登记
        assertServiceException(() -> dashboardService.exportDashboard("scr", 1), AJ_DASHBOARD_NOT_DESIGNED);
        JSONObject object = sampleObject("scr");
        object.put("widgets", new JSONArray(widgetsOf(object).subList(0, 1)));
        assertEquals(1, save(object));
        assertEquals(1, widgetsOf(readContent("scr")).size());
        assertEquals(1, countRows("scr", false));
    }

    @Test
    public void testSaveDashboard_deletedReportNotExists() {
        // mock 数据：报表已被逻辑删除
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        reportService.deleteReport(report.getId(), AjReportTypeEnum.SCREEN_TYPES);

        // 调用，并断言异常
        assertServiceException(() -> save(sampleObject("scr")), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testSaveDashboard_validation() {
        // 调用，并断言异常：依次校验报表不存在、报表类型不是大屏，失败时不落库
        // 报表不存在
        assertServiceException(() -> save(sampleObject("none")), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> save(sampleObject("")), AJ_REPORT_NOT_EXISTS);
        // 类型不是大屏
        insertReport(reportMapper, "xls", EXCEL);
        assertServiceException(() -> save(sampleObject("xls")),
                AJ_DASHBOARD_REPORT_TYPE_INVALID, "xls");
        // 断言：校验失败不留下任何数据
        assertNull(contentOf("xls"));
        assertEquals(0, meta("xls").getVersion());
        assertNull(meta("none"));
    }

    @Test
    public void testDesignReqVO_validation() {
        // 保存接口的必填由 VO 的校验注解负责（Controller 上 @Valid）：报表编号、编码、设计内容；设计内容里的字段不做校验
        ValidationUtils.validate(designReq(sampleObject("scr", 0).fluentPut("reportId", 1L)));
        ValidationUtils.validate(designReq(1L, StrUtil.repeat('a', 50), 0, "{}"));
        assertViolation(designReq(null, "scr", 0, "{}"), "报表编号不能为空");
        assertViolation(designReq(1L, "", 0, "{}"), "报表编码不能为空");
        assertViolation(designReq(1L, StrUtil.repeat('a', 51), 0, "{}"), "报表编码长度不能超过 50");
        assertViolation(designReq(1L, "scr", 0, null), "设计内容不能为空");
        assertViolation(designReq(1L, "scr", 0, " "), "设计内容不能为空");
        // 设计内容里的超长标题、缺省或不认识的适配方式都不拦
        JSONObject free = sampleObject("scr", 0).fluentPut("reportId", 1L);
        dashboardOf(free).put("title", StrUtil.repeat('t', 255));
        dashboardOf(free).remove("fitMode");
        ValidationUtils.validate(designReq(free));
        dashboardOf(free).put("fitMode", 9);
        ValidationUtils.validate(designReq(free));
    }

    private static void assertViolation(AjDashboardDesignReqVO object, String message) {
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(object));
        assertEquals(1, ex.getConstraintViolations().size());
        assertEquals(message, ex.getConstraintViolations().iterator().next().getMessage());
    }

    @Test
    public void testGetDashboard_notExists_returnsEmptyObject() {
        // 调用
        AjDashboardDesignRespVO none = dashboardService.getDashboardDesign("none");
        // 断言：报表不存在返回空对象（没有报表编号，设计器据此不允许保存）
        assertNull(none.getReportId());
        assertNull(none.getReportCode());
        assertNull(none.getVersion());
        assertNull(none.getContent());
        assertNull(dashboardService.getDashboardForShare(9999L).getReportId());

        // mock 数据：类型不是大屏的报表
        insertReport(reportMapper, "xls", EXCEL);

        // 调用：同样返回空对象
        Long reportId = dashboardService.getDashboardDesign("xls").getReportId();
        String reportCode = dashboardService.getDashboardDesign("xls").getReportCode();
        Long reportId2 = dashboardService.getDashboardForShare(meta("xls").getId()).getReportId();
        // 断言
        assertNull(reportId);
        assertNull(reportCode);
        assertNull(reportId2);
    }

    @Test
    public void testGetDashboard_neverDesigned_hasReportInfoAndNullContent() {
        // mock 数据：登记报表，但还没有保存设计
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);

        // 调用：管理端、匿名分享读取设计
        List<AjDashboardDesignRespVO> results = Arrays.asList(dashboardService.getDashboardDesign("scr"),
                dashboardService.getDashboardForShare(meta("scr").getId()));
        // 断言：顶层始终有 reportId、reportCode、version（新建为 0），content 为 null
        for (AjDashboardDesignRespVO result : results) {
            assertEquals(report.getId(), result.getReportId());
            assertEquals("scr", result.getReportCode());
            assertEquals(0, result.getVersion());
            assertNull(result.getContent());
        }
    }

    @Test
    public void testGetDashboard_success() {
        // mock 数据：保存大屏
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));

        // 调用
        AjDashboardDesignRespVO result = dashboardService.getDashboardDesign("scr");
        // 断言：元信息在顶层，content 原样是库里的 {dashboard, widgets}
        assertEquals(report.getId(), result.getReportId());
        assertEquals("scr", result.getReportCode());
        assertEquals(1, result.getVersion());
        assertEquals(contentOf("scr"), result.getContent());
        JSONObject content = readContent("scr");
        assertEquals("T", dashboardOf(content).getString("title"));
        JSONArray widgets = widgetsOf(content);
        assertEquals(2, widgets.size());
        assertEquals("widget-text", widgets.getJSONObject(0).getString("type"));
        assertEquals(1, setupOf(widgets, 0).getIntValue("a"));
        assertEquals("s1", widgets.getJSONObject(0).getJSONObject("value").getJSONObject("data").getString("setCode"));
        assertEquals("v", widgets.getJSONObject(0).getJSONObject("options").getString("k"));
        // 匿名分享读到同样的内容
        AjDashboardDesignRespVO shared = dashboardService.getDashboardForShare(meta("scr").getId());
        assertEquals(JsonUtils.toJsonString(result), JsonUtils.toJsonString(shared));
    }

    @Test
    public void testGetDashboard_closedReport_needsDesignPermission() {
        // mock 数据：保存大屏后关闭
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // mock 方法：没有设计权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(false);

        // 调用，并断言异常：看关闭的大屏按不存在
        assertServiceException(() -> dashboardService.getDashboardDesign("scr"), AJ_REPORT_NOT_EXISTS);

        // mock 方法：有设计权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(true);

        // 调用，并断言：有设计权限的人还能看
        assertEquals("T", dashboardOf(readContent("scr")).getString("title"));

        // 调用，并断言：匿名分享入口不做登录校验（关闭时的分享不可访问由分享访问服务负责）
        assertEquals("T", dashboardOf(readShareContent(meta("scr").getId())).getString("title"));
    }

    @Test
    public void testGetDashboard_viewScopeAssign_noAccess() {
        // mock 数据：保存大屏，可见范围指定用户 100
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setViewScope(AjReportViewScopeEnum.ASSIGN.getScope())
                .setViewUserIds(Arrays.asList(100L)));

        // 调用，并断言异常：范围外的登录用户、没有登录用户都被拒
        login(200L);
        assertServiceException(() -> dashboardService.getDashboardDesign("scr"), AJ_REPORT_NO_ACCESS);
        // 断言
        SecurityContextHolder.clearContext();
        assertServiceException(() -> dashboardService.getDashboardDesign("scr"), AJ_REPORT_NO_ACCESS);
        // 范围内的用户可以
        login(100L);
        assertEquals("T", dashboardOf(readContent("scr")).getString("title"));
        // 匿名分享入口不看可见范围
        SecurityContextHolder.clearContext();
        assertEquals("T", dashboardOf(readShareContent(meta("scr").getId())).getString("title"));
    }

    @Test
    public void testGetDashboard_jacksonJsonShape() {
        // 接口走 Jackson：请求的 content 是 JSON 串，绑定后原样不变；响应顶层元信息照常输出，content 是 JSON 串
        // mock 数据：登记报表，保存按 Jackson 解析出来的请求
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        String designContent = "{\"dashboard\":{\"title\":\"T\",\"backgroundImageUrl\":\"/bg.png\"},"
                + "\"widgets\":[{\"type\":\"widget-text\",\"value\":{\"setup\":{\"a\":1,\"n\":{\"b\":[1,2]}}},"
                + "\"options\":{\"k\":\"v\"}}]}";
        AjDashboardDesignReqVO request = JsonUtils.parseObject(JsonUtils.toJsonString(
                designReq(report.getId(), "scr", 0, designContent)), AjDashboardDesignReqVO.class);
        assertEquals(designContent, request.getContent());
        assertEquals(1, dashboardService.designDashboard(request));

        // 调用：按接口方式用 Jackson 序列化读取结果
        JSONObject json = JSON.parseObject(JsonUtils.toJsonString(dashboardService.getDashboardDesign("scr")));
        // 断言：顶层只有报表编号、编码、版本号和 content，content 里是动态 JSON
        assertEquals(new HashSet<>(Arrays.asList("reportId", "reportCode", "version", "content")), json.keySet());
        assertNotNull(json.get("reportId"));
        assertEquals("scr", json.getString("reportCode"));
        assertEquals(1, json.getIntValue("version"));
        JSONObject content = JSON.parseObject(json.getString("content"));
        JSONObject dashboard = content.getJSONObject("dashboard");
        assertEquals("/bg.png", dashboard.getString("backgroundImageUrl"));
        JSONObject widget = content.getJSONArray("widgets").getJSONObject(0);
        assertEquals("widget-text", widget.getString("type"));
        assertEquals(2, widget.getJSONObject("value").getJSONObject("setup").getJSONObject("n").getJSONArray("b").getIntValue(1));
        assertEquals("v", widget.getJSONObject("options").getString("k"));
    }

    @Test
    public void testSaveDashboard_fitModeSavedReadAndCopied() {
        // mock 数据：登记大屏报表
        AjReportDO source = insertReport(reportMapper, "scr", SCREEN);
        JSONObject object = sampleObject("scr");
        dashboardOf(object).put("fitMode", AjDashboardFitModeEnum.HEIGHT.getMode());

        // 调用：保存带适配方式的大屏
        save(object);
        // 断言：作为普通字段按整数存进内容、回读；复制报表时随内容一起复制
        assertEquals(3, contentJson("scr").getJSONObject("dashboard").getIntValue("fitMode"));
        assertEquals(3, dashboardOf(readContent("scr")).getIntValue("fitMode"));
        AjReportCopyReqVO copyReq = new AjReportCopyReqVO();
        copyReq.setId(source.getId());
        copyReq.setCode("scr_copy");
        copyReq.setName("副本");
        reportService.copyReport(copyReq, AjReportTypeEnum.SCREEN_TYPES);
        assertEquals(3, dashboardOf(readContent("scr_copy")).getIntValue("fitMode"));

        // 调用：再保存，改成拉伸铺满
        JSONObject update = sampleObject("scr", 1);
        dashboardOf(update).put("fitMode", AjDashboardFitModeEnum.FILL.getMode());
        save(update);
        // 断言：按请求里的值覆盖，不沿用原值
        assertEquals(AjDashboardFitModeEnum.FILL.getMode(), contentJson("scr").getJSONObject("dashboard").getInteger("fitMode"));
        assertEquals(AjDashboardFitModeEnum.FILL.getMode(), dashboardOf(readContent("scr")).getInteger("fitMode"));
    }

    @Test
    public void testSaveDashboard_fitModeAsIs() {
        // 适配方式由设计器显式带上：保存不校验、不兜底，原样存取
        // mock 数据：登记大屏报表
        insertReport(reportMapper, "scr", SCREEN);

        // 调用：不带适配方式保存
        JSONObject noFitMode = sampleObject("scr");
        dashboardOf(noFitMode).remove("fitMode");
        assertEquals(1, save(noFitMode));
        // 断言：不补缺省值
        assertFalse(contentJson("scr").getJSONObject("dashboard").containsKey("fitMode"));
        assertFalse(dashboardOf(readContent("scr")).containsKey("fitMode"));

        // 调用：带不认识的取值保存
        JSONObject unknown = sampleObject("scr", 1);
        dashboardOf(unknown).put("fitMode", 9);
        assertEquals(2, save(unknown));
        // 断言：原样保存
        assertEquals(9, dashboardOf(readContent("scr")).getIntValue("fitMode"));
    }

    @Test
    public void testExportThenImport_fitMode() throws IOException {
        // mock 数据：保存宽度自适应的大屏；目标报表已有拉伸铺满的大屏
        insertReport(reportMapper, "scr", SCREEN);
        JSONObject object = sampleObject("scr");
        dashboardOf(object).put("fitMode", AjDashboardFitModeEnum.FLUID.getMode());
        save(object);
        insertReport(reportMapper, "target", SCREEN);
        JSONObject target = sampleObject("target");
        dashboardOf(target).put("fitMode", AjDashboardFitModeEnum.FILL.getMode());
        save(target);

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
        assertEquals(5, dashboardOf(readContent("target")).getIntValue("fitMode"));

        // 调用：导入不带适配方式的文件
        entries.put("top/dashboard.json", utf8("{\"dashboard\":{\"title\":\"导入的\"},\"widgets\":[]}"));
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：同保存，原样写入，不补缺省值
        assertEquals("导入的", contentJson("target").getJSONObject("dashboard").getString("title"));
        assertFalse(contentJson("target").getJSONObject("dashboard").containsKey("fitMode"));

        // 调用：导入适配方式不认识的文件
        entries.put("top/dashboard.json", utf8("{\"dashboard\":{\"title\":\"导入的\",\"fitMode\":9},\"widgets\":[]}"));
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：同保存，不校验，原样写入
        assertEquals(9, contentJson("target").getJSONObject("dashboard").getIntValue("fitMode"));
    }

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

    private static AjDashboardGetDataReqVO chartReq(String chartType, String setCode) {
        AjDashboardGetDataReqVO reqVO = new AjDashboardGetDataReqVO();
        reqVO.setReportCode(CHART_REPORT_CODE);
        reqVO.setChartType(chartType);
        reqVO.setSetCode(setCode);
        return reqVO;
    }

    @Test
    public void testGetChartDataList() {
        // mock 方法：数据集返回两行
        mockData("s1", row("xAxis", "a", "value", 1), row("xAxis", "b", "value", 2));
        // 准备参数
        AjDashboardGetDataReqVO reqVO = chartReq("widget-barchart", "s1");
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

        // 调用
        String result = JsonUtils.toJsonString(dashboardService.getChartDataList(chartReq("widget-barchart", "s1")));
        // 断言：数据行序列化为普通 JSON 对象数组
        assertEquals("[{\"xAxis\":\"a\",\"value\":1}]", result);
    }

    private AjDashboardGetDataReqVO timeLineReq(String particles, String start, String end) {
        AjDashboardGetDataReqVO reqVO = chartReq("widget-barchart", "t1");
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
        AjDashboardGetDataReqVO reqVO = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-04 00:00:00");

        // 调用
        List<Map<String, Object>> data = dashboardService.getChartDataList(reqVO);
        // 断言：缺失的日期补行，其余字段为 0
        assertEquals(Arrays.asList("2024-01-01", "2024-01-02", "2024-01-03", "2024-01-04"), column(data, "day"));
        assertEquals(Arrays.asList(5, 0, 7, 0), column(data, "cnt")); // 补数据：其余字段为 0
        assertEquals(data.get(0).keySet(), data.get(1).keySet()); // 补的行字段同第一行
        // 请求对象不被改写
        assertNull(reqVO.getTimes());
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
        // 断言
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
        AjDashboardGetDataReqVO reqVO = timeLineReq("xAxis-day", null, null);
        reqVO.setContextData(Collections.singletonMap("p", "v"));
        reqVO.setTimes(new LocalDateTime[]{LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 2, 0, 0)});

        // 调用：用请求里的起止时间补全
        List<Object> result = column(dashboardService.getChartDataList(reqVO), "day");
        // 断言
        assertEquals(Arrays.asList("2024-01-01", "2024-01-02"), result);

        // 准备参数：contextData 与请求都带起止时间
        AjDashboardGetDataReqVO both = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-03 00:00:00");
        both.setTimes(new LocalDateTime[]{LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 2, 0, 0)});

        // 调用：以 contextData 的 01-01 到 01-03 为准，共 3 个点
        int size = dashboardService.getChartDataList(both).size();
        // 断言
        assertEquals(3, size);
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

    // 表格组件分页取数（上游跟进 UP-F23）

    @Test
    public void testGetChartDataPage_tableOnly() {
        // mock 方法：数据集分页返回当页 2 行、总数 25
        when(dataSetService.getDataSetDataPageWithTotal(eq("t1"), any())).thenReturn(
                new PageResult<>(Arrays.asList(row("day", "2024-01-01", "cnt", 1), row("day", "2024-01-05", "cnt", 2)), 25L));
        // 准备参数：表格组件，带分页参数和时间轴属性、起止时间
        AjDashboardGetDataReqVO reqVO = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-31 00:00:00");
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
            AjDashboardGetDataReqVO other = chartReq(chartType, "t1");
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

        // 调用
        // 没有起止时间、粒度不认识、起点晚于终点、时间格式不对：原样返回
        List<Map<String, Object>> chartDataList = dashboardService.getChartDataList(timeLineReq("xAxis-day", null, null));
        List<Map<String, Object>> chartDataList2 = dashboardService.getChartDataList(timeLineReq("xAxis-week", "2024-01-01 00:00:00", "2024-01-04 00:00:00"));
        List<Map<String, Object>> chartDataList3 = dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-04 00:00:00", "2024-01-01 00:00:00"));
        List<Map<String, Object>> chartDataList4 = dashboardService.getChartDataList(timeLineReq("xAxis-day", "bad", "2024-01-01 00:00:00"));
        List<Map<String, Object>> chartDataList5 = dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01", "2024-01-04 00:00:00"));
        // 形状正确但日期不存在：严格解析，不修正成 2024-02-29
        List<Map<String, Object>> chartDataList6 = dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-02-30 00:00:00"));
        List<Map<String, Object>> chartDataList7 = dashboardService.getChartDataList(timeLineReq("xAxis-day", "2023-02-29 00:00:00", "2023-03-01 00:00:00"));
        List<Map<String, Object>> chartDataList8 = dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01 24:00:00", "2024-01-02 00:00:00"));
        // 断言
        assertEquals(rows, chartDataList);
        assertEquals(rows, chartDataList2);
        assertEquals(rows, chartDataList3);
        assertEquals(rows, chartDataList4);
        assertEquals(rows, chartDataList5);
        assertEquals(rows, chartDataList6);
        assertEquals(rows, chartDataList7);
        assertEquals(rows, chartDataList8);

        // 准备参数
        // 数据为空（源会下标越界）、没有 chartProperties、没有 contextData：原样返回
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(new ArrayList<>(), 0L));

        // 调用
        boolean empty = dashboardService.getChartDataList(timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-04 00:00:00")).isEmpty();
        // 断言
        assertTrue(empty);

        // 准备参数
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(rows, 1L));
        AjDashboardGetDataReqVO noProperties = timeLineReq("xAxis-day", "2024-01-01 00:00:00", "2024-01-04 00:00:00");
        noProperties.setChartProperties(null);

        // 调用
        List<Map<String, Object>> chartDataList9 = dashboardService.getChartDataList(noProperties);
        // 断言
        assertEquals(rows, chartDataList9);

        // 准备参数
        AjDashboardGetDataReqVO noContext = timeLineReq("xAxis-day", null, null);
        noContext.setContextData(null);
        noContext.setTimes(new LocalDateTime[]{LocalDateTime.of(2024, 1, 1, 0, 0), LocalDateTime.of(2024, 1, 4, 0, 0)});

        // 调用
        List<Map<String, Object>> chartDataList10 = dashboardService.getChartDataList(noContext);
        // 断言
        assertEquals(rows, chartDataList10);
    }

    @Test
    public void testGetChartDataList_longRange_adminFilledAndShareLimited() {
        // 2000-01-01 ~ 2030-01-01 按天 10959 个点，超过匿名分享的上限 10000
        // mock 方法：只有 2010-06-15 一行数据
        List<JSONObject> rows = Arrays.asList(row("day", "2010-06-15", "cnt", 5));
        when(dataSetService.getDataSetDataPage(eq("t1"), any())).thenReturn(new PageResult<>(rows, 1L));

        // 调用
        // 管理后台：同源，不限制点数，按天补全整个区间
        List<Map<String, Object>> data = dashboardService.getChartDataList(
                timeLineReq("xAxis-day", "2000-01-01 00:00:00", "2030-01-01 00:00:00"));
        // 断言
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

    @Test
    public void testGetDashboardForShare_oldIdAfterDeleteAndRecreate_readsNothing() {
        // mock 数据：已设计的大屏，删除后同编码、同类型重建
        AjReportDO old = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        reportService.deleteReport(old.getId(), AjReportTypeEnum.SCREEN_TYPES);
        AjReportDO recreated = insertReport(reportMapper, "scr", SCREEN);

        // 调用
        AjDashboardDesignRespVO oldRead = dashboardService.getDashboardForShare(old.getId());
        // 断言：校验令牌时确认的旧编号读不到新报表（空对象）；新编号才读得到
        assertNull(oldRead.getReportId());
        assertNull(oldRead.getReportCode());
        assertNull(oldRead.getContent());
        assertEquals(recreated.getId(), dashboardService.getDashboardForShare(recreated.getId()).getReportId());
    }

    @Test
    public void testExportDashboard_closedReportWithoutDesignPermission_notExists() {
        // mock 数据：已设计的大屏，随后关闭；用户没有大屏设计权限
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(false);

        // 调用，并断言异常：登录导出同详情，关闭的大屏按不存在；不计下载次数
        assertServiceException(() -> dashboardService.exportDashboard("scr", 1), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0L, meta("scr").getDownloadCount());
    }

    @Test
    public void testReportQueries_contentOnlyWhenNeeded() {
        // 保存、导入只查元数据，不读内容；设计详情、导出按编码和大屏类型一次取含内容的报表，不先查元数据
        // mock 数据：已设计的大屏；报表 Service 换成委托真实实现的 mock，记录调用
        insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        JSONObject request = sampleObject("scr", 1).fluentPut("reportId", meta("scr").getId());
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));
        AjDashboardServiceImpl target = AopTestUtils.getUltimateTargetObject(dashboardService);
        Object original = ReflectionTestUtils.getField(target, "reportService");
        AjReportService recorded = mock(AjReportService.class, AdditionalAnswers.delegatesTo(reportService));
        ReflectionTestUtils.setField(target, "reportService", recorded);
        try {
            // 调用：保存、导入
            assertEquals(2, dashboardService.designDashboard(designReq(request)));
            dashboardService.importDashboard("scr", zipFile(entries));
            // 断言：只按编码查了元数据
            verify(recorded, times(2)).getReportByCode("scr");
            verify(recorded, never()).getReportWithContent(anyLong(), anyString());
            verify(recorded, never()).getReportWithContentByCode(anyString(), anyString());

            // 调用：设计详情、导出
            assertEquals(3, dashboardService.getDashboardDesign("scr").getVersion());
            assertNotNull(dashboardService.exportDashboard("scr", 1));
            // 断言：各一次按编码和大屏类型的含内容查询，没有再查元数据或按编号取内容
            verify(recorded, times(2)).getReportWithContentByCode("scr", SCREEN);
            verify(recorded, times(2)).getReportByCode(anyString());
            verify(recorded, never()).getReportWithContent(anyLong(), anyString());
        } finally {
            ReflectionTestUtils.setField(target, "reportService", original);
        }
    }

    private void login(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(1L), new MockHttpServletRequest());
    }

    /**
     * 带报表编码的取数请求：登录取数必须带 reportCode
     */
    private static AjDashboardGetDataReqVO chartReqOf(String reportCode, String chartType, String setCode) {
        AjDashboardGetDataReqVO reqVO = chartReq(chartType, setCode);
        reqVO.setReportCode(reportCode);
        return reqVO;
    }

    @Test
    public void testGetChartData_reportCodeRequired() {
        // 准备参数：不带报表编码（null、空白）；setUp 里已有设计权限，也不能跳过
        AjDashboardGetDataReqVO list = chartReqOf(null, "widget-barchart", "s1");
        AjDashboardGetDataReqVO page = chartReqOf(" ", "widget-table", "s1");

        // 调用，并断言异常
        assertServiceException(() -> dashboardService.getChartDataList(list), AJ_PARAM_REQUIRED, "报表编码");
        assertServiceException(() -> dashboardService.getChartDataPage(page), AJ_PARAM_REQUIRED, "报表编码");

        // mock 方法：没有设计权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(false);

        // 调用，并断言异常：同样要求报表编码
        assertServiceException(() -> dashboardService.getChartDataList(list), AJ_PARAM_REQUIRED, "报表编码");
        assertServiceException(() -> dashboardService.getChartDataPage(page), AJ_PARAM_REQUIRED, "报表编码");
        // 断言：没有取数
        verify(dataSetService, never()).getDataSetDataPage(any(), any());
        verify(dataSetService, never()).getDataSetDataPageWithTotal(any(), any());

        // mock 方法：分享取数返回一行
        mockData("s1", row("v", 1));
        when(dataSetService.getDataSetDataPageWithTotal(eq("s1"), any())).thenReturn(new PageResult<>(Arrays.asList(row("v", 1)), 1L));

        // 调用，并断言：ForShare 版本不看 reportCode，由分享记录确定报表
        assertEquals(1, dashboardService.getChartDataListForShare(list).size());
        assertEquals(1L, dashboardService.getChartDataPageForShare(page).getTotal());
    }

    @Test
    public void testGetChartData_withDesignPermission_anyDataSet() {
        // mock 数据：从未保存设计的大屏（没有数据集登记），有设计权限（setUp）
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        List<Boolean> declaredOnly = new ArrayList<>();
        when(dataSetService.getDataSetDataPage(eq("any_set"), any())).thenAnswer(invocation -> {
            declaredOnly.add(AjShareSecurityUtils.isDeclaredParamsOnly());
            return new PageResult<>(Arrays.asList(row("v", 1)), 1L);
        });
        when(dataSetService.getDataSetDataPageWithTotal(eq("any_set"), any())).thenAnswer(invocation -> {
            declaredOnly.add(AjShareSecurityUtils.isDeclaredParamsOnly());
            return new PageResult<>(Arrays.asList(row("v", 1)), 1L);
        });
        AjDashboardGetDataReqVO list = chartReqOf("scr", "widget-barchart", "any_set");
        list.setContextData(Collections.<String, Object>singletonMap("undeclared", 1));
        AjDashboardGetDataReqVO page = chartReqOf("scr", "widget-table", "any_set");

        // 调用：设计器要预览未保存的组件
        List<Map<String, Object>> listData = dashboardService.getChartDataList(list);
        PageResult<Map<String, Object>> pageData = dashboardService.getChartDataPage(page);
        // 断言：可以取任意数据集，不限制参数
        assertEquals(1, listData.size());
        assertEquals(1L, pageData.getTotal());
        assertEquals(1, pageData.getList().size());
        assertEquals(row("v", 1), pageData.getList().get(0));
        assertEquals(Arrays.asList(false, false), declaredOnly);
        verify(dataSetService).getDataSetDataPage("any_set", list.getContextData());

        // mock 数据：关闭报表
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用
        List<Map<String, Object>> disabledData = dashboardService.getChartDataList(list);
        // 断言：有设计权限的人还能取
        assertEquals(1, disabledData.size());
    }

    @Test
    public void testGetChartData_withoutDesignPermission() {
        // mock 数据：保存大屏（登记 s1），没有设计权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(false);
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        List<String> flags = new ArrayList<>(); // 取数时：仅限声明的参数，是否匿名分享
        when(dataSetService.getDataSetDataPage(eq("s1"), any())).thenAnswer(invocation -> {
            flags.add(AjShareSecurityUtils.isDeclaredParamsOnly() + "," + AjShareSecurityUtils.isShareExecution());
            return new PageResult<>(Arrays.asList(row("v", 1)), 1L);
        });
        when(dataSetService.getDataSetDataPageWithTotal(eq("s1"), any())).thenAnswer(invocation -> {
            flags.add(AjShareSecurityUtils.isDeclaredParamsOnly() + "," + AjShareSecurityUtils.isShareExecution());
            return new PageResult<>(Arrays.asList(row("v", 1)), 1L);
        });

        // 调用
        List<Map<String, Object>> listData = dashboardService.getChartDataList(chartReqOf("scr", "widget-barchart", "s1"));
        PageResult<Map<String, Object>> pageData = dashboardService.getChartDataPage(chartReqOf("scr", "widget-table", "s1"));
        // 断言：报表登记过的数据集可以取，且只接受声明的参数（登录用户仍是后台身份，不是匿名分享）
        assertEquals(1, listData.size());
        assertEquals(1L, pageData.getTotal());
        assertEquals(1, pageData.getList().size());
        assertEquals(row("v", 1), pageData.getList().get(0));
        assertEquals(Arrays.asList("true,false", "true,false"), flags);
        assertFalse(AjShareSecurityUtils.isDeclaredParamsOnly()); // 结束后恢复

        // 调用，并断言异常：数据集不在报表登记里（含不传），不取数
        for (String setCode : new String[]{"s2", null, ""}) {
            assertServiceException(() -> dashboardService.getChartDataList(chartReqOf("scr", "widget-barchart", setCode)),
                    AJ_DASHBOARD_DATA_SET_NOT_ALLOWED);
            assertServiceException(() -> dashboardService.getChartDataPage(chartReqOf("scr", "widget-table", setCode)),
                    AJ_DASHBOARD_DATA_SET_NOT_ALLOWED);
        }
        verify(dataSetService, never()).getDataSetDataPage(eq("s2"), any());
        verify(dataSetService, times(1)).getDataSetDataPage(any(), any());
        verify(dataSetService, times(1)).getDataSetDataPageWithTotal(any(), any());

        // 调用，并断言异常：报表不存在、不是大屏
        assertServiceException(() -> dashboardService.getChartDataList(chartReqOf("none", "widget-barchart", "s1")),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        insertReport(reportMapper, "xls", EXCEL);
        assertServiceException(() -> dashboardService.getChartDataList(chartReqOf("xls", "widget-barchart", "s1")),
                AJ_DASHBOARD_REPORT_TYPE_INVALID, "xls");

        // 调用，并断言异常：报表关闭，没有设计权限的人按不存在
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertServiceException(() -> dashboardService.getChartDataList(chartReqOf("scr", "widget-barchart", "s1")),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> dashboardService.getChartDataPage(chartReqOf("scr", "widget-table", "s1")),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        verify(dataSetService, times(1)).getDataSetDataPage(any(), any());
    }

    @Test
    public void testGetChartData_viewScopeAssign_noAccess() {
        // mock 数据：保存大屏，可见范围指定用户 100；有设计权限（setUp）也要在范围内
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        save(sampleObject("scr"));
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setViewScope(AjReportViewScopeEnum.ASSIGN.getScope())
                .setViewUserIds(Arrays.asList(100L)));
        mockData("s1", row("v", 1));
        when(dataSetService.getDataSetDataPageWithTotal(eq("s1"), any())).thenReturn(new PageResult<>(Arrays.asList(row("v", 1)), 1L));
        AjDashboardGetDataReqVO list = chartReqOf("scr", "widget-barchart", "s1");
        AjDashboardGetDataReqVO page = chartReqOf("scr", "widget-table", "s1");

        // 调用，并断言异常：指定范围外的登录用户
        login(200L);
        assertServiceException(() -> dashboardService.getChartDataList(list), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> dashboardService.getChartDataPage(page), AJ_REPORT_NO_ACCESS);
        // 保存也被拒，内容不变
        JSONObject object = sampleObject("scr", 1).fluentPut("reportId", report.getId());
        assertServiceException(() -> dashboardService.designDashboard(designReq(object)), AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(1, meta("scr").getVersion());
        verify(dataSetService, never()).getDataSetDataPage(any(), any());
        verify(dataSetService, never()).getDataSetDataPageWithTotal(any(), any());

        // 范围内的用户可以取数
        login(100L);
        assertEquals(1, dashboardService.getChartDataList(list).size());
        assertEquals(1L, dashboardService.getChartDataPage(page).getTotal());
        // ForShare 版本不看可见范围
        SecurityContextHolder.clearContext();
        assertEquals(1, dashboardService.getChartDataListForShare(list).size());
    }

    private void prepareDesignedDashboard(String reportCode) {
        insertReport(reportMapper, reportCode, SCREEN);
        JSONObject object = JSON.parseObject("{\"reportCode\":\"" + reportCode + "\","
                + "\"dashboard\":{\"title\":\"T\",\"backgroundColor\":\"#000\",\"backgroundImageUrl\":\"" + BG_URL + "?sign=1\"},"
                + "\"widgets\":["
                + "{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + WIDGET_URL + "\"},\"data\":{\"dataType\":\"staticData\"}},"
                + "\"options\":{\"setup\":[{},{},{},{},{\"value\":\"" + WIDGET_URL + "\"}]}},"
                + "{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + EVIL_URL + "\"}},\"options\":{}},"
                + "{\"type\":\"widget-barchart\",\"value\":{\"setup\":{},\"data\":{\"dataType\":\"dynamicData\",\"setCode\":\"s1\"}},\"options\":{}}]}");
        save(object);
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

        // dashboard.json 就是设计内容 {dashboard, widgets}，不补报表编码等元信息；背景图地址改写为 image/<编号>
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), "UTF-8"));
        assertEquals(new HashSet<>(Arrays.asList("dashboard", "widgets")), json.keySet());
        assertEquals(3, json.getJSONArray("widgets").size());
        String bg = json.getJSONObject("dashboard").getString("backgroundImageUrl");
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
        assertEquals(1L, reportMapper.selectMetaByCode("scr").getDownloadCount());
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
        assertEquals(1L, reportMapper.selectMetaByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_withDataSetReference() throws IOException {
        // 包含数据集（1，不传时默认）：同源，保留组件的动态数据集引用和配置，不带 dataset.json，也不读数据集定义
        // mock 数据：保存大屏，准备图片读取
        prepareDesignedDashboard("scr");

        // 调用：showDataSet 传 1 或不传
        for (Integer showDataSet : new Integer[]{1, null}) {
            Map<String, byte[]> entries = readZip(dashboardService.exportDashboard("scr", showDataSet));
            // 断言：都保留数据集引用且不带 dataset.json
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
        assertEquals(2L, reportMapper.selectMetaByCode("scr").getDownloadCount());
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
        assertEquals(0L, reportMapper.selectMetaByCode("scr").getDownloadCount());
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
        assertEquals(0L, reportMapper.selectMetaByCode("scr").getDownloadCount());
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
        save(JSON.parseObject("{\"reportCode\":\"big\",\"dashboard\":{\"title\":\"T\"},"
                + "\"widgets\":[" + widgets + "]}"));
        // mock 方法：每张图片都读到 20 MiB
        byte[] big = Arrays.copyOf(PNG, 20 * 1024 * 1024);
        imageUtilsMock.when(() -> AjDashboardImageUtils.read(startsWith("http://files.test/big"), anyLong())).thenReturn(big);
        // 准备参数：记录导出前的临时目录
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

        // 调用，并断言异常：按编码和大屏类型取不到，同报表不存在（不读其他类型报表的内容）
        assertServiceException(() -> dashboardService.exportDashboard("xls", 1), AJ_REPORT_NOT_EXISTS);

        // mock 数据：大屏报表，但还没有设计
        insertReport(reportMapper, "scr", SCREEN);

        // 调用，并断言异常：下载次数不变
        assertServiceException(() -> dashboardService.exportDashboard("scr", 1), AJ_DASHBOARD_NOT_DESIGNED);
        // 断言
        assertEquals(0L, reportMapper.selectMetaByCode("scr").getDownloadCount());
    }

    @Test
    public void testExportDashboard_unreadableContent() throws IOException {
        // 设计内容原样保存、不校验字段：读不出 {dashboard, widgets} 时导出同未设计，不空指针、不计下载次数
        // mock 数据：登记大屏报表
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        String[] unreadable = {"{}", "{\"widgets\":[]}", "{\"dashboard\":{}}", "{\"dashboard\":\"x\",\"widgets\":[]}",
                "{\"dashboard\":{},\"widgets\":{}}", "{\"dashboard\":{},\"widgets\":[null]}", "{\"dashboard\":{},\"widgets\":[1]}"};
        int version = 0;
        for (String content : unreadable) {
            // 调用：保存照常成功
            assertEquals(version + 1, dashboardService.designDashboard(designReq(report.getId(), "scr", version++, content)));
            // 断言：导出按未设计拒绝
            assertServiceException(() -> dashboardService.exportDashboard("scr", 1), AJ_DASHBOARD_NOT_DESIGNED);
        }
        assertEquals(0L, meta("scr").getDownloadCount());

        // 调用：组件为空数组是正常的设计内容，可以导出
        dashboardService.designDashboard(designReq(report.getId(), "scr", version, "{\"dashboard\":{\"title\":\"空\"},\"widgets\":[]}"));
        Map<String, byte[]> entries = readZip(dashboardService.exportDashboard("scr", 1));
        // 断言：dashboard.json 的组件为空数组，下载次数加一
        String top = entries.keySet().iterator().next().split("/")[0];
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), StandardCharsets.UTF_8));
        assertEquals("空", json.getJSONObject("dashboard").getString("title"));
        assertEquals(new JSONArray(), json.getJSONArray("widgets"));
        assertEquals(1L, meta("scr").getDownloadCount());
    }

    /**
     * 当前格式的 dashboard.json：即设计内容 {dashboard, widgets}，图片地址为 image/&lt;编号&gt; 时导入替换
     */
    private static String dashboardJson(String bgAddress, String widgetAddress) {
        return "{\"dashboard\":{\"title\":\"导入的\",\"backgroundColor\":\"#fff\",\"backgroundImageUrl\":\"" + bgAddress + "\"},"
                + "\"widgets\":[{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + widgetAddress + "\"},"
                + "\"data\":{\"setCode\":\"s1\"}},\"options\":{\"setup\":[{},{},{},{},{\"value\":\"" + widgetAddress + "\"}]}}]}";
    }

    private static MockMultipartFile zipFile(Map<String, byte[]> entries) {
        return new MockMultipartFile("file", "dashboard.zip", "application/zip", zip(entries));
    }

    @Test
    public void testImportDashboard_imageDirAddressesReplaced() {
        // mock 数据：目标报表，ZIP 里有背景图和组件图
        insertReport(reportMapper, "target", SCREEN);
        String bgId = "11111111-1111-4111-8111-111111111111";
        String wId = "22222222-2222-4222-8222-222222222222";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        // 背景图、组件图都是导出的 image/<编号>：ZIP 里都有，都重新上传
        entries.put("f3a9c2d1/dashboard.json", utf8(dashboardJson("image/" + bgId, "image/" + wId)));
        entries.put("f3a9c2d1/image/" + bgId + ".png", PNG);
        entries.put("f3a9c2d1/image/" + wId + ".png", PNG);
        // mock 方法：文件服务上传后返回新地址
        when(fileApi.createFile(any(byte[].class), eq(bgId + ".png"))).thenReturn("http://new.test/bg.png");
        when(fileApi.createFile(any(byte[].class), eq(wId + ".png"))).thenReturn("http://new.test/w.png");

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：图片地址换成新上传的地址，options 原样保存，每张图片只上传一次
        JSONObject result = readContent("target");
        assertEquals("导入的", dashboardOf(result).getString("title"));
        assertEquals("http://new.test/bg.png", dashboardOf(result).getString("backgroundImageUrl"));
        assertEquals("http://new.test/w.png", setupOf(widgetsOf(result), 0).getString("imageAdress"));
        // options 原样保存：图片组件 options.setup[4] 是圆角，前端也不读保存的 options
        assertEquals("image/" + wId, widgetsOf(result).getJSONObject(0).getJSONObject("options")
                .getJSONArray("setup").getJSONObject(4).getString("value"));
        verify(fileApi, times(1)).createFile(any(byte[].class), eq(bgId + ".png"));
        verify(fileApi, times(1)).createFile(any(byte[].class), eq(wId + ".png"));
        verify(fileApi, times(2)).createFile(any(byte[].class), anyString());
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());
    }

    @Test
    public void testImportDashboard_imageReferences() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // <短编号>/dashboard.json、<短编号>/image/<文件编号>.png，没有目录条目；同一张图片多处引用时 ZIP 里只有一份
        String imageA = "51aab235-2235-46b5-8e72-9c15154c85fe";
        String imageB = "476e72d5-598f-498e-91e2-c57017dc6942";
        String missing = "7f0cc7b3-af41-4231-aa36-07e26d387146"; // image/<编号> 形式，但 ZIP 里没有这张图片
        String external = "https://cdn.example.com/static/logo.png";
        String json = "{\"dashboard\":{\"title\":\"T\",\"backgroundImageUrl\":\"image/" + imageB + "\"},\"widgets\":["
                + imageWidget("image/" + imageA) + "," + imageWidget(" image/" + imageA + " ") + ","
                + imageWidget(external) + "," + imageWidget("image/" + missing) + "]}";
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
        JSONObject result = readContent("target");
        assertEquals("http://new.test/b.png", dashboardOf(result).getString("backgroundImageUrl"));
        JSONArray widgets = widgetsOf(result);
        assertEquals(4, widgets.size());
        // 同一张图片的两处引用（含首尾空白）都换成同一个新地址，只上传一次
        assertEquals("http://new.test/a.png", setupOf(widgets, 0).getString("imageAdress"));
        assertEquals("http://new.test/a.png", setupOf(widgets, 1).getString("imageAdress"));
        // 外链、ZIP 里没有的图片：保留原地址，不上传
        assertEquals(external, setupOf(widgets, 2).getString("imageAdress"));
        assertEquals("image/" + missing, setupOf(widgets, 3).getString("imageAdress"));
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
        // 只认 image/<编号>：AJ-Report 的原下载地址、image 前还有路径的地址都不匹配
        entries.put("top/dashboard.json", utf8(dashboardJson(
                "http://10.0.0.1:9095/file/download/" + id, "/image/" + id)));
        entries.put("top/image/" + id + ".png", PNG);

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：地址格式不匹配，保留原地址，不上传
        JSONObject result = readContent("target");
        assertEquals("http://10.0.0.1:9095/file/download/" + id, dashboardOf(result).getString("backgroundImageUrl"));
        assertEquals("/image/" + id, setupOf(widgetsOf(result), 0).getString("imageAdress"));
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
    }

    private static String imageWidget(String imageAddress) {
        return "{\"type\":\"widget-image\",\"value\":{\"setup\":{\"imageAdress\":\"" + imageAddress + "\"}}}";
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
        JSONObject result = readContent("copy");
        assertEquals("http://new.test/1.png", dashboardOf(result).getString("backgroundImageUrl"));
        assertEquals("http://new.test/2.png", setupOf(widgetsOf(result), 0).getString("imageAdress"));
        assertEquals(EVIL_URL, setupOf(widgetsOf(result), 1).getString("imageAdress"));
        assertEquals(3, widgetsOf(result).size());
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
        assertNull(contentOf("copy"));
    }

    private static AjDataSetDefinitionBO sampleDefinition() {
        return new AjDataSetDefinitionBO().setCode("s1").setName("x").setType("sql")
                .setStatus(CommonStatusEnum.DISABLE.getStatus())
                .setDataSetParams(Collections.singletonList(new AjDataSetDefinitionBO.Param().setName("p")
                        .setRequired(false).setValidationScript("x").setSort(1)))
                .setDataSetTransforms(Collections.emptyList());
    }

    @Test
    public void testExportThenImport_contentAsIs() throws IOException {
        // dashboard.json 就是设计内容：扩展字段、null 值原样导出，不补报表编号、编码、版本号、时间，也不补空对象；导入原样写回
        // mock 数据：保存带扩展字段的大屏，登记目标报表
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        String content = "{\"dashboard\":{\"title\":\"T\",\"fitMode\":2,\"custom\":{\"theme\":\"dark\"},\"backgroundImageUrl\":null},"
                + "\"widgets\":[{\"type\":\"widget-text\",\"ext\":[1,2],\"value\":{\"setup\":{\"a\":1},\"widgetId\":\"w1\","
                + "\"remark\":null,\"data\":{\"dataType\":\"dynamicData\",\"dynamicData\":{\"setCode\":\"s1\"}}}}],"
                + "\"designerVersion\":2}";
        dashboardService.designDashboard(designReq(report.getId(), "scr", 0, content));
        insertReport(reportMapper, "copy", SCREEN);

        // 调用：导出（包含数据集引用）
        byte[] zip = dashboardService.exportDashboard("scr", 1);
        // 断言：dashboard.json 与设计内容一致
        Map<String, byte[]> entries = readZip(zip);
        String top = entries.keySet().iterator().next().split("/")[0];
        JSONObject json = JSON.parseObject(new String(entries.get(top + "/dashboard.json"), StandardCharsets.UTF_8));
        assertEquals(JSON.parseObject(content), json);
        assertTrue(json.getJSONObject("dashboard").containsKey("backgroundImageUrl"));
        assertTrue(json.getJSONArray("widgets").getJSONObject(0).getJSONObject("value").containsKey("remark"));
        for (String key : new String[]{"id", "reportId", "reportCode", "version", "createTime", "updateTime"}) {
            assertFalse(json.containsKey(key), key);
            assertFalse(json.getJSONObject("dashboard").containsKey(key), key);
        }

        // 调用：导入到 copy
        dashboardService.importDashboard("copy", new MockMultipartFile("file", "x.zip", "application/zip", zip));
        // 断言：设计内容原样写入，数据集登记由组件推导
        assertEquals(JSON.parseObject(content), contentJson("copy"));
        assertEquals(Collections.singletonList("s1"), meta("copy").getSetCodes());
        assertEquals(1, meta("copy").getVersion());
    }

    @Test
    public void testImportDashboard_overwriteByCurrentVersion() {
        // mock 数据：已保存两次，当前版本 2
        insertReport(reportMapper, "target", SCREEN);
        save(sampleObject("target"));
        save(sampleObject("target", 1));
        String json = "{\"dashboard\":{\"title\":\"导入的\"},\"widgets\":[{\"type\":\"widget-text\",\"value\":{\"setup\":{\"text\":\"x\"}}}]}";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(json));

        // 调用：覆盖导入
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：按库里版本更新，版本号加一，内容整体被文件覆盖
        assertEquals(3, meta("target").getVersion());
        assertEquals(JSON.parseObject(json), contentJson("target"));
        assertEquals(1, countRows("target", false));
        assertEquals(3, dashboardService.getDashboardDesign("target").getVersion());
        // 导入前打开设计器的人（版本 2）再保存：冲突，不会覆盖导入的内容
        assertServiceException(() -> save(sampleObject("target", 2)), AJ_DATA_VERSION_CONFLICT);
        assertEquals("导入的", dashboardOf(readContent("target")).getString("title"));
    }

    @Test
    public void testImportDashboard_firstTimeCreates() {
        // 目标报表还没有设计：导入即首次保存，版本号 0 加一；设计器重新加载后带新版本号继续保存
        // mock 数据：目标报表还没有设计
        insertReport(reportMapper, "target", SCREEN);
        // 准备参数
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：版本号为 1，数据集登记由组件推导，带 1 可以继续保存
        AjDashboardDesignRespVO result = dashboardService.getDashboardDesign("target");
        assertEquals(1, result.getVersion());
        assertEquals(Collections.singletonList("s1"), meta("target").getSetCodes());
        assertEquals(2, save(sampleObject("target", 1)));
    }

    @Test
    public void testExportThenImport_setCodeWithComma() throws IOException {
        // 含逗号的数据集编码经导出、导入原样往返，导入后报表行的数据集登记由组件推导（先 dynamicData.setCode，再 data.setCode）
        // mock 数据：保存两个组件的大屏，目标报表
        insertReport(reportMapper, "scr", SCREEN);
        save(JSON.parseObject("{\"reportCode\":\"scr\",\"dashboard\":{\"title\":\"T\"},\"widgets\":["
                + "{\"type\":\"widget-barchart\",\"value\":{\"data\":{\"setCode\":\"ignored\",\"dynamicData\":{\"setCode\":\"a,b\"}}}},"
                + "{\"type\":\"widget-table\",\"value\":{\"data\":{\"setCode\":\"c,d\"}}}]}"));
        assertEquals(Arrays.asList("a,b", "c,d"), meta("scr").getSetCodes());
        insertReport(reportMapper, "target", SCREEN);

        // 调用：导出再导入
        byte[] zip = dashboardService.exportDashboard("scr", 1);
        dashboardService.importDashboard("target", new MockMultipartFile("file", "x.zip", "application/zip", zip));
        // 断言
        assertEquals(Arrays.asList("a,b", "c,d"), meta("target").getSetCodes());
        assertEquals(1, meta("target").getVersion());
    }

    @Test
    public void testExportThenImport_sliderImages() throws IOException {
        // 轮播图片组件：image1 是文件服务的图片（打包并在导入时重新上传），image2 是前端自带的本地默认图（原样保留）；
        // options 原样保存，不随图片地址改写
        // mock 数据：保存带轮播图的大屏
        insertReport(reportMapper, "sld", SCREEN);
        JSONObject object = JSON.parseObject("{\"reportCode\":\"sld\",\"dashboard\":{\"title\":\"T\"},"
                + "\"widgets\":[{\"type\":\"widget-slider\",\"value\":{\"setup\":{\"image1\":\"" + WIDGET_URL + "\","
                + "\"image2\":\"/ajreport/slider/default-2.svg\",\"image3\":\"\",\"tabTime\":2500}},"
                + "\"options\":{\"setup\":[{\"name\":\"layerName\"},{\"name\":\"image1\",\"value\":\"" + WIDGET_URL + "\"},"
                + "{\"name\":\"image2\",\"value\":\"/ajreport/slider/default-2.svg\"}]}}]}");
        save(object);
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
        JSONArray widgets = widgetsOf(readContent("sld2"));
        assertEquals("http://new.test/s1.png", setupOf(widgets, 0).getString("image1"));
        assertEquals("/ajreport/slider/default-2.svg", setupOf(widgets, 0).getString("image2"));
        JSONArray options = widgets.getJSONObject(0).getJSONObject("options").getJSONArray("setup");
        assertEquals(WIDGET_URL, options.getJSONObject(1).getString("value"));
        assertEquals("/ajreport/slider/default-2.svg", options.getJSONObject(2).getString("value"));
        verify(fileApi, times(1)).createFile(any(byte[].class), anyString());
    }

    @Test
    public void testImportDashboard_dataSetPermissionBranches() {
        // mock 数据：目标报表，ZIP 带 dashboard.json 和 dataset.json
        insertReport(reportMapper, "target", SCREEN);
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));
        entries.put("top/dataset.json", utf8("[{\"code\":\"s1\",\"status\":0}]"));

        // 1. 没有数据集新增权限：拒绝整个导入，什么都不写
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(false);

        // 调用，并断言异常
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_PERMISSION_DENIED, AJ_DATA_SET_CREATE);
        // 断言
        assertNull(contentOf("target"));
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());

        // 2. 有新增权限，但定义含脚本、没有脚本权限：拒绝
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_CREATE)).thenReturn(true);
        when(dataSetService.containsDataSetDefinitionScript(anyList())).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_SCRIPT)).thenReturn(false);
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                AJ_DASHBOARD_IMPORT_PERMISSION_DENIED, AJ_DATA_SET_SCRIPT);
        assertNull(contentOf("target"));
        verify(dataSetService, never()).importDataSetDefinitionList(anyList());

        // 3. 两个权限都有：导入数据集定义，并保存大屏
        when(securityFrameworkService.hasPermission(AJ_DATA_SET_SCRIPT)).thenReturn(true);
        dashboardService.importDashboard("target", zipFile(entries));
        verify(dataSetService).importDataSetDefinitionList(anyList());
        assertNotNull(contentOf("target"));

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
        entries.put("top/dashboard.json", utf8(dashboardJson("", "image/" + wId)));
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
        assertNull(contentOf("target"));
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
            entries.put("top/dashboard.json", utf8(dashboardJson("", "image/" + wId)));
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
        assertNull(contentOf("target"));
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
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));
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
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));
        entries.put("top/dataset.json", JsonUtils.toJsonByte(Collections.singletonList(new AjDataSetDefinitionBO()
                .setCode("s1").setName("x").setType("sql").setQuery(query)
                .setDataSetTransforms(Collections.singletonList(new AjDataSetDefinitionBO.Transform().setType("js").setTransformScript(script))))));
        // 准备参数：临时把 JsonUtils 换成带 XSS 清理的 ObjectMapper，结束后还原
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
        entries.put("dashboard.json", utf8(dashboardJson("", "")));

        // 调用
        dashboardService.importDashboard("target", zipFile(entries));
        // 断言：大屏已保存，没有检查任何权限
        assertNotNull(contentOf("target"));
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    @Test
    public void testImportDashboard_limitsAndInvalidFiles() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);

        // 调用，并断言异常：逐个构造非法 ZIP（条目数、路径穿越、文件类型、缺文件、dashboard.json、图片内容），都被拒绝且不写入
        // 条目数
        Map<String, byte[]> many = new LinkedHashMap<>();
        many.put("top/dashboard.json", utf8(dashboardJson("", "")));
        for (int i = 0; i < 500; i++) {
            many.put("top/image/i" + i + ".png", PNG);
        }
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(many)),
                AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "条目数超过 500");
        // 路径穿越
        Map<String, byte[]> traversal = new LinkedHashMap<>();
        traversal.put("top/dashboard.json", utf8(dashboardJson("", "")));
        traversal.put("../../evil.png", PNG);
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(traversal)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "条目名不合法：../../evil.png");
        // 不是预期的文件类型
        Map<String, byte[]> badType = new LinkedHashMap<>();
        badType.put("top/dashboard.json", utf8(dashboardJson("", "")));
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
        // dashboard.json 不是 JSON 对象
        Map<String, byte[]> notJson = new LinkedHashMap<>();
        notJson.put("top/dashboard.json", utf8("not json"));
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(notJson)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "dashboard.json 不是合法的 JSON 对象");
        // dashboard.json 不是 {dashboard, widgets}：缺 dashboard、缺 widgets、组件放在 dashboard 里、widgets 不是数组、组件不是对象
        for (String json : new String[]{"null", "{}", "{\"widgets\":[]}", "{\"dashboard\":{\"title\":\"t\"}}",
                "{\"dashboard\":{\"widgets\":[]}}", "{\"dashboard\":\"x\",\"widgets\":[]}",
                "{\"dashboard\":{},\"widgets\":{}}", "{\"dashboard\":{},\"widgets\":[1]}"}) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("top/dashboard.json", utf8(json));
            assertServiceException(() -> dashboardService.importDashboard("target", zipFile(entries)),
                    AJ_DASHBOARD_IMPORT_FILE_INVALID, "dashboard.json 需要 dashboard 对象和 widgets 组件数组");
        }
        // 引用的图片不是图片：拒绝，且没有上传
        String id = "33333333-3333-4333-8333-333333333333";
        Map<String, byte[]> fakeImage = new LinkedHashMap<>();
        fakeImage.put("top/dashboard.json", utf8(dashboardJson("image/" + id, "")));
        fakeImage.put("top/image/" + id + ".png", utf8("<script>alert(1)</script>"));
        assertServiceException(() -> dashboardService.importDashboard("target", zipFile(fakeImage)),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "图片 " + id + " 不是支持的图片格式");
        // 断言
        verify(fileApi, never()).createFile(any(byte[].class), anyString());
        // 以上都没有写入
        assertNull(contentOf("target"));
    }

    @Test
    public void testImportDashboard_unreferencedImageNotUploaded() {
        // mock 数据：目标报表
        insertReport(reportMapper, "target", SCREEN);
        // 准备参数：ZIP 里有一张没被引用的图片
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));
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
        entries.put("top/dashboard.json", utf8(dashboardJson("", "")));

        // 调用，并断言异常：目标报表不存在
        assertServiceException(() -> dashboardService.importDashboard("none", zipFile(entries)), AJ_REPORT_NOT_EXISTS);

        // mock 数据：类型不是大屏的报表
        insertReport(reportMapper, "xls", EXCEL);

        // 调用，并断言异常
        assertServiceException(() -> dashboardService.importDashboard("xls", zipFile(entries)),
                AJ_DASHBOARD_REPORT_TYPE_INVALID, "xls");
    }

    /**
     * 取数用例默认使用的大屏报表编码，见 setUp
     */
    private static final String CHART_REPORT_CODE = "chart_scr";
    private static final String SCREEN = "screen";
    private static final String EXCEL = "excel";
    private static final List<String> ALL_TYPES = Arrays.asList(SCREEN, EXCEL, "word", "pdf", "print");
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

    /**
     * 读报表行的设计内容（content 列）；报表不存在时为 null。绕过 Service，直接看库里存了什么
     */
    private String contentOf(String reportCode) {
        AjReportDO report = reportMapper.selectWithContentByCode(reportCode, ALL_TYPES);
        return report == null ? null : report.getContent();
    }

    private JSONObject contentJson(String reportCode) {
        return JSON.parseObject(contentOf(reportCode));
    }

    /**
     * 经登录详情读设计内容：解析详情里原样返回的 content，便于取字段；还没保存过设计时为 null
     */
    private JSONObject readContent(String reportCode) {
        return parseDesignContent(dashboardService.getDashboardDesign(reportCode));
    }

    /**
     * 经匿名分享读设计内容，同 {@link #readContent(String)}
     */
    private JSONObject readShareContent(Long reportId) {
        return parseDesignContent(dashboardService.getDashboardForShare(reportId));
    }

    private static JSONObject parseDesignContent(AjDashboardDesignRespVO design) {
        return design.getContent() == null ? null : JSON.parseObject(design.getContent());
    }

    private static JSONObject dashboardOf(JSONObject content) {
        return content.getJSONObject("dashboard");
    }

    private static JSONArray widgetsOf(JSONObject content) {
        return content.getJSONArray("widgets");
    }

    /**
     * 第 index 个组件的 value.setup
     */
    private static JSONObject setupOf(JSONArray widgets, int index) {
        return widgets.getJSONObject(index).getJSONObject("value").getJSONObject("setup");
    }

    /**
     * 读报表元数据（不含 content）
     */
    private AjReportDO meta(String reportCode) {
        return reportMapper.selectMetaByCode(reportCode);
    }

    /**
     * 模拟设计器保存：请求里没带的报表编号、版本号，取库里当前的（相当于刚打开页面时详情返回的）；不改动传入的对象
     */
    private Integer save(JSONObject object) {
        AjDashboardDesignReqVO request = designReq(object);
        AjReportDO report = meta(request.getReportCode());
        if (report != null) {
            if (request.getReportId() == null) {
                request.setReportId(report.getId());
            }
            if (request.getVersion() == null) {
                request.setVersion(report.getVersion());
            }
        }
        return dashboardService.designDashboard(request);
    }

    /**
     * 按设计器的方式拼保存请求：用例里的报表编号、编码、版本号放顶层，{dashboard, widgets} 序列化成设计内容
     */
    private static AjDashboardDesignReqVO designReq(JSONObject object) {
        return designReq(object.getLong("reportId"), object.getString("reportCode"), object.getInteger("version"),
                designContent(object));
    }

    private static AjDashboardDesignReqVO designReq(Long reportId, String reportCode, Integer version, String content) {
        return new AjDashboardDesignReqVO().setReportId(reportId).setReportCode(reportCode).setVersion(version).setContent(content);
    }

    /**
     * 设计器生成的设计内容：{dashboard, widgets} 的 JSON 串
     */
    private static String designContent(JSONObject object) {
        return JSON.toJSONString(new JSONObject().fluentPut("dashboard", object.get("dashboard"))
                .fluentPut("widgets", object.get("widgets")));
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
