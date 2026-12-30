package cn.iocoder.yudao.module.lms.enums.course;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 课程排序方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsCourseSortTypeEnum implements ArrayValuable<Integer> {

    DEFAULT(0, "默认排序"),
    HOT(1, "热门排序"),
    LATEST(2, "最新上线");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsCourseSortTypeEnum::getType).toArray(Integer[]::new);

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
