package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 成绩公布策略枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamScoreVisibleTypeEnum implements ArrayValuable<Integer> {

    IMMEDIATE(1, "出分即显"),
    AFTER_EXAM(2, "考试结束后显示"),
    MANUAL(3, "手动公布");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamScoreVisibleTypeEnum::getType)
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
