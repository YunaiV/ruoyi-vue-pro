package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 车辆类别枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsVehicleCategoryEnum implements ArrayValuable<Integer> {

    MAIN(1, "主车"),
    TRAILER(2, "挂车");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsVehicleCategoryEnum::getCategory)
            .toArray(Integer[]::new);

    /**
     * 车辆类别
     */
    private final Integer category;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
