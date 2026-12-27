package cn.iocoder.yudao.module.tms.enums.transit;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 异常类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsExceptionTypeEnum implements ArrayValuable<Integer> {

    DETENTION(10, "压车"),
    DAMAGE(20, "货损"),
    SHORTAGE(30, "短少"),
    DELAY(40, "晚点"),
    TOTAL_LOSS(50, "全损"),
    REVERSE(90, "冲正");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsExceptionTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 异常类型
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

    /**
     * 获得异常类型的名称，不存在时返回空字符串
     *
     * @param type 异常类型
     * @return 名称
     */
    public static String getName(Integer type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .map(TmsExceptionTypeEnum::getName).findFirst().orElse("");
    }

}
