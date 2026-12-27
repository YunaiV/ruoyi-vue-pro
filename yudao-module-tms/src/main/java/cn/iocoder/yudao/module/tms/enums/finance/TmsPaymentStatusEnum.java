package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 收付款单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPaymentStatusEnum implements ArrayValuable<Integer> {

    SETTLED(10, "已核销"),
    VOIDED(20, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPaymentStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 收付款单状态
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
