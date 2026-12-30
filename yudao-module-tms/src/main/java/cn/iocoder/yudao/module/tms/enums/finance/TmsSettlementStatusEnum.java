package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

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
     * 未结清的结算状态
     */
    public static final List<Integer> UNSETTLED_STATUSES = Arrays.asList(NONE.getStatus(), PART.getStatus());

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
