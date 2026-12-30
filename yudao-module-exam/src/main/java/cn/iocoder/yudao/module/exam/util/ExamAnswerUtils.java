package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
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
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.ANSWER_ATTACHMENT_INVALID;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.ANSWER_CONTENT_INVALID;

/**
 * 答卷工具类：开考、个人调整、监考补时、考试延期的时间口径，以及考试中心展示状态、作答校验、组卷洗牌等纯计算
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamAnswerUtils {

    /**
     * 收卷宽限时间，单位：秒；用于吸收网络延迟
     */
    public static final int SUBMIT_GRACE_SECONDS = 30;
    /**
     * 在线判断时间，单位：秒；考试中心每 30 秒心跳一次，允许丢失一次
     */
    public static final int ONLINE_SECONDS = 75;

    /**
     * 填空题每空作答的最大长度
     */
    private static final int BLANK_MAX_LENGTH = 500;
    /**
     * 简答题正文的最大长度
     */
    private static final int ESSAY_MAX_LENGTH = 10000;
    /**
     * 简答题附件的最大数量
     */
    private static final int ATTACHMENT_MAX_COUNT = 5;
    /**
     * 简答题附件地址的最大长度
     */
    private static final int ATTACHMENT_MAX_LENGTH = 1024;
    /**
     * 选择、判断题的选项标识
     */
    private static final Pattern OPTION_KEY_PATTERN = Pattern.compile("[A-Z]|TRUE|FALSE");
    /**
     * 简答题附件地址
     */
    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+");

    // ========== 时间口径 ==========

    /**
     * 考生的截止时间：优先使用个人截止时间
     *
     * @param exam 考试
     * @param candidate 考生
     * @return 截止时间
     */
    public static LocalDateTime getCandidateEndTime(ExamExaminationDO exam, ExamCandidateDO candidate) {
        return ObjUtil.defaultIfNull(candidate.getCustomEndTime(), exam.getEndTime());
    }

    /**
     * 考生的最晚进场时间
     *
     * 迟到限制只对首次考试有效；补考、设置了个人截止时间的考生，只受截止时间限制
     *
     * @param exam 考试
     * @param candidate 考生
     * @return 最晚进场时间
     */
    public static LocalDateTime getEntryEndTime(ExamExaminationDO exam, ExamCandidateDO candidate) {
        LocalDateTime endTime = getCandidateEndTime(exam, candidate);
        if (candidate.getCustomEndTime() != null
                || ObjUtil.equal(exam.getLateLimitMinutes(), ExamExaminationDO.UNLIMITED)
                || candidate.getAttemptCount() > 0) {
            return endTime;
        }
        LocalDateTime lateTime = exam.getStartTime().plusMinutes(exam.getLateLimitMinutes());
        return lateTime.isBefore(endTime) ? lateTime : endTime;
    }

    /**
     * 答卷的截止时间 = min(开考时间 + 限时 + 个人加时, 考生的截止时间)
     *
     * @param exam 考试
     * @param candidate 考生
     * @param startTime 开考时间
     * @return 答卷的截止时间
     */
    public static LocalDateTime getDeadlineTime(ExamExaminationDO exam, ExamCandidateDO candidate, LocalDateTime startTime) {
        LocalDateTime endTime = getCandidateEndTime(exam, candidate);
        if (ObjUtil.equal(exam.getDurationMinutes(), ExamExaminationDO.UNLIMITED)) {
            return endTime;
        }
        LocalDateTime limitTime = startTime.plusMinutes(exam.getDurationMinutes() + candidate.getExtraMinutes());
        return limitTime.isBefore(endTime) ? limitTime : endTime;
    }

    /**
     * 判断考试是否已暂停
     *
     * @param exam 考试
     * @return 是否已暂停
     */
    public static boolean isPaused(ExamExaminationDO exam) {
        return Boolean.TRUE.equals(exam.getPaused());
    }

    /**
     * 判断答卷是否已超时，包含宽限时间；考试暂停期间不计时，因此不会超时
     *
     * @param exam 考试
     * @param answer 答卷
     * @param now 当前时间
     * @return 是否超时
     */
    public static boolean isTimeout(ExamExaminationDO exam, ExamAnswerDO answer, LocalDateTime now) {
        return !isPaused(exam) && now.isAfter(answer.getDeadlineTime().plusSeconds(SUBMIT_GRACE_SECONDS));
    }

    /**
     * 判断考生是否在线
     *
     * @param lastHeartbeatTime 最近心跳时间
     * @param now 当前时间
     * @return 是否在线
     */
    public static boolean isOnline(LocalDateTime lastHeartbeatTime, LocalDateTime now) {
        return lastHeartbeatTime != null
                && LocalDateTimeUtils.isAfterOrEqual(lastHeartbeatTime, now.minusSeconds(ONLINE_SECONDS));
    }

    // ========== 成绩与展示状态 ==========

    /**
     * 判断考试的成绩是否已公布；答卷还需要已完成，考生才能看到成绩
     *
     * @param exam 考试
     * @return 是否公布
     */
    public static boolean isScoreVisible(ExamExaminationDO exam) {
        return ObjUtil.equal(exam.getScoreVisibleType(), ExamScoreVisibleTypeEnum.IMMEDIATE.getType())
                || exam.getScorePublishTime() != null;
    }

    /**
     * 判断答卷的成绩是否已公布：整场已公布，或该答卷已单份公布；答卷还需要已完成，考生才能看到成绩
     *
     * @param exam 考试
     * @param answer 答卷
     * @return 是否公布
     */
    public static boolean isScoreVisible(ExamExaminationDO exam, ExamAnswerDO answer) {
        return isScoreVisible(exam) || Boolean.TRUE.equals(answer.getScorePublished());
    }

    /**
     * 判断考试的成绩排名是否对考生可见：开启排名公布，且成绩已公布
     *
     * @param exam 考试；为空时视为不可见
     * @return 是否可见
     */
    public static boolean isRankVisible(ExamExaminationDO exam) {
        return exam != null && Boolean.TRUE.equals(exam.getRankVisible()) && isScoreVisible(exam);
    }

    /**
     * 计算考试对考生的展示状态
     *
     * @param exam 考试
     * @param candidate 考生
     * @param answers 考生的答卷列表
     * @return 展示状态
     */
    public static Integer getDisplayStatus(ExamExaminationDO exam, ExamCandidateDO candidate, List<ExamAnswerDO> answers) {
        LocalDateTime now = LocalDateTime.now();
        // 1. 进行中：有答题中的答卷，且没有超时
        ExamAnswerDO answeringAnswer = getAnsweringAnswer(answers);
        if (answeringAnswer != null && !isTimeout(exam, answeringAnswer, now)) {
            return ExamPortalExamStatusEnum.ANSWERING.getStatus();
        }
        // 2. 违纪：不能再参加考试
        if (ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus())) {
            return ExamPortalExamStatusEnum.FINISHED.getStatus();
        }
        // 3. 未开始
        if (now.isBefore(exam.getStartTime())) {
            return ExamPortalExamStatusEnum.NOT_STARTED.getStatus();
        }
        // 4. 已交卷，未出分或成绩未公布；此时不能透露是否通过，因此也不能补考
        List<ExamAnswerDO> submitAnswers = filterList(answers, answer -> ObjUtil.notEqual(
                answer.getStatus(), ExamAnswerStatusEnum.INVALID.getStatus()));
        boolean scoreVisible = submitAnswers.stream().allMatch(
                answer -> isFinished(answer) && isScoreVisible(exam, answer));
        if (!scoreVisible) {
            return ExamPortalExamStatusEnum.WAIT_SCORE.getStatus();
        }
        // 5. 从未作答
        boolean ended = LocalDateTimeUtils.isAfterOrEqual(now, getEntryEndTime(exam, candidate));
        if (candidate.getAttemptCount() == 0) {
            return ended ? ExamPortalExamStatusEnum.ENDED.getStatus() : ExamPortalExamStatusEnum.READY.getStatus();
        }
        // 6. 已通过、已结束或次数用完
        Integer remainingCount = getRemainingCount(exam, candidate);
        if (ended || (remainingCount != null && remainingCount <= 0)
                || ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())) {
            return ExamPortalExamStatusEnum.FINISHED.getStatus();
        }
        return ExamPortalExamStatusEnum.RETAKE.getStatus();
    }

    /**
     * 查询答题中的答卷
     *
     * @param answers 考生的答卷列表
     * @return 答题中的答卷；没有时返回 null
     */
    public static ExamAnswerDO getAnsweringAnswer(List<ExamAnswerDO> answers) {
        return findFirst(answers, answer -> ObjUtil.equal(
                answer.getStatus(), ExamAnswerStatusEnum.ANSWERING.getStatus()));
    }

    /**
     * 判断答卷是否已完成，即已出分
     *
     * @param answer 答卷
     * @return 是否已完成
     */
    public static boolean isFinished(ExamAnswerDO answer) {
        return ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus());
    }

    /**
     * 剩余次数 = 考试次数 + 个人加考次数 - 已考次数
     *
     * @param exam 考试
     * @param candidate 考生
     * @return 剩余次数；不限次数时返回 null
     */
    public static Integer getRemainingCount(ExamExaminationDO exam, ExamCandidateDO candidate) {
        return ObjUtil.equal(exam.getMaxAttempts(), ExamExaminationDO.UNLIMITED) ? null
                : Math.max(exam.getMaxAttempts() + candidate.getExtraAttempts() - candidate.getAttemptCount(), 0);
    }

    // ========== 防作弊配置 ==========

    /**
     * 判断考试是否只允许单设备作答
     *
     * @param exam 考试
     * @return 是否单设备作答
     */
    public static boolean isSingleSession(ExamExaminationDO exam) {
        return exam.getAntiCheatConfig() != null
                && Boolean.TRUE.equals(exam.getAntiCheatConfig().getSingleSession());
    }

    /**
     * 判断考试是否开启考场防拍屏水印
     *
     * @param exam 考试
     * @return 是否开启水印
     */
    public static boolean isWatermarkEnabled(ExamExaminationDO exam) {
        return exam.getAntiCheatConfig() != null
                && Boolean.TRUE.equals(exam.getAntiCheatConfig().getWatermarkEnabled());
    }

    /**
     * 判断考试是否禁止复制、右键与快捷键
     *
     * @param exam 考试
     * @return 是否禁止复制
     */
    public static boolean isForbidCopy(ExamExaminationDO exam) {
        return exam.getAntiCheatConfig() != null
                && Boolean.TRUE.equals(exam.getAntiCheatConfig().getForbidCopy());
    }

    /**
     * 查询考试的切屏上限
     *
     * @param exam 考试
     * @return 切屏上限；不限制时返回 {@link ExamExaminationDO#UNLIMITED}
     */
    public static int getMaxSwitchCount(ExamExaminationDO exam) {
        return exam.getAntiCheatConfig() == null ? ExamExaminationDO.UNLIMITED
                : ObjUtil.defaultIfNull(exam.getAntiCheatConfig().getMaxSwitchCount(), ExamExaminationDO.UNLIMITED);
    }

    /**
     * 打乱题目顺序：只在大题内打乱，保持大题的顺序
     *
     * @param questions 试卷试题列表
     * @param config 防作弊配置
     * @param seed 随机种子
     * @return 打乱后的试题列表；没有开启时原样返回
     */
    public static List<ExamPaperQuestionDO> shuffleQuestionList(List<ExamPaperQuestionDO> questions,
                                                                ExamExaminationDO.AntiCheatConfig config, long seed) {
        if (config == null || !Boolean.TRUE.equals(config.getShuffleQuestion())) {
            return questions;
        }
        Random random = new Random(seed);
        Map<String, List<ExamPaperQuestionDO>> sectionMap = convertMultiMap(
                questions, ExamPaperQuestionDO::getSectionKey);
        List<String> sectionKeys = CollUtil.distinct(convertList(questions, ExamPaperQuestionDO::getSectionKey));
        List<ExamPaperQuestionDO> result = new ArrayList<>();
        for (String sectionKey : sectionKeys) {
            List<ExamPaperQuestionDO> sectionQuestions = new ArrayList<>(sectionMap.get(sectionKey));
            Collections.shuffle(sectionQuestions, random);
            result.addAll(sectionQuestions);
        }
        return result;
    }

    /**
     * 查询选项的展示顺序；只打乱展示，作答仍然提交原始的选项标识
     *
     * @param question 试卷试题
     * @param config 防作弊配置
     * @param seed 随机种子
     * @return 选项标识列表
     */
    public static List<String> getOptionOrder(ExamPaperQuestionDO question, ExamExaminationDO.AntiCheatConfig config,
                                              long seed) {
        List<String> keys = new ArrayList<>(convertList(question.getSnapshot().getOptions(),
                ExamQuestionDO.Option::getKey));
        if (config != null && Boolean.TRUE.equals(config.getShuffleOption())) {
            Collections.shuffle(keys, new Random(seed ^ question.getQuestionId()));
        }
        return keys;
    }

    // ========== 作答 ==========

    /**
     * 查询判分说明；只说明计分方式，不能包含答案信息
     *
     * @param snapshot 试题快照
     * @return 判分说明；没有时返回 null
     */
    public static String getRuleText(ExamQuestionDO.Snapshot snapshot) {
        ExamQuestionDO.ScoreRule rule = snapshot.getScoreRule();
        if (rule == null) {
            return null;
        }
        if (ObjUtil.equal(snapshot.getType(), ExamQuestionTypeEnum.MULTIPLE.getType())) {
            return Arrays.stream(ExamPartialScoreModeEnum.values())
                    .filter(mode -> mode.getMode().equals(rule.getPartialScoreMode()))
                    .map(ExamPartialScoreModeEnum::getName).findFirst().orElse(null);
        }
        ExamQuestionDO.StandardAnswer answer = ObjUtil.defaultIfNull(
                snapshot.getStandardAnswer(), new ExamQuestionDO.StandardAnswer());
        if (ObjUtil.equal(snapshot.getType(), ExamQuestionTypeEnum.BLANK.getType())) {
            List<String> texts = new ArrayList<>();
            texts.add(ExamScoreUtils.isWeighted(rule.getBlankWeights(), CollUtil.size(answer.getBlanks()))
                    ? "按空权重给分" : "按空给分");
            if (Boolean.FALSE.equals(rule.getBlankOrdered())) {
                texts.add("不要求顺序");
            }
            if (Boolean.TRUE.equals(rule.getBlankContain())) {
                texts.add("包含正确答案即可得分");
            }
            return String.join("，", texts);
        }
        if (ObjUtil.equal(snapshot.getType(), ExamQuestionTypeEnum.ESSAY.getType())
                && Boolean.TRUE.equals(rule.getKeywordAutoScore())
                && ExamScoreUtils.isWeighted(rule.getKeywordWeights(), CollUtil.size(answer.getKeywords()))) {
            return "按得分点权重给分";
        }
        return null;
    }

    /**
     * 校验并规范化作答内容
     *
     * @param question 答卷试题；为空表示不是本答卷的试题
     * @param userAnswer 考生作答
     * @return 规范化后的作答
     */
    public static List<String> validateUserAnswer(ExamAnswerQuestionDO question, List<String> userAnswer) {
        if (question == null) {
            throw exception(ANSWER_CONTENT_INVALID);
        }
        Integer type = question.getQuestionType();
        List<String> answer = ExamScoreUtils.normalizeAnswer(type, userAnswer);
        if (ObjUtil.equal(type, ExamQuestionTypeEnum.ESSAY.getType())) {
            if (CollUtil.isNotEmpty(answer) && answer.get(0).length() > ESSAY_MAX_LENGTH) {
                throw exception(ANSWER_CONTENT_INVALID);
            }
            List<String> attachments = answer.size() > 1 ? answer.subList(1, answer.size()) : Collections.emptyList();
            if (attachments.size() > ATTACHMENT_MAX_COUNT || attachments.stream().anyMatch(url ->
                    url.length() > ATTACHMENT_MAX_LENGTH || !URL_PATTERN.matcher(url).matches())) {
                throw exception(ANSWER_ATTACHMENT_INVALID);
            }
            return answer;
        }
        if (ObjUtil.equal(type, ExamQuestionTypeEnum.BLANK.getType())) {
            if (answer.stream().anyMatch(text -> text.length() > BLANK_MAX_LENGTH)) {
                throw exception(ANSWER_CONTENT_INVALID);
            }
            return answer;
        }
        boolean multiple = ObjUtil.equal(type, ExamQuestionTypeEnum.MULTIPLE.getType());
        if ((!multiple && answer.size() > 1)
                || answer.stream().anyMatch(key -> !OPTION_KEY_PATTERN.matcher(key).matches())) {
            throw exception(ANSWER_CONTENT_INVALID);
        }
        return answer;
    }

}
