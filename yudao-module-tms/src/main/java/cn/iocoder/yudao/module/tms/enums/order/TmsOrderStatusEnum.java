package cn.iocoder.yudao.module.tms.enums.order;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * TMS 运输订单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsOrderStatusEnum implements ArrayValuable<Integer> {

    PENDING_ACCEPT(5, "待受理"),
    PENDING_DISPATCH(10, "待调度"),
    PART_DISPATCHED(20, "部分调度"),
    DISPATCHED(30, "已调度"),
    IN_TRANSIT(40, "运输中"),
    SIGNED(50, "已签收"),
    CANCELED(60, "已取消");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsOrderStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 可以修改、取消的订单状态
     */
    public static final List<Integer> EDITABLE_STATUSES = Arrays.asList(
            PENDING_ACCEPT.getStatus(), PENDING_DISPATCH.getStatus());
    /**
     * 可以派车的订单状态
     */
    public static final List<Integer> DISPATCHABLE_STATUSES = Arrays.asList(
            PENDING_DISPATCH.getStatus(), PART_DISPATCHED.getStatus());
    /**
     * 已受理、且未取消的订单状态
     */
    public static final List<Integer> ACCEPTED_STATUSES = Arrays.asList(
            PENDING_DISPATCH.getStatus(), PART_DISPATCHED.getStatus(), DISPATCHED.getStatus(), IN_TRANSIT.getStatus(),
            SIGNED.getStatus());
    /**
     * 未取消的订单状态
     */
    public static final List<Integer> ACTIVE_STATUSES = Arrays.asList(
            PENDING_ACCEPT.getStatus(), PENDING_DISPATCH.getStatus(), PART_DISPATCHED.getStatus(),
            DISPATCHED.getStatus(), IN_TRANSIT.getStatus(), SIGNED.getStatus());

    /**
     * 运输订单状态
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

    /**
     * 获得运输订单状态的名称，不存在时返回空字符串
     *
     * @param status 运输订单状态
     * @return 名称
     */
    public static String getName(Integer status) {
        return Arrays.stream(values()).filter(item -> item.getStatus().equals(status))
                .map(TmsOrderStatusEnum::getName).findFirst().orElse("");
    }

}
