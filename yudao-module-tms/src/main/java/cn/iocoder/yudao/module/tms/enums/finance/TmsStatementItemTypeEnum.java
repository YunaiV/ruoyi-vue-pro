package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 对账单行类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsStatementItemTypeEnum implements ArrayValuable<Integer> {

    FEE(1, "费用"),
    ADJUST(2, "调差");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsStatementItemTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 对账单行类型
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
