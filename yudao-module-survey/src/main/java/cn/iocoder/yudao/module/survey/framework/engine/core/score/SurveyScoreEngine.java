package cn.iocoder.yudao.module.survey.framework.engine.core.score;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationDimension;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationLevel;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyNumberRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_INVALID;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 轻测评引擎
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyScoreEngine {

    /**
     * 计分方式：累加所选选项的分值
     */
    public static final String MODE_OPTION_SUM = "OPTION_SUM";
    /**
     * 计分方式：与正确答案完全一致时得满分，否则为 0 分
     */
    public static final String MODE_ALL_CORRECT = "ALL_CORRECT";
    /**
     * 计分方式：累加矩阵各行的得分
     */
    public static final String MODE_MATRIX_ROW = "MATRIX_ROW";
    /**
     * 计分方式：按填写的数值乘以系数
     */
    public static final String MODE_NUMBER_VALUE = "NUMBER_VALUE";

    /**
     * 得分与得分率保留的小数位数
     */
    private static final int SCORE_SCALE = 2;
    /**
     * 得分率的百分比换算系数，也是得分率的上限
     */
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    /**
     * 总分的最大绝对值，对应答卷表 total_score DECIMAL(10,2)
     */
    private static final BigDecimal TOTAL_MAX = new BigDecimal("99999999.99");

    /**
     * 计算测评得分
     *
     * @param schema 问卷内容
     * @param result 逻辑求值结果
     * @param answers 答案
     * @return 得分；未开启测评时返回 null，总分超出可保存范围时抛出业务异常
     */
    public static SurveyScoreResult score(SurveySchema schema, SurveyEvaluateResult result, Map<String, Object> answers) {
        SurveyEvaluationConfig evaluation = schema.getEvaluation();
        if (evaluation == null || !Boolean.TRUE.equals(evaluation.getEnabled())) {
            return null;
        }
        SurveyScoreResult scoreResult = calculate(schema, evaluation, result, answers);
        if (scoreResult.getTotal().abs().compareTo(TOTAL_MAX) > 0) {
            throw exception(ANSWER_INVALID, "测评得分超出可保存范围，请检查填写的数值后重新提交");
        }
        return scoreResult;
    }

    /**
     * 计算理论分区间
     *
     * @param schema 问卷内容
     * @return 只有 min、max 有意义，得分均为 0；没有测评配置时返回 null
     */
    public static SurveyScoreResult range(SurveySchema schema) {
        SurveyEvaluationConfig evaluation = schema.getEvaluation();
        return evaluation != null ? calculate(schema, evaluation, null, null) : null;
    }

    /**
     * 校验总分的理论区间能否保存；数值题未设上下限时无法预知，由计分时校验
     *
     * @param schema 问卷内容
     * @return 错误列表，全部合法时为空
     */
    public static List<String> validateRange(SurveySchema schema) {
        List<String> errors = new ArrayList<>();
        SurveyScoreResult range = range(schema);
        if (range == null) {
            return errors;
        }
        if (range.getMax().compareTo(TOTAL_MAX) > 0) {
            errors.add("总分的理论最高分 " + formatNumber(range.getMax()) + " 不能大于 " + formatNumber(TOTAL_MAX));
        }
        if (range.getMin().compareTo(TOTAL_MAX.negate()) < 0) {
            errors.add("总分的理论最低分 " + formatNumber(range.getMin()) + " 不能小于 "
                    + formatNumber(TOTAL_MAX.negate()));
        }
        return errors;
    }

    /**
     * 校验总分与各维度的等级区间
     *
     * @param schema 问卷内容
     * @return 错误列表，全部合法时为空
     */
    public static List<String> validateLevels(SurveySchema schema) {
        List<String> errors = new ArrayList<>();
        SurveyScoreResult range = range(schema);
        if (range == null) {
            return errors;
        }
        validateLevels("总分", schema.getEvaluation().getLevels(), range.getMin(), errors);
        List<SurveyEvaluationDimension> dimensions = CollUtil.emptyIfNull(schema.getEvaluation().getDimensions());
        for (int i = 0; i < dimensions.size(); i++) {
            validateLevels("维度「" + dimensions.get(i).getName() + "」", dimensions.get(i).getLevels(),
                    range.getDimensions().get(i).getMin(), errors);
        }
        return errors;
    }

    /**
     * 校验等级的分数区间
     */
    private static void validateLevels(String name, List<SurveyEvaluationLevel> levels, BigDecimal min, List<String> errors) {
        SurveyEvaluationLevel previous = null;
        for (int i = 0; i < CollUtil.size(levels); i++) {
            SurveyEvaluationLevel level = levels.get(i);
            String label = name + "的等级「" + level.getName() + "」";
            boolean last = i == levels.size() - 1;
            if (level.getMin() == null) {
                errors.add(label + "缺少下限");
            } else if (level.getMax() != null && level.getMin().compareTo(level.getMax()) >= 0) {
                errors.add(label + "的下限必须小于上限");
            }
            if (last != (level.getMax() == null)) {
                errors.add(last ? label + "是最后一级，不能设置上限" : label + "缺少上限");
            }
            if (i == 0 && level.getMin() != null && level.getMin().compareTo(min) > 0) {
                errors.add(label + "的下限不能大于理论最低分 " + formatNumber(min));
            }
            if (previous != null && previous.getMax() != null && level.getMin() != null
                    && previous.getMax().compareTo(level.getMin()) != 0) {
                errors.add(label + "的下限必须等于上一级的上限");
            }
            previous = level;
        }
    }

    /**
     * 计算得分与理论分
     *
     * @param result 逻辑求值结果，为空时只算理论分
     */
    private static SurveyScoreResult calculate(SurveySchema schema, SurveyEvaluationConfig evaluation,
                                               SurveyEvaluateResult result, Map<String, Object> answers) {
        // 1. 初始化总分与各维度
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        List<SurveyEvaluationDimension> dimensions = CollUtil.emptyIfNull(evaluation.getDimensions());
        BigDecimal[] total = newScore();
        List<BigDecimal[]> dimensionScores = new ArrayList<>();
        dimensions.forEach(dimension -> dimensionScores.add(newScore()));
        Map<String, BigDecimal[]> questionScores = new HashMap<>();
        // 2. 逐题累加
        for (SurveyEvaluationItem item : CollUtil.emptyIfNull(evaluation.getItems())) {
            SurveyQuestion question = questionMap.get(item.getQuestionKey());
            if (question == null) {
                continue;
            }
            BigDecimal[] score = getItemRange(question, item);
            Object answer = result != null ? SurveyAnswerEngine.getVisibleAnswer(question, result, answers) : null;
            score[0] = answer != null ? getItemScore(question, item, answer) : BigDecimal.ZERO;
            addScore(total, score);
            addScore(questionScores.computeIfAbsent(question.getKey(), key -> newScore()), score);
            for (int i = 0; i < dimensions.size(); i++) {
                if (Objects.equals(dimensions.get(i).getKey(), item.getDimensionKey())) {
                    addScore(dimensionScores.get(i), score);
                }
            }
        }
        // 3. 匹配等级
        SurveyScoreResult scoreResult = new SurveyScoreResult().setTotal(round(total[0])).setMin(round(total[1]))
                .setMax(round(total[2])).setDimensions(new ArrayList<>());
        SurveyEvaluationLevel level = findLevel(evaluation.getLevels(), scoreResult.getTotal());
        if (level != null) {
            scoreResult.setLevelKey(level.getKey()).setLevelName(level.getName())
                    .setLevelDescription(level.getDescription());
        }
        for (int i = 0; i < dimensions.size(); i++) {
            scoreResult.getDimensions().add(buildDimension(dimensions.get(i), dimensionScores.get(i)));
        }
        // 4. 组装逐题得分明细；只算理论分时没有答案，不组装
        if (answers != null && Boolean.TRUE.equals(evaluation.getShowQuestionDetail())) {
            scoreResult.setQuestions(buildQuestions(schema, result, answers, questionScores));
        }
        return scoreResult;
    }

    /**
     * 构建逐题得分明细，按题序只返回可见的计分题
     *
     * @param questionScores 各计分题的得分与理论分，Key 为题目 Key
     */
    private static List<SurveyScoreResult.Question> buildQuestions(SurveySchema schema, SurveyEvaluateResult result,
                                                                   Map<String, Object> answers,
                                                                   Map<String, BigDecimal[]> questionScores) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        List<SurveyScoreResult.Question> questions = new ArrayList<>();
        int number = 0;
        for (String key : result.getVisibleKeys()) {
            SurveyQuestion question = questionMap.get(key);
            if (!SurveySchemaUtils.isAnswerable(question.getType())) {
                continue;
            }
            // 不计分的题目同样占用题号，与答案校验提示的题号一致
            number++;
            BigDecimal[] score = questionScores.get(key);
            if (score == null) {
                continue;
            }
            // 先替换 Piping 再取纯文本，题干里不出现 {{q_key}}
            String title = SurveyTextUtils.toPlainText(
                    SurveyPipingEngine.render(question.getTitle(), schema, answers, result, true));
            Object answer = SurveyAnswerEngine.getVisibleAnswer(question, result, answers);
            questions.add(buildQuestion(score).setQuestionKey(key).setNumber(number).setTitle(title)
                    .setAnswerText(SurveyAnswerUtils.format(question, answer)));
        }
        return questions;
    }

    /**
     * 构建单题的得分，按展示的两位小数判断是否满分
     */
    private static SurveyScoreResult.Question buildQuestion(BigDecimal[] score) {
        SurveyScoreResult.Question question = new SurveyScoreResult.Question()
                .setScore(round(score[0])).setMin(round(score[1])).setMax(round(score[2]));
        return question.setFullScore(question.getMax().signum() > 0
                && question.getScore().compareTo(question.getMax()) >= 0);
    }

    /**
     * 构建维度得分
     */
    private static SurveyScoreResult.Dimension buildDimension(SurveyEvaluationDimension dimension, BigDecimal[] score) {
        SurveyScoreResult.Dimension result = new SurveyScoreResult.Dimension()
                .setKey(dimension.getKey()).setName(dimension.getName())
                .setScore(round(score[0])).setMin(round(score[1])).setMax(round(score[2]));
        if (score[2].signum() > 0) {
            BigDecimal rate = score[0].multiply(HUNDRED).divide(score[2], SCORE_SCALE, RoundingMode.HALF_UP);
            result.setRate(rate.max(round(BigDecimal.ZERO)).min(round(HUNDRED)));
        }
        SurveyEvaluationLevel level = findLevel(dimension.getLevels(), result.getScore());
        if (level != null) {
            result.setLevelKey(level.getKey()).setLevelName(level.getName()).setLevelDescription(level.getDescription());
        }
        return result;
    }

    /**
     * 得分、理论最低、理论最高
     */
    private static BigDecimal[] newScore() {
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    /**
     * 累加得分、最低分与最高分
     */
    private static void addScore(BigDecimal[] target, BigDecimal[] score) {
        for (int i = 0; i < target.length; i++) {
            target[i] = target[i].add(score[i]);
        }
    }

    /**
     * 按得分精度四舍五入
     */
    private static BigDecimal round(BigDecimal value) {
        return value.setScale(SCORE_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 查找分数所在的等级，区间包含下限、不包含上限
     */
    private static SurveyEvaluationLevel findLevel(List<SurveyEvaluationLevel> levels, BigDecimal score) {
        return CollUtil.findOne(CollUtil.emptyIfNull(levels), level -> level.getMin() != null
                && score.compareTo(level.getMin()) >= 0
                && (level.getMax() == null || score.compareTo(level.getMax()) < 0));
    }

    /**
     * 计算一道题的得分
     */
    private static BigDecimal getItemScore(SurveyQuestion question, SurveyEvaluationItem item, Object answer) {
        if (MODE_ALL_CORRECT.equals(item.getMode())) {
            List<String> keys = SurveyAnswerEngine.getAnswerKeys(question, answer);
            boolean correct = keys != null && !keys.isEmpty() && new HashSet<>(keys)
                    .equals(new HashSet<>(SurveyAnswerEngine.normalizeExpectedKeys(question, item.getCorrectKeys())));
            return correct ? defaultZero(item.getFullScore()) : BigDecimal.ZERO;
        }
        if (MODE_NUMBER_VALUE.equals(item.getMode())) {
            return isNumberQuestion(question) ? getScoreValue(answer).multiply(getFactor(item)) : BigDecimal.ZERO;
        }
        if (MODE_OPTION_SUM.equals(item.getMode()) && SurveyQuestionTypeEnum.of(question.getType()).isChoice()) {
            return sumScores(item, asKeys(asMap(answer).get("keys")));
        }
        if (MODE_MATRIX_ROW.equals(item.getMode())) {
            BigDecimal score = BigDecimal.ZERO;
            for (Object row : asMap(answer).values()) {
                score = score.add(getRowScore(question, item, row));
            }
            return score;
        }
        return BigDecimal.ZERO;
    }

    /**
     * 计算矩阵题一行的得分
     */
    private static BigDecimal getRowScore(SurveyQuestion question, SurveyEvaluationItem item, Object row) {
        switch (SurveyQuestionTypeEnum.of(question.getType())) {
            case MATRIX_RADIO:
                return getScore(item, toText(row));
            case MATRIX_CHECKBOX:
                return sumScores(item, asKeys(row));
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return toDecimal(row).multiply(getFactor(item));
            default:
                return BigDecimal.ZERO;
        }
    }

    /**
     * 单题理论分，下标 1 为最低、2 为最高；0 恒为可能值，对应未答
     */
    private static BigDecimal[] getItemRange(SurveyQuestion question, SurveyEvaluationItem item) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null || item.getMode() == null) {
            return newScore();
        }
        switch (item.getMode()) {
            case MODE_ALL_CORRECT:
                return toRange(defaultZero(item.getFullScore()));
            case MODE_NUMBER_VALUE:
                return isNumberQuestion(question) ? getNumberRange(question, item) : newScore();
            case MODE_OPTION_SUM:
                return type.isChoice() ? getKeysRange(item, getOptionKeys(question.getOptions()), isMultiChoice(question))
                        : newScore();
            case MODE_MATRIX_ROW:
                BigDecimal[] row;
                if (type == SurveyQuestionTypeEnum.MATRIX_RADIO || type == SurveyQuestionTypeEnum.MATRIX_CHECKBOX) {
                    row = getKeysRange(item, getAxisKeys(question.getCols()), type == SurveyQuestionTypeEnum.MATRIX_CHECKBOX);
                } else if (type == SurveyQuestionTypeEnum.MATRIX_SCALE || type == SurveyQuestionTypeEnum.MATRIX_RATE
                        || type == SurveyQuestionTypeEnum.MATRIX_SLIDER) {
                    row = getNumberRange(question, item);
                } else {
                    return newScore();
                }
                BigDecimal rowCount = BigDecimal.valueOf(CollUtil.size(question.getRows()));
                return new BigDecimal[]{BigDecimal.ZERO, row[1].multiply(rowCount), row[2].multiply(rowCount)};
            default:
                return newScore();
        }
    }

    /**
     * 获得选项的得分范围
     */
    private static BigDecimal[] getKeysRange(SurveyEvaluationItem item, List<String> keys, boolean multiple) {
        BigDecimal[] range = newScore();
        for (String key : keys) {
            BigDecimal score = getScore(item, key);
            if (multiple) {
                range[score.signum() < 0 ? 1 : 2] = range[score.signum() < 0 ? 1 : 2].add(score);
            } else {
                range[1] = range[1].min(score);
                range[2] = range[2].max(score);
            }
        }
        return range;
    }

    /**
     * 数值题理论分：上限未知时取配置的满分
     */
    private static BigDecimal[] getNumberRange(SurveyQuestion question, SurveyEvaluationItem item) {
        SurveyNumberRule rule = SurveyNumberRule.of(question);
        BigDecimal factor = getFactor(item);
        BigDecimal low = defaultZero(rule.getMin()).multiply(factor);
        BigDecimal high = rule.getMax() != null ? rule.getMax().multiply(factor) : defaultZero(item.getFullScore());
        return toRange(low, high);
    }

    /**
     * 获得一组分值的得分范围
     */
    private static BigDecimal[] toRange(BigDecimal... values) {
        BigDecimal[] range = newScore();
        for (BigDecimal value : values) {
            range[1] = range[1].min(value);
            range[2] = range[2].max(value);
        }
        return range;
    }

    /**
     * 判断是否按数值计分
     */
    private static boolean isNumberQuestion(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        return type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA;
    }

    /**
     * 合计选中项的分值
     */
    private static BigDecimal sumScores(SurveyEvaluationItem item, List<String> keys) {
        return keys.stream().map(key -> getScore(item, key)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * 获得选项的分值，未设置时为 0
     */
    private static BigDecimal getScore(SurveyEvaluationItem item, String key) {
        return item.getScores() != null ? defaultZero(item.getScores().get(key)) : BigDecimal.ZERO;
    }

    /**
     * 获得计分系数，未设置时为 1
     */
    private static BigDecimal getFactor(SurveyEvaluationItem item) {
        return item.getFactor() != null ? item.getFactor() : BigDecimal.ONE;
    }

    /**
     * 空值转为 0
     */
    private static BigDecimal defaultZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
