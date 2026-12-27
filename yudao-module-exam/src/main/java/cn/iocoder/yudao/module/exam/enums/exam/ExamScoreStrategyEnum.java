package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 多次取分策略枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamScoreStrategyEnum implements ArrayValuable<Integer> {

    HIGHEST(1, "最高分"),
    LAST(2, "末次分"),
    FIRST(3, "首次分");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamScoreStrategyEnum::getStrategy)
            .toArray(Integer[]::new);

    /**
     * 策略
     */
    private final Integer strategy;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
