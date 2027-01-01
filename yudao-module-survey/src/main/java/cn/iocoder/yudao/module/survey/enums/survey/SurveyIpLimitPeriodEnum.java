package cn.iocoder.yudao.module.survey.enums.survey;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Duration;
import java.time.Period;
import java.time.temporal.TemporalAmount;
import java.util.Arrays;

/**
 * 问卷 IP、设备、微信号限次周期枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyIpLimitPeriodEnum implements ArrayValuable<Integer> {

    TOTAL(0, "总共", null),
    MINUTE(1, "每分钟", Duration.ofMinutes(1)),
    HOUR(2, "每小时", Duration.ofHours(1)),
    DAY(3, "每天", Period.ofDays(1)),
    WEEK(4, "每周", Period.ofWeeks(1)),
    MONTH(5, "每月", Period.ofMonths(1)),
    QUARTER(6, "每季", Period.ofMonths(3)),
    YEAR(7, "每年", Period.ofYears(1));

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SurveyIpLimitPeriodEnum::getPeriod).toArray(Integer[]::new);

    /**
     * 限次周期
     */
    private final Integer period;
    /**
     * 名字
     */
    private final String name;
    /**
     * 周期长度；NULL 表示不限周期
     */
    private final TemporalAmount amount;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static SurveyIpLimitPeriodEnum of(Integer period) {
        return ArrayUtil.firstMatch(item -> item.getPeriod().equals(period), values());
    }

}
