package cn.iocoder.yudao.module.wms.service.order.movement;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.movement.vo.detail.WmsMovementOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.movement.vo.order.WmsMovementOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.movement.WmsMovementOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.movement.WmsMovementOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.movement.WmsMovementOrderDetailMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.movement.WmsMovementOrderMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.service.inventory.WmsInventoryService;
import cn.iocoder.yudao.module.wms.service.inventory.dto.WmsInventoryChangeReqDTO;
import cn.iocoder.yudao.module.wms.service.md.item.WmsItemSkuService;
import cn.iocoder.yudao.module.wms.service.md.warehouse.WmsWarehouseService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.INVENTORY_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_DETAIL_REQUIRED;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_NO_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_STATUS_NOT_DELETABLE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_STATUS_NOT_PREPARE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_WAREHOUSE_SAME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link WmsMovementOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({WmsMovementOrderServiceImpl.class, WmsMovementOrderDetailServiceImpl.class})
public class WmsMovementOrderServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsMovementOrderServiceImpl movementOrderService;

    @Resource
    private WmsMovementOrderMapper movementOrderMapper;
    @Resource
    private WmsMovementOrderDetailMapper movementOrderDetailMapper;

    @MockBean
    private WmsWarehouseService warehouseService;
    @MockBean
    private WmsItemSkuService itemSkuService;
    @MockBean
    private WmsInventoryService inventoryService;

    @Test
    public void testCreateMovementOrder_calculateTotal() {
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(null, 100L, 200L,
                createMovementOrderDetailReqVO(null, 3001L, "1.50", "10.00", "16.00"),
                createMovementOrderDetailReqVO(null, 3002L, "2.50", "20.00", "51.00"));

        // 调用
        Long orderId = movementOrderService.createMovementOrder(reqVO);
        // 断言
        WmsMovementOrderDO dbOrder = movementOrderMapper.selectById(orderId);
        assertNotNull(dbOrder);
        assertEquals(0, new BigDecimal("4.00").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("67.00").compareTo(dbOrder.getTotalPrice()));
        Map<Long, WmsMovementOrderDetailDO> detailMap = convertMap(
                movementOrderDetailMapper.selectListByOrderId(orderId), WmsMovementOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(0, new BigDecimal("16.00").compareTo(detailMap.get(3001L).getTotalPrice()));
    }

    @Test
    public void testUpdateMovementOrder_calculateTotal() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(order.getId(), 100L, 200L,
                createMovementOrderDetailReqVO(null, 3001L, "3.00", "30.00", "88.00"));

        // 调用
        movementOrderService.updateMovementOrder(reqVO);
        // 断言
        WmsMovementOrderDO dbOrder = movementOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(0, new BigDecimal("3.00").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("88.00").compareTo(dbOrder.getTotalPrice()));
        List<WmsMovementOrderDetailDO> details = movementOrderDetailMapper.selectListByOrderId(order.getId());
        assertEquals(1, details.size());
        assertEquals(0, new BigDecimal("88.00").compareTo(details.get(0).getTotalPrice()));
    }

    @Test
    public void testCompleteMovementOrder_success() {
        // mock 数据
        Long sourceWarehouseId = 100L;
        Long targetWarehouseId = 200L;
        Long skuId = 300L;
        WmsMovementOrderDO order = createMovementOrder(sourceWarehouseId, targetWarehouseId);
        movementOrderMapper.insert(order);
        movementOrderDetailMapper.insert(createMovementOrderDetail(order.getId(), skuId,
                sourceWarehouseId, targetWarehouseId));

        // 调用
        movementOrderService.completeMovementOrder(order.getId());
        // 断言：移库单
        WmsMovementOrderDO dbOrder = movementOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(), dbOrder.getStatus());
        // 断言：库存变更
        ArgumentCaptor<WmsInventoryChangeReqDTO> captor = ArgumentCaptor.forClass(WmsInventoryChangeReqDTO.class);
        verify(inventoryService).changeInventory(captor.capture());
        WmsInventoryChangeReqDTO inventoryReqDTO = captor.getValue();
        assertEquals(order.getId(), inventoryReqDTO.getOrderId());
        assertEquals(order.getNo(), inventoryReqDTO.getOrderNo());
        assertEquals(WmsOrderTypeEnum.MOVEMENT.getType(), inventoryReqDTO.getOrderType());
        assertEquals(2, inventoryReqDTO.getItems().size());
        assertEquals(skuId, inventoryReqDTO.getItems().get(0).getSkuId());
        assertEquals(sourceWarehouseId, inventoryReqDTO.getItems().get(0).getWarehouseId());
        assertEquals(0, new BigDecimal("-2.00").compareTo(inventoryReqDTO.getItems().get(0).getQuantity()));
        assertEquals(0, new BigDecimal("-40.00").compareTo(inventoryReqDTO.getItems().get(0).getTotalPrice()));
        assertEquals(skuId, inventoryReqDTO.getItems().get(1).getSkuId());
        assertEquals(targetWarehouseId, inventoryReqDTO.getItems().get(1).getWarehouseId());
        assertEquals(0, new BigDecimal("2.00").compareTo(inventoryReqDTO.getItems().get(1).getQuantity()));
        assertEquals(0, new BigDecimal("40.00").compareTo(inventoryReqDTO.getItems().get(1).getTotalPrice()));
    }

    @Test
    public void testCompleteMovementOrder_detailRequired() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.completeMovementOrder(order.getId()),
                MOVEMENT_ORDER_DETAIL_REQUIRED);
        // 断言：没有变更库存
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testCompleteMovementOrder_duplicateComplete() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);
        movementOrderDetailMapper.insert(createMovementOrderDetail(order.getId(), 300L, 100L, 200L));

        // 调用
        movementOrderService.completeMovementOrder(order.getId());

        // 调用，并断言异常：二次完成不能再次写库存
        assertServiceException(() -> movementOrderService.completeMovementOrder(order.getId()),
                MOVEMENT_ORDER_STATUS_NOT_PREPARE);
        // 断言：只在第一次完成时变更库存
        verify(inventoryService).changeInventory(any());
    }

    @Test
    public void testCreateMovementOrder_sameWarehouse() {
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(100L, 100L);

        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.createMovementOrder(reqVO), MOVEMENT_ORDER_WAREHOUSE_SAME);
        // 断言：没有变更库存
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testCancelMovementOrder_success() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);

        // 调用
        movementOrderService.cancelMovementOrder(order.getId());
        // 断言
        WmsMovementOrderDO dbOrder = movementOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.CANCELED.getStatus(), dbOrder.getStatus());
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testUpdateByIdAndStatus_statusNotMatch() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);

        // 调用
        int updateCount = movementOrderMapper.updateByIdAndStatus(order.getId(),
                WmsOrderStatusEnum.FINISHED.getStatus(),
                new WmsMovementOrderDO().setStatus(WmsOrderStatusEnum.CANCELED.getStatus()));
        // 断言
        assertEquals(0, updateCount);
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(),
                movementOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testDeleteMovementOrder_canceled() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L).setStatus(WmsOrderStatusEnum.CANCELED.getStatus());
        movementOrderMapper.insert(order);
        movementOrderDetailMapper.insert(createMovementOrderDetail(order.getId(), 300L, 100L, 200L));

        // 调用
        movementOrderService.deleteMovementOrder(order.getId());
        // 断言
        assertNull(movementOrderMapper.selectById(order.getId()));
        assertEquals(0, movementOrderDetailMapper.selectListByOrderId(order.getId()).size());
    }

    @Test
    public void testDeleteMovementOrder_finished() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        movementOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.deleteMovementOrder(order.getId()),
                MOVEMENT_ORDER_STATUS_NOT_DELETABLE);
        // 断言：已完成的移库单没有被删除
        assertNotNull(movementOrderMapper.selectById(order.getId()));
    }

    @Test
    public void testCreateMovementOrder_detailTotalPriceNull() {
        // 准备参数：第一条明细没有行金额，第二条明细有行金额
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(null, 100L, 200L,
                createMovementOrderDetailReqVO(null, 3001L, "1.50", "10.00"),
                createMovementOrderDetailReqVO(null, 3002L, "2.00", "20.00", "50.00"));

        // 调用
        Long orderId = movementOrderService.createMovementOrder(reqVO);
        // 断言：新建的移库单是草稿，没有行金额的明细按单价 × 数量计入总金额
        WmsMovementOrderDO dbOrder = movementOrderMapper.selectById(orderId);
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(), dbOrder.getStatus());
        assertEquals(0, new BigDecimal("3.50").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("65.00").compareTo(dbOrder.getTotalPrice()));
        // 断言：明细补全行金额，来源、目标仓库取移库单上的仓库
        List<WmsMovementOrderDetailDO> details = movementOrderDetailMapper.selectListByOrderId(orderId);
        details.sort(Comparator.comparing(WmsMovementOrderDetailDO::getId));
        assertEquals(2, details.size());
        assertEquals(0, new BigDecimal("15.00").compareTo(details.get(0).getTotalPrice()));
        assertEquals(0, new BigDecimal("50.00").compareTo(details.get(1).getTotalPrice()));
        assertEquals(100L, details.get(0).getSourceWarehouseId());
        assertEquals(200L, details.get(0).getTargetWarehouseId());
        // 断言：来源仓库、目标仓库都校验存在
        verify(warehouseService).validateWarehouseExists(100L);
        verify(warehouseService).validateWarehouseExists(200L);
    }

    @Test
    public void testCreateMovementOrder_noDuplicate() {
        // mock 数据
        movementOrderMapper.insert(createMovementOrder(100L, 200L));
        // 准备参数：单号和已有的移库单相同
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(null, 100L, 200L,
                createMovementOrderDetailReqVO(null, 3001L, "1.00", "10.00"));

        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.createMovementOrder(reqVO), MOVEMENT_ORDER_NO_DUPLICATE);
        // 断言：没有新增移库单
        assertEquals(1L, movementOrderMapper.selectCount());
    }

    @Test
    public void testUpdateMovementOrder_statusNotPrepare() {
        // mock 数据（已作废的移库单）
        WmsMovementOrderDO order = createMovementOrder(100L, 200L).setStatus(WmsOrderStatusEnum.CANCELED.getStatus());
        movementOrderMapper.insert(order);
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(order.getId(), 100L, 200L,
                createMovementOrderDetailReqVO(null, 3001L, "3.00", "30.00"));

        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.updateMovementOrder(reqVO), MOVEMENT_ORDER_STATUS_NOT_PREPARE);
        // 断言：移库单没有被修改，也没有写入明细
        assertEquals(0, new BigDecimal("2.00").compareTo(
                movementOrderMapper.selectById(order.getId()).getTotalQuantity()));
        assertEquals(0, movementOrderDetailMapper.selectListByOrderId(order.getId()).size());
    }

    @Test
    public void testCompleteMovementOrder_detailTotalPriceNull() {
        // mock 数据（明细没有行金额）
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);
        movementOrderDetailMapper.insert(createMovementOrderDetail(order.getId(), 300L, 100L, 200L)
                .setTotalPrice(null));

        // 调用
        movementOrderService.completeMovementOrder(order.getId());
        // 断言：来源仓库扣减、目标仓库增加，数量和金额大小相同、方向相反，金额按单价 × 数量计算
        ArgumentCaptor<WmsInventoryChangeReqDTO> captor = ArgumentCaptor.forClass(WmsInventoryChangeReqDTO.class);
        verify(inventoryService).changeInventory(captor.capture());
        List<WmsInventoryChangeReqDTO.Item> items = captor.getValue().getItems();
        assertEquals(2, items.size());
        assertEquals(100L, items.get(0).getWarehouseId());
        assertEquals(0, new BigDecimal("-2.00").compareTo(items.get(0).getQuantity()));
        assertEquals(0, new BigDecimal("-40.00").compareTo(items.get(0).getTotalPrice()));
        assertEquals(200L, items.get(1).getWarehouseId());
        assertEquals(0, new BigDecimal("2.00").compareTo(items.get(1).getQuantity()));
        assertEquals(0, new BigDecimal("40.00").compareTo(items.get(1).getTotalPrice()));
    }

    @Test
    public void testCompleteMovementOrder_inventoryNotEnough() {
        // mock 数据
        WmsMovementOrderDO order = createMovementOrder(100L, 200L);
        movementOrderMapper.insert(order);
        movementOrderDetailMapper.insert(createMovementOrderDetail(order.getId(), 300L, 100L, 200L));
        // mock 方法（来源仓库库存不足）
        doThrow(new ServiceException(INVENTORY_QUANTITY_NOT_ENOUGH)).when(inventoryService).changeInventory(any());

        // 调用，并断言异常
        assertServiceExceptionCode(() -> movementOrderService.completeMovementOrder(order.getId()),
                INVENTORY_QUANTITY_NOT_ENOUGH);
        // 断言：移库单的状态随事务回滚，仍是草稿状态
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(),
                movementOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testCancelMovementOrder_statusNotPrepare() {
        // mock 数据（已完成的移库单）
        WmsMovementOrderDO order = createMovementOrder(100L, 200L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        movementOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.cancelMovementOrder(order.getId()),
                MOVEMENT_ORDER_STATUS_NOT_PREPARE);
        // 断言：移库单仍是已完成状态
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(),
                movementOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testDeleteMovementOrder_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> movementOrderService.deleteMovementOrder(999L), MOVEMENT_ORDER_NOT_EXISTS);
    }

    @Test
    public void testGetMovementOrderCountByWarehouseId() {
        // mock 数据（100 → 200、300 → 100、300 → 400 各一张，另有一张 100 → 200 已删除）
        movementOrderMapper.insert(createMovementOrder(100L, 200L).setNo("YK001"));
        movementOrderMapper.insert(createMovementOrder(300L, 100L).setNo("YK002"));
        movementOrderMapper.insert(createMovementOrder(300L, 400L).setNo("YK003"));
        WmsMovementOrderDO deletedOrder = createMovementOrder(100L, 200L).setNo("YK004");
        movementOrderMapper.insert(deletedOrder);
        movementOrderMapper.deleteById(deletedOrder.getId());

        // 调用：仓库 100
        long count = movementOrderService.getMovementOrderCountByWarehouseId(100L);
        // 断言：来源仓库或目标仓库是该仓库都统计，已删除的不统计
        assertEquals(2L, count);

        // 调用：仓库 400，只作为目标仓库
        count = movementOrderService.getMovementOrderCountByWarehouseId(400L);
        // 断言
        assertEquals(1L, count);

        // 调用：仓库 500，没有移库单
        count = movementOrderService.getMovementOrderCountByWarehouseId(500L);
        // 断言
        assertEquals(0L, count);
    }

    private static WmsMovementOrderDO createMovementOrder(Long sourceWarehouseId, Long targetWarehouseId) {
        return new WmsMovementOrderDO()
                .setNo("YK202605120001")
                .setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0))
                .setStatus(WmsOrderStatusEnum.PREPARE.getStatus())
                .setSourceWarehouseId(sourceWarehouseId)
                .setTargetWarehouseId(targetWarehouseId)
                .setTotalQuantity(new BigDecimal("2.00"))
                .setTotalPrice(new BigDecimal("20.00"));
    }

    private static WmsMovementOrderDetailDO createMovementOrderDetail(Long orderId, Long skuId,
                                                                      Long sourceWarehouseId, Long targetWarehouseId) {
        return WmsMovementOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .sourceWarehouseId(sourceWarehouseId)
                .targetWarehouseId(targetWarehouseId)
                .quantity(new BigDecimal("2.00"))
                .price(new BigDecimal("20.00"))
                .totalPrice(new BigDecimal("40.00"))
                .build();
    }

    private static WmsMovementOrderSaveReqVO createMovementOrderReqVO(Long sourceWarehouseId, Long targetWarehouseId) {
        return createMovementOrderReqVO(null, sourceWarehouseId, targetWarehouseId);
    }

    private static WmsMovementOrderSaveReqVO createMovementOrderReqVO(Long id, Long sourceWarehouseId,
                                                                      Long targetWarehouseId,
                                                                      WmsMovementOrderDetailSaveReqVO... details) {
        WmsMovementOrderSaveReqVO reqVO = new WmsMovementOrderSaveReqVO();
        reqVO.setId(id);
        reqVO.setNo("YK202605120001");
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setSourceWarehouseId(sourceWarehouseId);
        reqVO.setTargetWarehouseId(targetWarehouseId);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsMovementOrderDetailSaveReqVO createMovementOrderDetailReqVO(Long id, Long skuId,
                                                                                  String quantity, String price) {
        return createMovementOrderDetailReqVO(id, skuId, quantity, price, null);
    }

    private static WmsMovementOrderDetailSaveReqVO createMovementOrderDetailReqVO(Long id, Long skuId,
                                                                                  String quantity, String price,
                                                                                  String totalPrice) {
        WmsMovementOrderDetailSaveReqVO reqVO = new WmsMovementOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setPrice(new BigDecimal(price));
        if (totalPrice != null) {
            reqVO.setTotalPrice(new BigDecimal(totalPrice));
        }
        return reqVO;
    }

}
