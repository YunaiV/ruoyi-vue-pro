package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 培训方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsPlanTrainModeEnum implements ArrayValuable<Integer> {

    ONLINE(1, "纯线上"),
    OFFLINE(2, "纯面授"),
    MIXED(3, "混合");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsPlanTrainModeEnum::getMode).toArray(Integer[]::new);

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
