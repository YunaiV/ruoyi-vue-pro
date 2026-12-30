package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamAnswerActivityRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamRankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScorePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScoreRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerEventMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.DictTypeConstants;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.EXAM_NOT_EXISTS;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.EXAM_NOT_PUBLISHED;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.EXAM_RANK_NOT_VISIBLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link ExamStatisticsServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamStatisticsServiceImpl.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamStatisticsServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Long MARKER_USER_ID = 201L;
    private static final Long ADMIN_USER_ID = 1L;
    private static final String USER_IP = "127.0.0.1";

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamAnswerService answerService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamQuestionMapper questionMapper;
    @Resource
    private ExamExaminationMapper examMapper;
    @Resource
    private ExamCandidateMapper candidateMapper;
    @Resource
    private ExamAnswerMapper answerMapper;
    @Resource
    private ExamAnswerQuestionMapper answerQuestionMapper;
    @Resource
    private ExamAnswerEventMapper answerEventMapper;

    @MockitoBean
    private ExamBankDocumentService bankDocumentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private ConfigApi configApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private ExamCertificateService certificateService;
    @MockitoBean
    private ExamCertificateTemplateService certificateTemplateService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamStatisticsServiceImpl statisticsService;

    @BeforeEach
    public void setUp() {
        // mock 方法：部门；default 方法调用真实实现，基于 getChildDeptList 计算
        lenient().when(deptApi.getSelfAndChildDeptIdList(anyCollection())).thenCallRealMethod();

        // mock 方法：用户
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        for (Long userId : Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
            user.setUsername("Account" + userId);
            user.setNickname("用户" + userId);
            user.setDeptId(10L);
            user.setStatus(CommonStatusEnum.ENABLE.getStatus());
            userMap.put(userId, user);
        }
        lenient().when(adminUserApi.getUserList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> userIds = invocation.getArgument(0);
            return filterList(userMap.values(), user -> userIds.contains(user.getId()));
        });
        lenient().when(adminUserApi.getUser(anyLong())).thenAnswer(
                invocation -> userMap.get(invocation.<Long>getArgument(0)));
        lenient().when(adminUserApi.getUserMap(anyCollection())).thenReturn(userMap);
        lenient().when(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(new ArrayList<>(userMap.values()));
        lenient().when(adminUserApi.getUserListByDeptIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> deptIds = invocation.getArgument(0);
            return filterList(userMap.values(), user -> deptIds.contains(user.getDeptId()));
        });
        lenient().when(adminUserApi.getUserListByNickname(anyString())).thenAnswer(invocation -> {
            String nickname = invocation.getArgument(0);
            return filterList(userMap.values(), user -> user.getNickname().contains(nickname));
        });

        // mock 数据：试题
        Long bankId = createBank("题库", true);
        single = createQuestion(bankId, ExamQuestionTypeEnum.SINGLE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")), new ExamQuestionDO.ScoreRule());
        multiple = createQuestion(bankId, ExamQuestionTypeEnum.MULTIPLE,
                new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList("A", "B")),
                new ExamQuestionDO.ScoreRule().setPartialScoreMode(ExamPartialScoreModeEnum.HALF.getMode()));
        blank = createQuestion(bankId, ExamQuestionTypeEnum.BLANK, new ExamQuestionDO.StandardAnswer().setBlanks(
                Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("乙"))), new ExamQuestionDO.ScoreRule());
        essay = createQuestion(bankId, ExamQuestionTypeEnum.ESSAY,
                new ExamQuestionDO.StandardAnswer().setText("参考答案"), new ExamQuestionDO.ScoreRule());
    }

    @Test
    public void testGetMonitorSummary_retake() {
        // 准备参数：可以考 2 次；A 交卷 1 次且未及格（得 8 分），B 没有开考
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(2).setPassScore(new BigDecimal("9")));
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言
        assertSummary(statisticsService.getMonitorSummary(examinationId), 0L, 1L);

        // 调用，并断言：A 再次开考后，只计入答题中，不会重复计入已交卷
        startAnswer(examinationId, USER_ID_A);
        assertSummary(statisticsService.getMonitorSummary(examinationId), 1L, 0L);
    }

    private static void assertSummary(ExamMonitorSummaryRespVO summary, Long answeringCount, Long submittedCount) {
        assertEquals(2L, summary.getCandidateCount());
        assertEquals(1L, summary.getNotStartedCount());
        assertEquals(answeringCount, summary.getAnsweringCount());
        assertEquals(submittedCount, summary.getSubmittedCount());
    }

    @Test
    public void testGetExamStatistics_dept() {
        // 准备参数：指定 4 名考生，A 及格
        Long examinationId = createExam(false, exam -> exam.setScopeUserIds(
                Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)));
        submitAnswer(examinationId, USER_ID_A, false);
        // mock 方法：A、B 在部门 10；管理员没有部门，阅卷人已删除
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Map.of(ADMIN_USER_ID, buildUser(ADMIN_USER_ID, null),
                USER_ID_A, buildUser(USER_ID_A, 10L), USER_ID_B, buildUser(USER_ID_B, 10L)));

        // 调用
        Map<Long, ExamStatisticsRespVO.Dept> deptMap = convertMap(
                statisticsService.getExamStatistics(examinationId).getDepts(), ExamStatisticsRespVO.Dept::getDeptId);
        // 断言：没有部门、已删除的用户，都归到未分配部门
        assertEquals(2, deptMap.size());
        assertEquals(2, deptMap.get(10L).getCandidateCount());
        assertEquals(1, deptMap.get(10L).getPassCount());
        assertEquals(2, deptMap.get(0L).getCandidateCount());
    }

    @Test
    public void testGetExamStatistics_overview() {
        // 准备参数：考生名单里的 A、B 没有出分
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言：没有成绩时标准差为空，没有事件时次数为 0
        ExamStatisticsRespVO.Overview overview = statisticsService.getExamStatistics(examinationId).getOverview();
        assertNull(overview.getSdScore());
        assertEquals(0L, overview.getSwitchCount());
        assertEquals(0L, overview.getWarnCount());

        // 调用，并断言：只有 1 个成绩时，标准差为 0
        LocalDateTime startTime = LocalDateTime.now().withNano(0).minusHours(1);
        Long answerId = createRankCandidate(examinationId, 1001L, "80", ExamPassStatusEnum.PASSED,
                startTime, startTime.plusSeconds(100)).getValidAnswerId();
        overview = statisticsService.getExamStatistics(examinationId).getOverview();
        assertEquals(new BigDecimal("0.00"), overview.getSdScore());

        // mock 数据：80、90、100 的总体标准差为 √(200 / 3)；违纪的 0 分不参与计算
        createRankCandidate(examinationId, 1002L, "90", ExamPassStatusEnum.PASSED, startTime, startTime.plusSeconds(100));
        createRankCandidate(examinationId, 1003L, "100", ExamPassStatusEnum.PASSED, startTime, startTime.plusSeconds(100));
        createRankCandidate(examinationId, 1004L, "0", ExamPassStatusEnum.VIOLATION, startTime, startTime.plusSeconds(100));
        // mock 数据：切屏 2 次、警告 1 次；其它考试的切屏不计入
        createEvent(examinationId, answerId, ExamEventTypeEnum.SWITCH_SCREEN, null, startTime);
        createEvent(examinationId, answerId, ExamEventTypeEnum.SWITCH_SCREEN, null, startTime);
        createEvent(examinationId, answerId, ExamEventTypeEnum.WARN, "警告", startTime);
        createEvent(examinationId + 1, answerId, ExamEventTypeEnum.SWITCH_SCREEN, null, startTime);

        // 调用
        overview = statisticsService.getExamStatistics(examinationId).getOverview();
        // 断言
        assertEquals(new BigDecimal("8.16"), overview.getSdScore());
        assertEquals(2L, overview.getSwitchCount());
        assertEquals(1L, overview.getWarnCount());
        assertEquals(1, overview.getViolationCount());
    }

    @Test
    public void testGetAnswerActivity() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 数据：答卷 1 于 09:00:30 进场、09:30:10 交卷；答卷 2 于 09:05 进场，仍在答题
        LocalDateTime beginTime = LocalDateTime.of(2026, 12, 1, 9, 0, 30);
        Long answerId1 = createRankCandidate(examinationId, 1001L, "80", ExamPassStatusEnum.PASSED,
                beginTime, LocalDateTime.of(2026, 12, 1, 9, 30, 10)).getValidAnswerId();
        Long answerId2 = createRankCandidate(examinationId, 1002L, "80", ExamPassStatusEnum.PENDING,
                LocalDateTime.of(2026, 12, 1, 9, 5), null).getValidAnswerId();
        // mock 数据：答卷 1 有 2 题，其中 1 题在 2 天后被阅卷刷新；答卷 2 有 2 题，其中 1 题未作答
        createAnswerQuestion(examinationId, answerId1, "A", LocalDateTime.of(2026, 12, 1, 9, 5, 59));
        createAnswerQuestion(examinationId, answerId1, "B", LocalDateTime.of(2026, 12, 3, 10, 0));
        createAnswerQuestion(examinationId, answerId2, "A", LocalDateTime.of(2026, 12, 1, 9, 5, 10));
        createAnswerQuestion(examinationId, answerId2, null, LocalDateTime.of(2026, 12, 1, 9, 5));

        // 调用
        ExamAnswerActivityRespVO activity = statisticsService.getAnswerActivity(examinationId);
        // 断言：时间范围取实际答卷，阅卷时间不会拉长范围
        assertEquals(1, activity.getIntervalMinutes());
        assertEquals(31, activity.getTimeLabels().size());
        assertEquals("09:00", activity.getTimeLabels().get(0));
        assertEquals("09:30", activity.getTimeLabels().get(30));
        // 断言：进场、交卷与作答落在对应的时段；阅卷刷新的试题按交卷时间计入
        assertEquals(buildCounts(31, 0, 1, 5, 1), activity.getEntryCounts());
        assertEquals(buildCounts(31, 30, 1), activity.getSubmitCounts());
        assertEquals(buildCounts(31, 5, 2, 30, 1), activity.getAnswerCounts());
    }

    @Test
    public void testGetAnswerActivity_interval() {
        // 准备参数：没有答卷，使用考试的起止时间
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言：按时长选择粒度；超过 120 个时段时，按整数倍放大
        assertActivityInterval(examinationId, Duration.ofMinutes(120), 1, 120, "09:03");
        assertActivityInterval(examinationId, Duration.ofMinutes(121), 5, 25, "09:00");
        assertActivityInterval(examinationId, Duration.ofHours(10), 5, 120, "09:00");
        assertActivityInterval(examinationId, Duration.ofHours(24), 15, 97, "12-01 09:00");
        assertActivityInterval(examinationId, Duration.ofDays(2), 60, 49, "12-01 09:00");
        assertActivityInterval(examinationId, Duration.ofDays(7), 120, 85, "12-01 08:00");
        assertActivityInterval(examinationId, Duration.ofDays(8), 1440, 9, "2026-12-01");
        assertActivityInterval(examinationId, Duration.ofDays(200), 2880, 101, "2026-12-01");
    }

    private void assertActivityInterval(Long examinationId, Duration duration, int intervalMinutes, int bucketCount,
                                        String firstLabel) {
        LocalDateTime beginTime = LocalDateTime.of(2026, 12, 1, 9, 3);
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setStartTime(beginTime).setEndTime(beginTime.plus(duration)));
        ExamAnswerActivityRespVO activity = statisticsService.getAnswerActivity(examinationId);
        assertEquals(intervalMinutes, activity.getIntervalMinutes());
        assertEquals(bucketCount, activity.getTimeLabels().size());
        assertEquals(firstLabel, activity.getTimeLabels().get(0));
        assertEquals(buildCounts(bucketCount), activity.getEntryCounts());
        assertEquals(buildCounts(bucketCount), activity.getSubmitCounts());
        assertEquals(buildCounts(bucketCount), activity.getAnswerCounts());
    }

    /**
     * 构建各时段的数量
     *
     * @param size 时段数
     * @param indexAndCounts 依次为下标、数量；没有列出的时段为 0
     */
    private static List<Integer> buildCounts(int size, int... indexAndCounts) {
        List<Integer> counts = new ArrayList<>(Collections.nCopies(size, 0));
        for (int i = 0; i < indexAndCounts.length; i += 2) {
            counts.set(indexAndCounts[i], indexAndCounts[i + 1]);
        }
        return counts;
    }

    @Test
    public void testGetCheatEventPage() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        LocalDateTime time = LocalDateTime.of(2026, 12, 1, 9, 0);
        Long answerId = createRankCandidate(examinationId, 1001L, "80", ExamPassStatusEnum.PASSED,
                time, time.plusHours(1)).getValidAnswerId();
        // mock 数据：发生时间与编号的顺序不同；补时、强收不算异常，其它考试的事件不返回
        createEvent(examinationId, answerId, ExamEventTypeEnum.VIOLATION, "替考", time.plusMinutes(30));
        createEvent(examinationId, answerId, ExamEventTypeEnum.SWITCH_SCREEN, null, time.plusMinutes(10));
        createEvent(examinationId, answerId, ExamEventTypeEnum.WARN, "请勿交头接耳", time.plusMinutes(20));
        createEvent(examinationId, answerId, ExamEventTypeEnum.EXTEND, "补时", time.plusMinutes(40));
        createEvent(examinationId, answerId, ExamEventTypeEnum.FORCE_SUBMIT, null, time.plusMinutes(50));
        createEvent(examinationId + 1, answerId, ExamEventTypeEnum.WARN, "其它考试", time.plusMinutes(60));

        // 调用
        ExamCheatEventPageReqVO reqVO = new ExamCheatEventPageReqVO().setExaminationId(examinationId);
        reqVO.setPageSize(2);
        PageResult<ExamCheatEventRespVO> pageResult = statisticsService.getCheatEventPage(reqVO);
        // 断言：按发生时间倒序分页
        assertEquals(3L, pageResult.getTotal());
        assertEquals(Arrays.asList(ExamEventTypeEnum.VIOLATION.getType(), ExamEventTypeEnum.WARN.getType()),
                convertList(pageResult.getList(), ExamCheatEventRespVO::getEventType));
        ExamCheatEventRespVO event = pageResult.getList().get(0);
        assertEquals(answerId, event.getAnswerId());
        assertEquals(1001L, event.getUserId());
        assertEquals("替考", event.getMessage());
        assertEquals(time.plusMinutes(30), event.getCreateTime());

        // 调用，并断言：按类型筛选；切屏没有内容，但有考生 IP
        pageResult = statisticsService.getCheatEventPage(reqVO.setEventType(ExamEventTypeEnum.SWITCH_SCREEN.getType()));
        assertEquals(1L, pageResult.getTotal());
        assertNull(pageResult.getList().get(0).getMessage());
        assertEquals(USER_IP, pageResult.getList().get(0).getUserIp());

        // 调用，并断言：不属于作弊与违纪的类型，没有结果
        pageResult = statisticsService.getCheatEventPage(reqVO.setEventType(ExamEventTypeEnum.EXTEND.getType()));
        assertEquals(0L, pageResult.getTotal());
    }

    @Test
    public void testGetCheatEventPage_examNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getCheatEventPage(
                new ExamCheatEventPageReqVO().setExaminationId(-1L)), EXAM_NOT_EXISTS);
    }

    @Test
    public void testGetScorePage() {
        // 准备参数：两场考试；1001 在部门 10，1002 在部门 11（10 的下级），1003 在部门 20 且已停用
        Long examinationIdA = createExam(false, exam -> exam.setName("考试 A").setScopeUserIds(
                Collections.singletonList(USER_ID_A)));
        Long examinationIdB = createExam(false, exam -> exam.setName("考试 B").setScopeUserIds(
                Collections.singletonList(USER_ID_A)));
        mockScoreUsers();
        // mock 数据：成绩
        LocalDateTime time = LocalDateTime.of(2026, 12, 1, 9, 0);
        ExamCandidateDO candidateA1 = createRankCandidate(examinationIdA, 1001L, "8", ExamPassStatusEnum.PASSED,
                time, time.plusMinutes(10));
        ExamCandidateDO candidateA2 = createRankCandidate(examinationIdA, 1002L, "2", ExamPassStatusEnum.FAILED,
                time, time.plusMinutes(20));
        ExamCandidateDO candidateB1 = createRankCandidate(examinationIdB, 1001L, "10", ExamPassStatusEnum.PASSED,
                time, time.plusDays(1));
        ExamCandidateDO candidateB3 = createRankCandidate(examinationIdB, 1003L, "6", ExamPassStatusEnum.PASSED,
                time, time.plusDays(2));
        answerMapper.updateById(new ExamAnswerDO().setId(candidateA1.getValidAnswerId()).setSwitchCount(3));
        // mock 数据：1001 在考试 A 还有 1 份交卷更晚、但不是有效答卷的答卷
        answerMapper.insert(new ExamAnswerDO().setExaminationId(examinationIdA).setPaperId(1L)
                .setCandidateId(candidateA1.getId()).setUserId(1001L).setAttemptIndex(2).setStartTime(time.plusDays(1))
                .setDeadlineTime(time.plusDays(2)).setSubmitTime(time.plusDays(1))
                .setStatus(ExamAnswerStatusEnum.FINISHED.getStatus()));
        // mock 数据：已移出的考生不返回
        candidateMapper.insert(new ExamCandidateDO().setExaminationId(examinationIdA).setUserId(1002L)
                .setStatus(ExamCandidateStatusEnum.REMOVED.getStatus()));

        // 调用，并断言：没有筛选条件时，跨全部考试查询；包含名单中未参考的 A
        PageResult<ExamScoreRespVO> pageResult = statisticsService.getScorePage(new ExamScorePageReqVO());
        assertEquals(6L, pageResult.getTotal());
        assertEquals(Arrays.asList(candidateB3.getId(), candidateB1.getId(), candidateA2.getId(), candidateA1.getId()),
                convertList(pageResult.getList().subList(0, 4), ExamScoreRespVO::getId));
        // 断言：字段
        ExamScoreRespVO score = pageResult.getList().get(3);
        assertEquals(examinationIdA, score.getExaminationId());
        assertEquals("考试 A", score.getExaminationName());
        assertEquals(1001L, score.getUserId());
        assertEquals(0, new BigDecimal("8").compareTo(score.getFinalScore()));
        assertEquals(0, new BigDecimal("10").compareTo(score.getTotalScore()));
        assertEquals(0, new BigDecimal("6").compareTo(score.getPassScore()));
        assertEquals(candidateA1.getValidAnswerId(), score.getBestAnswerId());
        assertEquals(time.plusMinutes(10), score.getSubmitTime());
        assertEquals(600L, score.getUsedSeconds());
        assertEquals(3, score.getSwitchCount());
        // 断言：未参考的考生，没有有效答卷
        assertNull(pageResult.getList().get(5).getBestAnswerId());
        assertNull(pageResult.getList().get(5).getSubmitTime());

        // 调用，并断言：考试
        assertScoreIds(new ExamScorePageReqVO().setExaminationId(examinationIdB).setPassStatus(
                ExamPassStatusEnum.PASSED.getStatus()), candidateB3, candidateB1);

        // 调用，并断言：考核结果
        assertScoreIds(new ExamScorePageReqVO().setPassStatus(ExamPassStatusEnum.FAILED.getStatus()), candidateA2);

        // 调用，并断言：部门包含下级部门
        assertScoreIds(new ExamScorePageReqVO().setDeptId(10L), candidateB1, candidateA2, candidateA1);
        assertScoreIds(new ExamScorePageReqVO().setDeptId(11L), candidateA2);

        // 调用，并断言：姓名、账号（不区分大小写）；已停用的用户也可以查询
        assertScoreIds(new ExamScorePageReqVO().setUserKeyword("张"), candidateB1, candidateA1);
        assertScoreIds(new ExamScorePageReqVO().setUserKeyword("WANG"), candidateB3);

        // 调用，并断言：部门与姓名取交集；没有匹配的用户时为空
        assertScoreIds(new ExamScorePageReqVO().setDeptId(10L).setUserKeyword("lisi"), candidateA2);
        assertScoreIds(new ExamScorePageReqVO().setDeptId(20L).setUserKeyword("张"));

        // 调用，并断言：交卷时间只匹配有效答卷；没有匹配的答卷时为空
        assertScoreIds(new ExamScorePageReqVO().setSubmitTime(new LocalDateTime[]{time, time.plusMinutes(15)}), candidateA1);
        assertScoreIds(new ExamScorePageReqVO().setSubmitTime(new LocalDateTime[]{time.plusDays(1), time.plusDays(2)}),
                candidateB3, candidateB1);
        assertScoreIds(new ExamScorePageReqVO().setSubmitTime(new LocalDateTime[]{time.plusDays(3), time.plusDays(4)}));
    }

    @Test
    public void testGetScorePage_export() throws Exception {
        // 准备参数：12 名已出分的考生，超过默认的每页条数
        Long examinationId = createExam(false, exam -> {});
        LocalDateTime time = LocalDateTime.of(2026, 12, 1, 9, 0);
        for (int i = 0; i < 12; i++) {
            createRankCandidate(examinationId, 1001L + i, "8", ExamPassStatusEnum.PASSED, time, time.plusMinutes(10));
        }
        // mock 方法：考核结果字典
        DictDataCommonApi dictDataApi = mock(DictDataCommonApi.class);
        DictDataRespDTO dictData = new DictDataRespDTO();
        dictData.setDictType(DictTypeConstants.PASS_STATUS);
        dictData.setLabel("及格");
        dictData.setValue(String.valueOf(ExamPassStatusEnum.PASSED.getStatus()));
        when(dictDataApi.getDictDataList(DictTypeConstants.PASS_STATUS)).thenReturn(Collections.singletonList(dictData));
        DictFrameworkUtils.init(dictDataApi);
        DictFrameworkUtils.clearCache();

        // 调用：不分页查询，并写入 Excel
        ExamScorePageReqVO reqVO = new ExamScorePageReqVO().setPassStatus(ExamPassStatusEnum.PASSED.getStatus());
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ExamScoreRespVO> list = statisticsService.getScorePage(reqVO).getList();
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExcelUtils.write(response, "考试成绩.xls", "数据", ExamScoreRespVO.class, list);
        // 断言：返回全部数据，且导出的内容可以还原
        assertEquals(12, list.size());
        List<ExamScoreRespVO> rows = ExcelUtils.read(
                new MockMultipartFile("file", response.getContentAsByteArray()), ExamScoreRespVO.class);
        assertEquals(12, rows.size());
        ExamScoreRespVO row = rows.get(0);
        assertEquals("考试", row.getExaminationName());
        assertEquals(0, new BigDecimal("8").compareTo(row.getFinalScore()));
        assertEquals(0, new BigDecimal("10").compareTo(row.getTotalScore()));
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), row.getPassStatus());
        assertEquals(600L, row.getUsedSeconds());
        assertEquals(time.plusMinutes(10), row.getSubmitTime());
        // 断言：没有声明导出的编号，不会写入 Excel
        assertNull(row.getId());
        assertNull(row.getBestAnswerId());
    }

    private void assertScoreIds(ExamScorePageReqVO reqVO, ExamCandidateDO... candidates) {
        PageResult<ExamScoreRespVO> pageResult = statisticsService.getScorePage(reqVO);
        assertEquals(candidates.length, pageResult.getTotal());
        assertEquals(convertList(Arrays.asList(candidates), ExamCandidateDO::getId),
                convertList(pageResult.getList(), ExamScoreRespVO::getId));
    }

    /**
     * mock 成绩查询的用户与部门：部门 11 是 10 的下级；王五已停用
     */
    private void mockScoreUsers() {
        AdminUserRespDTO zhangsan = buildUser(1001L, 10L, "zhangsan", "张三");
        AdminUserRespDTO lisi = buildUser(1002L, 11L, "lisi", "李四");
        AdminUserRespDTO wangwu = buildUser(1003L, 20L, "wangwu", "王五");
        List<AdminUserRespDTO> users = Arrays.asList(zhangsan, lisi, wangwu);
        when(adminUserApi.getUserListByDeptIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> deptIds = invocation.getArgument(0);
            return filterList(users, user -> deptIds.contains(user.getDeptId()));
        });
        when(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus())).thenReturn(Arrays.asList(zhangsan, lisi));
        when(adminUserApi.getUserListByStatus(CommonStatusEnum.DISABLE.getStatus()))
                .thenReturn(Collections.singletonList(wangwu));
        DeptRespDTO childDept = new DeptRespDTO();
        childDept.setId(11L);
        when(deptApi.getChildDeptList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> deptIds = invocation.getArgument(0);
            return deptIds.contains(10L) ? Collections.singletonList(childDept) : Collections.emptyList();
        });
    }

    @Test
    public void testGetExamRank() {
        // 准备参数：考生名单里的 A、B 没有出分，不参与排名
        Long examinationId = createExam(false, exam -> {});
        // mock 数据：成绩、用时依次打乱；1003 与 1004 并列，但 1004 先交卷
        LocalDateTime startTime = LocalDateTime.now().withNano(0).minusHours(1);
        createRankCandidate(examinationId, 1001L, "80", ExamPassStatusEnum.PASSED, startTime, startTime.plusSeconds(100));
        createRankCandidate(examinationId, 1002L, "90", ExamPassStatusEnum.PASSED, startTime, startTime.plusSeconds(500));
        createRankCandidate(examinationId, 1003L, "90.00", ExamPassStatusEnum.PASSED,
                startTime.plusSeconds(60), startTime.plusSeconds(660));
        createRankCandidate(examinationId, 1004L, "90", ExamPassStatusEnum.PASSED, startTime, startTime.plusSeconds(600));
        // mock 数据：违纪的考生，成绩最高也不参与排名
        createRankCandidate(examinationId, 1005L, "100", ExamPassStatusEnum.VIOLATION, startTime, startTime.plusSeconds(10));

        // 调用
        ExamRankRespVO rank = statisticsService.getExamRank(examinationId);
        // 断言：管理端没有本人的信息
        assertEquals(4, rank.getTotalCount());
        assertNull(rank.getMyRank());
        // 断言：成绩倒序，成绩相同时用时短的在前；成绩与用时都相同时并列，并占用后面的名次
        List<ExamRankRespVO.Item> items = rank.getList();
        assertEquals(Arrays.asList(1002L, 1004L, 1003L, 1001L), convertList(items, ExamRankRespVO.Item::getUserId));
        assertEquals(Arrays.asList(1, 2, 2, 4), convertList(items, ExamRankRespVO.Item::getRank));
        assertEquals(Arrays.asList(500L, 600L, 600L, 100L),
                convertList(items, ExamRankRespVO.Item::getDurationSeconds));
        assertEquals(startTime.plusSeconds(500), items.get(0).getSubmitTime());
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), items.get(0).getPassStatus());
    }

    @Test
    public void testGetExamRank_submitTimeNull() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 数据：1001 没有交卷时间，1002 的交卷时间早于开考时间
        LocalDateTime startTime = LocalDateTime.now().withNano(0).minusHours(1);
        createRankCandidate(examinationId, 1001L, "90", ExamPassStatusEnum.PASSED, startTime, null);
        createRankCandidate(examinationId, 1002L, "90", ExamPassStatusEnum.PASSED, startTime, startTime.minusSeconds(10));
        createRankCandidate(examinationId, 1003L, "90", ExamPassStatusEnum.PASSED, startTime, startTime.plusSeconds(600));

        // 调用
        List<ExamRankRespVO.Item> items = statisticsService.getExamRank(examinationId).getList();
        // 断言：用时最小为 0；没有用时的排在同分的最后
        assertEquals(Arrays.asList(1002L, 1003L, 1001L), convertList(items, ExamRankRespVO.Item::getUserId));
        assertEquals(Arrays.asList(1, 2, 3), convertList(items, ExamRankRespVO.Item::getRank));
        assertEquals(0L, items.get(0).getDurationSeconds());
        assertEquals(600L, items.get(1).getDurationSeconds());
        assertNull(items.get(2).getDurationSeconds());
    }

    @Test
    public void testGetExamRankByUserId_limit() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setRankVisible(true));
        // mock 数据：60 名考生，成绩依次为 100、99、...、41
        LocalDateTime startTime = LocalDateTime.now().withNano(0).minusHours(1);
        for (int i = 0; i < 60; i++) {
            createRankCandidate(examinationId, 1001L + i, String.valueOf(100 - i), ExamPassStatusEnum.PASSED,
                    startTime, startTime.plusSeconds(600 + i));
        }

        // 调用，并断言：第 55 名的考生，不在前 50 条里，但仍然返回本人的名次
        ExamRankRespVO rank = statisticsService.getExamRankByUserId(examinationId, 1055L);
        assertEquals(60, rank.getTotalCount());
        assertEquals(50, rank.getList().size());
        assertEquals(50, rank.getList().get(49).getRank());
        assertEquals(0, filterList(rank.getList(), ExamRankRespVO.Item::getSelf).size());
        assertEquals(55, rank.getMyRank());
        assertEquals(0, new BigDecimal("46").compareTo(rank.getMyScore()));
        assertEquals(654L, rank.getMyDurationSeconds());

        // 调用，并断言：第 2 名的考生，只标记本人
        rank = statisticsService.getExamRankByUserId(examinationId, 1002L);
        assertEquals(2, rank.getMyRank());
        assertEquals(Collections.singletonList(1002L), convertList(
                filterList(rank.getList(), ExamRankRespVO.Item::getSelf), ExamRankRespVO.Item::getUserId));

        // 调用，并断言：A 没有出分，不返回本人的名次
        rank = statisticsService.getExamRankByUserId(examinationId, USER_ID_A);
        assertEquals(60, rank.getTotalCount());
        assertNull(rank.getMyRank());
        assertNull(rank.getMyScore());
        assertNull(rank.getMyDurationSeconds());
    }

    @Test
    public void testGetExamRankByUserId_notVisible() {
        // 准备参数：A 没有公布排名，成绩即时可见；B 公布排名，成绩手动公布
        Long examinationIdA = createExam(false, exam -> {});
        Long examinationIdB = createExam(false, exam -> exam.setRankVisible(true)
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));

        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getExamRankByUserId(examinationIdA, USER_ID_A),
                EXAM_RANK_NOT_VISIBLE);
        assertServiceException(() -> statisticsService.getExamRankByUserId(examinationIdB, USER_ID_A),
                EXAM_RANK_NOT_VISIBLE);

        // 调用，并断言：B 公布成绩后可见
        examMapper.updateById(new ExamExaminationDO().setId(examinationIdB).setScorePublishTime(LocalDateTime.now()));
        assertEquals(0, statisticsService.getExamRankByUserId(examinationIdB, USER_ID_A).getTotalCount());
    }

    @Test
    public void testGetExamRankByUserId_archived() {
        // 准备参数：公布排名的考试，A 交卷后考试结束并归档
        Long examinationId = createExam(false, exam -> exam.setRankVisible(true));
        submitAnswer(examinationId, USER_ID_A, false);
        examMapper.updateById(new ExamExaminationDO().setId(examinationId).setEndTime(LocalDateTime.now().minusMinutes(1)));
        examService.archiveExam(examinationId);

        // 调用
        ExamRankRespVO rank = statisticsService.getExamRankByUserId(examinationId, USER_ID_A);
        // 断言：归档后仍可查看排名
        assertEquals(1, rank.getTotalCount());
        assertEquals(1, rank.getMyRank());
        assertEquals(0, new BigDecimal("8").compareTo(rank.getMyScore()));
        // 断言：只允许已发布考试的校验，仍然拒绝已归档的考试
        assertServiceException(() -> examService.validateExamPublished(examinationId), EXAM_NOT_PUBLISHED);
    }

    @Test
    public void testGetExamRankByUserId_draft() {
        // 准备参数：公布排名的考试，发布后撤回为草稿
        Long examinationId = createExam(false, exam -> exam.setRankVisible(true));
        examService.withdrawExam(examinationId);

        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getExamRankByUserId(examinationId, USER_ID_A),
                EXAM_NOT_PUBLISHED);
    }

    /**
     * 新增已出分的考生，以及有效答卷
     */
    private ExamCandidateDO createRankCandidate(Long examinationId, Long userId, String finalScore,
                                                ExamPassStatusEnum passStatus, LocalDateTime startTime,
                                                LocalDateTime submitTime) {
        ExamCandidateDO candidate = new ExamCandidateDO().setExaminationId(examinationId).setUserId(userId)
                .setFinalScore(new BigDecimal(finalScore)).setPassStatus(passStatus.getStatus());
        candidateMapper.insert(candidate);
        ExamAnswerDO answer = new ExamAnswerDO().setExaminationId(examinationId).setPaperId(1L)
                .setCandidateId(candidate.getId()).setUserId(userId).setStartTime(startTime)
                .setDeadlineTime(startTime.plusHours(1)).setSubmitTime(submitTime)
                .setStatus(ExamAnswerStatusEnum.FINISHED.getStatus());
        answerMapper.insert(answer);
        candidateMapper.updateById(new ExamCandidateDO().setId(candidate.getId()).setValidAnswerId(answer.getId()));
        candidate.setValidAnswerId(answer.getId());
        return candidate;
    }

    /**
     * 新增答卷试题；作答为 null 时表示未作答
     */
    private void createAnswerQuestion(Long examinationId, Long answerId, String userAnswer, LocalDateTime updateTime) {
        ExamAnswerQuestionDO question = new ExamAnswerQuestionDO().setExaminationId(examinationId).setAnswerId(answerId)
                .setQuestionId(single.getId()).setQuestionType(single.getType()).setFullScore(BigDecimal.ONE)
                .setSnapshot(new ExamQuestionDO.Snapshot())
                .setUserAnswer(userAnswer != null ? Collections.singletonList(userAnswer) : new ArrayList<>());
        question.setUpdateTime(updateTime);
        answerQuestionMapper.insert(question);
    }

    private void createEvent(Long examinationId, Long answerId, ExamEventTypeEnum eventType, String message,
                             LocalDateTime createTime) {
        ExamAnswerEventDO event = new ExamAnswerEventDO().setExaminationId(examinationId).setAnswerId(answerId)
                .setEventType(eventType.getType()).setUserIp(USER_IP)
                .setPayload(message != null ? new ExamAnswerEventDO.Payload().setMessage(message) : null);
        event.setCreateTime(createTime);
        answerEventMapper.insert(event);
    }

    private static AdminUserRespDTO buildUser(Long id, Long deptId) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setDeptId(deptId);
        return user;
    }

    private static AdminUserRespDTO buildUser(Long id, Long deptId, String username, String nickname) {
        AdminUserRespDTO user = buildUser(id, deptId);
        user.setUsername(username);
        user.setNickname(nickname);
        return user;
    }

    private Long createBank(String name, boolean practiceEnabled) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName(name).setPracticeEnabled(practiceEnabled)
                .setPracticeDeptIds(new ArrayList<>()).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

    private ExamQuestionDO createQuestion(Long bankId, ExamQuestionTypeEnum type, ExamQuestionDO.StandardAnswer answer,
                                          ExamQuestionDO.ScoreRule rule) {
        boolean choice = type == ExamQuestionTypeEnum.SINGLE || type == ExamQuestionTypeEnum.MULTIPLE;
        ExamQuestionDO question = new ExamQuestionDO().setBankId(bankId).setKnowledgeId(0L).setType(type.getType())
                .setDifficulty(2).setStem(type.getName() + "____和____").setStandardAnswer(answer).setScoreRule(rule)
                .setOptions(choice ? Arrays.asList(new ExamQuestionDO.Option("A", "选项一"),
                        new ExamQuestionDO.Option("B", "选项二"), new ExamQuestionDO.Option("C", "选项三")) : null)
                .setAnalysis("机密解析").setAllowAttachment(false)
                .setDefaultScore(new BigDecimal("2")).setStatus(CommonStatusEnum.ENABLE.getStatus());
        questionMapper.insert(question);
        return question;
    }

    /**
     * 新增并发布试卷：单选、多选、填空依次为 2、4、4 分，简答 10 分可选
     */
    private Long createPaper(boolean withEssay) {
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("试卷").setSuggestMinutes(60));
        List<ExamPaperComposeSaveReqVO.Question> questions = new ArrayList<>();
        questions.add(buildPaperQuestion(single, "2"));
        questions.add(buildPaperQuestion(multiple, "4"));
        questions.add(buildPaperQuestion(blank, "4"));
        if (withEssay) {
            questions.add(buildPaperQuestion(essay, "10"));
        }
        paperService.updatePaperCompose(new ExamPaperComposeSaveReqVO().setId(paperId)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("s1")
                        .setTitle("大题").setMode(ExamPaperModeEnum.FIXED.getMode())))
                .setRules(new ArrayList<>()).setQuestions(questions));
        paperService.publishPaper(paperId);
        return paperId;
    }

    private ExamPaperComposeSaveReqVO.Question buildPaperQuestion(ExamQuestionDO question, String score) {
        return new ExamPaperComposeSaveReqVO.Question().setSectionKey("s1").setQuestionId(question.getId())
                .setScore(new BigDecimal(score));
    }

    /**
     * 新增并发布考试；考生为 A、B，默认进行中、出分即显、答案出分后可见
     */
    private Long createExam(boolean withEssay, Consumer<ExamExaminationSaveReqVO> consumer) {
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(createPaper(withEssay), withEssay);
        consumer.accept(reqVO);
        Long examinationId = examService.createExam(reqVO);
        examService.publishExam(examinationId);
        return examinationId;
    }

    private ExamExaminationSaveReqVO buildExamSaveReqVO(Long paperId, boolean withEssay) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        return new ExamExaminationSaveReqVO().setName("考试").setCategoryId(0L).setPaperId(paperId)
                .setStartTime(now.minusMinutes(10)).setEndTime(now.plusHours(2)).setDurationMinutes(60)
                .setLateLimitMinutes(0).setMinSubmitMinutes(0).setPassScore(new BigDecimal(withEssay ? "12" : "6"))
                .setMaxAttempts(1).setScoreStrategy(ExamScoreStrategyEnum.HIGHEST.getStrategy())
                .setScopeType(ExamScopeTypeEnum.USER.getType())
                .setScopeUserIds(Arrays.asList(USER_ID_A, USER_ID_B))
                .setPasswordRequired(false).setMarkerUserIds(Collections.singletonList(MARKER_USER_ID))
                .setAnonymousMark(false).setAntiCheatConfig(new ExamExaminationDO.AntiCheatConfig().setShuffleQuestion(false)
                        .setShuffleOption(false).setMaxSwitchCount(0).setSingleSession(true))
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.IMMEDIATE.getType())
                .setStandardAnswerVisibleType(ExamStandardAnswerVisibleTypeEnum.AFTER_SCORE.getType());
    }

    private Long startAnswer(Long examinationId, Long userId) {
        return answerService.startAnswer(new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP, userId);
    }

    private String enterAnswer(Long answerId, Long userId) {
        ExamPortalAnswerEnterReqVO reqVO = new ExamPortalAnswerEnterReqVO();
        reqVO.setAnswerId(answerId);
        return answerService.enterAnswer(reqVO, userId).getSessionToken();
    }

    private ExamPortalAnswerItemReqVO buildAnswer(Long answerId, ExamQuestionDO question, String... userAnswer) {
        return new ExamPortalAnswerItemReqVO().setId(getAnswerQuestion(answerId, question).getId())
                .setUserAnswer(Arrays.asList(userAnswer)).setFlagged(false);
    }

    private ExamAnswerQuestionDO getAnswerQuestion(Long answerId, ExamQuestionDO question) {
        return convertMap(answerQuestionMapper.selectListByAnswerId(answerId),
                ExamAnswerQuestionDO::getQuestionId).get(question.getId());
    }

    private ExamPortalAnswerSaveReqVO buildSaveReqVO(Long answerId, String sessionToken, ExamPortalAnswerItemReqVO... items) {
        ExamPortalAnswerSaveReqVO reqVO = new ExamPortalAnswerSaveReqVO();
        reqVO.setItems(Arrays.asList(items));
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    private ExamPortalAnswerBaseReqVO buildBaseReqVO(Long answerId, String sessionToken) {
        ExamPortalAnswerBaseReqVO reqVO = new ExamPortalAnswerBaseReqVO();
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    /**
     * 开考、作答并交卷：单选、多选答对，填空只答对第 1 空，客观题得 8 分
     */
    private Long submitAnswer(Long examinationId, Long userId, boolean withEssay) {
        Long answerId = startAnswer(examinationId, userId);
        String sessionToken = enterAnswer(answerId, userId);
        List<ExamPortalAnswerItemReqVO> items = new ArrayList<>();
        items.add(buildAnswer(answerId, single, "A"));
        items.add(buildAnswer(answerId, multiple, "B", "A"));
        items.add(buildAnswer(answerId, blank, "甲", "错误"));
        if (withEssay) {
            items.add(buildAnswer(answerId, essay, "我的作答"));
        }
        answerService.saveAnswerList(buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamPortalAnswerItemReqVO[0])), userId);
        answerService.submitAnswer(buildBaseReqVO(answerId, sessionToken), userId);
        return answerId;
    }

}
