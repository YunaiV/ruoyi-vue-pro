package cn.iocoder.yudao.module.lms.enums.teaching;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 作业状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsHomeworkStatusEnum implements ArrayValuable<Integer> {

    PENDING(10, "待批改"),
    APPROVED(20, "已通过"),
    REJECTED(30, "已退回");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsHomeworkStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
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
