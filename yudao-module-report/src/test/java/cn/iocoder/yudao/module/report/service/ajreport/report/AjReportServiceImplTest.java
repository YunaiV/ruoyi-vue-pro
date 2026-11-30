package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardWidgetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardWidgetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.word.AjWordMapper;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.word.AjWordServiceImpl;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjReportServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({AjReportServiceImpl.class, AjDashboardServiceImpl.class, AjExcelServiceImpl.class, AjWordServiceImpl.class,
        AjShareServiceImpl.class})
public class AjReportServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjDashboardMapper dashboardMapper;
    @Resource
    private AjDashboardWidgetMapper widgetMapper;
    @Resource
    private AjExcelMapper excelMapper;
    @Resource
    private AjWordMapper wordMapper;
    @Resource
    private AjShareMapper shareMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private AjWordServiceImpl wordService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // 删除、复制报表走大屏、Excel、分享各自的 Service；它们其余的依赖与本类无关
    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private Validator beanValidator;
    @MockitoBean
    private AjReportProperties properties;

    @AfterEach
    public void tearDown() {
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

    private AjReportSaveReqVO newUpdateReq(Long id, String code, String type, Integer version) {
        AjReportSaveReqVO reqVO = newSaveReq(code, type);
        reqVO.setId(id);
        reqVO.setVersion(version);
        return reqVO;
    }

    /**
     * 按编码统计报表行数，绕过逻辑删除过滤
     */
    private int countRows(String reportCode, boolean deleted) {
        return countRows("report_aj_report", reportCode, deleted);
    }

    private int countRows(String table, String reportCode, boolean deleted) {
        String column = "report_aj_report".equals(table) ? "code" : "report_code"; // 报表表自身的编码列是 code，内容表按 report_code 关联
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"" + table + "\""
                + " where \"" + column + "\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    // ========== 新增 ==========

    @Test
    public void testCreateReport_success() {
        // 调用
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));

        // 断言：字段正确落库，下载次数为 0
        AjReportDO report = reportMapper.selectById(id);
        assertEquals("sales", report.getCode());
        assertEquals("销售大屏", report.getName());
        assertEquals(SCREEN, report.getType());
        assertEquals("http://file/a.png", report.getPicUrl());
        assertEquals(0, report.getVersion()); // 数据库默认值
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), report.getStatus());
        assertFalse(report.getDeleted());
        assertEquals(0L, report.getDownloadCount());
        assertNotNull(report.getCreateTime());
    }

    @Test
    public void testCreateReport_keepDisabledStatus() {
        // 准备参数：状态为关闭
        AjReportSaveReqVO reqVO = newSaveReq("sales", SCREEN);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        Long id = reportService.createReport(reqVO);

        // 断言：保持请求中的关闭状态
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), reportMapper.selectById(id).getStatus());
    }

    @Test
    public void testCreateReport_codeDuplicate() {
        // mock 数据：通过 Service 创建报表 sales
        reportService.createReport(newSaveReq("sales", SCREEN));
        // 调用，并断言异常：编码重复（类型不同也算重复）
        assertServiceException(() -> reportService.createReport(newSaveReq("sales", EXCEL)), AJ_REPORT_CODE_DUPLICATE);
        // 关闭的报表同样占用编码
        // mock 数据：再创建一个关闭的报表 off
        AjReportSaveReqVO disabled = newSaveReq("off", SCREEN);
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportService.createReport(disabled);
        // 调用，并断言异常
        assertServiceException(() -> reportService.createReport(newSaveReq("off", SCREEN)), AJ_REPORT_CODE_DUPLICATE);
        // 断言：两个编码各只有一条未删除记录
        assertEquals(1, countRows("sales", false));
        assertEquals(1, countRows("off", false));
    }

    @Test
    public void testSaveReqVO_validation() {
        // 调用，并断言：按请求 VO 的字段约束校验（编码长度、状态与类型取值）
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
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
        // 类型只能是 AjReportTypeEnum 的取值
        assertFalse(validator.validate(newSaveReq("a", "report_unknown")).isEmpty());
        assertTrue(validator.validate(newSaveReq("a", "excel")).isEmpty());
        assertTrue(validator.validate(newSaveReq("a", WORD)).isEmpty());
        AjReportCopyReqVO copyReqVO = new AjReportCopyReqVO();
        copyReqVO.setId(1L);
        copyReqVO.setName("n");
        copyReqVO.setCode(StrUtil.repeat('a', 51));
        assertFalse(validator.validate(copyReqVO).isEmpty());
    }

    // ========== 修改 ==========

    @Test
    public void testUpdateReport_success() {
        // mock 数据：插入报表，版本为数据库默认值 0
        Long id = insertReport(reportMapper, "sales", SCREEN).getId();
        // 准备参数：修改名称、描述、状态
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, 0);
        reqVO.setName("新名称");
        reqVO.setDescription(null);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        reportService.updateReport(reqVO);

        // 断言：字段已更新，版本加 1
        AjReportDO report = reportMapper.selectById(id);
        assertEquals("新名称", report.getName());
        assertEquals("", report.getDescription());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), report.getStatus());
        assertEquals(1, report.getVersion());
        assertEquals("sales", report.getCode());
    }

    @Test
    public void testUpdateReport_versionConflict() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        // 准备参数
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, 0);
        // 调用：先成功修改一次
        reportService.updateReport(reqVO); // 版本变为 1

        // 仍带着旧版本号再改，乐观锁冲突，且不会改动数据
        reqVO.setName("后提交");
        assertServiceException(() -> reportService.updateReport(reqVO), AJ_DATA_VERSION_CONFLICT);
        AjReportDO report = reportMapper.selectById(id);
        assertEquals(1, report.getVersion());
        assertEquals("销售大屏", report.getName());
    }

    @Test
    public void testUpdateReport_versionRequired() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        // 准备参数：版本号为空
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, null);
        // 调用，并断言异常
        assertServiceException(() -> reportService.updateReport(reqVO), AJ_REPORT_VERSION_REQUIRED);
    }

    @Test
    public void testUpdateReport_codeAndTypeImmutable() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        // 调用，并断言异常：修改编码、修改类型均不允许
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales2", SCREEN, 0)),
                AJ_REPORT_IMMUTABLE);
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", EXCEL, 0)),
                AJ_REPORT_IMMUTABLE);
        // 断言：版本未变
        assertEquals(0, reportMapper.selectById(id).getVersion());
    }

    @Test
    public void testUpdateReport_notExists() {
        // 调用，并断言异常：报表不存在
        assertServiceException(() -> reportService.updateReport(newUpdateReq(9999L, "sales", SCREEN, 0)),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testUpdateReport_deletedNotExists() {
        // mock 数据：创建后删除
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        reportService.deleteReport(id);
        // 调用，并断言异常：已删除的报表按不存在处理
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", SCREEN, 0)),
                AJ_REPORT_NOT_EXISTS);
    }

    // ========== 删除 ==========

    @Test
    public void testDeleteReport_screen_cascade() {
        // mock 数据：大屏报表 screen1（含大屏、两个组件、两条分享），以及另一个报表 screen2 的数据
        AjReportDO report = insertReport(reportMapper, "screen1", SCREEN);
        insertDashboard(dashboardMapper, "screen1");
        insertWidget(widgetMapper, "screen1", "widget-text", "{}", 1);
        insertWidget(widgetMapper, "screen1", "widget-text", "{}", 2);
        insertShare(shareMapper, "s1", "screen1", null, LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "s2", "screen1", "abcd", LocalDateTime.now().plusDays(1), "seed2");
        // 其他报表的数据不受影响
        insertReport(reportMapper, "screen2", SCREEN);
        insertDashboard(dashboardMapper, "screen2");
        insertWidget(widgetMapper, "screen2", "widget-text", "{}", 1);
        insertShare(shareMapper, "s3", "screen2", null, LocalDateTime.now().plusDays(1), "seed3");

        // 调用
        reportService.deleteReport(report.getId());

        // 断言
        // 报表逻辑删除：查不到，行仍在
        assertNull(reportMapper.selectById(report.getId()));
        assertEquals(1, countRows("screen1", true));
        assertEquals(0, countRows("screen1", false));
        // 大屏、组件逻辑删除：查不到，行仍在；分享同源保留原样（不删除、令牌种子不变）
        assertNull(dashboardMapper.selectByReportCode("screen1"));
        assertTrue(widgetMapper.selectListByReportCode("screen1").isEmpty());
        assertEquals(1, countRows("report_aj_dashboard", "screen1", true));
        assertEquals(2, countRows("report_aj_dashboard_widget", "screen1", true));
        assertEquals("seed1", shareMapper.selectByCode("s1").getTokenSeed());
        assertEquals("seed2", shareMapper.selectByCode("s2").getTokenSeed());
        assertEquals("abcd", shareMapper.selectByCode("s2").getPassword());
        assertEquals(0, countRows("report_aj_share", "screen1", true));
        assertNotNull(dashboardMapper.selectByReportCode("screen2"));
        assertEquals(1, widgetMapper.selectListByReportCode("screen2").size());
        assertEquals("seed3", shareMapper.selectByCode("s3").getTokenSeed());
        assertEquals(1, countRows("screen2", false));
    }

    @Test
    public void testDeleteReport_excel_cascade() {
        // mock 数据：Excel 报表、Excel 内容和一条分享
        AjReportDO report = insertReport(reportMapper, "excel1", EXCEL);
        insertExcel(excelMapper, "excel1");
        insertShare(shareMapper, "e1", "excel1", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用
        reportService.deleteReport(report.getId());

        // 断言：报表、Excel 内容逻辑删除，分享保留原样
        assertNull(reportMapper.selectById(report.getId()));
        assertEquals(1, countRows("excel1", true));
        assertNull(excelMapper.selectByReportCode("excel1"));
        assertEquals(1, countRows("report_aj_excel", "excel1", true)); // Excel 内容逻辑删除
        assertEquals(0, countRows("report_aj_excel", "excel1", false));
        assertEquals("seed", shareMapper.selectByCode("e1").getTokenSeed()); // 分享同源保留原样

        // 同编码重建：旧 Excel 内容不会挂到新报表上
        reportService.createReport(newSaveReq("excel1", EXCEL));
        assertNull(excelMapper.selectByReportCode("excel1"));
    }

    @Test
    public void testDeleteReport_word_cascade() {
        // mock 数据：Word 报表、Word 内容和一条分享
        AjReportDO report = insertReport(reportMapper, "word1", WORD);
        insertWord(wordMapper, "word1");
        insertShare(shareMapper, "w1", "word1", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用
        reportService.deleteReport(report.getId());

        // 断言：报表、Word 内容逻辑删除，分享保留原样
        assertNull(reportMapper.selectById(report.getId()));
        assertEquals(1, countRows("word1", true));
        assertNull(wordMapper.selectByReportCode("word1"));
        assertEquals(1, countRows("report_aj_word", "word1", true)); // Word 内容逻辑删除
        assertEquals(0, countRows("report_aj_word", "word1", false));
        assertEquals("seed", shareMapper.selectByCode("w1").getTokenSeed()); // 分享同源保留原样

        // 同编码重建：旧 Word 内容不会挂到新报表上
        reportService.createReport(newSaveReq("word1", WORD));
        assertNull(wordMapper.selectByReportCode("word1"));
    }

    @Test
    public void testDeleteReport_word_concurrentFirstSave_noOrphan() throws Exception {
        // mock 数据：Word 报表，还没有内容
        AjReportDO report = insertReport(reportMapper, "word_race", WORD);

        // 调用：首次保存已锁定报表行、还没写内容时，删除报表
        raceSaveAndDelete(report, null);

        // 断言：删除等保存提交后才删内容，报表和刚保存的内容都已删除，不留孤立的 Word 内容
        assertNull(reportMapper.selectById(report.getId()));
        assertEquals(1, countRows("report_aj_word", "word_race", true));
        assertEquals(0, countRows("report_aj_word", "word_race", false));
    }

    @Test
    public void testDeleteReport_word_concurrentUpdate_noOrphan() throws Exception {
        // mock 数据：Word 报表，已有版本 0 的内容
        AjReportDO report = insertReport(reportMapper, "word_race", WORD);
        insertWord(wordMapper, "word_race");

        // 调用：再次保存已锁定报表行、还没更新内容时，删除报表
        raceSaveAndDelete(report, 0);

        // 断言：保存、删除依次完成（不死锁），内容是更新后的版本且已删除
        assertNull(reportMapper.selectById(report.getId()));
        assertEquals(0, countRows("report_aj_word", "word_race", false));
        assertEquals(1, new JdbcTemplate(dataSource).queryForObject("select \"version\" from \"report_aj_word\""
                + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, "word_race", true));
    }

    /**
     * 并发保存 Word 与删除报表：保存先在事务里锁定报表行，删除在保存写内容之前开始；保存与删除都应成功
     *
     * @param version 保存带的版本号：首次保存为 null
     */
    private void raceSaveAndDelete(AjReportDO report, Integer version) throws Exception {
        AjWordSaveReqVO reqVO = new AjWordSaveReqVO();
        reqVO.setReportId(report.getId());
        reqVO.setReportCode(report.getCode());
        reqVO.setContent("{\"id\":\"saved\"}");
        reqVO.setVersion(version);
        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            // 1. 保存：同 saveWord 先锁报表行；停一会儿，让删除在写内容之前开始
            Future<Integer> save = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                reportService.getReportByCodeForUpdate(report.getCode());
                locked.countDown();
                sleepQuietly(300);
                return wordService.saveWord(reqVO);
            }));
            assertTrue(locked.await(5, TimeUnit.SECONDS));
            // 2. 删除：等保存提交后再删内容和报表
            reportService.deleteReport(report.getId());
            assertNotNull(save.get(5, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    public void testDeleteReport_recreateWithSameCode_oldShareKept() {
        // mock 数据：大屏报表、大屏内容和一条分享
        AjReportDO report = insertReport(reportMapper, "same", SCREEN);
        insertDashboard(dashboardMapper, "same");
        AjShareDO share = insertShare(shareMapper, "old", "same", null, LocalDateTime.now().plusDays(1), "seed");

        // 调用：删除报表后用同编码重建
        reportService.deleteReport(report.getId());
        Long newId = reportService.createReport(newSaveReq("same", SCREEN)); // 同编码可重建，不依赖唯一索引

        // 断言：新旧报表并存，旧内容不挂到新报表，旧分享保留
        assertNotEquals(report.getId(), newId);
        assertEquals(1, countRows("same", true));
        assertEquals(1, countRows("same", false));
        assertEquals(newId, reportService.getReportByCode("same").getId()); // 按编码只取到未删除的新报表
        assertNull(dashboardMapper.selectByReportCode("same")); // 旧内容不会挂到新报表上
        // 旧分享同源保留原样，按编码重新指向新报表；访问侧行为见 AjShareAccessServiceImplTest
        assertEquals("seed", shareMapper.selectById(share.getId()).getTokenSeed());
        assertEquals("same", shareMapper.selectByCode("old").getReportCode());
        // 再删再建一次：多条已删除行不冲突
        reportService.deleteReport(newId);
        reportService.createReport(newSaveReq("same", EXCEL));
        assertEquals(2, countRows("same", true));
        assertEquals(1, countRows("same", false));
    }

    @Test
    public void testDeleteReport_notExists() {
        // 调用，并断言异常：报表不存在
        assertServiceException(() -> reportService.deleteReport(9999L), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testDeleteReport_twice() {
        // mock 数据
        AjReportDO report = insertReport(reportMapper, "twice", SCREEN);
        // 调用
        reportService.deleteReport(report.getId());
        // 调用，并断言异常：重复删除按不存在处理
        assertServiceException(() -> reportService.deleteReport(report.getId()), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testDeleteReportList() {
        // mock 数据：大屏、Excel 两个报表各带内容和分享，另有一个保留的报表
        AjReportDO r1 = insertReport(reportMapper, "r1", SCREEN);
        insertDashboard(dashboardMapper, "r1");
        AjReportDO r2 = insertReport(reportMapper, "r2", EXCEL);
        insertExcel(excelMapper, "r2");
        insertShare(shareMapper, "x1", "r1", null, LocalDateTime.now().plusDays(1), "seed");
        insertShare(shareMapper, "x2", "r2", null, LocalDateTime.now().plusDays(1), "seed");
        AjReportDO keep = insertReport(reportMapper, "keep", SCREEN);

        // 调用：批量删除前两个
        reportService.deleteReportList(Arrays.asList(r1.getId(), r2.getId()));

        // 断言：两个报表及其内容逻辑删除，分享保留，保留的报表不受影响
        assertNull(reportMapper.selectById(r1.getId()));
        assertNull(reportMapper.selectById(r2.getId()));
        assertEquals(1, countRows("r1", true));
        assertEquals(1, countRows("r2", true));
        assertNull(dashboardMapper.selectByReportCode("r1"));
        assertNull(excelMapper.selectByReportCode("r2"));
        assertEquals("seed", shareMapper.selectByCode("x1").getTokenSeed());
        assertEquals("seed", shareMapper.selectByCode("x2").getTokenSeed());
        assertNotNull(reportMapper.selectById(keep.getId()));
    }

    // ========== 复制 ==========

    @Test
    public void testCopyReport_screen() {
        // mock 数据：源报表改过两次（版本 2）、关闭、下载过 3 次，验证复制后的版本、状态、下载次数
        AjReportDO source = newReport("src", SCREEN).setName("再改").setGroupName("销售").setAuthor("张三")
                .setDownloadCount(3L).setVersion(2);
        source.setStatus(CommonStatusEnum.DISABLE.getStatus());
        // 源报表、大屏、组件的审计字段固定为其他用户和过去的时间，用于判断复制时是否沿用
        reportMapper.insert(fixSourceAudit(source));
        dashboardMapper.insert(fixSourceAudit(newDashboard("src")));
        widgetMapper.insert(fixSourceAudit(newWidget("src", "widget-a", "{\"setCode\":\"x\"}", 1)));
        widgetMapper.insert(fixSourceAudit(newWidget("src", "widget-b", "{}", 2)));
        // 准备参数：用户 2 登录后复制，只带用户编号和租户编号
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(2L).setTenantId(1L), new MockHttpServletRequest());
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("copy1");

        // 调用
        Long newId = reportService.copyReport(reqVO);

        // 断言：副本沿用源报表内容，版本重置，审计字段为复制人
        AjReportDO copy = reportMapper.selectById(newId);
        assertNotEquals(source.getId(), newId);
        assertEquals("副本", copy.getName());
        assertEquals("copy1", copy.getCode());
        assertEquals(SCREEN, copy.getType());
        assertEquals("销售", copy.getGroupName());
        assertEquals("张三", copy.getAuthor());
        assertEquals(0, copy.getVersion()); // 版本号重置
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), copy.getStatus()); // 状态沿用源报表
        assertEquals(3L, copy.getDownloadCount()); // 与一期一致：下载次数沿用
        assertCopiedAudit(copy, "2"); // 审计字段为复制人，不沿用源报表
        assertFalse(copy.getDeleted());
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("copy1");
        assertNotNull(dashboard);
        assertEquals("标题", dashboard.getTitle());
        assertEquals(0, dashboard.getVersion()); // 版本号重置
        assertCopiedAudit(dashboard, "2"); // 审计字段为复制人
        List<AjDashboardWidgetDO> widgets = widgetMapper.selectListByReportCode("copy1");
        assertEquals(2, widgets.size());
        assertEquals("widget-a", widgets.get(0).getType());
        assertEquals("{\"setCode\":\"x\"}", widgets.get(0).getData());
        assertEquals(1, widgets.get(0).getSort());
        widgets.forEach(widget -> assertCopiedAudit(widget, "2")); // 每个组件的审计字段都为复制人
        // 源报表不受影响
        assertEquals(2, widgetMapper.selectListByReportCode("src").size());
        AjReportDO sourceAfter = reportMapper.selectById(source.getId());
        assertEquals(2, sourceAfter.getVersion());
        assertEquals(SOURCE_USER, sourceAfter.getCreator());
        assertEquals(SOURCE_USER, sourceAfter.getUpdater());
        assertEquals(SOURCE_TIME, sourceAfter.getUpdateTime());
    }

    @Test
    public void testCopyReport_excel() {
        // mock 数据：Excel 源报表和内容，审计字段固定为其他用户和过去的时间
        AjReportDO source = fixSourceAudit(newReport("esrc", EXCEL));
        reportMapper.insert(source);
        // 源 Excel 改过一次（版本 1），验证复制后版本号重置
        AjExcelDO sourceExcel = fixSourceAudit(newExcel("esrc").setContent("[{\"name\":\"s\"}]").setVersion(1));
        excelMapper.insert(sourceExcel);
        // 准备参数：复制人身份由大屏分支验证，这里只看 Excel 分支不沿用源内容的审计字段
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("ecopy");

        // 调用
        Long newId = reportService.copyReport(reqVO);

        // 断言
        assertNotNull(reportMapper.selectById(newId));
        AjExcelDO excel = excelMapper.selectByReportCode("ecopy");
        assertNotNull(excel);
        assertNotEquals(sourceExcel.getId(), excel.getId());
        assertEquals(Arrays.asList("a", "b"), excel.getSetCodes());
        assertEquals("{}", excel.getSetParam());
        assertEquals("[{\"name\":\"s\"}]", excel.getContent());
        assertEquals(0, excel.getVersion()); // 版本号重置
        assertNotEquals(SOURCE_USER, excel.getCreator()); // 审计字段不沿用源内容
        assertNotEquals(SOURCE_USER, excel.getUpdater());
        assertNotEquals(SOURCE_TIME, excel.getCreateTime());
        assertNotEquals(SOURCE_TIME, excel.getUpdateTime());
        assertFalse(excel.getDeleted());
        AjExcelDO sourceExcelAfter = excelMapper.selectByReportCode("esrc"); // 源内容不受影响
        assertEquals(1, sourceExcelAfter.getVersion());
        assertEquals(SOURCE_USER, sourceExcelAfter.getCreator());
        assertEquals(SOURCE_TIME, sourceExcelAfter.getUpdateTime());
    }

    @Test
    public void testCopyReport_word() {
        // mock 数据：Word 源报表和内容，审计字段固定为其他用户和过去的时间
        AjReportDO source = fixSourceAudit(newReport("wsrc", WORD));
        reportMapper.insert(source);
        // 源 Word 改过一次（版本 1），验证复制后版本号重置
        AjWordDO sourceWord = fixSourceAudit(newWord("wsrc").setVersion(1));
        wordMapper.insert(sourceWord);

        // 调用
        Long newId = reportService.copyReport(newCopyReq(source.getId(), "wcopy"));

        // 断言
        assertNotNull(reportMapper.selectById(newId));
        AjWordDO word = wordMapper.selectByReportCode("wcopy");
        assertNotNull(word);
        assertNotEquals(sourceWord.getId(), word.getId());
        assertEquals(Arrays.asList("a", "b"), word.getSetCodes());
        assertEquals("{}", word.getSetParam());
        assertEquals(sourceWord.getContent(), word.getContent());
        assertEquals(0, word.getVersion()); // 版本号重置
        assertNotEquals(SOURCE_USER, word.getCreator()); // 审计字段不沿用源内容
        assertNotEquals(SOURCE_USER, word.getUpdater());
        assertNotEquals(SOURCE_TIME, word.getCreateTime());
        assertNotEquals(SOURCE_TIME, word.getUpdateTime());
        assertFalse(word.getDeleted());
        AjWordDO sourceWordAfter = wordMapper.selectByReportCode("wsrc"); // 源内容不受影响
        assertEquals(1, sourceWordAfter.getVersion());
        assertEquals(SOURCE_USER, sourceWordAfter.getCreator());
        assertEquals(SOURCE_TIME, sourceWordAfter.getUpdateTime());
    }

    @Test
    public void testCopyReport_undesignedAndShareNotCopied() {
        // 未设计的大屏、Excel，各有一条分享；另有未设计的 Word
        // mock 数据
        AjReportDO screen = insertReport(reportMapper, "u_screen", SCREEN);
        AjReportDO excel = insertReport(reportMapper, "u_excel", EXCEL);
        AjReportDO word = insertReport(reportMapper, "u_word", WORD);
        insertShare(shareMapper, "us1", "u_screen", null, LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "ue1", "u_excel", "abcd", LocalDateTime.now().plusDays(1), "seed2");

        // 调用：复制三个未设计内容的报表
        Long screenCopyId = reportService.copyReport(newCopyReq(screen.getId(), "u_screen_copy"));
        Long excelCopyId = reportService.copyReport(newCopyReq(excel.getId(), "u_excel_copy"));
        Long wordCopyId = reportService.copyReport(newCopyReq(word.getId(), "u_word_copy"));

        // 断言
        // 同源：只复制目录，没有设计内容时不生成空的大屏、组件或 Excel；Word 同 Excel
        assertEquals(SCREEN, reportMapper.selectById(screenCopyId).getType());
        assertEquals(EXCEL, reportMapper.selectById(excelCopyId).getType());
        assertEquals(WORD, reportMapper.selectById(wordCopyId).getType());
        assertNull(dashboardMapper.selectByReportCode("u_screen_copy"));
        assertTrue(widgetMapper.selectListByReportCode("u_screen_copy").isEmpty());
        assertNull(excelMapper.selectByReportCode("u_excel_copy"));
        assertNull(wordMapper.selectByReportCode("u_word_copy"));
        // 同源：分享不复制；源报表的分享保持原样
        assertEquals(0L, shareMapper.selectCount(AjShareDO::getReportCode, "u_screen_copy"));
        assertEquals(0L, shareMapper.selectCount(AjShareDO::getReportCode, "u_excel_copy"));
        assertEquals("u_screen", shareMapper.selectByCode("us1").getReportCode());
        assertEquals("u_excel", shareMapper.selectByCode("ue1").getReportCode());
    }

    @Test
    public void testCopyReport_independentModification() {
        // mock 数据：已设计的大屏报表（含组件）和 Excel 报表
        AjReportDO source = insertReport(reportMapper, "i_src", SCREEN);
        insertDashboard(dashboardMapper, "i_src");
        AjDashboardWidgetDO sourceWidget = insertWidget(widgetMapper, "i_src", "widget-a", "{\"setCode\":\"x\"}", 1);
        AjReportDO excelSource = insertReport(reportMapper, "i_esrc", EXCEL);
        insertExcel(excelMapper, "i_esrc");
        // 调用：各复制一份副本
        Long copyId = reportService.copyReport(newCopyReq(source.getId(), "i_copy"));
        Long excelCopyId = reportService.copyReport(newCopyReq(excelSource.getId(), "i_ecopy"));

        // 修改副本目录（改名、关闭）：源报表不变
        AjReportSaveReqVO updateReqVO = newUpdateReq(copyId, "i_copy", SCREEN, 0);
        updateReqVO.setName("副本改名");
        updateReqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportService.updateReport(updateReqVO);
        AjReportDO sourceAfter = reportMapper.selectById(source.getId());
        assertEquals("名称-i_src", sourceAfter.getName());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), sourceAfter.getStatus());
        assertEquals(0, sourceAfter.getVersion());
        assertEquals(1, reportMapper.selectById(copyId).getVersion());
        // 修改源大屏、组件：副本不变
        AjDashboardDO sourceDashboard = dashboardMapper.selectByReportCode("i_src");
        dashboardMapper.updateById(new AjDashboardDO().setTitle("源改标题").setId(sourceDashboard.getId())
                .setVersion(sourceDashboard.getVersion()));
        widgetMapper.updateById(new AjDashboardWidgetDO().setData("{\"setCode\":\"y\"}").setId(sourceWidget.getId()));
        assertEquals("标题", dashboardMapper.selectByReportCode("i_copy").getTitle());
        assertEquals("{\"setCode\":\"x\"}", widgetMapper.selectListByReportCode("i_copy").get(0).getData());
        // 修改副本 Excel：源 Excel 不变
        AjExcelDO copyExcel = excelMapper.selectByReportCode("i_ecopy");
        excelMapper.updateById(new AjExcelDO().setContent("[{\"name\":\"副本\"}]").setId(copyExcel.getId())
                .setVersion(copyExcel.getVersion()));
        assertEquals("[]", excelMapper.selectByReportCode("i_esrc").getContent());
        // 删除副本：源报表及其内容不受影响
        reportService.deleteReport(copyId);
        reportService.deleteReport(excelCopyId);
        assertNotNull(reportMapper.selectById(source.getId()));
        assertEquals("源改标题", dashboardMapper.selectByReportCode("i_src").getTitle());
        assertEquals(1, widgetMapper.selectListByReportCode("i_src").size());
        assertNotNull(excelMapper.selectByReportCode("i_esrc"));
    }

    @Test
    public void testCopyReport_codeDuplicateAndSourceNotExists() {
        // mock 数据
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        // 准备参数：副本编码与源报表重复
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("src");
        // 调用，并断言异常：编码重复
        assertServiceException(() -> reportService.copyReport(reqVO), AJ_REPORT_CODE_DUPLICATE);

        // 准备参数：改为不存在的源报表编号
        reqVO.setId(9999L);
        reqVO.setCode("other");
        // 调用，并断言异常
        assertServiceException(() -> reportService.copyReport(reqVO), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testCopyReport_toDeletedCode() {
        // mock 数据：先创建并删除报表 gone，再创建源报表
        AjReportDO deleted = insertReport(reportMapper, "gone", SCREEN);
        reportService.deleteReport(deleted.getId());
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        // 准备参数：副本编码复用已删除报表的编码
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("gone");

        // 调用
        Long newId = reportService.copyReport(reqVO); // 已删除报表的编码可以复用

        // 断言
        assertEquals(newId, reportService.getReportByCode("gone").getId());
        assertEquals(1, countRows("gone", true));
    }

    @Test
    public void testCopyReport_deletedSourceNotExists() {
        // mock 数据：创建后删除源报表
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        reportService.deleteReport(source.getId());
        // 准备参数
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("copy1");
        // 调用，并断言异常：已删除的源报表按不存在处理
        assertServiceException(() -> reportService.copyReport(reqVO), AJ_REPORT_NOT_EXISTS);
    }

    // ========== 查询 ==========

    @Test
    public void testGetReportPage() {
        // mock 数据：三个未删除报表和一个已删除报表
        insertReport(reportMapper, "sales_a", SCREEN);
        insertReport(reportMapper, "sales_b", EXCEL);
        insertReport(reportMapper, "other", SCREEN);
        AjReportDO deleted = insertReport(reportMapper, "sales_c", SCREEN);
        reportService.deleteReport(deleted.getId());

        // 调用，并断言：按编码模糊匹配，已删除的不出现
        AjReportPageReqVO reqVO = new AjReportPageReqVO();
        reqVO.setCode("sales");
        PageResult<AjReportDO> page = reportService.getReportPage(reqVO);
        assertEquals(2, page.getTotal()); // 已删除的不出现

        // 调用，并断言：再叠加类型过滤
        reqVO.setType(SCREEN);
        page = reportService.getReportPage(reqVO);
        assertEquals(1, page.getTotal());
        assertEquals("sales_a", page.getList().get(0).getCode());

        // 调用，并断言：按名称模糊匹配
        reqVO = new AjReportPageReqVO();
        reqVO.setName("名称-oth");
        assertEquals(1, reportService.getReportPage(reqVO).getTotal());
        // 调用，并断言：按作者模糊匹配
        reqVO = new AjReportPageReqVO();
        reqVO.setAuthor("作");
        assertEquals(3, reportService.getReportPage(reqVO).getTotal());
    }

    @Test
    public void testGetReportByCode() {
        // mock 数据
        AjReportDO report = insertReport(reportMapper, "code1", SCREEN);
        // 调用，并断言：按编码取到；空串、null 返回 null；删除后取不到
        assertEquals(report.getId(), reportService.getReportByCode("code1").getId());
        assertNull(reportService.getReportByCode(""));
        assertNull(reportService.getReportByCode(null));
        reportService.deleteReport(report.getId());
        assertNull(reportService.getReportByCode("code1"));
    }

    // ========== 下载次数 ==========

    @Test
    public void testIncreaseDownloadCount() {
        // mock 数据
        AjReportDO report = insertReport(reportMapper, "dl", SCREEN);
        // 调用：下载两次
        reportService.increaseDownloadCount("dl");
        reportService.increaseDownloadCount("dl");
        // 断言：下载次数累加
        assertEquals(2L, reportMapper.selectById(report.getId()).getDownloadCount());
        // 报表不存在时忽略
        reportService.increaseDownloadCount("none");
    }

    @Test
    public void testIncreaseDownloadCount_notTouchVersionAndUpdateTime() {
        // mock 数据：更新人、更新时间固定为其他用户和过去的时间，下载时如果被刷新就能看出来
        AjReportDO fixed = fixSourceAudit(newReport("dl", SCREEN));
        reportMapper.insert(fixed);
        Long id = fixed.getId();
        AjReportDO before = reportMapper.selectById(id);
        assertEquals(SOURCE_TIME, before.getUpdateTime());
        // 准备参数：下载人 2 已登录，宿主自动填充会尝试写入更新人
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(2L).setTenantId(1L), new MockHttpServletRequest());

        // 调用
        reportService.increaseDownloadCount("dl");

        // 断言：只增加下载次数，不改版本号和更新时间，更新人不变
        AjReportDO after = reportMapper.selectById(id);
        assertEquals(1L, after.getDownloadCount());
        assertEquals(before.getVersion(), after.getVersion()); // 不是编辑：不改版本号
        assertEquals(before.getUpdateTime(), after.getUpdateTime()); // 列表不因下载而重排
        assertEquals(SOURCE_USER, after.getUpdater());
    }

    @Test
    public void testIncreaseDownloadCount_noConflictWithEditor() {
        // mock 数据
        Long id = reportService.createReport(newSaveReq("dl", SCREEN));
        // 编辑人打开详情拿到版本 0，期间别人下载了两次
        Integer editingVersion = reportService.getReport(id).getVersion();
        reportService.increaseDownloadCount("dl");
        reportService.increaseDownloadCount("dl");

        // 调用：编辑人带着打开详情时的版本号提交修改
        AjReportSaveReqVO reqVO = newUpdateReq(id, "dl", SCREEN, editingVersion);
        reqVO.setName("编辑后");
        reportService.updateReport(reqVO); // 不冲突

        // 断言：修改成功，下载次数不被覆盖，版本只加 1
        AjReportDO report = reportMapper.selectById(id);
        assertEquals("编辑后", report.getName());
        assertEquals(2L, report.getDownloadCount()); // 修改不覆盖下载次数
        assertEquals(editingVersion + 1, report.getVersion());
    }

    @Test
    public void testIncreaseDownloadCount_deletedIgnored() {
        // mock 数据：创建后删除报表
        AjReportDO report = insertReport(reportMapper, "dl", SCREEN);
        reportService.deleteReport(report.getId());

        // 调用
        reportService.increaseDownloadCount("dl");

        // 断言：已删除报表的下载次数不变
        Long count = new JdbcTemplate(dataSource).queryForObject(
                "select \"download_count\" from \"report_aj_report\" where \"id\" = ?", Long.class, report.getId());
        assertEquals(0L, count);
    }

    private static final String SCREEN = "screen";
    private static final String EXCEL = "excel";
    private static final String WORD = "word";

    // 复制、下载用例中源记录的审计字段：其他用户、过去的时间
    private static final String SOURCE_USER = "100";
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
        AjReportDO report = newReport(code, type);
        mapper.insert(report);
        return report;
    }

    private static AjDashboardDO newDashboard(String code) {
        return new AjDashboardDO().setReportCode(code).setTitle("标题").setWidth(1920).setHeight(1080)
                .setBackgroundColor("#0d2a42").setBackgroundImageUrl("").setPresetLine("[]").setRefreshSeconds(0);
    }

    private static AjDashboardDO insertDashboard(AjDashboardMapper mapper, String code) {
        AjDashboardDO dashboard = newDashboard(code);
        mapper.insert(dashboard);
        return dashboard;
    }

    private static AjDashboardWidgetDO newWidget(String code, String type, String data, int sort) {
        return new AjDashboardWidgetDO().setReportCode(code).setType(type).setSetup("{}")
                .setData(data).setCollapse("{}").setPosition("{}").setOptions("{}").setSort(sort);
    }

    private static AjDashboardWidgetDO insertWidget(AjDashboardWidgetMapper mapper, String code, String type, String data, int sort) {
        AjDashboardWidgetDO widget = newWidget(code, type, data, sort);
        mapper.insert(widget);
        return widget;
    }

    private static AjExcelDO newExcel(String code) {
        return new AjExcelDO().setReportCode(code).setSetCodes(Arrays.asList("a", "b")).setSetParam("{}").setContent("[]");
    }

    private static AjExcelDO insertExcel(AjExcelMapper mapper, String code) {
        AjExcelDO excel = newExcel(code);
        mapper.insert(excel);
        return excel;
    }

    private static AjWordDO newWord(String code) {
        return new AjWordDO().setReportCode(code).setSetCodes(Arrays.asList("a", "b")).setSetParam("{}")
                .setContent("{\"id\":\"doc\",\"body\":{\"dataStream\":\"正文\\r\\n\"}}");
    }

    private static AjWordDO insertWord(AjWordMapper mapper, String code) {
        AjWordDO word = newWord(code);
        mapper.insert(word);
        return word;
    }

    private static AjShareDO insertShare(AjShareMapper mapper, String shareCode, String reportCode, String password,
                                         LocalDateTime validTime, String seed) {
        AjShareDO share = new AjShareDO().setCode(shareCode).setValidDays(7).setExpireTime(validTime)
                .setTokenSeed(seed).setUrl("/report/aj/share-link/" + shareCode).setPassword(password)
                .setReportCode(reportCode).setReportName("名称-" + reportCode);
        mapper.insert(share);
        return share;
    }

}
