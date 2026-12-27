package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 排课类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsPlanScheduleTypeEnum implements ArrayValuable<Integer> {

    OFFLINE(1, "线下面授"),
    LIVE(2, "外部直播"),
    OTHER(3, "其他活动");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsPlanScheduleTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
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
