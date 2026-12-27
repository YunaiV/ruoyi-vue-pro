package cn.iocoder.yudao.module.lms.enums.course;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * LMS 课程状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsCourseStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    PUBLISHED(1, "已发布"),
    OFFLINE(2, "已下架");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsCourseStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
