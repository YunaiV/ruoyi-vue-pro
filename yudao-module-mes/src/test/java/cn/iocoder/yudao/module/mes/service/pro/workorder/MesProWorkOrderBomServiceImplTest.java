package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.bom.MesProWorkOrderBomSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderBomMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdProductBomService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesProWorkOrderBomServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesProWorkOrderBomServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesProWorkOrderBomServiceImpl workOrderBomService;

    @Mock
    private MesProWorkOrderBomMapper workOrderBomMapper;
    @Mock
    private MesProWorkOrderService workOrderService;
    @Mock
    private MesMdItemService itemService;
    @Mock
    private MesMdProductBomService productBomService;

    @Test
    public void testCreateWorkOrderBom_success() {
        // 准备参数
        MesProWorkOrderBomSaveReqVO reqVO = new MesProWorkOrderBomSaveReqVO()
                .setWorkOrderId(1L).setItemId(20L).setQuantity(BigDecimal.ONE);
        // mock 方法（物料属于产品 BOM）
        when(workOrderService.validateWorkOrderExists(1L))
                .thenReturn(new MesProWorkOrderDO().setId(1L).setProductId(10L));
        when(productBomService.getProductBomListByItemId(10L))
                .thenReturn(Collections.singletonList(new MesMdProductBomDO().setItemId(10L).setBomItemId(20L)));

        // 调用
        workOrderBomService.createWorkOrderBom(reqVO);
        // 断言
        verify(itemService).validateItemExistsAndEnable(20L);
        verify(workOrderBomMapper).insert(any(MesProWorkOrderBomDO.class));
    }

    @Test
    public void testUpdateWorkOrderBom_itemInvalid() {
        // 准备参数：物料保持原值
        MesProWorkOrderBomSaveReqVO reqVO = new MesProWorkOrderBomSaveReqVO()
                .setId(100L).setWorkOrderId(1L).setItemId(20L).setQuantity(BigDecimal.ONE);
        // mock 方法（物料未通过存在且启用的校验）
        when(workOrderBomMapper.selectById(100L))
                .thenReturn(new MesProWorkOrderBomDO().setWorkOrderId(1L).setItemId(20L));
        when(workOrderService.validateWorkOrderExists(1L))
                .thenReturn(new MesProWorkOrderDO().setId(1L).setProductId(10L));
        when(itemService.validateItemExistsAndEnable(20L)).thenThrow(exception(MD_ITEM_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> workOrderBomService.updateWorkOrderBom(reqVO), MD_ITEM_NOT_EXISTS);
        // 断言：未更新
        verify(workOrderBomMapper, never()).updateById(any(MesProWorkOrderBomDO.class));
    }

}
