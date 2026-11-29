package cn.iocoder.yudao.module.report.controller.admin.ajreport.share;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.infra.logger.ApiErrorLogCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.oauth2.OAuth2TokenCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.oauth2.dto.OAuth2AccessTokenCheckRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.security.config.SecurityProperties;
import cn.iocoder.yudao.framework.security.config.YudaoWebSecurityConfigurerAdapter;
import cn.iocoder.yudao.framework.security.core.filter.TokenAuthenticationFilter;
import cn.iocoder.yudao.framework.security.core.handler.AccessDeniedHandlerImpl;
import cn.iocoder.yudao.framework.security.core.handler.AuthenticationEntryPointImpl;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.config.YudaoTenantAutoConfiguration;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.web.TenantContextWebFilter;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.framework.web.config.YudaoWebAutoConfiguration;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.framework.web.core.handler.GlobalExceptionHandler;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.security.config.SecurityConfiguration;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.annotation.AnnotationConfigUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.config.annotation.DelegatingWebMvcConfiguration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.UNAUTHORIZED;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_SHARE_LINK_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * {@link AjShareAccessController} 的单元测试
 *
 * 前三个用例同宿主 OAuth2OpenControllerTest：直接调用接口方法，服务用 Mock。访问令牌校验 validateAccess 是匿名 Excel 接口的门闩，
 * 每个用例都显式给出通过或拒绝：拒绝时不查内容、不取数、不写文件；通过时报表编码只取自分享记录，并在分享所属的租户下执行。
 * 令牌本身（签名、过期、撤销、报表重建）见 AjShareAccessServiceImplTest，真实取数链路见 AjExcelServiceImplTest.ShareChainIntegrationTest
 *
 * HTTP 用例挂上宿主真实的过滤链：YudaoWebSecurityConfigurerAdapter（@PermitAll 免登录）、TenantSecurityWebFilter（@TenantIgnore 免租户）
 * 和 /admin-api 前缀，异常同样交给宿主 GlobalExceptionHandler 转成 CommonResult；验证不带登录令牌、不带租户头的请求能进入匿名接口，
 * 同样的请求访问管理端分享接口被拒绝；请求体按 @Valid 校验；缺少访问令牌时由令牌校验拒绝。
 * 租户只取自分享记录：带其它租户的请求头、已登录其它租户的用户打开分享，都在分享所属的租户下执行
 *
 * @author 芋道源码
 */
public class AjShareAccessControllerTest extends BaseMockitoUnitTest {

    /**
     * 分享所属的租户
     */
    private static final Long SHARE_TENANT_ID = 2L;
    /**
     * 其它租户：请求头、登录用户所在的租户
     */
    private static final Long OTHER_TENANT_ID = 1L;
    private static final String API_PREFIX = "/admin-api/report/aj/share-access";
    private static final Set<String> PUBLIC_KEYS = new HashSet<>(Arrays.asList(
            "reportName", "reportCode", "setCodes", "setParam", "content", "reportType", "total"));

    @InjectMocks
    private AjShareAccessController controller;

    @Mock
    private AjShareAccessService shareAccessService;
    @Mock
    private AjExcelService excelService;
    @Mock
    private AjReportService reportService;
    @Mock
    private OAuth2TokenCommonApi oauth2TokenApi;

    /**
     * 令牌校验时所在的租户：接口按分享记录定位租户后切换
     */
    private final List<Long> tenantIdsInGate = new ArrayList<>();

    /**
     * HTTP 用例手工创建的 Spring 上下文，用例结束后关闭
     */
    private final List<GenericWebApplicationContext> contexts = new ArrayList<>();

    @AfterEach
    public void tearDown() {
        contexts.forEach(GenericWebApplicationContext::close);
    }

    // ========== 接口方法 ==========

    @Test
    public void testExcel_invalidToken_rejectedBeforeContent() {
        // 令牌无效、过期，或分享已撤销、已过期：统一“链接已失效”，不查内容、不取数、不写文件
        // mock 方法：按令牌定位租户时一律抛出链接失效异常
        when(shareAccessService.getTenantIdByAccessToken(any())).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言异常：导出、详情、预览三个接口（含令牌为空）均被拒绝
        assertServiceException(() -> controller.exportExcel("bad-token", exportReq(), response), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.exportExcel(null, exportReq(), response), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.getExcel("bad-token"), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.previewExcel("bad-token", exportReq()), AJ_SHARE_LINK_INVALID);

        // 断言：没有查内容，也没有写文件
        verify(shareAccessService, never()).validateAccess(any(), any());
        verifyNoInteractions(excelService, reportService);
        assertEquals(0, response.getContentAsByteArray().length);
        assertNull(response.getHeader("Content-Disposition"));
    }

