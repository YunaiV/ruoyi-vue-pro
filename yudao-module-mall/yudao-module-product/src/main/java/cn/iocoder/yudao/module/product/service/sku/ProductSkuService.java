package cn.iocoder.yudao.module.product.service.sku;

import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuUpdateStockReqDTO;
import cn.iocoder.yudao.module.product.controller.admin.spu.vo.ProductSkuSaveReqVO;
import cn.iocoder.yudao.module.product.dal.dataobject.sku.ProductSkuDO;

import java.util.Collection;
import java.util.List;

/**
 * 商品 SKU Service 接口
 *
 * @author 芋道源码
 */
public interface ProductSkuService {

    /**
     * 删除商品 SKU
     *
     * @param id 编号
     */
    void deleteSku(Long id);

    /**
     * 查询商品 SKU
     *
     * @param id 编号
     * @return 商品 SKU
     */
    ProductSkuDO getSku(Long id);

    /**
     * 查询商品 SKU
     *
     * @param id 编号
     * @param includeDeleted 是否包含已删除的
     * @return 商品 SKU
     */
    ProductSkuDO getSku(Long id, boolean includeDeleted);

    /**
     * 按编号查询商品 SKU 列表
     *
     * @param ids 编号数组
     * @return 商品 SKU 列表
     */
    List<ProductSkuDO> getSkuList(Collection<Long> ids);

    /**
     * 校验 SKU 列表的属性组合是否合法；单规格时会给 SKU 填充默认属性
     *
     * @param skus     SKU 列表
     * @param specType 规格类型：false 单规格，true 多规格
     */
    void validateSkuList(List<ProductSkuSaveReqVO> skus, Boolean specType);

    /**
     * 批量新增商品 SKU
     *
     * @param spuId 商品 SPU 编号
     * @param createSkus SKU 对象集合
     */
    void createSkuList(Long spuId, List<ProductSkuSaveReqVO> createSkus);

    /**
     * 根据 SPU 编号，批量更新它的 SKU 信息
     *
     * @param spuId SPU 编号
     * @param skus  SKU 的集合
     */
    void updateSkuList(Long spuId, List<ProductSkuSaveReqVO> skus);

    /**
     * 更新 SKU 库存（增量）
     * <p>
     * 如果更新的库存不足，会抛出异常
     *
     * @param updateStockReqDTO 更新请求
     */
    void updateSkuStock(ProductSkuUpdateStockReqDTO updateStockReqDTO);

    /**
     * 查询指定商品 SPU 的商品 SKU 列表
     *
     * @param spuId SPU 编号
     * @return 商品 SKU 列表
     */
    List<ProductSkuDO> getSkuListBySpuId(Long spuId);

    /**
     * 查询指定商品 SPU 的商品 SKU 列表
     *
     * @param spuIds SPU 编号数组
     * @return 商品 SKU 列表
     */
    List<ProductSkuDO> getSkuListBySpuIds(Collection<Long> spuIds);

    /**
     * 删除指定商品 SPU 的商品 SKU 列表
     *
     * @param spuId SPU 编号
     */
    void deleteSkuListBySpuId(Long spuId);

    /**
     * 更新引用指定属性项的商品 SKU 列表中冗余的属性名
     *
     * @param propertyId   属性项编号
     * @param propertyName 属性项名称
     * @return 更新的 SKU 数量
     */
    int updateSkuListPropertyNameByPropertyId(Long propertyId, String propertyName);

    /**
     * 更新引用指定属性值的商品 SKU 列表中冗余的属性值名
     *
     * @param valueId   属性值编号
     * @param valueName 属性值名称
     * @return 更新的 SKU 数量
     */
    int updateSkuListValueNameByValueId(Long valueId, String valueName);

}
