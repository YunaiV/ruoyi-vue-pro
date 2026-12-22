package cn.iocoder.yudao.module.statistics.service.product;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.statistics.dal.dataobject.product.ProductStatisticsDO;
import cn.iocoder.yudao.module.statistics.dal.mysql.product.ProductStatisticsMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link ProductStatisticsServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ProductStatisticsServiceImplTest extends BaseMockitoUnitTest {

    private static final String EXISTS_SUFFIX = " 数据已存在，如果需要重新统计，请先删除对应的数据";

    @InjectMocks
    private ProductStatisticsServiceImpl productStatisticsService;

    @Mock
    private ProductStatisticsMapper productStatisticsMapper;

    @Captor
    private ArgumentCaptor<IPage<ProductStatisticsDO>> pageCaptor;
    @Captor
    private ArgumentCaptor<Collection<ProductStatisticsDO>> recordsCaptor;

    @Test
    public void testStatisticsProduct_exists() {
        // mock 方法（当日已有统计）
        when(productStatisticsMapper.selectCountByTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(1L);

        // 调用（前后各取一次日期，避免执行时跨零点误判）
        LocalDate todayBefore = LocalDate.now();
        String result = productStatisticsService.statisticsProduct(1);
        LocalDate todayAfter = LocalDate.now();
        // 断言：检查昨日整天
        ArgumentCaptor<LocalDateTime> beginCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(productStatisticsMapper).selectCountByTimeBetween(beginCaptor.capture(), endCaptor.capture());
        LocalDateTime beginTime = beginCaptor.getValue();
        assertDayRange(beginTime, endCaptor.getValue());
        assertDaysAgo(beginTime.toLocalDate(), todayBefore, todayAfter, 1);
        // 断言：跳过统计，不分页查询、不入库
        assertEquals(beginTime.toLocalDate() + EXISTS_SUFFIX, result);
        verify(productStatisticsMapper, never()).selectStatisticsResultPageByTimeBetween(any(), any(), any());
        verify(productStatisticsMapper, never()).insertBatch(anyCollection());
    }

    @Test
    public void testStatisticsProduct_success() {
        // mock 方法（当日未统计）
        when(productStatisticsMapper.selectCountByTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(0L);
        // mock 方法（分页统计：第 1 页含访客量为正、为 0、为空三种，第 2 页 1 条，第 3 页为空）
        when(productStatisticsMapper.selectStatisticsResultPageByTimeBetween(any(), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new Page<ProductStatisticsDO>().setRecords(Arrays.asList(
                                new ProductStatisticsDO().setSpuId(1L).setBrowseUserCount(3).setOrderPayCount(2).setOrderPayPrice(200),
                                new ProductStatisticsDO().setSpuId(2L).setBrowseUserCount(0).setOrderPayCount(1).setOrderPayPrice(100),
                                new ProductStatisticsDO().setSpuId(3L).setOrderPayCount(1).setOrderPayPrice(150))),
                        new Page<ProductStatisticsDO>().setRecords(Collections.singletonList(
                                new ProductStatisticsDO().setSpuId(4L).setBrowseUserCount(5).setOrderPayCount(5).setOrderPayPrice(500))),
                        new Page<ProductStatisticsDO>());

        // 调用（前后各取一次日期，避免执行时跨零点误判）
        LocalDate todayBefore = LocalDate.now();
        String result = productStatisticsService.statisticsProduct(1);
        LocalDate todayAfter = LocalDate.now();
        // 断言：检查昨日整天
        ArgumentCaptor<LocalDateTime> beginCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(productStatisticsMapper).selectCountByTimeBetween(beginCaptor.capture(), endCaptor.capture());
        LocalDateTime beginTime = beginCaptor.getValue();
        LocalDateTime endTime = endCaptor.getValue();
        assertDayRange(beginTime, endTime);
        assertDaysAgo(beginTime.toLocalDate(), todayBefore, todayAfter, 1);
        // 断言：同一范围每页 100 条、不查总数，逐页查到空页为止
        verify(productStatisticsMapper, times(3)).selectStatisticsResultPageByTimeBetween(
                pageCaptor.capture(), eq(beginTime), eq(endTime));
        assertPages(pageCaptor.getAllValues(), 3);
        // 断言：非空页逐页入库，各记录保留统计值，统计日期为昨日，转化率按百分比取整，访客量为 0 或为空时不计算
        verify(productStatisticsMapper, times(2)).insertBatch(recordsCaptor.capture());
        List<ProductStatisticsDO> page1 = new ArrayList<>(recordsCaptor.getAllValues().get(0));
        assertEquals(3, page1.size());
        assertSavedRecord(page1.get(0), todayBefore, todayAfter, 1, 1L, 3, 2, 200, 66); // 100 * 2 / 3
        assertSavedRecord(page1.get(1), todayBefore, todayAfter, 1, 2L, 0, 1, 100, null);
        assertSavedRecord(page1.get(2), todayBefore, todayAfter, 1, 3L, null, 1, 150, null);
        List<ProductStatisticsDO> page2 = new ArrayList<>(recordsCaptor.getAllValues().get(1));
        assertEquals(1, page2.size());
        assertSavedRecord(page2.get(0), todayBefore, todayAfter, 1, 4L, 5, 5, 500, 100);
        // 断言：返回的不是已存在提示
        assertFalse(result.contains(EXISTS_SUFFIX));
    }

    @Test
    public void testStatisticsProduct_multipleDays() {
        // mock 方法（昨日已统计，前日未统计）
        when(productStatisticsMapper.selectCountByTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(1L, 0L);
        // mock 方法（前日分页统计：第 1 页 1 条，第 2 页为空）
        when(productStatisticsMapper.selectStatisticsResultPageByTimeBetween(any(), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new Page<ProductStatisticsDO>().setRecords(Collections.singletonList(
                                new ProductStatisticsDO().setSpuId(5L).setBrowseUserCount(4).setOrderPayCount(1).setOrderPayPrice(80))),
                        new Page<ProductStatisticsDO>());

        // 调用（前后各取一次日期，避免执行时跨零点误判）
        LocalDate todayBefore = LocalDate.now();
        String result = productStatisticsService.statisticsProduct(2);
        LocalDate todayAfter = LocalDate.now();
        // 断言：依次检查昨日、前日整天，不检查今日
        ArgumentCaptor<LocalDateTime> beginCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(productStatisticsMapper, times(2)).selectCountByTimeBetween(beginCaptor.capture(), endCaptor.capture());
        LocalDateTime yesterdayBegin = beginCaptor.getAllValues().get(0);
        LocalDateTime dayBeforeBegin = beginCaptor.getAllValues().get(1);
        LocalDateTime dayBeforeEnd = endCaptor.getAllValues().get(1);
        assertDayRange(yesterdayBegin, endCaptor.getAllValues().get(0));
        assertDayRange(dayBeforeBegin, dayBeforeEnd);
        assertDaysAgo(yesterdayBegin.toLocalDate(), todayBefore, todayAfter, 1);
        assertDaysAgo(dayBeforeBegin.toLocalDate(), todayBefore, todayAfter, 2);
        assertEquals(yesterdayBegin.minusDays(1), dayBeforeBegin);
        // 断言：只分页统计前日
        verify(productStatisticsMapper, times(2)).selectStatisticsResultPageByTimeBetween(
                pageCaptor.capture(), eq(dayBeforeBegin), eq(dayBeforeEnd));
        assertPages(pageCaptor.getAllValues(), 2);
        // 断言：只入库前日，统计日期为前日
        verify(productStatisticsMapper).insertBatch(recordsCaptor.capture());
        List<ProductStatisticsDO> saved = new ArrayList<>(recordsCaptor.getValue());
        assertEquals(1, saved.size());
        assertSavedRecord(saved.get(0), todayBefore, todayAfter, 2, 5L, 4, 1, 80, 25);
        // 断言：只有昨日返回已存在提示
        assertEquals(1, result.split(EXISTS_SUFFIX, -1).length - 1);
        assertTrue(result.contains(yesterdayBegin.toLocalDate() + EXISTS_SUFFIX));
    }

    /**
     * 断言分页参数：页码从 1 递增，每页 100 条，不查总数
     */
    private static void assertPages(List<IPage<ProductStatisticsDO>> pages, int expectedCount) {
        assertEquals(expectedCount, pages.size());
        for (int i = 0; i < pages.size(); i++) {
            assertEquals(i + 1, pages.get(i).getCurrent());
            assertEquals(100, pages.get(i).getSize());
            assertFalse(pages.get(i).searchCount());
        }
    }

    /**
     * 断言入库的商品统计记录：统计日期是调用时的 daysAgo 天前，统计值原样保留，并按访客量计算转化率
     */
    private static void assertSavedRecord(ProductStatisticsDO record, LocalDate todayBefore, LocalDate todayAfter, int daysAgo,
                                          Long spuId, Integer browseUserCount, Integer orderPayCount, Integer orderPayPrice,
                                          Integer browseConvertPercent) {
        assertDaysAgo(record.getTime(), todayBefore, todayAfter, daysAgo);
        assertEquals(spuId, record.getSpuId());
        assertEquals(browseUserCount, record.getBrowseUserCount());
        assertEquals(orderPayCount, record.getOrderPayCount());
        assertEquals(orderPayPrice, record.getOrderPayPrice());
        assertEquals(browseConvertPercent, record.getBrowseConvertPercent());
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
        assertNotNull(actual);
        assertFalse(actual.isBefore(todayBefore.minusDays(daysAgo)), "统计日期早于预期：" + actual);
        assertFalse(actual.isAfter(todayAfter.minusDays(daysAgo)), "统计日期晚于预期：" + actual);
    }

}
