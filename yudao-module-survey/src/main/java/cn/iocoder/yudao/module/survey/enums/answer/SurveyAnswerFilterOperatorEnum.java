package cn.iocoder.yudao.module.survey.enums.answer;

import cn.hutool.core.util.ArrayUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 答卷按题目筛选的操作符枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerFilterOperatorEnum {

    EQ("eq", "等于"),
    LIKE("like", "包含"),
    GTE("gte", "大于等于"),
    LTE("lte", "小于等于");

    /**
     * 操作符
     */
    private final String operator;
    /**
     * 名字
     */
    private final String name;

    public static SurveyAnswerFilterOperatorEnum of(String operator) {
        return ArrayUtil.firstMatch(item -> item.getOperator().equals(operator), values());
    }

}
