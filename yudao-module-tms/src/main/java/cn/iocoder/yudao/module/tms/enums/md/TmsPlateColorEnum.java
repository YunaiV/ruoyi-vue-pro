package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 车牌颜色枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPlateColorEnum implements ArrayValuable<Integer> {

    BLUE(1, "蓝牌"),
    YELLOW(2, "黄牌"),
    GREEN(3, "绿牌"),
    YELLOW_GREEN(4, "黄绿牌"),
    OTHER(9, "其他");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPlateColorEnum::getColor)
            .toArray(Integer[]::new);

    /**
     * 车牌颜色
     */
    private final Integer color;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
