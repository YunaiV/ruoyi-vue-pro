package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * TMS 货主确认状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCustomerConfirmStatusEnum implements ArrayValuable<Integer> {

    NOT_SENT(0, "未推送"),
    PENDING(10, "待确认"),
    CONFIRMED(20, "已确认"),
    DISPUTED(30, "有异议");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCustomerConfirmStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 货主可见的确认状态
     */
    public static final List<Integer> CUSTOMER_VISIBLE_STATUSES = Arrays.asList(
            PENDING.getStatus(), CONFIRMED.getStatus(), DISPUTED.getStatus());
    /**
     * 可以核销的确认状态
     */
    public static final List<Integer> SETTLEABLE_STATUSES = Arrays.asList(
            NOT_SENT.getStatus(), PENDING.getStatus(), CONFIRMED.getStatus());

    /**
     * 货主确认状态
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
