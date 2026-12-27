package cn.iocoder.yudao.module.tms.enums.dispatch;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 经停站状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsTripStopStatusEnum implements ArrayValuable<Integer> {

    PENDING(10, "待到达"),
    ARRIVED(20, "已到达"),
    FINISHED(30, "已完成");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsTripStopStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 经停站状态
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
