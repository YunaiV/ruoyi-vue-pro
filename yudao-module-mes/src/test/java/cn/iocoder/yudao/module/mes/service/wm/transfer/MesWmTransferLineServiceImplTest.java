package cn.iocoder.yudao.module.mes.service.wm.transfer;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.line.MesWmTransferLineSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer.MesWmTransferLineMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_TRANSFER_NOT_EDITABLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmTransferLineServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesWmTransferLineServiceImpl.class)
public class MesWmTransferLineServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmTransferLineServiceImpl transferLineService;

    @Resource
    private MesWmTransferLineMapper transferLineMapper;

    @MockitoBean
    private MesWmTransferService transferService;
    @MockitoBean
    private MesWmTransferDetailService transferDetailService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesWmWarehouseAreaService warehouseAreaService;
    @MockitoBean
    private MesWmMaterialStockService materialStockService;

    @Test
    public void testUpdateTransferLine_keepTransfer() {
        // mock 数据（行属于转移单 1）
        MesWmTransferLineDO dbLine = insertLine();
        // 准备参数：传入另一张转移单
        MesWmTransferLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（库存充足）
        mockStock();

        // 调用
        transferLineService.updateTransferLine(reqVO);
        // 断言：按原转移单校验
        verify(transferService).validateTransferEditable(1L);
        // 断言：转移单不变，其它字段已更新
        MesWmTransferLineDO line = transferLineMapper.selectById(dbLine.getId());
        assertEquals(1L, line.getTransferId());
        assertEquals(12L, line.getItemId());
        assertEquals(0, new BigDecimal("6").compareTo(line.getQuantity()));
    }

    @Test
    public void testUpdateTransferLine_transferNotEditable() {
        // mock 数据（行属于转移单 1）
        MesWmTransferLineDO dbLine = insertLine();
        // 准备参数：传入另一张可编辑的转移单
        MesWmTransferLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（原转移单不可编辑，库存充足）
        when(transferService.validateTransferEditable(1L)).thenThrow(exception(WM_TRANSFER_NOT_EDITABLE));
        mockStock();

        // 调用，并断言异常
        assertServiceException(() -> transferLineService.updateTransferLine(reqVO), WM_TRANSFER_NOT_EDITABLE);
        // 断言：行未被修改
        MesWmTransferLineDO line = transferLineMapper.selectById(dbLine.getId());
        assertEquals(1L, line.getTransferId());
        assertEquals(11L, line.getItemId());
        assertEquals(0, new BigDecimal("5").compareTo(line.getQuantity()));
    }

    private MesWmTransferLineDO insertLine() {
        MesWmTransferLineDO line = new MesWmTransferLineDO().setTransferId(1L).setMaterialStockId(21L).setItemId(11L)
                .setQuantity(new BigDecimal("5"));
        transferLineMapper.insert(line);
        return line;
    }

    private static MesWmTransferLineSaveReqVO createReqVO(Long id) {
        return new MesWmTransferLineSaveReqVO().setId(id).setTransferId(2L).setMaterialStockId(21L).setItemId(12L)
                .setQuantity(new BigDecimal("6")).setFromWarehouseId(31L).setFromLocationId(32L).setFromAreaId(33L);
    }

    private void mockStock() {
        when(materialStockService.getMaterialStock(21L))
                .thenReturn(new MesWmMaterialStockDO().setId(21L).setQuantity(new BigDecimal("10")));
    }

}
