package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷答卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerStatusEnum implements ArrayValuable<Integer> {

    VALID(1, "有效"),
    INVALID(2, "作废"),
    SCREENED(3, "甄别淘汰");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyAnswerStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
