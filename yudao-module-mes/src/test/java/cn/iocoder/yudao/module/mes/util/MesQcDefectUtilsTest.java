package cn.iocoder.yudao.module.mes.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link MesQcDefectUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesQcDefectUtilsTest {

    @Test
    public void testCalculateDefectRate_invalidCheckQuantity() {
        // 检测数量为空、0、负数时缺陷率为 0
        assertSame(BigDecimal.ZERO, MesQcDefectUtils.calculateDefectRate(3, null));
        assertSame(BigDecimal.ZERO, MesQcDefectUtils.calculateDefectRate(3, BigDecimal.ZERO));
        assertSame(BigDecimal.ZERO, MesQcDefectUtils.calculateDefectRate(3, new BigDecimal("0.00")));
        assertSame(BigDecimal.ZERO, MesQcDefectUtils.calculateDefectRate(3, new BigDecimal("-1")));
    }

    @Test
    public void testCalculateDefectRate() {
        // 缺陷数量 × 100 ÷ 检测数量，保留 2 位小数，四舍五入
        assertEquals(new BigDecimal("33.33"), MesQcDefectUtils.calculateDefectRate(1, new BigDecimal("3")));
        assertEquals(new BigDecimal("66.67"), MesQcDefectUtils.calculateDefectRate(2, new BigDecimal("3")));
        assertEquals(new BigDecimal("0.13"), MesQcDefectUtils.calculateDefectRate(1, new BigDecimal("800")));
        assertEquals(new BigDecimal("12.50"), MesQcDefectUtils.calculateDefectRate(1, new BigDecimal("8")));
        assertEquals(new BigDecimal("0.00"), MesQcDefectUtils.calculateDefectRate(0, new BigDecimal("10")));
        // 小数检测数量
        assertEquals(new BigDecimal("40.00"), MesQcDefectUtils.calculateDefectRate(1, new BigDecimal("2.5")));
    }

}
