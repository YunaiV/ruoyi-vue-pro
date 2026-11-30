package cn.iocoder.yudao.module.report.service.ajreport.word;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.AjWordController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.word.AjWordMapper;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImplTest;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.NestedTestConfiguration;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjWordServiceImpl} 的单元测试：H2
 *
 * 跨租户的用例见 @Nested 分组 {@link TenantTest}（要给 MyBatis Plus 加宿主的租户插件，按 OVERRIDE 独立装配）
 *
 * @author 芋道源码
 */
@Import({AjWordServiceImpl.class, AjReportServiceImpl.class, AjWordController.class})
public class AjWordServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 2L;
    private static final Long OTHER_TENANT_ID = 3L;

    private static final String REPORT_CODE = "word_sales";
    private static final String WORD = "word";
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

    // ========== 工具 ==========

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

    // ========== 多租户 ==========

    /**
     * 挂上宿主的租户插件（同宿主开启多租户），验证同编码的 Word 报表按租户隔离。外层用例没有租户插件，这一组按 OVERRIDE 独立装配
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjWordServiceImpl.class, AjReportServiceImpl.class, AjWordController.class,
            AjShareAccessServiceImplTest.TenantPluginConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjWordServiceImpl wordService;
        @Resource
        private AjWordController wordController;
        @Resource
        private AjReportMapper reportMapper;

        @Resource
        private DataSource dataSource;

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

}
