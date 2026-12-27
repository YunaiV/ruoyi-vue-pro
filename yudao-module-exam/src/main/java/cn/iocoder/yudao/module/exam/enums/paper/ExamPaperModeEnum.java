package cn.iocoder.yudao.module.exam.enums.paper;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 组卷模式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPaperModeEnum implements ArrayValuable<Integer> {

    FIXED(1, "固定卷"),
    RANDOM(2, "随机卷"),
    MIXED(3, "混合卷");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPaperModeEnum::getMode)
            .toArray(Integer[]::new);

    /**
     * 模式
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
