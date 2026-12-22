package cn.iocoder.yudao.module.mes.service.wm.miscissue;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.miscissue.vo.MesWmMiscIssueSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.miscissue.MesWmMiscIssueDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.miscissue.MesWmMiscIssueLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.miscissue.MesWmMiscIssueMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmMiscIssueStatusEnum;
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
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MATERIAL_STOCK_INSUFFICIENT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_ISSUE_CANCEL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_ISSUE_NO_LINE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_ISSUE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmMiscIssueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmMiscIssueServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmMiscIssueServiceImpl miscIssueService;

    @Mock
    private MesWmMiscIssueMapper miscIssueMapper;
    @Mock
    private MesWmMiscIssueLineService miscIssueLineService;
    @Mock
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testUpdateMiscIssue_notPrepare() {
        // 准备参数
        MesWmMiscIssueSaveReqVO reqVO = new MesWmMiscIssueSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("MI001");
        reqVO.setName("杂项出库");
        // mock 方法（已提交、待执行出库的出库单）
        when(miscIssueMapper.selectById(eq(1L))).thenReturn(MesWmMiscIssueDO.builder()
                .id(1L).code("MI001").status(MesWmMiscIssueStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.updateMiscIssue(reqVO), WM_MISC_ISSUE_STATUS_INVALID);
        // 断言：不校验编码、不更新
        verify(miscIssueMapper, never()).selectByCode(anyString());
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    @Test
    public void testSubmitMiscIssue_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单，没有行）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.PREPARE.getStatus()).build());
        when(miscIssueLineService.getMiscIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.submitMiscIssue(id), WM_MISC_ISSUE_NO_LINE);
        // 断言：保持草稿
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    @Test
    public void testSubmitMiscIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿出库单，有一条行）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.PREPARE.getStatus()).build());
        when(miscIssueLineService.getMiscIssueLineListByIssueId(eq(id))).thenReturn(Collections.singletonList(
                MesWmMiscIssueLineDO.builder().id(11L).issueId(id).itemId(101L).quantity(new BigDecimal("10")).build()));

        // 调用
        miscIssueService.submitMiscIssue(id);
        // 断言：变为待执行出库，提交时不扣库存
        ArgumentCaptor<MesWmMiscIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmMiscIssueDO.class);
        verify(miscIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmMiscIssueStatusEnum.APPROVED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

    @Test
    public void testFinishMiscIssue_notApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（仍是草稿的出库单）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.finishMiscIssue(id), WM_MISC_ISSUE_STATUS_INVALID);
        // 断言：不查询行、不扣库存、不改状态
        verify(miscIssueLineService, never()).getMiscIssueLineListByIssueId(anyLong());
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    @Test
    public void testFinishMiscIssue_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的出库单，没有行）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.APPROVED.getStatus()).build());
        when(miscIssueLineService.getMiscIssueLineListByIssueId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.finishMiscIssue(id), WM_MISC_ISSUE_NO_LINE);
        // 断言：不扣库存、不改状态
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    @Test
    public void testFinishMiscIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的出库单）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 带批次，行 12 无批次，分别从不同库位出库）
        MesWmMiscIssueLineDO line11 = MesWmMiscIssueLineDO.builder().id(11L).issueId(id)
                .itemId(101L).quantity(new BigDecimal("10")).batchId(31L).batchCode("B31")
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmMiscIssueLineDO line12 = MesWmMiscIssueLineDO.builder().id(12L).issueId(id)
                .itemId(102L).quantity(new BigDecimal("2.5"))
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        when(miscIssueLineService.getMiscIssueLineListByIssueId(eq(id))).thenReturn(Arrays.asList(line11, line12));

        // 调用
        miscIssueService.finishMiscIssue(id);
        // 断言：校验有行、生成事务各读一次行列表
        verify(miscIssueLineService, times(2)).getMiscIssueLineListByIssueId(eq(id));
        // 断言：每行生成一条数量为负的出库事务
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> transactionCaptor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getValue();
        assertEquals(2, transactions.size());
        assertIssueTransaction(transactions.get(0), line11);
        assertIssueTransaction(transactions.get(1), line12);
        // 断言：出库单变为已完成
        ArgumentCaptor<MesWmMiscIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmMiscIssueDO.class);
        verify(miscIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmMiscIssueStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
    }

    @Test
    public void testFinishMiscIssue_stockInsufficient() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的出库单）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.APPROVED.getStatus()).build());
        when(miscIssueLineService.getMiscIssueLineListByIssueId(eq(id))).thenReturn(Collections.singletonList(
                MesWmMiscIssueLineDO.builder().id(11L).issueId(id).itemId(101L).quantity(new BigDecimal("10"))
                        .warehouseId(41L).locationId(51L).areaId(61L).build()));
        // mock 方法（库存不足，扣减失败）
        doThrow(exception(WM_MATERIAL_STOCK_INSUFFICIENT)).when(wmTransactionService).createTransactionList(anyList());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.finishMiscIssue(id), WM_MATERIAL_STOCK_INSUFFICIENT);
        // 断言：不更新为已完成
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    /**
     * 断言一条出库单行生成的出库事务，并关联到出库单 MI001
     *
     * @param transaction 出库事务
     * @param line 出库单行
     */
    private static void assertIssueTransaction(MesWmTransactionSaveReqBO transaction, MesWmMiscIssueLineDO line) {
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), transaction.getType());
        assertEquals(line.getItemId(), transaction.getItemId());
        assertEquals(0, line.getQuantity().negate().compareTo(transaction.getQuantity()));
        assertEquals(line.getBatchId(), transaction.getBatchId());
        assertEquals(line.getBatchCode(), transaction.getBatchCode());
        assertEquals(line.getWarehouseId(), transaction.getWarehouseId());
        assertEquals(line.getLocationId(), transaction.getLocationId());
        assertEquals(line.getAreaId(), transaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_MISC_ISSUE, transaction.getBizType());
        assertEquals(line.getIssueId(), transaction.getBizId());
        assertEquals("MI001", transaction.getBizCode());
        assertEquals(line.getId(), transaction.getBizLineId());
    }

    @Test
    public void testCancelMiscIssue_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的出库单）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.cancelMiscIssue(id), WM_MISC_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    @Test
    public void testCancelMiscIssue_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的出库单）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> miscIssueService.cancelMiscIssue(id), WM_MISC_ISSUE_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(miscIssueMapper, never()).updateById(any(MesWmMiscIssueDO.class));
    }

    @Test
    public void testCancelMiscIssue_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行出库的出库单）
        when(miscIssueMapper.selectById(eq(id))).thenReturn(MesWmMiscIssueDO.builder()
                .id(id).code("MI001").status(MesWmMiscIssueStatusEnum.APPROVED.getStatus()).build());

        // 调用
        miscIssueService.cancelMiscIssue(id);
        // 断言：变为已取消，不扣库存
        ArgumentCaptor<MesWmMiscIssueDO> updateCaptor = ArgumentCaptor.forClass(MesWmMiscIssueDO.class);
        verify(miscIssueMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmMiscIssueStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(wmTransactionService, never()).createTransactionList(anyList());
    }

}
