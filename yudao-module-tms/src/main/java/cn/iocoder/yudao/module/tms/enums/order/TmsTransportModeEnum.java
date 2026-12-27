package cn.iocoder.yudao.module.tms.enums.order;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 业务模式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsTransportModeEnum implements ArrayValuable<Integer> {

    FTL(1, "整车"),
    LTL(2, "零担"),
    BULK(3, "大宗分批");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsTransportModeEnum::getMode)
            .toArray(Integer[]::new);

    /**
     * 业务模式
     */
    private final Integer mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
