package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.sale.ErpSaleTimeSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOutMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ErpSaleStatisticsServiceImpl} 的单元测试类：使用真实的统计 Mapper，核对统计 SQL 的审核状态、逻辑删除、时间边界和租户条件
 *
 * @author 芋道源码
 */
@Import(ErpSaleStatisticsServiceImpl.class)
public class ErpSaleStatisticsServiceImplTest extends BaseDbUnitTest {

    private static final LocalDateTime BEGIN_TIME = LocalDateTime.of(2024, 5, 1, 0, 0, 0);
    private static final LocalDateTime END_TIME = LocalDateTime.of(2024, 6, 1, 0, 0, 0);

    @Resource
    private ErpSaleStatisticsServiceImpl saleStatisticsService;

    @Resource
    private ErpSaleOutMapper saleOutMapper;
    @Resource
    private ErpSaleReturnMapper saleReturnMapper;

    @BeforeEach
    public void setUp() {
        // 统计 SQL 按当前租户拼条件，先清掉其它用例可能留在线程上的租户
        TenantContextHolder.clear();
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testGetSalePrice() {
        // mock 数据（销售出库）：等于开始时间、结束时间前一秒的计入
        insertSaleOut(ErpAuditStatus.APPROVE, BEGIN_TIME, "100");
        insertSaleOut(ErpAuditStatus.APPROVE, END_TIME.minusSeconds(1), "50");
        // mock 数据（销售出库）：等于结束时间、早于开始时间、未审核、已删除的不计入
        insertSaleOut(ErpAuditStatus.APPROVE, END_TIME, "1000");
        insertSaleOut(ErpAuditStatus.APPROVE, BEGIN_TIME.minusSeconds(1), "2000");
        insertSaleOut(ErpAuditStatus.PROCESS, BEGIN_TIME.plusDays(1), "4000");
        ErpSaleOutDO deletedSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, BEGIN_TIME.plusDays(1), "8000");
        saleOutMapper.deleteById(deletedSaleOut.getId());
        // mock 数据（销售退货）：等于开始时间、结束时间前一秒的扣减
        insertSaleReturn(ErpAuditStatus.APPROVE, BEGIN_TIME, "30");
        insertSaleReturn(ErpAuditStatus.APPROVE, END_TIME.minusSeconds(1), "7");
        // mock 数据（销售退货）：等于结束时间、早于开始时间、未审核、已删除的不扣减
        insertSaleReturn(ErpAuditStatus.APPROVE, END_TIME, "0.5");
        insertSaleReturn(ErpAuditStatus.APPROVE, BEGIN_TIME.minusSeconds(1), "16000");
        insertSaleReturn(ErpAuditStatus.PROCESS, BEGIN_TIME.plusDays(2), "32000");
        ErpSaleReturnDO deletedSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE,
                BEGIN_TIME.plusDays(2), "64000");
        saleReturnMapper.deleteById(deletedSaleReturn.getId());

        // 调用：指定结束时间
        BigDecimal price = saleStatisticsService.getSalePrice(BEGIN_TIME, END_TIME);
        // 断言：(100 + 50) - (30 + 7)
        assertEquals(0, new BigDecimal("113").compareTo(price));

