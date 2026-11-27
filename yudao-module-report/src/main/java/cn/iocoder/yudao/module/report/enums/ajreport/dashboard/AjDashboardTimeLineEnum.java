package cn.iocoder.yudao.module.report.enums.ajreport.dashboard;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;

/**
 * AJ 大屏时间轴的颗粒度，取值与格式同 AJ-Report 的 setTimeLineFormat
 *
 * 颗粒度是前端图表属性（chartProperties）里字段的用途，随大屏保存，不能改
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDashboardTimeLineEnum {

    // 分钟：源没有，按上游建议（I64MNA）补充；展示格式带年月日，避免跨天、跨年时提前结束补全；
    // 数据行的时间常带秒，按分钟归桶匹配（见 AjDashboardServiceImpl#groupRowsByMinute）
    MINUTE("xAxis-minute", "yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm", ChronoUnit.MINUTES),
    HOUR("xAxis-hour", "yyyy-MM-dd HH", "MM-dd HH", ChronoUnit.HOURS),
    DAY("xAxis-day", "yyyy-MM-dd", "yyyy-MM-dd", ChronoUnit.DAYS),
    MONTH("xAxis-month", "yyyy-MM", "yyyy-MM", ChronoUnit.MONTHS),
    YEAR("xAxis-year", "yyyy", "yyyy", ChronoUnit.YEARS);

    /**
     * 颗粒度
     */
    private final String particle;
    /**
     * 数据里时间字段的格式：补全的时间点按它生成，并按它匹配数据行
     */
    private final String dataPattern;
    /**
     * 展示格式：补全到终点的判断按它比较（同源，按小时时不带年份）
     */
    private final String showPattern;
    /**
     * 补全的步长
     */
    private final ChronoUnit unit;

    public DateTimeFormatter getDataFormatter() {
        return DateTimeFormatter.ofPattern(dataPattern);
    }

    public DateTimeFormatter getShowFormatter() {
        return DateTimeFormatter.ofPattern(showPattern);
    }

    public static AjDashboardTimeLineEnum of(String particle) {
        return Arrays.stream(values()).filter(item -> item.particle.equals(particle)).findFirst().orElse(null);
    }

}
