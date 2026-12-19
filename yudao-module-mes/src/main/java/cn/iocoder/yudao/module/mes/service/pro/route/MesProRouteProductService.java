package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.product.MesProRouteProductSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * MES 工艺路线产品 Service 接口
 *
 * @author 芋道源码
 */
public interface MesProRouteProductService {

    /**
     * 新增工艺路线产品
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createRouteProduct(@Valid MesProRouteProductSaveReqVO createReqVO);

    /**
     * 更新工艺路线产品
     *
     * @param updateReqVO 更新信息
     */
    void updateRouteProduct(@Valid MesProRouteProductSaveReqVO updateReqVO);

    /**
     * 删除工艺路线产品
     *
     * @param id 编号
     */
    void deleteRouteProduct(Long id);

    /**
     * 查询工艺路线产品
     *
     * @param id 编号
     * @return 工艺路线产品
     */
    MesProRouteProductDO getRouteProduct(Long id);

    /**
     * 按产品（物料）查询工艺路线产品
     *
     * @param itemId 产品编号
     * @return 工艺路线产品，如果未配置则返回 null
     */
    MesProRouteProductDO getRouteProductByItemId(Long itemId);

    /**
     * 按工艺路线查询产品列表
     *
     * @param routeId 工艺路线编号
     * @return 工艺路线产品列表
     */
    List<MesProRouteProductDO> getRouteProductListByRouteId(Long routeId);

    /**
     * 按工艺路线删除产品（级联删除使用）
     *
     * @param routeId 工艺路线编号
     */
    void deleteRouteProductByRouteId(Long routeId);

}
