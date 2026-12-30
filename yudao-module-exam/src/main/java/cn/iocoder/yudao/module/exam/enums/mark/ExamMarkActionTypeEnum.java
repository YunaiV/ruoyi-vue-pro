package cn.iocoder.yudao.module.exam.enums.mark;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 阅卷流水类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamMarkActionTypeEnum implements ArrayValuable<Integer> {

    ADJUST(2, "人工调分"),
    CORRECT(3, "勘误批量重判"),
    RETURN_REMARK(4, "退回重阅");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamMarkActionTypeEnum::getType)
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
