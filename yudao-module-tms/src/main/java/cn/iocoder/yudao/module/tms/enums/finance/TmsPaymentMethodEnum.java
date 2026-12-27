package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 收付方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPaymentMethodEnum implements ArrayValuable<Integer> {

    BANK(1, "银行转账"),
    CASH(2, "现金"),
    WECHAT(3, "微信"),
    ALIPAY(4, "支付宝"),
    DRAFT(5, "承兑汇票"),
    OTHER(9, "其他");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPaymentMethodEnum::getMethod)
            .toArray(Integer[]::new);

    /**
     * 收付方式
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
