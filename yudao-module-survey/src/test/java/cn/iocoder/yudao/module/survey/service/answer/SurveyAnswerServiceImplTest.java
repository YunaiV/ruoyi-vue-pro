package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ZipUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerColumnRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySubmitOutcomeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.open.SurveyPublicService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTargetServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyMergedQuestionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.VERSION;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.choice;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyAnswerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@ExtendWith(OutputCaptureExtension.class)
@Import({SurveyAnswerServiceImpl.class, SurveyServiceImpl.class, SurveyTargetServiceImpl.class,
        SurveyOptionQuotaServiceImpl.class, SurveyIpLimitRedisDAO.class, SurveyProperties.class,
        SurveyTestData.TenantConfiguration.class})
@MockitoBean(types = {SurveyGroupService.class, SurveyTemplateService.class, SurveyAiClient.class,
        NotifyMessageSendApi.class})
public class SurveyAnswerServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID = 1L;
    private static final String URL_PREFIX = "http://127.0.0.1:48080/admin-api/infra/file/4/get/20260110/";
    private static final SurveySlot SLOT_A = SurveySlotKeyUtils.option("q_radio", "a");
    private static final SurveySlot SLOT_B = SurveySlotKeyUtils.option("q_radio", "b");

    @MockitoSpyBean
    private SurveyAnswerServiceImpl answerService;
    @Resource
    private SurveyOptionQuotaServiceImpl optionQuotaService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyTargetMapper targetMapper;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyStatisticsService statisticsService;
    @MockitoBean
    private SurveyWebhookLogService webhookLogService;
    @MockitoBean
    private SurveyPublicService publicService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private MailSendApi mailSendApi;
    @MockitoBean
    private WebProperties webProperties;

    /**
     * 已提交的答卷，及其占用的名额与填报对象；由 {@link #createSubmittedAnswer()} 准备
     */
    private SurveyDO submittedSurvey;
    private SurveyOptionQuotaDO quotaA;
    private SurveyOptionQuotaDO quotaB;
    private SurveyTargetDO submittedTarget;
    private SurveyAnswerDO submittedAnswer;
    /**
     * 导出的文件，用例结束后删除
     */
    private File exportFile;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        mockAnonymous(false);
        // SURVEY_ID 使用多题型、多版本的内容，其余问卷使用提交答卷的内容
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> SURVEY_ID.equals(invocation.getArgument(0))
                ? buildSchema(invocation.getArgument(1)) : buildSchema());
        when(versionService.getSchemaList(eq(SURVEY_ID))).thenReturn(
                Arrays.asList(buildSchema(VERSION), buildSchema(OLD_VERSION)));
        when(versionService.getMergedQuestionMap(eq(SURVEY_ID))).thenReturn(
                SurveyMergedQuestionUtils.mergeQuestionMap(buildVersions(false), SurveyAnswerTestData::buildSchema));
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
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    // ========== 答卷管理 ==========

    @Test
    public void testGetAnswerPage_success() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_3", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("x")));
        insertAnswer(buildAnswer(VERSION).setSurveyId(2048L)); // 其它问卷
        insertAnswer(buildAnswer(VERSION).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // 准备参数
        SurveyAnswerPageReqVO reqVO = buildPageReqVO(null).setStatus(SurveyAnswerStatusEnum.VALID.getStatus());

        // 调用
        PageResult<SurveyAnswerRespVO> page = answerService.getAnswerPage(reqVO, USER_ID);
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
    }

    @Test
    public void testGetAnswerPage_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerService.getAnswerPage(buildPageReqVO(null), USER_ID),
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
        assertFilter("{\"questionKey\":\"q_5\",\"rowKey\":\"r2\",\"op\":\"gte\",\"value\":\"4\"}", second);

        // 调用，并断言：多个条件取交集
        assertFilter(filter("q_2", "eq", "q") + "," + filter("q_3", "gte", "9"), first);
        assertFilter(filter("q_1", "eq", "f") + "," + filter("q_3", "gte", "9"));

        // 调用，并断言：系统键
        assertFilter(filter("$channel", "eq", "default"), second, first);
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
        PageResult<SurveyAnswerRespVO> page = answerService.getAnswerPage(reqVO, USER_ID);
        // 断言：先筛选再分页，总数为筛选后的数量
        assertEquals((long) expectedIds.size(), page.getTotal());
        assertEquals(expectedIds.subList(250, expectedIds.size()),
                convertList(page.getList(), SurveyAnswerRespVO::getId));

        // 调用，并断言：导出使用相同的筛选与顺序
        assertEquals(expectedIds, answerService.getAnswerIdList(reqVO, 1000));
        assertEquals(expectedIds.subList(0, 3), answerService.getAnswerIdList(reqVO, 3));
    }

    @Test
    public void testGetAnswerPage_filterOnlyValid() {
        // mock 数据：作废的答卷不参与按题筛选
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        String filters = "[" + filter("q_1", "eq", "m") + "]";

        // 调用，并断言
        assertEquals(0L, answerService.getAnswerPage(buildPageReqVO(filters), USER_ID).getTotal());
        assertEquals(0L, answerService.getAnswerPage(buildPageReqVO(filters)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()), USER_ID).getTotal());
    }

    @Test
    public void testGetAnswerPage_filterInvalid() {
        // 准备参数
        String tooMany = "[" + String.join(",", Collections.nCopies(6, filter("q_1", "eq", "m"))) + "]";

        // 调用，并断言异常
        assertFilterInvalid(tooMany);
        assertFilterInvalid("[" + filter("q_1", "<>", "m") + "]");
        assertFilterInvalid("[" + filter("q_1", "gte", "m") + "]");
        assertFilterInvalid("[" + filter("q_99", "eq", "m") + "]");
        assertFilterInvalid("[" + filter("q_1", "eq", "") + "]");
        assertFilterInvalid("[" + filter("q_3", "gte", "abc") + "]");
        assertFilterInvalid("not json");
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
        List<SurveyAnswerRespVO> list = answerService.getAnswerPage(reqVO, USER_ID).getList();
        // 断言：时间条件按天取整，同一天内按提交标识排序
        assertEquals(Arrays.asList(nextDay.getId(), first.getId(), second.getId()),
                convertList(list, SurveyAnswerRespVO::getId));
        // 断言：身份信息全部为空，时间只到天
        for (SurveyAnswerRespVO respVO : list) {
            assertAnonymous(respVO);
        }
        verify(adminUserApi, never()).getUserMap(argThat(ids -> ids.contains(100L)));

        // 调用，并断言：忽略渠道条件，避免借此推断填写人
        assertEquals(3L, answerService.getAnswerPage(buildPageReqVO(null).setChannelCode("team01"), USER_ID).getTotal());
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
        SurveyAnswerDetailRespVO detail = answerService.getAnswer(second.getId(), USER_ID);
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
        SurveyAnswerDetailRespVO detail = answerService.getAnswer(answer.getId(), USER_ID);
        // 断言：得分 10，维度得分率 100%
        assertNull(detail.getPrevId());
        assertEquals(prev.getId(), detail.getNextId());
        assertEquals(13, detail.getSchema().getQuestions().size());
        assertEquals(0, BigDecimal.TEN.compareTo(detail.getEvaluation().getTotal()));
        assertEquals("优秀", detail.getEvaluation().getLevelName());
        SurveyAnswerDetailRespVO.Dimension dimension = detail.getEvaluation().getDimensions().get(0);
        assertEquals(0, new BigDecimal("100").compareTo(dimension.getRate()));
        assertEquals("优秀", dimension.getLevelName());
        verify(permissionService).validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID));
    }

    @Test
    public void testGetAnswer_notExists() {
        // 调用，并断言
        assertNull(answerService.getAnswer(1L, USER_ID));
    }

    @Test
    public void testGetAnswerDetailList_otherSurveyIgnored() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));

        // 调用
        List<SurveyAnswerDetailRespVO> list = answerService.getAnswerDetailList(SURVEY_ID,
                Arrays.asList(otherAnswer.getId(), answer.getId()), USER_ID);
        // 断言
        assertEquals(Collections.singletonList(answer.getId()),
                convertList(list, SurveyAnswerDetailRespVO::getId));
    }

    @Test
    public void testGetAnswerColumnList_success() {
        // 调用
        List<SurveyAnswerColumnRespVO> columns = answerService.getAnswerColumnList(SURVEY_ID, USER_ID);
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
    public void testUpdateAnswerStatusList_invalid() {
        // mock 数据
        SurveyAnswerDO success = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO skipped = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO rejected = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO error = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        doReturn(true).when(answerService).invalidAnswer(eq(success.getId()), eq("重复"));
        doReturn(false).when(answerService).invalidAnswer(eq(skipped.getId()), eq("重复"));
        doThrow(exception(ANSWER_NOT_EXISTS)).when(answerService).invalidAnswer(eq(rejected.getId()), eq("重复"));
        doThrow(new IllegalStateException("数据库异常")).when(answerService).invalidAnswer(eq(error.getId()), eq("重复"));

        // 调用：入参乱序
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                error.getId(), rejected.getId(), skipped.getId(), success.getId());
        // 断言：单份失败不影响其它，失败条目按编号升序，内部错误不外泄
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getSkipped());
        assertEquals(Arrays.asList(rejected.getId(), error.getId()),
                convertList(respVO.getFailures(), SurveyAnswerUpdateStatusRespVO.Failure::getId));
        assertEquals(ANSWER_NOT_EXISTS.getMsg(), respVO.getFailures().get(0).getMessage());
        assertFalse(JsonUtils.toJsonString(respVO).contains("数据库异常"));
        verify(permissionService).validateSurveyWritable(eq(SURVEY_ID), eq(USER_ID));
    }

    @Test
    public void testUpdateAnswerStatusList_orderById() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        doReturn(true).when(answerService).invalidAnswer(anyLong(), eq("重复"));

        // 调用：编号乱序且有重复
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                third.getId(), first.getId(), second.getId(), third.getId());
        // 断言：每份只处理一次，按编号升序
        assertEquals(3, respVO.getSuccess());
        InOrder inOrder = inOrder(answerService);
        inOrder.verify(answerService).invalidAnswer(eq(first.getId()), eq("重复"));
        inOrder.verify(answerService).invalidAnswer(eq(second.getId()), eq("重复"));
        inOrder.verify(answerService).invalidAnswer(eq(third.getId()), eq("重复"));
        verify(answerService, times(3)).invalidAnswer(anyLong(), any());
    }

    @Test
    public void testUpdateAnswerStatusList_restoreScreened() {
        // mock 数据
        SurveyAnswerDO screened = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()));
        SurveyAnswerDO invalid = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // mock 方法
        doThrow(exception(ANSWER_SCREENED_CANNOT_RESTORE)).when(answerService).restoreAnswer(eq(screened.getId()), any());
        doReturn(true).when(answerService).restoreAnswer(eq(invalid.getId()), any());

        // 调用
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.VALID, null,
                screened.getId(), invalid.getId());
        // 断言
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getFailures().size());
        assertEquals(ANSWER_SCREENED_CANNOT_RESTORE.getMsg(), respVO.getFailures().get(0).getMessage());
    }

    @Test
    public void testUpdateAnswerStatusList_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(2048L), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常：混入无权限的问卷时整批拒绝
        assertServiceException(() -> updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                answer.getId(), otherAnswer.getId()), SURVEY_NO_PERMISSION);
        verify(answerService, never()).invalidAnswer(anyLong(), any());
    }

    @Test
    public void testDeleteAnswer_success() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));

        // mock 方法
        doNothing().when(answerService).deleteAnswerAndRelease(eq(answer.getId()));

        // 调用
        answerService.deleteAnswer(answer.getId(), USER_ID);
        // 断言
        verify(permissionService).validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID));
        verify(answerService).deleteAnswerAndRelease(eq(answer.getId()));
    }

    @Test
    public void testDeleteAnswer_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        when(permissionService.validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerService.deleteAnswer(answer.getId(), USER_ID), SURVEY_NO_PERMISSION);
        verify(answerService, never()).deleteAnswerAndRelease(anyLong());
    }

    @Test
    public void testDeleteAnswer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> answerService.deleteAnswer(1L, USER_ID), ANSWER_NOT_EXISTS);
    }

    // ========== 答卷写入 ==========

    @Test
    public void testSubmitAnswer_targetUpdateTimeUnchanged() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：未提交过的填报对象
        LocalDateTime updateTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        SurveyTargetDO updateObj = new SurveyTargetDO().setId(submittedTarget.getId()).setSubmitCount(0);
        updateObj.setUpdateTime(updateTime);
        targetMapper.updateById(updateObj);
        // 准备参数
        SurveyAnswerSubmitBO submitBO = buildAnswerSubmitBO("b", SLOT_B);
        submitBO.getAnswer().setTargetId(submittedTarget.getId());

        // 调用
        answerService.submitAnswer(submitBO);
        // 断言：次数与最后提交时间已登记，更新时间不变，不会暴露匿名问卷的提交时间
        SurveyTargetDO dbTarget = targetMapper.selectById(submittedTarget.getId());
        assertEquals(1, dbTarget.getSubmitCount());
        assertNotNull(dbTarget.getLastSubmitTime());
        assertEquals(updateTime, dbTarget.getUpdateTime());
    }

    @Test
    public void testInvalidAndRestoreAnswer_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // 调用：作废
        assertTrue(answerService.invalidAnswer(submittedAnswer.getId(), "重复"));
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), dbAnswer.getStatus());
        assertEquals("重复", dbAnswer.getReviewRemark());
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("invalid"));

        // 调用，并断言：重复作废不再扣减
        assertFalse(answerService.invalidAnswer(submittedAnswer.getId(), "重复"));
        assertUsed(0, 0, 0, 0);

        // 调用：恢复
        assertTrue(answerService.restoreAnswer(submittedAnswer.getId(), null));
        // 断言
        dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), dbAnswer.getStatus());
        assertNull(dbAnswer.getReviewRemark());
        assertUsed(1, 0, 1, 1);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("restore"));
    }

    @Test
    public void testRestoreAnswer_full() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废后名额被他人占用
        answerService.invalidAnswer(submittedAnswer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用，并断言异常：名额不足时整体回滚
        assertServiceException(() -> answerService.restoreAnswer(submittedAnswer.getId(), null),
                QUOTA_FULL, "1", "甲");
        // 断言：占用与状态都没有变化
        assertUsed(1, 0, 0, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());

        // mock 数据：总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(0));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerService.restoreAnswer(submittedAnswer.getId(), null),
                ANSWER_RESTORE_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(0, 0, 0, 2);

        // mock 数据：填报次数已用完
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(0));
        targetMapper.updateById(new SurveyTargetDO().setId(submittedTarget.getId()).setSubmitCount(1));

        // 调用，并断言异常
        assertServiceException(() -> answerService.restoreAnswer(submittedAnswer.getId(), null),
                TARGET_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用没有变化
        assertUsed(0, 0, 1, 0);
    }

    @Test
    public void testRestoreAnswer_targetReAdded() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废后移除员工，重新加入名单并再次提交
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId()).setUserId(USER_ID));
        answerService.invalidAnswer(submittedAnswer.getId(), "重复");
        removeTarget();
        submittedTarget = createTarget(1);

        // 调用，并断言异常：新对象已达到限次
        assertServiceException(() -> answerService.restoreAnswer(submittedAnswer.getId(), null),
                TARGET_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用与状态都没有变化
        assertUsed(0, 0, 1, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());

        // mock 数据：新对象还没有提交
        targetMapper.updateById(new SurveyTargetDO().setId(submittedTarget.getId()).setSubmitCount(0));

        // 调用：恢复
        assertTrue(answerService.restoreAnswer(submittedAnswer.getId(), null));
        // 断言：答卷关联到新对象，并登记次数
        assertEquals(submittedTarget.getId(), answerMapper.selectById(submittedAnswer.getId()).getTargetId());
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testRestoreAnswer_targetRemoved() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废后移除员工，没有重新加入
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId()).setUserId(USER_ID));
        answerService.invalidAnswer(submittedAnswer.getId(), "重复");
        removeTarget();

        // 调用，并断言异常
        assertServiceException(() -> answerService.restoreAnswer(submittedAnswer.getId(), null),
                TARGET_NOT_EXISTS);
        // 断言：占用与状态都没有变化
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());
        assertEquals(0, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(0, surveyMapper.selectById(submittedSurvey.getId()).getAnswerCount());
    }

    @Test
    public void testRestoreAnswer_screened() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据
        SurveyAnswerDO screened = buildAnswer(submittedSurvey.getId(), "q_radio", choice("c"))
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus());
        answerMapper.insert(screened);

        // 调用，并断言异常
        assertServiceException(() -> answerService.restoreAnswer(screened.getId(), null),
                ANSWER_SCREENED_CANNOT_RESTORE);
    }

    @Test
    public void testDeleteAnswerAndRelease_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // 调用
        answerService.deleteAnswerAndRelease(submittedAnswer.getId());
        // 断言：有效答卷删除后释放占用
        assertNull(answerMapper.selectById(submittedAnswer.getId()));
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).clearRequestBodyByAnswerId(eq(submittedAnswer.getId()));
    }

    @Test
    public void testDeleteAnswerAndRelease_invalid() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废时已释放过
        answerService.invalidAnswer(submittedAnswer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用
        answerService.deleteAnswerAndRelease(submittedAnswer.getId());
        // 断言：不重复释放
        assertNull(answerMapper.selectById(submittedAnswer.getId()));
        assertUsed(1, 0, 0, 0);
    }

    @Test
    public void testUpdateAnswer_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // 调用：由甲改为乙
        updateAnswer("b");
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(map("q_radio", choice("b")), dbAnswer.getAnswers());
        assertEquals("", dbAnswer.getUpdater());
        assertUsed(0, 1, 1, 1);
        verify(webhookLogService).createWebhookLogList(any(),
                argThat(log -> map("q_radio", choice("b")).equals(log.getAnswers())),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("update"));

        // 调用：答案没有变化
        updateAnswer("b");
        // 断言：占用没有变化
        assertUsed(0, 1, 1, 1);
    }

    @Test
    public void testUpdateAnswer_quotaFull() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaB.getId()).setUsedCount(1));

        // 调用，并断言异常
        assertServiceException(() -> updateAnswer("b"), QUOTA_FULL, "1", "乙");
        // 断言：回滚，原名额仍占用
        assertEquals(submittedAnswer.getAnswers(), answerMapper.selectById(submittedAnswer.getId()).getAnswers());
        assertUsed(1, 1, 1, 1);
    }

    @Test
    public void testInvalidAndDeleteAnswer_concurrently() throws Exception {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：各项占用均为 5，避免重复释放时因减到 0 而无法发现
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100).setUsedCount(5));
        targetMapper.updateById(new SurveyTargetDO().setId(submittedTarget.getId()).setSubmitCount(5));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(5));

        // 调用：同时作废同一份答卷
        AtomicInteger successCount = new AtomicInteger();
        List<Throwable> errors = runConcurrently(5, index -> {
            if (answerService.invalidAnswer(submittedAnswer.getId(), "重复")) {
                successCount.incrementAndGet();
            }
        });
        // 断言：只释放一次
        assertTrue(errors.isEmpty(), errors::toString);
        assertEquals(1, successCount.get());
        assertUsed(4, 0, 4, 4);

        // mock 数据：还原为有效
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId())
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()));

        // 调用：同时删除同一份答卷
        errors = runConcurrently(5, index -> answerService.deleteAnswerAndRelease(submittedAnswer.getId()));
        // 断言：只有一次成功，只释放一次
        assertEquals(4, errors.size(), errors::toString);
        errors.forEach(error -> assertEquals(ANSWER_NOT_EXISTS.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertUsed(3, 0, 3, 3);
    }

    @Test
    public void testSubmitAnswer_paused() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：已暂停，总量也已满
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2)
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常：不能误报为已达到回收上限
        assertServiceException(() -> answerService.submitAnswer(buildAnswerSubmitBO()), PUBLIC_NOT_OPEN, "问卷已停止收集");
        assertServiceException(() -> answerService.submitAnswer(buildScreenedSubmitBO()), PUBLIC_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入
        assertEquals(1L, answerMapper.selectCount());
        assertUsed(1, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_anonymousChanged() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：问卷已改为匿名，答卷仍按实名提交
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submitAnswer(buildAnswerSubmitBO()), PUBLIC_VERSION_OUTDATED);
        // 断言：占用没有变化
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testSubmitAnswer_totalFull() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：仍在收集，总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submitAnswer(buildAnswerSubmitBO()), ANSWER_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(1, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_olderVersion() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：线上为版本 2
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setVersion(SurveySubmitTestData.VERSION + 1));
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));

        // 调用：按版本 1 提交有效答卷
        answerService.submitAnswer(buildAnswerSubmitBO());
        // 断言
        assertUsed(2, 0, 1, 2);

        // 调用：按版本 1 提交甄别淘汰的答卷
        answerService.submitAnswer(buildScreenedSubmitBO());
        // 断言：答卷已写入，不占名额与总量
        assertEquals(3L, answerMapper.selectCount());
        assertUsed(2, 0, 1, 2);
    }

    // ========== 提交答卷 ==========

    @Test
    public void testSubmit_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.EVALUATION.getType())));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 5);
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"), "q_name", " 芋艿 ", "q_secret", "  ")
                .setChannelCode("unknown").setExt("order-1");

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(submitBO);
        // 断言：返回结果
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(SurveyResultTypeEnum.EVALUATION.getType(), respVO.getResultType());
        assertEquals("提交成功，感谢您的参与", respVO.getMessage());
        assertEquals(0, BigDecimal.TEN.compareTo(respVO.getEvaluation().getTotal()));
        // 断言：答卷
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), answer.getStatus());
        assertEquals("default", answer.getChannelCode());
        assertEquals("order-1", answer.getExtValue());
        assertEquals(submitBO.getUserIp(), answer.getUserIp());
        assertEquals(SurveySubmitTestData.VERSION, answer.getVersion());
        assertEquals("", answer.getCreator());
        assertEquals(0, BigDecimal.TEN.compareTo(answer.getTotalScore()));
        assertNotNull(answer.getDimensionScores());
        assertEquals(60, answer.getDuration());
        assertEquals(answer.getEndTime().minusSeconds(60), answer.getStartTime());
        // 断言：普通文本保留原文，仅含空白的视为未答
        assertEquals(map("q_radio", choice("a"), "q_name", " 芋艿 "), answer.getAnswers());
        // 断言：计数、名额与推送
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("create"));
    }

    @Test
    public void testSubmit_duplicated() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.EVALUATION.getType())));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));
        answerService.submit(submitBO);
        // mock 数据：重试时问卷已暂停
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        submitBO.setSurvey(surveyMapper.selectById(survey.getId()));

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(submitBO);
        // 断言
        assertEquals(SurveySubmitOutcomeEnum.DUPLICATED.getOutcome(), respVO.getOutcome());
        assertNull(respVO.getEvaluation());
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_duplicatedMinimalAnswer() {
        // mock 数据：该提交标识已有答卷
        String clientAnswerId = "0f8fad5bd9cb469fa16570867728950e";
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")).setClientAnswerId(clientAnswerId));
        // 准备参数：只带问卷与提交标识，重复提交不依赖其它参数
        SurveySubmitReqBO submitBO = new SurveySubmitReqBO().setSurvey(survey).setClientAnswerId(clientAnswerId);

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(submitBO);
        // 断言：服务端仍可识别提交结果
        assertEquals(SurveySubmitOutcomeEnum.DUPLICATED.getOutcome(), respVO.getOutcome());
        // 断言：对外只有重复标记，值为空的字段也不输出
        assertEquals(map("outcome", SurveySubmitOutcomeEnum.DUPLICATED.getOutcome()),
                JsonUtils.parseMap(JsonUtils.toJsonString(respVO)));
        // 断言：没有新增答卷
        assertEquals(1L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_duplicatedConcurrently() throws Exception {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用
        List<Throwable> errors = runConcurrently(5, index -> answerService.submit(submitBO));
        // 断言
        assertTrue(errors.isEmpty(), () -> errors.toString());
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_clientAnswerIdUsedByOtherSurvey() {
        // mock 数据
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(otherSurvey, "q_radio", choice("a"));
        answerService.submit(otherSubmitBO);
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"))
                .setClientAnswerId(otherSubmitBO.getClientAnswerId());

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(submitBO);
        // 断言：提交标识只在同一份问卷内唯一，互不影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_quotaFull() {
        // mock 数据：IP 限 1 次，名额已满
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);
        answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(submitBO), QUOTA_FULL, "1", "甲");
        // 断言：整体回滚
        assertNull(getAnswer(submitBO));
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // 调用，并断言：IP 次数已退回，改选后可以提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(),
                answerService.submit(submitBO.setAnswers(map("q_radio", choice("b")))).getOutcome());
    }

    @Test
    public void testSubmit_bookingWithoutQuota() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"),
                "q_booking", map("date", "20990101", "slot", "0900-1000"));

        // 调用，并断言异常：未生成的时段不能预约
        ServiceException exception = assertThrows(ServiceException.class, () -> answerService.submit(submitBO));
        // 断言：提示名额已满，且没有写入答卷
        assertEquals(QUOTA_FULL.getCode(), exception.getCode());
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_totalFullConcurrently() throws Exception {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setMaxAnswerCount(3));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 100);

        // 调用：10 个请求都读到未满的问卷
        List<Throwable> errors = runConcurrently(10, index ->
                answerService.submit(buildSubmitBO(survey, "q_radio", choice("a"))));
        // 断言
        assertEquals(7, errors.size());
        errors.forEach(error -> assertEquals(ANSWER_TOTAL_FULL.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(3L, answerMapper.selectCount());
        assertEquals(3, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(3, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testSubmit_concurrentWithReconcile() throws Exception {
        // mock 数据：名额计数有偏差
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 100);
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quota.getId()).setUsedCount(50));
        when(permissionService.validateSurveyWritable(any(), any())).thenAnswer(invocation ->
                surveyMapper.selectById(survey.getId()));

        // 调用：提交的同时，暂停收集并校准名额
        List<Throwable> errors = runConcurrently(8, index -> {
            if (index > 0) {
                answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
                return;
            }
            surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                    .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
            optionQuotaService.reconcileQuotaList(survey.getId(), USER_ID);
        });
        // 断言：暂停后的提交全部回滚，校准后的占用数与有效答卷数一致
        errors.forEach(error -> assertEquals(PUBLIC_NOT_OPEN.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        int count = 7 - errors.size();
        assertEquals((long) count, answerMapper.selectCount());
        assertEquals(count, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(count, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testSubmit_ipLimit() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(2)));
        String ip = randomIp();

        // 调用
        answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip));
        answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip)),
                PUBLIC_IP_LIMIT_EXCEEDED);
        // 断言：没有写入第 3 份
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_ipLimit_coldStart() {
        // mock 数据：计数键不存在，库中已有 1 份
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        String ip = randomIp();
        answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")).setUserIp(ip));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip)),
                PUBLIC_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ipLimit_internal() {
        // mock 数据：旧设置残留了 IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1)
                .setTargetScope(SurveyTargetScopeEnum.ALL.getScope()));
        // 准备参数：两名员工使用同一出口 IP
        String ip = randomIp();
        Long otherUserId = 101L;
        // mock 方法
        when(adminUserApi.getUser(any())).thenReturn(new AdminUserRespDTO().setDeptId(10L));

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setUserIp(ip));
        SurveySubmitRespVO otherRespVO = answerService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(otherUserId).setUserIp(ip));
        // 断言：互不影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), otherRespVO.getOutcome());
        assertEquals(2L, answerMapper.selectCount());

        // 调用，并断言异常：仍按账号限次
        assertServiceException(() -> answerService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setUserIp(ip)), PUBLIC_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ipLimit_anonymous() {
        // mock 数据：匿名的公开问卷，IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)).setAnonymous(true));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用
        answerService.submit(submitBO);
        // 断言：IP 照常落库，用于限次；对外展示时再隐藏
        assertEquals(submitBO.getUserIp(), getAnswer(submitBO).getUserIp());

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(submitBO.getUserIp())), PUBLIC_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_anonymous() {
        // mock 数据：匿名的内部全员问卷
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1)
                .setTargetScope(SurveyTargetScopeEnum.ALL.getScope()).setAnonymous(true));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setExt("ext");
        // mock 方法
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(submitBO);
        // 断言：身份照常落库，并标记为匿名
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        SurveyAnswerDO answer = getAnswer(submitBO);
        SurveyTargetDO target = targetMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertTrue(answer.getAnonymous());
        assertEquals(USER_ID, answer.getUserId());
        assertEquals(10L, answer.getDeptId());
        assertEquals(target.getId(), answer.getTargetId());
        assertEquals(1, target.getSubmitCount());
        // 断言：对外展示的答卷不含任何身份信息
        SurveyAnswerDO hidden = SurveyPrivacyUtils.hideIdentity(answer);
        assertNull(hidden.getUserId());
        assertNull(hidden.getDeptId());
        assertNull(hidden.getTargetId());
        assertNull(hidden.getUserIp());
        assertNull(hidden.getUserAgent());
        assertNull(hidden.getExtValue());
        assertNull(hidden.getCreator());
        assertEquals(answer.getEndTime().toLocalDate().atStartOfDay(), hidden.getEndTime());
    }

    @Test
    public void testSubmit_resultException(CapturedOutput output) {
        // mock 数据：匿名的公开测评问卷
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setResultType(SurveyResultTypeEnum.EVALUATION.getType()).setResultMessage("感谢填写")).setAnonymous(true));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // mock 方法：提交时正常计分，答卷落库且事务结束后，组装结果页时计分出错
        try (MockedStatic<SurveyScoreEngine> ignored = mockStatic(SurveyScoreEngine.class, invocation -> {
            if (!TransactionSynchronizationManager.isActualTransactionActive() && answerMapper.selectCount() > 0) {
                throw new IllegalStateException("计分出错");
            }
            return invocation.callRealMethod();
        })) {
            // 调用
            SurveySubmitRespVO respVO = answerService.submit(submitBO);
            // 断言：提交成功，退回感谢语
            assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
            assertEquals(SurveyResultTypeEnum.THANKS.getType(), respVO.getResultType());
            assertEquals("感谢填写", respVO.getMessage());
            assertNull(respVO.getEvaluation());
        }
        // 断言：答卷已落库
        assertNotNull(getAnswer(submitBO).getTotalScore());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
        // 断言：打印了异常
        assertTrue(output.getAll().contains("[buildResult]"));
    }

    @ParameterizedTest
    @CsvSource({"team01,team01", "mail,mail", "unknown,default"})
    public void testSubmit_channel(String channelCode, String expectedChannelCode) {
        // mock 数据：已配置渠道 team01
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setChannels(
                Collections.singletonList(new SurveyDO.Channel().setCode("team01").setName("一组"))));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setChannelCode(channelCode);

        // 调用
        answerService.submit(submitBO);
        // 断言：保留已配置的渠道与邮件渠道，其余归为默认渠道
        assertEquals(expectedChannelCode, getAnswer(submitBO).getChannelCode());
        verify(webhookLogService).createWebhookLogList(any(),
                argThat(answer -> expectedChannelCode.equals(answer.getChannelCode())),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("create"));
    }

    @Test
    public void testSubmit_internalTarget() {
        // mock 数据：全员问卷，每人 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1)
                .setTargetScope(SurveyTargetScopeEnum.ALL.getScope()));
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID);

        // 调用
        answerService.submit(submitBO);
        // 断言：自动登记填报对象
        SurveyTargetDO target = targetMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), target.getSource());
        assertEquals(1, target.getSubmitCount());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(USER_ID, answer.getUserId());
        assertEquals(10L, answer.getDeptId());
        assertEquals(target.getId(), answer.getTargetId());

        // 调用，并断言异常：首次读取时还没有登记，由事务内的条件更新拦截
        assertServiceException(() -> answerService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID)), PUBLIC_LIMIT_EXCEEDED);
        // 断言：答卷数与计数没有变化
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_screened() {
        // mock 数据：IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "c", 5);
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("c"));

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(submitBO);
        // 断言
        assertEquals(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome(), respVO.getOutcome());
        assertEquals("感谢参与，您不符合本次调查的条件", respVO.getMessage());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.SCREENED.getStatus(), answer.getStatus());
        assertNull(answer.getTotalScore());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(0, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        verifyNoInteractions(webhookLogService);
        verify(answerService, never()).sendOwnerMailAsync(any());

        // 调用，并断言异常：甄别淘汰同样占用 IP 次数，不能反复试填
        assertServiceException(() -> answerService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(submitBO.getUserIp())), PUBLIC_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ownerMail() {
        // mock 数据：开启了提醒负责人
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setOwnerMailEnabled(true)));
        // mock 方法：提醒失败
        doThrow(new IllegalStateException("线程池已满")).when(answerService).sendOwnerMailAsync(survey.getId());

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：不影响提交结果
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(1L, answerMapper.selectCount());
        verify(answerService).sendOwnerMailAsync(survey.getId());

        // mock 数据：没有开启
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用
        answerService.submit(buildSubmitBO(otherSurvey, "q_radio", choice("a")));
        // 断言
        verify(answerService, never()).sendOwnerMailAsync(otherSurvey.getId());
    }

    @Test
    public void testSubmit_vote() {
        // mock 数据
        SurveyDO.Collect collect = new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType());
        SurveyDO survey = createSurvey(buildSurvey(collect));
        SurveyDO anonymousSurvey = createSurvey(buildSurvey(collect).setAnonymous(true));
        // mock 方法
        List<SurveyQuestionStatRespVO> votes = Collections.singletonList(new SurveyQuestionStatRespVO());
        when(statisticsService.getVoteStatList(eq(survey.getId()), eq(Collections.singletonList("q_radio"))))
                .thenReturn(votes);

        // 调用
        SurveySubmitRespVO respVO = answerService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：只展示可投票的题目
        assertEquals(SurveyResultTypeEnum.VOTE.getType(), respVO.getResultType());
        assertEquals(votes, respVO.getVotes());

        // 调用：匿名问卷
        SurveySubmitRespVO anonymousRespVO = answerService.submit(
                buildSubmitBO(anonymousSurvey, "q_radio", choice("a")));
        // 断言：不公开投票结果，退回感谢语
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), anonymousRespVO.getResultType());
        assertNull(anonymousRespVO.getVotes());
    }

    @Test
    public void testSubmit_captcha() {
        // mock 数据：开启了人机验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setCaptchaVerification("token");

        // 调用
        answerService.submit(submitBO);
        // 断言
        verify(publicService).validateCaptcha("token");

        // 调用：断网后重试
        answerService.submit(submitBO);
        // 断言：重复提交不再校验，避免误报验证码失效
        verify(publicService).validateCaptcha(any());
    }

    @Test
    public void testSubmit_notOpen() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setClosedMessage("<p>已截止</p>"))
                .setEndTime(LocalDateTime.now().minusMinutes(1)));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_NOT_OPEN, "已截止");
    }

    @Test
    public void testSubmit_pausedAfterRead() {
        // mock 数据：读取后、写入前被暂停
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入答卷
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_pausedReleaseIpLimit() {
        // mock 数据：未设回收上限，IP 限 1 次；读取后、写入前被暂停
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 5);
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(submitBO), PUBLIC_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入
        assertNull(getAnswer(submitBO));
        assertEquals(0, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // mock 数据：恢复收集
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.COLLECTING.getStatus()));

        // 调用，并断言：IP 次数已退回，可以重新提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), answerService.submit(submitBO).getOutcome());
    }

    @Test
    public void testSubmit_versionOutdated() {
        // mock 数据：重新发布时改为匿名
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_VERSION_OUTDATED);

        // mock 方法：版本不存在
        when(versionService.getVersion(any(), any())).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> answerService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_VERSION_OUTDATED);
    }

    @Test
    public void testSubmit_answerInvalid() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用，并断言异常：必填、无效选项、附件地址不是 http(s)
        assertAnswerInvalid(buildSubmitBO(survey, "q_name", "芋艿"));
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("x")));
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("b"), "q_upload", Collections.singletonList(
                map("name", "a.png", "url", "javascript:alert(1)//a.png", "size", 1))));
        // 断言：没有写入答卷
        assertEquals(0L, answerMapper.selectCount());
    }

    // ========== 提醒负责人 ==========

    @Test
    public void testSendOwnerMailAsync_success() {
        // mock 数据
        mockAdminUi();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setAnswerCount(6));

        // 调用
        answerService.sendOwnerMailAsync(survey.getId());
        // 断言
        ArgumentCaptor<MailSendSingleToUserReqDTO> captor = ArgumentCaptor.forClass(MailSendSingleToUserReqDTO.class);
        verify(mailSendApi).sendSingleMailToAdmin(captor.capture());
        MailSendSingleToUserReqDTO reqDTO = captor.getValue();
        assertEquals(OWNER_ID, reqDTO.getUserId());
        assertEquals("survey_owner_new_response", reqDTO.getTemplateCode());
        assertEquals("满意度调查", reqDTO.getTemplateParams().get("title"));
        assertEquals(6, reqDTO.getTemplateParams().get("total"));
        assertEquals("https://www.iocoder.cn/survey/workspace/" + survey.getId() + "?tab=data",
                reqDTO.getTemplateParams().get("url"));
    }

    @Test
    public void testSendOwnerMailAsync_surveyDeleted() {
        // 调用
        answerService.sendOwnerMailAsync(-1L);
        // 断言：不发送
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendOwnerMailAsync_failure() {
        // mock 数据
        mockAdminUi();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setAnswerCount(6));
        // mock 方法
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("提交失败"));

        // 调用，并断言：只记录日志，不抛出异常
        assertDoesNotThrow(() -> answerService.sendOwnerMailAsync(survey.getId()));
    }

    // ========== 答卷导出 ==========

    @Test
    public void testExportAnswerExcel_success() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m"), "q_2", map("keys", Arrays.asList("p", "o"),
                        "texts", map("o", "服务")), "q_3", 9, "q_4", "=cmd|' /C calc'!A0",
                "q_5", map("r1", 5), "q_7", map("a", 60, "b", 40), "q_9", map("start", "2026-01-01", "end", "2026-01-03"),
                "q_11", map("r1", "c1"), "q_12", new BigDecimal("-31.5")),
                buildRespVO(2L, OLD_VERSION, "q_1", choice("m"), "q_old", choice("o1")));

        // 调用
        SurveyExportFileRespBO exportFileBO = answerService.exportAnswerExcel(buildExportReqVO(false), USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertTrue(exportFileBO.getFilename().startsWith("员工调研_答卷_"));
        assertTrue(exportFileBO.getFilename().endsWith(".xlsx"));
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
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

        // 调用
        exportFile = answerService.exportAnswerExcel(buildExportReqVO(true), USER_ID).getFile();
        // 断言：选中为 1，未选为 0，未作答留空
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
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
        Map<String, SurveyMergedQuestionBO> questionMap = SurveyMergedQuestionUtils.mergeQuestionMap(buildVersions(false),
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

        // 调用
        exportFile = answerService.exportAnswerExcel(buildExportReqVO(true), USER_ID).getFile();
        // 断言：已删除的选项与已取消的补充文本都保留
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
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
        SurveyMergedQuestionBO merged = questionMap.get("q_2");
        assertTrue(merged.getHistoryOther());
        assertFalse(getOption(merged.getQuestion(), "o").getOther());
    }

    @Test
    public void testExportAnswerExcel_anonymous() throws IOException {
        // mock 数据
        mockAnonymous(true);
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m")));

        // 调用
        exportFile = answerService.exportAnswerExcel(buildExportReqVO(false), USER_ID).getFile();
        // 断言：不含能定位到人的列，时间只到天
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            for (String title : Arrays.asList("答卷编号", "渠道", "提交人", "部门", "开始时间", "IP", "浏览器标识",
                    "外部参数")) {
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

        // 调用
        exportFile = answerService.exportAnswerExcel(buildExportReqVO(false), USER_ID).getFile();
        // 断言：不重不漏，顺序不变
        verify(answerService, times(3)).getAnswerList(any());
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            int column = getColumns(sheet).get("12. 年龄|12. 年龄");
            assertEquals(1002, sheet.getLastRowNum());
            for (int i = 1; i <= 1001; i++) {
                assertEquals(i, sheet.getRow(i + 1).getCell(column).getNumericCellValue());
            }
        }
    }

    @Test
    public void testExportAnswerExcel_empty() throws IOException {
        // mock 数据
        mockAnswerList();

        // 调用
        exportFile = answerService.exportAnswerExcel(buildExportReqVO(false), USER_ID).getFile();
        // 断言：只有表头
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
        }
    }

    @Test
    public void testExportAnswerExcel_tooLarge() {
        // mock 方法
        doReturn(Collections.nCopies(100001, 1L)).when(answerService).getAnswerIdList(any(), anyInt());

        // 调用，并断言异常
        assertServiceException(() -> answerService.exportAnswerExcel(buildExportReqVO(false), USER_ID), EXPORT_TOO_LARGE);
        verify(answerService, never()).getAnswerList(any());
    }

    @Test
    public void testExportAnswerExcel_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerService.exportAnswerExcel(buildExportReqVO(false), USER_ID),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                SURVEY_NO_PERMISSION);
        verify(answerService, never()).getAnswerIdList(any(), anyInt());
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
        SurveyExportFileRespBO exportFileBO = answerService.exportAnswerAttachment(SURVEY_ID, null, USER_ID);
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
        exportFile = answerService.exportAnswerAttachment(SURVEY_ID,
                Arrays.asList(answer.getId(), otherAnswer.getId()), USER_ID).getFile();
        // 断言：不含答卷编号与原始文件名，其它问卷的答卷被忽略
        assertEquals(Collections.singletonList("答卷1/第13题_1.pdf"), getEntryNames());
        verify(answerService).getAnswerList(eq(Collections.singletonList(answer.getId())));
    }

    @Test
    public void testExportAnswerAttachment_empty() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Collections.singletonList(
                file("丢失.pdf", URL_PREFIX + "f.pdf"))));

        // 调用，并断言异常：文件全部读取失败
        assertServiceException(() -> answerService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ATTACHMENT_EMPTY);
    }

    @Test
    public void testExportAnswerAttachment_tooMany() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13",
                Collections.nCopies(501, file("a.pdf", URL_PREFIX + "a.pdf"))));

        // 调用，并断言异常
        assertServiceException(() -> answerService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_TOO_LARGE);
        verifyNoInteractions(fileApi);
    }

    // ========== 上传附件 ==========

    @Test
    public void testUploadFile_success() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // mock 方法：不指定存储目录
        when(fileApi.createFile(any(), any(), isNull(), any())).thenAnswer(invocation -> {
            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
            return "https://www.iocoder.cn/" + invocation.getArgument(1);
        });

        // 调用
        SurveyUploadRespVO respVO = answerService.uploadFile(survey, null, "q_upload", buildFile("简历.PDF", 10));
        // 断言：保留原名，存储名由后端生成
        assertEquals("简历.PDF", respVO.getName());
        assertEquals(10L, respVO.getSize());
        assertTrue(respVO.getUrl().matches("https://www\\.iocoder\\.cn/[0-9a-f]{32}\\.pdf"));
    }

    @Test
    public void testUploadFile_anonymous() {
        // mock 数据
        SurveyDO survey = createUploadSurvey().setAnonymous(true);
        // mock 方法：存储时不能带有登录身份，租户保持不变
        when(fileApi.createFile(any(), any(), any(), any())).thenAnswer(invocation -> {
            assertNull(SecurityContextHolder.getContext().getAuthentication());
            assertEquals(TENANT_ID, TenantContextHolder.getTenantId());
            return "https://www.iocoder.cn/" + invocation.getArgument(1);
        });

        // 调用
        SurveyUploadRespVO respVO = answerService.uploadFile(survey, null, "q_upload", buildFile("张三的简历.pdf", 10));
        // 断言：抹去原名，登录身份已还原
        assertTrue(respVO.getName().matches("[0-9a-f]{32}\\.pdf"));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    public void testUploadFile_oldVersion() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // mock 方法：题目只存在于打开时的旧版本，当前线上版本已删除
        Integer oldVersion = SurveySubmitTestData.VERSION + 1;
        when(versionService.getSchema(eq(survey.getId()), eq(SurveySubmitTestData.VERSION))).thenReturn(new SurveySchema());
        when(versionService.getVersion(eq(survey.getId()), eq(oldVersion))).thenReturn(buildUploadVersion(survey, oldVersion));

        // 调用：带上旧版本号
        SurveyUploadRespVO respVO = answerService.uploadFile(survey, oldVersion, "q_upload", buildFile("a.pdf", 10));
        // 断言
        assertEquals("a.pdf", respVO.getName());
        verify(fileApi).createFile(any(), any(), any(), any());

        // 调用，并断言异常：不带版本号时，仍按当前线上版本校验
        assertServiceException(() -> answerService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 10)),
                PUBLIC_UPLOAD_INVALID, "题目不支持上传");
    }

    @Test
    public void testUploadFile_versionOutdated() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // 准备参数
        Integer oldVersion = SurveySubmitTestData.VERSION + 1;

        // 调用，并断言异常：版本不存在
        assertVersionOutdated(survey, oldVersion);

        // mock 方法：匿名口径已变化
        when(versionService.getVersion(eq(survey.getId()), eq(oldVersion)))
                .thenReturn(buildUploadVersion(survey, oldVersion).setAnonymous(true));

        // 调用，并断言异常
        assertVersionOutdated(survey, oldVersion);
        // 断言：没有存储文件
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testUploadFile_invalid() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // 调用，并断言异常
        assertServiceException(() -> answerService.uploadFile(survey, null, "q_name", buildFile("a.pdf", 10)),
                PUBLIC_UPLOAD_INVALID, "题目不支持上传");
        for (String name : new String[]{"a.html", "a.svg", "a.js", "a.jsp", "a.pdf.htm", "a"}) {
            assertServiceException(() -> answerService.uploadFile(survey, null, "q_upload", buildFile(name, 10)),
                    PUBLIC_UPLOAD_INVALID, "不支持该文件类型");
        }
        assertServiceException(() -> answerService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 0)),
                PUBLIC_UPLOAD_INVALID, "文件内容为空");
        assertServiceException(() -> answerService.uploadFile(survey, null, "q_upload",
                        buildFile("a.pdf", 1024 * 1024 + 1)),
                PUBLIC_UPLOAD_INVALID, "单个文件不能超过 1 MB");
        verifyNoInteractions(fileApi);
    }

    // ========== 辅助方法 ==========

    private void mockAnonymous(boolean anonymous) {
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(anonymous));
    }

    private SurveyAnswerDO insertAnswer(SurveyAnswerDO answer) {
        answerMapper.insert(answer);
        return answer;
    }

    private SurveyAnswerUpdateStatusRespVO updateStatus(SurveyAnswerStatusEnum status, String remark, Long... ids) {
        return answerService.updateAnswerStatusList(new SurveyAnswerUpdateStatusReqVO().setIds(Arrays.asList(ids))
                .setStatus(status.getStatus()).setRemark(remark), USER_ID);
    }

    private static SurveyAnswerPageReqVO buildPageReqVO(String filters) {
        return new SurveyAnswerPageReqVO().setSurveyId(SURVEY_ID).setFilters(filters);
    }

    private static String filter(String questionKey, String op, String value) {
        return JsonUtils.toJsonString(map("questionKey", questionKey, "op", op, "value", value));
    }

    private void assertFilter(String filters, SurveyAnswerDO... expected) {
        PageResult<SurveyAnswerRespVO> page = answerService.getAnswerPage(
                buildPageReqVO("[" + filters + "]"), USER_ID);
        assertEquals(convertList(Arrays.asList(expected), SurveyAnswerDO::getId),
                convertList(page.getList(), SurveyAnswerRespVO::getId), filters);
        assertEquals((long) expected.length, page.getTotal(), filters);
    }

    private void assertFilterInvalid(String filters) {
        ServiceException exception = assertThrows(ServiceException.class,
                () -> answerService.getAnswerPage(buildPageReqVO(filters), USER_ID), filters);
        assertEquals(ANSWER_FILTER_INVALID.getCode(), exception.getCode());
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
        assertNull(respVO.getStartTime());
        assertNull(respVO.getExtValue());
        assertEquals(respVO.getEndTime().toLocalDate().atStartOfDay(), respVO.getEndTime());
    }

    /**
     * 准备 1 份选了甲的有效答卷，并占用甲的名额与填报次数
     */
    private void createSubmittedAnswer() {
        submittedSurvey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(1).setMaxAnswerCount(2).setPerTargetLimit(1);
        surveyMapper.insert(submittedSurvey);
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(submittedSurvey));
        quotaA = buildQuota(submittedSurvey.getId(), SLOT_A, 1, 1);
        quotaB = buildQuota(submittedSurvey.getId(), SLOT_B, 1, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));
        submittedTarget = createTarget(1);
        submittedAnswer = buildAnswer(submittedSurvey.getId(), "q_radio", choice("a")).setTargetId(submittedTarget.getId());
        answerMapper.insert(submittedAnswer);
    }

    private SurveyTargetDO createTarget(Integer submitCount) {
        SurveyTargetDO newTarget = new SurveyTargetDO().setSurveyId(submittedSurvey.getId()).setTargetType(1).setSource(1)
                .setUserId(USER_ID).setSubmitCount(submitCount);
        newTarget.setCreator("");
        targetMapper.insert(newTarget);
        return newTarget;
    }

    private void removeTarget() {
        assertEquals(1, targetMapper.deleteListBySurveyIdAndIdsAndSubmitCountZero(submittedSurvey.getId(),
                Collections.singletonList(submittedTarget.getId())));
    }

    private SurveyAnswerSubmitBO buildAnswerSubmitBO() {
        return buildAnswerSubmitBO("a", SLOT_A);
    }

    private SurveyAnswerSubmitBO buildAnswerSubmitBO(String optionKey, SurveySlot slot) {
        return new SurveyAnswerSubmitBO().setSurvey(submittedSurvey).setSchema(buildSchema())
                .setAnswer(buildAnswer(submittedSurvey.getId(), "q_radio", choice(optionKey)))
                .setSlots(Collections.singletonList(slot));
    }

    private SurveyAnswerSubmitBO buildScreenedSubmitBO() {
        SurveyAnswerSubmitBO submitBO = buildAnswerSubmitBO("c", null).setSlots(null);
        submitBO.getAnswer().setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus());
        return submitBO;
    }

    /**
     * 模拟公开查询修改答案：已作废的答卷不允许修改
     */
    private void updateAnswer(String optionKey) {
        answerService.updateAnswer(submittedSurvey.getId(), submittedAnswer.getId(), dbAnswer -> {
            if (!SurveyAnswerStatusEnum.VALID.getStatus().equals(dbAnswer.getStatus())) {
                throw exception(ANSWER_NOT_EXISTS);
            }
            return new SurveyAnswerDO().setAnswers(map("q_radio", choice(optionKey)));
        });
    }

    private void assertUsed(int usedA, int usedB, int submitCount, int answerCount) {
        assertEquals(usedA, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(usedB, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
        assertEquals(submitCount, targetMapper.selectById(submittedTarget.getId()).getSubmitCount());
        assertEquals(answerCount, surveyMapper.selectById(submittedSurvey.getId()).getAnswerCount());
    }

    private void assertAnswerInvalid(SurveySubmitReqBO submitBO) {
        ServiceException exception = assertThrows(ServiceException.class, () -> answerService.submit(submitBO));
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
    }

    private SurveyDO createSurvey(SurveyDO survey) {
        surveyMapper.insert(survey);
        when(versionService.getVersion(survey.getId(), SurveySubmitTestData.VERSION)).thenReturn(buildVersion(survey));
        return survey;
    }

    private SurveyOptionQuotaDO createQuota(SurveyDO survey, String optionKey, int limitCount) {
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", optionKey),
                limitCount, 0);
        optionQuotaMapper.insert(quota);
        return quota;
    }

    private SurveyAnswerDO getAnswer(SurveySubmitReqBO submitBO) {
        return answerMapper.selectOne(SurveyAnswerDO::getClientAnswerId, submitBO.getClientAnswerId());
    }

    private void mockAdminUi() {
        WebProperties.Ui ui = new WebProperties.Ui();
        ui.setUrl("https://www.iocoder.cn");
        when(webProperties.getAdminUi()).thenReturn(ui);
    }

    private void mockAnswerList(SurveyAnswerRespVO... answerList) {
        Map<Long, SurveyAnswerRespVO> answerMap = new LinkedHashMap<>();
        Arrays.asList(answerList).forEach(answer -> answerMap.put(answer.getId(), answer));
        doReturn(new ArrayList<>(answerMap.keySet())).when(answerService).getAnswerIdList(any(), anyInt());
        doAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return convertList(ids, answerMap::get);
        }).when(answerService).getAnswerList(any());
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

    private String readEntry(String name) {
        return new String(ZipUtil.unzipFileBytes(exportFile, StandardCharsets.UTF_8, name), StandardCharsets.UTF_8);
    }

    /**
     * 创建可上传附件的问卷，并设置登录用户
     */
    private SurveyDO createUploadSurvey() {
        setLoginUser(OWNER_ID);
        return createSurvey(buildSurvey(new SurveyDO.Collect()));
    }

    private void assertVersionOutdated(SurveyDO survey, Integer version) {
        assertServiceException(() -> answerService.uploadFile(survey, version, "q_upload", buildFile("a.pdf", 10)),
                PUBLIC_VERSION_OUTDATED);
    }

    private SurveyVersionDO buildUploadVersion(SurveyDO survey, Integer version) {
        return new SurveyVersionDO().setSurveyId(survey.getId()).setVersion(version).setAnonymous(false);
    }

    private static MockMultipartFile buildFile(String name, int size) {
        return new MockMultipartFile("file", name, "application/octet-stream", new byte[size]);
    }

}
