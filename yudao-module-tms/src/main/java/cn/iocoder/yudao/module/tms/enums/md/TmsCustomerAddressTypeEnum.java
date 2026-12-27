package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 货主地址类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCustomerAddressTypeEnum implements ArrayValuable<Integer> {

    LOAD(1, "装货"),
    UNLOAD(2, "卸货"),
    COMMON(3, "通用");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCustomerAddressTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 货主地址类型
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
