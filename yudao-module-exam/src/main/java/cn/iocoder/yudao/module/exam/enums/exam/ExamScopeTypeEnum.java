package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 参考范围类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamScopeTypeEnum implements ArrayValuable<Integer> {

    ALL(1, "全员"),
    DEPT(2, "指定部门"),
    USER(3, "指定人员");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamScopeTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 类型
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
