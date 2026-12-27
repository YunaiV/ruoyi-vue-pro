package cn.iocoder.yudao.module.tms.enums.dispatch;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * TMS 成本分摊规则枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum TmsCostAllocateRuleEnum implements ArrayValuable<Integer> {

    WEIGHT(1, "按重量"),
    VOLUME(2, "按体积"),
    COUNT(3, "按件数"),
    AVERAGE(4, "均摊");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(TmsCostAllocateRuleEnum::getRule)
            .toArray(Integer[]::new);

    /**
     * 成本分摊规则
     */
    private final Integer rule;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
