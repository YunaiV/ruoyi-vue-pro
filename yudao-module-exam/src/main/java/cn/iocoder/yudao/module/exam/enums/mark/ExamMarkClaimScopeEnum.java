package cn.iocoder.yudao.module.exam.enums.mark;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 领卷范围枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamMarkClaimScopeEnum implements ArrayValuable<Integer> {

    MINE(1, "我领取的"),
    UNCLAIMED(2, "未领取");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamMarkClaimScopeEnum::getScope)
            .toArray(Integer[]::new);

    /**
     * 范围
     */
    private final Integer scope;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
