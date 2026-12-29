package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * LMS 培训计划入班方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsPlanJoinModeEnum implements ArrayValuable<Integer> {

    ASSIGN(1, "仅指派"),
    SELF(2, "仅自主报名"),
    BOTH(3, "两者皆可");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsPlanJoinModeEnum::getMode).toArray(Integer[]::new);

    /**
     * 允许自主报名的方式
     */
    public static final List<Integer> SELF_ENROLL_MODES = Collections.unmodifiableList(
            Arrays.asList(SELF.getMode(), BOTH.getMode()));

    /**
     * 方式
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
