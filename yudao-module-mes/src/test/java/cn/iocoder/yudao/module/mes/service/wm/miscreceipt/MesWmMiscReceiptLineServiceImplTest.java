package cn.iocoder.yudao.module.mes.service.wm.miscreceipt;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.miscreceipt.vo.line.MesWmMiscReceiptLineSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.miscreceipt.MesWmMiscReceiptLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.miscreceipt.MesWmMiscReceiptLineMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.wm.warehouse.MesWmWarehouseAreaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_MISC_RECEIPT_LINE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmMiscReceiptLineServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmMiscReceiptLineServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmMiscReceiptLineServiceImpl miscReceiptLineService;

    @Mock
    private MesWmMiscReceiptLineMapper miscReceiptLineMapper;
    @Mock
    private MesWmMiscReceiptService miscReceiptService;
    @Mock
    private MesWmMiscReceiptDetailService miscReceiptDetailService;
    @Mock
    private MesMdItemService itemService;
    @Mock
    private MesWmWarehouseAreaService warehouseAreaService;

    @Test
    public void testUpdateMiscReceiptLine_success() {
        // 准备参数：传入另一张入库单
        MesWmMiscReceiptLineSaveReqVO reqVO = createReqVO();
        // mock 方法（行属于入库单 1）
        mockLine();

        // 调用
        miscReceiptLineService.updateMiscReceiptLine(reqVO);
        // 断言：按原入库单校验，物料和库位原值未换也校验
        verify(miscReceiptService).validateMiscReceiptEditable(1L);
        verify(itemService).validateItemExistsAndEnable(11L);
        verify(warehouseAreaService).validateWarehouseAreaExists(31L, 32L, 33L);
        // 断言：入库单不变，其它字段已更新
        ArgumentCaptor<MesWmMiscReceiptLineDO> captor = ArgumentCaptor.forClass(MesWmMiscReceiptLineDO.class);
        verify(miscReceiptLineMapper).updateById(captor.capture());
        MesWmMiscReceiptLineDO line = captor.getValue();
        assertEquals(10L, line.getId());
        assertEquals(1L, line.getReceiptId());
        assertEquals(0, new BigDecimal("6").compareTo(line.getQuantity()));
        // 断言：明细同步更新
        verify(miscReceiptDetailService).updateMiscReceiptDetail(reqVO);
        assertEquals(1L, reqVO.getReceiptId());
    }

    @Test
    public void testUpdateMiscReceiptLine_notExists() {
        // 准备参数
        MesWmMiscReceiptLineSaveReqVO reqVO = createReqVO();

        // 调用，并断言异常
        assertServiceException(() -> miscReceiptLineService.updateMiscReceiptLine(reqVO),
                WM_MISC_RECEIPT_LINE_NOT_EXISTS);
        // 断言：未写入
        assertNotUpdated();
    }

    @Test
    public void testUpdateMiscReceiptLine_receiptNotEditable() {
        // 准备参数：传入另一张入库单
        MesWmMiscReceiptLineSaveReqVO reqVO = createReqVO();
        // mock 方法（原入库单不可编辑）
        mockLine();
        ServiceException exception = new ServiceException(1, "入库单不可编辑");
        doThrow(exception).when(miscReceiptService).validateMiscReceiptEditable(1L);

        // 调用，并断言异常
        assertSame(exception, assertThrows(ServiceException.class,
                () -> miscReceiptLineService.updateMiscReceiptLine(reqVO)));
        // 断言：未写入
        assertNotUpdated();
    }

    @Test
    public void testUpdateMiscReceiptLine_itemDisabled() {
        // 准备参数：物料与原记录一致
        MesWmMiscReceiptLineSaveReqVO reqVO = createReqVO();
        // mock 方法（物料已停用）
        mockLine();
        ServiceException exception = new ServiceException(1, "物料已停用");
        doThrow(exception).when(itemService).validateItemExistsAndEnable(11L);

        // 调用，并断言异常
        assertSame(exception, assertThrows(ServiceException.class,
                () -> miscReceiptLineService.updateMiscReceiptLine(reqVO)));
        // 断言：未写入
        assertNotUpdated();
    }

    @Test
    public void testUpdateMiscReceiptLine_areaDisabled() {
        // 准备参数：库位与原记录一致
        MesWmMiscReceiptLineSaveReqVO reqVO = createReqVO();
        // mock 方法（库位已停用）
        mockLine();
        ServiceException exception = new ServiceException(1, "库位已停用");
        doThrow(exception).when(warehouseAreaService).validateWarehouseAreaExists(31L, 32L, 33L);

        // 调用，并断言异常
        assertSame(exception, assertThrows(ServiceException.class,
                () -> miscReceiptLineService.updateMiscReceiptLine(reqVO)));
        // 断言：未写入
        assertNotUpdated();
    }

    private void mockLine() {
        when(miscReceiptLineMapper.selectById(10L)).thenReturn(new MesWmMiscReceiptLineDO().setId(10L)
                .setReceiptId(1L).setItemId(11L).setQuantity(new BigDecimal("5"))
                .setWarehouseId(31L).setLocationId(32L).setAreaId(33L));
    }

    private static MesWmMiscReceiptLineSaveReqVO createReqVO() {
        return new MesWmMiscReceiptLineSaveReqVO().setId(10L).setReceiptId(2L).setItemId(11L)
                .setQuantity(new BigDecimal("6")).setWarehouseId(31L).setLocationId(32L).setAreaId(33L);
    }

    private void assertNotUpdated() {
        verify(miscReceiptLineMapper, never()).updateById(any(MesWmMiscReceiptLineDO.class));
        verify(miscReceiptDetailService, never()).updateMiscReceiptDetail(any());
    }

}
