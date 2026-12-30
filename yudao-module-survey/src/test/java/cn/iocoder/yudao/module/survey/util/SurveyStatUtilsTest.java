package cn.iocoder.yudao.module.survey.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.SortedMap;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyStatUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyStatUtilsTest {

    @Test
    public void testMedian() {
        // 调用，并断言：没有样本
        assertNull(SurveyStatUtils.median(new TreeMap<>()));

        // 调用，并断言：奇数个取中间，偶数个取中间两个的平均
        assertEquals(new BigDecimal("3"), SurveyStatUtils.median(frequencies(1, 1, 3, 1, 9, 1)));
        assertEquals(new BigDecimal("3.5"), SurveyStatUtils.median(frequencies(3, 2, 4, 2)));
        assertEquals(new BigDecimal("4"), SurveyStatUtils.median(frequencies(3, 1, 4, 5)));
    }

    @Test
    public void testStdDev() {
        // 调用，并断言：2、4、4、4、5、5、7、9 的总体标准差为 2
        assertEquals(new BigDecimal("2"), SurveyStatUtils.stdDev(frequencies(2, 1, 4, 3, 5, 2, 7, 1, 9, 1)));
        assertEquals(BigDecimal.ZERO, SurveyStatUtils.stdDev(frequencies(5, 3)));
        assertNull(SurveyStatUtils.stdDev(new TreeMap<>()));
    }

    @Test
    public void testNps() {
        // 调用，并断言
        assertEquals(new BigDecimal("33.33"), SurveyStatUtils.nps(2, 1, 3));
        assertEquals(new BigDecimal("-100"), SurveyStatUtils.nps(0, 3, 3));
        assertNull(SurveyStatUtils.nps(0, 0, 0));
    }

    @Test
    public void testGetNpsBoundary() {
        // 准备参数：最小分值、最大分值、推荐者最低分、贬损者最高分
        int[][] cases = {{0, 10, 9, 6}, {0, 5, 5, 3}, {1, 5, 5, 3}, {1, 10, 9, 6}, {4, 5, 5, 4}, {5, 5, 5, 5}};

        // 调用，并断言
        for (int[] item : cases) {
            String name = item[0] + "~" + item[1];
            assertEquals(item[2], SurveyStatUtils.getPromoterMin(item[0], item[1]), name);
            assertEquals(item[3], SurveyStatUtils.getDetractorMax(item[0], item[1]), name);
        }

        // 调用，并断言：任意合法范围内，推荐者与贬损者都不重叠
        for (int min = 0; min < 10; min++) {
            for (int max = min + 1; max <= 10; max++) {
                assertTrue(SurveyStatUtils.getPromoterMin(min, max) > SurveyStatUtils.getDetractorMax(min, max));
                assertTrue(SurveyStatUtils.getPromoterMin(min, max) <= max);
            }
        }
    }

    @Test
    public void testRate() {
        // 调用，并断言
        assertEquals(new BigDecimal("0.3333"), SurveyStatUtils.rate(1, 3));
        assertEquals(BigDecimal.ZERO, SurveyStatUtils.rate(0, 0));
    }

    /**
     * 构造频次表
     *
     * @param values 数值、人数交替
     */
    private static SortedMap<BigDecimal, Long> frequencies(int... values) {
        SortedMap<BigDecimal, Long> result = new TreeMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put(BigDecimal.valueOf(values[i]), (long) values[i + 1]);
        }
        return result;
    }

}
