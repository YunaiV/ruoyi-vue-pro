package cn.iocoder.yudao.module.exam.enums.question;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 多选题漏选判分方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPartialScoreModeEnum implements ArrayValuable<Integer> {

    NONE(0, "漏选不得分"),
    HALF(1, "漏选得一半分"),
    RATIO(2, "漏选按比例得分");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPartialScoreModeEnum::getMode)
            .toArray(Integer[]::new);

    /**
     * 判分方式
     */
    private final Integer mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
