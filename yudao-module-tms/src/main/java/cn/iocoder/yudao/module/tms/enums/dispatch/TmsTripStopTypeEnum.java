package cn.iocoder.yudao.module.tms.enums.dispatch;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 经停站类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsTripStopTypeEnum implements ArrayValuable<Integer> {

    LOAD(1, "装货"),
    UNLOAD(2, "卸货");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsTripStopTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 经停站类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
