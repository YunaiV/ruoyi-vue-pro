package cn.iocoder.yudao.module.lms.enums.study;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 学分流水类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsCreditBizTypeEnum implements ArrayValuable<Integer> {

    COURSE(1, "课程完课"),
    MANUAL(2, "人工补录"),
    REVERSE(3, "冲正");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsCreditBizTypeEnum::getType).toArray(Integer[]::new);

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
