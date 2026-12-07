package cn.iocoder.yudao.module.wms.service.order.receipt;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.detail.WmsReceiptOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.order.WmsReceiptOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt.WmsReceiptOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt.WmsReceiptOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.receipt.WmsReceiptOrderDetailMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.order.receipt.WmsReceiptOrderMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsReceiptOrderTypeEnum;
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
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.RECEIPT_ORDER_DETAIL_REQUIRED;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.RECEIPT_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.RECEIPT_ORDER_NO_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.RECEIPT_ORDER_STATUS_NOT_PREPARE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.RECEIPT_ORDER_STATUS_NOT_DELETABLE;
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
 * {@link WmsReceiptOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({WmsReceiptOrderServiceImpl.class, WmsReceiptOrderDetailServiceImpl.class})
public class WmsReceiptOrderServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsReceiptOrderServiceImpl receiptOrderService;

    @Resource
    private WmsReceiptOrderMapper receiptOrderMapper;
    @Resource
    private WmsReceiptOrderDetailMapper receiptOrderDetailMapper;

    @MockBean
    private WmsWarehouseService warehouseService;
    @MockBean
    private WmsMerchantService merchantService;
    @MockBean
    private WmsItemSkuService itemSkuService;
    @MockBean
    private WmsInventoryService inventoryService;

    @Test
    public void testCreateReceiptOrder_calculateTotal() {
        // 准备参数
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderSaveReqVO(null,
                createReceiptOrderDetailReqVO(null, 2001L, "1.50", "10.00", "16.00"),
                createReceiptOrderDetailReqVO(null, 2002L, "2.50", "20.00", "51.00"));

        // 调用
        Long orderId = receiptOrderService.createReceiptOrder(reqVO);
        // 断言
        WmsReceiptOrderDO dbOrder = receiptOrderMapper.selectById(orderId);
        assertNotNull(dbOrder);
        assertEquals(0, new BigDecimal("4.00").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("67.00").compareTo(dbOrder.getTotalPrice()));
        Map<Long, WmsReceiptOrderDetailDO> detailMap = convertMap(
                receiptOrderDetailMapper.selectListByOrderId(orderId), WmsReceiptOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(0, new BigDecimal("16.00").compareTo(detailMap.get(2001L).getTotalPrice()));
    }

    @Test
    public void testUpdateReceiptOrder_calculateTotal() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);
        // 准备参数
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderSaveReqVO(order.getId(),
                createReceiptOrderDetailReqVO(null, 2001L, "3.00", "30.00", "88.00"));

        // 调用
        receiptOrderService.updateReceiptOrder(reqVO);
        // 断言
        WmsReceiptOrderDO dbOrder = receiptOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(0, new BigDecimal("3.00").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("88.00").compareTo(dbOrder.getTotalPrice()));
        List<WmsReceiptOrderDetailDO> details = receiptOrderDetailMapper.selectListByOrderId(order.getId());
        assertEquals(1, details.size());
        assertEquals(0, new BigDecimal("88.00").compareTo(details.get(0).getTotalPrice()));
    }

    @Test
    public void testCompleteReceiptOrder_success() {
        // mock 数据
        Long warehouseId = 100L;
        Long skuId = 200L;
        WmsReceiptOrderDO order = createReceiptOrder(warehouseId);
        receiptOrderMapper.insert(order);
        receiptOrderDetailMapper.insert(createReceiptOrderDetail(order.getId(), skuId, warehouseId));

        // 调用
        receiptOrderService.completeReceiptOrder(order.getId());
        // 断言：入库单
        WmsReceiptOrderDO dbOrder = receiptOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(), dbOrder.getStatus());
        // 断言：库存变更
        ArgumentCaptor<WmsInventoryChangeReqDTO> captor = ArgumentCaptor.forClass(WmsInventoryChangeReqDTO.class);
        verify(inventoryService).changeInventory(captor.capture());
        WmsInventoryChangeReqDTO inventoryReqDTO = captor.getValue();
        assertEquals(order.getId(), inventoryReqDTO.getOrderId());
        assertEquals(order.getNo(), inventoryReqDTO.getOrderNo());
        assertEquals(WmsOrderTypeEnum.RECEIPT.getType(), inventoryReqDTO.getOrderType());
        assertEquals(1, inventoryReqDTO.getItems().size());
        assertEquals(skuId, inventoryReqDTO.getItems().get(0).getSkuId());
        assertEquals(warehouseId, inventoryReqDTO.getItems().get(0).getWarehouseId());
        assertEquals(0, new BigDecimal("2.00").compareTo(inventoryReqDTO.getItems().get(0).getQuantity()));
        assertEquals(0, new BigDecimal("40.00").compareTo(inventoryReqDTO.getItems().get(0).getTotalPrice()));
    }

    @Test
    public void testCompleteReceiptOrder_detailRequired() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderService.completeReceiptOrder(order.getId()),
                RECEIPT_ORDER_DETAIL_REQUIRED);
        // 断言：没有变更库存
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testCompleteReceiptOrder_duplicateComplete() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);
        receiptOrderDetailMapper.insert(createReceiptOrderDetail(order.getId(), 200L, 100L));

        // 调用
        receiptOrderService.completeReceiptOrder(order.getId());

        // 调用，并断言异常：二次完成不能再次写库存
        assertServiceException(() -> receiptOrderService.completeReceiptOrder(order.getId()),
                RECEIPT_ORDER_STATUS_NOT_PREPARE);
        // 断言：只在第一次完成时变更库存
        verify(inventoryService).changeInventory(any());
    }

    @Test
    public void testCancelReceiptOrder_success() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);

        // 调用
        receiptOrderService.cancelReceiptOrder(order.getId());
        // 断言
        WmsReceiptOrderDO dbOrder = receiptOrderMapper.selectById(order.getId());
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.CANCELED.getStatus(), dbOrder.getStatus());
        verify(inventoryService, never()).changeInventory(any());
    }

    @Test
    public void testUpdateByIdAndStatus_statusNotMatch() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);

        // 调用
        int updateCount = receiptOrderMapper.updateByIdAndStatus(order.getId(),
                WmsOrderStatusEnum.FINISHED.getStatus(),
                new WmsReceiptOrderDO().setStatus(WmsOrderStatusEnum.CANCELED.getStatus()));
        // 断言
        assertEquals(0, updateCount);
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(),
                receiptOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testDeleteReceiptOrder_canceled() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L).setStatus(WmsOrderStatusEnum.CANCELED.getStatus());
        receiptOrderMapper.insert(order);
        receiptOrderDetailMapper.insert(createReceiptOrderDetail(order.getId(), 200L, 100L));

        // 调用
        receiptOrderService.deleteReceiptOrder(order.getId());
        // 断言
        assertNull(receiptOrderMapper.selectById(order.getId()));
        assertEquals(0, receiptOrderDetailMapper.selectListByOrderId(order.getId()).size());
    }

    @Test
    public void testDeleteReceiptOrder_finished() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        receiptOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderService.deleteReceiptOrder(order.getId()),
                RECEIPT_ORDER_STATUS_NOT_DELETABLE);
        // 断言：已完成的入库单没有被删除
        assertNotNull(receiptOrderMapper.selectById(order.getId()));
    }

    @Test
    public void testCreateReceiptOrder_detailTotalPriceNull() {
        // 准备参数：第一条明细没有行金额，第二条明细有行金额
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderSaveReqVO(null,
                createReceiptOrderDetailReqVO(null, 2001L, "1.50", "10.00"),
                createReceiptOrderDetailReqVO(null, 2002L, "2.00", "20.00", "50.00"));

        // 调用
        Long orderId = receiptOrderService.createReceiptOrder(reqVO);
        // 断言：新建的入库单是草稿，没有行金额的明细按单价 × 数量计入总金额
        WmsReceiptOrderDO dbOrder = receiptOrderMapper.selectById(orderId);
        assertNotNull(dbOrder);
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(), dbOrder.getStatus());
        assertEquals(0, new BigDecimal("3.50").compareTo(dbOrder.getTotalQuantity()));
        assertEquals(0, new BigDecimal("65.00").compareTo(dbOrder.getTotalPrice()));
        // 断言：明细补全行金额，仓库取入库单上的仓库
        List<WmsReceiptOrderDetailDO> details = receiptOrderDetailMapper.selectListByOrderId(orderId);
        details.sort(Comparator.comparing(WmsReceiptOrderDetailDO::getId));
        assertEquals(2, details.size());
        assertEquals(0, new BigDecimal("15.00").compareTo(details.get(0).getTotalPrice()));
        assertEquals(0, new BigDecimal("50.00").compareTo(details.get(1).getTotalPrice()));
        assertEquals(100L, details.get(0).getWarehouseId());
        // 断言：没有供应商时不校验往来企业
        verify(merchantService, never()).validateSupplierMerchantExists(any());
    }

    @Test
    public void testCreateReceiptOrder_validateSupplier() {
        // 准备参数：带供应商
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderSaveReqVO(null,
                createReceiptOrderDetailReqVO(null, 2001L, "1.00", "10.00"));
        reqVO.setMerchantId(300L);

        // 调用
        Long orderId = receiptOrderService.createReceiptOrder(reqVO);
        // 断言：按供应商校验往来企业，并保存到入库单
        verify(merchantService).validateSupplierMerchantExists(300L);
        verify(merchantService, never()).validateCustomerMerchantExists(any());
        assertEquals(300L, receiptOrderMapper.selectById(orderId).getMerchantId());
    }

    @Test
    public void testCreateReceiptOrder_noDuplicate() {
        // mock 数据
        receiptOrderMapper.insert(createReceiptOrder(100L));
        // 准备参数：单号和已有的入库单相同
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderSaveReqVO(null,
                createReceiptOrderDetailReqVO(null, 2001L, "1.00", "10.00"));

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderService.createReceiptOrder(reqVO), RECEIPT_ORDER_NO_DUPLICATE);
        // 断言：没有新增入库单
        assertEquals(1L, receiptOrderMapper.selectCount());
    }

    @Test
    public void testUpdateReceiptOrder_statusNotPrepare() {
        // mock 数据（已完成的入库单）
        WmsReceiptOrderDO order = createReceiptOrder(100L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        receiptOrderMapper.insert(order);
        // 准备参数
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderSaveReqVO(order.getId(),
                createReceiptOrderDetailReqVO(null, 2001L, "3.00", "30.00"));

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderService.updateReceiptOrder(reqVO), RECEIPT_ORDER_STATUS_NOT_PREPARE);
        // 断言：入库单没有被修改，也没有写入明细
        assertEquals(0, new BigDecimal("2.00").compareTo(
                receiptOrderMapper.selectById(order.getId()).getTotalQuantity()));
        assertEquals(0, receiptOrderDetailMapper.selectListByOrderId(order.getId()).size());
    }

    @Test
    public void testCompleteReceiptOrder_detailTotalPriceNull() {
        // mock 数据（明细没有行金额）
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);
        receiptOrderDetailMapper.insert(createReceiptOrderDetail(order.getId(), 200L, 100L).setTotalPrice(null));

        // 调用
        receiptOrderService.completeReceiptOrder(order.getId());
        // 断言：库存变更的数量是正数，金额按单价 × 数量计算
        ArgumentCaptor<WmsInventoryChangeReqDTO> captor = ArgumentCaptor.forClass(WmsInventoryChangeReqDTO.class);
        verify(inventoryService).changeInventory(captor.capture());
        WmsInventoryChangeReqDTO.Item item = captor.getValue().getItems().get(0);
        assertEquals(0, new BigDecimal("2.00").compareTo(item.getQuantity()));
        assertEquals(0, new BigDecimal("20.00").compareTo(item.getPrice()));
        assertEquals(0, new BigDecimal("40.00").compareTo(item.getTotalPrice()));
    }

    @Test
    public void testCompleteReceiptOrder_changeInventoryFailed() {
        // mock 数据
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);
        receiptOrderDetailMapper.insert(createReceiptOrderDetail(order.getId(), 200L, 100L));
        // mock 方法（库存变更失败）
        doThrow(new ServiceException(INVENTORY_QUANTITY_NOT_ENOUGH)).when(inventoryService).changeInventory(any());

        // 调用，并断言异常
        assertServiceExceptionCode(() -> receiptOrderService.completeReceiptOrder(order.getId()),
                INVENTORY_QUANTITY_NOT_ENOUGH);
        // 断言：入库单的状态随事务回滚，仍是草稿状态
        assertEquals(WmsOrderStatusEnum.PREPARE.getStatus(),
                receiptOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testCancelReceiptOrder_statusNotPrepare() {
        // mock 数据（已完成的入库单）
        WmsReceiptOrderDO order = createReceiptOrder(100L).setStatus(WmsOrderStatusEnum.FINISHED.getStatus());
        receiptOrderMapper.insert(order);

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderService.cancelReceiptOrder(order.getId()),
                RECEIPT_ORDER_STATUS_NOT_PREPARE);
        // 断言：入库单仍是已完成状态
        assertEquals(WmsOrderStatusEnum.FINISHED.getStatus(),
                receiptOrderMapper.selectById(order.getId()).getStatus());
    }

    @Test
    public void testDeleteReceiptOrder_prepare() {
        // mock 数据（草稿入库单和它的明细，以及另一张入库单的明细）
        WmsReceiptOrderDO order = createReceiptOrder(100L);
        receiptOrderMapper.insert(order);
        receiptOrderDetailMapper.insert(createReceiptOrderDetail(order.getId(), 200L, 100L));
        WmsReceiptOrderDetailDO otherDetail = createReceiptOrderDetail(order.getId() + 1, 200L, 100L);
        receiptOrderDetailMapper.insert(otherDetail);

        // 调用
        receiptOrderService.deleteReceiptOrder(order.getId());
        // 断言：只删除这张入库单和它的明细
        assertNull(receiptOrderMapper.selectById(order.getId()));
        assertEquals(0, receiptOrderDetailMapper.selectListByOrderId(order.getId()).size());
        assertNotNull(receiptOrderDetailMapper.selectById(otherDetail.getId()));
    }

    @Test
    public void testDeleteReceiptOrder_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> receiptOrderService.deleteReceiptOrder(999L), RECEIPT_ORDER_NOT_EXISTS);
    }

    private static WmsReceiptOrderDO createReceiptOrder(Long warehouseId) {
        return new WmsReceiptOrderDO()
                .setNo("RK202605120001")
                .setType(WmsReceiptOrderTypeEnum.PURCHASE.getType())
                .setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0))
                .setStatus(WmsOrderStatusEnum.PREPARE.getStatus())
                .setWarehouseId(warehouseId)
                .setTotalQuantity(new BigDecimal("2.00"))
                .setTotalPrice(new BigDecimal("20.00"));
    }

    private static WmsReceiptOrderSaveReqVO createReceiptOrderSaveReqVO(Long id,
                                                                        WmsReceiptOrderDetailSaveReqVO... details) {
        WmsReceiptOrderSaveReqVO reqVO = new WmsReceiptOrderSaveReqVO();
        reqVO.setId(id);
        reqVO.setNo("RK202605120001");
        reqVO.setType(WmsReceiptOrderTypeEnum.PURCHASE.getType());
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setWarehouseId(100L);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsReceiptOrderDetailSaveReqVO createReceiptOrderDetailReqVO(Long id, Long skuId,
                                                                                String quantity, String price) {
        return createReceiptOrderDetailReqVO(id, skuId, quantity, price, null);
    }

    private static WmsReceiptOrderDetailSaveReqVO createReceiptOrderDetailReqVO(Long id, Long skuId,
                                                                                String quantity, String price,
                                                                                String totalPrice) {
        WmsReceiptOrderDetailSaveReqVO reqVO = new WmsReceiptOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setPrice(new BigDecimal(price));
        if (totalPrice != null) {
            reqVO.setTotalPrice(new BigDecimal(totalPrice));
        }
        return reqVO;
    }

    private static WmsReceiptOrderDetailDO createReceiptOrderDetail(Long orderId, Long skuId, Long warehouseId) {
        return WmsReceiptOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .warehouseId(warehouseId)
                .quantity(new BigDecimal("2.00"))
                .price(new BigDecimal("20.00"))
                .totalPrice(new BigDecimal("40.00"))
                .build();
    }

}
