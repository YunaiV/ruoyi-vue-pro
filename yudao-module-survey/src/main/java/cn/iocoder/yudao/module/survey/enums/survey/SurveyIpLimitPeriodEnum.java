package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷 IP 限次周期枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyIpLimitPeriodEnum implements ArrayValuable<Integer> {

    TOTAL(0, "总共"),
    MINUTE(1, "每分钟"),
    HOUR(2, "每小时"),
    DAY(3, "每天");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyIpLimitPeriodEnum::getPeriod).toArray(Integer[]::new);

    /**
     * 限次周期
     */
    private final Integer period;
    /**
     * 名字
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
