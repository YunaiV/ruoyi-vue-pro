package cn.iocoder.yudao.module.report.service.ajreport.pdf;

import cn.hutool.core.codec.Base64;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.AjPdfController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.AjShareAccessController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePdfReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.pdf.AjPdfDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.pdf.AjPdfMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfImporterTest;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImplTest;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.word.AjWordService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_PDF_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_WORD_SHARE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjPdfServiceImpl} 的单元测试：H2
 *
 * 跨租户的用例见 @Nested 分组 {@link TenantTest}；匿名分享的跨层链路见 @Nested 分组 {@link ShareTest}。
 * 底图 PDF 由 {@link AjPdfImporterTest#basePdf(boolean)} 现场生成；画文字的用例要系统里有中文字体，找不到时跳过
 *
 * @author 芋道源码
 */
@Import({AjPdfServiceImpl.class, AjReportServiceImpl.class, AjPdfController.class, AjPdfServiceImplTest.PropertiesConfig.class})
public class AjPdfServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 2L;
    private static final Long OTHER_TENANT_ID = 3L;

    private static final String REPORT_CODE = "pdf_invoice";
    private static final String PDF = "pdf";
    private static final String SET_PARAM = "{\"order\":{\"orderNo\":\"A001\"}}";
    /**
     * PDF 快照：字段顺序、空白、未知键按原样保存，读取时逐字节相同
     */
    private static final String PDF_JSON = "{\"schema\":\"univer-pdf-unit\", \"id\":\"pdf-1\",\"x-unknown\":{\"k\":[1,2.50,null]}}";

    @Resource
    private AjPdfServiceImpl pdfService;
    @Resource
    private AjPdfController pdfController;
    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private AjPdfMapper pdfMapper;
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private DataSource dataSource;

    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean
    private AjWordService wordService;

    // ========== 工具 ==========

    private AjReportDO insertReport(String code, String type) {
        AjReportDO report = AjReportDO.builder().name("发票套打").code(code).groupName("演示").type(type).build();
        reportMapper.insert(report);
        return report;
    }

    private AjPdfSaveReqVO saveReq(String code, List<String> setCodes, String setParam, String content, Integer version) {
        AjReportDO report = reportMapper.selectByCode(code);
        AjPdfSaveReqVO reqVO = new AjPdfSaveReqVO();
        reqVO.setReportId(report != null ? report.getId() : null);
        reqVO.setReportCode(code);
        reqVO.setSetCodes(setCodes);
        reqVO.setSetParam(setParam);
        reqVO.setContent(content);
        reqVO.setVersion(version);
        return reqVO;
    }

    private static AjPdfPreviewReqVO previewReq(String reportCode, String setParam) {
        AjPdfPreviewReqVO reqVO = new AjPdfPreviewReqVO();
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

    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_pdf\""
                + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 套打模板：底图两页，第 1 页叠加客户、单号、明细表；另引用未登记的数据集 other
     */
    static String templateJson() throws Exception {
        JSONObject snapshot = JSON.parseObject(new String(JSON.toJSONBytes(
                cn.iocoder.yudao.module.report.framework.ajreport.core.pdf.AjPdfImporter.read(AjPdfImporterTest.basePdf(false), "invoice.pdf")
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
        pdfService.savePdf(saveReq(REPORT_CODE, Arrays.asList("order", "items"), setParam, template, null));
        return template;
    }

    // ========== get / save ==========

    @Test
    public void testGetPdfController_notSavedYet_basicInfoThenSavedContent() {
        // mock 数据：新建的 PDF 报表还没有内容；另有 Word 报表
        AjReportDO report = insertReport(REPORT_CODE, PDF);
        insertReport("word_demo", "word");

        // 调用：读未保存内容的 PDF 报表；断言：只有报表编号、编码、名称、类型
        AjPdfRespVO unsaved = pdfController.getPdf(REPORT_CODE).getData();
        assertEquals("{\"reportId\":" + report.getId() + ",\"reportName\":\"发票套打\",\"reportCode\":\"pdf_invoice\","
                + "\"reportType\":\"pdf\"}", JsonUtils.toJsonString(unsaved));
        // 断言：报表不存在、不是 PDF 类型时返回 null
        assertNull(pdfController.getPdf("no_such_code").getData());
        assertNull(pdfController.getPdf("word_demo").getData());

        // 调用：首次保存，再读取；断言：原样返回内容、版本号、报表信息
        assertEquals(0, pdfController.savePdf(saveReq(REPORT_CODE, Collections.singletonList("order"), SET_PARAM, PDF_JSON, null)).getData());
        AjPdfRespVO saved = pdfController.getPdf(REPORT_CODE).getData();
        assertEquals(PDF_JSON, saved.getContent());
        assertEquals(Collections.singletonList("order"), saved.getSetCodes());
        assertEquals(SET_PARAM, saved.getSetParam());
        assertEquals(0, saved.getVersion());
        assertEquals(report.getId(), saved.getReportId());
        assertEquals(PDF, saved.getReportType());
    }

    @Test
    public void testSavePdf_versionConflictAndValidation() {
        // mock 数据：登记 PDF 报表、Word 报表
        insertReport(REPORT_CODE, PDF);
        insertReport("word_demo", "word");

        // 调用：首次保存、带版本号更新；断言：版本号递增
        assertEquals(0, pdfService.savePdf(saveReq(REPORT_CODE, null, null, PDF_JSON, null)));
        assertEquals(1, pdfService.savePdf(saveReq(REPORT_CODE, null, null, "{\"id\":\"B\"}", 0)));
        assertEquals("{\"id\":\"B\"}", pdfService.getPdf(REPORT_CODE).getContent());
        // 调用，并断言异常：版本号过期、首次保存后仍不带版本号
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, null, PDF_JSON, 0)), AJ_DATA_VERSION_CONFLICT);
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, null, PDF_JSON, null)), AJ_DATA_VERSION_CONFLICT);
        // 调用，并断言异常：报表编号不一致（删除后同编码重建）、报表不存在、不是 PDF
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, null, PDF_JSON, 1).setReportId(-1L)),
                AJ_DATA_VERSION_CONFLICT);
        assertServiceException(() -> pdfService.savePdf(saveReq("no_such_code", null, null, PDF_JSON, null)), AJ_PDF_REPORT_NOT_EXISTS);
        assertServiceException(() -> pdfService.savePdf(saveReq("word_demo", null, null, PDF_JSON, null)),
                AJ_PDF_REPORT_TYPE_INVALID, "word_demo");
        // 调用，并断言异常：内容不是严格 JSON 对象、查询参数不是对象
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, null, "[1]", 1)), AJ_PDF_JSON_INVALID);
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, null, "{'a':1}", 1)), AJ_PDF_JSON_INVALID);
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, null, "{} x", 1)), AJ_PDF_JSON_INVALID);
        assertServiceException(() -> pdfService.savePdf(saveReq(REPORT_CODE, null, "{\"a\":1}", PDF_JSON, 1)),
                AJ_PDF_SET_PARAM_INVALID, "数据集 a 的参数不是 JSON 对象");
        // 断言：失败的保存没有改动内容
        assertEquals(1, pdfService.getPdf(REPORT_CODE).getVersion());
    }

    @Test
    public void testDeleteAndCopyReport_pdfContentFollows() {
        // mock 数据：PDF 报表与内容
        AjReportDO report = insertReport(REPORT_CODE, PDF);
        pdfService.savePdf(saveReq(REPORT_CODE, Collections.singletonList("order"), SET_PARAM, PDF_JSON, null));

        // 调用：复制报表；断言：内容复制到新编码，版本号从 0 开始
        AjReportCopyReqVO copyReqVO = new AjReportCopyReqVO();
        copyReqVO.setId(report.getId());
        copyReqVO.setCode("pdf_invoice_copy");
        copyReqVO.setName("发票套打（副本）");
        reportService.copyReport(copyReqVO);
        AjPdfDO copy = pdfService.getPdf("pdf_invoice_copy");
        assertEquals(PDF_JSON, copy.getContent());
        assertEquals(SET_PARAM, copy.getSetParam());
        assertEquals(0, copy.getVersion());
        assertNotEquals(pdfService.getPdf(REPORT_CODE).getId(), copy.getId());

        // 调用：删除源报表；断言：只逻辑删除源报表的内容，副本保留
        reportService.deleteReport(report.getId());
        assertNull(pdfService.getPdf(REPORT_CODE));
        assertEquals(1, countRows(REPORT_CODE, true));
        assertNotNull(pdfService.getPdf("pdf_invoice_copy"));
        verifyNoInteractions(wordService);
    }

    // ========== preview / export / import ==========

    @Test
    public void testPreviewPdf_bindingFilledSetParamMergedWithPdfData() throws Exception {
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
        pdfService.savePdf(saveReq(REPORT_CODE, Arrays.asList("order", "items", "secret", "secret2"),
                "{\"order\":{\"orderNo\":\"A001\",\"type\":\"VAT\"}}", template.toJSONString(), null));
        mockData();
        pdfService.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用：请求只改 order 的 orderNo
        AjPdfRespVO preview = pdfController.previewPdf(previewReq(REPORT_CODE, "{\"order\":{\"orderNo\":\"A002\"}}")).getData();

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
        // 断言：同次生成的 PDF（base64）：底图两页，叠加了同一份数据
        try (PDDocument document = Loader.loadPDF(Base64.decode(preview.getPdfData()))) {
            assertEquals(2, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("BASE-1") && text.contains("客户：张三") && text.contains("INV-2026-001"), text);
        }
        // 断言：查询参数按数据集、参数覆盖保存的，用于取数并返回；每个数据集只取一次；未登记的、只被隐藏或不输出的元素引用的不取数；
        // 库里的模板不变
        assertEquals("{\"order\":{\"orderNo\":\"A002\",\"type\":\"VAT\"}}", preview.getSetParam());
        verify(dataSetService).getDataSetDataPage("order", params("orderNo", "A002", "type", "VAT"));
        verify(dataSetService).getDataSetDataPage("items", new HashMap<>());
        verify(dataSetService, times(2)).getDataSetDataPage(any(), any());
        assertEquals(template.toJSONString(), pdfService.getPdf(REPORT_CODE).getContent());
        assertEquals("发票套打", preview.getReportName());
    }

    @Test
    public void testPreviewPdf_unsupportedOrExternalBase_rejectedWithoutFetch() {
        // mock 数据：引用外部地址的底图（库里的快照可能来自浏览器端导入）
        insertReport(REPORT_CODE, PDF);
        pdfMapper.insert(AjPdfDO.builder().reportCode(REPORT_CODE).content("{\"schema\":\"univer-pdf-unit\",\"sourceDocumentRef\":"
                + "{\"dataUri\":\"http://127.0.0.1:1/secret.pdf\"},\"document\":{\"pageOrder\":[\"p\"],\"pages\":{\"p\":{\"id\":\"p\","
                + "\"sourcePageNumber\":1}}}}").build());

        // 调用，并断言异常：底图不按地址下载，预览、导出同样报错
        assertServiceException(() -> pdfService.previewPdf(previewReq(REPORT_CODE, null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图只支持内嵌的 PDF（data:application/pdf;base64），不读取外部地址");
        assertServiceException(() -> pdfService.exportPdf(previewReq(REPORT_CODE, null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "底图只支持内嵌的 PDF（data:application/pdf;base64），不读取外部地址");
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExportPdf_overlayOnBase() throws Exception {
        // mock 数据：系统中文字体
        saveTemplate(null);
        mockData();
        pdfService.setFontFinder(AjWordTestFixtures.requireSystemFont());
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：通过接口导出
        pdfController.exportPdf(previewReq(REPORT_CODE, null), response);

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
        // 调用，并断言异常：报表不存在、不是 PDF、尚未保存内容
        assertServiceException(() -> pdfService.exportPdf(previewReq("no_such_code", null)), AJ_PDF_REPORT_NOT_EXISTS);
        insertReport("word_demo", "word");
        assertServiceException(() -> pdfService.previewPdf(previewReq("word_demo", null)), AJ_PDF_REPORT_TYPE_INVALID, "word_demo");
        insertReport(REPORT_CODE, PDF);
        assertServiceException(() -> pdfService.exportPdf(previewReq(REPORT_CODE, null)), AJ_PDF_CONTENT_NOT_EXISTS);
        // 调用，并断言异常：库里的内容不是 JSON 对象（绕过保存校验写入）
        pdfMapper.insert(AjPdfDO.builder().reportCode(REPORT_CODE).content("not json").build());
        assertServiceException(() -> pdfService.previewPdf(previewReq(REPORT_CODE, null)), AJ_PDF_JSON_INVALID);
        // 调用，并断言异常：有不支持的元素
        pdfMapper.deleteByReportCode(REPORT_CODE);
        pdfMapper.insert(AjPdfDO.builder().reportCode(REPORT_CODE).content("{\"schema\":\"univer-pdf-unit\",\"document\":{\"pageOrder\":[\"p\"],"
                + "\"pages\":{\"p\":{\"id\":\"p\"}}},\"editState\":{\"elementsByPage\":{\"p\":{\"q\":{\"id\":\"q\",\"type\":\"qrcode\","
                + "\"transform\":{\"left\":0,\"top\":0,\"width\":10,\"height\":10}}}}}}").build());
        assertServiceException(() -> pdfService.exportPdf(previewReq(REPORT_CODE, null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页的「二维码」元素 q（qrcode）");
        // 断言：预览同次生成 PDF，同样报错（查看器显示的就是导出的结果）
        assertServiceException(() -> pdfService.previewPdf(previewReq(REPORT_CODE, null)), AJ_PDF_TEMPLATE_UNSUPPORTED,
                "第 1 页的「二维码」元素 q（qrcode）");
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testImportPdf_convertedNotSaved() throws Exception {
        // mock 数据：登记报表，还没有内容
        insertReport(REPORT_CODE, PDF);

        // 调用：通过接口导入带活动内容的 PDF
        AjPdfImportRespVO result = pdfController.importPdf(new MockMultipartFile("file", "增值税发票.pdf", "application/pdf",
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
        assertNull(pdfService.getPdf(REPORT_CODE));
        assertEquals(0, countRows(REPORT_CODE, false));

        // 调用，并断言异常：空文件、不是 PDF、内容损坏
        assertServiceException(() -> pdfService.importPdf(new byte[0], null), AJ_PARAM_REQUIRED, "PDF 文件");
        assertServiceException(() -> pdfService.importPdf("abc".getBytes(StandardCharsets.UTF_8), "a.pdf"), AJ_PDF_IMPORT_FAILED, "不是 PDF 文件");
        assertServiceException(() -> pdfService.importPdf("%PDF-1.7\nbroken".getBytes(StandardCharsets.UTF_8), "a.pdf"),
                AJ_PDF_IMPORT_FAILED, "不是有效的 PDF 文件，或内容无法解析");
    }

    // ========== 多租户 ==========

    /**
     * 挂上宿主的租户插件，验证同编码的 PDF 报表按租户隔离，同 Word
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjPdfServiceImpl.class, AjReportServiceImpl.class, AjPdfController.class,
            AjShareAccessServiceImplTest.TenantPluginConfig.class, AjPdfServiceImplTest.PropertiesConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjPdfServiceImpl pdfService;
        @Resource
        private AjPdfController pdfController;
        @Resource
        private AjReportMapper reportMapper;

        @MockitoBean
        private AjDataSetService dataSetService;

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

        private AjPdfSaveReqVO saveReq(AjReportDO report, String content, Integer version) {
            AjPdfSaveReqVO reqVO = new AjPdfSaveReqVO();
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
            TenantUtils.execute(TENANT_ID, () -> pdfService.savePdf(saveReq(report, PDF_JSON, null)));
            TenantUtils.execute(OTHER_TENANT_ID, () -> pdfService.savePdf(saveReq(otherReport, "{\"id\":\"other\"}", null)));

            // 调用：本租户更新；断言：只改本租户的行
            TenantContextHolder.setTenantId(TENANT_ID);
            assertEquals(1, pdfService.savePdf(saveReq(report, "{\"id\":\"A\"}", 0)));
            assertEquals("{\"id\":\"A\"}", pdfController.getPdf(REPORT_CODE).getData().getContent());
            AjPdfRespVO other = TenantUtils.execute(OTHER_TENANT_ID, () -> pdfController.getPdf(REPORT_CODE).getData());
            assertEquals("{\"id\":\"other\"}", other.getContent());
            assertEquals(0, other.getVersion());
            // 调用，并断言异常：本租户用另一租户的报表编号保存，拒绝
            assertServiceException(() -> pdfService.savePdf(saveReq(otherReport, PDF_JSON, 1)), AJ_DATA_VERSION_CONFLICT);
        }

    }

    // ========== 匿名分享 ==========

    /**
     * 绑定 AjReportProperties：{@link ShareTest} 按 @TestPropertySource 设置分享令牌密钥；其余分组用默认值（字体路径为空，探测系统字体）
     */
    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class PropertiesConfig {
    }

    /**
     * 匿名 PDF 分享的跨层用例：{@link AjShareAccessController} → {@link AjShareAccessServiceImpl}（令牌）→ {@link AjPdfServiceImpl}（填数、导出），同 Word
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjShareAccessController.class, AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
            AjShareVerifyRedisDAO.class, AjPdfServiceImpl.class, AjPdfServiceImplTest.PropertiesConfig.class})
    @TestPropertySource(properties = {
            "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789"})
    class ShareTest extends BaseDbUnitTest {

        @Resource
        private AjShareAccessController controller;
        @Resource
        private AjShareServiceImpl shareService;
        @Resource
        private AjPdfServiceImpl pdfService;
        @Resource
        private AjReportMapper reportMapper;
        @Resource
        private AjShareMapper shareMapper;

        @MockitoBean
        private AjDataSetService dataSetService;
        @MockitoBean
        private AjExcelService excelService;
        @MockitoBean
        private AjWordService wordService;
        @MockitoBean
        private AjDashboardService dashboardService;
        @MockitoBean
        private StringRedisTemplate stringRedisTemplate;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;

        /**
         * 每次取数是否处于匿名分享
         */
        private final List<Boolean> shareExecutions = new ArrayList<>();

        @BeforeEach
        @SuppressWarnings("unchecked")
        public void setUp() throws Exception {
            lenient().when(stringRedisTemplate.opsForValue()).thenReturn(mock(ValueOperations.class));
            when(securityFrameworkService.hasPermission(AJ_PDF_SHARE)).thenReturn(true);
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
            AjPdfSaveReqVO saveReqVO = new AjPdfSaveReqVO();
            saveReqVO.setReportId(report.getId());
            saveReqVO.setReportCode(REPORT_CODE);
            saveReqVO.setSetCodes(Arrays.asList("order", "items"));
            saveReqVO.setSetParam(SET_PARAM);
            saveReqVO.setContent(templateJson());
            pdfService.savePdf(saveReqVO);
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

        private AjSharePdfReqVO shareReq(String setParam) {
            AjSharePdfReqVO reqVO = new AjSharePdfReqVO();
            reqVO.setSetParam(setParam);
            return reqVO;
        }

        @Test
        public void testShare_sameDataAsAdmin() throws Exception {
            // 准备参数：正常创建分享（要求 PDF 的分享权限）、换取访问令牌
            String token = createShareAndVerify();
            verify(securityFrameworkService).hasPermission(AJ_PDF_SHARE);
            verify(securityFrameworkService, never()).hasPermission(AJ_WORD_SHARE);

            // 调用：匿名详情；断言：只有报表名称、类型
            AjSharePdfRespVO detail = controller.getPdf(token).getData();
            assertEquals("{\"reportName\":\"发票套打\",\"reportType\":\"pdf\"}", JsonUtils.toJsonString(detail));

            // 调用：匿名预览与后台预览，同一查询参数（系统中文字体）
            pdfService.setFontFinder(AjWordTestFixtures.requireSystemFont());
            String setParam = "{\"order\":{\"orderNo\":\"INV-9\"}}";
            AjSharePdfRespVO shared = controller.previewPdf(token, shareReq(setParam)).getData();
            AjPdfRespVO admin = pdfService.previewPdf(previewReq(REPORT_CODE, setParam));
            // 断言：匿名只返回名称、类型、生成的 PDF，不返回快照（底图原文件、设计数据）、查询参数；PDF 与后台预览的数据相同
            assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "pdfData")),
                    JSON.parseObject(JsonUtils.toJsonString(shared)).keySet());
            // 匿名为公开输出：底图页是图片（底图文字不可检索），叠加的数据仍是可检索的文字；后台保留底图文字
            String sharedText;
            try (PDDocument document = Loader.loadPDF(Base64.decode(shared.getPdfData()))) {
                sharedText = new PDFTextStripper().getText(document);
                assertEquals(2, document.getNumberOfPages());
                int xObjects = 0;
                for (COSName ignored : document.getPage(0).getResources().getXObjectNames()) {
                    xObjects++;
                }
                assertEquals(1, xObjects); // 底图第 1 页渲染成的一张图片
            }
            assertTrue(sharedText.contains("客户：张三") && sharedText.contains("INV-9"), sharedText);
            assertFalse(sharedText.contains("BASE-1"), sharedText);
            try (PDDocument document = Loader.loadPDF(Base64.decode(admin.getPdfData()))) {
                String adminText = new PDFTextStripper().getText(document);
                assertTrue(adminText.contains("BASE-1") && adminText.contains("客户：张三") && adminText.contains("INV-9"), adminText);
            }
            // 断言：每次预览每个数据集只取一次，匿名预览的取数处于匿名分享
            assertEquals(Arrays.asList(true, true, false, false), shareExecutions);
            verify(dataSetService, times(2)).getDataSetDataPage(eq("order"), eq(params("orderNo", "INV-9")));

            // 调用：匿名导出；断言：PDF 附件，内容同匿名预览
            MockHttpServletResponse response = new MockHttpServletResponse();
            controller.exportPdf(token, null, response);
            assertEquals("application/pdf", response.getContentType());
            assertTrue(response.getHeader("Content-Disposition").contains("pdf_invoice.pdf"));
            try (PDDocument document = Loader.loadPDF(response.getContentAsByteArray())) {
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains("客户：张三") && !text.contains("BASE-1"), text); // 同匿名预览：底图为图片
            }
        }

        @Test
        public void testShare_crossTypeAndClosedRejected() {
            // 准备参数：PDF 分享的令牌；另有 Word 报表的分享与令牌
            String token = createShareAndVerify();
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

            // 调用，并断言异常：Word 令牌访问 PDF 接口、PDF 令牌访问 Word 接口
            assertServiceException(() -> controller.getPdf(wordToken), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewPdf(wordToken, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportPdf(wordToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewWord(token, null), AJ_SHARE_LINK_INVALID);
            verifyNoInteractions(wordService);
            // 调用，并断言异常：关闭（删除）分享后拒绝
            AjShareDO share = shareMapper.selectList().stream().filter(o -> REPORT_CODE.equals(o.getReportCode())).findFirst().get();
            shareService.deleteShare(share.getId());
            assertServiceException(() -> controller.previewPdf(token, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportPdf(token, null, response), AJ_SHARE_LINK_INVALID);
            // 断言：被拒绝的请求都没有取数、没有写文件
            verifyNoInteractions(dataSetService);
            assertEquals(0, response.getContentAsByteArray().length);
        }

        @Test
        public void testShare_noPdfSharePermission_rejected() {
            // 准备参数：只有 Word 的分享权限
            reset(securityFrameworkService);
            when(securityFrameworkService.hasPermission(AJ_WORD_SHARE)).thenReturn(true);
            AjShareCreateReqVO createReqVO = new AjShareCreateReqVO();
            createReqVO.setReportCode(REPORT_CODE);
            createReqVO.setValidDays(1);

            // 调用，并断言异常：PDF 报表只认 PDF 的分享权限
            assertServiceException(() -> shareService.createShare(createReqVO), AJ_SHARE_NO_PERMISSION);
        }

    }

}
