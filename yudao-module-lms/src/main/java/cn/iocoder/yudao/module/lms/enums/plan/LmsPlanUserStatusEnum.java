package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * LMS 培训计划学员状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsPlanUserStatusEnum implements ArrayValuable<Integer> {

    TRAINING(1, "在训"),
    PASSED(2, "已结业"),
    FAILED(3, "未结业"),
    QUIT(4, "已退班");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsPlanUserStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 有效的学员状态，不含已退班
     */
    public static final List<Integer> ACTIVE_STATUSES = Collections.unmodifiableList(
            Arrays.asList(TRAINING.getStatus(), PASSED.getStatus(), FAILED.getStatus()));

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
