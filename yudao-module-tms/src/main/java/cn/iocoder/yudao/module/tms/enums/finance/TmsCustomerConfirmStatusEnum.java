package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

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
    DISPUTED(30, "有异议"),
    PROXY_CONFIRMED(40, "财务代确认");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCustomerConfirmStatusEnum::getStatus)
            .toArray(Integer[]::new);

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
