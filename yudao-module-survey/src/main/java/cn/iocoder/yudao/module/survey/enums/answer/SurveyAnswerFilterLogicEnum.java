package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答卷按题目筛选的条件关系枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerFilterLogicEnum implements ArrayValuable<String> {

    AND("and", "满足全部条件"),
    OR("or", "满足任一条件");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyAnswerFilterLogicEnum::getLogic).toArray(String[]::new);

    /**
     * 条件关系
     */
    private final String logic;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isOr(String logic) {
        return OR.getLogic().equals(logic);
    }

}
