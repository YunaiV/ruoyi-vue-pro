package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 填报对象来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyRespondentSourceEnum implements ArrayValuable<Integer> {

    ASSIGNED(1, "管理员指定"),
    AUTO(2, "自动登记");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyRespondentSourceEnum::getSource).toArray(Integer[]::new);

    /**
     * 来源
     */
    private final Integer source;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
