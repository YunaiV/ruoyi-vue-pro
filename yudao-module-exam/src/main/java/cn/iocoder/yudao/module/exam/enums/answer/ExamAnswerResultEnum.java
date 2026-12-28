package cn.iocoder.yudao.module.exam.enums.answer;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 判分结果枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamAnswerResultEnum implements ArrayValuable<Integer> {

    NONE(0, "未判"),
    RIGHT(1, "正确"),
    PARTIAL(2, "部分正确"),
    WRONG(3, "错误");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamAnswerResultEnum::getResult)
            .toArray(Integer[]::new);

    /**
     * 结果
     */
    private final Integer result;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    /**
     * 判断是否需要加入错题本：答错、部分正确
     */
    public static boolean isWrong(Integer result) {
        return ObjUtil.equal(result, WRONG.getResult()) || ObjUtil.equal(result, PARTIAL.getResult());
    }

}
