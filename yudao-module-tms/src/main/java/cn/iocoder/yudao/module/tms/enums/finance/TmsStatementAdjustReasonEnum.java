package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 对账调差原因枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsStatementAdjustReasonEnum implements ArrayValuable<Integer> {

    ROUND(1, "抹零"),
    TAIL(2, "尾差"),
    DISCOUNT(3, "协商让利"),
    OTHER(9, "其他");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsStatementAdjustReasonEnum::getReason)
            .toArray(Integer[]::new);

    /**
     * 对账调差原因
     */
    private final Integer reason;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
