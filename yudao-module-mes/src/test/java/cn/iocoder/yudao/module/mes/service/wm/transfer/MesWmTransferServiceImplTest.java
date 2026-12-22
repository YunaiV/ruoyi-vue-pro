package cn.iocoder.yudao.module.mes.service.wm.transfer;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer.MesWmTransferMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferStatusEnum;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_TRANSFER_ALREADY_FINISHED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_TRANSFER_DETAIL_QUANTITY_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_TRANSFER_NOT_APPROVED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_TRANSFER_NOT_APPROVING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmTransferServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmTransferServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmTransferServiceImpl transferService;

    @Mock
    private MesWmTransferMapper transferMapper;
    @Mock
    private MesWmTransferLineService transferLineService;
    @Mock
    private MesWmTransferDetailService transferDetailService;
    @Mock
    private MesWmMaterialStockService materialStockService;
    @Mock
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testSubmitTransfer_deliveryUnconfirmed() {
        // 准备参数
        Long id = 1L;
        // mock 方法（配送模式、未确认的草稿转移单）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder().id(id).code("TR001")
                .deliveryFlag(true).confirmFlag(false).status(MesWmTransferStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（行 11 关联库存台账 71，行 12 未关联台账）
        when(transferLineService.getTransferLineListByTransferId(eq(id))).thenReturn(Arrays.asList(
                MesWmTransferLineDO.builder().id(11L).transferId(id).materialStockId(71L).build(),
                MesWmTransferLineDO.builder().id(12L).transferId(id).build()));

        // 调用
        transferService.submitTransfer(id);
        // 断言：只冻结已关联的来源库存台账
        verify(materialStockService).updateMaterialStockListFrozen(eq(Collections.singletonList(71L)), eq(true));
        // 断言：进入待确认状态
        ArgumentCaptor<MesWmTransferDO> updateCaptor = ArgumentCaptor.forClass(MesWmTransferDO.class);
        verify(transferMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmTransferStatusEnum.UNCONFIRMED.getStatus(), updateCaptor.getValue().getStatus());
        assertFalse(updateCaptor.getValue().getConfirmFlag());
    }

    @Test
    public void testStockTransfer_statusNotApproving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已上架完成、处于待执行的转移单）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder()
                .id(id).code("TR001").status(MesWmTransferStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> transferService.stockTransfer(id), WM_TRANSFER_NOT_APPROVING);
        // 断言：不核对明细、不改状态
        verify(transferLineService, never()).getTransferLineListByTransferId(anyLong());
        verify(transferDetailService, never()).getTransferDetailListByLineId(anyLong());
        verify(transferMapper, never()).updateById(any(MesWmTransferDO.class));
    }

    @Test
    public void testStockTransfer_detailQuantityMismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的转移单）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder()
                .id(id).code("TR001").status(MesWmTransferStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（行 11 拆两个库位足量上架，行 12 还差 0.01）
        when(transferLineService.getTransferLineListByTransferId(eq(id))).thenReturn(Arrays.asList(
                MesWmTransferLineDO.builder().id(11L).transferId(id).quantity(new BigDecimal("10")).build(),
                MesWmTransferLineDO.builder().id(12L).transferId(id).quantity(new BigDecimal("5.50")).build()));
        when(transferDetailService.getTransferDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmTransferDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmTransferDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("6")).build()));
        when(transferDetailService.getTransferDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmTransferDetailDO.builder().id(23L).lineId(12L).quantity(new BigDecimal("5.49")).build()));

        // 调用，并断言异常
        assertServiceException(() -> transferService.stockTransfer(id), WM_TRANSFER_DETAIL_QUANTITY_MISMATCH);
        // 断言：保持待上架，不写库存流水
        verify(transferMapper, never()).updateById(any(MesWmTransferDO.class));
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testStockTransfer_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的转移单）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder()
                .id(id).code("TR001").status(MesWmTransferStatusEnum.APPROVING.getStatus()).build());
        // mock 方法（明细合计与行数量的小数位不同但数值相等）
        when(transferLineService.getTransferLineListByTransferId(eq(id))).thenReturn(Collections.singletonList(
                MesWmTransferLineDO.builder().id(11L).transferId(id).quantity(new BigDecimal("3")).build()));
        when(transferDetailService.getTransferDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmTransferDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("1.250")).build(),
                MesWmTransferDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("1.75")).build()));

        // 调用
        transferService.stockTransfer(id);
        // 断言：进入待执行状态，上架阶段不写库存流水
        ArgumentCaptor<MesWmTransferDO> updateCaptor = ArgumentCaptor.forClass(MesWmTransferDO.class);
        verify(transferMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmTransferStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransaction(any());
    }

    @Test
    public void testFinishTransfer_statusNotApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍在待上架的配送转移单）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder().id(id).code("TR001")
                .deliveryFlag(true).status(MesWmTransferStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> transferService.finishTransfer(id), WM_TRANSFER_NOT_APPROVED);
        // 断言：不写库存流水、不解冻、不改状态
        verify(transferLineService, never()).getTransferLineListByTransferId(anyLong());
        verify(wmTransactionService, never()).createTransaction(any());
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
        verify(transferMapper, never()).updateById(any(MesWmTransferDO.class));
    }

    @Test
    public void testFinishTransfer_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行的配送转移单）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder().id(id).code("TR001")
                .deliveryFlag(true).confirmFlag(true).status(MesWmTransferStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 带批次和库存台账，行 12 无批次、未关联台账）
        MesWmTransferLineDO line11 = MesWmTransferLineDO.builder().id(11L).transferId(id).materialStockId(71L)
                .itemId(101L).quantity(new BigDecimal("10")).batchId(31L)
                .fromWarehouseId(41L).fromLocationId(51L).fromAreaId(61L).build();
        MesWmTransferLineDO line12 = MesWmTransferLineDO.builder().id(12L).transferId(id)
                .itemId(102L).quantity(new BigDecimal("3"))
                .fromWarehouseId(42L).fromLocationId(52L).fromAreaId(62L).build();
        when(transferLineService.getTransferLineListByTransferId(eq(id))).thenReturn(Arrays.asList(line11, line12));
        // mock 方法（明细乱序返回：行 11 拆到两个目标库位，行 12 一个目标库位）
        MesWmTransferDetailDO detail21 = MesWmTransferDetailDO.builder().id(21L).transferId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).toWarehouseId(81L).toLocationId(91L).toAreaId(111L).build();
        MesWmTransferDetailDO detail22 = MesWmTransferDetailDO.builder().id(22L).transferId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("6")).toWarehouseId(82L).toLocationId(92L).toAreaId(112L).build();
        MesWmTransferDetailDO detail23 = MesWmTransferDetailDO.builder().id(23L).transferId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("3")).toWarehouseId(83L).toLocationId(93L).toAreaId(113L).build();
        when(transferDetailService.getTransferDetailListByTransferId(eq(id)))
                .thenReturn(Arrays.asList(detail21, detail23, detail22));
        // mock 方法（库存流水依次分配编号 1000、1001……）
        AtomicLong transactionIdSeq = new AtomicLong(1000L);
        when(wmTransactionService.createTransaction(any(MesWmTransactionSaveReqBO.class)))
                .thenAnswer(invocation -> transactionIdSeq.getAndIncrement());

        // 调用
        transferService.finishTransfer(id);
        // 断言：按行分组，每条明细先移出、再移入，移入关联本条明细的移出流水
        ArgumentCaptor<MesWmTransactionSaveReqBO> transactionCaptor = ArgumentCaptor.forClass(MesWmTransactionSaveReqBO.class);
        verify(wmTransactionService, times(6)).createTransaction(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getAllValues();
        assertTransferPair(transactions.get(0), transactions.get(1), line11, detail21, 1000L);
        assertTransferPair(transactions.get(2), transactions.get(3), line11, detail22, 1002L);
        assertTransferPair(transactions.get(4), transactions.get(5), line12, detail23, 1004L);
        // 断言：转移单变为已完成
        ArgumentCaptor<MesWmTransferDO> updateCaptor = ArgumentCaptor.forClass(MesWmTransferDO.class);
        verify(transferMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmTransferStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：配送模式下解冻已关联的来源库存台账
        verify(materialStockService).updateMaterialStockListFrozen(eq(Collections.singletonList(71L)), eq(false));
    }

    /**
     * 断言一条明细生成的移出、移入流水，并关联到转移单 TR001
     *
     * @param outTransaction 移出流水
     * @param inTransaction 移入流水
     * @param line 明细所属的转移单行
     * @param detail 转移单明细
     * @param outTransactionId 移出流水创建后返回的编号
     */
    private static void assertTransferPair(MesWmTransactionSaveReqBO outTransaction, MesWmTransactionSaveReqBO inTransaction,
                                           MesWmTransferLineDO line, MesWmTransferDetailDO detail, Long outTransactionId) {
        // 移出：从行的来源库位扣减明细数量
        assertEquals(MesWmTransactionTypeEnum.MOVE_OUT.getType(), outTransaction.getType());
        assertEquals(line.getItemId(), outTransaction.getItemId());
        assertEquals(0, detail.getQuantity().negate().compareTo(outTransaction.getQuantity()));
        assertEquals(line.getBatchId(), outTransaction.getBatchId());
        assertEquals(line.getFromWarehouseId(), outTransaction.getWarehouseId());
        assertEquals(line.getFromLocationId(), outTransaction.getLocationId());
        assertEquals(line.getFromAreaId(), outTransaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_TRANSFER_OUT, outTransaction.getBizType());
        assertEquals(line.getTransferId(), outTransaction.getBizId());
        assertEquals("TR001", outTransaction.getBizCode());
        assertEquals(line.getId(), outTransaction.getBizLineId());
        assertNull(outTransaction.getRelatedTransactionId());
        // 移入：向明细的目标库位增加相同数量
        assertEquals(MesWmTransactionTypeEnum.MOVE_IN.getType(), inTransaction.getType());
        assertEquals(line.getItemId(), inTransaction.getItemId());
        assertEquals(0, detail.getQuantity().compareTo(inTransaction.getQuantity()));
        assertEquals(line.getBatchId(), inTransaction.getBatchId());
        assertEquals(detail.getToWarehouseId(), inTransaction.getWarehouseId());
        assertEquals(detail.getToLocationId(), inTransaction.getLocationId());
        assertEquals(detail.getToAreaId(), inTransaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_TRANSFER_IN, inTransaction.getBizType());
        assertEquals(line.getTransferId(), inTransaction.getBizId());
        assertEquals("TR001", inTransaction.getBizCode());
        assertEquals(line.getId(), inTransaction.getBizLineId());
        assertEquals(outTransactionId, inTransaction.getRelatedTransactionId());
    }

    @Test
    public void testCancelTransfer_alreadyFinished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的配送转移单，库存已在完成时解冻）
        when(transferMapper.selectById(eq(id))).thenReturn(MesWmTransferDO.builder().id(id).code("TR001")
                .deliveryFlag(true).status(MesWmTransferStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> transferService.cancelTransfer(id), WM_TRANSFER_ALREADY_FINISHED);
        // 断言：不再解冻、不改状态
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
        verify(transferMapper, never()).updateById(any(MesWmTransferDO.class));
    }

}