        // 调用：不限制结束时间
        BigDecimal priceWithoutEndTime = saleStatisticsService.getSalePrice(BEGIN_TIME, null);
        // 断言：(100 + 50 + 1000) - (30 + 7 + 0.5)
        assertEquals(0, new BigDecimal("1112.5").compareTo(priceWithoutEndTime));
    }

    @Test
    public void testGetSalePrice_noData() {
        // 调用
        BigDecimal price = saleStatisticsService.getSalePrice(BEGIN_TIME, END_TIME);
        // 断言
        assertEquals(0, BigDecimal.ZERO.compareTo(price));
    }

    @Test
    public void testGetSalePrice_tenant() {
        // mock 数据：单测未启用租户插件，写入的记录 tenant_id 为默认值 0。出库、退货各一条，两个子查询的租户条件才能分别验证
        insertSaleOut(ErpAuditStatus.APPROVE, BEGIN_TIME, "100");
        insertSaleReturn(ErpAuditStatus.APPROVE, BEGIN_TIME, "30");

        // 调用：当前租户与记录的租户不同
        BigDecimal otherTenantPrice = TenantUtils.execute(1L,
                () -> saleStatisticsService.getSalePrice(BEGIN_TIME, END_TIME));
        // 断言：出库、退货都不计入。出库子查询漏掉租户条件会得到 100，退货子查询漏掉会得到 -30
        assertEquals(0, BigDecimal.ZERO.compareTo(otherTenantPrice));

        // 调用：当前租户与记录的租户相同
        BigDecimal price = TenantUtils.execute(0L,
                () -> saleStatisticsService.getSalePrice(BEGIN_TIME, END_TIME));
        // 断言：100 - 30
        assertEquals(0, new BigDecimal("70").compareTo(price));
    }

    @Test
    public void testGetSaleTimeSummaryList() {
        // 准备参数：2023-11 至 2024-02，跨年
        LocalDateTime endMonth = LocalDateTime.of(2024, 2, 29, 15, 0, 0);
        // mock 数据（2023-11）：月初、月末的出库计入，月末的退货扣减
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2023, 11, 1, 0, 0, 0), "100");
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2023, 11, 30, 23, 59, 59), "50");
        insertSaleReturn(ErpAuditStatus.APPROVE, LocalDateTime.of(2023, 11, 30, 23, 59, 59), "30");
        // mock 数据（2023-12）：只有月初的退货
        insertSaleReturn(ErpAuditStatus.APPROVE, LocalDateTime.of(2023, 12, 1, 0, 0, 0), "7");
        // mock 数据（2024-01）：未审核、已删除的不计入
        LocalDateTime januaryTime = LocalDateTime.of(2024, 1, 10, 0, 0, 0);
        insertSaleOut(ErpAuditStatus.PROCESS, januaryTime, "1000");
        insertSaleReturn(ErpAuditStatus.PROCESS, januaryTime, "2000");
        ErpSaleOutDO deletedSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, januaryTime, "4000");
        saleOutMapper.deleteById(deletedSaleOut.getId());
        ErpSaleReturnDO deletedSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, januaryTime, "8000");
        saleReturnMapper.deleteById(deletedSaleReturn.getId());
        // mock 数据（2024-02）：晚于 endMonth、但在当月内的计入
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 2, 29, 23, 59, 59), "9.5");
        // mock 数据（范围外）：第一个月之前、最后一个月之后、其它年份的同月不计入
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2023, 10, 31, 23, 59, 59), "16000");
        insertSaleReturn(ErpAuditStatus.APPROVE, LocalDateTime.of(2023, 10, 31, 23, 59, 59), "32000");
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 3, 1, 0, 0, 0), "64000");
        insertSaleReturn(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 3, 1, 0, 0, 0), "128000");
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2022, 11, 15, 0, 0, 0), "256000");

        // 调用
        List<ErpSaleTimeSummaryRespVO> summaryList = saleStatisticsService.getSaleTimeSummaryList(endMonth, 4);
        // 断言：按月份升序，没有数据的月份为 0
        assertEquals(4, summaryList.size());
        assertTimeSummary("2023-11", "120", summaryList.get(0));
        assertTimeSummary("2023-12", "-7", summaryList.get(1));
        assertTimeSummary("2024-01", "0", summaryList.get(2));
        assertTimeSummary("2024-02", "9.5", summaryList.get(3));
    }

    @Test
    public void testGetSaleTimeSummaryList_multipleBatches() {
        // 准备参数：2015-10 至 2024-02 共 101 个月，每 100 个月一批，最后一个月落在第二批
        LocalDateTime endMonth = LocalDateTime.of(2024, 2, 29, 15, 0, 0);
        // mock 数据：第一批的首月、末月，第二批的 2024-02
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2015, 10, 1, 0, 0, 0), "100");
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 1, 31, 23, 59, 59), "50");
        insertSaleReturn(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 1, 31, 23, 59, 59), "20");
        insertSaleOut(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 2, 1, 0, 0, 0), "9");
        insertSaleReturn(ErpAuditStatus.APPROVE, LocalDateTime.of(2024, 2, 1, 0, 0, 0), "2");

        // 调用
        List<ErpSaleTimeSummaryRespVO> summaryList = saleStatisticsService.getSaleTimeSummaryList(endMonth, 101);
        // 断言：两批的结果都合并，按月份升序，没有数据的月份为 0
        assertEquals(101, summaryList.size());
        assertTimeSummary("2015-10", "100", summaryList.get(0));
        assertTimeSummary("2015-11", "0", summaryList.get(1));
        assertTimeSummary("2024-01", "30", summaryList.get(99));
        assertTimeSummary("2024-02", "7", summaryList.get(100));
    }

    @Test
    public void testGetSaleTimeSummaryList_noData() {
        // 准备参数：31 号往前推，2 月没有对应的日期
        LocalDateTime endMonth = LocalDateTime.of(2024, 3, 31, 15, 0, 0);

        // 调用
        List<ErpSaleTimeSummaryRespVO> summaryList = saleStatisticsService.getSaleTimeSummaryList(endMonth, 2);
        // 断言
        assertEquals(2, summaryList.size());
        assertTimeSummary("2024-02", "0", summaryList.get(0));
        assertTimeSummary("2024-03", "0", summaryList.get(1));
    }

    @Test
    public void testGetSaleTimeSummaryList_countZero() {
        // 调用
        List<ErpSaleTimeSummaryRespVO> summaryList = saleStatisticsService.getSaleTimeSummaryList(BEGIN_TIME, 0);
        // 断言
        assertTrue(summaryList.isEmpty());
    }

    @Test
    public void testGetSaleTimeSummaryList_tenant() {
        // mock 数据：写入的记录 tenant_id 为默认值 0，原因见 testGetSalePrice_tenant
        insertSaleOut(ErpAuditStatus.APPROVE, BEGIN_TIME, "100");
        insertSaleReturn(ErpAuditStatus.APPROVE, BEGIN_TIME, "30");

        // 调用：当前租户与记录的租户不同
        List<ErpSaleTimeSummaryRespVO> otherTenantSummaryList = TenantUtils.execute(1L,
                () -> saleStatisticsService.getSaleTimeSummaryList(BEGIN_TIME, 1));
        // 断言：出库、退货都不计入
        assertEquals(1, otherTenantSummaryList.size());
        assertTimeSummary("2024-05", "0", otherTenantSummaryList.get(0));

        // 调用：当前租户与记录的租户相同
        List<ErpSaleTimeSummaryRespVO> summaryList = TenantUtils.execute(0L,
                () -> saleStatisticsService.getSaleTimeSummaryList(BEGIN_TIME, 1));
        // 断言：100 - 30
        assertEquals(1, summaryList.size());
        assertTimeSummary("2024-05", "70", summaryList.get(0));
    }

    private void assertTimeSummary(String time, String price, ErpSaleTimeSummaryRespVO summary) {
        assertEquals(time, summary.getTime());
        assertEquals(0, new BigDecimal(price).compareTo(summary.getPrice()));
    }

    private ErpSaleOutDO insertSaleOut(ErpAuditStatus status, LocalDateTime outTime, String totalPrice) {
        ErpSaleOutDO saleOut = new ErpSaleOutDO().setStatus(status.getStatus()).setOutTime(outTime)
                .setTotalPrice(new BigDecimal(totalPrice));
        saleOutMapper.insert(saleOut);
        return saleOut;
    }

    private ErpSaleReturnDO insertSaleReturn(ErpAuditStatus status, LocalDateTime returnTime, String totalPrice) {
        ErpSaleReturnDO saleReturn = new ErpSaleReturnDO().setStatus(status.getStatus())
                .setReturnTime(returnTime).setTotalPrice(new BigDecimal(totalPrice));
        saleReturnMapper.insert(saleReturn);
        return saleReturn;
    }

}
