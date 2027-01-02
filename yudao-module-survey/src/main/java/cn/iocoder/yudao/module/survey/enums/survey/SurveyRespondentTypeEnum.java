package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 填报对象类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyRespondentTypeEnum implements ArrayValuable<Integer> {

    INTERNAL(1, "内部员工"),
    EXTERNAL(2, "外部白名单"),
    WECHAT(3, "微信用户"); // 微信授权后自动登记，不属于白名单

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyRespondentTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 对象类型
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
