package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import lombok.Data;

import java.math.BigDecimal;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 数值取值规则，供校验与测评理论分共用
 *
 * @author 芋道源码
 */
@Data
public class SurveyNumberRule {

    /**
     * 小数位数上限
     */
    public static final int MAX_SCALE = 4;

    /**
     * 最小值，为空表示不限
     */
    private BigDecimal min;
    /**
     * 最大值，为空表示不限
     */
    private BigDecimal max;
    /**
     * 小数位数
     */
    private Integer scale = MAX_SCALE;
    /**
     * 步长，从 stepBase 起算；为空表示不限
     */
    private BigDecimal step;
    /**
     * 步长起点
     */
    private BigDecimal stepBase = BigDecimal.ZERO;

    /**
     * 获得题目的数值规则；不是数值题时返回不限范围的规则
     */
    public static SurveyNumberRule of(SurveyQuestion question) {
        SurveyNumberRule rule = new SurveyNumberRule();
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return rule;
        }
        switch (type) {
            case INPUT_NUMBER:
            case MATRIX_NUMBER:
                int precision = getIntProp(question, "precision", MAX_SCALE);
                return rule.setMin(getDecimalProp(question, "min")).setMax(getDecimalProp(question, "max"))
                        .setScale(Math.max(0, Math.min(MAX_SCALE, precision)));
            case RATE:
            case MATRIX_RATE:
                BigDecimal step = isTrueProp(question, "allowHalf") ? new BigDecimal("0.5") : BigDecimal.ONE;
                return rule.setMin(step).setMax(getDecimalProp(question, "max", 5)).setStep(step);
            case SCALE:
            case MATRIX_SCALE:
                return rule.setMin(getDecimalProp(question, "min", 1)).setMax(getDecimalProp(question, "max", 5))
                        .setStep(BigDecimal.ONE);
            case NPS:
                return rule.setMin(getDecimalProp(question, "min", 0)).setMax(getDecimalProp(question, "max", 10))
                        .setStep(BigDecimal.ONE);
            case SLIDER:
            case MATRIX_SLIDER:
                BigDecimal min = getDecimalProp(question, "min", 0);
                BigDecimal sliderStep = getDecimalProp(question, "step", 1);
                return rule.setMin(min).setMax(getDecimalProp(question, "max", 100)).setStepBase(min)
                        .setStep(sliderStep.signum() > 0 ? sliderStep : null);
            default:
                return rule;
        }
    }

    /**
     * 获得数字属性，未设置时返回默认值
     */
    private static BigDecimal getDecimalProp(SurveyQuestion question, String name, int defaultValue) {
        BigDecimal value = SurveyValueUtils.getDecimalProp(question, name);
        return value != null ? value : BigDecimal.valueOf(defaultValue);
    }

    /**
     * 获得数字属性，未设置时返回空
     */
    private static BigDecimal getDecimalProp(SurveyQuestion question, String name) {
        return SurveyValueUtils.getDecimalProp(question, name);
    }

}
