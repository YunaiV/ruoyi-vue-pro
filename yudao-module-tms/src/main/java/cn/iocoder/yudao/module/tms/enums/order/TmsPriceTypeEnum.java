package cn.iocoder.yudao.module.tms.enums.order;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 计价方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPriceTypeEnum implements ArrayValuable<Integer> {

    FIXED(1, "一口价"),
    WEIGHT(2, "按重"),
    VOLUME(3, "按泡"),
    COUNT(4, "按件");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPriceTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 计价方式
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

    /**
     * 获得计价方式的名称，不存在时返回空字符串
     *
     * @param type 计价方式
     * @return 名称
     */
    public static String getName(Integer type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .map(TmsPriceTypeEnum::getName).findFirst().orElse("");
    }

}
