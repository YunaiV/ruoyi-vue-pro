package cn.iocoder.yudao.module.tms.enums.order;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 主计量维度枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsMeasureTypeEnum implements ArrayValuable<Integer> {

    WEIGHT(1, "重量", 3),
    VOLUME(2, "体积", 3),
    COUNT(3, "件数", 0);

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsMeasureTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 主计量维度
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;
    /**
     * 小数位数
     */
    private final Integer scale;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    /**
     * 获得主计量维度的名称，不存在时返回空字符串
     *
     * @param type 主计量维度
     * @return 名称
     */
    public static String getName(Integer type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .map(TmsMeasureTypeEnum::getName).findFirst().orElse("");
    }

}
