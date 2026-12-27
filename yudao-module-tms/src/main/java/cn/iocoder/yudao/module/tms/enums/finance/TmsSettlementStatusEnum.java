package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 结算状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsSettlementStatusEnum implements ArrayValuable<Integer> {

    NONE(0, "未结算"),
    PART(10, "部分结算"),
    ALL(20, "已结清");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsSettlementStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 结算状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
