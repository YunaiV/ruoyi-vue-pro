package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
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
 * {@link ErpPurchaseStatisticsServiceImpl} 的单元测试类：使用真实的统计 Mapper，核对统计 SQL 的审核状态、逻辑删除、时间边界和租户条件
 *
 * @author 芋道源码
 */
@Import(ErpPurchaseStatisticsServiceImpl.class)
public class ErpPurchaseStatisticsServiceImplTest extends BaseDbUnitTest {

    private static final LocalDateTime BEGIN_TIME = LocalDateTime.of(2024, 5, 1, 0, 0, 0);
    private static final LocalDateTime END_TIME = LocalDateTime.of(2024, 6, 1, 0, 0, 0);

    @Resource
    private ErpPurchaseStatisticsServiceImpl purchaseStatisticsService;

    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;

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
    public void testGetPurchasePrice() {
        // mock 数据（采购入库）：等于开始时间、结束时间前一秒的计入
        insertPurchaseIn(ErpAuditStatus.APPROVE, BEGIN_TIME, "100");
        insertPurchaseIn(ErpAuditStatus.APPROVE, END_TIME.minusSeconds(1), "50");
        // mock 数据（采购入库）：等于结束时间、早于开始时间、未审核、已删除的不计入
        insertPurchaseIn(ErpAuditStatus.APPROVE, END_TIME, "1000");
        insertPurchaseIn(ErpAuditStatus.APPROVE, BEGIN_TIME.minusSeconds(1), "2000");
        insertPurchaseIn(ErpAuditStatus.PROCESS, BEGIN_TIME.plusDays(1), "4000");
        ErpPurchaseInDO deletedPurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, BEGIN_TIME.plusDays(1), "8000");
        purchaseInMapper.deleteById(deletedPurchaseIn.getId());
        // mock 数据（采购退货）：等于开始时间、结束时间前一秒的扣减
        insertPurchaseReturn(ErpAuditStatus.APPROVE, BEGIN_TIME, "30");
        insertPurchaseReturn(ErpAuditStatus.APPROVE, END_TIME.minusSeconds(1), "7");
        // mock 数据（采购退货）：等于结束时间、早于开始时间、未审核、已删除的不扣减
        insertPurchaseReturn(ErpAuditStatus.APPROVE, END_TIME, "0.5");
        insertPurchaseReturn(ErpAuditStatus.APPROVE, BEGIN_TIME.minusSeconds(1), "16000");
        insertPurchaseReturn(ErpAuditStatus.PROCESS, BEGIN_TIME.plusDays(2), "32000");
        ErpPurchaseReturnDO deletedPurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE,
                BEGIN_TIME.plusDays(2), "64000");
        purchaseReturnMapper.deleteById(deletedPurchaseReturn.getId());

        // 调用：指定结束时间
        BigDecimal price = purchaseStatisticsService.getPurchasePrice(BEGIN_TIME, END_TIME);
        // 断言：(100 + 50) - (30 + 7)
        assertEquals(0, new BigDecimal("113").compareTo(price));

        // 调用：不限制结束时间
        BigDecimal priceWithoutEndTime = purchaseStatisticsService.getPurchasePrice(BEGIN_TIME, null);
        // 断言：(100 + 50 + 1000) - (30 + 7 + 0.5)
        assertEquals(0, new BigDecimal("1112.5").compareTo(priceWithoutEndTime));
    }

    @Test
    public void testGetPurchasePrice_noData() {
        // 调用
        BigDecimal price = purchaseStatisticsService.getPurchasePrice(BEGIN_TIME, END_TIME);
        // 断言
        assertEquals(0, BigDecimal.ZERO.compareTo(price));
    }

    @Test
    public void testGetPurchasePrice_tenant() {
        // mock 数据：单测未启用租户插件，写入的记录 tenant_id 为默认值 0。入库、退货各一条，两个子查询的租户条件才能分别验证
        insertPurchaseIn(ErpAuditStatus.APPROVE, BEGIN_TIME, "100");
        insertPurchaseReturn(ErpAuditStatus.APPROVE, BEGIN_TIME, "30");

        // 调用：当前租户与记录的租户不同
        BigDecimal otherTenantPrice = TenantUtils.execute(1L,
                () -> purchaseStatisticsService.getPurchasePrice(BEGIN_TIME, END_TIME));
        // 断言：入库、退货都不计入。入库子查询漏掉租户条件会得到 100，退货子查询漏掉会得到 -30
        assertEquals(0, BigDecimal.ZERO.compareTo(otherTenantPrice));

        // 调用：当前租户与记录的租户相同
        BigDecimal price = TenantUtils.execute(0L,
                () -> purchaseStatisticsService.getPurchasePrice(BEGIN_TIME, END_TIME));
        // 断言：100 - 30
        assertEquals(0, new BigDecimal("70").compareTo(price));
    }

    private ErpPurchaseInDO insertPurchaseIn(ErpAuditStatus status, LocalDateTime inTime, String totalPrice) {
        ErpPurchaseInDO purchaseIn = new ErpPurchaseInDO().setStatus(status.getStatus()).setInTime(inTime)
                .setTotalPrice(new BigDecimal(totalPrice));
        purchaseInMapper.insert(purchaseIn);
        return purchaseIn;
    }

    private ErpPurchaseReturnDO insertPurchaseReturn(ErpAuditStatus status, LocalDateTime returnTime, String totalPrice) {
        ErpPurchaseReturnDO purchaseReturn = new ErpPurchaseReturnDO().setStatus(status.getStatus())
                .setReturnTime(returnTime).setTotalPrice(new BigDecimal(totalPrice));
        purchaseReturnMapper.insert(purchaseReturn);
        return purchaseReturn;
    }

}
