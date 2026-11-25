package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_EXCEL_SHARE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link AjShareAccessServiceImpl} 的单元测试类：令牌、逐次重新查库校验、口令计数与锁定、数据集范围
 *
 * @author 芋道源码
 */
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

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;
    @MockitoBean
    private AjDashboardService dashboardService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;

    private final Map<String, Duration> expires = new HashMap<>();
    private Map<String, String> redis;

    @BeforeEach
    public void setUp() {
        redis = fakeRedis(stringRedisTemplate, expires);
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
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
        AjReportDO report = reportMapper.selectByCode(reportCode);
        return report != null ? report.getType() : SCREEN;
    }

    private static AjShareVerifyReqVO verifyReq(String shareCode, String password) {
        AjShareVerifyReqVO reqVO = new AjShareVerifyReqVO();
        reqVO.setCode(shareCode);
        reqVO.setPassword(password);
        return reqVO;
    }

    private String tokenOf(String shareCode, String password) {
        return accessService.verify(verifyReq(shareCode, password)).getAccessToken();
    }

    private void assertLinkInvalid(Runnable runnable) {
        assertServiceException(runnable::run, AJ_SHARE_LINK_INVALID);
    }

    // ========== get ==========

    @Test
    public void testGetShareInfo() {
        // mock 数据：大屏、Excel 报表各一个，分别带口令、不带口令的分享
        insertReport(reportMapper, "scr", SCREEN);
        insertReport(reportMapper, "xls", EXCEL);
        newShare("withpwd", "scr", "abcd");
        newShare("nopwd", "xls", null);

        // 调用，并断言：大屏分享需要口令
        AjShareInfoRespVO withPwd = accessService.getShareInfo("withpwd");
        assertEquals(SCREEN, withPwd.getReportType());
        assertEquals("名称-scr", withPwd.getReportName());
        assertTrue(withPwd.isPasswordRequired());
        // 调用，并断言：Excel 分享不需要口令
        AjShareInfoRespVO noPwd = accessService.getShareInfo("nopwd");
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

        // 调用，并断言：各种不可用情形（含不存在、空、null）返回同一错误码和提示，不暴露具体原因
        Set<Integer> codes = new HashSet<>();
        Set<String> messages = new HashSet<>();
        for (String shareCode : new String[]{"deleted", "expired", "noreport", "notime", "missing", "", null}) {
            ServiceException ex = assertThrows(ServiceException.class, () -> accessService.getShareInfo(shareCode));
            codes.add(ex.getCode());
            messages.add(ex.getMessage());
        }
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

    // ========== verify ==========

    @Test
    public void testVerify_withoutPassword() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("nopwd", "scr", null);

        // 调用
        AjShareVerifyRespVO resp = accessService.verify(verifyReq("nopwd", null));

        // 断言：返回令牌和有效秒数
        assertNotNull(resp.getAccessToken());
        assertTrue(resp.getExpiresIn() > 0 && resp.getExpiresIn() <= 900);
        assertTrue(redis.isEmpty()); // 没有设分享码：不计数
    }

    @Test
    public void testVerify_correctPassword() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", "abcd");

        // 调用，并断言：分享码正确则签发令牌
        assertNotNull(accessService.verify(verifyReq("code1", "abcd")).getAccessToken());
    }

    @Test
    public void testVerify_wrongPassword_countsAndLocks() {
        // mock 数据：带分享码 abcd 的分享（最多输错 3 次，锁定 600 秒）
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", "abcd");
        String key = "report:aj:share_verify_fail:code1";

        // 前两次输错：分享码错误，计数；第一次开始计时
        assertServiceException(() -> accessService.verify(verifyReq("code1", "wrong")), AJ_SHARE_VERIFY_FAILED);
        assertEquals("1", redis.get(key));
        assertEquals(Duration.ofSeconds(600), expires.get(key));
        expires.clear();
        assertServiceException(() -> accessService.verify(verifyReq("code1", null)), AJ_SHARE_VERIFY_FAILED); // 不填也算错
        assertTrue(expires.isEmpty()); // 未达上限：不刷新计时
        assertServiceException(() -> accessService.verify(verifyReq("code1", "abc")), AJ_SHARE_VERIFY_LOCKED); // 第 3 次达到上限
        assertEquals("3", redis.get(key));
        assertEquals(Duration.ofSeconds(600), expires.get(key)); // 达到上限：锁定从此刻起算

        // 锁定期间，即使分享码正确也拒绝，且不再计数
        assertServiceException(() -> accessService.verify(verifyReq("code1", "abcd")), AJ_SHARE_VERIFY_LOCKED);
        assertServiceException(() -> accessService.verify(verifyReq("code1", "wrong")), AJ_SHARE_VERIFY_LOCKED);
        assertEquals("3", redis.get(key));

        // 锁定按分享编码隔离：其他分享不受影响
        newShare("code2", "scr", "wxyz");
        assertNotNull(accessService.verify(verifyReq("code2", "wxyz")));

        // 锁定过期（Redis 键消失）后可以再试
        redis.remove(key);
        assertNotNull(accessService.verify(verifyReq("code1", "abcd")).getAccessToken());
    }

    @Test
    public void testVerify_successResetsCounter() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", "abcd");
        String key = "report:aj:share_verify_fail:code1";

        // 调用，并断言：先输错两次，计数为 2
        assertServiceException(() -> accessService.verify(verifyReq("code1", "x")), AJ_SHARE_VERIFY_FAILED);
        assertServiceException(() -> accessService.verify(verifyReq("code1", "y")), AJ_SHARE_VERIFY_FAILED);
        assertEquals("2", redis.get(key));
        accessService.verify(verifyReq("code1", "abcd")); // 成功后清零
        assertNull(redis.get(key));
        // 清零后又有 3 次机会
        assertServiceException(() -> accessService.verify(verifyReq("code1", "x")), AJ_SHARE_VERIFY_FAILED);
        assertServiceException(() -> accessService.verify(verifyReq("code1", "y")), AJ_SHARE_VERIFY_FAILED);
    }

    @Test
    public void testVerify_unavailableShare_sameError() {
        // mock 数据：报表和一条已过期的分享
        insertReport(reportMapper, "scr", SCREEN);
        insertShare(shareMapper, "expired", "scr", SCREEN, "abcd", LocalDateTime.now().minusSeconds(1), "s");
        // 调用，并断言异常：已过期、不存在的分享都返回同一个链接失效错误
        assertLinkInvalid(() -> accessService.verify(verifyReq("expired", "abcd")));
        assertLinkInvalid(() -> accessService.verify(verifyReq("missing", "abcd")));
        assertTrue(redis.isEmpty()); // 不存在的分享不产生 Redis 计数
    }

    @Test
    public void testVerify_tokenNotLaterThanShareExpiry() {
        // mock 数据：一分钟后过期的分享
        insertReport(reportMapper, "scr", SCREEN);
        insertShare(shareMapper, "soon", "scr", SCREEN, null, LocalDateTime.now().plusSeconds(60), "seed");

        // 调用
        AjShareVerifyRespVO resp = accessService.verify(verifyReq("soon", null));

        // 断言：令牌有效期不晚于分享过期时间，载荷里是分享、报表信息和种子摘要
        assertTrue(resp.getExpiresIn() <= 60, "有效秒数 " + resp.getExpiresIn());
        JWT jwt = JWT.of(resp.getAccessToken());
        long exp = ((Number) jwt.getPayload("exp")).longValue();
        assertTrue(exp <= System.currentTimeMillis() / 1000 + 61);
        assertEquals("soon", jwt.getPayload("shareCode"));
        assertEquals(shareMapper.selectByCode("soon").getId(), ((Number) jwt.getPayload("shareId")).longValue());
        assertEquals("scr", jwt.getPayload("reportCode"));
        assertEquals(reportMapper.selectByCode("scr").getId(), ((Number) jwt.getPayload("reportId")).longValue());
        assertEquals(AjShareAccessServiceImpl.digestSeed("seed"), jwt.getPayload("seed"));
        assertEquals(AjShareAccessServiceImpl.SEED_DIGEST_LENGTH, ((String) jwt.getPayload("seed")).length());
        assertNotEquals("seed", jwt.getPayload("seed")); // 载荷里是摘要，不是种子本身
        assertNotEquals(AjShareAccessServiceImpl.digestSeed("seed"), AjShareAccessServiceImpl.digestSeed("seed2"));
    }

    @Test
    public void testVerify_tokenTtlFromConfig() {
        // 分享还有 1 天：令牌有效期取配置的 900 秒
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);

        // 调用，并断言
        assertEquals(900, accessService.verify(verifyReq("code1", null)).getExpiresIn());
    }

    @Test
    public void testValidateAccess_secretChanged() {
        // 换了密钥：已签发的令牌全部失效
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        // 调用：以原密钥签发令牌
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
        // 调用，并断言：恢复密钥后令牌重新有效
        assertEquals("scr", accessService.validateAccess(token, SCREEN).getReportCode());
    }

    // ========== validateAccess ==========

    @Test
    public void testValidateAccess_success() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);

        // 调用：用刚签发的令牌校验
        AjShareDO result = accessService.validateAccess(tokenOf("code1", null), SCREEN);

        // 断言
        assertEquals(share.getId(), result.getId());
        assertEquals("scr", result.getReportCode());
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
    public void testValidateAccess_badTokens() {
        // mock 数据：报表、分享和一个有效令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", null);
        String good = tokenOf("code1", null);
        Long reportId = reportMapper.selectByCode("scr").getId();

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
        assertLinkInvalid(() -> accessService.verify(verifyReq("code1", null))); // 也不能再换新令牌
    }

    @Test
    public void testValidateAccess_afterShareLogicalDeleted_rowKeptButInvalid() {
        // mock 数据：带口令的分享并签发令牌
        insertReport(reportMapper, "scr", SCREEN);
        AjShareDO share = newShare("code1", "scr", "abcd");
        String token = tokenOf("code1", "abcd");

        // 调用：撤销分享
        shareService.deleteShare(share.getId());

        // 行仍在（deleted = 1），但已打开页面的令牌、链接、正确的分享码都失效
        assertEquals(1, countShareRows("code1", true));
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verify(verifyReq("code1", "abcd")));
        // 错误分享码也只返回“链接已失效”，不进入计数
        assertLinkInvalid(() -> accessService.verify(verifyReq("code1", "zzzz")));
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
        // 直接逻辑删除报表再重建（没有走报表 Service 的连带删除）：分享记录仍在，但报表编号变了，旧令牌必须失效
        // mock 数据：报表、分享并签发令牌
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);
        // mock 数据：直接逻辑删除报表
        reportMapper.deleteById(report.getId());
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN)); // 报表不存在

        // mock 数据：同编码重建报表
        AjReportDO recreated = insertReport(reportMapper, "scr", SCREEN);
        assertNotEquals(report.getId(), recreated.getId());
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN)); // 同编码不同 id
    }

    @Test
    public void testValidateAccess_afterReportServiceDeleteAndRecreate() {
        // 走报表 Service 删除：同 AJ-Report，分享记录原样保留，只靠报表不存在让访问失效
        // mock 数据：报表、分享并签发令牌
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);

        // 调用：通过报表 Service 删除报表
        reportService.deleteReport(report.getId());
        assertEquals(0, countShareRows("code1", true)); // 分享不删除
        assertEquals("seed-code1", shareMapper.selectByCode("code1").getTokenSeed()); // 令牌种子不变
        // 报表删除期间：令牌、链接都失效
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verify(verifyReq("code1", null)));

        // 同编码重建：同源，未过期的旧链接重新可用，指向新报表；旧令牌绑定旧报表编号，仍然无效
        insertReport(reportMapper, "scr", SCREEN);
        assertEquals(SCREEN, accessService.getShareInfo("code1").getReportType());
        String newToken = tokenOf("code1", null); // 新令牌按重建后的报表编号签发
        assertEquals("scr", accessService.validateAccess(newToken, SCREEN).getReportCode());
        assertLinkInvalid(() -> accessService.validateAccess(token, SCREEN));
        assertEquals(1, shareService.getSharePage(new AjSharePageReqVO()).getTotal());
        assertEquals(SCREEN, shareMapper.selectByCode("code1").getReportType()); // 分享记录的类型不变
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
            assertLinkInvalid(() -> accessService.verify(verifyReq(shareCode, null)));
        }
        // 断言：记录仍保留，类型未被补绑定
        AjShareDO legacy = shareMapper.selectByCode("legacy");
        assertNull(legacy.getReportType());
        assertEquals("seed-legacy", legacy.getTokenSeed());
        assertEquals(1, countShareRows("legacy", false));
    }

    @Test
    public void testAccess_reportRecreatedWithOtherTypeThenBack() {
        when(securityFrameworkService.hasPermission(AJ_EXCEL_SHARE)).thenReturn(true);
        // 1. 大屏的分享
        AjReportDO screen = insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String screenToken = tokenOf("code1", null);

        // 2. 删除后同编码重建为 Excel：原链接打不开新内容，详情、验码、已持令牌取数都拒绝
        reportService.deleteReport(screen.getId());
        AjReportDO excel = insertReport(reportMapper, "scr", EXCEL);
        assertLinkInvalid(() -> accessService.getShareInfo("code1"));
        assertLinkInvalid(() -> accessService.verify(verifyReq("code1", null)));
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
        assertEquals("scr", accessService.validateAccess(excelToken, EXCEL).getReportCode());

        // 3. 再删除后改回大屏：原大屏分享在有效期内可重新验证，旧令牌仍按旧报表编号失效；Excel 的分享打不开
        reportMapper.deleteById(excel.getId());
        insertReport(reportMapper, "scr", SCREEN);
        assertEquals(SCREEN, accessService.getShareInfo("code1").getReportType());
        assertEquals("scr", accessService.validateAccess(tokenOf("code1", null), SCREEN).getReportCode());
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

        // 调用，并断言：错误口令被拒绝，创建时返回的口令换取的令牌可通过校验
        assertServiceException(() -> accessService.verify(verifyReq(created.getCode(), "zzzz-wrong")), AJ_SHARE_VERIFY_FAILED);
        String token = tokenOf(created.getCode(), created.getPassword());
        assertEquals("scr", accessService.validateAccess(token, SCREEN).getReportCode());
    }

    // ========== dashboard、dashboard-data ==========

    @Test
    public void testGetDashboard() {
        // mock 数据：报表和分享
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        // mock 方法：大屏 Service 返回预置的大屏对象
        AjDashboardObjectVO object = new AjDashboardObjectVO();
        object.setReportCode("scr");
        when(dashboardService.getDashboard("scr")).thenReturn(object);

        // 调用，并断言：有效令牌返回大屏对象，无效令牌报链接失效
        assertSame(object, accessService.getDashboard(tokenOf("code1", null)));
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
        // 断言：没有读取大屏
        verify(dashboardService, never()).getDashboard(any());
    }

    @Test
    public void testGetDashboardData_setCodeScope() {
        // mock 数据：报表和分享，并签发令牌
        insertReport(reportMapper, "scr", SCREEN);
        newShare("code1", "scr", null);
        String token = tokenOf("code1", null);
        // mock 方法：报表引用的数据集为 s1、s2，取数返回预置结果
        when(dashboardService.getReferencedSetCodes("scr")).thenReturn(new LinkedHashSet<>(Arrays.asList("s1", "s2")));
        List<Map<String, Object>> rows = Collections.singletonList(new HashMap<>());
        AjDashboardChartReqVO reqVO = new AjDashboardChartReqVO();
        reqVO.setSetCode("s1");
        when(dashboardService.getChartDataListForShare(reqVO)).thenReturn(rows);

        // 数据集在该报表已保存组件的引用里：放行
        assertSame(rows, accessService.getDashboardData(token, reqVO));

        // 不在引用里、为空、大小写不同、带空格：一律拒绝，且不会取数
        for (String setCode : new String[]{"secret_set", null, "", "S1", " s1", "s1 "}) {
            AjDashboardChartReqVO other = new AjDashboardChartReqVO();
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
        AjDashboardChartReqVO reqVO = new AjDashboardChartReqVO();
        reqVO.setSetCode("s1");
        // 调用，并断言异常：令牌无效
        assertLinkInvalid(() -> accessService.getDashboardData(null, reqVO));
        // 断言：没有取数，也没有读取引用的数据集
        verify(dashboardService, never()).getChartDataListForShare(any());
        verify(dashboardService, never()).getReferencedSetCodes(any());
    }

    private static final String SCREEN = "screen";
    private static final String EXCEL = "excel";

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

}
