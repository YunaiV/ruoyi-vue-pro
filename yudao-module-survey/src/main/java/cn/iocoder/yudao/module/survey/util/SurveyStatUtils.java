package cn.iocoder.yudao.module.survey.util;

import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.SortedMap;

/**
 * 统计计算工具类；入参为「数值 → 人数」的频次表，没有样本时返回 null
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyStatUtils {

    /**
     * NPS 推荐者的最低分在分值跨度中的位置，单位：%
     */
    private static final int NPS_PROMOTER_PERCENT = 85;
    /**
     * NPS 贬损者的最高分在分值跨度中的位置，单位：%
     */
    private static final int NPS_DETRACTOR_PERCENT = 60;

    /**
     * 相除并四舍五入
     *
     * @param value 被除数，为空时返回 null
     * @param count 除数，为空或 0 时返回 null
     * @param scale 小数位数
     * @return 商，去掉尾零
     */
    public static BigDecimal divide(BigDecimal value, Long count, int scale) {
        if (value == null || count == null || count == 0) {
            return null;
        }
        return strip(value.divide(BigDecimal.valueOf(count), scale, RoundingMode.HALF_UP));
    }

    /**
     * 计算占比，0 至 1，保留 4 位小数
     *
     * @param count 部分
     * @param total 总数，为 0 时占比为 0
     * @return 占比
     */
    public static BigDecimal rate(long count, long total) {
        return total == 0 ? BigDecimal.ZERO : divide(BigDecimal.valueOf(count), total, 4);
    }

    /**
     * 频次表的总人数
     */
    public static long count(Map<BigDecimal, Long> frequencies) {
        return frequencies.values().stream().mapToLong(Long::longValue).sum();
    }

    /**
     * 频次表的数值合计
     */
    public static BigDecimal sum(Map<BigDecimal, Long> frequencies) {
        return frequencies.entrySet().stream()
                .map(entry -> entry.getKey().multiply(BigDecimal.valueOf(entry.getValue())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * 中位数；人数为偶数时取中间两个的平均
     */
    public static BigDecimal median(SortedMap<BigDecimal, Long> frequencies) {
        long count = count(frequencies);
        if (count == 0) {
            return null;
        }
        BigDecimal lower = valueAt(frequencies, (count + 1) / 2);
        BigDecimal upper = valueAt(frequencies, count / 2 + 1);
        return divide(lower.add(upper), 2L, 4);
    }

    /**
     * 获得升序排在第 position 位的数值，从 1 开始
     */
    private static BigDecimal valueAt(SortedMap<BigDecimal, Long> frequencies, long position) {
        long passed = 0;
        for (Map.Entry<BigDecimal, Long> entry : frequencies.entrySet()) {
            passed += entry.getValue();
            if (passed >= position) {
                return entry.getKey();
            }
        }
        return frequencies.lastKey();
    }

    /**
     * 总体标准差，保留 2 位小数
     */
    public static BigDecimal stdDev(Map<BigDecimal, Long> frequencies) {
        long count = count(frequencies);
        if (count == 0) {
            return null;
        }
        BigDecimal total = BigDecimal.valueOf(count);
        BigDecimal sum = sum(frequencies);
        BigDecimal squareSum = frequencies.entrySet().stream()
                .map(entry -> entry.getKey().pow(2).multiply(BigDecimal.valueOf(entry.getValue())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // 先通分再开方：n·Σx² - (Σx)² 全程精确，不会因均值取整出现负方差
        double numerator = squareSum.multiply(total).subtract(sum.pow(2)).doubleValue();
        return strip(BigDecimal.valueOf(Math.sqrt(numerator) / count).setScale(2, RoundingMode.HALF_UP));
    }

    /**
     * 获得 NPS 推荐者的最低分，如 0 至 10 分制为 9 分、0 至 5 分制为 5 分
     *
     * @param min 最小分值
     * @param max 最大分值
     * @return 推荐者的最低分，始终大于贬损者的最高分
     */
    public static int getPromoterMin(int min, int max) {
        int span = max - min;
        return span <= 1 ? max : min + (span * NPS_PROMOTER_PERCENT + 99) / 100; // 向上取整
    }

    /**
     * 获得 NPS 贬损者的最高分，如 0 至 10 分制为 6 分、0 至 5 分制为 3 分
     *
     * @param min 最小分值
     * @param max 最大分值
     * @return 贬损者的最高分
     */
    public static int getDetractorMax(int min, int max) {
        int span = max - min;
        return span <= 1 ? min : min + span * NPS_DETRACTOR_PERCENT / 100; // 向下取整
    }

    /**
     * 计算净推荐值，-100 至 100，保留 2 位小数
     *
     * @param promoters 推荐者人数
     * @param detractors 贬损者人数
     * @param total 总人数
     * @return 净推荐值；没有样本时返回 null
     */
    public static BigDecimal nps(long promoters, long detractors, long total) {
        return divide(BigDecimal.valueOf((promoters - detractors) * 100), total, 2);
    }

    /**
     * 去掉尾零；整数不使用科学计数法的负标度
     */
    private static BigDecimal strip(BigDecimal value) {
        BigDecimal stripped = value.signum() == 0 ? BigDecimal.ZERO : value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0, RoundingMode.UNNECESSARY) : stripped;
    }

}
