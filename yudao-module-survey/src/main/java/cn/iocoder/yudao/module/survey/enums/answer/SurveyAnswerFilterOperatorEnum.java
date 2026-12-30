package cn.iocoder.yudao.module.survey.enums.answer;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答卷按题目筛选的操作符枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerFilterOperatorEnum implements ArrayValuable<String> {

    EQ("eq", "等于"),
    NE("ne", "不等于"),
    LIKE("like", "包含"),
    NOT_LIKE("not_like", "不包含"),
    GT("gt", "大于"),
    GTE("gte", "大于等于"),
    LT("lt", "小于"),
    LTE("lte", "小于等于"),
    BETWEEN("between", "介于"),
    IS_NULL("is_null", "为空"),
    NOT_NULL("not_null", "不为空");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyAnswerFilterOperatorEnum::getOperator).toArray(String[]::new);

    /**
     * 操作符
     */
    private final String operator;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveyAnswerFilterOperatorEnum of(String operator) {
        return ArrayUtil.firstMatch(item -> item.getOperator().equals(operator), values());
    }

    /**
     * 是否不需要比较值
     */
    public boolean isUnary() {
        return this == IS_NULL || this == NOT_NULL;
    }

    /**
     * 是否需要起止两个比较值
     */
    public boolean isRange() {
        return this == BETWEEN;
    }

    /**
     * 未作答时是否满足条件
     */
    public boolean isMatchUnanswered() {
        return this == NE || this == NOT_LIKE || this == IS_NULL;
    }

}
