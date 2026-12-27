package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 操作来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsOperatorSourceEnum implements ArrayValuable<Integer> {

    DRIVER(10, "司机打卡"),
    DISPATCHER(20, "调度代操作");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsOperatorSourceEnum::getSource)
            .toArray(Integer[]::new);

    /**
     * 操作来源
     */
    private final Integer source;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
