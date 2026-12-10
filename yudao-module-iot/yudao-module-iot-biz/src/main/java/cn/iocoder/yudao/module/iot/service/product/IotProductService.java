package cn.iocoder.yudao.module.iot.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.iot.controller.admin.product.vo.product.IotProductPageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.product.vo.product.IotProductSaveReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.product.vo.product.IotProductScriptDebugReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.product.vo.product.IotProductScriptDebugRespVO;
import cn.iocoder.yudao.module.iot.controller.admin.product.vo.product.IotProductScriptUpdateReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import jakarta.validation.Valid;

import javax.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * IoT 产品 Service 接口
 *
 * @author ahh
 */
public interface IotProductService {

    /**
     * 新增产品
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createProduct(@Valid IotProductSaveReqVO createReqVO);

    /**
     * 更新产品
     *
     * @param updateReqVO 更新信息
     */
    void updateProduct(@Valid IotProductSaveReqVO updateReqVO);

    /**
     * 更新产品数据解析脚本：只修改非 null 的字段（脚本内容、是否启用），最后保存者生效
     *
     * @param updateReqVO 更新信息
     */
    void updateProductScript(@Valid IotProductScriptUpdateReqVO updateReqVO);

    /**
     * 调试产品数据解析脚本：执行当前编辑内容，不保存、不发消息、不改属性
     *
     * @param debugReqVO 调试信息
     * @return 调试结果
     */
    IotProductScriptDebugRespVO debugProductScript(@Valid IotProductScriptDebugReqVO debugReqVO);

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
    IotProductDO getProduct(Long id);

    /**
     * 【缓存】查询产品
     * <p>
     * 注意：该方法会忽略租户信息，所以调用时，需要确认会不会有跨租户访问的风险！！！
     *
     * @param id 编号
     * @return 产品
     */
    IotProductDO getProductFromCache(Long id);

    /**
     * 按产品标识查询产品
     *
     * @param productKey 产品标识
     * @return 产品
     */
    IotProductDO getProductByProductKey(String productKey);

    /**
     * 校验产品存在
     *
     * @param id 编号
     * @return 产品
     */
    IotProductDO validateProductExists(Long id);

    /**
     * 校验产品存在
     *
     * @param productKey 产品 key
     * @return 产品
     */
    IotProductDO validateProductExists(String productKey);

    /**
     * 查询产品分页
     *
     * @param pageReqVO 分页查询
     * @return 产品分页
     */
    PageResult<IotProductDO> getProductPage(IotProductPageReqVO pageReqVO);

    /**
     * 更新产品状态
     *
     * @param id 编号
     * @param status 状态
     */
    void updateProductStatus(Long id, Integer status);

    /**
     * 查询全部产品列表
     *
     * @return 产品列表
     */
    List<IotProductDO> getProductList();

    /**
     * 查询指定设备类型的产品列表
     *
     * @param deviceType 设备类型（可选）
     * @return 产品列表
     */
    List<IotProductDO> getProductListByDeviceType(@Nullable Integer deviceType);

    /**
     * 查询产品数量
     *
     * @param createTime 创建时间，如果为空，则统计所有产品数量
     * @return 产品数量
     */
    Long getProductCount(@Nullable LocalDateTime createTime);

    /**
     * 按编号查询产品列表
     *
     * @param ids 产品编号集合
     * @return 产品列表
     */
    List<IotProductDO> getProductList(Collection<Long> ids);

    /**
     * 查询指定编号的产品 Map
     *
     * @param ids 产品编号集合
     * @return 产品 Map（key: 产品编号, value: 产品）
     */
    default Map<Long, IotProductDO> getProductMap(Collection<Long> ids) {
        return convertMap(getProductList(ids), IotProductDO::getId);
    }

    /**
     * 批量校验产品存在
     *
     * @param ids 产品编号集合
     */
    void validateProductList(Collection<Long> ids);

    /**
     * 同步产品属性表结构到时序库
     *
     * 目的：当 MySQL 和时序库（TDengine、IoTDB、QuestDB）不同步时，强制将指定产品的属性表结构同步到时序库中
     *
     * @param id 产品编号
     */
    void syncProductPropertyTable(Long id);

}