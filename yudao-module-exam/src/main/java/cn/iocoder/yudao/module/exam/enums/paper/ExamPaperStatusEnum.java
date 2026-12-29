package cn.iocoder.yudao.module.exam.enums.paper;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * 试卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPaperStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    PUBLISHED(1, "已发布"),
    DISABLED(2, "已停用");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPaperStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 已发布过的状态：已发布、已停用；用于下拉选择时回显已停用的试卷
     */
    public static final List<Integer> RELEASED_STATUSES = List.of(PUBLISHED.getStatus(), DISABLED.getStatus());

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