    @Test
    public void testExportExcel_validToken() throws Exception {
        // mock 方法：令牌有效，导出返回预置的文件
        mockValidToken("good-token");
        when(excelService.exportExcelForShare("xls", "{\"sales\":{\"year\":\"2026\"}}", "gaea_template_excel"))
                .thenReturn(new AjExcelExportBO("销售报表.xlsx", new byte[]{1, 2},
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用
        controller.exportExcel("good-token", exportReq(), response);

        // 报表编码只取自令牌对应的分享记录（请求体没有、也不接受报表编码）；在分享所属的租户下执行
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
        // 文件：类型、文件名（UTF-8 编码）、长度都在写出内容前设置
        assertArrayEquals(new byte[]{1, 2}, response.getContentAsByteArray());
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", response.getContentType());
        assertEquals("attachment;filename=" + HttpUtils.encodeUtf8("销售报表.xlsx"), response.getHeader("Content-Disposition"));
        assertEquals(2, response.getContentLength());
    }

    @Test
    public void testGetAndPreviewExcel_validToken() {
        // mock 方法：令牌有效，已保存的 Excel 与共用的预览结果
        mockValidToken("good-token");
        mockSavedExcel();
        when(excelService.previewExcelForShare("xls", null)).thenReturn(adminPreview());

        // 详情：内容同管理端，带报表名称、类型
        AjShareExcelRespVO detail = controller.getExcel("good-token").getData();
        assertEquals("[]", detail.getContent());
        assertEquals(Collections.singletonList("sales"), detail.getSetCodes());
        assertEquals("{}", detail.getSetParam());
        assertEquals("销售报表", detail.getReportName());
        assertEquals("excel", detail.getReportType());
        // 预览：内容取自共用的预览结果；请求体可省略
        AjShareExcelRespVO preview = controller.previewExcel("good-token", null).getData();
        assertEquals("[{\"name\":\"展开后\"}]", preview.getContent());
        assertEquals("{\"sales\":{}}", preview.getSetParam());
        assertEquals("销售报表", preview.getReportName());
        // 还没保存过内容：返回空
        when(excelService.getExcel("xls")).thenReturn(null);
        assertNull(controller.getExcel("good-token").getData());
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
    }

    // ========== HTTP：宿主过滤链 ==========

    @Test
    public void testHttp_anonymousOnlyShareAccess() throws Exception {
        // mock 方法：令牌有效、已保存的 Excel，验码返回令牌
        mockValidToken("good-token");
        mockSavedExcel();
        when(shareAccessService.getTenantIdByShareCode("code1")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.verify(any())).thenReturn(new AjShareVerifyRespVO("token", 900));
        // 准备参数：挂载宿主过滤链的 MockMvc（默认配置）
        MockMvc mvc = buildMockMvc(null);

        // 不带登录令牌、租户头：匿名接口放行，交给访问令牌校验；响应只有公开字段，不含编号、版本号、审计时间
        JSONObject detail = perform(mvc, get(API_PREFIX + "/excel").header("Aj-Share-Token", "good-token"));
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals(PUBLIC_KEYS, detail.getJSONObject("data").keySet());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
        JSONObject verify = perform(mvc, post(API_PREFIX + "/verify")
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"code1\",\"password\":\"abcd\"}"));
        assertEquals("token", verify.getJSONObject("data").getString("accessToken"));

        // 同样的匿名请求访问管理端分享接口：未登录
        JSONObject page = perform(mvc, get("/admin-api/report/aj/share/page"));
        assertEquals(UNAUTHORIZED.getCode().intValue(), page.getIntValue("code"), page.toJSONString());
    }

    @Test
    public void testHttp_requestValidation() throws Exception {
        // 准备参数：挂载宿主过滤链的 MockMvc（默认配置）
        MockMvc mvc = buildMockMvc(null);

        // 分享编码为空、查询参数超长：按 @Valid 拒绝，不进入令牌校验和取数
        JSONObject verify = perform(mvc, post(API_PREFIX + "/verify").contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"\"}"));
        assertEquals(BAD_REQUEST.getCode().intValue(), verify.getIntValue("code"), verify.toJSONString());
        assertTrue(verify.getString("msg").contains("分享编码不能为空"), verify.toJSONString());
        String longParam = "{\"setParam\":\"" + StrUtil.repeat('a', 8193) + "\"}";
        for (String path : Arrays.asList("/excel-preview", "/excel-export")) {
            JSONObject result = perform(mvc, post(API_PREFIX + path).header("Aj-Share-Token", "good-token")
                    .contentType(MediaType.APPLICATION_JSON).content(longParam));
            assertEquals(BAD_REQUEST.getCode().intValue(), result.getIntValue("code"), result.toJSONString());
            assertTrue(result.getString("msg").contains("查询参数长度不能超过 8192"), result.toJSONString());
        }

        // 断言：校验失败的请求没有进入业务服务
        verifyNoInteractions(shareAccessService, excelService);
    }

