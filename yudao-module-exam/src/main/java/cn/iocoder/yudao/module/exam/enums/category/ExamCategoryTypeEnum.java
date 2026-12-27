package cn.iocoder.yudao.module.exam.enums.category;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考试分类类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamCategoryTypeEnum implements ArrayValuable<Integer> {

    BANK(1, "题库分类"),
    PAPER(2, "试卷分类"),
    EXAM(3, "考试分类"),
    KNOWLEDGE(4, "知识点");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamCategoryTypeEnum::getType)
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
