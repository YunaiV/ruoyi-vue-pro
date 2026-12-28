package cn.iocoder.yudao.module.exam.service.answer;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeStateRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSwitchReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerEventMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamTakeResultEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link ExamTakeServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamTakeServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamAnswerEventMapper answerEventMapper;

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
        ExamTakeSaveReqVO reqVO = buildSaveReqVO(answerId, token, buildAnswer(answerId, single, 1, "A"),
                buildAnswer(answerId, blank, 1, "错误", "错误"));

        // 调用：同一答卷同时交卷
        executeConcurrently(() -> takeService.submitAnswer(USER_ID_A, reqVO));
        // 断言：只判分、同步错题 1 次
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(0, new BigDecimal("2").compareTo(answer.getTotalScore()));
        assertTrue(answer.getWrongSynced());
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

        // 调用，并断言异常：前 4 次提示剩余次数，第 5 次锁定
        for (int count = 4; count > 0; count--) {
            assertServiceException(() -> takeService.startAnswer(USER_ID_A, reqVO, USER_IP),
                    ANSWER_PASSWORD_ERROR, count);
        }
        assertServiceException(() -> takeService.startAnswer(USER_ID_A, reqVO, USER_IP),
                ANSWER_PASSWORD_LOCKED);

        // 调用，并断言异常：锁定后，口令正确也不能开考
        reqVO.setPassword("1024");
        assertServiceException(() -> takeService.startAnswer(USER_ID_A, reqVO, USER_IP),
                ANSWER_PASSWORD_LOCKED);

        // 调用，并断言：不影响其他考生
        assertTrue(takeService.startAnswer(USER_ID_B, reqVO, USER_IP) > 0);
    }

    @Test
    public void testEnterAnswer_noAnswerLeak() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamTakeEnterReqVO reqVO = new ExamTakeEnterReqVO();
        reqVO.setAnswerId(answerId);

        // 调用
        ExamTakeEnterRespVO respVO = takeService.enterAnswer(USER_ID_A, reqVO, USER_IP);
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
        assertServiceException(() -> takeService.heartbeat(USER_ID_B, buildSaveReqVO(answerId, sessionToken)),
                ANSWER_NOT_EXISTS);
        assertServiceException(() -> takeService.submitAnswer(USER_ID_B, buildSaveReqVO(answerId, sessionToken)),
                ANSWER_NOT_EXISTS);
    }

    @Test
    public void testEnterAnswer_takeover() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String oldToken = enterAnswer(answerId, USER_ID_A);
        ExamTakeEnterReqVO reqVO = new ExamTakeEnterReqVO();
        reqVO.setAnswerId(answerId);

        // 调用，并断言：其它设备需要确认，且不返回试题
        ExamTakeEnterRespVO confirmRespVO = takeService.enterAnswer(USER_ID_A, reqVO, USER_IP);
        assertEquals(ExamTakeResultEnum.NEED_CONFIRM.getResult(), confirmRespVO.getResult());
        assertTrue(confirmRespVO.getQuestions() == null || confirmRespVO.getQuestions().isEmpty());

        // 调用，并断言：确认后，原设备被踢下线，且不能保存作答
        String newToken = takeService.enterAnswer(USER_ID_A, reqVO.setForce(true), USER_IP).getSessionToken();
        assertNotEquals(oldToken, newToken);
        ExamTakeSaveRespVO saveRespVO = takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(
                answerId, oldToken, buildAnswer(answerId, single, 1, "A")));
        assertEquals(ExamTakeResultEnum.KICKED.getResult(), saveRespVO.getResult());
        assertTrue(getAnswerQuestion(answerId, single).getUserAnswer().isEmpty());
    }

    @Test
    public void testSaveAnswerList_revision() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, single, 5, "B")));

        // 调用，并断言：乱序到达的旧作答，不会覆盖新作答
        ExamTakeSaveRespVO.Item staleItem = takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, single, 3, "C"))).getItems().get(0);
        assertEquals(ExamTakeResultEnum.STALE.getResult(), staleItem.getResult());
        assertEquals(5L, staleItem.getRevision());
        assertEquals(Collections.singletonList("B"), staleItem.getUserAnswer());

        // 调用，并断言：重复提交相同序号
        assertEquals(ExamTakeResultEnum.OK.getResult(), takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(
                answerId, token, buildAnswer(answerId, single, 5, "B"))).getItems().get(0).getResult());
        assertEquals(Collections.singletonList("B"), getAnswerQuestion(answerId, single).getUserAnswer());
    }

    @Test
    public void testSaveAnswerList_invalid() {
        // 准备参数
        Long answerId = startAnswer(createExam(true, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        Long otherAnswerId = startAnswer(createExam(false, exam -> {}), USER_ID_B);

        // 调用，并断言异常：单选题提交多个选项
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, single, 1, "A", "B"))), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：选项标识不正确
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, multiple, 1, "<script>"))), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：附件地址不正确
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(answerId, essay, 1, "作答", "javascript:alert(1)"))), ANSWER_ATTACHMENT_INVALID);

        // 调用，并断言异常：提交其他人答卷的试题
        assertServiceException(() -> takeService.saveAnswerList(USER_ID_A, buildSaveReqVO(answerId, token,
                buildAnswer(otherAnswerId, single, 1, "A"))), ANSWER_CONTENT_INVALID);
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
            ExamTakeStateRespVO respVO = takeService.heartbeat(USER_ID_A, buildSaveReqVO(answerId, token));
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

        // 调用，并断言：第 1 次；返回页面后补充时长，不重复计数
        assertEquals(1, reportSwitch(answerId, token, "event-1", null).getSwitchCount());
        assertEquals(1, reportSwitch(answerId, token, "event-1", 3000L).getSwitchCount());
        assertEquals(3000L, answerEventMapper.selectByAnswerIdAndClientEventId(
                answerId, "event-1").getDurationMs());

        // 调用，并断言：达到上限，自动收卷，且同时提交的作答不会丢失
        ExamTakeStateRespVO respVO = reportSwitch(answerId, token, "event-2", null);
        assertEquals(ExamTakeResultEnum.SUBMITTED.getResult(), respVO.getResult());
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamSubmitTypeEnum.SWITCH.getType(), answer.getSubmitType());
        assertEquals(0, new BigDecimal("2").compareTo(answer.getTotalScore()));
    }

    private ExamTakeStateRespVO reportSwitch(Long answerId, String token, String eventId, Long durationMs) {
        ExamTakeSwitchReqVO reqVO = new ExamTakeSwitchReqVO();
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(token);
        reqVO.setItems(Collections.singletonList(buildAnswer(answerId, single, 1, "A")));
        reqVO.setEventType(ExamEventTypeEnum.SWITCH_SCREEN.getType()).setClientEventId(eventId)
                .setDurationMs(durationMs);
        return takeService.reportSwitch(USER_ID_A, reqVO, USER_IP);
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
        assertServiceException(() -> takeService.submitAnswer(USER_ID_A, buildSaveReqVO(answerId, token)),
                ANSWER_MIN_SUBMIT, 10);
    }

    @Test
    public void testSubmitAnswer_timeout() {
        // 准备参数：已超过截止时间与宽限时间
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        LocalDateTime deadlineTime = LocalDateTime.now().withNano(0).minusMinutes(1);
        answerMapper.updateById(new ExamAnswerDO().setId(answerId).setDeadlineTime(deadlineTime));

        // 调用，并断言：超时后的作答，不参与判分
        assertEquals(ExamTakeResultEnum.SUBMITTED.getResult(), takeService.submitAnswer(USER_ID_A,
                buildSaveReqVO(answerId, token, buildAnswer(answerId, single, 1, "A"))).getResult());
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
        takeService.submitAnswer(USER_ID_A, buildSaveReqVO(firstAnswerId, enterAnswer(firstAnswerId, USER_ID_A)));

        // 调用
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(firstAnswerId, candidate.getValidAnswerId());
        assertEquals(ExamPassStatusEnum.FAILED.getStatus(), candidate.getPassStatus());
    }

}
