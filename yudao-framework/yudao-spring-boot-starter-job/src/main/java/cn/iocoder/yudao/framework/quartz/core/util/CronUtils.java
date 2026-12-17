package cn.iocoder.yudao.framework.quartz.core.util;

import cn.hutool.core.date.LocalDateTimeUtil;
import org.quartz.CronExpression;

import java.text.ParseException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Quartz Cron 表达式的工具类
 *
 * @author 芋道源码
 */
public class CronUtils {

    /**
     * 校验 CRON 表达式是否有效
     *
     * @param cronExpression CRON 表达式
     * @return 是否有效
     */
    public static boolean isValid(String cronExpression) {
        return CronExpression.isValidExpression(cronExpression);
    }

    /**
     * 基于 CRON 表达式，获得下 n 个满足执行的时间
     *
     * @param cronExpression CRON 表达式
     * @param n 数量
     * @return 满足条件的执行时间
     */
    public static List<LocalDateTime> getNextTimes(String cronExpression, int n) {
        // 1. 获得 CronExpression 对象
        CronExpression cron = parse(cronExpression);
        // 2. 从当前开始计算，n 个满足条件的
        Date now = new Date();
        List<LocalDateTime> nextTimes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Date nextTime = cron.getNextValidTimeAfter(now);
            // 2.1 如果 nextTime 为 null，说明没有更多的有效时间，退出循环
            if (nextTime == null) {
                break;
            }
            nextTimes.add(LocalDateTimeUtil.of(nextTime));
            // 2.2 切换现在，为下一个触发时间；
            now = nextTime;
        }
        return nextTimes;
    }

    /**
     * 基于 CRON 表达式，获得指定时间之后的下一个满足执行的时间
     *
     * @param cronExpression CRON 表达式
     * @param afterTime 起点，不含
     * @return 下一个执行时间；表达式不合法或没有下一次时返回 null
     */
    public static LocalDateTime getNextTime(String cronExpression, LocalDateTime afterTime) {
        if (!isValid(cronExpression)) {
            return null;
        }
        Date nextTime = parse(cronExpression).getNextValidTimeAfter(
                Date.from(afterTime.atZone(ZoneId.systemDefault()).toInstant()));
        return nextTime != null ? LocalDateTimeUtil.of(nextTime) : null;
    }

    /**
     * 解析 CRON 表达式；不合法时抛出 {@link IllegalArgumentException}
     */
    private static CronExpression parse(String cronExpression) {
        try {
            return new CronExpression(cronExpression);
        } catch (ParseException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
    }

}
