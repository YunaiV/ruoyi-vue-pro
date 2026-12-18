package cn.iocoder.yudao.module.crm.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.crm.controller.admin.product.vo.product.CrmProductPageReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.product.vo.product.CrmProductSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.product.CrmProductDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * CRM 产品 Service 接口
 *
 * @author ZanGe丶
 */
public interface CrmProductService {

    /**
     * 新增产品
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createProduct(@Valid CrmProductSaveReqVO createReqVO);

    /**
     * 更新产品
     *
     * @param updateReqVO 更新信息
     */
    void updateProduct(@Valid CrmProductSaveReqVO updateReqVO);

    /**
     * 删除产品
     *
     * @param id 编号
     */
    void deleteProduct(Long id);

    /**
     * 查询产品
     *
     * @param id 编号
     * @return 产品
     */
    CrmProductDO getProduct(Long id);

    /**
     * 按编号查询产品列表
     *
     * @param ids 编号数组
     * @return 产品列表
     */
    List<CrmProductDO> getProductList(Collection<Long> ids);

    /**
     * 查询指定编号的产品 Map
     *
     * @param ids 编号数组
     * @return 产品 Map
     */
    default Map<Long, CrmProductDO> getProductMap(Collection<Long> ids) {
        return convertMap(getProductList(ids), CrmProductDO::getId);
    }

    /**
     * 查询产品分页
     *
     * @param pageReqVO 分页查询
     * @return 产品分页
     */
    PageResult<CrmProductDO> getProductPage(CrmProductPageReqVO pageReqVO);

    /**
     * 查询指定分类下的产品数量
     *
     * @param categoryId 分类编号
     * @return 产品数量
     */
    Long getProductCountByCategoryId(Long categoryId);

    /**
     * 查询指定状态的产品列表
     *
     * @param status 状态
     * @return 产品列表
     */
    List<CrmProductDO> getProductListByStatus(Integer status);

    /**
     * 校验产品列表都存在且已启用
     *
     * @param ids 编号数组
     * @return 产品列表
     */
    List<CrmProductDO> validateProductList(Collection<Long> ids);

}
