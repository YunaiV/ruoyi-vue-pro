package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 考勤状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsAttendanceStatusEnum implements ArrayValuable<Integer> {

    NORMAL(1, "正常"),
    LATE(2, "迟到"),
    EARLY_LEAVE(3, "早退"),
    LEAVE(4, "请假"),
    ABSENT(5, "缺勤");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsAttendanceStatusEnum::getStatus).toArray(Integer[]::new);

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

    /**
     * 是否考勤达标：正常、迟到均计入结业
     *
     * @param status 考勤状态
     * @return 是否达标
     */
    public static boolean isPassed(Integer status) {
        return ObjectUtils.equalsAny(status, NORMAL.status, LATE.status);
    }

}
