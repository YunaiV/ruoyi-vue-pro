package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 纸质回单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsReceiptPaperStatusEnum implements ArrayValuable<Integer> {

    NONE(0, "无需纸质"),
    PENDING_SEND(10, "待寄出"),
    SENT(20, "已寄出"),
    RECEIVED(30, "已签收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsReceiptPaperStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 纸质回单状态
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
