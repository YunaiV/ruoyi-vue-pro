package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 费用方向枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsFeeDirectionEnum implements ArrayValuable<Integer> {

    RECEIVABLE(1, "应收"),
    PAYABLE(2, "应付");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsFeeDirectionEnum::getDirection)
            .toArray(Integer[]::new);

    /**
     * 费用方向
     */
    private final Integer direction;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
