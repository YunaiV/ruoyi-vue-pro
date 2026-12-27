package cn.iocoder.yudao.module.tms.enums.md;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 证照状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCertStateEnum implements ArrayValuable<Integer> {

    NORMAL(0, "正常"),
    EXPIRING(10, "临期"),
    EXPIRED(20, "已过期"),
    MISSING(30, "未录入"),
    NOT_EFFECTIVE(40, "未生效");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCertStateEnum::getState)
            .toArray(Integer[]::new);

    /**
     * 证照状态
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
