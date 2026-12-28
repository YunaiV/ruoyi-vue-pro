package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.job.ExamAnswerAutoSubmitJob;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamResultServiceImpl} 的单元测试；包含定时任务对已结束考试的处理
 *
 * @author 芋道源码
 */
@Import(ExamAnswerAutoSubmitJob.class)
public class ExamResultServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamAnswerAutoSubmitJob autoSubmitJob;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamExaminationMapper examMapper;

    @Test
    public void testHandleExamEnded_answerVisibleAfterExam() {
        // 准备参数：即时出分，答案考试结束后可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType()));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        assertFalse(answerMapper.selectById(answerId).getWrongSynced());

        // 调用，并断言：考试没有结束时，不同步错题
        autoSubmitJob.execute(null);
        assertFalse(answerMapper.selectById(answerId).getWrongSynced());
        assertNull(getUserQuestion());

        // 调用，并断言：考试结束后，首次同步错题
        endExam(examinationId);
        assertEquals(Collections.singletonList(examinationId), getUnhandledExaminationIds(0L, 10));
        autoSubmitJob.execute(null);
        assertTrue(answerMapper.selectById(answerId).getWrongSynced());
        assertEquals(1, getUserQuestion().getWrongCount());

        // 调用，并断言：处理后不再扫描，也不会重复累加
        assertTrue(getUnhandledExaminationIds(0L, 10).isEmpty());
        autoSubmitJob.execute(null);
        assertEquals(1, getUserQuestion().getWrongCount());
    }

    @Test
    public void testHandleExamEnded_scoreVisibleAfterExam() {
        // 准备参数：考试结束后公布成绩
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        endExam(examinationId);

        // 调用
        autoSubmitJob.execute(null);
        // 断言：公布成绩，并同步错题
        assertNotNull(examMapper.selectById(examinationId).getScorePublishTime());
        assertTrue(answerMapper.selectById(answerId).getWrongSynced());
        assertTrue(getUnhandledExaminationIds(0L, 10).isEmpty());
    }

    @Test
    public void testGetUnhandledEndedExamList() {
        // 准备参数：答案不可见、手动公布成绩但没有公布、没有考生参加，都不需要处理
        createEndedExam(true, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.NEVER.getType()));
        createEndedExam(true, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        createEndedExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType()));
        // 准备参数：两场需要同步错题的考试
        Consumer<ExamExaminationSaveReqVO> consumer = exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType());
        Long examinationIdA = createEndedExam(true, consumer);
        Long examinationIdB = createEndedExam(true, consumer);

        // 调用，并断言：按编号分批查询
        assertEquals(Collections.singletonList(examinationIdA), getUnhandledExaminationIds(0L, 1));
        assertEquals(Collections.singletonList(examinationIdB), getUnhandledExaminationIds(examinationIdA, 1));
        assertTrue(getUnhandledExaminationIds(examinationIdB, 1).isEmpty());
    }

    @Test
    public void testUpdateAnswerWrongSynced() {
        // 准备参数
        Long answerId = submitAnswer(createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType())), USER_ID_A, false);

        // 调用，并断言：只有首次能抢占成功
        assertTrue(answerService.updateAnswerWrongSynced(answerId));
        assertFalse(answerService.updateAnswerWrongSynced(answerId));
    }

    private Long createEndedExam(boolean submit, Consumer<ExamExaminationSaveReqVO> consumer) {
        Long examinationId = createExam(false, consumer);
        if (submit) {
            submitAnswer(examinationId, USER_ID_A, false);
        }
        endExam(examinationId);
        return examinationId;
    }

    private void endExam(Long examinationId) {
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setEndTime(LocalDateTime.now().minusMinutes(1)));
    }

    private List<Long> getUnhandledExaminationIds(Long lastId, int limit) {
        return convertList(examService.getUnhandledEndedExamList(lastId, limit), ExamExaminationDO::getId);
    }

    /**
     * 填空题只答对第 1 空，因此会进入错题本
     */
    private ExamUserQuestionDO getUserQuestion() {
        return userQuestionService.getUserQuestion(USER_ID_A, blank.getId());
    }

}
