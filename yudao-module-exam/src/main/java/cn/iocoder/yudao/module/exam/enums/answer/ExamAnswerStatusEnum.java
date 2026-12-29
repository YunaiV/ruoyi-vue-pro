package cn.iocoder.yudao.module.exam.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * 答卷状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamAnswerStatusEnum implements ArrayValuable<Integer> {

    ANSWERING(1, "答题中"),
    MARKING(3, "待阅卷"),
    FINISHED(4, "已完成"),
    INVALID(5, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamAnswerStatusEnum::getStatus)
            .toArray(Integer[]::new);

    /**
     * 勘误时需要重新判分的状态
     *
     * 包含答题中：与勘误并发交卷的答卷，在锁定后可能已出分，需要重新判分
     */
    public static final List<Integer> CORRECT_STATUSES = Arrays.asList(ANSWERING.getStatus(),
            MARKING.getStatus(), FINISHED.getStatus());

    /**
     * 已交卷的状态：待阅卷、已完成
     */
    public static final List<Integer> SUBMITTED_STATUSES = Arrays.asList(MARKING.getStatus(), FINISHED.getStatus());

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
