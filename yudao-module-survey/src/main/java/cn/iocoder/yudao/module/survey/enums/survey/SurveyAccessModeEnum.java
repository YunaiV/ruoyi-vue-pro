package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷访问模式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAccessModeEnum implements ArrayValuable<Integer> {

    PUBLIC(0, "公开"),
    PRIVATE(1, "内部员工"),
    PASSWORD(2, "密码访问"),
    WHITELIST(3, "外部白名单");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyAccessModeEnum::getMode).toArray(Integer[]::new);

    /**
     * 访问模式
     */
    private final Integer mode;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    /**
     * 是否能识别填写人；公开、密码访问不能识别
     */
    public static boolean isIdentified(Integer mode) {
        return ObjectUtils.equalsAny(mode, PRIVATE.mode, WHITELIST.mode);
    }

}
