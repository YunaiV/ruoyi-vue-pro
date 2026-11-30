package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_EXCEL_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_WORD_SHARE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * {@link AjShareServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({AjShareServiceImpl.class, AjReportServiceImpl.class})
public class AjShareServiceImplTest extends BaseDbUnitTest {

    private static final String PREFIX = "/report/aj/share-link/";

    @Resource
    private AjShareServiceImpl shareService;
    @Resource
    private AjShareMapper shareMapper;
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private DataSource dataSource;

    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;

    /**
     * Spring 代理背后的实现对象：替换分享编码生成器、Mapper 用
     */
    private AjShareServiceImpl target;
    private Object originalGenerator;

    @BeforeEach
    public void setUp() {
        target = AopTestUtils.getUltimateTargetObject(shareService);
        originalGenerator = ReflectionTestUtils.getField(target, "shareCodeGenerator");
    }

    @AfterEach
    public void tearDown() {
        ReflectionTestUtils.setField(target, "shareCodeGenerator", originalGenerator);
        ReflectionTestUtils.setField(target, "shareMapper", shareMapper);
    }

    /**
     * 按分享编码统计行数，绕过逻辑删除过滤
     */
    private int countShareRows(String shareCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_share\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, shareCode, deleted);
    }

    /**
     * 按顺序返回给定分享编码的生成器
     */
    private static Supplier<String> codes(String... codes) {
        Iterator<String> iterator = Arrays.asList(codes).iterator();
        return iterator::next;
    }

    private static AjShareCreateReqVO createReq(String reportCode, int validType, boolean passwordFlag) {
        AjShareCreateReqVO reqVO = new AjShareCreateReqVO();
        reqVO.setReportCode(reportCode);
        reqVO.setValidDays(validType);
        reqVO.setPasswordEnabled(passwordFlag);
        return reqVO;
    }

    @Test
    public void testCreateShare_screen_withPassword() {
        // mock 数据：大屏报表
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);

        // 调用
        AjShareCreateRespVO resp = shareService.createShare(createReq("scr", 7, true));

        // 断言：分享编码、链接和 4 位口令
        assertEquals(8, resp.getCode().length());
        assertEquals(PREFIX + resp.getCode(), resp.getUrl());
        assertEquals(4, resp.getPassword().length());
        assertTrue(resp.getPassword().matches("[0-9a-z]{4}"));
        // 有效期：现在 + 7 天
        long seconds = Duration.between(LocalDateTime.now().plusDays(7), resp.getExpireTime()).abs().getSeconds();
        assertTrue(seconds < 5, "有效期偏差 " + seconds);
        // 入库：分享码原样存 4 位口令；令牌种子是随机 64 位十六进制；报表名称取自目录
        AjShareDO share = shareMapper.selectByCode(resp.getCode());
        assertEquals(resp.getPassword(), share.getPassword());
        assertTrue(share.getTokenSeed().matches("[0-9a-f]{64}"));
        assertEquals("名称-scr", share.getReportName());
        assertEquals("scr", share.getReportCode());
        assertEquals(SCREEN, share.getReportType()); // 报表类型取自目录，之后不变
        assertEquals(7, share.getValidDays());
        assertFalse(share.getDeleted());
        assertNotNull(share.getCreateTime());
        assertEquals(resp.getUrl(), share.getUrl());
    }

    // ========== 分享编码唯一：查重（含已删除）+ 唯一索引兜底，冲突时重新生成 ==========

    @Test
    public void testCreateShare_codeCollision_regenerates() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        // mock 数据：已占用编码 taken001 的分享
        insertShare(shareMapper, "taken001", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        // mock 方法：生成器先两次返回已占用的编码，再返回新编码
        target.setShareCodeGenerator(codes("taken001", "taken001", "fresh001"));

        // 调用
        AjShareCreateRespVO resp = shareService.createShare(createReq("scr", 1, false));

        // 断言：冲突后重新生成，使用新编码，已有分享不受影响
        assertEquals("fresh001", resp.getCode());
        assertEquals(PREFIX + "fresh001", resp.getUrl());
        assertEquals(1, countShareRows("taken001", false)); // 已有分享不受影响
        assertEquals(1, countShareRows("fresh001", false));
    }

    @Test
    public void testCreateShare_deletedCodeNotReused() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        // mock 数据：创建后撤销（逻辑删除）的分享 revoked1
        AjShareDO old = insertShare(shareMapper, "revoked1", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        shareService.deleteShare(old.getId());
        // mock 方法：生成器先返回已撤销的编码，再返回新编码
        target.setShareCodeGenerator(codes("revoked1", "fresh002"));

        // 调用，并断言
        // 撤销的分享编码不会分配给新分享：旧链接不会被“复活”
        assertEquals("fresh002", shareService.createShare(createReq("scr", 1, false)).getCode());
        assertEquals(1, countShareRows("revoked1", true));
        assertEquals(0, countShareRows("revoked1", false));
        assertNull(shareMapper.selectByCode("revoked1"));
    }

    @Test
    public void testCreateShare_concurrentInsertCollision_uniqueIndexThenRetry() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        // mock 数据：已占用编码 race0001 的分享
        insertShare(shareMapper, "race0001", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        // 模拟并发：查重时还没有，插入时已被另一个请求占用，由 code 唯一索引拦下
        AjShareMapper real = shareMapper;
        AjShareMapper racing = (AjShareMapper) Proxy.newProxyInstance(AjShareMapper.class.getClassLoader(),
                new Class[]{AjShareMapper.class}, (proxy, method, args) -> {
                    if ("selectCountByShareCodeIncludeDeleted".equals(method.getName())) {
                        return 0L;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getTargetException();
                    }
                });
        ReflectionTestUtils.setField(target, "shareMapper", racing);
        // mock 方法：生成器先返回已被占用的编码，再返回新编码
        target.setShareCodeGenerator(codes("race0001", "race0002"));

        // 调用
        AjShareCreateRespVO resp = shareService.createShare(createReq("scr", 1, false));

        // 断言：唯一索引拦下冲突后重试，使用新编码
        assertEquals("race0002", resp.getCode());
        assertEquals(1, countShareRows("race0001", false));
        assertEquals(1, countShareRows("race0002", false));
        assertEquals(2L, real.selectCount());
    }

    @Test
    public void testCreateShare_codeAlwaysCollides_failsAfterRetries() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        // mock 数据：创建并撤销分享 stuck001
        AjShareDO old = insertShare(shareMapper, "stuck001", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        shareService.deleteShare(old.getId()); // 已删除的也算占用
        // mock 方法：生成器永远返回已占用的编码
        List<String> generated = new ArrayList<>();
        target.setShareCodeGenerator(() -> {
            generated.add("stuck001");
            return "stuck001";
        });

        // 调用，并断言异常：重试耗尽后生成失败
        assertServiceException(() -> shareService.createShare(createReq("scr", 1, false)), AJ_SHARE_CODE_GENERATE_FAILED);
        assertEquals(5, generated.size()); // 最多生成 5 次
        assertEquals(0L, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_withoutPassword() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);

        // 调用
        AjShareCreateRespVO resp = shareService.createShare(createReq("scr", 1, false));

        // 断言：不要口令时响应与库中的口令都为空
        assertNull(resp.getPassword());
        assertNull(shareMapper.selectByCode(resp.getCode()).getPassword());
    }

    @Test
    public void testCreateShare_customPassword() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);

        // 调用：开启分享码并自定义
        AjShareCreateReqVO reqVO = createReq("scr", 1, true);
        reqVO.setPassword("Ab12xY9");
        AjShareCreateRespVO resp = shareService.createShare(reqVO);
        // 断言：口令按自定义原样保存、返回；分享编码（链接）仍随机生成，与口令无关
        assertEquals("Ab12xY9", resp.getPassword());
        assertEquals("Ab12xY9", shareMapper.selectByCode(resp.getCode()).getPassword());
        assertEquals(8, resp.getCode().length());
        assertNotEquals("Ab12xY9", resp.getCode());
        assertEquals(PREFIX + resp.getCode(), resp.getUrl());

        // 调用，并断言：自定义口令相同的两次分享，分享编码各不相同
        AjShareCreateRespVO other = shareService.createShare(reqVO);
        assertNotEquals(resp.getCode(), other.getCode());
        assertEquals("Ab12xY9", other.getPassword());

        // 调用，并断言：自定义口令为空白时随机生成 4 位
        reqVO.setPassword("");
        assertTrue(shareService.createShare(reqVO).getPassword().matches("[0-9a-z]{4}"));

        // 调用，并断言：没开启分享码时忽略自定义口令
        AjShareCreateReqVO disabled = createReq("scr", 1, false);
        disabled.setPassword("abcd1234");
        AjShareCreateRespVO noPassword = shareService.createShare(disabled);
        assertNull(noPassword.getPassword());
        assertNull(shareMapper.selectByCode(noPassword.getCode()).getPassword());
    }

    @Test
    public void testCreateShare_permissionByReportType() {
        // mock 数据：大屏、Excel 两个报表
        insertReport(reportMapper, "scr", SCREEN);
        insertReport(reportMapper, "xls", EXCEL);

        // 只有大屏分享权限：能分享大屏，不能分享 Excel
        // mock 方法：只授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_EXCEL_SHARE)).thenReturn(false);
        // 调用，并断言：能分享大屏，分享 Excel 无权限
        assertNotNull(shareService.createShare(createReq("scr", 1, false)));
        assertServiceException(() -> shareService.createShare(createReq("xls", 1, false)), AJ_SHARE_NO_PERMISSION);

        // 只有 Excel 分享权限：能分享 Excel，不能分享大屏
        // mock 方法：改为只授予 Excel 分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_EXCEL_SHARE)).thenReturn(true);
        // 调用，并断言：能分享 Excel，分享大屏无权限
        assertNotNull(shareService.createShare(createReq("xls", 1, false)));
        assertServiceException(() -> shareService.createShare(createReq("scr", 1, false)), AJ_SHARE_NO_PERMISSION);
        // 断言：共创建 2 条分享
        assertEquals(2, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_wordPermission() {
        // mock 数据：Word 报表；mock 方法：只授予大屏、Excel 分享权限
        insertReport(reportMapper, "doc", WORD);
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_EXCEL_SHARE)).thenReturn(true);

        // 调用，并断言异常：Word 只认 Word 的分享权限，不按大屏、Excel 的权限放行，也不落库
        assertServiceException(() -> shareService.createShare(createReq("doc", 1, false)), AJ_SHARE_NO_PERMISSION);
        assertEquals(0, shareMapper.selectCount());

        // mock 方法：改为只授予 Word 分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_EXCEL_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_WORD_SHARE)).thenReturn(true);
        // 调用，并断言：能分享 Word，分享记录的类型取自报表目录
        String code = shareService.createShare(createReq("doc", 1, false)).getCode();
        assertEquals(WORD, shareMapper.selectByCode(code).getReportType());
    }

    @Test
    public void testCreateShare_reportNotExists() {
        // 调用，并断言异常：报表不存在
        assertServiceException(() -> shareService.createShare(createReq("none", 1, false)), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testCreateShare_validTime() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);

        // 类型 0：永久有效，2099-01-01
        AjShareCreateRespVO forever = shareService.createShare(createReq("scr", 0, false));
        assertEquals(LocalDateTime.of(2099, 1, 1, 0, 0, 0), forever.getExpireTime());
        // 1、30 天
        for (int days : new int[]{1, 30}) {
            LocalDateTime time = shareService.createShare(createReq("scr", days, false)).getExpireTime();
            assertTrue(Duration.between(LocalDateTime.now().plusDays(days), time).abs().getSeconds() < 5);
        }
        // 不合法的天数：由 VO 校验，范围 0 ~ 3650
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertTrue(validator.validate(createReq("scr", 3650, false)).isEmpty());
        assertFalse(validator.validate(createReq("scr", -1, false)).isEmpty());
        assertFalse(validator.validate(createReq("scr", 3651, false)).isEmpty());
    }

    @Test
    public void testCreateShare_urlIsAppPath() {
        // 链接只存应用内路径 /report/aj/share-link/{分享编码}：不含域名、前端部署路径，请求里也没有链接前缀
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        // 调用，并断言：创建请求里没有链接前缀字段
        assertThrows(NoSuchFieldException.class, () -> AjShareCreateReqVO.class.getDeclaredField("urlPrefix"));

        // 调用
        AjShareCreateRespVO resp = shareService.createShare(createReq("scr", 1, false));

        // 断言：创建响应、入库、列表三处的链接均为应用内路径
        String url = "/report/aj/share-link/" + resp.getCode();
        assertEquals(url, resp.getUrl()); // 创建响应
        assertEquals(url, shareMapper.selectByCode(resp.getCode()).getUrl()); // 入库
        AjSharePageReqVO pageReqVO = new AjSharePageReqVO();
        pageReqVO.setCode(resp.getCode());
        AjShareDO listed = shareService.getSharePage(pageReqVO).getList().get(0);
        assertEquals(url, BeanUtils.toBean(listed, AjShareRespVO.class).getUrl()); // 列表（同 Controller 的转换）
    }

    @Test
    public void testCreateReqVO_validation() {
        // 调用，并断言：编码非空且不超过 50 位，有效天数必填
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertTrue(validator.validate(createReq("scr", 1, false)).isEmpty());
        assertFalse(validator.validate(createReq(StrUtil.repeat('a', 51), 1, false)).isEmpty());
        assertFalse(validator.validate(createReq("", 1, false)).isEmpty());
        AjShareCreateReqVO noType = createReq("scr", 1, false);
        noType.setValidDays(null);
        assertFalse(validator.validate(noType).isEmpty());
        // 调用，并断言：自定义分享码可不填；填写时为 4 ~ 10 位字母或数字（password 列 varchar(10)）
        for (String password : new String[]{null, "", "abcd", "AB12cd34Ef"}) {
            AjShareCreateReqVO reqVO = createReq("scr", 1, true);
            reqVO.setPassword(password);
            assertTrue(validator.validate(reqVO).isEmpty(), password);
        }
        for (String password : new String[]{" ", "abc", "abcdefghijk", "ab cd", "ab-cd", "分享码12"}) {
            AjShareCreateReqVO reqVO = createReq("scr", 1, true);
            reqVO.setPassword(password);
            assertFalse(validator.validate(reqVO).isEmpty(), password);
        }
        // 口令不进日志
        AjShareCreateReqVO secret = createReq("scr", 1, true);
        secret.setPassword("s3cret");
        assertFalse(secret.toString().contains("s3cret"));
    }

    @Test
    public void testGetSharePage() {
        // mock 数据：四条分享，其中一条有效期改为 30 天，一条已删除
        insertShare(shareMapper, "code1", "sales_a", "abcd", LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "code2", "sales_b", null, LocalDateTime.now().plusDays(1), "seed2");
        AjShareDO other = insertShare(shareMapper, "code3", "other", null, LocalDateTime.now().plusDays(1), "seed3");
        shareMapper.updateById(new AjShareDO().setId(other.getId()).setValidDays(30));
        // 已删除的分享不出现在列表里
        AjShareDO deleted = insertShare(shareMapper, "code4", "sales_c", null, LocalDateTime.now().plusDays(1), "seed4");
        shareMapper.deleteById(deleted.getId());

        // 调用，并断言：按各条件查询（分享编码等值，报表编码、名称模糊，有效期类型等值）
        AjSharePageReqVO reqVO = new AjSharePageReqVO();
        reqVO.setCode("code1");
        PageResult<AjShareDO> page = shareService.getSharePage(reqVO); // 分享编码等值
        assertEquals(1, page.getTotal());
        reqVO.setCode("code"); // 不是模糊
        assertEquals(0, shareService.getSharePage(reqVO).getTotal());

        reqVO = new AjSharePageReqVO();
        reqVO.setReportCode("sales"); // 报表编码模糊
        assertEquals(2, shareService.getSharePage(reqVO).getTotal());
        reqVO = new AjSharePageReqVO();
        reqVO.setReportName("名称-oth"); // 报表名称模糊
        assertEquals(1, shareService.getSharePage(reqVO).getTotal());
        reqVO = new AjSharePageReqVO();
        reqVO.setValidDays(30); // 有效期类型等值
        assertEquals(1, shareService.getSharePage(reqVO).getTotal());
        assertEquals("code3", shareService.getSharePage(reqVO).getList().get(0).getCode());
    }

    @Test
    public void testGetSharePage_orderByCreateTime() {
        // mock 数据：四条分享并设置不同的创建时间（后两条相同）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AjShareDO oldest = insertShare(shareMapper, "code1", "scr", null, now.plusDays(1), "seed");
        AjShareDO middle = insertShare(shareMapper, "code2", "scr", null, now.plusDays(1), "seed");
        AjShareDO sameA = insertShare(shareMapper, "code3", "scr", null, now.plusDays(1), "seed");
        AjShareDO sameB = insertShare(shareMapper, "code4", "scr", null, now.plusDays(1), "seed");
        setCreateTime(oldest.getId(), now.minusDays(3));
        setCreateTime(middle.getId(), now.minusDays(2));
        setCreateTime(sameA.getId(), now.minusDays(1));
        setCreateTime(sameB.getId(), now.minusDays(1));
        // 调用，并断言：列表按创建时间倒序，相同时按编号倒序
        List<String> expected = Arrays.asList("code4", "code3", "code2", "code1"); // 创建时间倒序，相同时编号倒序
        assertEquals(expected, getSharePageCodes());

        // 延期（更新时间变化）不会把分享顶到前面
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(oldest.getId());
        reqVO.setValidDays(1);
        shareService.delayShare(reqVO);
        assertEquals(expected, getSharePageCodes());
    }

    @Test
    public void testDelayShare_extendsAndKeepsSeed() {
        // mock 数据：一条分享，原过期时间为 2 天后，有效天数 7
        LocalDateTime oldTime = LocalDateTime.now().plusDays(2).withNano(0);
        AjShareDO share = insertShare(shareMapper, "code1", "scr", "abcd", oldTime, "old-seed");
        // 准备参数：延期 1 天
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(share.getId());
        reqVO.setValidDays(1);

        // 调用
        shareService.delayShare(reqVO);

        // 断言：在原过期时间上顺延，令牌种子、分享码等不变
        AjShareDO updated = shareMapper.selectById(share.getId());
        assertEquals(oldTime.plusDays(1), updated.getExpireTime()); // 在原过期时间上顺延
        assertEquals(7, updated.getValidDays()); // 同源只改过期时间，创建时选的有效天数不变
        assertEquals("old-seed", updated.getTokenSeed()); // 令牌种子不变，已签发的访问令牌继续可用
        assertEquals("abcd", updated.getPassword()); // 分享码不变
        assertEquals(SCREEN, updated.getReportType()); // 报表类型不变
        assertEquals("code1", updated.getCode());

        // 延期为 0：永久，有效天数同步为 0，列表不会显示成 N 天
        reqVO.setValidDays(0);
        shareService.delayShare(reqVO);
        updated = shareMapper.selectById(share.getId());
        assertEquals(LocalDateTime.of(2099, 1, 1, 0, 0, 0), updated.getExpireTime());
        assertEquals(0, updated.getValidDays());
        assertEquals("old-seed", updated.getTokenSeed());
    }

    @Test
    public void testDelayShare_permanentStaysPermanent() {
        // 已经永久的分享再延期 N 天仍是 2099-01-01，不顺延成 2099 年之后（源会顺延）
        // mock 数据：永久有效（2099-01-01）的分享
        LocalDateTime permanent = LocalDateTime.of(2099, 1, 1, 0, 0, 0);
        AjShareDO share = insertShare(shareMapper, "code1", "scr", null, permanent, "seed");
        shareMapper.updateById(new AjShareDO().setId(share.getId()).setValidDays(0));
        // 准备参数：延期 30 天
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(share.getId());
        reqVO.setValidDays(30);

        // 调用
        shareService.delayShare(reqVO);

        // 断言：过期时间仍为 2099-01-01，有效天数仍为 0，令牌种子不变
        AjShareDO updated = shareMapper.selectById(share.getId());
        assertEquals(permanent, updated.getExpireTime());
        assertEquals(0, updated.getValidDays());
        assertEquals("seed", updated.getTokenSeed());
    }

    @Test
    public void testDelayShare_expiredShareExtendsFromOldTime() {
        // 照源：在原过期时间上顺延，已过期的分享顺延后也可能仍然过期
        // mock 数据：已过期 10 天的分享
        LocalDateTime oldTime = LocalDateTime.now().minusDays(10).withNano(0);
        AjShareDO share = insertShare(shareMapper, "code1", "scr", null, oldTime, "seed");
        // 准备参数：延期 1 天
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(share.getId());
        reqVO.setValidDays(1);

        // 调用
        shareService.delayShare(reqVO);

        // 断言：在原过期时间上顺延，有效天数不变
        AjShareDO updated = shareMapper.selectById(share.getId());
        assertEquals(oldTime.plusDays(1), updated.getExpireTime());
        assertEquals(7, updated.getValidDays());
    }

    @Test
    public void testDelayShare_invalid() {
        // 准备参数：不存在的分享编号
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(9999L);
        reqVO.setValidDays(7);
        // 调用，并断言异常：分享不存在
        assertServiceException(() -> shareService.delayShare(reqVO), AJ_SHARE_NOT_EXISTS);
        // mock 数据：一条分享
        AjShareDO share = insertShare(shareMapper, "code1", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        // 准备参数：有效天数为负数、超出上限，由请求 VO 校验
        reqVO.setId(share.getId());
        reqVO.setValidDays(-5);
        assertFalse(Validation.buildDefaultValidatorFactory().getValidator().validate(reqVO).isEmpty()); // 有效天数由 VO 校验
        reqVO.setValidDays(3651);
        assertFalse(Validation.buildDefaultValidatorFactory().getValidator().validate(reqVO).isEmpty());
        // 已删除（撤销）的分享不能延期，不会被“复活”
        shareService.deleteShare(share.getId());
        reqVO.setValidDays(7);
        assertServiceException(() -> shareService.delayShare(reqVO), AJ_SHARE_NOT_EXISTS);
        // 调用，并断言异常：编号为空同样视为不存在
        reqVO.setId(null);
        assertServiceException(() -> shareService.delayShare(reqVO), AJ_SHARE_NOT_EXISTS);
    }

    @Test
    public void testDelayShare_concurrent_allApplied() throws Exception {
        // 并发延期：锁定分享行后依次在上一次的结果上顺延，不会丢失，也不会因版本号冲突报错
        // mock 数据：一条分享
        LocalDateTime oldTime = LocalDateTime.now().plusDays(1).withNano(0);
        AjShareDO share = insertShare(shareMapper, "code1", "scr", null, oldTime, "seed");
        // 调用：4 个线程同时各延期 1 天
        int threads = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
                    reqVO.setId(share.getId());
                    reqVO.setValidDays(1);
                    shareService.delayShare(reqVO);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        // 断言：四次延期全部生效
        assertEquals(oldTime.plusDays(threads), shareMapper.selectById(share.getId()).getExpireTime());
    }

    @Test
    public void testDeleteShare() {
        // mock 数据
        AjShareDO share = insertShare(shareMapper, "code1", "scr", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用
        shareService.deleteShare(share.getId());

        // 断言
        // 逻辑删除：查不到，但行仍在
        assertNull(shareMapper.selectById(share.getId()));
        assertNull(shareMapper.selectByCode("code1"));
        assertEquals(1, countShareRows("code1", true));
        // 调用，并断言异常：重复删除、空编号均报分享不存在
        assertServiceException(() -> shareService.deleteShare(share.getId()), AJ_SHARE_NOT_EXISTS);
        assertServiceException(() -> shareService.deleteShare(null), AJ_SHARE_NOT_EXISTS);
    }

    @Test
    public void testDeleteShareList() {
        // mock 数据：三条分享，code3 保留
        AjShareDO s1 = insertShare(shareMapper, "code1", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        AjShareDO s2 = insertShare(shareMapper, "code2", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        AjShareDO keep = insertShare(shareMapper, "code3", "scr", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用：批量删除前两条
        shareService.deleteShareList(Arrays.asList(s1.getId(), s2.getId()));

        // 断言：前两条被删除，保留的不受影响
        assertNull(shareMapper.selectById(s1.getId()));
        assertNull(shareMapper.selectById(s2.getId()));
        assertNotNull(shareMapper.selectById(keep.getId()));
    }

    private void setCreateTime(Long id, LocalDateTime createTime) {
        new JdbcTemplate(dataSource).update("update \"report_aj_share\" set \"create_time\" = ? where \"id\" = ?",
                createTime, id);
    }

    private List<String> getSharePageCodes() {
        List<String> codes = new ArrayList<>();
        for (AjShareDO share : shareService.getSharePage(new AjSharePageReqVO()).getList()) {
            codes.add(share.getCode());
        }
        return codes;
    }

    private static final String SCREEN = "screen";
    private static final String EXCEL = "excel";
    private static final String WORD = "word";

    private static AjReportDO insertReport(AjReportMapper mapper, String code, String type) {
        AjReportDO report = new AjReportDO().setName("名称-" + code).setCode(code).setType(type)
                .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L);
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        mapper.insert(report);
        return report;
    }

    private static AjShareDO insertShare(AjShareMapper mapper, String shareCode, String reportCode, String password,
                                         LocalDateTime validTime, String seed) {
        AjShareDO share = new AjShareDO().setCode(shareCode).setValidDays(7).setExpireTime(validTime)
                .setTokenSeed(seed).setUrl("/report/aj/share-link/" + shareCode).setPassword(password)
                .setReportCode(reportCode).setReportType(SCREEN).setReportName("名称-" + reportCode);
        mapper.insert(share);
        return share;
    }

}
