package cn.iocoder.yudao.module.report.service.ajreport.document;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.AjDocumentController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.AjShareAccessController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.cache.AjDataSetResultCache;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFont;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFontLoader;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotReader;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjUniverSnapshotWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceQueryTestUtils;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentExcelHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentPdfHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentWordHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;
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
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.spreadsheetml.x2006.main.STCellType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtensionConfig;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.data.redis.core.ValueOperations;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_DESIGN;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDocumentServiceImpl} 的单元测试：H2 + Mock 数据集 Service
 *
 * 工作簿 JSON 是手写的；展开后的断言值按 AJ-Report 源的展开算法推出，算法本身的细节见 AjExcelSheetExpanderTest。
 * 匿名 Excel 分享的跨层链路见 @Nested 分组 {@link ShareChainIntegrationTest}（真实分享、Excel、数据集服务与 JDBC，按 OVERRIDE 独立装配）
 *
 * @author 芋道源码
 */
@Slf4j
@Import({AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjReportServiceImpl.class, AjDocumentController.class, AjDocumentExcelTest.TestConfig.class})
@SpringExtensionConfig(useTestClassScopedExtensionContext = true)
public class AjDocumentExcelTest extends BaseDbUnitTest {

    @Configuration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        public AjReportProperties ajReportProperties() {
            return new AjReportProperties();
        }

    }

    /**
     * {@link ShareChainIntegrationTest} 的配置：按 @TestPropertySource 绑定 AjReportProperties（租户、分享令牌密钥）
     */
    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class ShareChainPropertiesConfig {
    }

    /**
     * 报表编码
     */
    private static final String REPORT_CODE = "excel_sales";
    /**
     * 查询参数
     */
    private static final String SET_PARAM = "{\"sales\":{\"year\":\"2024\"}}";

    /**
     * 销售报表：标题合并 4 列；表头；一行占位符（部门、姓名、金额、备注）；合计行（合并 2 列、金额公式）；全表边框
     */
    private static final String SALES_JSON = "[{\"name\":\"销售报表\",\"index\":\"1\",\"status\":1,\"data\":[[null]],\"config\":{"
            + "\"merge\":{\"0_0\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":4}},"
            + "\"columnlen\":{\"0\":90,\"1\":100,\"2\":110,\"3\":160},"
            + "\"borderInfo\":[{\"rangeType\":\"range\",\"borderType\":\"border-all\",\"style\":\"1\",\"color\":\"#000000\","
            + "\"range\":[{\"row\":[1,5],\"column\":[0,3]}]}]},\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"销售报表\",\"m\":\"销售报表\",\"bl\":1,\"fs\":16,\"ht\":0,\"bg\":\"#d9e1f2\",\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":4}}},"
            + "{\"r\":0,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},{\"r\":0,\"c\":2,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},{\"r\":0,\"c\":3,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"部门\",\"m\":\"部门\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},"
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"姓名\",\"m\":\"姓名\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},"
            + "{\"r\":1,\"c\":2,\"v\":{\"v\":\"销售额\",\"m\":\"销售额\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},"
            + "{\"r\":1,\"c\":3,\"v\":{\"v\":\"备注\",\"m\":\"备注\",\"bl\":1,\"ht\":0,\"bg\":\"#f2f2f2\"}},"
            + "{\"r\":2,\"c\":0,\"v\":{\"v\":\"#{sales.dept}\",\"m\":\"#{sales.dept}\"}},"
            + "{\"r\":2,\"c\":1,\"v\":{\"v\":\"#{sales.name}\",\"m\":\"#{sales.name}\"}},"
            + "{\"r\":2,\"c\":2,\"v\":{\"v\":\"#{sales.amount}\",\"m\":\"#{sales.amount}\",\"ht\":2,\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":2,\"c\":3,\"v\":{\"v\":\"#{sales.note}\",\"m\":\"#{sales.note}\"}},"
            + "{\"r\":3,\"c\":0,\"v\":{\"v\":\"合计\",\"m\":\"合计\",\"bl\":1,\"ht\":0,\"mc\":{\"r\":3,\"c\":0,\"rs\":1,\"cs\":2}}},"
            + "{\"r\":3,\"c\":2,\"v\":{\"v\":0,\"f\":\"=SUM(C3:C5)\",\"bl\":1,\"ht\":2,\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":3,\"c\":3,\"v\":{\"v\":\"以上为统计数据\",\"m\":\"以上为统计数据\"}}"
            + "]}]";

    @Resource
    private AjDocumentServiceImpl documentService;
    @Resource
    private AjDocumentExcelHandler excelHandler;
    @Resource
    private AjDocumentController documentController;
    @Resource
    private AjReportMapper reportMapper;
    @MockitoSpyBean
    private AjReportServiceImpl reportService;
    @Resource
    private AjReportProperties properties;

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
    public void tearDown() {
        excelHandler.setFontFinder(AjPdfSystemFontFinder.defaultFinder());
        properties.getExcel().setPdfFontPath(null);
        SecurityContextHolder.clearContext();
    }

    private AjReportDO insertReport(String code, String type) {
        AjReportDO report = AjReportDO.builder().name("销售报表").code(code).groupName("演示").type(type).build();
        reportMapper.insert(report);
        return report;
    }

    /**
     * 保存请求：报表编号、版本号取当前同编码的报表（同设计器刚打开时详情返回的；从未保存过内容的报表版本号是 0），报表不存在时为空
     */
    private AjDocumentDesignReqVO saveReq(String code, List<String> setCodes, String setParam, String content) {
        AjReportDO report = reportMapper.selectMetaByCode(code);
        AjDocumentDesignReqVO reqVO = new AjDocumentDesignReqVO();
        reqVO.setReportId(report != null ? report.getId() : null);
        reqVO.setVersion(report != null ? report.getVersion() : null);
        reqVO.setReportCode(code);
        reqVO.setSetCodes(setCodes);
        reqVO.setSetParam(setParam);
        reqVO.setContent(snapshot(content));
        return reqVO;
    }

    /**
     * 测试里的模板按内部模型的工作表数组书写（便于对照既有断言），保存、落库前写成 Univer 工作簿快照（上游跟进 AF.24）：
     * 经写出器写出，公式放回 f，工作表带设计器新建工作簿的默认样式；不是工作表数组的内容（各种非法内容的用例）原样返回
     */
    static String snapshot(String content) {
        List<JSONObject> sheets;
        try {
            Object parsed = content == null ? null : JSON.parse(content);
            if (!(parsed instanceof JSONArray) || ((JSONArray) parsed).isEmpty()) {
                return content;
            }
            sheets = new ArrayList<>();
            for (Object item : (JSONArray) parsed) {
                if (!(item instanceof JSONObject)) {
                    return content;
                }
                sheets.add((JSONObject) item);
            }
        } catch (RuntimeException ex) {
            return content;
        }
        // 写出器只有预览这一种写法（公式格只带值，公式文本在 custom.ajFormula）：把公式放回 f，就是设计器保存的模板的形状
        JSONObject snapshot = withDesignerDefaults(AjUniverSnapshotWriter.writePreview(sheets));
        for (Object sheet : snapshot.getJSONObject("sheets").values()) {
            JSONObject cellData = ((JSONObject) sheet).getJSONObject("cellData");
            if (cellData == null) {
                continue;
            }
            for (Object row : cellData.values()) {
                for (Object item : ((JSONObject) row).values()) {
                    JSONObject cell = (JSONObject) item;
                    JSONObject custom = cell.getJSONObject("custom");
                    if (custom != null && custom.get(AjUniverSnapshotUtil.KEY_PREVIEW_FORMULA) != null) {
                        cell.put("f", custom.remove(AjUniverSnapshotUtil.KEY_PREVIEW_FORMULA));
                        if (custom.isEmpty()) {
                            cell.remove("custom");
                        }
                    }
                }
            }
        }
        return com.alibaba.fastjson2.JSON.toJSONString(snapshot);
    }

    /**
     * 工作表带上设计器新建工作簿的默认样式（垂直居中、水平靠左，同前端运行时的 createEmptySnapshot）：
     * 没有默认样式的工作表，读取器会把数值、逻辑值的常规对齐写成显式对齐，按工作表数组写的期望值里没有这些
     */
    private static JSONObject withDesignerDefaults(JSONObject snapshot) {
        for (Object sheet : snapshot.getJSONObject("sheets").values()) {
            ((JSONObject) sheet).put("defaultStyle",
                    new JSONObject().fluentPut("vt", 2).fluentPut("ht", 1));
        }
        return snapshot;
    }

    /**
     * 预览、详情返回的快照读回内部模型的工作表数组，沿用按工作表数组写的断言。
     * 预览快照的公式格只带重算后的值，公式文本在 custom.ajFormula，这里放回 f，便于断言公式随展开的改写
     */
    static JSONArray sheets(String content) {
        JSONObject snapshot = AjUniverSnapshotUtil.parse(content);
        for (Object sheet : snapshot.getJSONObject("sheets").values()) {
            JSONObject cellData = ((JSONObject) sheet).getJSONObject("cellData");
            if (cellData == null) {
                continue;
            }
            for (Object row : cellData.values()) {
                for (Object item : ((JSONObject) row).values()) {
                    JSONObject cell = (JSONObject) item;
                    JSONObject custom = cell.getJSONObject("custom");
                    if (custom != null && custom.get(AjUniverSnapshotUtil.KEY_PREVIEW_FORMULA) != null) {
                        assertFalse(cell.containsKey("f"), "预览快照不带公式");
                        cell.put("f", custom.get(AjUniverSnapshotUtil.KEY_PREVIEW_FORMULA));
                    }
                }
            }
        }
        return new JSONArray(new ArrayList<Object>(AjUniverSnapshotReader.read(snapshot)));
    }

    /**
     * 期望的展开结果（工作表数组）写成预览快照的 JSON 文本，与预览返回的内容整体比较
     */
    static String previewSnapshot(JSONArray expected) {
        List<JSONObject> sheets = new ArrayList<>();
        for (Object item : expected) {
            sheets.add((JSONObject) item);
        }
        return com.alibaba.fastjson2.JSON.toJSONString(withDesignerDefaults(AjUniverSnapshotWriter.writePreview(sheets)));
    }

    private static List<String> codes(String... codes) {
        return Arrays.asList(codes);
    }

    /**
     * 模拟设计器：带上详情或上次保存返回的版本号
     */
    private AjDocumentDesignReqVO saveReq(String code, List<String> setCodes, String setParam, String content, Integer version) {
        AjDocumentDesignReqVO reqVO = saveReq(code, setCodes, setParam, content);
        reqVO.setVersion(version);
        return reqVO;
    }

    /**
     * 按报表编码统计报表行数，绕过逻辑删除过滤
     */
    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 按报表编码统计已保存过内容的未删除报表行数：内容与报表在同一行，没保存过内容的行不算
     */
    private int countContentRows(String reportCode) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = false and \"content\" is not null", Integer.class, reportCode);
    }

    /**
     * 报表当前的版本号
     */
    private Integer version(String code) {
        return reportMapper.selectMetaByCode(code).getVersion();
    }

    /**
     * 带内容读出 Excel 报表行
     */
    private AjReportDO selectReport(String code) {
        return reportMapper.selectWithContentByCode(code, Collections.singletonList("excel"));
    }

    private static void mockLogin(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue()),
                new MockHttpServletRequest());
    }

    private void saveSales() {
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON));
    }

    private void mockSales() {
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("dept", "研发部", "name", "张三", "amount", "1234.5", "note", "良好"),
                row("dept", "研发部", "name", "李四", "amount", "2000", "note", null),
                row("dept", "市场部", "name", "王五", "amount", "876.25", "note", "超额完成目标")), 0L));
    }

    private static JSONObject row(Object... keyValues) {
        JSONObject row = new JSONObject();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put((String) keyValues[i], keyValues[i + 1]);
        }
        return row;
    }

    private static Map<String, JSONObject> cells(AjDocumentDesignRespVO preview) {
        JSONArray sheets = sheets(preview.getContent());
        Map<String, JSONObject> cells = new LinkedHashMap<>();
        for (Object o : sheets.getJSONObject(0).getJSONArray("celldata")) {
            JSONObject cell = (JSONObject) o;
            cells.put(cell.getInteger("r") + "," + cell.getInteger("c"), cell);
        }
        return cells;
    }

    private static String value(Map<String, JSONObject> cells, int r, int c) {
        JSONObject cell = cells.get(r + "," + c);
        assertNotNull(cell, "(" + r + "," + c + ") 应该有单元格：" + cells.keySet());
        return cell.getJSONObject("v").getString("v");
    }

    /**
     * 报表编号：匿名分享按校验令牌时确认的编号取内容
     */
    private Long id(String code) {
        return reportMapper.selectMetaByCode(code).getId();
    }

    private static AjDocumentPreviewReqVO previewReq(String code, String setParam) {
        AjDocumentPreviewReqVO reqVO = new AjDocumentPreviewReqVO();
        reqVO.setReportCode(code);
        reqVO.setSetParam(setParam);
        return reqVO;
    }

    private static XSSFWorkbook readXlsx(AjDocumentExportRespBO file) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(file.getContent()));
    }

    @Test
    public void testGetExcel_notSavedYet_returnsBasicInfoOnly() {
        // mock 数据：只登记报表，没有保存 Excel 内容；另有一个大屏报表
        AjReportDO report = insertReport(REPORT_CODE, "excel");
        insertReport("screen_demo", "screen");

        // 调用
        AjDocumentDesignRespVO unsaved = documentService.getDocumentDesign(REPORT_CODE);
        // 断言：未保存内容时只有报表编号、编码、名称、类型和版本号（版本号现在有值）
        assertNotNull(unsaved);
        assertEquals(report.getId(), unsaved.getReportId());
        assertEquals(REPORT_CODE, unsaved.getReportCode());
        assertEquals("销售报表", unsaved.getReportName());
        assertEquals("excel", unsaved.getReportType());
        assertEquals(0, unsaved.getVersion());
        assertNull(unsaved.getContent());
        // 编码为空、编码不存在、不是数据报表（大屏）都返回 null
        assertNull(documentService.getDocumentDesign(null));
        assertNull(documentService.getDocumentDesign("no_such_code"));
        assertNull(documentService.getDocumentDesign("screen_demo"));
    }

    @Test
    public void testGetExcel_noDesignPermissionAndReportClosed_notExists() {
        // mock 数据：已关闭的 Excel 报表；当前用户没有设计权限
        reportMapper.insert(AjReportDO.builder().name("销售报表").code(REPORT_CODE).type("excel")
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
    public void testGetExcel_outOfViewScope_noAccess() {
        // mock 数据：只指定用户 999 可见的 Excel 报表；当前登录用户 101 不在范围内
        reportMapper.insert(AjReportDO.builder().name("销售报表").code(REPORT_CODE).type("excel")
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build());
        mockLogin(101L);

        // 调用，并断言异常：指定范围外的登录用户得到无权限；指定的用户可以读
        assertServiceException(() -> documentService.getDocumentDesign(REPORT_CODE), AJ_REPORT_NO_ACCESS);
        // 断言
        mockLogin(999L);
        assertNotNull(documentService.getDocumentDesign(REPORT_CODE));
    }

    @Test
    public void testImportExcel_doesNotNeedAnyReport() throws IOException {
        // mock 数据：库里没有任何报表；login 也没有
        assertEquals(0L, reportMapper.selectCount());
        java.io.ByteArrayOutputStream xlsx = new java.io.ByteArrayOutputStream();
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            workbook.createSheet("导入").createRow(0).createCell(0).setCellValue("你好");
            workbook.write(xlsx);
        }

        // 调用
        AjDocumentImportRespVO imported = documentService.importDocument("excel", xlsx.toByteArray(), "导入.xlsx");
        // 断言：只把文件转成快照返回，不读、不校验、不写任何报表
        assertTrue(imported.getContent().contains("你好"));
        assertTrue(imported.getWarnings().isEmpty()); // xlsx 导入没有降级提示，固定为空数组
        assertNull(imported.getFileName());
        assertNull(imported.getPageCount());
        assertEquals(0L, reportMapper.selectCount());
        verifyNoInteractions(roleApi, permissionApi, adminUserApi);
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    @Test
    public void testGetExcelController_notSavedYet_basicInfoThenSavedContent() {
        // mock 数据：新建的 Excel 报表还没有内容；另有一个大屏报表
        insertReport(REPORT_CODE, "excel");
        insertReport("screen_demo", "screen");

        // 调用：/report/aj/document/get-design 读未保存内容的 Excel 报表
        AjDocumentDesignRespVO unsaved = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 断言：报表编号、编码、名称、类型和报表当前的版本号照常返回；内容、数据集、查询参数为空
        Long reportId = reportMapper.selectMetaByCode(REPORT_CODE).getId();
        assertEquals(reportId, unsaved.getReportId());
        assertEquals(REPORT_CODE, unsaved.getReportCode());
        assertEquals("销售报表", unsaved.getReportName());
        assertEquals("excel", unsaved.getReportType());
        assertEquals(0, unsaved.getVersion());
        assertNull(unsaved.getContent());
        assertNull(unsaved.getSetCodes());
        assertNull(unsaved.getSetParam());
        assertEquals(0, unsaved.getVersion());
        // 断言：报表不存在、不是数据报表、编码为空时仍返回 null
        assertNull(documentController.getDocumentDesign("no_such_code").getData());
        assertNull(documentController.getDocumentDesign("screen_demo").getData());
        assertNull(documentController.getDocumentDesign("").getData());

        // 调用：设计器按返回的报表编号、版本号首次保存，再读取
        AjDocumentDesignReqVO firstSave = saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, unsaved.getVersion());
        firstSave.setReportId(unsaved.getReportId());
        assertEquals(1, documentService.designDocument(firstSave));
        AjDocumentDesignRespVO saved = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 断言：已有内容时返回保存的内容与版本号，另带报表编号
        assertEquals(reportId, saved.getReportId());
        assertEquals(reportId, saved.getId());
        assertEquals(snapshot(SALES_JSON), saved.getContent());
        assertEquals(codes("sales"), saved.getSetCodes());
        assertEquals(1, saved.getVersion());
        assertEquals("销售报表", saved.getReportName());

        // 调用：报表删除后（Excel 内容在同一行，一起删除）
        reportMapper.delete(AjReportDO::getCode, REPORT_CODE);
        // 断言：返回 null
        assertNull(documentController.getDocumentDesign(REPORT_CODE).getData());
    }

    @Test
    public void testGetExcelController_outOfViewScope_rejected() {
        // mock 数据：只指定用户 999 可见的 Excel 报表；当前登录用户 101 不在范围内
        reportMapper.insert(AjReportDO.builder().name("销售报表").code(REPORT_CODE).type("excel")
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build());
        mockLogin(101L);

        // 调用，并断言异常：详情先校验可见范围；指定的用户可以读
        assertServiceException(() -> documentController.getDocumentDesign(REPORT_CODE), AJ_REPORT_NO_ACCESS);
        // 断言
        mockLogin(999L);
        assertNotNull(documentController.getDocumentDesign(REPORT_CODE).getData());
    }

    @Test
    public void testSaveExcel_firstSaveThenUpdate_sameRow() {
        // mock 数据：登记报表，还没保存过内容，版本号为 0
        AjReportDO report = insertReport(REPORT_CODE, "excel");
        assertNull(selectReport(REPORT_CODE).getContent());

        // 调用，并断言：首次保存带报表当前的版本号，返回新版本号，内容写在报表行上
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 0)));
        AjReportDO inserted = selectReport(REPORT_CODE);
        Long id = inserted.getId();
        assertEquals(report.getId(), id);
        assertEquals(REPORT_CODE, inserted.getCode());
        assertEquals(codes("sales"), inserted.getSetCodes());
        assertEquals(SET_PARAM, inserted.getSetParam());
        assertEquals(snapshot(SALES_JSON), inserted.getContent());
        assertEquals(1, inserted.getVersion());
        assertFalse(inserted.getDeleted());

        // 调用，并断言：更新时同一接口、同一编码，带上版本号更新同一行，版本号递增，创建时间不变
        String newJson = "[{\"name\":\"新\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"新内容\"}}]}]";
        assertEquals(2, documentService.designDocument(saveReq(REPORT_CODE, codes("sales", "other"), "{}", newJson, 1)));
        assertEquals(1L, reportMapper.selectCount());
        AjReportDO updated = reportMapper.selectWithContentByCode(REPORT_CODE, Collections.singletonList("excel"));
        assertEquals(id, updated.getId());
        assertEquals(codes("sales", "other"), updated.getSetCodes());
        assertEquals("{}", updated.getSetParam());
        assertEquals(snapshot(newJson), updated.getContent());
        assertEquals(2, updated.getVersion());
        assertEquals(inserted.getCreateTime(), updated.getCreateTime());

        // 调用：get
        AjDocumentDesignRespVO resp = documentService.getDocumentDesign(REPORT_CODE);
        // 断言：返回保存的内容和版本号，另带报表编号、编码、名称、类型
        assertEquals(id, resp.getId());
        assertEquals(2, resp.getVersion());
        assertEquals(snapshot(newJson), resp.getContent());
        assertEquals(codes("sales", "other"), resp.getSetCodes());
    }

    @Test
    public void testSaveExcel_staleVersion_conflictAndNotOverwritten() {
        // mock 数据：已保存一份 Excel（版本 1）
        saveSales();
        // 两个设计器都打开了版本 1；A 先保存成功
        assertEquals(2, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON.replace("销售报表", "A"), 1)));

        // 调用，并断言异常：B 带着旧版本保存，冲突，内容保持 A 的
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM,
                SALES_JSON.replace("销售报表", "B"), 1)), AJ_DATA_VERSION_CONFLICT);
        // 断言
        AjReportDO excel = selectReport(REPORT_CODE);
        assertTrue(excel.getContent().contains("\"A\""));
        assertEquals(2, excel.getVersion());
        // 不存在的版本号同样冲突；带上最新版本可以继续保存
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 9)),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(3, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 2)));
    }

    @Test
    public void testSaveExcel_versionRequired_rejected() {
        // mock 数据：登记报表，还没有 Excel 内容
        insertReport(REPORT_CODE, "excel");

        // 调用，并断言异常：从未保存过内容的报表也必须带版本号（用它当前的 0），不带版本号拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, null)),
                AJ_REPORT_VERSION_REQUIRED);
        // 断言
        assertNull(selectReport(REPORT_CODE).getContent());
        assertEquals(0, version(REPORT_CODE));

        // 调用：带上当前版本号保存成功；之后不带版本号同样拒绝，内容不变
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 0)));
        // 调用，并断言异常
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM,
                SALES_JSON.replace("销售报表", "B"), null)), AJ_REPORT_VERSION_REQUIRED);
        // 断言
        assertEquals(snapshot(SALES_JSON), selectReport(REPORT_CODE).getContent());
        assertEquals(1, version(REPORT_CODE));
    }

    @Test
    public void testSaveExcel_firstSaveRace_secondWithOldVersionConflicts() {
        // mock 数据：登记报表，还没有 Excel 内容
        insertReport(REPORT_CODE, "excel");
        // 两个设计器打开时都没有内容（版本号都是 0）；A 先首次保存
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 0)));

        // 调用，并断言异常：B 也带着版本 0 保存，冲突，不覆盖 A
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("other"), "{}", SALES_JSON, 0)),
                AJ_DATA_VERSION_CONFLICT);
        // 断言
        assertEquals(1, countContentRows(REPORT_CODE));
        assertEquals(codes("sales"), selectReport(REPORT_CODE).getSetCodes());
    }

    @Test
    public void testSaveExcel_updateReportBasicInfo_staleDesignerConflicts() {
        // mock 数据：报表已保存内容（版本 1）；设计器 A 打开了版本 1
        saveSales();
        AjReportDO report = reportMapper.selectMetaByCode(REPORT_CODE);
        AjDocumentDesignRespVO opened = documentController.getDocumentDesign(REPORT_CODE).getData();
        assertEquals(1, opened.getVersion());

        // 调用：另一个人修改了报表的基本信息，版本号加一
        AjReportSaveReqVO updateReqVO = new AjReportSaveReqVO();
        updateReqVO.setId(report.getId());
        updateReqVO.setCode(REPORT_CODE);
        updateReqVO.setType("excel");
        updateReqVO.setName("销售报表（改名）");
        updateReqVO.setVersion(1);
        reportService.updateReport(updateReqVO, Collections.singletonList("excel"));
        assertEquals(2, version(REPORT_CODE));
        // 断言：旧设计页面 A 带着版本 1 保存，冲突，内容没被覆盖，名称保持新的
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM,
                SALES_JSON.replace("销售报表", "A"), opened.getVersion())), AJ_DATA_VERSION_CONFLICT);
        assertEquals(snapshot(SALES_JSON), selectReport(REPORT_CODE).getContent());
        assertEquals("销售报表（改名）", selectReport(REPORT_CODE).getName());
        // 断言：重新打开拿到新版本后可以保存
        assertEquals(3, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM,
                SALES_JSON.replace("销售报表", "A"), version(REPORT_CODE))));
    }

    @Test
    public void testSaveExcel_logicalDeletedThenRecreated() {
        // mock 数据：保存两次，版本号到 2
        saveSales();
        assertEquals(2, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 1)));
        AjReportDO oldReport = reportMapper.selectMetaByCode(REPORT_CODE);
        AjDocumentDesignReqVO stale = saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, 2);

        // 逻辑删除报表（内容在同一行，一起删）：读不到旧内容，行仍在
        reportService.deleteReport(oldReport.getId(), Collections.singletonList("excel"));
        assertNull(documentService.getDocumentDesign(REPORT_CODE));
        assertEquals(1, countRows(REPORT_CODE, true));
        assertEquals(0, countRows(REPORT_CODE, false));

        // 调用，并断言异常：删除前打开的设计器带着旧版本保存，报表不存在，不会“复活”旧内容
        assertServiceException(() -> documentService.designDocument(stale), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countRows(REPORT_CODE, false));

        // 同编码重建后首次保存：新的一行、版本号从 0 开始，没有唯一索引的冲突
        insertReport(REPORT_CODE, "excel");
        String newJson = "[{\"name\":\"重建\",\"celldata\":[]}]";
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes("other"), "{}", newJson)));
        AjDocumentDesignRespVO resp = documentService.getDocumentDesign(REPORT_CODE);
        assertEquals(snapshot(newJson), resp.getContent());
        assertEquals(codes("other"), resp.getSetCodes());
        assertEquals(1, resp.getVersion());
        assertEquals(1, countRows(REPORT_CODE, true));
        assertEquals(1, countRows(REPORT_CODE, false));
    }

    @Test
    public void testSaveExcel_reportRecreated_staleDesignerRejected() {
        // mock 数据：旧报表已保存（版本 1）；旧设计器 A 打开了已保存的内容
        AjReportDO oldReport = insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON));
        AjDocumentDesignRespVO stale = documentController.getDocumentDesign(REPORT_CODE).getData();
        assertEquals(oldReport.getId(), stale.getReportId());
        // 删除报表后同编码重建
        reportService.deleteReport(oldReport.getId(), Collections.singletonList("excel"));
        AjReportDO newReport = insertReport(REPORT_CODE, "excel");

        // 调用，并断言异常：旧设计器 B（打开时还没有内容）带旧报表编号保存，拒绝，不在新报表上建内容
        AjDocumentDesignReqVO staleFirst = saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON);
        staleFirst.setReportId(oldReport.getId());
        assertServiceException(() -> documentService.designDocument(staleFirst), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 准备参数
        String newJson = "[{\"name\":\"重建\",\"celldata\":[]}]";

        // 调用：新设计器首次保存
        Integer version = documentService.designDocument(saveReq(REPORT_CODE, codes("other"), "{}", newJson));
        // 断言：版本号从 0 到 1，与旧设计器 A 手上的版本号相同
        assertEquals(1, version);
        assertEquals(1, stale.getVersion());

        // 准备参数：旧设计器 A 带旧报表编号、同样的版本号保存（含晚到的请求）
        AjDocumentDesignReqVO staleUpdate = saveReq(REPORT_CODE, stale.getSetCodes(), stale.getSetParam(), SALES_JSON, stale.getVersion());
        staleUpdate.setReportId(stale.getReportId());

        // 调用，并断言异常：拒绝（只靠版本号区分不了）
        assertServiceException(() -> documentService.designDocument(staleUpdate), AJ_REPORT_NOT_EXISTS);
        // 断言：新内容不被覆盖
        assertEquals(snapshot(newJson), documentService.getDocumentDesign(REPORT_CODE).getContent());

        // 调用，并断言异常：其它报表的编号、没带编号（升级前打开的页面）同样拒绝
        AjReportDO other = insertReport("excel_other", "excel");
        AjDocumentDesignReqVO otherId = saveReq(REPORT_CODE, codes("other"), "{}", newJson, 1);
        otherId.setReportId(other.getId());
        assertServiceException(() -> documentService.designDocument(otherId), AJ_REPORT_NOT_EXISTS);
        // 断言
        AjDocumentDesignReqVO noId = saveReq(REPORT_CODE, codes("other"), "{}", newJson, 1);
        noId.setReportId(null);
        assertServiceException(() -> documentService.designDocument(noId), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(1, documentService.getDocumentDesign(REPORT_CODE).getVersion());

        // 准备参数
        AjDocumentDesignReqVO fresh = saveReq(REPORT_CODE, codes("other"), "{}", newJson, 1);

        // 调用
        Integer freshVersion = documentService.designDocument(fresh);
        // 断言：新设计器带新报表编号继续保存，版本号照常递增
        assertEquals(newReport.getId(), fresh.getReportId());
        assertEquals(2, freshVersion);
    }

    @Test
    public void testSaveExcel_reportLogicalDeleted_rejected() {
        // mock 数据：报表已被逻辑删除
        insertReport(REPORT_CODE, "excel");
        reportMapper.delete(AjReportDO::getCode, REPORT_CODE);

        // 调用，并断言异常：报表已删除，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", SALES_JSON, 0)),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));
    }

    @Test
    public void testSaveExcel_nullFieldsOnUpdate_keepStoredValues() {
        // mock 数据：已保存 sales 数据集和 setParam
        saveSales();

        // 调用：更新时 setCodes、setParam 传 null，只改内容
        documentService.designDocument(saveReq(REPORT_CODE, null, null, SALES_JSON.replace("销售报表", "改名"), 1));
        // 断言：保留库里原有的 setCodes、setParam，内容已更新
        AjReportDO excel = selectReport(REPORT_CODE);
        assertEquals(codes("sales"), excel.getSetCodes());
        assertEquals(SET_PARAM, excel.getSetParam());
        assertTrue(excel.getContent().contains("改名"));
    }

    @Test
    public void testSaveExcel_reportNotExists_rejected() {
        // 调用，并断言异常：报表不存在，不落库
        assertServiceException(() -> documentService.designDocument(saveReq("missing", codes("a"), "{}", SALES_JSON, 0)),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0L, reportMapper.selectCount());
    }

    @Test
    public void testSaveExcel_reportTypeNotExcel_rejected() {
        // mock 数据：类型为 screen 的报表
        insertReport("screen_1", "screen");

        // 调用，并断言异常：大屏不是数据报表，按报表不存在拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq("screen_1", codes("a"), "{}", SALES_JSON)),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows("screen_1"));
    }

    @Test
    public void testSaveExcel_outOfViewScope_rejected() {
        // mock 数据：只指定用户 999 可见的 Excel 报表；当前登录用户 101 不在范围内，也不是创建人、管理员
        reportMapper.insert(AjReportDO.builder().name("销售报表").code(REPORT_CODE).type("excel")
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build());
        mockLogin(101L);

        // 调用，并断言异常：范围外拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON)),
                AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用：指定的用户可以保存
        mockLogin(999L);
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON)));
    }

    @Test
    public void testSaveExcel_tooLong_rejectedNotTruncated() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, "excel");

        // 调用，并断言：set_codes ≤ 255、报表编码 ≤ 50，由 VO 校验
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        String setCodes255 = String.join("", Collections.nCopies(255, "a"));
        assertTrue(validator.validate(saveReq(REPORT_CODE, codes(setCodes255), "{}", SALES_JSON)).isEmpty());
        assertFalse(validator.validate(saveReq(REPORT_CODE, codes(setCodes255 + "a"), "{}", SALES_JSON)).isEmpty());
        // 这两个编码库里没有报表：报表编号必填，补一个编号，只看编码长度
        AjDocumentDesignReqVO code50 = saveReq(String.join("", Collections.nCopies(50, "c")), codes("a"), "{}", SALES_JSON);
        code50.setReportId(1L);
        assertTrue(validator.validate(code50).isEmpty());
        AjDocumentDesignReqVO code51 = saveReq(String.join("", Collections.nCopies(51, "c")), codes("a"), "{}", SALES_JSON);
        code51.setReportId(1L);
        assertEquals(1, validator.validate(code51).size());
        // 报表编号、内容必填：由 VO 校验
        AjDocumentDesignReqVO noId = saveReq(REPORT_CODE, codes("a"), "{}", SALES_JSON);
        noId.setReportId(null);
        assertEquals(1, validator.validate(noId).size());
        assertEquals(1, validator.validate(saveReq(REPORT_CODE, codes("a"), "{}", " ")).size());
        assertDoesNotThrow(() -> documentService.designDocument(saveReq(REPORT_CODE, codes(setCodes255), "{}", SALES_JSON)));
        // 按逗号拼接后总长度 ≤ 255
        String code127 = String.join("", Collections.nCopies(127, "b"));
        assertTrue(validator.validate(saveReq(REPORT_CODE, codes(code127, code127), "{}", SALES_JSON)).isEmpty());
        assertFalse(validator.validate(saveReq(REPORT_CODE, codes(code127, code127 + "b"), "{}", SALES_JSON)).isEmpty());
        // set_param ≤ 1024：只由保存设计的 VO 按列长度校验（预览、导出的 VO 是 8192），处理类不重复校验
        String setParam1024 = "{\"a\":{\"k\":\"" + String.join("", Collections.nCopies(1024 - 14, "v")) + "\"}}";
        assertEquals(1024, setParam1024.length());
        assertTrue(validator.validate(saveReq(REPORT_CODE, codes("a"), setParam1024, SALES_JSON)).isEmpty());
        assertEquals(1, validator.validate(saveReq(REPORT_CODE, codes("a"), setParam1024 + " ", SALES_JSON)).size());
        assertDoesNotThrow(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), setParam1024, SALES_JSON, 1)));
        // 等于上限的保存成功，内容原样入库
        assertEquals(setParam1024, selectReport(REPORT_CODE).getSetParam());
    }

    @Test
    public void testSaveExcel_contentOverColumnLimit_rejectedWithClearErrorCode() throws IOException {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, "excel");
        int limit = (Integer) ReflectionTestUtils.getField(AjDocumentExcelHandler.class, "CONTENT_MAX_BYTES");
        assertEquals(16_777_215, limit, "content 列为 mediumtext（上游跟进 UP-08）");

        // 恰好到上限（ASCII）可以保存：内容是最小的快照，工作表名称补到上限
        String prefix = "{\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},\"sheetOrder\":[\"a\"],\"sheets\":{\"a\":{\"name\":\"";
        String suffix = "\"}}}";
        String atLimit = prefix + StrUtil.repeat('x', limit - prefix.length() - suffix.length()) + suffix;
        assertEquals(limit, atLimit.getBytes(StandardCharsets.UTF_8).length);
        assertDoesNotThrow(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", atLimit)));
        assertEquals(snapshot(atLimit), selectReport(REPORT_CODE).getContent());

        // 超过 1 字节：明确的错误码
        String over = prefix + StrUtil.repeat('x', limit - prefix.length() - suffix.length() + 1) + suffix;

        // 调用，并断言异常
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", over, 1)),
                AJ_EXCEL_JSON_TOO_LARGE, limit + 1, limit);
        // 断言
        // 字符数不到上限，但 UTF-8 字节数超限（中文 3 字节）：按字节判断
        String chinese = prefix + StrUtil.repeat('中', limit / 3 + 1) + suffix;
        assertTrue(chinese.length() < limit);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", chinese, 1)),
                AJ_EXCEL_JSON_TOO_LARGE, chinese.getBytes(StandardCharsets.UTF_8).length, limit);

        // 导入：文件不大（相同的文本在 xlsx 里只存一份），转出的快照超过上限时，导入就报同一个错误，不等到保存
        java.io.ByteArrayOutputStream xlsx = new java.io.ByteArrayOutputStream();
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            org.apache.poi.xssf.usermodel.XSSFSheet sheet = workbook.createSheet("大");
            String text = StrUtil.repeat('x', 30_000);
            for (int r = 0; r < 600; r++) {
                sheet.createRow(r).createCell(0).setCellValue(text);
            }
            workbook.write(xlsx);
        }
        assertTrue(xlsx.size() < limit / 10);
        ServiceException imported = assertThrows(ServiceException.class, () -> documentService.importDocument("excel", xlsx.toByteArray(), null));
        assertEquals(AJ_EXCEL_JSON_TOO_LARGE.getCode(), imported.getCode());
        // 已保存的内容没有被截断或覆盖
        assertEquals(snapshot(atLimit), selectReport(REPORT_CODE).getContent());
    }

    @Test
    public void testSaveExcel_largeStyledTemplate_overOldTextLimit_savedAndPreviewed() {
        // mock 数据：登记报表；600 行 × 5 列带样式的单元格，内容超过原 text 列的 65535 字节（上游跟进 UP-08）
        insertReport(REPORT_CODE, "excel");
        StringBuilder cells = new StringBuilder();
        for (int r = 0; r < 600; r++) {
            for (int c = 0; c < 5; c++) {
                if (cells.length() > 0) {
                    cells.append(',');
                }
                cells.append("{\"r\":").append(r).append(",\"c\":").append(c).append(",\"v\":{\"v\":\"单元格").append(r).append('-').append(c)
                        .append("\",\"m\":\"单元格").append(r).append('-').append(c)
                        .append("\",\"bg\":\"#d9e1f2\",\"fc\":\"#1f4e79\",\"bl\":1,\"fs\":11,\"ht\":0,\"vt\":0,\"ct\":{\"fa\":\"@\",\"t\":\"s\"}}}");
            }
        }
        String content = "[{\"name\":\"大样式\",\"config\":{\"columnlen\":{\"0\":120}},\"celldata\":[" + cells + "]}]";
        assertTrue(content.getBytes(StandardCharsets.UTF_8).length > 65535);

        // 调用：保存、读回、预览
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes(), "{}", content)));
        assertEquals(snapshot(content), selectReport(REPORT_CODE).getContent(), "完整回显，不截断");
        Map<String, JSONObject> preview = cells(documentService.previewDocument(previewReq(REPORT_CODE, null)));
        // 断言：全部单元格及样式都在
        assertEquals(3000, preview.size());
        assertEquals("单元格599-4", value(preview, 599, 4));
        assertEquals("#d9e1f2", preview.get("599,4").getJSONObject("v").getString("bg"));
    }

    @Test
    public void testSaveExcel_setCodesValidatedAndRoundTripExact() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, "excel");
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        // 调用，并断言：请求 VO 仍拒绝这些不规范的编码（与设计器、数据集编码的约束一致；库里已改存 JSON 数组，不再因逗号切分丢数据）。
        // 空白（含只有全角空格）、首尾半角空白、首尾全角空格 / NBSP / BOM 等 Hutool 空白字符、含逗号、null
        for (String bad : new String[]{"", " ", "\u3000", " a", "a ", "\u3000a", "a\u3000", "a\u00a0", "\ufeffa", "a,b", null}) {
            assertFalse(validator.validate(saveReq(REPORT_CODE, codes("ok", bad), "{}", SALES_JSON)).isEmpty(), bad);
        }
        assertTrue(validator.validate(saveReq(REPORT_CODE, codes(), "{}", SALES_JSON)).isEmpty());

        // 调用，并断言：编码中间的全角空格、NBSP 原样保存、原样读出；库里是 JSON 字符串数组
        List<String> setCodes = codes("sa\u3000les", "de\u00a0pt", "a");
        assertTrue(validator.validate(saveReq(REPORT_CODE, setCodes, "{}", SALES_JSON)).isEmpty());
        Integer version = documentService.designDocument(saveReq(REPORT_CODE, setCodes, "{}", SALES_JSON));
        assertEquals(setCodes, selectReport(REPORT_CODE).getSetCodes());
        assertEquals(setCodes, JSON.parseArray(selectRawSetCodes(), String.class));

        // 调用，并断言：不传（null）时更新不改动已保存的编码
        version = documentService.designDocument(saveReq(REPORT_CODE, null, "{}", SALES_JSON, version));
        assertEquals(setCodes, selectReport(REPORT_CODE).getSetCodes());
        // 空数组：清空，库里存空数组，读出空列表
        documentService.designDocument(saveReq(REPORT_CODE, codes(), "{}", SALES_JSON, version));
        assertEquals(Collections.emptyList(), JSON.parseArray(selectRawSetCodes(), String.class));
        assertEquals(Collections.emptyList(), selectReport(REPORT_CODE).getSetCodes());
    }

    private String selectRawSetCodes() {
        return new JdbcTemplate(dataSource).queryForObject(
                "select \"set_codes\" from \"report_aj_report\" where \"code\" = ? and \"deleted\" = false", String.class, REPORT_CODE);
    }

    @Test
    public void testSaveExcel_resaveKeepsDisabledDataSetBinding() {
        // mock 数据：登记报表，保存时已经带着停用的数据集
        // 设计器重保存时带回已登记但停用（不可选）的数据集编码和它的查询参数：保存不查数据集、不按状态校验，原样登记
        insertReport(REPORT_CODE, "excel");
        String setParam = "{\"stopped\":{\"yr\":\"2024\"}}";
        Integer version = documentService.designDocument(saveReq(REPORT_CODE, codes("sales", "stopped"), setParam, SALES_JSON));

        // 调用：重保存，带回原版本号
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales", "stopped"), setParam, SALES_JSON, version));
        // 断言：数据集编码和参数原样登记，保存过程没有查询数据集
        AjDocumentDesignRespVO excel = documentService.getDocumentDesign(REPORT_CODE);
        assertEquals(codes("sales", "stopped"), excel.getSetCodes());
        assertEquals(setParam, excel.getSetParam());
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testSaveExcel_invalidContent_rejected() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, "excel");

        // 调用，并断言异常：内容缺失、不是带格式版本标记的 Univer 工作簿快照、setParam 不是对象都被拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", null)), AJ_PARAM_REQUIRED, "报表内容");
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", "  ")), AJ_PARAM_REQUIRED, "报表内容");
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", "{\"not\":\"snapshot\"}")), AJ_EXCEL_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", "{broken")), AJ_EXCEL_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}", "\"text\"")), AJ_EXCEL_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "{}",
                "{\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":99}},\"sheetOrder\":[\"a\"],\"sheets\":{\"a\":{}}}")), AJ_EXCEL_JSON_INVALID);
        // 改造前的工作表数组不是快照，同其他不是快照的内容一样拒绝，没有单独的分支（上游跟进 AF.24）
        AjDocumentDesignReqVO legacy = saveReq(REPORT_CODE, codes("a"), "{}", "{}");
        legacy.setContent(SALES_JSON);
        assertServiceException(() -> documentService.designDocument(legacy), AJ_EXCEL_JSON_INVALID);
        legacy.setContent("[1,2]");
        assertServiceException(() -> documentService.designDocument(legacy), AJ_EXCEL_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("a"), "[1]", SALES_JSON)),
                AJ_EXCEL_SET_PARAM_INVALID, "不是 JSON 对象");
        // 断言
        assertFalse(Validation.buildDefaultValidatorFactory().getValidator() // 报表编码必填由 VO 校验
                .validate(saveReq(null, codes("a"), "{}", SALES_JSON)).isEmpty());
        assertEquals(0, countContentRows(REPORT_CODE));
    }

    @Test
    public void testPreviewExcel_expandsDataSetIntoTheSavedWorkbook() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();

        // 调用：请求不带 setParam
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：报表信息、参数来源，以及传给数据集 Service 的查询参数
        assertEquals("销售报表", preview.getReportName());
        assertEquals(REPORT_CODE, preview.getReportCode());
        assertEquals(codes("sales"), preview.getSetCodes());
        assertEquals(SET_PARAM, preview.getSetParam(), "请求没带参数时用库里保存的 setParam");
        // 查询参数按数据集编码取出传给数据集 Service
        verify(dataSetService, times(1)).getDataSetDataPage("sales", Collections.singletonMap("year", "2024"));

        // 断言：占位符行按数据展开，其余单元格、合并信息按位置下移
        Map<String, JSONObject> cells = cells(preview);
        // 第 0 行标题（合并）、第 1 行表头保持原位
        assertEquals("销售报表", value(cells, 0, 0));
        assertEquals("部门", value(cells, 1, 0));
        assertEquals("备注", value(cells, 1, 3));
        // 占位符那一行按数据展开 3 行：2、3、4
        assertEquals("研发部", value(cells, 2, 0));
        assertEquals("研发部", value(cells, 3, 0));
        assertEquals("市场部", value(cells, 4, 0));
        assertEquals("张三", value(cells, 2, 1));
        assertEquals("李四", value(cells, 3, 1));
        assertEquals("王五", value(cells, 4, 1));
        assertEquals("1234.5", value(cells, 2, 2));
        assertEquals("2000", value(cells, 3, 2));
        assertEquals("876.25", value(cells, 4, 2));
        assertEquals("良好", value(cells, 2, 3));
        assertEquals("", value(cells, 3, 3)); // null 字段展开为空串
        assertEquals("超额完成目标", value(cells, 4, 3));
        // 合计行每列各自下移 2 行：3 -> 5
        assertEquals("合计", value(cells, 5, 0));
        assertEquals("以上为统计数据", value(cells, 5, 3));
        assertEquals("=SUM(C3:C5)", cells.get("5,2").getJSONObject("v").getString("f"));
        // 合计公式按展开后的数据重算，替换设计器保存的旧结果 0：1234.5 + 2000 + 876.25
        assertEquals("4,110.75", cells.get("5,2").getJSONObject("v").getString("m"));
        assertEquals(4110.75, cells.get("5,2").getJSONObject("v").getDoubleValue("v"), 0.0001);
        // 单元格总数：标题 1 + 表头 4 + 数据 3 × 4 + 合计行 3 = 20（被合并覆盖的单元格不输出）
        assertEquals(20, cells.size());
        // 合并信息：标题 0_0（跨 4 列），合计行下移后是 5_0（跨 2 列）
        JSONObject merge = sheets(preview.getContent()).getJSONObject(0).getJSONObject("config").getJSONObject("merge");
        assertEquals(new HashSet<>(Arrays.asList("0_0", "5_0")), merge.keySet());
        assertEquals(4, merge.getJSONObject("0_0").getIntValue("cs"));
        assertEquals(5, merge.getJSONObject("5_0").getIntValue("r"));
        assertEquals(2, merge.getJSONObject("5_0").getIntValue("cs"));
        assertEquals(5, cells.get("5,0").getJSONObject("v").getJSONObject("mc").getIntValue("r"));
        // 可直接渲染：没有 $ref、二维 data 已去掉
        assertFalse(preview.getContent().contains("$ref"));
        assertFalse(sheets(preview.getContent()).getJSONObject(0).containsKey("data"));
        // 预览不改库里保存的内容
        assertEquals(snapshot(SALES_JSON), selectReport(REPORT_CODE).getContent());
    }

    @Test
    public void testPreviewExcel_requestSetParamOverridesSavedOne() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();

        // 调用：请求带 setParam
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, "{\"sales\":{\"year\":\"2025\",\"dept\":\"R&D\"}}"));
        // 断言：数据集收到的是请求里的参数，返回的 setParam 也是请求的
        Map<String, Object> expected = new HashMap<>();
        expected.put("year", "2025");
        expected.put("dept", "R&D");
        verify(dataSetService).getDataSetDataPage("sales", expected);
        assertEquals("{\"sales\":{\"year\":\"2025\",\"dept\":\"R&D\"}}", preview.getSetParam());
    }

    @Test
    public void testPreviewExcel_lenientSetParam() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();

        // 调用：同迁移前 fastjson 1.x API 的宽松解析，查询参数的键不带引号、单引号也可以
        documentService.previewDocument(previewReq(REPORT_CODE, "{sales:{month:'11'}}"));
        // 断言：数据集收到解析后的参数
        verify(dataSetService).getDataSetDataPage("sales", Collections.singletonMap("month", "11"));

        // 调用，并断言异常：宽松写法不放宽结构校验
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, "{sales:'x'}")),
                AJ_EXCEL_SET_PARAM_INVALID, "数据集 sales 的参数不是 JSON 对象");
    }

    @Test
    public void testPreviewExcel_requestBodyCannotChangeWorkbookOrDataSets() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数
        // 请求体里带上别的数据集编码、别的工作簿、报表类型：请求 VO 只有 reportCode、setParam、exportType，其他按未知字段忽略
        AjDocumentPreviewReqVO reqVO = JsonUtils.parseObject("{\"reportCode\":\"" + REPORT_CODE + "\",\"setCodes\":[\"evil\"],"
                + "\"content\":\"[{\\\"celldata\\\":[{\\\"r\\\":0,\\\"c\\\":0,\\\"v\\\":{\\\"v\\\":\\\"#{evil.secret}\\\"}}]}]\","
                + "\"reportName\":\"伪造\",\"reportType\":\"word\",\"type\":\"word\"}", AjDocumentPreviewReqVO.class);

        // 调用
        AjDocumentDesignRespVO preview = documentService.previewDocument(reqVO);
        // 断言：伪造的数据集没有被查询，数据集编码、报表名称、类型、内容都以库里为准
        verify(dataSetService, never()).getDataSetDataPage(eq("evil"), any());
        assertEquals(codes("sales"), preview.getSetCodes());
        assertEquals("销售报表", preview.getReportName());
        assertEquals("excel", preview.getReportType());
        assertEquals("销售报表", value(cells(preview), 0, 0));
    }

    @Test
    public void testPreviewExcel_invalidQueryParam_rejected() {
        // mock 数据：保存销售报表工作簿
        saveSales();

        // 调用，并断言异常：查询参数不是合法 JSON 或数据集参数不是对象
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, "not json")),
                AJ_EXCEL_SET_PARAM_INVALID, "不是合法的 JSON");
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, "{\"sales\":\"x\"}")),
                AJ_EXCEL_SET_PARAM_INVALID, "数据集 sales 的参数不是 JSON 对象");
        // 断言
        // 查询参数 ≤ 8192：由 VO 校验
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertTrue(validator.validate(previewReq(REPORT_CODE, String.join("", Collections.nCopies(8192, "a")))).isEmpty());
        assertFalse(validator.validate(previewReq(REPORT_CODE, String.join("", Collections.nCopies(8193, "a")))).isEmpty());
        // 断言：参数非法时没有取数
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testPreviewExcel_noContentOrNoReport_rejected() {
        // mock 数据：登记报表，还没有 Excel 内容
        insertReport(REPORT_CODE, "excel");

        // 调用，并断言异常：没有内容、报表不存在、报表不是数据报表（大屏、打印模板按不存在处理）
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_EXCEL_CONTENT_NOT_EXISTS);
        assertServiceException(() -> documentService.previewDocument(previewReq("missing", null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        insertReport("screen_1", "screen");
        assertServiceException(() -> documentService.previewDocument(previewReq("screen_1", null)), AJ_REPORT_NOT_EXISTS);
        insertReport("print_1", "print");
        assertServiceException(() -> documentService.previewDocument(previewReq("print_1", null)), AJ_REPORT_NOT_EXISTS);
    }

    @Test
    public void testExportExcel_xlsxReadBackWithPoi() throws IOException {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数：导出 xlsx
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");

        // 调用
        AjDocumentExportRespBO file = documentService.exportDocument(reqVO);
        // 断言：文件名、类型，以及用 POI 读回的 xlsx 内容、数值格式、公式、合并区域和列宽
        assertEquals(REPORT_CODE + ".xlsx", file.getFileName());
        assertEquals("application/octet-stream", file.getContentType());
        writeSample(file);
        try (XSSFWorkbook wb = readXlsx(file)) {
            assertEquals(1, wb.getNumberOfSheets());
            Sheet sheet = wb.getSheetAt(0);
            assertEquals("销售报表", sheet.getSheetName());
            // 行列数：0..5 共 6 行，4 列
            assertEquals(5, sheet.getLastRowNum());
            assertEquals(4, sheet.getRow(1).getLastCellNum());
            // 中文
            assertEquals("销售报表", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("张三", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals("超额完成目标", sheet.getRow(4).getCell(3).getStringCellValue());
            assertEquals("合计", sheet.getRow(5).getCell(0).getStringCellValue());
            // 数字：数据集展开出来的数字文本，在“数值”格式的列里写成数值
            Cell amount = sheet.getRow(2).getCell(2);
            assertEquals(CellType.NUMERIC, amount.getCellType());
            assertEquals(1234.5, amount.getNumericCellValue(), 0.0001);
            assertEquals("#,##0.00", amount.getCellStyle().getDataFormatString());
            assertEquals(876.25, sheet.getRow(4).getCell(2).getNumericCellValue(), 0.0001);
            // 公式：POI 能计算 = 1234.5 + 2000 + 876.25
            Cell formula = sheet.getRow(5).getCell(2);
            assertEquals(CellType.FORMULA, formula.getCellType());
            assertEquals("SUM(C3:C5)", formula.getCellFormula());
            assertEquals(4110.75, wb.getCreationHelper().createFormulaEvaluator().evaluate(formula).getNumberValue(), 0.0001);
            // 合并区域：标题 A1:D1、合计 A6:B6
            List<String> merged = sheet.getMergedRegions().stream().map(CellRangeAddress::formatAsString).sorted().collect(Collectors.toList());
            assertEquals(Arrays.asList("A1:D1", "A6:B6"), merged);
            // 列宽
            assertEquals(160 * 32, sheet.getColumnWidth(3));
        }
    }

    /**
     * 纯表格大表：表头、两列占位符、页脚；隐藏表头（有内容）、数据与页脚之间的空白行、页脚之后的空白行（行号按 10001 行数据展开后的位置）
     */
    private static final String BIG_JSON = "[{\"name\":\"大表\",\"config\":{\"rowhidden\":{\"0\":0,\"10003\":0,\"20000\":0}},\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"姓名\",\"m\":\"姓名\"}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{big.name}\",\"m\":\"#{big.name}\"}},"
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{big.amount}\",\"m\":\"#{big.amount}\"}},"
            + "{\"r\":5,\"c\":0,\"v\":{\"v\":\"页脚\",\"m\":\"页脚\"}}"
            + "]}]";

    @Test
    public void testExportExcel_bigTable_streamingKeepsHiddenRows() throws IOException {
        // mock 数据：纯表格大表；同一模板另存一份带公式的（不能流式写出）
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("big"), "{}", BIG_JSON));
        insertReport("excel_big_formula", "excel");
        documentService.designDocument(saveReq("excel_big_formula", codes("big"), "{}",
                BIG_JSON.replace("{\"r\":5,\"c\":0,", "{\"r\":5,\"c\":1,\"v\":{\"v\":0,\"f\":\"=SUM(B2:B2)\"}},{\"r\":5,\"c\":0,")));
        // mock 方法：10001 行，两列共 20002 个单元格（大表回归：跨过多次刷盘）
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < 10001; i++) {
            rows.add(row("name", "名称" + i, "amount", i));
        }
        when(dataSetService.getDataSetDataPage(eq("big"), any())).thenReturn(new PageResult<>(rows, 0L));
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentPreviewReqVO formulaReqVO = previewReq("excel_big_formula", null);
        formulaReqVO.setExportType("excel");

        // 调用，并断言
        try (XSSFWorkbook streamed = readXlsx(documentService.exportDocument(reqVO));
             XSSFWorkbook inMemory = readXlsx(documentService.exportDocument(formulaReqVO))) {
            for (XSSFWorkbook wb : Arrays.asList(streamed, inMemory)) {
                // 断言：数据在第 2..10002 行，页脚下移到 10005；隐藏行（有内容的表头、空白夹行、页脚之后的空白行）都在，不隐藏的空白行不建
                Sheet sheet = wb.getSheetAt(0);
                assertEquals("名称10000", sheet.getRow(10001).getCell(0).getStringCellValue());
                assertEquals("页脚", sheet.getRow(10005).getCell(0).getStringCellValue());
                assertTrue(sheet.getRow(0).getZeroHeight());
                assertTrue(sheet.getRow(10003).getZeroHeight());
                assertEquals(0, sheet.getRow(10003).getPhysicalNumberOfCells());
                assertTrue(sheet.getRow(20000).getZeroHeight());
                assertEquals(20000, sheet.getLastRowNum());
                assertNull(sheet.getRow(10004));
                assertNull(sheet.getRow(10006));
            }
            // 断言：纯表格走流式写出（字符串内联）；带公式的仍在内存里写出（共享字符串），公式与缓存值保留
            assertEquals(STCellType.INLINE_STR, ((XSSFCell) streamed.getSheetAt(0).getRow(1).getCell(0)).getCTCell().getT());
            assertEquals(STCellType.S, ((XSSFCell) inMemory.getSheetAt(0).getRow(1).getCell(0)).getCTCell().getT());
            Cell formula = inMemory.getSheetAt(0).getRow(10005).getCell(1);
            assertEquals("SUM(B2:B10002)", formula.getCellFormula());
            assertEquals(10000 * 10001 / 2.0, formula.getNumericCellValue(), 0.0001);
        }
    }

    @Test
    public void testExportExcel_smallPureTable_streamingByDefault() throws IOException {
        // mock 数据：纯表格小表（表头合并、边框、数值格式）；同一模板另存一份带公式的（不能流式写出）
        String json = "[{\"name\":\"小表\",\"config\":{\"borderInfo\":[{\"rangeType\":\"range\",\"borderType\":\"border-all\","
                + "\"style\":1,\"range\":[{\"row\":[0,4],\"column\":[0,1]}]}]},\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"标题\",\"m\":\"标题\",\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},"
                + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{big.name}\",\"m\":\"#{big.name}\"}},"
                + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{big.amount}\",\"m\":\"#{big.amount}\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}}"
                + "]}]";
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("big"), "{}", json));
        insertReport("excel_small_formula", "excel");
        documentService.designDocument(saveReq("excel_small_formula", codes("big"), "{}",
                json.substring(0, json.length() - "]}]".length()) + ",{\"r\":2,\"c\":1,\"v\":{\"v\":0,\"f\":\"=SUM(B2:B2)\"}}]}]"));
        // mock 方法：只有 3 行，远少于原来 20000 个单元格的阈值
        when(dataSetService.getDataSetDataPage(eq("big"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("name", "甲", "amount", 1), row("name", "乙", "amount", 2), row("name", "丙", "amount", 3)), 0L));
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentPreviewReqVO formulaReqVO = previewReq("excel_small_formula", null);
        formulaReqVO.setExportType("excel");

        // 调用，并断言
        try (XSSFWorkbook streamed = readXlsx(documentService.exportDocument(reqVO));
             XSSFWorkbook inMemory = readXlsx(documentService.exportDocument(formulaReqVO))) {
            // 断言：小表同样流式写出（字符串内联）；带公式的仍在内存里写出（共享字符串），公式随展开延伸
            assertEquals(STCellType.INLINE_STR, ((XSSFCell) streamed.getSheetAt(0).getRow(1).getCell(0)).getCTCell().getT());
            assertEquals(STCellType.S, ((XSSFCell) inMemory.getSheetAt(0).getRow(1).getCell(0)).getCTCell().getT());
            assertEquals("SUM(B2:B4)", inMemory.getSheetAt(0).getRow(4).getCell(1).getCellFormula());
            // 断言：两种写出的值、数值格式、合并、边框一致
            for (XSSFWorkbook wb : Arrays.asList(streamed, inMemory)) {
                Sheet sheet = wb.getSheetAt(0);
                assertEquals("丙", sheet.getRow(3).getCell(0).getStringCellValue());
                assertEquals(CellType.NUMERIC, sheet.getRow(2).getCell(1).getCellType());
                assertEquals("#,##0.00", sheet.getRow(2).getCell(1).getCellStyle().getDataFormatString());
                assertEquals(Collections.singletonList("A1:B1"), sheet.getMergedRegions().stream()
                        .map(CellRangeAddress::formatAsString).collect(Collectors.toList()));
                assertEquals(BorderStyle.THIN, sheet.getRow(3).getCell(1).getCellStyle().getBorderBottom());
            }
        }
    }

    @Test
    public void testExportExcel_pdf_chineseTextAndNumbers() throws IOException {
        // mock 数据：使用本机可用的中文字体，保存销售报表工作簿
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数：导出 PDF
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("pdf");

        // 调用
        AjDocumentExportRespBO file = documentService.exportDocument(reqVO);
        // 断言：文件名，PDF 文本含中文、千分位数字和算出的合计
        assertEquals(REPORT_CODE + ".pdf", file.getFileName());
        writeSample(file);
        try (PDDocument document = Loader.loadPDF(file.getContent())) {
            assertTrue(document.getNumberOfPages() >= 1);
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("销售报表"), text);
            assertTrue(text.contains("张三") && text.contains("李四") && text.contains("王五"), text);
            assertTrue(text.contains("超额完成目标"), text);
            assertTrue(text.contains("1,234.50"), text);
            assertTrue(text.contains("4,110.75"), text); // 合计公式在 PDF 里是算出来的
            assertTrue(text.contains("以上为统计数据"), text);
        }
    }

    @Test
    public void testExportExcel_pdfWithoutAnyChineseFont_throwsFontNotFound() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 配置的字体路径不存在，系统探测也返回空
        properties.getExcel().setPdfFontPath("/no/such/font.ttf");
        excelHandler.setFontFinder(Collections::emptyList);
        // 准备参数：导出 PDF
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("pdf");

        // 调用，并断言异常：PDF 找不到中文字体
        assertServiceException(() -> documentService.exportDocument(reqVO), AJ_EXCEL_PDF_FONT_NOT_FOUND);

        // 准备参数：导出 xlsx
        reqVO.setExportType("excel");

        // 调用，并断言：xlsx 不受影响
        assertEquals(REPORT_CODE + ".xlsx", documentService.exportDocument(reqVO).getFileName());
    }

    @Test
    public void testExportExcel_unsupportedExportType_rejected() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);

        // 调用，并断言异常：导出类型为空或不支持
        reqVO.setExportType(null);
        assertServiceException(() -> documentService.exportDocument(reqVO), AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED, (Object) null);
        // 断言
        reqVO.setExportType("gaea_template_pdf"); // 源 AJ-Report 的取值不再接受
        assertServiceException(() -> documentService.exportDocument(reqVO), AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED, "gaea_template_pdf");
        verifyNoInteractions(dataSetService); // 类型不对时不取数
    }

    @Test
    public void testExportExcel_readOnly_noVersionOrCountChange() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数：记录导出前的 Excel 和报表
        AjReportDO before = selectReport(REPORT_CODE);
        AjReportDO reportBefore = reportMapper.selectMetaByCode(REPORT_CODE);
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");

        // 调用：后台导出、匿名导出、预览各一次
        documentService.exportDocument(reqVO);
        documentService.exportDocumentForShare(id(REPORT_CODE), "excel", null, "excel");
        documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言
        // 导出、预览只读：报表版本号和更新时间不变，设计器拿着原版本号仍能保存；当前实现不累加报表下载次数
        AjReportDO after = selectReport(REPORT_CODE);
        assertEquals(before.getVersion(), after.getVersion());
        assertEquals(before.getUpdateTime(), after.getUpdateTime());
        AjReportDO reportAfter = reportMapper.selectMetaByCode(REPORT_CODE);
        assertEquals(reportBefore.getDownloadCount(), reportAfter.getDownloadCount());
        assertEquals(reportBefore.getVersion(), reportAfter.getVersion());
        assertEquals(before.getVersion() + 1, documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, SALES_JSON, before.getVersion())));
    }

    @Test
    public void testExportExcel_ignoresRowDatasFromRequest() throws IOException {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数
        // 旧前端（同源）导出时还提交 rowDatas、content：请求 VO 没有这两个字段，按未知字段忽略；工作簿只取库里保存的
        AjDocumentPreviewReqVO reqVO = JsonUtils.parseObject("{\"reportCode\":\"" + REPORT_CODE + "\",\"exportType\":\"excel\","
                + "\"rowDatas\":\"{\\\"0\\\":[{\\\"v\\\":\\\"伪造\\\"}]}\",\"content\":\"[{\\\"name\\\":\\\"伪造\\\"}]\"}", AjDocumentPreviewReqVO.class);

        // 调用
        AjDocumentExportRespBO file = documentService.exportDocument(reqVO);
        // 断言：导出的工作簿取库里保存的，忽略请求里的伪造内容
        try (XSSFWorkbook wb = readXlsx(file)) {
            assertEquals("销售报表", wb.getSheetName(0));
            assertEquals("张三", wb.getSheetAt(0).getRow(2).getCell(1).getStringCellValue());
        }
    }

    @Test
    public void testExportExcel_adminAndShareSameFiles() throws IOException {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数：后台、匿名使用同一个查询参数
        String setParam = "{\"sales\":{\"year\":\"2030\"}}";
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, setParam);

        // xlsx：后台与匿名都按保存的模板和请求的查询参数在服务端生成，单元格内容、样式格式、合并区域一致
        reqVO.setExportType("excel");

        // 调用，并断言
        try (XSSFWorkbook admin = readXlsx(documentService.exportDocument(reqVO));
             XSSFWorkbook share = readXlsx(documentService.exportDocumentForShare(id(REPORT_CODE), "excel", setParam, "excel"))) {
            List<String> adminCells = cellTexts(admin);
            assertTrue(adminCells.contains("C3=1234.5|#,##0.00"), adminCells.toString());
            assertEquals(adminCells, cellTexts(share));
            assertEquals(admin.getSheetAt(0).getMergedRegions(), share.getSheetAt(0).getMergedRegions());
        }

        // PDF：两边的文本一致
        excelHandler.setFontFinder(requireSystemFont());
        reqVO.setExportType("pdf");
        try (PDDocument admin = Loader.loadPDF(documentService.exportDocument(reqVO).getContent());
             PDDocument share = Loader.loadPDF(documentService.exportDocumentForShare(id(REPORT_CODE), "excel", setParam, "pdf").getContent())) {
            String adminText = new PDFTextStripper().getText(admin);
            assertTrue(adminText.contains("销售报表"), adminText);
            assertEquals(adminText, new PDFTextStripper().getText(share));
        }
        // 断言：后台、匿名各导出 xlsx、PDF，共取数 4 次，参数相同
        verify(dataSetService, times(4)).getDataSetDataPage("sales", Collections.singletonMap("year", "2030"));
    }

    @Test
    public void testExportExcel_word_adminAndShareSameDocx() throws IOException {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();
        // 准备参数：后台、匿名使用同一个查询参数，导出 Word
        String setParam = "{\"sales\":{\"year\":\"2030\"}}";
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, setParam);
        reqVO.setExportType("word");

        // 调用
        AjDocumentExportRespBO admin = documentService.exportDocument(reqVO);
        AjDocumentExportRespBO share = documentService.exportDocumentForShare(id(REPORT_CODE), "excel", setParam, "word");
        // 断言：文件名、Content-Type
        assertEquals(REPORT_CODE + ".docx", admin.getFileName());
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", admin.getContentType());
        writeSample(admin);
        try (XWPFDocument adminDoc = new XWPFDocument(new ByteArrayInputStream(admin.getContent()));
             XWPFDocument shareDoc = new XWPFDocument(new ByteArrayInputStream(share.getContent()))) {
            // 第一个工作表写成一张可编辑的表格：标题跨 4 列，展开后的数据、千分位数字、算出的合计
            assertEquals(1, adminDoc.getTables().size());
            XWPFTable table = adminDoc.getTables().get(0);
            assertEquals(BigInteger.valueOf(4), table.getRow(0).getCell(0).getCTTc().getTcPr().getGridSpan().getVal());
            assertEquals("销售报表", table.getRow(0).getCell(0).getText());
            String text = table.getText();
            assertTrue(text.contains("张三") && text.contains("李四") && text.contains("王五"), text);
            assertTrue(text.contains("1,234.50"), text);
            assertTrue(text.contains("4,110.75"), text); // 合计公式在 Word 里是算出来的
            assertTrue(text.contains("以上为统计数据"), text);
            // 后台与匿名的内容一致
            assertEquals(text, shareDoc.getTables().get(0).getText());
        }
        // 断言：后台、匿名各取数一次，参数相同
        verify(dataSetService, times(2)).getDataSetDataPage("sales", Collections.singletonMap("year", "2030"));
    }

    /**
     * 公式模板：A2 是金额占位符（向下展开），C1 合计、C2 计数是带设计器旧结果的公式，不在展开的列上，范围是模板里的 A2:A20，
     * 展开后随 A 列扩展的行数延伸（上游跟进 UP-30）
     */
    private static final String FORMULA_JSON = "[{\"name\":\"公式\",\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"金额\",\"m\":\"金额\"}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{sales.amount}\",\"m\":\"#{sales.amount}\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":0,\"c\":2,\"v\":{\"v\":0,\"m\":\"0.00\",\"f\":\"=SUM(A2:A20)\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":1,\"c\":2,\"v\":{\"v\":\"#VALUE!\",\"m\":\"#VALUE!\",\"f\":\"=COUNT(A2:A20)\",\"ct\":{\"fa\":\"General\",\"t\":\"e\"}}}"
            + "]}]";

    @Test
    public void testPreviewAndExport_formulaSameResult_rowCountChanges() throws IOException {
        // mock 数据：保存公式模板，登记数据集 sales（匿名分享可用）
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, FORMULA_JSON));
        // mock 方法：2024 年 3 行，2025 年 1 行
        when(dataSetService.getDataSetDataPage(eq("sales"), eq(Collections.singletonMap("year", "2024"))))
                .thenReturn(new PageResult<>(Arrays.asList(row("amount", "1234.5"), row("amount", "2000"),
                        row("amount", "876.25")), 0L));
        when(dataSetService.getDataSetDataPage(eq("sales"), eq(Collections.singletonMap("year", "2025"))))
                .thenReturn(new PageResult<>(Collections.singletonList(row("amount", "100")), 0L));
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);

        // 同一个显式查询参数下，后台、匿名预览与 xlsx、PDF 显示同一个结果；行数变化后结果跟着变，区间随展开延伸
        String[][] cases = {{"2024", "4,110.75", "3", "=SUM(A2:A22)"}, {"2025", "100.00", "1", "=SUM(A2:A20)"}};
        for (String[] item : cases) {
            String setParam = "{\"sales\":{\"year\":\"" + item[0] + "\"}}";

            // 调用：后台、匿名预览
            Map<String, JSONObject> admin = cells(documentService.previewDocument(previewReq(REPORT_CODE, setParam)));
            Map<String, JSONObject> share = cells(documentService.previewDocumentForShare(id(REPORT_CODE), "excel", setParam));
            // 断言：预览按展开后的数据重算，替换旧结果；公式保留；后台与匿名一致
            assertEquals(item[1], admin.get("0,2").getJSONObject("v").getString("m"), item[0]);
            assertEquals(item[2], admin.get("1,2").getJSONObject("v").getString("m"), item[0]);
            assertEquals("n", admin.get("1,2").getJSONObject("v").getJSONObject("ct").getString("t"));
            assertEquals(item[3], admin.get("0,2").getJSONObject("v").getString("f"));
            assertEquals(admin.toString(), share.toString());

            // 调用：同一个查询参数导出 xlsx
            AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, setParam);
            reqVO.setExportType("excel");
            AjDocumentExportRespBO xlsxFile = documentService.exportDocument(reqVO);
            // 断言：缓存值显示与预览一致
            try (XSSFWorkbook wb = readXlsx(xlsxFile)) {
                DataFormatter formatter = new DataFormatter(Locale.CHINA);
                formatter.setUseCachedValuesForFormulaCells(true);
                assertEquals(item[1], formatter.formatCellValue(wb.getSheetAt(0).getRow(0).getCell(2)));
                assertEquals(item[2], formatter.formatCellValue(wb.getSheetAt(0).getRow(1).getCell(2)));
            }

            // 调用：同一个查询参数导出 PDF（后台、匿名）
            reqVO.setExportType("pdf");
            byte[] pdfContent = documentService.exportDocument(reqVO).getContent();
            byte[] sharePdfContent = documentService.exportDocumentForShare(id(REPORT_CODE), "excel", setParam, "pdf").getContent();
            // 断言：文本含预览的结果
            try (PDDocument pdf = Loader.loadPDF(pdfContent);
                 PDDocument sharePdf = Loader.loadPDF(sharePdfContent)) {
                String text = new PDFTextStripper().getText(pdf);
                assertTrue(text.contains(item[1]), text);
                assertEquals(text, new PDFTextStripper().getText(sharePdf));
            }
        }
    }

    /**
     * 没有 v.v 的两段富文本合并在 A1:B1（被覆盖的 B1 带隐藏值、背景色和格式），C1 用 LEN 引用 A1
     */
    private static final String RICH_TEXT_FORMULA_JSON = "[{\"name\":\"富文本\",\"config\":{\"merge\":{\"0_0\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}}},"
            + "\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[{\"v\":\"富文本\",\"bl\":1},"
            + "{\"v\":\"第二段\",\"fc\":\"#ff0000\"}]},\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}}},"
            + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"隐藏\",\"m\":\"隐藏\",\"bg\":\"#00ff00\",\"ct\":{\"fa\":\"General\",\"t\":\"g\"},"
            + "\"mc\":{\"r\":0,\"c\":0}}},"
            + "{\"r\":0,\"c\":2,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=LEN(A1)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}"
            + "]}]";

    @Test
    public void testPreviewAndExport_richTextWithoutValue_formulaUsesFullText() throws IOException {
        // mock 数据：保存富文本、LEN 公式的工作簿
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", RICH_TEXT_FORMULA_JSON));
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);

        // 调用：后台、匿名预览
        AjDocumentDesignRespVO adminResp = documentService.previewDocument(previewReq(REPORT_CODE, null));
        Map<String, JSONObject> admin = cells(adminResp);
        Map<String, JSONObject> share = cells(documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null));
        // 断言：LEN 按两段拼成的 6 个字计算；富文本单元格不补 v.v，两段原样；后台与匿名一致
        assertEquals("6", admin.get("0,2").getJSONObject("v").getString("m"));
        JSONObject a1 = admin.get("0,0").getJSONObject("v");
        assertFalse(a1.containsKey("v"), a1.toJSONString());
        assertEquals(JSON.parseArray("[{\"v\":\"富文本\",\"bl\":1},{\"v\":\"第二段\",\"fc\":\"#ff0000\"}]"),
                a1.getJSONObject("ct").getJSONArray("s"));
        // 断言：被覆盖的 B1 原样输出，合并定义完整
        assertEquals("隐藏", admin.get("0,1").getJSONObject("v").getString("v"));
        assertEquals(JSON.parseObject("{\"0_0\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":2}}"),
                sheets(adminResp.getContent()).getJSONObject(0).getJSONObject("config").getJSONObject("merge"));
        assertEquals(admin.toString(), share.toString());

        // 调用：导出 xlsx
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentExportRespBO xlsxFile = documentService.exportDocument(reqVO);
        // 断言：完整文字、公式缓存值、合并
        try (XSSFWorkbook wb = readXlsx(xlsxFile)) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals("富文本第二段", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals(6, sheet.getRow(0).getCell(2).getNumericCellValue());
            assertEquals("A1:B1", sheet.getMergedRegion(0).formatAsString());
        }

        // 调用：导出 PDF（后台、匿名）
        reqVO.setExportType("pdf");
        byte[] pdfContent = documentService.exportDocument(reqVO).getContent();
        byte[] sharePdfContent = documentService.exportDocumentForShare(id(REPORT_CODE), "excel", null, "pdf").getContent();
        // 断言：完整文字，不含被覆盖格子的隐藏值
        try (PDDocument pdf = Loader.loadPDF(pdfContent);
             PDDocument sharePdf = Loader.loadPDF(sharePdfContent)) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("富文本第二段"), text);
            assertTrue(text.contains("6"), text);
            assertFalse(text.contains("隐藏"), text);
            assertEquals(text, new PDFTextStripper().getText(sharePdf));
        }
    }

    /**
     * 单元格换行（上游 ICC9BM、ICCAAJ）：A 列未设 tb、B 列 tb 为 1（溢出，作者有意不换行），按数据集展开
     */
    private static final String LINE_BREAK_JSON = "[{\"name\":\"换行\",\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"说明\",\"m\":\"说明\"}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{sales.note}\",\"m\":\"#{sales.note}\"}},"
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{sales.note}\",\"m\":\"#{sales.note}\",\"tb\":\"1\"}}"
            + "]}]";

    @Test
    public void testPreviewAndExport_lineBreaks_crlfLoneCrAndNoWrap() throws IOException {
        // mock 数据：保存模板；sales 返回 CRLF、单独 CR、单行三种备注
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", LINE_BREAK_JSON));
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("note", "上行\r\n下行"), row("note", "左段\r右段"), row("note", "单行")), 0L));
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);

        // 调用：后台、匿名预览
        AjDocumentDesignRespVO adminResp = documentService.previewDocument(previewReq(REPORT_CODE, null));
        Map<String, JSONObject> admin = cells(adminResp);
        // 断言：A 列带换行的转成一段富文本（换行统一为 \r\n）；单行的、B 列（tb 为 1）不转。
        // 快照里富文本是单元格的 p 文档，文字就在各段里，单元格不再另带值（上游跟进 AF.24）
        JSONObject a2 = admin.get("1,0").getJSONObject("v");
        assertEquals("上行\r\n下行", a2.getJSONObject("ct").getJSONArray("s").getJSONObject(0).getString("v"));
        assertEquals("inlineStr", a2.getJSONObject("ct").getString("t"));
        assertEquals("@", a2.getJSONObject("ct").getString("fa"));
        JSONObject a3 = admin.get("2,0").getJSONObject("v");
        assertEquals("左段\r\n右段", a3.getJSONObject("ct").getJSONArray("s").getJSONObject(0).getString("v"));
        assertEquals("g", admin.get("3,0").getJSONObject("v").getJSONObject("ct").getString("t"));
        assertEquals("单行", admin.get("3,0").getJSONObject("v").getString("v"));
        assertEquals("g", admin.get("1,1").getJSONObject("v").getJSONObject("ct").getString("t"));
        assertEquals("上行\r\n下行", admin.get("1,1").getJSONObject("v").getString("v"));
        // 断言：带换行的两行撑高到两行文字的高度，单行的不变；后台与匿名一致；预览不改库里保存的模板
        JSONObject rowLen = sheets(adminResp.getContent()).getJSONObject(0).getJSONObject("config").getJSONObject("rowlen");
        assertEquals(new HashSet<>(Arrays.asList("1", "2")), rowLen.keySet());
        assertTrue(rowLen.getIntValue("1") > 19 && rowLen.getIntValue("1") == rowLen.getIntValue("2"), rowLen.toJSONString());
        assertEquals(adminResp.getContent(), documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null).getContent());
        assertEquals(snapshot(LINE_BREAK_JSON), selectReport(REPORT_CODE).getContent());

        // 调用：导出 xlsx
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentExportRespBO xlsxFile = documentService.exportDocument(reqVO);
        // 断言：值原样，A 列自动换行，B 列（tb 为 1）不换行
        try (XSSFWorkbook wb = readXlsx(xlsxFile)) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals("上行\r\n下行", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("左段\r右段", sheet.getRow(2).getCell(0).getStringCellValue());
            assertTrue(sheet.getRow(1).getCell(0).getCellStyle().getWrapText());
            assertTrue(sheet.getRow(2).getCell(0).getCellStyle().getWrapText());
            assertFalse(sheet.getRow(3).getCell(0).getCellStyle().getWrapText());
            assertFalse(sheet.getRow(1).getCell(1).getCellStyle().getWrapText());
        }

        // 调用：导出 PDF
        reqVO.setExportType("pdf");
        byte[] pdfContent = documentService.exportDocument(reqVO).getContent();
        // 断言：CRLF、单独 CR 都分成两行
        try (PDDocument pdf = Loader.loadPDF(pdfContent)) {
            List<org.apache.pdfbox.text.TextPosition> glyphs = glyphs(pdf);
            assertTrue(find(glyphs, "下行").get(0).getYDirAdj() > find(glyphs, "上行").get(0).getYDirAdj());
            assertTrue(find(glyphs, "右段").get(0).getYDirAdj() > find(glyphs, "左段").get(0).getYDirAdj());
        }
    }

    /**
     * 200 行的模板（上游跟进 UP-27）：A1:C1 标题合并；A2 姓名占位符每行合并 2 行（A2:A3）、B2 金额占位符；
     * D 列是不扩展的固定区（D2、D151）；B198 是公式，对金额求和、对姓名计数；
     * 最后两行 A199:B200 是「合计」合并（被覆盖格没有值），模板的末行就是它的末行
     */
    private static final String TALL_TEMPLATE_JSON = "[{\"name\":\"扩行\",\"row\":200,\"column\":10,\"config\":{\"merge\":{"
            + "\"0_0\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3},\"1_0\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1},"
            + "\"198_0\":{\"r\":198,\"c\":0,\"rs\":2,\"cs\":2}}},\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"标题\",\"m\":\"标题\",\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}}},"
            + "{\"r\":0,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},{\"r\":0,\"c\":2,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{sales.name}\",\"m\":\"#{sales.name}\",\"mc\":{\"r\":1,\"c\":0,\"rs\":2,\"cs\":1}}},"
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":\"#{sales.amount}\",\"m\":\"#{sales.amount}\"}},"
            + "{\"r\":1,\"c\":3,\"v\":{\"v\":\"固定区\",\"m\":\"固定区\"}},"
            + "{\"r\":2,\"c\":0,\"v\":{\"mc\":{\"r\":1,\"c\":0}}},"
            + "{\"r\":150,\"c\":3,\"v\":{\"v\":\"固定151\",\"m\":\"固定151\"}},"
            + "{\"r\":197,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(B2:B2)+COUNTA(A2:A3)\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}},"
            + "{\"r\":198,\"c\":0,\"v\":{\"v\":\"合计\",\"m\":\"合计\",\"mc\":{\"r\":198,\"c\":0,\"rs\":2,\"cs\":2}}},"
            + "{\"r\":198,\"c\":1,\"v\":{\"mc\":{\"r\":198,\"c\":0}}},{\"r\":199,\"c\":0,\"v\":{\"mc\":{\"r\":198,\"c\":0}}},"
            + "{\"r\":199,\"c\":1,\"v\":{\"mc\":{\"r\":198,\"c\":0}}}"
            + "]}]";

    @Test
    public void testPreviewAndExport_expandBeyondTemplateRows_rowCountCoversMerges() throws IOException {
        // mock 数据：保存 200 行的模板；sales 返回 150 行，A 列每行占 2 行，展开后超过模板的行数
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", TALL_TEMPLATE_JSON));
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 1; i <= 150; i++) {
            rows.add(row("name", "姓名" + i, "amount", i));
        }
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(rows, 0L));

        // 调用：后台、匿名预览
        AjDocumentDesignRespVO adminResp = documentService.previewDocument(previewReq(REPORT_CODE, null));
        AjDocumentDesignRespVO shareResp = documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null);
        JSONObject sheet = sheets(adminResp.getContent()).getJSONObject(0);
        Map<String, JSONObject> cells = cells(adminResp);
        // 断言：A 列按源的规则扩展 2 * 150 - 1 = 299 行，末行数据合并在 A300:A301，合计下移到 A498:B499
        assertEquals("姓名150", value(cells, 299, 0));
        assertEquals("150", value(cells, 150, 1));
        assertEquals("合计", value(cells, 497, 0));
        JSONObject merge = sheet.getJSONObject("config").getJSONObject("merge");
        assertEquals(JSON.parseObject("{\"r\":299,\"c\":0,\"rs\":2,\"cs\":1}"), merge.getJSONObject("299_0"));
        assertEquals(JSON.parseObject("{\"r\":497,\"c\":0,\"rs\":2,\"cs\":2}"), merge.getJSONObject("497_0"));
        assertEquals(JSON.parseObject("{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}"), merge.getJSONObject("0_0"));
        // 断言：不扩展的固定区原位不动
        assertEquals("固定区", value(cells, 1, 3));
        assertEquals("固定151", value(cells, 150, 3));
        // 断言：B198 的公式随 B 列下移 149 行到 B347（超过模板的 200 行），区间延伸到展开后的末行（A 列跨过第 200 行到 A301），
        // 按展开后的数据重算：1 + … + 150 = 11325，姓名 150 个
        JSONObject formula = cells.get("346,1").getJSONObject("v");
        assertEquals("=SUM(B2:B151)+COUNTA(A2:A301)", formula.getString("f"));
        assertEquals("11475", formula.getString("m"));
        // 断言：工作表行数扩到合计合并的末行（第 499 行），所有单元格、合并都落在行数之内；列数不变
        assertEquals(499, sheet.getIntValue("row"));
        assertEquals(10, sheet.getIntValue("column"));
        for (JSONObject cell : cells.values()) {
            assertTrue(cell.getIntValue("r") < 499, cell.toJSONString());
        }
        for (Object item : merge.values()) {
            JSONObject mc = (JSONObject) item;
            assertTrue(mc.getIntValue("r") + mc.getIntValue("rs") <= 499, mc.toJSONString());
        }
        // 断言：后台、匿名一致
        assertEquals(adminResp.getContent(), shareResp.getContent());

        // 调用：导出 xlsx
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentExportRespBO xlsxFile = documentService.exportDocument(reqVO);
        // 断言：单元格、合并区域与预览的位置一致，公式与预览的公式、显示结果一致
        try (XSSFWorkbook wb = readXlsx(xlsxFile)) {
            Sheet xlsx = wb.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.CHINA);
            formatter.setUseCachedValuesForFormulaCells(true);
            for (JSONObject cell : cells.values()) {
                String text = cell.getJSONObject("v").getString("v");
                if (text != null && !cell.getJSONObject("v").containsKey("f")) {
                    assertEquals(text, formatter.formatCellValue(
                            xlsx.getRow(cell.getIntValue("r")).getCell(cell.getIntValue("c"))), cell.toJSONString());
                }
            }
            Cell formulaCell = xlsx.getRow(346).getCell(1);
            assertEquals("SUM(B2:B151)+COUNTA(A2:A301)", formulaCell.getCellFormula());
            assertEquals(11475, formulaCell.getNumericCellValue());
            assertEquals(formula.getString("m"), formatter.formatCellValue(formulaCell));
            Set<String> regions = new HashSet<>();
            xlsx.getMergedRegions().forEach(region -> regions.add(region.formatAsString()));
            assertTrue(regions.contains("A1:C1"), regions.toString());
            assertTrue(regions.contains("A300:A301"), regions.toString());
            assertTrue(regions.contains("A498:B499"), regions.toString());
            assertEquals(merge.size(), regions.size());
            assertEquals("合计", xlsx.getRow(497).getCell(0).getStringCellValue());
        }
    }

    /**
     * 各工作表的单元格：坐标=值|数字格式
     */
    private static List<String> cellTexts(XSSFWorkbook wb) {
        List<String> cells = new ArrayList<>();
        for (Sheet sheet : wb) {
            for (org.apache.poi.ss.usermodel.Row row : sheet) {
                for (Cell cell : row) {
                    String value = cell.getCellType() == CellType.NUMERIC ? String.valueOf(cell.getNumericCellValue())
                            : cell.getCellType() == CellType.FORMULA ? "=" + cell.getCellFormula() : cell.toString();
                    cells.add(cell.getAddress().formatAsString() + "=" + value + "|" + cell.getCellStyle().getDataFormatString());
                }
            }
        }
        return cells;
    }

    @Test
    public void testPreviewExcel_manyCells_adminAndShareNotLimited() {
        // mock 数据：保存只有一个占位符的工作簿
        // 一个数据集返回 500001 行（原匿名分享单元格数上限 + 1）：管理后台、匿名分享都同源，不限制单元格数
        insertReport(REPORT_CODE, "excel");
        String json = "[{\"name\":\"s\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales.name}\"}}]}]";
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", json));
        int rows = 500_001;
        // mock 方法：数据集返回 500001 行
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(
                new PageResult<>(Collections.nCopies(rows, row("name", "张三")), 0L));

        // 调用：管理端预览
        AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：不限制单元格数
        assertEquals(rows, sheets(admin.getContent()).getJSONObject(0).getJSONArray("celldata").size());

        // 调用
        AjDocumentDesignRespVO share = documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null);
        // 断言：匿名分享预览同样不限制
        assertEquals(rows, sheets(share.getContent()).getJSONObject(0).getJSONArray("celldata").size());
    }

    /**
     * 同源 preview：空白单元格、合并单元格按源的实际输出，管理后台、匿名分享相同（源固定为 0 的 total 字段已去掉）。
     * 夹具与期望值见 AjExcelSheetExpanderTest#testExpand_blankAndMergeCells_sameAsSourceJar（期望值由源 jar 展开得到）；
     * 唯一差异：无值但有样式的单元格、无值的合并起始格按静态输出（AjExcelSheetExpander 类注释的差异 3），期望值在源 jar 输出上补这几个单元格
     */
    @Test
    public void testPreviewExcel_totalZeroAndBlankCells_sameAsSource() {
        // 1. 有数据：带空白、合并边界的夹具
        // mock 数据：保存带空白、合并边界的工作簿
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{\"sales\":{\"region\":\"华南\"}}",
                resource("preview-blank-cells.json")));
        // mock 方法：数据集返回 3 行
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("name", "张三", "note", "  "), row("name", "\u00a0", "note", null), row("name", "王五", "note", "超额")), 0L));
        // 准备参数：期望值，源 jar 展开的结果
        JSONArray expected = JSON.parseArray(resource("preview-blank-cells-source-expanded.json"));
        // 源 jar 输出之外的单元格：(1,0)、(1,1) 只有样式，(2,0) 是无值的合并起始格（同时登记 2_0），
        // (6,1) 只有样式，所在列被第 5 行的动态单元格扩展 2 行后下移到 (8,1)；按 celldata 的处理顺序插入
        JSONObject sheet0 = expected.getJSONObject(0);
        JSONArray cells0 = sheet0.getJSONArray("celldata");
        cells0.add(1, JSON.parseObject("{\"r\":1,\"c\":0,\"v\":{\"bg\":\"#ffe599\",\"bl\":1}}"));
        cells0.add(2, JSON.parseObject("{\"r\":1,\"c\":1,\"v\":{\"v\":\"\",\"m\":\"\",\"bg\":\"#ff0000\"}}"));
        cells0.add(4, JSON.parseObject("{\"r\":2,\"c\":0,\"v\":{\"bg\":\"#cccccc\",\"mc\":{\"r\":2,\"c\":0,\"rs\":2,\"cs\":2}}}"));
        cells0.add(JSON.parseObject("{\"r\":8,\"c\":1,\"v\":{\"bg\":\"#eeeeee\"}}"));
        sheet0.getJSONObject("config").getJSONObject("merge").put("2_0", JSON.parseObject("{\"r\":2,\"c\":0,\"rs\":2,\"cs\":2}"));

        for (boolean share : new boolean[]{false, true}) {
            // 调用：管理预览、匿名预览
            AjDocumentDesignRespVO preview = share ? documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null)
                    : documentService.previewDocument(previewReq(REPORT_CODE, null));
            String message = share ? "匿名预览" : "管理预览";
            // 断言：都与源 jar 展开的期望一致；按 JSON 对象比较，不受键顺序影响
            assertEquals(com.alibaba.fastjson2.JSON.parseObject(previewSnapshot(expected)),
                    com.alibaba.fastjson2.JSON.parseObject(preview.getContent()), message);
        }

        // mock 数据：2. 静态，保存没有占位符的工作簿，不取数
        insertReport("excel_static", "excel");
        documentService.designDocument(saveReq("excel_static", codes(), "{}", "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"静态\"}},{\"r\":0,\"c\":1,\"v\":{\"bg\":\"#ff0000\"}}]}]"));
        clearInvocations(dataSetService);

        for (boolean share : new boolean[]{false, true}) {
            // 调用：管理预览、匿名预览
            AjDocumentDesignRespVO preview = share ? documentService.previewDocumentForShare(id("excel_static"), "excel", null)
                    : documentService.previewDocument(previewReq("excel_static", null));
            // 断言：单元格原样输出（只有背景色的 (0,1) 也输出）
            assertEquals(2, sheets(preview.getContent()).getJSONObject(0).getJSONArray("celldata").size());
        }
        // 断言：没有取数
        verifyNoInteractions(dataSetService);
    }

    private static String resource(String name) throws IllegalStateException {
        try (java.io.InputStream in = AjDocumentExcelTest.class.getResourceAsStream("/ajreport/excel/" + name)) {
            assertNotNull(in, name);
            return new String(IoUtil.readBytes(in), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // 登录入口的查看权限（validateReportViewable）

    /**
     * 直接改报表行的状态、可见范围，不动版本号、内容（模拟别处已有的数据）
     */
    private void updateReportRow(AjReportDO updateObj) {
        reportMapper.update(updateObj, new LambdaUpdateWrapper<AjReportDO>().eq(AjReportDO::getCode, REPORT_CODE));
    }

    @Test
    public void testPreviewAndExport_noDesignPermission_onlyRegisteredDataSetsAndDeclaredParams() throws IOException {
        // mock 数据：库里只登记了 sales，工作簿还引用 hidden；当前登录用户没有设计权限
        insertReport(REPORT_CODE, "excel");
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales.name}\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{hidden.secret}\"}}]}]";
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, json));
        // mock 方法：记录每次取数是否处于「只接受声明的参数」
        List<Boolean> declaredOnly = new ArrayList<>();
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenAnswer(invocation -> {
            declaredOnly.add(AjShareSecurityUtils.isDeclaredParamsOnly());
            return new PageResult<>(Collections.singletonList(row("name", "张三")), 0L);
        });
        when(dataSetService.getDataSetDataPage(eq("hidden"), any())).thenReturn(
                new PageResult<>(Collections.singletonList(row("secret", "机密")), 0L));

        // 调用：有设计权限时，后台预览展开登记与未登记的数据集，取数不限制参数
        AjDocumentDesignRespVO design = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言
        assertEquals("张三", value(cells(design), 0, 0));
        assertEquals("机密", value(cells(design), 0, 1));
        assertEquals(Collections.singletonList(false), declaredOnly);
        verify(dataSetService).getDataSetDataPage(eq("hidden"), any());
        clearInvocations(dataSetService);
        declaredOnly.clear();

        // 调用：没有设计权限时，预览、导出都只展开登记的 sales，取数只接受声明的参数，hidden 不取数、占位符保持原样
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        AjDocumentDesignRespVO viewer = documentService.previewDocument(previewReq(REPORT_CODE, "{\"sales\":{\"year\":\"2026\"},\"hidden\":{\"x\":\"1\"}}"));
        assertEquals("张三", value(cells(viewer), 0, 0));
        assertEquals("#{hidden.secret}", value(cells(viewer), 0, 1), "未登记的数据集不展开");
        AjDocumentPreviewReqVO exportReq = previewReq(REPORT_CODE, null);
        exportReq.setExportType("excel");
        try (XSSFWorkbook wb = readXlsx(documentService.exportDocument(exportReq))) {
            assertEquals("张三", wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("#{hidden.secret}", wb.getSheetAt(0).getRow(0).getCell(1).getStringCellValue());
        }
        verify(dataSetService, never()).getDataSetDataPage(eq("hidden"), any());
        assertEquals(Arrays.asList(true, true), declaredOnly);
        // 匿名分享取数同样不展开 hidden
        assertEquals("#{hidden.secret}", value(cells(documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null)), 0, 1));
    }

    @Test
    public void testPreviewAndExport_noDesignPermissionAndReportClosed_rejected() {
        // mock 数据：已保存的 Excel 报表被关闭（状态为停用）
        saveSales();
        updateReportRow(new AjReportDO().setStatus(CommonStatusEnum.DISABLE.getStatus()));
        mockSales();
        AjDocumentPreviewReqVO exportReq = previewReq(REPORT_CODE, null);
        exportReq.setExportType("excel");

        // 调用，并断言异常：没有设计权限的登录用户看不到关闭的报表，按报表不存在拒绝，不取数
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.exportDocument(exportReq), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentController.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        verifyNoInteractions(dataSetService);

        // 调用：有设计权限的人仍能预览、导出关闭的报表
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        assertEquals("张三", value(cells(documentService.previewDocument(previewReq(REPORT_CODE, null))), 2, 1));
        assertEquals(REPORT_CODE + ".xlsx", documentService.exportDocument(exportReq).getFileName());
    }

    @Test
    public void testPreviewAndExport_outOfViewScope_loginRejected_shareNotAffected() {
        // mock 数据：已保存的 Excel 报表，可见范围指定为只有用户 999
        saveSales();
        updateReportRow(new AjReportDO().setViewScope(AjReportViewScopeEnum.ASSIGN.getScope()).setViewUserIds(Collections.singletonList(999L)));
        AjDocumentPreviewReqVO exportReq = previewReq(REPORT_CODE, null);
        exportReq.setExportType("excel");

        // 调用，并断言异常：范围外的登录用户（有设计权限也一样）预览、导出都被拒绝，不取数
        mockLogin(101L);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> documentService.exportDocument(exportReq), AJ_REPORT_NO_ACCESS);
        // 没有登录用户同样不通过
        SecurityContextHolder.clearContext();
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        verifyNoInteractions(dataSetService);

        // 调用：匿名分享（ForShare）不看可见范围，不受影响
        mockSales();
        mockLogin(101L);
        assertEquals("张三", value(cells(documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null)), 2, 1));
        assertEquals(REPORT_CODE + ".xlsx", documentService.exportDocumentForShare(id(REPORT_CODE), "excel", null, "excel").getFileName());

        // 调用：指定的用户、管理员可以预览、导出
        mockLogin(999L);
        assertEquals("张三", value(cells(documentService.previewDocument(previewReq(REPORT_CODE, null))), 2, 1));
        mockLogin(101L);
        when(permissionApi.getEnabledUserRoleCodeList(101L)).thenReturn(Collections.singleton("tenant_admin"));
        assertEquals(REPORT_CODE + ".xlsx", documentService.exportDocument(exportReq).getFileName());
    }

    @Test
    public void testPreviewExcelForShare_onlyUsesSavedDataSets() {
        // mock 数据：库里只登记了 sales
        // 库里 set_codes 只登记了 sales，但工作簿里还引用了 hidden：匿名预览不能取 hidden
        insertReport(REPORT_CODE, "excel");
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales.name}\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{hidden.secret}\"}}]}]";
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, json));
        // mock 方法：sales、hidden 数据集各返回数据
        mockSales();
        when(dataSetService.getDataSetDataPage(eq("hidden"), any())).thenReturn(new PageResult<>(Collections.singletonList(row("secret", "机密")), 0L));

        // 调用：匿名预览
        AjDocumentDesignRespVO share = documentService.previewDocumentForShare(id(REPORT_CODE), "excel", "{\"sales\":{\"year\":\"2026\"},\"hidden\":{\"x\":\"1\"}}");
        // 断言：只展开登记的 sales，hidden 不取数、占位符保持原样
        Map<String, JSONObject> cells = cells(share);
        assertEquals("张三", value(cells, 0, 0));
        assertEquals("王五", value(cells, 2, 0));
        assertEquals("#{hidden.secret}", value(cells, 0, 1), "未登记的数据集不展开");
        verify(dataSetService, never()).getDataSetDataPage(eq("hidden"), any());
        verify(dataSetService).getDataSetDataPage("sales", Collections.singletonMap("year", "2026"));

        // 同一份内容，有设计权限的后台预览会展开 hidden（不做 set_codes 限制，同源；没有设计权限的见下面的 viewable 用例）
        AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, null));
        assertEquals("机密", value(cells(admin), 0, 1));
    }

    @Test
    public void testPreviewExcelForShare_setCodesKeepFullWidthSpaceNbspAndComma() {
        // mock 数据：登记报表并保存工作簿
        // set_codes 现在是 JSON 字符串数组：编码里的全角空格（U+3000）、NBSP（U+00A0）、逗号、首尾空白都原样保留，
        // 与占位符里的编码精确匹配；去掉这些字符的同名编码没有登记，不展开
        insertReport(REPORT_CODE, "excel");
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sa\u3000les.name}\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{de\u00a0pt.name}\"}},"
                + "{\"r\":0,\"c\":2,\"v\":{\"v\":\"#{sales.name}\"}}]}]";
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, json));
        // 直接写库：带逗号、首尾空白的编码（VO 不接受，但库里的 JSON 数组能无损存取）
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        String updateSql = "update \"report_aj_report\" set \"set_codes\" = ? where \"code\" = ?";
        List<String> stored = codes("sa\u3000les", "de\u00a0pt", " a,b ", "\u3000");
        jdbcTemplate.update(updateSql, JSON.toJSONString(stored), REPORT_CODE);
        assertEquals(stored, selectReport(REPORT_CODE).getSetCodes());
        // mock 方法：两个数据集各返回 1 行
        when(dataSetService.getDataSetDataPage(eq("sa\u3000les"), any())).thenReturn(new PageResult<>(Collections.singletonList(row("name", "全角")), 0L));
        when(dataSetService.getDataSetDataPage(eq("de\u00a0pt"), any())).thenReturn(new PageResult<>(Collections.singletonList(row("name", "NBSP")), 0L));

        // 调用
        Map<String, JSONObject> cells = cells(documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null));
        // 断言：编码精确匹配，两个登记的编码展开，去掉空白字符的 sales 不展开
        assertEquals("全角", value(cells, 0, 0));
        assertEquals("NBSP", value(cells, 0, 1));
        assertEquals("#{sales.name}", value(cells, 0, 2));
        verify(dataSetService, never()).getDataSetDataPage(eq("sales"), any());
        verify(dataSetService, never()).getDataSetDataPage(eq("dept"), any());
    }

    @Test
    public void testPreviewExcelForShare_blankParamUsesSavedParam_andNoContentRejected() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();

        // 调用：匿名预览，不带 setParam
        AjDocumentDesignRespVO share = documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null);
        // 断言：沿用保存的 setParam，并按它取数
        assertEquals(SET_PARAM, share.getSetParam());
        verify(dataSetService).getDataSetDataPage("sales", Collections.singletonMap("year", "2024"));

        // 调用，并断言异常：没有保存内容；报表类型不对（按编号加精确类型取不到）、编号不存在按链接失效
        Long emptyId = insertReport("empty_one", "excel").getId();
        assertServiceException(() -> documentService.previewDocumentForShare(emptyId, "excel", null), AJ_EXCEL_CONTENT_NOT_EXISTS);
        Long screenId = insertReport("screen_1", "screen").getId();
        assertServiceException(() -> documentService.previewDocumentForShare(screenId, "excel", null), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> documentService.previewDocumentForShare(-1L, "excel", null), AJ_SHARE_LINK_INVALID);
    }

    @Test
    public void testShareExcel_byReportId_recreatedReportContentNeverRead() {
        // mock 数据：旧报表保存了销售报表；校验令牌时拿到的是旧报表的编号
        saveSales();
        mockSales();
        Long oldId = id(REPORT_CODE);
        assertNotNull(documentService.getDocumentForShare(oldId, "excel"));

        // 调用：旧报表被删除，同编码、同类型重建并保存了另一份内容
        reportService.deleteReport(oldId, Collections.singletonList("excel"));
        Long newId = insertReport(REPORT_CODE, "excel").getId();
        assertNotEquals(oldId, newId);
        documentService.designDocument(saveReq(REPORT_CODE, codes(), "{}",
                "[{\"name\":\"新\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"新报表内容\"}}]}]"));
        clearInvocations(dataSetService);
        // 断言：旧编号取不到内容，按链接失效处理，不会读到同编码新报表的内容，也不取数
        assertServiceException(() -> documentService.previewDocumentForShare(oldId, "excel", null), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> documentService.exportDocumentForShare(oldId, "excel", null, "excel"), AJ_SHARE_LINK_INVALID);
        assertNull(documentService.getDocumentForShare(oldId, "excel"));
        verifyNoInteractions(dataSetService);
        // 新编号才读得到新内容；类型不符的取法同样取不到
        assertEquals("新报表内容", value(cells(documentService.previewDocumentForShare(newId, "excel", null)), 0, 0));
        assertNotNull(documentService.getDocumentForShare(newId, "excel"));
        assertNull(documentService.getDocumentForShare(newId, "word"));
    }

    @Test
    public void testPreviewExcel_loginTypeMismatch_contentNotLoaded() {
        // mock 数据：同编码的报表是大屏，已有内容；登录预览、导出、打印按数据报表的接口打开
        reportMapper.insert(AjReportDO.builder().name("大屏").code(REPORT_CODE).type("screen").content("{}").build());
        Long screenId = id(REPORT_CODE);

        // 调用，并断言异常：元数据校验就按报表不存在拒绝（大屏不是数据报表），没有按该编号去读内容，也没有取数
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertNull(documentService.getDocumentDesign(REPORT_CODE));
        verify(reportService, never()).getReportWithContent(eq(screenId), anyString());
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testPreviewExcel_login_contentReadByIdAfterMetaChecked() {
        // mock 数据：保存销售报表
        saveSales();
        mockSales();
        Long id = id(REPORT_CODE);

        // 调用：登录预览
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：元数据校验之后，内容按已校验那一行的编号和类型读取
        assertEquals(id, preview.getId());
        verify(reportService).getReportWithContent(id, "excel");
    }

    @Test
    public void testDesignDocument_contentValidatedByStoredType() {
        // mock 数据：已保存内容的 Excel 报表
        saveSales();
        AjReportDO before = selectReport(REPORT_CODE);

        // 调用，并断言异常：请求不带类型，内容按库里报表的类型（Excel）校验，Word 文档快照存不进来
        String wordSnapshot = "{\"id\":\"doc\",\"body\":{\"dataStream\":\"你好\\r\\n\"},\"documentStyle\":{}}";
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, wordSnapshot)),
                AJ_EXCEL_JSON_INVALID);
        // 断言：库里的内容、版本号不变
        AjReportDO after = selectReport(REPORT_CODE);
        assertEquals(before.getContent(), after.getContent());
        assertEquals(before.getVersion(), after.getVersion());
    }

    @Test
    public void testPreviewDocument_dispatchByStoredType() {
        // mock 数据：Excel、Word、PDF 报表各一张，都还没有保存内容
        insertReport(REPORT_CODE, "excel");
        insertReport("word_1", "word");
        insertReport("pdf_1", "pdf");

        // 调用，并断言异常：同一个入口，按库里报表的类型交给各自的处理类（错误码是各类型自己的）
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_EXCEL_CONTENT_NOT_EXISTS);
        assertServiceException(() -> documentService.previewDocument(previewReq("word_1", null)), AJ_WORD_CONTENT_NOT_EXISTS);
        assertServiceException(() -> documentService.previewDocument(previewReq("pdf_1", null)), AJ_PDF_CONTENT_NOT_EXISTS);
        // 断言：设计详情带真实的报表类型，页面据此判断是不是本设计器的报表
        assertEquals("excel", documentService.getDocumentDesign(REPORT_CODE).getReportType());
        assertEquals("word", documentService.getDocumentDesign("word_1").getReportType());
        assertEquals("pdf", documentService.getDocumentDesign("pdf_1").getReportType());
    }

    @Test
    public void testPrintDocument_excelNotSupported() {
        // mock 数据：保存销售报表工作簿
        saveSales();

        // 调用，并断言异常：Excel 报表不支持打印，登录入口、匿名分享都拒绝，不取数
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_DOCUMENT_PRINT_UNSUPPORTED);
        assertServiceException(() -> documentService.printDocumentForShare(id(REPORT_CODE), "excel", null),
                AJ_DOCUMENT_PRINT_UNSUPPORTED);
        // 断言
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testImportDocument_typeNotDocument_rejected() {
        // 调用，并断言异常：导入没有目标报表，类型由请求指定，只能是 Excel、Word、PDF
        byte[] file = new byte[]{1};
        assertServiceException(() -> documentService.importDocument("screen", file, "a.xlsx"), AJ_REPORT_TYPE_NOT_SUPPORTED, "screen");
        assertServiceException(() -> documentService.importDocument("print", file, "a.xlsx"), AJ_REPORT_TYPE_NOT_SUPPORTED, "print");
        assertServiceException(() -> documentService.importDocument(null, file, "a.xlsx"), AJ_REPORT_TYPE_NOT_SUPPORTED, (Object) null);

        // 调用，并断言异常：类型是 Excel 时交给 Excel 的处理类，文件为空按参数必填拒绝
        assertServiceException(() -> documentService.importDocument("excel", new byte[0], "a.xlsx"), AJ_PARAM_REQUIRED, "Excel 文件");
    }

    @Test
    public void testShareDocument_onlyPublicFields() {
        // mock 数据：保存销售报表工作簿
        saveSales();
        mockSales();
        Long id = id(REPORT_CODE);

        // 调用：匿名分享的详情、预览
        AjDocumentDesignRespVO detail = documentService.getDocumentForShare(id, "excel");
        AjDocumentDesignRespVO preview = documentService.previewDocumentForShare(id, "excel", null);
        // 断言：Excel 的详情带工作簿模板、查询参数、数据集编码；预览是展开后的工作簿；都不含编号、版本号、审计字段
        assertEquals(REPORT_CODE, detail.getReportCode());
        assertEquals("销售报表", detail.getReportName());
        assertEquals("excel", detail.getReportType());
        assertEquals(codes("sales"), detail.getSetCodes());
        assertEquals(SET_PARAM, detail.getSetParam());
        assertEquals(snapshot(SALES_JSON), detail.getContent());
        assertEquals(REPORT_CODE, preview.getReportCode());
        assertEquals(codes("sales"), preview.getSetCodes());
        assertEquals(SET_PARAM, preview.getSetParam());
        assertEquals("张三", value(cells(preview), 2, 1));
        for (AjDocumentDesignRespVO respVO : Arrays.asList(detail, preview)) {
            assertNull(respVO.getId());
            assertNull(respVO.getReportId());
            assertNull(respVO.getVersion());
            assertNull(respVO.getCreateTime());
            assertNull(respVO.getUpdateTime());
        }
        // 对照：登录预览带报表编号、版本号
        AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, null));
        assertEquals(id, admin.getReportId());
        assertEquals(1, admin.getVersion());
    }

    @Test
    public void testExportExcelForShare_xlsxAndPdf() throws IOException {
        // mock 数据：保存销售报表工作簿
        saveSales();
        // mock 方法：数据集返回 3 行
        mockSales();

        // 调用：匿名导出 xlsx
        AjDocumentExportRespBO xlsx = documentService.exportDocumentForShare(id(REPORT_CODE), "excel", "{\"sales\":{\"year\":\"2030\"}}", "excel");
        // 断言：文件名、取数参数、xlsx 内容
        assertEquals(REPORT_CODE + ".xlsx", xlsx.getFileName());
        verify(dataSetService).getDataSetDataPage("sales", Collections.singletonMap("year", "2030"));
        try (XSSFWorkbook wb = readXlsx(xlsx)) {
            assertEquals("王五", wb.getSheetAt(0).getRow(4).getCell(1).getStringCellValue());
        }

        // 调用，并断言异常：不支持的导出类型
        assertServiceException(() -> documentService.exportDocumentForShare(id(REPORT_CODE), "excel", null, "other"),
                AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED, "other");

        // mock 方法：使用本机可用的中文字体
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);

        // 调用
        AjDocumentExportRespBO pdf = documentService.exportDocumentForShare(id(REPORT_CODE), "excel", null, "pdf");
        // 断言：匿名导出 PDF
        assertEquals(REPORT_CODE + ".pdf", pdf.getFileName());
        try (PDDocument document = Loader.loadPDF(pdf.getContent())) {
            assertTrue(new PDFTextStripper().getText(document).contains("销售报表"));
        }
    }

    @Test
    public void testExportExcelForShare_onlyUsesSavedDataSets() throws IOException {
        // mock 数据：库里只登记了 sales，工作簿还引用 hidden
        insertReport(REPORT_CODE, "excel");
        String json = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales.name}\"}},"
                + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{hidden.secret}\"}}]}]";
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", json));
        // mock 方法：数据集返回 3 行
        mockSales();

        // 调用：匿名导出 xlsx
        AjDocumentExportRespBO xlsx = documentService.exportDocumentForShare(id(REPORT_CODE), "excel", null, "excel");
        // 断言：hidden 不取数，占位符原样写入单元格
        verify(dataSetService, never()).getDataSetDataPage(eq("hidden"), any());
        try (XSSFWorkbook wb = readXlsx(xlsx)) {
            assertEquals("#{hidden.secret}", wb.getSheetAt(0).getRow(0).getCell(1).getStringCellValue());
        }
    }

    // PDF 版面（同源 ReportExcelServiceImpl.convertExcelToPdf）

    /**
     * 存档的 AJ-Report 同源模板 vx_excel（Sheet1）：表头 A1:G1 粗体黄底、I1:J1 合并的“销售明细表”标题，
     * 第二行占位符；全表没有 ht、fs、vt
     */
    private static final String SALES_DETAIL_TEMPLATE = "/ajreport/excel/vx_excel-sales-detail.json";

    private void saveSalesDetail() throws IOException {
        insertReport("vx_excel", "excel");
        String json;
        try (java.io.InputStream in = getClass().getResourceAsStream(SALES_DETAIL_TEMPLATE)) {
            assertNotNull(in, SALES_DETAIL_TEMPLATE);
            json = new String(IoUtil.readBytes(in), StandardCharsets.UTF_8).trim();
        }
        documentService.designDocument(saveReq("vx_excel", codes("sales_detail"), "{\"sales_detail\":{\"region\":\"华东\"}}", json));
        when(dataSetService.getDataSetDataPage(eq("sales_detail"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("order_no", "SO202611020003", "region", "华南", "province", "广东", "product", "显示器",
                        "quantity", "5", "amount", "7495.00", "order_date", "2026-11-02"),
                row("order_no", "SO202611040008", "region", "华南", "province", "广东", "product", "笔记本电脑",
                        "quantity", "6", "amount", "41994.00", "order_date", "2026-11-04"),
                row("order_no", "SO202611070014", "region", "华南", "province", "福建", "product", "笔记本电脑",
                        "quantity", "1", "amount", "6999.00", "order_date", "2026-11-07")), 0L));
    }

    /**
     * 同源：A4 纵向、36pt 页边距；列数取第一行的物理列数（9 列，J1 只是合并的覆盖格），各列等宽；
     * 不还原合并，“销售明细表”只占 I 列一格；没有 ht 时居中，没有 fs 时 10pt；
     * 订单号在等宽列里折成两行，下单日期一行。xlsx 仍保留 I1:J1 合并
     */
    @Test
    public void testExportExcel_pdfLayout_sameAsSource() throws IOException {
        // mock 数据：使用本机中文字体，保存销售明细模板和 3 行数据
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);
        saveSalesDetail();
        // 准备参数
        AjDocumentPreviewReqVO reqVO = previewReq("vx_excel", "{\"sales_detail\":{\"region\":\"华南\"}}");

        // 调用：导出 xlsx
        reqVO.setExportType("excel");
        AjDocumentExportRespBO xlsx = documentService.exportDocument(reqVO);
        writeSample(xlsx);
        // 断言：真实合并、列数不变
        try (XSSFWorkbook wb = readXlsx(xlsx)) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(Collections.singletonList("I1:J1"), sheet.getMergedRegions().stream()
                    .map(CellRangeAddress::formatAsString).collect(Collectors.toList()));
            assertEquals(9, sheet.getRow(0).getLastCellNum());
            assertEquals(3, sheet.getLastRowNum());
        }

        // 调用：导出 PDF
        reqVO.setExportType("pdf");
        AjDocumentExportRespBO pdf = documentService.exportDocument(reqVO);
        writeSample(pdf);
        // 断言：A4 一页，版式同源
        try (PDDocument document = Loader.loadPDF(pdf.getContent())) {
            assertEquals(1, document.getNumberOfPages());
            org.apache.pdfbox.pdmodel.common.PDRectangle box = document.getPage(0).getMediaBox();
            assertEquals(org.apache.pdfbox.pdmodel.common.PDRectangle.A4.getWidth(), box.getWidth(), 0.01);
            assertEquals(org.apache.pdfbox.pdmodel.common.PDRectangle.A4.getHeight(), box.getHeight(), 0.01);
            List<org.apache.pdfbox.text.TextPosition> glyphs = glyphs(document);
            float columnWidth = (box.getWidth() - 72) / 9;
            // 1. 标题只在 I 列（第 9 列）一格内居中
            assertCentered(glyphs, "销售明细表", columnWidth, 8);
            // 2. 表头、明细居中
            assertCentered(glyphs, "订单号", columnWidth, 0);
            assertCentered(glyphs, "下单日期", columnWidth, 6);
            assertCentered(glyphs, "华南", columnWidth, 1);
            assertCentered(glyphs, "笔记本电脑", columnWidth, 3);
            assertCentered(glyphs, "41994.00", columnWidth, 5);
            assertCentered(glyphs, "2026-11-02", columnWidth, 6);
            // 3. 字号 10pt；订单号两行、日期一行
            assertEquals(10f, find(glyphs, "订单号").get(0).getFontSizeInPt(), 0.01);
            assertEquals(10f, find(glyphs, "2026-11-02").get(0).getFontSizeInPt(), 0.01);
            assertEquals(2, baselines(find(glyphs, "SO202611020003")).size());
            assertEquals(1, baselines(find(glyphs, "2026-11-02")).size());
            // 4. 行高同源 iText：表头一行 14pt，明细两行 24pt；垂直居中，首行基线 = 行顶 + (行高 - 文本高) / 2 + 字号
            assertEquals(36 + 12, baselines(find(glyphs, "订单号")).first(), 0.5);
            assertEquals(Arrays.asList(36 + 14 + 12f, 36 + 14 + 22f), new ArrayList<>(baselines(find(glyphs, "SO202611020003"))));
            assertEquals(36 + 14 + 17, baselines(find(glyphs, "2026-11-02")).first(), 0.5);
            assertEquals(36 + 14 + 24 * 2 + 17, baselines(find(glyphs, "2026-11-07")).first(), 0.5);
        }
    }

    /**
     * @return 按内容流顺序的全部字形
     */
    private static List<org.apache.pdfbox.text.TextPosition> glyphs(PDDocument document) throws IOException {
        List<org.apache.pdfbox.text.TextPosition> glyphs = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {

            @Override
            protected void processTextPosition(org.apache.pdfbox.text.TextPosition text) {
                glyphs.add(text);
            }

        };
        stripper.getText(document);
        return glyphs;
    }

    /**
     * @return 连续组成 text 的字形（换行后的多行也按顺序相连）
     */
    private static List<org.apache.pdfbox.text.TextPosition> find(List<org.apache.pdfbox.text.TextPosition> glyphs, String text) {
        for (int i = 0; i < glyphs.size(); i++) {
            StringBuilder sb = new StringBuilder();
            int j = i;
            while (j < glyphs.size() && sb.length() < text.length() && text.startsWith(sb + glyphs.get(j).getUnicode())) {
                sb.append(glyphs.get(j).getUnicode());
                j++;
            }
            if (sb.toString().equals(text)) {
                return glyphs.subList(i, j);
            }
        }
        throw new AssertionError("PDF 里找不到文本：" + text);
    }

    /**
     * @return 各行基线（自页面顶部，四舍五入到 0.5pt），从上到下
     */
    private static TreeSet<Float> baselines(List<org.apache.pdfbox.text.TextPosition> glyphs) {
        TreeSet<Float> baselines = new TreeSet<>();
        glyphs.forEach(g -> baselines.add(Math.round(g.getYDirAdj() * 2) / 2f));
        return baselines;
    }

    /**
     * 断言文本在第 column 列（0 开始，等宽列）内，且水平居中
     */
    private static void assertCentered(List<org.apache.pdfbox.text.TextPosition> glyphs, String text, float columnWidth,
                                       int column) {
        List<org.apache.pdfbox.text.TextPosition> found = find(glyphs, text);
        float left = 36 + columnWidth * column;
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        for (org.apache.pdfbox.text.TextPosition g : found) {
            minX = Math.min(minX, g.getXDirAdj());
            maxX = Math.max(maxX, g.getXDirAdj() + g.getWidthDirAdj());
        }
        String message = text + " 应在第 " + (column + 1) + " 列 [" + left + ", " + (left + columnWidth) + "] 内居中，实际 ["
                + minX + ", " + maxX + "]";
        assertTrue(minX >= left && maxX <= left + columnWidth, message);
        assertEquals(left + columnWidth / 2, (minX + maxX) / 2, 1f, message);
    }

    // 查询参数缺省（同源 ReportExcelServiceImpl）

    /**
     * 源的 preview：请求 setParam 为 null、空白时用库里保存的，非空（含 {}）时用请求的；
     * 源的 getContextData：setParam 为空时 contextData 为 null，非空时为该数据集的参数（没有则为空 Map）
     */
    @Test
    public void testPreviewExcel_setParamDefaults_sameAsSource() {
        // mock 数据
        saveSales(); // 库里保存的 SET_PARAM：{"sales":{"year":"2024"}}
        // mock 方法
        mockSales();
        Map<String, Object> saved = Collections.singletonMap("year", "2024");
        // 准备参数：每组为请求的 setParam、期望的 setParam、期望的数据集参数
        Object[][] cases = {
                {null, SET_PARAM, saved},
                {"", SET_PARAM, saved},
                {"  ", SET_PARAM, saved},
                {"{}", "{}", Collections.emptyMap()},
                {"{\"sales\":{\"year\":\"2030\"}}", "{\"sales\":{\"year\":\"2030\"}}", Collections.singletonMap("year", "2030")}
        };

        // 管理后台、匿名分享的预览规则相同
        for (boolean share : new boolean[]{false, true}) {
            for (Object[] c : cases) {
                // 调用
                AjDocumentDesignRespVO preview = previewSetParam(share, (String) c[0]);
                // 断言
                assertPreviewSetParam(share, (String) c[0], preview, (String) c[1], castMap(c[2]));
            }
        }
    }

    private AjDocumentDesignRespVO previewSetParam(boolean share, String requestSetParam) {
        clearInvocations(dataSetService);
        return share ? documentService.previewDocumentForShare(id(REPORT_CODE), "excel", requestSetParam)
                : documentService.previewDocument(previewReq(REPORT_CODE, requestSetParam));
    }

    private void assertPreviewSetParam(boolean share, String requestSetParam, AjDocumentDesignRespVO preview,
                                       String expectedSetParam, Map<String, Object> expectedContext) {
        String message = (share ? "匿名" : "管理") + "预览，请求 setParam=" + requestSetParam;
        assertEquals(expectedSetParam, preview.getSetParam(), message);
        verify(dataSetService, description(message)).getDataSetDataPage("sales", expectedContext);
    }

    /**
     * 源的 exportExcel：只用请求的 setParam，不回退库里保存的；为空时数据集不带请求参数（contextData 为 null）
     */
    @Test
    public void testExportExcel_setParamDefaults_sameAsSource() throws IOException {
        // mock 数据
        saveSales(); // 库里保存的 SET_PARAM：{"sales":{"year":"2024"}}，导出不使用
        // mock 方法
        mockSales();

        // 准备参数：每组为请求的 setParam、期望的数据集参数
        Object[][] cases = {
                {null, null},
                {"", null},
                {"  ", null},
                {"{}", Collections.emptyMap()},
                {"{\"sales\":{\"year\":\"2030\"}}", Collections.singletonMap("year", "2030")}
        };

        // 管理后台、匿名分享的导出规则相同
        for (boolean share : new boolean[]{false, true}) {
            for (Object[] c : cases) {
                // 调用
                AjDocumentExportRespBO file = exportSetParam(share, (String) c[0]);
                // 断言
                assertExportSetParam(share, (String) c[0], file, castMap(c[1]));
            }
        }
    }

    private AjDocumentExportRespBO exportSetParam(boolean share, String requestSetParam) {
        clearInvocations(dataSetService);
        if (share) {
            return documentService.exportDocumentForShare(id(REPORT_CODE), "excel", requestSetParam, "excel");
        }
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, requestSetParam);
        reqVO.setExportType("excel");
        return documentService.exportDocument(reqVO);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }

    private void assertExportSetParam(boolean share, String requestSetParam, AjDocumentExportRespBO file,
                                      Map<String, Object> expectedContext) throws IOException {
        String message = (share ? "匿名" : "管理") + "导出，请求 setParam=" + requestSetParam;
        if (expectedContext == null) {
            verify(dataSetService, description(message)).getDataSetDataPage(eq("sales"), isNull());
        } else {
            verify(dataSetService, description(message)).getDataSetDataPage("sales", expectedContext);
        }
        verify(dataSetService, never()).getDataSetDataPage("sales", Collections.singletonMap("year", "2024"));
        try (XSSFWorkbook wb = readXlsx(file)) {
            assertEquals("王五", wb.getSheetAt(0).getRow(4).getCell(1).getStringCellValue(), message);
        }
    }

    // 上游跟进：数值与公式扩行、查看设置、图片

    /**
     * 合计模板：A2 是金额占位符（没有设置格式），A3 按模板位置写 SUM(A2:A2)；B3 引用 A3 的两倍
     */
    private static final String SUM_JSON = "[{\"name\":\"合计\",\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"金额\",\"m\":\"金额\"}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"#{sales.amount}\",\"m\":\"#{sales.amount}\",\"ct\":{\"fa\":\"General\",\"t\":\"g\"}}},"
            + "{\"r\":2,\"c\":0,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=SUM(A2:A2)\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":2,\"c\":1,\"v\":{\"v\":0,\"m\":\"0\",\"f\":\"=A3*2\",\"ct\":{\"fa\":\"General\",\"t\":\"n\"}}}"
            + "]}]";

    @Test
    public void testPreviewAndExport_numericFieldsAndSumFollowExpandedRows() throws IOException {
        // mock 数据：保存合计模板；数据集按 JDBC 的数值类型返回 3 行（上游跟进 UP-30）
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", SUM_JSON));
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("amount", new java.math.BigDecimal("1234.5")), row("amount", 2000), row("amount", new java.math.BigDecimal("876.25"))), 0L));
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);

        // 调用：预览
        Map<String, JSONObject> preview = cells(documentService.previewDocument(previewReq(REPORT_CODE, null)));
        // 断言：展开的金额是数值；合计下移到 A5，区间延伸为 A2:A4，结果按数值求和；
        // B 列没有扩展，B3 留在原位（同 AJ 按列扩展），它引用的 A3 改写为合计的新位置 A5
        assertEquals(1234.5, ((Number) preview.get("1,0").getJSONObject("v").get("v")).doubleValue());
        assertEquals("n", preview.get("1,0").getJSONObject("v").getJSONObject("ct").getString("t"));
        assertEquals("=SUM(A2:A4)", preview.get("4,0").getJSONObject("v").getString("f"));
        assertEquals("4,110.75", preview.get("4,0").getJSONObject("v").getString("m"));
        assertEquals("=A5*2", preview.get("2,1").getJSONObject("v").getString("f"));
        assertEquals("8221.5", preview.get("2,1").getJSONObject("v").getString("m"));
        assertFalse(preview.containsKey("4,1"));

        // 调用：导出 xlsx
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentExportRespBO xlsxFile = documentService.exportDocument(reqVO);
        // 断言：金额是数值单元格，合计的公式与缓存值同预览
        try (XSSFWorkbook wb = readXlsx(xlsxFile)) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(CellType.NUMERIC, sheet.getRow(2).getCell(0).getCellType());
            assertEquals(2000, sheet.getRow(2).getCell(0).getNumericCellValue(), 0.0001);
            assertEquals("SUM(A2:A4)", sheet.getRow(4).getCell(0).getCellFormula());
            assertEquals(4110.75, sheet.getRow(4).getCell(0).getNumericCellValue(), 0.0001);
        }

        // 调用：导出 PDF
        reqVO.setExportType("pdf");
        byte[] pdfContent = documentService.exportDocument(reqVO).getContent();
        // 断言：文本含同一个合计
        try (PDDocument pdf = Loader.loadPDF(pdfContent)) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("4,110.75"), text);
            assertTrue(text.contains("8221.5"), text);
        }
    }

    @Test
    public void testPreviewAndExport_largeIntegersAreNumbersInSum_highPrecisionStaysText() throws IOException {
        // mock 数据：保存合计模板；数据集返回 DECIMAL(20) 的 ±10^19（超出 long、Excel 能准确表示）与 20 位有效数字的数（上游跟进 UP-30）
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", SUM_JSON));
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(Arrays.asList(
                row("amount", new java.math.BigDecimal("10000000000000000000")),
                row("amount", new java.math.BigInteger("-10000000000000000000")),
                row("amount", new java.math.BigDecimal("10000000000000000000")),
                row("amount", new java.math.BigDecimal("10000000000000000001"))), 0L));

        // 调用：预览
        Map<String, JSONObject> preview = cells(documentService.previewDocument(previewReq(REPORT_CODE, null)));
        // 断言：±10^19 是数值，没有溢出成负数；20 位有效数字的保持原值文本；合计区间 A2:A5，只合计数值
        assertEquals(1e19, ((Number) preview.get("1,0").getJSONObject("v").get("v")).doubleValue());
        assertEquals(-1e19, ((Number) preview.get("2,0").getJSONObject("v").get("v")).doubleValue());
        assertEquals("10000000000000000001", preview.get("4,0").getJSONObject("v").get("v"));
        assertEquals("=SUM(A2:A5)", preview.get("5,0").getJSONObject("v").getString("f"));
        assertEquals("10,000,000,000,000,000,000.00", preview.get("5,0").getJSONObject("v").getString("m"));

        // 调用：导出 xlsx
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");
        AjDocumentExportRespBO xlsxFile = documentService.exportDocument(reqVO);
        // 断言：±10^19 是数值单元格，SUM 计入它们；20 位有效数字是文本单元格，SUM 不计入
        try (XSSFWorkbook wb = readXlsx(xlsxFile)) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(CellType.NUMERIC, sheet.getRow(1).getCell(0).getCellType());
            assertEquals(1e19, sheet.getRow(1).getCell(0).getNumericCellValue());
            assertEquals(-1e19, sheet.getRow(2).getCell(0).getNumericCellValue());
            assertEquals(CellType.STRING, sheet.getRow(4).getCell(0).getCellType());
            assertEquals("10000000000000000001", sheet.getRow(4).getCell(0).getStringCellValue());
            assertEquals("SUM(A2:A5)", sheet.getRow(5).getCell(0).getCellFormula());
            assertEquals(1e19, sheet.getRow(5).getCell(0).getNumericCellValue());
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            assertEquals(1e19, sheet.getRow(5).getCell(0).getNumericCellValue());
        }
    }

    /**
     * 带查看设置的模板：年份参数用字典下拉，类型参数用固定选项
     */
    private static final String VIEW_CONFIG_JSON = "[{\"name\":\"设置\",\"ajViewConfig\":{\"hideHeaders\":true,\"params\":{\"sales\":{"
            + "\"year\":{\"label\":\"年份\",\"type\":\"select\",\"dictType\":\"report_year\"},"
            + "\"kind\":{\"label\":\"类型\",\"type\":\"select\",\"multiple\":true,\"options\":[{\"label\":\"甲\",\"value\":\"a\"}]}}}},"
            + "\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales.amount}\"}}]}]";

    private static JSONObject viewParams(String content) {
        return sheets(content).getJSONObject(0).getJSONObject("ajViewConfig").getJSONObject("params").getJSONObject("sales");
    }

    @Test
    public void testPreviewExcel_viewConfigDictOptions_fromHostDict_adminAndShare() {
        // mock 数据：保存带查看设置的模板（上游跟进 UP-F01）
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{\"sales\":{\"year\":\"2024\",\"kind\":\"a\"}}", VIEW_CONFIG_JSON));
        mockSales();
        // mock 方法：字典有开启、停用各一条
        DictDataRespDTO enabled = new DictDataRespDTO().setLabel("2024 年").setValue("2024").setStatus(CommonStatusEnum.ENABLE.getStatus());
        DictDataRespDTO disabled = new DictDataRespDTO().setLabel("2023 年").setValue("2023").setStatus(CommonStatusEnum.DISABLE.getStatus());
        when(dictDataApi.getDictDataList(eq("report_year"))).thenReturn(Arrays.asList(enabled, disabled));

        // 调用：后台、匿名预览
        AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, null));
        AjDocumentDesignRespVO share = documentService.previewDocumentForShare(id(REPORT_CODE), "excel", null);
        // 断言：字典参数填入开启的字典数据，固定选项不变，其他设置原样返回；后台、匿名一致
        JSONObject params = viewParams(admin.getContent());
        assertEquals("[{\"label\":\"2024 年\",\"value\":\"2024\"}]", params.getJSONObject("year").getJSONArray("options").toJSONString());
        assertEquals("[{\"label\":\"甲\",\"value\":\"a\"}]", params.getJSONObject("kind").getJSONArray("options").toJSONString());
        assertTrue(sheets(admin.getContent()).getJSONObject(0).getJSONObject("ajViewConfig").getBooleanValue("hideHeaders"));
        assertEquals(params, viewParams(share.getContent()));
        assertEquals("{\"sales\":{\"year\":\"2024\",\"kind\":\"a\"}}", admin.getSetParam());
        // 断言：保存的模板不变（字典选项只在返回给查看器的内容里）
        assertEquals(snapshot(VIEW_CONFIG_JSON), selectReport(REPORT_CODE).getContent());
    }

    @Test
    public void testPreviewExcel_viewConfigDictReadFailed_previewStillWorks() {
        // mock 数据：保存带查看设置的模板；字典读取失败
        insertReport(REPORT_CODE, "excel");
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), "{}", VIEW_CONFIG_JSON));
        mockSales();
        when(dictDataApi.getDictDataList(eq("report_year"))).thenThrow(new IllegalStateException("字典服务不可用"));

        // 调用
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：预览照常展开，字典参数不填选项（查看器按文本框显示）
        assertEquals("1234.5", value(cells(preview), 0, 0));
        assertFalse(viewParams(preview.getContent()).getJSONObject("year").containsKey("options"));
    }

    @Test
    public void testExportExcel_insertedImageInXlsx_pdfUnchanged() throws IOException {
        // mock 数据：保存销售报表并插入一张嵌入的图片（上游跟进 UP-06），另一张是外部地址（不读取）
        insertReport(REPORT_CODE, "excel");
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", png);
        String images = ",\"images\":{\"img1\":{\"type\":\"3\",\"src\":\"data:image/png;base64,"
                + Base64.getEncoder().encodeToString(png.toByteArray()) + "\",\"default\":{\"left\":0,\"top\":120,\"width\":8,\"height\":8}},"
                + "\"img2\":{\"type\":\"3\",\"src\":\"http://127.0.0.1:1/x.png\",\"default\":{\"left\":0,\"top\":0,\"width\":8,\"height\":8}}}";
        String content = SALES_JSON.substring(0, SALES_JSON.length() - 2) + images + "}]";
        documentService.designDocument(saveReq(REPORT_CODE, codes("sales"), SET_PARAM, content));
        mockSales();
        AjDocumentPreviewReqVO reqVO = previewReq(REPORT_CODE, null);
        reqVO.setExportType("excel");

        // 调用，并断言：导出 xlsx
        try (XSSFWorkbook wb = readXlsx(documentService.exportDocument(reqVO))) {
            // 断言：嵌入的图片写在第 7 行（top 120 = 6 × 20），外部地址不是宿主文件，跳过；单元格内容照常
            List<org.apache.poi.xssf.usermodel.XSSFShape> shapes = wb.getSheetAt(0).getDrawingPatriarch().getShapes();
            assertEquals(1, shapes.size());
            assertEquals(6, ((org.apache.poi.xssf.usermodel.XSSFPicture) shapes.get(0)).getClientAnchor().getRow1());
            assertEquals("张三", wb.getSheetAt(0).getRow(2).getCell(1).getStringCellValue());
        }
        // 断言：外部地址只交给文件服务判断，大小上限为 Excel 内容上限
        verify(fileApi).getFileContentByUrl("http://127.0.0.1:1/x.png", 16_777_215L);

        // 准备参数：使用系统字体导出 PDF
        AjPdfSystemFontFinder finder = requireSystemFont();
        excelHandler.setFontFinder(finder);
        reqVO.setExportType("pdf");

        // 调用，并断言
        try (PDDocument pdf = Loader.loadPDF(documentService.exportDocument(reqVO).getContent())) {
            // 断言：PDF 照常导出（不画图片，版面同已验收的 PDF）
            assertTrue(new PDFTextStripper().getText(pdf).contains("张三"));
        }
    }

    private static AjPdfSystemFontFinder requireSystemFont() {
        List<File> candidates = AjPdfSystemFontFinder.defaultFinder().find();
        for (File candidate : candidates) {
            try (PDDocument document = new PDDocument();
                 AjPdfFont font = AjPdfFontLoader.load(document, candidate.getPath(), Collections::emptyList)) {
                log.info("[requireSystemFont][测试使用系统字体({})]", font.getDescription());
                return () -> Collections.singletonList(candidate);
            } catch (ServiceException | IOException ex) {
                log.info("[requireSystemFont][候选字体({}) 不可用，原因({})]", candidate, ex.getMessage());
            }
        }
        log.warn("[requireSystemFont][本机找不到可用的中文字体，候选数量({})，跳过 PDF 内容测试]", candidates.size());
        Assumptions.assumeTrue(false, "本机找不到可用的中文字体，跳过 PDF 内容测试");
        return null;
    }

    /**
     * 指定了系统属性 ajexcel.sample.dir 时，把导出的样例文件存到该目录，便于人工查看
     */
    private static void writeSample(AjDocumentExportRespBO file) throws IOException {
        String dir = System.getProperty("ajexcel.sample.dir");
        if (dir == null || dir.isEmpty()) {
            return;
        }
        Path path = Paths.get(dir);
        Files.createDirectories(path);
        Files.write(path.resolve("sample-" + file.getFileName()), file.getContent());
    }

    /**
     * 匿名 Excel 分享的跨层集成测试：{@link AjShareAccessController} → {@link AjShareAccessServiceImpl}（令牌）→
     * {@link AjDocumentServiceImpl}（展开）→ {@link AjDataSetServiceImpl}（JS 参数校验、参数替换）→ 真实 {@link AjJdbcManager}
     *
     * 外部数据源是独立的 H2 内存库（只验证参数链路，MySQL 行为见 AjDataSetServiceImplTest.MysqlIntegrationTest）；
     * 只有数据源配置解析、Redis、大屏服务、权限用 Mock。不经过 Spring MVC 与安全过滤器（匿名入口的注解见 AjShareAccessControllerTest）。
     * 外层用例的数据集 Service 是 Mock，这一组要装配真实的分享、Excel、数据集服务和脚本、JDBC 执行器，
     * 按 OVERRIDE 独立装配 Spring 上下文，外层的 Mock 不变
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjShareAccessController.class, AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
            AjShareVerifyRedisDAO.class, AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjDataSetServiceImpl.class, AjDataSetResultCache.class,
            AjJdbcManager.class, AjScriptExecutor.class,
            AjDocumentExcelTest.ShareChainPropertiesConfig.class})
    @TestPropertySource(properties = {
            "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789"})
    class ShareChainIntegrationTest extends BaseDbUnitTest {

        /**
         * 外部 H2 数据源地址
         */
        private static final String EXT_URL = "jdbc:h2:mem:aj_share_chain;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1";
        /**
         * 数据源编码
         */
        private static final String SOURCE_CODE = "ext_h2";
        /**
         * 工作簿：两列，分别展开 #{setCode.name}、#{setCode.amount}
         */
        private static final String SHEET_TEMPLATE = "[{\"name\":\"s\",\"celldata\":["
                + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{%1$s.name}\"}},{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{%1$s.amount}\"}}]}]";
        /**
         * 年份参数的校验规则
         */
        private static final String YEAR_RULE = "function verification(p){ return /^\\d{4}$/.test(p.sampleItem); }";

        @Resource
        private AjShareAccessController controller;
        @Resource
        private AjDataSetServiceImpl dataSetService;
        @Resource
        private AjJdbcManager jdbcManager;
        @Resource
        private AjReportMapper reportMapper;
        @Resource
        private AjShareMapper shareMapper;

        @MockitoBean
        private StringRedisTemplate stringRedisTemplate;
        @MockitoBean
        private AjDashboardService dashboardService;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private RoleApi roleApi;
        @MockitoBean
        private PermissionApi permissionApi;
        @MockitoBean
        private AjPrintService printService;
        @MockitoBean
        private AjDataSourceService dataSourceService;
        @MockitoBean
        private DictDataApi dictDataApi;
        @MockitoBean
        private FileApi fileApi;

        @BeforeEach
        public void setUp() throws SQLException {
            try (Connection connection = DriverManager.getConnection(EXT_URL, "sa", "");
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS biz_sales");
                statement.execute("CREATE TABLE biz_sales (yr varchar(4), name varchar(20), amount int)");
                statement.execute("INSERT INTO biz_sales VALUES ('2024', '张三', 300), ('2024', '李四', 200), ('2024', '王五', 100),"
                        + " ('2025', '赵六', 999)");
            }
            AjDataSourceDO source = new AjDataSourceDO().setCode(SOURCE_CODE).setName("外部库").setType("mysql")
                    .setConfig("{\"driverName\":\"org.h2.Driver\",\"jdbcUrl\":\"" + EXT_URL + "\",\"username\":\"sa\",\"password\":\"\"}");
            source.setId(7001L);
            when(dataSourceService.getRequiredDataSourceByCode(SOURCE_CODE)).thenReturn(source);
            // 取数交给真实的 AjJdbcManager
            AjDataSourceQueryTestUtils.routeQuery(dataSourceService, jdbcManager);
            // 设计阶段创建数据集（含 JS 校验需要脚本权限），由权限 mock 放行；全程不登录，与匿名访问一致
            when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
            lenient().when(stringRedisTemplate.opsForValue()).thenReturn(mock(ValueOperations.class));

            // sales：参数 yr 带 JS 校验（4 位数字）；sales_raw：同一语句不带校验，参数作为绑定值
            createDataSet("sales", YEAR_RULE);
            createDataSet("sales_raw", null);
            createExcelShare("xls_chain", "sales", "share_chain", "abcd");
            createExcelShare("xls_raw", "sales_raw", "share_raw", null);
        }

        @AfterEach
        public void tearDown() throws SQLException {
            jdbcManager.removePool(7001L);
            try (Connection connection = DriverManager.getConnection(EXT_URL, "sa", "");
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS biz_sales");
            }
        }

        @Test
        public void testPreview_requestParamReachesSql() {
            // 准备参数：校验口令，取得访问令牌
            String token = verify("share_chain", "abcd");

            // 调用：请求参数覆盖保存的 setParam
            AjShareDocumentRespVO preview = controller.previewDocument(token, excelReq("{\"sales\":{\"yr\":\"2025\"}}", null)).getData();
            // 断言：请求参数 yr=2025 进入了 SQL，只查到 2025 年的行
            List<String> names = column(preview, 0);
            assertEquals(Collections.singletonList("赵六"), names);
            assertEquals(Collections.singletonList("999"), column(preview, 1));
            assertEquals("{\"sales\":{\"yr\":\"2025\"}}", preview.getSetParam());
        }

        @Test
        public void testPreview_loginUserOnThread_isAnonymous() {
            // mock 数据：数据集按登录用户编号取数，匿名时为 NULL（coalesce 得 0），带着后台身份时为用户编号
            AjDataSetSaveReqVO.Param param = new AjDataSetSaveReqVO.Param();
            param.setName("yr").setDescription("年份").setType("string").setSampleValue("2024").setRequired(true);
            AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode("sales_login").setName("sales_login").setType("sql").setSourceCode(SOURCE_CODE)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus())
                    .setQuery("select coalesce(${loginUserId}, 0) as name, amount from biz_sales where yr = '${yr}'")
                    .setParams(new ArrayList<>(Collections.singletonList(param)));
            dataSetService.createDataSet(reqVO);
            createExcelShare("xls_login", "sales_login", "share_login", null);
            String token = verify("share_login", null);
            // mock 数据：当前线程带着管理后台登录用户（分享接口 PermitAll，带着后台令牌访问时宿主仍会解析出登录用户）
            SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(101L).setUserType(UserTypeEnum.ADMIN.getValue()),
                    new MockHttpServletRequest());
            try {
                // 调用：匿名分享预览
                AjShareDocumentRespVO preview = controller.previewDocument(token, excelReq("{\"sales_login\":{\"yr\":\"2025\"}}", null)).getData();
                // 断言：按匿名取数，登录用户变量为 NULL，不查询后台用户、角色；匿名分享的执行范围随调用结束
                assertEquals(Collections.singletonList("0"), column(preview, 0));
                verifyNoInteractions(adminUserApi, permissionApi);
                assertFalse(AjShareSecurityUtils.isShareExecution());
                // 断言：对照，同一线程的后台取数仍带着登录身份，说明上面不是因为线程里没有登录用户
                Map<String, Object> contextData = new HashMap<>();
                contextData.put("yr", "2025");
                assertEquals(101L, dataSetService.getDataSetDataPage("sales_login", contextData).getList().get(0).getLongValue("name"));
            } finally {
                SecurityContextHolder.clearContext();
            }
        }

        @Test
        public void testPreview_blankParamUsesSavedParam() {
            // 准备参数：校验口令，取得访问令牌
            String token = verify("share_chain", "abcd");

            // 调用：不传 setParam
            AjShareDocumentRespVO preview = controller.previewDocument(token, null).getData();
            // 断言
            assertEquals(Arrays.asList("张三", "李四", "王五"), column(preview, 0)); // 保存的 setParam：yr=2024
        }

        @Test
        public void testPreview_injectionRejectedByJsVerification() {
            // 准备参数：校验口令，取得访问令牌
            String token = verify("share_chain", "abcd");

            // 调用，并断言异常：含注入的参数被 JS 校验拒绝
            assertServiceException(() -> controller.previewDocument(token,
                    excelReq("{\"sales\":{\"yr\":\"2024' or '1'='1\"}}", null)), AJ_DATA_SET_PARAM_VERIFY_FAILED);
        }

        @Test
        public void testPreview_withoutVerification_paramIsBound() {
            // 准备参数：数据集没有 JS 校验
            // 与源的差异：参数作为绑定值，不能改变语句结构（源是文本替换，匿名分享的数据集只能靠 JS 校验约束参数）
            String token = verify("share_raw", null);

            // 调用：正常参数；含引号、恒真条件的参数
            AjShareDocumentRespVO normal = controller.previewDocument(token,
                    excelReq("{\"sales_raw\":{\"yr\":\"2025\"}}", null)).getData();
            AjShareDocumentRespVO quoted = controller.previewDocument(token,
                    excelReq("{\"sales_raw\":{\"yr\":\"2024' or yr='2025\"}}", null)).getData();
            AjShareDocumentRespVO alwaysTrue = controller.previewDocument(token,
                    excelReq("{\"sales_raw\":{\"yr\":\"2024' or '1'='1\"}}", null)).getData();
            // 断言：正常参数照常查到 2025 年的 1 行；含引号、恒真条件的参数只是一个年份值，查不到行，也不会触发 wall 过滤器
            assertEquals(Collections.singletonList("赵六"), column(normal, 0));
            assertTrue(column(quoted, 0).isEmpty());
            assertTrue(column(alwaysTrue, 0).isEmpty());
        }

        @Test
        public void testExport_xlsxContainsQueriedRows() throws Exception {
            // 准备参数：校验口令，取得访问令牌，构造响应对象
            String token = verify("share_chain", "abcd");
            MockHttpServletResponse response = new MockHttpServletResponse();

            // 调用：导出 xlsx
            controller.exportDocument(token, excelReq("{\"sales\":{\"yr\":\"2024\"}}", "excel"), response);
            // 断言：响应头是附件，xlsx 里是查到的行
            assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;filename="));
            byte[] content = response.getContentAsByteArray();
            assertEquals(content.length, response.getContentLength());
            try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
                Sheet sheet = workbook.getSheetAt(0);
                assertEquals("张三", sheet.getRow(0).getCell(0).getStringCellValue());
                assertEquals("王五", sheet.getRow(2).getCell(0).getStringCellValue());
                // JDBC 的整数列写成数值单元格（上游跟进 UP-30）
                assertEquals(CellType.NUMERIC, sheet.getRow(0).getCell(1).getCellType());
                assertEquals(300, sheet.getRow(0).getCell(1).getNumericCellValue(), 0.0001);
            }

            // 调用，并断言异常
            // 注入参数在导出链路同样被 JS 校验拦截
            assertServiceException(() -> controller.exportDocument(token,
                    excelReq("{\"sales\":{\"yr\":\"x\"}}", "excel"), new MockHttpServletResponse()), AJ_DATA_SET_PARAM_VERIFY_FAILED);
        }

        @Test
        public void testPreview_dottedColumnLabelFromJdbc() {
            // mock 数据：SQL 的列标签本身带点号（上游跟进 UP-05），另一列是普通别名；模板按 #{数据集.带点号的列名} 引用
            AjDataSetSaveReqVO.Param param = new AjDataSetSaveReqVO.Param();
            param.setName("yr").setDescription("年份").setType("string").setSampleValue("2024").setRequired(true);
            AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode("sales_dot").setName("sales_dot").setType("sql").setSourceCode(SOURCE_CODE)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus())
                    .setQuery("select name as `t.name`, amount as amt from biz_sales where yr = '${yr}' order by amount desc")
                    .setParams(new ArrayList<>(Collections.singletonList(param)));
            dataSetService.createDataSet(reqVO);
            createExcelShare("xls_dot", "sales_dot", "share_dot", null);
            reportMapper.update(new AjReportDO().setContent(snapshot("[{\"name\":\"s\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"#{sales_dot.t.name}\"}},"
                    + "{\"r\":0,\"c\":1,\"v\":{\"v\":\"#{sales_dot.amt}\"}}]}]")),
                    new LambdaUpdateWrapper<AjReportDO>().eq(AjReportDO::getCode, "xls_dot"));
            String token = verify("share_dot", null);

            // 调用
            AjShareDocumentRespVO preview = controller.previewDocument(token, excelReq("{\"sales_dot\":{\"yr\":\"2024\"}}", null)).getData();
            // 断言：带点号的列标签取到值，普通别名照常；整数列是数值（预览 JSON 解析后的 Java 类型不固定，按值断言；
            // 导出 xlsx 的单元格类型见 testExport_xlsxContainsQueriedRows）
            assertEquals(Arrays.asList("张三", "李四", "王五"), column(preview, 0));
            assertEquals(Arrays.asList("300", "200", "100"), column(preview, 1));
            JSONObject amount = sheets(preview.getContent()).getJSONObject(0).getJSONArray("celldata").stream()
                    .map(o -> (JSONObject) o).filter(cell -> cell.getIntValue("r") == 0 && cell.getIntValue("c") == 1)
                    .findFirst().orElseThrow(IllegalStateException::new);
            assertTrue(amount.getJSONObject("v").get("v") instanceof Number);
            assertEquals(300, amount.getJSONObject("v").getIntValue("v"));
        }

        @Test
        public void testAccess_tokenRequired() {
            // 调用，并断言异常：缺少令牌或令牌非法，预览与导出都被拒绝
            assertServiceException(() -> controller.previewDocument(null, excelReq("{}", null)), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewDocument("bad-token", excelReq("{}", null)), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportDocument("bad-token", excelReq("{}", "excel"),
                    new MockHttpServletResponse()), AJ_SHARE_LINK_INVALID);
            // 令牌对应的报表以分享记录为准；获取的详情是匿名公开字段（AjShareDocumentRespVO 没有编号、版本号、审计字段），Excel 带工作簿模板
            AjShareDocumentRespVO excel = controller.getDocument(verify("share_chain", "abcd")).getData();
            assertEquals("xls_chain", excel.getReportCode());
        }

        private String verify(String shareCode, String password) {
            AjShareVerifyReqVO reqVO = new AjShareVerifyReqVO();
            reqVO.setCode(shareCode);
            reqVO.setPassword(password);
            return controller.verify(reqVO).getData().getAccessToken();
        }

        private AjShareDocumentReqVO excelReq(String setParam, String exportType) {
            AjShareDocumentReqVO reqVO = new AjShareDocumentReqVO();
            reqVO.setSetParam(setParam);
            reqVO.setExportType(exportType);
            return reqVO;
        }

        private void createDataSet(String code, String validationScript) {
            AjDataSetSaveReqVO.Param param = new AjDataSetSaveReqVO.Param();
            param.setName("yr").setDescription("年份").setType("string").setSampleValue("2024").setRequired(true)
                    .setValidationScript(validationScript);
            AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode(code).setName(code).setType("sql").setSourceCode(SOURCE_CODE).setStatus(CommonStatusEnum.ENABLE.getStatus())
                    .setQuery("select name, amount from biz_sales where yr = '${yr}' order by amount desc")
                    .setParams(new ArrayList<>(Collections.singletonList(param)));
            dataSetService.createDataSet(reqVO);
        }

        private void createExcelShare(String reportCode, String setCode, String shareCode, String password) {
            // 内容、数据集登记、默认查询参数都在报表这一行上
            AjReportDO report = new AjReportDO().setName("名称-" + reportCode).setCode(reportCode).setType("excel")
                    .setGroupName("分组").setDescription("描述").setAuthor("作者").setDownloadCount(0L)
                    .setSetCodes(Collections.singletonList(setCode))
                    .setSetParam("{\"" + setCode + "\":{\"yr\":\"2024\"}}")
                    .setContent(snapshot(String.format(SHEET_TEMPLATE, setCode)));
            report.setStatus(CommonStatusEnum.ENABLE.getStatus());
            reportMapper.insert(report);
            AjShareDO share = new AjShareDO().setCode(shareCode).setValidDays(7).setExpireTime(LocalDateTime.now().plusDays(1))
                    .setTokenSeed("seed-" + shareCode).setUrl("/report/aj/share-link/" + shareCode).setPassword(password)
                    .setReportCode(reportCode).setReportType("excel").setReportName("名称-" + reportCode);
            shareMapper.insert(share);
        }

        /**
         * 预览结果第 c 列从第 0 行起的值
         */
        private List<String> column(AjShareDocumentRespVO preview, int c) {
            JSONArray sheets = sheets(preview.getContent());
            List<JSONObject> cells = new ArrayList<>();
            for (Object o : sheets.getJSONObject(0).getJSONArray("celldata")) {
                JSONObject cell = (JSONObject) o;
                if (cell.getIntValue("c") == c) {
                    cells.add(cell);
                }
            }
            cells.sort((a, b) -> Integer.compare(a.getIntValue("r"), b.getIntValue("r")));
            List<String> values = new ArrayList<>();
            cells.forEach(cell -> values.add(cell.getJSONObject("v").getString("v")));
            return values;
        }

    }

}
