package cn.iocoder.yudao.module.lms.enums.study;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 选课状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsEnrollmentStatusEnum implements ArrayValuable<Integer> {

    NOT_STARTED(0, "未开始"),
    LEARNING(10, "学习中"),
    FINISHED(20, "已完成"),
    WITHDRAWN(30, "已退课");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsEnrollmentStatusEnum::getStatus).toArray(Integer[]::new);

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
