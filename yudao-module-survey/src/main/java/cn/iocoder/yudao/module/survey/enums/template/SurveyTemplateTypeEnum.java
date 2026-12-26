package cn.iocoder.yudao.module.survey.enums.template;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷模板类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyTemplateTypeEnum implements ArrayValuable<Integer> {

    SURVEY(1, "问卷模板"),
    THEME(2, "主题皮肤"),
    QUESTION(3, "常用题组");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyTemplateTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
