package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.util.ReflectUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetParamDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetParamMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtensionConfig;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_PRINT_SHARE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link AjShareAccessServiceImpl} 的单元测试类：令牌、逐次重新查库校验、口令计数与锁定、数据集范围
 *
 * 默认签名密钥（未配置 token-secret）的用例在本类里临时清空密钥；按真实租户插件定位分享归属的用例见 @Nested 分组
 * {@link TenantTest}（要给 MyBatis Plus 加宿主的租户插件，按 OVERRIDE 独立装配 Spring 上下文）
 *
 * @author 芋道源码
 */
@SpringExtensionConfig(useTestClassScopedExtensionContext = true)
@Import({AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
        AjShareVerifyRedisDAO.class, AjShareAccessServiceImplTest.PropertiesConfig.class})
@TestPropertySource(properties = {
        "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789",
        "yudao.report.ajreport.share.access-token-ttl-seconds=900",
        "yudao.report.ajreport.share.verify-max-failures=3",
        "yudao.report.ajreport.share.verify-lock-seconds=600"})
public class AjShareAccessServiceImplTest extends BaseDbUnitTest {

    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class PropertiesConfig {
    }

    /**
     * {@link TenantTest} 的配置：绑定 AjReportProperties，并为 MyBatis Plus 增加宿主的租户插件；文档域 Word 测试（AjDocumentWordTest）的租户用例复用
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AjReportProperties.class)
    public static class TenantPluginConfig {

        @Bean
        static BeanPostProcessor tenantMybatisPlusInterceptorPostProcessor() {
            return new BeanPostProcessor() {

                @Override
                public Object postProcessBeforeInitialization(Object bean, String beanName) {
                    if (bean instanceof MybatisPlusInterceptor) {
                        TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                                new TenantDatabaseInterceptor(new TenantProperties()));
                        MyBatisUtils.addInterceptor((MybatisPlusInterceptor) bean, inner, 0);
                    }
                    return bean;
                }

            };
        }

    }

    /**
     * 分享令牌的签名密钥，与 @TestPropertySource 配置一致
     */
    private static final String TOKEN_SECRET = "unit-test-secret-unit-test-secret-0123456789";
    /**
     * 未配置全局密钥时，派生签名密钥的固定前缀：测试按已知输入独立计算，不依赖生产代码的辅助方法
     */
    private static final String SIGNING_KEY_DOMAIN = "yudao:ajreport:share-access-token:hs256:";
    /**
     * 租户编号
     */
    private static final Long TENANT_ID = 2L;
    /**
     * 其它租户编号
     */
    private static final Long OTHER_TENANT_ID = 3L;

    @Resource
    private AjShareAccessServiceImpl accessService;
    @Resource
    private AjShareServiceImpl shareService;
    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private AjShareMapper shareMapper;
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjReportProperties properties;
    @Resource
    private DataSource dataSource;
    @Resource
    private ApplicationContext applicationContext;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;
    @MockitoBean
    private AjDashboardService dashboardService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    // 报表 Service 依赖的系统模块接口；没有登录用户时用不到，Mock 即可
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;

    private final Map<String, Duration> expires = new HashMap<>();
    private Map<String, String> redis;

    @BeforeEach
    public void setUp() {
        redis = fakeRedis(stringRedisTemplate, expires);
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
    }

    @AfterEach
    public void tearDown() {
        properties.getShare().setTokenSecret(TOKEN_SECRET); // 默认签名密钥的用例会清空密钥
    }

