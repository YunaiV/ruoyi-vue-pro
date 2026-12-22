package cn.iocoder.yudao.module.mes.service.wm.returnsales;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnsales.MesWmReturnSalesDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnsales.MesWmReturnSalesDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnsales.MesWmReturnSalesLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.returnsales.MesWmReturnSalesMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmReturnSalesStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.client.MesMdClientService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_SALES_DETAIL_QUANTITY_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_SALES_STATUS_NOT_APPROVED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmReturnSalesServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmReturnSalesServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmReturnSalesServiceImpl returnSalesService;

    @Mock
    private MesWmReturnSalesMapper returnSalesMapper;
    @Mock
    private MesWmReturnSalesLineService returnSalesLineService;
    @Mock
    private MesWmReturnSalesDetailService returnSalesDetailService;
    @Mock
    private MesMdClientService clientService;
    @Mock
    private MesMdItemService itemService;
    @Mock
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testStockReturnSales_statusNotApproved() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的退货单，再次上架会重复入账）
        when(returnSalesMapper.selectById(eq(id))).thenReturn(MesWmReturnSalesDO.builder()
                .id(id).code("RS001").status(MesWmReturnSalesStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnSalesService.stockReturnSales(id), WM_RETURN_SALES_STATUS_NOT_APPROVED);
        // 断言：不核对数量、不入账、不改状态
        verify(returnSalesLineService, never()).getReturnSalesLineListByReturnId(anyLong());
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(returnSalesMapper, never()).updateById(any(MesWmReturnSalesDO.class));
    }

    @Test
    public void testStockReturnSales_lineQuantityNotEnough() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的退货单）
        when(returnSalesMapper.selectById(eq(id))).thenReturn(MesWmReturnSalesDO.builder()
                .id(id).code("RS001").status(MesWmReturnSalesStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 已足量上架，行 12 还差 0.01）
        when(returnSalesLineService.getReturnSalesLineListByReturnId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnSalesLineDO.builder().id(11L).returnId(id).itemId(101L).quantity(new BigDecimal("10")).build(),
                MesWmReturnSalesLineDO.builder().id(12L).returnId(id).itemId(102L).quantity(new BigDecimal("5.50")).build()));
        when(returnSalesDetailService.getReturnSalesDetailListByReturnId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().id(21L).returnId(id).lineId(11L).itemId(101L).quantity(new BigDecimal("4")).build(),
                MesWmReturnSalesDetailDO.builder().id(22L).returnId(id).lineId(11L).itemId(101L).quantity(new BigDecimal("6")).build(),
                MesWmReturnSalesDetailDO.builder().id(23L).returnId(id).lineId(12L).itemId(102L).quantity(new BigDecimal("5.49")).build()));
        // mock 方法（未完成上架的物料）
        when(itemService.validateItemExistsAndEnable(eq(102L))).thenReturn(
                MesMdItemDO.builder().id(102L).code("ITEM102").name("退货物料").build());

        // 调用，并断言异常
        assertServiceException(() -> returnSalesService.stockReturnSales(id), WM_RETURN_SALES_DETAIL_QUANTITY_MISMATCH);
        // 断言：只查不足行的物料，不入账、不改状态
        verify(itemService, never()).validateItemExistsAndEnable(eq(101L));
        verify(wmTransactionService, never()).createTransactionList(anyList());
        verify(returnSalesMapper, never()).updateById(any(MesWmReturnSalesDO.class));
    }

    @Test
    public void testStockReturnSales_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（待上架的退货单）
        when(returnSalesMapper.selectById(eq(id))).thenReturn(MesWmReturnSalesDO.builder()
                .id(id).code("RS001").status(MesWmReturnSalesStatusEnum.APPROVED.getStatus()).build());
        // mock 方法（行 11 拆两个库位上架，行 12 的明细小数位与行数量不同但数值相等）
        when(returnSalesLineService.getReturnSalesLineListByReturnId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnSalesLineDO.builder().id(11L).returnId(id).itemId(101L).quantity(new BigDecimal("10")).build(),
                MesWmReturnSalesLineDO.builder().id(12L).returnId(id).itemId(102L).quantity(new BigDecimal("3")).build()));
        MesWmReturnSalesDetailDO detail01 = MesWmReturnSalesDetailDO.builder().id(21L).returnId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("4")).batchId(31L).batchCode("B31")
                .warehouseId(41L).locationId(51L).areaId(61L).build();
        MesWmReturnSalesDetailDO detail02 = MesWmReturnSalesDetailDO.builder().id(22L).returnId(id).lineId(11L)
                .itemId(101L).quantity(new BigDecimal("6")).batchId(31L).batchCode("B31")
                .warehouseId(42L).locationId(52L).areaId(62L).build();
        MesWmReturnSalesDetailDO detail03 = MesWmReturnSalesDetailDO.builder().id(23L).returnId(id).lineId(12L)
                .itemId(102L).quantity(new BigDecimal("3.000")).batchId(32L).batchCode("B32")
                .warehouseId(43L).locationId(53L).areaId(63L).build();
        when(returnSalesDetailService.getReturnSalesDetailListByReturnId(eq(id)))
                .thenReturn(Arrays.asList(detail01, detail02, detail03));

        // 调用
        returnSalesService.stockReturnSales(id);
        // 断言：数量足够时不查物料
        verify(itemService, never()).validateItemExistsAndEnable(anyLong());
        // 断言：每条明细各入库一笔
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> transactionCaptor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(transactionCaptor.capture());
        List<MesWmTransactionSaveReqBO> transactions = transactionCaptor.getValue();
        assertEquals(3, transactions.size());
        assertTransaction(transactions.get(0), detail01);
        assertTransaction(transactions.get(1), detail02);
        assertTransaction(transactions.get(2), detail03);
        // 断言：退货单变为已完成
        ArgumentCaptor<MesWmReturnSalesDO> updateCaptor = ArgumentCaptor.forClass(MesWmReturnSalesDO.class);
        verify(returnSalesMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmReturnSalesStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
    }

    /**
     * 断言入库事务与上架明细一致，并关联到退货单 RS001
     */
    private static void assertTransaction(MesWmTransactionSaveReqBO transaction, MesWmReturnSalesDetailDO detail) {
        assertEquals(MesWmTransactionTypeEnum.IN.getType(), transaction.getType());
        assertEquals(detail.getItemId(), transaction.getItemId());
        assertEquals(0, detail.getQuantity().compareTo(transaction.getQuantity()));
        assertEquals(detail.getBatchId(), transaction.getBatchId());
        assertEquals(detail.getBatchCode(), transaction.getBatchCode());
        assertEquals(detail.getWarehouseId(), transaction.getWarehouseId());
        assertEquals(detail.getLocationId(), transaction.getLocationId());
        assertEquals(detail.getAreaId(), transaction.getAreaId());
        assertEquals(MesBizTypeConstants.WM_RETURN_SALES, transaction.getBizType());
        assertEquals(detail.getReturnId(), transaction.getBizId());
        assertEquals("RS001", transaction.getBizCode());
        assertEquals(detail.getLineId(), transaction.getBizLineId());
    }

    @Test
    public void testCheckReturnSalesQuantity_equal() {
        // 准备参数
        Long id = 1L;
        // mock 方法（两行的明细合计都等于行数量，小数位不同）
        when(returnSalesLineService.getReturnSalesLineListByReturnId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnSalesLineDO.builder().id(11L).quantity(new BigDecimal("10")).build(),
                MesWmReturnSalesLineDO.builder().id(12L).quantity(new BigDecimal("2.5")).build()));
        when(returnSalesDetailService.getReturnSalesDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("4")).build(),
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("6.00")).build()));
        when(returnSalesDetailService.getReturnSalesDetailListByLineId(eq(12L))).thenReturn(Collections.singletonList(
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("2.500")).build()));

        // 调用
        Boolean result = returnSalesService.checkReturnSalesQuantity(id);
        // 断言
        assertTrue(result);
    }

    @Test
    public void testCheckReturnSalesQuantity_detailLess() {
        // 准备参数
        Long id = 1L;
        // mock 方法（行 11 相等，行 12 的明细合计少 0.01）
        when(returnSalesLineService.getReturnSalesLineListByReturnId(eq(id))).thenReturn(Arrays.asList(
                MesWmReturnSalesLineDO.builder().id(11L).quantity(new BigDecimal("10")).build(),
                MesWmReturnSalesLineDO.builder().id(12L).quantity(new BigDecimal("2.50")).build()));
        when(returnSalesDetailService.getReturnSalesDetailListByLineId(eq(11L))).thenReturn(Collections.singletonList(
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("10.00")).build()));
        when(returnSalesDetailService.getReturnSalesDetailListByLineId(eq(12L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("1.25")).build(),
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("1.24")).build()));

        // 调用
        Boolean result = returnSalesService.checkReturnSalesQuantity(id);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testCheckReturnSalesQuantity_detailMore() {
        // 准备参数
        Long id = 1L;
        // mock 方法（明细合计比行数量多 0.01，同样视为不一致）
        when(returnSalesLineService.getReturnSalesLineListByReturnId(eq(id))).thenReturn(Collections.singletonList(
                MesWmReturnSalesLineDO.builder().id(11L).quantity(new BigDecimal("10")).build()));
        when(returnSalesDetailService.getReturnSalesDetailListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("4.005")).build(),
                MesWmReturnSalesDetailDO.builder().quantity(new BigDecimal("6.005")).build()));

        // 调用
        Boolean result = returnSalesService.checkReturnSalesQuantity(id);
        // 断言
        assertFalse(result);
    }

}
