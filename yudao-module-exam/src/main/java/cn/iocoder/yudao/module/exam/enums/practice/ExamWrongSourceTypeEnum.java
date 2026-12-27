package cn.iocoder.yudao.module.exam.enums.practice;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 错题来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamWrongSourceTypeEnum implements ArrayValuable<Integer> {

    EXAM(1, "正式考试"),
    PRACTICE(2, "在线刷题");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamWrongSourceTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 来源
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
