package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO DONE @AI：为什么会有不适用噢。；已删除 NONE，不适用时存 NULL
/**
 * 问卷内部投放范围枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyTargetScopeEnum implements ArrayValuable<Integer> {

    ALL(1, "全员可填"),
    SPECIFIED(2, "指定员工");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyTargetScopeEnum::getScope).toArray(Integer[]::new);

    /**
     * 投放范围
     */
    private final Integer scope;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
