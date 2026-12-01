package cn.iocoder.yudao.module.report.service.ajreport.word;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.AjShareAccessController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareWordReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.AjWordController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.word.AjWordMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.AjPdfService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImplTest;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.word.bo.AjWordExportBO;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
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
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_WORD_SHARE;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.filledStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjWordServiceImpl} 的单元测试：H2
 *
 * 跨租户的用例见 @Nested 分组 {@link TenantTest}（要给 MyBatis Plus 加宿主的租户插件，按 OVERRIDE 独立装配）；
 * 匿名分享的跨层链路见 @Nested 分组 {@link ShareTest}。预览、导出、导入的模板与 docx 夹具见 {@link AjWordTestFixtures}
 *
 * @author 芋道源码
 */
@Import({AjWordServiceImpl.class, AjReportServiceImpl.class, AjWordController.class, AjWordServiceImplTest.SharePropertiesConfig.class})
public class AjWordServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 2L;
    /**
     * 另一个租户，跨租户用例用
     */
    private static final Long OTHER_TENANT_ID = 3L;

    private static final String REPORT_CODE = "word_sales";
    /**
     * 报表类型：Word
     */
    private static final String WORD = "word";
    /**
     * 保存的数据集查询参数：key 为数据集编码
     */
    private static final String SET_PARAM = "{\"sales\":{\"year\":\"2024\"}}";
    /**
     * 文档快照：字段顺序、空白、未知键与转义按原样保存，读取时逐字节相同
     */
    private static final String DOC_JSON = "{\"id\":\"doc-1\", \"body\":{\"dataStream\":\"销售 #{sales.name}\\r\\n\","
            + "\"customBlocks\":[],\"x-unknown\":{\"k\":[1,2.50,null]}},\"documentStyle\":{\"pageSize\":{\"width\":595}}}";

    @Resource
    private AjWordServiceImpl wordService;
    @Resource
    private AjWordController wordController;
    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private AjWordMapper wordMapper;
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private DataSource dataSource;

    @MockitoBean
    private AjDataSetService dataSetService;

    // ========== 工具 ==========

    /**
     * 登记一条报表（Word 内容保存、预览都要先有报表）
     */
    private AjReportDO insertReport(String code, String type) {
        AjReportDO report = AjReportDO.builder().name("销售报告").code(code).groupName("演示").type(type).build();
        reportMapper.insert(report);
        return report;
    }

    /**
     * 保存请求：报表编号取该编码当前未删除的报表，同设计器从详情里拿到的；报表不存在时为空
     */
    private AjWordSaveReqVO saveReq(String code, List<String> setCodes, String setParam, String content, Integer version) {
        AjReportDO report = reportMapper.selectByCode(code);
        AjWordSaveReqVO reqVO = new AjWordSaveReqVO();
        reqVO.setReportId(report != null ? report.getId() : null);
        reqVO.setReportCode(code);
        reqVO.setSetCodes(setCodes);
        reqVO.setSetParam(setParam);
        reqVO.setContent(content);
        reqVO.setVersion(version);
        return reqVO;
    }

    private AjWordSaveReqVO saveReq(String content, Integer version) {
        return saveReq(REPORT_CODE, codes("sales"), SET_PARAM, content, version);
    }

    private static List<String> codes(String... codes) {
        return Arrays.asList(codes);
    }

    /**
     * 按报表编码统计 Word 内容的行数，绕过逻辑删除过滤
     */
    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_word\""
                + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    // ========== get / save ==========

    @Test
    public void testGetWordController_notSavedYet_basicInfoThenSavedContent() {
        // mock 数据：新建的 Word 报表还没有内容；另有 Excel、大屏报表
        AjReportDO report = insertReport(REPORT_CODE, WORD);
        insertReport("excel_demo", "excel");
        insertReport("screen_demo", "screen");

        // 调用：读未保存内容的 Word 报表
        AjWordRespVO unsaved = wordController.getWord(REPORT_CODE).getData();
        // 断言：只有报表编号、编码、名称、类型；内容、版本号等为空
        assertEquals("{\"reportId\":" + report.getId() + ",\"reportName\":\"销售报告\",\"reportCode\":\"word_sales\","
                + "\"reportType\":\"word\"}", JsonUtils.toJsonString(unsaved));
        // 断言：报表不存在、不是 Word 类型、编码为空时返回 null
        assertNull(wordController.getWord("no_such_code").getData());
        assertNull(wordController.getWord("excel_demo").getData());
        assertNull(wordController.getWord("screen_demo").getData());
        assertNull(wordController.getWord("").getData());

        // 调用：设计器按返回的报表编号、空版本号首次保存，再读取
        wordService.saveWord(saveReq(DOC_JSON, unsaved.getVersion()).setReportId(unsaved.getReportId()));
        AjWordRespVO saved = wordController.getWord(REPORT_CODE).getData();
        // 断言：返回保存的内容（原样）、版本号与报表信息
        assertEquals(DOC_JSON, saved.getContent());
        assertEquals(codes("sales"), saved.getSetCodes());
        assertEquals(SET_PARAM, saved.getSetParam());
        assertEquals(0, saved.getVersion());
        assertEquals(report.getId(), saved.getReportId());
        assertEquals("销售报告", saved.getReportName());
        assertEquals(WORD, saved.getReportType());
    }

    @Test
    public void testSaveWord_insertThenUpdate_sameInterface() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);

        // 新增：首次保存不带版本号，返回新版本号
        assertEquals(0, wordService.saveWord(saveReq(DOC_JSON, null)));
        AjWordDO inserted = wordMapper.selectByReportCode(REPORT_CODE);
        assertEquals(codes("sales"), inserted.getSetCodes());
        assertEquals(SET_PARAM, inserted.getSetParam());
        assertEquals(DOC_JSON, inserted.getContent());
        assertEquals(0, inserted.getVersion());
        assertFalse(inserted.getDeleted());

        // 更新：同一接口、同一编码，带上版本号更新同一行，版本号递增，创建时间不变
        String newJson = "{\"id\":\"doc-1\",\"body\":{\"dataStream\":\"新内容\\r\\n\"}}";
        assertEquals(1, wordService.saveWord(saveReq(REPORT_CODE, codes("sales", "other"), "{}", newJson, 0)));
        assertEquals(1L, wordMapper.selectCount());
        AjWordDO updated = wordMapper.selectById(inserted.getId());
        assertEquals(codes("sales", "other"), updated.getSetCodes());
        assertEquals("{}", updated.getSetParam());
        assertEquals(newJson, updated.getContent());
        assertEquals(1, updated.getVersion());
        assertEquals(inserted.getCreateTime(), updated.getCreateTime());
    }

    @Test
    public void testSaveWord_staleVersion_conflictAndNotOverwritten() {
        // mock 数据：已保存一份版本 0 的 Word；两个设计器都打开了版本 0，A 先保存成功
        insertReport(REPORT_CODE, WORD);
        wordService.saveWord(saveReq(DOC_JSON, null));
        assertEquals(1, wordService.saveWord(saveReq(DOC_JSON.replace("销售", "A"), 0)));

        // B 带着旧版本保存：冲突，内容保持 A 的
        assertServiceException(() -> wordService.saveWord(saveReq(DOC_JSON.replace("销售", "B"), 0)),
                AJ_DATA_VERSION_CONFLICT);
        AjWordDO word = wordMapper.selectByReportCode(REPORT_CODE);
        assertTrue(word.getContent().contains("A #{sales.name}"));
        assertEquals(1, word.getVersion());
        // 不存在的版本号同样冲突；带上最新版本可以继续保存
        assertServiceException(() -> wordService.saveWord(saveReq(DOC_JSON, 9)), AJ_DATA_VERSION_CONFLICT);
        assertEquals(2, wordService.saveWord(saveReq(DOC_JSON, 1)));
    }

    @Test
    public void testSaveWord_firstSaveRace_secondWithoutVersionConflicts() {
        // mock 数据：登记报表，还没有 Word 内容；两个设计器打开时都没有内容，A 先首次保存
        insertReport(REPORT_CODE, WORD);
        assertEquals(0, wordService.saveWord(saveReq(DOC_JSON, null)));

        // B 也按首次保存提交：不再新增第二行，也不覆盖 A
        assertServiceException(() -> wordService.saveWord(saveReq(REPORT_CODE, codes("other"), "{}", "{}", null)),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(1, countRows(REPORT_CODE, false));
        assertEquals(codes("sales"), wordMapper.selectByReportCode(REPORT_CODE).getSetCodes());
    }

    @Test
    public void testSaveWord_logicalDeletedThenRecreated() {
        // mock 数据：保存两次，版本号到 1
        insertReport(REPORT_CODE, WORD);
        wordService.saveWord(saveReq(DOC_JSON, null));
        wordService.saveWord(saveReq(DOC_JSON, 0));

        // 逻辑删除（报表删除时级联调用）：读不到旧内容，行仍在
        wordService.deleteWordByReportCode(REPORT_CODE);
        assertNull(wordService.getWord(REPORT_CODE));
        assertEquals(1, countRows(REPORT_CODE, true));

        // 删除前打开的设计器带着旧版本保存：冲突，不会“复活”旧内容
        assertServiceException(() -> wordService.saveWord(saveReq(DOC_JSON, 1)), AJ_DATA_VERSION_CONFLICT);
        assertEquals(0, countRows(REPORT_CODE, false));

        // 同编码重新首次保存：新的一行、版本号从 0 开始，没有唯一索引的冲突
        assertEquals(0, wordService.saveWord(saveReq(REPORT_CODE, codes("other"), null, "{}", null)));
        assertEquals("{}", wordService.getWord(REPORT_CODE).getContent());
        assertEquals(1, countRows(REPORT_CODE, true));
        assertEquals(1, countRows(REPORT_CODE, false));
    }

    @Test
    public void testSaveWord_reportRecreated_staleDesignerRejected() {
        // mock 数据：旧报表已保存版本 0；旧设计器 A 打开了已保存的内容
        AjReportDO oldReport = insertReport(REPORT_CODE, WORD);
        wordService.saveWord(saveReq(DOC_JSON, null));
        AjWordRespVO stale = wordController.getWord(REPORT_CODE).getData();
        // 删除报表（连带删除内容）后同编码重建
        reportService.deleteReport(oldReport.getId());
        AjReportDO newReport = insertReport(REPORT_CODE, WORD);

        // 调用，并断言：旧设计器 B（打开时还没有内容）带旧报表编号首次保存，拒绝，不在新报表上建内容
        assertServiceException(() -> wordService.saveWord(saveReq("{}", null).setReportId(oldReport.getId())),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(0, countRows(REPORT_CODE, false));
        // 调用：新设计器首次保存，版本号又是 0
        String newJson = "{\"id\":\"new\"}";
        assertEquals(0, wordService.saveWord(saveReq(newJson, null)));
        // 调用，并断言：旧设计器 A 带旧报表编号、版本 0 保存，拒绝，新内容不被覆盖
        assertServiceException(() -> wordService.saveWord(saveReq(stale.getContent(), stale.getVersion())
                .setReportId(stale.getReportId())), AJ_DATA_VERSION_CONFLICT);
        assertEquals(newJson, wordService.getWord(REPORT_CODE).getContent());
        // 调用，并断言：其它报表的编号同样拒绝；新设计器带新报表编号继续保存，版本号照常递增
        AjReportDO other = insertReport("word_other", WORD);
        assertServiceException(() -> wordService.saveWord(saveReq(newJson, 0).setReportId(other.getId())),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(1, wordService.saveWord(saveReq(newJson, 0).setReportId(newReport.getId())));
    }

    @Test
    public void testSaveWord_nullFieldsOnUpdate_keepStoredValues() {
        // mock 数据：已保存 sales 数据集和 setParam
        insertReport(REPORT_CODE, WORD);
        wordService.saveWord(saveReq(DOC_JSON, null));
        // 调用：更新时 setCodes、setParam 传 null，只改内容
        wordService.saveWord(saveReq(REPORT_CODE, null, null, DOC_JSON.replace("销售", "改名"), 0));

        // 断言：保留库里原有的 setCodes、setParam，内容已更新
        AjWordDO word = wordMapper.selectByReportCode(REPORT_CODE);
        assertEquals(codes("sales"), word.getSetCodes());
        assertEquals(SET_PARAM, word.getSetParam());
        assertTrue(word.getContent().contains("改名"));
    }

    @Test
    public void testSaveWord_reportNotExists_rejected() {
        // 调用，并断言异常：报表不存在，不落库
        assertServiceException(() -> wordService.saveWord(saveReq(DOC_JSON, null)), AJ_WORD_REPORT_NOT_EXISTS);
        assertEquals(0L, wordMapper.selectCount());
    }

    @Test
    public void testSaveWord_reportLogicalDeleted_rejected() {
        // mock 数据：报表已被逻辑删除
        insertReport(REPORT_CODE, WORD);
        AjWordSaveReqVO reqVO = saveReq(DOC_JSON, null);
        reportMapper.delete(AjReportDO::getCode, REPORT_CODE);

        // 调用，并断言异常：报表已删除，不落库
        assertServiceException(() -> wordService.saveWord(reqVO), AJ_WORD_REPORT_NOT_EXISTS);
        assertEquals(0, countRows(REPORT_CODE, false));
    }

    @Test
    public void testSaveWord_reportTypeNotWord_rejected() {
        // mock 数据：类型为 excel 的报表
        insertReport("excel_1", "excel");

        // 调用，并断言异常：报表类型不是 word，不落库
        assertServiceException(() -> wordService.saveWord(saveReq("excel_1", null, null, DOC_JSON, null)),
                AJ_WORD_REPORT_TYPE_INVALID, "excel_1");
        assertEquals(0L, wordMapper.selectCount());
    }

    @Test
    public void testSaveWord_tooLong_rejectedNotTruncated() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：内容为空
        assertServiceException(() -> wordService.saveWord(saveReq(" ", null)), AJ_PARAM_REQUIRED, "报表内容");
        // 调用，并断言异常：查询参数超过列长度
        String longParam = "{\"a\":{\"k\":\"" + StrUtil.repeat('x', 1024) + "\"}}";
        assertServiceException(() -> wordService.saveWord(saveReq(REPORT_CODE, null, longParam, DOC_JSON, null)),
                AJ_PARAM_TOO_LONG, "数据集查询参数", 1024);
        // 调用，并断言异常：内容超过 mediumtext 容量（按 UTF-8 字节计）
        String hugeContent = "{\"t\":\"" + StrUtil.repeat('x', AjWordServiceImpl.CONTENT_MAX_BYTES) + "\"}";
        assertServiceException(() -> wordService.saveWord(saveReq(hugeContent, null)), AJ_WORD_JSON_TOO_LARGE,
                AjWordServiceImpl.CONTENT_MAX_BYTES + 8, AjWordServiceImpl.CONTENT_MAX_BYTES);
        assertEquals(0L, wordMapper.selectCount());
    }

    @Test
    public void testSaveWord_invalidContent_rejected() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：不是 JSON 对象（数组、字符串、null、残缺、尾部多余内容），
        // 以及浏览器 JSON.parse 不接受的写法（单引号、无引号键、尾逗号、注释、NaN、前导零、正号、未转义换行、非法转义、多个顶层值、BOM）
        for (String content : Arrays.asList("[]", "\"doc\"", "null", "{\"body\":", "{} x", "not json",
                "{'a':1}", "{\"a\":'x'}", "{a:1}", "{\"a\":1,}", "{\"a\":[1,]}", "{\"a\":1}/*c*/", "{/*c*/\"a\":1}",
                "{\"a\":NaN}", "{\"a\":01}", "{\"a\":+1}", "{\"a\":\"x\ny\"}", "{\"a\":\"\\x\"}", "{} {}", "{}[]", "\uFEFF{}")) {
            assertServiceException(() -> wordService.saveWord(saveReq(content, null)), AJ_WORD_JSON_INVALID);
        }
        assertEquals(0L, wordMapper.selectCount());
    }

    @Test
    public void testSaveWord_strictJson_savedAsIs() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);
        // 准备参数：合法 JSON，带首尾空白、换行缩进、转义、Unicode 转义、各种数值、重复键（JSON.parse 同样接受）
        String content = " \n{\n  \"id\" : \"d\\\"1\\u4e2d\",\n  \"body\":{\"dataStream\":\"a\\r\\nb\\t\\/\",\"n\":[-0.5,1e10,0,true,false,null]},"
                + "\"k\":1,\"k\":2,\"empty\":{},\"list\":[[]]\n}\n ";

        // 调用
        assertEquals(0, wordService.saveWord(saveReq(content, null)));
        // 断言：原串逐字节保存、读回，不做格式化
        assertEquals(content, wordService.getWord(REPORT_CODE).getContent());
    }

    @Test
    public void testSaveWord_setParam_lenientParseAndInvalidRejected() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：查询参数不是 {数据集编码: {参数名: 值}}
        assertServiceException(() -> wordService.saveWord(saveReq(REPORT_CODE, null, "[1]", DOC_JSON, null)),
                AJ_WORD_SET_PARAM_INVALID, "不是 JSON 对象");
        assertServiceException(() -> wordService.saveWord(saveReq(REPORT_CODE, null, "{\"a\":1}", DOC_JSON, null)),
                AJ_WORD_SET_PARAM_INVALID, "数据集 a 的参数不是 JSON 对象");
        assertServiceException(() -> wordService.saveWord(saveReq(REPORT_CODE, null, "{a:", DOC_JSON, null)),
                AJ_WORD_SET_PARAM_INVALID, "不是合法的 JSON");
        assertEquals(0L, wordMapper.selectCount());

        // 调用：宽松写法同 Excel，键可以不带引号、可以用单引号；断言：保存成功，原样存储
        assertEquals(0, wordService.saveWord(saveReq(REPORT_CODE, null, "{a:{k:'v'}}", DOC_JSON, null)));
        assertEquals("{a:{k:'v'}}", wordService.getWord(REPORT_CODE).getSetParam());
    }

    @Test
    public void testSaveReqVO_validation() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        // 断言：合法请求通过；报表编号必填；报表编码必填、≤ 50
        assertTrue(validator.validate(saveReq(DOC_JSON, null)).isEmpty());
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setReportId(null)).isEmpty());
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setReportCode("")).isEmpty());
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setReportCode(StrUtil.repeat('a', 51))).isEmpty());
        // 断言：内容必填；查询参数 ≤ 1024
        assertFalse(validator.validate(saveReq(null, null)).isEmpty());
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setSetParam(StrUtil.repeat('a', 1025))).isEmpty());
        // 断言：数据集编码不能为空白、带首尾空白或逗号，拼接后 ≤ 255
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setSetCodes(codes(" a"))).isEmpty());
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setSetCodes(codes("a,b"))).isEmpty());
        assertFalse(validator.validate(saveReq(DOC_JSON, null).setSetCodes(codes(StrUtil.repeat('a', 256)))).isEmpty());
    }

    // ========== preview / export / import ==========

    /**
     * 登记 Word 报表并保存验收模板，数据集为 summary、sales（模板另引用了未登记的 other）
     */
    private void saveTemplate(String setParam) {
        insertReport(REPORT_CODE, WORD);
        wordService.saveWord(saveReq(REPORT_CODE, codes("summary", "sales"), setParam, AjWordTestFixtures.templateJson(), null));
    }

    /**
     * mock 数据集取数：summary 用夹具的汇总行，sales 用传入的明细行
     */
    private void mockData(List<JSONObject> salesRows) {
        when(dataSetService.getDataSetDataPage(eq("summary"), any())).thenReturn(new PageResult<>(AjWordTestFixtures.summaryRows(), 0L));
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(salesRows, 0L));
    }

    private static AjWordPreviewReqVO previewReq(String reportCode, String setParam) {
        AjWordPreviewReqVO reqVO = new AjWordPreviewReqVO();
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

    @Test
    public void testPreviewWord_manyRows_setParamMerged() {
        // mock 数据：保存的查询参数；明细 3 行
        saveTemplate("{\"sales\":{\"year\":\"2024\",\"region\":\"华东\"},\"summary\":{\"year\":\"2024\"}}");
        mockData(AjWordTestFixtures.salesRows());

        // 调用：请求只改 sales 的 year
        AjWordRespVO preview = wordController.previewWord(previewReq(REPORT_CODE, "{\"sales\":{\"year\":\"2025\"}}")).getData();

        // 断言：填好数据的快照，正文同 yudao-univer 对同一模板、同一数据的结果
        assertEquals(filledStream(new String[]{"1", "张三", "300"}, new String[]{"2", "李四", "200"},
                new String[]{"3", "王五", "100"}), JSON.parseObject(preview.getContent()).getJSONObject("body").getString("dataStream"));
        assertEquals("销售报告", preview.getReportName());
        assertEquals(WORD, preview.getReportType());
        // 断言：查询参数按数据集、参数覆盖保存的，用于取数并返回
        assertEquals("{\"sales\":{\"year\":\"2025\",\"region\":\"华东\"},\"summary\":{\"year\":\"2024\"}}", preview.getSetParam());
        verify(dataSetService).getDataSetDataPage("sales", params("year", "2025", "region", "华东"));
        verify(dataSetService).getDataSetDataPage("summary", params("year", "2024"));
        // 断言：未登记的数据集不取数；库里的模板不变
        verify(dataSetService, never()).getDataSetDataPage(eq("other"), any());
        assertEquals(AjWordTestFixtures.templateJson(), wordService.getWord(REPORT_CODE).getContent());
    }

    @Test
    public void testPreviewWord_emptyRows_noSetParam() {
        // mock 数据：没有保存查询参数；明细没有数据
        saveTemplate(null);
        mockData(Collections.emptyList());

        // 调用
        AjWordRespVO preview = wordService.previewWord(previewReq(REPORT_CODE, null));

        // 断言：明细行按模板显示「暂无明细数据」；没有查询参数时按没有参数取数，同 Excel
        assertEquals(filledStream(new String[]{"暂无明细数据", "", ""}),
                JSON.parseObject(preview.getContent()).getJSONObject("body").getString("dataStream"));
        assertEquals("{}", preview.getSetParam());
        verify(dataSetService).getDataSetDataPage("sales", null);
    }

    @Test
    public void testExportWord_docxContainsData() throws Exception {
        // mock 数据：明细 3 行
        saveTemplate(null);
        mockData(AjWordTestFixtures.salesRows());
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：通过接口导出
        wordController.exportWord(previewReq(REPORT_CODE, null), response);

        // 断言：文件名、类型
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", response.getContentType());
        assertTrue(response.getHeader("Content-Disposition").contains("word_sales.docx"));
        byte[] docx = response.getContentAsByteArray();
        AjWordTestFixtures.writeSample("export-word_sales.docx", docx);
        // 断言：用 POI 打开，内容同预览
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            assertEquals("销售报告 2024", document.getParagraphs().get(0).getText());
            XWPFTable table = document.getTables().get(0);
            assertEquals(5, table.getRows().size());
            assertTrue(table.getRow(0).isRepeatHeader());
            assertEquals("张三", table.getRow(1).getCell(1).getText());
            assertEquals("100", table.getRow(3).getCell(2).getText());
            assertEquals("600", table.getRow(4).getCell(2).getText());
        }
    }

    @Test
    public void testPrintWord_pdfInlineSameDataAsExport() throws Exception {
        // mock 数据：明细 3 行；系统中文字体
        saveTemplate(null);
        mockData(AjWordTestFixtures.salesRows());
        wordService.setFontFinder(AjWordTestFixtures.requireSystemFont());
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：通过接口打印
        wordController.printWord(previewReq(REPORT_CODE, null), response);

        // 断言：PDF，浏览器直接打开（inline），文件名为报表编码
        assertEquals("application/pdf", response.getContentType());
        assertTrue(response.getHeader("Content-Disposition").startsWith("inline;"), response.getHeader("Content-Disposition"));
        assertTrue(response.getHeader("Content-Disposition").contains("word_sales.pdf"));
        byte[] pdf = response.getContentAsByteArray();
        AjWordTestFixtures.writeSample("print-word_sales.pdf", pdf);
        // 断言：内容是同一份填好数据的快照（文字可提取）
        try (PDDocument document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("销售报告 2024"), text);
            assertTrue(text.contains("页眉 华东 销售报告"), text);
            assertTrue(text.contains("张三") && text.contains("李四") && text.contains("王五") && text.contains("600"), text);
        }
    }

    @Test
    public void testPrintWord_errors() {
        // 调用，并断言异常：报表不存在、尚未保存内容，同预览
        assertServiceException(() -> wordService.printWord(previewReq("no_such_code", null)), AJ_WORD_REPORT_NOT_EXISTS);
        insertReport(REPORT_CODE, WORD);
        assertServiceException(() -> wordService.printWord(previewReq(REPORT_CODE, null)), AJ_WORD_CONTENT_NOT_EXISTS);
        // 调用，并断言异常：找不到中文字体，同 Excel 导出 PDF
        wordService.saveWord(saveReq(REPORT_CODE, codes("summary", "sales"), null, AjWordTestFixtures.templateJson(), null));
        mockData(AjWordTestFixtures.salesRows());
        wordService.setFontFinder(Collections::emptyList);
        try {
            assertServiceException(() -> wordService.printWord(previewReq(REPORT_CODE, null)), AJ_EXCEL_PDF_FONT_NOT_FOUND);
        } finally {
            wordService.setFontFinder(AjPdfSystemFontFinder.defaultFinder());
        }
    }

    @Test
    public void testPreviewWord_errors() {
        // 调用，并断言异常：报表不存在、不是 Word
        assertServiceException(() -> wordService.previewWord(previewReq("no_such_code", null)), AJ_WORD_REPORT_NOT_EXISTS);
        insertReport("excel_demo", "excel");
        assertServiceException(() -> wordService.exportWord(previewReq("excel_demo", null)), AJ_WORD_REPORT_TYPE_INVALID, "excel_demo");
        // 调用，并断言异常：还没保存内容
        insertReport(REPORT_CODE, WORD);
        assertServiceException(() -> wordService.previewWord(previewReq(REPORT_CODE, null)), AJ_WORD_CONTENT_NOT_EXISTS);
        // 调用，并断言异常：请求的查询参数不是对象
        wordService.saveWord(saveReq(REPORT_CODE, codes("summary", "sales"), null, AjWordTestFixtures.templateJson(), null));
        assertServiceException(() -> wordService.previewWord(previewReq(REPORT_CODE, "[1]")), AJ_WORD_SET_PARAM_INVALID, "不是 JSON 对象");
        // 断言：都没有取数
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testImportWord_convertedNotSaved() throws Exception {
        // mock 数据：登记报表，还没有内容
        insertReport(REPORT_CODE, WORD);

        // 调用：通过接口导入 POI 生成的 docx
        AjWordImportRespVO result = wordController.importWord(new MockMultipartFile("file", "年度报告.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", AjWordTestFixtures.buildDocx())).getData();

        // 断言：返回快照（标题取文件名）与清单
        JSONObject snapshot = JSON.parseObject(result.getContent());
        assertEquals("年度报告", snapshot.getString("title"));
        assertTrue(snapshot.getJSONObject("body").getString("dataStream").startsWith("年度销售报告\r"));
        assertEquals(new HashSet<>(Arrays.asList("NESTED_TABLE_FLATTENED", "UNSUPPORTED_FIELD")),
                new HashSet<>(Arrays.asList(result.getWarnings().get(0).getCode(), result.getWarnings().get(1).getCode())));
        assertEquals(2, result.getWarnings().size());
        assertEquals(1, result.getWarnings().get(0).getCount());
        assertTrue(StrUtil.isNotBlank(result.getWarnings().get(0).getMessage()));
        // 断言：只转换，不保存
        assertNull(wordService.getWord(REPORT_CODE));
        assertEquals(0, countRows(REPORT_CODE, false));

        // 调用，并断言异常：空文件、不是 docx、压缩包里没有 Word 文档
        assertServiceException(() -> wordService.importWord(new byte[0], null), AJ_PARAM_REQUIRED, "Word 文件");
        assertServiceException(() -> wordService.importWord("abc".getBytes(StandardCharsets.UTF_8), "a.docx"),
                AJ_WORD_IMPORT_FAILED, "文件不是 .docx 格式");
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(zip)) {
            out.putNextEntry(new ZipEntry("a.txt"));
            out.write("a".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        assertServiceException(() -> wordService.importWord(zip.toByteArray(), "a.docx"),
                AJ_WORD_IMPORT_FAILED, "不是有效的 docx 文件，或内容无法解析");
    }

    // ========== 多租户 ==========

    /**
     * 挂上宿主的租户插件（同宿主开启多租户），验证同编码的 Word 报表按租户隔离。外层用例没有租户插件，这一组按 OVERRIDE 独立装配
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjWordServiceImpl.class, AjReportServiceImpl.class, AjWordController.class,
            AjShareAccessServiceImplTest.TenantPluginConfig.class, AjWordServiceImplTest.SharePropertiesConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjWordServiceImpl wordService;
        @Resource
        private AjWordController wordController;
        @Resource
        private AjReportMapper reportMapper;

        @Resource
        private DataSource dataSource;

        @MockitoBean
        private AjDataSetService dataSetService;

        @AfterEach
        public void tearDown() {
            TenantContextHolder.clear();
        }

        private AjWordSaveReqVO saveReq(AjReportDO report, String content, Integer version) {
            AjWordSaveReqVO reqVO = new AjWordSaveReqVO();
            reqVO.setReportId(report.getId());
            reqVO.setReportCode(report.getCode());
            reqVO.setContent(content);
            reqVO.setVersion(version);
            return reqVO;
        }

        private AjReportDO insertTenantReport(Long tenantId, String code, String type) {
            return TenantUtils.execute(tenantId, () -> {
                AjReportDO report = AjReportDO.builder().name("销售报告").code(code).type(type).build();
                reportMapper.insert(report);
                return report;
            });
        }

        @Test
        public void testSaveAndGet_sameCodeIsolatedByTenant() {
            // mock 数据：两个租户各有一个同编码的 Word 报表，各自保存不同内容；本租户另有一个编码只在另一租户是 Word
            AjReportDO report = insertTenantReport(TENANT_ID, REPORT_CODE, WORD);
            AjReportDO otherReport = insertTenantReport(OTHER_TENANT_ID, REPORT_CODE, WORD);
            insertTenantReport(TENANT_ID, "shared_code", "excel");
            AjReportDO otherShared = insertTenantReport(OTHER_TENANT_ID, "shared_code", WORD);
            String otherJson = "{\"id\":\"doc-other\"}";
            TenantUtils.execute(TENANT_ID, () -> wordService.saveWord(saveReq(report, DOC_JSON, null)));
            TenantUtils.execute(OTHER_TENANT_ID, () -> wordService.saveWord(saveReq(otherReport, otherJson, null)));
            assertEquals(2, new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_word\""
                    + " where \"report_code\" = ? and \"deleted\" = ?", Integer.class, REPORT_CODE, false));

            // 调用：本租户更新；断言：只改本租户的行，另一租户的内容、版本号不变
            TenantContextHolder.setTenantId(TENANT_ID);
            assertEquals(1, wordService.saveWord(saveReq(report, "{\"id\":\"A\"}", 0)));
            assertEquals("{\"id\":\"A\"}", wordController.getWord(REPORT_CODE).getData().getContent());
            AjWordRespVO other = TenantUtils.execute(OTHER_TENANT_ID, () -> wordController.getWord(REPORT_CODE).getData());
            assertEquals(otherJson, other.getContent());
            assertEquals(0, other.getVersion());
            // 调用，并断言：本租户用另一租户的报表保存，按本租户里同编码的 Excel 报表拒绝；读取返回空
            assertServiceException(() -> wordService.saveWord(saveReq(otherShared, DOC_JSON, null)),
                    AJ_WORD_REPORT_TYPE_INVALID, "shared_code");
            assertNull(wordController.getWord("shared_code").getData());

            // 调用：另一租户删除自己的内容；断言：本租户的内容仍在
            TenantUtils.execute(OTHER_TENANT_ID, () -> wordService.deleteWordByReportCode(REPORT_CODE));
            assertNull(TenantUtils.execute(OTHER_TENANT_ID, () -> wordService.getWord(REPORT_CODE)));
            assertEquals(1, wordService.getWord(REPORT_CODE).getVersion());
        }

    }

    // ========== 匿名分享 ==========

    /**
     * 绑定 AjReportProperties：{@link ShareTest} 按 @TestPropertySource 设置分享令牌密钥；其余分组用默认值（打印的字体路径为空，探测系统字体）
     */
    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class SharePropertiesConfig {
    }

    /**
     * 匿名 Word 分享的跨层用例：{@link AjShareAccessController} → {@link AjShareAccessServiceImpl}（令牌）→ {@link AjWordServiceImpl}（填数、导出）。
     * 分享按 {@link AjShareServiceImpl} 正常创建（要求 Word 的分享权限），访问者按分享码换令牌；数据集服务用 Mock，记录取数时是否处于匿名分享
     * （匿名分享只接受数据集声明的参数，见 AjDataSetServiceImpl#filterShareContext，由 AjExcelServiceImplTest.ShareChainIntegrationTest 覆盖真实取数）。
     * 跨租户的拒绝见 AjShareAccessServiceImplTest.TenantTest#testValidateAccess_wordShare_otherTenantRejected
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjShareAccessController.class, AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
            AjShareVerifyRedisDAO.class, AjWordServiceImpl.class, AjWordServiceImplTest.SharePropertiesConfig.class})
    @TestPropertySource(properties = {
            "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789"})
    class ShareTest extends BaseDbUnitTest {

        @Resource
        private AjShareAccessController controller;
        @Resource
        private AjShareServiceImpl shareService;
        @Resource
        private AjWordServiceImpl wordService;
        @Resource
        private AjReportMapper reportMapper;
        @Resource
        private AjShareMapper shareMapper;

        @MockitoBean
        private AjDataSetService dataSetService;
        @MockitoBean
        private AjExcelService excelService;
        @MockitoBean
        private AjDashboardService dashboardService;
        @MockitoBean
        private AjPdfService pdfService;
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
        public void setUp() {
            lenient().when(stringRedisTemplate.opsForValue()).thenReturn(mock(ValueOperations.class));
            when(securityFrameworkService.hasPermission(AJ_WORD_SHARE)).thenReturn(true);
            when(dataSetService.getDataSetDataPage(any(), any())).thenAnswer(invocation -> {
                shareExecutions.add(AjShareSecurityUtils.isShareExecution());
                String setCode = invocation.getArgument(0);
                return new PageResult<>("sales".equals(setCode) ? AjWordTestFixtures.salesRows() : AjWordTestFixtures.summaryRows(), 0L);
            });
            // 报表与模板：同外层用例
            AjReportDO report = AjReportDO.builder().name("销售报告").code(REPORT_CODE).groupName("演示").type(WORD).build();
            report.setStatus(0);
            reportMapper.insert(report);
            AjWordSaveReqVO saveReqVO = new AjWordSaveReqVO();
            saveReqVO.setReportId(report.getId());
            saveReqVO.setReportCode(REPORT_CODE);
            saveReqVO.setSetCodes(codes("summary", "sales"));
            saveReqVO.setSetParam(SET_PARAM);
            saveReqVO.setContent(AjWordTestFixtures.templateJson());
            wordService.saveWord(saveReqVO);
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

        private AjShareWordReqVO shareReq(String setParam) {
            AjShareWordReqVO reqVO = new AjShareWordReqVO();
            reqVO.setSetParam(setParam);
            return reqVO;
        }

        @Test
        public void testShare_sameDataAsAdmin() throws Exception {
            // 准备参数：正常创建分享、换取访问令牌
            String token = createShareAndVerify();

            // 调用：匿名详情；断言：只有报表名称、类型，不返回模板原文、查询参数
            AjShareWordRespVO detail = controller.getWord(token).getData();
            assertEquals("{\"reportName\":\"销售报告\",\"reportType\":\"word\"}", JsonUtils.toJsonString(detail));

            // 调用：匿名预览与后台预览，同一查询参数
            String setParam = "{\"sales\":{\"year\":\"2025\"}}";
            AjShareWordRespVO shared = controller.previewWord(token, shareReq(setParam)).getData();
            AjWordRespVO admin = wordService.previewWord(previewReq(REPORT_CODE, setParam));
            // 断言：数据相同；匿名只返回名称、类型、填好数据的文档，取数处于匿名分享
            String stream = JSON.parseObject(shared.getContent()).getJSONObject("body").getString("dataStream");
            assertEquals(JSON.parseObject(admin.getContent()).getJSONObject("body").getString("dataStream"), stream);
            assertEquals(filledStream(new String[]{"1", "张三", "300"}, new String[]{"2", "李四", "200"},
                    new String[]{"3", "王五", "100"}), stream);
            assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "content")),
                    JSON.parseObject(JsonUtils.toJsonString(shared)).keySet());
            assertFalse(shared.getContent().contains(AjWordTestFixtures.template().getJSONArray("resources")
                    .getJSONObject(0).getString("name")));
            assertEquals(Arrays.asList(true, true, false, false), shareExecutions);
            verify(dataSetService, times(2)).getDataSetDataPage(eq("sales"), eq(params("year", "2025")));

            // 调用：匿名导出；断言：docx 里是同样的数据
            MockHttpServletResponse response = new MockHttpServletResponse();
            controller.exportWord(token, null, response);
            assertTrue(response.getHeader("Content-Disposition").contains("word_sales.docx"));
            try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                assertEquals("李四", document.getTables().get(0).getRow(2).getCell(1).getText());
            }
        }

        @Test
        public void testShare_print_pdfInlineSameDataAsExport() throws Exception {
            // 准备参数：正常创建分享、换取访问令牌；系统中文字体
            String token = createShareAndVerify();
            wordService.setFontFinder(AjWordTestFixtures.requireSystemFont());
            MockHttpServletResponse response = new MockHttpServletResponse();

            // 调用：匿名打印
            controller.printWord(token, shareReq("{\"sales\":{\"year\":\"2025\"}}"), response);

            // 断言：PDF inline；取数处于匿名分享，参数同匿名导出
            assertEquals("application/pdf", response.getContentType());
            assertTrue(response.getHeader("Content-Disposition").startsWith("inline;"));
            assertTrue(response.getHeader("Content-Disposition").contains("word_sales.pdf"));
            assertEquals(Arrays.asList(true, true), shareExecutions);
            verify(dataSetService).getDataSetDataPage(eq("sales"), eq(params("year", "2025")));
            try (PDDocument document = Loader.loadPDF(response.getContentAsByteArray())) {
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains("李四") && text.contains("销售报告 2024"), text);
            }
        }

        @Test
        public void testShare_closedExpiredCrossTypeRejected() {
            // 准备参数：Word 分享的令牌；另有 Excel 报表的分享与令牌
            String token = createShareAndVerify();
            AjReportDO excel = AjReportDO.builder().name("Excel").code("xls").groupName("演示").type("excel").build();
            excel.setStatus(0);
            reportMapper.insert(excel);
            AjShareDO excelShare = new AjShareDO().setCode("share_xls").setValidDays(7).setExpireTime(LocalDateTime.now().plusDays(1))
                    .setTokenSeed("seed-xls").setUrl("/report/aj/share-link/share_xls").setReportCode("xls")
                    .setReportType("excel").setReportName("Excel");
            shareMapper.insert(excelShare);
            AjShareVerifyReqVO verifyReqVO = new AjShareVerifyReqVO();
            verifyReqVO.setCode("share_xls");
            String excelToken = controller.verify(verifyReqVO).getData().getAccessToken();
            MockHttpServletResponse response = new MockHttpServletResponse();

            // 调用，并断言异常：跨类型，Excel 令牌访问 Word 接口、Word 令牌访问 Excel 接口
            assertServiceException(() -> controller.getWord(excelToken), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewWord(excelToken, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportWord(excelToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.printWord(excelToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewExcel(token, null), AJ_SHARE_LINK_INVALID);
            verifyNoInteractions(excelService);
            // 调用，并断言异常：分享过期
            AjShareDO share = shareMapper.selectList().stream().filter(o -> REPORT_CODE.equals(o.getReportCode())).findFirst().get();
            shareMapper.updateById(new AjShareDO().setId(share.getId()).setExpireTime(LocalDateTime.now().minusSeconds(1)));
            assertServiceException(() -> controller.previewWord(token, null), AJ_SHARE_LINK_INVALID);
            // 调用，并断言异常：恢复有效期后可以访问；关闭（删除）分享后拒绝
            shareMapper.updateById(new AjShareDO().setId(share.getId()).setExpireTime(LocalDateTime.now().plusDays(1)));
            assertNotNull(controller.getWord(token).getData());
            shareService.deleteShare(share.getId());
            assertServiceException(() -> controller.previewWord(token, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportWord(token, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.printWord(token, null, response), AJ_SHARE_LINK_INVALID);
            // 断言：被拒绝的请求都没有取数、没有写文件
            verifyNoInteractions(dataSetService);
            assertEquals(0, response.getContentAsByteArray().length);
        }

    }

}
