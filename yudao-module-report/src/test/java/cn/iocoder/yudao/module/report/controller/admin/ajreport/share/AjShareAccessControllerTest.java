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
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePrintReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePrintRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.security.config.SecurityConfiguration;
import cn.iocoder.yudao.module.report.service.ajreport.document.AjDocumentService;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;
import cn.iocoder.yudao.module.report.service.ajreport.print.AjPrintService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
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
 * 「接口方法」分组的用例同宿主 OAuth2OpenControllerTest：直接调用接口方法，服务用 Mock。数据报表（Excel、Word、PDF）共用 document 开头的四个匿名接口，
 * 访问令牌校验 validateDocumentAccess 是它们的门闩，每个用例都显式给出通过或拒绝：拒绝时不查内容、不取数、不写文件；
 * 通过时下游只按校验令牌时确认的那一行报表的编号和类型取内容，并在分享所属的租户下执行。
 * 令牌本身（签名、过期、撤销、报表重建）见 AjShareAccessServiceImplTest，真实取数链路见文档域的匿名分享测试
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
    /**
     * 令牌校验通过的报表编号：下游一律按它取内容
     */
    private static final Long EXCEL_ID = 11L;
    private static final Long WORD_ID = 22L;
    private static final Long PDF_ID = 33L;
    private static final Long PRINT_ID = 7L;
    private static final String API_PREFIX = "/admin-api/report/aj/share-access";
    /**
     * 数据报表匿名详情、预览响应的全部字段（白名单）：不含编号、版本号、审计时间
     */
    private static final Set<String> PUBLIC_KEYS = new HashSet<>(Arrays.asList(
            "reportName", "reportType", "reportCode", "setCodes", "setParam", "content"));

    @InjectMocks
    private AjShareAccessController controller;

    @Mock
    private AjShareAccessService shareAccessService;
    @Mock
    private AjDocumentService documentService;
    @Mock
    private AjReportService reportService;
    @Mock
    private AjPrintService printService;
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

    @Test
    public void testDocument_invalidToken_rejectedBeforeContent() {
        // 令牌无效、过期，或分享已撤销、已过期：统一“链接已失效”，不查内容、不取数、不写文件
        // mock 方法：按令牌定位租户时一律抛出链接失效异常
        when(shareAccessService.getTenantIdByAccessToken(any())).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言异常：导出、详情、预览、打印四个接口（含令牌为空）均被拒绝
        assertServiceException(() -> controller.exportDocument("bad-token", exportReq(), response), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.exportDocument(null, exportReq(), response), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.getDocument("bad-token"), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.previewDocument("bad-token", exportReq()), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.printDocument("bad-token", exportReq(), response), AJ_SHARE_LINK_INVALID);
        // 断言：没有查内容，也没有写文件
        verify(shareAccessService, never()).validateDocumentAccess(any());
        verify(shareAccessService, never()).validateAccess(any(), any());
        verifyNoInteractions(documentService, reportService);
        assertEquals(0, response.getContentAsByteArray().length);
        assertNull(response.getHeader("Content-Disposition"));
    }

    @Test
    public void testExportDocument_validToken() throws Exception {
        // mock 方法：令牌有效，导出返回预置的文件
        mockValidToken("good-token");
        when(documentService.exportDocumentForShare(EXCEL_ID, "excel", "{\"sales\":{\"year\":\"2026\"}}", "excel"))
                .thenReturn(new AjDocumentExportRespBO("销售报表.xlsx", new byte[]{1, 2},
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用
        controller.exportDocument("good-token", exportReq(), response);
        // 断言
        // 报表编号、类型只取自校验令牌时确认的报表（请求体没有、也不接受报表编码和类型）；在分享所属的租户下执行
        verify(documentService).exportDocumentForShare(EXCEL_ID, "excel", "{\"sales\":{\"year\":\"2026\"}}", "excel");
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
        // 文件：类型、文件名（UTF-8 编码）、长度都在写出内容前设置
        assertArrayEquals(new byte[]{1, 2}, response.getContentAsByteArray());
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", response.getContentType());
        assertEquals("attachment;filename=" + HttpUtils.encodeUtf8("销售报表.xlsx"), response.getHeader("Content-Disposition"));
        assertEquals(2, response.getContentLength());
    }

    @Test
    public void testGetAndPreviewDocument_validToken() {
        // mock 方法：令牌有效，已保存的 Excel 与共用的预览结果
        mockValidToken("good-token");
        mockSavedExcel();
        when(documentService.previewDocumentForShare(EXCEL_ID, "excel", null)).thenReturn(adminPreview());

        // 调用：详情
        AjShareDocumentRespVO detail = controller.getDocument("good-token").getData();
        // 断言：内容同管理端，带报表名称、类型
        assertEquals("[]", detail.getContent());
        assertEquals(Collections.singletonList("sales"), detail.getSetCodes());
        assertEquals("{}", detail.getSetParam());
        assertEquals("销售报表", detail.getReportName());
        assertEquals("excel", detail.getReportType());

        // 调用：预览，请求体可省略
        AjShareDocumentRespVO preview = controller.previewDocument("good-token", null).getData();
        // 断言：内容取自共用的预览结果
        assertEquals("[{\"name\":\"展开后\"}]", preview.getContent());
        assertEquals("{\"sales\":{}}", preview.getSetParam());
        assertEquals("销售报表", preview.getReportName());

        // mock 方法：还没保存过内容
        when(documentService.getDocumentForShare(EXCEL_ID, "excel")).thenReturn(null);

        // 调用，并断言：返回空
        assertNull(controller.getDocument("good-token").getData());
        // 断言：三次调用都在分享所属的租户执行
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
    }

    @Test
    public void testHttp_anonymousOnlyShareAccess() throws Exception {
        // mock 方法：令牌有效、已保存的 Excel，验码返回令牌
        mockValidToken("good-token");
        mockSavedExcel();
        when(shareAccessService.getTenantIdByShareCode("code1")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.verifyShare(any())).thenReturn(new AjShareVerifyRespVO("token", 900));
        // 准备参数：挂载宿主过滤链的 MockMvc（默认配置）
        MockMvc mvc = buildMockMvc(null);

        // 调用：不带登录令牌、租户头访问详情
        JSONObject detail = perform(mvc, get(API_PREFIX + "/document").header("Aj-Share-Token", "good-token"));
        // 断言：匿名接口放行，交给访问令牌校验；响应只有公开字段，不含编号、版本号、审计时间
        //（下游返回的对象带着编号、版本号、审计时间，见 mockSavedExcel：由匿名响应对象的字段白名单挡住）
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals(PUBLIC_KEYS, detail.getJSONObject("data").keySet());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);

        // 调用：验证分享码
        JSONObject verify = perform(mvc, post(API_PREFIX + "/verify")
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"code1\",\"password\":\"abcd\"}"));
        // 断言：返回访问令牌
        assertEquals("token", verify.getJSONObject("data").getString("accessToken"));

        // 调用：同样的匿名请求访问管理端分享接口
        JSONObject page = perform(mvc, get("/admin-api/report/aj/share/page"));
        // 断言：未登录
        assertEquals(UNAUTHORIZED.getCode().intValue(), page.getIntValue("code"), page.toJSONString());
    }

    @Test
    public void testHttp_requestValidation() throws Exception {
        // 准备参数：挂载宿主过滤链的 MockMvc（默认配置）
        MockMvc mvc = buildMockMvc(null);

        // 调用：分享编码为空
        JSONObject verify = perform(mvc, post(API_PREFIX + "/verify").contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"\"}"));
        // 断言：按 @Valid 拒绝，不进入令牌校验和取数
        assertEquals(BAD_REQUEST.getCode().intValue(), verify.getIntValue("code"), verify.toJSONString());
        assertTrue(verify.getString("msg").contains("分享编码不能为空"), verify.toJSONString());

        // 查询参数超长：同样按 @Valid 拒绝
        String longParam = "{\"setParam\":\"" + StrUtil.repeat('a', 8193) + "\"}";
        for (String path : Arrays.asList("/document-preview", "/document-export", "/document-print")) {
            JSONObject result = perform(mvc, post(API_PREFIX + path).header("Aj-Share-Token", "good-token")
                    .contentType(MediaType.APPLICATION_JSON).content(longParam));
            assertEquals(BAD_REQUEST.getCode().intValue(), result.getIntValue("code"), result.toJSONString());
            assertTrue(result.getString("msg").contains("查询参数长度不能超过 8192"), result.toJSONString());
        }

        // 断言：校验失败的请求没有进入业务服务
        verifyNoInteractions(shareAccessService, documentService);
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
        JSONObject missing = perform(defaultMvc, get(API_PREFIX + "/document"));
        assertEquals(AJ_SHARE_LINK_INVALID.getCode().intValue(), missing.getIntValue("code"), missing.toJSONString());
        verify(shareAccessService, never()).validateDocumentAccess(isNull());
        verifyNoInteractions(documentService, reportService);

        // 调用：默认请求头携带令牌
        int code = perform(defaultMvc, get(API_PREFIX + "/document").header("Aj-Share-Token", "good-token")).getIntValue("code");
        // 断言：通过
        assertEquals(0, code);
        verify(shareAccessService).validateDocumentAccess("good-token");

        // 配置了其他请求头：按配置的请求头取令牌，默认请求头不再生效
        MockMvc customMvc = buildMockMvc("X-Share-Token");
        assertEquals(0, perform(customMvc, get(API_PREFIX + "/document").header("X-Share-Token", "custom-token")
                .header("Aj-Share-Token", "ignored")).getIntValue("code"));
        verify(shareAccessService).validateDocumentAccess("custom-token");
        verify(shareAccessService, never()).validateDocumentAccess("ignored");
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

        // 调用，并断言：匿名请求带着其它租户的请求头，基本信息、详情都能访问
        JSONObject info = perform(mvc, get(API_PREFIX + "/get").param("code", "code1")
                .header("tenant-id", OTHER_TENANT_ID));
        assertEquals(0, info.getIntValue("code"), info.toJSONString());
        JSONObject detail = perform(mvc, get(API_PREFIX + "/document").header("Aj-Share-Token", "good-token")
                .header("tenant-id", OTHER_TENANT_ID));
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        // 断言：不采用请求头，按分享记录的租户执行
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
        // 断言：请求结束后，不残留切换的租户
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

        // 调用：已登录其它租户的用户打开分享（前端带着自己的租户头）
        JSONObject detail = perform(mvc, get(API_PREFIX + "/document").header("Aj-Share-Token", "good-token")
                .header("Authorization", "Bearer login-token").header("tenant-id", OTHER_TENANT_ID));
        // 断言：仍按分享记录的租户执行
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);

        // 调用：登录用户带着第三个租户的请求头
        JSONObject forbidden = perform(mvc, get(API_PREFIX + "/document").header("Aj-Share-Token", "good-token")
                .header("Authorization", "Bearer login-token").header("tenant-id", 3L));
        // 断言：宿主照常拒绝越权，不进入分享接口
        assertEquals(FORBIDDEN.getCode().intValue(), forbidden.getIntValue("code"), forbidden.toJSONString());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
    }

    @Test
    public void testHttp_dashboardDataPage_anonymousInShareTenant() throws Exception {
        // mock 方法：分享属于 SHARE_TENANT_ID；分页取数记录所在的租户，返回当页 1 行、总数 21
        when(shareAccessService.getTenantIdByAccessToken("good-token")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.getDashboardDataPage(eq("good-token"), any())).thenAnswer(invocation -> {
            tenantIdsInGate.add(TenantContextHolder.getTenantId());
            AjDashboardGetDataReqVO reqVO = invocation.getArgument(1);
            assertEquals("widget-table", reqVO.getChartType());
            assertEquals("s1", reqVO.getSetCode());
            assertEquals(3, reqVO.getContextData().get("pageNo"));
            return new PageResult<>(Collections.<Map<String, Object>>singletonList(Collections.singletonMap("name", "a")), 21L);
        });
        when(shareAccessService.getTenantIdByAccessToken(isNull())).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        MockMvc mvc = buildMockMvc(null);
        String body = "{\"chartType\":\"widget-table\",\"setCode\":\"s1\",\"contextData\":{\"pageNo\":3,\"pageSize\":10}}";

        // 调用：匿名请求（带着其它租户的请求头）
        JSONObject result = perform(mvc, post(API_PREFIX + "/dashboard-data-page").header("Aj-Share-Token", "good-token")
                .header("tenant-id", OTHER_TENANT_ID).contentType(MediaType.APPLICATION_JSON).content(body));
        // 断言：按分享记录的租户取数，返回 {list, total}
        assertEquals(0, result.getIntValue("code"), result.toJSONString());
        assertEquals(21, result.getJSONObject("data").getIntValue("total"));
        assertEquals("a", result.getJSONObject("data").getJSONArray("list").getJSONObject(0).getString("name"));
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
        assertNull(TenantContextHolder.getTenantId());

        // 调用：不带令牌
        JSONObject invalid = perform(mvc, post(API_PREFIX + "/dashboard-data-page")
                .contentType(MediaType.APPLICATION_JSON).content(body));
        // 断言：链接已失效，不取数
        assertEquals(AJ_SHARE_LINK_INVALID.getCode().intValue(), invalid.getIntValue("code"), invalid.toJSONString());
        verify(shareAccessService, times(1)).getDashboardDataPage(any(), any());
    }

    // 数据报表的统一路由：GET /document、POST /document-preview、/document-export、/document-print

    @Test
    public void testDocument_typeAndIdFromValidatedRow() throws Exception {
        // mock 方法：两个令牌分别对应 Word、PDF 报表的分享；下游按类型返回各自公开的内容
        mockValidDocumentToken("word-token", WORD_ID, "doc", "word");
        mockValidDocumentToken("pdf-token", PDF_ID, "pdf_a", "pdf");
        when(documentService.getDocumentForShare(WORD_ID, "word"))
                .thenReturn(new AjDocumentDesignRespVO().setReportName("销售报告").setReportType("word"));
        when(documentService.previewDocumentForShare(WORD_ID, "word", "{\"sales\":{\"year\":\"2026\"}}"))
                .thenReturn(new AjDocumentDesignRespVO().setReportName("销售报告").setReportType("word").setContent("{\"body\":{}}"));
        when(documentService.printDocumentForShare(WORD_ID, "word", null))
                .thenReturn(new AjDocumentExportRespBO("doc.pdf", new byte[]{3, 4, 5}, "application/pdf"));
        when(documentService.exportDocumentForShare(WORD_ID, "word", null, null))
                .thenReturn(new AjDocumentExportRespBO("doc.docx", new byte[]{6},
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        when(documentService.previewDocumentForShare(PDF_ID, "pdf", null))
                // 下游对象特意带上编号、查询参数、数据集编码、报表编码、版本号：匿名响应只能传出名称、类型和公开快照
                .thenReturn(new AjDocumentDesignRespVO().setReportName("发票套打").setReportType("pdf")
                        .setId(PDF_ID).setReportId(PDF_ID).setVersion(3)
                        .setReportCode("pdf_a").setContent("{\"publicSnapshot\":1}").setSetParam("{}")
                        .setSetCodes(Collections.singletonList("s1")));

        // Word：下游收到的编号、类型都是校验令牌时确认的那一行的；详情只有名称、类型，预览多了填好数据的文档
        AjShareDocumentRespVO wordDetail = controller.getDocument("word-token").getData();
        assertEquals("销售报告", wordDetail.getReportName());
        assertEquals("word", wordDetail.getReportType());
        assertNull(wordDetail.getContent());
        assertNull(wordDetail.getSetParam());
        assertNull(wordDetail.getSetCodes());
        assertNull(wordDetail.getReportCode());
        AjShareDocumentRespVO wordPreview = controller.previewDocument("word-token", exportReq().setExportType(null)).getData();
        assertEquals("{\"body\":{}}", wordPreview.getContent());
        assertNull(wordPreview.getSetParam());
        // 打印：浏览器直接打开（inline）；导出：附件。请求体可省略，此时查询参数、导出类型都以 null 传给下游
        MockHttpServletResponse printResponse = new MockHttpServletResponse();
        controller.printDocument("word-token", null, printResponse);
        assertArrayEquals(new byte[]{3, 4, 5}, printResponse.getContentAsByteArray());
        assertEquals("application/pdf", printResponse.getContentType());
        assertEquals("inline;filename=" + HttpUtils.encodeUtf8("doc.pdf"), printResponse.getHeader("Content-Disposition"));
        MockHttpServletResponse exportResponse = new MockHttpServletResponse();
        controller.exportDocument("word-token", null, exportResponse);
        assertArrayEquals(new byte[]{6}, exportResponse.getContentAsByteArray());
        assertEquals("attachment;filename=" + HttpUtils.encodeUtf8("doc.docx"), exportResponse.getHeader("Content-Disposition"));
        verify(documentService).exportDocumentForShare(WORD_ID, "word", null, null);

        // 调用
        // PDF：预览只有名称、类型和服务层组装的公开快照
        AjShareDocumentRespVO pdfPreview = controller.previewDocument("pdf-token", null).getData();
        // 断言
        assertEquals(AjShareDocumentRespVO.class, pdfPreview.getClass());
        assertEquals("发票套打", pdfPreview.getReportName());
        assertEquals("pdf", pdfPreview.getReportType());
        assertEquals("{\"publicSnapshot\":1}", pdfPreview.getContent());
        assertNull(pdfPreview.getSetParam());
        assertNull(pdfPreview.getSetCodes());
        assertNull(pdfPreview.getReportCode());

        // 断言：每次都在分享所属的租户下校验；没有按别的报表编号、别的类型调用过下游
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
        verify(documentService, never()).getDocumentForShare(eq(EXCEL_ID), any());
        verify(documentService, never()).previewDocumentForShare(any(), eq("excel"), any());
        verify(documentService, never()).printDocumentForShare(eq(PDF_ID), any(), any());
        verify(shareAccessService, never()).validateAccess(any(), any());
    }

    @Test
    public void testDocument_nonDocumentToken_rejectedBeforeContent() {
        // mock 方法：令牌能定位到租户，但它是打印模板（或大屏）的分享：按数据报表校验被拒；按 print 校验能通过（只用来证明没有被调用）
        when(shareAccessService.getTenantIdByAccessToken("print-token")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.validateDocumentAccess("print-token")).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        lenient().when(shareAccessService.validateAccess("print-token", "print"))
                .thenReturn(new AjReportDO().setId(PRINT_ID).setCode("tpl").setType("print"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言异常：四个数据报表接口都被拒绝
        assertServiceException(() -> controller.getDocument("print-token"), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.previewDocument("print-token", exportReq()), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.exportDocument("print-token", exportReq(), response), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.printDocument("print-token", null, response), AJ_SHARE_LINK_INVALID);
        // 断言：不会退而求其次按别的类型放行；没有查内容、没有取数、没有写文件
        verify(shareAccessService, times(4)).validateDocumentAccess("print-token");
        verify(shareAccessService, never()).validateAccess(any(), any());
        verifyNoInteractions(documentService, printService, reportService);
        assertEquals(0, response.getContentAsByteArray().length);
        assertNull(response.getHeader("Content-Disposition"));
    }

    @Test
    public void testHttp_documentRoutes_anonymousBinding() throws Exception {
        // mock 方法：Word 分享的令牌有效；下游返回的对象特意多带了编号、版本号、审计时间
        mockValidDocumentToken("word-token", WORD_ID, "doc", "word");
        when(documentService.getDocumentForShare(WORD_ID, "word"))
                .thenReturn(new AjDocumentDesignRespVO().setReportName("销售报告").setReportType("word"));
        AjDocumentDesignRespVO preview = new AjDocumentDesignRespVO().setId(WORD_ID).setReportId(WORD_ID).setVersion(3)
                .setReportName("销售报告").setReportType("word").setContent("{\"body\":{}}")
                .setCreateTime(LocalDateTime.now()).setUpdateTime(LocalDateTime.now());
        when(documentService.previewDocumentForShare(WORD_ID, "word", "{}")).thenReturn(preview);
        when(documentService.exportDocumentForShare(WORD_ID, "word", "{}", "word"))
                .thenReturn(new AjDocumentExportRespBO("doc.docx", new byte[]{6},
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        when(documentService.printDocumentForShare(WORD_ID, "word", null))
                .thenReturn(new AjDocumentExportRespBO("doc.pdf", new byte[]{3, 4, 5}, "application/pdf"));
        MockMvc mvc = buildMockMvc(null);

        // 调用：详情，不带登录令牌、租户头
        JSONObject detail = perform(mvc, get(API_PREFIX + "/document").header("Aj-Share-Token", "word-token"));
        // 断言：匿名即可进入
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals("word", detail.getJSONObject("data").getString("reportType"));
        assertNull(detail.getJSONObject("data").get("content"));

        // 调用：预览，请求体里夹带报表编码、类型、编号
        JSONObject previewResult = perform(mvc, post(API_PREFIX + "/document-preview").header("Aj-Share-Token", "word-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"setParam\":\"{}\",\"reportCode\":\"other\",\"reportType\":\"excel\",\"type\":\"pdf\",\"reportId\":99}"));
        // 断言：夹带的字段一律忽略，下游收到的仍是校验令牌时确认的那一行；响应只有白名单字段
        assertEquals(0, previewResult.getIntValue("code"), previewResult.toJSONString());
        assertEquals(PUBLIC_KEYS, previewResult.getJSONObject("data").keySet());
        assertEquals("{\"body\":{}}", previewResult.getJSONObject("data").getString("content"));
        verify(documentService).previewDocumentForShare(WORD_ID, "word", "{}");

        // 调用：导出
        MockHttpServletResponse exported = mvc.perform(post(API_PREFIX + "/document-export").header("Aj-Share-Token", "word-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"setParam\":\"{}\",\"exportType\":\"word\"}")).andReturn().getResponse();
        // 断言：附件；导出类型原样传给下游
        assertArrayEquals(new byte[]{6}, exported.getContentAsByteArray());
        assertEquals("attachment;filename=" + HttpUtils.encodeUtf8("doc.docx"), exported.getHeader("Content-Disposition"));

        // 调用：打印，没有请求体
        MockHttpServletResponse printed = mvc.perform(post(API_PREFIX + "/document-print").header("Aj-Share-Token", "word-token"))
                .andReturn().getResponse();
        // 断言：返回浏览器直接打开的 PDF
        assertArrayEquals(new byte[]{3, 4, 5}, printed.getContentAsByteArray());
        assertEquals("application/pdf", printed.getContentType());
        assertEquals("inline;filename=" + HttpUtils.encodeUtf8("doc.pdf"), printed.getHeader("Content-Disposition"));
        // 断言：四次请求都在分享所属的租户执行，结束后不残留切换的租户
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
        assertNull(TenantContextHolder.getTenantId());

        // 调用，并断言：按格式分段的旧路由已经没有了，不是匿名接口，未登录的请求进不来，也不会进入令牌校验
        for (RequestBuilder request : Arrays.<RequestBuilder>asList(
                get(API_PREFIX + "/excel").header("Aj-Share-Token", "word-token"),
                get(API_PREFIX + "/word").header("Aj-Share-Token", "word-token"),
                get(API_PREFIX + "/pdf").header("Aj-Share-Token", "word-token"),
                post(API_PREFIX + "/excel-preview").header("Aj-Share-Token", "word-token"),
                post(API_PREFIX + "/word-export").header("Aj-Share-Token", "word-token"),
                post(API_PREFIX + "/pdf-export").header("Aj-Share-Token", "word-token"),
                post(API_PREFIX + "/word-print").header("Aj-Share-Token", "word-token"))) {
            JSONObject gone = perform(mvc, request);
            assertEquals(UNAUTHORIZED.getCode().intValue(), gone.getIntValue("code"), gone.toJSONString());
        }
        verify(shareAccessService, times(4)).validateDocumentAccess("word-token");
        verify(shareAccessService, never()).validateAccess(any(), any());
    }

    @Test
    public void testHttp_documentExportType() throws Exception {
        // mock 方法：Excel 分享的令牌有效；没有请求体、只有查询参数时下游都按预置返回
        mockValidToken("good-token");
        when(documentService.exportDocumentForShare(EXCEL_ID, "excel", null, null))
                .thenReturn(new AjDocumentExportRespBO("xls.xlsx", new byte[]{1}, MediaType.APPLICATION_OCTET_STREAM_VALUE));
        when(documentService.exportDocumentForShare(EXCEL_ID, "excel", "{}", "pdf"))
                .thenReturn(new AjDocumentExportRespBO("xls.pdf", new byte[]{2}, MediaType.APPLICATION_OCTET_STREAM_VALUE));
        MockMvc mvc = buildMockMvc(null);

        // 调用，并断言：导出类型不在 excel、pdf、word 之内，按 @Valid 拒绝，不进入令牌校验和取数（预览、打印共用同一个请求对象，同样拒绝）
        for (String path : Arrays.asList("/document-export", "/document-preview", "/document-print")) {
            JSONObject invalid = perform(mvc, post(API_PREFIX + path).header("Aj-Share-Token", "good-token")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"exportType\":\"xls\"}"));
            assertEquals(BAD_REQUEST.getCode().intValue(), invalid.getIntValue("code"), invalid.toJSONString());
            assertTrue(invalid.getString("msg").contains("导出类型必须是"), invalid.toJSONString());
        }
        verifyNoInteractions(shareAccessService, documentService);

        // 调用：没有请求体
        MockHttpServletResponse noBody = mvc.perform(post(API_PREFIX + "/document-export").header("Aj-Share-Token", "good-token"))
                .andReturn().getResponse();
        // 断言：查询参数、导出类型都以 null 传给下游（Excel 报表缺导出类型时由下游的处理类拒绝，这里只看传参）
        assertArrayEquals(new byte[]{1}, noBody.getContentAsByteArray());
        verify(documentService).exportDocumentForShare(EXCEL_ID, "excel", null, null);

        // 调用：合法的导出类型（Excel 报表导出 PDF）
        MockHttpServletResponse pdf = mvc.perform(post(API_PREFIX + "/document-export").header("Aj-Share-Token", "good-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"setParam\":\"{}\",\"exportType\":\"pdf\"}")).andReturn().getResponse();
        // 断言：原样传给下游，与报表类型是两回事
        assertArrayEquals(new byte[]{2}, pdf.getContentAsByteArray());
        assertEquals("attachment;filename=" + HttpUtils.encodeUtf8("xls.pdf"), pdf.getHeader("Content-Disposition"));
        verify(documentService).exportDocumentForShare(EXCEL_ID, "excel", "{}", "pdf");
    }

    // 打印模板：GET /print、POST /print-data

    @Test
    public void testPrint_tokenNotPrintType_rejected() {
        // mock 方法：令牌能定位到租户，但它是 Excel 分享：按数据报表校验通过、按 print 校验被拒
        when(shareAccessService.getTenantIdByAccessToken("excel-token")).thenReturn(SHARE_TENANT_ID);
        lenient().when(shareAccessService.validateDocumentAccess("excel-token"))
                .thenReturn(new AjReportDO().setId(EXCEL_ID).setCode("xls").setType("excel")); // 只用来证明没有被调用
        when(shareAccessService.validateAccess("excel-token", "print")).thenThrow(exception(AJ_SHARE_LINK_INVALID));

        // 调用，并断言异常：两个打印接口都只认 print 类型的令牌
        assertServiceException(() -> controller.getPrint("excel-token"), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.getPrintData("excel-token", printReq()), AJ_SHARE_LINK_INVALID);
        // 断言
        verify(shareAccessService, times(2)).validateAccess("excel-token", "print");
        verify(shareAccessService, never()).validateDocumentAccess("excel-token"); // 不会退而求其次按别的类型放行

        // 令牌为空、无效：定位租户时就被拒绝
        when(shareAccessService.getTenantIdByAccessToken(isNull())).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        assertServiceException(() -> controller.getPrint(null), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> controller.getPrintData(null, null), AJ_SHARE_LINK_INVALID);

        // 断言：没有读取模板，也没有取数
        verifyNoInteractions(printService, documentService, reportService);
    }

    @Test
    public void testGetPrint_validToken() {
        // mock 方法：令牌有效，模板关联了数据集
        mockValidPrintToken("print-token");
        when(printService.getPrintForShare(PRINT_ID)).thenReturn(savedPrint("order_list"));

        // 调用
        AjSharePrintRespVO resp = controller.getPrint("print-token").getData();
        // 断言：模板编号只取自校验令牌时确认的报表；返回名称、固定类型 print、版式内容和是否关联数据集，不含数据集编码、编号、备注
        assertEquals("发货单", resp.getReportName());
        assertEquals("print", resp.getReportType());
        assertEquals("{\"paper\":{},\"template\":{}}", resp.getContent());
        assertTrue(resp.isDataSetBound());
        assertEquals(Collections.singletonList(SHARE_TENANT_ID), tenantIdsInGate);
        verify(shareAccessService).validateAccess("print-token", "print");

        // 没有关联数据集（空、空白）：dataSetBound 为 false
        when(printService.getPrintForShare(PRINT_ID)).thenReturn(savedPrint(null));
        assertFalse(controller.getPrint("print-token").getData().isDataSetBound());
        when(printService.getPrintForShare(PRINT_ID)).thenReturn(savedPrint(" "));
        assertFalse(controller.getPrint("print-token").getData().isDataSetBound());
        // 模板读不到（已被删除等）：返回空
        when(printService.getPrintForShare(PRINT_ID)).thenReturn(null);
        assertNull(controller.getPrint("print-token").getData());
    }

    @Test
    public void testGetPrintData_validToken() {
        // mock 方法：令牌有效，取数返回两行
        mockValidPrintToken("print-token");
        List<JSONObject> rows = Arrays.asList(new JSONObject().fluentPut("orderNo", "SO001"),
                new JSONObject().fluentPut("orderNo", "SO002"));
        when(printService.getPrintDataForShare(PRINT_ID, "{\"order_list\":{\"orderNo\":\"SO001\"}}")).thenReturn(rows);
        when(printService.getPrintDataForShare(PRINT_ID, null)).thenReturn(Collections.<JSONObject>emptyList());

        // 调用：带查询参数；请求体可省略
        AjSharePrintReqVO reqVO = printReq();
        assertSame(rows, controller.getPrintData("print-token", reqVO).getData());
        assertTrue(controller.getPrintData("print-token", null).getData().isEmpty());
        // 断言：模板编号只取自校验令牌时确认的报表，在分享所属的租户下执行
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
        verify(printService, never()).getPrintDataForShare(eq(99L), any());
    }

    @Test
    public void testHttp_printAnonymous() throws Exception {
        // mock 方法：令牌有效、模板关联了数据集；非 print 令牌被拒
        mockValidPrintToken("print-token");
        when(printService.getPrintForShare(PRINT_ID)).thenReturn(savedPrint("order_list"));
        when(printService.getPrintDataForShare(PRINT_ID, "{\"order_list\":{\"orderNo\":\"SO001\"}}"))
                .thenReturn(Collections.singletonList(new JSONObject().fluentPut("orderNo", "SO001")));
        when(shareAccessService.getTenantIdByAccessToken("excel-token")).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.validateAccess("excel-token", "print")).thenThrow(exception(AJ_SHARE_LINK_INVALID));
        MockMvc mvc = buildMockMvc(null);

        // 调用：不带登录令牌、租户头读取打印模板
        JSONObject detail = perform(mvc, get(API_PREFIX + "/print").header("Aj-Share-Token", "print-token"));
        // 断言：打印接口放行，响应只有公开字段（没有数据集编码、编号、版本号、备注）
        assertEquals(0, detail.getIntValue("code"), detail.toJSONString());
        assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "content", "dataSetBound")),
                detail.getJSONObject("data").keySet());
        assertEquals("print", detail.getJSONObject("data").getString("reportType"));
        assertTrue(detail.getJSONObject("data").getBooleanValue("dataSetBound"));

        // 调用：取数，带着其它租户的请求头
        JSONObject data = perform(mvc, post(API_PREFIX + "/print-data").header("Aj-Share-Token", "print-token")
                .header("tenant-id", OTHER_TENANT_ID).contentType(MediaType.APPLICATION_JSON)
                .content("{\"setParam\":\"{\\\"order_list\\\":{\\\"orderNo\\\":\\\"SO001\\\"}}\"}"));
        // 断言：按分享所属的租户执行，返回行列表
        assertEquals(0, data.getIntValue("code"), data.toJSONString());
        assertEquals("SO001", data.getJSONArray("data").getJSONObject(0).getString("orderNo"));
        assertEquals(Arrays.asList(SHARE_TENANT_ID, SHARE_TENANT_ID), tenantIdsInGate);
        assertNull(TenantContextHolder.getTenantId());

        // 调用，并断言：令牌类型不是 print，链接已失效，不读模板
        JSONObject wrongType = perform(mvc, get(API_PREFIX + "/print").header("Aj-Share-Token", "excel-token"));
        assertEquals(AJ_SHARE_LINK_INVALID.getCode().intValue(), wrongType.getIntValue("code"), wrongType.toJSONString());
        JSONObject wrongTypeData = perform(mvc, post(API_PREFIX + "/print-data").header("Aj-Share-Token", "excel-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        assertEquals(AJ_SHARE_LINK_INVALID.getCode().intValue(), wrongTypeData.getIntValue("code"), wrongTypeData.toJSONString());
        verify(printService, times(1)).getPrintForShare(any());
        verify(printService, times(1)).getPrintDataForShare(any(), any());

        // 调用：查询参数超长
        JSONObject tooLong = perform(mvc, post(API_PREFIX + "/print-data").header("Aj-Share-Token", "print-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"setParam\":\"" + StrUtil.repeat('a', 8193) + "\"}"));
        // 断言：按 @Valid 拒绝，不进入令牌校验和取数
        assertEquals(BAD_REQUEST.getCode().intValue(), tooLong.getIntValue("code"), tooLong.toJSONString());
        assertTrue(tooLong.getString("msg").contains("查询参数长度不能超过 8192"), tooLong.toJSONString());
        verify(printService, times(1)).getPrintDataForShare(any(), any());
    }

    private static AjSharePrintReqVO printReq() {
        AjSharePrintReqVO reqVO = new AjSharePrintReqVO();
        reqVO.setSetParam("{\"order_list\":{\"orderNo\":\"SO001\"}}");
        return reqVO;
    }

    private static AjShareDocumentReqVO exportReq() {
        AjShareDocumentReqVO reqVO = new AjShareDocumentReqVO();
        reqVO.setSetParam("{\"sales\":{\"year\":\"2026\"}}");
        reqVO.setExportType("excel");
        return reqVO;
    }

    /**
     * 令牌有效：对应报表 xls 的 Excel 分享，属于 SHARE_TENANT_ID，并记录校验时所在的租户
     */
    private void mockValidToken(String token) {
        mockValidDocumentToken(token, EXCEL_ID, "xls", "excel");
    }

    /**
     * 令牌有效：对应一张数据报表（Excel、Word、PDF）的分享，属于 SHARE_TENANT_ID，并记录校验时所在的租户
     */
    private void mockValidDocumentToken(String token, Long reportId, String reportCode, String reportType) {
        when(shareAccessService.getTenantIdByAccessToken(token)).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.validateDocumentAccess(token)).thenAnswer(invocation -> {
            tenantIdsInGate.add(TenantContextHolder.getTenantId());
            return new AjReportDO().setId(reportId).setCode(reportCode).setType(reportType);
        });
    }

    /**
     * 已保存的 Excel 的匿名详情。这里特意多带了编号、版本号、审计时间（真实的处理类不会给）：证明即使下游多给了，匿名响应里也没有
     */
    private void mockSavedExcel() {
        AjDocumentDesignRespVO excel = new AjDocumentDesignRespVO().setId(EXCEL_ID).setReportId(EXCEL_ID)
                .setReportCode("xls").setReportName("销售报表").setReportType("excel")
                .setSetCodes(Collections.singletonList("sales")).setSetParam("{}").setContent("[]").setVersion(3)
                .setCreateTime(LocalDateTime.now()).setUpdateTime(LocalDateTime.now());
        when(documentService.getDocumentForShare(EXCEL_ID, "excel")).thenReturn(excel);
    }

    /**
     * 令牌有效：对应报表 tpl 的打印模板分享，属于 SHARE_TENANT_ID，并记录校验时所在的租户
     */
    private void mockValidPrintToken(String token) {
        when(shareAccessService.getTenantIdByAccessToken(token)).thenReturn(SHARE_TENANT_ID);
        when(shareAccessService.validateAccess(token, "print")).thenAnswer(invocation -> {
            tenantIdsInGate.add(TenantContextHolder.getTenantId());
            return new AjReportDO().setId(PRINT_ID).setCode("tpl").setType("print");
        });
    }

    private static AjPrintRespVO savedPrint(String setCode) {
        AjPrintRespVO print = new AjPrintRespVO();
        print.setId(7L);
        print.setCode("tpl");
        print.setName("发货单");
        print.setContent("{\"paper\":{},\"template\":{}}");
        print.setSetCode(setCode);
        print.setRemark("内部备注");
        print.setVersion(4);
        print.setCreateTime(LocalDateTime.now());
        print.setUpdateTime(LocalDateTime.now());
        return print;
    }

    /**
     * 共用的预览结果：管理端的 Response VO，带编号、版本号、审计时间
     */
    private static AjDocumentDesignRespVO adminPreview() {
        AjDocumentDesignRespVO preview = new AjDocumentDesignRespVO();
        preview.setId(1L);
        preview.setReportId(1L);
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
