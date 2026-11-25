package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.AjShareAccessController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_PARAM_VERIFY_FAILED;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SOURCE_EXECUTE_FAILED;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_SHARE_LINK_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 匿名 Excel 分享的跨层集成测试：{@link AjShareAccessController} → {@link AjShareAccessServiceImpl}（令牌）→
 * {@link AjExcelServiceImpl}（展开）→ {@link AjDataSetServiceImpl}（JS 参数校验、参数替换）→ 真实 {@link AjJdbcManager}
 *
 * 外部数据源是独立的 H2 内存库（只验证参数链路，MySQL 行为见 AjDataSetServiceImplMysqlIntegrationTest）；
 * 只有数据源配置解析、Redis、大屏服务、权限用 Mock。不经过 Spring MVC 与安全过滤器（匿名入口的注解见 AjShareAccessControllerTest）。
 * 不并入某个 Service 的测试：它要同时装配真实的分享、Excel、数据集服务和脚本、JDBC 执行器，各 Service 测试里这些都是 Mock
 *
 * @author 芋道源码
 */
@Import({AjShareAccessController.class, AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
        AjShareVerifyRedisDAO.class, AjExcelServiceImpl.class, AjDataSetServiceImpl.class,
        AjJdbcManager.class, AjScriptExecutor.class,
        AjShareExcelChainIntegrationTest.PropertiesConfig.class})
@TestPropertySource(properties = {
        "yudao.report.ajreport.allowed-tenant-id=1",
        "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789"})
public class AjShareExcelChainIntegrationTest extends BaseDbUnitTest {

    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class PropertiesConfig {
    }

    private static final String EXT_URL = "jdbc:h2:mem:aj_share_chain;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1";
    private static final String SOURCE_CODE = "ext_h2";
    /**
     * 工作簿：两列，分别展开 #{setCode.name}、#{setCode.amount}
     */
    private static final String SHEET_TEMPLATE = "[{\"name\":\"s\",\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{%1$s.name}\"}},{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{%1$s.amount}\"}}]}]";
    private static final String YEAR_RULE = "function verification(p){ return /^\\d{4}$/.test(p.sampleItem); }";

    @Resource
    private AjShareAccessController controller;
    @Resource
    private AjDataSetServiceImpl dataSetService;
    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjExcelMapper excelMapper;
    @Resource
    private AjShareMapper shareMapper;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;
    @MockitoBean
    private AjDashboardService dashboardService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AjDataSourceService dataSourceService;
    @MockitoBean
    private AjHttpExecutor httpExecutor;

