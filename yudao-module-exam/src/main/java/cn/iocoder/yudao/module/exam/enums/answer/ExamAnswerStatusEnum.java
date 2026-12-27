package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamAnswerStatusEnum implements ArrayValuable<Integer> {

    ANSWERING(1, "答题中"),
    JUDGING(2, "判分中"),
    MARKING(3, "待阅卷"),
    FINISHED(4, "已完成"),
    INVALID(5, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamAnswerStatusEnum::getStatus)
            .toArray(Integer[]::new);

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
