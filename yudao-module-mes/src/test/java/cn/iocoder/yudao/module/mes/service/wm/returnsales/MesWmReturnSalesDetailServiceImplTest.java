package cn.iocoder.yudao.module.mes.service.wm.returnsales;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.returnsales.vo.detail.MesWmReturnSalesDetailSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.batch.MesWmBatchDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnsales.MesWmReturnSalesDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnsales.MesWmReturnSalesDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnsales.MesWmReturnSalesLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.returnsales.MesWmReturnSalesDetailMapper;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmReturnSalesStatusEnum;
import cn.iocoder.yudao.module.mes.service.wm.batch.MesWmBatchService;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_SALES_DETAIL_QUANTITY_EXCEED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_SALES_STATUS_NOT_APPROVED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmReturnSalesDetailServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmReturnSalesDetailServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmReturnSalesDetailServiceImpl returnSalesDetailService;

    @Mock
    private MesWmReturnSalesDetailMapper returnSalesDetailMapper;
    @Mock
    private MesWmReturnSalesLineService returnSalesLineService;
    @Mock
    private MesWmReturnSalesService returnSalesService;
    @Mock
    private MesWmWarehouseAreaService warehouseAreaService;
    @Mock
    private MesWmBatchService batchService;
    @Mock
    private MesWmMaterialStockService materialStockService;

    @Test
    public void testCreateReturnSalesDetail_reachLimit() {
        // 准备参数（已有 9.99，本次 0.01，合计正好等于行数量 10）
        MesWmReturnSalesDetailSaveReqVO reqVO = buildSaveReqVO(null, new BigDecimal("0.01")).setBatchCode("B31");
        // mock 方法（待上架退货单下的行）
        mockApprovedLine();
        when(returnSalesDetailMapper.selectListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmReturnSalesDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("5.99")).build()));
        // mock 方法（按批次号回填批次编号）
        when(batchService.getBatchByCode(eq("B31"))).thenReturn(new MesWmBatchDO().setId(31L));
        // mock 方法（插入后由数据库分配编号）
        when(returnSalesDetailMapper.insert(any(MesWmReturnSalesDetailDO.class))).thenAnswer(invocation -> {
            invocation.<MesWmReturnSalesDetailDO>getArgument(0).setId(100L);
            return 1;
        });

        // 调用
        Long id = returnSalesDetailService.createReturnSalesDetail(reqVO);
        // 断言：库位关联、混放规则按请求校验
        verify(warehouseAreaService).validateWarehouseAreaExists(eq(41L), eq(51L), eq(61L));
        verify(materialStockService).validateAreaMixingRule(eq(61L), eq(101L), any());
        // 断言：插入的明细带回填后的批次编号
        assertEquals(100L, id);
        ArgumentCaptor<MesWmReturnSalesDetailDO> detailCaptor = ArgumentCaptor.forClass(MesWmReturnSalesDetailDO.class);
        verify(returnSalesDetailMapper).insert(detailCaptor.capture());
        MesWmReturnSalesDetailDO detail = detailCaptor.getValue();
        assertEquals(11L, detail.getLineId());
        assertEquals(101L, detail.getItemId());
        assertEquals(0, new BigDecimal("0.01").compareTo(detail.getQuantity()));
        assertEquals(31L, detail.getBatchId());
        assertEquals("B31", detail.getBatchCode());
    }

    @Test
    public void testCreateReturnSalesDetail_quantityExceed() {
        // 准备参数（已有 9.99，本次 0.02，合计超出行数量 0.01）
        MesWmReturnSalesDetailSaveReqVO reqVO = buildSaveReqVO(null, new BigDecimal("0.02")).setBatchCode("B31");
        // mock 方法（待上架退货单下的行）
        mockApprovedLine();
        when(returnSalesDetailMapper.selectListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("4")).build(),
                MesWmReturnSalesDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("5.99")).build()));

        // 调用，并断言异常
        assertServiceException(() -> returnSalesDetailService.createReturnSalesDetail(reqVO),
                WM_RETURN_SALES_DETAIL_QUANTITY_EXCEED);
        // 断言：没有插入明细，也不解析批次
        verify(returnSalesDetailMapper, never()).insert(any(MesWmReturnSalesDetailDO.class));
        verify(batchService, never()).getBatchByCode(anyString());
    }

    @Test
    public void testCreateReturnSalesDetail_statusNotApproved() {
        // 准备参数
        MesWmReturnSalesDetailSaveReqVO reqVO = buildSaveReqVO(null, new BigDecimal("1"));
        // mock 方法（行所属退货单还在待执行，未到上架阶段）
        when(returnSalesLineService.validateReturnSalesLineExists(eq(11L))).thenReturn(
                MesWmReturnSalesLineDO.builder().id(11L).returnId(1L).itemId(101L).quantity(new BigDecimal("10")).build());
        when(returnSalesService.validateReturnSalesExists(eq(1L))).thenReturn(MesWmReturnSalesDO.builder()
                .id(1L).status(MesWmReturnSalesStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> returnSalesDetailService.createReturnSalesDetail(reqVO),
                WM_RETURN_SALES_STATUS_NOT_APPROVED);
        // 断言：后续校验与插入都没有发生
        verify(warehouseAreaService, never()).validateWarehouseAreaExists(any(), any(), any());
        verify(returnSalesDetailMapper, never()).selectListByLineId(anyLong());
        verify(returnSalesDetailMapper, never()).insert(any(MesWmReturnSalesDetailDO.class));
    }

    @Test
    public void testUpdateReturnSalesDetail_excludeSelf() {
        // 准备参数（明细 21 由 6 改为 6.00，加上明细 22 的 4，正好等于行数量 10）
        MesWmReturnSalesDetailSaveReqVO reqVO = buildSaveReqVO(21L, new BigDecimal("6.00"));
        // mock 方法（被修改的明细存在）
        when(returnSalesDetailMapper.selectById(eq(21L))).thenReturn(
                MesWmReturnSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("6")).build());
        // mock 方法（待上架退货单下的行，已有明细含自身）
        mockApprovedLine();
        when(returnSalesDetailMapper.selectListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("6")).build(),
                MesWmReturnSalesDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("4")).build()));

        // 调用
        returnSalesDetailService.updateReturnSalesDetail(reqVO);
        // 断言：自身旧数量不重复计入，按新数量更新
        ArgumentCaptor<MesWmReturnSalesDetailDO> detailCaptor = ArgumentCaptor.forClass(MesWmReturnSalesDetailDO.class);
        verify(returnSalesDetailMapper).updateById(detailCaptor.capture());
        assertEquals(21L, detailCaptor.getValue().getId());
        assertEquals(0, new BigDecimal("6").compareTo(detailCaptor.getValue().getQuantity()));
    }

    @Test
    public void testUpdateReturnSalesDetail_quantityExceed() {
        // 准备参数（明细 21 改为 6.01，加上明细 22 的 4，超出行数量 0.01）
        MesWmReturnSalesDetailSaveReqVO reqVO = buildSaveReqVO(21L, new BigDecimal("6.01"));
        // mock 方法（被修改的明细存在）
        when(returnSalesDetailMapper.selectById(eq(21L))).thenReturn(
                MesWmReturnSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("6")).build());
        // mock 方法（待上架退货单下的行，只排除自身，其它明细仍计入）
        mockApprovedLine();
        when(returnSalesDetailMapper.selectListByLineId(eq(11L))).thenReturn(Arrays.asList(
                MesWmReturnSalesDetailDO.builder().id(21L).lineId(11L).quantity(new BigDecimal("6")).build(),
                MesWmReturnSalesDetailDO.builder().id(22L).lineId(11L).quantity(new BigDecimal("4")).build()));

        // 调用，并断言异常
        assertServiceException(() -> returnSalesDetailService.updateReturnSalesDetail(reqVO),
                WM_RETURN_SALES_DETAIL_QUANTITY_EXCEED);
        // 断言：明细未被更新
        verify(returnSalesDetailMapper, never()).updateById(any(MesWmReturnSalesDetailDO.class));
    }

    /**
     * 构建行 11（物料 101）在仓库 41、库区 51、库位 61 的保存请求
     */
    private static MesWmReturnSalesDetailSaveReqVO buildSaveReqVO(Long id, BigDecimal quantity) {
        return new MesWmReturnSalesDetailSaveReqVO().setId(id).setReturnId(1L).setLineId(11L).setItemId(101L)
                .setQuantity(quantity).setWarehouseId(41L).setLocationId(51L).setAreaId(61L);
    }

    /**
     * mock 行 11 存在（行数量 10），且所属退货单 1 处于待上架状态
     */
    private void mockApprovedLine() {
        when(returnSalesLineService.validateReturnSalesLineExists(eq(11L))).thenReturn(
                MesWmReturnSalesLineDO.builder().id(11L).returnId(1L).itemId(101L).quantity(new BigDecimal("10")).build());
        when(returnSalesService.validateReturnSalesExists(eq(1L))).thenReturn(MesWmReturnSalesDO.builder()
                .id(1L).status(MesWmReturnSalesStatusEnum.APPROVED.getStatus()).build());
    }

}
