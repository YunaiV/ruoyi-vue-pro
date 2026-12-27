package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考核结果枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPassStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待出分"),
    PASSED(1, "及格"),
    FAILED(2, "不及格"),
    VIOLATION(3, "违纪");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPassStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 结果
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
