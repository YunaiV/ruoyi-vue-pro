package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 费用来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsFeeSourceTypeEnum implements ArrayValuable<Integer> {

    ORDER(1, "订单计价"),
    TRIP(2, "派车应付"),
    MANUAL(3, "人工增补扣款"),
    EXCEPTION(4, "异常定责"),
    RECEIPT(5, "大宗回单核收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsFeeSourceTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 费用来源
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
