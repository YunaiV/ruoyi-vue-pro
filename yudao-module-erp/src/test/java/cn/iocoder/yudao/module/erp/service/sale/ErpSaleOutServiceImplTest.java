package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.out.ErpSaleOutSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOutMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockRecordService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockRecordCreateReqBO;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpSaleOutServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpSaleOutServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpSaleOutServiceImpl saleOutService;

    @Mock
    private ErpSaleOutMapper saleOutMapper;
    @Mock
    private ErpSaleOutItemMapper saleOutItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpSaleOrderService saleOrderService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpStockRecordService stockRecordService;
    @Mock
    private AdminUserApi adminUserApi;

    @Captor
    private ArgumentCaptor<List<ErpSaleOutItemDO>> itemsCaptor;

    @Test
    public void testValidateSaleOutItems_warehouseNotEnable() {
        // 准备参数
        List<ErpSaleOutSaveReqVO.Item> items = Collections.singletonList(
                new ErpSaleOutSaveReqVO.Item().setWarehouseId(1L).setProductId(1000L));
        // mock 方法（仓库已停用）
        when(warehouseService.validateWarehouseList(Collections.singleton(1L)))
                .thenThrow(exception(WAREHOUSE_NOT_ENABLE, "停用仓库"));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.validateSaleOutItems(items),
                WAREHOUSE_NOT_ENABLE, "停用仓库");
    }

    @Test
    public void testCreateSaleOut_success() {
        // 准备参数
        ErpSaleOutSaveReqVO reqVO = new ErpSaleOutSaveReqVO().setOrderId(10L).setAccountId(20L).setSaleUserId(30L)
                .setDiscountPercent(new BigDecimal("10")).setOtherPrice(new BigDecimal("5"))
                .setItems(Arrays.asList(
                        new ErpSaleOutSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(1L).setProductId(1000L)
                                .setProductUnitId(99L).setProductPrice(new BigDecimal("10.00"))
                                .setCount(new BigDecimal("3")).setTaxPercent(new BigDecimal("13")),
                        new ErpSaleOutSaveReqVO.Item().setOrderItemId(102L).setWarehouseId(1L).setProductId(1001L)
                                .setProductUnitId(99L).setProductPrice(new BigDecimal("2.50"))
                                .setCount(new BigDecimal("4"))));
        // mock 方法（销售订单、产品、单号）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(
                new ErpSaleOrderDO().setId(10L).setNo("XSDD001").setCustomerId(50L));
        when(productService.validateProductList(new HashSet<>(Arrays.asList(1000L, 1001L)))).thenReturn(Arrays.asList(
                new ErpProductDO().setId(1000L).setUnitId(7L), new ErpProductDO().setId(1001L).setUnitId(8L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_OUT_NO_PREFIX)).thenReturn("XSCK001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpSaleOutDO>getArgument(0).setId(1L);
            return 1;
        }).when(saleOutMapper).insert(any(ErpSaleOutDO.class));

        // 调用
        Long id = saleOutService.createSaleOut(reqVO);
        // 断言：校验结算账户、销售人员
        assertEquals(1L, id);
        verify(accountService).validateAccount(20L);
        verify(adminUserApi).validateUser(30L);
        // 断言：校验出库项与订单项匹配
        verify(saleOrderService).validateSaleOrderItemList(10L, Arrays.asList(
                new ErpSaleOrderItemDO().setId(101L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(102L).setProductId(1001L)));
        // 断言：出库单的单号、状态、来源订单与金额
        ArgumentCaptor<ErpSaleOutDO> saleOutCaptor = ArgumentCaptor.forClass(ErpSaleOutDO.class);
        verify(saleOutMapper).insert(saleOutCaptor.capture());
        ErpSaleOutDO saleOut = saleOutCaptor.getValue();
        assertEquals("XSCK001", saleOut.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), saleOut.getStatus());
        assertEquals("XSDD001", saleOut.getOrderNo());
        assertEquals(50L, saleOut.getCustomerId());
        assertEquals(new BigDecimal("7"), saleOut.getTotalCount());
        assertEquals(new BigDecimal("40.00"), saleOut.getTotalProductPrice());
        assertEquals(new BigDecimal("3.90"), saleOut.getTotalTaxPrice());
        assertEquals(new BigDecimal("4.39"), saleOut.getDiscountPrice());
        assertEquals(new BigDecimal("44.51"), saleOut.getTotalPrice());
        // 断言：出库项的单位取自产品，金额、税额由后端计算
        verify(saleOutItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpSaleOutItemDO> items = itemsCaptor.getValue();
        assertEquals(2, items.size());
        assertEquals(1L, items.get(0).getOutId());
        assertEquals(7L, items.get(0).getProductUnitId());
        assertEquals(new BigDecimal("30.00"), items.get(0).getTotalPrice());
        assertEquals(new BigDecimal("3.90"), items.get(0).getTaxPrice());
        assertEquals(8L, items.get(1).getProductUnitId());
        assertEquals(new BigDecimal("10.00"), items.get(1).getTotalPrice());
        assertNull(items.get(1).getTaxPrice());
    }

    @Test
    public void testCreateSaleOut_otherPriceNull() {
        // 准备参数：不传优惠率、其它费用
        ErpSaleOutSaveReqVO reqVO = new ErpSaleOutSaveReqVO().setOrderId(10L).setAccountId(20L).setSaleUserId(30L)
                .setItems(Collections.singletonList(new ErpSaleOutSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("2")).setTaxPercent(new BigDecimal("10"))));
        // mock 方法（销售订单、产品、单号）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(new ErpSaleOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_OUT_NO_PREFIX)).thenReturn("XSCK001");

        // 调用
        saleOutService.createSaleOut(reqVO);
        // 断言：优惠率、其它费用按 0 落库，总金额 = 20.00 + 2.00 税额
        ArgumentCaptor<ErpSaleOutDO> saleOutCaptor = ArgumentCaptor.forClass(ErpSaleOutDO.class);
        verify(saleOutMapper).insert(saleOutCaptor.capture());
        ErpSaleOutDO saleOut = saleOutCaptor.getValue();
        assertEquals(BigDecimal.ZERO, saleOut.getDiscountPercent());
        assertEquals(BigDecimal.ZERO, saleOut.getOtherPrice());
        assertEquals(new BigDecimal("0.00"), saleOut.getDiscountPrice());
        assertEquals(new BigDecimal("22.00"), saleOut.getTotalPrice());
    }

    @Test
    public void testCreateSaleOut_noExists() {
        // 准备参数
        ErpSaleOutSaveReqVO reqVO = new ErpSaleOutSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpSaleOutSaveReqVO.Item().setOrderItemId(101L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（销售订单、产品）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(new ErpSaleOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        // mock 方法（单号已被占用）
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_OUT_NO_PREFIX)).thenReturn("XSCK001");
        when(saleOutMapper.selectByNo("XSCK001")).thenReturn(new ErpSaleOutDO().setId(2L));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.createSaleOut(reqVO), SALE_OUT_NO_EXISTS);
        // 断言：没有插入出库单
        verify(saleOutMapper, never()).insert(any(ErpSaleOutDO.class));
    }

    @Test
    public void testCreateSaleOut_splitOrderItem() {
        // 准备参数（同一订单项分两个仓库出库）
        ErpSaleOutSaveReqVO reqVO = new ErpSaleOutSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Arrays.asList(
                        new ErpSaleOutSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(1L).setProductId(1000L)
                                .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("2")),
                        new ErpSaleOutSaveReqVO.Item().setOrderItemId(101L).setWarehouseId(2L).setProductId(1000L)
                                .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("3"))));
        // mock 方法（销售订单、产品、单号）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(new ErpSaleOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_OUT_NO_PREFIX)).thenReturn("XSCK001");

        // 调用
        saleOutService.createSaleOut(reqVO);
        // 断言：两条明细都参与校验
        verify(saleOrderService).validateSaleOrderItemList(10L, Arrays.asList(
                new ErpSaleOrderItemDO().setId(101L).setProductId(1000L),
                new ErpSaleOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：两条明细都保留
        verify(saleOutItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpSaleOutItemDO> items = itemsCaptor.getValue();
        assertEquals(2, items.size());
        assertEquals(1L, items.get(0).getWarehouseId());
        assertEquals(new BigDecimal("2"), items.get(0).getCount());
        assertEquals(2L, items.get(1).getWarehouseId());
        assertEquals(new BigDecimal("3"), items.get(1).getCount());
    }

    @Test
    public void testCreateSaleOut_orderItemNotBelong() {
        // 准备参数
        ErpSaleOutSaveReqVO reqVO = new ErpSaleOutSaveReqVO().setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpSaleOutSaveReqVO.Item().setOrderItemId(201L)
                        .setWarehouseId(1L).setProductId(1000L).setCount(new BigDecimal("3"))));
        // mock 方法（销售订单、产品）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(new ErpSaleOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        // mock 方法（订单项不属于所选订单）
        doThrow(exception(SALE_ORDER_ITEM_NOT_BELONG, 201L)).when(saleOrderService)
                .validateSaleOrderItemList(10L, Collections.singletonList(
                        new ErpSaleOrderItemDO().setId(201L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.createSaleOut(reqVO), SALE_ORDER_ITEM_NOT_BELONG, 201L);
        // 断言：没有插入出库单、出库项
        verify(saleOutMapper, never()).insert(any(ErpSaleOutDO.class));
        verify(saleOutItemMapper, never()).insertBatch(anyCollection());
    }

    @Test
    public void testUpdateSaleOut_orderItemProductNotMatch() {
        // 准备参数
        ErpSaleOutSaveReqVO reqVO = new ErpSaleOutSaveReqVO().setId(1L).setOrderId(10L).setAccountId(20L)
                .setItems(Collections.singletonList(new ErpSaleOutSaveReqVO.Item().setId(11L).setOrderItemId(101L)
                        .setWarehouseId(1L).setProductId(1001L).setCount(new BigDecimal("3"))));
        // mock 方法（未审核的出库单、销售订单、产品）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(new ErpSaleOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1001L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1001L).setUnitId(8L)));
        // mock 方法（产品与订单项不一致）
        doThrow(exception(SALE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L)).when(saleOrderService)
                .validateSaleOrderItemList(10L, Collections.singletonList(
                        new ErpSaleOrderItemDO().setId(101L).setProductId(1001L)));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOut(reqVO), SALE_ORDER_ITEM_PRODUCT_NOT_MATCH, 101L);
        // 断言：出库单、出库项都不更新
        verify(saleOutMapper, never()).updateById(any(ErpSaleOutDO.class));
        verify(saleOutItemMapper, never()).updateForSave(any());
    }

    @Test
    public void testUpdateSaleOutStatus_approve() {
        // mock 方法（未审核的出库单、出库项）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L).setNo("XSCK001").setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setReceiptPrice(BigDecimal.ZERO));
        when(saleOutMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(saleOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(new ErpSaleOutItemDO()
                .setId(11L).setOutId(1L).setOrderItemId(101L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpSaleOutDO> updateCaptor = ArgumentCaptor.forClass(ErpSaleOutDO.class);
        verify(saleOutMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：校验销售订单已审核，且已保存的出库项与订单项匹配
        verify(saleOrderService).validateSaleOrder(10L);
        verify(saleOrderService).validateSaleOrderItemList(10L, Collections.singletonList(
                new ErpSaleOrderItemDO().setId(101L).setProductId(1000L)));
        // 断言：审核时扣减库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.SALE_OUT.getType(), 1L, 11L, "XSCK001"));
    }

    @Test
    public void testUpdateSaleOutStatus_process() {
        // mock 方法（已审核、未收款的出库单、出库项）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L).setNo("XSCK001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setReceiptPrice(BigDecimal.ZERO));
        when(saleOutMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(saleOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(new ErpSaleOutItemDO()
                .setId(11L).setOutId(1L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核不校验销售订单和订单项
        verify(saleOrderService, never()).validateSaleOrder(any());
        verify(saleOrderService, never()).validateSaleOrderItemList(any(), any());
        // 断言：反审核时加回库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.SALE_OUT_CANCEL.getType(), 1L, 11L, "XSCK001"));
    }

    @Test
    public void testUpdateSaleOutStatus_approveOrderNotApprove() {
        // mock 方法（未审核的出库单，销售订单已反审核）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setReceiptPrice(BigDecimal.ZERO));
        when(saleOrderService.validateSaleOrder(10L)).thenThrow(exception(SALE_ORDER_NOT_APPROVE));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                SALE_ORDER_NOT_APPROVE);
        // 断言：状态、库存都不变
        verify(saleOutMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleOutStatus_approveOrderItemNotBelong() {
        // mock 方法（未审核的出库单、出库项，订单项已失效）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setReceiptPrice(BigDecimal.ZERO));
        when(saleOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(new ErpSaleOutItemDO()
                .setId(11L).setOutId(1L).setOrderItemId(101L).setProductId(1000L).setWarehouseId(2L)
                .setCount(new BigDecimal("3"))));
        doThrow(exception(SALE_ORDER_ITEM_NOT_BELONG, 101L)).when(saleOrderService)
                .validateSaleOrderItemList(10L, Collections.singletonList(
                        new ErpSaleOrderItemDO().setId(101L).setProductId(1000L)));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                SALE_ORDER_ITEM_NOT_BELONG, 101L);
        // 断言：状态、库存都不变
        verify(saleOutMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleOutStatus_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                SALE_OUT_NOT_EXISTS);
    }

    @Test
    public void testUpdateSaleOutStatus_sameStatus() {
        // mock 方法（已审核的出库单）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setReceiptPrice(BigDecimal.ZERO));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                SALE_OUT_APPROVE_FAIL);
        // 断言：状态、库存都不变
        verify(saleOutMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleOutStatus_processExistsReceipt() {
        // mock 方法（已审核、已收款的出库单）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setReceiptPrice(new BigDecimal("0.01")));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                SALE_OUT_PROCESS_FAIL_EXISTS_RECEIPT);
        // 断言：状态、库存都不变
        verify(saleOutMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleOutStatus_statusChanged() {
        // mock 方法（未审核的出库单，更新时状态已被其它请求修改）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L).setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setReceiptPrice(BigDecimal.ZERO));
        when(saleOutMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                SALE_OUT_APPROVE_FAIL);
        // 断言：库存不变
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleOutReceiptPrice_sameValueDifferentScale() {
        // mock 方法（出库单）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setReceiptPrice(new BigDecimal("1.0")));

        // 调用
        saleOutService.updateSaleOutReceiptPrice(1L, new BigDecimal("1.00"));
        // 断言：金额未变化，不更新
        verify(saleOutMapper, never()).updateById(any(ErpSaleOutDO.class));
    }

    @Test
    public void testUpdateSaleOutReceiptPrice_changed() {
        // mock 方法（出库单）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setReceiptPrice(new BigDecimal("1.0")));

        // 调用
        saleOutService.updateSaleOutReceiptPrice(1L, new BigDecimal("2"));
        // 断言
        ArgumentCaptor<ErpSaleOutDO> captor = ArgumentCaptor.forClass(ErpSaleOutDO.class);
        verify(saleOutMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(new BigDecimal("2"), captor.getValue().getReceiptPrice());
    }

    @Test
    public void testUpdateSaleOutReceiptPrice_exceed() {
        // mock 方法（出库单）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setReceiptPrice(new BigDecimal("1.0")));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.updateSaleOutReceiptPrice(1L, new BigDecimal("10.01")),
                SALE_OUT_FAIL_RECEIPT_PRICE_EXCEED, new BigDecimal("10.01"), new BigDecimal("10.00"));
        // 断言：收款金额不更新
        verify(saleOutMapper, never()).updateById(any(ErpSaleOutDO.class));
    }

    @Test
    public void testDeleteSaleOutList_success() {
        // mock 方法（未审核的出库单）
        when(saleOutMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpSaleOutDO().setId(1L).setOrderId(10L).setStatus(ErpAuditStatus.PROCESS.getStatus())));
        // mock 方法（删除后，销售订单下只剩已审核的出库单 2，订单项 101 已出库 3 个）
        when(saleOutMapper.selectListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpSaleOutDO().setId(2L).setStatus(ErpAuditStatus.APPROVE.getStatus())));
        Map<Long, BigDecimal> outCountMap = Collections.singletonMap(101L, new BigDecimal("3"));
        when(saleOutItemMapper.selectOrderItemCountSumMapByOutIds(Collections.singletonList(2L))).thenReturn(outCountMap);

        // 调用
        saleOutService.deleteSaleOutList(Collections.singletonList(1L));
        // 断言：删除出库单、出库项，并按剩下的出库单重新汇总销售订单的出库数量
        verify(saleOutMapper).deleteById(1L);
        verify(saleOutItemMapper).deleteListByOutId(1L);
        verify(saleOrderService).updateSaleOrderOutCount(10L, outCountMap);
    }

    @Test
    public void testDeleteSaleOutList_approve() {
        // mock 方法（一张未审核、一张已审核的出库单）
        when(saleOutMapper.selectByIds(Arrays.asList(1L, 2L))).thenReturn(Arrays.asList(
                new ErpSaleOutDO().setId(1L).setStatus(ErpAuditStatus.PROCESS.getStatus()),
                new ErpSaleOutDO().setId(2L).setNo("XSCK002").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.deleteSaleOutList(Arrays.asList(1L, 2L)),
                SALE_OUT_DELETE_FAIL_APPROVE, "XSCK002");
        // 断言：整批不删除
        verify(saleOutMapper, never()).deleteById(any(Long.class));
        verify(saleOutItemMapper, never()).deleteListByOutId(any());
    }

    @Test
    public void testValidateSaleOut_notApprove() {
        // mock 方法（未审核的出库单）
        when(saleOutMapper.selectById(1L)).thenReturn(new ErpSaleOutDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> saleOutService.validateSaleOut(1L), SALE_OUT_NOT_APPROVE);
    }

}