    @Test
    public void testHttp_tokenHeaderFromConfig() throws Exception {
        // 准备参数：没有令牌时令牌校验拒绝；请求头名取自配置 yudao.report.ajreport.share.token-header，不配置时是前端使用的 Aj-Share-Token
        when(shareAccessService.getTenantIdByAccessToken(isNull())).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        // mock 方法：默认令牌和自定义令牌均校验通过
        mockValidToken("good-token");
        mockValidToken("custom-token");
        MockMvc defaultMvc = buildMockMvc(null);

        // 没有请求头：令牌为空，定位租户时即拒绝，不查内容
        JSONObject missing = perform(defaultMvc, get(API_PREFIX + "/excel"));
        assertEquals(AJ_SHARE_LINK_INVALID.getCode().intValue(), missing.getIntValue("code"), missing.toJSONString());
        verify(shareAccessService, never()).validateAccess(isNull(), any());
        verifyNoInteractions(excelService, reportService);
        // 默认请求头
        // 调用，并断言：默认请求头携带令牌时通过
        assertEquals(0, perform(defaultMvc, get(API_PREFIX + "/excel").header("Aj-Share-Token", "good-token")).getIntValue("code"));
        verify(shareAccessService).validateAccess("good-token", "excel");

        // 配置了其他请求头：按配置的请求头取令牌，默认请求头不再生效
        MockMvc customMvc = buildMockMvc("X-Share-Token");
        assertEquals(0, perform(customMvc, get(API_PREFIX + "/excel").header("X-Share-Token", "custom-token")
                .header("Aj-Share-Token", "ignored")).getIntValue("code"));
        verify(shareAccessService).validateAccess("custom-token", "excel");
        verify(shareAccessService, never()).validateAccess("ignored", "excel");
    }

    @Test
    public void testHttp_otherTenantHeader_usesShareTenant() throws Exception {
        // mock 方法：分享属于 SHARE_TENANT_ID，记录基本信息、令牌校验时所在的租户
        mockValidToken("good-token");
        mockSavedExcel();
        when(shareAccessService.getTenantIdByShareCode("code1")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.getShareInfo("code1")).thenAnswer(invocation -> {
            tenantIdsInGate.add(TenantContextHolder.getTenantId());
            return new AjShareInfoRespVO("excel", "销售报表", false);
        });
        MockMvc mvc = buildMockMvc(null);

        // 匿名请求带着其它租户的请求头：不采用请求头，按分享记录的租户执行
        JSONObject info = perform(mvc, get(API_PREFIX + "/get").param("code", "code1")
                .header("tenant-id", OTHER_TENANT_ID));
        assertEquals(0, info.getIntValue("code"), info.toJSONString());
        JSONObject detail = perform(mvc, get(API_PREFIX + "/excel").header("Aj-Share-Token", "good-token")
                .header("tenant-id", OTHER_TENANT_ID));
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
        // 请求结束后，不残留切换的租户
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testHttp_loginUserOfOtherTenant_usesShareTenant() throws Exception {
        // mock 方法：登录用户属于 OTHER_TENANT_ID，分享属于 SHARE_TENANT_ID
        mockValidToken("good-token");
        mockSavedExcel();
        OAuth2AccessTokenCheckRespDTO accessToken = new OAuth2AccessTokenCheckRespDTO();
        accessToken.setUserId(100L);
        accessToken.setUserType(UserTypeEnum.ADMIN.getValue());
        accessToken.setTenantId(OTHER_TENANT_ID);
        when(oauth2TokenApi.checkAccessToken("login-token")).thenReturn(accessToken);
        MockMvc mvc = buildMockMvc(null);

        // 已登录其它租户的用户打开分享（前端带着自己的租户头）：仍按分享记录的租户执行
        JSONObject detail = perform(mvc, get(API_PREFIX + "/excel").header("Aj-Share-Token", "good-token")
                .header("Authorization", "Bearer login-token").header("tenant-id", OTHER_TENANT_ID));
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);

        // 登录用户带着第三个租户的请求头：宿主照常拒绝越权，不进入分享接口
        JSONObject forbidden = perform(mvc, get(API_PREFIX + "/excel").header("Aj-Share-Token", "good-token")
                .header("Authorization", "Bearer login-token").header("tenant-id", 3L));
        assertEquals(FORBIDDEN.getCode().intValue(), forbidden.getIntValue("code"), forbidden.toJSONString());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
    }

