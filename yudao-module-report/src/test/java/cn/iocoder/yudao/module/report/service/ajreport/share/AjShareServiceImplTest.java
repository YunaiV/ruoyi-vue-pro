package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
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
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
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
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_PRINT_SHARE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * {@link AjShareServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({AjShareServiceImpl.class, AjReportServiceImpl.class})
public class AjShareServiceImplTest extends BaseDbUnitTest {

    /**
     * 分享链接的应用内路径前缀
     */
    private static final String PREFIX = "/report/aj/share-link/";

    @Resource
    private AjShareServiceImpl shareService;
    @Resource
    private AjShareMapper shareMapper;
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private DataSource dataSource;

    // 报表 Service 依赖的系统模块接口、权限判断都是 Mock（后台默认没有任何分享权限，用例按需显式授予）
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;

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
        SecurityContextHolder.clearContext();
    }

    private void loginAs(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(1L), new MockHttpServletRequest());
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

    // 分享编码唯一：查重（含已删除）+ 唯一索引兜底，冲突时重新生成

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

        // 调用
        // 撤销的分享编码不会分配给新分享：旧链接不会被“复活”
        String code = shareService.createShare(createReq("scr", 1, false)).getCode();
        // 断言
        assertEquals("fresh002", code);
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
                    if ("selectCountByCodeIncludeDeleted".equals(method.getName())) {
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
        // 断言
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

        // 调用
        AjShareCreateRespVO other = shareService.createShare(reqVO);
        // 断言：自定义口令相同的两次分享，分享编码各不相同
        assertNotEquals(resp.getCode(), other.getCode());
        assertEquals("Ab12xY9", other.getPassword());

        // 准备参数：自定义口令为空白
        reqVO.setPassword("");

        // 调用
        AjShareCreateRespVO blankPassword = shareService.createShare(reqVO);
        // 断言：随机生成 4 位
        assertTrue(blankPassword.getPassword().matches("[0-9a-z]{4}"));

        // 准备参数
        AjShareCreateReqVO disabled = createReq("scr", 1, false);
        disabled.setPassword("abcd1234");

        // 调用：没开启分享码时忽略自定义口令
        AjShareCreateRespVO noPassword = shareService.createShare(disabled);
        // 断言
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
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(false);

        // 调用
        AjShareCreateRespVO screenShare = shareService.createShare(createReq("scr", 1, false));
        // 断言：能分享大屏
        assertNotNull(screenShare);

        // 调用，并断言异常：分享 Excel 无权限
        assertServiceException(() -> shareService.createShare(createReq("xls", 1, false)), AJ_SHARE_NO_PERMISSION);

        // mock 方法：改为只授予文档分享权限（能分享 Excel，不能分享大屏）
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);

        // 调用
        AjShareCreateRespVO excelShare = shareService.createShare(createReq("xls", 1, false));
        // 断言：能分享 Excel
        assertNotNull(excelShare);

        // 调用，并断言异常：分享大屏无权限
        assertServiceException(() -> shareService.createShare(createReq("scr", 1, false)), AJ_SHARE_NO_PERMISSION);
        // 断言：共创建 2 条分享
        assertEquals(2, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_documentPermission_sharedByExcelWordPdf() {
        // mock 数据：Excel、Word、PDF 报表；mock 方法：只授予大屏、打印的分享权限
        insertReport(reportMapper, "xls", EXCEL);
        insertReport(reportMapper, "doc", WORD);
        insertReport(reportMapper, "pdf", PDF);
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_PRINT_SHARE)).thenReturn(true);

        // 调用，并断言异常：文档域只认文档的分享权限，不按大屏、打印的权限放行，也不落库
        for (String code : new String[]{"xls", "doc", "pdf"}) {
            assertServiceException(() -> shareService.createShare(createReq(code, 1, false)), AJ_SHARE_NO_PERMISSION);
        }
        // 断言
        assertEquals(0, shareMapper.selectCount());

        // mock 方法：改为只授予文档分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_PRINT_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);

        // 调用：三种文档都能分享，分享记录的类型取自报表目录
        String reportType = shareMapper.selectByCode(shareService.createShare(createReq("xls", 1, false)).getCode()).getReportType();
        String reportType2 = shareMapper.selectByCode(shareService.createShare(createReq("doc", 1, false)).getCode()).getReportType();
        String reportType3 = shareMapper.selectByCode(shareService.createShare(createReq("pdf", 1, false)).getCode()).getReportType();
        // 断言
        assertEquals(EXCEL, reportType);
        assertEquals(WORD, reportType2);
        assertEquals(PDF, reportType3);
    }

    @Test
    public void testCreateShare_print_canBeSharedWithPrintPermission() {
        // mock 数据：打印模板
        insertReport(reportMapper, "tpl", PRINT);

        // mock 方法：只授予大屏、文档的分享权限（打印模板不认它们）
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);

        // 调用，并断言异常：没有打印分享权限
        assertServiceException(() -> shareService.createShare(createReq("tpl", 1, false)), AJ_SHARE_NO_PERMISSION);
        // 断言
        assertEquals(0, shareMapper.selectCount());

        // mock 方法：授予打印分享权限
        when(securityFrameworkService.hasPermission(AJ_PRINT_SHARE)).thenReturn(true);

        // 调用：打印模板现在可以分享
        AjShareCreateRespVO resp = shareService.createShare(createReq("tpl", 7, true));
        // 断言：分享记录的类型取自目录，是 print
        AjShareDO share = shareMapper.selectByCode(resp.getCode());
        assertEquals(PRINT, share.getReportType());
        assertEquals("tpl", share.getReportCode());
        assertEquals("名称-tpl", share.getReportName());
        assertEquals(resp.getPassword(), share.getPassword());

        // 反过来：只有打印分享权限不能分享大屏、Excel
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(false);
        insertReport(reportMapper, "scr", SCREEN);
        insertReport(reportMapper, "xls", EXCEL);
        assertServiceException(() -> shareService.createShare(createReq("scr", 1, false)), AJ_SHARE_NO_PERMISSION);
        assertServiceException(() -> shareService.createShare(createReq("xls", 1, false)), AJ_SHARE_NO_PERMISSION);
        assertEquals(1, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_fiveTypes_ownPermission() {
        String[] permissions = {AJ_DASHBOARD_SHARE, AJ_DOCUMENT_SHARE, AJ_PRINT_SHARE};
        String[][] cases = {{SCREEN, AJ_DASHBOARD_SHARE}, {EXCEL, AJ_DOCUMENT_SHARE}, {WORD, AJ_DOCUMENT_SHARE},
                {PDF, AJ_DOCUMENT_SHARE}, {PRINT, AJ_PRINT_SHARE}};
        for (String[] each : cases) {
            String type = each[0];
            insertReport(reportMapper, "r_" + type, type);

            // 只授予本功能域的分享权限：能创建，分享记录的类型取自报表
            for (String permission : permissions) {
                when(securityFrameworkService.hasPermission(permission)).thenReturn(permission.equals(each[1]));
            }
            AjShareCreateRespVO resp = shareService.createShare(createReq("r_" + type, 1, false));
            assertEquals(type, shareMapper.selectByCode(resp.getCode()).getReportType());

            // 只授予别的功能域的分享权限：无权限
            for (String permission : permissions) {
                when(securityFrameworkService.hasPermission(permission)).thenReturn(!permission.equals(each[1]));
            }
            assertServiceException(() -> shareService.createShare(createReq("r_" + type, 1, false)), AJ_SHARE_NO_PERMISSION);
        }
        assertEquals(5L, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_reportNotExists() {
        // 调用，并断言异常：报表不存在
        assertServiceException(() -> shareService.createShare(createReq("none", 1, false)), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testCreateShare_reportDeleted_notExists() {
        // mock 数据：报表已经通过 Service 删除（或被直接逻辑删除）；mock 方法：授予全部分享权限
        grantAllSharePermissions();
        AjReportDO deleted = insertReport(reportMapper, "gone", SCREEN);
        reportService.deleteReport(deleted.getId(), ALL_TYPES);
        AjReportDO rawDeleted = insertReport(reportMapper, "gone2", EXCEL);
        reportMapper.deleteById(rawDeleted.getId());

        // 调用，并断言异常：已删除的报表按不存在处理，不会落下分享
        assertServiceException(() -> shareService.createShare(createReq("gone", 1, false)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> shareService.createShare(createReq("gone2", 1, false)), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_notInViewScope_denied() {
        // mock 数据：只指定用户 100 可见的报表（创建人 100）；mock 方法：授予全部分享权限；用户 2 登录
        grantAllSharePermissions();
        insertScopedReport("scoped", SCREEN, "100", Collections.singletonList(100L));
        loginAs(2L);

        // 调用，并断言异常：有分享权限，但不在报表的可见范围内
        assertServiceException(() -> shareService.createShare(createReq("scoped", 1, false)), AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(0, shareMapper.selectCount());

        // 可见范围内的人（指定用户、创建人）可以分享
        loginAs(100L);
        assertNotNull(shareService.createShare(createReq("scoped", 1, false)));
        insertScopedReport("scoped2", SCREEN, "100", Arrays.asList(100L, 2L));
        loginAs(2L);
        assertNotNull(shareService.createShare(createReq("scoped2", 1, false)));
        assertEquals(2, shareMapper.selectCount());
    }

    @Test
    public void testCreateShare_printIgnoresViewScope() {
        // mock 数据：打印模板不启用可见范围，即使行上存了指定范围；mock 方法：授予全部分享权限；用户 2 登录
        grantAllSharePermissions();
        insertScopedReport("tpl", PRINT, "100", Collections.singletonList(100L));
        loginAs(2L);

        // 调用：可以分享
        AjShareCreateRespVO result = shareService.createShare(createReq("tpl", 1, false));
        // 断言
        assertNotNull(result);
    }

    @Test
    public void testCreateShare_validTime() {
        // mock 数据
        insertReport(reportMapper, "scr", SCREEN);
        // mock 方法：授予大屏分享权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);

        // 调用
        // 类型 0：永久有效，2099-01-01
        AjShareCreateRespVO forever = shareService.createShare(createReq("scr", 0, false));
        // 断言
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

        // 调用，并断言异常：创建请求里没有链接前缀字段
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
        // 编码非空且不超过 50 位，有效天数必填
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertTrue(validator.validate(createReq("scr", 1, false)).isEmpty());
        assertFalse(validator.validate(createReq(StrUtil.repeat('a', 51), 1, false)).isEmpty());
        assertFalse(validator.validate(createReq("", 1, false)).isEmpty());
        AjShareCreateReqVO noType = createReq("scr", 1, false);
        noType.setValidDays(null);
        assertFalse(validator.validate(noType).isEmpty());
        // 自定义分享码可不填；填写时为 4 ~ 10 位字母或数字（password 列 varchar(10)）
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

        // 准备参数：按各条件查询（分享编码等值，报表编码、名称模糊，有效期类型等值）
        AjSharePageReqVO byCode = new AjSharePageReqVO();
        byCode.setCode("code1");
        AjSharePageReqVO byCodePrefix = new AjSharePageReqVO();
        byCodePrefix.setCode("code"); // 不是模糊
        AjSharePageReqVO byReportCode = new AjSharePageReqVO();
        byReportCode.setReportCode("sales"); // 报表编码模糊
        AjSharePageReqVO byReportName = new AjSharePageReqVO();
        byReportName.setReportName("名称-oth"); // 报表名称模糊
        AjSharePageReqVO byValidDays = new AjSharePageReqVO();
        byValidDays.setValidDays(30); // 有效期类型等值

        // 调用
        PageResult<AjShareDO> codePage = shareService.getSharePage(byCode);
        PageResult<AjShareDO> codePrefixPage = shareService.getSharePage(byCodePrefix);
        PageResult<AjShareDO> reportCodePage = shareService.getSharePage(byReportCode);
        PageResult<AjShareDO> reportNamePage = shareService.getSharePage(byReportName);
        PageResult<AjShareDO> validDaysPage = shareService.getSharePage(byValidDays);
        // 断言
        assertEquals(1, codePage.getTotal());
        assertEquals(1, codePage.getList().size());
        assertEquals("code1", codePage.getList().get(0).getCode());
        assertEquals(0, codePrefixPage.getTotal());
        assertEquals(2, reportCodePage.getTotal());
        assertEquals(2, reportCodePage.getList().size());
        assertEquals(new HashSet<>(Arrays.asList("code1", "code2")),
                convertSet(reportCodePage.getList(), AjShareDO::getCode));
        assertEquals(1, reportNamePage.getTotal());
        assertEquals(1, reportNamePage.getList().size());
        assertEquals("code3", reportNamePage.getList().get(0).getCode());
        assertEquals(1, validDaysPage.getTotal());
        assertEquals("code3", validDaysPage.getList().get(0).getCode());
    }

    @Test
    public void testGetSharePage_orderByCreateTime() {
        // mock 数据：报表，以及四条分享并设置不同的创建时间（后两条相同）
        insertReport(reportMapper, "scr", SCREEN);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AjShareDO oldest = insertShare(shareMapper, "code1", "scr", null, now.plusDays(1), "seed");
        AjShareDO middle = insertShare(shareMapper, "code2", "scr", null, now.plusDays(1), "seed");
        AjShareDO sameA = insertShare(shareMapper, "code3", "scr", null, now.plusDays(1), "seed");
        AjShareDO sameB = insertShare(shareMapper, "code4", "scr", null, now.plusDays(1), "seed");
        setCreateTime(oldest.getId(), now.minusDays(3));
        setCreateTime(middle.getId(), now.minusDays(2));
        setCreateTime(sameA.getId(), now.minusDays(1));
        setCreateTime(sameB.getId(), now.minusDays(1));

        // 准备参数：期望创建时间倒序，相同时编号倒序
        List<String> expected = Arrays.asList("code4", "code3", "code2", "code1");

        // 调用
        List<String> codes = getSharePageCodes();
        // 断言
        assertEquals(expected, codes);

        // 调用：延期（更新时间变化）
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(oldest.getId());
        reqVO.setValidDays(1);
        shareService.delayShare(reqVO);
        // 断言：不会把分享顶到前面
        assertEquals(expected, getSharePageCodes());
    }

    @Test
    public void testDelayShare_extendsAndKeepsSeed() {
        // mock 数据：报表和一条分享，原过期时间为 2 天后，有效天数 7
        insertReport(reportMapper, "scr", SCREEN);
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
        // mock 数据：报表和永久有效（2099-01-01）的分享
        insertReport(reportMapper, "scr", SCREEN);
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
        // mock 数据：报表和已过期 10 天的分享
        insertReport(reportMapper, "scr", SCREEN);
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

        // mock 数据：报表和一条分享
        insertReport(reportMapper, "scr", SCREEN);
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

        // 调用，并断言异常
        assertServiceException(() -> shareService.delayShare(reqVO), AJ_SHARE_NOT_EXISTS);

        // 调用，并断言异常：编号为空同样视为不存在
        reqVO.setId(null);
        assertServiceException(() -> shareService.delayShare(reqVO), AJ_SHARE_NOT_EXISTS);
    }

    @Test
    public void testDelayShare_concurrent_allApplied() throws Exception {
        // 并发延期：锁定分享行后依次在上一次的结果上顺延，不会丢失，也不会因版本号冲突报错
        // mock 数据：报表和一条分享
        insertReport(reportMapper, "scr", SCREEN);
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
    public void testDelayShare_reportNotExists_shareNotExists() {
        // mock 数据：分享对应的报表不存在（从没有过）
        AjShareDO orphan = insertShare(shareMapper, "orphan", "ghost", null, LocalDateTime.now().plusDays(1).withNano(0), "seed");
        // mock 数据：报表被直接逻辑删除，分享记录还在（没有走报表 Service 的连带撤销）
        AjReportDO raw = insertReport(reportMapper, "raw", SCREEN);
        AjShareDO rawShare = insertShare(shareMapper, "rawshare", "raw", null, LocalDateTime.now().plusDays(1).withNano(0), "seed");
        reportMapper.deleteById(raw.getId());
        // mock 数据：通过报表 Service 删除：分享一并撤销
        AjReportDO viaService = insertReport(reportMapper, "svc", SCREEN);
        AjShareDO svcShare = insertShare(shareMapper, "svcshare", "svc", null, LocalDateTime.now().plusDays(1).withNano(0), "seed");
        reportService.deleteReport(viaService.getId(), ALL_TYPES);

        // 调用，并断言异常：报表不存在、已删除，统一按「分享不存在」处理；不改分享的过期时间
        for (AjShareDO share : Arrays.asList(orphan, rawShare, svcShare)) {
            AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
            reqVO.setId(share.getId());
            reqVO.setValidDays(7);
            assertServiceException(() -> shareService.delayShare(reqVO), AJ_SHARE_NOT_EXISTS);
        }
        // 断言
        assertEquals(orphan.getExpireTime().withNano(0), shareMapper.selectById(orphan.getId()).getExpireTime().withNano(0));
        assertEquals(rawShare.getExpireTime().withNano(0), shareMapper.selectById(rawShare.getId()).getExpireTime().withNano(0));
    }

    @Test
    public void testDelayShare_notInViewScope_denied() {
        // mock 数据：只指定用户 100 可见的报表（创建人 100）及其分享；用户 2 登录
        insertScopedReport("scoped", SCREEN, "100", Collections.singletonList(100L));
        LocalDateTime oldTime = LocalDateTime.now().plusDays(2).withNano(0);
        AjShareDO share = insertShare(shareMapper, "code1", "scoped", null, oldTime, "seed");
        AjShareDelayReqVO reqVO = new AjShareDelayReqVO();
        reqVO.setId(share.getId());
        reqVO.setValidDays(1);
        loginAs(2L);

        // 调用，并断言异常：不在可见范围内，不能延期；过期时间没变
        assertServiceException(() -> shareService.delayShare(reqVO), AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(oldTime, shareMapper.selectById(share.getId()).getExpireTime());

        // 创建人可以延期
        loginAs(100L);
        shareService.delayShare(reqVO);
        assertEquals(oldTime.plusDays(1), shareMapper.selectById(share.getId()).getExpireTime());
        // 指定的用户可以延期
        insertScopedReport("scoped2", SCREEN, "100", Arrays.asList(100L, 2L));
        AjShareDO share2 = insertShare(shareMapper, "code2", "scoped2", null, oldTime, "seed");
        reqVO.setId(share2.getId());
        loginAs(2L);
        shareService.delayShare(reqVO);
        assertEquals(oldTime.plusDays(1), shareMapper.selectById(share2.getId()).getExpireTime());
    }

    @Test
    public void testDeleteShareListByReportCode() {
        // mock 数据：报表 a 有两条分享，报表 b 有一条；a 下另有一条已撤销的分享
        insertShare(shareMapper, "a1", "a", null, LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "a2", "a", "abcd", LocalDateTime.now().plusDays(1), "seed2");
        AjShareDO revoked = insertShare(shareMapper, "a3", "a", null, LocalDateTime.now().plusDays(1), "seed3");
        shareMapper.deleteById(revoked.getId());
        insertShare(shareMapper, "b1", "b", null, LocalDateTime.now().plusDays(1), "seed4");

        // 调用
        shareService.deleteShareListByReportCode("a");
        // 断言：a 的分享全部逻辑删除（行仍在，令牌种子不变），b 的不受影响
        assertNull(shareMapper.selectByCode("a1"));
        assertNull(shareMapper.selectByCode("a2"));
        assertEquals(3, countShareRowsByReport("a", true));
        assertEquals(0, countShareRowsByReport("a", false));
        assertNotNull(shareMapper.selectByCode("b1"));
        assertEquals(1, countShareRowsByReport("b", false));

        // 调用：没有分享的编码、不存在的编码、重复撤销都不报错
        shareService.deleteShareListByReportCode("none");
        shareService.deleteShareListByReportCode("a");
        assertEquals(3, countShareRowsByReport("a", true));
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

        // 调用：批量删除前两条；SpringUtil 是进程内共享的静态入口，会取到别的测试上下文的 Bean，所以按类型取自身代理时固定返回本上下文的
        try (MockedStatic<SpringUtil> springUtil = mockStatic(SpringUtil.class)) {
            springUtil.when(() -> SpringUtil.getBean(AjShareService.class)).thenReturn(shareService);
            shareService.deleteShareList(Arrays.asList(s1.getId(), s2.getId()));
        }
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

    /**
     * 授予大屏、文档、打印三个功能域的分享权限
     */
    private void grantAllSharePermissions() {
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_PRINT_SHARE)).thenReturn(true);
    }

    /**
     * 按报表编码统计分享行数，绕过逻辑删除过滤
     */
    private int countShareRowsByReport(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_share\""
                + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 插入可见范围为「指定用户」的报表：creator 是创建人的用户编号字符串
     */
    private AjReportDO insertScopedReport(String code, String type, String creator, List<Long> viewUserIds) {
        AjReportDO report = new AjReportDO().setName("名称-" + code).setCode(code).setType(type)
                .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L)
                .setViewScope(AjReportViewScopeEnum.ASSIGN.getScope()).setViewUserIds(viewUserIds)
                .setViewRoleIds(Collections.<Long>emptyList());
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        report.setCreator(creator);
        reportMapper.insert(report);
        return report;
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
     * 报表类型：PDF
     */
    private static final String PDF = "pdf";
    /**
     * 报表类型：打印
     */
    private static final String PRINT = "print";
    /**
     * 全部报表类型
     */
    private static final List<String> ALL_TYPES = Arrays.asList(SCREEN, EXCEL, WORD, PDF, PRINT);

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
