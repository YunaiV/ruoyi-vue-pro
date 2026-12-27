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

        // 调用，并断言：分界
        assertTrue(SurveyStatUtils.isPromoter(BigDecimal.valueOf(9)));
        assertFalse(SurveyStatUtils.isPromoter(BigDecimal.valueOf(8)));
        assertTrue(SurveyStatUtils.isDetractor(BigDecimal.valueOf(6)));
        assertFalse(SurveyStatUtils.isDetractor(BigDecimal.valueOf(7)));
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
