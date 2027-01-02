package cn.iocoder.yudao.module.report.service.ajreport.document;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.AjShareAccessController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.AjDocumentController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentPreviewReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentExcelHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentPdfHandler;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentWordHandler;
import cn.iocoder.yudao.module.report.service.ajreport.print.AjPrintService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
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
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_DESIGN;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_SHARE;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.filledStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDocumentServiceImpl} 的单元测试：H2
 *
 * 跨租户的用例见 @Nested 分组 {@link TenantTest}（要给 MyBatis Plus 加宿主的租户插件，按 OVERRIDE 独立装配）；
 * 匿名分享的跨层链路见 @Nested 分组 {@link ShareTest}。预览、导出、导入的模板与 docx 夹具见 {@link AjWordTestFixtures}
 *
 * @author 芋道源码
 */
@Import({AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjReportServiceImpl.class, AjDocumentController.class, AjDocumentWordTest.SharePropertiesConfig.class})
@SpringExtensionConfig(useTestClassScopedExtensionContext = true)
public class AjDocumentWordTest extends BaseDbUnitTest {

    /**
     * 本租户编号
     */
    private static final Long TENANT_ID = 2L;
    /**
     * 另一个租户，跨租户用例用
     */
    private static final Long OTHER_TENANT_ID = 3L;

    /**
     * 内容最大字节数：处理类上是包级可见的常量，跨包用反射读，随主代码变化
     */
    private static final int CONTENT_MAX_BYTES = (Integer) ReflectionTestUtils.getField(AjDocumentWordHandler.class, "CONTENT_MAX_BYTES");

    /**
     * 报表编码
     */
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
    private AjDocumentServiceImpl documentService;
    @Resource
    private AjDocumentController documentController;
    @Resource
    private AjDocumentWordHandler wordHandler;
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

    private AjDocumentDesignReqVO saveReq(String content, Integer version) {
        return saveReq(REPORT_CODE, codes("sales"), SET_PARAM, content, version);
    }

