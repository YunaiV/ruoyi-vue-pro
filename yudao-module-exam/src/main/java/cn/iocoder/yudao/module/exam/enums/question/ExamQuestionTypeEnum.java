package cn.iocoder.yudao.module.exam.enums.question;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 试题题型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamQuestionTypeEnum implements ArrayValuable<Integer> {

    SINGLE(1, "单选题"),
    MULTIPLE(2, "多选题"),
    JUDGE(3, "判断题"),
    BLANK(4, "填空题"),
    ESSAY(5, "简答题");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamQuestionTypeEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 题型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    public static ExamQuestionTypeEnum valueOfType(Integer type) {
        return ArrayUtil.firstMatch(typeEnum -> typeEnum.getType().equals(type), values());
    }

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
