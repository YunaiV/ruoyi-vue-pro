package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO DONE @AI：是不是 1 、2、/3 噢，更符合项目的风格噢；已改为 Integer
/**
 * 答卷设备类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyDeviceEnum implements ArrayValuable<Integer> {

    PC(1, "电脑"),
    MOBILE(2, "手机"),
    TABLET(3, "平板");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyDeviceEnum::getDevice).toArray(Integer[]::new);

    /**
     * 设备类型
     */
    private final Integer device;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
