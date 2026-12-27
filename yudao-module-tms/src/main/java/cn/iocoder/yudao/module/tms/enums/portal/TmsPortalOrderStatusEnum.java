package cn.iocoder.yudao.module.tms.enums.portal;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 货主端订单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsPortalOrderStatusEnum implements ArrayValuable<Integer> {

    PENDING_ACCEPT(1, "待受理"),
    ACCEPTED(2, "已受理"),
    LOADED(3, "已配载"),
    IN_TRANSIT(4, "运输中"),
    SIGNED(5, "已签收"),
    CANCELED(6, "已取消");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsPortalOrderStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 货主端订单状态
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
