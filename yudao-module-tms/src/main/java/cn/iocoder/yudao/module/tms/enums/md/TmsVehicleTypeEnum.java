package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 车型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsVehicleTypeEnum implements ArrayValuable<Integer> {

    TRACTOR(1, "牵引车"),
    HIGH_RAIL(2, "高栏车"),
    VAN(3, "厢式车"),
    FLATBED(4, "平板车"),
    REEFER(5, "冷藏车"),
    DUMP(6, "自卸车"),
    TANKER(7, "罐式车"),
    OTHER(9, "其他");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsVehicleTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 车型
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
