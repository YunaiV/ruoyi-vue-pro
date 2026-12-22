package cn.iocoder.yudao.module.mes.service.wm.miscreceipt;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.miscreceipt.vo.MesWmMiscReceiptSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.miscreceipt.MesWmMiscReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.miscreceipt.MesWmMiscReceiptLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.miscreceipt.MesWmMiscReceiptMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmMiscReceiptStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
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

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_RECEIPT_CANCEL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_RECEIPT_NO_LINE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_RECEIPT_STATUS_NOT_APPROVED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_RECEIPT_STATUS_NOT_PREPARE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_TRANSACTION_WAREHOUSE_FROZEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmMiscReceiptServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmMiscReceiptServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmMiscReceiptServiceImpl miscReceiptService;

    @Mock
    private MesWmMiscReceiptMapper miscReceiptMapper;
    @Mock
    private MesWmMiscReceiptLineService miscReceiptLineService;
    @Mock
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testUpdateMiscReceipt_notPrepare() {
        // 准备参数
        MesWmMiscReceiptSaveReqVO reqVO = new MesWmMiscReceiptSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("MR001");
        reqVO.setName("杂项入库");
        // mock 方法（已审批的入库单）
        when(miscReceiptMapper.selectById(eq(1L))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(1L).code("MR001").status(MesWmMiscReceiptStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptService.updateMiscReceipt(reqVO), WM_MISC_RECEIPT_STATUS_NOT_PREPARE);
        // 断言：不校验编码、不更新
        verify(miscReceiptMapper, never()).selectByCode(anyString());
        verify(miscReceiptMapper, never()).updateById(any(MesWmMiscReceiptDO.class));
    }

    @Test
    public void testSubmitMiscReceipt_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿入库单，没有行）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.PREPARE.getStatus()).build());
        when(miscReceiptLineService.getMiscReceiptLineListByReceiptId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptService.submitMiscReceipt(id), WM_MISC_RECEIPT_NO_LINE);
        // 断言：保持草稿
        verify(miscReceiptMapper, never()).updateById(any(MesWmMiscReceiptDO.class));
    }

    @Test
    public void testSubmitMiscReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿入库单，有一条行）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.PREPARE.getStatus()).build());
        when(miscReceiptLineService.getMiscReceiptLineListByReceiptId(eq(id))).thenReturn(Collections.singletonList(
                MesWmMiscReceiptLineDO.builder().id(11L).receiptId(id).itemId(101L).quantity(new BigDecimal("10")).build()));

        // 调用
        miscReceiptService.submitMiscReceipt(id);
        // 断言：变为已审批，提交时不增加库存
        ArgumentCaptor<MesWmMiscReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmMiscReceiptDO.class);
        verify(miscReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmMiscReceiptStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

    @Test
    public void testFinishMiscReceipt_notApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍是草稿的入库单）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptService.finishMiscReceipt(id), WM_MISC_RECEIPT_STATUS_NOT_APPROVED);
        // 断言：不查询行、不增加库存、不改状态
        verify(miscReceiptLineService, never()).getMiscReceiptLineListByReceiptId(anyLong());
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(miscReceiptMapper, never()).updateById(any(MesWmMiscReceiptDO.class));
    }

    @Test
    public void testFinishMiscReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已审批的入库单）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（两行分别入到不同库位）
        MesWmMiscReceiptLineDO line11 = MesWmMiscReceiptLineDO.builder().id(11L).receiptId(id)
                .itemId(101L).quantity(new BigDecimal("10"))
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmMiscReceiptLineDO line12 = MesWmMiscReceiptLineDO.builder().id(12L).receiptId(id)
                .itemId(102L).quantity(new BigDecimal("2.5"))
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        when(miscReceiptLineService.getMiscReceiptLineListByReceiptId(eq(id))).thenReturn(Arrays.asList(line11, line12));

        // 调用
        miscReceiptService.finishMiscReceipt(id);
        // 断言：每行生成一条数量为正的入库事务
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> transactionCaptor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getValue();
        assertEquals(2, transactions.size());
        assertReceiptTransaction(transactions.get(0), line11);
        assertReceiptTransaction(transactions.get(1), line12);
        // 断言：入库单变为已完成
        ArgumentCaptor<MesWmMiscReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmMiscReceiptDO.class);
        verify(miscReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmMiscReceiptStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testFinishMiscReceipt_transactionFail() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已审批的入库单）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.APPROVED.getStatus()).build());
        when(miscReceiptLineService.getMiscReceiptLineListByReceiptId(eq(id))).thenReturn(Collections.singletonList(
                MesWmMiscReceiptLineDO.builder().id(11L).receiptId(id).itemId(101L).quantity(new BigDecimal("10"))
                        .warehouseId(41L).locationId(51L).areaId(61L).build()));
        // mock 方法（目标仓库已冻结，入库失败）
        doThrow(exception(WM_TRANSACTION_WAREHOUSE_FROZEN, "原料仓")).when(wmTransactionService).createTransactionList(anyList());

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptService.finishMiscReceipt(id), WM_TRANSACTION_WAREHOUSE_FROZEN, "原料仓");
        // 断言：不更新为已完成
        verify(miscReceiptMapper, never()).updateById(any(MesWmMiscReceiptDO.class));
    }

    /**
     * 断言一条入库单行生成的入库事务，并关联到入库单 MR001
     *
     * 批次字段不在这里断言：当前实现生成入库事务时未传入行上的批次号
     *
     * @param transaction 入库事务
     * @param line 入库单行
     */
    private static void assertReceiptTransaction(MesWmTransactionSaveReqBO transaction, MesWmMiscReceiptLineDO line) {
        assertEquals(MesWmTransactionTypeEnum.IN.getType(), transaction.getType());
        assertEquals(line.getItemId(), transaction.getItemId());
        assertEquals(0, line.getQuantity().compareTo(transaction.getQuantity()));
        assertEquals(line.getWarehouseId(), transaction.getWarehouseId());
        assertEquals(line.getLocationId(), transaction.getLocationId());
        assertEquals(line.getAreaId(), transaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_MISC_RECPT, transaction.getBizType());
        assertEquals(line.getReceiptId(), transaction.getBizId());
        assertEquals("MR001", transaction.getBizCode());
        assertEquals(line.getId(), transaction.getBizLineId());
    }

    @Test
    public void testCancelMiscReceipt_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的入库单）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptService.cancelMiscReceipt(id), WM_MISC_RECEIPT_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(miscReceiptMapper, never()).updateById(any(MesWmMiscReceiptDO.class));
    }

    @Test
    public void testCancelMiscReceipt_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的入库单）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptService.cancelMiscReceipt(id), WM_MISC_RECEIPT_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(miscReceiptMapper, never()).updateById(any(MesWmMiscReceiptDO.class));
    }

    @Test
    public void testCancelMiscReceipt_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已审批的入库单）
        when(miscReceiptMapper.selectById(eq(id))).thenReturn(MesWmMiscReceiptDO.builder()
                .id(id).code("MR001").status(MesWmMiscReceiptStatusEnum.APPROVED.getStatus()).build());

        // 调用
        miscReceiptService.cancelMiscReceipt(id);
        // 断言：变为已取消，不增加库存
        ArgumentCaptor<MesWmMiscReceiptDO> updateCaptor = ArgumentCaptor.forClass(MesWmMiscReceiptDO.class);
        verify(miscReceiptMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmMiscReceiptStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

}
