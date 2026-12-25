package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.check.ErpStockCheckSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockCheckItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockCheckItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockCheckMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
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

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpStockCheckServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpStockCheckServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpStockCheckServiceImpl stockCheckService;

    @Mock
    private ErpStockCheckMapper stockCheckMapper;
    @Mock
    private ErpStockCheckItemMapper stockCheckItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpStockRecordService stockRecordService;

    @Captor
    private ArgumentCaptor<List<ErpStockCheckItemDO>> itemsCaptor;

    @Test
    public void testCreateStockCheck_success() {
        // 准备参数：盘盈 2
        ErpStockCheckSaveReqVO reqVO = new ErpStockCheckSaveReqVO().setItems(Collections.singletonList(
                new ErpStockCheckSaveReqVO.Item().setWarehouseId(2L).setProductId(1000L)
                        .setProductPrice(new BigDecimal("10.00")).setStockCount(new BigDecimal("8"))
                        .setActualCount(new BigDecimal("10")).setCount(new BigDecimal("2"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_CHECK_NO_PREFIX)).thenReturn("QCPD001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpStockCheckDO>getArgument(0).setId(1L);
            return 1;
        }).when(stockCheckMapper).insert(any(ErpStockCheckDO.class));

        // 调用
        Long id = stockCheckService.createStockCheck(reqVO);
        // 断言：校验仓库
        assertEquals(1L, id);
        verify(warehouseService).validateWarehouseList(Collections.singleton(2L));
        // 断言：盘点单的单号、状态与合计
        ArgumentCaptor<ErpStockCheckDO> stockCheckCaptor = ArgumentCaptor.forClass(ErpStockCheckDO.class);
        verify(stockCheckMapper).insert(stockCheckCaptor.capture());
        assertEquals("QCPD001", stockCheckCaptor.getValue().getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), stockCheckCaptor.getValue().getStatus());
        assertEquals(new BigDecimal("2"), stockCheckCaptor.getValue().getTotalCount());
        assertEquals(new BigDecimal("20.00"), stockCheckCaptor.getValue().getTotalPrice());
        // 断言：盘点项挂到新盘点单上，单位取自产品，合计金额由后端计算
        verify(stockCheckItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(1, itemsCaptor.getValue().size());
        ErpStockCheckItemDO item = itemsCaptor.getValue().get(0);
        assertEquals(1L, item.getCheckId());
        assertEquals(7L, item.getProductUnitId());
        assertEquals(new BigDecimal("20.00"), item.getTotalPrice());
    }

    @Test
    public void testUpdateStockCheck_clearProductPrice() {
        // 准备参数（编辑已有盘点项，清空单价）
        ErpStockCheckSaveReqVO reqVO = new ErpStockCheckSaveReqVO().setId(1L).setItems(Collections.singletonList(
                new ErpStockCheckSaveReqVO.Item().setId(11L).setWarehouseId(2L).setProductId(1000L)
                        .setStockCount(new BigDecimal("8")).setActualCount(new BigDecimal("10"))
                        .setCount(new BigDecimal("2"))));
        // mock 方法（有合计金额的未审核盘点单、产品、有单价的原盘点项）
        when(stockCheckMapper.selectById(1L)).thenReturn(new ErpStockCheckDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setTotalPrice(new BigDecimal("20.00")));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(stockCheckItemMapper.selectListByCheckId(1L)).thenReturn(Collections.singletonList(
                new ErpStockCheckItemDO().setId(11L).setCheckId(1L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("2")).setTotalPrice(new BigDecimal("20.00"))));

        // 调用
        stockCheckService.updateStockCheck(reqVO);
        // 断言：合计数量不变，合计金额清零
        ArgumentCaptor<ErpStockCheckDO> stockCheckCaptor = ArgumentCaptor.forClass(ErpStockCheckDO.class);
        verify(stockCheckMapper).updateById(stockCheckCaptor.capture());
        assertEquals(new BigDecimal("2"), stockCheckCaptor.getValue().getTotalCount());
        assertEquals(BigDecimal.ZERO, stockCheckCaptor.getValue().getTotalPrice());
    }

    @Test
    public void testUpdateStockCheckStatus_approve() {
        // mock 方法（未审核的盘点单；盘点项分别是盘盈、盘亏、无盈亏）
        when(stockCheckMapper.selectById(1L)).thenReturn(new ErpStockCheckDO().setId(1L).setNo("QCPD001")
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(stockCheckMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(stockCheckItemMapper.selectListByCheckId(1L)).thenReturn(Arrays.asList(
                new ErpStockCheckItemDO().setId(11L).setCheckId(1L).setProductId(1000L).setWarehouseId(2L)
                        .setCount(new BigDecimal("2")),
                new ErpStockCheckItemDO().setId(12L).setCheckId(1L).setProductId(1001L).setWarehouseId(2L)
                        .setCount(new BigDecimal("-3")),
                new ErpStockCheckItemDO().setId(13L).setCheckId(1L).setProductId(1002L).setWarehouseId(2L)
                        .setCount(new BigDecimal("0.00"))));

        // 调用
        stockCheckService.updateStockCheckStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpStockCheckDO> updateCaptor = ArgumentCaptor.forClass(ErpStockCheckDO.class);
        verify(stockCheckMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：盘盈入库、盘亏出库，无盈亏的不产生库存明细
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("2"),
                ErpStockRecordBizTypeEnum.CHECK_MORE_IN.getType(), 1L, 11L, "QCPD001"));
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1001L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.CHECK_LESS_OUT.getType(), 1L, 12L, "QCPD001"));
        verify(stockRecordService, times(2)).createStockRecord(any());
    }

    @Test
    public void testUpdateStockCheckStatus_process() {
        // mock 方法（已审核的盘点单；盘点项分别是盘盈、盘亏）
        when(stockCheckMapper.selectById(1L)).thenReturn(new ErpStockCheckDO().setId(1L).setNo("QCPD001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));
        when(stockCheckMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(stockCheckItemMapper.selectListByCheckId(1L)).thenReturn(Arrays.asList(
                new ErpStockCheckItemDO().setId(11L).setCheckId(1L).setProductId(1000L).setWarehouseId(2L)
                        .setCount(new BigDecimal("2")),
                new ErpStockCheckItemDO().setId(12L).setCheckId(1L).setProductId(1001L).setWarehouseId(2L)
                        .setCount(new BigDecimal("-3"))));

        // 调用
        stockCheckService.updateStockCheckStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核时按相反方向冲回库存。作废流水的业务类型另有待确认的问题，这里不断言
        ArgumentCaptor<ErpStockRecordCreateReqBO> recordCaptor = ArgumentCaptor.forClass(ErpStockRecordCreateReqBO.class);
        verify(stockRecordService, times(2)).createStockRecord(recordCaptor.capture());
        List<ErpStockRecordCreateReqBO> records = recordCaptor.getAllValues();
        assertEquals(Arrays.asList(1000L, 1001L), convertList(records, ErpStockRecordCreateReqBO::getProductId));
        assertEquals(Arrays.asList(new BigDecimal("-2"), new BigDecimal("3")),
                convertList(records, ErpStockRecordCreateReqBO::getCount));
        assertEquals(Arrays.asList(11L, 12L), convertList(records, ErpStockRecordCreateReqBO::getBizItemId));
    }

    @Test
    public void testUpdateStockCheckStatus_sameStatus() {
        // mock 方法（已审核的盘点单）
        when(stockCheckMapper.selectById(1L)).thenReturn(new ErpStockCheckDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> stockCheckService.updateStockCheckStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                STOCK_CHECK_APPROVE_FAIL);
        // 断言：状态、库存都不变
        verify(stockCheckMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testDeleteStockCheckList_approve() {
        // mock 方法（已审核的盘点单）
        when(stockCheckMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpStockCheckDO().setId(1L).setNo("QCPD001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> stockCheckService.deleteStockCheckList(Collections.singletonList(1L)),
                STOCK_CHECK_DELETE_FAIL_APPROVE, "QCPD001");
        // 断言：不删除
        verify(stockCheckMapper, never()).deleteById(any(Long.class));
    }

}
