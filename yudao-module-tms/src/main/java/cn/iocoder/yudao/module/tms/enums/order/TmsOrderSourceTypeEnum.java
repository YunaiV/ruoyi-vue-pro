package cn.iocoder.yudao.module.tms.enums.order;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 运输订单来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsOrderSourceTypeEnum implements ArrayValuable<Integer> {

    MANUAL(1, "手工"),
    IMPORT(2, "导入"),
    SHIPPER(3, "货主端"),
    EXTERNAL(4, "外部系统");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsOrderSourceTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 运输订单来源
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
