package cn.iocoder.yudao.module.exam.util;

import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.ANSWER_ATTACHMENT_INVALID;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.ANSWER_CONTENT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamAnswerUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamAnswerUtilsTest {

    @Test
    public void testIsScoreVisible() {
        // 调用，并断言：即时出分
        assertTrue(ExamAnswerUtils.isScoreVisible(new ExamExaminationDO()
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.IMMEDIATE.getType())));

        // 调用，并断言：手动公布，未公布、已公布
        ExamExaminationDO exam = new ExamExaminationDO().setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType());
        assertFalse(ExamAnswerUtils.isScoreVisible(exam));
        assertTrue(ExamAnswerUtils.isScoreVisible(exam.setScorePublishTime(LocalDateTime.now())));
    }

    @Test
    public void testIsScoreVisible_answer() {
        // 准备参数：手动公布，整场未公布
        ExamExaminationDO exam = new ExamExaminationDO().setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType());

        // 调用，并断言：以单份公布为准；整场公布后，都可见
        assertFalse(ExamAnswerUtils.isScoreVisible(exam, new ExamAnswerDO()));
        assertFalse(ExamAnswerUtils.isScoreVisible(exam, new ExamAnswerDO().setScorePublished(false)));
        assertTrue(ExamAnswerUtils.isScoreVisible(exam, new ExamAnswerDO().setScorePublished(true)));
        exam.setScorePublishTime(LocalDateTime.now());
        assertTrue(ExamAnswerUtils.isScoreVisible(exam, new ExamAnswerDO().setScorePublished(false)));
    }

    @Test
    public void testIsTimeout() {
        // 准备参数：截止时间已过 1 分钟
        LocalDateTime now = LocalDateTime.now();
        ExamAnswerDO answer = new ExamAnswerDO().setDeadlineTime(now.minusMinutes(1));

        // 调用，并断言：超过宽限时间时超时；考试暂停期间不会超时
        assertTrue(ExamAnswerUtils.isTimeout(new ExamExaminationDO().setPaused(false), answer, now));
        assertFalse(ExamAnswerUtils.isTimeout(new ExamExaminationDO().setPaused(true), answer, now));
        assertFalse(ExamAnswerUtils.isTimeout(new ExamExaminationDO().setPaused(false),
                answer.setDeadlineTime(now.minusSeconds(10)), now));
    }

    @Test
    public void testIsRankVisible() {
        // 调用，并断言：考试为空、没有公布排名
        assertFalse(ExamAnswerUtils.isRankVisible(null));
        assertFalse(ExamAnswerUtils.isRankVisible(buildExam()));
        assertFalse(ExamAnswerUtils.isRankVisible(buildExam().setRankVisible(false)));

        // 调用，并断言：公布排名，成绩即时可见
        assertTrue(ExamAnswerUtils.isRankVisible(buildExam().setRankVisible(true)));

        // 调用，并断言：公布排名，但成绩手动公布；未公布、已公布
        ExamExaminationDO exam = buildExam().setRankVisible(true)
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType());
        assertFalse(ExamAnswerUtils.isRankVisible(exam));
        assertTrue(ExamAnswerUtils.isRankVisible(exam.setScorePublishTime(LocalDateTime.now())));
    }

    @Test
    public void testGetDisplayStatus_answering() {
        // 准备参数：有未超时的答题中答卷
        ExamAnswerDO answer = new ExamAnswerDO().setStatus(ExamAnswerStatusEnum.ANSWERING.getStatus())
                .setDeadlineTime(LocalDateTime.now().plusMinutes(10));

        // 调用，并断言
        assertEquals(ExamPortalExamStatusEnum.ANSWERING.getStatus(), ExamAnswerUtils.getDisplayStatus(
                buildExam(), buildCandidate(1), Collections.singletonList(answer)));
    }

    @Test
    public void testGetDisplayStatus_notStartedAndReady() {
        // 调用，并断言：未开始
        ExamExaminationDO exam = buildExam().setStartTime(LocalDateTime.now().plusHours(1));
        assertEquals(ExamPortalExamStatusEnum.NOT_STARTED.getStatus(), ExamAnswerUtils.getDisplayStatus(
                exam, buildCandidate(0), Collections.emptyList()));

        // 调用，并断言：已开始，从未作答
        assertEquals(ExamPortalExamStatusEnum.READY.getStatus(), ExamAnswerUtils.getDisplayStatus(
                buildExam(), buildCandidate(0), Collections.emptyList()));

        // 调用，并断言：超过最晚进场时间，从未作答
        assertEquals(ExamPortalExamStatusEnum.ENDED.getStatus(), ExamAnswerUtils.getDisplayStatus(
                buildExam().setLateLimitMinutes(1), buildCandidate(0), Collections.emptyList()));
    }

    @Test
    public void testGetDisplayStatus_waitScore() {
        // 准备参数：手动公布成绩，已出分
        ExamExaminationDO exam = buildExam().setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType());
        List<ExamAnswerDO> answers = Collections.singletonList(
                new ExamAnswerDO().setStatus(ExamAnswerStatusEnum.FINISHED.getStatus()));

        // 调用，并断言：未公布时等待出分，不能通过“可补考”推断是否及格
        assertEquals(ExamPortalExamStatusEnum.WAIT_SCORE.getStatus(), ExamAnswerUtils.getDisplayStatus(
                exam, buildCandidate(1), answers));

        // 调用，并断言：公布后可补考
        assertEquals(ExamPortalExamStatusEnum.RETAKE.getStatus(), ExamAnswerUtils.getDisplayStatus(
                exam.setScorePublishTime(LocalDateTime.now()), buildCandidate(1), answers));
    }

    @Test
    public void testGetDisplayStatus_finished() {
        // 准备参数
        List<ExamAnswerDO> answers = Collections.singletonList(
                new ExamAnswerDO().setStatus(ExamAnswerStatusEnum.FINISHED.getStatus()));

        // 调用，并断言：违纪
        assertEquals(ExamPortalExamStatusEnum.FINISHED.getStatus(), ExamAnswerUtils.getDisplayStatus(
                buildExam(), buildCandidate(1).setPassStatus(ExamPassStatusEnum.VIOLATION.getStatus()), answers));

        // 调用，并断言：已通过
        assertEquals(ExamPortalExamStatusEnum.FINISHED.getStatus(), ExamAnswerUtils.getDisplayStatus(
                buildExam(), buildCandidate(1).setPassStatus(ExamPassStatusEnum.PASSED.getStatus()), answers));

        // 调用，并断言：次数用完
        assertEquals(ExamPortalExamStatusEnum.FINISHED.getStatus(), ExamAnswerUtils.getDisplayStatus(
                buildExam(), buildCandidate(2), answers));
    }

    @Test
    public void testGetRemainingCount() {
        // 调用，并断言：考试 2 次 + 加考 1 次 - 已考 1 次
        assertEquals(2, ExamAnswerUtils.getRemainingCount(buildExam(), buildCandidate(1).setExtraAttempts(1)));

        // 调用，并断言：不小于 0
        assertEquals(0, ExamAnswerUtils.getRemainingCount(buildExam(), buildCandidate(5)));

        // 调用，并断言：不限次数
        assertNull(ExamAnswerUtils.getRemainingCount(buildExam().setMaxAttempts(ExamExaminationDO.UNLIMITED),
                buildCandidate(5)));
    }

    @Test
    public void testAntiCheatConfig() {
        // 调用，并断言：没有配置
        ExamExaminationDO exam = buildExam();
        assertEquals(ExamExaminationDO.UNLIMITED, ExamAnswerUtils.getMaxSwitchCount(exam));
        assertFalse(ExamAnswerUtils.isSingleSession(exam));
        assertFalse(ExamAnswerUtils.isWatermarkEnabled(exam));
        assertFalse(ExamAnswerUtils.isForbidCopy(exam));

        // 调用，并断言：旧考试只有部分配置
        exam.setAntiCheatConfig(new ExamExaminationDO.AntiCheatConfig().setMaxSwitchCount(3).setSingleSession(true));
        assertEquals(3, ExamAnswerUtils.getMaxSwitchCount(exam));
        assertTrue(ExamAnswerUtils.isSingleSession(exam));
        assertFalse(ExamAnswerUtils.isWatermarkEnabled(exam));
        assertFalse(ExamAnswerUtils.isForbidCopy(exam));

        // 调用，并断言：有配置
        exam.getAntiCheatConfig().setWatermarkEnabled(true).setForbidCopy(true);
        assertTrue(ExamAnswerUtils.isWatermarkEnabled(exam));
        assertTrue(ExamAnswerUtils.isForbidCopy(exam));
    }

    @Test
    public void testShuffleQuestionList() {
        // 准备参数：两个大题
        List<ExamPaperQuestionDO> questions = Arrays.asList(buildPaperQuestion(1L, "s1"), buildPaperQuestion(2L, "s1"),
                buildPaperQuestion(3L, "s1"), buildPaperQuestion(4L, "s2"), buildPaperQuestion(5L, "s2"));

        // 调用，并断言：没有开启时原样返回
        assertSame(questions, ExamAnswerUtils.shuffleQuestionList(questions, null, 1L));

        // 调用，并断言：只在大题内打乱；相同种子结果一致
        ExamExaminationDO.AntiCheatConfig config = new ExamExaminationDO.AntiCheatConfig().setShuffleQuestion(true);
        List<ExamPaperQuestionDO> result = ExamAnswerUtils.shuffleQuestionList(questions, config, 1L);
        assertEquals(Arrays.asList("s1", "s1", "s1", "s2", "s2"), convertList(result, ExamPaperQuestionDO::getSectionKey));
        assertEquals(convertList(result, ExamPaperQuestionDO::getQuestionId), convertList(
                ExamAnswerUtils.shuffleQuestionList(questions, config, 1L), ExamPaperQuestionDO::getQuestionId));
    }

    @Test
    public void testGetOptionOrder() {
        // 准备参数
        ExamPaperQuestionDO question = buildPaperQuestion(1L, "s1");

        // 调用，并断言：没有开启时按原顺序
        assertEquals(Arrays.asList("A", "B", "C", "D"), ExamAnswerUtils.getOptionOrder(question, null, 1L));

        // 调用，并断言：打乱后仍然是相同的选项
        List<String> keys = ExamAnswerUtils.getOptionOrder(question,
                new ExamExaminationDO.AntiCheatConfig().setShuffleOption(true), 1L);
        assertEquals(Arrays.asList("A", "B", "C", "D"), keys.stream().sorted().collect(Collectors.toList()));
    }

    @Test
    public void testGetRuleText() {
        // 调用，并断言：填空题
        assertEquals("按空给分，不要求顺序", ExamAnswerUtils.getRuleText(new ExamQuestionDO.Snapshot()
                .setType(ExamQuestionTypeEnum.BLANK.getType())
                .setScoreRule(new ExamQuestionDO.ScoreRule().setBlankOrdered(false))));

        // 调用，并断言：填空题配置包含匹配与每空权重
        ExamQuestionDO.Snapshot blank = new ExamQuestionDO.Snapshot().setType(ExamQuestionTypeEnum.BLANK.getType())
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setBlanks(
                        Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("乙"))))
                .setScoreRule(new ExamQuestionDO.ScoreRule().setBlankOrdered(false).setBlankContain(true)
                        .setBlankWeights(Arrays.asList(BigDecimal.ONE, BigDecimal.TEN)));
        assertEquals("按空权重给分，不要求顺序，包含正确答案即可得分", ExamAnswerUtils.getRuleText(blank));

        // 调用，并断言：简答题只在按得分点权重判分时说明
        ExamQuestionDO.Snapshot essay = new ExamQuestionDO.Snapshot().setType(ExamQuestionTypeEnum.ESSAY.getType())
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setKeywords(Arrays.asList("断电|拉闸", "120")))
                .setScoreRule(new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true));
        assertNull(ExamAnswerUtils.getRuleText(essay));
        essay.getScoreRule().setKeywordWeights(Arrays.asList(BigDecimal.ONE, BigDecimal.TEN));
        assertEquals("按得分点权重给分", ExamAnswerUtils.getRuleText(essay));

        // 调用，并断言：没有规则
        assertNull(ExamAnswerUtils.getRuleText(new ExamQuestionDO.Snapshot()
                .setType(ExamQuestionTypeEnum.SINGLE.getType())));
    }

    @Test
    public void testValidateUserAnswer() {
        // 调用，并断言：多选题去重、排序
        assertEquals(Arrays.asList("A", "C"), ExamAnswerUtils.validateUserAnswer(
                buildAnswerQuestion(ExamQuestionTypeEnum.MULTIPLE), Arrays.asList("C", "A", "C")));

        // 调用，并断言异常：不是本答卷的试题
        assertServiceException(() -> ExamAnswerUtils.validateUserAnswer(null, Collections.singletonList("A")),
                ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：单选题提交多个选项、非法选项
        assertServiceException(() -> ExamAnswerUtils.validateUserAnswer(
                buildAnswerQuestion(ExamQuestionTypeEnum.SINGLE), Arrays.asList("A", "B")), ANSWER_CONTENT_INVALID);
        assertServiceException(() -> ExamAnswerUtils.validateUserAnswer(
                buildAnswerQuestion(ExamQuestionTypeEnum.SINGLE), Collections.singletonList("<a>")), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：简答题附件不是链接
        assertServiceException(() -> ExamAnswerUtils.validateUserAnswer(buildAnswerQuestion(ExamQuestionTypeEnum.ESSAY),
                Arrays.asList("正文", "javascript:alert(1)")), ANSWER_ATTACHMENT_INVALID);
    }

    /**
     * 构建已开始 1 小时、还有 1 小时结束的考试：即时出分，最多考 2 次，不限迟到
     */
    private static ExamExaminationDO buildExam() {
        LocalDateTime now = LocalDateTime.now();
        return new ExamExaminationDO().setStartTime(now.minusHours(1)).setEndTime(now.plusHours(1))
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.IMMEDIATE.getType())
                .setMaxAttempts(2).setLateLimitMinutes(ExamExaminationDO.UNLIMITED);
    }

    private static ExamCandidateDO buildCandidate(int attemptCount) {
        return new ExamCandidateDO().setAttemptCount(attemptCount).setExtraAttempts(0).setExtraMinutes(0)
                .setPassStatus(ExamPassStatusEnum.FAILED.getStatus());
    }

    private static ExamPaperQuestionDO buildPaperQuestion(Long questionId, String sectionKey) {
        return new ExamPaperQuestionDO().setQuestionId(questionId).setSectionKey(sectionKey)
                .setSnapshot(new ExamQuestionDO.Snapshot().setOptions(Arrays.asList(new ExamQuestionDO.Option("A", "一"),
                        new ExamQuestionDO.Option("B", "二"), new ExamQuestionDO.Option("C", "三"),
                        new ExamQuestionDO.Option("D", "四"))));
    }

    private static ExamAnswerQuestionDO buildAnswerQuestion(ExamQuestionTypeEnum type) {
        return new ExamAnswerQuestionDO().setQuestionType(type.getType());
    }

}
