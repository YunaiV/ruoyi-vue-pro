package cn.iocoder.yudao.module.survey.enums.survey;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷随机编号题的编号规则枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyRandomNumberRuleEnum implements ArrayValuable<String> {

    DATE_RANDOM("date_random", "日期 + 随机数字"),
    RANDOM_DIGITS("random_digits", "随机数字"),
    RANDOM_ALNUM("random_alnum", "随机大写字母与数字");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyRandomNumberRuleEnum::getType).toArray(String[]::new);

    /**
     * 规则类型
     */
    private final String type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveyRandomNumberRuleEnum of(String type) {
        return ArrayUtil.firstMatch(item -> item.getType().equals(type), values());
    }

}
