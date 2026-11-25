package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardWidgetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardWidgetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjReportServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({AjReportServiceImpl.class, AjDashboardServiceImpl.class, AjExcelServiceImpl.class, AjShareServiceImpl.class})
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
    private AjShareMapper shareMapper;
    @Resource
    private DataSource dataSource;

    // 删除、复制报表走大屏、Excel、分享各自的 Service；它们其余的依赖与本类无关
    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private Validator beanValidator;
    @MockitoBean
    private AjReportProperties properties;

    @AfterEach
    public void tearDown() {
        AjTestSupport.logout();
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
        AjTestSupport.login(1L, "alice", 1L);
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));

        AjReportDO report = reportMapper.selectById(id);
        assertEquals("sales", report.getCode());
        assertEquals("销售大屏", report.getName());
        assertEquals(SCREEN, report.getType());
        assertEquals("http://file/a.png", report.getPicUrl());
        assertEquals(0, report.getVersion()); // 数据库默认值
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), report.getStatus());
        assertFalse(report.getDeleted());
        assertEquals(0L, report.getDownloadCount());
        assertEquals("1", report.getCreator());
        assertEquals("1", report.getUpdater());
        assertNotNull(report.getCreateTime());
    }

    @Test
    public void testCreateReport_keepDisabledStatus() {
        AjReportSaveReqVO reqVO = newSaveReq("sales", SCREEN);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        Long id = reportService.createReport(reqVO);

        assertEquals(CommonStatusEnum.DISABLE.getStatus(), reportMapper.selectById(id).getStatus());
    }

    @Test
    public void testCreateReport_codeDuplicate() {
        reportService.createReport(newSaveReq("sales", SCREEN));
        assertServiceException(() -> reportService.createReport(newSaveReq("sales", EXCEL)), AJ_REPORT_CODE_DUPLICATE);
        // 关闭的报表同样占用编码
        AjReportSaveReqVO disabled = newSaveReq("off", SCREEN);
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportService.createReport(disabled);
        assertServiceException(() -> reportService.createReport(newSaveReq("off", SCREEN)), AJ_REPORT_CODE_DUPLICATE);
        assertEquals(1, countRows("sales", false));
        assertEquals(1, countRows("off", false));
    }

    @Test
    public void testSaveReqVO_validation() {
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
        AjReportCopyReqVO copyReqVO = new AjReportCopyReqVO();
        copyReqVO.setId(1L);
        copyReqVO.setName("n");
        copyReqVO.setCode(StrUtil.repeat('a', 51));
        assertFalse(validator.validate(copyReqVO).isEmpty());
    }

    // ========== 修改 ==========

    @Test
    public void testUpdateReport_success() {
        AjTestSupport.login(1L, "alice", 1L);
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        AjTestSupport.login(2L, "bob", 1L);
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, 0);
        reqVO.setName("新名称");
        reqVO.setDescription(null);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        reportService.updateReport(reqVO);

        AjReportDO report = reportMapper.selectById(id);
        assertEquals("新名称", report.getName());
        assertEquals("", report.getDescription());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), report.getStatus());
        assertEquals(1, report.getVersion());
        assertEquals("sales", report.getCode());
        assertEquals("1", report.getCreator());
        assertEquals("2", report.getUpdater());
    }

    @Test
    public void testUpdateReport_versionConflict() {
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, 0);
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
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        AjReportSaveReqVO reqVO = newUpdateReq(id, "sales", SCREEN, null);
        assertServiceException(() -> reportService.updateReport(reqVO), AJ_REPORT_VERSION_REQUIRED);
    }

    @Test
    public void testUpdateReport_codeAndTypeImmutable() {
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales2", SCREEN, 0)),
                AJ_REPORT_IMMUTABLE);
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", EXCEL, 0)),
                AJ_REPORT_IMMUTABLE);
        assertEquals(0, reportMapper.selectById(id).getVersion());
    }

    @Test
    public void testUpdateReport_notExists() {
        assertServiceException(() -> reportService.updateReport(newUpdateReq(9999L, "sales", SCREEN, 0)),
                AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testUpdateReport_deletedNotExists() {
        Long id = reportService.createReport(newSaveReq("sales", SCREEN));
        reportService.deleteReport(id);
        assertServiceException(() -> reportService.updateReport(newUpdateReq(id, "sales", SCREEN, 0)),
                AJ_REPORT_NOT_EXISTS);
    }

    // ========== 删除 ==========

    @Test
    public void testDeleteReport_screen_cascade() {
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

        reportService.deleteReport(report.getId());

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
        AjReportDO report = insertReport(reportMapper, "excel1", EXCEL);
        insertExcel(excelMapper, "excel1");
        insertShare(shareMapper, "e1", "excel1", null, LocalDateTime.now().plusDays(1), "seed");

        reportService.deleteReport(report.getId());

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
    public void testDeleteReport_recreateWithSameCode_oldShareKept() {
        AjReportDO report = insertReport(reportMapper, "same", SCREEN);
        insertDashboard(dashboardMapper, "same");
        AjShareDO share = insertShare(shareMapper, "old", "same", null, LocalDateTime.now().plusDays(1), "seed");

        reportService.deleteReport(report.getId());
        Long newId = reportService.createReport(newSaveReq("same", SCREEN)); // 同编码可重建，不依赖唯一索引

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
        assertServiceException(() -> reportService.deleteReport(9999L), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testDeleteReport_twice() {
        AjReportDO report = insertReport(reportMapper, "twice", SCREEN);
        reportService.deleteReport(report.getId());
        assertServiceException(() -> reportService.deleteReport(report.getId()), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testDeleteReportList() {
        AjReportDO r1 = insertReport(reportMapper, "r1", SCREEN);
        insertDashboard(dashboardMapper, "r1");
        AjReportDO r2 = insertReport(reportMapper, "r2", EXCEL);
        insertExcel(excelMapper, "r2");
        insertShare(shareMapper, "x1", "r1", null, LocalDateTime.now().plusDays(1), "seed");
        insertShare(shareMapper, "x2", "r2", null, LocalDateTime.now().plusDays(1), "seed");
        AjReportDO keep = insertReport(reportMapper, "keep", SCREEN);

        reportService.deleteReportList(Arrays.asList(r1.getId(), r2.getId()));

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
        AjTestSupport.login(1L, "alice", 1L);
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        // 源报表改两次（版本 2）、关闭、下载过 3 次，验证复制后的版本、状态、下载次数
        AjReportSaveReqVO updateReqVO = newUpdateReq(source.getId(), "src", SCREEN, 0);
        updateReqVO.setName("改一次");
        reportService.updateReport(updateReqVO);
        updateReqVO.setVersion(1);
        updateReqVO.setName("再改");
        updateReqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reportService.updateReport(updateReqVO);
        for (int i = 0; i < 3; i++) {
            reportService.increaseDownloadCount("src");
        }
        insertDashboard(dashboardMapper, "src");
        insertWidget(widgetMapper, "src", "widget-a", "{\"setCode\":\"x\"}", 1);
        insertWidget(widgetMapper, "src", "widget-b", "{}", 2);
        AjTestSupport.login(2L, "bob", 1L);
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("copy1");

        Long newId = reportService.copyReport(reqVO);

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
        assertEquals("2", copy.getCreator()); // 审计字段为复制人，不沿用源报表
        assertEquals("2", copy.getUpdater());
        assertFalse(copy.getDeleted());
        AjDashboardDO dashboard = dashboardMapper.selectByReportCode("copy1");
        assertNotNull(dashboard);
        assertEquals("标题", dashboard.getTitle());
        assertEquals(0, dashboard.getVersion()); // 版本号重置
        assertEquals("2", dashboard.getCreator()); // 审计字段为复制人
        List<AjDashboardWidgetDO> widgets = widgetMapper.selectListByReportCode("copy1");
        assertEquals(2, widgets.size());
        assertEquals("widget-a", widgets.get(0).getType());
        assertEquals("{\"setCode\":\"x\"}", widgets.get(0).getData());
        assertEquals("2", widgets.get(0).getCreator());
        assertEquals(1, widgets.get(0).getSort());
        // 源报表不受影响
        assertEquals(2, widgetMapper.selectListByReportCode("src").size());
        AjReportDO sourceAfter = reportMapper.selectById(source.getId());
        assertEquals(2, sourceAfter.getVersion());
        assertEquals("1", sourceAfter.getCreator());
    }

    @Test
    public void testCopyReport_excel() {
        AjTestSupport.login(1L, "alice", 1L);
        AjReportDO source = insertReport(reportMapper, "esrc", EXCEL);
        AjExcelDO sourceExcel = insertExcel(excelMapper, "esrc");
        // 源 Excel 改过一次（版本 1），验证复制后版本号重置
        excelMapper.updateById(new AjExcelDO().setContent("[{\"name\":\"s\"}]").setId(sourceExcel.getId()).setVersion(0));
        AjTestSupport.login(2L, "bob", 1L);
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("ecopy");

        Long newId = reportService.copyReport(reqVO);

        assertNotNull(reportMapper.selectById(newId));
        AjExcelDO excel = excelMapper.selectByReportCode("ecopy");
        assertNotNull(excel);
        assertNotEquals(sourceExcel.getId(), excel.getId());
        assertEquals(Arrays.asList("a", "b"), excel.getSetCodes());
        assertEquals("{}", excel.getSetParam());
        assertEquals("[{\"name\":\"s\"}]", excel.getContent());
        assertEquals(0, excel.getVersion()); // 版本号重置
        assertEquals("2", excel.getCreator()); // 审计字段为复制人
        assertFalse(excel.getDeleted());
        assertEquals(1, excelMapper.selectByReportCode("esrc").getVersion()); // 源内容不受影响
    }

    @Test
    public void testCopyReport_undesignedAndShareNotCopied() {
        // 未设计的大屏、Excel，各有一条分享
        AjReportDO screen = insertReport(reportMapper, "u_screen", SCREEN);
        AjReportDO excel = insertReport(reportMapper, "u_excel", EXCEL);
        insertShare(shareMapper, "us1", "u_screen", null, LocalDateTime.now().plusDays(1), "seed1");
        insertShare(shareMapper, "ue1", "u_excel", "abcd", LocalDateTime.now().plusDays(1), "seed2");

        Long screenCopyId = reportService.copyReport(newCopyReq(screen.getId(), "u_screen_copy"));
        Long excelCopyId = reportService.copyReport(newCopyReq(excel.getId(), "u_excel_copy"));

        // 同源：只复制目录，没有设计内容时不生成空的大屏、组件或 Excel
        assertEquals(SCREEN, reportMapper.selectById(screenCopyId).getType());
        assertEquals(EXCEL, reportMapper.selectById(excelCopyId).getType());
        assertNull(dashboardMapper.selectByReportCode("u_screen_copy"));
        assertTrue(widgetMapper.selectListByReportCode("u_screen_copy").isEmpty());
        assertNull(excelMapper.selectByReportCode("u_excel_copy"));
        // 同源：分享不复制；源报表的分享保持原样
        assertEquals(0L, shareMapper.selectCount(AjShareDO::getReportCode, "u_screen_copy"));
        assertEquals(0L, shareMapper.selectCount(AjShareDO::getReportCode, "u_excel_copy"));
        assertEquals("u_screen", shareMapper.selectByCode("us1").getReportCode());
        assertEquals("u_excel", shareMapper.selectByCode("ue1").getReportCode());
    }

    @Test
    public void testCopyReport_independentModification() {
        AjReportDO source = insertReport(reportMapper, "i_src", SCREEN);
        insertDashboard(dashboardMapper, "i_src");
        AjDashboardWidgetDO sourceWidget = insertWidget(widgetMapper, "i_src", "widget-a", "{\"setCode\":\"x\"}", 1);
        AjReportDO excelSource = insertReport(reportMapper, "i_esrc", EXCEL);
        insertExcel(excelMapper, "i_esrc");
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
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("src");
        assertServiceException(() -> reportService.copyReport(reqVO), AJ_REPORT_CODE_DUPLICATE);

        reqVO.setId(9999L);
        reqVO.setCode("other");
        assertServiceException(() -> reportService.copyReport(reqVO), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testCopyReport_toDeletedCode() {
        AjReportDO deleted = insertReport(reportMapper, "gone", SCREEN);
        reportService.deleteReport(deleted.getId());
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("gone");

        Long newId = reportService.copyReport(reqVO); // 已删除报表的编码可以复用

        assertEquals(newId, reportService.getReportByCode("gone").getId());
        assertEquals(1, countRows("gone", true));
    }

    @Test
    public void testCopyReport_deletedSourceNotExists() {
        AjReportDO source = insertReport(reportMapper, "src", SCREEN);
        reportService.deleteReport(source.getId());
        AjReportCopyReqVO reqVO = new AjReportCopyReqVO();
        reqVO.setId(source.getId());
        reqVO.setName("副本");
        reqVO.setCode("copy1");
        assertServiceException(() -> reportService.copyReport(reqVO), AJ_REPORT_NOT_EXISTS);
    }

    // ========== 查询 ==========

    @Test
    public void testGetReportPage() {
        insertReport(reportMapper, "sales_a", SCREEN);
        insertReport(reportMapper, "sales_b", EXCEL);
        insertReport(reportMapper, "other", SCREEN);
        AjReportDO deleted = insertReport(reportMapper, "sales_c", SCREEN);
        reportService.deleteReport(deleted.getId());

        AjReportPageReqVO reqVO = new AjReportPageReqVO();
        reqVO.setCode("sales");
        PageResult<AjReportDO> page = reportService.getReportPage(reqVO);
        assertEquals(2, page.getTotal()); // 已删除的不出现

        reqVO.setType(SCREEN);
        page = reportService.getReportPage(reqVO);
        assertEquals(1, page.getTotal());
        assertEquals("sales_a", page.getList().get(0).getCode());

        reqVO = new AjReportPageReqVO();
        reqVO.setName("名称-oth");
        assertEquals(1, reportService.getReportPage(reqVO).getTotal());
        reqVO = new AjReportPageReqVO();
        reqVO.setAuthor("作");
        assertEquals(3, reportService.getReportPage(reqVO).getTotal());
    }

    @Test
    public void testGetReportByCode() {
        AjReportDO report = insertReport(reportMapper, "code1", SCREEN);
        assertEquals(report.getId(), reportService.getReportByCode("code1").getId());
        assertNull(reportService.getReportByCode(""));
        assertNull(reportService.getReportByCode(null));
        reportService.deleteReport(report.getId());
        assertNull(reportService.getReportByCode("code1"));
    }

    // ========== 下载次数 ==========

    @Test
    public void testIncreaseDownloadCount() {
        AjReportDO report = insertReport(reportMapper, "dl", SCREEN);
        reportService.increaseDownloadCount("dl");
        reportService.increaseDownloadCount("dl");
        assertEquals(2L, reportMapper.selectById(report.getId()).getDownloadCount());
        // 报表不存在时忽略
        reportService.increaseDownloadCount("none");
    }

    @Test
    public void testIncreaseDownloadCount_notTouchVersionAndUpdateTime() throws Exception {
        AjTestSupport.login(1L, "alice", 1L);
        Long id = reportService.createReport(newSaveReq("dl", SCREEN));
        AjReportDO before = reportMapper.selectById(id);
        Thread.sleep(20);
        AjTestSupport.login(2L, "bob", 1L);

        reportService.increaseDownloadCount("dl");

        AjReportDO after = reportMapper.selectById(id);
        assertEquals(1L, after.getDownloadCount());
        assertEquals(before.getVersion(), after.getVersion()); // 不是编辑：不改版本号
        assertEquals(before.getUpdateTime(), after.getUpdateTime()); // 列表不因下载而重排
        assertEquals("1", after.getUpdater());
    }

    @Test
    public void testIncreaseDownloadCount_noConflictWithEditor() {
        Long id = reportService.createReport(newSaveReq("dl", SCREEN));
        // 编辑人打开详情拿到版本 0，期间别人下载了两次
        Integer editingVersion = reportService.getReport(id).getVersion();
        reportService.increaseDownloadCount("dl");
        reportService.increaseDownloadCount("dl");

        AjReportSaveReqVO reqVO = newUpdateReq(id, "dl", SCREEN, editingVersion);
        reqVO.setName("编辑后");
        reportService.updateReport(reqVO); // 不冲突

        AjReportDO report = reportMapper.selectById(id);
        assertEquals("编辑后", report.getName());
        assertEquals(2L, report.getDownloadCount()); // 修改不覆盖下载次数
        assertEquals(editingVersion + 1, report.getVersion());
    }

    @Test
    public void testIncreaseDownloadCount_deletedIgnored() {
        AjReportDO report = insertReport(reportMapper, "dl", SCREEN);
        reportService.deleteReport(report.getId());

        reportService.increaseDownloadCount("dl");

        Long count = new JdbcTemplate(dataSource).queryForObject(
                "select \"download_count\" from \"report_aj_report\" where \"id\" = ?", Long.class, report.getId());
        assertEquals(0L, count);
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

    private static AjDashboardDO insertDashboard(AjDashboardMapper mapper, String code) {
        AjDashboardDO dashboard = new AjDashboardDO().setReportCode(code).setTitle("标题").setWidth(1920).setHeight(1080)
                .setBackgroundColor("#0d2a42").setBackgroundImageUrl("").setPresetLine("[]").setRefreshSeconds(0);
        mapper.insert(dashboard);
        return dashboard;
    }

    private static AjDashboardWidgetDO insertWidget(AjDashboardWidgetMapper mapper, String code, String type, String data, int sort) {
        AjDashboardWidgetDO widget = new AjDashboardWidgetDO().setReportCode(code).setType(type).setSetup("{}")
                .setData(data).setCollapse("{}").setPosition("{}").setOptions("{}").setSort(sort);
        mapper.insert(widget);
        return widget;
    }

    private static AjExcelDO insertExcel(AjExcelMapper mapper, String code) {
        AjExcelDO excel = new AjExcelDO().setReportCode(code).setSetCodes(Arrays.asList("a", "b")).setSetParam("{}").setContent("[]");
        mapper.insert(excel);
        return excel;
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
