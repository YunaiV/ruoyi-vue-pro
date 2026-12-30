package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.in.ErpStockInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockRecordCreateReqBO;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpStockInServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpStockInServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpStockInServiceImpl stockInService;

    @Mock
    private ErpStockInMapper stockInMapper;
    @Mock
    private ErpStockInItemMapper stockInItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpStockRecordService stockRecordService;

    @Captor
    private ArgumentCaptor<List<ErpStockInItemDO>> itemsCaptor;

    @Test
    public void testCreateStockIn_success() {
        // 准备参数
        ErpStockInSaveReqVO reqVO = new ErpStockInSaveReqVO().setSupplierId(60L).setItems(Arrays.asList(
                new ErpStockInSaveReqVO.Item().setWarehouseId(2L).setProductId(1000L)
                        .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("3")),
                new ErpStockInSaveReqVO.Item().setWarehouseId(2L).setProductId(1001L).setCount(new BigDecimal("4"))));
        // mock 方法（产品、单号、插入时分配编号）
        when(productService.validateProductList(new HashSet<>(Arrays.asList(1000L, 1001L)))).thenReturn(Arrays.asList(
                new ErpProductDO().setId(1000L).setUnitId(7L), new ErpProductDO().setId(1001L).setUnitId(8L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_IN_NO_PREFIX)).thenReturn("QTRK001");
        doAnswer(invocation -> {
            invocation.<ErpStockInDO>getArgument(0).setId(1L);
            return 1;
        }).when(stockInMapper).insert(any(ErpStockInDO.class));

        // 调用
        Long id = stockInService.createStockIn(reqVO);
        // 断言：校验仓库、供应商
        assertEquals(1L, id);
        verify(warehouseService).validateWarehouseList(Collections.singleton(2L));
        verify(supplierService).validateSupplier(60L);
        // 断言：入库单的单号、状态与合计
        ArgumentCaptor<ErpStockInDO> stockInCaptor = ArgumentCaptor.forClass(ErpStockInDO.class);
        verify(stockInMapper).insert(stockInCaptor.capture());
        assertEquals("QTRK001", stockInCaptor.getValue().getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), stockInCaptor.getValue().getStatus());
        assertEquals(new BigDecimal("7"), stockInCaptor.getValue().getTotalCount());
        assertEquals(new BigDecimal("30.00"), stockInCaptor.getValue().getTotalPrice());
        // 断言：入库项的单位取自产品，合计金额由后端计算
        verify(stockInItemMapper).insertBatch(itemsCaptor.capture());
        List<ErpStockInItemDO> items = itemsCaptor.getValue();
        assertEquals(Arrays.asList(1L, 1L), convertList(items, ErpStockInItemDO::getInId));
        assertEquals(Arrays.asList(7L, 8L), convertList(items, ErpStockInItemDO::getProductUnitId));
        assertEquals(new BigDecimal("30.00"), items.get(0).getTotalPrice());
        assertNull(items.get(1).getTotalPrice());
    }

    @Test
    public void testCreateStockIn_noSupplier() {
        // 准备参数（不选供应商）
        ErpStockInSaveReqVO reqVO = new ErpStockInSaveReqVO().setItems(Collections.singletonList(
                new ErpStockInSaveReqVO.Item().setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("3"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_IN_NO_PREFIX)).thenReturn("QTRK001");

        // 调用
        stockInService.createStockIn(reqVO);
        // 断言：不校验供应商，入库单的供应商为空
        verify(supplierService, never()).validateSupplier(any());
        ArgumentCaptor<ErpStockInDO> stockInCaptor = ArgumentCaptor.forClass(ErpStockInDO.class);
        verify(stockInMapper).insert(stockInCaptor.capture());
        assertNull(stockInCaptor.getValue().getSupplierId());
    }

    @Test
    public void testUpdateStockIn_clearSupplier() {
        // 准备参数（编辑已有入库项，清空供应商）
        ErpStockInSaveReqVO reqVO = new ErpStockInSaveReqVO().setId(1L).setItems(Collections.singletonList(
                new ErpStockInSaveReqVO.Item().setId(11L).setWarehouseId(2L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（有供应商的未审核入库单、产品、原入库项）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L).setSupplierId(60L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(stockInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(
                new ErpStockInItemDO().setId(11L).setInId(1L)));

        // 调用
        stockInService.updateStockIn(reqVO);
        // 断言：不校验供应商，供应商为空，交给 updateForSave 写成 null
        verify(supplierService, never()).validateSupplier(any());
        ArgumentCaptor<ErpStockInDO> stockInCaptor = ArgumentCaptor.forClass(ErpStockInDO.class);
        verify(stockInMapper).updateForSave(stockInCaptor.capture());
        assertEquals(1L, stockInCaptor.getValue().getId());
        assertNull(stockInCaptor.getValue().getSupplierId());
    }

    @Test
    public void testUpdateStockIn_clearProductPrice() {
        // 准备参数（编辑已有入库项，清空单价）
        ErpStockInSaveReqVO reqVO = new ErpStockInSaveReqVO().setId(1L).setItems(Collections.singletonList(
                new ErpStockInSaveReqVO.Item().setId(11L).setWarehouseId(2L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（有合计金额的未审核入库单、产品、有单价的原入库项）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setTotalPrice(new BigDecimal("30.00")));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(stockInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(
                new ErpStockInItemDO().setId(11L).setInId(1L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("3")).setTotalPrice(new BigDecimal("30.00"))));

        // 调用
        stockInService.updateStockIn(reqVO);
        // 断言：合计数量不变，合计金额清零
        ArgumentCaptor<ErpStockInDO> stockInCaptor = ArgumentCaptor.forClass(ErpStockInDO.class);
        verify(stockInMapper).updateForSave(stockInCaptor.capture());
        assertEquals(new BigDecimal("3"), stockInCaptor.getValue().getTotalCount());
        assertEquals(BigDecimal.ZERO, stockInCaptor.getValue().getTotalPrice());
    }

    @Test
    public void testUpdateStockInStatus_approve() {
        // mock 方法（未审核的入库单、入库项）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L).setNo("QTRK001")
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(stockInMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(stockInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(new ErpStockInItemDO()
                .setId(11L).setInId(1L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        stockInService.updateStockInStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpStockInDO> updateCaptor = ArgumentCaptor.forClass(ErpStockInDO.class);
        verify(stockInMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：审核时增加库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.OTHER_IN.getType(), 1L, 11L, "QTRK001"));
    }

    @Test
    public void testUpdateStockInStatus_process() {
        // mock 方法（已审核的入库单、入库项）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L).setNo("QTRK001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));
        when(stockInMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(stockInItemMapper.selectListByInId(1L)).thenReturn(Collections.singletonList(new ErpStockInItemDO()
                .setId(11L).setInId(1L).setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("3"))));

        // 调用
        stockInService.updateStockInStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核时扣回库存
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.OTHER_IN_CANCEL.getType(), 1L, 11L, "QTRK001"));
    }

    @Test
    public void testUpdateStockInStatus_sameStatus() {
        // mock 方法（已审核的入库单）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> stockInService.updateStockInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                STOCK_IN_APPROVE_FAIL);
        // 断言：状态、库存都不变
        verify(stockInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateStockInStatus_statusChanged() {
        // mock 方法（未审核的入库单，更新时状态已被其它请求修改）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(stockInMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> stockInService.updateStockInStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                STOCK_IN_APPROVE_FAIL);
        // 断言：库存不变
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testUpdateStockIn_approve() {
        // mock 方法（已审核的入库单）
        when(stockInMapper.selectById(1L)).thenReturn(new ErpStockInDO().setId(1L).setNo("QTRK001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> stockInService.updateStockIn(new ErpStockInSaveReqVO().setId(1L)),
                STOCK_IN_UPDATE_FAIL_APPROVE, "QTRK001");
        // 断言：入库单不更新
        verify(stockInMapper, never()).updateForSave(any());
    }

    @Test
    public void testDeleteStockInList_success() {
        // mock 方法（未审核的入库单）
        when(stockInMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpStockInDO().setId(1L).setStatus(ErpAuditStatus.PROCESS.getStatus())));

        // 调用
        stockInService.deleteStockInList(Collections.singletonList(1L));
        // 断言：删除入库单和入库项
        verify(stockInMapper).deleteById(1L);
        verify(stockInItemMapper).deleteListByInId(1L);
    }

    @Test
    public void testDeleteStockInList_approve() {
        // mock 方法（已审核的入库单）
        when(stockInMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpStockInDO().setId(1L).setNo("QTRK001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> stockInService.deleteStockInList(Collections.singletonList(1L)),
                STOCK_IN_DELETE_FAIL_APPROVE, "QTRK001");
        // 断言：不删除
        verify(stockInMapper, never()).deleteById(any(Long.class));
    }

}
