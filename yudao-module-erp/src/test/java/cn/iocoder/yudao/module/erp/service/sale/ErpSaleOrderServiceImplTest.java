package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.order.ErpSaleOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOrderMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpSaleOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpSaleOrderServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpSaleOrderServiceImpl saleOrderService;

    @Mock
    private ErpSaleOrderMapper saleOrderMapper;
    @Mock
    private ErpSaleOrderItemMapper saleOrderItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpCustomerService customerService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private AdminUserApi adminUserApi;

    @Captor
    private ArgumentCaptor<List<ErpSaleOrderItemDO>> itemsCaptor;

    @Test
    public void testCreateSaleOrder_success() {
        // 准备参数
        ErpSaleOrderSaveReqVO reqVO = new ErpSaleOrderSaveReqVO().setCustomerId(50L).setAccountId(20L).setSaleUserId(30L)
                .setDiscountPercent(new BigDecimal("10"))
                .setItems(Arrays.asList(
                        new ErpSaleOrderSaveReqVO.Item().setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                                .setCount(new BigDecimal("3")).setTaxPercent(new BigDecimal("13")),
                        new ErpSaleOrderSaveReqVO.Item().setProductId(1001L).setProductPrice(new BigDecimal("2.50"))
                                .setCount(new BigDecimal("4"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(new HashSet<>(Arrays.asList(1000L, 1001L)))).thenReturn(Arrays.asList(
                new ErpProductDO().setId(1000L).setUnitId(7L), new ErpProductDO().setId(1001L).setUnitId(8L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_ORDER_NO_PREFIX)).thenReturn("XSDD001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpSaleOrderDO>getArgument(0).setId(1L);
            return 1;
        }).when(saleOrderMapper).insert(any(ErpSaleOrderDO.class));

        // 调用
        Long id = saleOrderService.createSaleOrder(reqVO);
        // 断言：校验客户、结算账户、销售人员
        assertEquals(1L, id);
        verify(customerService).validateCustomer(50L);
        verify(accountService).validateAccount(20L);
        verify(adminUserApi).validateUser(30L);
        // 断言：订单的单号、状态与金额（40.00 + 3.90 税额 - 4.39 优惠）
        ArgumentCaptor<ErpSaleOrderDO> saleOrderCaptor = ArgumentCaptor.forClass(ErpSaleOrderDO.class);
        verify(saleOrderMapper).insert(saleOrderCaptor.capture());
        ErpSaleOrderDO saleOrder = saleOrderCaptor.getValue();
        assertEquals("XSDD001", saleOrder.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), saleOrder.getStatus());
        assertEquals(new BigDecimal("7"), saleOrder.getTotalCount());
        assertEquals(new BigDecimal("40.00"), saleOrder.getTotalProductPrice());
        assertEquals(new BigDecimal("3.90"), saleOrder.getTotalTaxPrice());
        assertEquals(new BigDecimal("4.39"), saleOrder.getDiscountPrice());
        assertEquals(new BigDecimal("39.51"), saleOrder.getTotalPrice());
        // 断言：订单项挂到新订单上，单位取自产品，金额、税额由后端计算
        verify(saleOrderItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpSaleOrderItemDO> items = itemsCaptor.getValue();
        assertEquals(2, items.size());
        assertEquals(1L, items.get(0).getOrderId());
        assertEquals(7L, items.get(0).getProductUnitId());
        assertEquals(new BigDecimal("30.00"), items.get(0).getTotalPrice());
        assertEquals(new BigDecimal("3.90"), items.get(0).getTaxPrice());
        assertEquals(1L, items.get(1).getOrderId());
        assertEquals(8L, items.get(1).getProductUnitId());
        assertEquals(new BigDecimal("10.00"), items.get(1).getTotalPrice());
    }

    @Test
    public void testUpdateSaleOrder_clearPrice() {
        // 准备参数（编辑已有订单项，清空单价和税率）
        ErpSaleOrderSaveReqVO reqVO = new ErpSaleOrderSaveReqVO().setId(1L).setCustomerId(50L)
                .setItems(Collections.singletonList(new ErpSaleOrderSaveReqVO.Item().setId(10L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（未审核的订单、产品、原订单项）
        when(saleOrderMapper.selectById(1L)).thenReturn(new ErpSaleOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(Collections.singletonList(
                new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpSaleOrderItemDO().setId(10L).setOrderId(1L).setProductPrice(new BigDecimal("10.00"))
                        .setTotalPrice(new BigDecimal("30.00")).setTaxPercent(new BigDecimal("10"))
                        .setTaxPrice(new BigDecimal("3.00"))));

        // 调用
        saleOrderService.updateSaleOrder(reqVO);
        // 断言：订单金额按 0 汇总
        ArgumentCaptor<ErpSaleOrderDO> saleOrderCaptor = ArgumentCaptor.forClass(ErpSaleOrderDO.class);
        verify(saleOrderMapper).updateById(saleOrderCaptor.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(saleOrderCaptor.getValue().getTotalPrice()));
        // 断言：订单项按保存更新，单价、金额、税率、税额都为空，交给 updateForSave 写成 null
        ArgumentCaptor<ErpSaleOrderItemDO> itemCaptor = ArgumentCaptor.forClass(ErpSaleOrderItemDO.class);
        verify(saleOrderItemMapper).updateForSave(itemCaptor.capture());
        ErpSaleOrderItemDO item = itemCaptor.getValue();
        assertEquals(10L, item.getId());
        assertEquals(7L, item.getProductUnitId());
        assertNull(item.getProductPrice());
        assertNull(item.getTotalPrice());
        assertNull(item.getTaxPercent());
        assertNull(item.getTaxPrice());
        verify(saleOrderItemMapper, never()).updateBatch(anyCollection());
    }

    @Test
    public void testUpdateSaleOrderStatus_approve() {
        // mock 方法（未审核的订单）
        when(saleOrderMapper.selectById(1L)).thenReturn(new ErpSaleOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(saleOrderMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);

        // 调用
        saleOrderService.updateSaleOrderStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言
        ArgumentCaptor<ErpSaleOrderDO> updateCaptor = ArgumentCaptor.forClass(ErpSaleOrderDO.class);
        verify(saleOrderMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testUpdateSaleOrderStatus_sameStatus() {
        // mock 方法（已审核的订单）
        when(saleOrderMapper.selectById(1L)).thenReturn(new ErpSaleOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.updateSaleOrderStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                SALE_ORDER_APPROVE_FAIL);
        // 断言：状态不变
        verify(saleOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdateSaleOrderStatus_processExistsOut() {
        // mock 方法（已审核、已有出库数量的订单）
        when(saleOrderMapper.selectById(1L)).thenReturn(new ErpSaleOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setOutCount(new BigDecimal("1"))
                .setReturnCount(BigDecimal.ZERO));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.updateSaleOrderStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                SALE_ORDER_PROCESS_FAIL_EXISTS_OUT);
        // 断言：状态不变
        verify(saleOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdateSaleOrderStatus_processExistsReturn() {
        // mock 方法（已审核、已有退货数量的订单）
        when(saleOrderMapper.selectById(1L)).thenReturn(new ErpSaleOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setOutCount(BigDecimal.ZERO)
                .setReturnCount(new BigDecimal("1")));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.updateSaleOrderStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                SALE_ORDER_PROCESS_FAIL_EXISTS_RETURN);
        // 断言：状态不变
        verify(saleOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    public void testUpdateSaleOrderOutCount_sameValueDifferentScale() {
        // mock 方法（订单项）
        ErpSaleOrderItemDO item = new ErpSaleOrderItemDO().setId(10L).setProductId(100L)
                .setCount(new BigDecimal("5")).setOutCount(new BigDecimal("1.0"));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        saleOrderService.updateSaleOrderOutCount(1L, Collections.singletonMap(10L, new BigDecimal("1.00")));
        // 断言：订单项数值未变化，不更新；订单的出库数量照常汇总
        verify(saleOrderItemMapper, never()).updateById(any(ErpSaleOrderItemDO.class));
        ArgumentCaptor<ErpSaleOrderDO> captor = ArgumentCaptor.forClass(ErpSaleOrderDO.class);
        verify(saleOrderMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(new BigDecimal("1.00"), captor.getValue().getOutCount());
    }

    @Test
    public void testUpdateSaleOrderOutCount_changed() {
        // mock 方法（订单项）
        ErpSaleOrderItemDO item = new ErpSaleOrderItemDO().setId(10L).setProductId(100L)
                .setCount(new BigDecimal("5")).setOutCount(new BigDecimal("1.0"));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        saleOrderService.updateSaleOrderOutCount(1L, Collections.singletonMap(10L, new BigDecimal("2")));
        // 断言
        ArgumentCaptor<ErpSaleOrderItemDO> captor = ArgumentCaptor.forClass(ErpSaleOrderItemDO.class);
        verify(saleOrderItemMapper).updateById(captor.capture());
        assertEquals(10L, captor.getValue().getId());
        assertEquals(new BigDecimal("2"), captor.getValue().getOutCount());
    }

    @Test
    public void testUpdateSaleOrderOutCount_exceed() {
        // mock 方法（订单项、产品）
        ErpSaleOrderItemDO item = new ErpSaleOrderItemDO().setId(10L).setProductId(100L)
                .setCount(new BigDecimal("5")).setOutCount(new BigDecimal("1.0"));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));
        when(productService.getProduct(100L)).thenReturn(new ErpProductDO().setId(100L).setName("商品"));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.updateSaleOrderOutCount(1L,
                Collections.singletonMap(10L, new BigDecimal("5.01"))),
                SALE_ORDER_ITEM_OUT_FAIL_PRODUCT_EXCEED, "商品", item.getCount());
        // 断言：订单项不更新
        verify(saleOrderItemMapper, never()).updateById(any(ErpSaleOrderItemDO.class));
    }

    @Test
    public void testUpdateSaleOrderReturnCount_sameValueDifferentScale() {
        // mock 方法（订单项）
        ErpSaleOrderItemDO item = new ErpSaleOrderItemDO().setId(10L).setProductId(100L)
                .setOutCount(new BigDecimal("3")).setReturnCount(new BigDecimal("1.0"));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        saleOrderService.updateSaleOrderReturnCount(1L, Collections.singletonMap(10L, new BigDecimal("1.00")));
        // 断言：订单项数值未变化，不更新
        verify(saleOrderItemMapper, never()).updateById(any(ErpSaleOrderItemDO.class));
        verify(saleOrderMapper).updateById(any(ErpSaleOrderDO.class));
    }

    @Test
    public void testUpdateSaleOrderReturnCount_changed() {
        // mock 方法（订单项）
        ErpSaleOrderItemDO item = new ErpSaleOrderItemDO().setId(10L).setProductId(100L)
                .setOutCount(new BigDecimal("3")).setReturnCount(new BigDecimal("1.0"));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));

        // 调用
        saleOrderService.updateSaleOrderReturnCount(1L, Collections.singletonMap(10L, new BigDecimal("3")));
        // 断言
        ArgumentCaptor<ErpSaleOrderItemDO> captor = ArgumentCaptor.forClass(ErpSaleOrderItemDO.class);
        verify(saleOrderItemMapper).updateById(captor.capture());
        assertEquals(10L, captor.getValue().getId());
        assertEquals(new BigDecimal("3"), captor.getValue().getReturnCount());
    }

    @Test
    public void testUpdateSaleOrderReturnCount_exceed() {
        // mock 方法（订单项、产品）
        ErpSaleOrderItemDO item = new ErpSaleOrderItemDO().setId(10L).setProductId(100L)
                .setOutCount(new BigDecimal("3")).setReturnCount(new BigDecimal("1.0"));
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(item));
        when(productService.getProduct(100L)).thenReturn(new ErpProductDO().setId(100L).setName("商品"));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.updateSaleOrderReturnCount(1L,
                Collections.singletonMap(10L, new BigDecimal("3.5"))),
                SALE_ORDER_ITEM_RETURN_FAIL_OUT_EXCEED, "商品", item.getOutCount());
        // 断言：订单项不更新
        verify(saleOrderItemMapper, never()).updateById(any(ErpSaleOrderItemDO.class));
    }

    @Test
    public void testDeleteSaleOrderList_success() {
        // mock 方法（未审核的订单）
        when(saleOrderMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpSaleOrderDO().setId(1L).setStatus(ErpAuditStatus.PROCESS.getStatus())));

        // 调用
        saleOrderService.deleteSaleOrderList(Collections.singletonList(1L));
        // 断言：删除订单和订单项
        verify(saleOrderMapper).deleteById(1L);
        verify(saleOrderItemMapper).deleteListByOrderId(1L);
    }

    @Test
    public void testDeleteSaleOrderList_approve() {
        // mock 方法（已审核的订单）
        when(saleOrderMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpSaleOrderDO().setId(1L).setNo("XSDD001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.deleteSaleOrderList(Collections.singletonList(1L)),
                SALE_ORDER_DELETE_FAIL_APPROVE, "XSDD001");
        // 断言：不删除
        verify(saleOrderMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testValidateSaleOrderItemList_splitSuccess() {
        // 准备参数（订单项 10 拆成两条明细）
        List<ErpSaleOrderItemDO> items = Arrays.asList(
                new ErpSaleOrderItemDO().setId(10L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(10L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(11L).setProductId(1001L));
        // mock 方法（订单项）
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Arrays.asList(
                new ErpSaleOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(11L).setOrderId(1L).setProductId(1001L)));

        // 调用
        saleOrderService.validateSaleOrderItemList(1L, items);
        // 断言：校验通过，且只按订单查询一次
        verify(saleOrderItemMapper).selectListByOrderId(1L);
    }

    @Test
    public void testValidateSaleOrderItemList_idEmpty() {
        // 准备参数（订单项编号为空）
        List<ErpSaleOrderItemDO> items = Collections.singletonList(new ErpSaleOrderItemDO().setProductId(1000L));
        // mock 方法（订单项）
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpSaleOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.validateSaleOrderItemList(1L, items),
                SALE_ORDER_ITEM_ID_EMPTY);
    }

    @Test
    public void testValidateSaleOrderItemList_notBelong() {
        // 准备参数（第二条明细的订单项不在当前订单下）
        List<ErpSaleOrderItemDO> items = Arrays.asList(
                new ErpSaleOrderItemDO().setId(10L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(20L).setProductId(1000L));
        // mock 方法（订单项）
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpSaleOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.validateSaleOrderItemList(1L, items),
                SALE_ORDER_ITEM_NOT_BELONG, 20L);
    }

    @Test
    public void testValidateSaleOrderItemList_productNotMatch() {
        // 准备参数（同一订单项的第二条明细产品不一致）
        List<ErpSaleOrderItemDO> items = Arrays.asList(
                new ErpSaleOrderItemDO().setId(10L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(10L).setProductId(1001L));
        // mock 方法（订单项）
        when(saleOrderItemMapper.selectListByOrderId(1L)).thenReturn(Collections.singletonList(
                new ErpSaleOrderItemDO().setId(10L).setOrderId(1L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.validateSaleOrderItemList(1L, items),
                SALE_ORDER_ITEM_PRODUCT_NOT_MATCH, 10L);
    }

    @Test
    public void testValidateSaleOrder_notApprove() {
        // mock 方法（未审核的订单）
        when(saleOrderMapper.selectById(1L)).thenReturn(new ErpSaleOrderDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> saleOrderService.validateSaleOrder(1L), SALE_ORDER_NOT_APPROVE);
    }

}
