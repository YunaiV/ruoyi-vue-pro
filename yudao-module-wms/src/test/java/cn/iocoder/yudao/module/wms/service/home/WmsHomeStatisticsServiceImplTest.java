package cn.iocoder.yudao.module.wms.service.home;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeInventorySummaryRespVO;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeOrderSummaryRespVO;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeOrderTrendRespVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.inventory.WmsInventoryDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemSkuDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.warehouse.WmsWarehouseDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.check.WmsCheckOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.movement.WmsMovementOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt.WmsReceiptOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.shipment.WmsShipmentOrderDO;
import cn.iocoder.yudao.module.wms.dal.mysql.inventory.WmsInventoryMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemSkuMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.md.warehouse.WmsWarehouseMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.check.WmsCheckOrderMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.movement.WmsMovementOrderMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.receipt.WmsReceiptOrderMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.shipment.WmsShipmentOrderMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsReceiptOrderTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsShipmentOrderTypeEnum;
import cn.iocoder.yudao.module.wms.service.md.warehouse.WmsWarehouseService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.WAREHOUSE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link WmsHomeStatisticsServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsHomeStatisticsServiceImpl.class)
public class WmsHomeStatisticsServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsHomeStatisticsServiceImpl homeStatisticsService;

    @Resource
    private WmsReceiptOrderMapper receiptOrderMapper;
    @Resource
    private WmsShipmentOrderMapper shipmentOrderMapper;
    @Resource
    private WmsMovementOrderMapper movementOrderMapper;
    @Resource
    private WmsCheckOrderMapper checkOrderMapper;
    @Resource
    private WmsInventoryMapper inventoryMapper;
    @Resource
    private WmsItemMapper itemMapper;
    @Resource
    private WmsItemSkuMapper itemSkuMapper;
    @Resource
    private WmsWarehouseMapper warehouseMapper;

    @MockitoBean
    private WmsWarehouseService warehouseService;

    @Test
    public void testGetOrderSummary() {
        // mock 数据（入库单：仓库 100 草稿 2 张、已完成 1 张，仓库 200 草稿 1 张，另有 1 张已删除）
        LocalDateTime orderTime = LocalDateTime.of(2026, 5, 12, 10, 0);
        receiptOrderMapper.insert(buildReceiptOrder("RK001", 100L, WmsOrderStatusEnum.PREPARE, orderTime));
        receiptOrderMapper.insert(buildReceiptOrder("RK002", 100L, WmsOrderStatusEnum.PREPARE, orderTime));
        receiptOrderMapper.insert(buildReceiptOrder("RK003", 100L, WmsOrderStatusEnum.FINISHED, orderTime));
        receiptOrderMapper.insert(buildReceiptOrder("RK004", 200L, WmsOrderStatusEnum.PREPARE, orderTime));
        WmsReceiptOrderDO deletedOrder = buildReceiptOrder("RK005", 100L, WmsOrderStatusEnum.PREPARE, orderTime);
        receiptOrderMapper.insert(deletedOrder);
        receiptOrderMapper.deleteById(deletedOrder.getId());
        // mock 数据（出库单：仓库 100 已作废 1 张）
        shipmentOrderMapper.insert(buildShipmentOrder("CK001", 100L, WmsOrderStatusEnum.CANCELED, orderTime));
        // mock 数据（移库单：100 → 200 草稿 1 张，300 → 100 已完成 1 张，300 → 400 草稿 1 张）
        movementOrderMapper.insert(buildMovementOrder("YK001", 100L, 200L, WmsOrderStatusEnum.PREPARE, orderTime));
        movementOrderMapper.insert(buildMovementOrder("YK002", 300L, 100L, WmsOrderStatusEnum.FINISHED, orderTime));
        movementOrderMapper.insert(buildMovementOrder("YK003", 300L, 400L, WmsOrderStatusEnum.PREPARE, orderTime));
        // mock 数据（盘库单：仓库 200 已完成 1 张）
        checkOrderMapper.insert(buildCheckOrder("PK001", 200L, WmsOrderStatusEnum.FINISHED, orderTime));

        // 调用：不限仓库
        List<WmsHomeOrderSummaryRespVO> list = homeStatisticsService.getOrderSummary(null);
        // 断言：四种单据各一条，三种状态都返回，没有单据的状态补 0，已删除的不统计
        assertEquals(4, list.size());
        assertOrderSummary(list.get(0), WmsOrderTypeEnum.RECEIPT, 4L, 3L, 1L, 0L);
        assertOrderSummary(list.get(1), WmsOrderTypeEnum.SHIPMENT, 1L, 0L, 0L, 1L);
        assertOrderSummary(list.get(2), WmsOrderTypeEnum.MOVEMENT, 3L, 2L, 1L, 0L);
        assertOrderSummary(list.get(3), WmsOrderTypeEnum.CHECK, 1L, 0L, 1L, 0L);

        // 调用：只看仓库 100
        list = homeStatisticsService.getOrderSummary(100L);
        // 断言：移库单的来源仓库或目标仓库是该仓库都统计
        assertEquals(4, list.size());
        assertOrderSummary(list.get(0), WmsOrderTypeEnum.RECEIPT, 3L, 2L, 1L, 0L);
        assertOrderSummary(list.get(1), WmsOrderTypeEnum.SHIPMENT, 1L, 0L, 0L, 1L);
        assertOrderSummary(list.get(2), WmsOrderTypeEnum.MOVEMENT, 2L, 1L, 1L, 0L);
        assertOrderSummary(list.get(3), WmsOrderTypeEnum.CHECK, 0L, 0L, 0L, 0L);
        verify(warehouseService).validateWarehouseExists(100L);
    }

    @Test
    public void testGetOrderSummary_warehouseNotExists() {
        // mock 方法（仓库不存在）
        when(warehouseService.validateWarehouseExists(999L)).thenThrow(exception(WAREHOUSE_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> homeStatisticsService.getOrderSummary(999L), WAREHOUSE_NOT_EXISTS);
    }

    @Test
    public void testGetOrderTrend() {
        // mock 数据（今天固定为 2026-05-12；单据都是已完成状态，草稿、已作废是否计入不在这里约束）
        LocalDate today = LocalDate.of(2026, 5, 12);
        LocalDate yesterday = today.minusDays(1);
        // mock 数据（今天：入库单 2 张、盘库单 1 张，分别落在当天的开始、中间和最后一秒）
        receiptOrderMapper.insert(buildReceiptOrder("RK001", 100L, WmsOrderStatusEnum.FINISHED, today.atTime(10, 0)));
        receiptOrderMapper.insert(buildReceiptOrder("RK002", 200L, WmsOrderStatusEnum.FINISHED, today.atStartOfDay()));
        checkOrderMapper.insert(buildCheckOrder("PK001", 100L, WmsOrderStatusEnum.FINISHED, today.atTime(23, 59, 59)));
        // mock 数据（昨天：出库单 1 张、移库单 1 张，移库单落在昨天 00:00:00）
        shipmentOrderMapper.insert(buildShipmentOrder("CK001", 100L, WmsOrderStatusEnum.FINISHED, yesterday.atTime(9, 0)));
        movementOrderMapper.insert(buildMovementOrder("YK001", 200L, 100L, WmsOrderStatusEnum.FINISHED,
                yesterday.atStartOfDay()));
        // mock 数据（不该统计的入库单：明天 00:00:00 的、今天已删除的、大前天最后一秒的；前天没有单据）
        receiptOrderMapper.insert(buildReceiptOrder("RK003", 100L, WmsOrderStatusEnum.FINISHED,
                today.plusDays(1).atStartOfDay()));
        WmsReceiptOrderDO deletedOrder = buildReceiptOrder("RK004", 100L, WmsOrderStatusEnum.FINISHED, today.atTime(10, 0));
        receiptOrderMapper.insert(deletedOrder);
        receiptOrderMapper.deleteById(deletedOrder.getId());
        receiptOrderMapper.insert(buildReceiptOrder("RK005", 100L, WmsOrderStatusEnum.FINISHED,
                today.minusDays(3).atTime(23, 59, 59)));

        try (MockedStatic<LocalDate> localDateMock = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            // mock 方法（只固定当前日期，LocalDate 的其它静态方法仍走真实实现）
            localDateMock.when(LocalDate::now).thenReturn(today);

            // 调用：最近 3 天，不限仓库
            List<WmsHomeOrderTrendRespVO> list = homeStatisticsService.getOrderTrend(3, null);
            // 断言：统计区间是 [前天 00:00:00, 明天 00:00:00)，按日期升序；没有单据的日期和类型补 0，已删除的不统计
            assertEquals(3, list.size());
            assertOrderTrend(list.get(0), today.minusDays(2), 0L, 0L, 0L, 0L);
            assertOrderTrend(list.get(1), yesterday, 0L, 1L, 1L, 0L);
            assertOrderTrend(list.get(2), today, 2L, 0L, 0L, 1L);

            // 调用：最近 2 天，只看仓库 100
            list = homeStatisticsService.getOrderTrend(2, 100L);
            // 断言：区间起点（昨天 00:00:00）的移库单计入，目标仓库是 100 也统计；仓库 200 的入库单不统计
            assertEquals(2, list.size());
            assertOrderTrend(list.get(0), yesterday, 0L, 1L, 1L, 0L);
            assertOrderTrend(list.get(1), today, 1L, 0L, 0L, 1L);
        }
    }

    @Test
    public void testGetInventorySummary() {
        // mock 数据（仓库）
        WmsWarehouseDO warehouse1 = WmsWarehouseDO.builder().code("WH001").name("北京仓").sort(1).build();
        warehouseMapper.insert(warehouse1);
        WmsWarehouseDO warehouse2 = WmsWarehouseDO.builder().code("WH002").name("上海仓").sort(2).build();
        warehouseMapper.insert(warehouse2);
        // mock 数据（商品：苹果有两个 SKU，香蕉有一个 SKU）
        WmsItemDO item1 = createItem("ITEM-001", "苹果");
        WmsItemSkuDO sku11 = createSku(item1.getId(), "SKU-011", "10kg 箱装");
        WmsItemSkuDO sku12 = createSku(item1.getId(), "SKU-012", "5kg 箱装");
        WmsItemDO item2 = createItem("ITEM-002", "香蕉");
        WmsItemSkuDO sku21 = createSku(item2.getId(), "SKU-021", "20kg 箱装");
        // mock 数据（库存：北京仓 苹果 10 + 5、香蕉 20；上海仓 苹果 30、香蕉 0）
        inventoryMapper.insert(buildInventory(sku11.getId(), warehouse1.getId(), "10.00"));
        inventoryMapper.insert(buildInventory(sku12.getId(), warehouse1.getId(), "5.00"));
        inventoryMapper.insert(buildInventory(sku21.getId(), warehouse1.getId(), "20.00"));
        inventoryMapper.insert(buildInventory(sku11.getId(), warehouse2.getId(), "30.00"));
        inventoryMapper.insert(buildInventory(sku21.getId(), warehouse2.getId(), "0.00"));

        // 调用：不限仓库，商品排行只取 1 条
        WmsHomeInventorySummaryRespVO summary = homeStatisticsService.getInventorySummary(null, 1, 10);
        // 断言：总数量是全部库存之和
        assertEquals(0, new BigDecimal("65.00").compareTo(summary.getTotalQuantity()));
        // 断言：商品排行按商品汇总多个 SKU、多个仓库的数量，按数量倒序取前 1 条
        assertEquals(1, summary.getGoodsShareList().size());
        assertEquals(item1.getId(), summary.getGoodsShareList().get(0).getId());
        assertEquals("苹果", summary.getGoodsShareList().get(0).getName());
        assertEquals(0, new BigDecimal("45.00").compareTo(summary.getGoodsShareList().get(0).getQuantity()));
        // 断言：仓库排行按数量倒序
        assertEquals(2, summary.getWarehouseDistributionList().size());
        assertEquals(warehouse1.getId(), summary.getWarehouseDistributionList().get(0).getId());
        assertEquals("北京仓", summary.getWarehouseDistributionList().get(0).getName());
        assertEquals(0, new BigDecimal("35.00").compareTo(summary.getWarehouseDistributionList().get(0).getQuantity()));
        assertEquals(warehouse2.getId(), summary.getWarehouseDistributionList().get(1).getId());
        assertEquals(0, new BigDecimal("30.00").compareTo(summary.getWarehouseDistributionList().get(1).getQuantity()));

        // 调用：只看上海仓
        summary = homeStatisticsService.getInventorySummary(warehouse2.getId(), 5, 5);
        // 断言：只统计该仓库，数量为 0 的库存不进排行
        assertEquals(0, new BigDecimal("30.00").compareTo(summary.getTotalQuantity()));
        assertEquals(1, summary.getGoodsShareList().size());
        assertEquals(item1.getId(), summary.getGoodsShareList().get(0).getId());
        assertEquals(0, new BigDecimal("30.00").compareTo(summary.getGoodsShareList().get(0).getQuantity()));
        assertEquals(1, summary.getWarehouseDistributionList().size());
        assertEquals(warehouse2.getId(), summary.getWarehouseDistributionList().get(0).getId());
    }

    private static void assertOrderSummary(WmsHomeOrderSummaryRespVO summary, WmsOrderTypeEnum orderType,
                                           long total, long prepareCount, long finishedCount, long canceledCount) {
        assertEquals(orderType.getType(), summary.getType());
        assertEquals(total, summary.getTotal());
        assertEquals(3, summary.getStatuses().size());
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(), summary.getStatuses().get(0).getStatus());
        assertEquals(prepareCount, summary.getStatuses().get(0).getCount());
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(), summary.getStatuses().get(1).getStatus());
        assertEquals(finishedCount, summary.getStatuses().get(1).getCount());
        assertEquals(WmsOrderStatusEnum.CANCELED.getStatus(), summary.getStatuses().get(2).getStatus());
        assertEquals(canceledCount, summary.getStatuses().get(2).getCount());
    }

    private static void assertOrderTrend(WmsHomeOrderTrendRespVO trend, LocalDate date, long receiptCount,
                                         long shipmentCount, long movementCount, long checkCount) {
        assertEquals(date.atStartOfDay(), trend.getTime());
        assertEquals(receiptCount, trend.getReceiptCount());
        assertEquals(shipmentCount, trend.getShipmentCount());
        assertEquals(movementCount, trend.getMovementCount());
        assertEquals(checkCount, trend.getCheckCount());
    }

    private WmsItemDO createItem(String code, String name) {
        WmsItemDO item = WmsItemDO.builder().code(code).name(name).unit("箱").categoryId(1L).build();
        itemMapper.insert(item);
        return item;
    }

    private WmsItemSkuDO createSku(Long itemId, String code, String name) {
        WmsItemSkuDO sku = WmsItemSkuDO.builder().itemId(itemId).code(code).name(name).build();
        itemSkuMapper.insert(sku);
        return sku;
    }

    private static WmsInventoryDO buildInventory(Long skuId, Long warehouseId, String quantity) {
        return WmsInventoryDO.builder().skuId(skuId).warehouseId(warehouseId)
                .quantity(new BigDecimal(quantity)).build();
    }

    private static WmsReceiptOrderDO buildReceiptOrder(String no, Long warehouseId, WmsOrderStatusEnum status,
                                                       LocalDateTime orderTime) {
        return new WmsReceiptOrderDO().setNo(no).setType(WmsReceiptOrderTypeEnum.PURCHASE.getType())
                .setOrderTime(orderTime).setStatus(status.getStatus()).setWarehouseId(warehouseId)
                .setTotalQuantity(BigDecimal.ONE).setTotalPrice(BigDecimal.TEN);
    }

    private static WmsShipmentOrderDO buildShipmentOrder(String no, Long warehouseId, WmsOrderStatusEnum status,
                                                         LocalDateTime orderTime) {
        return new WmsShipmentOrderDO().setNo(no).setType(WmsShipmentOrderTypeEnum.SALE.getType())
                .setOrderTime(orderTime).setStatus(status.getStatus()).setWarehouseId(warehouseId)
                .setTotalQuantity(BigDecimal.ONE).setTotalPrice(BigDecimal.TEN);
    }

    private static WmsMovementOrderDO buildMovementOrder(String no, Long sourceWarehouseId, Long targetWarehouseId,
                                                         WmsOrderStatusEnum status, LocalDateTime orderTime) {
        return new WmsMovementOrderDO().setNo(no).setOrderTime(orderTime).setStatus(status.getStatus())
                .setSourceWarehouseId(sourceWarehouseId).setTargetWarehouseId(targetWarehouseId)
                .setTotalQuantity(BigDecimal.ONE).setTotalPrice(BigDecimal.TEN);
    }

    private static WmsCheckOrderDO buildCheckOrder(String no, Long warehouseId, WmsOrderStatusEnum status,
                                                   LocalDateTime orderTime) {
        return new WmsCheckOrderDO().setNo(no).setOrderTime(orderTime).setStatus(status.getStatus())
                .setWarehouseId(warehouseId).setTotalQuantity(BigDecimal.ONE)
                .setTotalPrice(BigDecimal.TEN).setActualPrice(BigDecimal.TEN);
    }

}
