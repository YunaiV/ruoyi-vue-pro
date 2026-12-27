package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 异常责任方类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsExceptionLiableTypeEnum implements ArrayValuable<Integer> {

    CUSTOMER(10, "货主"),
    CARRIER(20, "承运商"),
    DRIVER(30, "司机"),
    SELF(40, "我方/不可抗力");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsExceptionLiableTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 异常责任方类型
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