    /**
     * 按分享编码统计行数，绕过逻辑删除过滤
     */
    private int countShareRows(String shareCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_share\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, shareCode, deleted);
    }

    private AjShareDO newShare(String shareCode, String reportCode, String password) {
        return insertShare(shareMapper, shareCode, reportCode, reportTypeOf(reportCode), password,
                LocalDateTime.now().plusDays(1), "seed-" + shareCode);
    }

    /**
     * 分享创建时的报表类型：同 createShare，取自当前同编码的报表；报表不存在时按大屏
     */
    private String reportTypeOf(String reportCode) {
        AjReportDO report = reportMapper.selectMetaByCode(reportCode);
        return report != null ? report.getType() : SCREEN;
    }

    private static AjShareVerifyReqVO verifyReq(String shareCode, String password) {
        AjShareVerifyReqVO reqVO = new AjShareVerifyReqVO();
        reqVO.setCode(shareCode);
        reqVO.setPassword(password);
        return reqVO;
    }

    private String tokenOf(String shareCode, String password) {
        return accessService.verifyShare(verifyReq(shareCode, password)).getAccessToken();
    }

    private void assertLinkInvalid(Runnable runnable) {
        assertServiceException(runnable::run, AJ_SHARE_LINK_INVALID);
    }

    @Test
    public void testGetShareInfo() {
        // mock 数据：大屏、Excel 报表各一个，分别带口令、不带口令的分享
        insertReport(reportMapper, "scr", SCREEN);
        insertReport(reportMapper, "xls", EXCEL);
        newShare("withpwd", "scr", "abcd");
        newShare("nopwd", "xls", null);

        // 调用
        AjShareInfoRespVO withPwd = accessService.getShareInfo("withpwd");
        // 断言：大屏分享需要口令
        assertEquals(SCREEN, withPwd.getReportType());
        assertEquals("名称-scr", withPwd.getReportName());
        assertTrue(withPwd.isPasswordRequired());

        // 调用
        AjShareInfoRespVO noPwd = accessService.getShareInfo("nopwd");
        // 断言：Excel 分享不需要口令
        assertEquals(EXCEL, noPwd.getReportType());
        assertFalse(noPwd.isPasswordRequired());
    }

    @Test
    public void testGetShareInfo_unavailable_sameError() {
        // mock 数据：已撤销、已过期、报表不存在、没有过期时间的分享
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO deleted = newShare("deleted", "scr", null);
        AjShareDO expired = insertShare(shareMapper, "expired", "scr", SCREEN, null, LocalDateTime.now().minusSeconds(1), "s");
        newShare("noreport", "ghost", null);
        AjShareDO noTime = insertShare(shareMapper, "notime", "scr", SCREEN, null, null, "s");
        shareMapper.deleteById(deleted.getId()); // 逻辑删除（撤销）

        // 调用，并断言异常：各种不可用情形（含不存在、空、null）
        Set<Integer> codes = new HashSet<>();
        Set<String> messages = new HashSet<>();
        for (String shareCode : new String[]{"deleted", "expired", "noreport", "notime", "missing", "", null}) {
            ServiceException ex = assertThrows(ServiceException.class, () -> accessService.getShareInfo(shareCode));
            codes.add(ex.getCode());
            messages.add(ex.getMessage());
        }
        // 断言：返回同一错误码和提示，不暴露具体原因
        assertEquals(Collections.singleton(AJ_SHARE_LINK_INVALID.getCode()), codes);
        assertEquals(Collections.singleton("分享链接已失效"), messages);
        assertNotNull(expired);
        assertNotNull(noTime);
    }

    @Test
    public void testGetShareInfo_reportDisabled() {
        // mock 数据：报表及其分享，随后把报表置为关闭
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        AjReportDO update = new AjReportDO();
        update.setId(report.getId());
        update.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportMapper.updateById(update);

        // 调用，并断言异常：报表关闭后分享链接失效
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
    }

    @Test
    public void testVerifyShare_withoutPassword() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("nopwd", "scr", null);

        // 调用
        AjShareVerifyRespVO resp = accessService.verifyShare(verifyReq("nopwd", null));
        // 断言：返回令牌和有效秒数
        assertNotNull(resp.getAccessToken());
        assertTrue(resp.getExpiresIn() > 0 && resp.getExpiresIn() <= 900);
        assertTrue(redis.isEmpty()); // 没有设分享码：不计数
    }

    @Test
    public void testVerifyShare_correctPassword() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", "abcd");

        // 调用：分享码正确则签发令牌
        String accessToken = accessService.verifyShare(verifyReq("code1", "abcd")).getAccessToken();
        // 断言
        assertNotNull(accessToken);
    }

    @Test
    public void testVerifyShare_wrongPassword_countsAndLocks() {
        // mock 数据：带分享码 abcd 的分享（最多输错 3 次，锁定 600 秒）
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", "abcd");
        String key = "report:aj:share_verify_fail:code1";

        // 调用，并断言异常：前两次输错，分享码错误，计数；第一次开始计时
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "wrong")), AJ_SHARE_VERIFY_FAILED);
        // 断言
        assertEquals("1", redis.get(key));
        assertEquals(Duration.ofSeconds(600), expires.get(key));
        expires.clear();
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", null)), AJ_SHARE_VERIFY_FAILED); // 不填也算错
        assertTrue(expires.isEmpty()); // 未达上限：不刷新计时
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "abc")), AJ_SHARE_VERIFY_LOCKED); // 第 3 次达到上限
        assertEquals("3", redis.get(key));
        assertEquals(Duration.ofSeconds(600), expires.get(key)); // 达到上限：锁定从此刻起算

        // 锁定期间，即使分享码正确也拒绝，且不再计数
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "abcd")), AJ_SHARE_VERIFY_LOCKED);
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "wrong")), AJ_SHARE_VERIFY_LOCKED);
        assertEquals("3", redis.get(key));

        // 锁定按分享编码隔离：其他分享不受影响
        newShare("code2", "scr", "wxyz");
        assertNotNull(accessService.verifyShare(verifyReq("code2", "wxyz")));

        // 锁定过期（Redis 键消失）后可以再试
        redis.remove(key);
        assertNotNull(accessService.verifyShare(verifyReq("code1", "abcd")).getAccessToken());
    }

    @Test
    public void testVerifyShare_successResetsCounter() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", "abcd");
        String key = "report:aj:share_verify_fail:code1";

        // 调用，并断言异常：先输错两次，计数为 2
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "x")), AJ_SHARE_VERIFY_FAILED);
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "y")), AJ_SHARE_VERIFY_FAILED);
        // 断言
        assertEquals("2", redis.get(key));
        accessService.verifyShare(verifyReq("code1", "abcd")); // 成功后清零
        assertNull(redis.get(key));
        // 清零后又有 3 次机会
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "x")), AJ_SHARE_VERIFY_FAILED);
        assertServiceException(() -> accessService.verifyShare(verifyReq("code1", "y")), AJ_SHARE_VERIFY_FAILED);
    }

    @Test
    public void testVerifyShare_unavailableShare_sameError() {
        // mock 数据：报表和一条已过期的分享
        insertReport(reportMapper, "scr", SCREEN);
        insertShare(shareMapper, "expired", "scr", SCREEN, "abcd", LocalDateTime.now().minusSeconds(1), "s");

        // 调用，并断言异常：已过期、不存在的分享都返回同一个链接失效错误
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("expired", "abcd")));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("missing", "abcd")));
        // 断言
        assertTrue(redis.isEmpty()); // 不存在的分享不产生 Redis 计数
    }

    @Test
    public void testVerifyShare_tokenNotLaterThanShareExpiry() {
        // mock 数据：一分钟后过期的分享
        insertReport(reportMapper, "scr", SCREEN);
        insertShare(shareMapper, "soon", "scr", SCREEN, null, LocalDateTime.now().plusSeconds(60), "seed");

        // 调用
        AjShareVerifyRespVO resp = accessService.verifyShare(verifyReq("soon", null));
        // 断言：令牌有效期不晚于分享过期时间，载荷里是分享、报表信息和种子摘要
        assertTrue(resp.getExpiresIn() <= 60, "有效秒数 " + resp.getExpiresIn());
        JWT jwt = JWT.of(resp.getAccessToken());
        long exp = ((Number) jwt.getPayload("exp")).longValue();
        assertTrue(exp <= System.currentTimeMillis() / 1000 + 61);
        assertEquals("soon", jwt.getPayload("shareCode"));
        assertEquals(shareMapper.selectByCode("soon").getId(), ((Number) jwt.getPayload("shareId")).longValue());
        assertEquals("scr", jwt.getPayload("reportCode"));
        assertEquals(reportMapper.selectMetaByCode("scr").getId(), ((Number) jwt.getPayload("reportId")).longValue());
        assertEquals(AjShareAccessServiceImpl.digestSeed("seed"), jwt.getPayload("seed"));
        assertEquals(AjShareAccessServiceImpl.SEED_DIGEST_LENGTH, ((String) jwt.getPayload("seed")).length());
        assertNotEquals("seed", jwt.getPayload("seed")); // 载荷里是摘要，不是种子本身
        assertNotEquals(AjShareAccessServiceImpl.digestSeed("seed"), AjShareAccessServiceImpl.digestSeed("seed2"));
    }

    @Test
    public void testVerifyShare_tokenTtlFromConfig() {
        // 分享还有 1 天：令牌有效期取配置的 900 秒
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);

        // 调用
        long expiresIn = accessService.verifyShare(verifyReq("code1", null)).getExpiresIn();
        // 断言
        assertEquals(900, expiresIn);
    }

    @Test
    public void testValidateAccess_secretChanged() {
        // 换了密钥：已签发的令牌全部失效
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);

        // 准备参数：以原密钥签发令牌
        String token = tokenOf("code1", null);
        String secret = properties.getShare().getTokenSecret();
        // 准备参数：换成另一把密钥
        properties.getShare().setTokenSecret("another-secret-another-secret-0123456789");
        try {
            // 调用，并断言异常：旧令牌失效
            assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        } finally {
            properties.getShare().setTokenSecret(secret);
        }

        // 调用
        String result = accessService.validateAccess(token, SCREEN).getCode();
        // 断言：恢复密钥后令牌重新有效
        assertEquals("scr", result);
    }

    @Test
    public void testValidateAccess_success() {
        // mock 数据
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);

        // 调用：用刚签发的令牌校验，返回校验通过的报表（元数据，不含内容）
        AjReportDO result = accessService.validateAccess(tokenOf("code1", null), SCREEN);
        // 断言
        assertEquals(report.getId(), result.getId());
        assertEquals("scr", result.getCode());
        assertEquals(SCREEN, result.getType());
        assertNull(result.getContent());
    }

    @Test
    public void testValidateAccess_reportTypeMismatch() {
        // mock 数据：大屏报表的分享，并签发令牌
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);

        // 调用，并断言异常：令牌对应大屏，要求 Excel 或类型为空均拒绝
        assertLinkInvalid(() -> accessService.validateAccess(token, EXCEL));
        assertLinkInvalid(() -> accessService.validateAccess(token, null));
    }

    @Test
    public void testValidateAccess_wordShare_typeExpiredDeleted() {
        // mock 数据：Word、Excel 报表各一个分享，并签发令牌
        insertReport(reportMapper, "doc", WORD);
        insertReport(reportMapper, "xls", EXCEL);
        AjShareDO wordShare = newShare("code_doc", "doc", null);
        newShare("code_xls", "xls", null);
        String wordToken = tokenOf("code_doc", null);
        String excelToken = tokenOf("code_xls", null);

        // 调用
        String reportType = accessService.getShareInfo("code_doc").getReportType();
        String code = accessService.validateAccess(wordToken, WORD).getCode();
        // 断言：Word 令牌按 Word 访问
        assertEquals(WORD, reportType);
        assertEquals("doc", code);

        // 调用，并断言异常：Word 令牌只能按 Word 访问；Excel 令牌不能访问 Word
        assertLinkInvalid(() -> accessService.validateAccess(wordToken, EXCEL));
        assertLinkInvalid(() -> accessService.validateAccess(wordToken, SCREEN));
        assertLinkInvalid(() -> accessService.validateAccess(excelToken, WORD));

        // mock 数据：分享过期
        shareMapper.updateById(new AjShareDO().setId(wordShare.getId()).setExpireTime(LocalDateTime.now().minusSeconds(1)));

        // 调用，并断言异常：令牌失效
        assertLinkInvalid(() -> accessService.validateAccess(wordToken, WORD));

        // mock 数据：恢复有效期
        shareMapper.updateById(new AjShareDO().setId(wordShare.getId()).setExpireTime(LocalDateTime.now().plusDays(1)));

        // 调用
        String restoredCode = accessService.validateAccess(wordToken, WORD).getCode();
        // 断言：可用
        assertEquals("doc", restoredCode);

        // 调用，并断言异常：撤销（关闭）分享后令牌失效
        shareService.deleteShare(wordShare.getId());
        assertLinkInvalid(() -> accessService.validateAccess(wordToken, WORD));
        assertLinkInvalid(() -> accessService.getShareInfo("code_doc"));
    }

    @Test
    public void testValidateDocumentAccess_documentTypesOnly() {
        // mock 数据：五种类型的报表各一个分享，并签发令牌
        Map<String, AjReportDO> reports = new HashMap<>();
        Map<String, String> tokens = new HashMap<>();
        for (String type : ALL_TYPES) {
            reports.put(type, insertReport(reportMapper, "r_" + type, type));
            newShare("code_" + type, "r_" + type, null);
            tokens.put(type, tokenOf("code_" + type, null));
        }

        // 调用：Excel、Word、PDF 的令牌
        for (String type : Arrays.asList(EXCEL, WORD, "pdf")) {
            AjReportDO result = accessService.validateDocumentAccess(tokens.get(type));
            // 断言：通过，返回的就是各自那一行（元数据，不含内容），下游按它的编号和类型取内容
            assertEquals(reports.get(type).getId(), result.getId());
            assertEquals("r_" + type, result.getCode());
            assertEquals(type, result.getType());
            assertNull(result.getContent());
            // 与按单一类型校验的结果是同一行
            assertEquals(result.getId(), accessService.validateAccess(tokens.get(type), type).getId());
        }

        // 调用，并断言异常：大屏、打印模板的令牌不能访问数据报表接口（它们各自的接口仍可用）；空令牌、乱写的令牌同样拒绝
        assertLinkInvalid(() -> accessService.validateDocumentAccess(tokens.get(SCREEN)));
        assertLinkInvalid(() -> accessService.validateDocumentAccess(tokens.get(PRINT)));
        // 断言
        assertEquals("r_" + SCREEN, accessService.validateAccess(tokens.get(SCREEN), SCREEN).getCode());
        assertEquals("r_" + PRINT, accessService.validateAccess(tokens.get(PRINT), PRINT).getCode());
        assertLinkInvalid(() -> accessService.validateDocumentAccess(null));
        assertLinkInvalid(() -> accessService.validateDocumentAccess("not-a-token"));
    }

    @Test
    public void testValidateDocumentAccess_shareOrReportGone() {
        // mock 数据：Word 报表的分享，并签发令牌
        AjReportDO report = insertReport(reportMapper, "doc", WORD);
        AjShareDO share = newShare("code_doc", "doc", null);

        // 调用
        String token = tokenOf("code_doc", null);
        // 断言
        assertEquals(report.getId(), accessService.validateDocumentAccess(token).getId());

        // 报表停用：拒绝；恢复后可用
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertLinkInvalid(() -> accessService.validateDocumentAccess(token));
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        assertEquals(report.getId(), accessService.validateDocumentAccess(token).getId());

        // 不经报表 Service、直接逻辑删除报表再同编码同类型重建（分享记录原样留着）：令牌绑定的是旧报表编号，必须失效
        reportMapper.deleteById(report.getId());
        assertLinkInvalid(() -> accessService.validateDocumentAccess(token));
        AjReportDO recreated = insertReport(reportMapper, "doc", WORD);
        assertNotEquals(report.getId(), recreated.getId());
        assertLinkInvalid(() -> accessService.validateDocumentAccess(token));
        // 被拒的原因只有报表编号：换成新编号签发的令牌能通过，返回的是新的那一行
        assertEquals(recreated.getId(), accessService.validateDocumentAccess(
                accessService.createAccessToken(share, recreated.getId(), 600)).getId());

        // 同编码重建成别的数据报表类型（Excel）：分享记录的类型还是 Word，类型不符，拒绝（不会因为都是数据报表就放行）
        reportMapper.deleteById(recreated.getId());
        AjReportDO excel = insertReport(reportMapper, "doc", EXCEL);
        assertLinkInvalid(() -> accessService.validateDocumentAccess(accessService.createAccessToken(share, excel.getId(), 600)));

        // 走报表 Service 删除：分享一并撤销，旧令牌失效；同编码同类型重建后仍然失效
        reportService.deleteReport(excel.getId(), ALL_TYPES);
        AjReportDO word = insertReport(reportMapper, "doc", WORD);
        assertNull(shareMapper.selectByCode("code_doc"));
        assertLinkInvalid(() -> accessService.validateDocumentAccess(accessService.createAccessToken(share, word.getId(), 600)));
    }

    @Test
    public void testValidateAccess_badTokens() {
        // mock 数据：报表、分享和一个有效令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);
        String good = tokenOf("code1", null);
        Long reportId = reportMapper.selectMetaByCode("scr").getId();

        // 准备参数：构造各类非法令牌（空、乱码、签名或载荷被改、别的密钥、alg=none、已过期、缺载荷）
        List<String> bad = new ArrayList<>();
        bad.add(null);
        bad.add("");
        bad.add("garbage");
        bad.add("a.b.c");
        bad.add(good.substring(0, good.length() - 3) + "xyz"); // 签名被改
        // 载荷被改（换了 shareId），签名不再匹配
        String[] parts = good.split("\\.");
        bad.add(parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"shareId\":99,\"shareCode\":\"code1\",\"reportCode\":\"scr\",\"reportId\":1,\"seed\":\"x\",\"exp\":9999999999}"
                        .getBytes(StandardCharsets.UTF_8)) + "." + parts[2]);
        // 别的密钥签的
        bad.add(JWT.create().setPayload("shareId", share.getId()).setPayload("shareCode", "code1").setPayload("reportCode", "scr")
                .setPayload("reportId", reportId).setPayload("seed", AjShareAccessServiceImpl.digestSeed("seed-code1"))
                .setExpiresAt(new Date(System.currentTimeMillis() + 60000))
                .setSigner(JWTSignerUtil.hs256("another-secret-another-secret-0123456789".getBytes(StandardCharsets.UTF_8))).sign());
        // alg=none
        bad.add(JWT.create().setPayload("shareId", share.getId()).setPayload("shareCode", "code1").setPayload("reportCode", "scr")
                .setPayload("reportId", reportId).setPayload("seed", AjShareAccessServiceImpl.digestSeed("seed-code1"))
                .setExpiresAt(new Date(System.currentTimeMillis() + 60000))
                .setSigner(JWTSignerUtil.none()).sign());
        // 已过期的令牌
        bad.add(accessService.createAccessToken(share, reportId, -10));
        // 缺载荷
        bad.add(JWT.create().setPayload("shareId", share.getId()).setExpiresAt(new Date(System.currentTimeMillis() + 60000))
                .setSigner(JWTSignerUtil.hs256(properties.getShare().getTokenSecret().getBytes(StandardCharsets.UTF_8))).sign());

        // 调用，并断言异常：逐个校验，均返回同一个链接失效错误码
        Set<Integer> codes = new HashSet<>();
        for (String token : bad) {
            ServiceException ex = assertThrows(ServiceException.class, () -> accessService.validateAccess(token, SCREEN));
            codes.add(ex.getCode());
        }
        // 断言
        assertEquals(Collections.singleton(AJ_SHARE_LINK_INVALID.getCode()), codes);
        // 好令牌仍可用
        assertNotNull(accessService.validateAccess(good, SCREEN));
    }

    @Test
    public void testValidateAccess_afterDelay_oldTokenStillValid() {
        // mock 数据：分享并签发旧令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);
        String oldToken = tokenOf("code1", null);
        assertNotNull(accessService.validateAccess(oldToken, SCREEN));

        // 准备参数：延期 7 天
        AjShareDelayReqVO delayReqVO = new AjShareDelayReqVO();
        delayReqVO.setId(share.getId());
        delayReqVO.setValidDays(7);

        // 调用
        shareService.delayShare(delayReqVO); // 延期不改令牌种子
        // 断言
        // 已打开页面持有的旧令牌继续可用，重新校验拿到的新令牌也可用
        assertNotNull(accessService.validateAccess(oldToken, SCREEN));
        assertNotNull(accessService.validateAccess(tokenOf("code1", null), SCREEN));
    }

    @Test
    public void testValidateAccess_afterShareDeleted() {
        // mock 数据：分享并签发令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);
        String token = tokenOf("code1", null);

        // 调用：撤销分享
        shareService.deleteShare(share.getId());
        // 断言：令牌和分享详情都失效
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
    }

    @Test
    public void testValidateAccess_afterShareExpired() {
        // mock 数据：分享并签发令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);
        String token = tokenOf("code1", null);

        // mock 数据：把分享过期时间改为已过去
        shareMapper.updateById(new AjShareDO().setId(share.getId()).setExpireTime(LocalDateTime.now().minusSeconds(1)));

        // 调用，并断言异常：令牌失效，也不能再换新令牌
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", null))); // 也不能再换新令牌
    }

    @Test
    public void testValidateAccess_afterShareLogicalDeleted_rowKeptButInvalid() {
        // mock 数据：带口令的分享并签发令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", "abcd");
        String token = tokenOf("code1", "abcd");

        // 调用：撤销分享
        shareService.deleteShare(share.getId());
        // 断言
        // 行仍在（deleted = 1），但已打开页面的令牌、链接、正确的分享码都失效
        assertEquals(1, countShareRows("code1", true));
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", "abcd")));
        // 错误分享码也只返回“链接已失效”，不进入计数
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", "zzzz")));
        assertTrue(redis.isEmpty());
    }

    @Test
    public void testValidateAccess_afterReportDisabled() {
        // mock 数据：报表及分享，并签发令牌
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);

        // mock 数据：把报表置为关闭
        AjReportDO update = new AjReportDO();
        update.setId(report.getId());
        update.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportMapper.updateById(update);

        // 调用，并断言异常：令牌失效
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
    }

    @Test
    public void testValidateAccess_afterReportDeletedAndRecreated_oldTokenInvalid() {
        // 底层身份边界：不经报表 Service、直接逻辑删除报表再重建（分享记录原样留着，没有撤销）。
        // 此时同编码同类型的旧链接在库里仍然成立，但访问令牌绑定的是旧报表编号，必须失效——这是令牌自身的防线
        // mock 数据：报表、分享并签发令牌
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);
        String token = tokenOf("code1", null);
        // mock 数据：直接逻辑删除报表
        reportMapper.deleteById(report.getId());

        // 调用，并断言异常：报表不存在
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN)); // 报表不存在

        // mock 数据：同编码重建报表
        AjReportDO recreated = insertReport(reportMapper, "scr", SCREEN);
        assertNotEquals(report.getId(), recreated.getId());

        // 调用，并断言异常：同编码不同 id，因 reportId 不符被拒
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN)); // 同编码不同 id：因 reportId 不符被拒
        // 断言：被拒的原因只有 reportId——同一分享、同一种子、同一报表编码，换成新编号签发的令牌就能通过，旧编号的不行
        assertEquals("scr", accessService.validateAccess(accessService.createAccessToken(share, recreated.getId(), 600), SCREEN)
                .getCode());
        assertLinkInvalid(() -> accessService.validateAccess(accessService.createAccessToken(share, report.getId(), 600), SCREEN));
    }

    @Test
    public void testValidateAccess_afterReportServiceDeleteAndRecreate() {
        // 走报表 Service 删除：同一事务里撤销分享。同编码同类型重建后，旧链接、旧令牌都失效；重新创建分享得到的新链接、新令牌才可用
        // mock 数据：报表、分享并签发令牌
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);

        // 调用：通过报表 Service 删除报表
        reportService.deleteReport(report.getId(), ALL_TYPES);
        // 断言：分享被撤销，报表删除期间令牌、链接都失效
        assertNull(shareMapper.selectByCode("code1")); // 分享被撤销（逻辑删除，行仍在）
        assertEquals(1, countShareRows("code1", true));
        // 报表删除期间：令牌、链接都失效
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", null)));

        // 调用：同编码、同类型重建
        reportService.createReport(newSaveReq("scr", SCREEN), ALL_TYPES);
        // 断言：旧链接、旧令牌仍然失效，旧分享不会“复活”指向新报表
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", null)));
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertEquals(0, shareService.getSharePage(new AjSharePageReqVO()).getTotal());

        // 调用：重新创建分享
        AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
        createReqVO.setReportCode("scr");
        createReqVO.setValidDays(1);
        AjShareCreateRespVO created = shareService.createShare(createReqVO);
        // 断言：新链接（分享编码不复用）、新令牌可以正常访问
        assertNotEquals("code1", created.getCode());
        assertEquals(SCREEN, accessService.getShareInfo(created.getCode()).getReportType());
        String newToken = tokenOf(created.getCode(), null);
        assertEquals("scr", accessService.validateAccess(newToken, SCREEN).getCode());
        // 旧链接、旧令牌依然无效；分享列表里只有新分享
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertEquals(1, shareService.getSharePage(new AjSharePageReqVO()).getTotal());
        assertEquals(SCREEN, shareMapper.selectByCode(created.getCode()).getReportType());
    }

    @Test
    public void testAccess_legacyShareWithoutReportType_inaccessibleAndKept() {
        // 升级前的旧分享没有创建时的类型：不可访问，也不按当前报表的类型补绑定，记录保留
        // mock 数据：报表，以及两条没有报表类型的旧分享（类型为 null、空串）
        insertReport(reportMapper, "scr", SCREEN);
        insertShare(shareMapper, "legacy", "scr", null, null, LocalDateTime.now().plusDays(1), "seed-legacy");
        insertShare(shareMapper, "blank", "scr", "", null, LocalDateTime.now().plusDays(1), "seed-blank");

        // 调用，并断言异常：详情、验码都按链接失效处理
        for (String shareCode : new String[]{"legacy", "blank"}) {
            assertLinkInvalid(() -> accessService.getShareInfo(shareCode));
            assertLinkInvalid(() -> accessService.verifyShare(verifyReq(shareCode, null)));
        }
        // 断言：记录仍保留，类型未被补绑定
        AjShareDO legacy = shareMapper.selectByCode("legacy");
        assertNull(legacy.getReportType());
        assertEquals("seed-legacy", legacy.getTokenSeed());
        assertEquals(1, countShareRows("legacy", false));
    }

    @Test
    public void testAccess_reportRecreatedWithOtherTypeThenBack() {
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);
        // 1. 大屏的分享
        AjReportDO screen = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String screenToken = tokenOf("code1", null);

        // 2. 经报表 Service 删除后同编码重建为 Excel：原链接打不开新内容，详情、验码、已持令牌取数都拒绝
        reportService.deleteReport(screen.getId(), ALL_TYPES);
        AjReportDO excel = insertReport(reportMapper, "scr", EXCEL);
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", null)));
        assertLinkInvalid(() -> accessService.validateAccess(screenToken, SCREEN));
        assertLinkInvalid(() -> accessService.validateAccess(screenToken, EXCEL));
        // 需要重新创建分享：新分享按当前类型记录，正常访问
        AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
        createReqVO.setReportCode("scr");
        createReqVO.setValidDays(1);
        String excelShareCode = shareService.createShare(createReqVO).getCode();
        assertEquals(EXCEL, shareMapper.selectByCode(excelShareCode).getReportType());
        assertEquals(EXCEL, accessService.getShareInfo(excelShareCode).getReportType());
        String excelToken = tokenOf(excelShareCode, null);
        assertEquals("scr", accessService.validateAccess(excelToken, EXCEL).getCode());

        // 3. 再经报表 Service 删除后改回大屏：撤销的分享都不会复活（Excel 的、最初大屏的），旧令牌同样失效
        reportService.deleteReport(excel.getId(), ALL_TYPES);
        insertReport(reportMapper, "scr", SCREEN);
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.getShareInfo(excelShareCode));
        assertLinkInvalid(() -> accessService.validateAccess(screenToken, SCREEN));
        assertLinkInvalid(() -> accessService.validateAccess(excelToken, EXCEL));
        assertEquals(1, countShareRows("code1", true)); // 分享记录逻辑删除，行仍在
        assertEquals(1, countShareRows(excelShareCode, true));
    }

    @Test
    public void testAccess_reportRecreatedWithOtherType_rawDelete_typeGuard() {
        // 底层类型边界：不经报表 Service、直接逻辑删除报表（分享没有撤销）。分享记录自带创建时的类型，
        // 同编码重建成别的类型，原链接打不开新内容；改回原类型后在有效期内可重新验证，但旧令牌仍按旧报表编号失效
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);
        // 1. 大屏的分享
        AjReportDO screen = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String screenToken = tokenOf("code1", null);

        // 2. 直接删除后同编码重建为 Excel：原链接打不开新内容，详情、验码、已持令牌取数都拒绝
        reportMapper.deleteById(screen.getId());
        AjReportDO excel = insertReport(reportMapper, "scr", EXCEL);
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verifyShare(verifyReq("code1", null)));
        assertLinkInvalid(() -> accessService.validateAccess(screenToken, SCREEN));
        assertLinkInvalid(() -> accessService.validateAccess(screenToken, EXCEL));
        // 需要重新创建分享：新分享按当前类型记录，正常访问
        AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
        createReqVO.setReportCode("scr");
        createReqVO.setValidDays(1);
        String excelShareCode = shareService.createShare(createReqVO).getCode();
        assertEquals(EXCEL, shareMapper.selectByCode(excelShareCode).getReportType());
        assertEquals(EXCEL, accessService.getShareInfo(excelShareCode).getReportType());
        String excelToken = tokenOf(excelShareCode, null);
        assertEquals("scr", accessService.validateAccess(excelToken, EXCEL).getCode());

        // 3. 再删除后改回大屏：原大屏分享在有效期内可重新验证，旧令牌仍按旧报表编号失效；Excel 的分享打不开
        reportMapper.deleteById(excel.getId());
        insertReport(reportMapper, "scr", SCREEN);
        assertEquals(SCREEN, accessService.getShareInfo("code1").getReportType());
        assertEquals("scr", accessService.validateAccess(tokenOf("code1", null), SCREEN).getCode());
        assertLinkInvalid(() -> accessService.validateAccess(screenToken, SCREEN));
        assertLinkInvalid(() -> accessService.getShareInfo(excelShareCode));
        assertLinkInvalid(() -> accessService.validateAccess(excelToken, EXCEL));
        // 分享记录都不清除、不修改
        assertEquals(SCREEN, shareMapper.selectByCode("code1").getReportType());
        assertEquals("seed-code1", shareMapper.selectByCode("code1").getTokenSeed());
        assertEquals(EXCEL, shareMapper.selectByCode(excelShareCode).getReportType());
    }

    @Test
    public void testValidateAccess_shareCreatedByService_endToEnd() {
        // mock 数据：报表
        insertReport(reportMapper, "scr", SCREEN);
        // 准备参数：创建带口令的分享的请求
        AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
        createReqVO.setReportCode("scr");
        createReqVO.setValidDays(1);
        createReqVO.setPasswordEnabled(true);

        // 调用：通过 Service 创建分享
        AjShareCreateRespVO created = shareService.createShare(createReqVO);

        // 调用，并断言异常：错误口令被拒绝，创建时返回的口令换取的令牌可通过校验
        assertServiceException(() -> accessService.verifyShare(verifyReq(created.getCode(), "zzzz-wrong")), AJ_SHARE_VERIFY_FAILED);
        // 断言
        String token = tokenOf(created.getCode(), created.getPassword());
        assertEquals("scr", accessService.validateAccess(token, SCREEN).getCode());
    }

    @Test
    public void testVerifyShare_customPasswordCreatedByService() {
        // mock 数据：报表
        insertReport(reportMapper, "scr", SCREEN);
        // 准备参数：创建自定义口令的分享
        AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
        createReqVO.setReportCode("scr");
        createReqVO.setValidDays(1);
        createReqVO.setPasswordEnabled(true);
        createReqVO.setPassword("Ab12xY9");
        AjShareCreateRespVO created = shareService.createShare(createReqVO);

        // 调用，并断言异常：口令区分大小写；分享编码不能当口令用；自定义口令换取的令牌可通过校验
        assertServiceException(() -> accessService.verifyShare(verifyReq(created.getCode(), "ab12xy9")), AJ_SHARE_VERIFY_FAILED);
        assertServiceException(() -> accessService.verifyShare(verifyReq(created.getCode(), created.getCode())), AJ_SHARE_VERIFY_FAILED);
        // 断言
        String token = tokenOf(created.getCode(), "Ab12xY9");
        assertEquals("scr", accessService.validateAccess(token, SCREEN).getCode());
    }

    @Test
    public void testPrintShare_createdByService_endToEnd() {
        // mock 数据：打印模板；mock 方法：授予打印分享权限
        insertReport(reportMapper, "tpl", PRINT);
        when(securityFrameworkService.hasPermission(AJ_PRINT_SHARE)).thenReturn(true);
        // 准备参数：创建带口令的分享的请求
        AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
        createReqVO.setReportCode("tpl");
        createReqVO.setValidDays(1);
        createReqVO.setPasswordEnabled(true);

        // 调用：打印模板可以分享
        AjShareCreateRespVO created = shareService.createShare(createReqVO);
        // 断言：详情返回类型 print、名称、需要口令
        AjShareInfoRespVO info = accessService.getShareInfo(created.getCode());
        assertEquals(PRINT, info.getReportType());
        assertEquals("名称-tpl", info.getReportName());
        assertTrue(info.isPasswordRequired());
        // 断言：错误口令被拒绝，正确口令换取的令牌只能按 print 通过校验，不能当大屏、Excel 用
        assertServiceException(() -> accessService.verifyShare(verifyReq(created.getCode(), "zzzz-wrong")), AJ_SHARE_VERIFY_FAILED);
        String token = tokenOf(created.getCode(), created.getPassword());
        assertEquals("tpl", accessService.validateAccess(token, PRINT).getCode());
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.validateAccess(token, EXCEL));
        assertLinkInvalid(() -> accessService.getDashboard(token));
        verify(dashboardService, never()).getDashboardForShare(any());

        // 断言：打印模板被关闭后链接失效
        reportMapper.updateById(new AjReportDO().setId(reportMapper.selectMetaByCode("tpl").getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertLinkInvalid(() -> accessService.validateAccess(token, PRINT));
        assertLinkInvalid(() -> accessService.getShareInfo(created.getCode()));
    }

    @Test
    public void testGetDashboard() {
        // mock 数据：报表和分享
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        // mock 方法：大屏 Service 按报表编号返回预置的大屏对象
        AjDashboardDesignRespVO object = new AjDashboardDesignRespVO();
        object.setReportCode("scr");
        when(dashboardService.getDashboardForShare(report.getId())).thenReturn(object);

        // 调用
        AjDashboardDesignRespVO result = accessService.getDashboard(tokenOf("code1", null));
        // 断言：有效令牌返回大屏对象（按校验通过的报表编号走匿名分享的读取，不做登录校验），无效令牌报链接失效
        assertSame(object, result);
        verify(dashboardService, never()).getDashboardDesign(any());
        assertLinkInvalid(() -> accessService.getDashboard("bad-token"));
    }

    @Test
    public void testGetDashboard_excelShareRejected() {
        // mock 数据：Excel 报表的分享
        insertReport(reportMapper, "xls", EXCEL);
        newShare("code1", "xls", null);
        String token = tokenOf("code1", null);

        // 调用，并断言异常：Excel 分享不能取大屏
        assertLinkInvalid(() -> accessService.getDashboard(token));
        // 断言：没有读取大屏（登录版、分享版都没有）
        verify(dashboardService, never()).getDashboardForShare(any());
        verify(dashboardService, never()).getDashboardDesign(any());
    }

    @Test
    public void testGetDashboardData_setCodeScope() {
        // mock 数据：报表和分享，并签发令牌
        insertScreenWithSetCodes("scr", "s1", "s2");
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);
        // mock 方法：取数返回预置结果；报表登记的数据集为 s1、s2
        List<Map<String, Object>> rows = Collections.singletonList(new HashMap<>());
        AjDashboardGetDataReqVO reqVO = new AjDashboardGetDataReqVO();
        reqVO.setSetCode("s1");
        when(dashboardService.getChartDataListForShare(reqVO)).thenReturn(rows);

        // 调用，并断言
        // 数据集在该报表已保存组件的引用里：放行
        assertSame(rows, accessService.getDashboardData(token, reqVO));

        // 不在引用里、为空、大小写不同、带空格：一律拒绝，且不会取数
        for (String setCode : new String[]{"secret_set", null, "", "S1", " s1", "s1 "}) {
            AjDashboardGetDataReqVO other = new AjDashboardGetDataReqVO();
            other.setSetCode(setCode);
            assertServiceException(() -> accessService.getDashboardData(token, other), AJ_SHARE_DATA_SET_NOT_ALLOWED);
        }
        // 断言：只取数一次，匿名分享也不走管理后台的取数
        verify(dashboardService, times(1)).getChartDataListForShare(any());
        verify(dashboardService, never()).getChartDataList(any()); // 匿名分享不走管理后台不限点数的取数
    }

    @Test
    public void testGetDashboardData_invalidTokenDoesNotQuery() {
        // 准备参数：不带令牌的取数请求
        AjDashboardGetDataReqVO reqVO = new AjDashboardGetDataReqVO();
        reqVO.setSetCode("s1");

        // 调用，并断言异常：令牌无效
        assertLinkInvalid(() -> accessService.getDashboardData(null, reqVO));
        // 断言：没有取数
        verify(dashboardService, never()).getChartDataListForShare(any());
    }

    @Test
    public void testGetDashboardDataPage_setCodeScope() {
        // mock 数据：报表和分享，并签发令牌
        insertScreenWithSetCodes("scr", "s1");
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);
        // mock 方法：报表登记的数据集为 s1，分页取数返回预置结果
        PageResult<Map<String, Object>> page = new PageResult<>(Collections.singletonList(new HashMap<>()), 9L);
        AjDashboardGetDataReqVO reqVO = new AjDashboardGetDataReqVO();
        reqVO.setChartType("widget-table");
        reqVO.setSetCode("s1");
        when(dashboardService.getChartDataPageForShare(reqVO)).thenReturn(page);

        // 调用，并断言
        // 数据集在该报表已保存组件的引用里：放行
        assertSame(page, accessService.getDashboardDataPage(token, reqVO));

        // 不在引用里、为空：拒绝，且不会取数
        for (String setCode : new String[]{"secret_set", null, "S1"}) {
            AjDashboardGetDataReqVO other = new AjDashboardGetDataReqVO();
            other.setChartType("widget-table");
            other.setSetCode(setCode);
            assertServiceException(() -> accessService.getDashboardDataPage(token, other), AJ_SHARE_DATA_SET_NOT_ALLOWED);
        }
        // 令牌无效、Excel 分享的令牌：链接已失效，不取数
        assertLinkInvalid(() -> accessService.getDashboardDataPage(null, reqVO));
        insertReport(reportMapper, "xls", EXCEL);
        newShare("code2", "xls", null);
        assertLinkInvalid(() -> accessService.getDashboardDataPage(tokenOf("code2", null), reqVO));
        // 断言：只分页取数一次，且走匿名分享的取数
        verify(dashboardService, times(1)).getChartDataPageForShare(any());
        verify(dashboardService, never()).getChartDataPage(any());
    }

    @Test
    public void testGetDashboardData_setCodesFromRowOfValidatedToken() {
        // mock 数据：登记数据集 s1 的大屏和分享，签发令牌；mock 方法：取数返回预置结果
        AjReportDO report = insertScreenWithSetCodes("scr", "s1");
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);
        List<Map<String, Object>> rows = Collections.singletonList(new HashMap<>());
        AjDashboardGetDataReqVO reqVO = new AjDashboardGetDataReqVO();
        reqVO.setSetCode("s1");
        when(dashboardService.getChartDataListForShare(reqVO)).thenReturn(rows);
        assertSame(rows, accessService.getDashboardData(token, reqVO));

        // 调用：报表重新保存设计后，登记改成了 s2；数据集校验用校验令牌时读到的这一行的登记
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setSetCodes(Collections.singletonList("s2")));
        // 断言：s1 不在其中，得到数据集不允许；s2 可以取数
        assertServiceException(() -> accessService.getDashboardData(token, reqVO), AJ_SHARE_DATA_SET_NOT_ALLOWED);
        assertServiceException(() -> accessService.getDashboardDataPage(token, reqVO), AJ_SHARE_DATA_SET_NOT_ALLOWED);
        AjDashboardGetDataReqVO second = new AjDashboardGetDataReqVO();
        second.setSetCode("s2");
        when(dashboardService.getChartDataListForShare(second)).thenReturn(rows);
        assertSame(rows, accessService.getDashboardData(token, second));
    }

    // 默认签名密钥（未配置 token-secret）

    @Test
    public void testTokenSecret_optional() {
        ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(PropertiesConfig.class);

        // 不配置：正常启动，密钥为空
        runner.run(context -> {
            assertNull(context.getStartupFailure());
            assertNull(context.getBean(AjReportProperties.class).getShare().getTokenSecret());
        });
        // 显式配置：仍要求不少于 32 个字符
        runner.withPropertyValues("yudao.report.ajreport.share.token-secret=too-short")
                .run(context -> assertNotNull(context.getStartupFailure()));
        runner.withPropertyValues("yudao.report.ajreport.share.token-secret=" + TOKEN_SECRET)
                .run(context -> assertEquals(TOKEN_SECRET, context.getBean(AjReportProperties.class).getShare().getTokenSecret()));
    }

    @Test
    public void testDefaultKey_signAndValidate() {
        // mock 数据：未配置全局密钥
        properties.getShare().setTokenSecret(null);
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);

        // 调用
        String token = tokenOf("code1", null);
        // 断言：按已知输入 SHA-256(固定前缀 + 原始种子) 派生的密钥签名，不是直接拿原始种子当密钥；载荷里没有原始种子
        JWT jwt = JWT.of(token);
        assertTrue(jwt.verify(JWTSignerUtil.hs256(DigestUtil.sha256(SIGNING_KEY_DOMAIN + "seed-code1"))));
        assertFalse(jwt.verify(JWTSignerUtil.hs256("seed-code1".getBytes(StandardCharsets.UTF_8))));
        assertFalse(jwt.getPayloads().toString().contains("seed-code1"));
        // 断言：本实例、另一个服务实例（模拟其它节点、重启后：同一个库，各自未配置密钥）都认可
        assertEquals(report.getId(), accessService.validateAccess(token, SCREEN).getId());
        AjShareAccessServiceImpl otherService = applicationContext.getAutowireCapableBeanFactory()
                .createBean(AjShareAccessServiceImpl.class);
        ReflectUtil.setFieldValue(otherService, "properties", new AjReportProperties());
        assertEquals(report.getId(), otherService.validateAccess(token, SCREEN).getId());
        // 断言：改为显式配置全局密钥后，默认密钥签的令牌失效（需重新校验分享码），新令牌用全局密钥签名
        properties.getShare().setTokenSecret(TOKEN_SECRET);
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertTrue(JWT.of(tokenOf("code1", null)).verify(JWTSignerUtil.hs256(TOKEN_SECRET.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    public void testDefaultKey_notInterchangeable() {
        // mock 数据：未配置全局密钥，同一个报表的两个分享，code1 的令牌
        properties.getShare().setTokenSecret(null);
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        AjShareDO share2 = newShare("code2", "scr", null);
        String token = tokenOf("code1", null);

        // 准备参数：载荷换成 code2，仍用 code1 的派生密钥签名；未配置时用某个全局密钥签名
        String forged = JWT.of(token).setPayload("shareId", share2.getId()).setPayload("shareCode", "code2")
                .setPayload("seed", AjShareAccessServiceImpl.digestSeed("seed-code2"))
                .setSigner(JWTSignerUtil.hs256(DigestUtil.sha256(SIGNING_KEY_DOMAIN + "seed-code1"))).sign();
        String globalSigned = JWT.of(token).setSigner(JWTSignerUtil.hs256(TOKEN_SECRET.getBytes(StandardCharsets.UTF_8))).sign();

        // 调用，并断言异常：定位租户、完整校验都「链接已失效」
        for (String bad : new String[]{forged, globalSigned}) {
            assertLinkInvalid(() -> accessService.getTenantIdByAccessToken(bad));
            assertLinkInvalid(() -> accessService.validateAccess(bad, SCREEN));
        }
        // 断言：code2 自己签发的令牌可用
        assertEquals("scr", accessService.validateAccess(tokenOf("code2", null), SCREEN).getCode());
    }

    @Test
    public void testDefaultKey_blankSeed() {
        // 准备参数：未配置全局密钥，历史或异常记录的种子为空
        properties.getShare().setTokenSecret(null);
        AjShareDO share = new AjShareDO().setId(1L).setCode("code1").setReportCode("scr");

        // 调用，并断言异常：无法签名，按「链接已失效」处理
        assertLinkInvalid(() -> accessService.createAccessToken(share, 1L, 60));
        assertLinkInvalid(() -> accessService.createAccessToken(share.setTokenSeed(""), 1L, 60));
    }

    /**
     * 报表类型：大屏
     */
    private static final String SCREEN = "screen";
    /**
     * 报表类型：Excel
     */
    private static final String EXCEL = "excel";
    /**
     * 报表类型：Word
     */
    private static final String WORD = "word";
    /**
     * 报表类型：打印
     */
    private static final String PRINT = "print";
    /**
     * 全部报表类型
     */
    private static final List<String> ALL_TYPES = Arrays.asList(SCREEN, EXCEL, WORD, "pdf", PRINT);

    /**
     * 插入登记了数据集的大屏报表（保存设计时由组件推导的登记）
     */
    private AjReportDO insertScreenWithSetCodes(String code, String... setCodes) {
        AjReportDO report = insertReport(reportMapper, code, SCREEN);
        reportMapper.updateById(new AjReportDO().setId(report.getId()).setSetCodes(Arrays.asList(setCodes)));
        return report;
    }

    private static AjReportSaveReqVO newSaveReq(String code, String type) {
        AjReportSaveReqVO reqVO = new AjReportSaveReqVO();
        reqVO.setName("名称-" + code);
        reqVO.setCode(code);
        reqVO.setType(type);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static AjReportDO insertReport(AjReportMapper mapper, String code, String type) {
        AjReportDO report = new AjReportDO().setName("名称-" + code).setCode(code).setType(type)
                .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L);
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        mapper.insert(report);
        return report;
    }

    private static AjShareDO insertShare(AjShareMapper mapper, String shareCode, String reportCode, String reportType,
                                         String password, LocalDateTime validTime, String seed) {
        AjShareDO share = new AjShareDO().setCode(shareCode).setValidDays(7).setExpireTime(validTime)
                .setTokenSeed(seed).setUrl("/report/aj/share-link/" + shareCode).setPassword(password)
                .setReportCode(reportCode).setReportType(reportType).setReportName("名称-" + reportCode);
        mapper.insert(share);
        return share;
    }

    /**
     * 让 Mock 的 StringRedisTemplate 具备 get、increment、expire、delete 的内存实现，供分享码输错计数的测试使用
     *
     * @param template mock 的 StringRedisTemplate
     * @param expires  记录 expire 调用：key -> 最近一次设置的过期时长
     * @return 内存里的键值
     */
    @SuppressWarnings("unchecked")
    private static Map<String, String> fakeRedis(StringRedisTemplate template, Map<String, Duration> expires) {
        Map<String, String> store = new HashMap<>();
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        lenient().when(template.opsForValue()).thenReturn(ops);
        lenient().when(ops.get(any())).thenAnswer(invocation -> store.get((String) invocation.getArgument(0)));
        lenient().when(ops.increment(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            long value = Long.parseLong(store.getOrDefault(key, "0")) + 1;
            store.put(key, String.valueOf(value));
            return value;
        });
        lenient().when(template.expire(anyString(), any(Duration.class))).thenAnswer(invocation -> {
            expires.put(invocation.getArgument(0), invocation.getArgument(1));
            return true;
        });
        lenient().when(template.delete(anyString())).thenAnswer(invocation -> store.remove((String) invocation.getArgument(0)) != null);
        return store;
    }


    /**
     * 挂上宿主的租户插件（同宿主开启多租户），验证匿名分享按分享记录的租户定位、执行；默认签名密钥下，
     * 按令牌定位时取种子校验签名的查询同样忽略租户。外层用例没有租户插件，这一组按 OVERRIDE 独立装配 Spring 上下文
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjShareAccessServiceImpl.class, AjReportServiceImpl.class, AjShareVerifyRedisDAO.class,
            AjShareAccessServiceImplTest.TenantPluginConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjShareAccessServiceImpl accessService;
        @Resource
        private AjReportMapper reportMapper;
        @Resource
        private AjShareMapper shareMapper;
        @Resource
        private AjDataSetParamMapper dataSetParamMapper;
        @Resource
        private AjReportProperties properties;

        @MockitoBean
        private TenantFrameworkService tenantFrameworkService;
        @MockitoBean
        private StringRedisTemplate stringRedisTemplate;
        @MockitoBean
        private AjDashboardService dashboardService;
        // 报表 Service 依赖的权限判断、系统模块接口
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private RoleApi roleApi;
        @MockitoBean
        private PermissionApi permissionApi;

        @BeforeEach
        public void setUp() {
            properties.getShare().setTokenSecret(null); // 默认签名密钥：单测 YAML 配置了全局密钥，这里清空
        }

        @AfterEach
        public void tearDown() {
            TenantContextHolder.clear();
        }

        private AjShareDO insertTenantShare(String shareCode) {
            return insertShare(shareMapper, shareCode, "scr", SCREEN, null, LocalDateTime.now().plusDays(1), "seed-" + shareCode);
        }

        @Test
        public void testGetTenantId_usesShareTenant() {
            // mock 数据：两个租户各有同编码的报表（类型不同），分享属于 TENANT_ID；调用方处于其它租户
            AjReportDO report = TenantUtils.execute(TENANT_ID, () -> insertReport(reportMapper, "scr", SCREEN));
            TenantUtils.execute(OTHER_TENANT_ID, () -> insertReport(reportMapper, "scr", EXCEL));
            TenantUtils.execute(TENANT_ID, () -> insertTenantShare("share1"));
            TenantContextHolder.setTenantId(OTHER_TENANT_ID);

            // 调用：按分享编码定位到分享所属的租户，切换后取到该租户的报表
            Long tenantId = accessService.getTenantIdByShareCode("share1");
            assertEquals(TENANT_ID, tenantId);
            assertEquals(SCREEN, TenantUtils.execute(tenantId, () -> accessService.getShareInfo("share1")).getReportType());
            // 调用：访问令牌同样定位到分享所属的租户，并在该租户下通过完整校验
            String token = TenantUtils.execute(tenantId, () -> accessService.verifyShare(verifyReq("share1", null)).getAccessToken());
            assertEquals(TENANT_ID, accessService.getTenantIdByAccessToken(token));
            assertEquals(report.getId(), TenantUtils.execute(tenantId, () -> accessService.validateAccess(token, SCREEN)).getId());
            // 断言：结束后恢复调用方的租户
            assertEquals(OTHER_TENANT_ID, TenantContextHolder.getTenantId());

            // 断言：不切换租户时，其它租户看不到这个分享，统一「链接已失效」
            assertServiceException(() -> accessService.getShareInfo("share1"), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> accessService.validateAccess(token, SCREEN), AJ_SHARE_LINK_INVALID);
        }

        @Test
        public void testValidateAccess_wordShare_otherTenantRejected() {
            // mock 数据：Word 分享属于 TENANT_ID，另一租户有同编码的 Word 报表
            TenantUtils.execute(TENANT_ID, () -> insertReport(reportMapper, "doc", WORD));
            TenantUtils.execute(OTHER_TENANT_ID, () -> insertReport(reportMapper, "doc", WORD));
            TenantUtils.execute(TENANT_ID, () -> insertShare(shareMapper, "share_doc", "doc", WORD, null,
                    LocalDateTime.now().plusDays(1), "seed-share_doc"));
            String token = TenantUtils.execute(TENANT_ID, () -> accessService.verifyShare(verifyReq("share_doc", null)).getAccessToken());

            // 调用：令牌定位到分享所属的租户，在该租户下按 Word 通过
            Long tenantIdByAccessToken = accessService.getTenantIdByAccessToken(token);
            String code = TenantUtils.execute(TENANT_ID, () -> accessService.validateAccess(token, WORD)).getCode();
            // 断言
            assertEquals(TENANT_ID, tenantIdByAccessToken);
            assertEquals("doc", code);

            // 调用，并断言异常：在其它租户下校验（即使有同编码的 Word 报表）统一「链接已失效」
            assertServiceException(() -> TenantUtils.execute(OTHER_TENANT_ID, () -> accessService.validateAccess(token, WORD)),
                    AJ_SHARE_LINK_INVALID);
        }

        @Test
        public void testGetTenantId_invalid() {
            // mock 数据：分享属于 TENANT_ID；另一个分享签发令牌后逻辑删除
            TenantUtils.execute(TENANT_ID, () -> insertReport(reportMapper, "scr", SCREEN));
            TenantUtils.execute(TENANT_ID, () -> insertTenantShare("share1"));
            AjShareDO deleted = TenantUtils.execute(TENANT_ID, () -> insertTenantShare("share2"));
            String deletedToken = TenantUtils.execute(TENANT_ID,
                    () -> accessService.verifyShare(verifyReq("share2", null)).getAccessToken());
            TenantUtils.execute(TENANT_ID, () -> shareMapper.deleteById(deleted.getId()));

            // 断言：分享不存在、编码为空、已逻辑删除，令牌无效或其分享已删除，统一「链接已失效」
            assertServiceException(() -> accessService.getTenantIdByShareCode("not_exists"), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> accessService.getTenantIdByShareCode(""), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> accessService.getTenantIdByShareCode("share2"), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> accessService.getTenantIdByAccessToken("bad-token"), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> accessService.getTenantIdByAccessToken(deletedToken), AJ_SHARE_LINK_INVALID);
            // 断言：租户禁用、过期，同样返回「链接已失效」，不透露租户的原因
            doThrow(new ServiceException(1_002_015_001, "租户已禁用")).when(tenantFrameworkService).validTenant(TENANT_ID);
            assertServiceException(() -> accessService.getTenantIdByShareCode("share1"), AJ_SHARE_LINK_INVALID);
        }

        @Test
        public void testShareCode_uniqueAcrossTenants() {
            // mock 数据：TENANT_ID 下一个已删除的分享
            AjShareDO share = TenantUtils.execute(TENANT_ID, () -> insertTenantShare("share1"));
            TenantUtils.execute(TENANT_ID, () -> shareMapper.deleteById(share.getId()));

            // 断言：其它租户创建分享查重时，同样计入（分享编码全局唯一、不复用）
            assertEquals(1L, TenantUtils.execute(OTHER_TENANT_ID, () -> shareMapper.selectCountByCodeIncludeDeleted("share1")));
        }

        @Test
        public void testBaseDO_batchAndRawUpdate_byTenant() {
            // mock 数据：继承 BaseDO（不加 @TenantIgnore）的表，在 TENANT_ID 下批量插入；两个租户各有一个同编码的报表
            AjDataSetParamDO param1 = new AjDataSetParamDO().setSetCode("set1").setName("p1").setRequired(true).setSort(1);
            AjDataSetParamDO param2 = new AjDataSetParamDO().setSetCode("set1").setName("p2").setRequired(true).setSort(2);
            TenantUtils.execute(TENANT_ID, () -> dataSetParamMapper.insertBatch(Arrays.asList(param1, param2)));
            TenantUtils.execute(TENANT_ID, () -> insertReport(reportMapper, "scr", SCREEN));
            TenantUtils.execute(OTHER_TENANT_ID, () -> insertReport(reportMapper, "scr", SCREEN));

            // 断言：批量插入由租户插件写入 tenant_id，只有 TENANT_ID 看得到
            assertEquals(2L, TenantUtils.execute(TENANT_ID, () -> dataSetParamMapper.selectCount()));
            assertEquals(0L, TenantUtils.execute(OTHER_TENANT_ID, () -> dataSetParamMapper.selectCount()));
            // 断言：其它租户批量更新，不影响 TENANT_ID 的数据
            TenantUtils.execute(OTHER_TENANT_ID, () -> dataSetParamMapper.updateBatch(
                    Collections.singletonList(new AjDataSetParamDO().setId(param1.getId()).setName("被改"))));
            assertEquals("p1", TenantUtils.execute(TENANT_ID, () -> dataSetParamMapper.selectById(param1.getId())).getName());
            // 断言：带 setSql 的原生自增 UPDATE，同样只更新当前租户的报表
            assertEquals(1, TenantUtils.execute(TENANT_ID, () -> reportMapper.updateDownloadCountIncrByCodeAndTypes("scr", AjReportTypeEnum.SCREEN_TYPES)));
            assertEquals(1L, TenantUtils.execute(TENANT_ID, () -> reportMapper.selectMetaByCode("scr")).getDownloadCount());
            assertEquals(0L, TenantUtils.execute(OTHER_TENANT_ID, () -> reportMapper.selectMetaByCode("scr")).getDownloadCount());
        }

    }

}
