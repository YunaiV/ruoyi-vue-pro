package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.productbom.MesProRouteProductBomSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductBomDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductBomMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdProductBomService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_IS_ENABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PRODUCT_BOM_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesProRouteProductBomServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesProRouteProductBomServiceImpl.class)
public class MesProRouteProductBomServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesProRouteProductBomServiceImpl routeProductBomService;

    @Resource
    private MesProRouteProductBomMapper routeProductBomMapper;

    @MockitoBean
    private MesProRouteService routeService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesMdProductBomService productBomService;

    @Test
    public void testUpdateRouteProductBom_keepRoute() {
        // mock 数据（BOM 属于工艺路线 1）
        MesProRouteProductBomDO dbRouteProductBom = insertRouteProductBom();
        // 准备参数：传入另一条工艺路线
        MesProRouteProductBomSaveReqVO reqVO = new MesProRouteProductBomSaveReqVO().setId(dbRouteProductBom.getId())
                .setRouteId(2L).setProcessId(12L).setProductId(21L).setItemId(32L).setQuantity(new BigDecimal("6"));
        // mock 方法（物料属于产品 BOM）
        when(productBomService.getProductBomListByItemId(21L))
                .thenReturn(Collections.singletonList(new MesMdProductBomDO().setItemId(21L).setBomItemId(32L)));

        // 调用
        routeProductBomService.updateRouteProductBom(reqVO);
        // 断言：按原工艺路线校验
        verify(routeService).validateRouteNotEnable(1L);
        // 断言：工艺路线不变，其它字段已更新
        MesProRouteProductBomDO routeProductBom = routeProductBomMapper.selectById(dbRouteProductBom.getId());
        assertEquals(1L, routeProductBom.getRouteId());
        assertEquals(12L, routeProductBom.getProcessId());
        assertEquals(21L, routeProductBom.getProductId());
        assertEquals(32L, routeProductBom.getItemId());
        assertEquals(0, new BigDecimal("6").compareTo(routeProductBom.getQuantity()));
    }

    @Test
    public void testUpdateRouteProductBom_routeEnable() {
        // mock 数据（BOM 属于工艺路线 1）
        MesProRouteProductBomDO dbRouteProductBom = insertRouteProductBom();
        // 准备参数：传入另一条未启用的工艺路线
        MesProRouteProductBomSaveReqVO reqVO = new MesProRouteProductBomSaveReqVO().setId(dbRouteProductBom.getId())
                .setRouteId(2L).setProcessId(12L).setProductId(21L).setItemId(32L).setQuantity(new BigDecimal("6"));
        // mock 方法（原工艺路线已启用，物料属于产品 BOM）
        doThrow(exception(PRO_ROUTE_IS_ENABLE)).when(routeService).validateRouteNotEnable(1L);
        when(productBomService.getProductBomListByItemId(21L))
                .thenReturn(Collections.singletonList(new MesMdProductBomDO().setItemId(21L).setBomItemId(32L)));

        // 调用，并断言异常
        assertServiceException(() -> routeProductBomService.updateRouteProductBom(reqVO), PRO_ROUTE_IS_ENABLE);
        // 断言：BOM 未被修改
        MesProRouteProductBomDO routeProductBom = routeProductBomMapper.selectById(dbRouteProductBom.getId());
        assertEquals(1L, routeProductBom.getRouteId());
        assertEquals(11L, routeProductBom.getProcessId());
        assertEquals(31L, routeProductBom.getItemId());
        assertEquals(0, new BigDecimal("5").compareTo(routeProductBom.getQuantity()));
    }

    @Test
    public void testUpdateRouteProductBom_itemInvalid() {
        // mock 数据
        MesProRouteProductBomDO dbRouteProductBom = insertRouteProductBom();
        // 准备参数：物料保持原值
        MesProRouteProductBomSaveReqVO reqVO = new MesProRouteProductBomSaveReqVO().setId(dbRouteProductBom.getId())
                .setRouteId(1L).setProcessId(11L).setProductId(21L).setItemId(31L).setQuantity(new BigDecimal("6"));
        // mock 方法（物料未通过存在且启用的校验）
        when(itemService.validateItemExistsAndEnable(31L)).thenThrow(exception(MD_ITEM_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> routeProductBomService.updateRouteProductBom(reqVO), MD_ITEM_NOT_EXISTS);
        // 断言：BOM 未被修改
        MesProRouteProductBomDO routeProductBom = routeProductBomMapper.selectById(dbRouteProductBom.getId());
        assertEquals(0, new BigDecimal("5").compareTo(routeProductBom.getQuantity()));
    }

    @Test
    public void testUpdateRouteProductBom_notExists() {
        // 准备参数
        MesProRouteProductBomSaveReqVO reqVO = new MesProRouteProductBomSaveReqVO().setId(1L)
                .setRouteId(2L).setProcessId(12L).setProductId(21L).setItemId(32L);

        // 调用，并断言异常
        assertServiceException(() -> routeProductBomService.updateRouteProductBom(reqVO), PRO_ROUTE_PRODUCT_BOM_NOT_EXISTS);
    }

    private MesProRouteProductBomDO insertRouteProductBom() {
        MesProRouteProductBomDO routeProductBom = new MesProRouteProductBomDO().setRouteId(1L).setProcessId(11L)
                .setProductId(21L).setItemId(31L).setQuantity(new BigDecimal("5"));
        routeProductBomMapper.insert(routeProductBom);
        return routeProductBom;
    }

}
