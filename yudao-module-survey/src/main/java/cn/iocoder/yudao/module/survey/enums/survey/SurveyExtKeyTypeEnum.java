package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 外部凭证类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyExtKeyTypeEnum implements ArrayValuable<Integer> {

    MOBILE(1, "手机号"),
    JOB_NUMBER(2, "工号"),
    CODE(3, "凭证码");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyExtKeyTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 凭证类型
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
