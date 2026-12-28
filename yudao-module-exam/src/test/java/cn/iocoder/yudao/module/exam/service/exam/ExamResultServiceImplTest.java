package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.job.ExamAnswerAutoSubmitJob;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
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
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamExaminationMapper examMapper;

    @Test
    public void testHandleAnswerFinished_answerVisibleAfterExam() {
        // 准备参数：即时出分，答案考试结束后可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType()));

        // 调用，并断言：出分时同步错题，但考试结束前不可见答案
        submitAnswer(examinationId, USER_ID_A, false);
        assertEquals(1, getUserQuestion().getWrongCount());
        assertFalse(userQuestionService.isAnswerVisible(getUserQuestion()));

        // 调用，并断言：考试结束后答案可见，定时任务也不会重复累加
        endExam(examinationId);
        autoSubmitJob.execute(null);
        assertTrue(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertEquals(1, getUserQuestion().getWrongCount());
    }

    @Test
    public void testHandleAnswerFinished_answerNever() {
        // 准备参数：答案不可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.NEVER.getType()));

        // 调用
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言：不同步错题
        assertNull(getUserQuestion());
    }

    @Test
    public void testHandleExamEnded_scoreVisibleAfterExam() {
        // 准备参数：考试结束后公布成绩
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        submitAnswer(examinationId, USER_ID_A, false);
        assertFalse(userQuestionService.isAnswerVisible(getUserQuestion()));
        endExam(examinationId);

        // 调用
        autoSubmitJob.execute(null);
        // 断言：公布成绩，且不再扫描
        assertNotNull(examMapper.selectById(examinationId).getScorePublishTime());
        assertTrue(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertTrue(getScoreUnpublishedExaminationIds(0L, 10).isEmpty());
    }

    @Test
    public void testGetScoreUnpublishedEndedExamList() {
        // 准备参数：即时出分、手动公布成绩、没有结束的考试，都不需要处理
        createEndedExam(exam -> {});
        createEndedExam(exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        // 准备参数：两场需要公布成绩的考试
        Consumer<ExamExaminationSaveReqVO> consumer = exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType());
        Long examinationIdA = createEndedExam(consumer);
        Long examinationIdB = createEndedExam(consumer);

        // 调用，并断言：按编号分批查询
        assertEquals(Collections.singletonList(examinationIdA), getScoreUnpublishedExaminationIds(0L, 1));
        assertEquals(Collections.singletonList(examinationIdB), getScoreUnpublishedExaminationIds(examinationIdA, 1));
        assertTrue(getScoreUnpublishedExaminationIds(examinationIdB, 1).isEmpty());
    }

    private Long createEndedExam(Consumer<ExamExaminationSaveReqVO> consumer) {
        Long examinationId = createExam(false, consumer);
        endExam(examinationId);
        return examinationId;
    }

    private void endExam(Long examinationId) {
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setEndTime(LocalDateTime.now().minusMinutes(1)));
    }

    private List<Long> getScoreUnpublishedExaminationIds(Long lastId, int limit) {
        return convertList(examService.getScoreUnpublishedEndedExamList(lastId, limit), ExamExaminationDO::getId);
    }

    /**
     * 填空题只答对第 1 空，因此会进入错题本
     */
    private ExamUserQuestionDO getUserQuestion() {
        return userQuestionService.getUserQuestion(USER_ID_A, blank.getId());
    }

}
