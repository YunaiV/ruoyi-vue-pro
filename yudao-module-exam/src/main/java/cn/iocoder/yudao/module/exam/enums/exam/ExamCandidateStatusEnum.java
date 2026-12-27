package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考生名单状态枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamCandidateStatusEnum implements ArrayValuable<Integer> {

    NORMAL(0, "正常"),
    REMOVED(1, "已移出");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamCandidateStatusEnum::getStatus)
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
