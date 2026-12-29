package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * 考试生命周期状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamExaminationStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    PUBLISHED(1, "已发布"),
    ARCHIVED(2, "已归档");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamExaminationStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 已发布过的状态：已发布、已归档；用于下拉选择时回显已归档的考试，以及归档后仍可查看成绩排名
     */
    public static final List<Integer> RELEASED_STATUSES = Arrays.asList(PUBLISHED.getStatus(), ARCHIVED.getStatus());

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
