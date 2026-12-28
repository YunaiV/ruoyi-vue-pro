package cn.iocoder.yudao.module.exam.service.answer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeStateRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamTakeResultEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamResultServiceImpl;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkRecordService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link ExamTakeServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(TransactionAutoConfiguration.class) // 开启事务，使 @Transactional 与 TransactionTemplate 生效
@Import({ExamScoreEvaluator.class, ExamCategoryServiceImpl.class, ExamBankServiceImpl.class,
        ExamQuestionServiceImpl.class, ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class,
        ExamCandidateServiceImpl.class, ExamResultServiceImpl.class, ExamAnswerServiceImpl.class,
        ExamTakeServiceImpl.class, ExamPortalExamServiceImpl.class, ExamUserQuestionServiceImpl.class})
public class ExamTakeServiceImplTest extends BaseDbUnitTest {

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
    private ExamTakeService takeService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamQuestionMapper questionMapper;
    @Resource
    private ExamCandidateMapper candidateMapper;
    @Resource
    private ExamAnswerMapper answerMapper;
    @Resource
    private ExamAnswerQuestionMapper answerQuestionMapper;

    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private ExamCertificateService certificateService;
    @MockitoBean
    private ExamCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private ExamMarkRecordService markRecordService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @BeforeEach
    public void setUp() {
        // mock 方法：用户
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        for (Long userId : Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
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
    public void testStartAnswer_success() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});

