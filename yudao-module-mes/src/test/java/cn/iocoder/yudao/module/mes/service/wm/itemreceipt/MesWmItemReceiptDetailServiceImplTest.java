package cn.iocoder.yudao.module.mes.service.wm.itemreceipt;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.itemreceipt.vo.detail.MesWmItemReceiptDetailSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.itemreceipt.MesWmItemReceiptDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.itemreceipt.MesWmItemReceiptLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.itemreceipt.MesWmItemReceiptDetailMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.wm.batch.MesWmBatchService;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmItemReceiptDetailServiceImpl} 的单元测试类
 */
@Import(MesWmItemReceiptDetailServiceImpl.class)
public class MesWmItemReceiptDetailServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmItemReceiptDetailServiceImpl itemReceiptDetailService;

    @Resource
    private MesWmItemReceiptDetailMapper itemReceiptDetailMapper;

    @MockitoBean
    private MesWmItemReceiptService itemReceiptService;
    @MockitoBean
    private MesWmItemReceiptLineService itemReceiptLineService;
    @MockitoBean
    private MesWmWarehouseAreaService warehouseAreaService;
    @MockitoBean
    private MesWmMaterialStockService materialStockService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesWmBatchService batchService;

    @Test
    public void testCreateItemReceiptDetail_inheritLineBatch() {
        // 准备参数：明细自带的批次与入库单行不同
        MesWmItemReceiptDetailSaveReqVO reqVO = createReqVO().setBatchId(999L);
        // mock 数据（另一个入库单行下已有一条明细）
        MesWmItemReceiptDetailDO otherDetail = new MesWmItemReceiptDetailDO().setReceiptId(1L).setLineId(12L)
                .setItemId(2L).setAreaId(3L).setQuantity(new BigDecimal("100")).setBatchId(33L);
        itemReceiptDetailMapper.insert(otherDetail);
        // mock 方法（入库单行带批次 22、入库数量 5，物料启用批次管理）
        mockLine(22L, new BigDecimal("5"));
        mockItem(true);

        // 调用
        Long detailId = itemReceiptDetailService.createItemReceiptDetail(reqVO);
        // 断言：批次校验、混放校验都用入库单行的批次
        verify(batchService).validateBatchExists(22L, 2L);
        verify(materialStockService).validateAreaMixingRule(3L, 2L, 22L);
        // 断言：落库的明细带的是入库单行的批次
        MesWmItemReceiptDetailDO detail = itemReceiptDetailMapper.selectById(detailId);
        assertEquals(22L, detail.getBatchId());
        assertEquals(1L, detail.getReceiptId());
        assertEquals(11L, detail.getLineId());
        assertEquals(2L, detail.getItemId());
        assertEquals(3L, detail.getAreaId());
        assertEquals(0, BigDecimal.ONE.compareTo(detail.getQuantity()));
        // 断言：另一个入库单行的明细不受影响
        assertEquals(2L, itemReceiptDetailMapper.selectCount());
        assertEquals(33L, itemReceiptDetailMapper.selectById(otherDetail.getId()).getBatchId());
    }

    @Test
    public void testCreateItemReceiptDetail_batchRequired() {
        // 准备参数
        MesWmItemReceiptDetailSaveReqVO reqVO = createReqVO();
        // mock 方法（入库单行没有批次，物料启用批次管理）
        mockLine(null, null);
        mockItem(true);

        // 调用，并断言异常
        assertServiceException(() -> itemReceiptDetailService.createItemReceiptDetail(reqVO), MD_ITEM_BATCH_REQUIRED);
        // 断言：没有落库
        assertEquals(0L, itemReceiptDetailMapper.selectCount());
    }

    @Test
    public void testCreateItemReceiptDetail_lineMismatch() {
        // 准备参数：明细的入库单不是行所属的入库单
        MesWmItemReceiptDetailSaveReqVO reqVO = createReqVO().setReceiptId(99L);
        // mock 方法（入库单行属于入库单 1）
        mockLine(22L, null);

        // 调用，并断言异常
        assertServiceException(() -> itemReceiptDetailService.createItemReceiptDetail(reqVO),
                WM_ITEM_RECEIPT_DETAIL_LINE_MISMATCH);
        // 断言：没有走到库位混放校验，也没有落库
        verifyNoInteractions(materialStockService);
        assertEquals(0L, itemReceiptDetailMapper.selectCount());
    }

    @Test
    public void testCreateItemReceiptDetail_nonBatchItem() {
        // 准备参数
        MesWmItemReceiptDetailSaveReqVO reqVO = createReqVO();
        // mock 方法（入库单行没有批次，物料不启用批次管理）
        mockLine(null, null);
        mockItem(false);

        // 调用
        Long detailId = itemReceiptDetailService.createItemReceiptDetail(reqVO);
        // 断言：不校验批次，明细不带批次落库
        verifyNoInteractions(batchService);
        assertEquals(1L, itemReceiptDetailMapper.selectCount());
        assertNull(itemReceiptDetailMapper.selectById(detailId).getBatchId());
    }

    // ========== 辅助方法 ==========

    private static MesWmItemReceiptDetailSaveReqVO createReqVO() {
        return new MesWmItemReceiptDetailSaveReqVO().setReceiptId(1L).setLineId(11L)
                .setItemId(2L).setAreaId(3L).setQuantity(BigDecimal.ONE);
    }

    private void mockLine(Long batchId, BigDecimal receivedQuantity) {
        when(itemReceiptLineService.getItemReceiptLine(11L)).thenReturn(new MesWmItemReceiptLineDO().setId(11L)
                .setReceiptId(1L).setItemId(2L).setBatchId(batchId).setReceivedQuantity(receivedQuantity));
    }

    private void mockItem(boolean batchFlag) {
        when(itemService.validateItemExists(2L)).thenReturn(new MesMdItemDO().setId(2L).setBatchFlag(batchFlag));
    }

}
