package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答卷阅卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamAnswerMarkStatusEnum implements ArrayValuable<Integer> {

    NONE(0, "无需人工"),
    PENDING(1, "待阅卷"),
    FINISHED(2, "已完成");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamAnswerMarkStatusEnum::getStatus)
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
