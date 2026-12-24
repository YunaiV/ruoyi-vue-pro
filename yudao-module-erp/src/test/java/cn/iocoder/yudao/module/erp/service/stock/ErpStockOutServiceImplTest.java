package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.out.ErpStockOutSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.sale.ErpCustomerService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockRecordCreateReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpStockOutServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpStockOutServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpStockOutServiceImpl stockOutService;

    @Mock
    private ErpStockOutMapper stockOutMapper;
    @Mock
    private ErpStockOutItemMapper stockOutItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpCustomerService customerService;
    @Mock
    private ErpStockRecordService stockRecordService;

    @Captor
    private ArgumentCaptor<List<ErpStockOutItemDO>> itemsCaptor;

    @Test
    public void testCreateStockOut_success() {
        // 准备参数
        ErpStockOutSaveReqVO reqVO = new ErpStockOutSaveReqVO().setCustomerId(50L).setItems(Collections.singletonList(
                new ErpStockOutSaveReqVO.Item().setWarehouseId(2L).setProductId(1000L)
                        .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("3"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_OUT_NO_PREFIX)).thenReturn("QCKD001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpStockOutDO>getArgument(0).setId(1L);
            return 1;
        }).when(stockOutMapper).insert(any(ErpStockOutDO.class));

        // 调用
        Long id = stockOutService.createStockOut(reqVO);
        // 断言：校验仓库、客户
        assertEquals(1L, id);
        verify(warehouseService).validateWarehouseList(Collections.singleton(2L));
        verify(customerService).validateCustomer(50L);
        // 断言：出库单的单号、状态与合计
        ArgumentCaptor<ErpStockOutDO> stockOutCaptor = ArgumentCaptor.forClass(ErpStockOutDO.class);
        verify(stockOutMapper).insert(stockOutCaptor.capture());
        assertEquals("QCKD001", stockOutCaptor.getValue().getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), stockOutCaptor.getValue().getStatus());
        assertEquals(new BigDecimal("3"), stockOutCaptor.getValue().getTotalCount());
        assertEquals(new BigDecimal("30.00"), stockOutCaptor.getValue().getTotalPrice());
        // 断言：出库项挂到新出库单上，单位取自产品，合计金额由后端计算
        verify(stockOutItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(1, itemsCaptor.getValue().size());
        ErpStockOutItemDO item = itemsCaptor.getValue().get(0);
        assertEquals(1L, item.getOutId());
        assertEquals(7L, item.getProductUnitId());
        assertEquals(new BigDecimal("30.00"), item.getTotalPrice());
    }

    @Test
    public void testCreateStockOut_noCustomer() {
        // 准备参数（不选客户）
        ErpStockOutSaveReqVO reqVO = new ErpStockOutSaveReqVO().setItems(Collections.singletonList(
                new ErpStockOutSaveReqVO.Item().setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("3"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_OUT_NO_PREFIX)).thenReturn("QCKD001");

        // 调用
        stockOutService.createStockOut(reqVO);
        // 断言：不校验客户，出库单的客户为空
        verify(customerService, never()).validateCustomer(any());
        ArgumentCaptor<ErpStockOutDO> stockOutCaptor = ArgumentCaptor.forClass(ErpStockOutDO.class);
        verify(stockOutMapper).insert(stockOutCaptor.capture());
        assertNull(stockOutCaptor.getValue().getCustomerId());
    }

    @Test
    public void testUpdateStockOut_clearCustomer() {
        // 准备参数（编辑已有出库项，清空客户）
        ErpStockOutSaveReqVO reqVO = new ErpStockOutSaveReqVO().setId(1L).setItems(Collections.singletonList(
                new ErpStockOutSaveReqVO.Item().setId(11L).setWarehouseId(2L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（有客户的未审核出库单、产品、原出库项）
        when(stockOutMapper.selectById(1L)).thenReturn(new ErpStockOutDO().setId(1L).setCustomerId(50L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(stockOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(
                new ErpStockOutItemDO().setId(11L).setOutId(1L)));

        // 调用
        stockOutService.updateStockOut(reqVO);
        // 断言：不校验客户，客户为空，交给 updateForSave 写成 null
        verify(customerService, never()).validateCustomer(any());
        ArgumentCaptor<ErpStockOutDO> stockOutCaptor = ArgumentCaptor.forClass(ErpStockOutDO.class);
        verify(stockOutMapper).updateForSave(stockOutCaptor.capture());
        assertEquals(1L, stockOutCaptor.getValue().getId());
        assertNull(stockOutCaptor.getValue().getCustomerId());
    }

    @Test
    public void testUpdateStockOut_clearProductPrice() {
        // 准备参数（编辑已有出库项，清空单价）
        ErpStockOutSaveReqVO reqVO = new ErpStockOutSaveReqVO().setId(1L).setItems(Collections.singletonList(
                new ErpStockOutSaveReqVO.Item().setId(11L).setWarehouseId(2L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（有合计金额的未审核出库单、产品、有单价的原出库项）
        when(stockOutMapper.selectById(1L)).thenReturn(new ErpStockOutDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setTotalPrice(new BigDecimal("30.00")));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(stockOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(
                new ErpStockOutItemDO().setId(11L).setOutId(1L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("3")).setTotalPrice(new BigDecimal("30.00"))));

        // 调用
        stockOutService.updateStockOut(reqVO);
        // 断言：合计数量不变，合计金额清零
        ArgumentCaptor<ErpStockOutDO> stockOutCaptor = ArgumentCaptor.forClass(ErpStockOutDO.class);
        verify(stockOutMapper).updateForSave(stockOutCaptor.capture());
        assertEquals(new BigDecimal("3"), stockOutCaptor.getValue().getTotalCount());
        assertEquals(BigDecimal.ZERO, stockOutCaptor.getValue().getTotalPrice());
    }

    @Test
    public void testUpdateStockOutStatus_approve() {
        // mock 方法（未审核的出库单、出库项）
        when(stockOutMapper.selectById(1L)).thenReturn(new ErpStockOutDO().setId(1L).setNo("QCKD001")
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(stockOutMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(stockOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(new ErpStockOutItemDO()
                .setId(11L).setOutId(1L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        stockOutService.updateStockOutStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpStockOutDO> updateCaptor = ArgumentCaptor.forClass(ErpStockOutDO.class);
        verify(stockOutMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：审核时扣减库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.OTHER_OUT.getType(), 1L, 11L, "QCKD001"));
    }

    @Test
    public void testUpdateStockOutStatus_process() {
        // mock 方法（已审核的出库单、出库项）
        when(stockOutMapper.selectById(1L)).thenReturn(new ErpStockOutDO().setId(1L).setNo("QCKD001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));
        when(stockOutMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(stockOutItemMapper.selectListByOutId(1L)).thenReturn(Collections.singletonList(new ErpStockOutItemDO()
                .setId(11L).setOutId(1L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        stockOutService.updateStockOutStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核时加回库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.OTHER_OUT_CANCEL.getType(), 1L, 11L, "QCKD001"));
    }

    @Test
    public void testUpdateStockOutStatus_sameStatus() {
        // mock 方法（未审核的出库单）
        when(stockOutMapper.selectById(1L)).thenReturn(new ErpStockOutDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> stockOutService.updateStockOutStatus(1L, ErpAuditStatus.PROCESS.getStatus()),
                STOCK_OUT_PROCESS_FAIL);
        // 断言：状态、库存都不变
        verify(stockOutMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testDeleteStockOutList_approve() {
        // mock 方法（已审核的出库单）
        when(stockOutMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpStockOutDO().setId(1L).setNo("QCKD001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> stockOutService.deleteStockOutList(Collections.singletonList(1L)),
                STOCK_OUT_DELETE_FAIL_APPROVE, "QCKD001");
        // 断言：不删除
        verify(stockOutMapper, never()).deleteById(any(Long.class));
    }

}
