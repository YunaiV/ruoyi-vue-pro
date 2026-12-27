package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 结算方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsSettlementMethodEnum implements ArrayValuable<Integer> {

    CASH(1, "现结"),
    COLLECT(2, "到付"),
    MONTHLY(3, "月结"),
    RECEIPT(4, "回单付");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsSettlementMethodEnum::getMethod)
            .toArray(Integer[]::new);

    /**
     * 结算方式
     */
    private final Integer method;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
