package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 往来方类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPartyTypeEnum implements ArrayValuable<Integer> {

    CUSTOMER(1, "货主"),
    CARRIER(2, "承运商"),
    DRIVER(3, "司机");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPartyTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 往来方类型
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
