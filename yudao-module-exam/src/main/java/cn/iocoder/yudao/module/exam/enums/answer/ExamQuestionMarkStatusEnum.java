package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答卷题目阅卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamQuestionMarkStatusEnum implements ArrayValuable<Integer> {

    AUTO(0, "自动完成"),
    PENDING(1, "待人工"),
    MANUAL(2, "已人工");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamQuestionMarkStatusEnum::getStatus)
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
