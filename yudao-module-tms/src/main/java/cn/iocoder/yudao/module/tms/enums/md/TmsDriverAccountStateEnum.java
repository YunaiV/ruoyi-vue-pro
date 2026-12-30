package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 司机账号状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsDriverAccountStateEnum implements ArrayValuable<Integer> {

    UNBOUND(0, "未开通"),
    ENABLED(1, "已开通"),
    DISABLED(2, "已停用");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsDriverAccountStateEnum::getState)
            .toArray(Integer[]::new);

    /**
     * 司机账号状态
     */
    private final Integer state;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
