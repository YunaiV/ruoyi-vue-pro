package cn.iocoder.yudao.module.exam.service.answer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamAnswerServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamAnswerServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamPortalExamService portalExamService;

    @Test
    public void testSubmitAnswer_idempotent() {
        // 准备参数
        Long answerId = submitAnswer(createExam(false, exam -> {}), USER_ID_A, false);

        // 调用，并断言：重复收卷时返回 false，且交卷方式不变
        assertFalse(answerService.submitAnswer(answerId, ExamSubmitTypeEnum.FORCE.getType()));
        assertEquals(ExamSubmitTypeEnum.MANUAL.getType(), answerMapper.selectById(answerId).getSubmitType());
    }

    @Test
    public void testSubmitAnswer_timeoutAfterExtend() {
        // 准备参数：定时任务查询后、收卷前，监考员完成了补时
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);

        // 调用，并断言：没有到截止时间，不能按超时收卷
        assertFalse(answerService.submitAnswer(answerId, ExamSubmitTypeEnum.TIMEOUT.getType()));
        assertEquals(ExamAnswerStatusEnum.ANSWERING.getStatus(), answerMapper.selectById(answerId).getStatus());
    }

    @Test
    public void testExtendAnswer_exceedEndTime() {
        // 准备参数：补时后超过考试的截止时间
        Long examinationId = createExam(false, exam -> exam.setEndTime(exam.getStartTime().plusMinutes(70)));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        LocalDateTime deadlineTime = answerMapper.selectById(answerId).getDeadlineTime();

        // 调用
        answerService.extendAnswer(answerId, 30, "设备故障", ADMIN_USER_ID);
        // 断言
        assertEquals(deadlineTime.plusMinutes(30), answerMapper.selectById(answerId).getDeadlineTime());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(30, candidate.getExtraMinutes());
        assertEquals(deadlineTime.plusMinutes(30), candidate.getCustomEndTime());
    }

    @Test
    public void testAdjustCandidateList_updateDeadline() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        LocalDateTime deadlineTime = answerMapper.selectById(answerId).getDeadlineTime();
        Long candidateId = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getId();

        // 调用
        candidateService.adjustCandidateList(new ExamCandidateAdjustReqVO().setExaminationId(examinationId)
                .setIds(Collections.singletonList(candidateId)).setExtraMinutes(15).setExtraAttempts(1)
                .setUpdateCustomEndTime(false).setReason("照顾"));
        // 断言：答题中的答卷，截止时间同步延长
        assertEquals(deadlineTime.plusMinutes(15), answerMapper.selectById(answerId).getDeadlineTime());
    }

    @Test
    public void testViolateAnswer() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(3));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);

        // 调用
        answerService.violateAnswer(answerId, "替考", ADMIN_USER_ID);
        // 断言：成绩锁定为 0 分、违纪，且不能再考
        assertEquals(ExamAnswerStatusEnum.INVALID.getStatus(), answerMapper.selectById(answerId).getStatus());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamPassStatusEnum.VIOLATION.getStatus(), candidate.getPassStatus());
        assertEquals(0, candidate.getFinalScore().signum());
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), ANSWER_VIOLATION);

        // 调用，并断言：解除后恢复答卷与成绩
        candidateService.cancelCandidateViolation(candidate.getId());
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answerMapper.selectById(answerId).getStatus());
        candidate = candidateMapper.selectById(candidate.getId());
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), candidate.getPassStatus());
        assertEquals(0, new BigDecimal("8").compareTo(candidate.getFinalScore()));
    }

    @Test
    public void testGetMonitorAnswerPage_nickname() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        startAnswer(examinationId, USER_ID_A);
        Long answerIdB = startAnswer(examinationId, USER_ID_B);
        ExamMonitorAnswerPageReqVO reqVO = new ExamMonitorAnswerPageReqVO().setExaminationId(examinationId);

        // 调用，并断言：没有筛选条件
        assertEquals(2L, answerService.getMonitorAnswerPage(reqVO).getTotal());

        // 调用，并断言：按昵称
        PageResult<ExamAnswerDO> pageResult = answerService.getMonitorAnswerPage(reqVO.setNickname("用户102"));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(answerIdB, pageResult.getList().get(0).getId());

        // 调用，并断言：没有匹配的用户时返回空，不会忽略筛选条件
        assertEquals(0L, answerService.getMonitorAnswerPage(reqVO.setNickname("不存在")).getTotal());
    }

    @Test
    public void testForceSubmitAnswer() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);

        // 调用
        answerService.forceSubmitAnswer(answerId, ADMIN_USER_ID);
        // 断言
        assertEquals(ExamSubmitTypeEnum.FORCE.getType(), answerMapper.selectById(answerId).getSubmitType());
        assertServiceException(() -> answerService.forceSubmitAnswer(answerId, ADMIN_USER_ID),
                ANSWER_NOT_ANSWERING);
    }

    @Test
    public void testGetTimeoutAnswerIdList() {
        // 准备参数：宽限时间内、超过宽限时间各 1 份
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = startAnswer(examinationId, USER_ID_A);
        Long answerIdB = startAnswer(examinationId, USER_ID_B);
        LocalDateTime now = LocalDateTime.now();
        answerMapper.updateById(new ExamAnswerDO().setId(answerIdA).setDeadlineTime(now.minusSeconds(5)));
        answerMapper.updateById(new ExamAnswerDO().setId(answerIdB).setDeadlineTime(now.minusSeconds(60)));

        // 调用，并断言
        assertEquals(Collections.singletonList(answerIdB), answerService.getTimeoutAnswerIdList(10));
    }

    @Test
    public void testGetMonitorAnswerPage() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        enterAnswer(startAnswer(examinationId, USER_ID_A), USER_ID_A);
        startAnswer(examinationId, USER_ID_B);
        ExamMonitorAnswerPageReqVO reqVO = new ExamMonitorAnswerPageReqVO().setExaminationId(examinationId);

        // 调用，并断言：B 没有心跳，因此离线
        assertEquals(2L, answerService.getMonitorAnswerPage(reqVO).getTotal());
        assertEquals(USER_ID_A, answerService.getMonitorAnswerPage(reqVO.setOnline(true))
                .getList().get(0).getUserId());
        assertEquals(USER_ID_B, answerService.getMonitorAnswerPage(reqVO.setOnline(false))
                .getList().get(0).getUserId());
        assertEquals(1L, answerService.getMonitorAnswerPage(reqVO.setOnline(null)
                .setNickname("用户101")).getTotal());
    }

    @Test
    public void testGetAnswerDetail_scoreNotVisible() {
        // 准备参数：手动公布成绩
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType())
                .setMaxAttempts(2));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        ExamAnswerDO answer = answerMapper.selectById(answerId);

        // 调用，并断言异常：未公布时，不返回成绩
        assertServiceException(() -> portalExamService.getAnswerDetail(answerId, USER_ID_A),
                ANSWER_NOT_VISIBLE);
        // 断言：不能通过“可补考”推断是否及格
        assertEquals(ExamPortalExamStatusEnum.WAIT_SCORE.getStatus(), portalExamService.getDisplayStatus(
                examService.getExam(examinationId), candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A),
                Collections.singletonList(answer)));

        // 调用，并断言：公布后可见
        examService.publishExamScore(examinationId);
        assertTrue(portalExamService.getAnswerDetail(answerId, USER_ID_A).getAnswerVisible());

        // 调用，并断言异常：不能重复公布
        assertServiceException(() -> examService.publishExamScore(examinationId), EXAM_SCORE_PUBLISHED);
    }

    @Test
    public void testGetAnswerDetail_answerNotVisible() {
        // 准备参数：答案不可见
        Long answerId = submitAnswer(createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.NEVER.getType())), USER_ID_A, false);

        // 调用
        ExamPortalAnswerDetailRespVO respVO = portalExamService.getAnswerDetail(answerId, USER_ID_A);
        // 断言：返回总分，不返回逐题的对错与答案
        assertNotNull(respVO.getTotalScore());
        assertFalse(respVO.getAnswerVisible());
        respVO.getQuestions().forEach(question -> {
            assertNull(question.getStandardAnswer());
            assertNull(question.getAnalysis());
            assertNull(question.getResult());
            assertNull(question.getFinalScore());
        });

        // 调用，并断言异常：用户 B 不能查看用户 A 的答卷
        assertServiceException(() -> portalExamService.getAnswerDetail(answerId, USER_ID_B), ANSWER_NOT_EXISTS);
    }

}
