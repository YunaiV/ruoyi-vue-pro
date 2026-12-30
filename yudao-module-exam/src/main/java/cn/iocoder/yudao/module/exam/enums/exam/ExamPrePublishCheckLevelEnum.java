package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考前体检的结果级别枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPrePublishCheckLevelEnum implements ArrayValuable<Integer> {

    PASS(1, "通过"),
    WARN(2, "提醒"), // 不阻断发布
    ERROR(3, "阻断"); // 处理后才能发布

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPrePublishCheckLevelEnum::getLevel)
            .toArray(Integer[]::new);

    /**
     * 级别
     */
    private final Integer level;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