    @BeforeEach
    public void setUp() throws SQLException {
        try (Connection connection = DriverManager.getConnection(EXT_URL, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS biz_sales");
            statement.execute("CREATE TABLE biz_sales (yr varchar(4), name varchar(20), amount int)");
            statement.execute("INSERT INTO biz_sales VALUES ('2024', '张三', 300), ('2024', '李四', 200), ('2024', '王五', 100),"
                    + " ('2025', '赵六', 999)");
        }
        AjDataSourceDO source = new AjDataSourceDO().setCode(SOURCE_CODE).setName("外部库").setType("mysql");
        source.setId(7001L);
        when(dataSourceService.getRequiredDataSourceByCode(SOURCE_CODE)).thenReturn(source);
        when(dataSourceService.resolveJdbcConfig(source)).thenReturn(
                new AjJdbcConnectionConfig("mysql", "org.h2.Driver", EXT_URL, "sa", ""));
        // 设计阶段创建数据集（含 JS 校验需要脚本权限），由权限 mock 放行；全程不登录，与匿名访问一致
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(mock(org.springframework.data.redis.core.ValueOperations.class));

        // sales：参数 yr 带 JS 校验（4 位数字）；sales_raw：同一语句不带校验，参数原样文本替换（同源）
        createDataSet("sales", YEAR_RULE);
        createDataSet("sales_raw", null);
        createExcelShare("xls_chain", "sales", "share_chain", "abcd");
        createExcelShare("xls_raw", "sales_raw", "share_raw", null);
    }

    @AfterEach
    public void tearDown() throws SQLException {
        jdbcManager.removePool(7001L);
        try (Connection connection = DriverManager.getConnection(EXT_URL, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS biz_sales");
        }
    }

    @Test
    public void testPreview_requestParamReachesSql() {
        // 准备参数：校验口令，取得访问令牌
        String token = verify("share_chain", "abcd");

        // 调用：请求参数覆盖保存的 setParam
        AjShareExcelRespVO preview = controller.previewExcel(token, excelReq("{\"sales\":{\"yr\":\"2025\"}}", null)).getData();

        // 断言：请求参数 yr=2025 进入了 SQL，只查到 2025 年的行
        List<String> names = column(preview, 0);
        assertEquals(Collections.singletonList("赵六"), names);
        assertEquals(Collections.singletonList("999"), column(preview, 1));
        assertEquals(0, preview.getTotal()); // 同源 total 固定为 0
        assertEquals("{\"sales\":{\"yr\":\"2025\"}}", preview.getSetParam());
    }

    @Test
    public void testPreview_blankParamUsesSavedParam() {
        // 准备参数：校验口令，取得访问令牌
        String token = verify("share_chain", "abcd");

        // 调用：不传 setParam
        AjShareExcelRespVO preview = controller.previewExcel(token, null).getData();

        // 断言
        assertEquals(java.util.Arrays.asList("张三", "李四", "王五"), column(preview, 0)); // 保存的 setParam：yr=2024
        assertEquals(0, preview.getTotal()); // 同源 total 固定为 0
    }

    @Test
    public void testPreview_injectionRejectedByJsVerification() {
        // 准备参数：校验口令，取得访问令牌
        String token = verify("share_chain", "abcd");

        // 调用，并断言异常：含注入的参数被 JS 校验拒绝
        assertServiceException(() -> controller.previewExcel(token,
                excelReq("{\"sales\":{\"yr\":\"2024' or '1'='1\"}}", null)), AJ_DATA_SET_PARAM_VERIFY_FAILED);
    }

    @Test
    public void testPreview_withoutVerification_paramIsTextSubstituted() {
        // 准备参数
        // 同源：参数直接文本替换，不做转义，参数可以改变语句结构；匿名分享的数据集需要靠 JS 校验约束参数
        String token = verify("share_raw", null);

        // 调用：参数被直接替换进 SQL
        AjShareExcelRespVO preview = controller.previewExcel(token, excelReq("{\"sales_raw\":{\"yr\":\"2024' or yr='2025\"}}", null)).getData();

        // 断言：参数改变了语句结构，两个年份的行都被查到
        assertEquals(4, column(preview, 0).size()); // 2024 年 3 行 + 2025 年 1 行
        // 调用，并断言异常
        // 同源 wall 过滤器：恒真条件被拒绝；匿名响应只有固定文案，不带 SQL、参数和 Druid 的原始消息
        ServiceException ex = assertServiceExceptionCode(() -> controller.previewExcel(token,
                excelReq("{\"sales_raw\":{\"yr\":\"2024' or '1'='1\"}}", null)), AJ_DATA_SOURCE_EXECUTE_FAILED);
        assertTrue(ex.getMessage().contains(AjJdbcManager.WALL_VIOLATION_MESSAGE), ex.getMessage());
        assertFalse(ex.getMessage().contains("sql injection violation"), ex.getMessage());
        assertFalse(ex.getMessage().contains("'1'='1"), ex.getMessage());
        assertFalse(ex.getMessage().toLowerCase().contains("select"), ex.getMessage());
    }

    @Test
    public void testExport_xlsxContainsQueriedRows() throws Exception {
        // 准备参数：校验口令，取得访问令牌，构造响应对象
        String token = verify("share_chain", "abcd");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：导出 xlsx
        controller.exportExcel(token, excelReq("{\"sales\":{\"yr\":\"2024\"}}", "gaea_template_excel"), response);

        // 断言：响应头是附件，xlsx 里是查到的行
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;filename="));
        byte[] content = response.getContentAsByteArray();
        assertEquals(content.length, response.getContentLength());
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals("张三", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("王五", sheet.getRow(2).getCell(0).getStringCellValue());
        }
        // 调用，并断言异常
        // 注入参数在导出链路同样被 JS 校验拦截
        assertServiceException(() -> controller.exportExcel(token,
                excelReq("{\"sales\":{\"yr\":\"x\"}}", "gaea_template_excel"), new MockHttpServletResponse()), AJ_DATA_SET_PARAM_VERIFY_FAILED);
    }

    @Test
    public void testAccess_tokenRequired() {
        // 调用，并断言异常：缺少令牌或令牌非法，预览与导出都被拒绝
        assertServiceException(() -> controller.previewExcel(null, excelReq("{}", null)), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.previewExcel("bad-token", excelReq("{}", null)), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.exportExcel("bad-token", excelReq("{}", "gaea_template_excel"),
                new MockHttpServletResponse()), AJ_SHARE_LINK_INVALID);
        // 调用，并断言
        // 令牌对应的报表以分享记录为准；获取的详情是匿名公开字段（AjShareExcelRespVO 没有编号、版本号、审计字段）
        AjShareExcelRespVO excel = controller.getExcel(verify("share_chain", "abcd")).getData();
        assertEquals("xls_chain", excel.getReportCode());
    }

    // ========== 工具方法 ==========

    private String verify(String shareCode, String password) {
        AjShareVerifyReqVO reqVO = new AjShareVerifyReqVO();
        reqVO.setCode(shareCode);
        reqVO.setPassword(password);
        return controller.verify(reqVO).getData().getAccessToken();
    }

    private static AjShareExcelReqVO excelReq(String setParam, String exportType) {
        AjShareExcelReqVO reqVO = new AjShareExcelReqVO();
        reqVO.setSetParam(setParam);
        reqVO.setExportType(exportType);
        return reqVO;
    }

    private void createDataSet(String code, String validationScript) {
        AjDataSetSaveReqVO.Param param = new AjDataSetSaveReqVO.Param();
        param.setName("yr").setDescription("年份").setType("string").setSampleValue("2024").setRequired(true)
                .setValidationScript(validationScript);
        AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
        reqVO.setCode(code).setName(code).setType("sql").setSourceCode(SOURCE_CODE).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setQuery("select name, amount from biz_sales where yr = '${yr}' order by amount desc")
                .setParams(new ArrayList<>(Collections.singletonList(param)));
        dataSetService.createDataSet(reqVO);
    }

    private void createExcelShare(String reportCode, String setCode, String shareCode, String password) {
        AjReportDO report = new AjReportDO().setName("名称-" + reportCode).setCode(reportCode).setType("excel")
                .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L);
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reportMapper.insert(report);
        excelMapper.insert(AjExcelDO.builder().reportCode(reportCode).setCodes(Collections.singletonList(setCode))
                .setParam("{\"" + setCode + "\":{\"yr\":\"2024\"}}").content(String.format(SHEET_TEMPLATE, setCode)).version(0).build());
        AjShareDO share = new AjShareDO().setCode(shareCode).setValidDays(7).setExpireTime(LocalDateTime.now().plusDays(1))
                .setTokenSeed("seed-" + shareCode).setUrl("/report/aj/share-link/" + shareCode).setPassword(password)
                .setReportCode(reportCode).setReportType("excel").setReportName("名称-" + reportCode);
        shareMapper.insert(share);
    }

    /**
     * 预览结果第 c 列从第 0 行起的值
     */
    private static List<String> column(AjShareExcelRespVO preview, int c) {
        JSONArray sheets = JSON.parseArray(preview.getContent());
        List<JSONObject> cells = new ArrayList<>();
        for (Object o : sheets.getJSONObject(0).getJSONArray("celldata")) {
            JSONObject cell = (JSONObject) o;
            if (cell.getIntValue("c") == c) {
                cells.add(cell);
            }
        }
        cells.sort((a, b) -> Integer.compare(a.getIntValue("r"), b.getIntValue("r")));
        List<String> values = new ArrayList<>();
        cells.forEach(cell -> values.add(cell.getJSONObject("v").getString("v")));
        return values;
    }

}
