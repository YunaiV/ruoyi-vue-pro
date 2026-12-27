package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 异常上报来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsExceptionReportSourceEnum implements ArrayValuable<Integer> {

    DRIVER(10, "司机"),
    DISPATCHER(20, "调度"),
    RECEIPT(30, "回单核收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsExceptionReportSourceEnum::getSource)
            .toArray(Integer[]::new);

    /**
     * 异常上报来源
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
