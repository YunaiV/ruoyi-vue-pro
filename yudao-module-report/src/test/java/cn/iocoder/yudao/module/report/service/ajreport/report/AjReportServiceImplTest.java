package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImplTest;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum.DOCUMENT_TYPES;
import static cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum.PRINT_TYPES;
import static cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum.SCREEN_TYPES;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link AjReportServiceImpl} 的单元测试类
 *
 * 报表、打印模板的基本信息与设计内容在同一行：复制、删除只动这一行；删除报表在同一事务里撤销它的分享。
 * 可见范围的规则见 {@link AjReportAccessScopeTest}，列表与元数据不读设计内容、跨租户、数据集登记的往返见 {@link TenantPageTest}
 *
 * @author 芋道源码
 */
@Import({AjReportServiceImpl.class, AjShareServiceImpl.class})
public class AjReportServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjShareMapper shareMapper;
    @Resource
    private DataSource dataSource;

    // 本类只关心报表自己；系统模块的接口、权限判断都是 Mock（后台默认无设计权限，需要时显式 mock）
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;

    /**
     * Spring 代理背后的实现对象：替换 Mapper、分享 Service 来制造并发、失败的场景，用例结束后还原
     */
    private AjReportServiceImpl target;
    private Object originalMapper;
    private Object originalShareService;

    @BeforeEach
    public void setUp() {
        target = AopTestUtils.getUltimateTargetObject(reportService);
        originalMapper = ReflectionTestUtils.getField(target, "reportMapper");
        originalShareService = ReflectionTestUtils.getField(target, "shareService");
    }

    @AfterEach
    public void tearDown() {
        ReflectionTestUtils.setField(target, "reportMapper", originalMapper);
        ReflectionTestUtils.setField(target, "shareService", originalShareService);
        SecurityContextHolder.clearContext();
    }

    private static AjReportSaveReqVO newSaveReq(String code, String type) {
        AjReportSaveReqVO reqVO = new AjReportSaveReqVO();
        reqVO.setName("销售大屏");
        reqVO.setCode(code);
        reqVO.setType(type);
        reqVO.setGroupName("销售");
        reqVO.setDescription("desc");
        reqVO.setAuthor("张三");
        reqVO.setPicUrl("http://file/a.png");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static AjReportCopyReqVO newCopyReq(Long id, String code) {
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(id);
        reqVO.setName("副本-" + code);
        reqVO.setCode(code);
        return reqVO;
    }

    private static AjReportSaveReqVO newUpdateReq(Long id, String code, String type, Integer version) {
        AjReportSaveReqVO reqVO = newSaveReq(code, type);
        reqVO.setId(id);
        reqVO.setVersion(version);
        return reqVO;
    }

    private void loginAs(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(1L), new MockHttpServletRequest());
    }

    /**
     * 按编码统计报表行数，绕过逻辑删除过滤
     */
    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 按报表编码统计分享行数，绕过逻辑删除过滤
     */
    private int countShareRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_share\""
                + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 带完整内容读一行（元数据查询不读 content）
     */
    private AjReportDO selectFull(Long id) {
        return reportMapper.selectWithContentById(id, ALL_TYPES);
    }

    /**
     * 把 Service 里的 Mapper 换成代理：handler 里用 {@link #invokeReal} 转调真实 Mapper
     */
    private void replaceMapper(InvocationHandler handler) {
        ReflectionTestUtils.setField(target, "reportMapper",
                Proxy.newProxyInstance(AjReportMapper.class.getClassLoader(), new Class[]{AjReportMapper.class}, handler));
    }

    private Object invokeReal(Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(reportMapper, args);
        } catch (InvocationTargetException ex) {
            throw ex.getTargetException();
        }
    }

    @Test
    public void testCreateReport_success() {
        // 调用
        Long id = reportService.createReport(newSaveReq("sales", SCREEN), SCREEN_TYPES);
        // 断言：字段正确落库；刚创建没有设计内容，版本 0，下载次数 0，可见范围默认全部
        AjReportDO report = selectFull(id);
        assertEquals("sales", report.getCode());
        assertEquals("销售大屏", report.getName());
        assertEquals(SCREEN, report.getType());
        assertEquals("http://file/a.png", report.getPicUrl());
        assertEquals(0, report.getVersion());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), report.getStatus());
        assertFalse(report.getDeleted());
        assertEquals(0L, report.getDownloadCount());
        assertNull(report.getContent());
        assertEquals(AjReportViewScopeEnum.ALL.getScope(), report.getViewScope());
        assertNotNull(report.getCreateTime());
    }

    @Test
    public void testCreateReport_keepDisabledStatus() {
        // 准备参数：状态为关闭
        AjReportSaveReqVO reqVO = newSaveReq("sales", SCREEN);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        Long id = reportService.createReport(reqVO, SCREEN_TYPES);
        // 断言：保持请求中的关闭状态
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), reportMapper.selectMetaById(id, ALL_TYPES).getStatus());
    }

    @Test
    public void testCreateReport_typeNotSupported() {
        // 调用，并断言异常：类型不在本功能域的类型里（文档域不能建大屏、打印，打印域不能建 Excel）
        assertServiceException(() -> reportService.createReport(newSaveReq("a", SCREEN), DOCUMENT_TYPES),
                AJ_REPORT_TYPE_NOT_SUPPORTED, SCREEN);
        assertServiceException(() -> reportService.createReport(newSaveReq("a", PRINT), DOCUMENT_TYPES),
                AJ_REPORT_TYPE_NOT_SUPPORTED, PRINT);
        assertServiceException(() -> reportService.createReport(newSaveReq("a", EXCEL), PRINT_TYPES),
                AJ_REPORT_TYPE_NOT_SUPPORTED, EXCEL);
        // 断言
        assertEquals(0, countRows("a", false));
        // 各自的功能域内可以创建
        assertNotNull(reportService.createReport(newSaveReq("a", WORD), DOCUMENT_TYPES));
        assertNotNull(reportService.createReport(newSaveReq("p", PRINT), PRINT_TYPES));
    }

    @Test
    public void testCreateReport_codeDuplicate() {
        // mock 数据：通过 Service 创建报表 sales
        reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);

        // 调用，并断言异常：编码重复（类型不同、打印模板与报表共用编码空间，也算重复）
        assertServiceException(() -> reportService.createReport(newSaveReq("sales", EXCEL), ALL_TYPES), AJ_REPORT_CODE_DUPLICATE);
        assertServiceException(() -> reportService.createReport(newSaveReq("sales", PRINT), PRINT_TYPES), AJ_REPORT_CODE_DUPLICATE);
        // 关闭的报表同样占用编码
        AjReportSaveReqVO disabled = newSaveReq("off", SCREEN);
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportService.createReport(disabled, ALL_TYPES);
        assertServiceException(() -> reportService.createReport(newSaveReq("off", SCREEN), ALL_TYPES), AJ_REPORT_CODE_DUPLICATE);
        // 断言：两个编码各只有一条未删除记录
        assertEquals(1, countRows("sales", false));
        assertEquals(1, countRows("off", false));
    }

    @Test
    public void testCreateReport_twoSessionsSequentially_secondGetsCodeDuplicate() throws Exception {
        // 两个会话（两个线程、两条数据库连接）先后以同一个编码创建：第一个成功，第二个查重命中
        ExecutorService session1 = Executors.newSingleThreadExecutor();
        ExecutorService session2 = Executors.newSingleThreadExecutor();
        try {
            // 调用：会话 1 创建
            Long id = session1.submit(() -> reportService.createReport(newSaveReq("race", SCREEN), ALL_TYPES))
                    .get(10, TimeUnit.SECONDS);
            assertNotNull(id);
            // 调用，并断言异常：会话 2 再创建同编码
            ExecutionException ex = assertThrows(ExecutionException.class, () -> session2.submit(
                    () -> reportService.createReport(newSaveReq("race", SCREEN), ALL_TYPES)).get(10, TimeUnit.SECONDS));
            assertEquals(AJ_REPORT_CODE_DUPLICATE.getCode(), ((ServiceException) ex.getCause()).getCode());
        } finally {
            session1.shutdownNow();
            session2.shutdownNow();
        }
        // 断言：只有一条未删除记录
        assertEquals(1, countRows("race", false));
    }

    @Test
    public void testCreateReport_uniqueIndexBackstop_duplicateKeyThrown() {
        // mock 数据：已有报表 sales
        reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);
        // mock 方法：并发时先查还没有、插入时已被别人占用：让查重读不到，由唯一索引拦下
        replaceMapper((proxy, method, args) -> {
            if ("selectMetaByCode".equals(method.getName()) && args.length == 1) {
                return null;
            }
            return invokeReal(method, args);
        });

        // 调用，并断言异常：与其它模块一样不转换，唯一索引的异常原样抛出，不会插入第二行
        assertThrows(DuplicateKeyException.class, () -> reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES));
        // 断言
        assertEquals(1, countRows("sales", false));
    }

    @Test
    public void testCreateReport_idAndVersionFromRequestIgnored() {
        // 准备参数：请求里带着编号、版本号
        AjReportSaveReqVO reqVO = newSaveReq("sales", SCREEN);
        reqVO.setId(99999L);
        reqVO.setVersion(5);

        // 调用
        Long id = reportService.createReport(reqVO, SCREEN_TYPES);
        // 断言：编号由新增生成，版本号取库列默认值 0
        assertNotEquals(99999L, id);
        assertEquals(0, selectFull(id).getVersion());
    }

    @Test
    public void testSaveReqVO_validation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        // 按请求 VO 的字段约束校验（编码长度、状态与类型取值）
        assertTrue(validator.validate(newSaveReq(StrUtil.repeat('a', 50), SCREEN)).isEmpty());
        assertFalse(validator.validate(newSaveReq(StrUtil.repeat('a', 51), SCREEN)).isEmpty());
        assertFalse(validator.validate(newSaveReq("", SCREEN)).isEmpty());
        // 状态只能是 CommonStatusEnum 的取值
        AjReportSaveReqVO badStatus = newSaveReq("a", SCREEN);
        badStatus.setStatus(9);
        assertFalse(validator.validate(badStatus).isEmpty());
        badStatus.setStatus(CommonStatusEnum.DISABLE.getStatus());
        assertTrue(validator.validate(badStatus).isEmpty());
        // 状态必填：前端表单默认开启，新增、修改都带上
        badStatus.setStatus(null);
        assertFalse(validator.validate(badStatus).isEmpty());
        // 类型只能是 AjReportTypeEnum 的取值（含打印模板）
        assertFalse(validator.validate(newSaveReq("a", "report_unknown")).isEmpty());
        assertTrue(validator.validate(newSaveReq("a", "excel")).isEmpty());
        assertTrue(validator.validate(newSaveReq("a", WORD)).isEmpty());
        assertTrue(validator.validate(newSaveReq("a", PRINT)).isEmpty());
        // 可见范围只能是 0 或 1
        AjReportSaveReqVO badScope = newSaveReq("a", SCREEN);
        badScope.setViewScope(2);
        assertFalse(validator.validate(badScope).isEmpty());
        AjReportCopyReqVO copyReqVO = new AjReportCopyReqVO();
        copyReqVO.setId(1L);
        copyReqVO.setName("n");
        copyReqVO.setCode(StrUtil.repeat('a', 51));
        assertFalse(validator.validate(copyReqVO).isEmpty());
    }

    @Test
    public void testUpdateReport_success() {
        // mock 数据：插入报表和设计内容，版本为数据库默认值 0
        AjReportDO source = fixSourceAudit(newReport("sales", SCREEN).setContent("{\"dashboard\":{}}")
                .setSetCodes(Arrays.asList("a", "b")).setDownloadCount(3L));
        reportMapper.insert(source);
        Long id = source.getId();
        // 准备参数：修改名称、状态，清空描述（前端清空时传空串），作者不传
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, 0);
        reqVO.setName("新名称");
        reqVO.setDescription("");
        reqVO.setAuthor(null);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        reportService.updateReport(reqVO, SCREEN_TYPES);
        // 断言：字段已更新，版本加 1；传空串的清空，没传（null）的不更新；设计内容、数据集登记不被基本信息的修改动到
        AjReportDO report = selectFull(id);
        assertEquals("新名称", report.getName());
        assertEquals("", report.getDescription());
        assertEquals("作者", report.getAuthor());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), report.getStatus());
        assertEquals(1, report.getVersion());
        assertEquals("sales", report.getCode());
        assertEquals("{\"dashboard\":{}}", report.getContent());
        assertEquals(Arrays.asList("a", "b"), report.getSetCodes());
        // 断言：编码、类型、下载次数、创建人、创建时间不被请求带过来的值改动
        assertEquals(SCREEN, report.getType());
        assertEquals(3L, report.getDownloadCount());
        assertEquals(SOURCE_USER, report.getCreator());
        assertEquals(SOURCE_TIME, report.getCreateTime());
    }

    @Test
    public void testUpdateReport_versionConflict() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);
        // 准备参数
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, 0);

        // 调用：先成功修改一次
        reportService.updateReport(reqVO, ALL_TYPES); // 版本变为 1

        // 仍带着旧版本号再改，乐观锁冲突，且不会改动数据
        reqVO.setName("后提交");
        // 调用，并断言异常
        assertServiceException(() -> reportService.updateReport(reqVO, ALL_TYPES), AJ_DATA_VERSION_CONFLICT);
        // 断言
        AjReportDO report = reportMapper.selectMetaById(id, ALL_TYPES);
        assertEquals(1, report.getVersion());
        assertEquals("销售大屏", report.getName());
    }

    @Test
    public void testUpdateReport_versionConflictVsDeleted_distinguished() {
        // 条件更新影响 0 行时，重读一次区分原因：行还在是版本冲突，行没了是报表不存在
        // 场景一：校验之后、更新之前，别人保存了设计（版本变成 1）：重读读得到，版本冲突
        Long id1 = reportService.createReport(newSaveReq("conflict", SCREEN), ALL_TYPES);
        replaceMapper((proxy, method, args) -> {
            if ("updateByIdAndTypesAndVersion".equals(method.getName())) {
                reportMapper.updateByIdAndTypesAndVersion(id1, ALL_TYPES, 0, new AjReportDO().setName("别人改的"));
            }
            return invokeReal(method, args);
        });
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id1, "conflict", SCREEN, 0), ALL_TYPES),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals("别人改的", reportMapper.selectMetaById(id1, ALL_TYPES).getName());

        // 场景二：校验之后、更新之前，别人删除了报表：重读读不到，按不存在处理，不是版本冲突
        Long id2 = reportService.createReport(newSaveReq("gone", SCREEN), ALL_TYPES);
        replaceMapper((proxy, method, args) -> {
            if ("updateByIdAndTypesAndVersion".equals(method.getName())) {
                reportMapper.deleteByIdAndTypes(id2, ALL_TYPES);
            }
            return invokeReal(method, args);
        });
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id2, "gone", SCREEN, 0), ALL_TYPES),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testUpdateReport_versionRequired() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);
        // 准备参数：版本号为空
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, null);

        // 调用，并断言异常
        assertServiceException(() -> reportService.updateReport(reqVO, ALL_TYPES), AJ_REPORT_VERSION_REQUIRED);
    }

    @Test
    public void testUpdateReport_codeAndTypeImmutable() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);

        // 调用，并断言异常：修改编码、修改类型均不允许
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales2", SCREEN, 0), ALL_TYPES),
                AJ_REPORT_IMMUTABLE);
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", EXCEL, 0), ALL_TYPES),
                AJ_REPORT_IMMUTABLE);
        // 断言：版本未变
        assertEquals(0, reportMapper.selectMetaById(id, ALL_TYPES).getVersion());
    }

    @Test
    public void testUpdateReport_notExists() {
        // 调用，并断言异常：报表不存在、编号为空
        assertServiceException(() -> reportService.updateReport(newUpdateReq(9999L, "sales", SCREEN, 0), ALL_TYPES),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> reportService.updateReport(newUpdateReq(null, "sales", SCREEN, 0), ALL_TYPES),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testUpdateReport_wrongTypesNotExists() {
        // mock 数据：大屏报表
        Long id = reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);

        // 调用，并断言异常：从别的功能域（文档域、打印域）操作它，按不存在处理，不改动数据
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", SCREEN, 0), DOCUMENT_TYPES),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", SCREEN, 0), PRINT_TYPES),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, reportMapper.selectMetaById(id, ALL_TYPES).getVersion());
    }

    @Test
    public void testUpdateReport_deletedNotExists() {
        // mock 数据：创建后删除
        Long id = reportService.createReport(newSaveReq("sales", SCREEN), ALL_TYPES);
        reportService.deleteReport(id, ALL_TYPES);

        // 调用，并断言异常：已删除的报表按不存在处理，不是版本冲突
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", SCREEN, 0), ALL_TYPES),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testUpdateReportContent_success() {
        // mock 数据：Excel 报表，版本 0，还没有内容
        Long id = reportService.createReport(newSaveReq("xls", EXCEL), ALL_TYPES);
        AjReportDO updateObj = new AjReportDO().setContent("{\"sheet\":1}").setSetCodes(Arrays.asList("a,b", "中文"))
                .setSetParam("{\"a,b\":{}}");

        // 调用
        Integer newVersion = reportService.updateReportContent(id, EXCEL, 0, updateObj);
        // 断言：返回新版本号，内容、数据集登记落库，版本加一，基本信息不动
        assertEquals(1, newVersion);
        AjReportDO report = selectFull(id);
        assertEquals(1, report.getVersion());
        assertEquals("{\"sheet\":1}", report.getContent());
        assertEquals(Arrays.asList("a,b", "中文"), report.getSetCodes());
        assertEquals("{\"a,b\":{}}", report.getSetParam());
        assertEquals("销售大屏", report.getName());
        assertEquals("xls", report.getCode());

        // 调用：带返回的版本号继续保存
        assertEquals(2, reportService.updateReportContent(id, EXCEL, 1, new AjReportDO().setContent("{\"sheet\":2}")));
        assertEquals("{\"sheet\":2}", selectFull(id).getContent());
        assertEquals(Arrays.asList("a,b", "中文"), selectFull(id).getSetCodes()); // 没传的列不动
    }

    @Test
    public void testUpdateReportContent_versionRequiredAndConflict() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("xls", EXCEL), ALL_TYPES);

        // 调用，并断言异常：版本号为空
        assertServiceException(() -> reportService.updateReportContent(id, EXCEL, null, new AjReportDO().setContent("x")),
                AJ_REPORT_VERSION_REQUIRED);

        // 调用，并断言异常：版本号不一致（过旧、过新）
        assertServiceException(() -> reportService.updateReportContent(id, EXCEL, 5, new AjReportDO().setContent("x")),
                AJ_DATA_VERSION_CONFLICT);
        assertServiceException(() -> reportService.updateReportContent(id, EXCEL, -1, new AjReportDO().setContent("x")),
                AJ_DATA_VERSION_CONFLICT);
        // 断言：内容和版本都没动
        AjReportDO report = selectFull(id);
        assertNull(report.getContent());
        assertEquals(0, report.getVersion());

        // 基本信息的修改与设计内容共用一个版本号：先改了基本信息，旧版本号再保存设计就冲突
        reportService.updateReport(newUpdateReq(id, "xls", EXCEL, 0), ALL_TYPES);
        assertServiceException(() -> reportService.updateReportContent(id, EXCEL, 0, new AjReportDO().setContent("x")),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(2, reportService.updateReportContent(id, EXCEL, 1, new AjReportDO().setContent("x")));
    }

    @Test
    public void testUpdateReportContent_notExistsVsConflict_distinguished() {
        // mock 数据：大屏报表
        Long id = reportService.createReport(newSaveReq("scr", SCREEN), ALL_TYPES);

        // 调用，并断言异常：类型不符、不存在的编号：按不存在处理，不是版本冲突
        assertServiceException(() -> reportService.updateReportContent(id, EXCEL, 0, new AjReportDO().setContent("x")),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> reportService.updateReportContent(9999L, SCREEN, 0, new AjReportDO().setContent("x")),
                AJ_REPORT_NOT_EXISTS);
        // 已删除：同样不存在
        reportService.deleteReport(id, ALL_TYPES);
        assertServiceException(() -> reportService.updateReportContent(id, SCREEN, 0, new AjReportDO().setContent("x")),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testUpdateReportContent_setCodesTooLong_dbErrorNotSwallowed() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("xls", EXCEL), ALL_TYPES);
        // 准备参数：序列化成 JSON 后超过 set_codes 列长度（2048）的数据集登记
        List<String> tooLong = new ArrayList<>();
        for (int i = 0; i < 70; i++) {
            tooLong.add(StrUtil.repeat('s', 28) + i); // 每项 30 字符，加引号、逗号约 33，合计超过 2048
        }
        assertTrue(JsonUtils.toJsonString(tooLong).length() > 2048);

        // 调用，并断言异常：应用层不校验长度，数据库报错原样抛出，不截断、不吞掉
        assertThrows(DataIntegrityViolationException.class, () -> reportService.updateReportContent(id, EXCEL, 0,
                new AjReportDO().setContent("{\"sheet\":1}").setSetCodes(tooLong)));
        // 断言：整次保存不生效，内容、版本都没动
        AjReportDO report = selectFull(id);
        assertNull(report.getContent());
        assertEquals(0, report.getVersion());

        // 不超过列长度的可以保存
        List<String> fit = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            fit.add(StrUtil.repeat('s', 28) + (i < 10 ? "0" + i : String.valueOf(i)));
        }
        assertEquals(1, reportService.updateReportContent(id, EXCEL, 0, new AjReportDO().setSetCodes(fit)));
        assertEquals(fit, selectFull(id).getSetCodes());
    }

    @Test
    public void testDeleteReport_singleRow_withShares() {
        // mock 数据：大屏报表 screen1（设计内容在同一行，两条分享），以及另一个报表 screen2 的数据
        AjReportDO report = insertReport(reportMapper, "screen1", SCREEN, "{\"dashboard\":{},\"widgets\":[]}");
        insertShare(shareMapper, "s1", "screen1", null, LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "s2", "screen1", "abcd", LocalDateTime.now().plusDays(1), "seed2");
        AjReportDO other = insertReport(reportMapper, "screen2", SCREEN, "{\"dashboard\":{}}");
        insertShare(shareMapper, "s3", "screen2", null, LocalDateTime.now().plusDays(1), "seed3");

        // 调用
        reportService.deleteReport(report.getId(), SCREEN_TYPES);
        // 断言：报表（连同设计内容）逻辑删除：各读方法都查不到，行仍在
        assertNull(reportMapper.selectById(report.getId()));
        assertNull(reportService.getReport(report.getId(), ALL_TYPES));
        assertNull(reportService.getReportByCode("screen1"));
        assertNull(reportService.getReportWithContent(report.getId(), SCREEN));
        assertEquals(1, countRows("screen1", true));
        assertEquals(0, countRows("screen1", false));
        // 断言：它的分享同一事务里撤销（逻辑删除），其它报表的分享、内容不受影响
        assertNull(shareMapper.selectByCode("s1"));
        assertNull(shareMapper.selectByCode("s2"));
        assertEquals(2, countShareRows("screen1", true));
        assertEquals(0, countShareRows("screen1", false));
        assertEquals("seed3", shareMapper.selectByCode("s3").getTokenSeed());
        assertEquals("{\"dashboard\":{}}", selectFull(other.getId()).getContent());
        assertEquals(1, countRows("screen2", false));
    }

    @Test
    public void testDeleteReport_documentAndPrint() {
        // mock 数据：Excel、Word 报表和打印模板各一个，带分享
        AjReportDO excel = insertReport(reportMapper, "excel1", EXCEL, "[1]");
        AjReportDO word = insertReport(reportMapper, "word1", WORD, "{\"id\":\"doc\"}");
        AjReportDO print = insertReport(reportMapper, "print1", PRINT, "{\"paper\":{}}");
        insertShare(shareMapper, "e1", "excel1", null, LocalDateTime.now().plusDays(1), "seed");
        insertShare(shareMapper, "p1", "print1", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用，并断言异常：文档域不能删打印模板，打印域不能删 Excel（按不存在处理）
        assertServiceException(() -> reportService.deleteReport(print.getId(), DOCUMENT_TYPES), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> reportService.deleteReport(excel.getId(), PRINT_TYPES), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertNotNull(shareMapper.selectByCode("e1")); // 失败的删除不撤销分享
        assertNotNull(shareMapper.selectByCode("p1"));

        // 调用：各自的功能域内删除；打印模板同样撤销分享
        reportService.deleteReport(excel.getId(), DOCUMENT_TYPES);
        reportService.deleteReport(word.getId(), DOCUMENT_TYPES);
        reportService.deleteReport(print.getId(), PRINT_TYPES);
        // 断言
        assertEquals(0, reportMapper.selectCount());
        assertNull(shareMapper.selectByCode("e1"));
        assertNull(shareMapper.selectByCode("p1"));
    }

    @Test
    public void testDeleteReport_recreateWithSameCode_oldShareRevoked() {
        // mock 数据：大屏报表（带设计内容）和一条分享
        AjReportDO report = insertReport(reportMapper, "same", SCREEN, "{\"dashboard\":{\"title\":\"旧\"}}");
        AjShareDO share = insertShare(shareMapper, "old", "same", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用：删除报表后用同编码、同类型重建
        reportService.deleteReport(report.getId(), ALL_TYPES);
        Long newId = reportService.createReport(newSaveReq("same", SCREEN), ALL_TYPES);
        // 断言：新旧报表并存；旧设计内容不会带到新报表上
        assertNotEquals(report.getId(), newId);
        assertEquals(1, countRows("same", true));
        assertEquals(1, countRows("same", false));
        assertEquals(newId, reportService.getReportByCode("same").getId()); // 按编码只取到未删除的新报表
        assertNull(selectFull(newId).getContent());
        // 断言：删除报表即撤销分享，同编码同类型重建后旧分享仍是删除状态，不会“复活”指向新报表
        assertNull(shareMapper.selectById(share.getId()));
        assertNull(shareMapper.selectByCode("old"));
        assertEquals(1, countShareRows("same", true));
        assertEquals(0, countShareRows("same", false));
    }

    @Test
    public void testDeleteReport_recreateTwoRounds_allSucceed() {
        // 删除后同编码重建，连续两轮都成功：已删除的行不占编码，多条已删除行并存不冲突
        Long id1 = reportService.createReport(newSaveReq("loop", SCREEN), ALL_TYPES);
        insertShare(shareMapper, "l1", "loop", null, LocalDateTime.now().plusDays(1), "seed1");
        reportService.deleteReport(id1, ALL_TYPES);

        Long id2 = reportService.createReport(newSaveReq("loop", SCREEN), ALL_TYPES); // 第一轮重建
        insertShare(shareMapper, "l2", "loop", null, LocalDateTime.now().plusDays(1), "seed2");
        reportService.deleteReport(id2, ALL_TYPES);

        Long id3 = reportService.createReport(newSaveReq("loop", EXCEL), ALL_TYPES); // 第二轮重建（换类型也可以）

        assertEquals(2, countRows("loop", true));
        assertEquals(1, countRows("loop", false));
        assertEquals(id3, reportService.getReportByCode("loop").getId());
        assertEquals(2, countShareRows("loop", true));
        assertEquals(0, countShareRows("loop", false)); // 新报表没有任何分享
    }

    @Test
    public void testDeleteReport_shareRevokeFails_reportNotDeleted() {
        // mock 数据：报表和一条分享
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN, "{\"dashboard\":{}}");
        insertShare(shareMapper, "s1", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        // mock 方法：撤销分享时抛异常
        AjShareService failingShareService = mock(AjShareService.class);
        doThrow(new IllegalStateException("撤销分享失败")).when(failingShareService).deleteShareListByReportCode(anyString());
        ReflectionTestUtils.setField(target, "shareService", failingShareService);

        // 调用，并断言异常：整体失败
        assertThrows(IllegalStateException.class, () -> reportService.deleteReport(report.getId(), ALL_TYPES));
        // 断言：报表没有被删除（事务回滚），仍可读，分享也还在
        assertEquals(0, countRows("scr", true));
        assertEquals(1, countRows("scr", false));
        assertNotNull(reportService.getReport(report.getId(), ALL_TYPES));
        assertNotNull(shareMapper.selectByCode("s1"));
    }

    @Test
    public void testDeleteReport_reportDeleteFails_shareRevokeRolledBack() {
        // mock 数据：报表和一条分享
        AjReportDO report = insertReport(reportMapper, "scr", SCREEN, "{\"dashboard\":{}}");
        insertShare(shareMapper, "s1", "scr", null, LocalDateTime.now().plusDays(1), "seed");
        // mock 方法：分享已撤销、轮到逻辑删除报表时失败
        replaceMapper((proxy, method, args) -> {
            if ("deleteByIdAndTypes".equals(method.getName())) {
                throw new IllegalStateException("删除报表失败");
            }
            return invokeReal(method, args);
        });

        // 调用，并断言异常
        assertThrows(IllegalStateException.class, () -> reportService.deleteReport(report.getId(), ALL_TYPES));
        // 断言：撤销分享随事务一起回滚，没有出现“报表还在、分享已撤销”的半截状态
        assertEquals(1, countRows("scr", false));
        assertEquals(0, countShareRows("scr", true));
        assertNotNull(shareMapper.selectByCode("s1"));
    }

    @Test
    public void testDeleteReport_notExists() {
        // 调用，并断言异常：报表不存在、编号为空
        assertServiceException(() -> reportService.deleteReport(9999L, ALL_TYPES), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> reportService.deleteReport(null, ALL_TYPES), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testDeleteReport_twice() {
        // mock 数据
        AjReportDO report = insertReport(reportMapper, "twice", SCREEN);

        // 调用
        reportService.deleteReport(report.getId(), ALL_TYPES);
        // 调用，并断言异常：重复删除按不存在处理
        assertServiceException(() -> reportService.deleteReport(report.getId(), ALL_TYPES), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testDeleteReportList() {
        // mock 数据：大屏、Excel 两个报表各带内容和分享，另有一个保留的报表
        AjReportDO r1 = insertReport(reportMapper, "r1", SCREEN, "{\"dashboard\":{}}");
        AjReportDO r2 = insertReport(reportMapper, "r2", EXCEL, "[1]");
        insertShare(shareMapper, "x1", "r1", null, LocalDateTime.now().plusDays(1), "seed");
        insertShare(shareMapper, "x2", "r2", null, LocalDateTime.now().plusDays(1), "seed");
        AjReportDO keep = insertReport(reportMapper, "keep", SCREEN);
        insertShare(shareMapper, "x3", "keep", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用：批量删除前两个；空列表直接忽略
        try (MockedStatic<SpringUtil> springUtil = mockStatic(SpringUtil.class)) {
            mockSelf(springUtil);
            reportService.deleteReportList(Arrays.asList(r1.getId(), r2.getId()), ALL_TYPES);
            reportService.deleteReportList(Collections.<Long>emptyList(), ALL_TYPES);
            reportService.deleteReportList(null, ALL_TYPES);
        }
        // 断言：两个报表逻辑删除、分享撤销，保留的报表及其分享不受影响
        assertNull(reportMapper.selectById(r1.getId()));
        assertNull(reportMapper.selectById(r2.getId()));
        assertEquals(1, countRows("r1", true));
        assertEquals(1, countRows("r2", true));
        assertNull(shareMapper.selectByCode("x1"));
        assertNull(shareMapper.selectByCode("x2"));
        assertNotNull(reportMapper.selectById(keep.getId()));
        assertNotNull(shareMapper.selectByCode("x3"));
    }

    @Test
    public void testDeleteReportList_oneFails_allRolledBack() {
        // mock 数据：两个报表各带分享
        AjReportDO r1 = insertReport(reportMapper, "r1", SCREEN);
        AjReportDO r2 = insertReport(reportMapper, "r2", SCREEN);
        insertShare(shareMapper, "x1", "r1", null, LocalDateTime.now().plusDays(1), "seed");
        insertShare(shareMapper, "x2", "r2", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用，并断言异常：列表里有一个不存在，整个批量删除在同一事务里回滚
        try (MockedStatic<SpringUtil> springUtil = mockStatic(SpringUtil.class)) {
            mockSelf(springUtil);
            assertServiceException(() -> reportService.deleteReportList(Arrays.asList(r1.getId(), r2.getId(), 9999L), ALL_TYPES),
                    AJ_REPORT_NOT_EXISTS);
        }
        // 断言：前面已经处理过的报表、分享也恢复原样
        assertEquals(0, countRows("r1", true));
        assertEquals(0, countRows("r2", true));
        assertNotNull(shareMapper.selectByCode("x1"));
        assertNotNull(shareMapper.selectByCode("x2"));
    }

    /**
     * SpringUtil 是进程内共享的静态入口，会取到别的测试上下文的 Bean：按类型取自身代理时固定返回本上下文的（带事务的代理）
     */
    private void mockSelf(MockedStatic<SpringUtil> springUtil) {
        springUtil.when(() -> SpringUtil.getBean(AjReportService.class)).thenReturn(reportService);
    }

    @Test
    public void testCopyReport_contentCopiedWithRow() {
        // mock 数据：源报表改过两次（版本 2）、关闭、下载过 3 次，设计内容、数据集登记（编码含逗号、引号、中文）、可见范围都在同一行
        AjReportDO source = newReport("src", SCREEN).setName("再改").setGroupName("销售").setAuthor("张三")
                .setDownloadCount(3L).setVersion(2).setContent("{\"dashboard\":{\"title\":\"源\"},\"widgets\":[{\"type\":\"a\"}]}")
                .setSetCodes(Arrays.asList("a,b", "say \"hi\"", "中文"))
                .setSetParam("{\"a,b\":{\"k\":\"v\"}}").setPicUrl("http://file/src.png").setDescription("源描述")
                .setViewScope(AjReportViewScopeEnum.ASSIGN.getScope()).setViewUserIds(Arrays.asList(2L, 7L)).setViewRoleIds(Arrays.asList(5L));
        source.setStatus(CommonStatusEnum.DISABLE.getStatus());
        // 源报表的审计字段固定为其他用户和过去的时间，用于判断复制时是否沿用
        reportMapper.insert(fixSourceAudit(source));
        insertShare(shareMapper, "src_share", "src", null, LocalDateTime.now().plusDays(1), "seed");
        // 准备参数：用户 2（在名单里）登录后复制
        loginAs(2L);

        // 调用
        Long newId = reportService.copyReport(newCopyReq(source.getId(), "copy1"), SCREEN_TYPES);
        // 断言：code、name 取请求；其它列随源行带过去；版本号重置为 0
        AjReportDO copy = selectFull(newId);
        assertNotEquals(source.getId(), newId);
        assertEquals("copy1", copy.getCode());
        assertEquals("副本-copy1", copy.getName());
        assertEquals(SCREEN, copy.getType());
        assertEquals("销售", copy.getGroupName());
        assertEquals("张三", copy.getAuthor());
        assertEquals("http://file/src.png", copy.getPicUrl());
        assertEquals("源描述", copy.getDescription());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), copy.getStatus()); // 状态沿用源报表
        assertEquals(3L, copy.getDownloadCount()); // 与一期一致：下载次数沿用
        assertEquals(source.getContent(), copy.getContent());
        assertEquals(Arrays.asList("a,b", "say \"hi\"", "中文"), copy.getSetCodes());
        assertEquals("{\"a,b\":{\"k\":\"v\"}}", copy.getSetParam());
        assertEquals(0, copy.getVersion());
        assertFalse(copy.getDeleted());
        // 断言：可见范围继承源报表
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), copy.getViewScope());
        assertEquals(Arrays.asList(2L, 7L), copy.getViewUserIds());
        assertEquals(Arrays.asList(5L), copy.getViewRoleIds());
        // 断言：审计字段为复制人，不沿用源报表；分享不复制
        assertCopiedAudit(copy, "2");
        assertEquals(0, countShareRows("copy1", false));
        assertEquals(0, countShareRows("copy1", true));
        // 断言：源报表不受影响
        AjReportDO sourceAfter = selectFull(source.getId());
        assertEquals(2, sourceAfter.getVersion());
        assertEquals(source.getContent(), sourceAfter.getContent());
        assertEquals(SOURCE_USER, sourceAfter.getCreator());
        assertEquals(SOURCE_USER, sourceAfter.getUpdater());
        assertEquals(SOURCE_TIME, sourceAfter.getUpdateTime());
        assertEquals("src", shareMapper.selectByCode("src_share").getReportCode());
    }

    @Test
    public void testCopyReport_documentAndPrint() {
        // mock 数据：Excel 源报表和打印模板
        AjReportDO excel = fixSourceAudit(newReport("esrc", EXCEL).setContent("[{\"name\":\"s\"}]")
                .setSetCodes(Arrays.asList("a", "b")).setSetParam("{}").setVersion(1));
        reportMapper.insert(excel);
        AjReportDO print = fixSourceAudit(newReport("psrc", PRINT).setContent("{\"paper\":{},\"template\":{}}")
                .setSetCodes(Collections.singletonList("order_list")));
        reportMapper.insert(print);

        // 调用
        Long excelCopyId = reportService.copyReport(newCopyReq(excel.getId(), "ecopy"), DOCUMENT_TYPES);
        Long printCopyId = reportService.copyReport(newCopyReq(print.getId(), "pcopy"), PRINT_TYPES);
        // 断言：内容随行复制，版本重置，审计字段不沿用
        AjReportDO excelCopy = selectFull(excelCopyId);
        assertEquals(EXCEL, excelCopy.getType());
        assertEquals("[{\"name\":\"s\"}]", excelCopy.getContent());
        assertEquals(Arrays.asList("a", "b"), excelCopy.getSetCodes());
        assertEquals("{}", excelCopy.getSetParam());
        assertEquals(0, excelCopy.getVersion());
        assertNotEquals(SOURCE_USER, excelCopy.getCreator());
        assertNotEquals(SOURCE_TIME, excelCopy.getCreateTime());
        AjReportDO printCopy = selectFull(printCopyId);
        assertEquals(PRINT, printCopy.getType());
        assertEquals("{\"paper\":{},\"template\":{}}", printCopy.getContent());
        assertEquals(Collections.singletonList("order_list"), printCopy.getSetCodes());
        assertEquals(0, printCopy.getVersion());
        // 断言：源报表不受影响（版本仍是 1）
        assertEquals(1, selectFull(excel.getId()).getVersion());
        assertEquals(SOURCE_TIME, selectFull(excel.getId()).getUpdateTime());
    }

    @Test
    public void testCopyReport_undesignedAndShareNotCopied() {
        // mock 数据：未设计的大屏、Excel、Word，其中两个各有一条分享
        AjReportDO screen = insertReport(reportMapper, "u_screen", SCREEN);
        AjReportDO excel = insertReport(reportMapper, "u_excel", EXCEL);
        AjReportDO word = insertReport(reportMapper, "u_word", WORD);
        insertShare(shareMapper, "us1", "u_screen", null, LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "ue1", "u_excel", "abcd", LocalDateTime.now().plusDays(1), "seed2");

        // 调用：复制三个未设计内容的报表
        Long screenCopyId = reportService.copyReport(newCopyReq(screen.getId(), "u_screen_copy"), ALL_TYPES);
        Long excelCopyId = reportService.copyReport(newCopyReq(excel.getId(), "u_excel_copy"), ALL_TYPES);
        Long wordCopyId = reportService.copyReport(newCopyReq(word.getId(), "u_word_copy"), ALL_TYPES);
        // 断言：只复制目录行，内容仍为空，版本 0，默认可见范围全部
        for (Long copyId : Arrays.asList(screenCopyId, excelCopyId, wordCopyId)) {
            AjReportDO copy = selectFull(copyId);
            assertNull(copy.getContent());
            assertEquals(0, copy.getVersion());
            assertEquals(AjReportViewScopeEnum.ALL.getScope(), copy.getViewScope());
        }
        assertEquals(SCREEN, reportMapper.selectMetaById(screenCopyId, ALL_TYPES).getType());
        assertEquals(EXCEL, reportMapper.selectMetaById(excelCopyId, ALL_TYPES).getType());
        assertEquals(WORD, reportMapper.selectMetaById(wordCopyId, ALL_TYPES).getType());
        // 断言：分享不复制；源报表的分享保持原样
        assertEquals(0L, shareMapper.selectCount(AjShareDO::getReportCode, "u_screen_copy"));
        assertEquals(0L, shareMapper.selectCount(AjShareDO::getReportCode, "u_excel_copy"));
        assertEquals("u_screen", shareMapper.selectByCode("us1").getReportCode());
        assertEquals("u_excel", shareMapper.selectByCode("ue1").getReportCode());
    }

    @Test
    public void testCopyReport_independentModification() {
        // mock 数据：已设计的大屏报表和 Excel 报表
        AjReportDO source = insertReport(reportMapper, "i_src", SCREEN, "{\"dashboard\":{\"title\":\"源\"}}");
        AjReportDO excelSource = insertReport(reportMapper, "i_esrc", EXCEL, "[]");
        insertShare(shareMapper, "is1", "i_src", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用：各复制一份副本
        Long copyId = reportService.copyReport(newCopyReq(source.getId(), "i_copy"), ALL_TYPES);
        Long excelCopyId = reportService.copyReport(newCopyReq(excelSource.getId(), "i_ecopy"), ALL_TYPES);

        // 调用，并断言：修改副本目录（改名、关闭），源报表不变
        AjReportSaveReqVO updateReqVO = newUpdateReq(copyId, "i_copy", SCREEN, 0);
        updateReqVO.setName("副本改名");
        updateReqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportService.updateReport(updateReqVO, ALL_TYPES);
        AjReportDO sourceAfter = reportMapper.selectMetaById(source.getId(), ALL_TYPES);
        assertEquals("名称-i_src", sourceAfter.getName());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), sourceAfter.getStatus());
        assertEquals(0, sourceAfter.getVersion());
        assertEquals(1, reportMapper.selectMetaById(copyId, ALL_TYPES).getVersion());

        // 调用，并断言：修改源的设计内容，副本不变；修改副本 Excel 的设计内容，源 Excel 不变
        assertEquals(1, reportService.updateReportContent(source.getId(), SCREEN, 0,
                new AjReportDO().setContent("{\"dashboard\":{\"title\":\"源改标题\"}}")));
        assertEquals("{\"dashboard\":{\"title\":\"源\"}}", selectFull(copyId).getContent());
        assertEquals(1, reportService.updateReportContent(excelCopyId, EXCEL, 0,
                new AjReportDO().setContent("[{\"name\":\"副本\"}]")));
        assertEquals("[]", selectFull(excelSource.getId()).getContent());

        // 调用，并断言：删除副本，源报表、源的内容和分享不受影响
        reportService.deleteReport(copyId, ALL_TYPES);
        reportService.deleteReport(excelCopyId, ALL_TYPES);
        assertNotNull(reportMapper.selectById(source.getId()));
        assertEquals("{\"dashboard\":{\"title\":\"源改标题\"}}", selectFull(source.getId()).getContent());
        assertNotNull(shareMapper.selectByCode("is1"));
        assertNotNull(reportMapper.selectById(excelSource.getId()));
    }

    @Test
    public void testCopyReport_codeDuplicateAndSourceNotExists() {
        // mock 数据
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);

        // 调用，并断言异常：副本编码与源报表重复
        assertServiceException(() -> reportService.copyReport(newCopyReq(source.getId(), "src"), ALL_TYPES),
                AJ_REPORT_CODE_DUPLICATE);

        // 调用，并断言异常：源报表不存在、编号为空
        assertServiceException(() -> reportService.copyReport(newCopyReq(9999L, "other"), ALL_TYPES), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> reportService.copyReport(newCopyReq(null, "other"), ALL_TYPES), AJ_REPORT_NOT_EXISTS);

        // 调用，并断言异常：源报表不在本功能域的类型里，按不存在处理
        assertServiceException(() -> reportService.copyReport(newCopyReq(source.getId(), "other"), DOCUMENT_TYPES),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countRows("other", false));
    }

    @Test
    public void testCopyReport_toDeletedCode() {
        // mock 数据：先创建并删除报表 gone，再创建源报表
        AjReportDO deleted = insertReport(reportMapper, "gone", SCREEN);
        reportService.deleteReport(deleted.getId(), ALL_TYPES);
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);

        // 调用：副本编码复用已删除报表的编码
        Long newId = reportService.copyReport(newCopyReq(source.getId(), "gone"), ALL_TYPES);
        // 断言
        assertEquals(newId, reportService.getReportByCode("gone").getId());
        assertEquals(1, countRows("gone", true));
    }

    @Test
    public void testCopyReport_deletedSourceNotExists() {
        // mock 数据：创建后删除源报表
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        reportService.deleteReport(source.getId(), ALL_TYPES);

        // 调用，并断言异常：已删除的源报表按不存在处理
        assertServiceException(() -> reportService.copyReport(newCopyReq(source.getId(), "copy1"), ALL_TYPES),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testCopyReport_sourceNotReadable() {
        // mock 数据：只指定用户 100 可见的报表；用户 2 登录
        AjReportDO source = newReport("src", SCREEN).setViewScope(AjReportViewScopeEnum.ASSIGN.getScope())
                .setViewUserIds(Collections.singletonList(100L)).setViewRoleIds(Collections.<Long>emptyList());
        source.setCreator("100");
        reportMapper.insert(source);
        loginAs(2L);

        // 调用，并断言异常：看不到源报表就不能复制，也不会插入副本
        assertServiceException(() -> reportService.copyReport(newCopyReq(source.getId(), "copy1"), ALL_TYPES),
                AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(0, countRows("copy1", false));
    }

    // 分页用例在 TenantPageTest 里：MyBatis Plus 的 count 语句会跨测试上下文缓存，放在带租户插件的上下文、设置真实的租户后才稳定

    @Test
    public void testGetReport_byTypesAndCode() {
        // mock 数据：大屏报表（带设计内容、数据集登记）
        AjReportDO report = newReport("code1", SCREEN).setContent("{\"dashboard\":{}}").setSetCodes(Arrays.asList("a", "b"));
        reportMapper.insert(report);

        // 调用
        AjReportDO meta = reportService.getReport(report.getId(), SCREEN_TYPES);
        // 断言：元数据查询不带设计内容，但类型处理器列正常
        assertEquals("code1", meta.getCode());
        assertNull(meta.getContent());
        assertEquals(Arrays.asList("a", "b"), meta.getSetCodes());
        assertNull(reportService.getReport(report.getId(), DOCUMENT_TYPES)); // 类型不符
        assertNull(reportService.getReport(null, ALL_TYPES));

        // 调用：按编码取（不限类型）；空串、null 返回 null
        Long id = reportService.getReportByCode("code1").getId();
        String content = reportService.getReportByCode("code1").getContent();
        AjReportDO reportByCode = reportService.getReportByCode("");
        AjReportDO reportByCode2 = reportService.getReportByCode(null);
        // 断言
        assertEquals(report.getId(), id);
        assertNull(content);
        assertNull(reportByCode);
        assertNull(reportByCode2);

        // 调用：带设计内容的读取受类型限制
        AjReportDO withContent = reportService.getReportWithContent(report.getId(), SCREEN);
        AjReportDO typeMismatch = reportService.getReportWithContent(report.getId(), EXCEL);
        AjReportDO nullId = reportService.getReportWithContent(null, SCREEN);
        // 断言
        assertEquals("{\"dashboard\":{}}", withContent.getContent());
        assertNull(typeMismatch);
        assertNull(nullId);

        // 调用：删除
        reportService.deleteReport(report.getId(), ALL_TYPES);
        // 断言：删除后全部取不到
        assertNull(reportService.getReport(report.getId(), ALL_TYPES));
        assertNull(reportService.getReportByCode("code1"));
        assertNull(reportService.getReportWithContent(report.getId(), SCREEN));
    }

    @Test
    public void testUpdateReportDownloadCountIncr() {
        // mock 数据：大屏报表和 Excel 报表
        AjReportDO report = insertReport(reportMapper, "dl", SCREEN);
        AjReportDO excel = insertReport(reportMapper, "dl_excel", EXCEL);

        // 调用：下载两次
        reportService.updateReportDownloadCountIncr("dl");
        reportService.updateReportDownloadCountIncr("dl");
        // 断言：下载次数累加；只对大屏计数
        assertEquals(2L, reportMapper.selectById(report.getId()).getDownloadCount());
        reportService.updateReportDownloadCountIncr("dl_excel");
        assertEquals(0L, reportMapper.selectById(excel.getId()).getDownloadCount());
        // 报表不存在时忽略
        reportService.updateReportDownloadCountIncr("none");
    }

    @Test
    public void testUpdateReportDownloadCountIncr_notTouchVersionAndUpdateTime() {
        // mock 数据：更新人、更新时间固定为其他用户和过去的时间，下载时如果被刷新就能看出来
        AjReportDO fixed = fixSourceAudit(newReport("dl", SCREEN));
        reportMapper.insert(fixed);
        Long id = fixed.getId();
        AjReportDO before = reportMapper.selectById(id);
        assertEquals(SOURCE_TIME, before.getUpdateTime());
        // 准备参数：下载人 2 已登录，宿主自动填充会尝试写入更新人
        loginAs(2L);

        // 调用
        reportService.updateReportDownloadCountIncr("dl");
        // 断言：只增加下载次数，不改版本号和更新时间，更新人不变
        AjReportDO after = reportMapper.selectById(id);
        assertEquals(1L, after.getDownloadCount());
        assertEquals(before.getVersion(), after.getVersion()); // 不是编辑：不改版本号
        assertEquals(before.getUpdateTime(), after.getUpdateTime()); // 列表不因下载而重排
        assertEquals(SOURCE_USER, after.getUpdater());
    }

    @Test
    public void testUpdateReportDownloadCountIncr_noConflictWithEditor() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("dl", SCREEN), ALL_TYPES);
        // 编辑人打开详情拿到版本 0，期间别人下载了两次
        Integer editingVersion = reportService.getReport(id, ALL_TYPES).getVersion();
        reportService.updateReportDownloadCountIncr("dl");
        reportService.updateReportDownloadCountIncr("dl");

        // 调用：编辑人带着打开详情时的版本号提交修改
        AjReportSaveReqVO reqVO = newUpdateReq(id, "dl", SCREEN, editingVersion);
        reqVO.setName("编辑后");
        reportService.updateReport(reqVO, ALL_TYPES); // 不冲突
        // 断言：修改成功，下载次数不被覆盖，版本只加 1
        AjReportDO report = reportMapper.selectById(id);
        assertEquals("编辑后", report.getName());
        assertEquals(2L, report.getDownloadCount()); // 修改不覆盖下载次数
        assertEquals(editingVersion + 1, report.getVersion());
    }

    @Test
    public void testUpdateReportDownloadCountIncr_deletedIgnored() {
        // mock 数据：创建后删除报表
        AjReportDO report = insertReport(reportMapper, "dl", SCREEN);
        reportService.deleteReport(report.getId(), ALL_TYPES);

        // 调用
        reportService.updateReportDownloadCountIncr("dl");
        // 断言：已删除报表的下载次数不变
        Long count = new JdbcTemplate(dataSource).queryForObject(
                "select \"download_count\" from \"report_aj_report\" where \"id\" = ?", Long.class, report.getId());
        assertEquals(0L, count);
    }

    /**
     * 挂上宿主的租户插件，在真实的测试租户下分页：分页的 count 语句按 Mapper 方法缓存，与带租户插件的其它上下文共用，
     * 不带租户插件的上下文里分页会读到带租户条件的 count 语句
     *
     * 跨租户、同编码、列表与元数据的投影、数据集登记往返也在这里测：原来单独的 AjReportMapperTest 已删除，
     * 其中 Service 用例没覆盖到的部分改从 Service 入口验证（编码唯一、删除后重建、版本号、类型条件、下载计数在外层已有用例）
     */
    // Mapper 不单独写单测，有意义的覆盖经 AjReportService 验证
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjReportServiceImpl.class, AjShareServiceImpl.class, AjShareAccessServiceImplTest.TenantPluginConfig.class})
    class TenantPageTest extends BaseDbUnitTest {

        /**
         * 租户编号
         */
        private final Long TENANT_ID = 2L;
        /**
         * 其它租户编号
         */
        private final Long OTHER_TENANT_ID = 3L;

        @Resource
        private AjReportServiceImpl reportService;
        @Resource
        private AjReportMapper reportMapper;

        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private RoleApi roleApi;
        @MockitoBean
        private PermissionApi permissionApi;

        @Test
        public void testGetReportPage() {
            TenantUtils.execute(TENANT_ID, () -> {
                // mock 数据：三个未删除报表、一个打印模板和一个已删除报表；列表不读设计内容
                insertReport(reportMapper, "sales_a", SCREEN, "{\"big\":1}");
                insertReport(reportMapper, "sales_b", EXCEL, "[1]");
                insertReport(reportMapper, "other", SCREEN);
                insertReport(reportMapper, "sales_print", PRINT, "{\"paper\":{}}");
                AjReportDO deleted = insertReport(reportMapper, "sales_c", SCREEN);
                reportService.deleteReport(deleted.getId(), ALL_TYPES);

                // 准备参数
                AjReportPageReqVO reqVO = new AjReportPageReqVO();
                reqVO.setCode("sales");

                // 调用：按编码模糊匹配，已删除的不出现；文档域看不到大屏、打印
                PageResult<AjReportDO> page = reportService.getReportPage(reqVO, DOCUMENT_TYPES);
                // 断言
                assertEquals(1, page.getTotal());
                assertEquals("sales_b", page.getList().get(0).getCode());

                // 调用：大屏域、全部类型
                PageResult<AjReportDO> screenPage = reportService.getReportPage(reqVO, SCREEN_TYPES);
                page = reportService.getReportPage(reqVO, ALL_TYPES);
                // 断言
                assertEquals(1, screenPage.getTotal());
                assertEquals(3, page.getTotal());
                page.getList().forEach(item -> assertNull(item.getContent())); // 列表不带设计内容

                // 准备参数
                reqVO.setType(SCREEN);

                // 调用：再叠加类型过滤；类型过滤不能越出功能域
                page = reportService.getReportPage(reqVO, ALL_TYPES);
                // 断言
                assertEquals(1, page.getTotal());
                assertEquals("sales_a", page.getList().get(0).getCode());
                assertEquals(0, reportService.getReportPage(reqVO, DOCUMENT_TYPES).getTotal());

                // 准备参数
                reqVO = new AjReportPageReqVO();
                reqVO.setName("名称-oth");

                // 调用：按名称模糊匹配
                Long total = reportService.getReportPage(reqVO, ALL_TYPES).getTotal();
                // 断言
                assertEquals(1, total);

                // 准备参数
                reqVO = new AjReportPageReqVO();
                reqVO.setAuthor("作");

                // 调用：按作者模糊匹配
                Long total2 = reportService.getReportPage(reqVO, ALL_TYPES).getTotal();
                // 断言
                assertEquals(4, total2);
            });
            // 其它租户看不到
            TenantUtils.execute(OTHER_TENANT_ID,
                    () -> assertEquals(0, reportService.getReportPage(new AjReportPageReqVO(), ALL_TYPES).getTotal()));
        }

        @Test
        public void testListAndMeta_withoutContent_setCodesLossless() {
            TenantUtils.execute(TENANT_ID, () -> {
                // mock 数据：带设计内容、数据集登记（编码含逗号、引号、中文）、默认参数、可见范围的大屏报表
                List<String> setCodes = Arrays.asList("a,b", "say \"hi\"", "中文");
                AjReportDO report = newReport("scr", SCREEN).setContent("BIG-CONTENT").setSetCodes(setCodes)
                        .setSetParam("{\"a\":{}}").setViewScope(AjReportViewScopeEnum.ASSIGN.getScope())
                        .setViewUserIds(Arrays.asList(1L, 2L)).setViewRoleIds(Collections.singletonList(3L));
                reportMapper.insert(report);
                Long id = report.getId();

                // 调用
                AjReportDO item = reportService.getReportPage(new AjReportPageReqVO(), SCREEN_TYPES).getList().get(0);
                // 断言：列表读数据集登记（原样读回），不读设计内容、默认参数、可见范围及名单
                assertEquals(id, item.getId());
                assertEquals("scr", item.getCode());
                assertEquals(0, item.getVersion());
                assertNull(item.getContent());
                assertEquals(setCodes, item.getSetCodes());
                assertNull(item.getSetParam());
                assertNull(item.getViewScope());
                assertNull(item.getViewUserIds());
                assertNull(item.getViewRoleIds());

                // 调用：元数据（按编号、按编码）
                List<AjReportDO> metas = Arrays.asList(reportService.getReport(id, SCREEN_TYPES), reportService.getReportByCode("scr"));
                // 断言：不读设计内容，其它列正常，数据集登记原样读回、不被逗号拆开
                for (AjReportDO meta : metas) {
                    assertNull(meta.getContent());
                    assertEquals(setCodes, meta.getSetCodes());
                    assertEquals("{\"a\":{}}", meta.getSetParam());
                    assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), meta.getViewScope());
                    assertEquals(Arrays.asList(1L, 2L), meta.getViewUserIds());
                    assertEquals(Collections.singletonList(3L), meta.getViewRoleIds());
                }

                // 调用：带内容的读取才有设计内容；类型不符读不到
                String content = reportService.getReportWithContent(id, SCREEN).getContent();
                AjReportDO reportWithContent = reportService.getReportWithContent(id, EXCEL);
                // 断言
                assertEquals("BIG-CONTENT", content);
                assertNull(reportWithContent);

                // 准备参数：含逗号、引号的数据集编码
                List<String> tricky = Arrays.asList("c,d", "e\"f");

                // 调用：保存设计时改数据集登记
                Integer version = reportService.updateReportContent(id, SCREEN, 0, new AjReportDO().setContent("{}").setSetCodes(tricky));
                // 断言：原样写入
                assertEquals(1, version);
                assertEquals(tricky, reportService.getReport(id, SCREEN_TYPES).getSetCodes());

                // 调用：改成空列表
                Integer version2 = reportService.updateReportContent(id, SCREEN, 1,
                        new AjReportDO().setContent("{}").setSetCodes(Collections.<String>emptyList()));
                // 断言：读回空列表
                assertEquals(2, version2);
                assertTrue(reportService.getReport(id, SCREEN_TYPES).getSetCodes().isEmpty());
            });
        }

        @Test
        public void testCrossTenant_invisibleAndUntouched() {
            // mock 数据：租户的大屏报表，带内容
            AjReportDO report = TenantUtils.execute(TENANT_ID, () -> insertReport(reportMapper, "scr", SCREEN, "secret"));
            Long id = report.getId();

            // 调用：其它租户按编号、按编码读取
            List<AjReportDO> others = TenantUtils.execute(OTHER_TENANT_ID, () -> Arrays.asList(reportService.getReport(id, ALL_TYPES),
                    reportService.getReportByCode("scr"), reportService.getReportWithContent(id, SCREEN)));
            // 断言：都读不到
            assertEquals(Arrays.asList(null, null, null), others);

            // 调用，并断言异常：其它租户保存设计、删除按不存在
            TenantUtils.execute(OTHER_TENANT_ID, () -> {
                assertServiceException(() -> reportService.updateReportContent(id, SCREEN, 0,
                        new AjReportDO().setContent("被覆盖")), AJ_REPORT_NOT_EXISTS);
                assertServiceException(() -> reportService.deleteReport(id, ALL_TYPES), AJ_REPORT_NOT_EXISTS);
            });

            // 调用：其它租户增加下载计数
            TenantUtils.execute(OTHER_TENANT_ID, () -> reportService.updateReportDownloadCountIncr("scr"));
            // 断言：不生效，原租户的行原封不动
            TenantUtils.execute(TENANT_ID, () -> {
                AjReportDO after = reportService.getReportWithContent(id, SCREEN);
                assertEquals("名称-scr", after.getName());
                assertEquals("secret", after.getContent());
                assertEquals(0, after.getVersion());
                assertEquals(0L, after.getDownloadCount());
            });
        }

        @Test
        public void testCode_uniqueWithinTenant_sharedAcrossTenants() {
            // 准备参数
            Long id1 = TenantUtils.execute(TENANT_ID, () -> insertReport(reportMapper, "same", SCREEN).getId());
            Long id2 = TenantUtils.execute(OTHER_TENANT_ID, () -> insertReport(reportMapper, "same", EXCEL).getId());

            // 调用：两个租户可以各有一个同编码的报表，互不可见
            String type = TenantUtils.execute(TENANT_ID, () -> reportService.getReportByCode("same")).getType();
            String type2 = TenantUtils.execute(OTHER_TENANT_ID, () -> reportService.getReportByCode("same")).getType();
            // 断言
            assertNotEquals(id1, id2);
            assertEquals(SCREEN, type);
            assertEquals(EXCEL, type2);

            // 调用，并断言异常：同一租户里未删除的编码唯一，由唯一索引保证
            TenantUtils.execute(TENANT_ID, () -> {
                assertThrows(DuplicateKeyException.class, () -> insertReport(reportMapper, "same", WORD));
            });

            // 调用：删除后同编码重建
            Long recreated = TenantUtils.execute(TENANT_ID, () -> {
                reportService.deleteReport(id1, ALL_TYPES);
                return insertReport(reportMapper, "same", WORD).getId();
            });
            // 断言：重建后旧行仍是已删除；另一个租户的同编码报表不受影响
            assertNotEquals(id1, recreated);
            assertEquals(recreated, TenantUtils.execute(TENANT_ID, () -> reportService.getReportByCode("same")).getId());
            assertEquals(id2, TenantUtils.execute(OTHER_TENANT_ID, () -> reportService.getReportByCode("same")).getId());
        }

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

    // 复制、下载用例中源记录的审计字段：其他用户、过去的时间
    private static final String SOURCE_USER = "100";
    /**
     * 源报表的时间
     */
    private static final LocalDateTime SOURCE_TIME = LocalDateTime.of(2026, 1, 1, 8, 0);

    private static <T extends BaseDO> T fixSourceAudit(T record) {
        record.setCreator(SOURCE_USER).setUpdater(SOURCE_USER).setCreateTime(SOURCE_TIME).setUpdateTime(SOURCE_TIME);
        return record;
    }

    private static void assertCopiedAudit(BaseDO copy, String operator) {
        assertEquals(operator, copy.getCreator());
        assertEquals(operator, copy.getUpdater());
        assertNotEquals(SOURCE_TIME, copy.getCreateTime());
        assertNotEquals(SOURCE_TIME, copy.getUpdateTime());
    }

    private static AjReportDO newReport(String code, String type) {
        AjReportDO report = new AjReportDO().setName("名称-" + code).setCode(code).setType(type)
                .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L);
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return report;
    }

    private static AjReportDO insertReport(AjReportMapper mapper, String code, String type) {
        return insertReport(mapper, code, type, null);
    }

    private static AjReportDO insertReport(AjReportMapper mapper, String code, String type, String content) {
        AjReportDO report = newReport(code, type).setContent(content);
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
