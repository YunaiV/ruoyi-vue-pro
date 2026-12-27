package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 异常状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsExceptionStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待处理"),
    ADJUDICATED(10, "已定责"),
    CLOSED(20, "已关闭");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsExceptionStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 异常状态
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
