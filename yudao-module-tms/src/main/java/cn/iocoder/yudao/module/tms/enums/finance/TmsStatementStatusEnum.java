package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 对账单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsStatementStatusEnum implements ArrayValuable<Integer> {

    DRAFT(10, "草稿"),
    CONFIRMED(20, "已确认");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsStatementStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 对账单状态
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
