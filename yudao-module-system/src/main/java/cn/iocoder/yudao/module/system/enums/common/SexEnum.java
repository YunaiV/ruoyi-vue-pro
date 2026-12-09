package cn.iocoder.yudao.module.system.enums.common;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 性别的枚举值
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SexEnum implements ArrayValuable<Integer> {

    /** 男 */
    MALE(1),
    /** 女 */
    FEMALE(2),
    /** 未知 */
    UNKNOWN(0);

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SexEnum::getSex).toArray(Integer[]::new);

    /**
     * 性别
     */
    private final Integer sex;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
