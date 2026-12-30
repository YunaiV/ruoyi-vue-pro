package cn.iocoder.yudao.module.exam.enums.favorite;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 收藏的业务类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamFavoriteBizTypeEnum implements ArrayValuable<Integer> {

    EXAM(1, "考试"),
    BANK(2, "题库");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamFavoriteBizTypeEnum::getType)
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
