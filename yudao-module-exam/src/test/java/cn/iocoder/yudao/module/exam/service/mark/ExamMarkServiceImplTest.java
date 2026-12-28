package cn.iocoder.yudao.module.exam.service.mark;

import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkTransferReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkActionTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.exam.ExamCorrectionService;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ExamMarkServiceImpl} 的单元测试；包含勘误与人工定分之间的关系
 *
 * @author 芋道源码
 */
public class ExamMarkServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamMarkService markService;
    @Resource
    private ExamMarkRecordService markRecordService;
    @Resource
    private ExamCorrectionService correctionService;

    @Test
    public void testGetMarkExamList() {
        // 准备参数：两场考试的阅卷人不同
        Long examinationId = createExam(true, exam -> {});
        createExam(true, exam -> exam.setMarkerUserIds(Collections.singletonList(ADMIN_USER_ID)));

        // 调用，并断言：没有“查看全部”权限时，只返回本人负责的考试
        List<ExamExaminationDO> list = markService.getMarkExamList(MARKER_USER_ID, false);
        assertEquals(1, list.size());
        assertEquals(examinationId, list.get(0).getId());
        assertTrue(markService.getMarkExamList(USER_ID_B, false).isEmpty());
        assertEquals(2, markService.getMarkExamList(USER_ID_B, true).size());
    }

    @Test
    public void testGetMarkAnswerDetail_permission() {
        // 准备参数：考试有两名阅卷人
        Long answerId = submitAnswer(createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID))), USER_ID_A, true);
        assertEquals(ExamAnswerStatusEnum.MARKING.getStatus(), answerMapper.selectById(answerId).getStatus());
        assertNull(answerMapper.selectById(answerId).getPassed());

        // 调用，并断言异常：不是阅卷人
        assertServiceException(() -> markService.getMarkAnswerDetail(answerId, USER_ID_B, false), MARK_NO_PERMISSION);

        // 调用，并断言：待阅卷时，不需要领取，每名阅卷人都可以批改
        assertTrue(markService.getMarkAnswerDetail(answerId, MARKER_USER_ID, false).getEditable());
        assertTrue(markService.getMarkAnswerDetail(answerId, ADMIN_USER_ID, false).getEditable());

        // 调用，并断言：完成后，只有实际的阅卷人、有“查看全部”权限的人可以查看，且不能再批改
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        assertFalse(markService.getMarkAnswerDetail(answerId, MARKER_USER_ID, false).getEditable());
        assertFalse(markService.getMarkAnswerDetail(answerId, ADMIN_USER_ID, true).getEditable());

        // 调用，并断言异常：完成后，其他阅卷人不能查看
        assertServiceException(() -> markService.getMarkAnswerDetail(answerId, ADMIN_USER_ID, false),
                MARK_NO_PERMISSION);
    }

    @Test
    public void testScoreQuestion_multipleMarkers() {
        // 准备参数：两名阅卷人同时打开同一份答卷
        Long answerId = submitAnswer(createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID))), USER_ID_A, true);
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, essay);
        ExamMarkScoreReqVO reqVO = new ExamMarkScoreReqVO().setAnswerId(answerId).setId(question.getId())
                .setVersion(question.getVersion()).setScore(new BigDecimal("6"));

        // 调用，并断言异常：先提交的成功，后提交的版本号已过期，不会覆盖
        markService.scoreQuestion(reqVO, MARKER_USER_ID, false);
        assertServiceException(() -> markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId)
                .setId(question.getId()).setVersion(question.getVersion()).setScore(BigDecimal.ONE),
                ADMIN_USER_ID, false), MARK_VERSION_CONFLICT);
        // 断言：保留先提交的分数、阅卷人
        ExamAnswerQuestionDO newQuestion = getAnswerQuestion(answerId, essay);
        assertEquals(0, new BigDecimal("6").compareTo(newQuestion.getFinalScore()));
        assertEquals(MARKER_USER_ID, newQuestion.getMarkerUserId());

        // 调用，并断言：由另一名阅卷人完成；答卷记录完成人，流水记录实际打分人
        markService.finishAnswer(answerId, ADMIN_USER_ID, false);
        assertEquals(ADMIN_USER_ID, answerMapper.selectById(answerId).getMarkerUserId());
        assertEquals(MARKER_USER_ID, markRecordService.getMarkRecordListByAnswerId(answerId).get(0).getOperatorUserId());

        // 调用，并断言异常：不能重复完成
        assertServiceException(() -> markService.finishAnswer(answerId, MARKER_USER_ID, false), MARK_NOT_PENDING);
    }

    private void scoreEssay(Long answerId, String score, Long userId) {
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, essay);
        markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId).setId(question.getId())
                .setVersion(question.getVersion()).setScore(new BigDecimal(score)), userId, false);
    }

    @Test
    public void testTransferAnswer() {
        // 准备参数
        Long answerId = submitAnswer(createExam(true, exam -> {}), USER_ID_A, true);
        ExamMarkTransferReqVO reqVO = new ExamMarkTransferReqVO().setAnswerId(answerId).setMarkerUserId(USER_ID_B);

        // 调用，并断言异常：新的阅卷人不负责该考试
        assertServiceException(() -> markService.transferAnswer(reqVO), MARK_USER_NOT_MARKER);

        // 调用，并断言
        markService.transferAnswer(reqVO.setMarkerUserId(MARKER_USER_ID));
        assertEquals(MARKER_USER_ID, answerMapper.selectById(answerId).getMarkerUserId());

        // 调用，并断言异常：已完成阅卷
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        assertServiceException(() -> markService.transferAnswer(reqVO), MARK_NOT_PENDING);
    }

    @Test
    public void testGetMarkAnswerPage() {
        // 准备参数：匿名阅卷
        Long examinationId = createExam(true, exam -> exam.setAnonymousMark(true));
        submitAnswer(examinationId, USER_ID_A, true);
        ExamMarkPageReqVO reqVO = new ExamMarkPageReqVO().setExaminationId(examinationId);

        // 调用
        List<ExamMarkAnswerRespVO> list = markService.getMarkAnswerPage(reqVO, MARKER_USER_ID, false).getList();
        // 断言：匿名阅卷时，不返回考生信息
        assertEquals(1, list.size());
        assertNull(list.get(0).getNickname());
        assertEquals(1L, list.get(0).getPendingCount());

        // 调用，并断言：不是阅卷人时，看不到答卷
        assertTrue(markService.getMarkAnswerPage(reqVO, USER_ID_B, false).getList().isEmpty());
    }

    @Test
    public void testGetMarkAnswer_notAnonymous() {
        // 准备参数：不匿名阅卷，且已指派阅卷人
        Long examinationId = createExam(true, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        markService.transferAnswer(new ExamMarkTransferReqVO().setAnswerId(answerId).setMarkerUserId(MARKER_USER_ID));
        // mock 方法
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(10L);
        dept.setName("研发部");
        when(deptApi.getDeptMap(anyCollection())).thenReturn(Collections.singletonMap(10L, dept));
        when(deptApi.getDept(10L)).thenReturn(dept);

        // 调用，并断言：列表返回考生、阅卷人信息
        ExamMarkAnswerRespVO answer = markService.getMarkAnswerPage(new ExamMarkPageReqVO()
                .setExaminationId(examinationId), MARKER_USER_ID, false).getList().get(0);
        assertEquals("用户" + USER_ID_A, answer.getNickname());
        assertEquals("研发部", answer.getDeptName());
        assertEquals("用户" + MARKER_USER_ID, answer.getMarkerUserName());

        // 调用，并断言：详情返回考生信息
        ExamAnswerDetailRespVO detail = markService.getMarkAnswerDetail(answerId, MARKER_USER_ID, false);
        assertEquals("用户" + USER_ID_A, detail.getNickname());
        assertEquals("研发部", detail.getDeptName());

        // 调用，并断言：用户已删除时，仍然可以查看答卷
        when(adminUserApi.getUser(USER_ID_A)).thenReturn(null);
        detail = markService.getMarkAnswerDetail(answerId, MARKER_USER_ID, false);
        assertNull(detail.getNickname());
        assertEquals(1, detail.getAttemptIndex());
    }

    @Test
    public void testGetMarkAnswerDetail_noTotalScore() {
        // 准备参数
        Long answerId = submitAnswer(createExam(true, exam -> exam.setAnonymousMark(true)), USER_ID_A, true);

        // 调用，并断言：不返回考生、总分与及格线，避免影响打分
        ExamAnswerDetailRespVO respVO = markService.getMarkAnswerDetail(answerId, MARKER_USER_ID, false);
        assertTrue(respVO.getEditable());
        assertNull(respVO.getNickname());
        assertNull(respVO.getTotalScore());
        assertNull(respVO.getPassScore());
        assertNull(respVO.getObjectiveScore());
    }

    @Test
    public void testScoreAndFinish() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, essay);
        assertEquals("等待人工阅卷", question.getScoreRemark());
        ExamMarkScoreReqVO reqVO = new ExamMarkScoreReqVO().setAnswerId(answerId).setId(question.getId())
                .setVersion(question.getVersion()).setScore(new BigDecimal("7.5")).setRemark("要点不全");

        // 调用，并断言异常：未打分时不能完成
        assertServiceException(() -> markService.finishAnswer(answerId, MARKER_USER_ID, false),
                MARK_QUESTION_PENDING, 1);

        // 调用，并断言异常：不是阅卷人、超过满分、打分客观题
        assertServiceException(() -> markService.scoreQuestion(reqVO, USER_ID_B, false), MARK_NO_PERMISSION);
        assertServiceException(() -> markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId)
                .setId(question.getId()).setVersion(0).setScore(new BigDecimal("10.5")), MARKER_USER_ID, false),
                MARK_SCORE_INVALID, "10");
        assertServiceException(() -> markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId)
                .setId(getAnswerQuestion(answerId, single).getId()).setVersion(0).setScore(BigDecimal.ONE),
                MARKER_USER_ID, false), MARK_NOT_PENDING);

        // 调用，并断言：打分
        assertEquals(question.getVersion() + 1, markService.scoreQuestion(reqVO, MARKER_USER_ID, false));

        // 调用，并断言异常：使用旧版本再次打分
        assertServiceException(() -> markService.scoreQuestion(reqVO, MARKER_USER_ID, false), MARK_VERSION_CONFLICT);
        // 断言：判分说明不再是等待人工阅卷
        assertEquals("人工评分", getAnswerQuestion(answerId, essay).getScoreRemark());

        // 调用，并断言：完成阅卷
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(MARKER_USER_ID, answer.getMarkerUserId());
        assertNotNull(answer.getMarkTime());
        assertEquals(0, new BigDecimal("15.5").compareTo(answer.getTotalScore()));
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(),
                candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getPassStatus());
        assertEquals(1, markRecordService.getMarkRecordListByAnswerId(answerId).size());
    }

    @Test
    public void testAdjustScore() {
        // 准备参数：客观题 8 分，及格线 6 分
        Long examinationId = createExam(false, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, multiple);
        ExamMarkAdjustReqVO reqVO = new ExamMarkAdjustReqVO().setAnswerId(answerId).setId(question.getId())
                .setVersion(question.getVersion()).setScore(BigDecimal.ONE).setReason("复核");

        // 调用
        ExamMarkAdjustRespVO respVO = markService.adjustScore(reqVO, ADMIN_USER_ID);
        // 断言
        assertEquals(0, new BigDecimal("8").compareTo(respVO.getOldTotalScore()));
        assertEquals(0, new BigDecimal("5").compareTo(respVO.getNewTotalScore()));
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), respVO.getOldPassStatus());
        assertEquals(ExamPassStatusEnum.FAILED.getStatus(), respVO.getNewPassStatus());
        assertFalse(respVO.getCertificateAffected());
        ExamMarkRecordDO record = markRecordService.getMarkRecordListByAnswerId(answerId).get(0);
        assertEquals(ExamMarkActionTypeEnum.ADJUST.getType(), record.getActionType());
        assertEquals(0, new BigDecimal("4").compareTo(record.getOldScore()));
        // 断言：判分说明更新为人工评分
        assertEquals("全部选对", question.getScoreRemark());
        assertEquals("人工评分", getAnswerQuestion(answerId, multiple).getScoreRemark());

        // 调用，并断言异常：分数没有变化
        assertServiceException(() -> markService.adjustScore(reqVO.setVersion(reqVO.getVersion() + 1), ADMIN_USER_ID),
                MARK_SCORE_NOT_CHANGED);
    }

    @Test
    public void testCreateCorrection() {
        // 准备参数：A 的多选题已人工定分，B 没有
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        ExamAnswerQuestionDO questionA = getAnswerQuestion(answerIdA, multiple);
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerIdA).setId(questionA.getId())
                .setVersion(questionA.getVersion()).setScore(new BigDecimal("3")).setReason("复核"), ADMIN_USER_ID);
        ExamCorrectionSaveReqVO reqVO = new ExamCorrectionSaveReqVO().setExaminationId(examinationId)
                .setQuestionId(multiple.getId()).setFullScore(false).setReason("答案有误")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList("A", "B", "C")));

        // 调用，并断言：预览不修改数据
        ExamCorrectionResultRespVO previewRespVO = correctionService.previewCorrection(reqVO);
        assertEquals(1, previewRespVO.getDownCount());
        assertEquals(1, previewRespVO.getSkipCount());
        assertEquals(0, new BigDecimal("8").compareTo(answerMapper.selectById(answerIdB).getTotalScore()));

        // 调用，并断言：人工定分优先，A 不变；B 由满分变为漏选得一半分
        correctionService.createCorrection(reqVO, ADMIN_USER_ID);
        assertEquals(0, new BigDecimal("7").compareTo(answerMapper.selectById(answerIdA).getTotalScore()));
        assertEquals(0, new BigDecimal("6").compareTo(answerMapper.selectById(answerIdB).getTotalScore()));
        assertEquals(1, correctionService.getCorrectionList(examinationId).size());
        // 断言：题库中的试题不受影响
        assertEquals(2, questionMapper.selectById(multiple.getId()).getStandardAnswer().getValues().size());
    }

    @Test
    public void testCreateCorrection_beforeSubmit() {
        // 准备参数：答题中勘误，全员满分
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamCorrectionResultRespVO respVO = correctionService.createCorrection(new ExamCorrectionSaveReqVO()
                .setExaminationId(examinationId).setQuestionId(blank.getId()).setFullScore(true).setReason("题目有误"), ADMIN_USER_ID);
        assertEquals(1, respVO.getAnsweringCount());

        // 调用：之后交卷，未作答的试题也得满分
        takeService.submitAnswer(USER_ID_A, buildSaveReqVO(answerId, enterAnswer(answerId, USER_ID_A)));
        // 断言
        assertEquals(0, new BigDecimal("4").compareTo(answerMapper.selectById(answerId).getTotalScore()));
    }

    @Test
    public void testCreateCorrection_invalid() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        ExamCorrectionSaveReqVO reqVO = new ExamCorrectionSaveReqVO().setExaminationId(examinationId)
                .setQuestionId(essay.getId()).setFullScore(true).setReason("原因");

        // 调用，并断言异常：简答题不支持勘误
        assertServiceException(() -> correctionService.createCorrection(reqVO, ADMIN_USER_ID),
                EXAM_QUESTION_NOT_EXISTS);

        // 调用，并断言异常：没有填写答案
        assertServiceException(() -> correctionService.createCorrection(reqVO.setQuestionId(single.getId())
                .setFullScore(false), ADMIN_USER_ID), EXAM_CORRECT_ANSWER_REQUIRED);

        // 调用，并断言异常：答案不在选项中
        assertServiceException(() -> correctionService.createCorrection(reqVO.setStandardAnswer(new ExamQuestionDO.StandardAnswer()
                .setValues(Collections.singletonList("D"))), ADMIN_USER_ID), QUESTION_INVALID, "标准答案 D 不在选项中");
    }

}
