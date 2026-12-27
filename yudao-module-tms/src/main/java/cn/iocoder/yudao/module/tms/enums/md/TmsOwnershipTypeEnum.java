package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 运力归属枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsOwnershipTypeEnum implements ArrayValuable<Integer> {

    SELF(1, "自有"),
    OUTSOURCE(2, "外协");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsOwnershipTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 运力归属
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
