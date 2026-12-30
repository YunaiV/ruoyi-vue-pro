package cn.iocoder.yudao.module.tms.enums.finance;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * TMS 费用类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsFeeTypeEnum implements ArrayValuable<Integer> {

    FREIGHT(10, "运费"),
    PREPAY(20, "预付款"),
    EMPTY_RUN(30, "放空费"),
    DETENTION(40, "压车费"),
    CANCEL(50, "取消费"),
    EXCEPTION(60, "异常理赔"),
    OTHER(90, "其他");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsFeeTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 不受回单核收限制的费用类型
     */
    public static final List<Integer> RECEIPT_FREE_TYPES = Arrays.asList(
            PREPAY.getType(), EMPTY_RUN.getType(), CANCEL.getType(), EXCEPTION.getType());

    /**
     * 费用类型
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
     * 获得费用类型的名称，不存在时返回空字符串
     *
     * @param type 费用类型
     * @return 名称
     */
    public static String getName(Integer type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .map(TmsFeeTypeEnum::getName).findFirst().orElse("");
    }

}