        // 调用：重复开考时，返回同一份答卷
        Long answerId = startAnswer(examinationId, USER_ID_A);
        assertEquals(answerId, startAnswer(examinationId, USER_ID_A));
        // 断言
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(4, answer.getTotalCount());
        assertEquals(60, Duration.between(answer.getStartTime(), answer.getDeadlineTime()).toMinutes());
        assertEquals(1, candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getAttemptCount());
    }

    @Test
    public void testStartAnswer_concurrent() throws Exception {
        // 准备参数：允许考多次，避免由次数限制兜底
        Long examinationId = createExam(true, exam -> exam.setMaxAttempts(3));

        // 调用：同一考生同时开考
        List<Long> answerIds = executeConcurrently(() -> startAnswer(examinationId, USER_ID_A));
        // 断言：返回同一份答卷，且只计 1 次
        assertEquals(1, new HashSet<>(answerIds).size());
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(4L, answerQuestionMapper.selectCount());
        assertEquals(1, candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getAttemptCount());
    }

    @Test
    public void testSubmitAnswer_concurrent() throws Exception {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A"),
                buildAnswer(answerId, blank, "错误", "错误")));

        // 调用：同一答卷同时交卷
        executeConcurrently(() -> takeService.submitAnswer(USER_ID_A, buildBaseReqVO(answerId, token)));
        // 断言：只判分、同步错题 1 次
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(0, new BigDecimal("2").compareTo(answer.getTotalScore()));
        assertEquals(1, userQuestionService.getUserQuestion(USER_ID_A, blank.getId()).getWrongCount());
        assertEquals(answerId, candidateMapper.selectByExaminationIdAndUserId(
                examinationId, USER_ID_A).getValidAnswerId());
    }

    /**
     * 使用多个线程同时执行；任意一个线程抛出异常时，测试失败
     */
    private <T> List<T> executeConcurrently(Callable<T> callable) throws Exception {
        int count = 5;
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            CountDownLatch latch = new CountDownLatch(count);
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> TenantUtils.execute(1L, () -> {
                    latch.countDown();
                    latch.await();
                    return callable.call();
                })));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testStartAnswer_notCandidate() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言异常：不在名单中
        assertServiceException(() -> startAnswer(examinationId, 999L), CANDIDATE_NOT_EXISTS);

        // 调用，并断言异常：已移出名单
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        candidateMapper.updateById(new ExamCandidateDO().setId(candidate.getId())
                .setStatus(ExamCandidateStatusEnum.REMOVED.getStatus()));
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), CANDIDATE_NOT_EXISTS);
    }

    @Test
    public void testStartAnswer_time() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long notStartedExaminationId = createExam(false, exam -> exam.setStartTime(now.plusHours(1)));
        Long lateExaminationId = createExam(false, exam -> exam.setLateLimitMinutes(5));

        // 调用，并断言异常
        assertServiceException(() -> startAnswer(notStartedExaminationId, USER_ID_A), ANSWER_EXAM_NOT_STARTED);
        assertServiceException(() -> startAnswer(lateExaminationId, USER_ID_A), ANSWER_LATE);
    }

    @Test
    public void testStartAnswer_countExceed() {
        // 准备参数：及格分高于客观题得分，因此第 1 次不及格
        Long examinationId = createExam(false, exam -> exam.setPassScore(new BigDecimal("10")).setMaxAttempts(2));
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言：允许补考
        assertTrue(submitAnswer(examinationId, USER_ID_A, false) > 0);

        // 调用，并断言异常：次数用完
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), ATTEMPT_COUNT_EXCEED);
    }

    @Test
    public void testStartAnswer_passed() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(3));
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言异常
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), ANSWER_PASSED);
    }

    @Test
    public void testStartAnswer_password() {
        // mock 方法
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(passwordEncoder.matches(eq("1024"), eq("encoded"))).thenReturn(true);
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setPasswordRequired(true).setAccessPassword("1024"));
        ExamPortalAnswerStartReqVO reqVO = new ExamPortalAnswerStartReqVO().setExaminationId(examinationId).setPassword("1");

        // 调用，并断言异常：口令错误
        assertServiceException(() -> takeService.startAnswer(USER_ID_A, reqVO, USER_IP), ANSWER_PASSWORD_ERROR);

        // 调用，并断言：口令正确
        reqVO.setPassword("1024");
        assertTrue(takeService.startAnswer(USER_ID_A, reqVO, USER_IP) > 0);
    }

    @Test
    public void testEnterAnswer_noAnswerLeak() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamTakeEnterReqVO reqVO = new ExamTakeEnterReqVO();
        reqVO.setAnswerId(answerId);

        // 调用
        ExamTakeEnterRespVO respVO = takeService.enterAnswer(USER_ID_A, reqVO);
        // 断言：不能包含答案、解析、判分规则
        assertEquals(ExamTakeResultEnum.OK.getResult(), respVO.getResult());
        assertEquals(4, respVO.getQuestions().size());
        assertEquals(2, respVO.getQuestions().get(2).getBlankCount());
        String json = JsonUtils.toJsonString(respVO);
        for (String text : Arrays.asList("机密解析", "参考答案", "standardAnswer", "analysis", "scoreRule", "keywords")) {
            assertFalse(json.contains(text), text);
        }
    }

    @Test
    public void testEnterAnswer_otherUser() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String sessionToken = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言异常：用户 B 不能访问用户 A 的答卷，即使拿到了令牌
        assertServiceException(() -> enterAnswer(answerId, USER_ID_B), ANSWER_NOT_EXISTS);
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_B, buildSaveReqVO(answerId, sessionToken)),
                ANSWER_NOT_EXISTS);
        assertServiceException(() -> takeService.heartbeat(USER_ID_B, buildBaseReqVO(answerId, sessionToken)),
                ANSWER_NOT_EXISTS);
        assertServiceException(() -> takeService.submitAnswer(USER_ID_B, buildBaseReqVO(answerId, sessionToken)),
                ANSWER_NOT_EXISTS);
    }

    @Test
    public void testEnterAnswer_kick() {
        // 准备参数：单设备作答
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String oldToken = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言：其它设备进入后，直接获得新令牌
        String newToken = enterAnswer(answerId, USER_ID_A);
        assertNotEquals(oldToken, newToken);

        // 断言：原设备被踢下线，且不能保存作答
        ExamTakeStateRespVO saveRespVO = takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(
                answerId, oldToken, buildAnswer(answerId, single, "A")));
        assertEquals(ExamTakeResultEnum.KICKED.getResult(), saveRespVO.getResult());
        assertEquals(ExamTakeResultEnum.KICKED.getResult(),
                takeService.heartbeat(USER_ID_A, buildBaseReqVO(answerId, oldToken)).getResult());
        assertTrue(getAnswerQuestion(answerId, single).getUserAnswer().isEmpty());
    }

    @Test
    public void testSaveAnswerList_lastWrite() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言：同一请求内重复提交时，以最后一次为准
        assertEquals(ExamTakeResultEnum.OK.getResult(), takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(
                answerId, token, buildAnswer(answerId, single, "B"), buildAnswer(answerId, single, "C"))).getResult());
        assertEquals(Collections.singletonList("C"), getAnswerQuestion(answerId, single).getUserAnswer());

        // 调用，并断言：后到达的作答覆盖之前的作答
        takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A")));
        assertEquals(Collections.singletonList("A"), getAnswerQuestion(answerId, single).getUserAnswer());
    }

    @Test
    public void testSaveAnswerList_invalid() {
        // 准备参数
        Long answerId = startAnswer(createExam(true, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        Long otherAnswerId = startAnswer(createExam(false, exam -> {}), USER_ID_B);

        // 调用，并断言异常：单选题提交多个选项
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, single, "A", "B"))), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：选项标识不正确
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, multiple, "<script>"))), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：附件地址不正确
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, essay, "作答", "javascript:alert(1)"))), ANSWER_ATTACHMENT_INVALID);

        // 调用，并断言异常：提交其他人答卷的试题
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(otherAnswerId, single, "A"))), ANSWER_CONTENT_INVALID);
    }

    @Test
    public void testHeartbeat_notices() {
        // 准备参数：监考员先后发送警告、补时
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        answerService.warnAnswer(answerId, "请勿交头接耳", ADMIN_USER_ID);
        answerService.extendAnswer(answerId, 5, "设备故障", ADMIN_USER_ID);

        // 调用，并断言：每次心跳都返回最近的监考通知，由前端去重
        for (int i = 0; i < 2; i++) {
            ExamTakeStateRespVO respVO = takeService.heartbeat(USER_ID_A, buildBaseReqVO(answerId, token));
            assertEquals(ExamTakeResultEnum.OK.getResult(), respVO.getResult());
            assertEquals(2, respVO.getNotices().size());
            assertEquals(ExamEventTypeEnum.WARN.getType(), respVO.getNotices().get(0).getEventType());
            assertEquals("请勿交头接耳", respVO.getNotices().get(0).getMessage());
            assertEquals(ExamEventTypeEnum.EXTEND.getType(), respVO.getNotices().get(1).getEventType());
            assertEquals(5, respVO.getNotices().get(1).getMinutes());
        }
    }

    @Test
    public void testReportSwitch_exceed() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.getAntiCheatConfig().setMaxSwitchCount(2));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);

        takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A")));

        // 调用，并断言：第 1 次
        ExamTakeStateRespVO respVO = takeService.reportSwitch(USER_ID_A, buildBaseReqVO(answerId, token), USER_IP);
        assertEquals(ExamTakeResultEnum.OK.getResult(), respVO.getResult());
        assertEquals(1, respVO.getSwitchCount());

        // 调用，并断言：达到上限，自动收卷，已保存的作答参与判分
        respVO = takeService.reportSwitch(USER_ID_A, buildBaseReqVO(answerId, token), USER_IP);
        assertEquals(ExamTakeResultEnum.SUBMITTED.getResult(), respVO.getResult());
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamSubmitTypeEnum.SWITCH.getType(), answer.getSubmitType());
        assertEquals(0, new BigDecimal("2").compareTo(answer.getTotalScore()));
    }

    @Test
    public void testHeartbeat_switchExceed() {
        // 准备参数：切屏次数已达到上限，但上报后没有收卷成功
        Long examinationId = createExam(false, exam -> exam.getAntiCheatConfig().setMaxSwitchCount(2));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        answerMapper.updateById(new ExamAnswerDO().setId(answerId).setSwitchCount(2));

        // 调用，并断言：心跳时补查上限，自动收卷
        assertEquals(ExamTakeResultEnum.SUBMITTED.getResult(),
                takeService.heartbeat(USER_ID_A, buildBaseReqVO(answerId, token)).getResult());
        assertEquals(ExamSubmitTypeEnum.SWITCH.getType(), answerMapper.selectById(answerId).getSubmitType());
    }

    @Test
    public void testSubmitAnswer_success() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        // 断言
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(ExamSubmitTypeEnum.MANUAL.getType(), answer.getSubmitType());
        assertEquals(0, new BigDecimal("8").compareTo(answer.getTotalScore()));
        assertTrue(answer.getPassed());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), candidate.getPassStatus());
        assertEquals(answerId, candidate.getValidAnswerId());
    }

    @Test
    public void testSubmitAnswer_minSubmitMinutes() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> exam.setMinSubmitMinutes(10)), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言异常
        assertServiceException(() -> takeService.submitAnswer(USER_ID_A, buildBaseReqVO(answerId, token)),
                ANSWER_MIN_SUBMIT, 10);
    }

    @Test
    public void testSubmitAnswer_timeout() {
        // 准备参数：已超过截止时间与宽限时间
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        LocalDateTime deadlineTime = LocalDateTime.now().withNano(0).minusMinutes(1);
        answerMapper.updateById(new ExamAnswerDO().setId(answerId).setDeadlineTime(deadlineTime));

        // 调用，并断言：超时后的作答不能保存，按截止时间收卷
        assertEquals(ExamTakeResultEnum.SUBMITTED.getResult(), takeService.saveAnswerList(USER_ID_A,
                buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A"))).getResult());
        assertEquals(ExamTakeResultEnum.SUBMITTED.getResult(), takeService.submitAnswer(USER_ID_A,
                buildBaseReqVO(answerId, token)).getResult());
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamSubmitTypeEnum.TIMEOUT.getType(), answer.getSubmitType());
        assertEquals(deadlineTime, answer.getSubmitTime());
        assertEquals(0, answer.getTotalScore().signum());
        assertTrue(getAnswerQuestion(answerId, single).getUserAnswer().isEmpty());
    }

    @Test
    public void testSubmitAnswer_scoreStrategyFirst() {
        // 准备参数：首次分；第 1 次未作答得 0 分，第 2 次 8 分
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(2).setScoreStrategy(3));
        Long firstAnswerId = startAnswer(examinationId, USER_ID_A);
        takeService.submitAnswer(USER_ID_A, buildBaseReqVO(firstAnswerId, enterAnswer(firstAnswerId, USER_ID_A)));

        // 调用
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(firstAnswerId, candidate.getValidAnswerId());
        assertEquals(ExamPassStatusEnum.FAILED.getStatus(), candidate.getPassStatus());
    }

    // ========== 构造数据 ==========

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
        return takeService.startAnswer(userId, new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP);
    }

    private String enterAnswer(Long answerId, Long userId) {
        ExamTakeEnterReqVO reqVO = new ExamTakeEnterReqVO();
        reqVO.setAnswerId(answerId);
        return takeService.enterAnswer(userId, reqVO).getSessionToken();
    }

    private ExamTakeAnswerItemReqVO buildAnswer(Long answerId, ExamQuestionDO question, String... userAnswer) {
        return new ExamTakeAnswerItemReqVO().setId(getAnswerQuestion(answerId, question).getId())
                .setUserAnswer(Arrays.asList(userAnswer)).setFlagged(false);
    }

    private ExamAnswerQuestionDO getAnswerQuestion(Long answerId, ExamQuestionDO question) {
        return convertMap(answerQuestionMapper.selectListByAnswerId(answerId),
                ExamAnswerQuestionDO::getQuestionId).get(question.getId());
    }

    private ExamTakeSaveReqVO buildSaveReqVO(Long answerId, String sessionToken, ExamTakeAnswerItemReqVO... items) {
        ExamTakeSaveReqVO reqVO = new ExamTakeSaveReqVO();
        reqVO.setItems(Arrays.asList(items));
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    private ExamTakeBaseReqVO buildBaseReqVO(Long answerId, String sessionToken) {
        ExamTakeBaseReqVO reqVO = new ExamTakeBaseReqVO();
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
        List<ExamTakeAnswerItemReqVO> items = new ArrayList<>();
        items.add(buildAnswer(answerId, single, "A"));
        items.add(buildAnswer(answerId, multiple, "B", "A"));
        items.add(buildAnswer(answerId, blank, "甲", "错误"));
        if (withEssay) {
            items.add(buildAnswer(answerId, essay, "我的作答"));
        }
        takeService.saveAnswerList(userId, buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamTakeAnswerItemReqVO[0])));
        takeService.submitAnswer(userId, buildBaseReqVO(answerId, sessionToken));
        return answerId;
    }

}
