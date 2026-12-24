package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.returns.ErpSaleReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleReturnMapper;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpSaleReturnServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpSaleReturnServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpSaleReturnServiceImpl saleReturnService;

    @Mock
    private ErpSaleReturnMapper saleReturnMapper;
    @Mock
    private ErpSaleReturnItemMapper saleReturnItemMapper;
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
    private ArgumentCaptor<List<ErpSaleReturnItemDO>> itemsCaptor;

    @Test
    public void testValidateSaleReturnItems_warehouseNotEnable() {
        // 准备参数
        List<ErpSaleReturnSaveReqVO.Item> items = Collections.singletonList(
                new ErpSaleReturnSaveReqVO.Item().setWarehouseId(2L).setProductId(1000L));
        // mock 方法（仓库已停用）
        when(warehouseService.validateWarehouseList(Collections.singleton(2L)))
                .thenThrow(exception(WAREHOUSE_NOT_ENABLE, "停用仓库"));

        // 调用，并断言异常
        assertServiceException(() -> saleReturnService.validateSaleReturnItems(items),
                WAREHOUSE_NOT_ENABLE, "停用仓库");
    }

    @Test
    public void testCreateSaleReturn_success() {
        // 准备参数
        ErpSaleReturnSaveReqVO reqVO = new ErpSaleReturnSaveReqVO().setOrderId(10L).setAccountId(20L).setSaleUserId(30L)
                .setOtherPrice(new BigDecimal("1"))
                .setItems(Collections.singletonList(new ErpSaleReturnSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("2")).setTaxPercent(new BigDecimal("10"))));
        // mock 方法（销售订单、产品、单号）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(
                new ErpSaleOrderDO().setId(10L).setNo("XSDD001").setCustomerId(50L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_RETURN_NO_PREFIX)).thenReturn("XSTH001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpSaleReturnDO>getArgument(0).setId(1L);
            return 1;
        }).when(saleReturnMapper).insert(any(ErpSaleReturnDO.class));

        // 调用
        Long id = saleReturnService.createSaleReturn(reqVO);
        // 断言：校验结算账户、销售人员
        assertEquals(1L, id);
        verify(accountService).validateAccount(20L);
        verify(adminUserApi).validateUser(30L);
        // 断言：退货单的单号、状态、来源订单与金额（20.00 + 2.00 税额 + 1 其它费用）
        ArgumentCaptor<ErpSaleReturnDO> saleReturnCaptor = ArgumentCaptor.forClass(ErpSaleReturnDO.class);
        verify(saleReturnMapper).insert(saleReturnCaptor.capture());
        ErpSaleReturnDO saleReturn = saleReturnCaptor.getValue();
        assertEquals("XSTH001", saleReturn.getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), saleReturn.getStatus());
        assertEquals("XSDD001", saleReturn.getOrderNo());
        assertEquals(50L, saleReturn.getCustomerId());
        assertEquals(new BigDecimal("0.00"), saleReturn.getDiscountPrice());
        assertEquals(new BigDecimal("23.00"), saleReturn.getTotalPrice());
        // 断言：退货项的单位取自产品，金额、税额由后端计算
        verify(saleReturnItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(1, itemsCaptor.getValue().size());
        ErpSaleReturnItemDO item = itemsCaptor.getValue().get(0);
        assertEquals(1L, item.getReturnId());
        assertEquals(7L, item.getProductUnitId());
        assertEquals(new BigDecimal("20.00"), item.getTotalPrice());
        assertEquals(new BigDecimal("2.00"), item.getTaxPrice());
    }

    @Test
    public void testCreateSaleReturn_otherPriceNull() {
        // 准备参数：不传优惠率、其它费用
        ErpSaleReturnSaveReqVO reqVO = new ErpSaleReturnSaveReqVO().setOrderId(10L).setAccountId(20L).setSaleUserId(30L)
                .setItems(Collections.singletonList(new ErpSaleReturnSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("2")).setTaxPercent(new BigDecimal("10"))));
        // mock 方法（销售订单、产品、单号）
        when(saleOrderService.validateSaleOrder(10L)).thenReturn(new ErpSaleOrderDO().setId(10L));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.SALE_RETURN_NO_PREFIX)).thenReturn("XSTH001");

        // 调用
        saleReturnService.createSaleReturn(reqVO);
        // 断言：优惠率、其它费用按 0 落库，总金额 = 20.00 + 2.00 税额
        ArgumentCaptor<ErpSaleReturnDO> saleReturnCaptor = ArgumentCaptor.forClass(ErpSaleReturnDO.class);
        verify(saleReturnMapper).insert(saleReturnCaptor.capture());
        ErpSaleReturnDO saleReturn = saleReturnCaptor.getValue();
        assertEquals(BigDecimal.ZERO, saleReturn.getDiscountPercent());
        assertEquals(BigDecimal.ZERO, saleReturn.getOtherPrice());
        assertEquals(new BigDecimal("0.00"), saleReturn.getDiscountPrice());
        assertEquals(new BigDecimal("22.00"), saleReturn.getTotalPrice());
    }

    @Test
    public void testUpdateSaleReturnStatus_approve() {
        // mock 方法（未审核的退货单、退货项）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L).setNo("XSTH001")
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setRefundPrice(BigDecimal.ZERO));
        when(saleReturnMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(saleReturnItemMapper.selectListByReturnId(1L)).thenReturn(Collections.singletonList(
                new ErpSaleReturnItemDO().setId(11L).setReturnId(1L).setProductId(1000L).setWarehouseId(2L)
                        .setCount(new BigDecimal("3"))));

        // 调用
        saleReturnService.updateSaleReturnStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpSaleReturnDO> updateCaptor = ArgumentCaptor.forClass(ErpSaleReturnDO.class);
        verify(saleReturnMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()),
                updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：审核时退货入库，增加库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.SALE_RETURN.getType(), 1L, 11L, "XSTH001"));
    }

    @Test
    public void testUpdateSaleReturnStatus_process() {
        // mock 方法（已审核、未退款的退货单、退货项）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L).setNo("XSTH001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setRefundPrice(BigDecimal.ZERO));
        when(saleReturnMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(saleReturnItemMapper.selectListByReturnId(1L)).thenReturn(Collections.singletonList(
                new ErpSaleReturnItemDO().setId(11L).setReturnId(1L).setProductId(1000L).setWarehouseId(2L)
                        .setCount(new BigDecimal("3"))));

        // 调用
        saleReturnService.updateSaleReturnStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核时扣回库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.SALE_RETURN_CANCEL.getType(), 1L, 11L, "XSTH001"));
    }

    @Test
    public void testUpdateSaleReturnStatus_sameStatus() {
        // mock 方法（未审核的退货单）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setRefundPrice(BigDecimal.ZERO));

        // 调用，并断言异常
        assertServiceException(() -> saleReturnService.updateSaleReturnStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                SALE_RETURN_PROCESS_FAIL);
        // 断言：状态、库存都不变
        verify(saleReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleReturnStatus_processExistsRefund() {
        // mock 方法（已审核、已退款的退货单）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()).setRefundPrice(new BigDecimal("0.01")));

        // 调用，并断言异常
        assertServiceException(() -> saleReturnService.updateSaleReturnStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                SALE_RETURN_PROCESS_FAIL_EXISTS_REFUND);
        // 断言：状态、库存都不变
        verify(saleReturnMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateSaleReturnRefundPrice_sameValueDifferentScale() {
        // mock 方法（退货单）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setRefundPrice(new BigDecimal("1.0")));

        // 调用
        saleReturnService.updateSaleReturnRefundPrice(1L, new BigDecimal("1.00"));
        // 断言：金额未变化，不更新
        verify(saleReturnMapper, never()).updateById(any(ErpSaleReturnDO.class));
    }

    @Test
    public void testUpdateSaleReturnRefundPrice_changed() {
        // mock 方法（退货单）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setRefundPrice(new BigDecimal("1.0")));

        // 调用
        saleReturnService.updateSaleReturnRefundPrice(1L, new BigDecimal("2"));
        // 断言
        ArgumentCaptor<ErpSaleReturnDO> captor = ArgumentCaptor.forClass(ErpSaleReturnDO.class);
        verify(saleReturnMapper).updateById(captor.capture());
        assertEquals(1L, captor.getValue().getId());
        assertEquals(new BigDecimal("2"), captor.getValue().getRefundPrice());
    }

    @Test
    public void testUpdateSaleReturnRefundPrice_exceed() {
        // mock 方法（退货单）
        when(saleReturnMapper.selectById(1L)).thenReturn(new ErpSaleReturnDO().setId(1L)
                .setTotalPrice(new BigDecimal("10.00")).setRefundPrice(new BigDecimal("1.0")));

        // 调用，并断言异常
        assertServiceException(() -> saleReturnService.updateSaleReturnRefundPrice(1L, new BigDecimal("10.01")),
                SALE_RETURN_FAIL_REFUND_PRICE_EXCEED, new BigDecimal("10.01"), new BigDecimal("10.00"));
        // 断言：退款金额不更新
        verify(saleReturnMapper, never()).updateById(any(ErpSaleReturnDO.class));
    }

    @Test
    public void testDeleteSaleReturnList_success() {
        // mock 方法（未审核的退货单）
        when(saleReturnMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpSaleReturnDO().setId(1L).setOrderId(10L).setStatus(ErpAuditStatus.PROCESS.getStatus())));
        // mock 方法（删除后，销售订单下只剩已审核的退货单 2，订单项 101 已退货 2 个）
        when(saleReturnMapper.selectListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpSaleReturnDO().setId(2L).setStatus(ErpAuditStatus.APPROVE.getStatus())));
        Map<Long, BigDecimal> returnCountMap = Collections.singletonMap(101L, new BigDecimal("2"));
        when(saleReturnItemMapper.selectOrderItemCountSumMapByReturnIds(Collections.singletonList(2L)))
                .thenReturn(returnCountMap);

        // 调用
        saleReturnService.deleteSaleReturnList(Collections.singletonList(1L));
        // 断言：删除退货单、退货项，并按剩下的退货单重新汇总销售订单的退货数量
        verify(saleReturnMapper).deleteById(1L);
        verify(saleReturnItemMapper).deleteListByReturnId(1L);
        verify(saleOrderService).updateSaleOrderReturnCount(10L, returnCountMap);
    }

    @Test
    public void testDeleteSaleReturnList_approve() {
        // mock 方法（已审核的退货单）
        when(saleReturnMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpSaleReturnDO().setId(1L).setNo("XSTH001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> saleReturnService.deleteSaleReturnList(Collections.singletonList(1L)),
                SALE_RETURN_DELETE_FAIL_APPROVE, "XSTH001");
        // 断言：不删除
        verify(saleReturnMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testValidateSaleReturn_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> saleReturnService.validateSaleReturn(1L), SALE_RETURN_NOT_EXISTS);
    }

}
