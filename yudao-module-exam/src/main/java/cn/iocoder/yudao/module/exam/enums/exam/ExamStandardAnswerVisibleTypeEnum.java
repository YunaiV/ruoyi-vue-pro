package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答案解析可见策略枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamStandardAnswerVisibleTypeEnum implements ArrayValuable<Integer> {

    NEVER(0, "不可见"),
    AFTER_SCORE(1, "出分后可见"),
    AFTER_EXAM(2, "考试结束后可见");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamStandardAnswerVisibleTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 策略
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
