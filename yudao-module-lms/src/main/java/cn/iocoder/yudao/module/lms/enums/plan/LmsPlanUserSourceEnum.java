package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 培训计划学员来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsPlanUserSourceEnum implements ArrayValuable<Integer> {

    ASSIGN(1, "指派"),
    SELF(2, "自主报名"),
    AUTO(3, "自动补入");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsPlanUserSourceEnum::getSource).toArray(Integer[]::new);

    /**
     * 来源
     */
    private final Integer source;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
