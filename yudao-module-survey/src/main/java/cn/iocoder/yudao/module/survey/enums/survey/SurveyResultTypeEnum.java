package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO DONE @AI：这种，我们是不是走 int 噢？；已改为 Integer
/**
 * 问卷提交结果页类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyResultTypeEnum implements ArrayValuable<Integer> {

    THANKS(0, "感谢语"),
    REDIRECT(1, "跳转链接"),
    VOTE(2, "投票结果"),
    EVALUATION(3, "测评结果");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyResultTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 结果页类型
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
