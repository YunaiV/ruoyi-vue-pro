package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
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

import static org.junit.jupiter.api.Assertions.assertEquals;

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
