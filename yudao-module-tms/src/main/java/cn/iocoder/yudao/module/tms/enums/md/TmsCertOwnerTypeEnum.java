package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 证照归属类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCertOwnerTypeEnum implements ArrayValuable<Integer> {

    CARRIER(1, "承运商"),
    VEHICLE(2, "车辆"),
    DRIVER(3, "司机");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCertOwnerTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 证照归属类型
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
