package cn.iocoder.yudao.module.wms.service.order.shipment;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.shipment.vo.detail.WmsShipmentOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.shipment.vo.order.WmsShipmentOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.shipment.WmsShipmentOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.shipment.WmsShipmentOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.shipment.WmsShipmentOrderDetailMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.shipment.WmsShipmentOrderMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsShipmentOrderTypeEnum;
import cn.iocoder.yudao.module.wms.service.inventory.WmsInventoryService;
import cn.iocoder.yudao.module.wms.service.inventory.dto.WmsInventoryChangeReqDTO;
import cn.iocoder.yudao.module.wms.service.md.item.WmsItemSkuService;
import cn.iocoder.yudao.module.wms.service.md.merchant.WmsMerchantService;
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
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.SHIPMENT_ORDER_DETAIL_REQUIRED;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.SHIPMENT_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.SHIPMENT_ORDER_NO_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.SHIPMENT_ORDER_STATUS_NOT_DELETABLE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.SHIPMENT_ORDER_STATUS_NOT_PREPARE;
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
 * {@link WmsShipmentOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({WmsShipmentOrderServiceImpl.class, WmsShipmentOrderDetailServiceImpl.class})
public class WmsShipmentOrderServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsShipmentOrderServiceImpl shipmentOrderService;

    @Resource
    private WmsShipmentOrderMapper shipmentOrderMapper;
    @Resource
    private WmsShipmentOrderDetailMapper shipmentOrderDetailMapper;

    @MockBean
    private WmsWarehouseService warehouseService;
    @MockBean
    private WmsMerchantService merchantService;
    @MockBean
    private WmsItemSkuService itemSkuService;
    @MockBean
    private WmsInventoryService inventoryService;

    @Test
    public void testCreateShipmentOrder_calculateTotal() {
        // 准备参数
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderSaveReqVO(null,
                createShipmentOrderDetailReqVO(null, 2001L, "1.50", "10.00", "16.00"),
                createShipmentOrderDetailReqVO(null, 2002L, "2.50", "20.00", "51.00"));

        // 调用
        Long orderId = shipmentOrderService.createShipmentOrder(reqVO);
        // 断言
        WmsShipmentOrderDO dbOrder = shipmentOrderMapper.selectById(orderId);
        assertNotNull(dbOrder);
        assertEquals(0, new BigDecimal("4.00").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("67.00").compareTo(dbOrder.getTotalPrice()));
        Map<Long, WmsShipmentOrderDetailDO> detailMap = convertMap(
                shipmentOrderDetailMapper.selectListByOrderId(orderId), WmsShipmentOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(0, new BigDecimal("16.00").compareTo(detailMap.get(2001L).getTotalPrice()));
    }

    @Test
    public void testUpdateShipmentOrder_calculateTotal() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);
        // 准备参数
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderSaveReqVO(order.getId(),
                createShipmentOrderDetailReqVO(null, 2001L, "3.00", "30.00", "88.00"));

        // 调用
        shipmentOrderService.updateShipmentOrder(reqVO);
        // 断言
        WmsShipmentOrderDO dbOrder = shipmentOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(0, new BigDecimal("3.00").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("88.00").compareTo(dbOrder.getTotalPrice()));
        List<WmsShipmentOrderDetailDO> details = shipmentOrderDetailMapper.selectListByOrderId(order.getId());
        assertEquals(1, details.size());
        assertEquals(0, new BigDecimal("88.00").compareTo(details.get(0).getTotalPrice()));
    }

    @Test
    public void testCompleteShipmentOrder_success() {
        // mock 数据
        Long warehouseId = 100L;
        Long skuId = 200L;
        WmsShipmentOrderDO order = createShipmentOrder(warehouseId);
        shipmentOrderMapper.insert(order);
        shipmentOrderDetailMapper.insert(createShipmentOrderDetail(order.getId(), skuId, warehouseId));

        // 调用
        shipmentOrderService.completeShipmentOrder(order.getId());
        // 断言：出库单
        WmsShipmentOrderDO dbOrder = shipmentOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(), dbOrder.getStatus());
        // 断言：库存变更
        ArgumentCaptor<WmsInventoryChangeReqDTO> captor = ArgumentCaptor.forClass(WmsInventoryChangeReqDTO.class);
        verify(inventoryService).changeInventory(captor.capture());
        WmsInventoryChangeReqDTO inventoryReqDTO = captor.getValue();
        assertEquals(order.getId(), inventoryReqDTO.getOrderId());
        assertEquals(order.getNo(), inventoryReqDTO.getOrderNo());
        assertEquals(WmsOrderTypeEnum.SHIPMENT.getType(), inventoryReqDTO.getOrderType());
        assertEquals(1, inventoryReqDTO.getItems().size());
        assertEquals(skuId, inventoryReqDTO.getItems().get(0).getSkuId());
        assertEquals(warehouseId, inventoryReqDTO.getItems().get(0).getWarehouseId());
        assertEquals(0, new BigDecimal("-2.00").compareTo(inventoryReqDTO.getItems().get(0).getQuantity()));
        assertEquals(0, new BigDecimal("-40.00").compareTo(inventoryReqDTO.getItems().get(0).getTotalPrice()));
    }

    @Test
    public void testCompleteShipmentOrder_detailRequired() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderService.completeShipmentOrder(order.getId()),
                SHIPMENT_ORDER_DETAIL_REQUIRED);
        // 断言：没有变更库存
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testCompleteShipmentOrder_duplicateComplete() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);
        shipmentOrderDetailMapper.insert(createShipmentOrderDetail(order.getId(), 200L, 100L));

        // 调用
        shipmentOrderService.completeShipmentOrder(order.getId());

        // 调用，并断言异常：二次完成不能再次写库存
        assertServiceException(() -> shipmentOrderService.completeShipmentOrder(order.getId()),
                SHIPMENT_ORDER_STATUS_NOT_PREPARE);
        // 断言：只在第一次完成时变更库存
        verify(inventoryService).changeInventory(any());
    }

    @Test
    public void testCancelShipmentOrder_success() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);

        // 调用
        shipmentOrderService.cancelShipmentOrder(order.getId());
        // 断言
        WmsShipmentOrderDO dbOrder = shipmentOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.CANCELED.getStatus(), dbOrder.getStatus());
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testUpdateByIdAndStatus_statusNotMatch() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);

        // 调用
        int updateCount = shipmentOrderMapper.updateByIdAndStatus(order.getId(),
                WmsOrderStatusEnum.FINISHED.getStatus(),
                new WmsShipmentOrderDO().setStatus(WmsOrderStatusEnum.CANCELED.getStatus()));
        // 断言
        assertEquals(0, updateCount);
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(),
                shipmentOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testDeleteShipmentOrder_canceled() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L).setStatus(WmsOrderStatusEnum.CANCELED.getStatus());
        shipmentOrderMapper.insert(order);
        shipmentOrderDetailMapper.insert(createShipmentOrderDetail(order.getId(), 200L, 100L));

        // 调用
        shipmentOrderService.deleteShipmentOrder(order.getId());
        // 断言
        assertNull(shipmentOrderMapper.selectById(order.getId()));
        assertEquals(0, shipmentOrderDetailMapper.selectListByOrderId(order.getId()).size());
    }

    @Test
    public void testDeleteShipmentOrder_finished() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        shipmentOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderService.deleteShipmentOrder(order.getId()),
                SHIPMENT_ORDER_STATUS_NOT_DELETABLE);
        // 断言：已完成的出库单没有被删除
        assertNotNull(shipmentOrderMapper.selectById(order.getId()));
    }

    @Test
    public void testCreateShipmentOrder_detailTotalPriceNull() {
        // 准备参数：第一条明细没有行金额，第二条明细有行金额
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderSaveReqVO(null,
                createShipmentOrderDetailReqVO(null, 2001L, "1.50", "10.00"),
                createShipmentOrderDetailReqVO(null, 2002L, "2.00", "20.00", "50.00"));

        // 调用
        Long orderId = shipmentOrderService.createShipmentOrder(reqVO);
        // 断言：新建的出库单是草稿，没有行金额的明细按单价 × 数量计入总金额
        WmsShipmentOrderDO dbOrder = shipmentOrderMapper.selectById(orderId);
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(), dbOrder.getStatus());
        assertEquals(0, new BigDecimal("3.50").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("65.00").compareTo(dbOrder.getTotalPrice()));
        // 断言：明细补全行金额，仓库取出库单上的仓库
        List<WmsShipmentOrderDetailDO> details = shipmentOrderDetailMapper.selectListByOrderId(orderId);
        details.sort(Comparator.comparing(WmsShipmentOrderDetailDO::getId));
        assertEquals(2, details.size());
        assertEquals(0, new BigDecimal("15.00").compareTo(details.get(0).getTotalPrice()));
        assertEquals(0, new BigDecimal("50.00").compareTo(details.get(1).getTotalPrice()));
        assertEquals(100L, details.get(0).getWarehouseId());
        // 断言：没有客户时不校验往来企业
        verify(merchantService, never()).validateCustomerMerchantExists(any());
    }

    @Test
    public void testCreateShipmentOrder_validateCustomer() {
        // 准备参数：带客户
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderSaveReqVO(null,
                createShipmentOrderDetailReqVO(null, 2001L, "1.00", "10.00"));
        reqVO.setMerchantId(300L);

        // 调用
        Long orderId = shipmentOrderService.createShipmentOrder(reqVO);
        // 断言：按客户校验往来企业，并保存到出库单
        verify(merchantService).validateCustomerMerchantExists(300L);
        verify(merchantService, never()).validateSupplierMerchantExists(any());
        assertEquals(300L, shipmentOrderMapper.selectById(orderId).getMerchantId());
    }

    @Test
    public void testCreateShipmentOrder_noDuplicate() {
        // mock 数据
        shipmentOrderMapper.insert(createShipmentOrder(100L));
        // 准备参数：单号和已有的出库单相同
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderSaveReqVO(null,
                createShipmentOrderDetailReqVO(null, 2001L, "1.00", "10.00"));

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderService.createShipmentOrder(reqVO), SHIPMENT_ORDER_NO_DUPLICATE);
        // 断言：没有新增出库单
        assertEquals(1L, shipmentOrderMapper.selectCount());
    }

    @Test
    public void testUpdateShipmentOrder_statusNotPrepare() {
        // mock 数据（已完成的出库单）
        WmsShipmentOrderDO order = createShipmentOrder(100L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        shipmentOrderMapper.insert(order);
        // 准备参数
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderSaveReqVO(order.getId(),
                createShipmentOrderDetailReqVO(null, 2001L, "3.00", "30.00"));

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderService.updateShipmentOrder(reqVO), SHIPMENT_ORDER_STATUS_NOT_PREPARE);
        // 断言：出库单没有被修改，也没有写入明细
        assertEquals(0, new BigDecimal("2.00").compareTo(
                shipmentOrderMapper.selectById(order.getId()).getTotalQuantity()));
        assertEquals(0, shipmentOrderDetailMapper.selectListByOrderId(order.getId()).size());
    }

    @Test
    public void testCompleteShipmentOrder_detailTotalPriceNull() {
        // mock 数据（明细没有行金额）
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);
        shipmentOrderDetailMapper.insert(createShipmentOrderDetail(order.getId(), 200L, 100L).setTotalPrice(null));

        // 调用
        shipmentOrderService.completeShipmentOrder(order.getId());
        // 断言：库存变更的数量、金额都是负数，金额按单价 × 数量计算，单价保持正数
        ArgumentCaptor<WmsInventoryChangeReqDTO> captor = ArgumentCaptor.forClass(WmsInventoryChangeReqDTO.class);
        verify(inventoryService).changeInventory(captor.capture());
        WmsInventoryChangeReqDTO.Item item = captor.getValue().getItems().get(0);
        assertEquals(0, new BigDecimal("-2.00").compareTo(item.getQuantity()));
        assertEquals(0, new BigDecimal("20.00").compareTo(item.getPrice()));
        assertEquals(0, new BigDecimal("-40.00").compareTo(item.getTotalPrice()));
    }

    @Test
    public void testCompleteShipmentOrder_inventoryNotEnough() {
        // mock 数据
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);
        shipmentOrderDetailMapper.insert(createShipmentOrderDetail(order.getId(), 200L, 100L));
        // mock 方法（库存不足）
        doThrow(new ServiceException(INVENTORY_QUANTITY_NOT_ENOUGH)).when(inventoryService).changeInventory(any());

        // 调用，并断言异常
        assertServiceExceptionCode(() -> shipmentOrderService.completeShipmentOrder(order.getId()),
                INVENTORY_QUANTITY_NOT_ENOUGH);
        // 断言：出库单的状态随事务回滚，仍是草稿状态
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(),
                shipmentOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testCancelShipmentOrder_statusNotPrepare() {
        // mock 数据（已完成的出库单）
        WmsShipmentOrderDO order = createShipmentOrder(100L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        shipmentOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderService.cancelShipmentOrder(order.getId()),
                SHIPMENT_ORDER_STATUS_NOT_PREPARE);
        // 断言：出库单仍是已完成状态
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(),
                shipmentOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testDeleteShipmentOrder_prepare() {
        // mock 数据（草稿出库单和它的明细，以及另一张出库单的明细）
        WmsShipmentOrderDO order = createShipmentOrder(100L);
        shipmentOrderMapper.insert(order);
        shipmentOrderDetailMapper.insert(createShipmentOrderDetail(order.getId(), 200L, 100L));
        WmsShipmentOrderDetailDO otherDetail = createShipmentOrderDetail(order.getId() + 1, 200L, 100L);
        shipmentOrderDetailMapper.insert(otherDetail);

        // 调用
        shipmentOrderService.deleteShipmentOrder(order.getId());
        // 断言：只删除这张出库单和它的明细
        assertNull(shipmentOrderMapper.selectById(order.getId()));
        assertEquals(0, shipmentOrderDetailMapper.selectListByOrderId(order.getId()).size());
        assertNotNull(shipmentOrderDetailMapper.selectById(otherDetail.getId()));
    }

    @Test
    public void testDeleteShipmentOrder_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderService.deleteShipmentOrder(999L), SHIPMENT_ORDER_NOT_EXISTS);
    }

    private static WmsShipmentOrderDO createShipmentOrder(Long warehouseId) {
        return new WmsShipmentOrderDO()
                .setNo("CK202605120001")
                .setType(WmsShipmentOrderTypeEnum.SALE.getType())
                .setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0))
                .setStatus(WmsOrderStatusEnum.PREPARE.getStatus())
                .setWarehouseId(warehouseId)
                .setTotalQuantity(new BigDecimal("2.00"))
                .setTotalPrice(new BigDecimal("20.00"));
    }

    private static WmsShipmentOrderSaveReqVO createShipmentOrderSaveReqVO(Long id,
                                                                          WmsShipmentOrderDetailSaveReqVO... details) {
        WmsShipmentOrderSaveReqVO reqVO = new WmsShipmentOrderSaveReqVO();
        reqVO.setId(id);
        reqVO.setNo("CK202605120001");
        reqVO.setType(WmsShipmentOrderTypeEnum.SALE.getType());
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setWarehouseId(100L);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsShipmentOrderDetailSaveReqVO createShipmentOrderDetailReqVO(Long id, Long skuId,
                                                                                  String quantity, String price) {
        return createShipmentOrderDetailReqVO(id, skuId, quantity, price, null);
    }

    private static WmsShipmentOrderDetailSaveReqVO createShipmentOrderDetailReqVO(Long id, Long skuId,
                                                                                  String quantity, String price,
                                                                                  String totalPrice) {
        WmsShipmentOrderDetailSaveReqVO reqVO = new WmsShipmentOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setPrice(new BigDecimal(price));
        if (totalPrice != null) {
            reqVO.setTotalPrice(new BigDecimal(totalPrice));
        }
        return reqVO;
    }

    private static WmsShipmentOrderDetailDO createShipmentOrderDetail(Long orderId, Long skuId, Long warehouseId) {
        return WmsShipmentOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .warehouseId(warehouseId)
                .quantity(new BigDecimal("2.00"))
                .price(new BigDecimal("20.00"))
                .totalPrice(new BigDecimal("40.00"))
                .build();
    }

}
