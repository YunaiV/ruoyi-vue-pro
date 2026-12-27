package cn.iocoder.yudao.module.lms.enums.plan;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 培训计划人群范围枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsPlanScopeTypeEnum implements ArrayValuable<Integer> {

    ALL(0, "不限"),
    DEPT(1, "部门"),
    POST(2, "岗位"),
    USER(3, "指定人员");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsPlanScopeTypeEnum::getType).toArray(Integer[]::new);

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
