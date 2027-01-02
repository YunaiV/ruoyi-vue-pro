package cn.iocoder.yudao.module.report.service.ajreport.document;

import cn.hutool.core.codec.Base64;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.AjDocumentController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.AjShareAccessController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfImporter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfImporterTest;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentExcelHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentPdfHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentWordHandler;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.print.AjPrintService;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtensionConfig;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_DESIGN;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_SHARE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDocumentServiceImpl} 的单元测试：H2
 *
 * 跨租户的用例见 @Nested 分组 {@link TenantTest}；匿名分享的跨层链路见 @Nested 分组 {@link ShareTest}。
 * 底图 PDF 由 {@link AjPdfImporterTest#basePdf(boolean)} 现场生成；画文字的用例要系统里有中文字体，找不到时跳过
 *
 * @author 芋道源码
 */
@Import({AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjReportServiceImpl.class, AjDocumentController.class, AjDocumentPdfTest.PropertiesConfig.class})
@SpringExtensionConfig(useTestClassScopedExtensionContext = true)
public class AjDocumentPdfTest extends BaseDbUnitTest {

    /**
     * 本租户编号
     */
    private static final Long TENANT_ID = 2L;
    /**
     * 其它租户编号
     */
    private static final Long OTHER_TENANT_ID = 3L;

    /**
     * 报表编码
     */
    private static final String REPORT_CODE = "pdf_invoice";
    /**
     * 报表类型：PDF
     */
    private static final String PDF = "pdf";
    /**
     * 查询参数
     */
    private static final String SET_PARAM = "{\"order\":{\"orderNo\":\"A001\"}}";
    /**
     * PDF 快照：字段顺序、空白、未知键按原样保存，读取时逐字节相同
     */
    private static final String PDF_JSON = "{\"schema\":\"univer-pdf-unit\", \"id\":\"pdf-1\",\"x-unknown\":{\"k\":[1,2.50,null]}}";

    @Resource
    private AjDocumentServiceImpl documentService;
    @Resource
    private AjDocumentController documentController;
    @Resource
    private AjDocumentPdfHandler pdfHandler;
    @MockitoSpyBean
    private AjReportServiceImpl reportService;
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private DataSource dataSource;

    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private AjShareService shareService;

    @BeforeEach
    public void setUp() {
        // 原来的后台用例隐含「有设计权限」：这里显式授予，没有设计权限的用例再改成 false
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
    }

    @AfterEach
    public void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    private AjReportDO insertReport(String code, String type) {
        AjReportDO report = AjReportDO.builder().name("发票套打").code(code).groupName("演示").type(type).build();
        reportMapper.insert(report);
        return report;
    }

    private AjDocumentDesignReqVO saveReq(String code, List<String> setCodes, String setParam, String content, Integer version) {
        AjReportDO report = reportMapper.selectMetaByCode(code);
        AjDocumentDesignReqVO reqVO = new AjDocumentDesignReqVO();
        reqVO.setReportId(report != null ? report.getId() : null);
        reqVO.setReportCode(code);
        reqVO.setSetCodes(setCodes);
        reqVO.setSetParam(setParam);
        reqVO.setContent(content);
        reqVO.setVersion(version);
        return reqVO;
    }

    private static AjDocumentPreviewReqVO previewReq(String reportCode, String setParam) {
        AjDocumentPreviewReqVO reqVO = new AjDocumentPreviewReqVO();
        reqVO.setReportCode(reportCode);
        reqVO.setSetParam(setParam);
        return reqVO;
    }

    private static Map<String, Object> params(String... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    /**
     * 报表当前的版本号：设计器打开时从详情里拿到，保存时带回；从未保存过内容的报表通常是 0
     */
    private Integer version(String code) {
        return reportMapper.selectMetaByCode(code).getVersion();
    }

    /**
     * 报表编号：匿名分享按校验令牌时确认的编号取内容
     */
    private Long id(String code) {
        return reportMapper.selectMetaByCode(code).getId();
    }

    /**
     * 带内容读出 PDF 报表行
     */
    private AjReportDO selectReport(String code) {
        return reportMapper.selectWithContentByCode(code, Collections.singletonList(PDF));
    }

    /**
     * 绕过保存校验，直接把内容写在报表行上（模拟库里已有的、浏览器端导入的快照）
     */
    private void writeContent(String code, String content) {
        reportMapper.update(new AjReportDO().setContent(content), new LambdaUpdateWrapper<AjReportDO>().eq(AjReportDO::getCode, code));
    }

    /**
     * 按报表编码统计已保存过内容的未删除报表行数：内容与报表在同一行，没保存过内容的行不算
     */
    private int countContentRows(String reportCode) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = false and \"content\" is not null", Integer.class, reportCode);
    }

    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    private static void mockLogin(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue()),
                new MockHttpServletRequest());
    }

    /**
     * 套打模板：底图两页，第 1 页叠加客户、单号、明细表；另引用未登记的数据集 other
     */
    static String templateJson() throws Exception {
        JSONObject snapshot = JSON.parseObject(new String(JSON.toJSONBytes(
                AjPdfImporter.read(AjPdfImporterTest.basePdf(false), "invoice.pdf")
                        .getSnapshot()), StandardCharsets.UTF_8));
        String pageId = snapshot.getJSONObject("document").getJSONArray("pageOrder").getString(0);
        JSONObject elements = snapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(pageId);
        JSONArray order = snapshot.getJSONObject("editState").getJSONObject("elementOrderByPage").getJSONArray(pageId);
        JSONObject customer = new JSONObject().fluentPut("id", "customer").fluentPut("type", "text").fluentPut("content", "客户：${order.customer}")
                .fluentPut("transform", new JSONObject().fluentPut("left", 50).fluentPut("top", 120).fluentPut("width", 300).fluentPut("height", 24));
        JSONObject orderNo = new JSONObject().fluentPut("id", "orderNo").fluentPut("type", "text").fluentPut("content", "")
                .fluentPut("bindingField", "order.orderNo").fluentPut("style", new JSONObject().fluentPut("fontSize", 14))
                .fluentPut("transform", new JSONObject().fluentPut("left", 50).fluentPut("top", 150).fluentPut("width", 300).fluentPut("height", 24));
        JSONObject other = new JSONObject().fluentPut("id", "other").fluentPut("type", "text").fluentPut("content", "${other.x}")
                .fluentPut("transform", new JSONObject().fluentPut("left", 50).fluentPut("top", 180).fluentPut("width", 300).fluentPut("height", 24));
        JSONObject table = new JSONObject().fluentPut("id", "items").fluentPut("type", "table").fluentPut("bindingField", "items")
                .fluentPut("columns", JSONArray.of(new JSONObject().fluentPut("header", "品名").fluentPut("field", "name").fluentPut("widthRatio", 2),
                        new JSONObject().fluentPut("header", "金额").fluentPut("field", "amount").fluentPut("format", "currency")))
                .fluentPut("transform", new JSONObject().fluentPut("left", 50).fluentPut("top", 220).fluentPut("width", 400).fluentPut("height", 200));
        for (JSONObject element : Arrays.asList(customer, orderNo, other, table)) {
            elements.put(element.getString("id"), element);
            order.add(element.getString("id"));
        }
        snapshot.getJSONObject("metadata").fluentPut("sampleData", new JSONObject().fluentPut("order.customer", "示例客户"));
        return snapshot.toJSONString();
    }

    private void mockData() {
        when(dataSetService.getDataSetDataPage(eq("order"), any())).thenReturn(new PageResult<>(Collections.singletonList(
                new JSONObject().fluentPut("customer", "张三").fluentPut("orderNo", "INV-2026-001")), 0L));
        when(dataSetService.getDataSetDataPage(eq("items"), any())).thenReturn(new PageResult<>(Arrays.asList(
                new JSONObject().fluentPut("name", "钢笔").fluentPut("amount", 1234.5),
                new JSONObject().fluentPut("name", "笔记本").fluentPut("amount", 20)), 0L));
    }

    private String saveTemplate(String setParam) throws Exception {
        insertReport(REPORT_CODE, PDF);
        String template = templateJson();
        documentService.designDocument(saveReq(REPORT_CODE, Arrays.asList("order", "items"), setParam, template, 0));
        return template;
    }

    @Test
    public void testGetPdfController_notSavedYet_basicInfoThenSavedContent() {
        // mock 数据：新建的 PDF 报表还没有内容；另有 Word 报表、大屏
        AjReportDO report = insertReport(REPORT_CODE, PDF);
        insertReport("word_demo", "word");
        insertReport("screen_demo", "screen");

        // 调用：读未保存内容的 PDF 报表
        AjDocumentDesignRespVO unsaved = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 断言：报表编号、编码、名称、类型和报表当前的版本号照常返回，内容、数据集、参数为空
        assertEquals(report.getId(), unsaved.getReportId());
        assertEquals(REPORT_CODE, unsaved.getReportCode());
        assertEquals("发票套打", unsaved.getReportName());
        assertEquals(PDF, unsaved.getReportType());
        assertEquals(0, unsaved.getVersion());
        assertNull(unsaved.getContent());
        assertNull(unsaved.getSetCodes());
        assertNull(unsaved.getSetParam());
        // 断言：报表不存在、不是数据报表（大屏）时返回 null
        assertNull(documentController.getDocumentDesign("no_such_code").getData());
        assertNull(documentController.getDocumentDesign("screen_demo").getData());
        // 断言：接口不分类型，Word 报表的编码按库里的类型返回；页面按 reportType 判断是不是本设计器的报表
        assertEquals("word", documentController.getDocumentDesign("word_demo").getData().getReportType());

        // 调用：带报表当前的版本号首次保存，再读取
        Integer version = documentController.designDocument(saveReq(REPORT_CODE, Collections.singletonList("order"), SET_PARAM, PDF_JSON,
                unsaved.getVersion())).getData();
        AjDocumentDesignRespVO saved = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 断言：原样返回内容、版本号、报表信息
        assertEquals(1, version);
        assertEquals(PDF_JSON, saved.getContent());
        assertEquals(Collections.singletonList("order"), saved.getSetCodes());
        assertEquals(SET_PARAM, saved.getSetParam());
        assertEquals(1, saved.getVersion());
        assertEquals(report.getId(), saved.getReportId());
        assertEquals(PDF, saved.getReportType());
    }

    @Test
    public void testSavePdf_versionConflictAndValidation() {
        // mock 数据：登记 PDF 报表、Word 报表、大屏
        insertReport(REPORT_CODE, PDF);
        insertReport("word_demo", "word");
        insertReport("screen_demo", "screen");

        // 调用：首次保存（带当前的版本号 0）、带版本号更新
        Integer firstVersion = documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0));
        Integer secondVersion = documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"B\"}", 1));
        // 断言：版本号递增
        assertEquals(1, firstVersion);
        assertEquals(2, secondVersion);
        assertEquals("{\"id\":\"B\"}", documentService.getDocumentDesign(REPORT_CODE).getContent());

        // 调用，并断言异常：版本号过期；不带版本号（从未保存过的报表也一样）
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 1)), AJ_DATA_VERSION_CONFLICT);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, null)), AJ_REPORT_VERSION_REQUIRED);

        // 调用，并断言异常：报表编号不一致（删除后同编码重建）、没带报表编号，报表不存在、不是数据报表（大屏）；
        // Word 报表按库里的类型由 Word 的处理类校验内容（错误码是 Word 的），请求不指定类型
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 2).setReportId(-1L)),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 2).setReportId(null)),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.designDocument(saveReq("no_such_code", null, null, PDF_JSON, 0)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.designDocument(saveReq("screen_demo", null, null, PDF_JSON, 0)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.designDocument(saveReq("word_demo", null, null, "{'a':1}", 0)), AJ_WORD_JSON_INVALID);

        // 调用，并断言异常：内容不是严格 JSON 对象、查询参数不是对象
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, "[1]", 2)), AJ_PDF_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, "{'a':1}", 2)), AJ_PDF_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, "{} x", 2)), AJ_PDF_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, "{\"a\":1}", PDF_JSON, 2)),
                AJ_PDF_SET_PARAM_INVALID, "数据集 a 的参数不是 JSON 对象");
        // 断言：失败的保存没有改动内容
        assertEquals(2, documentService.getDocumentDesign(REPORT_CODE).getVersion());
        assertEquals("{\"id\":\"B\"}", documentService.getDocumentDesign(REPORT_CODE).getContent());
    }

    @Test
    public void testSavePdf_firstSaveRace_secondWithOldVersionConflicts() {
        // mock 数据：登记报表，还没有内容；两个设计器打开时都是版本 0，A 先首次保存
        insertReport(REPORT_CODE, PDF);
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0)));

        // 调用，并断言异常：B 也带着版本 0 保存，冲突，不覆盖 A
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"B\"}", 0)),
                AJ_DATA_VERSION_CONFLICT);
        // 断言
        assertEquals(PDF_JSON, selectReport(REPORT_CODE).getContent());
        assertEquals(1, countContentRows(REPORT_CODE));
    }

    @Test
    public void testSavePdf_updateReportBasicInfo_staleDesignerConflicts() {
        // mock 数据：报表已保存内容（版本 1）；设计器 A 打开了版本 1
        AjReportDO report = insertReport(REPORT_CODE, PDF);
        documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0));
        AjDocumentDesignRespVO opened = documentController.getDocumentDesign(REPORT_CODE).getData();
        assertEquals(1, opened.getVersion());

        // 调用：另一个人修改了报表的基本信息，版本号加一
        AjReportSaveReqVO updateReqVO = new AjReportSaveReqVO();
        updateReqVO.setId(report.getId());
        updateReqVO.setCode(REPORT_CODE);
        updateReqVO.setType(PDF);
        updateReqVO.setName("发票套打（改名）");
        updateReqVO.setVersion(1);
        reportService.updateReport(updateReqVO, Collections.singletonList(PDF));
        assertEquals(2, version(REPORT_CODE));
        // 断言：旧设计页面 A 带着版本 1 保存，冲突，内容没被覆盖
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"A\"}", opened.getVersion())),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(PDF_JSON, selectReport(REPORT_CODE).getContent());
        // 断言：重新打开拿到新版本后可以保存
        assertEquals(3, documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"A\"}", version(REPORT_CODE))));
    }

    @Test
    public void testSavePdf_reportRecreated_staleDesignerRejected() {
        // mock 数据：旧报表已保存（版本 1）；旧设计器 A 打开了已保存的内容
        AjReportDO oldReport = insertReport(REPORT_CODE, PDF);
        documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0));
        AjDocumentDesignRespVO stale = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 删除报表后同编码重建
        reportService.deleteReport(oldReport.getId(), Collections.singletonList(PDF));
        assertNull(documentService.getDocumentDesign(REPORT_CODE));
        assertEquals(1, countRows(REPORT_CODE, true));
        AjReportDO newReport = insertReport(REPORT_CODE, PDF);

        // 调用，并断言异常：旧设计器带旧报表编号保存，拒绝，不在新报表上建内容
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, "{}", 0).setReportId(oldReport.getId())),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用：新设计器首次保存，版本号 0 到 1，与旧设计器手上的版本号相同
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"new\"}", 0)));
        assertEquals(1, stale.getVersion());
        // 调用，并断言异常：旧设计器带旧报表编号、同样的版本号保存，拒绝，新内容不被覆盖
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, stale.getContent(), stale.getVersion())
                .setReportId(stale.getReportId())), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals("{\"id\":\"new\"}", documentService.getDocumentDesign(REPORT_CODE).getContent());
        // 断言：新设计器带新报表编号继续保存
        assertEquals(2, documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"new2\"}", 1).setReportId(newReport.getId())));
    }

    @Test
    public void testSavePdf_outOfViewScope_rejected() {
        // mock 数据：只指定用户 999 可见的 PDF 报表；当前登录用户 101 不在范围内，也不是创建人、管理员
        reportMapper.insert(AjReportDO.builder().name("发票套打").code(REPORT_CODE).type(PDF)
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build());
        mockLogin(101L);

        // 调用，并断言异常：范围外拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0)), AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用：指定的用户可以保存
        mockLogin(999L);
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0)));
    }

    // 按编号查询数据报表基本信息（getDocument）原来没有服务测试，补在这里
    @Test
    public void testGetDocument_basicInfoAndViewScope() {
        // mock 数据：只指定用户 999、角色 3 可见的 PDF 报表；另有一张大屏
        AjReportDO report = AjReportDO.builder().name("发票套打").code(REPORT_CODE).type(PDF)
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L))
                .viewRoleIds(Collections.singletonList(3L)).build();
        reportMapper.insert(report);
        AjReportDO screen = insertReport("screen_demo", "screen");

        // 调用：指定的用户按编号读
        mockLogin(999L);
        AjReportRespVO respVO = documentService.getDocument(report.getId());
        // 断言：基本信息、可见范围、版本号
        assertEquals(report.getId(), respVO.getId());
        assertEquals(REPORT_CODE, respVO.getCode());
        assertEquals(PDF, respVO.getType());
        assertEquals(0, respVO.getVersion());
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), respVO.getViewScope());
        assertEquals(Collections.singletonList(999L), respVO.getViewUserIds());
        assertEquals(Collections.singletonList(3L), respVO.getViewRoleIds());
        // 断言：不是数据报表（大屏）、不存在时返回 null
        assertNull(documentService.getDocument(screen.getId()));
        assertNull(documentService.getDocument(-1L));

        // 调用，并断言异常：范围外的用户拒绝
        mockLogin(101L);
        assertServiceException(() -> documentService.getDocument(report.getId()), AJ_REPORT_NO_ACCESS);
    }

    @Test
    public void testPreviewPdf_bindingFilledSetParamMerged() throws Exception {
        // mock 数据：模板第 1 页另有隐藏的元素、不在绘制顺序里的元素，引用登记过的数据集 secret、secret2；不在页面顺序里的页面；
        // 保存的查询参数；系统中文字体
        insertReport(REPORT_CODE, PDF);
        JSONObject template = JSON.parseObject(templateJson());
        String pageId = template.getJSONObject("document").getJSONArray("pageOrder").getString(0);
        JSONObject editState = template.getJSONObject("editState");
        JSONObject pageElements = editState.getJSONObject("elementsByPage").getJSONObject(pageId);
        pageElements.put("hiddenText", new JSONObject().fluentPut("id", "hiddenText").fluentPut("type", "text").fluentPut("hidden", true)
                .fluentPut("content", "${secret.v}").fluentPut("transform", new JSONObject().fluentPut("left", 0).fluentPut("top", 0)
                        .fluentPut("width", 10).fluentPut("height", 10)));
        editState.getJSONObject("elementOrderByPage").getJSONArray(pageId).add("hiddenText");
        pageElements.put("unordered", new JSONObject().fluentPut("id", "unordered").fluentPut("type", "qrcode")
                .fluentPut("bindingField", "secret2.v"));
        template.getJSONObject("document").getJSONObject("pages").put("page-orphan", new JSONObject().fluentPut("id", "page-orphan"));
        editState.getJSONObject("elementsByPage").put("page-orphan", new JSONObject().fluentPut("t", new JSONObject()
                .fluentPut("id", "t").fluentPut("type", "text").fluentPut("content", "${secret.v}")));
        documentService.designDocument(saveReq(REPORT_CODE, Arrays.asList("order", "items", "secret", "secret2"),
                "{\"order\":{\"orderNo\":\"A001\",\"type\":\"VAT\"}}", template.toJSONString(), 0));
        mockData();
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用：请求只改 order 的 orderNo
        AjDocumentDesignRespVO preview = documentController.previewDocument(previewReq(REPORT_CODE, "{\"order\":{\"orderNo\":\"A002\"}}")).getData();
        // 断言：填好数据的快照，只有实际输出的页面、元素
        JSONObject snapshot = JSON.parseObject(preview.getContent());
        JSONObject elements = snapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(pageId);
        assertEquals("客户：张三", elements.getJSONObject("customer").getString("content"));
        assertEquals("INV-2026-001", elements.getJSONObject("orderNo").getString("content"));
        assertEquals("${other.x}", elements.getJSONObject("other").getString("content"));
        assertEquals(JSON.parseArray("[[\"钢笔\",\"1234.5\"],[\"笔记本\",\"20\"]]"), elements.getJSONObject("items").getJSONArray("rows"));
        assertEquals(new LinkedHashSet<>(Arrays.asList("customer", "orderNo", "other", "items")), elements.keySet());
        assertFalse(snapshot.getJSONObject("document").getJSONObject("pages").containsKey("page-orphan"));
        assertFalse(snapshot.getJSONObject("editState").getJSONObject("elementsByPage").containsKey("page-orphan"));
        assertFalse(snapshot.getJSONObject("metadata").containsKey("sampleData"));
        assertEquals(template.getJSONObject("sourceDocumentRef"), snapshot.getJSONObject("sourceDocumentRef"));
        // 断言：查询参数按数据集、参数覆盖保存的，用于取数并返回；每个数据集只取一次；未登记的、只被隐藏或不输出的元素引用的不取数；
        // 库里的模板不变
        assertEquals("{\"order\":{\"orderNo\":\"A002\",\"type\":\"VAT\"}}", preview.getSetParam());
        verify(dataSetService).getDataSetDataPage("order", params("orderNo", "A002", "type", "VAT"));
        verify(dataSetService).getDataSetDataPage("items", new HashMap<>());
        verify(dataSetService, times(2)).getDataSetDataPage(any(), any());
        assertEquals(template.toJSONString(), documentService.getDocumentDesign(REPORT_CODE).getContent());
        assertEquals("发票套打", preview.getReportName());

        // 调用：同一查询参数服务端导出
        byte[] pdf = documentService.exportDocument(previewReq(REPORT_CODE, "{\"order\":{\"orderNo\":\"A002\"}}")).getContent();
        // 断言：底图两页，叠加了同一份数据
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(2, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("BASE-1") && text.contains("客户：张三") && text.contains("INV-2026-001"), text);
        }
    }

    @Test
    public void testPreviewPdf_unsupportedOrExternalBase_rejectedWithoutFetch() {
        // mock 数据：引用外部地址的底图（库里的快照可能来自浏览器端导入）
        insertReport(REPORT_CODE, PDF);
        writeContent(REPORT_CODE, "{\"schema\":\"univer-pdf-unit\",\"sourceDocumentRef\":"
                + "{\"dataUri\":\"http://127.0.0.1:1/secret.pdf\"},\"document\":{\"pageOrder\":[\"p\"],\"pages\":{\"p\":{\"id\":\"p\","
                + "\"sourcePageNumber\":1}}}}");

        // 调用，并断言异常：服务端不按地址下载底图，导出、匿名预览（要把底图转成图片）都报错
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图只支持内嵌的 PDF（data:application/pdf;base64），不读取外部地址");
        assertServiceException(() -> documentService.previewDocumentForShare(id(REPORT_CODE), PDF, null), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图只支持内嵌的 PDF（data:application/pdf;base64），不读取外部地址");

        // 调用：登录预览只返回快照，服务端不生成 PDF，也不读取底图
        assertTrue(documentService.previewDocument(previewReq(REPORT_CODE, null)).getContent().contains("http://127.0.0.1:1/secret.pdf"));
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExportPdf_overlayOnBase() throws Exception {
        // mock 数据：系统中文字体
        saveTemplate(null);
        mockData();
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：通过接口导出
        documentController.exportDocument(previewReq(REPORT_CODE, null), response);
        // 断言：PDF 附件，文件名为报表编码
        assertEquals("application/pdf", response.getContentType());
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;"));
        assertTrue(response.getHeader("Content-Disposition").contains("pdf_invoice.pdf"));
        // 断言：底图两页保留，第 1 页叠加了数据
        try (PDDocument document = Loader.loadPDF(response.getContentAsByteArray())) {
            assertEquals(2, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("BASE-1") && text.contains("BASE-2"), text);
            assertTrue(text.contains("客户：张三") && text.contains("INV-2026-001"), text);
            assertTrue(text.contains("钢笔") && text.contains("¥1,234.50") && text.contains("¥20.00"), text);
            assertTrue(text.contains("${other.x}"), text);
        }
    }

    @Test
    public void testExportPdf_errors() throws Exception {
        // 调用，并断言异常：报表不存在、不是数据报表（大屏）、尚未保存内容
        assertServiceException(() -> documentService.exportDocument(previewReq("no_such_code", null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        insertReport("screen_demo", "screen");
        assertServiceException(() -> documentService.previewDocument(previewReq("screen_demo", null)), AJ_REPORT_NOT_EXISTS);
        insertReport(REPORT_CODE, PDF);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_PDF_CONTENT_NOT_EXISTS);

        // 调用，并断言异常：库里的内容不是 JSON 对象（绕过保存校验写入）
        writeContent(REPORT_CODE, "not json");
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_PDF_JSON_INVALID);

        // 调用，并断言异常：有不支持的元素
        writeContent(REPORT_CODE, "{\"schema\":\"univer-pdf-unit\",\"document\":{\"pageOrder\":[\"p\"],"
                + "\"pages\":{\"p\":{\"id\":\"p\"}}},\"editState\":{\"elementsByPage\":{\"p\":{\"q\":{\"id\":\"q\",\"type\":\"qrcode\","
                + "\"transform\":{\"left\":0,\"top\":0,\"width\":10,\"height\":10}}}}}}");
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页的「二维码」元素 q（qrcode）");
        // 断言：预览只返回快照，由浏览器生成 PDF，不按服务端导出的能力拒绝
        assertTrue(documentService.previewDocument(previewReq(REPORT_CODE, null)).getContent().contains("\"qrcode\""));
        verifyNoInteractions(dataSetService);
    }

    // 登录入口的查看权限（validateReportViewable）

    /**
     * 直接改报表行的状态、可见范围，不动版本号、内容（模拟别处已有的数据）
     */
    private void updateReportRow(AjReportDO updateObj) {
        reportMapper.update(updateObj, new LambdaUpdateWrapper<AjReportDO>().eq(AjReportDO::getCode, REPORT_CODE));
    }

    @Test
    public void testPreviewExportPdf_noDesignPermission_onlyRegisteredAndDeclaredParams() throws Exception {
        // mock 数据：模板引用 order、items（登记）、other（未登记）；记录每次取数是否处于「只接受声明的参数」
        saveTemplate(null);
        List<Boolean> declaredOnly = new ArrayList<>();
        when(dataSetService.getDataSetDataPage(any(), any())).thenAnswer(invocation -> {
            declaredOnly.add(AjShareSecurityUtils.isDeclaredParamsOnly());
            return new PageResult<>("order".equals(invocation.getArgument(0))
                    ? Collections.singletonList(new JSONObject().fluentPut("customer", "张三").fluentPut("orderNo", "INV-1"))
                    : Collections.singletonList(new JSONObject().fluentPut("name", "钢笔").fluentPut("amount", 8)), 0L);
        });
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用：有设计权限时，预览、导出取数不限制参数
        documentService.previewDocument(previewReq(REPORT_CODE, null));
        documentService.exportDocument(previewReq(REPORT_CODE, null));
        // 断言
        assertEquals(Arrays.asList(false, false, false, false), declaredOnly);

        // 调用：没有设计权限时，预览、导出取数都只接受数据集声明的参数；未登记的 other 仍不取数
        declaredOnly.clear();
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, "{\"order\":{\"orderNo\":\"A002\"}}"));
        documentService.exportDocument(previewReq(REPORT_CODE, null));
        // 断言
        assertEquals(Arrays.asList(true, true, true, true), declaredOnly);
        verify(dataSetService, never()).getDataSetDataPage(eq("other"), any());
        assertTrue(preview.getContent().contains("客户：张三"));
    }

    @Test
    public void testPreviewExportPdf_noDesignPermissionAndReportClosed_rejected() throws Exception {
        // mock 数据：已保存的 PDF 报表被关闭
        saveTemplate(null);
        updateReportRow(new AjReportDO().setStatus(CommonStatusEnum.DISABLE.getStatus()));
        mockData();
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用，并断言异常：没有设计权限的登录用户看不到关闭的报表，按报表不存在拒绝，不取数
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        verifyNoInteractions(dataSetService);

        // 调用：有设计权限的人仍能预览
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        assertNotNull(documentService.previewDocument(previewReq(REPORT_CODE, null)));
    }

    @Test
    public void testPreviewExportPdf_outOfViewScope_loginRejected_shareNotAffected() throws Exception {
        // mock 数据：已保存的 PDF 报表，可见范围指定为只有用户 999
        saveTemplate(null);
        updateReportRow(new AjReportDO().setViewScope(AjReportViewScopeEnum.ASSIGN.getScope()).setViewUserIds(Collections.singletonList(999L)));
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用，并断言异常：范围外的登录用户预览、导出都被拒绝，不取数；没有登录用户同样不通过
        mockLogin(101L);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        // 断言
        SecurityContextHolder.clearContext();
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        verifyNoInteractions(dataSetService);

        // 调用：匿名分享（ForShare）不看可见范围，不受影响
        mockData();
        mockLogin(101L);
        assertNotNull(documentService.previewDocumentForShare(id(REPORT_CODE), PDF, null));
        assertEquals("pdf_invoice.pdf", documentService.exportDocumentForShare(id(REPORT_CODE), PDF, null, null).getFileName());

        // 调用：指定的用户可以预览；管理员（租户管理员角色）也可以
        mockLogin(999L);
        assertNotNull(documentService.previewDocument(previewReq(REPORT_CODE, null)));
        mockLogin(101L);
        when(permissionApi.getEnabledUserRoleCodeList(101L)).thenReturn(Collections.singleton("tenant_admin"));
        assertNotNull(documentService.previewDocument(previewReq(REPORT_CODE, null)));
    }

    @Test
    public void testImportPdf_convertedNotSaved() throws Exception {
        // mock 数据：登记报表，还没有内容
        insertReport(REPORT_CODE, PDF);

        // 调用：通过接口导入带活动内容的 PDF
        AjDocumentImportRespVO result = documentController.importDocument(PDF, new MockMultipartFile("file", "增值税发票.pdf", "application/pdf",
                AjPdfImporterTest.basePdf(true))).getData();
        // 断言：快照、文件名、页数、提示
        JSONObject snapshot = JSON.parseObject(result.getContent());
        assertEquals("增值税发票", snapshot.getString("name"));
        assertEquals("增值税发票.pdf", result.getFileName());
        assertEquals(2, result.getPageCount());
        Set<String> codes = new HashSet<>();
        result.getWarnings().forEach(warning -> codes.add(warning.getCode()));
        assertTrue(codes.containsAll(Arrays.asList("REMOVED_JAVASCRIPT", "REMOVED_OPEN_ACTION", "FLATTENED_FORM", "REMOVED_ANNOTATIONS")), codes.toString());
        // 断言：只转换，不保存
        assertNull(documentService.getDocumentDesign(REPORT_CODE).getContent());
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用，并断言异常：空文件、不是 PDF、内容损坏
        assertServiceException(() -> documentService.importDocument(PDF, new byte[0], null), AJ_PARAM_REQUIRED, "PDF 文件");
        assertServiceException(() -> documentService.importDocument(PDF, "abc".getBytes(StandardCharsets.UTF_8), "a.pdf"), AJ_PDF_IMPORT_FAILED, "不是 PDF 文件");
        assertServiceException(() -> documentService.importDocument(PDF, "%PDF-1.7\nbroken".getBytes(StandardCharsets.UTF_8), "a.pdf"),
                AJ_PDF_IMPORT_FAILED, "不是有效的 PDF 文件，或内容无法解析");
    }

    // 详情的状态与可见范围、按编号取内容、文件转换

    @Test
    public void testGetPdf_noDesignPermissionAndReportClosed_notExists() {
        // mock 数据：已关闭的 PDF 报表；当前用户没有设计权限
        reportMapper.insert(AjReportDO.builder().name("发票套打").code(REPORT_CODE).type(PDF)
                .status(CommonStatusEnum.DISABLE.getStatus()).build());
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);

        // 调用，并断言异常：没有设计权限且报表已关闭，按报表不存在处理；有设计权限的人仍能读
        assertServiceException(() -> documentService.getDocumentDesign(REPORT_CODE), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentController.getDocumentDesign(REPORT_CODE), AJ_REPORT_NOT_EXISTS);
        // 断言
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        assertNotNull(documentService.getDocumentDesign(REPORT_CODE));
    }

    @Test
    public void testGetPdf_outOfViewScope_noAccess() {
        // mock 数据：只指定用户 999 可见的 PDF 报表；当前登录用户 101 不在范围内
        reportMapper.insert(AjReportDO.builder().name("发票套打").code(REPORT_CODE).type(PDF)
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build());
        mockLogin(101L);

        // 调用，并断言异常：指定范围外的登录用户得到无权限；指定的用户可以读
        assertServiceException(() -> documentService.getDocumentDesign(REPORT_CODE), AJ_REPORT_NO_ACCESS);
        // 断言
        mockLogin(999L);
        assertNotNull(documentService.getDocumentDesign(REPORT_CODE));
    }

    @Test
    public void testSharePdf_byReportId_recreatedReportContentNeverRead() {
        // mock 数据：旧报表保存了模板；校验令牌时拿到的是旧报表的编号
        insertReport(REPORT_CODE, PDF);
        documentService.designDocument(saveReq(REPORT_CODE, null, null, PDF_JSON, 0));
        Long oldId = id(REPORT_CODE);
        assertNotNull(documentService.getDocumentForShare(oldId, PDF));

        // 调用：旧报表被删除，同编码、同类型重建并保存了另一份内容
        reportService.deleteReport(oldId, Collections.singletonList(PDF));
        Long newId = insertReport(REPORT_CODE, PDF).getId();
        assertNotEquals(oldId, newId);
        documentService.designDocument(saveReq(REPORT_CODE, null, null, "{\"id\":\"new\"}", 0));
        // 断言：旧编号取不到内容，按链接失效处理，不会读到同编码新报表的内容，也不取数
        assertServiceException(() -> documentService.previewDocumentForShare(oldId, PDF, null), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> documentService.exportDocumentForShare(oldId, PDF, null, null), AJ_SHARE_LINK_INVALID);
        assertNull(documentService.getDocumentForShare(oldId, PDF));
        verifyNoInteractions(dataSetService);
        // 新编号才读得到新报表；PDF 的匿名详情只有报表名称、类型，不给快照；类型不符的取法同样取不到
        assertEquals("{\"reportName\":\"发票套打\",\"reportType\":\"pdf\"}",
                JsonUtils.toJsonString(documentService.getDocumentForShare(newId, PDF)));
        assertNull(documentService.getDocumentForShare(newId, "word"));
    }

    @Test
    public void testPreviewPdf_loginTypeMismatch_contentNotLoaded() {
        // mock 数据：编码对应的报表是大屏，已有内容；另有一张还没保存内容的 Word 报表
        reportMapper.insert(AjReportDO.builder().name("销售大屏").code(REPORT_CODE).type("screen").content("{}").build());
        Long screenId = id(REPORT_CODE);
        Long wordId = insertReport("word_demo", "word").getId();

        // 调用，并断言异常：大屏不是数据报表，元数据校验就按不存在拒绝，没有按该编号去读内容，也没有取数
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        verify(reportService, never()).getReportWithContent(eq(screenId), anyString());

        // 调用，并断言异常：请求不带类型，Word 报表按库里的类型交给 Word 的处理类，内容按该行的编号和类型读取
        assertServiceException(() -> documentService.previewDocument(previewReq("word_demo", null)), AJ_WORD_CONTENT_NOT_EXISTS);
        // 断言
        verify(reportService).getReportWithContent(wordId, "word");
        verify(reportService, never()).getReportWithContent(eq(wordId), eq(PDF));
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExportPdf_exportTypeIndependentOfReportType() throws Exception {
        // mock 数据：保存模板；系统中文字体
        saveTemplate(null);
        mockData();
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());
        Long id = id(REPORT_CODE);

        // 调用
        String result = documentService.exportDocument(previewReq(REPORT_CODE, null)).getFileName();
        // 断言：PDF 报表只导出 PDF，导出类型不传或传 pdf 都可以；登录、匿名分享相同
        assertEquals("pdf_invoice.pdf", result);
        assertEquals("pdf_invoice.pdf", documentService.exportDocument(previewReq(REPORT_CODE, null).setExportType("pdf")).getFileName());
        assertEquals("pdf_invoice.pdf", documentService.exportDocumentForShare(id, PDF, null, "pdf").getFileName());

        // 调用，并断言异常：导出成 xlsx、docx 不支持，在取数之前拒绝
        clearInvocations(dataSetService);
        for (String exportType : Arrays.asList("excel", "word")) {
            assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null).setExportType(exportType)),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, exportType);
            assertServiceException(() -> documentService.exportDocumentForShare(id, PDF, null, exportType),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testPrintPdf_unsupported() throws Exception {
        // mock 数据：保存模板
        saveTemplate(null);
        mockData();

        // 调用，并断言异常：打印目前只有 Word 报表支持，PDF 报表的登录、匿名分享都拒绝，不取数
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_DOCUMENT_PRINT_UNSUPPORTED);
        assertServiceException(() -> documentService.printDocumentForShare(id(REPORT_CODE), PDF, null), AJ_DOCUMENT_PRINT_UNSUPPORTED);
        // 断言
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testPreviewPdfForShare_onlyPublicFields() throws Exception {
        // mock 数据：保存模板，带默认查询参数
        String template = saveTemplate(SET_PARAM);
        mockData();

        // 调用：匿名预览
        AjDocumentDesignRespVO shared = documentService.previewDocumentForShare(id(REPORT_CODE), PDF, null);
        // 断言：只有报表名称、类型和公开快照，不给原快照、编号、编码、版本号、查询参数、数据集编码
        assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "content")),
                JSON.parseObject(JsonUtils.toJsonString(shared)).keySet());
        assertNotEquals(JSON.parseObject(template).getJSONObject("sourceDocumentRef"),
                JSON.parseObject(shared.getContent()).getJSONObject("sourceDocumentRef"));
        assertFalse(shared.getContent().contains("bindingField"));

        // 调用：登录预览
        AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：填好数据的快照，另有报表编号、编码、版本号、查询参数、数据集编码
        assertEquals(AjDocumentDesignRespVO.class, admin.getClass());
        assertTrue(JSON.parseObject(JsonUtils.toJsonString(admin)).keySet().containsAll(
                Arrays.asList("id", "reportId", "reportCode", "version", "setParam", "setCodes", "content")));
    }

    @Test
    public void testPreviewPdf_tableOverflow_snapshotForBrowser() throws Exception {
        // mock 数据：保存模板；明细 30 行，超过表格元素高度可容纳的 7 行；系统中文字体
        String template = saveTemplate(SET_PARAM);
        when(dataSetService.getDataSetDataPage(eq("order"), any())).thenReturn(new PageResult<>(Collections.singletonList(
                new JSONObject().fluentPut("customer", "张三").fluentPut("orderNo", "INV-2026-001")), 0L));
        List<JSONObject> items = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            items.add(new JSONObject().fluentPut("name", "品名" + i).fluentPut("amount", i));
        }
        when(dataSetService.getDataSetDataPage(eq("items"), any())).thenReturn(new PageResult<>(items, 0L));
        pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用：预览只返回已填快照，不生成服务端 PDF，超出表格高度也能取到
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：快照填好全部 30 行（由浏览器分页），含底图、绑定字段、查询参数
        JSONObject snapshot = JSON.parseObject(preview.getContent());
        String pageId = snapshot.getJSONObject("document").getJSONArray("pageOrder").getString(0);
        JSONObject elements = snapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(pageId);
        assertEquals(30, elements.getJSONObject("items").getJSONArray("rows").size());
        assertEquals("INV-2026-001", elements.getJSONObject("orderNo").getString("content"));
        assertEquals("order.orderNo", elements.getJSONObject("orderNo").getString("bindingField"));
        assertEquals(JSON.parseObject(template).getJSONObject("sourceDocumentRef"), snapshot.getJSONObject("sourceDocumentRef"));
        assertEquals(SET_PARAM, preview.getSetParam());

        // 调用：服务端导出
        byte[] pdf = documentService.exportDocument(previewReq(REPORT_CODE, null)).getContent();
        // 断言：表格同浏览器分页为 7 / 7 / 7 / 7 / 2 行，每页都是底图第 1 页，客户、单号只在首页，之后是底图第 2 页
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(6, document.getNumberOfPages());
            for (int p = 1; p <= 6; p++) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = stripper.getText(document);
                assertEquals(p <= 5, text.contains("BASE-1") && text.contains("金额"), text);
                assertEquals(p == 1, text.contains("INV-2026-001"), text);
                assertEquals(p == 1, text.contains("品名7") && !text.contains("品名8"), text);
                assertEquals(p == 5, text.contains("品名29") && text.contains("品名30"), text);
                assertEquals(p == 6, text.contains("BASE-2"), text);
            }
        }
    }

    @Test
    public void testPreviewPdf_login_contentReadByIdAfterMetaChecked() {
        // mock 数据：模板带一个可识别的底图地址；用它确认内容确实被读到了
        insertReport(REPORT_CODE, PDF);
        writeContent(REPORT_CODE, "{\"schema\":\"univer-pdf-unit\",\"sourceDocumentRef\":"
                + "{\"dataUri\":\"http://127.0.0.1:1/secret.pdf\"},\"document\":{\"pageOrder\":[\"p\"],\"pages\":{\"p\":{\"id\":\"p\","
                + "\"sourcePageNumber\":1}}}}");
        Long id = id(REPORT_CODE);

        // 调用
        boolean result = documentService.previewDocument(previewReq(REPORT_CODE, null)).getContent().contains("http://127.0.0.1:1/secret.pdf");
        // 断言：元数据校验之后，内容按已校验那一行的编号和类型读取，再交给处理类
        assertTrue(result);
        verify(reportService).getReportWithContent(id, PDF);
    }

    @Test
    public void testImportPdf_doesNotNeedAnyReport() throws Exception {
        // mock 数据：库里没有任何报表，也没有登录用户
        assertEquals(0L, reportMapper.selectCount());

        // 准备参数
        byte[] pdf = AjPdfImporterTest.basePdf(true);

        // 调用
        AjDocumentImportRespVO result = documentService.importDocument(PDF, pdf, "增值税发票.pdf");
        // 断言：只把文件转成快照返回，不读、不校验、不写任何报表
        assertEquals("增值税发票.pdf", result.getFileName());
        assertEquals(0L, reportMapper.selectCount());

        // 调用，并断言异常：导入没有目标报表，要传转成哪种类型，只能是 Excel、Word、PDF
        assertServiceException(() -> documentService.importDocument("print", pdf, "增值税发票.pdf"),
                AJ_REPORT_TYPE_NOT_SUPPORTED, "print");
        // 断言
        verifyNoInteractions(roleApi, permissionApi, adminUserApi);
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    /**
     * 挂上宿主的租户插件，验证同编码的 PDF 报表按租户隔离，同 Word
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjReportServiceImpl.class, AjDocumentController.class,
            AjDocumentPdfTest.TenantPluginConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjDocumentServiceImpl documentService;
        @Resource
        private AjDocumentController documentController;
        @Resource
        private AjReportServiceImpl reportService;
        @Resource
        private AjReportMapper reportMapper;

        @MockitoBean
        private AjDataSetService dataSetService;
        @MockitoBean
        private DictDataApi dictDataApi;
        @MockitoBean
        private FileApi fileApi;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private RoleApi roleApi;
        @MockitoBean
        private PermissionApi permissionApi;
        @MockitoBean
        private AjShareService shareService;

        @BeforeEach
        public void setUp() {
            when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        }

        @AfterEach
        public void tearDown() {
            TenantContextHolder.clear();
        }

        private AjReportDO insertTenantReport(Long tenantId, String code, String type) {
            return TenantUtils.execute(tenantId, () -> {
                AjReportDO report = AjReportDO.builder().name("发票套打").code(code).type(type).build();
                reportMapper.insert(report);
                return report;
            });
        }

        private AjDocumentDesignReqVO saveReq(AjReportDO report, String content, Integer version) {
            AjDocumentDesignReqVO reqVO = new AjDocumentDesignReqVO();
            reqVO.setReportId(report.getId());
            reqVO.setReportCode(report.getCode());
            reqVO.setContent(content);
            reqVO.setVersion(version);
            return reqVO;
        }

        @Test
        public void testSaveAndGet_sameCodeIsolatedByTenant() {
            // mock 数据：两个租户各有一个同编码的 PDF 报表，各自保存不同内容
            AjReportDO report = insertTenantReport(TENANT_ID, REPORT_CODE, PDF);
            AjReportDO otherReport = insertTenantReport(OTHER_TENANT_ID, REPORT_CODE, PDF);
            TenantUtils.execute(TENANT_ID, () -> documentService.designDocument(saveReq(report, PDF_JSON, 0)));
            TenantUtils.execute(OTHER_TENANT_ID, () -> documentService.designDocument(saveReq(otherReport, "{\"id\":\"other\"}", 0)));

            // 调用：本租户更新
            TenantContextHolder.setTenantId(TENANT_ID);
            Integer updatedVersion = documentService.designDocument(saveReq(report, "{\"id\":\"A\"}", 1));
            // 断言：只改本租户的行
            assertEquals(2, updatedVersion);
            assertEquals("{\"id\":\"A\"}", documentController.getDocumentDesign(REPORT_CODE).getData().getContent());
            AjDocumentDesignRespVO other = TenantUtils.execute(OTHER_TENANT_ID, () -> documentController.getDocumentDesign(REPORT_CODE).getData());
            assertEquals("{\"id\":\"other\"}", other.getContent());
            assertEquals(1, other.getVersion());

            // 调用，并断言异常：本租户用另一租户的报表编号保存，同编码的报表编号对不上，拒绝
            assertServiceException(() -> documentService.designDocument(saveReq(otherReport, PDF_JSON, 1)), AJ_REPORT_NOT_EXISTS);

            // 调用：另一租户删除自己的报表（内容同行）
            TenantUtils.execute(OTHER_TENANT_ID, () -> reportService.deleteReport(otherReport.getId(), Collections.singletonList(PDF)));
            // 断言：本租户的内容仍在
            assertNull(TenantUtils.execute(OTHER_TENANT_ID, () -> documentController.getDocumentDesign(REPORT_CODE).getData()));
            assertEquals("{\"id\":\"A\"}", documentService.getDocumentDesign(REPORT_CODE).getContent());
        }

    }

    /**
     * {@link TenantTest} 的配置：绑定 AjReportProperties，并为 MyBatis Plus 增加宿主的租户插件
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AjReportProperties.class)
    static class TenantPluginConfig {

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
     * 绑定 AjReportProperties：{@link ShareTest} 按 @TestPropertySource 设置分享令牌密钥；其余分组用默认值（字体路径为空，探测系统字体）
     */
    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class PropertiesConfig {
    }

    /**
     * 匿名 PDF 分享的跨层用例：{@link AjShareAccessController} → {@link AjShareAccessServiceImpl}（令牌）→ {@link AjDocumentServiceImpl}（填数、导出），同 Word
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjShareAccessController.class, AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
            AjShareVerifyRedisDAO.class, AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjDocumentPdfTest.PropertiesConfig.class})
    @TestPropertySource(properties = {
            "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789"})
    class ShareTest extends BaseDbUnitTest {

        @Resource
        private AjShareAccessController controller;
        @Resource
        private AjShareServiceImpl shareService;
        @Resource
        private AjDocumentPdfHandler pdfHandler;
        @Resource
        private AjDocumentServiceImpl documentService;
        @Resource
        private AjReportMapper reportMapper;
        @Resource
        private AjShareMapper shareMapper;

        @MockitoBean
        private AjDataSetService dataSetService;
        @MockitoBean
        private DictDataApi dictDataApi;
        @MockitoBean
        private FileApi fileApi;
        @MockitoBean
        private AjDashboardService dashboardService;
        @MockitoBean
        private AjPrintService printService;
        @MockitoBean
        private StringRedisTemplate stringRedisTemplate;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private RoleApi roleApi;
        @MockitoBean
        private PermissionApi permissionApi;

        /**
         * 每次取数是否处于匿名分享
         */
        private final List<Boolean> shareExecutions = new ArrayList<>();

        @BeforeEach
        @SuppressWarnings("unchecked")
        public void setUp() throws Exception {
            lenient().when(stringRedisTemplate.opsForValue()).thenReturn(mock(ValueOperations.class));
            when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);
            when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true); // 后台预览有设计权限，与匿名分享对比
            when(dataSetService.getDataSetDataPage(any(), any())).thenAnswer(invocation -> {
                shareExecutions.add(AjShareSecurityUtils.isShareExecution());
                String setCode = invocation.getArgument(0);
                return new PageResult<>("order".equals(setCode)
                        ? Collections.singletonList(new JSONObject().fluentPut("customer", "张三").fluentPut("orderNo", "INV-9"))
                        : Collections.singletonList(new JSONObject().fluentPut("name", "钢笔").fluentPut("amount", 8)), 0L);
            });
            AjReportDO report = AjReportDO.builder().name("发票套打").code(REPORT_CODE).groupName("演示").type(PDF).build();
            report.setStatus(0);
            reportMapper.insert(report);
            AjDocumentDesignReqVO saveReqVO = new AjDocumentDesignReqVO();
            saveReqVO.setReportId(report.getId());
            saveReqVO.setReportCode(REPORT_CODE);
            saveReqVO.setSetCodes(Arrays.asList("order", "items"));
            saveReqVO.setSetParam(SET_PARAM);
            saveReqVO.setContent(templateJson());
            saveReqVO.setVersion(0);
            documentService.designDocument(saveReqVO);
        }

        private String createShareAndVerify() {
            AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
            createReqVO.setReportCode(REPORT_CODE);
            createReqVO.setValidDays(1);
            String code = shareService.createShare(createReqVO).getCode();
            AjShareVerifyReqVO verifyReqVO = new AjShareVerifyReqVO();
            verifyReqVO.setCode(code);
            return controller.verify(verifyReqVO).getData().getAccessToken();
        }

        private AjShareDocumentReqVO shareReq(String setParam) {
            AjShareDocumentReqVO reqVO = new AjShareDocumentReqVO();
            reqVO.setSetParam(setParam);
            return reqVO;
        }

        @Test
        public void testShare_sameDataAsAdmin() throws Exception {
            // 准备参数：正常创建分享（要求 PDF 的分享权限）、换取访问令牌
            String token = createShareAndVerify();
            verify(securityFrameworkService).hasPermission(AJ_DOCUMENT_SHARE);

            // 调用：匿名详情
            AjShareDocumentRespVO detail = controller.getDocument(token).getData();
            // 断言：只有报表名称、类型
            assertEquals("{\"reportName\":\"发票套打\",\"reportType\":\"pdf\"}", JsonUtils.toJsonString(detail));

            // 调用：匿名预览与后台预览，同一查询参数（系统中文字体）
            pdfHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());
            String setParam = "{\"order\":{\"orderNo\":\"INV-9\"}}";
            AjShareDocumentRespVO shared = controller.previewDocument(token, shareReq(setParam)).getData();
            AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, setParam));
            // 断言：匿名只返回名称、类型、公开快照，不返回原快照（底图原文件、设计数据）、查询参数；数据与后台预览相同
            assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "content")),
                    JSON.parseObject(JsonUtils.toJsonString(shared)).keySet());
            JSONObject sharedSnapshot = JSON.parseObject(shared.getContent());
            String sharedPageId = sharedSnapshot.getJSONObject("document").getJSONArray("pageOrder").getString(0);
            JSONObject sharedElements = sharedSnapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(sharedPageId);
            assertEquals("客户：张三", sharedElements.getJSONObject("e1").getString("content"));
            assertEquals("INV-9", sharedElements.getJSONObject("e2").getString("content"));
            // 匿名为公开输出：底图页是图片（底图文字不可检索）；后台快照保留原底图
            String sharedDataUri = sharedSnapshot.getJSONObject("sourceDocumentRef").getString("dataUri");
            try (PDDocument document = Loader.loadPDF(Base64.decode(sharedDataUri.substring("data:application/pdf;base64,".length())))) {
                assertEquals(2, document.getNumberOfPages());
                assertFalse(new PDFTextStripper().getText(document).contains("BASE-1"));
                int xObjects = 0;
                for (COSName ignored : document.getPage(0).getResources().getXObjectNames()) {
                    xObjects++;
                }
                assertEquals(1, xObjects); // 底图第 1 页渲染成的一张图片
            }
            JSONObject adminSnapshot = JSON.parseObject(admin.getContent());
            String adminDataUri = adminSnapshot.getJSONObject("sourceDocumentRef").getString("dataUri");
            try (PDDocument document = Loader.loadPDF(Base64.decode(adminDataUri.substring("data:application/pdf;base64,".length())))) {
                assertTrue(new PDFTextStripper().getText(document).contains("BASE-1"));
            }
            String adminPageId = adminSnapshot.getJSONObject("document").getJSONArray("pageOrder").getString(0);
            JSONObject adminElements = adminSnapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(adminPageId);
            assertEquals("客户：张三", adminElements.getJSONObject("customer").getString("content"));
            assertEquals("INV-9", adminElements.getJSONObject("orderNo").getString("content"));
            // 断言：每次预览每个数据集只取一次，匿名预览的取数处于匿名分享
            assertEquals(Arrays.asList(true, true, false, false), shareExecutions);
            verify(dataSetService, times(2)).getDataSetDataPage(eq("order"), eq(params("orderNo", "INV-9")));

            // 调用：匿名导出
            MockHttpServletResponse response = new MockHttpServletResponse();
            controller.exportDocument(token, null, response);
            // 断言：PDF 附件，内容同匿名预览
            assertEquals("application/pdf", response.getContentType());
            assertTrue(response.getHeader("Content-Disposition").contains("pdf_invoice.pdf"));
            try (PDDocument document = Loader.loadPDF(response.getContentAsByteArray())) {
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains("客户：张三") && !text.contains("BASE-1"), text); // 同匿名预览：底图为图片
            }
        }

        /**
         * 绕过保存校验，直接改写报表行上的内容（模拟库里已有、带额外数据的快照）
         */
        private void writeContent(String content) {
            reportMapper.update(new AjReportDO().setContent(content),
                    new LambdaUpdateWrapper<AjReportDO>().eq(AjReportDO::getCode, REPORT_CODE));
        }

        /**
         * 模板另带不参与绘制的数据：附件、元数据、隐藏元素、元素名称与备注、链接、未被图片引用的资源
         */
        private JSONObject templateWithExtras() throws Exception {
            JSONObject template = JSON.parseObject(templateJson());
            template.getJSONObject("metadata").fluentPut("author", "内部作者SECRET")
                    .fluentPut("attachments", JSONArray.of(new JSONObject().fluentPut("name", "secret-attach.txt")
                            .fluentPut("dataUri", "data:text/plain;base64,U0VDUkVU")));
            template.put("resourceBindings", new JSONObject().fluentPut("res-secret", new JSONObject().fluentPut("id", "res-secret")
                    .fluentPut("type", "attachment").fluentPut("dataUri", "data:text/plain;base64,U0VDUkVU")));
            String pageId = template.getJSONObject("document").getJSONArray("pageOrder").getString(0);
            JSONObject elements = template.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(pageId);
            elements.getJSONObject("customer").fluentPut("name", "客户名称元素SECRET")
                    .fluentPut("metadata", new JSONObject().fluentPut("note", "内部备注SECRET"))
                    .fluentPut("link", "http://internal.example/SECRET");
            elements.put("hiddenNote", new JSONObject().fluentPut("id", "hiddenNote").fluentPut("type", "text")
                    .fluentPut("content", "隐藏备注SECRET").fluentPut("hidden", true)
                    .fluentPut("transform", new JSONObject().fluentPut("left", 50).fluentPut("top", 500).fluentPut("width", 100).fluentPut("height", 20)));
            template.getJSONObject("editState").getJSONObject("elementOrderByPage").getJSONArray(pageId).add("hiddenNote");
            // 类型不符的字段值：简单字段给对象、数组，对象字段带未定义的键
            JSONObject objectMarker = new JSONObject().fluentPut("marker", "XX-OBJ-MARK");
            elements.getJSONObject("customer").fluentPut("style", new JSONObject().fluentPut("fontWeight", "bold")
                            .fluentPut("fontSize", objectMarker).fluentPut("color", JSONArray.of("XX-LIST-MARK")))
                    .getJSONObject("transform").fluentPut("angle", objectMarker).fluentPut("marker", "XX-OBJ-MARK");
            // 静态表格（不绑定数据）：行尾超出列数、对象单元格、不是数组的行；单元格样式超出列数、键不是「行:列」
            JSONObject staticTable = new JSONObject().fluentPut("id", "staticTable").fluentPut("type", "table")
                    .fluentPut("columns", JSONArray.of(new JSONObject().fluentPut("header", "甲").fluentPut("field", "a")
                            .fluentPut("widthRatio", objectMarker)))
                    .fluentPut("rows", JSONArray.of(JSONArray.of("A1", "XX-ROW-TAIL", objectMarker),
                            JSONArray.of(objectMarker, "XX-ROW-TAIL"), "XX-NOT-A-ROW", JSONArray.of(12.5, true)))
                    .fluentPut("cellStyles", new JSONObject().fluentPut("0:0", new JSONObject().fluentPut("color", "#ff0000")
                                    .fluentPut("marker", "XX-OBJ-MARK"))
                            .fluentPut("0:1", new JSONObject().fluentPut("color", "XX-STYLE-TAIL"))
                            .fluentPut("XX-KEY", new JSONObject().fluentPut("color", "#00ff00"))
                            .fluentPut("99999999999999999999:0", new JSONObject().fluentPut("color", "#0000ff"))
                            .fluentPut("0:99999999999999999999", new JSONObject().fluentPut("color", "#0000ff")))
                    .fluentPut("merges", JSONArray.of(new JSONObject().fluentPut("row", 0).fluentPut("col", 0)
                            .fluentPut("rowSpan", 1).fluentPut("colSpan", 1).fluentPut("marker", "XX-OBJ-MARK"), "XX-NOT-A-MERGE"))
                    .fluentPut("transform", new JSONObject().fluentPut("left", 300).fluentPut("top", 500).fluentPut("width", 100).fluentPut("height", 80));
            // 图片：SVG 的 data URI（内容为 XX-SVG）不下发；PNG 下发
            JSONObject svgImage = new JSONObject().fluentPut("id", "svgImage").fluentPut("type", "image")
                    .fluentPut("src", "data:image/svg+xml;base64,WFgtU1ZH")
                    .fluentPut("transform", new JSONObject().fluentPut("left", 50).fluentPut("top", 600).fluentPut("width", 20).fluentPut("height", 20));
            JSONObject pngImage = new JSONObject().fluentPut("id", "pngImage").fluentPut("type", "image")
                    .fluentPut("src", "data:image/png;base64,iVBORw0KGgo=")
                    .fluentPut("transform", new JSONObject().fluentPut("left", 80).fluentPut("top", 600).fluentPut("width", 20).fluentPut("height", 20));
            // 文本：inline-markdown 写法（含链接）在公开快照里按字面输出
            JSONObject markdownText = new JSONObject().fluentPut("id", "markdownText").fluentPut("type", "text")
                    .fluentPut("textFormat", "inline-markdown").fluentPut("content", "**甲** [乙](https://example.invalid/p)")
                    .fluentPut("transform", new JSONObject().fluentPut("left", 110).fluentPut("top", 600).fluentPut("width", 200).fluentPut("height", 20));
            for (JSONObject element : Arrays.asList(staticTable, svgImage, pngImage, markdownText)) {
                elements.put(element.getString("id"), element);
                template.getJSONObject("editState").getJSONObject("elementOrderByPage").getJSONArray(pageId).add(element.getString("id"));
            }
            return template;
        }

        @Test
        public void testShare_previewPublicSnapshot() throws Exception {
            // 准备参数：正常创建分享、换取访问令牌；模板另带不参与绘制的数据
            String token = createShareAndVerify();
            writeContent(templateWithExtras().toJSONString());

            // 调用：匿名预览
            AjShareDocumentRespVO shared = controller.previewDocument(token, shareReq("{\"order\":{\"orderNo\":\"INV-9\"}}")).getData();
            // 断言：只有报表名称、类型和快照，不给查询参数、数据集编码
            assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "content")),
                    JSON.parseObject(JsonUtils.toJsonString(shared)).keySet());
            JSONObject snapshot = JSON.parseObject(shared.getContent());
            // 断言：快照按白名单重新组装：没有附件、元数据、资源
            assertEquals(new HashSet<>(Arrays.asList("schema", "schemaVersion", "id", "rev", "name", "sourceDocumentRef",
                    "document", "editState", "resourceBindings", "metadata")), snapshot.keySet());
            assertEquals(new JSONObject(), snapshot.getJSONObject("metadata"));
            assertEquals(new JSONObject(), snapshot.getJSONObject("resourceBindings"));
            // 断言：底图换成公开输出的 PDF：与页面顺序逐页对应，底图页是图片（底图文字不可检索），不带原文件名、编号
            JSONObject ref = snapshot.getJSONObject("sourceDocumentRef");
            assertEquals(new HashSet<>(Arrays.asList("id", "mimeType", "dataUri", "pageCount")), ref.keySet());
            assertEquals("src-share", ref.getString("id"));
            assertEquals(2, ref.getIntValue("pageCount"));
            try (PDDocument document = Loader.loadPDF(Base64.decode(ref.getString("dataUri").substring("data:application/pdf;base64,".length())))) {
                assertEquals(2, document.getNumberOfPages());
                assertFalse(new PDFTextStripper().getText(document).contains("BASE-1"));
                int xObjects = 0;
                for (COSName ignored : document.getPage(0).getResources().getXObjectNames()) {
                    xObjects++;
                }
                assertEquals(1, xObjects);
                // 底图 PDF 也不带附件、文档信息里的额外数据
                assertNull(document.getDocumentCatalog().getNames());
                assertFalse(String.valueOf(document.getDocumentInformation().getCOSObject()).contains("SECRET"));
            }
            JSONArray pageOrder = snapshot.getJSONObject("document").getJSONArray("pageOrder");
            for (int i = 0; i < pageOrder.size(); i++) {
                JSONObject page = snapshot.getJSONObject("document").getJSONObject("pages").getJSONObject(pageOrder.getString(i));
                assertEquals(i + 1, page.getIntValue("sourcePageNumber"));
            }
            // 断言：数据已填好；元素按绘制顺序换成中性编号，隐藏元素不下发；不带绑定字段、名称、备注、链接；表格列不带字段名
            String pageId = pageOrder.getString(0);
            assertEquals(JSONArray.of("e1", "e2", "e3", "e4", "e5", "e6", "e7", "e8"),
                    snapshot.getJSONObject("editState").getJSONObject("elementOrderByPage").getJSONArray(pageId));
            JSONObject elements = snapshot.getJSONObject("editState").getJSONObject("elementsByPage").getJSONObject(pageId);
            assertEquals("客户：张三", elements.getJSONObject("e1").getString("content"));
            assertEquals(new HashSet<>(Arrays.asList("id", "type", "transform", "content", "textFormat", "style")),
                    elements.getJSONObject("e1").keySet());
            // 断言：字段值按类型复制：类型不符的值、未定义的键不带
            assertEquals(new JSONObject().fluentPut("fontWeight", "bold"), elements.getJSONObject("e1").getJSONObject("style"));
            assertEquals(new HashSet<>(Arrays.asList("left", "top", "width", "height")),
                    elements.getJSONObject("e1").getJSONObject("transform").keySet());
            // 断言：静态表格的行截到可见列数，单元格只留标量（对象为空串，不是数组的行为空行）；单元格样式、合并只留可见列内、已定义的键
            JSONObject staticTable = elements.getJSONObject("e5");
            assertEquals(JSON.parseArray("[[\"A1\"],[\"\"],[],[12.5]]"), staticTable.getJSONArray("rows"));
            assertEquals(JSON.parseArray("[{\"header\":\"甲\",\"id\":\"c0\",\"field\":\"c0\"}]"), staticTable.getJSONArray("columns"));
            assertEquals(JSON.parseObject("{\"0:0\":{\"color\":\"#ff0000\"}}"), staticTable.getJSONObject("cellStyles"));
            assertEquals(JSON.parseArray("[{\"row\":0,\"col\":0,\"rowSpan\":1,\"colSpan\":1}]"), staticTable.getJSONArray("merges"));
            // 断言：图片只下发 PNG、JPEG 的 data URI
            assertFalse(elements.getJSONObject("e6").containsKey("src"));
            assertEquals("data:image/png;base64,iVBORw0KGgo=", elements.getJSONObject("e7").getString("src"));
            // 断言：文本固定按字面输出（同服务端），inline-markdown 的链接不生成链接标注；内容原样
            assertEquals("plain", elements.getJSONObject("e1").getString("textFormat"));
            assertEquals("plain", elements.getJSONObject("e8").getString("textFormat"));
            assertEquals("**甲** [乙](https://example.invalid/p)", elements.getJSONObject("e8").getString("content"));
            assertEquals("INV-9", elements.getJSONObject("e2").getString("content"));
            assertEquals(14, elements.getJSONObject("e2").getJSONObject("style").getIntValue("fontSize"));
            JSONObject table = elements.getJSONObject("e4");
            assertEquals(JSON.parseArray("[[\"钢笔\",\"8\"]]"), table.getJSONArray("rows"));
            assertEquals(JSON.parseArray("[{\"header\":\"品名\",\"widthRatio\":2,\"id\":\"c0\",\"field\":\"c0\"},"
                    + "{\"header\":\"金额\",\"format\":\"currency\",\"id\":\"c1\",\"field\":\"c1\"}]"), table.getJSONArray("columns"));
            // 断言：除底图外，快照里没有任何额外数据、绑定字段、数据集编码、示例数据
            ref.remove("dataUri");
            String text = snapshot.toJSONString();
            for (String leaked : Arrays.asList("SECRET", "U0VDUkVU", "bindingField", "fieldKey", "order.", "\"items\"",
                    "customer", "amount", "示例客户", "invoice.pdf", "XX-", "WFgtU1ZH", "marker")) {
                assertFalse(text.contains(leaked), leaked + " in " + text);
            }
            // 断言：取数处于匿名分享，每个数据集只取一次
            assertEquals(Arrays.asList(true, true), shareExecutions);
        }

        @Test
        public void testShare_previewUnsupportedTemplate_rejected() throws Exception {
            // 准备参数：正常创建分享、换取访问令牌；字体探测计数（生成带文字的服务端 PDF 要加载字体）
            String token = createShareAndVerify();
            AtomicInteger fontLookups = new AtomicInteger();
            pdfHandler.setFontFinder(() -> {
                fontLookups.incrementAndGet();
                return Collections.emptyList();
            });

            // 调用，并断言异常：模板有公开快照表达不了的起始页码；报错，不返回原快照，也不生成服务端 PDF
            JSONObject template = JSON.parseObject(templateJson());
            template.getJSONObject("metadata").put("startPageNumber", 3);
            writeContent(template.toJSONString());
            assertServiceException(() -> controller.previewDocument(token, shareReq(null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                    "匿名预览不支持水印、书签、起始页码、底图原生文字编辑等写法");
            // 断言
            assertEquals(0, fontLookups.get());
        }

        @Test
        public void testShare_crossTypeAndClosedRejected() {
            // 准备参数：PDF 分享的令牌；另有 Word 报表（还没保存内容）、打印模板的分享与令牌
            String token = createShareAndVerify();
            AjReportDO print = AjReportDO.builder().name("打印").code("print_demo").groupName("演示").type("print").build();
            print.setStatus(0);
            reportMapper.insert(print);
            shareMapper.insert(new AjShareDO().setCode("share_print").setValidDays(7).setExpireTime(LocalDateTime.now().plusDays(1))
                    .setTokenSeed("seed-print").setUrl("/report/aj/share-link/share_print").setReportCode("print_demo")
                    .setReportType("print").setReportName("打印"));
            AjShareVerifyReqVO printVerifyReqVO = new AjShareVerifyReqVO();
            printVerifyReqVO.setCode("share_print");
            String printToken = controller.verify(printVerifyReqVO).getData().getAccessToken();
            AjReportDO word = AjReportDO.builder().name("Word").code("word_demo").groupName("演示").type("word").build();
            word.setStatus(0);
            reportMapper.insert(word);
            shareMapper.insert(new AjShareDO().setCode("share_word").setValidDays(7).setExpireTime(LocalDateTime.now().plusDays(1))
                    .setTokenSeed("seed-word").setUrl("/report/aj/share-link/share_word").setReportCode("word_demo")
                    .setReportType("word").setReportName("Word"));
            AjShareVerifyReqVO verifyReqVO = new AjShareVerifyReqVO();
            verifyReqVO.setCode("share_word");
            String wordToken = controller.verify(verifyReqVO).getData().getAccessToken();
            MockHttpServletResponse response = new MockHttpServletResponse();

            // 调用，并断言异常：跨功能域，打印模板令牌访问数据报表接口、PDF 令牌访问大屏和打印模板接口
            assertServiceException(() -> controller.getDocument(printToken), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewDocument(printToken, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportDocument(printToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.printDocument(printToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.getDashboard(token), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.getPrint(token), AJ_SHARE_LINK_INVALID);

            // 调用：数据报表的匿名接口不分类型，Word 令牌按令牌自己那张报表的类型处理（还没保存内容）
            AjShareDocumentRespVO wordDocument = controller.getDocument(wordToken).getData();
            // 断言：读不到 PDF 报表
            assertNull(wordDocument);

            // 调用，并断言异常：Word 令牌预览没有内容；PDF 报表的匿名打印不支持；匿名导出成 xlsx、docx 不支持
            assertServiceException(() -> controller.previewDocument(wordToken, null), AJ_WORD_CONTENT_NOT_EXISTS);
            assertServiceException(() -> controller.printDocument(token, null, response), AJ_DOCUMENT_PRINT_UNSUPPORTED);
            assertServiceException(() -> controller.exportDocument(token, shareReq(null).setExportType("word"), response),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, "word");
            // 断言
            verifyNoInteractions(dataSetService);

            // 调用，并断言异常：关闭（删除）分享后拒绝
            AjShareDO share = shareMapper.selectList().stream().filter(o -> REPORT_CODE.equals(o.getReportCode())).findFirst().get();
            shareService.deleteShare(share.getId());
            assertServiceException(() -> controller.previewDocument(token, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportDocument(token, null, response), AJ_SHARE_LINK_INVALID);
            // 断言：被拒绝的请求都没有取数、没有写文件
            verifyNoInteractions(dataSetService);
            assertEquals(0, response.getContentAsByteArray().length);
        }

        @Test
        public void testShare_noPdfSharePermission_rejected() {
            // 准备参数：只有大屏的分享权限，没有文档类（Excel、Word、PDF）的分享权限
            reset(securityFrameworkService);
            when(securityFrameworkService.hasPermission(AJ_DASHBOARD_SHARE)).thenReturn(true);
            AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
            createReqVO.setReportCode(REPORT_CODE);
            createReqVO.setValidDays(1);

            // 调用，并断言异常：PDF 报表认文档类的分享权限（同 Excel、Word），别的功能域的不算
            assertServiceException(() -> shareService.createShare(createReqVO), AJ_SHARE_NO_PERMISSION);
        }

    }

}
