package cn.iocoder.yudao.module.exam.enums.practice;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 刷题模式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPracticeModeEnum implements ArrayValuable<Integer> {

    ORDER(1, "顺序练习"),
    RANDOM(2, "随机练习"),
    WRONG(3, "错题重练"),
    UNPRACTICED(4, "未练专项"),
    FAVORITE(5, "收藏专项"),
    RECITE(6, "背题模式"); // 只看题与答案，不作答，因此不会出现在刷题记录中

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPracticeModeEnum::getMode)
            .toArray(Integer[]::new);

    /**
     * 模式
     */
    private final Integer mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
