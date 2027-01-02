package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ZipUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerColumnRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRecyclePageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRecycleRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerWordExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalDeptSimpleRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalUserSimpleRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDraftSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLocaleTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestionTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerFilterReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyCollectStateRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyQuestionUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.buildDictData;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyAnswerQueryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyAnswerQueryServiceImpl.class, SurveyAnswerDraftRedisDAO.class, SurveyIpLimitRedisDAO.class,
        SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // 基类未引入，连表查询按返回类型映射时需要
@MockitoBean(types = {SurveyOptionQuotaService.class,
        SurveyHttpOptionRedisDAO.class})
public class SurveyAnswerQueryServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID = 1L;
    private static final String URL_PREFIX = "http://127.0.0.1:48080/admin-api/infra/file/4/get/20260110/";

    @MockitoSpyBean
    private SurveyAnswerQueryServiceImpl answerQueryService;

    @Resource
    private SurveyOptionSourceServiceImpl optionSourceService;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;
    @Resource
    private SurveyIpLimitRedisDAO ipLimitRedisDAO;
    @Resource
    private SurveyProperties surveyProperties;

    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyStatisticsService statisticsService;
    @MockitoBean
    private SurveyRespondentService respondentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private SurveyOcrService ocrService;

    /**
     * 导出的文件，用例结束后删除
     */
    private File exportFile;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        mockAnonymous(false);
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema(invocation.getArgument(1)));
        when(versionService.getSchemaList(eq(SURVEY_ID))).thenReturn(
                Arrays.asList(buildSchema(VERSION), buildSchema(OLD_VERSION)));
        when(versionService.getMergedQuestionMap(eq(SURVEY_ID))).thenReturn(
                SurveyQuestionUtils.mergeQuestionMap(buildVersions(false), SurveyAnswerTestData::buildSchema));
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenReturn(SurveyDO.builder().id(SURVEY_ID).title("员工/调研").build());
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.singletonMap(100L,
                new AdminUserRespDTO().setId(100L).setNickname("芋艿")));
        when(deptApi.getDeptMap(any())).thenReturn(Collections.singletonMap(10L,
                new DeptRespDTO().setId(10L).setName("研发部")));
    }

    @AfterEach
    public void tearDown() {
        FileUtil.del(exportFile);
        // 还原导出上限，避免影响共用 Spring 上下文的用例
        SurveyProperties properties = new SurveyProperties();
        surveyProperties.setMaxExportAnswerCount(properties.getMaxExportAnswerCount());
        surveyProperties.setMaxExportAttachmentCount(properties.getMaxExportAttachmentCount());
        surveyProperties.setMaxExportAttachmentTotalMb(properties.getMaxExportAttachmentTotalMb());
        TenantContextHolder.clear();
    }

    @Test
    public void testGetAnswerPage_success() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_3", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("x"))
                .setUserIp("120.202.4.50").setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"));
        insertAnswer(buildAnswer(VERSION).setSurveyId(2048L)); // 其它问卷
        insertAnswer(buildAnswer(VERSION).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // 准备参数
        SurveyAnswerPageReqVO reqVO = buildPageReqVO(null).setStatus(SurveyAnswerStatusEnum.VALID.getStatus());

        // 调用
        PageResult<SurveyAnswerRespVO> page = answerQueryService.getAnswerPage(reqVO, USER_ID);
        // 断言
        assertEquals(2L, page.getTotal());
        assertEquals(Arrays.asList(second.getId(), first.getId()),
                convertList(page.getList(), SurveyAnswerRespVO::getId));
        SurveyAnswerRespVO respVO = page.getList().get(1);
        assertEquals("芋艿", respVO.getUserName());
        assertEquals("研发部", respVO.getDeptName());
        assertEquals(2, respVO.getVersion());
        assertEquals("优秀", respVO.getLevelName());
        assertEquals(9, ((Number) respVO.getAnswers().get("q_3")).intValue());
        assertEquals("127.0.0.1", respVO.getUserIp());
        assertFalse(respVO.getAnonymous());
        // 断言：由 IP 与浏览器标识解析的信息
        assertEquals("内网IP", respVO.getIpRegion());
        assertEquals("其他", respVO.getOs());
        assertEquals("其他", respVO.getBrowser());
        assertEquals("湖北省 襄阳市", page.getList().get(0).getIpRegion());
        assertEquals("Windows", page.getList().get(0).getOs());
        assertEquals("Chrome", page.getList().get(0).getBrowser());
    }

    @Test
    public void testGetAnswerPage_respondentName() throws IOException {
        // mock 数据：外部填报对象的实名、匿名答卷
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION).setUserId(null).setDeptId(null).setRespondentId(10L));
        SurveyAnswerDO anonymousAnswer = insertAnswer(buildAnswer(VERSION).setUserId(null).setDeptId(null)
                .setRespondentId(11L).setAnonymous(true));
        // mock 方法
        when(respondentService.getRespondentDisplayNameMap(eq(Collections.singleton(10L)))).thenReturn(Collections.singletonMap(10L, "张三"));

        // 调用
        List<SurveyAnswerRespVO> list = answerQueryService.getAnswerPage(buildPageReqVO(null), USER_ID).getList();
        // 断言：实名答卷展示对象名称；匿名答卷不查询也不展示
        assertEquals("张三", CollUtil.findOne(list, item -> item.getId().equals(answer.getId())).getUserName());
        assertAnonymous(CollUtil.findOne(list, item -> item.getId().equals(anonymousAnswer.getId())));

        // 调用，并断言：详情
        assertEquals("张三", answerQueryService.getAnswer(answer.getId(), USER_ID).getUserName());

        // 调用，并断言：导出
        SurveyAnswerExportReqVO exportReqVO = buildExportReqVO(false).setColumns(Collections.singletonList("$user"))
                .setIds(Collections.singletonList(answer.getId()));
        try (Workbook workbook = exportExcel(exportReqVO)) {
            assertEquals(Collections.singletonList(Collections.singletonList("张三")), getRows(workbook));
        }
    }

    @Test
    public void testGetAnswerRecyclePage_success() {
        // mock 数据：3 份在回收站，其中 2 份的删除时间相同
        SurveyAnswerDO first = insertRecycledAnswer(buildAnswer(VERSION), SUBMIT_TIME.plusDays(1));
        SurveyAnswerDO second = insertRecycledAnswer(buildAnswer(VERSION).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()),
                SUBMIT_TIME.plusDays(1));
        SurveyAnswerDO third = insertRecycledAnswer(buildAnswer(VERSION).setEndTime(SUBMIT_TIME.minusDays(5)),
                SUBMIT_TIME.plusDays(2));
        insertAnswer(buildAnswer(VERSION)); // 未删除
        insertRecycledAnswer(buildAnswer(VERSION).setSurveyId(2048L), SUBMIT_TIME); // 其它问卷
        TenantUtils.execute(OTHER_TENANT_ID, () -> { // 其它租户
            insertRecycledAnswer(buildAnswer(VERSION), SUBMIT_TIME);
        });

        // 调用，并断言：按删除时间倒序，相同时按编号倒序
        PageResult<SurveyAnswerRecycleRespVO> page = answerQueryService.getAnswerRecyclePage(buildRecyclePageReqVO(), USER_ID);
        assertEquals(3L, page.getTotal());
        assertEquals(Arrays.asList(third.getId(), second.getId(), first.getId()),
                convertList(page.getList(), SurveyAnswerRecycleRespVO::getId));
        assertEquals(SUBMIT_TIME.plusDays(2), page.getList().get(0).getDeleteTime());
        assertEquals("芋艿", page.getList().get(2).getUserName());
        assertEquals("一般", page.getList().get(2).getLevelName());
        verify(permissionService).validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID));

        // 调用，并断言：分页
        SurveyAnswerRecyclePageReqVO pageReqVO = buildRecyclePageReqVO();
        pageReqVO.setPageNo(2);
        pageReqVO.setPageSize(2);
        page = answerQueryService.getAnswerRecyclePage(pageReqVO, USER_ID);
        assertEquals(3L, page.getTotal());
        assertEquals(Collections.singletonList(first.getId()), convertList(page.getList(), SurveyAnswerRecycleRespVO::getId));

        // 调用，并断言：按状态、提交时间筛选
        page = answerQueryService.getAnswerRecyclePage(buildRecyclePageReqVO()
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()), USER_ID);
        assertEquals(Collections.singletonList(second.getId()), convertList(page.getList(), SurveyAnswerRecycleRespVO::getId));
        page = answerQueryService.getAnswerRecyclePage(buildRecyclePageReqVO().setEndTime(
                new LocalDateTime[]{SUBMIT_TIME.minusDays(6), SUBMIT_TIME.minusDays(4)}), USER_ID);
        assertEquals(Collections.singletonList(third.getId()), convertList(page.getList(), SurveyAnswerRecycleRespVO::getId));
    }

    @Test
    public void testGetAnswerRecyclePage_anonymous() {
        // mock 数据
        mockAnonymous(true);
        insertRecycledAnswer(buildAnswer(VERSION).setAnonymous(true), SUBMIT_TIME);

        // 调用：时间按天取整，不能借精确时间定位填写人
        PageResult<SurveyAnswerRecycleRespVO> page = answerQueryService.getAnswerRecyclePage(buildRecyclePageReqVO()
                .setEndTime(new LocalDateTime[]{SUBMIT_TIME.plusHours(1), SUBMIT_TIME.plusHours(2)}), USER_ID);
        // 断言
        assertEquals(1L, page.getTotal());
        assertAnonymous(page.getList().get(0));
    }

    @Test
    public void testGetAnsweredRespondentIds() {
        // mock 数据：有效、作废与回收站中的答卷，以及其它问卷的答卷
        insertAnswer(buildAnswer(VERSION).setRespondentId(1L));
        insertAnswer(buildAnswer(VERSION).setRespondentId(2L).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        insertRecycledAnswer(buildAnswer(VERSION).setRespondentId(3L), SUBMIT_TIME);
        insertAnswer(buildAnswer(VERSION).setRespondentId(4L).setSurveyId(2048L));

        // 调用，并断言：作废与回收站中的答卷还可以恢复，同样算作已引用
        assertEquals(new HashSet<>(Arrays.asList(1L, 2L, 3L)),
                answerQueryService.getAnsweredRespondentIds(SURVEY_ID, Arrays.asList(1L, 2L, 3L, 4L, 5L)));
    }

    @Test
    public void testGetAnswerRecyclePage_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.getAnswerRecyclePage(buildRecyclePageReqVO(), USER_ID),
                SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetAnswerPage_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.getAnswerPage(buildPageReqVO(null), USER_ID),
                SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetAnswerPage_filters() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_2", choice("p", "q"),
                "q_3", 10, "q_4", "100%满意", "q_5", map("r1", 5, "r2", 1), "q_12", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("f"), "q_2", choice("q"),
                "q_3", 2, "q_4", "100分满意", "q_5", map("r1", 1, "r2", 5), "q_12", 10));

        // 调用，并断言：选择题按 Key 相等
        assertFilter(filter("q_1", "eq", "m"), first);
        assertFilter(filter("q_2", "eq", "q"), second, first);

        // 调用，并断言：% 只是普通字符
        assertFilter(filter("q_4", "like", "100%"), first);
        assertFilter(filter("q_4", "like", "满意"), second, first);

        // 调用，并断言：数字按大小而不是字符串比较
        assertFilter(filter("q_12", "gte", "10"), second);
        assertFilter(filter("q_12", "lte", "9.5"), first);

        // 调用，并断言：矩阵按行
        assertFilter("{\"questionKey\":\"q_5\",\"rowKey\":\"r2\",\"operator\":\"gte\",\"value\":\"4\"}", second);

        // 调用，并断言：多个条件取交集
        assertFilter(filter("q_2", "eq", "q") + "," + filter("q_3", "gte", "9"), first);
        assertFilter(filter("q_1", "eq", "f") + "," + filter("q_3", "gte", "9"));

        // 调用，并断言：系统键
        assertFilter(filter("$channel", "eq", "default"), second, first);
    }

    @Test
    public void testGetAnswerPage_filterOperators() {
        // mock 数据：最后一份没有作答
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_2", choice("p", "q"),
                "q_4", "服务很好", "q_9", map("start", "2026-01-10", "end", "2026-01-12"), "q_12", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("f"), "q_2", choice("q"),
                "q_4", "价格偏高", "q_9", map("start", "2026-02-01", "end", "2026-02-03"), "q_12", 30));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION));

        // 调用，并断言：不等于、不包含，未作答也满足；多选题须没有选中该项
        assertFilter(filter("q_1", "ne", "m"), third, second);
        assertFilter(filter("q_2", "ne", "p"), third, second);
        assertFilter(filter("q_2", "ne", "q"), third);
        assertFilter(filter("q_12", "ne", "9.0"), third, second);
        assertFilter(filter("q_4", "not_like", "服务"), third, second);

        // 调用，并断言：为空、不为空，不需要比较值
        assertFilter(filter("q_1", "is_null", null), third);
        assertFilter(filter("q_1", "not_null", null), second, first);
        assertFilter(filter("q_12", "is_null", ""), third);
        assertFilter(filter("q_4", "not_null", "忽略"), second, first);

        // 调用，并断言：数字按大小比较，不含边界
        assertFilter(filter("q_12", "gt", "9"), second);
        assertFilter(filter("q_12", "lt", "30"), first);

        // 调用，并断言：区间含两端
        assertFilter(rangeFilter("q_12", null, "9", "30"), second, first);
        assertFilter(rangeFilter("q_12", null, "9.5", "30"), second);
        assertFilter(rangeFilter("q_9", "start", "2026-01-10", "2026-01-31"), first);
        assertFilter(rangeFilter("q_9", "end", "2026-01-12", "2026-02-03"), second, first);
    }

    @Test
    public void testGetAnswerPage_filterLogic() throws IOException {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_4", "服务很好", "q_12", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("f"), "q_12", 30));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION, "q_1", choice("f"), "q_12", 20));
        SurveyAnswerDO fourth = insertAnswer(buildAnswer(VERSION));
        String filters = "[" + filter("q_4", "like", "服务") + "," + filter("q_12", "gt", "20") + "]";
        String or = SurveyAnswerFilterLogicEnum.OR.getLogic();

        // 调用，并断言：默认须满足全部条件
        assertFilterLogic(filters, null);
        assertFilterLogic(filters, SurveyAnswerFilterLogicEnum.AND.getLogic());

        // 调用，并断言：满足任一条件，不会被数据库初筛漏掉
        assertFilterLogic(filters, or, second, first);
        assertFilterLogic("[" + filter("q_4", "like", "服务") + "," + filter("q_12", "is_null", null) + "]", or,
                fourth, first);
        assertFilterLogic("[" + filter("$duration", "gt", "9999") + "," + filter("q_12", "eq", "20") + "]", or, third);

        // 调用，并断言：按相同条件导出
        SurveyAnswerExportReqVO exportReqVO = buildExportReqVO(false).setColumns(Collections.singletonList("$id"));
        exportReqVO.setFilters(filters).setFilterLogic(or);
        try (Workbook workbook = exportExcel(exportReqVO)) {
            assertEquals(Arrays.asList(String.valueOf(second.getId()), String.valueOf(first.getId())),
                    convertList(getRows(workbook), row -> row.get(0)));
        }
    }

    private void assertFilterLogic(String filters, String filterLogic, SurveyAnswerDO... expected) {
        PageResult<SurveyAnswerRespVO> page = answerQueryService.getAnswerPage(
                buildPageReqVO(filters).setFilterLogic(filterLogic), USER_ID);
        assertEquals(convertList(Arrays.asList(expected), SurveyAnswerDO::getId),
                convertList(page.getList(), SurveyAnswerRespVO::getId), filters);
        assertEquals((long) expected.length, page.getTotal(), filters);
    }

    @Test
    public void testGetAnswerPage_filterPage() {
        // mock 数据：跨 2 个读取批次，偶数份选「男」
        List<SurveyAnswerDO> answers = new ArrayList<>();
        for (int i = 0; i < SurveyAnswerMapper.BATCH_SIZE + 5; i++) {
            answers.add(buildAnswer(VERSION, "q_1", choice(i % 2 == 0 ? "m" : "f")));
        }
        answerMapper.insertBatch(answers);
        List<Long> expectedIds = new ArrayList<>();
        for (int i = answers.size() - 1; i >= 0; i--) {
            if (i % 2 == 0) {
                expectedIds.add(answers.get(i).getId());
            }
        }
        // 准备参数：最后一页
        SurveyAnswerPageReqVO reqVO = buildPageReqVO("[" + filter("q_1", "eq", "m") + "]");
        reqVO.setPageNo(26).setPageSize(10);

        // 调用
        PageResult<SurveyAnswerRespVO> page = answerQueryService.getAnswerPage(reqVO, USER_ID);
        // 断言：先筛选再分页，总数为筛选后的数量
        assertEquals((long) expectedIds.size(), page.getTotal());
        assertEquals(expectedIds.subList(250, expectedIds.size()),
                convertList(page.getList(), SurveyAnswerRespVO::getId));

        // 调用，并断言：导出使用相同的筛选与顺序
        assertEquals(expectedIds, answerQueryService.getAnswerIdList(reqVO));
    }

    @Test
    public void testGetAnswerPage_filterSpecialValue() {
        // mock 数据：答案包含 JSON 转义字符与 SQL 通配符
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_4", "a\"b\\c[d]_%"));
        insertAnswer(buildAnswer(VERSION, "q_4", "abcd"));

        // 调用，并断言：数据库初筛不会漏掉答卷
        for (String value : Arrays.asList("a\"b", "b\\c", "[d]", "_%")) {
            assertFilter(filter("q_4", "like", value), first);
        }
        assertFilter(filter("q_4", "eq", "a\"b\\c[d]_%"), first);
    }

    @Test
    public void testGetAnswerPage_filterSystemKey() {
        // mock 数据：q_1 选「男」时得分更高
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setDuration(30).setDeptId(10L));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setDuration(60).setDeptId(11L)
                .setChannelCode("wechat"));

        // 调用，并断言：时长、部门、渠道
        assertFilter(filter("$duration", "gte", "45"), second);
        assertFilter(filter("$duration", "lte", "45"), first);
        assertFilter(filter("$duration", "eq", "60"), second);
        assertFilter(filter("$dept", "eq", "10"), first);
        assertFilter(filter("$channel", "eq", "wechat"), second);
        assertFilter(filter("$device", "eq", "9"));

        // 调用，并断言：扩展的操作符
        assertFilter(filter("$duration", "gt", "30"), second);
        assertFilter(filter("$duration", "lt", "60"), first);
        assertFilter(filter("$duration", "ne", "60"), first);
        assertFilter(rangeFilter("$duration", null, "30", "60"), second, first);
        assertFilter(filter("$duration", "not_null", null), second, first);
        assertFilter(filter("$dept", "ne", "10"), second);
        assertFilter(filter("$dept", "is_null", null));
        assertFilter(filter("$channel", "ne", "wechat"), first);
        assertFilter(filter("$channel", "not_null", null), second, first);
        assertFilter(rangeFilter("$total", "score", "10", "10"), second, first);
        assertFilter(filter("$total", "not_null", null), second, first);
    }

    @Test
    public void testSelectBatchList_filters() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_4", "服务很好").setDuration(30));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_4", "价格偏高").setDuration(60));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setDuration(90));

        // 调用，并断言：由数据库排除不可能符合的答卷，而不是全部读入内存
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("q_4").setOperator("like").setValue("服务"), first);
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("q_4").setOperator("eq").setValue("价格偏高"), second);
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("$duration").setOperator("eq").setValue("60")
                .setNumberValue(new BigDecimal("60")), second);
        // 数值题只能确定答卷答过该题
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("q_4").setOperator("gte").setValue("1")
                .setNumberValue(BigDecimal.ONE), second, first);
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("q_4").setOperator("not_null"), second, first);
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("$duration").setOperator("between")
                .setValue("60").setNumberValue(new BigDecimal("60"))
                .setValue2("90").setNumberValue2(new BigDecimal("90")), third, second);

        // 调用，并断言：未作答也满足的条件不初筛
        for (String operator : Arrays.asList("ne", "not_like", "is_null")) {
            assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("q_4").setOperator(operator).setValue("服务"),
                    third, second, first);
        }
        assertSelected(new SurveyAnswerFilterReqBO().setQuestionKey("$duration").setOperator("ne").setValue("60")
                .setNumberValue(new BigDecimal("60")), third, second, first);
    }

    private void assertSelected(SurveyAnswerFilterReqBO filter, SurveyAnswerDO... expected) {
        SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(SURVEY_ID)
                .setFilters(Collections.singletonList(filter));
        assertEquals(convertList(Arrays.asList(expected), SurveyAnswerDO::getId),
                convertList(answerMapper.selectBatchList(query, true, null, 10), SurveyAnswerDO::getId));
    }

    @Test
    public void testGetAnswerPage_filterOnlyValid() {
        // mock 数据：作废的答卷不参与按题筛选
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        String filters = "[" + filter("q_1", "eq", "m") + "]";

        // 调用，并断言
        assertEquals(0L, answerQueryService.getAnswerPage(buildPageReqVO(filters), USER_ID).getTotal());
        assertEquals(0L, answerQueryService.getAnswerPage(buildPageReqVO(filters)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()), USER_ID).getTotal());
    }

    @Test
    public void testGetAnswerPage_filterInvalid() {
        // 调用，并断言异常
        assertFilterInvalid("[" + filter("q_1", "<>", "m") + "]");
        assertFilterInvalid("[" + filter("q_1", "gte", "m") + "]");
        assertFilterInvalid("[" + filter("q_99", "eq", "m") + "]");
        assertFilterInvalid("[" + filter("q_1", "eq", "") + "]");
        assertFilterInvalid("[" + filter("q_3", "gte", "abc") + "]");
        assertFilterInvalid("not json");

        // 调用，并断言异常：题型不支持的操作符
        assertFilterInvalid("[" + filter("q_1", "not_like", "m") + "]");
        assertFilterInvalid("[" + rangeFilter("q_4", null, "a", "b") + "]");

        // 调用，并断言异常：区间缺少一端、不是合法的数字或日期、起止倒置
        assertFilterInvalid("[" + filter("q_12", "between", "1") + "]");
        assertFilterInvalid("[" + rangeFilter("q_12", null, "", "1") + "]");
        assertFilterInvalid("[" + rangeFilter("q_12", null, "1", "abc") + "]");
        assertFilterInvalid("[" + rangeFilter("q_12", null, "10", "9") + "]");
        assertFilterInvalid("[" + rangeFilter("q_9", "start", "2026-01-10", "2026-02-30") + "]");
        assertFilterInvalid("[" + rangeFilter("q_9", "start", "2026-01-11", "2026-01-10") + "]");
    }

    @Test
    public void testGetAnswerPage_filterTenantIsolation() {
        // mock 数据：两个租户的答卷使用相同的问卷编号
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        SurveyAnswerDO otherAnswer = TenantUtils.execute(OTHER_TENANT_ID, () ->
                insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))));

        // 调用，并断言：只返回当前租户的答卷
        assertFilter(filter("q_1", "eq", "m"), answer);
        TenantUtils.execute(OTHER_TENANT_ID, () -> assertFilter(filter("q_1", "eq", "m"), otherAnswer));
    }

    @Test
    public void testGetAnswerPage_auditAndCheckIn() {
        // mock 数据：待审核且未核销、通过且已核销、没有审核与核销码
        SurveyAnswerDO pending = insertAnswer(buildAnswer(VERSION).setCheckInCode("CK22222222")
                .setAuditStatus(SurveyAnswerAuditStatusEnum.PENDING.getStatus()).setSwitchScreenCount(2));
        SurveyAnswerDO approved = insertAnswer(buildAnswer(VERSION).setCheckInCode("CK33333333").setCheckInTime(SUBMIT_TIME)
                .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()));
        SurveyAnswerDO normal = insertAnswer(buildAnswer(VERSION));

        // 调用，并断言：按审核状态、核销状态、核销码筛选
        assertAnswerPage(buildPageReqVO(null).setAuditStatus(SurveyAnswerAuditStatusEnum.PENDING.getStatus()), pending);
        assertAnswerPage(buildPageReqVO(null).setCheckedIn(true), approved);
        assertAnswerPage(buildPageReqVO(null).setCheckedIn(false), normal, pending);
        assertAnswerPage(buildPageReqVO(null).setCheckInCode(" ck22222222 "), pending);
        assertAnswerPage(buildPageReqVO(null).setCheckInCode(" "), normal, approved, pending);

        // 调用，并断言：返回审核状态、切屏次数与核销信息
        SurveyAnswerRespVO respVO = answerQueryService.getAnswerPage(
                buildPageReqVO(null).setCheckInCode("CK22222222"), USER_ID).getList().get(0);
        assertEquals(SurveyAnswerAuditStatusEnum.PENDING.getStatus(), respVO.getAuditStatus());
        assertEquals(2, respVO.getSwitchScreenCount());
        assertEquals("CK22222222", respVO.getCheckInCode());
        assertNull(respVO.getCheckInTime());
    }

    private void assertAnswerPage(SurveyAnswerPageReqVO reqVO, SurveyAnswerDO... expected) {
        assertEquals(convertList(Arrays.asList(expected), SurveyAnswerDO::getId), convertList(
                answerQueryService.getAnswerPage(reqVO, USER_ID).getList(), SurveyAnswerRespVO::getId));
    }

    @Test
    public void testGetAnswerPage_anonymous() {
        // mock 数据：提交标识与提交先后相反
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("b"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("a"));
        SurveyAnswerDO nextDay = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("0")
                .setEndTime(SUBMIT_TIME.plusDays(1)));
        // 准备参数：时间条件精确到秒，且晚于当天的提交时间
        SurveyAnswerPageReqVO reqVO = buildPageReqVO(null).setEndTime(new LocalDateTime[]{
                SUBMIT_TIME.plusHours(1), SUBMIT_TIME.plusDays(1)});

        // 调用
        List<SurveyAnswerRespVO> list = answerQueryService.getAnswerPage(reqVO, USER_ID).getList();
        // 断言：时间条件按天取整，同一天内按提交标识排序
        assertEquals(Arrays.asList(nextDay.getId(), first.getId(), second.getId()),
                convertList(list, SurveyAnswerRespVO::getId));
        // 断言：身份信息全部为空，时间只到天
        for (SurveyAnswerRespVO respVO : list) {
            assertAnonymous(respVO);
        }
        verify(adminUserApi, never()).getUserMap(argThat(ids -> ids.contains(100L)));

        // 调用，并断言：忽略渠道条件，避免借此推断填写人
        assertEquals(3L, answerQueryService.getAnswerPage(
                buildPageReqVO(null).setChannelCode("team01"), USER_ID).getTotal());
    }

    @Test
    public void testGetSyncAnswerPage_success() {
        // mock 数据：新旧版本各一份有效答卷，另有一份作废的
        SurveyAnswerDO oldAnswer = insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("x")));
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_4", "很好")
                .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()).setCheckInCode("CK22222222").setCheckInTime(SUBMIT_TIME));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("f")).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // 准备参数
        SurveyOpenSyncAnswerPageReqVO reqVO = new SurveyOpenSyncAnswerPageReqVO();

        // 调用
        PageResult<SurveyOpenSyncAnswerRespVO> pageResult = answerQueryService.getSyncAnswerPage(SURVEY_ID, reqVO);
        // 断言：只返回有效答卷，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(answer.getId(), oldAnswer.getId()),
                convertList(pageResult.getList(), SurveyOpenSyncAnswerRespVO::getId));
        // 断言：实名答卷返回提交人信息
        SurveyOpenSyncAnswerRespVO respVO = pageResult.getList().get(0);
        assertFalse(respVO.getAnonymous());
        assertEquals(100L, respVO.getUserId());
        assertEquals("127.0.0.1", respVO.getUserIp());
        assertEquals("default", respVO.getChannelCode());
        assertEquals("ext", respVO.getExtValue());
        assertEquals(SUBMIT_TIME, respVO.getEndTime());
        assertEquals(120, respVO.getDuration());
        assertEquals(0, BigDecimal.TEN.compareTo(respVO.getTotalScore()));
        assertEquals(SurveyAnswerAuditStatusEnum.APPROVED.getStatus(), respVO.getAuditStatus());
        assertEquals("CK22222222", respVO.getCheckInCode());
        assertEquals(SUBMIT_TIME, respVO.getCheckInTime());
        // 断言：按答卷所属版本翻译，不含未作答的题目
        assertEquals(answer.getAnswers(), respVO.getAnswers());
        assertEquals(map("q_1", "男", "q_4", "很好"), respVO.getAnswerTexts());
        assertEquals(map("q_1", "保密"), pageResult.getList().get(1).getAnswerTexts());
    }

    @Test
    public void testGetSyncAnswerPage_time() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION).setEndTime(SUBMIT_TIME.plusHours(1)));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION).setEndTime(SUBMIT_TIME.plusDays(1)));

        // 调用，并断言：两端均包含，可以只传一端
        assertSyncAnswer(SUBMIT_TIME.plusHours(1), null, third, second);
        assertSyncAnswer(null, SUBMIT_TIME.plusHours(1), second, first);
        assertSyncAnswer(SUBMIT_TIME.plusMinutes(1), SUBMIT_TIME.plusHours(2), second);
        assertSyncAnswer(SUBMIT_TIME.plusDays(2), null);
    }

    @Test
    public void testGetSyncAnswerPage_anonymous() {
        // mock 数据：提交标识与提交先后相反
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("b").setCheckInCode("CK22222222").setCheckInTime(SUBMIT_TIME));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("a"));
        SurveyAnswerDO nextDay = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("0")
                .setEndTime(SUBMIT_TIME.plusDays(1)));

        // 调用，并断言：时间条件按天取整，同一天内按提交标识排序
        assertSyncAnswer(SUBMIT_TIME.plusHours(1), null, nextDay, first, second);
        assertSyncAnswer(null, SUBMIT_TIME.minusHours(1), first, second);

        // 调用
        PageResult<SurveyOpenSyncAnswerRespVO> pageResult = answerQueryService.getSyncAnswerPage(SURVEY_ID,
                new SurveyOpenSyncAnswerPageReqVO());
        // 断言：身份信息全部为空，时间只到天，答案保留
        for (SurveyOpenSyncAnswerRespVO respVO : pageResult.getList()) {
            assertTrue(respVO.getAnonymous());
            assertNull(respVO.getChannelCode());
            assertNull(respVO.getUserId());
            assertNull(respVO.getUserIp());
            assertNull(respVO.getIpRegion());
            assertNull(respVO.getOs());
            assertNull(respVO.getBrowser());
            assertNull(respVO.getExtValue());
            assertNull(respVO.getCheckInCode());
            assertNull(respVO.getCheckInTime());
            assertEquals(respVO.getEndTime().toLocalDate().atStartOfDay(), respVO.getEndTime());
        }
        assertEquals(map("q_1", "男"), pageResult.getList().get(1).getAnswerTexts());
    }

    @Test
    public void testGetSyncAnswerPage_updateTime() {
        // mock 数据：second 在提交后被修改
        SurveyAnswerDO first = buildAnswer(VERSION);
        first.setUpdateTime(SUBMIT_TIME);
        insertAnswer(first);
        SurveyAnswerDO second = buildAnswer(VERSION);
        second.setUpdateTime(SUBMIT_TIME.plusHours(2));
        insertAnswer(second);

        // 调用，并断言：两端均包含，可以只传一端
        assertSyncAnswer(buildSyncReqVO(SUBMIT_TIME, null), second, first);
        assertSyncAnswer(buildSyncReqVO(SUBMIT_TIME.plusHours(2), null), second);
        assertSyncAnswer(buildSyncReqVO(null, SUBMIT_TIME.plusHours(1)), first);

        // 调用，并断言：返回状态与精确的更新时间
        SurveyOpenSyncAnswerRespVO respVO = answerQueryService.getSyncAnswerPage(SURVEY_ID,
                buildSyncReqVO(SUBMIT_TIME.plusHours(1), null)).getList().get(0);
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), respVO.getStatus());
        assertEquals(SUBMIT_TIME.plusHours(2), respVO.getUpdateTime());

        // mock 方法：匿名问卷
        mockAnonymous(true);
        answerMapper.updateBatch(Arrays.asList(new SurveyAnswerDO().setId(first.getId()).setAnonymous(true),
                new SurveyAnswerDO().setId(second.getId()).setAnonymous(true)));

        // 调用，并断言：更新时间按天取整，返回值只精确到天
        LocalDateTime now = LocalDateTime.now();
        PageResult<SurveyOpenSyncAnswerRespVO> pageResult = answerQueryService.getSyncAnswerPage(SURVEY_ID,
                buildSyncReqVO(now.plusSeconds(1), now.plusSeconds(1)));
        assertEquals(2, pageResult.getTotal());
        pageResult.getList().forEach(item ->
                assertEquals(item.getUpdateTime().toLocalDate().atStartOfDay(), item.getUpdateTime()));
    }

    @Test
    public void testGetSyncAnswerPage_includeInvalid() {
        // mock 数据
        SurveyAnswerDO valid = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO invalid = insertAnswer(buildAnswer(VERSION).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        insertAnswer(buildAnswer(VERSION).setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()));

        // 调用，并断言：默认只返回有效答卷；包含作废时仍排除甄别淘汰的
        assertSyncAnswer(new SurveyOpenSyncAnswerPageReqVO(), valid);
        assertSyncAnswer(new SurveyOpenSyncAnswerPageReqVO().setIncludeInvalid(true), invalid, valid);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), answerQueryService.getSyncAnswerPage(SURVEY_ID,
                new SurveyOpenSyncAnswerPageReqVO().setIncludeInvalid(true)).getList().get(0).getStatus());
    }

    private static SurveyOpenSyncAnswerPageReqVO buildSyncReqVO(LocalDateTime updateTimeStart, LocalDateTime updateTimeEnd) {
        return new SurveyOpenSyncAnswerPageReqVO().setUpdateTimeStart(updateTimeStart).setUpdateTimeEnd(updateTimeEnd);
    }

    @Test
    public void testGetAnswerPage_anonymousFilter() {
        // mock 数据：提交标识与提交先后相反
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("b"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("a"));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("f")).setAnonymous(true).setClientAnswerId("c"));

        // 调用，并断言：按题筛选后的顺序与列表一致，不体现提交先后
        assertFilter(filter("q_1", "eq", "m"), first, second);

        // 调用，并断言：匿名答卷没有渠道、部门明细，不能借此筛出填写人
        assertFilter(filter("$channel", "eq", "default"));
        assertFilter(filter("$dept", "eq", "10"));
    }

    @Test
    public void testGetAnswer_anonymous() {
        // mock 数据
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("b"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("a"));

        // 调用
        SurveyAnswerDetailRespVO detail = answerQueryService.getAnswer(second.getId(), USER_ID);
        // 断言：上一份、下一份的顺序和列表一致
        assertAnonymous(detail);
        assertEquals(first.getId(), detail.getPrevId());
        assertNull(detail.getNextId());
    }

    @Test
    public void testGetAnswer_success() {
        // mock 数据
        SurveyAnswerDO prev = insertAnswer(buildAnswer(VERSION, "q_1", choice("f")));
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));

        // 调用
        SurveyAnswerDetailRespVO detail = answerQueryService.getAnswer(answer.getId(), USER_ID);
        // 断言：得分 10，维度得分率 100%
        assertNull(detail.getPrevId());
        assertEquals(prev.getId(), detail.getNextId());
        assertEquals("内网IP", detail.getIpRegion());
        assertEquals("其他", detail.getOs());
        assertEquals("其他", detail.getBrowser());
        assertEquals(13, detail.getSchema().getQuestions().size());
        assertEquals(0, BigDecimal.TEN.compareTo(detail.getEvaluation().getTotal()));
        assertEquals("优秀", detail.getEvaluation().getLevelName());
        SurveyAnswerDetailRespVO.Dimension dimension = detail.getEvaluation().getDimensions().get(0);
        assertEquals(0, new BigDecimal("100").compareTo(dimension.getRate()));
        assertEquals("优秀", dimension.getLevelName());
        verify(permissionService).validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID));
    }

    @Test
    public void testGetAnswer_randomDraw() {
        // mock 方法：从全部题目中抽取 1 题
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema(VERSION).setStyle(
                new SurveyStyleConfig().setRandomDrawEnabled(true).setRandomDrawCount(1)));
        // mock 数据：抽中了计分题，但自动交卷时没有填写；另一份是没有保存抽题结果的历史答卷
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION).setTotalScore(BigDecimal.ZERO)
                .setDrawnQuestionKeys(Collections.singletonList("q_1")));
        SurveyAnswerDO oldAnswer = insertAnswer(buildAnswer(VERSION, "q_4", "很好").setTotalScore(null));

        // 调用
        SurveyAnswerDetailRespVO detail = answerQueryService.getAnswer(answer.getId(), USER_ID);
        // 断言：没有填写的计分题仍然计入满分
        assertNotNull(getQuestion(detail.getSchema(), "q_1"));
        assertEquals(0, BigDecimal.TEN.compareTo(detail.getEvaluation().getMax()));

        // 调用
        detail = answerQueryService.getAnswer(oldAnswer.getId(), USER_ID);
        // 断言：按已作答的题目推断
        List<String> questionKeys = convertList(detail.getSchema().getQuestions(), SurveyQuestion::getKey);
        assertTrue(questionKeys.contains("q_4"));
        assertFalse(questionKeys.contains("q_1"));
    }

    @Test
    public void testGetAnswer_notExists() {
        // 调用，并断言
        assertNull(answerQueryService.getAnswer(1L, USER_ID));
    }

    @Test
    public void testGetAnswerDetailList_otherSurveyIgnored() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));

        // 调用
        List<SurveyAnswerDetailRespVO> list = answerQueryService.getAnswerDetailList(SURVEY_ID,
                Arrays.asList(otherAnswer.getId(), answer.getId()), USER_ID);
        // 断言
        assertEquals(Collections.singletonList(answer.getId()),
                convertList(list, SurveyAnswerDetailRespVO::getId));
    }

    @Test
    public void testGetAnswerColumnList_success() {
        // 调用
        List<SurveyAnswerColumnRespVO> columns = answerQueryService.getAnswerColumnList(SURVEY_ID, USER_ID);
        // 断言：矩阵按行展开，已删除的题目排在最后
        assertEquals(16, columns.size());
        assertEquals("评价 - 服务", columns.get(4).getTitle());
        assertEquals("r1", columns.get(4).getRowKey());
        SurveyAnswerColumnRespVO removed = columns.get(15);
        assertEquals("q_old", removed.getKey());
        assertTrue(removed.getRemoved());
        assertEquals(1, removed.getVersion());
        // 断言：返回合并后的题目，历史版本独有的选项带标记；矩阵只在第一列返回
        assertEquals(Arrays.asList("男", "女", "保密（已删除）"),
                convertList(columns.get(0).getQuestion().getOptions(), SurveyOption::getLabel));
        assertEquals("旧选项", removed.getQuestion().getOptions().get(0).getLabel());
        assertEquals("q_5", columns.get(4).getQuestion().getKey());
        assertNull(columns.get(5).getQuestion());
        // 断言：最新版本开启了测评
        columns.forEach(column -> assertTrue(column.getEvaluationEnabled()));
    }

    @Test
    public void testGetAnswerColumnList_wechatOpenid() {
        // mock 方法：开启微信授权
        mockWechatAuth();

        // 调用
        List<SurveyAnswerColumnRespVO> columns = answerQueryService.getAnswerColumnList(SURVEY_ID, USER_ID);
        // 断言：最后一列为微信 OpenID，默认不勾选
        assertEquals(17, columns.size());
        assertEquals("wechatOpenid", columns.get(16).getKey());
        assertEquals("微信 OpenID", columns.get(16).getTitle());
        assertFalse(columns.get(16).getChecked());
        assertNull(columns.get(16).getQuestion());
        assertTrue(columns.get(0).getChecked());

        // mock 方法：匿名问卷
        mockAnonymous(true);

        // 调用，并断言：不返回
        assertEquals(16, answerQueryService.getAnswerColumnList(SURVEY_ID, USER_ID).size());
    }

    @Test
    public void testExportAnswerCsv_wechatOpenid() {
        // mock 数据：一份由微信用户提交，一份没有填报对象
        mockWechatAuth();
        insertAnswer(buildAnswer(VERSION));
        insertAnswer(buildAnswer(VERSION).setRespondentId(1L));
        // mock 方法
        when(respondentService.getWechatOpenidMap(eq(Collections.singleton(1L))))
                .thenReturn(Collections.singletonMap(1L, "oABC"));
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(Arrays.asList("$status", "wechatOpenid"));

        // 调用，并断言：指定时导出
        assertEquals("\uFEFF状态,微信 OpenID\r\n有效,oABC\r\n有效,\r\n", exportCsv(reqVO));

        // 调用，并断言：没有指定导出列时不导出
        assertFalse(exportCsv(buildExportReqVO(false)).contains("微信 OpenID"));
        verify(respondentService, times(1)).getWechatOpenidMap(any());

        // mock 方法：匿名问卷
        mockAnonymous(true);

        // 调用，并断言：指定了也不导出
        assertEquals("\uFEFF状态\r\n有效\r\n有效\r\n", exportCsv(reqVO));
    }

    private void mockWechatAuth() {
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID))).thenReturn(SurveyDO.builder()
                .id(SURVEY_ID).title("员工/调研").accessMode(SurveyAccessModeEnum.PUBLIC.getMode())
                .collect(new SurveyDO.Collect().setWechatAuthEnabled(true)).build());
    }

    private String exportCsv(SurveyAnswerExportReqVO reqVO) {
        FileUtil.del(exportFile);
        exportFile = answerQueryService.exportAnswerCsv(reqVO, USER_ID).getFile();
        return new String(FileUtil.readBytes(exportFile), StandardCharsets.UTF_8);
    }

    @Test
    public void testExportAnswerSpss_success() throws IOException {
        // mock 数据：单选、多选、NPS、文本、矩阵；历史版本的选项与题目已删除
        mockAnswerList(buildRespVO(11L, VERSION, "q_1", choice("f"), "q_2", map("keys", Arrays.asList("p", "o"),
                        "texts", map("o", "服务")), "q_3", 9, "q_4", "第一行\n\"引号\"", "q_11", map("r1", "c1")),
                buildRespVO(12L, OLD_VERSION, "q_1", choice("x"), "q_old", choice("o1")));
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(
                Arrays.asList("$id", "$version", "$endTime", "$duration", "q_1", "q_2", "q_3", "q_4", "q_11", "q_old"));

        // 调用
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerSpss(reqVO, USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言：压缩包包含数据与语法脚本
        assertTrue(exportFileBO.getFilename().matches("员工调研_SPSS_\\d+\\.zip"));
        assertEquals(Arrays.asList("data.csv", "import.sps"), getEntryNames());
        assertEquals("\uFEFFRESPID,VERSION,SUBMIT_TIME,DURATION,Q1,Q2_1,Q2_2,Q2_3,Q2_TEXT,Q3,Q4,Q11_1,Q11_2,D1\r\n"
                + "11,2,2026-01-10 10:30:15,120,2,1,0,1,服务,9,\"第一行 \"\"引号\"\"\",满意,,\r\n"
                + "12,1,2026-01-10 10:30:15,120,3,,,,,,,,,1\r\n", readEntry("data.csv"));
        String syntax = readEntry("import.sps");
        assertTrue(syntax.contains("VARIABLE LABELS Q1\r\n  '性别'."), syntax);
        assertTrue(syntax.contains("VALUE LABELS Q1\r\n  1 '男'\r\n  2 '女'\r\n  3 '保密（已删除）'."), syntax);
        assertTrue(syntax.contains("    Q4 A" + "第一行 \"引号\"".getBytes(StandardCharsets.UTF_8).length + "\r\n"), syntax);
    }

    @Test
    public void testExportAnswerSpss_anonymous() throws IOException {
        // mock 数据
        mockAnonymous(true);
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setAnonymous(true));
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(
                Arrays.asList("$id", "$channel", "$user", "wechatOpenid", "$endTime", "q_1"));

        // 调用
        exportFile = answerQueryService.exportAnswerSpss(reqVO, USER_ID).getFile();
        // 断言：编号为导出序号，不输出身份信息，时间只到天
        assertEquals("\uFEFFRESPID,SUBMIT_TIME,Q1\r\n1,2026-01-10,1\r\n", readEntry("data.csv"));
    }

    @Test
    public void testExportAnswerExcel_success() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m"), "q_2", map("keys", Arrays.asList("p", "o"),
                        "texts", map("o", "服务")), "q_3", 9, "q_4", "=cmd|' /C calc'!A0",
                "q_5", map("r1", 5), "q_7", map("a", 60, "b", 40), "q_9", map("start", "2026-01-01", "end", "2026-01-03"),
                "q_11", map("r1", "c1"), "q_12", new BigDecimal("-31.5")),
                buildRespVO(2L, OLD_VERSION, "q_1", choice("m"), "q_old", choice("o1")));

        // 调用
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerExcel(buildExportReqVO(false), USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertTrue(exportFileBO.getFilename().matches("员工调研_答卷_\\d+\\.xlsx"));
        try (Workbook workbook = readWorkbook(exportFile)) {
            assertEquals("答卷", workbook.getSheetName(0));
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals(3, sheet.getLastRowNum()); // 两级表头 + 2 份答卷
            Map<String, Integer> columns = getColumns(sheet);
            Row row = sheet.getRow(2);
            // 断言：选项文案按答卷所属版本翻译
            assertEquals("男", getText(row, columns, "1. 性别", "1. 性别"));
            assertEquals("先生", getText(sheet.getRow(3), columns, "1. 性别", "1. 性别"));
            assertEquals("价格，其他：服务", getText(row, columns, "2. 关注点", "2. 关注点"));
            // 断言：公式注入防护，且不是公式单元格
            assertEquals("'=cmd|' /C calc'!A0", getText(row, columns, "4. 建议", "4. 建议"));
            // 断言：数字列写数值，负数不加引号
            Cell age = row.getCell(columns.get("12. 年龄|12. 年龄"));
            assertEquals(CellType.NUMERIC, age.getCellType());
            assertEquals(-31.5, age.getNumericCellValue());
            assertEquals(9, row.getCell(columns.get("3. 推荐意愿|3. 推荐意愿")).getNumericCellValue());
            // 断言：矩阵、比重、日期区间拆成多列
            assertEquals(5, row.getCell(columns.get("5. 评价|服务")).getNumericCellValue());
            assertEquals("", getText(row, columns, "5. 评价", "环境"));
            assertEquals(40, row.getCell(columns.get("7. 比重|乙")).getNumericCellValue());
            assertEquals("2026-01-03", getText(row, columns, "9. 日期", "结束"));
            assertEquals("满意", getText(row, columns, "11. 满意度", "食堂"));
            // 断言：已删除的题目完整出列
            assertEquals("旧选项", getText(sheet.getRow(3), columns, "旧题（已删除）q_old", "旧题（已删除）q_old"));
            // 断言：固定列
            assertEquals("1", getText(row, columns, "答卷编号", "答卷编号"));
            assertEquals("芋艿", getText(row, columns, "提交人", "提交人"));
            assertEquals("2026-01-10 10:30:15", getText(row, columns, "提交时间", "提交时间"));
            assertEquals("默认渠道", getText(row, columns, "渠道", "渠道"));
        }
    }

    @Test
    public void testExportAnswerExcel_expandMultiple() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_2", map("keys", Arrays.asList("p", "o"),
                "texts", map("o", "+服务"))), buildRespVO(2L, VERSION));

        // 调用，并断言：选中为 1，未选为 0，未作答留空
        try (Workbook workbook = exportExcel(buildExportReqVO(true))) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            assertFalse(columns.containsKey("2. 关注点|2. 关注点"));
            assertEquals(1, sheet.getRow(2).getCell(columns.get("2. 关注点|价格")).getNumericCellValue());
            assertEquals(0, sheet.getRow(2).getCell(columns.get("2. 关注点|质量")).getNumericCellValue());
            assertEquals("'+服务", getText(sheet.getRow(2), columns, "2. 关注点", "补充文本"));
            assertEquals("", getText(sheet.getRow(3), columns, "2. 关注点", "价格"));
        }
    }

    @Test
    public void testExportAnswerExcel_dictOption() throws IOException {
        // mock 方法：q_2 绑定字典；0 已启用，9 已停用，404 已删除
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(
                buildDictData("0", "否", true), buildDictData("9", "停用", false)));
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildDictSchema());
        when(versionService.getMergedQuestionMap(eq(SURVEY_ID))).thenAnswer(invocation ->
                SurveyQuestionUtils.mergeQuestionMap(buildVersions(false), version -> {
                    SurveySchema schema = buildDictSchema();
                    optionSourceService.fillHistoryOptions(Collections.singletonList(schema));
                    return schema;
                }));
        mockAnswerList(buildRespVO(1L, VERSION, "q_2", choice("0", "9", "404")));

        // 调用，并断言：停用项仍有文案，已删除的输出原始值
        try (Workbook workbook = exportExcel(buildExportReqVO(false))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals("否，停用，404", getText(sheet.getRow(2), getColumns(sheet), "2. 关注点", "2. 关注点"));
        }

        // mock 数据：提交时保存了 404 的文案
        mockAnswerList(buildRespVO(1L, VERSION, "q_2", map("keys", Arrays.asList("0", "404"),
                "labels", map("0", "旧文案", "404", "已删除的选项"))));

        // 调用，并断言：优先使用当前文案，已删除的使用文案快照
        try (Workbook workbook = exportExcel(buildExportReqVO(false))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals("否，已删除的选项", getText(sheet.getRow(2), getColumns(sheet), "2. 关注点", "2. 关注点"));
        }
        try (Workbook workbook = exportExcel(buildExportReqVO(true))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals("已删除的选项", getText(sheet.getRow(2), getColumns(sheet), "2. 关注点", "未匹配的选项"));
        }

        mockAnswerList(buildRespVO(1L, VERSION, "q_2", choice("0", "9", "404")));

        // 调用，并断言：按选项展开时，已删除的放入单独一列
        try (Workbook workbook = exportExcel(buildExportReqVO(true))) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            assertEquals(1, sheet.getRow(2).getCell(columns.get("2. 关注点|否")).getNumericCellValue());
            assertEquals(1, sheet.getRow(2).getCell(columns.get("2. 关注点|停用（已删除）")).getNumericCellValue());
            assertEquals("404", getText(sheet.getRow(2), columns, "2. 关注点", "未匹配的选项"));
        }
    }

    private static SurveySchema buildDictSchema() {
        SurveySchema schema = buildSchema(VERSION);
        getQuestion(schema, "q_2").setOptionSource("dict").setOptionDictType("survey_level").setOptions(null);
        return schema;
    }

    @Test
    public void testExportAnswerExcel_expandMultipleHistory() throws IOException {
        // mock 数据：q_2 在旧版本是单选；最新版本改为多选，删除选项 p，并取消选项 o 的补充文本
        SurveySchema oldSchema = buildSchema(VERSION);
        getQuestion(oldSchema, "q_2").setType("radio");
        SurveySchema latestSchema = buildSchema(VERSION);
        SurveyQuestion latestQuestion = getQuestion(latestSchema, "q_2");
        List<SurveyOption> options = new ArrayList<>(latestQuestion.getOptions());
        options.removeIf(option -> "p".equals(option.getKey()));
        latestQuestion.setOptions(options);
        getOption(latestQuestion, "o").setOther(false);
        Map<String, SurveyMergedQuestionRespBO> questionMap = SurveyQuestionUtils.mergeQuestionMap(buildVersions(false),
                version -> VERSION.equals(version) ? latestSchema : oldSchema);
        mockAnswerList(buildRespVO(1L, OLD_VERSION, "q_2", choice("p")),
                buildRespVO(2L, OLD_VERSION, "q_2", map("keys", Collections.singletonList("o"),
                        "texts", map("o", "服务"))));
        // mock 方法
        when(versionService.getMergedQuestionMap(eq(SURVEY_ID))).thenReturn(questionMap);
        when(versionService.getSchemaList(eq(SURVEY_ID)))
                .thenReturn(Arrays.<SurveySchema>asList(latestSchema, oldSchema));
        when(versionService.getSchema(any(), eq(VERSION))).thenReturn(latestSchema);
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenReturn(oldSchema);

        // 调用，并断言：已删除的选项与已取消的补充文本都保留
        try (Workbook workbook = exportExcel(buildExportReqVO(true))) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            assertTrue(columns.containsKey("2. 关注点|价格（已删除）"));
            int removedColumn = columns.get("2. 关注点|价格（已删除）");
            assertEquals(1, sheet.getRow(2).getCell(removedColumn).getNumericCellValue());
            assertEquals(0, sheet.getRow(3).getCell(removedColumn).getNumericCellValue());
            assertEquals(1, sheet.getRow(3).getCell(columns.get("2. 关注点|其他")).getNumericCellValue());
            assertEquals("", getText(sheet.getRow(2), columns, "2. 关注点", "补充文本"));
            assertEquals("服务", getText(sheet.getRow(3), columns, "2. 关注点", "补充文本"));
        }
        // 断言：最新版本的选项属性没有被历史版本改写
        SurveyMergedQuestionRespBO merged = questionMap.get("q_2");
        assertTrue(merged.getHistoryOther());
        assertFalse(getOption(merged.getQuestion(), "o").getOther());
    }

    @Test
    public void testExportAnswerExcel_anonymous() throws IOException {
        // mock 数据
        mockAnonymous(true);
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m")));

        // 调用，并断言：不含能定位到人的列，时间只到天
        try (Workbook workbook = exportExcel(buildExportReqVO(false))) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            for (String title : Arrays.asList("答卷编号", "渠道", "提交人", "部门", "开始时间", "IP", "IP 归属地",
                    "浏览器标识", "操作系统", "浏览器", "外部参数")) {
                assertFalse(columns.containsKey(title + "|" + title), title);
            }
            assertEquals("2026-01-10", getText(sheet.getRow(2), columns, "提交时间", "提交时间"));
        }
    }

    @Test
    public void testExportAnswerExcel_batch() throws IOException {
        // mock 数据：跨 3 个批次
        List<SurveyAnswerRespVO> answerList = new ArrayList<>();
        for (long i = 1; i <= 1001; i++) {
            answerList.add(buildRespVO(i, VERSION, "q_12", (int) i));
        }
        mockAnswerList(answerList.toArray(new SurveyAnswerRespVO[0]));

        // 调用，并断言：不重不漏，顺序不变
        try (Workbook workbook = exportExcel(buildExportReqVO(false))) {
            verify(answerQueryService, times(3)).getAnswerList(any());
            Sheet sheet = workbook.getSheetAt(0);
            int column = getColumns(sheet).get("12. 年龄|12. 年龄");
            assertEquals(1002, sheet.getLastRowNum());
            for (int i = 1; i <= 1001; i++) {
                assertEquals(i, sheet.getRow(i + 1).getCell(column).getNumericCellValue());
            }
        }
    }

    @Test
    public void testExportAnswer_sameAsWriteAll() throws IOException {
        // mock 数据：跨 2 个批次、2 个版本
        List<SurveyAnswerRespVO> answerList = new ArrayList<>();
        for (long i = 1; i <= SurveyAnswerMapper.BATCH_SIZE + 1; i++) {
            answerList.add(i % 2 == 0 ? buildRespVO(i, OLD_VERSION, "q_1", choice("m"), "q_old", choice("o1"))
                    : buildRespVO(i, VERSION, "q_1", choice("m"), "q_3", 9, "q_4", "=1+1,\"第 " + i + " 行\"\n换行",
                    "q_5", map("r1", 5), "q_12", new BigDecimal("-31.50")));
        }
        mockAnswerList(answerList.toArray(new SurveyAnswerRespVO[0]));
        // 准备参数：一次性构建全部数据行
        List<SurveyAnswerExportUtils.BaseColumn> baseColumns = SurveyAnswerExportUtils.buildBaseColumns(
                SurveyDO.builder().id(SURVEY_ID).build(), false, true, null);
        List<SurveyAnswerExportUtils.QuestionColumn> questionColumns = SurveyAnswerExportUtils.buildQuestionColumns(
                versionService.getMergedQuestionMap(SURVEY_ID).values(), false, null);
        List<List<String>> heads = SurveyAnswerExportUtils.buildHeads(baseColumns, questionColumns);
        List<List<Object>> rows = convertList(answerList, answer -> SurveyAnswerExportUtils.buildRow(answer,
                baseColumns, questionColumns, SurveySchemaUtils.getQuestionMap(buildSchema(answer.getVersion())),
                Collections.emptyMap()));

        // 调用，并断言：Excel 的表头、单元格、合并区域与列宽，与一次性写入一致
        ByteArrayOutputStream expectedExcel = new ByteArrayOutputStream();
        ExcelUtils.write(expectedExcel, "答卷", heads, rows);
        try (Workbook expected = WorkbookFactory.create(new ByteArrayInputStream(expectedExcel.toByteArray()));
             Workbook actual = exportExcel(buildExportReqVO(false))) {
            assertSheetEquals(expected.getSheet("答卷"), actual.getSheet("答卷"), heads.size());
        }

        // 调用，并断言：CSV 与一次性写入一致
        StringWriter expectedCsv = new StringWriter();
        SurveyAnswerExportUtils.writeCsvHeads(expectedCsv, heads);
        SurveyAnswerExportUtils.writeCsvRows(expectedCsv, rows);
        FileUtil.del(exportFile);
        exportFile = answerQueryService.exportAnswerCsv(buildExportReqVO(false), USER_ID).getFile();
        assertEquals(expectedCsv.toString(), FileUtil.readUtf8String(exportFile));
    }

    private static void assertSheetEquals(Sheet expected, Sheet actual, int columnCount) {
        assertEquals(expected.getLastRowNum(), actual.getLastRowNum());
        assertEquals(new HashSet<>(expected.getMergedRegions()), new HashSet<>(actual.getMergedRegions()));
        DataFormatter formatter = new DataFormatter();
        for (int column = 0; column < columnCount; column++) {
            assertEquals(expected.getColumnWidth(column), actual.getColumnWidth(column), "第 " + column + " 列");
            for (int i = 0; i <= expected.getLastRowNum(); i++) {
                Cell expectedCell = expected.getRow(i).getCell(column);
                Cell actualCell = actual.getRow(i).getCell(column);
                String message = "第 " + i + " 行，第 " + column + " 列";
                assertEquals(expectedCell == null, actualCell == null, message);
                if (expectedCell == null) {
                    continue;
                }
                assertEquals(expectedCell.getCellType(), actualCell.getCellType(), message);
                assertEquals(formatter.formatCellValue(expectedCell), formatter.formatCellValue(actualCell), message);
            }
        }
    }

    @Test
    public void testExportAnswerExcel_empty() throws IOException {
        // mock 数据
        mockAnswerList();

        // 调用，并断言：只有表头
        try (Workbook workbook = exportExcel(buildExportReqVO(false))) {
            assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
            assertTrue(getColumns(workbook.getSheetAt(0)).containsKey("1. 性别|1. 性别"));
        }
    }

    @Test
    public void testExportAnswer_answerCountExceeded() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION), buildRespVO(2L, VERSION), buildRespVO(3L, VERSION));
        // mock 方法
        surveyProperties.setMaxExportAnswerCount(2);

        // 调用，并断言异常
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false);
        assertServiceException(() -> answerQueryService.exportAnswerExcel(reqVO, USER_ID), EXPORT_ANSWER_COUNT_EXCEEDED, 2);
        assertServiceException(() -> answerQueryService.exportAnswerCsv(reqVO, USER_ID), EXPORT_ANSWER_COUNT_EXCEEDED, 2);
        assertServiceException(() -> answerQueryService.exportAnswerBundle(reqVO, USER_ID), EXPORT_ANSWER_COUNT_EXCEEDED, 2);
        assertServiceException(() -> answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ANSWER_COUNT_EXCEEDED, 2);
        // 断言：没有读取答卷内容
        verify(answerQueryService, never()).getAnswerList(any());
    }

    @Test
    public void testExportAnswerAttachment_countExceeded() {
        // mock 数据：3 个附件
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Arrays.asList(
                        file("1.pdf", URL_PREFIX + "1.pdf"), file("2.pdf", URL_PREFIX + "2.pdf"))),
                buildRespVO(2L, VERSION, "q_13", Collections.singletonList(file("3.pdf", URL_PREFIX + "3.pdf"))));
        // mock 方法
        surveyProperties.setMaxExportAttachmentCount(2);

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ATTACHMENT_COUNT_EXCEEDED, 2);
        assertServiceException(() -> answerQueryService.exportAnswerBundle(buildExportReqVO(false), USER_ID),
                EXPORT_ATTACHMENT_COUNT_EXCEEDED, 2);
        // 断言：没有读取文件
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testExportAnswerAttachment_sizeExceeded() {
        // mock 数据：答案记录的大小合计超过 1 MB
        Map<String, Object> first = file("1.pdf", URL_PREFIX + "1.pdf");
        first.put("size", 1024 * 1024);
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Arrays.asList(first, file("2.pdf", URL_PREFIX + "2.pdf"))));
        // mock 方法
        surveyProperties.setMaxExportAttachmentTotalMb(1);

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ATTACHMENT_SIZE_EXCEEDED, 1);
        assertServiceException(() -> answerQueryService.exportAnswerBundle(buildExportReqVO(false), USER_ID),
                EXPORT_ATTACHMENT_SIZE_EXCEEDED, 1);
        // 断言：没有读取文件
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testExportAnswerAttachment_actualSizeExceeded() {
        // mock 数据：答案记录的大小为 1 字节
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Arrays.asList(
                file("1.pdf", URL_PREFIX + "1.pdf"), file("2.pdf", URL_PREFIX + "2.pdf"))));
        Set<String> tempFiles = getTempFiles();
        // mock 方法：每个文件实际为 1 MB
        surveyProperties.setMaxExportAttachmentTotalMb(1);
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(new byte[1024 * 1024]);

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ATTACHMENT_SIZE_EXCEEDED, 1);
        assertServiceException(() -> answerQueryService.exportAnswerBundle(buildExportReqVO(false), USER_ID),
                EXPORT_ATTACHMENT_SIZE_EXCEEDED, 1);
        // 断言：没有残留的临时文件
        assertEquals(tempFiles, getTempFiles());
    }

    @Test
    public void testExportAnswerExcel_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.exportAnswerExcel(buildExportReqVO(false), USER_ID),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerQueryService.exportAnswerCsv(buildExportReqVO(false), USER_ID),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                SURVEY_NO_PERMISSION);
        verify(answerQueryService, never()).getAnswerIdList(any());
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testExportAnswerAttachment_success() throws IOException {
        // mock 数据：重名、文件名含上级目录、文件名过长、地址不是 http(s)、读取失败的文件
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Arrays.asList(
                file("简历.pdf", URL_PREFIX + "a.pdf?token=1"), file("简历.pdf", URL_PREFIX + "b.pdf"),
                file("../../etc/passwd", URL_PREFIX + "c.txt"),
                file(StrUtil.repeat('长', 70000) + ".txt", URL_PREFIX + "g.txt"),
                file("协议.pdf", "file:///etc/d.pdf"), file("相对.pdf", "/admin-api/infra/file/4/get/e.pdf"),
                file("空.pdf", null), file("丢失.pdf", URL_PREFIX + "f.pdf"))));
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return url.endsWith("f.pdf") ? null : FileUtil.getName(url).getBytes(StandardCharsets.UTF_8);
        });

        // 调用
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertTrue(exportFileBO.getFilename().endsWith(".zip"));
        assertEquals(Arrays.asList("答卷1/第13题_简历.pdf", "答卷1/第13题_2_简历.pdf", "答卷1/第13题_passwd",
                "答卷1/第13题_" + StrUtil.repeat('长', 96) + ".txt", "未能导出的附件.txt"), getEntryNames());
        assertEquals("a.pdf", readEntry("答卷1/第13题_简历.pdf"));
        assertEquals("b.pdf", readEntry("答卷1/第13题_2_简历.pdf"));
        assertEquals("答卷1/第13题_丢失.pdf", readEntry("未能导出的附件.txt"));
        verify(fileApi, times(5)).getFileContentByUrl(any(), anyLong());
        verify(fileApi, times(5)).getFileContentByUrl(startsWith(URL_PREFIX), anyLong());
    }

    @Test
    public void testExportAnswerWord_single() throws IOException {
        // mock 数据：历史版本的选项文案不同；另有一份其它问卷的答卷
        SurveyAnswerDO answer = insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("m")));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));
        // mock 方法
        mockWordTemplate("{{surveyTitle}}|{{answerId}}|{{userName}}|{{deptName}}|{{submitTime}}|{{q_1}}|{{q_4}}|{{q_none}}|");

        // 调用
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerWord(
                buildWordExportReqVO(otherAnswer.getId(), answer.getId()), USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言：文件名去掉非法字符；答案按所属版本翻译，没有作答与不存在的题目为空
        assertEquals("员工调研_答卷" + answer.getId() + ".docx", exportFileBO.getFilename());
        assertEquals("员工/调研|" + answer.getId() + "|芋艿|研发部|2026-01-10 10:30:15|先生|||",
                readWordText(FileUtil.readBytes(exportFile)));
        // 断言：读取模板时去掉地址参数，并限制大小
        verify(fileApi).getFileContentByUrl(eq(URL_PREFIX + "print.docx"), eq(5 * 1024 * 1024L));
    }

    @Test
    public void testExportAnswerWord_multiple() throws IOException {
        // mock 数据
        SurveyAnswerDO answer01 = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        SurveyAnswerDO answer02 = insertAnswer(buildAnswer(VERSION, "q_1", choice("f")));
        // mock 方法
        mockWordTemplate("{{answerId}}|{{q_1}}");

        // 调用：编号重复
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerWord(
                buildWordExportReqVO(answer01.getId(), answer02.getId(), answer01.getId()), USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertEquals("员工调研_Word套打.zip", exportFileBO.getFilename());
        assertEquals(asSet("答卷_" + answer01.getId() + ".docx", "答卷_" + answer02.getId() + ".docx"),
                new HashSet<>(getEntryNames()));
        assertEquals(2, getEntryNames().size());
        assertEquals(answer01.getId() + "|男", readWordEntry("答卷_" + answer01.getId() + ".docx"));
        assertEquals(answer02.getId() + "|女", readWordEntry("答卷_" + answer02.getId() + ".docx"));
    }

    @Test
    public void testExportAnswerWord_anonymous() throws IOException {
        // mock 数据
        mockAnonymous(true);
        SurveyAnswerDO answer01 = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setAnonymous(true).setCheckInCode("A1B2C3"));
        SurveyAnswerDO answer02 = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setAnonymous(true).setCheckInCode("D4E5F6"));
        // mock 方法
        mockWordTemplate("[{{answerId}}{{userName}}{{deptName}}{{channelName}}{{checkInCode}}{{checkInTime}}]{{q_1}}");

        // 调用：多份
        exportFile = answerQueryService.exportAnswerWord(buildWordExportReqVO(answer01.getId(), answer02.getId()), USER_ID).getFile();
        // 断言：文件名与内容都不含身份信息
        assertEquals(Arrays.asList("答卷1.docx", "答卷2.docx"), getEntryNames());
        assertEquals("[]男", readWordEntry("答卷1.docx"));
        assertEquals("[]男", readWordEntry("答卷2.docx"));
        FileUtil.del(exportFile);

        // 调用：一份
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerWord(buildWordExportReqVO(answer02.getId()), USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertEquals("员工调研_答卷1.docx", exportFileBO.getFilename());
        assertEquals("[]男", readWordText(FileUtil.readBytes(exportFile)));
    }

    @Test
    public void testExportAnswerWord_invalid() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));

        // 调用，并断言异常：没有配置模板
        assertServiceException(() -> answerQueryService.exportAnswerWord(buildWordExportReqVO(answer.getId()), USER_ID),
                WORD_TEMPLATE_NOT_CONFIGURED);
        verifyNoInteractions(fileApi);

        // 调用，并断言异常：没有属于该问卷的答卷
        mockWordTemplate("{{q_1}}");
        assertServiceException(() -> answerQueryService.exportAnswerWord(buildWordExportReqVO(otherAnswer.getId()), USER_ID),
                ANSWER_NOT_EXISTS);
        verify(fileApi, never()).getFileContentByUrl(any(), anyLong());

        // 调用，并断言异常：模板文件不存在、已损坏
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(null);
        assertServiceException(() -> answerQueryService.exportAnswerWord(buildWordExportReqVO(answer.getId()), USER_ID),
                WORD_TEMPLATE_READ_FAIL);
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(new byte[]{1});
        assertServiceException(() -> answerQueryService.exportAnswerWord(buildWordExportReqVO(answer.getId()), USER_ID),
                WORD_TEMPLATE_READ_FAIL);

        // 调用，并断言异常：没有权限
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID))).thenThrow(exception(SURVEY_NO_PERMISSION));
        assertServiceException(() -> answerQueryService.exportAnswerWord(buildWordExportReqVO(answer.getId()), USER_ID),
                SURVEY_NO_PERMISSION);
    }

    private static SurveyAnswerWordExportReqVO buildWordExportReqVO(Long... ids) {
        return new SurveyAnswerWordExportReqVO().setSurveyId(SURVEY_ID).setIds(Arrays.asList(ids));
    }

    /**
     * 配置只有一个段落的 Word 套打模板
     */
    @SneakyThrows
    private void mockWordTemplate(String text) {
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID))).thenReturn(SurveyDO.builder()
                .id(SURVEY_ID).title("员工/调研").collect(new SurveyDO.Collect()
                        .setWordPrintTemplateUrl(URL_PREFIX + "print.docx?token=1")).build());
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText(text);
            document.write(output);
            when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(output.toByteArray());
        }
    }

    private String readWordEntry(String name) throws IOException {
        return readWordText(ZipUtil.unzipFileBytes(exportFile, StandardCharsets.UTF_8, name));
    }

    private static String readWordText(byte[] content) throws IOException {
        try (XWPFWordExtractor extractor = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(content)))) {
            return extractor.getText().trim();
        }
    }

    @Test
    public void testExportAnswerAttachment_anonymous() throws IOException {
        // mock 数据
        mockAnonymous(true);
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION).setAnonymous(true));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));
        mockAnswerList(buildRespVO(answer.getId(), VERSION, "q_13", Collections.singletonList(
                file("张三的简历.pdf", URL_PREFIX + "a.pdf"))));
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(new byte[]{1});

        // 调用
        exportFile = answerQueryService.exportAnswerAttachment(SURVEY_ID,
                Arrays.asList(answer.getId(), otherAnswer.getId()), USER_ID).getFile();
        // 断言：不含答卷编号与原始文件名，其它问卷的答卷被忽略
        assertEquals(Collections.singletonList("答卷1/第13题_1.pdf"), getEntryNames());
        verify(answerQueryService).getAnswerList(eq(Collections.singletonList(answer.getId())));
    }

    @Test
    public void testExportAnswerExcel_columns() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m"), "q_12", 18));
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false)
                .setColumns(Arrays.asList("q_12", "$id", "$user", "$status"));

        // 调用，并断言：实名问卷，只有指定的列，题号不变
        try (Workbook workbook = exportExcel(reqVO)) {
            assertEquals(Arrays.asList("答卷编号|答卷编号", "状态|状态", "提交人|提交人", "12. 年龄|12. 年龄"),
                    new ArrayList<>(getColumns(workbook.getSheetAt(0)).keySet()));
            assertEquals(Collections.singletonList(Arrays.asList("1", "有效", "芋艿", 18D)), getRows(workbook));
        }

        // mock 方法：改为匿名问卷
        mockAnonymous(true);

        // 调用，并断言：匿名问卷，指定了身份列也不输出
        try (Workbook workbook = exportExcel(reqVO)) {
            assertEquals(Arrays.asList("状态|状态", "12. 年龄|12. 年龄"),
                    new ArrayList<>(getColumns(workbook.getSheetAt(0)).keySet()));
            assertEquals(Collections.singletonList(Arrays.asList("有效", 18D)), getRows(workbook));
        }
    }

    @Test
    public void testExportAnswerExcel_ids() throws IOException {
        // mock 数据：两份本问卷的答卷、一份其它问卷的答卷
        SurveyAnswerDO answer01 = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO answer02 = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));
        insertAnswer(buildAnswer(VERSION));
        // 准备参数：勾选后不再按状态筛选
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(Collections.singletonList("$id"))
                .setIds(Arrays.asList(answer02.getId(), otherAnswer.getId(), answer01.getId(), answer02.getId()));
        reqVO.setStatus(SurveyAnswerStatusEnum.VALID.getStatus());

        // 调用，并断言：保持传入的顺序，忽略其它问卷与重复的编号
        try (Workbook workbook = exportExcel(reqVO)) {
            assertEquals(Arrays.asList(String.valueOf(answer02.getId()), String.valueOf(answer01.getId())),
                    convertList(getRows(workbook), row -> row.get(0)));
        }

        // 调用，并断言：勾选的答卷都不属于该问卷，不会退化为导出全部
        try (Workbook workbook = exportExcel(reqVO.setIds(Collections.singletonList(otherAnswer.getId())))) {
            assertTrue(getRows(workbook).isEmpty());
        }
    }

    @Test
    public void testExportAnswerExcel_score() throws IOException {
        // mock 数据：最新版本开启测评，历史版本没有
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m"), "q_2", choice("p")),
                buildRespVO(2L, OLD_VERSION, "q_1", choice("m")));
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(Arrays.asList("q_1", "q_2"))
                .setExportScore(true);

        // 调用，并断言：分值按答卷所属版本取，没有分值时为文案
        try (Workbook workbook = exportExcel(reqVO)) {
            assertEquals(Arrays.asList(Arrays.asList(10D, "价格"), Arrays.asList("先生", "")), getRows(workbook));
        }
    }

    @Test
    public void testExportAnswerCsv_success() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_4", "=1+1,\"引号\"", "q_11", map("r1", "c1")));
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(Arrays.asList("$status", "q_4", "q_11"));

        // 调用
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerCsv(reqVO, USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertTrue(exportFileBO.getFilename().startsWith("员工调研_答卷_"));
        assertTrue(exportFileBO.getFilename().endsWith(".csv"));
        assertEquals("\uFEFF状态,4. 建议,11. 满意度 - 食堂,11. 满意度 - 班车\r\n"
                        + "有效,\"'=1+1,\"\"引号\"\"\",满意,\r\n",
                new String(FileUtil.readBytes(exportFile), StandardCharsets.UTF_8));
    }

    @Test
    public void testExportAnswerBundle_success() throws IOException {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION));
        mockAnswerList(buildRespVO(answer.getId(), VERSION, "q_13", Arrays.asList(
                        file("简历.pdf", URL_PREFIX + "a.pdf"), file("丢失.pdf", URL_PREFIX + "f.pdf"))),
                buildRespVO(otherAnswer.getId(), VERSION, "q_13", Collections.singletonList(
                        file("未勾选.pdf", URL_PREFIX + "b.pdf"))));
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return url.endsWith("f.pdf") ? null : FileUtil.getName(url).getBytes(StandardCharsets.UTF_8);
        });
        // 准备参数
        SurveyAnswerExportReqVO reqVO = buildExportReqVO(false).setColumns(Collections.singletonList("$id"))
                .setIds(Collections.singletonList(answer.getId()))
                .setAttachmentNameTemplate("{userName}/{questionTitle}_{sourceName}");

        // 调用
        SurveyExportFileRespBO exportFileBO = answerQueryService.exportAnswerBundle(reqVO, USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言：Excel 在根目录，附件在附件目录，都只含勾选的答卷
        assertTrue(exportFileBO.getFilename().endsWith(".zip"));
        List<String> entryNames = getEntryNames();
        assertEquals(Arrays.asList("附件/芋艿/附件_简历.pdf", "附件/未能导出的附件.txt"), entryNames.subList(1, 3));
        assertEquals("a.pdf", readEntry("附件/芋艿/附件_简历.pdf"));
        assertEquals("芋艿/附件_丢失.pdf", readEntry("附件/未能导出的附件.txt"));
        assertTrue(entryNames.get(0).matches("员工调研_答卷_\\d+\\.xlsx"));
        try (Workbook workbook = readWorkbookEntry(entryNames.get(0))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals(2, sheet.getLastRowNum());
            assertEquals(String.valueOf(answer.getId()), getText(sheet.getRow(2), 0));
        }
    }

    @Test
    public void testExportAnswerBundle_noAttachment() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m")));

        // 调用
        exportFile = answerQueryService.exportAnswerBundle(buildExportReqVO(false), USER_ID).getFile();
        // 断言：只有 Excel，且可以正常打开
        List<String> entryNames = getEntryNames();
        assertEquals(1, entryNames.size());
        try (Workbook workbook = readWorkbookEntry(entryNames.get(0))) {
            assertEquals(2, workbook.getSheetAt(0).getLastRowNum());
        }
    }

    @Test
    public void testExportAnswerBundle_deleteTempFile() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Collections.singletonList(
                file("简历.pdf", URL_PREFIX + "a.pdf"))));
        Set<String> tempFiles = getTempFiles();
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenThrow(new IllegalStateException("存储不可用"));

        // 调用，并断言异常
        assertThrows(IllegalStateException.class,
                () -> answerQueryService.exportAnswerBundle(buildExportReqVO(false), USER_ID));
        // 断言：没有残留的临时文件
        assertEquals(tempFiles, getTempFiles());
    }

    @Test
    public void testExportAnswerAttachment_template() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Arrays.asList(
                file("简历.pdf", URL_PREFIX + "a.pdf"), file("简历.pdf", URL_PREFIX + "b.pdf"))));
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(new byte[]{1});

        // 调用
        exportFile = answerQueryService.exportAnswerAttachment(SURVEY_ID, null,
                "../{submitDate}/{serialNo}_{sourceName}", USER_ID).getFile();
        // 断言
        assertEquals(Arrays.asList("20260110/1_简历.pdf", "20260110/1_简历_2.pdf"), getEntryNames());
    }

    @Test
    public void testExportAnswerAttachment_empty() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Collections.singletonList(
                file("丢失.pdf", URL_PREFIX + "f.pdf"))));

        // 调用，并断言异常：文件全部读取失败
        assertServiceException(() -> answerQueryService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ATTACHMENT_EMPTY);
    }

    @Test
    public void testGetCollectState_weekday() {
        // 准备参数：周一至周五 09:00-18:00；2026-12-28 为周一
        SurveyDO survey = buildCollectingSurvey(new SurveyDO.Collect().setAllowedWeekdays(Arrays.asList(1, 2, 3, 4, 5))
                .setDailyStartTime("09:00").setDailyEndTime("18:00"));
        LocalDateTime monday = LocalDateTime.of(2026, 12, 28, 10, 0);

        // 调用，并断言：周一可填
        assertEquals(SurveyCollectStateEnum.OPEN, answerQueryService.getCollectState(survey, monday).getState());

        // 调用
        SurveyCollectStateRespBO state = answerQueryService.getCollectState(survey, monday.plusDays(5));
        // 断言：周六不可填，提示开放星期与时段
        assertEquals(SurveyCollectStateEnum.NOT_IN_PERIOD, state.getState());
        assertEquals("当前不在可填写时段（开放时间：周一至周五 09:00-18:00）", state.getMessage());

        // 调用，并断言：优先使用设置的停止提示
        survey.getCollect().setClosedMessage("周末休息");
        assertEquals("周末休息", answerQueryService.getCollectState(survey, monday.plusDays(5)).getMessage());

        // 调用，并断言：已结束时，仍提示已结束
        survey.setEndTime(monday);
        assertEquals(SurveyCollectStateEnum.ENDED,
                answerQueryService.getCollectState(survey, monday.plusDays(5)).getState());
    }

    @Test
    public void testGetCollectState_dailyTime() {
        // 准备参数
        SurveyDO survey = buildCollectingSurvey(new SurveyDO.Collect().setDailyStartTime("09:00").setDailyEndTime("18:00"));
        LocalDateTime date = LocalDateTime.of(2026, 12, 28, 0, 0);

        // 调用，并断言：起止时间均包含在内
        assertEquals(SurveyCollectStateEnum.NOT_IN_PERIOD,
                answerQueryService.getCollectState(survey, date.withHour(8).withMinute(59)).getState());
        assertEquals(SurveyCollectStateEnum.OPEN,
                answerQueryService.getCollectState(survey, date.withHour(9)).getState());
        assertEquals(SurveyCollectStateEnum.OPEN,
                answerQueryService.getCollectState(survey, date.withHour(18)).getState());
        assertEquals(SurveyCollectStateEnum.NOT_IN_PERIOD,
                answerQueryService.getCollectState(survey, date.withHour(18).withMinute(1)).getState());
    }

    @Test
    public void testValidateShareOpen_notInPeriod() {
        // 准备参数：只开放昨天对应的星期
        int yesterday = LocalDateTime.now().minusDays(1).getDayOfWeek().getValue();
        SurveyDO survey = buildCollectingSurvey(new SurveyDO.Collect()
                .setAllowedWeekdays(Collections.singletonList(yesterday)).setClosedMessage("今天不开放"));

        // 调用，并断言异常
        assertServiceException(() -> answerQueryService.validateShareOpen(survey), SHARE_NOT_OPEN, "今天不开放");
    }

    @Test
    public void testIsCaptchaRequired() {
        // mock 数据：同一 IP 已提交 1 次
        answerMapper.insert(buildAnswer(VERSION).setUserIp("10.0.0.1"));
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setCaptchaEnabled(false).setCaptchaAfterCount(1);
        SurveyDO survey = buildCollectingSurvey(collect).setId(SURVEY_ID);

        // 调用，并断言：没有开启
        assertFalse(answerQueryService.isCaptchaRequired(survey, "10.0.0.1"));

        // 调用，并断言：没有设置触发次数时，每次都需要
        collect.setCaptchaEnabled(true).setCaptchaAfterCount(null);
        assertTrue(answerQueryService.isCaptchaRequired(survey, "10.0.0.2"));

        // 调用，并断言：同一 IP 达到触发次数后才需要
        collect.setCaptchaAfterCount(1);
        assertTrue(answerQueryService.isCaptchaRequired(survey, "10.0.0.1"));
        assertFalse(answerQueryService.isCaptchaRequired(survey, "10.0.0.2"));
        collect.setCaptchaAfterCount(2);
        assertFalse(answerQueryService.isCaptchaRequired(survey, "10.0.0.1"));
    }

    @Test
    public void testIsDeviceLimited() {
        // 准备参数
        String deviceId = IdUtil.fastSimpleUUID();
        Integer period = SurveyIpLimitPeriodEnum.TOTAL.getPeriod();
        SurveyDO.Collect collect = new SurveyDO.Collect().setDeviceLimitPeriod(period).setDeviceLimitCount(1);
        SurveyDO survey = buildCollectingSurvey(collect).setId(SURVEY_ID);

        // 调用，并断言：没有提交过
        assertFalse(answerQueryService.isDeviceLimited(survey, deviceId));

        // mock 数据：已占用 1 次
        String key = SurveyIpLimitRedisDAO.formatDeviceKey(SURVEY_ID, period, null, deviceId);
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 1, Duration.ofMinutes(1), () -> 0L));

        // 调用，并断言：达到上限，其它设备不受影响
        assertTrue(answerQueryService.isDeviceLimited(survey, deviceId));
        assertFalse(answerQueryService.isDeviceLimited(survey, IdUtil.fastSimpleUUID()));
        assertFalse(answerQueryService.isDeviceLimited(survey, null));

        // 调用，并断言：没有开启
        collect.setDeviceLimitPeriod(null).setDeviceLimitCount(null);
        assertFalse(answerQueryService.isDeviceLimited(survey, deviceId));
    }

    @Test
    public void testIsWechatLimited() {
        // 准备参数
        String openid = IdUtil.fastSimpleUUID();
        Integer period = SurveyIpLimitPeriodEnum.TOTAL.getPeriod();
        SurveyDO.Collect collect = new SurveyDO.Collect().setWechatAuthEnabled(true)
                .setWechatLimitPeriod(period).setWechatLimitCount(1);
        SurveyDO survey = buildCollectingSurvey(collect).setId(SURVEY_ID);

        // 调用，并断言：没有提交过
        assertFalse(answerQueryService.isWechatLimited(survey, openid));

        // mock 数据：已占用 1 次
        String key = SurveyIpLimitRedisDAO.formatWechatKey(SURVEY_ID, period, null, openid);
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 1, Duration.ofMinutes(1), () -> 0L));

        // 调用，并断言：达到上限，其它微信号不受影响
        assertTrue(answerQueryService.isWechatLimited(survey, openid));
        assertFalse(answerQueryService.isWechatLimited(survey, IdUtil.fastSimpleUUID()));
        assertFalse(answerQueryService.isWechatLimited(survey, null));

        // 调用，并断言：关闭微信授权后不再限次
        collect.setWechatAuthEnabled(false);
        assertFalse(answerQueryService.isWechatLimited(survey, openid));
    }

    @Test
    public void testGetForm_wechat() {
        // mock 数据
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);

        // 调用，并断言：没有设置时关闭
        SurveyFormRespVO respVO = answerQueryService.getForm(survey);
        assertFalse(respVO.getWechatOnly());
        assertFalse(respVO.getWechatAuthEnabled());

        // 调用，并断言：开启微信授权时，同时视为仅微信内可填
        survey.getCollect().setWechatAuthEnabled(true).setWechatShareTitle("标题").setWechatShareDesc("描述")
                .setWechatShareImage("/share.png");
        respVO = answerQueryService.getForm(survey);
        assertTrue(respVO.getWechatOnly());
        assertTrue(respVO.getWechatAuthEnabled());
        assertEquals("标题", respVO.getWechatShareTitle());
        assertEquals("描述", respVO.getWechatShareDesc());
        assertEquals("/share.png", respVO.getWechatShareImage());

        // 调用，并断言：内部问卷始终关闭
        respVO = answerQueryService.getForm(survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));
        assertFalse(respVO.getWechatOnly());
        assertFalse(respVO.getWechatAuthEnabled());
    }

    @Test
    public void testGetForm_ocrEnabled() {
        // mock 数据
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);

        // 调用，并断言：没有配置服务商
        assertFalse(answerQueryService.getForm(survey).getOcrEnabled());

        // mock 方法：已配置服务商
        when(ocrService.isEnabled()).thenReturn(true);

        // 调用，并断言
        assertTrue(answerQueryService.getForm(survey).getOcrEnabled());
    }

    @Test
    public void testGetForm_duration() {
        // mock 数据
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);

        // 调用，并断言：没有设置时为空
        SurveyFormRespVO respVO = answerQueryService.getForm(survey);
        assertNull(respVO.getAnswerTimeLimit());
        assertNull(respVO.getMinAnswerDuration());

        // 调用，并断言：返回答题限时与最短答题时长
        survey.getCollect().setAnswerTimeLimit(30).setMinAnswerDuration(60);
        respVO = answerQueryService.getForm(survey);
        assertEquals(30, respVO.getAnswerTimeLimit());
        assertEquals(60, respVO.getMinAnswerDuration());
    }

    @Test
    public void testGetForm_i18n() {
        // mock 数据
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);
        SurveyI18nConfig i18n = new SurveyI18nConfig().setDefaultLocale("zh-CN").setLocales(Arrays.asList("zh-CN", "en-US"))
                .setTranslations(Collections.singletonMap("en-US", new SurveyLocaleTranslation().setTitle("Survey")
                        .setQuestions(Collections.singletonMap("q_1", new SurveyQuestionTranslation().setTitle("Gender")
                                .setOptions(Collections.singletonMap("m", "Male"))))));
        when(versionService.getSchema(eq(SURVEY_ID), eq(VERSION))).thenReturn(buildSchema(VERSION).setI18n(i18n));

        // 调用，并断言：完整返回多语言，原文不变
        SurveySchema schema = answerQueryService.getForm(survey).getSchema();
        assertEquals(i18n, schema.getI18n());
        assertEquals("性别", getQuestion(schema, "q_1").getTitle());
    }

    @Test
    public void testGetForm_switchScreen() {
        // mock 数据：关闭切屏监测，但残留了上限
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PRIVATE, false, true, false);
        survey.getCollect().setMaxSwitchScreenCount(3);

        // 调用，并断言：不返回上限
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, 100L, null);
        assertFalse(respVO.getSwitchScreenMonitorEnabled());
        assertNull(respVO.getMaxSwitchScreenCount());
        assertNull(respVO.getDraftSwitchScreenCount());

        // mock 数据：开启切屏监测，草稿还没有填写答案
        survey.getCollect().setSwitchScreenMonitorEnabled(true);
        answerDraftRedisDAO.save(SURVEY_ID, "u:100", new SurveyAnswerDraftRedisDAO.DraftData().setVersion(VERSION)
                .setAnswers(map()).setSwitchScreenCount(2).setSavedAt(LocalDateTime.now()));

        // 调用，并断言：恢复已累计的切屏次数
        respVO = answerQueryService.getForm(survey, 100L, null);
        assertTrue(respVO.getSwitchScreenMonitorEnabled());
        assertEquals(3, respVO.getMaxSwitchScreenCount());
        assertEquals(2, respVO.getDraftSwitchScreenCount());
        assertNull(respVO.getDraftAnswers());
    }

    @Test
    public void testGetForm_submitConfirm() {
        // mock 数据
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);

        // 调用，并断言：没有开启时，不返回已填写的提示语
        survey.getCollect().setSubmitConfirmMessage("提交后不能修改");
        SurveyFormRespVO respVO = answerQueryService.getForm(survey);
        assertFalse(respVO.getSubmitConfirmEnabled());
        assertNull(respVO.getSubmitConfirmMessage());

        // 调用，并断言：已开启
        survey.getCollect().setSubmitConfirmEnabled(true);
        respVO = answerQueryService.getForm(survey);
        assertTrue(respVO.getSubmitConfirmEnabled());
        assertEquals("提交后不能修改", respVO.getSubmitConfirmMessage());
    }

    @Test
    public void testGetForm_draft() {
        // mock 数据：上次提交的答卷，以及之后暂存的草稿；草稿中含已删除的题目
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PRIVATE, false, true, true);
        insertAnswer(buildAnswer(VERSION, "q_4", "上次"));
        saveDraft("u:100", "q_4", "草稿", "q_old", choice("o1"));

        // 调用
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, 100L, null);
        // 断言：优先恢复草稿，过滤已删除的题目
        assertTrue(respVO.getTempSaveEnabled());
        assertDraft(respVO, SurveyDraftSourceEnum.DRAFT, map("q_4", "草稿"), 60);

        // 调用，并断言：草稿不会串到其他填写人，也不返回给未识别的访问
        assertDraft(answerQueryService.getForm(survey, 101L, null), null, null, null);
        SurveyFormRespVO publicRespVO = answerQueryService.getForm(survey);
        assertFalse(publicRespVO.getTempSaveEnabled());
        assertDraft(publicRespVO, null, null, null);

        // mock 数据：草稿只剩已删除的题目
        saveDraft("u:100", "q_old", choice("o1"));

        // 调用，并断言：改为回填上次答卷
        assertDraft(answerQueryService.getForm(survey, 100L, null),
                SurveyDraftSourceEnum.LAST_ANSWER, map("q_4", "上次"), null);
    }

    @Test
    public void testGetForm_draftDisabled() {
        // mock 数据：曾经暂存草稿，之后关闭了暂存
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PRIVATE, false, false, false);
        insertAnswer(buildAnswer(VERSION, "q_4", "上次"));
        saveDraft("u:100", "q_4", "草稿");

        // 调用
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, 100L, null);
        // 断言：两个开关都关闭时，不返回预填答案
        assertFalse(respVO.getTempSaveEnabled());
        assertDraft(respVO, null, null, null);
    }

    @Test
    public void testGetForm_draftWhitelist() {
        // mock 数据
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.WHITELIST, false, true, true);
        SurveyRespondentDO respondent = new SurveyRespondentDO().setId(200L);
        insertAnswer(buildAnswer(VERSION, "q_4", "上次").setUserId(null).setRespondentId(200L));
        insertAnswer(buildAnswer(VERSION, "q_4", "他人").setUserId(null).setRespondentId(201L));

        // 调用，并断言：没有草稿时，回填该对象上次提交的答卷
        assertDraft(answerQueryService.getForm(survey, null, respondent),
                SurveyDraftSourceEnum.LAST_ANSWER, map("q_4", "上次"), null);

        // mock 数据：暂存草稿
        saveDraft("r:200", "q_4", "草稿");

        // 调用，并断言：优先恢复草稿
        assertDraft(answerQueryService.getForm(survey, null, respondent),
                SurveyDraftSourceEnum.DRAFT, map("q_4", "草稿"), 60);
    }

    @Test
    public void testGetForm_draftWechat() {
        // mock 数据：公开问卷，开启微信授权；该微信号与其它微信号各提交过答卷
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, true, true);
        survey.getCollect().setWechatAuthEnabled(true);
        insertAnswer(buildAnswer(OLD_VERSION, "q_4", "更早").setUserId(null).setRespondentId(200L));
        insertAnswer(buildAnswer(VERSION, "q_4", "上次").setUserId(null).setRespondentId(200L));
        insertAnswer(buildAnswer(VERSION, "q_4", "他人").setUserId(null).setRespondentId(201L));
        // mock 方法
        when(respondentService.getRespondentByExtKey(eq(SURVEY_ID), eq("wx:openid")))
                .thenReturn(new SurveyRespondentDO().setId(200L));

        // 调用
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, null, null, "openid");
        // 断言：没有草稿时，回填该微信号最近提交的答卷
        assertTrue(respVO.getTempSaveEnabled());
        assertDraft(respVO, SurveyDraftSourceEnum.LAST_ANSWER, map("q_4", "上次"), null);

        // mock 数据：暂存草稿
        saveDraft(SurveyAnswerDraftRedisDAO.buildWechatIdentity("openid"), "q_4", "草稿");

        // 调用，并断言：优先恢复草稿
        assertDraft(answerQueryService.getForm(survey, null, null, "openid"),
                SurveyDraftSourceEnum.DRAFT, map("q_4", "草稿"), 60);

        // 调用，并断言：首次填写的微信号没有填报对象，不会串到其他人的草稿与答卷
        respVO = answerQueryService.getForm(survey, null, null, "other");
        assertTrue(respVO.getTempSaveEnabled());
        assertDraft(respVO, null, null, null);

        // 调用，并断言：没有微信授权时，不能暂存与回填
        respVO = answerQueryService.getForm(survey);
        assertFalse(respVO.getTempSaveEnabled());
        assertDraft(respVO, null, null, null);
    }

    @Test
    public void testGetForm_draftWechatAnonymous() {
        // mock 数据：匿名问卷；改为匿名之前，该微信号提交过实名答卷
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, true, true, true);
        survey.getCollect().setWechatAuthEnabled(true);
        insertAnswer(buildAnswer(OLD_VERSION, "q_4", "上次").setUserId(null).setRespondentId(200L));
        // mock 方法
        when(respondentService.getRespondentByExtKey(eq(SURVEY_ID), eq("wx:openid")))
                .thenReturn(new SurveyRespondentDO().setId(200L));

        // 调用
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, null, null, "openid");
        // 断言：不回填上次答卷，也不查询填报对象；仍然可以暂存
        assertTrue(respVO.getTempSaveEnabled());
        assertDraft(respVO, null, null, null);
        verify(respondentService, never()).getRespondentByExtKey(any(), any());

        // mock 数据：暂存草稿
        saveDraft(SurveyAnswerDraftRedisDAO.buildWechatIdentity("openid"), "q_4", "草稿");

        // 调用，并断言：可以恢复草稿
        assertDraft(answerQueryService.getForm(survey, null, null, "openid"),
                SurveyDraftSourceEnum.DRAFT, map("q_4", "草稿"), 60);
    }

    @Test
    public void testGetForm_lastAnswer() {
        // mock 数据：最近一份已作废，取之前最新的有效答卷；历史版本中有已删除的题目
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PRIVATE, false, false, true);
        insertAnswer(buildAnswer(OLD_VERSION, "q_3", 6));
        insertAnswer(buildAnswer(OLD_VERSION, "q_3", 9, "q_old", choice("o1")));
        insertAnswer(buildAnswer(VERSION, "q_3", 1).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));

        // 调用
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, 100L, null);
        // 断言
        assertFalse(respVO.getTempSaveEnabled());
        assertDraft(respVO, SurveyDraftSourceEnum.LAST_ANSWER, map("q_3", 9), null);
    }

    @Test
    public void testGetForm_lastAnswerAnonymous() {
        // mock 数据：匿名问卷，提交时仍保存了用户编号
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PRIVATE, true, true, true);
        insertAnswer(buildAnswer(VERSION, "q_4", "上次").setAnonymous(true));

        // 调用
        SurveyFormRespVO respVO = answerQueryService.getForm(survey, 100L, null);
        // 断言：不回填上次答卷，仍然可以暂存
        assertTrue(respVO.getTempSaveEnabled());
        assertDraft(respVO, null, null, null);
    }

    @Test
    public void testGetForm_draftRandomNumber() {
        // mock 数据：问卷包含随机编号题，上次答卷已生成编号
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PRIVATE, false, false, true);
        SurveySchema schema = new SurveySchema().setQuestions(Arrays.asList(
                new SurveyQuestion().setKey("q_4").setType("input_textarea").setTitle("建议"),
                new SurveyQuestion().setKey("q_code").setType("random_number").setTitle("编号")));
        when(versionService.getSchema(any(), any())).thenReturn(schema);
        insertAnswer(buildAnswer(VERSION, "q_4", "上次", "q_code", "BM-1"));

        // 调用，并断言：不回填编号，每次提交重新生成
        assertDraft(answerQueryService.getForm(survey, 100L, null),
                SurveyDraftSourceEnum.LAST_ANSWER, map("q_4", "上次"), null);
    }

    @Test
    public void testGetForm_voteStats() {
        // mock 数据：q_1 展示票数，q_2 展示占比，q_3 不是选择题
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);
        mockVoteQuestions();
        // mock 方法：q_2 还没有人作答
        when(statisticsService.getVoteStatList(eq(SURVEY_ID), eq(Arrays.asList("q_1", "q_2")))).thenReturn(Arrays.asList(
                new SurveyQuestionStatRespVO().setQuestionKey("q_1").setAnswerCount(25L).setOptions(Arrays.asList(
                        new SurveyQuestionStatRespVO.Option().setKey("m").setCount(25L),
                        new SurveyQuestionStatRespVO.Option().setKey("f").setCount(0L))),
                new SurveyQuestionStatRespVO().setQuestionKey("q_2").setAnswerCount(0L)));

        // 调用
        Map<String, SurveyFormRespVO.QuestionVoteStat> voteStats = answerQueryService.getForm(survey).getVoteStats();
        // 断言：只返回聚合数字，没有作答时为 0 与空 Map
        assertEquals(new HashSet<>(Arrays.asList("q_1", "q_2")), voteStats.keySet());
        assertEquals(new SurveyFormRespVO.QuestionVoteStat().setTotal(25)
                .setCounts(Collections.singletonMap("m", 25)), voteStats.get("q_1"));
        assertEquals(new SurveyFormRespVO.QuestionVoteStat().setTotal(0)
                .setCounts(Collections.emptyMap()), voteStats.get("q_2"));
    }

    @Test
    public void testGetForm_voteStatsAnonymous() {
        // mock 数据：匿名问卷残留了实时票数的设置
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, true, false, false);
        mockVoteQuestions();
        mockAnonymous(true);

        // 调用，并断言：不下发，也不统计
        assertNull(answerQueryService.getForm(survey).getVoteStats());
        verifyNoInteractions(statisticsService);
    }

    @Test
    public void testGetForm_voteStatsDisabled() {
        // mock 数据：没有题目开启实时票数
        SurveyDO survey = buildFormSurvey(SurveyAccessModeEnum.PUBLIC, false, false, false);

        // 调用，并断言
        assertNull(answerQueryService.getForm(survey).getVoteStats());
        verifyNoInteractions(statisticsService);
    }

    @Test
    public void testGetSimpleUserList() {
        // mock 方法：第二个用户没有部门
        when(adminUserApi.getUserListByStatus(eq(CommonStatusEnum.ENABLE.getStatus()))).thenReturn(Arrays.asList(
                new AdminUserRespDTO().setId(1L).setNickname("张三").setDeptId(10L)
                        .setMobile("13800138000").setEmail("zhangsan@iocoder.cn"),
                new AdminUserRespDTO().setId(2L).setNickname("李四")));

        // 调用
        List<SurveyPortalUserSimpleRespVO> users = answerQueryService.getSimpleUserList();
        // 断言：只包含昵称与部门，不包含联系方式
        assertEquals(Arrays.asList(
                new SurveyPortalUserSimpleRespVO().setId(1L).setNickname("张三").setDeptId(10L).setDeptName("研发部"),
                new SurveyPortalUserSimpleRespVO().setId(2L).setNickname("李四")), users);
        String json = JsonUtils.toJsonString(users);
        assertFalse(json.contains("13800138000"));
        assertFalse(json.contains("zhangsan@iocoder.cn"));
    }

    @Test
    public void testGetSimpleDeptList() {
        // mock 方法：包含已停用的部门
        when(deptApi.getChildDeptList(eq(0L))).thenReturn(Arrays.asList(
                new DeptRespDTO().setId(100L).setName("总公司").setParentId(0L)
                        .setStatus(CommonStatusEnum.ENABLE.getStatus()),
                new DeptRespDTO().setId(101L).setName("研发部").setParentId(100L)
                        .setStatus(CommonStatusEnum.ENABLE.getStatus()),
                new DeptRespDTO().setId(102L).setName("已停用").setParentId(100L)
                        .setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用，并断言
        assertEquals(Arrays.asList(
                new SurveyPortalDeptSimpleRespVO().setId(100L).setName("总公司").setParentId(0L),
                new SurveyPortalDeptSimpleRespVO().setId(101L).setName("研发部").setParentId(100L)),
                answerQueryService.getSimpleDeptList());
    }

    private void mockVoteQuestions() {
        SurveySchema schema = buildSchema(VERSION);
        schema.getQuestions().get(0).setProps(map("showVoteCount", true));
        schema.getQuestions().get(1).setProps(map("showVotePercent", true));
        schema.getQuestions().get(2).setProps(map("showVoteCount", true));
        when(versionService.getSchema(any(), any())).thenReturn(schema);
    }

    private static SurveyDO buildCollectingSurvey(SurveyDO.Collect collect) {
        return SurveyDO.builder().id(SURVEY_ID).version(VERSION).status(SurveyStatusEnum.COLLECTING.getStatus())
                .answerCount(0).maxAnswerCount(0).collect(collect).build();
    }

    /**
     * 构建填报的问卷；单测共用一个内存 Redis，清空该问卷上个用例的草稿
     */
    private SurveyDO buildFormSurvey(SurveyAccessModeEnum accessMode, boolean anonymous,
                                     boolean tempSaveEnabled, boolean fillLastAnswer) {
        answerDraftRedisDAO.delete(SURVEY_ID, "u:100");
        answerDraftRedisDAO.delete(SURVEY_ID, "r:200");
        answerDraftRedisDAO.delete(SURVEY_ID, SurveyAnswerDraftRedisDAO.buildWechatIdentity("openid"));
        when(versionService.getVersion(eq(SURVEY_ID), eq(VERSION))).thenReturn(buildVersions(anonymous).get(0));
        return SurveyDO.builder().id(SURVEY_ID).code("aB3dE6gH").version(VERSION).anonymous(anonymous)
                .accessMode(accessMode.getMode()).collect(new SurveyDO.Collect()
                        .setTempSaveEnabled(tempSaveEnabled).setFillLastAnswer(fillLastAnswer)).build();
    }

    private void saveDraft(String identity, Object... answers) {
        answerDraftRedisDAO.save(SURVEY_ID, identity, new SurveyAnswerDraftRedisDAO.DraftData().setVersion(OLD_VERSION)
                .setAnswers(map(answers)).setDuration(60).setSavedAt(LocalDateTime.now()));
    }

    private static void assertDraft(SurveyFormRespVO respVO, SurveyDraftSourceEnum source,
                                    Map<String, Object> answers, Integer duration) {
        assertEquals(source != null ? source.getSource() : null, respVO.getDraftSource());
        assertEquals(answers, respVO.getDraftAnswers());
        assertEquals(duration, respVO.getDraftDuration());
    }

    private void mockAnonymous(boolean anonymous) {
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(anonymous));
    }

    private SurveyAnswerDO insertAnswer(SurveyAnswerDO answer) {
        answerMapper.insert(answer);
        return answer;
    }

    /**
     * 插入回收站中的答卷，并指定删除时间
     */
    private SurveyAnswerDO insertRecycledAnswer(SurveyAnswerDO answer, LocalDateTime deleteTime) {
        answer.setUpdateTime(deleteTime);
        answerMapper.insert(answer);
        new JdbcTemplate(dataSource).update("UPDATE survey_answer SET deleted = TRUE, update_time = ? WHERE id = ?",
                deleteTime, answer.getId());
        return answer;
    }

    private static SurveyAnswerRecyclePageReqVO buildRecyclePageReqVO() {
        return new SurveyAnswerRecyclePageReqVO().setSurveyId(SURVEY_ID);
    }

    private static SurveyAnswerPageReqVO buildPageReqVO(String filters) {
        return new SurveyAnswerPageReqVO().setSurveyId(SURVEY_ID).setFilters(filters);
    }

    private static String filter(String questionKey, String operator, String value) {
        return JsonUtils.toJsonString(map("questionKey", questionKey, "operator", operator, "value", value));
    }

    private static String rangeFilter(String questionKey, String columnKey, String value, String value2) {
        return JsonUtils.toJsonString(map("questionKey", questionKey, "columnKey", columnKey, "operator", "between",
                "value", value, "value2", value2));
    }

    private void assertFilter(String filters, SurveyAnswerDO... expected) {
        assertFilterLogic("[" + filters + "]", null, expected);
    }

    private void assertFilterInvalid(String filters) {
        ServiceException exception = assertThrows(ServiceException.class,
                () -> answerQueryService.getAnswerPage(buildPageReqVO(filters), USER_ID), filters);
        assertEquals(ANSWER_FILTER_INVALID.getCode(), exception.getCode());
    }

    private void assertSyncAnswer(LocalDateTime startTime, LocalDateTime endTime, SurveyAnswerDO... expected) {
        assertSyncAnswer(new SurveyOpenSyncAnswerPageReqVO().setStartTime(startTime).setEndTime(endTime), expected);
    }

    private void assertSyncAnswer(SurveyOpenSyncAnswerPageReqVO reqVO, SurveyAnswerDO... expected) {
        PageResult<SurveyOpenSyncAnswerRespVO> pageResult = answerQueryService.getSyncAnswerPage(SURVEY_ID, reqVO);
        assertEquals(expected.length, pageResult.getTotal());
        assertEquals(convertList(Arrays.asList(expected), SurveyAnswerDO::getId),
                convertList(pageResult.getList(), SurveyOpenSyncAnswerRespVO::getId));
    }

    private static void assertAnonymous(SurveyAnswerRespVO respVO) {
        assertTrue(respVO.getAnonymous());
        assertNull(respVO.getUserId());
        assertNull(respVO.getUserName());
        assertNull(respVO.getDeptId());
        assertNull(respVO.getDeptName());
        assertNull(respVO.getChannelCode());
        assertNull(respVO.getUserIp());
        assertNull(respVO.getUserAgent());
        assertNull(respVO.getIpRegion());
        assertNull(respVO.getOs());
        assertNull(respVO.getBrowser());
        assertNull(respVO.getStartTime());
        assertNull(respVO.getExtValue());
        assertEquals(respVO.getEndTime().toLocalDate().atStartOfDay(), respVO.getEndTime());
    }

    private void mockAnswerList(SurveyAnswerRespVO... answerList) {
        Map<Long, SurveyAnswerRespVO> answerMap = new LinkedHashMap<>();
        Arrays.asList(answerList).forEach(answer -> answerMap.put(answer.getId(), answer));
        doReturn(new ArrayList<>(answerMap.keySet())).when(answerQueryService).getAnswerIdList(any());
        doAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return convertList(ids, answerMap::get);
        }).when(answerQueryService).getAnswerList(any());
    }

    private static SurveyQuestion getQuestion(SurveySchema schema, String key) {
        return CollUtil.findOne(schema.getQuestions(), question -> key.equals(question.getKey()));
    }

    private static SurveyOption getOption(SurveyQuestion question, String key) {
        return CollUtil.findOne(question.getOptions(), option -> key.equals(option.getKey()));
    }

    private static SurveyAnswerRespVO buildRespVO(Long id, Integer version, Object... answers) {
        return new SurveyAnswerRespVO().setId(id).setVersion(version).setChannelCode("default")
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus())
                .setAnswers(map(answers)).setUserName("芋艿").setDeptName("研发部")
                .setStartTime(SUBMIT_TIME).setEndTime(SUBMIT_TIME).setDuration(120);
    }

    private static SurveyAnswerExportReqVO buildExportReqVO(boolean expandMultiple) {
        SurveyAnswerExportReqVO reqVO = new SurveyAnswerExportReqVO().setExpandMultiple(expandMultiple);
        reqVO.setSurveyId(SURVEY_ID);
        return reqVO;
    }

    /**
     * 导出 Excel，再读取
     */
    private Workbook exportExcel(SurveyAnswerExportReqVO reqVO) throws IOException {
        FileUtil.del(exportFile);
        exportFile = answerQueryService.exportAnswerExcel(reqVO, USER_ID).getFile();
        return readWorkbook(exportFile);
    }

    private static Workbook readWorkbook(File file) throws IOException {
        return WorkbookFactory.create(new ByteArrayInputStream(FileUtil.readBytes(file)));
    }

    /**
     * 读取两级表头之后的数据行；数值单元格为 Double，其余为文本
     */
    private static List<List<Object>> getRows(Workbook workbook) {
        Sheet sheet = workbook.getSheetAt(0);
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 2; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            List<Object> cells = new ArrayList<>();
            for (int j = 0; j < sheet.getRow(0).getLastCellNum(); j++) {
                Cell cell = row.getCell(j);
                if (cell != null && cell.getCellType() == CellType.NUMERIC) {
                    cells.add(cell.getNumericCellValue());
                } else {
                    cells.add(getText(row, j));
                }
            }
            rows.add(cells);
        }
        return rows;
    }

    private static Map<String, Object> file(String name, String url) {
        return map("name", name, "url", url, "size", 1);
    }

    /**
     * 读取两级表头，Key 为「一级|二级」；合并单元格的空白由左侧补齐
     */
    private static Map<String, Integer> getColumns(Sheet sheet) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        String title = "";
        for (int i = 0; i < sheet.getRow(0).getLastCellNum(); i++) {
            String current = getText(sheet.getRow(0), i);
            title = current.isEmpty() ? title : current;
            String subTitle = getText(sheet.getRow(1), i);
            columns.put(title + "|" + (subTitle.isEmpty() ? title : subTitle), i);
        }
        return columns;
    }

    private static String getText(Row row, Map<String, Integer> columns, String title, String subTitle) {
        Integer index = columns.get(title + "|" + subTitle);
        assertNotNull(index, () -> title + "|" + subTitle + " 不在表头 " + columns.keySet());
        return getText(row, index);
    }

    private static String getText(Row row, int index) {
        Cell cell = row.getCell(index);
        return cell != null ? cell.getStringCellValue() : "";
    }

    private List<String> getEntryNames() throws IOException {
        try (ZipFile zipFile = new ZipFile(exportFile)) {
            return convertList(Collections.list(zipFile.entries()), ZipEntry::getName);
        }
    }

    private Workbook readWorkbookEntry(String name) throws IOException {
        return WorkbookFactory.create(new ByteArrayInputStream(
                ZipUtil.unzipFileBytes(exportFile, StandardCharsets.UTF_8, name)));
    }

    private static Set<String> getTempFiles() {
        String[] names = FileUtil.getTmpDir().list((dir, name) -> name.startsWith("survey-export-"));
        return new HashSet<>(Arrays.asList(names));
    }

    private String readEntry(String name) {
        return new String(ZipUtil.unzipFileBytes(exportFile, StandardCharsets.UTF_8, name), StandardCharsets.UTF_8);
    }

}
