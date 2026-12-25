package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpPurchaseOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpPurchaseOrderServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpPurchaseOrderServiceImpl purchaseOrderService;

    @Mock
    private ErpPurchaseOrderMapper purchaseOrderMapper;
    @Mock
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpAccountService accountService;

    @Captor
    private ArgumentCaptor<List<ErpPurchaseOrderItemDO>> itemsCaptor;
    @Captor
    private ArgumentCaptor<List<Long>> idsCaptor;

    @Test
    public void testCreatePurchaseOrder_success() {
        // 准备参数
        ErpPurchaseOrderSaveReqVO reqVO = new ErpPurchaseOrderSaveReqVO().setSupplierId(60L).setAccountId(20L)
                .setDiscountPercent(new BigDecimal("10"))
                .setItems(Arrays.asList(
                        new ErpPurchaseOrderSaveReqVO.Item().setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                                .setCount(new BigDecimal("3")).setTaxPercent(new BigDecimal("13")),
                        new ErpPurchaseOrderSaveReqVO.Item().setProductId(1001L).setProductPrice(new BigDecimal("2.50"))
                                .setCount(new BigDecimal("4"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(new HashSet<>(Arrays.asList(1000L, 1001L)))).thenReturn(Arrays.asList(
                new ErpProductDO().setId(1000L).setUnitId(7L), new ErpProductDO().setId(1001L).setUnitId(8L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpPurchaseOrderDO>getArgument(0).setId(1L);
            return 1;
        }).when(purchaseOrderMapper).insert(any(ErpPurchaseOrderDO.class));

        // 调用
        Long id = purchaseOrderService.createPurchaseOrder(reqVO);
        // 断言：校验供应商、结算账户
        assertEquals(1L, id);
        verify(supplierService).validateSupplier(60L);
        verify(accountService).validateAccount(20L);
        // 断言：订单的单号、状态与金额（40.00 + 3.90 税额 - 4.39 优惠）
        ArgumentCaptor<ErpPurchaseOrderDO> purchaseOrderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).insert(purchaseOrderCaptor.capture());
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderCaptor.getValue();
        assertEquals("CGDD001", purchaseOrder.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), purchaseOrder.getStatus());
        assertEquals(new BigDecimal("7"), purchaseOrder.getTotalCount());
        assertEquals(new BigDecimal("40.00"), purchaseOrder.getTotalProductPrice());
        assertEquals(new BigDecimal("3.90"), purchaseOrder.getTotalTaxPrice());
        assertEquals(new BigDecimal("4.39"), purchaseOrder.getDiscountPrice());
        assertEquals(new BigDecimal("39.51"), purchaseOrder.getTotalPrice());
        // 断言：订单项的单位取自产品，金额、税额由后端计算
        verify(purchaseOrderItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpPurchaseOrderItemDO> items = itemsCaptor.getValue();
        assertEquals(Arrays.asList(1L, 1L), convertList(items, ErpPurchaseOrderItemDO::getOrderId));
        assertEquals(Arrays.asList(7L, 8L), convertList(items, ErpPurchaseOrderItemDO::getProductUnitId));
        assertEquals(new BigDecimal("30.00"), items.get(0).getTotalPrice());
        assertEquals(new BigDecimal("3.90"), items.get(0).getTaxPrice());
    }

    @Test
    public void testCreatePurchaseOrder_noExists() {
        // 准备参数
        ErpPurchaseOrderSaveReqVO reqVO = new ErpPurchaseOrderSaveReqVO().setSupplierId(60L)
                .setItems(Collections.singletonList(new ErpPurchaseOrderSaveReqVO.Item().setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（产品）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        // mock 方法（单号已被占用）
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD001");
        when(purchaseOrderMapper.selectByNo("CGDD001")).thenReturn(new ErpPurchaseOrderDO().setId(2L));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.createPurchaseOrder(reqVO), PURCHASE_ORDER_NO_EXISTS);
        // 断言：没有插入订单
        verify(purchaseOrderMapper, never()).insert(any(ErpPurchaseOrderDO.class));
    }

    @Test
    public void testUpdatePurchaseOrder_success() {
        // 准备参数：保留订单项 100，新增一个订单项，移除订单项 101
        ErpPurchaseOrderSaveReqVO reqVO = new ErpPurchaseOrderSaveReqVO().setId(1L).setSupplierId(60L)
                .setItems(Arrays.asList(
                        new ErpPurchaseOrderSaveReqVO.Item().setId(100L).setProductId(1000L)
                                .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("3")),
                        new ErpPurchaseOrderSaveReqVO.Item().setProductId(1000L)
                                .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("1"))));
        // mock 方法（未审核的订单、产品、已有订单项）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(100L).setOrderId(1L), new ErpPurchaseOrderItemDO().setId(101L).setOrderId(1L)));

        // 调用
        purchaseOrderService.updatePurchaseOrder(reqVO);
        // 断言：订单的合计按新的订单项重算
        ArgumentCaptor<ErpPurchaseOrderDO> updateCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).updateById(updateCaptor.capture());
        assertEquals(new BigDecimal("4"), updateCaptor.getValue().getTotalCount());
        assertEquals(new BigDecimal("40.00"), updateCaptor.getValue().getTotalPrice());
        // 断言：订单项分别新增、修改、删除
        verify(purchaseOrderItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(1, itemsCaptor.getValue().size());
        assertEquals(1L, itemsCaptor.getValue().get(0).getOrderId());
        ArgumentCaptor<ErpPurchaseOrderItemDO> updateItemCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderItemDO.class);
        verify(purchaseOrderItemMapper).updateForSave(updateItemCaptor.capture());
        assertEquals(100L, updateItemCaptor.getValue().getId());
        verify(purchaseOrderItemMapper).deleteByIds(idsCaptor.capture());
        assertEquals(Collections.singletonList(101L), idsCaptor.getValue());
    }

    @Test
    public void testUpdatePurchaseOrder_approve() {
        // mock 方法（已审核的订单）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L).setNo("CGDD001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrder(
                new ErpPurchaseOrderSaveReqVO().setId(1L)), PURCHASE_ORDER_UPDATE_FAIL_APPROVE, "CGDD001");
        // 断言：订单不更新
        verify(purchaseOrderMapper, never()).updateById(any(ErpPurchaseOrderDO.class));
    }

    @Test
    public void testUpdatePurchaseOrderStatus_approve() {
        // mock 方法（未审核的订单）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);

        // 调用
        purchaseOrderService.updatePurchaseOrderStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言
        ArgumentCaptor<ErpPurchaseOrderDO> updateCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()),
                updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testUpdatePurchaseOrderStatus_sameStatus() {
        // mock 方法（未审核的订单）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrderStatus(1L,
                ErpAuditStatus.PROCESS.getStatus()), PURCHASE_ORDER_PROCESS_FAIL);
        // 断言：状态不变
        verify(purchaseOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdatePurchaseOrderStatus_processExistsIn() {
        // mock 方法（已审核、已有入库数量的订单）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setInCount(new BigDecimal("1"))
                .setReturnCount(BigDecimal.ZERO));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrderStatus(1L,
                ErpAuditStatus.PROCESS.getStatus()), PURCHASE_ORDER_PROCESS_FAIL_EXISTS_IN);
        // 断言：状态不变
        verify(purchaseOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdatePurchaseOrderStatus_processExistsReturn() {
        // mock 方法（已审核、已有退货数量的订单）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setInCount(BigDecimal.ZERO)
                .setReturnCount(new BigDecimal("1")));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrderStatus(1L,
                ErpAuditStatus.PROCESS.getStatus()), PURCHASE_ORDER_PROCESS_FAIL_EXISTS_RETURN);
        // 断言：状态不变
        verify(purchaseOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdatePurchaseOrderStatus_statusChanged() {
        // mock 方法（未审核的订单，更新时状态已被其它请求修改）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(purchaseOrderMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrderStatus(1L,
                ErpAuditStatus.APPROVE.getStatus()), PURCHASE_ORDER_APPROVE_FAIL);
    }

    @Test
    public void testUpdatePurchaseOrderInCount_sameValueDifferentScale() {
        // mock 方法（订单项）
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(10L).setProductId(100L)
                .setCount(new BigDecimal("5")).setInCount(new BigDecimal("1.0"));
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        purchaseOrderService.updatePurchaseOrderInCount(1L, Collections.singletonMap(10L, new BigDecimal("1.00")));
        // 断言：订单项数值未变化，不更新；订单的入库数量照常汇总
        verify(purchaseOrderItemMapper, never()).updateById(any(ErpPurchaseOrderItemDO.class));
        ArgumentCaptor<ErpPurchaseOrderDO> captor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(new BigDecimal("1.00"), captor.getValue().getInCount());
    }

    @Test
    public void testUpdatePurchaseOrderInCount_changed() {
        // mock 方法（订单项）
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(10L).setProductId(100L)
                .setCount(new BigDecimal("5")).setInCount(new BigDecimal("1.0"));
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        purchaseOrderService.updatePurchaseOrderInCount(1L, Collections.singletonMap(10L, new BigDecimal("2")));
        // 断言
        ArgumentCaptor<ErpPurchaseOrderItemDO> captor = ArgumentCaptor.forClass(ErpPurchaseOrderItemDO.class);
        verify(purchaseOrderItemMapper).updateById(captor.capture());
        assertEquals(10L, captor.getValue().getId());
        assertEquals(new BigDecimal("2"), captor.getValue().getInCount());
    }

    @Test
    public void testUpdatePurchaseOrderInCount_exceed() {
        // mock 方法（订单项、产品）
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(10L).setProductId(100L)
                .setCount(new BigDecimal("5")).setInCount(new BigDecimal("1.0"));
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));
        when(productService.getProduct(100L)).thenReturn(new ErpProductDO().setId(100L).setName("商品"));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrderInCount(1L,
                Collections.singletonMap(10L, new BigDecimal("5.01"))),
                PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED, "商品", item.getCount());
        // 断言：订单项不更新
        verify(purchaseOrderItemMapper, never()).updateById(any(ErpPurchaseOrderItemDO.class));
    }

    @Test
    public void testUpdatePurchaseOrderReturnCount_sameValueDifferentScale() {
        // mock 方法（订单项）
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(10L).setProductId(100L)
                .setInCount(new BigDecimal("3")).setReturnCount(new BigDecimal("1.0"));
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        purchaseOrderService.updatePurchaseOrderReturnCount(1L, Collections.singletonMap(10L, new BigDecimal("1.00")));
        // 断言：订单项数值未变化，不更新
        verify(purchaseOrderItemMapper, never()).updateById(any(ErpPurchaseOrderItemDO.class));
        verify(purchaseOrderMapper).updateById(any(ErpPurchaseOrderDO.class));
    }

    @Test
    public void testUpdatePurchaseOrderReturnCount_exceed() {
        // mock 方法（订单项、产品）
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(10L).setProductId(100L)
                .setInCount(new BigDecimal("3")).setReturnCount(new BigDecimal("1.0"));
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));
        when(productService.getProduct(100L)).thenReturn(new ErpProductDO().setId(100L).setName("商品"));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.updatePurchaseOrderReturnCount(1L,
                Collections.singletonMap(10L, new BigDecimal("3.5"))),
                PURCHASE_ORDER_ITEM_RETURN_FAIL_IN_EXCEED, "商品", item.getInCount());
        // 断言：订单项不更新
        verify(purchaseOrderItemMapper, never()).updateById(any(ErpPurchaseOrderItemDO.class));
    }

    @Test
    public void testDeletePurchaseOrderList_success() {
        // mock 方法（未审核的订单）
        when(purchaseOrderMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderDO().setId(1L).setStatus(ErpAuditStatus.PROCESS.getStatus())));

        // 调用
        purchaseOrderService.deletePurchaseOrderList(Collections.singletonList(1L));
        // 断言：删除订单和订单项
        verify(purchaseOrderMapper).deleteById(1L);
        verify(purchaseOrderItemMapper).deleteListByOrderId(1L);
    }

    @Test
    public void testDeletePurchaseOrderList_approve() {
        // mock 方法（已审核的订单）
        when(purchaseOrderMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderDO().setId(1L).setNo("CGDD001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.deletePurchaseOrderList(Collections.singletonList(1L)),
                PURCHASE_ORDER_DELETE_FAIL_APPROVE, "CGDD001");
        // 断言：不删除
        verify(purchaseOrderMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testValidatePurchaseOrderItemList_splitSuccess() {
        // 准备参数（订单项 10 拆成两条明细）
        List<ErpPurchaseOrderItemDO> items = Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(10L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(10L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(11L).setProductId(1001L));
        // mock 方法（订单项）
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(11L).setOrderId(1L).setProductId(1001L)));

        // 调用
        purchaseOrderService.validatePurchaseOrderItemList(1L, items);
        // 断言：校验通过，且只按订单查询一次
        verify(purchaseOrderItemMapper).selectListByOrderId(1L);
    }

    @Test
    public void testValidatePurchaseOrderItemList_idEmpty() {
        // 准备参数（订单项编号为空）
        List<ErpPurchaseOrderItemDO> items = Collections.singletonList(
                new ErpPurchaseOrderItemDO().setProductId(1000L));
        // mock 方法（订单项）
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.validatePurchaseOrderItemList(1L, items),
                PURCHASE_ORDER_ITEM_ID_EMPTY);
    }

    @Test
    public void testValidatePurchaseOrderItemList_notBelong() {
        // 准备参数（第二条明细的订单项不在当前订单下）
        List<ErpPurchaseOrderItemDO> items = Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(10L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(20L).setProductId(1000L));
        // mock 方法（订单项）
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.validatePurchaseOrderItemList(1L, items),
                PURCHASE_ORDER_ITEM_NOT_BELONG, 20L);
    }

    @Test
    public void testValidatePurchaseOrderItemList_productNotMatch() {
        // 准备参数（同一订单项的第二条明细产品不一致）
        List<ErpPurchaseOrderItemDO> items = Arrays.asList(
                new ErpPurchaseOrderItemDO().setId(10L).setProductId(1000L),
                new ErpPurchaseOrderItemDO().setId(10L).setProductId(1001L));
        // mock 方法（订单项）
        when(purchaseOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.validatePurchaseOrderItemList(1L, items),
                PURCHASE_ORDER_ITEM_PRODUCT_NOT_MATCH, 10L);
    }

    @Test
    public void testValidatePurchaseOrder_notApprove() {
        // mock 方法（未审核的订单）
        when(purchaseOrderMapper.selectById(1L)).thenReturn(new ErpPurchaseOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> purchaseOrderService.validatePurchaseOrder(1L), PURCHASE_ORDER_NOT_APPROVE);
    }

}
