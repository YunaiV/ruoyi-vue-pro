package cn.iocoder.yudao.framework.common.util.number;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link MoneyUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class MoneyUtilsTest {

    @Test
    public void testFenToYuanStr_long() {
        // 调用，并断言：补足两位小数，支持负数和超出 int 范围的金额
        assertEquals("0.00", MoneyUtils.fenToYuanStr(0L));
        assertEquals("0.01", MoneyUtils.fenToYuanStr(1L));
        assertEquals("-0.05", MoneyUtils.fenToYuanStr(-5L));
        assertEquals("92233720368547758.07", MoneyUtils.fenToYuanStr(Long.MAX_VALUE));
        // 断言：与 int 重载的结果一致
        assertEquals(MoneyUtils.fenToYuanStr(12345), MoneyUtils.fenToYuanStr(12345L));
    }

    @Test
    public void testCalculatePriceFen() {
        // 调用，并断言：四舍五入到分
        assertEquals(30000L, MoneyUtils.calculatePriceFen(new BigDecimal("3"), 10000L));
        assertEquals(1L, MoneyUtils.calculatePriceFen(new BigDecimal("0.5"), 1L));
        assertEquals(0L, MoneyUtils.calculatePriceFen(new BigDecimal("0.499"), 1L));

        // 调用，并断言异常：超出 long 范围时不静默溢出
        assertThrows(ArithmeticException.class,
                () -> MoneyUtils.calculatePriceFen(new BigDecimal("2"), Long.MAX_VALUE));
    }

}
