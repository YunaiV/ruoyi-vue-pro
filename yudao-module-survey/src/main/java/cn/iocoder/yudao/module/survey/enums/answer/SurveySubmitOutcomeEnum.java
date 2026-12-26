package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO DONE @AI：数字枚举噢；已改为 Integer
/**
 * 答卷提交结果枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveySubmitOutcomeEnum implements ArrayValuable<Integer> {

    SUBMITTED(1, "提交成功"),
    SCREENED_OUT(2, "甄别淘汰"),
    DUPLICATED(3, "重复提交");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveySubmitOutcomeEnum::getOutcome).toArray(Integer[]::new);

    /**
     * 结果
     */
    private final Integer outcome;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
