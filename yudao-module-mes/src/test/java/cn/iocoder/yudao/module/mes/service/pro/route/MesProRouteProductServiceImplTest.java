package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.product.MesProRouteProductSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_IS_ENABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PRODUCT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * {@link MesProRouteProductServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesProRouteProductServiceImpl.class)
public class MesProRouteProductServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesProRouteProductServiceImpl routeProductService;

    @Resource
    private MesProRouteProductMapper routeProductMapper;

    @MockitoBean
    private MesProRouteService routeService;
    @MockitoBean
    private MesProRouteProductBomService routeProductBomService;

    @Test
    public void testUpdateRouteProduct_keepRoute() {
        // mock 数据（产品属于工艺路线 1）
        MesProRouteProductDO dbRouteProduct = insertRouteProduct();
        // 准备参数：传入另一条工艺路线
        MesProRouteProductSaveReqVO reqVO = new MesProRouteProductSaveReqVO().setId(dbRouteProduct.getId())
                .setRouteId(2L).setItemId(12L).setQuantity(6);

        // 调用
        routeProductService.updateRouteProduct(reqVO);
        // 断言：按原工艺路线校验
        verify(routeService).validateRouteNotEnable(1L);
        // 断言：工艺路线不变，其它字段已更新
        MesProRouteProductDO routeProduct = routeProductMapper.selectById(dbRouteProduct.getId());
        assertEquals(1L, routeProduct.getRouteId());
        assertEquals(12L, routeProduct.getItemId());
        assertEquals(6, routeProduct.getQuantity());
    }

    @Test
    public void testUpdateRouteProduct_routeEnable() {
        // mock 数据（产品属于工艺路线 1）
        MesProRouteProductDO dbRouteProduct = insertRouteProduct();
        // 准备参数：传入另一条未启用的工艺路线
        MesProRouteProductSaveReqVO reqVO = new MesProRouteProductSaveReqVO().setId(dbRouteProduct.getId())
                .setRouteId(2L).setItemId(12L).setQuantity(6);
        // mock 方法（原工艺路线已启用）
        doThrow(exception(PRO_ROUTE_IS_ENABLE)).when(routeService).validateRouteNotEnable(1L);

        // 调用，并断言异常
        assertServiceException(() -> routeProductService.updateRouteProduct(reqVO), PRO_ROUTE_IS_ENABLE);
        // 断言：产品未被修改
        MesProRouteProductDO routeProduct = routeProductMapper.selectById(dbRouteProduct.getId());
        assertEquals(1L, routeProduct.getRouteId());
        assertEquals(11L, routeProduct.getItemId());
        assertEquals(5, routeProduct.getQuantity());
    }

    @Test
    public void testUpdateRouteProduct_notExists() {
        // 准备参数
        MesProRouteProductSaveReqVO reqVO = new MesProRouteProductSaveReqVO().setId(1L).setRouteId(2L).setItemId(12L);

        // 调用，并断言异常
        assertServiceException(() -> routeProductService.updateRouteProduct(reqVO), PRO_ROUTE_PRODUCT_NOT_EXISTS);
    }

    private MesProRouteProductDO insertRouteProduct() {
        MesProRouteProductDO routeProduct = new MesProRouteProductDO().setRouteId(1L).setItemId(11L).setQuantity(5);
        routeProductMapper.insert(routeProduct);
        return routeProduct;
    }

}
