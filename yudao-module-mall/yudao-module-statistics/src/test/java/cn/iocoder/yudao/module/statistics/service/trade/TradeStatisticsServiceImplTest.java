package cn.iocoder.yudao.module.statistics.service.trade;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.statistics.dal.dataobject.trade.TradeStatisticsDO;
import cn.iocoder.yudao.module.statistics.dal.mysql.trade.TradeStatisticsMapper;
import cn.iocoder.yudao.module.statistics.service.pay.PayWalletStatisticsService;
import cn.iocoder.yudao.module.statistics.service.trade.bo.AfterSaleSummaryRespBO;
import cn.iocoder.yudao.module.statistics.service.trade.bo.TradeOrderSummaryRespBO;
import cn.iocoder.yudao.module.statistics.service.trade.bo.WalletSummaryRespBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link TradeStatisticsServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class TradeStatisticsServiceImplTest extends BaseMockitoUnitTest {

    private static final String EXISTS_SUFFIX = " 数据已存在，如果需要重新统计，请先删除对应的数据";

    @InjectMocks
    private TradeStatisticsServiceImpl tradeStatisticsService;

    @Mock
    private TradeStatisticsMapper tradeStatisticsMapper;
    @Mock
    private TradeOrderStatisticsService tradeOrderStatisticsService;
    @Mock
    private AfterSaleStatisticsService afterSaleStatisticsService;
    @Mock
    private BrokerageStatisticsService brokerageStatisticsService;
    @Mock
    private PayWalletStatisticsService payWalletStatisticsService;

    @Test
    public void testStatisticsTrade_exists() {
        // mock 方法（当日已有统计）
        when(tradeStatisticsMapper.selectByTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new TradeStatisticsDO().setId(1L));

        // 调用（前后各取一次日期，避免执行时跨零点误判）
        LocalDate todayBefore = LocalDate.now();
        String result = tradeStatisticsService.statisticsTrade(1);
        LocalDate todayAfter = LocalDate.now();
        // 断言：检查昨日整天
        ArgumentCaptor<LocalDateTime> beginCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(tradeStatisticsMapper).selectByTimeBetween(beginCaptor.capture(), endCaptor.capture());
        LocalDateTime beginTime = beginCaptor.getValue();
        assertDayRange(beginTime, endCaptor.getValue());
        assertDaysAgo(beginTime.toLocalDate(), todayBefore, todayAfter, 1);
        // 断言：跳过统计，不查数据源、不入库
        assertEquals(beginTime.toLocalDate() + EXISTS_SUFFIX, result);
        verifyNoInteractions(tradeOrderStatisticsService, afterSaleStatisticsService,
                brokerageStatisticsService, payWalletStatisticsService);
        verify(tradeStatisticsMapper, never()).insert(any(TradeStatisticsDO.class));
    }

    @Test
    public void testStatisticsTrade_success() {
        // mock 方法（当日未统计）
        when(tradeStatisticsMapper.selectByTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(null);
        // mock 方法（各数据源的汇总）
        when(tradeOrderStatisticsService.getOrderSummary(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new TradeOrderSummaryRespBO().setOrderCreateCount(10).setOrderPayCount(8).setOrderPayPrice(8800));
        when(afterSaleStatisticsService.getAfterSaleSummary(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new AfterSaleSummaryRespBO().setAfterSaleCount(2).setAfterSaleRefundPrice(1200));
        when(brokerageStatisticsService.getBrokerageSettlementPriceSummary(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(300);
        when(payWalletStatisticsService.getWalletSummary(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new WalletSummaryRespBO().setWalletPayPrice(500).setRechargePayCount(3).setRechargePayPrice(3000)
                        .setRechargeRefundCount(1).setRechargeRefundPrice(1000));

        // 调用（前后各取一次日期，避免执行时跨零点误判）
        LocalDate todayBefore = LocalDate.now();
        String result = tradeStatisticsService.statisticsTrade(1);
        LocalDate todayAfter = LocalDate.now();
        // 断言：检查昨日整天，各数据源按同一范围取数
        ArgumentCaptor<LocalDateTime> beginCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(tradeStatisticsMapper).selectByTimeBetween(beginCaptor.capture(), endCaptor.capture());
        LocalDateTime beginTime = beginCaptor.getValue();
        LocalDateTime endTime = endCaptor.getValue();
        assertDayRange(beginTime, endTime);
        assertDaysAgo(beginTime.toLocalDate(), todayBefore, todayAfter, 1);
        verify(tradeOrderStatisticsService).getOrderSummary(beginTime, endTime);
        verify(afterSaleStatisticsService).getAfterSaleSummary(beginTime, endTime);
        verify(brokerageStatisticsService).getBrokerageSettlementPriceSummary(beginTime, endTime);
        verify(payWalletStatisticsService).getWalletSummary(beginTime, endTime);
        // 断言：汇总结果入库，统计日期是昨日
        ArgumentCaptor<TradeStatisticsDO> entityCaptor = ArgumentCaptor.forClass(TradeStatisticsDO.class);
        verify(tradeStatisticsMapper).insert(entityCaptor.capture());
        TradeStatisticsDO entity = entityCaptor.getValue();
        assertDaysAgo(entity.getTime().toLocalDate(), todayBefore, todayAfter, 1);
        assertEquals(beginTime.toLocalDate(), entity.getTime().toLocalDate());
        assertEquals(10, entity.getOrderCreateCount());
        assertEquals(8, entity.getOrderPayCount());
        assertEquals(8800, entity.getOrderPayPrice());
        assertEquals(2, entity.getAfterSaleCount());
        assertEquals(1200, entity.getAfterSaleRefundPrice());
        assertEquals(300, entity.getBrokerageSettlementPrice());
        assertEquals(500, entity.getWalletPayPrice());
        assertEquals(3, entity.getRechargePayCount());
        assertEquals(3000, entity.getRechargePayPrice());
        assertEquals(1, entity.getRechargeRefundCount());
        assertEquals(1000, entity.getRechargeRefundPrice());
        // 断言：返回的不是已存在提示
        assertFalse(result.contains(EXISTS_SUFFIX));
    }

    @Test
    public void testStatisticsTrade_multipleDays() {
        // mock 方法（昨日未统计，前日、大前日已统计）
        when(tradeStatisticsMapper.selectByTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(null, new TradeStatisticsDO().setId(1L), new TradeStatisticsDO().setId(2L));

        // 调用（前后各取一次日期，避免执行时跨零点误判）
        LocalDate todayBefore = LocalDate.now();
        String result = tradeStatisticsService.statisticsTrade(3);
        LocalDate todayAfter = LocalDate.now();
        // 断言：从昨日起逐日回溯 3 天，不统计今日
        ArgumentCaptor<LocalDateTime> beginCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(tradeStatisticsMapper, times(3)).selectByTimeBetween(beginCaptor.capture(), endCaptor.capture());
        List<LocalDateTime> beginTimes = beginCaptor.getAllValues();
        List<LocalDateTime> endTimes = endCaptor.getAllValues();
        for (int i = 0; i < 3; i++) {
            assertDayRange(beginTimes.get(i), endTimes.get(i));
            assertDaysAgo(beginTimes.get(i).toLocalDate(), todayBefore, todayAfter, i + 1);
            assertEquals(beginTimes.get(0).minusDays(i), beginTimes.get(i));
        }
        // 断言：只统计并入库昨日
        LocalDateTime yesterdayBegin = beginTimes.get(0);
        LocalDateTime yesterdayEnd = endTimes.get(0);
        verify(tradeOrderStatisticsService).getOrderSummary(yesterdayBegin, yesterdayEnd);
        verify(afterSaleStatisticsService).getAfterSaleSummary(yesterdayBegin, yesterdayEnd);
        verify(brokerageStatisticsService).getBrokerageSettlementPriceSummary(yesterdayBegin, yesterdayEnd);
        verify(payWalletStatisticsService).getWalletSummary(yesterdayBegin, yesterdayEnd);
        verifyNoMoreInteractions(tradeOrderStatisticsService, afterSaleStatisticsService,
                brokerageStatisticsService, payWalletStatisticsService);
        ArgumentCaptor<TradeStatisticsDO> entityCaptor = ArgumentCaptor.forClass(TradeStatisticsDO.class);
        verify(tradeStatisticsMapper).insert(entityCaptor.capture());
        assertDaysAgo(entityCaptor.getValue().getTime().toLocalDate(), todayBefore, todayAfter, 1);
        // 断言：前日、大前日各一条已存在提示，按文本排序后大前日在前，以换行分隔
        String dayBeforeExists = beginTimes.get(1).toLocalDate() + EXISTS_SUFFIX;
        String threeDaysAgoExists = beginTimes.get(2).toLocalDate() + EXISTS_SUFFIX;
        assertEquals(2, result.split(EXISTS_SUFFIX, -1).length - 1);
        assertTrue(result.contains(threeDaysAgoExists + "\n"));
        assertTrue(result.indexOf(threeDaysAgoExists) < result.indexOf(dayBeforeExists));
    }

    /**
     * 断言统计时间范围是 beginTime 所在的整个自然日
     */
    private static void assertDayRange(LocalDateTime beginTime, LocalDateTime endTime) {
        assertEquals(beginTime.toLocalDate().atStartOfDay(), beginTime);
        assertEquals(beginTime.toLocalDate().atTime(LocalTime.MAX), endTime);
    }

    /**
     * 断言 actual 是调用时的 daysAgo 天前；调用前后各取一次今日，兼容执行时跨零点
     */
    private static void assertDaysAgo(LocalDate actual, LocalDate todayBefore, LocalDate todayAfter, int daysAgo) {
        assertFalse(actual.isBefore(todayBefore.minusDays(daysAgo)), "统计日期早于预期：" + actual);
        assertFalse(actual.isAfter(todayAfter.minusDays(daysAgo)), "统计日期晚于预期：" + actual);
    }

}
