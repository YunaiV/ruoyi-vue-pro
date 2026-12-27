package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 承运商类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCarrierTypeEnum implements ArrayValuable<Integer> {

    COMPANY(1, "企业承运商"),
    FLEET(2, "外协车队/个体");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCarrierTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 承运商类型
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