    @Test
    public void testHttp_dashboardDataPage_anonymousInShareTenant() throws Exception {
        // mock 方法：分享属于 SHARE_TENANT_ID；分页取数记录所在的租户，返回当页 1 行、总数 21
        when(shareAccessService.getTenantIdByAccessToken("good-token")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.getDashboardDataPage(eq("good-token"), any())).thenAnswer(invocation -> {
            tenantIdsInGate.add(TenantContextHolder.getTenantId());
            AjDashboardChartReqVO reqVO = invocation.getArgument(1);
            assertEquals("widget-table", reqVO.getChartType());
            assertEquals("s1", reqVO.getSetCode());
            assertEquals(3, reqVO.getContextData().get("pageNo"));
            return new PageResult<>(Collections.<Map<String, Object>>singletonList(Collections.singletonMap("name", "a")), 21L);
        });
        when(shareAccessService.getTenantIdByAccessToken(isNull())).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        MockMvc mvc = buildMockMvc(null);
        String body = "{\"chartType\":\"widget-table\",\"setCode\":\"s1\",\"contextData\":{\"pageNo\":3,\"pageSize\":10}}";

        // 匿名请求（带着其它租户的请求头）：按分享记录的租户取数，返回 {list, total}
        JSONObject result = perform(mvc, post(API_PREFIX + "/dashboard-data-page").header("Aj-Share-Token", "good-token")
                .header("tenant-id", OTHER_TENANT_ID).contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(0, result.getIntValue("code"), result.toJSONString());
        assertEquals(21, result.getJSONObject("data").getIntValue("total"));
        assertEquals("a", result.getJSONObject("data").getJSONArray("list").getJSONObject(0).getString("name"));
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
        assertNull(TenantContextHolder.getTenantId());

        // 不带令牌：链接已失效，不取数
        JSONObject invalid = perform(mvc, post(API_PREFIX + "/dashboard-data-page")
                .contentType(MediaType.APPLICATION_JSON).content(body));
        assertEquals(AJ_SHARE_LINK_INVALID.getCode().intValue(), invalid.getIntValue("code"), invalid.toJSONString());
        verify(shareAccessService, times(1)).getDashboardDataPage(any(), any());
    }

    // ========== 辅助 ==========

    private static AjShareExcelReqVO exportReq() {
        AjShareExcelReqVO reqVO = new AjShareExcelReqVO();
        reqVO.setSetParam("{\"sales\":{\"year\":\"2026\"}}");
        reqVO.setExportType("gaea_template_excel");
        return reqVO;
    }

    /**
     * 令牌有效：对应报表 xls 的 Excel 分享，属于 SHARE_TENANT_ID，并记录校验时所在的租户
     */
    private void mockValidToken(String token) {
        when(shareAccessService.getTenantIdByAccessToken(token)).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.validateAccess(token, "excel")).thenAnswer(invocation -> {
            tenantIdsInGate.add(TenantContextHolder.getTenantId());
            return new AjShareDO().setCode("code1").setReportCode("xls");
        });
    }

    private void mockSavedExcel() {
        AjExcelDO excel = new AjExcelDO().setId(1L).setReportCode("xls").setSetCodes(Collections.singletonList("sales"))
                .setSetParam("{}").setContent("[]").setVersion(3);
        excel.setCreateTime(LocalDateTime.now());
        excel.setUpdateTime(LocalDateTime.now());
        when(excelService.getExcel("xls")).thenReturn(excel);
        when(reportService.getReportByCode("xls")).thenReturn(new AjReportDO().setName("销售报表").setType("excel"));
    }

