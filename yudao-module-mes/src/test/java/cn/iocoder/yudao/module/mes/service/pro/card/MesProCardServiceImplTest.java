package cn.iocoder.yudao.module.mes.service.pro.card;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.card.vo.MesProCardSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.card.MesProCardDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.card.MesProCardMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesProCardServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesProCardServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesProCardServiceImpl cardService;

    @Mock
    private MesProCardMapper cardMapper;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesMdItemService itemService;
    @Mock
    private MesWmBarcodeService barcodeService;

    @Test
    public void testCreateCard_validateItemEnable() {
        // 准备参数
        MesProCardSaveReqVO reqVO = new MesProCardSaveReqVO().setCode("CARD001").setWorkOrderId(1L).setItemId(2L);
        // mock 方法
        when(workOrderService.validateWorkOrderConfirmed(1L)).thenReturn(new MesProWorkOrderDO().setProductId(2L));

        // 调用
        cardService.createCard(reqVO);
        // 断言
        verify(itemService).validateItemExistsAndEnable(2L);
        verify(cardMapper).insert(any(MesProCardDO.class));
    }

    @Test
    public void testUpdateCard_validateItemEnable() {
        // 准备参数：物料与原值相同
        MesProCardSaveReqVO reqVO = new MesProCardSaveReqVO().setId(10L).setCode("CARD001")
                .setWorkOrderId(1L).setItemId(2L);
        // mock 方法
        when(cardMapper.selectById(10L)).thenReturn(new MesProCardDO().setId(10L).setItemId(2L)
                .setStatus(MesProWorkOrderStatusEnum.PREPARE.getStatus()));
        when(workOrderService.validateWorkOrderConfirmed(1L)).thenReturn(new MesProWorkOrderDO().setProductId(2L));

        // 调用
        cardService.updateCard(reqVO);
        // 断言：原值没换也校验启用
        verify(itemService).validateItemExistsAndEnable(2L);
        verify(cardMapper).updateById(any(MesProCardDO.class));
    }

}
