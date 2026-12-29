package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamScoreResultRespBO;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// TODO @AI：看看哪些方法注释，需要补充下；
/**
 * 试题判分工具类：考试、勘误重判、刷题共用
 *
 * 得分统一保留 2 位小数，按四舍五入处理
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamScoreUtils {

    private static final int SCORE_SCALE = 2;
    // TODO @AI：mathutils 抽取下；
    private static final BigDecimal TWO = new BigDecimal("2");

    /**
     * 判分答卷中的单道试题，已叠加勘误
     *
     * @param question 答卷试题，需要包含快照；修正答案时，会更新它的快照
     * @param correction 勘误，没有时为 null
     * @return 判分结果
     */
    public static ExamScoreResultRespBO evaluateQuestion(ExamAnswerQuestionDO question,
                                                         ExamExaminationDO.Correction correction) {
        if (correction != null && Boolean.TRUE.equals(correction.getFullScore())) {
            return new ExamScoreResultRespBO(ExamAnswerResultEnum.RIGHT.getResult(), question.getFullScore(),
                    "勘误：全员满分", false);
        }
        if (correction != null) {
            question.getSnapshot().setStandardAnswer(correction.getStandardAnswer());
        }
        return evaluate(question.getSnapshot(), question.getUserAnswer(), question.getFullScore());
    }

    /**
     * 判分
     *
     * @param question 试题快照
     * @param userAnswer 考生作答：选择、判断为选项标识；填空为每个空的内容；简答的第 1 个元素为正文，其后为附件地址
     * @param fullScore 本题满分
     * @return 判分结果
     */
    public static ExamScoreResultRespBO evaluate(ExamQuestionDO.Snapshot question, List<String> userAnswer,
                                                 BigDecimal fullScore) {
        BigDecimal score = fullScore.setScale(SCORE_SCALE, RoundingMode.HALF_UP);
        // 未作答：直接 0 分，简答题也不需要人工阅卷
        if (isEmptyAnswer(userAnswer)) {
            return wrong("未作答");
        }
        ExamQuestionDO.StandardAnswer answer = ObjUtil.defaultIfNull(question.getStandardAnswer(), new ExamQuestionDO.StandardAnswer());
        ExamQuestionDO.ScoreRule rule = ObjUtil.defaultIfNull(question.getScoreRule(), new ExamQuestionDO.ScoreRule());
        if (ObjUtil.equal(question.getType(), ExamQuestionTypeEnum.MULTIPLE.getType())) {
            return evaluateMultiple(answer, rule, userAnswer, score);
        }
        if (ObjUtil.equal(question.getType(), ExamQuestionTypeEnum.BLANK.getType())) {
            return evaluateBlank(answer, rule, userAnswer, score);
        }
        if (ObjUtil.equal(question.getType(), ExamQuestionTypeEnum.ESSAY.getType())) {
            return evaluateEssay(answer, rule, userAnswer, score);
        }
        return evaluateSingle(answer, userAnswer, score);
    }

    /**
     * 判断是否未作答：空、空数组，或全部为空白
     *
     * @param userAnswer 考生作答
     * @return 是否未作答
     */
    public static boolean isEmptyAnswer(List<String> userAnswer) {
        return CollUtil.isEmpty(userAnswer) || userAnswer.stream().allMatch(StrUtil::isBlank);
    }

    private static ExamScoreResultRespBO evaluateSingle(ExamQuestionDO.StandardAnswer answer, List<String> userAnswer,
                                                        BigDecimal fullScore) {
        boolean right = userAnswer.size() == 1 && CollUtil.contains(answer.getValues(), userAnswer.get(0));
        return right ? right("回答正确", fullScore) : wrong("回答错误");
    }

    private static ExamScoreResultRespBO evaluateMultiple(ExamQuestionDO.StandardAnswer answer, ExamQuestionDO.ScoreRule rule,
                                                          List<String> userAnswer, BigDecimal fullScore) {
        Set<String> answers = new HashSet<>(CollUtil.emptyIfNull(answer.getValues()));
        Set<String> values = new HashSet<>(userAnswer);
        int totalCount = answers.size();
        // 1. 错选：0 分
        if (!answers.containsAll(values)) {
            return wrong("有错选");
        }
        // 2. 全对：满分
        if (values.size() == totalCount) {
            return right("全部选对", fullScore);
        }
        // 3. 漏选：按规则得分
        BigDecimal score = getPartialScore(rule, values.size(), totalCount, fullScore);
        if (score.signum() == 0) {
            return wrong("漏选不得分");
        }
        return partial("漏选得部分分", values.size(), totalCount, score);
    }

    private static BigDecimal getPartialScore(ExamQuestionDO.ScoreRule rule, int hitCount, int totalCount,
                                              BigDecimal fullScore) {
        Integer mode = rule.getPartialScoreMode();
        if (ObjUtil.equal(mode, ExamPartialScoreModeEnum.HALF.getMode())) {
            return fullScore.divide(TWO, SCORE_SCALE, RoundingMode.HALF_UP);
        }
        if (ObjUtil.equal(mode, ExamPartialScoreModeEnum.RATIO.getMode())) {
            return getRatioScore(fullScore, hitCount, totalCount);
        }
        return BigDecimal.ZERO;
    }

    private static ExamScoreResultRespBO evaluateBlank(ExamQuestionDO.StandardAnswer answer, ExamQuestionDO.ScoreRule rule,
                                                       List<String> userAnswer, BigDecimal fullScore) {
        List<List<String>> blanks = CollUtil.emptyIfNull(answer.getBlanks());
        int totalCount = blanks.size();
        int hitCount = Boolean.FALSE.equals(rule.getBlankOrdered())
                ? getUnorderedHitCount(blanks, rule, userAnswer) : getOrderedHitCount(blanks, rule, userAnswer);
        if (hitCount == 0) {
            return wrong("没有填对的空");
        }
        if (hitCount == totalCount) {
            return right("全部填对", fullScore);
        }
        return partial("填对部分空", hitCount, totalCount, getRatioScore(fullScore, hitCount, totalCount));
    }

    private static int getOrderedHitCount(List<List<String>> blanks, ExamQuestionDO.ScoreRule rule, List<String> userAnswer) {
        int hitCount = 0;
        for (int i = 0; i < Math.min(blanks.size(), userAnswer.size()); i++) {
            if (isBlankMatched(blanks.get(i), userAnswer.get(i), rule)) {
                hitCount++;
            }
        }
        return hitCount;
    }

    /**
     * 不要求顺序时的命中数：同一个作答可能符合多个空，因此计算最大匹配，避免先占用后少算
     */
    private static int getUnorderedHitCount(List<List<String>> blanks, ExamQuestionDO.ScoreRule rule, List<String> userAnswer) {
        int[] matchedAnswers = new int[blanks.size()];
        Arrays.fill(matchedAnswers, -1);
        int hitCount = 0;
        int count = Math.min(blanks.size(), userAnswer.size());
        for (int i = 0; i < count; i++) {
            if (matchBlank(blanks, rule, userAnswer, i, matchedAnswers, new boolean[blanks.size()])) {
                hitCount++;
            }
        }
        return hitCount;
    }

    private static boolean matchBlank(List<List<String>> blanks, ExamQuestionDO.ScoreRule rule, List<String> userAnswer,
                                      int answerIndex, int[] matchedAnswers, boolean[] visited) {
        for (int i = 0; i < blanks.size(); i++) {
            if (visited[i] || !isBlankMatched(blanks.get(i), userAnswer.get(answerIndex), rule)) {
                continue;
            }
            visited[i] = true;
            // 空位没有被占用，或占用它的作答可以换到其它空位
            if (matchedAnswers[i] < 0
                    || matchBlank(blanks, rule, userAnswer, matchedAnswers[i], matchedAnswers, visited)) {
                matchedAnswers[i] = answerIndex;
                return true;
            }
        }
        return false;
    }

    private static boolean isBlankMatched(List<String> answers, String value, ExamQuestionDO.ScoreRule rule) {
        String text = normalizeBlank(value, rule);
        return StrUtil.isNotBlank(text)
                && answers.stream().anyMatch(answer -> text.equals(normalizeBlank(answer, rule)));
    }

    private static String normalizeBlank(String value, ExamQuestionDO.ScoreRule rule) {
        String text = StrUtil.nullToEmpty(value).trim();
        return Boolean.FALSE.equals(rule.getIgnoreCase()) ? text : text.toLowerCase();
    }

    private static ExamScoreResultRespBO evaluateEssay(ExamQuestionDO.StandardAnswer answer, ExamQuestionDO.ScoreRule rule,
                                                       List<String> userAnswer, BigDecimal fullScore) {
        List<String> keywords = answer.getKeywords();
        // 1. 没有开启关键词初评：需要人工阅卷
        if (!Boolean.TRUE.equals(rule.getKeywordAutoScore()) || CollUtil.isEmpty(keywords)) {
            return new ExamScoreResultRespBO(ExamAnswerResultEnum.NONE.getResult(), BigDecimal.ZERO,
                    "等待人工阅卷", true);
        }
        // 2. 按命中的关键词比例得分
        String text = ExamHtmlUtils.toText(userAnswer.get(0));
        int hitCount = (int) keywords.stream().filter(keyword -> StrUtil.containsIgnoreCase(text, keyword)).count();
        if (hitCount == 0) {
            return wrong("没有命中关键词");
        }
        if (hitCount == keywords.size()) {
            return right("命中全部关键词", fullScore);
        }
        return partial("命中部分关键词", hitCount, keywords.size(),
                getRatioScore(fullScore, hitCount, keywords.size()));
    }

    private static BigDecimal getRatioScore(BigDecimal fullScore, int hitCount, int totalCount) {
        return fullScore.multiply(BigDecimal.valueOf(hitCount))
                .divide(BigDecimal.valueOf(totalCount), SCORE_SCALE, RoundingMode.HALF_UP);
    }

    private static ExamScoreResultRespBO right(String remark, BigDecimal score) {
        return new ExamScoreResultRespBO(ExamAnswerResultEnum.RIGHT.getResult(), score, remark, false);
    }

    private static ExamScoreResultRespBO partial(String remark, int hitCount, int totalCount, BigDecimal score) {
        return new ExamScoreResultRespBO(ExamAnswerResultEnum.PARTIAL.getResult(), score,
                StrUtil.format("{}（命中 {}/{}）", remark, hitCount, totalCount), false);
    }

    private static ExamScoreResultRespBO wrong(String remark) {
        return new ExamScoreResultRespBO(ExamAnswerResultEnum.WRONG.getResult(), BigDecimal.ZERO.setScale(SCORE_SCALE),
                remark, false);
    }

    /**
     * 按得分计算判分结果，用于人工打分
     *
     * @param score 得分
     * @param fullScore 满分
     * @return 判分结果
     */
    public static Integer getResultByScore(BigDecimal score, BigDecimal fullScore) {
        if (score.signum() <= 0) {
            return ExamAnswerResultEnum.WRONG.getResult();
        }
        return score.compareTo(fullScore) >= 0 ? ExamAnswerResultEnum.RIGHT.getResult()
                : ExamAnswerResultEnum.PARTIAL.getResult();
    }

    /**
     * 规范化考生作答：去掉空值，未作答时统一返回空数组；填空题保留空位的位置
     *
     * @param type 题型
     * @param userAnswer 考生作答
     * @return 规范化后的作答，不会为 null
     */
    public static List<String> normalizeAnswer(Integer type, List<String> userAnswer) {
        if (isEmptyAnswer(userAnswer)) {
            return Collections.emptyList();
        }
        if (ObjUtil.equal(type, ExamQuestionTypeEnum.BLANK.getType())
                || ObjUtil.equal(type, ExamQuestionTypeEnum.ESSAY.getType())) {
            return CollUtil.newArrayList(CollUtil.edit(userAnswer, StrUtil::nullToEmpty));
        }
        List<String> values = CollUtil.distinct(CollUtil.filterNew(userAnswer, StrUtil::isNotBlank));
        Collections.sort(values);
        return values;
    }

}
