package cn.iocoder.yudao.module.iot.service.thingmodel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.iot.controller.admin.thingmodel.vo.IotThingModelListReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.thingmodel.vo.IotThingModelPageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.thingmodel.vo.IotThingModelSaveReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.thingmodel.IotThingModelDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * IoT 产品物模型 Service 接口
 *
 * @author 芋道源码
 */
public interface IotThingModelService {

    /**
     * 新增产品物模型
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createThingModel(@Valid IotThingModelSaveReqVO createReqVO);

    /**
     * 更新产品物模型
     *
     * @param updateReqVO 更新信息
     */
    void updateThingModel(@Valid IotThingModelSaveReqVO updateReqVO);

    /**
     * 删除产品物模型
     *
     * @param id 编号
     */
    void deleteThingModel(Long id);

    /**
     * 查询产品物模型
     *
     * @param id 编号
     * @return 产品物模型
     */
    IotThingModelDO getThingModel(Long id);

    /**
     * 查询指定产品的物模型列表
     *
     * @param productId 产品编号
     * @return 产品物模型列表
     */
    List<IotThingModelDO> getThingModelListByProductId(Long productId);

    /**
     * 查询指定产品、指定功能标识的物模型列表
     *
     * @param productId 产品编号
     * @param identifiers 功能标识列表
     * @return 产品物模型列表
     */
    List<IotThingModelDO> getThingModelListByProductIdAndIdentifiers(Long productId, Collection<String> identifiers);

    /**
     * 查询指定产品、指定类型的物模型列表
     *
     * @param productId 产品编号
     * @param type 物模型类型，参见 IotThingModelTypeEnum 枚举
     * @return 产品物模型列表
     */
    List<IotThingModelDO> getThingModelListByProductIdAndType(Long productId, Integer type);

    /**
     * 【缓存】查询指定产品的物模型列表
     *
     * 注意：该方法会忽略租户信息，所以调用时，需要确认会不会有跨租户访问的风险！！！
     *
     * @param productId 产品编号
     * @return 产品物模型列表
     */
    List<IotThingModelDO> getThingModelListByProductIdFromCache(Long productId);

    /**
     * 查询产品物模型分页
     *
     * @param pageReqVO 分页查询
     * @return 产品物模型分页
     */
    PageResult<IotThingModelDO> getThingModelPage(IotThingModelPageReqVO pageReqVO);

    /**
     * 查询符合条件的产品物模型列表
     *
     * @param reqVO 列表查询
     * @return 产品物模型列表
     */
    List<IotThingModelDO> getThingModelList(IotThingModelListReqVO reqVO);

    /**
     * 批量校验物模型存在
     *
     * @param productId 产品编号
     * @param identifiers 标识符集合
     */
    void validateThingModelList(Long productId, Set<String> identifiers);

    /**
     * 按物模型属性的数据类型转换设备上报值
     *
     * @param thingModel 物模型
     * @param value 设备上报值
     * @return 转换后的值；无法转换时返回 null
     */
    Object convertThingModelPropertyValue(IotThingModelDO thingModel, Object value);

}
