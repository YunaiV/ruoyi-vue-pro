package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 亏吨处理方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsReceiptLossHandleEnum implements ArrayValuable<Integer> {

    EXCEPTION(1, "转短少异常"),
    EXEMPT(2, "免扣");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsReceiptLossHandleEnum::getHandle)
            .toArray(Integer[]::new);

    /**
     * 亏吨处理方式
     */
    private final Integer handle;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
