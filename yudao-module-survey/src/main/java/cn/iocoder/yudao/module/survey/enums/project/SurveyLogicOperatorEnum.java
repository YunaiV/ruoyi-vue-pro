package cn.iocoder.yudao.module.survey.enums.project;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷逻辑条件的操作符枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyLogicOperatorEnum implements ArrayValuable<String> {

    ANSWERED("answered", "已答"),
    NOT_ANSWERED("not_answered", "未答"),
    EQ("eq", "等于"),
    NE("ne", "不等于"),
    IN("in", "属于"),
    NOT_IN("not_in", "不属于"),
    CONTAINS("contains", "包含"),
    NOT_CONTAINS("not_contains", "不包含"),
    GT("gt", "大于"),
    GTE("gte", "大于等于"),
    LT("lt", "小于"),
    LTE("lte", "小于等于"),
    BETWEEN("between", "介于");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyLogicOperatorEnum::getOp).toArray(String[]::new);

    /**
     * 操作符
     */
    private final String op;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveyLogicOperatorEnum of(String op) {
        return ArrayUtil.firstMatch(item -> item.getOp().equals(op), values());
    }

}
