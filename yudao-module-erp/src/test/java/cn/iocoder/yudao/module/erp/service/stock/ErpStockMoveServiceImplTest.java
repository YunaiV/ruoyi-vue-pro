package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.move.ErpStockMoveSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockMoveItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMoveItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMoveMapper;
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
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ErpStockMoveServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpStockMoveServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpStockMoveServiceImpl stockMoveService;

    @Mock
    private ErpStockMoveMapper stockMoveMapper;
    @Mock
    private ErpStockMoveItemMapper stockMoveItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProductService productService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpStockRecordService stockRecordService;

    @Captor
    private ArgumentCaptor<List<ErpStockMoveItemDO>> itemsCaptor;

    @Test
    public void testCreateStockMove_success() {
        // 准备参数
        ErpStockMoveSaveReqVO reqVO = new ErpStockMoveSaveReqVO().setItems(Collections.singletonList(
                new ErpStockMoveSaveReqVO.Item().setFromWarehouseId(2L).setToWarehouseId(3L).setProductId(1000L)
                        .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("3"))));
        // mock 方法（产品、单号）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_MOVE_NO_PREFIX)).thenReturn("QCDB001");
        // mock 方法（插入时分配编号）
        doAnswer(invocation -> {
            invocation.<ErpStockMoveDO>getArgument(0).setId(1L);
            return 1;
        }).when(stockMoveMapper).insert(any(ErpStockMoveDO.class));

        // 调用
        Long id = stockMoveService.createStockMove(reqVO);
        // 断言：调出、调入仓库都要校验
        assertEquals(1L, id);
        verify(warehouseService).validateWarehouseList(new HashSet<>(Arrays.asList(2L, 3L)));
        // 断言：调拨单的单号、状态与合计
        ArgumentCaptor<ErpStockMoveDO> stockMoveCaptor = ArgumentCaptor.forClass(ErpStockMoveDO.class);
        verify(stockMoveMapper).insert(stockMoveCaptor.capture());
        assertEquals("QCDB001", stockMoveCaptor.getValue().getNo());
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), stockMoveCaptor.getValue().getStatus());
        assertEquals(new BigDecimal("3"), stockMoveCaptor.getValue().getTotalCount());
        assertEquals(new BigDecimal("30.00"), stockMoveCaptor.getValue().getTotalPrice());
        // 断言：调拨项挂到新调拨单上，单位取自产品，合计金额由后端计算
        verify(stockMoveItemMapper).insertBatch(itemsCaptor.capture());
        assertEquals(1, itemsCaptor.getValue().size());
        ErpStockMoveItemDO item = itemsCaptor.getValue().get(0);
        assertEquals(1L, item.getMoveId());
        assertEquals(7L, item.getProductUnitId());
        assertEquals(new BigDecimal("30.00"), item.getTotalPrice());
    }

    @Test
    public void testUpdateStockMove_clearProductPrice() {
        // 准备参数（编辑已有调拨项，清空单价）
        ErpStockMoveSaveReqVO reqVO = new ErpStockMoveSaveReqVO().setId(1L).setItems(Collections.singletonList(
                new ErpStockMoveSaveReqVO.Item().setId(11L).setFromWarehouseId(2L).setToWarehouseId(3L)
                        .setProductId(1000L).setCount(new BigDecimal("3"))));
        // mock 方法（有合计金额的未审核调拨单、产品、有单价的原调拨项）
        when(stockMoveMapper.selectById(1L)).thenReturn(new ErpStockMoveDO().setId(1L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus()).setTotalPrice(new BigDecimal("30.00")));
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));
        when(stockMoveItemMapper.selectListByMoveId(1L)).thenReturn(Collections.singletonList(
                new ErpStockMoveItemDO().setId(11L).setMoveId(1L).setProductPrice(new BigDecimal("10.00"))
                        .setCount(new BigDecimal("3")).setTotalPrice(new BigDecimal("30.00"))));

        // 调用
        stockMoveService.updateStockMove(reqVO);
        // 断言：合计数量不变，合计金额清零
        ArgumentCaptor<ErpStockMoveDO> stockMoveCaptor = ArgumentCaptor.forClass(ErpStockMoveDO.class);
        verify(stockMoveMapper).updateById(stockMoveCaptor.capture());
        assertEquals(new BigDecimal("3"), stockMoveCaptor.getValue().getTotalCount());
        assertEquals(BigDecimal.ZERO, stockMoveCaptor.getValue().getTotalPrice());
    }

    @Test
    public void testUpdateStockMoveStatus_approve() {
        // mock 方法（未审核的调拨单、调拨项）
        when(stockMoveMapper.selectById(1L)).thenReturn(new ErpStockMoveDO().setId(1L).setNo("QCDB001")
                .setStatus(ErpAuditStatus.PROCESS.getStatus()));
        when(stockMoveMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        when(stockMoveItemMapper.selectListByMoveId(1L)).thenReturn(Collections.singletonList(new ErpStockMoveItemDO()
                .setId(11L).setMoveId(1L).setProductId(1000L).setFromWarehouseId(2L).setToWarehouseId(3L)
                .setCount(new BigDecimal("3"))));

        // 调用
        stockMoveService.updateStockMoveStatus(1L, ErpAuditStatus.APPROVE.getStatus());
        // 断言：状态改为已审核
        ArgumentCaptor<ErpStockMoveDO> updateCaptor = ArgumentCaptor.forClass(ErpStockMoveDO.class);
        verify(stockMoveMapper).updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.PROCESS.getStatus()), updateCaptor.capture());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：审核时调出仓库扣减、调入仓库增加
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.MOVE_OUT.getType(), 1L, 11L, "QCDB001"));
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 3L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.MOVE_IN.getType(), 1L, 11L, "QCDB001"));
    }

    @Test
    public void testUpdateStockMoveStatus_process() {
        // mock 方法（已审核的调拨单、调拨项）
        when(stockMoveMapper.selectById(1L)).thenReturn(new ErpStockMoveDO().setId(1L).setNo("QCDB001")
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));
        when(stockMoveMapper.updateByIdAndStatus(eq(1L), eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        when(stockMoveItemMapper.selectListByMoveId(1L)).thenReturn(Collections.singletonList(new ErpStockMoveItemDO()
                .setId(11L).setMoveId(1L).setProductId(1000L).setFromWarehouseId(2L).setToWarehouseId(3L)
                .setCount(new BigDecimal("3"))));

        // 调用
        stockMoveService.updateStockMoveStatus(1L, ErpAuditStatus.PROCESS.getStatus());
        // 断言：反审核时调出仓库加回、调入仓库扣回
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("3"),
                ErpStockRecordBizTypeEnum.MOVE_OUT_CANCEL.getType(), 1L, 11L, "QCDB001"));
        verify(stockRecordService).createStockRecord(new ErpStockRecordCreateReqBO(1000L, 3L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.MOVE_IN_CANCEL.getType(), 1L, 11L, "QCDB001"));
    }

    @Test
    public void testUpdateStockMoveStatus_sameStatus() {
        // mock 方法（已审核的调拨单）
        when(stockMoveMapper.selectById(1L)).thenReturn(new ErpStockMoveDO().setId(1L)
                .setStatus(ErpAuditStatus.APPROVE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> stockMoveService.updateStockMoveStatus(1L, ErpAuditStatus.APPROVE.getStatus()),
                STOCK_MOVE_APPROVE_FAIL);
        // 断言：状态、库存都不变
        verify(stockMoveMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockRecordService, never()).createStockRecord(any());
    }

    @Test
    public void testDeleteStockMoveList_approve() {
        // mock 方法（已审核的调拨单）
        when(stockMoveMapper.selectByIds(Collections.singletonList(1L))).thenReturn(Collections.singletonList(
                new ErpStockMoveDO().setId(1L).setNo("QCDB001").setStatus(ErpAuditStatus.APPROVE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> stockMoveService.deleteStockMoveList(Collections.singletonList(1L)),
                STOCK_MOVE_DELETE_FAIL_APPROVE, "QCDB001");
        // 断言：不删除
        verify(stockMoveMapper, never()).deleteById(any(Long.class));
    }

}