    private static List<String> codes(String... codes) {
        return Arrays.asList(codes);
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
     * 带内容读出 Word 报表行
     */
    private AjReportDO selectReport(String code) {
        return reportMapper.selectWithContentByCode(code, Collections.singletonList(WORD));
    }

    /**
     * 按报表编码统计已保存过内容的未删除报表行数：内容与报表在同一行，没保存过内容的行不算
     */
    private int countContentRows(String reportCode) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = false and \"content\" is not null", Integer.class, reportCode);
    }

    /**
     * 按报表编码统计报表行数，绕过逻辑删除过滤
     */
    private int countRows(String reportCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                + " where \"code\" = ? and \"deleted\" = ?", Integer.class, reportCode, deleted);
    }

    /**
     * 模拟登录用户
     */
    private static void mockLogin(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue()),
                new MockHttpServletRequest());
    }

    @Test
    public void testGetWordController_notSavedYet_basicInfoThenSavedContent() {
        // mock 数据：新建的 Word 报表还没有内容；另有 Excel、大屏报表
        AjReportDO report = insertReport(REPORT_CODE, WORD);
        insertReport("excel_demo", "excel");
        insertReport("screen_demo", "screen");

        // 调用：读未保存内容的 Word 报表
        AjDocumentDesignRespVO unsaved = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 断言：报表编号、编码、名称、类型和报表当前的版本号照常返回；内容、数据集、参数为空
        assertEquals(report.getId(), unsaved.getReportId());
        assertEquals(REPORT_CODE, unsaved.getReportCode());
        assertEquals("销售报告", unsaved.getReportName());
        assertEquals(WORD, unsaved.getReportType());
        assertEquals(0, unsaved.getVersion());
        assertNull(unsaved.getContent());
        assertNull(unsaved.getSetCodes());
        assertNull(unsaved.getSetParam());
        // 断言：报表不存在、不是数据报表（大屏）、编码为空时返回 null
        assertNull(documentController.getDocumentDesign("no_such_code").getData());
        assertNull(documentController.getDocumentDesign("screen_demo").getData());
        assertNull(documentController.getDocumentDesign("").getData());
        // 断言：接口不分类型，Excel 报表的编码按库里的类型返回；页面按 reportType 判断是不是本设计器的报表
        assertEquals("excel", documentController.getDocumentDesign("excel_demo").getData().getReportType());

        // 调用：设计器按返回的报表编号、版本号首次保存，再读取
        assertEquals(1, documentService.designDocument(saveReq(DOC_JSON, unsaved.getVersion()).setReportId(unsaved.getReportId())));
        AjDocumentDesignRespVO saved = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 断言：返回保存的内容（原样）、版本号与报表信息
        assertEquals(DOC_JSON, saved.getContent());
        assertEquals(codes("sales"), saved.getSetCodes());
        assertEquals(SET_PARAM, saved.getSetParam());
        assertEquals(1, saved.getVersion());
        assertEquals(report.getId(), saved.getReportId());
        assertEquals(report.getId(), saved.getId());
        assertEquals("销售报告", saved.getReportName());
        assertEquals(WORD, saved.getReportType());
    }

    @Test
    public void testSaveWord_firstSaveThenUpdate_sameRow() {
        // mock 数据：登记报表，还没保存过内容，版本号为 0
        insertReport(REPORT_CODE, WORD);
        assertNull(selectReport(REPORT_CODE).getContent());

        // 调用，并断言：首次保存带报表当前的版本号，返回新版本号，内容写在报表行上
        assertEquals(1, documentService.designDocument(saveReq(DOC_JSON, version(REPORT_CODE))));
        AjReportDO inserted = selectReport(REPORT_CODE);
        assertEquals(codes("sales"), inserted.getSetCodes());
        assertEquals(SET_PARAM, inserted.getSetParam());
        assertEquals(DOC_JSON, inserted.getContent());
        assertEquals(1, inserted.getVersion());
        assertFalse(inserted.getDeleted());

        // 调用，并断言：更新时同一接口、同一编码，带上版本号更新同一行，版本号递增，创建时间不变
        String newJson = "{\"id\":\"doc-1\",\"body\":{\"dataStream\":\"新内容\\r\\n\"}}";
        assertEquals(2, documentService.designDocument(saveReq(REPORT_CODE, codes("sales", "other"), "{}", newJson, 1)));
        assertEquals(1L, reportMapper.selectCount());
        AjReportDO updated = selectReport(REPORT_CODE);
        assertEquals(inserted.getId(), updated.getId());
        assertEquals(codes("sales", "other"), updated.getSetCodes());
        assertEquals("{}", updated.getSetParam());
        assertEquals(newJson, updated.getContent());
        assertEquals(2, updated.getVersion());
        assertEquals(inserted.getCreateTime(), updated.getCreateTime());
    }

    @Test
    public void testSaveWord_staleVersion_conflictAndNotOverwritten() {
        // mock 数据：已保存一份 Word（版本 1）；两个设计器都打开了版本 1，A 先保存成功
        insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(DOC_JSON, 0));
        assertEquals(2, documentService.designDocument(saveReq(DOC_JSON.replace("销售", "A"), 1)));

        // 调用，并断言异常：B 带着旧版本保存，冲突，内容保持 A 的
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON.replace("销售", "B"), 1)),
                AJ_DATA_VERSION_CONFLICT);
        // 断言
        AjReportDO word = selectReport(REPORT_CODE);
        assertTrue(word.getContent().contains("A #{sales.name}"));
        assertEquals(2, word.getVersion());
        // 不存在的版本号同样冲突；带上最新版本可以继续保存
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON, 9)), AJ_DATA_VERSION_CONFLICT);
        assertEquals(3, documentService.designDocument(saveReq(DOC_JSON, 2)));
    }

    @Test
    public void testSaveWord_versionRequired_rejected() {
        // mock 数据：登记报表，还没有 Word 内容
        insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：从未保存过内容的报表也必须带版本号（用它当前的 0），不带版本号拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON, null)), AJ_REPORT_VERSION_REQUIRED);
        // 断言
        assertNull(selectReport(REPORT_CODE).getContent());
        assertEquals(0, version(REPORT_CODE));

        // 调用：带上当前版本号保存成功；之后不带版本号同样拒绝，内容不变
        assertEquals(1, documentService.designDocument(saveReq(DOC_JSON, 0)));
        // 调用，并断言异常
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON.replace("销售", "B"), null)),
                AJ_REPORT_VERSION_REQUIRED);
        // 断言
        assertEquals(DOC_JSON, selectReport(REPORT_CODE).getContent());
        assertEquals(1, version(REPORT_CODE));
    }

    @Test
    public void testSaveWord_firstSaveRace_secondWithOldVersionConflicts() {
        // mock 数据：登记报表，还没有 Word 内容；两个设计器打开时都没有内容（版本 0），A 先首次保存
        insertReport(REPORT_CODE, WORD);
        assertEquals(1, documentService.designDocument(saveReq(DOC_JSON, 0)));

        // 调用，并断言异常：B 也带着版本 0 保存，冲突，不覆盖 A
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, codes("other"), "{}", "{}", 0)),
                AJ_DATA_VERSION_CONFLICT);
        // 断言
        assertEquals(1, countContentRows(REPORT_CODE));
        assertEquals(codes("sales"), selectReport(REPORT_CODE).getSetCodes());
        assertEquals(DOC_JSON, selectReport(REPORT_CODE).getContent());
    }

    @Test
    public void testSaveWord_updateReportBasicInfo_staleDesignerConflicts() {
        // mock 数据：报表已保存内容（版本 1）；设计器 A 打开了版本 1
        AjReportDO report = insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(DOC_JSON, 0));
        AjDocumentDesignRespVO opened = documentController.getDocumentDesign(REPORT_CODE).getData();
        assertEquals(1, opened.getVersion());

        // 调用：另一个人修改了报表的基本信息，版本号加一
        AjReportSaveReqVO updateReqVO = new AjReportSaveReqVO();
        updateReqVO.setId(report.getId());
        updateReqVO.setCode(REPORT_CODE);
        updateReqVO.setType(WORD);
        updateReqVO.setName("销售报告（改名）");
        updateReqVO.setVersion(1);
        reportService.updateReport(updateReqVO, Collections.singletonList(WORD));
        assertEquals(2, version(REPORT_CODE));
        // 断言：旧设计页面 A 带着版本 1 保存，冲突，内容没被覆盖，名称保持新的
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON.replace("销售", "A"), opened.getVersion())),
                AJ_DATA_VERSION_CONFLICT);
        assertEquals(DOC_JSON, selectReport(REPORT_CODE).getContent());
        assertEquals("销售报告（改名）", selectReport(REPORT_CODE).getName());
        // 断言：重新打开拿到新版本后可以保存
        assertEquals(3, documentService.designDocument(saveReq(DOC_JSON.replace("销售", "A"), version(REPORT_CODE))));
    }

    @Test
    public void testSaveWord_logicalDeletedThenRecreated() {
        // mock 数据：保存两次，版本号到 2
        AjReportDO oldReport = insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(DOC_JSON, 0));
        documentService.designDocument(saveReq(DOC_JSON, 1));
        AjDocumentDesignReqVO stale = saveReq(DOC_JSON, 2);

        // 逻辑删除报表（内容在同一行，一起删）：读不到旧内容，行仍在
        reportService.deleteReport(oldReport.getId(), Collections.singletonList(WORD));
        assertNull(documentService.getDocumentDesign(REPORT_CODE));
        assertEquals(1, countRows(REPORT_CODE, true));

        // 调用，并断言异常：删除前打开的设计器带着旧版本保存，报表不存在，不会“复活”旧内容
        assertServiceException(() -> documentService.designDocument(stale), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countRows(REPORT_CODE, false));

        // 同编码重建后首次保存：新的一行、版本号从 0 开始，没有唯一索引的冲突
        insertReport(REPORT_CODE, WORD);
        assertEquals(1, documentService.designDocument(saveReq(REPORT_CODE, codes("other"), null, "{}", 0)));
        assertEquals("{}", documentService.getDocumentDesign(REPORT_CODE).getContent());
        assertEquals(1, countRows(REPORT_CODE, true));
        assertEquals(1, countRows(REPORT_CODE, false));
    }

    @Test
    public void testSaveWord_reportRecreated_staleDesignerRejected() {
        // mock 数据：旧报表已保存（版本 1）；旧设计器 A 打开了已保存的内容
        AjReportDO oldReport = insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(DOC_JSON, 0));
        AjDocumentDesignRespVO stale = documentController.getDocumentDesign(REPORT_CODE).getData();
        // 删除报表后同编码重建
        reportService.deleteReport(oldReport.getId(), Collections.singletonList(WORD));
        AjReportDO newReport = insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：旧设计器 B（打开时还没有内容）带旧报表编号保存，拒绝，不在新报表上建内容
        assertServiceException(() -> documentService.designDocument(saveReq("{}", 0).setReportId(oldReport.getId())),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 准备参数
        String newJson = "{\"id\":\"new\"}";

        // 调用：新设计器首次保存
        Integer version = documentService.designDocument(saveReq(newJson, 0));
        // 断言：版本号从 0 到 1，与旧设计器 A 手上的版本号相同
        assertEquals(1, version);
        assertEquals(1, stale.getVersion());

        // 调用，并断言异常：旧设计器 A 带旧报表编号、同样的版本号保存，拒绝（只靠版本号区分不了）
        assertServiceException(() -> documentService.designDocument(saveReq(stale.getContent(), stale.getVersion())
                .setReportId(stale.getReportId())), AJ_REPORT_NOT_EXISTS);
        // 断言：新内容不被覆盖
        assertEquals(newJson, documentService.getDocumentDesign(REPORT_CODE).getContent());

        // 调用，并断言异常：其它报表的编号、没带报表编号同样拒绝
        AjReportDO other = insertReport("word_other", WORD);
        assertServiceException(() -> documentService.designDocument(saveReq(newJson, 1).setReportId(other.getId())),
                AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.designDocument(saveReq(newJson, 1).setReportId(null)),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(newJson, documentService.getDocumentDesign(REPORT_CODE).getContent());

        // 调用：新设计器带新报表编号继续保存
        Integer freshVersion = documentService.designDocument(saveReq(newJson, 1).setReportId(newReport.getId()));
        // 断言：版本号照常递增
        assertEquals(2, freshVersion);
    }

    @Test
    public void testSaveWord_nullFieldsOnUpdate_keepStoredValues() {
        // mock 数据：已保存 sales 数据集和 setParam
        insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(DOC_JSON, 0));

        // 调用：更新时 setCodes、setParam 传 null，只改内容
        documentService.designDocument(saveReq(REPORT_CODE, null, null, DOC_JSON.replace("销售", "改名"), 1));
        // 断言：保留库里原有的 setCodes、setParam，内容已更新
        AjReportDO word = selectReport(REPORT_CODE);
        assertEquals(codes("sales"), word.getSetCodes());
        assertEquals(SET_PARAM, word.getSetParam());
        assertTrue(word.getContent().contains("改名"));
    }

    @Test
    public void testSaveWord_reportNotExists_rejected() {
        // 调用，并断言异常：报表不存在，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON, 0)), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0L, reportMapper.selectCount());
    }

    @Test
    public void testSaveWord_reportLogicalDeleted_rejected() {
        // mock 数据：报表已被逻辑删除
        insertReport(REPORT_CODE, WORD);
        AjDocumentDesignReqVO reqVO = saveReq(DOC_JSON, 0);
        reportMapper.delete(AjReportDO::getCode, REPORT_CODE);

        // 调用，并断言异常：报表已删除，不落库
        assertServiceException(() -> documentService.designDocument(reqVO), AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));
    }

    @Test
    public void testSaveWord_reportTypeNotWord_rejected() {
        // mock 数据：类型为 excel、大屏的报表
        insertReport("excel_1", "excel");
        insertReport("screen_1", "screen");

        // 调用，并断言异常：保存按库里报表的类型校验内容，Word 文档存不进 Excel 报表；大屏不是数据报表，按不存在处理；都不落库
        assertServiceException(() -> documentService.designDocument(saveReq("excel_1", null, null, DOC_JSON, 0)),
                AJ_EXCEL_JSON_INVALID);
        assertServiceException(() -> documentService.designDocument(saveReq("screen_1", null, null, DOC_JSON, 0)),
                AJ_REPORT_NOT_EXISTS);
        // 断言
        assertEquals(0, countContentRows("excel_1"));
        assertEquals(0, countContentRows("screen_1"));
    }

    @Test
    public void testSaveWord_outOfViewScope_rejected() {
        // mock 数据：只指定用户 999 可见的 Word 报表；当前登录用户 101 不在范围内，也不是创建人、管理员
        AjReportDO report = AjReportDO.builder().name("销售报告").code(REPORT_CODE).type(WORD)
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build();
        reportMapper.insert(report);
        mockLogin(101L);

        // 调用，并断言异常：范围外拒绝，不落库
        assertServiceException(() -> documentService.designDocument(saveReq(DOC_JSON, 0)), AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用：指定的用户可以保存
        mockLogin(999L);
        assertEquals(1, documentService.designDocument(saveReq(DOC_JSON, 0)));
    }

    @Test
    public void testSaveWord_tooLong_rejectedNotTruncated() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：内容为空
        assertServiceException(() -> documentService.designDocument(saveReq(" ", null)), AJ_PARAM_REQUIRED, "报表内容");
        // 断言：查询参数的长度只由保存设计的 VO 校验，等于 1024 通过、超过被拦截；处理类不重复校验
        String setParam1024 = "{\"a\":{\"k\":\"" + StrUtil.repeat('x', 1024 - 14) + "\"}}";
        assertEquals(1024, setParam1024.length());
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertTrue(validator.validate(saveReq(REPORT_CODE, null, setParam1024, DOC_JSON, 0)).isEmpty());
        assertFalse(validator.validate(saveReq(REPORT_CODE, null, setParam1024 + " ", DOC_JSON, 0)).isEmpty());

        // 调用，并断言异常：内容超过 mediumtext 容量（按 UTF-8 字节计）
        String hugeContent = "{\"t\":\"" + StrUtil.repeat('x', CONTENT_MAX_BYTES) + "\"}";
        assertServiceException(() -> documentService.designDocument(saveReq(hugeContent, null)), AJ_WORD_JSON_TOO_LARGE,
                CONTENT_MAX_BYTES + 8, CONTENT_MAX_BYTES);
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));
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
            assertServiceException(() -> documentService.designDocument(saveReq(content, null)), AJ_WORD_JSON_INVALID);
        }
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));
    }

    @Test
    public void testSaveWord_strictJson_savedAsIs() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);
        // 准备参数：合法 JSON，带首尾空白、换行缩进、转义、Unicode 转义、各种数值、重复键（JSON.parse 同样接受）
        String content = " \n{\n  \"id\" : \"d\\\"1\\u4e2d\",\n  \"body\":{\"dataStream\":\"a\\r\\nb\\t\\/\",\"n\":[-0.5,1e10,0,true,false,null]},"
                + "\"k\":1,\"k\":2,\"empty\":{},\"list\":[[]]\n}\n ";

        // 调用
        assertEquals(1, documentService.designDocument(saveReq(content, 0)));
        // 断言：原串逐字节保存、读回，不做格式化
        assertEquals(content, documentService.getDocumentDesign(REPORT_CODE).getContent());
    }

    @Test
    public void testSaveWord_setParam_lenientParseAndInvalidRejected() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);

        // 调用，并断言异常：查询参数不是 {数据集编码: {参数名: 值}}
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, "[1]", DOC_JSON, null)),
                AJ_WORD_SET_PARAM_INVALID, "不是 JSON 对象");
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, "{\"a\":1}", DOC_JSON, null)),
                AJ_WORD_SET_PARAM_INVALID, "数据集 a 的参数不是 JSON 对象");
        assertServiceException(() -> documentService.designDocument(saveReq(REPORT_CODE, null, "{a:", DOC_JSON, null)),
                AJ_WORD_SET_PARAM_INVALID, "不是合法的 JSON");
        // 断言
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用：宽松写法同 Excel，键可以不带引号、可以用单引号
        Integer version = documentService.designDocument(saveReq(REPORT_CODE, null, "{a:{k:'v'}}", DOC_JSON, 0));
        // 断言：保存成功，原样存储
        assertEquals(1, version);
        assertEquals("{a:{k:'v'}}", documentService.getDocumentDesign(REPORT_CODE).getSetParam());
    }

    @Test
    public void testSaveReqVO_validation() {
        // mock 数据：登记报表
        insertReport(REPORT_CODE, WORD);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        // 调用，并断言：合法请求通过；报表编号必填；报表编码必填、≤ 50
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

    /**
     * 登记 Word 报表并保存验收模板，数据集为 summary、sales（模板另引用了未登记的 other）
     */
    private void saveTemplate(String setParam) {
        insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(REPORT_CODE, codes("summary", "sales"), setParam, AjWordTestFixtures.templateJson(), 0));
    }

    /**
     * mock 数据集取数：summary 用夹具的汇总行，sales 用传入的明细行
     */
    private void mockData(List<JSONObject> salesRows) {
        when(dataSetService.getDataSetDataPage(eq("summary"), any())).thenReturn(new PageResult<>(AjWordTestFixtures.summaryRows(), 0L));
        when(dataSetService.getDataSetDataPage(eq("sales"), any())).thenReturn(new PageResult<>(salesRows, 0L));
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

    @Test
    public void testPreviewWord_manyRows_setParamMerged() {
        // mock 数据：保存的查询参数；明细 3 行
        saveTemplate("{\"sales\":{\"year\":\"2024\",\"region\":\"华东\"},\"summary\":{\"year\":\"2024\"}}");
        mockData(AjWordTestFixtures.salesRows());

        // 调用：请求只改 sales 的 year
        AjDocumentDesignRespVO preview = documentController.previewDocument(previewReq(REPORT_CODE, "{\"sales\":{\"year\":\"2025\"}}")).getData();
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
        assertEquals(AjWordTestFixtures.templateJson(), documentService.getDocumentDesign(REPORT_CODE).getContent());
    }

    @Test
    public void testPreviewWord_emptyRows_noSetParam() {
        // mock 数据：没有保存查询参数；明细没有数据
        saveTemplate(null);
        mockData(Collections.emptyList());

        // 调用
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, null));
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
        documentController.exportDocument(previewReq(REPORT_CODE, null), response);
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
        wordHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：通过接口打印
        documentController.printDocument(previewReq(REPORT_CODE, null), response);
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
        assertServiceException(() -> documentService.printDocument(previewReq("no_such_code", null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        insertReport(REPORT_CODE, WORD);
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_WORD_CONTENT_NOT_EXISTS);

        // 调用，并断言异常：找不到中文字体，同 Excel 导出 PDF
        documentService.designDocument(saveReq(REPORT_CODE, codes("summary", "sales"), null, AjWordTestFixtures.templateJson(), 0));
        mockData(AjWordTestFixtures.salesRows());
        wordHandler.setFontFinder(Collections::emptyList);
        try {
            assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_EXCEL_PDF_FONT_NOT_FOUND);
        } finally {
            wordHandler.setFontFinder(AjPdfSystemFontFinder.defaultFinder());
        }
    }

    @Test
    public void testPreviewWord_errors() {
        // 调用，并断言异常：报表不存在、不是数据报表（大屏）
        assertServiceException(() -> documentService.previewDocument(previewReq("no_such_code", null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        insertReport("screen_demo", "screen");
        assertServiceException(() -> documentService.exportDocument(previewReq("screen_demo", null)), AJ_REPORT_NOT_EXISTS);

        // 调用，并断言异常：还没保存内容
        insertReport(REPORT_CODE, WORD);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_WORD_CONTENT_NOT_EXISTS);

        // 调用，并断言异常：请求的查询参数不是对象
        documentService.designDocument(saveReq(REPORT_CODE, codes("summary", "sales"), null, AjWordTestFixtures.templateJson(), 0));
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, "[1]")), AJ_WORD_SET_PARAM_INVALID, "不是 JSON 对象");
        // 断言：都没有取数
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
    public void testPreviewExportPrint_noDesignPermission_declaredParamsOnly() {
        // mock 数据：保存验收模板；记录每次取数是否处于「只接受声明的参数」
        saveTemplate(null);
        List<Boolean> declaredOnly = new ArrayList<>();
        when(dataSetService.getDataSetDataPage(any(), any())).thenAnswer(invocation -> {
            declaredOnly.add(AjShareSecurityUtils.isDeclaredParamsOnly());
            return new PageResult<>("sales".equals(invocation.getArgument(0)) ? AjWordTestFixtures.salesRows()
                    : AjWordTestFixtures.summaryRows(), 0L);
        });
        wordHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用：有设计权限时，预览、导出、打印取数都不限制参数（summary、sales 各取一次）
        documentService.previewDocument(previewReq(REPORT_CODE, null));
        documentService.exportDocument(previewReq(REPORT_CODE, null));
        documentService.printDocument(previewReq(REPORT_CODE, null));
        assertEquals(Arrays.asList(false, false, false, false, false, false), declaredOnly);

        // 调用：没有设计权限时，预览、导出、打印取数都只接受数据集声明的参数；未登记的 other 仍不取数
        declaredOnly.clear();
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, "{\"sales\":{\"year\":\"2025\"}}"));
        documentService.exportDocument(previewReq(REPORT_CODE, null));
        documentService.printDocument(previewReq(REPORT_CODE, null));
        assertEquals(Arrays.asList(true, true, true, true, true, true), declaredOnly);
        verify(dataSetService, never()).getDataSetDataPage(eq("other"), any());
        // 断言：预览内容照常展开
        assertTrue(JSON.parseObject(preview.getContent()).getJSONObject("body").getString("dataStream").contains("张三"));
    }

    @Test
    public void testPreviewExportPrint_noDesignPermissionAndReportClosed_rejected() {
        // mock 数据：已保存的 Word 报表被关闭
        saveTemplate(null);
        updateReportRow(new AjReportDO().setStatus(CommonStatusEnum.DISABLE.getStatus()));
        mockData(AjWordTestFixtures.salesRows());

        // 调用，并断言异常：没有设计权限的登录用户看不到关闭的报表，按报表不存在拒绝，不取数
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        verifyNoInteractions(dataSetService);

        // 调用：有设计权限的人仍能预览
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        assertNotNull(documentService.previewDocument(previewReq(REPORT_CODE, null)));
    }

    @Test
    public void testPreviewExportPrint_outOfViewScope_loginRejected_shareNotAffected() {
        // mock 数据：已保存的 Word 报表，可见范围指定为只有用户 999
        saveTemplate(null);
        updateReportRow(new AjReportDO().setViewScope(AjReportViewScopeEnum.ASSIGN.getScope()).setViewUserIds(Collections.singletonList(999L)));
        wordHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());

        // 调用，并断言异常：范围外的登录用户预览、导出、打印都被拒绝，不取数；没有登录用户同样不通过
        mockLogin(101L);
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        // 断言
        SecurityContextHolder.clearContext();
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NO_ACCESS);
        verifyNoInteractions(dataSetService);

        // 调用：匿名分享（ForShare）不看可见范围，不受影响
        mockData(AjWordTestFixtures.salesRows());
        mockLogin(101L);
        assertTrue(JSON.parseObject(documentService.previewDocumentForShare(id(REPORT_CODE), WORD, null).getContent())
                .getJSONObject("body").getString("dataStream").contains("张三"));
        assertEquals("word_sales.docx", documentService.exportDocumentForShare(id(REPORT_CODE), WORD, null, null).getFileName());
        assertEquals("word_sales.pdf", documentService.printDocumentForShare(id(REPORT_CODE), WORD, null).getFileName());

        // 调用：指定的用户可以预览；管理员（租户管理员角色）也可以
        mockLogin(999L);
        assertNotNull(documentService.previewDocument(previewReq(REPORT_CODE, null)));
        mockLogin(101L);
        when(permissionApi.getEnabledUserRoleCodeList(101L)).thenReturn(Collections.singleton("tenant_admin"));
        assertNotNull(documentService.previewDocument(previewReq(REPORT_CODE, null)));
    }

    @Test
    public void testImportWord_convertedNotSaved() throws Exception {
        // mock 数据：登记报表，还没有内容
        insertReport(REPORT_CODE, WORD);

        // 调用：通过接口导入 POI 生成的 docx
        AjDocumentImportRespVO result = documentController.importDocument(WORD, new MockMultipartFile("file", "年度报告.docx",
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
        assertNull(documentService.getDocumentDesign(REPORT_CODE).getContent());
        assertEquals(0, countContentRows(REPORT_CODE));

        // 调用，并断言异常：空文件、不是 docx、压缩包里没有 Word 文档
        assertServiceException(() -> documentService.importDocument(WORD, new byte[0], null), AJ_PARAM_REQUIRED, "Word 文件");
        assertServiceException(() -> documentService.importDocument(WORD, "abc".getBytes(StandardCharsets.UTF_8), "a.docx"),
                AJ_WORD_IMPORT_FAILED, "文件不是 .docx 格式");
        // 断言
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(zip)) {
            out.putNextEntry(new ZipEntry("a.txt"));
            out.write("a".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        assertServiceException(() -> documentService.importDocument(WORD, zip.toByteArray(), "a.docx"),
                AJ_WORD_IMPORT_FAILED, "不是有效的 docx 文件，或内容无法解析");
    }

    // 详情的状态与可见范围、按编号取内容、文件转换

    @Test
    public void testGetWord_noDesignPermissionAndReportClosed_notExists() {
        // mock 数据：已关闭的 Word 报表；当前用户没有设计权限
        reportMapper.insert(AjReportDO.builder().name("销售报告").code(REPORT_CODE).type(WORD)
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
    public void testGetWord_outOfViewScope_noAccess() {
        // mock 数据：只指定用户 999 可见的 Word 报表；当前登录用户 101 不在范围内
        reportMapper.insert(AjReportDO.builder().name("销售报告").code(REPORT_CODE).type(WORD)
                .viewScope(AjReportViewScopeEnum.ASSIGN.getScope()).viewUserIds(Collections.singletonList(999L)).build());
        mockLogin(101L);

        // 调用，并断言异常：指定范围外的登录用户得到无权限；指定的用户可以读
        assertServiceException(() -> documentService.getDocumentDesign(REPORT_CODE), AJ_REPORT_NO_ACCESS);
        // 断言
        mockLogin(999L);
        assertNotNull(documentService.getDocumentDesign(REPORT_CODE));
    }

    @Test
    public void testShareWord_byReportId_recreatedReportContentNeverRead() throws Exception {
        // mock 数据：旧报表保存了模板；校验令牌时拿到的是旧报表的编号
        insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(DOC_JSON, 0));
        Long oldId = id(REPORT_CODE);
        assertNotNull(documentService.getDocumentForShare(oldId, WORD));

        // 调用：旧报表被删除，同编码、同类型重建并保存了另一份内容
        reportService.deleteReport(oldId, Collections.singletonList(WORD));
        Long newId = insertReport(REPORT_CODE, WORD).getId();
        assertNotEquals(oldId, newId);
        String newJson = "{\"id\":\"doc-new\",\"body\":{\"dataStream\":\"新报表内容\\r\\n\"}}";
        documentService.designDocument(saveReq(REPORT_CODE, codes(), "{}", newJson, 0));
        // 断言：旧编号取不到内容，按链接失效处理，不会读到同编码新报表的内容，也不取数
        assertServiceException(() -> documentService.previewDocumentForShare(oldId, WORD, null), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> documentService.exportDocumentForShare(oldId, WORD, null, null), AJ_SHARE_LINK_INVALID);
        assertServiceException(() -> documentService.printDocumentForShare(oldId, WORD, null), AJ_SHARE_LINK_INVALID);
        assertNull(documentService.getDocumentForShare(oldId, WORD));
        verifyNoInteractions(dataSetService);
        // 新编号才读得到新报表；Word 的匿名详情只有报表名称、类型，不给模板原文；类型不符的取法同样取不到
        assertEquals("{\"reportName\":\"销售报告\",\"reportType\":\"word\"}",
                JsonUtils.toJsonString(documentService.getDocumentForShare(newId, WORD)));
        assertTrue(documentService.previewDocumentForShare(newId, WORD, null).getContent().contains("新报表内容"));
        assertNull(documentService.getDocumentForShare(newId, "excel"));
    }

    @Test
    public void testPreviewWord_loginTypeMismatch_contentNotLoaded() {
        // mock 数据：编码对应的报表是大屏，已有内容；另有一张还没保存内容的 Excel 报表
        reportMapper.insert(AjReportDO.builder().name("销售大屏").code(REPORT_CODE).type("screen").content("{}").build());
        Long screenId = id(REPORT_CODE);
        Long excelId = insertReport("excel_demo", "excel").getId();

        // 调用，并断言异常：大屏不是数据报表，元数据校验就按不存在拒绝，没有按该编号去读内容，也没有取数
        assertServiceException(() -> documentService.previewDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        assertServiceException(() -> documentService.printDocument(previewReq(REPORT_CODE, null)), AJ_REPORT_NOT_EXISTS);
        // 断言
        verify(reportService, never()).getReportWithContent(eq(screenId), anyString());

        // 调用，并断言异常：请求不带类型，Excel 报表按库里的类型交给 Excel 的处理类，内容按该行的编号和类型读取；Excel 报表不支持打印
        assertServiceException(() -> documentService.previewDocument(previewReq("excel_demo", null)), AJ_EXCEL_CONTENT_NOT_EXISTS);
        assertServiceException(() -> documentService.printDocument(previewReq("excel_demo", null)), AJ_DOCUMENT_PRINT_UNSUPPORTED);
        // 断言
        verify(reportService, times(2)).getReportWithContent(excelId, "excel");
        verify(reportService, never()).getReportWithContent(eq(excelId), eq(WORD));
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testExportWord_exportTypeIndependentOfReportType() {
        // mock 数据：保存模板
        saveTemplate(null);
        mockData(AjWordTestFixtures.salesRows());
        Long id = id(REPORT_CODE);

        // 调用
        String result = documentService.exportDocument(previewReq(REPORT_CODE, null)).getFileName();
        // 断言：Word 报表只导出 docx，导出类型不传或传 word 都可以；登录、匿名分享相同
        assertEquals("word_sales.docx", result);
        assertEquals("word_sales.docx", documentService.exportDocument(previewReq(REPORT_CODE, null).setExportType("word")).getFileName());
        assertEquals("word_sales.docx", documentService.exportDocumentForShare(id, WORD, null, "word").getFileName());

        // 调用，并断言异常：导出成 xlsx、PDF 不支持，在取数之前拒绝
        clearInvocations(dataSetService);
        for (String exportType : Arrays.asList("excel", "pdf")) {
            assertServiceException(() -> documentService.exportDocument(previewReq(REPORT_CODE, null).setExportType(exportType)),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, exportType);
            assertServiceException(() -> documentService.exportDocumentForShare(id, WORD, null, exportType),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, exportType);
        }
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testPreviewWordForShare_onlyPublicFields() {
        // mock 数据：保存模板，带默认查询参数
        saveTemplate(SET_PARAM);
        mockData(AjWordTestFixtures.salesRows());

        // 调用：匿名预览
        AjDocumentDesignRespVO shared = documentService.previewDocumentForShare(id(REPORT_CODE), WORD, null);
        // 断言：只有报表名称、类型和填好数据的文档，不给编号、编码、版本号、查询参数、数据集编码
        assertEquals(new HashSet<>(Arrays.asList("reportName", "reportType", "content")),
                JSON.parseObject(JsonUtils.toJsonString(shared)).keySet());

        // 调用：登录预览
        AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：照常带报表编号、编码、版本号、查询参数、数据集编码，填好的正文与匿名预览相同
        assertTrue(JSON.parseObject(JsonUtils.toJsonString(admin)).keySet().containsAll(
                Arrays.asList("id", "reportId", "reportCode", "version", "setParam", "setCodes")));
        assertEquals(JSON.parseObject(admin.getContent()).getJSONObject("body").getString("dataStream"),
                JSON.parseObject(shared.getContent()).getJSONObject("body").getString("dataStream"));
    }

    @Test
    public void testPreviewWord_login_contentReadByIdAfterMetaChecked() {
        // mock 数据：保存模板
        insertReport(REPORT_CODE, WORD);
        documentService.designDocument(saveReq(AjWordTestFixtures.templateJson(), 0));
        mockData(AjWordTestFixtures.salesRows());
        Long id = id(REPORT_CODE);

        // 调用：登录预览
        AjDocumentDesignRespVO preview = documentService.previewDocument(previewReq(REPORT_CODE, null));
        // 断言：元数据校验之后，内容按已校验那一行的编号和类型读取
        assertEquals(id, preview.getReportId());
        verify(reportService).getReportWithContent(id, WORD);
    }

    @Test
    public void testImportWord_doesNotNeedAnyReport() throws IOException {
        // mock 数据：库里没有任何报表，也没有登录用户
        assertEquals(0L, reportMapper.selectCount());

        // 准备参数
        byte[] docx = AjWordTestFixtures.buildDocx();

        // 调用
        AjDocumentImportRespVO result = documentService.importDocument(WORD, docx, "年度报告.docx");
        // 断言：只把文件转成快照返回，不读、不校验、不写任何报表
        assertEquals("年度报告", JSON.parseObject(result.getContent()).getString("title"));
        assertEquals(0L, reportMapper.selectCount());

        // 调用，并断言异常：导入没有目标报表，要传转成哪种类型，只能是 Excel、Word、PDF
        assertServiceException(() -> documentService.importDocument("screen", docx, "年度报告.docx"),
                AJ_REPORT_TYPE_NOT_SUPPORTED, "screen");
        // 断言
        verifyNoInteractions(roleApi, permissionApi, adminUserApi);
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    /**
     * 挂上宿主的租户插件（同宿主开启多租户），验证同编码的 Word 报表按租户隔离。外层用例没有租户插件，这一组按 OVERRIDE 独立装配
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjReportServiceImpl.class, AjDocumentController.class,
            AjDocumentWordTest.TenantPluginConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjDocumentServiceImpl documentService;
        @Resource
        private AjDocumentController documentController;
        @Resource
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
            when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        }

        @AfterEach
        public void tearDown() {
            TenantContextHolder.clear();
        }

        private AjDocumentDesignReqVO saveReq(AjReportDO report, String content, Integer version) {
            AjDocumentDesignReqVO reqVO = new AjDocumentDesignReqVO();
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
            AjReportDO shared = insertTenantReport(TENANT_ID, "shared_code", "excel");
            AjReportDO otherShared = insertTenantReport(OTHER_TENANT_ID, "shared_code", WORD);
            String otherJson = "{\"id\":\"doc-other\"}";
            TenantUtils.execute(TENANT_ID, () -> documentService.designDocument(saveReq(report, DOC_JSON, 0)));
            TenantUtils.execute(OTHER_TENANT_ID, () -> documentService.designDocument(saveReq(otherReport, otherJson, 0)));
            assertEquals(2, new JdbcTemplate(dataSource).queryForObject("select count(*) from \"report_aj_report\""
                    + " where \"code\" = ? and \"deleted\" = ? and \"content\" is not null", Integer.class, REPORT_CODE, false));

            // 调用：本租户更新
            TenantContextHolder.setTenantId(TENANT_ID);
            Integer updatedVersion = documentService.designDocument(saveReq(report, "{\"id\":\"A\"}", 1));
            // 断言：只改本租户的行，另一租户的内容、版本号不变
            assertEquals(2, updatedVersion);
            assertEquals("{\"id\":\"A\"}", documentController.getDocumentDesign(REPORT_CODE).getData().getContent());
            AjDocumentDesignRespVO other = TenantUtils.execute(OTHER_TENANT_ID, () -> documentController.getDocumentDesign(REPORT_CODE).getData());
            assertEquals(otherJson, other.getContent());
            assertEquals(1, other.getVersion());

            // 调用，并断言异常：本租户用另一租户的报表保存，报表编号与本租户里同编码的 Excel 报表对不上，拒绝
            assertServiceException(() -> documentService.designDocument(saveReq(otherShared, DOC_JSON, null)),
                    AJ_REPORT_NOT_EXISTS);
            // 断言：读取到的是本租户的 Excel 报表（按库里的类型返回），不是另一租户的 Word 报表
            AjDocumentDesignRespVO sharedDesign = documentController.getDocumentDesign("shared_code").getData();
            assertEquals(shared.getId(), sharedDesign.getReportId());
            assertEquals("excel", sharedDesign.getReportType());

            // 调用：另一租户删除自己的报表（内容同行）
            TenantUtils.execute(OTHER_TENANT_ID, () -> reportService.deleteReport(otherReport.getId(), Collections.singletonList(WORD)));
            // 断言：本租户的内容仍在
            assertNull(TenantUtils.execute(OTHER_TENANT_ID, () -> documentService.getDocumentDesign(REPORT_CODE)));
            assertEquals(2, documentService.getDocumentDesign(REPORT_CODE).getVersion());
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
     * 绑定 AjReportProperties：{@link ShareTest} 按 @TestPropertySource 设置分享令牌密钥；其余分组用默认值（打印的字体路径为空，探测系统字体）
     */
    @TestConfiguration
    @EnableConfigurationProperties(AjReportProperties.class)
    static class SharePropertiesConfig {
    }

    /**
     * 匿名 Word 分享的跨层用例：{@link AjShareAccessController} → {@link AjShareAccessServiceImpl}（令牌）→ {@link AjDocumentServiceImpl}（填数、导出）。
     * 分享按 {@link AjShareServiceImpl} 正常创建（要求 Word 的分享权限），访问者按分享码换令牌；数据集服务用 Mock，记录取数时是否处于匿名分享
     * （匿名分享只接受数据集声明的参数，见 AjDataSetServiceImpl#filterShareContext，由 AjDocumentExcelTest.ShareChainIntegrationTest 覆盖真实取数）。
     * 跨租户的拒绝见 AjShareAccessServiceImplTest.TenantTest#testValidateAccess_wordShare_otherTenantRejected
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjShareAccessController.class, AjShareAccessServiceImpl.class, AjShareServiceImpl.class, AjReportServiceImpl.class,
            AjShareVerifyRedisDAO.class, AjDocumentServiceImpl.class, AjDocumentExcelHandler.class, AjDocumentWordHandler.class, AjDocumentPdfHandler.class, AjDocumentWordTest.SharePropertiesConfig.class})
    @TestPropertySource(properties = {
            "yudao.report.ajreport.share.token-secret=unit-test-secret-unit-test-secret-0123456789"})
    class ShareTest extends BaseDbUnitTest {

        @Resource
        private AjShareAccessController controller;
        @Resource
        private AjShareServiceImpl shareService;
        @Resource
        private AjDocumentWordHandler wordHandler;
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
        public void setUp() {
            lenient().when(stringRedisTemplate.opsForValue()).thenReturn(mock(ValueOperations.class));
            when(securityFrameworkService.hasPermission(AJ_DOCUMENT_SHARE)).thenReturn(true);
            when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true); // 后台预览有设计权限，与匿名分享对比
            when(dataSetService.getDataSetDataPage(any(), any())).thenAnswer(invocation -> {
                shareExecutions.add(AjShareSecurityUtils.isShareExecution());
                String setCode = invocation.getArgument(0);
                return new PageResult<>("sales".equals(setCode) ? AjWordTestFixtures.salesRows() : AjWordTestFixtures.summaryRows(), 0L);
            });
            // 报表与模板：同外层用例
            AjReportDO report = AjReportDO.builder().name("销售报告").code(REPORT_CODE).groupName("演示").type(WORD).build();
            report.setStatus(0);
            reportMapper.insert(report);
            AjDocumentDesignReqVO saveReqVO = new AjDocumentDesignReqVO();
            saveReqVO.setReportId(report.getId());
            saveReqVO.setReportCode(REPORT_CODE);
            saveReqVO.setSetCodes(codes("summary", "sales"));
            saveReqVO.setSetParam(SET_PARAM);
            saveReqVO.setContent(AjWordTestFixtures.templateJson());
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
            // 准备参数：正常创建分享、换取访问令牌
            String token = createShareAndVerify();

            // 调用：匿名详情
            AjShareDocumentRespVO detail = controller.getDocument(token).getData();
            // 断言：只有报表名称、类型，不返回模板原文、查询参数
            assertEquals("{\"reportName\":\"销售报告\",\"reportType\":\"word\"}", JsonUtils.toJsonString(detail));

            // 调用：匿名预览与后台预览，同一查询参数
            String setParam = "{\"sales\":{\"year\":\"2025\"}}";
            AjShareDocumentRespVO shared = controller.previewDocument(token, shareReq(setParam)).getData();
            AjDocumentDesignRespVO admin = documentService.previewDocument(previewReq(REPORT_CODE, setParam));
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

            // 调用：匿名导出
            MockHttpServletResponse response = new MockHttpServletResponse();
            controller.exportDocument(token, null, response);
            // 断言：docx 里是同样的数据
            assertTrue(response.getHeader("Content-Disposition").contains("word_sales.docx"));
            try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                assertEquals("李四", document.getTables().get(0).getRow(2).getCell(1).getText());
            }
        }

        @Test
        public void testShare_print_pdfInlineSameDataAsExport() throws Exception {
            // 准备参数：正常创建分享、换取访问令牌；系统中文字体
            String token = createShareAndVerify();
            wordHandler.setFontFinder(AjWordTestFixtures.requireSystemFont());
            MockHttpServletResponse response = new MockHttpServletResponse();

            // 调用：匿名打印
            controller.printDocument(token, shareReq("{\"sales\":{\"year\":\"2025\"}}"), response);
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
        public void testShare_exportTypeIndependentOfReportType() throws Exception {
            // 准备参数：正常创建分享、换取访问令牌
            String token = createShareAndVerify();

            // 调用：匿名导出带导出类型 word
            MockHttpServletResponse response = new MockHttpServletResponse();
            controller.exportDocument(token, shareReq(null).setExportType("word"), response);
            // 断言：照常导出 docx
            assertTrue(response.getHeader("Content-Disposition").contains("word_sales.docx"));

            // 调用，并断言异常：Word 报表不能导出成 xlsx、PDF，不取数、不写文件
            clearInvocations(dataSetService);
            MockHttpServletResponse rejected = new MockHttpServletResponse();
            assertServiceException(() -> controller.exportDocument(token, shareReq(null).setExportType("excel"), rejected),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, "excel");
            assertServiceException(() -> controller.exportDocument(token, shareReq(null).setExportType("pdf"), rejected),
                    AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED, "pdf");
            // 断言
            verifyNoInteractions(dataSetService);
            assertEquals(0, rejected.getContentAsByteArray().length);
        }

        @Test
        public void testShare_closedExpiredCrossTypeRejected() {
            // 准备参数：Word 分享的令牌；另有 Excel 报表（还没保存内容）、大屏的分享与令牌
            String token = createShareAndVerify();
            AjReportDO screen = AjReportDO.builder().name("大屏").code("screen").groupName("演示").type("screen").build();
            screen.setStatus(0);
            reportMapper.insert(screen);
            shareMapper.insert(new AjShareDO().setCode("share_screen").setValidDays(7).setExpireTime(LocalDateTime.now().plusDays(1))
                    .setTokenSeed("seed-screen").setUrl("/report/aj/share-link/share_screen").setReportCode("screen")
                    .setReportType("screen").setReportName("大屏"));
            AjShareVerifyReqVO screenVerifyReqVO = new AjShareVerifyReqVO();
            screenVerifyReqVO.setCode("share_screen");
            String screenToken = controller.verify(screenVerifyReqVO).getData().getAccessToken();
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

            // 调用，并断言异常：跨功能域，大屏令牌访问数据报表接口、Word 令牌访问大屏和打印模板接口
            assertServiceException(() -> controller.getDocument(screenToken), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.previewDocument(screenToken, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportDocument(screenToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.printDocument(screenToken, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.getDashboard(token), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.getPrint(token), AJ_SHARE_LINK_INVALID);

            // 调用：数据报表的匿名接口不分类型，Excel 令牌按令牌自己那张报表的类型处理（还没保存内容）
            AjShareDocumentRespVO excelDocument = controller.getDocument(excelToken).getData();
            // 断言：读不到 Word 报表
            assertNull(excelDocument);

            // 调用，并断言异常：Excel 令牌预览没有内容；Excel 不支持打印
            assertServiceException(() -> controller.previewDocument(excelToken, null), AJ_EXCEL_CONTENT_NOT_EXISTS);
            assertServiceException(() -> controller.printDocument(excelToken, null, response), AJ_DOCUMENT_PRINT_UNSUPPORTED);
            // 断言
            verifyNoInteractions(dataSetService);

            // mock 数据：分享过期
            AjShareDO share = shareMapper.selectList().stream().filter(o -> REPORT_CODE.equals(o.getReportCode())).findFirst().get();
            shareMapper.updateById(new AjShareDO().setId(share.getId()).setExpireTime(LocalDateTime.now().minusSeconds(1)));

            // 调用，并断言异常
            assertServiceException(() -> controller.previewDocument(token, null), AJ_SHARE_LINK_INVALID);

            // mock 数据：恢复有效期
            shareMapper.updateById(new AjShareDO().setId(share.getId()).setExpireTime(LocalDateTime.now().plusDays(1)));

            // 调用
            AjShareDocumentRespVO restored = controller.getDocument(token).getData();
            // 断言：可以访问
            assertNotNull(restored);

            // 调用，并断言异常：关闭（删除）分享后拒绝
            shareService.deleteShare(share.getId());
            assertServiceException(() -> controller.previewDocument(token, null), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.exportDocument(token, null, response), AJ_SHARE_LINK_INVALID);
            assertServiceException(() -> controller.printDocument(token, null, response), AJ_SHARE_LINK_INVALID);
            // 断言：被拒绝的请求都没有取数、没有写文件
            verifyNoInteractions(dataSetService);
            assertEquals(0, response.getContentAsByteArray().length);
        }

    }

}