    /**
     * 共用的预览结果：管理端的 Response VO，带编号、版本号、审计时间
     */
    private static AjExcelRespVO adminPreview() {
        AjExcelRespVO preview = new AjExcelRespVO();
        preview.setId(1L);
        preview.setReportCode("xls");
        preview.setReportName("销售报表");
        preview.setReportType("excel");
        preview.setSetCodes(Collections.singletonList("sales"));
        preview.setSetParam("{\"sales\":{}}");
        preview.setContent("[{\"name\":\"展开后\"}]");
        preview.setVersion(3);
        preview.setCreateTime(LocalDateTime.now());
        preview.setUpdateTime(LocalDateTime.now());
        return preview;
    }

    private static JSONObject perform(MockMvc mvc, RequestBuilder request) throws Exception {
        String body = mvc.perform(request).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JSON.parseObject(body);
    }

    /**
     * 挂载匿名接口、管理端分享接口，以及宿主的租户上下文、Spring Security、租户校验三个过滤器（同运行时的先后顺序）
     *
     * @param tokenHeader 配置的访问令牌请求头名；为空时不配置，走默认值
     */
    private MockMvc buildMockMvc(String tokenHeader) {
        GenericWebApplicationContext context = new GenericWebApplicationContext(new MockServletContext());
        if (tokenHeader != null) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                    Collections.<String, Object>singletonMap(AjReportProperties.PREFIX + ".share.token-header", tokenHeader)));
        }
        AnnotationConfigUtils.registerAnnotationConfigProcessors(context);
        WebProperties webProperties = new WebProperties();
        new WebFrameworkUtils(webProperties); // 登录过滤器按地址前缀取用户类型
        SecurityProperties securityProperties = new SecurityProperties();
        GlobalExceptionHandler globalExceptionHandler = new GlobalExceptionHandler("test", mock(ApiErrorLogCommonApi.class));
        context.registerBean(WebProperties.class, () -> webProperties);
        context.registerBean(SecurityProperties.class, () -> securityProperties);
        context.registerBean(GlobalExceptionHandler.class, () -> globalExceptionHandler);
        context.registerBean(AuthenticationEntryPointImpl.class);
        context.registerBean(AccessDeniedHandlerImpl.class);
        context.registerBean(TokenAuthenticationFilter.class, () -> new TokenAuthenticationFilter(securityProperties,
                globalExceptionHandler, oauth2TokenApi));
        context.registerBean(SecurityConfiguration.class); // 本模块的 AuthorizeRequestsCustomizer
        context.registerBean(WebMvcConfig.class);
        context.registerBean(WebSecurityConfig.class);
        context.registerBean(YudaoWebSecurityConfigurerAdapter.class);
        context.getBeanFactory().registerSingleton("ajShareAccessController", controller);
        context.getBeanFactory().registerSingleton("ajShareController", new AjShareController());
        context.refresh();
        contexts.add(context);
        // 租户校验过滤器：忽略租户的地址由宿主按 @TenantIgnore 收集
        YudaoTenantAutoConfiguration tenantConfiguration = new YudaoTenantAutoConfiguration();
        context.getAutowireCapableBeanFactory().autowireBean(tenantConfiguration);
        Filter tenantSecurityFilter = tenantConfiguration.tenantSecurityWebFilter(new TenantProperties(), webProperties,
                globalExceptionHandler, mock(TenantFrameworkService.class)).getFilter();
        return MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new TenantContextWebFilter(), context.getBean("springSecurityFilterChain", Filter.class),
                        tenantSecurityFilter)
                .build();
    }

    /**
     * Spring MVC：请求映射用宿主的 /admin-api 前缀规则（YudaoWebAutoConfiguration#webMvcRegistrations）
     */
    @Configuration
    static class WebMvcConfig extends DelegatingWebMvcConfiguration {

        @Override
        protected RequestMappingHandlerMapping createRequestMappingHandlerMapping() {
            return new YudaoWebAutoConfiguration().webMvcRegistrations(new WebProperties()).getRequestMappingHandlerMapping();
        }

    }

    @Configuration
    @EnableWebSecurity
    static class WebSecurityConfig {
    }

}
