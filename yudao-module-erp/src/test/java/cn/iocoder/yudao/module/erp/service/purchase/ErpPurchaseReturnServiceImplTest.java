package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.returns.ErpPurchaseReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockRecordService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockRecordCreateReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpPurchaseReturnServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpPurchaseReturnServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpPurchaseReturnServiceImpl purchaseReturnService;

    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpStockRecordService stockRecordService;

    @Captor
    private ArgumentCaptor<List<ErpPurchaseReturnItemDO>> itemsCaptor;

    @Test
    public void testValidatePurchaseReturnItems_warehouseNotEnable() {
        // 准备参数
        List<ErpPurchaseReturnSaveReqVO.Item> items = Collections.singletonList(
                new ErpPurchaseReturnSaveReqVO.Item().setProductId(1000L).setWarehouseId(2L));
        // mock 方法（仓库已停用）
        when(warehouseService.validateWarehouseList(Collections.singleton(2L)))
                .thenThrow(exception(WAREHOUSE_NOT_ENABLE, "原料仓"));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.validatePurchaseReturnItems(items),
                WAREHOUSE_NOT_ENABLE, "原料仓");
    }

    @Test
    public void testCreatePurchaseReturn_success() {
        // 准备参数
        ErpPurchaseReturnSaveReqVO reqVO = new ErpPurchaseReturnSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setOtherPrice(new BigDecimal("1"))
                .setItems(Collections.singletonList(new ErpPurchaseReturnSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("2")).setTaxPercent(new BigDecimal("10"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(
                new ErpPurchaseOrderDO().setId(10L).setNo("CGDD001").setSupplierId(60L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_RETURN_NO_PREFIX)).thenReturn("CGTH001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpPurchaseReturnDO>getArgument(0).setId(1L);
            return 1;
        }).when(purchaseReturnMapper).insert(any(ErpPurchaseReturnDO.class));

        // 调用
        Long id = purchaseReturnService.createPurchaseReturn(reqVO);
        // 断言：校验结算账户
        assertEquals(1L, id);
        verify(accountService).validateAccount(20L);
        // 断言：校验退货项与订单项匹配
        verify(purchaseOrderService).validatePurchaseOrderItemList(10L, Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：退货单的单号、状态、来源订单与金额（20.00 + 2.00 税额 + 1 其它费用）
        ArgumentCaptor<ErpPurchaseReturnDO> purchaseReturnCaptor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).insert(purchaseReturnCaptor.capture());
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnCaptor.getValue();
        assertEquals("CGTH001", purchaseReturn.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), purchaseReturn.getStatus());
        assertEquals("CGDD001", purchaseReturn.getOrderNo());
        assertEquals(60L, purchaseReturn.getSupplierId());
        assertEquals(new BigDecimal("0.00"), purchaseReturn.getDiscountPrice());
        assertEquals(new BigDecimal("23.00"), purchaseReturn.getTotalPrice());
        // 断言：退货项的单位取自产品，金额、税额由后端计算
        verify(purchaseReturnItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(1, itemsCaptor.getValue().size());
        ErpPurchaseReturnItemDO item = itemsCaptor.getValue().get(0);
        assertEquals(1L, item.getReturnId());
        assertEquals(7L, item.getProductUnitId());
        assertEquals(new BigDecimal("20.00"), item.getTotalPrice());
        assertEquals(new BigDecimal("2.00"), item.getTaxPrice());
    }

    @Test
    public void testCreatePurchaseReturn_otherPriceNull() {
        // 准备参数：不传优惠率、其它费用
        ErpPurchaseReturnSaveReqVO reqVO = new ErpPurchaseReturnSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpPurchaseReturnSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("2")).setTaxPercent(new BigDecimal("10"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_RETURN_NO_PREFIX)).thenReturn("CGTH001");

        // 调用
        purchaseReturnService.createPurchaseReturn(reqVO);
        // 断言：优惠率、其它费用按 0 落库，总金额 = 20.00 + 2.00 税额
        ArgumentCaptor<ErpPurchaseReturnDO> purchaseReturnCaptor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).insert(purchaseReturnCaptor.capture());
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnCaptor.getValue();
        assertEquals(BigDecimal.ZERO, purchaseReturn.getDiscountPercent());
        assertEquals(BigDecimal.ZERO, purchaseReturn.getOtherPrice());
        assertEquals(new BigDecimal("0.00"), purchaseReturn.getDiscountPrice());
        assertEquals(new BigDecimal("22.00"), purchaseReturn.getTotalPrice());
    }

    @Test
    public void testCreatePurchaseReturn_splitOrderItem() {
        // 准备参数：同一订单项从两个仓库退货
        ErpPurchaseReturnSaveReqVO reqVO = new ErpPurchaseReturnSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Arrays.asList(
                        new ErpPurchaseReturnSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(2L)
                                .setProductId(1000L).setCount(new BigDecimal("1")),
                        new ErpPurchaseReturnSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(3L)
                                .setProductId(1000L).setCount(new BigDecimal("2"))));
        // mock 方法（采购订单、产品、单号）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_RETURN_NO_PREFIX)).thenReturn("CGTH001");

        // 调用
        purchaseReturnService.createPurchaseReturn(reqVO);
        // 断言：两条退货项都参与校验
        verify(purchaseOrderService).validatePurchaseOrderItemList(10L, Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：两条退货项都保留
        verify(purchaseReturnItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpPurchaseReturnItemDO> items = itemsCaptor.getValue();
        assertEquals(Arrays.asList(101L, 101L), convertList(items, ErpPurchaseReturnItemDO::getOrderItemId));
        assertEquals(Arrays.asList(2L, 3L), convertList(items, ErpPurchaseReturnItemDO::getWarehouseId));
    }

    @Test
    public void testCreatePurchaseReturn_orderItemNotBelong() {
        // 准备参数：订单项 201 不属于采购订单 10
        ErpPurchaseReturnSaveReqVO reqVO = new ErpPurchaseReturnSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpPurchaseReturnSaveReqVO.Item().setOrderItemId(201L)
                        .setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("1"))));
        // mock 方法（采购订单、产品）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        // mock 方法（订单项不属于所选订单）
        doThrow(exception(PURCHASE_ORDER_ITEM_NOT_BELONG, 201L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(201L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.createPurchaseReturn(reqVO),
                PURCHASE_ORDER_ITEM_NOT_BELONG, 201L);
        // 断言：没有插入退货单
        verify(purchaseReturnMapper, never()).insert(any(ErpPurchaseReturnDO.class));
    }

    @Test
    public void testUpdatePurchaseReturn_orderItemProductNotMatch() {
        // 准备参数：产品 1001 与订单项 101 的产品不一致
        ErpPurchaseReturnSaveReqVO reqVO = new ErpPurchaseReturnSaveReqVO().setId(1L).setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpPurchaseReturnSaveReqVO.Item().setId(100L)
                        .setOrderItemId(101L).setWarehouseId(2L).setProductId(1001L).setCount(new BigDecimal("1"))));
        // mock 方法（未审核的退货单、采购订单、产品）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(new ErpPurchaseOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1001L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1001L).setUnitId(7L)));
        // mock 方法（产品与订单项不一致）
        doThrow(exception(PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(101L).setProductId(1001L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturn(reqVO),
                PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L);
        // 断言：退货单不更新
        verify(purchaseReturnMapper, never()).updateById(any(ErpPurchaseReturnDO.class));
    }

    @Test
    public void testUpdatePurchaseReturnStatus_approve() {
        // mock 方法（未审核的退货单、退货项）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L).setNo("CGTH001")
                .setOrderId(10L).setStatus(ErpAuditStatus.PROCESS.getStatus()).setRefundPrice(BigDecimal.ZERO));
        when(purchaseReturnMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any()))
                .thenReturn(1);
        when(purchaseReturnItemMapper.selectListByReturnId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnItemDO().setId(11L).setReturnId(1L).setOrderItemId(101L).setProductId(1000L)
                        .setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        purchaseReturnService.updatePurchaseReturnStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpPurchaseReturnDO> updateCaptor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()),
                updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：审核时重新校验采购订单已审核，且已保存的退货项与订单项匹配
        verify(purchaseOrderService).validatePurchaseOrder(10L);
        verify(purchaseOrderService).validatePurchaseOrderItemList(10L, Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：审核时退货出库，扣减库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType(), 1L, 11L, "CGTH001"));
    }

    @Test
    public void testUpdatePurchaseReturnStatus_approveOrderNotApprove() {
        // mock 方法（未审核的退货单，采购订单已被反审核）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenThrow(exception(PURCHASE_ORDER_NOT_APPROVE));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturnStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), PURCHASE_ORDER_NOT_APPROVE);
        // 断言：状态、库存都不变
        verify(purchaseReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseReturnStatus_approveOrderItemDeleted() {
        // mock 方法（未审核的退货单，退货项关联的订单项 101 已被删除）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseReturnItemMapper.selectListByReturnId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnItemDO().setId(11L).setReturnId(1L).setOrderItemId(101L).setProductId(1000L)));
        doThrow(exception(PURCHASE_ORDER_ITEM_NOT_BELONG, 101L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturnStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), PURCHASE_ORDER_ITEM_NOT_BELONG, 101L);
        // 断言：状态、库存都不变
        verify(purchaseReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseReturnStatus_approveProductNotMatch() {
        // mock 方法（未审核的退货单，订单项 101 的产品已改为 1001）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseReturnItemMapper.selectListByReturnId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnItemDO().setId(11L).setReturnId(1L).setOrderItemId(101L).setProductId(1000L)));
        doThrow(exception(PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L)).when(purchaseOrderService)
                .validatePurchaseOrderItemList(10L, Collections.singletonList(
                        new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturnStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L);
        // 断言：状态、库存都不变
        verify(purchaseReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseReturnStatus_process() {
        // mock 方法（已审核、未退款的退货单、退货项）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L).setNo("CGTH001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setRefundPrice(BigDecimal.ZERO));
        when(purchaseReturnMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any()))
                .thenReturn(1);
        when(purchaseReturnItemMapper.selectListByReturnId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnItemDO().setId(11L).setReturnId(1L).setProductId(1000L).setWarehouseId(2L)
                        .setCount(new BigDecimal("3"))));

        // 调用
        purchaseReturnService.updatePurchaseReturnStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核不校验采购订单和订单项，退货项没有关联订单项的历史单据也能冲回
        verify(purchaseOrderService, never()).validatePurchaseOrder(any());
        verify(purchaseOrderService, never()).validatePurchaseOrderItemList(any(), any());
        // 断言：反审核时加回库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.PURCHASE_RETURN_CANCEL.getType(), 1L, 11L, "CGTH001"));
    }

    @Test
    public void testUpdatePurchaseReturnStatus_sameStatus() {
        // mock 方法（已审核的退货单）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setRefundPrice(BigDecimal.ZERO));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturnStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), PURCHASE_RETURN_APPROVE_FAIL);
        // 断言：状态、库存都不变
        verify(purchaseReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseReturnStatus_processExistsRefund() {
        // mock 方法（已审核、已退款的退货单）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setRefundPrice(new BigDecimal("0.01")));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturnStatus(1L,
                ErpAuditStatus.PROCESS.getStatus()), PURCHASE_RETURN_PROCESS_FAIL_EXISTS_REFUND);
        // 断言：状态、库存都不变
        verify(purchaseReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdatePurchaseReturnRefundPrice_sameValueDifferentScale() {
        // mock 方法（退货单）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setRefundPrice(new BigDecimal("1.0")));

        // 调用
        purchaseReturnService.updatePurchaseReturnRefundPrice(1L, new BigDecimal("1.00"));
        // 断言：金额未变化，不更新
        verify(purchaseReturnMapper, never()).updateById(any(ErpPurchaseReturnDO.class));
    }

    @Test
    public void testUpdatePurchaseReturnRefundPrice_changed() {
        // mock 方法（退货单）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setRefundPrice(new BigDecimal("1.0")));

        // 调用
        purchaseReturnService.updatePurchaseReturnRefundPrice(1L, new BigDecimal("10.00"));
        // 断言
        ArgumentCaptor<ErpPurchaseReturnDO> captor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(new BigDecimal("10.00"), captor.getValue().getRefundPrice());
    }

    @Test
    public void testUpdatePurchaseReturnRefundPrice_exceed() {
        // mock 方法（退货单）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setRefundPrice(new BigDecimal("1.0")));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.updatePurchaseReturnRefundPrice(1L, new BigDecimal("10.01")),
                PURCHASE_RETURN_FAIL_REFUND_PRICE_EXCEED, new BigDecimal("10.01"), new BigDecimal("10.00"));
        // 断言：退款金额不更新
        verify(purchaseReturnMapper, never()).updateById(any(ErpPurchaseReturnDO.class));
    }

    @Test
    public void testDeletePurchaseReturnList_success() {
        // mock 方法（未审核的退货单）
        when(purchaseReturnMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnDO().setId(1L).setOrderId(10L).setStatus(ErpAuditStatus.PROCESS.getStatus())));
        // mock 方法（删除后，采购订单下只剩已审核的退货单 2，订单项 101 已退货 2 个）
        when(purchaseReturnMapper.selectListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnDO().setId(2L).setStatus(ErpAuditStatus.APPROVE.getStatus())));
        Map<Long, BigDecimal> returnCountMap = Collections.singletonMap(101L, new BigDecimal("2"));
        when(purchaseReturnItemMapper.selectOrderItemCountSumMapByReturnIds(Collections.singletonList(2L)))
                .thenReturn(returnCountMap);

        // 调用
        purchaseReturnService.deletePurchaseReturnList(Collections.singletonList(1L));
        // 断言：删除退货单、退货项，并按剩下的退货单重新汇总采购订单的退货数量
        verify(purchaseReturnMapper).deleteById(1L);
        verify(purchaseReturnItemMapper).deleteListByReturnId(1L);
        verify(purchaseOrderService).updatePurchaseOrderReturnCount(10L, returnCountMap);
    }

    @Test
    public void testDeletePurchaseReturnList_approve() {
        // mock 方法（已审核的退货单）
        when(purchaseReturnMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpPurchaseReturnDO().setId(1L).setNo("CGTH001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.deletePurchaseReturnList(Collections.singletonList(1L)),
                PURCHASE_RETURN_DELETE_FAIL_APPROVE, "CGTH001");
        // 断言：不删除
        verify(purchaseReturnMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testValidatePurchaseReturn_notApprove() {
        // mock 方法（未审核的退货单）
        when(purchaseReturnMapper.selectById(1L)).thenReturn(new ErpPurchaseReturnDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> purchaseReturnService.validatePurchaseReturn(1L), PURCHASE_RETURN_NOT_APPROVE);
    }

}
