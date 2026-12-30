package cn.iocoder.yudao.module.exam.enums.question;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 试题难度枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamQuestionDifficultyEnum implements ArrayValuable<Integer> {

    EASY(1, "简单"),
    MEDIUM(2, "中等"),
    HARD(3, "困难");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamQuestionDifficultyEnum::getDifficulty)
            .toArray(Integer[]::new);

    /**
     * 难度
     */
    private final Integer difficulty;
    /**
     * 名称
     */
    private final String name;

    public static ExamQuestionDifficultyEnum valueOfDifficulty(Integer difficulty) {
        return ArrayUtil.firstMatch(difficultyEnum -> difficultyEnum.getDifficulty().equals(difficulty), values());
    }

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
