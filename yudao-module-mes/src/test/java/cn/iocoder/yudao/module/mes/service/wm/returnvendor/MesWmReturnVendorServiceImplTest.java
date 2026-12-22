package cn.iocoder.yudao.module.mes.service.wm.returnvendor;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.returnvendor.vo.MesWmReturnVendorSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnvendor.MesWmReturnVendorDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnvendor.MesWmReturnVendorDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnvendor.MesWmReturnVendorLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.returnvendor.MesWmReturnVendorMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmReturnVendorStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.vendor.MesMdVendorService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmReturnVendorServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmReturnVendorServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmReturnVendorServiceImpl returnVendorService;

    @Mock
    private MesWmReturnVendorMapper returnVendorMapper;
    @Mock
    private MesWmReturnVendorLineService returnVendorLineService;
    @Mock
    private MesWmReturnVendorDetailService returnVendorDetailService;
    @Mock
    private MesMdVendorService vendorService;
    @Mock
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testCreateReturnVendor_success() {
        // 准备参数
        MesWmReturnVendorSaveReqVO reqVO = new MesWmReturnVendorSaveReqVO().setCode("RV001").setVendorId(10L);
        // mock 方法（插入后回填编号）
        when(returnVendorMapper.insert(any(MesWmReturnVendorDO.class))).thenAnswer(invocation -> {
            invocation.<MesWmReturnVendorDO>getArgument(0).setId(1L);
            return 1;
        });

        // 调用
        Long id = returnVendorService.createReturnVendor(reqVO);
        // 断言：校验供应商，以草稿状态插入
        assertEquals(1L, id);
        verify(vendorService).validateVendorExistsAndEnable(eq(10L));
        ArgumentCaptor<MesWmReturnVendorDO> insertCaptor = ArgumentCaptor.forClass(MesWmReturnVendorDO.class);
        verify(returnVendorMapper).insert(insertCaptor.capture());
        assertEquals("RV001", insertCaptor.getValue().getCode());
        assertEquals(10L, insertCaptor.getValue().getVendorId());
        assertEquals(MesWmReturnVendorStatusEnum.PREPARE.getStatus(), insertCaptor.getValue().getStatus());
    }

    @Test
    public void testCreateReturnVendor_codeDuplicate() {
        // 准备参数
        MesWmReturnVendorSaveReqVO reqVO = new MesWmReturnVendorSaveReqVO().setCode("RV001").setVendorId(10L);
        // mock 方法（编号已被退货单 2 使用）
        when(returnVendorMapper.selectByCode(eq("RV001"))).thenReturn(MesWmReturnVendorDO.builder()
                .id(2L).code("RV001").build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.createReturnVendor(reqVO), WM_RETURN_VENDOR_CODE_DUPLICATE);
        // 断言：不插入
        verify(returnVendorMapper, never()).insert(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testUpdateReturnVendor_vendorDisabled() {
        // 准备参数
        MesWmReturnVendorSaveReqVO reqVO = new MesWmReturnVendorSaveReqVO().setId(1L).setCode("RV001").setVendorId(10L);
        // mock 方法（草稿退货单）
        when(returnVendorMapper.selectById(eq(1L))).thenReturn(MesWmReturnVendorDO.builder()
                .id(1L).status(MesWmReturnVendorStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（供应商已禁用）
        doThrow(exception(MD_VENDOR_IS_DISABLE)).when(vendorService).validateVendorExistsAndEnable(eq(10L));

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.updateReturnVendor(reqVO), MD_VENDOR_IS_DISABLE);
        // 断言：不再校验编号、不更新
        verify(returnVendorMapper, never()).selectByCode(anyString());
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testUpdateReturnVendor_statusInvalid() {
        // 准备参数
        MesWmReturnVendorSaveReqVO reqVO = new MesWmReturnVendorSaveReqVO().setId(1L).setCode("RV001").setVendorId(10L);
        // mock 方法（已提交的退货单）
        when(returnVendorMapper.selectById(eq(1L))).thenReturn(MesWmReturnVendorDO.builder()
                .id(1L).status(MesWmReturnVendorStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.updateReturnVendor(reqVO), WM_RETURN_VENDOR_STATUS_INVALID);
        // 断言：不校验供应商、不更新
        verify(vendorService, never()).validateVendorExistsAndEnable(anyLong());
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testUpdateReturnVendor_sameCode() {
        // 准备参数
        MesWmReturnVendorSaveReqVO reqVO = new MesWmReturnVendorSaveReqVO().setId(1L).setCode("RV001").setVendorId(10L);
        // mock 方法（草稿退货单，编号就是它自己的）
        MesWmReturnVendorDO returnVendor = MesWmReturnVendorDO.builder()
                .id(1L).code("RV001").status(MesWmReturnVendorStatusEnum.PREPARE.getStatus()).build();
        when(returnVendorMapper.selectById(eq(1L))).thenReturn(returnVendor);
        when(returnVendorMapper.selectByCode(eq("RV001"))).thenReturn(returnVendor);

        // 调用
        returnVendorService.updateReturnVendor(reqVO);
        // 断言
        ArgumentCaptor<MesWmReturnVendorDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnVendorDO.class);
        verify(returnVendorMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals("RV001", updateCaptor.getValue().getCode());
        assertEquals(10L, updateCaptor.getValue().getVendorId());
    }

    @Test
    public void testDeleteReturnVendor_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退货单）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.PREPARE.getStatus()).build());

        // 调用
        returnVendorService.deleteReturnVendor(id);
        // 断言：依次删除明细、行、主表
        InOrder inOrder = inOrder(returnVendorDetailService, returnVendorLineService, returnVendorMapper);
        inOrder.verify(returnVendorDetailService).deleteReturnVendorDetailByReturnId(eq(id));
        inOrder.verify(returnVendorLineService).deleteReturnVendorLineByReturnId(eq(id));
        inOrder.verify(returnVendorMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteReturnVendor_statusInvalid() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退货的退货单）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.APPROVED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.deleteReturnVendor(id), WM_RETURN_VENDOR_STATUS_INVALID);
        // 断言：不删除任何数据
        verify(returnVendorDetailService, never()).deleteReturnVendorDetailByReturnId(anyLong());
        verify(returnVendorLineService, never()).deleteReturnVendorLineByReturnId(anyLong());
        verify(returnVendorMapper, never()).deleteById(anyLong());
    }

    @Test
    public void testSubmitReturnVendor_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退货单，有一条行）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.PREPARE.getStatus()).build());
        when(returnVendorLineService.getReturnVendorLineListByReturnId(eq(id))).thenReturn(Collections.singletonList(
                MesWmReturnVendorLineDO.builder().id(11L).returnId(id).build()));

        // 调用
        returnVendorService.submitReturnVendor(id);
        // 断言：退货单变为待拣货
        assertStatusUpdated(id, MesWmReturnVendorStatusEnum.APPROVING);
    }

    @Test
    public void testSubmitReturnVendor_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退货单，没有行）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.PREPARE.getStatus()).build());
        when(returnVendorLineService.getReturnVendorLineListByReturnId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.submitReturnVendor(id), WM_RETURN_VENDOR_NO_LINE);
        // 断言：不改状态
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testSubmitReturnVendor_statusInvalid() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已提交的退货单，重复提交）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.submitReturnVendor(id), WM_RETURN_VENDOR_STATUS_INVALID);
        // 断言：不查行、不改状态
        verify(returnVendorLineService, never()).getReturnVendorLineListByReturnId(anyLong());
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testSubmitReturnVendor_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.submitReturnVendor(1L), WM_RETURN_VENDOR_NOT_EXISTS);
        // 断言：不改状态
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testStockReturnVendor_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的退货单）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.APPROVING.getStatus()).build());

        // 调用
        returnVendorService.stockReturnVendor(id);
        // 断言：退货单变为待执行退货
        assertStatusUpdated(id, MesWmReturnVendorStatusEnum.APPROVED);
    }

    @Test
    public void testStockReturnVendor_statusInvalid() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿退货单，未提交就拣货）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.stockReturnVendor(id), WM_RETURN_VENDOR_STATUS_INVALID);
        // 断言：不改状态
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testFinishReturnVendor_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退货的退货单，供应商 10）
        MesWmReturnVendorDO returnVendor = MesWmReturnVendorDO.builder().id(id).code("RV001").vendorId(10L)
                .status(MesWmReturnVendorStatusEnum.APPROVED.getStatus()).build();
        when(returnVendorMapper.selectById(eq(id))).thenReturn(returnVendor);
        // mock 方法（行 11 从两个库位拣货，行 12 是另一批次）
        MesWmReturnVendorDetailDO detail01 = MesWmReturnVendorDetailDO.builder().id(21L).returnId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L).batchCode("B31")
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmReturnVendorDetailDO detail02 = MesWmReturnVendorDetailDO.builder().id(22L).returnId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("6.50")).batchId(31L).batchCode("B31")
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        MesWmReturnVendorDetailDO detail03 = MesWmReturnVendorDetailDO.builder().id(23L).returnId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("3")).batchId(32L).batchCode("B32")
                .warehouseId(43L).locationId(53L).areaId(63L).build();
        when(returnVendorDetailService.getReturnVendorDetailListByReturnId(eq(id)))
                .thenReturn(Arrays.asList(detail01, detail02, detail03));

        // 调用
        returnVendorService.finishReturnVendor(id);
        // 断言：每条明细各出库一笔，数量取负
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> transactionCaptor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getValue();
        assertEquals(3, transactions.size());
        assertTransaction(transactions.get(0), detail01, new BigDecimal("-4"));
        assertTransaction(transactions.get(1), detail02, new BigDecimal("-6.5"));
        assertTransaction(transactions.get(2), detail03, new BigDecimal("-3"));
        // 断言：退货单变为已完成
        assertStatusUpdated(id, MesWmReturnVendorStatusEnum.FINISHED);
    }

    /**
     * 断言出库事务与拣货明细一致，并关联到供应商 10 的退货单 RV001
     */
    private static void assertTransaction(MesWmTransactionSaveReqBO transaction, MesWmReturnVendorDetailDO detail,
                                          BigDecimal expectedQuantity) {
        assertEquals(MesWmTransactionTypeEnum.OUT.getType(), transaction.getType());
        assertEquals(detail.getItemId(), transaction.getItemId());
        assertEquals(0, expectedQuantity.compareTo(transaction.getQuantity()));
        assertEquals(detail.getBatchId(), transaction.getBatchId());
        assertEquals(detail.getBatchCode(), transaction.getBatchCode());
        assertEquals(detail.getWarehouseId(), transaction.getWarehouseId());
        assertEquals(detail.getLocationId(), transaction.getLocationId());
        assertEquals(detail.getAreaId(), transaction.getAreaId());
        assertEquals(10L, transaction.getVendorId());
        assertEquals(MesBizTypeConstants.WM_RETURN_VENDOR, transaction.getBizType());
        assertEquals(detail.getReturnId(), transaction.getBizId());
        assertEquals("RV001", transaction.getBizCode());
        assertEquals(detail.getLineId(), transaction.getBizLineId());
    }

    @Test
    public void testFinishReturnVendor_statusInvalid() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待拣货的退货单，未拣货就执行退货）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.finishReturnVendor(id), WM_RETURN_VENDOR_STATUS_INVALID);
        // 断言：不查明细、不出库、不改状态
        verify(returnVendorDetailService, never()).getReturnVendorDetailListByReturnId(anyLong());
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testFinishReturnVendor_noDetail() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退货的退货单，没有拣货明细）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).code("RV001").vendorId(10L).status(MesWmReturnVendorStatusEnum.APPROVED.getStatus()).build());
        when(returnVendorDetailService.getReturnVendorDetailListByReturnId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.finishReturnVendor(id), WM_RETURN_VENDOR_NO_DETAIL);
        // 断言：不出库、不改状态
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testFinishReturnVendor_stockFail() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退货的退货单，有一条拣货明细）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).code("RV001").vendorId(10L).status(MesWmReturnVendorStatusEnum.APPROVED.getStatus()).build());
        when(returnVendorDetailService.getReturnVendorDetailListByReturnId(eq(id))).thenReturn(Collections.singletonList(
                MesWmReturnVendorDetailDO.builder().id(21L).returnId(id).lineId(11L).itemId(101L)
                        .quantity(new BigDecimal("4")).warehouseId(41L).locationId(51L).areaId(61L).build()));
        // mock 方法（库存不足，扣减失败）
        doThrow(exception(WM_MATERIAL_STOCK_INSUFFICIENT)).when(wmTransactionService).createTransactionList(anyList());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.finishReturnVendor(id), WM_MATERIAL_STOCK_INSUFFICIENT);
        // 断言：不发完成状态更新
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testCancelReturnVendor_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待执行退货的退货单）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.APPROVED.getStatus()).build());

        // 调用
        returnVendorService.cancelReturnVendor(id);
        // 断言：退货单变为已取消
        assertStatusUpdated(id, MesWmReturnVendorStatusEnum.CANCELED);
    }

    @Test
    public void testCancelReturnVendor_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的退货单，库存已扣减）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.cancelReturnVendor(id), WM_RETURN_VENDOR_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testCancelReturnVendor_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已取消的退货单，重复取消）
        when(returnVendorMapper.selectById(eq(id))).thenReturn(MesWmReturnVendorDO.builder()
                .id(id).status(MesWmReturnVendorStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnVendorService.cancelReturnVendor(id), WM_RETURN_VENDOR_CANCEL_NOT_ALLOWED);
        // 断言：不改状态
        verify(returnVendorMapper, never()).updateById(any(MesWmReturnVendorDO.class));
    }

    @Test
    public void testCheckReturnVendorQuantity_equal() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 的明细合计等于行数量，小数位不同；行 12 未填数量，不参与比较）
        when(returnVendorLineService.getReturnVendorLineListByReturnId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnVendorLineDO.builder().id(11L).quantity(new BigDecimal("10")).build(),
                MesWmReturnVendorLineDO.builder().id(12L).build()));
        when(returnVendorDetailService.getReturnVendorDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnVendorDetailDO.builder().quantity(new BigDecimal("4")).build(),
                MesWmReturnVendorDetailDO.builder().quantity(new BigDecimal("6.00")).build()));
        when(returnVendorDetailService.getReturnVendorDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmReturnVendorDetailDO.builder().quantity(new BigDecimal("1")).build()));

        // 调用
        Boolean result = returnVendorService.checkReturnVendorQuantity(id);
        // 断言
        assertTrue(result);
    }

    @Test
    public void testCheckReturnVendorQuantity_mismatch() {
        // 准备参数
        Long id = 1L;
        // mock 方法（明细合计比行数量少 0.01）
        when(returnVendorLineService.getReturnVendorLineListByReturnId(eq(id))).thenReturn(Collections.singletonList(
                MesWmReturnVendorLineDO.builder().id(11L).quantity(new BigDecimal("2.50")).build()));
        when(returnVendorDetailService.getReturnVendorDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnVendorDetailDO.builder().quantity(new BigDecimal("1.25")).build(),
                MesWmReturnVendorDetailDO.builder().quantity(new BigDecimal("1.24")).build()));

        // 调用
        Boolean result = returnVendorService.checkReturnVendorQuantity(id);
        // 断言
        assertFalse(result);
    }

    /**
     * 断言退货单 {@code id} 只更新为 {@code status}
     */
    private void assertStatusUpdated(Long id, MesWmReturnVendorStatusEnum status) {
        ArgumentCaptor<MesWmReturnVendorDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnVendorDO.class);
        verify(returnVendorMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(status.getStatus(), updateCaptor.getValue().getStatus());
    }

}
