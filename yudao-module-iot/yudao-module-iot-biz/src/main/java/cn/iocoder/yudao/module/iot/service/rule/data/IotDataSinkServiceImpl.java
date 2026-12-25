package cn.iocoder.yudao.module.iot.service.rule.data;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink.IotDataSinkPageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink.IotDataSinkSaveReqVO;
import cn.iocoder.yudao.module.iot.core.enums.IotProtocolTypeEnum;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotAbstractDataSinkConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkDeviceConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkTopicConfig;
import cn.iocoder.yudao.module.iot.dal.mysql.rule.IotDataSinkMapper;
import cn.iocoder.yudao.module.iot.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.iot.enums.product.IotProductDeviceTypeEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_DELETE_FAIL_USED_BY_RULE;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_DEVICE_GATEWAY_SUB_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_DEVICE_PRODUCT_NOT_MATCH;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_DEVICE_PROTOCOL_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_IS_DISABLE;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_NAME_EXISTS;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_SINK_NOT_EXISTS;

/**
 * IoT 数据流转目的 Service 实现类
 *
 * @author HUIHUI
 */
@Service
@Validated
public class IotDataSinkServiceImpl implements IotDataSinkService {

    /**
     * 「转发到设备」支持的接入协议：网关可以主动下发消息给设备
     */
    private static final Set<String> DEVICE_PROTOCOL_TYPES = convertSet(Arrays.asList(
            IotProtocolTypeEnum.MQTT, IotProtocolTypeEnum.EMQX, IotProtocolTypeEnum.TCP,
            IotProtocolTypeEnum.WEBSOCKET, IotProtocolTypeEnum.UDP, IotProtocolTypeEnum.COAP), IotProtocolTypeEnum::getType);

    @Resource
    private IotDataSinkMapper dataSinkMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private IotDataRuleService dataRuleService;
    @Resource
    private IotProductService productService;
    @Resource
    private IotDeviceService deviceService;

    @Override
    public Long createDataSink(IotDataSinkSaveReqVO createReqVO) {
        // 校验名称唯一
        validateDataSinkNameUnique(null, createReqVO.getName());
        // 校验配置
        validateDataSinkConfig(createReqVO.getConfig());
        // 新增
        IotDataSinkDO dataBridge = BeanUtils.toBean(createReqVO, IotDataSinkDO.class);
        dataSinkMapper.insert(dataBridge);
        return dataBridge.getId();
    }

    @Override
    @CacheEvict(value = RedisKeyConstants.DATA_SINK, key = "#updateReqVO.id")
    public void updateDataSink(IotDataSinkSaveReqVO updateReqVO) {
        // 校验存在
        validateDataSinkExists(updateReqVO.getId());
        // 校验名称唯一
        validateDataSinkNameUnique(updateReqVO.getId(), updateReqVO.getName());
        // 校验配置
        validateDataSinkConfig(updateReqVO.getConfig());
        // 更新
        IotDataSinkDO updateObj = BeanUtils.toBean(updateReqVO, IotDataSinkDO.class);
        dataSinkMapper.updateById(updateObj);
    }

    @Override
    @CacheEvict(value = RedisKeyConstants.DATA_SINK, key = "#id")
    public void deleteDataSink(Long id) {
        // 校验存在
        validateDataSinkExists(id);
        // 校验是否被数据流转规则使用
        if (CollUtil.isNotEmpty(dataRuleService.getDataRuleListBySinkId(id))) {
            throw exception(DATA_SINK_DELETE_FAIL_USED_BY_RULE);
        }
        // 删除
        dataSinkMapper.deleteById(id);
    }

    /**
     * 校验数据目的是否存在
     *
     * @param id 数据目的编号
     */
    @VisibleForTesting
    void validateDataSinkExists(Long id) {
        if (dataSinkMapper.selectById(id) == null) {
            throw exception(DATA_SINK_NOT_EXISTS);
        }
    }

    /**
     * 校验数据目的名称唯一性
     *
     * @param id   数据目的编号（用于更新时排除自身）
     * @param name 数据目的名称
     */
    @VisibleForTesting
    void validateDataSinkNameUnique(Long id, String name) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        IotDataSinkDO dataSink = dataSinkMapper.selectByName(name);
        if (dataSink == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的目的
        if (id == null) {
            throw exception(DATA_SINK_NAME_EXISTS);
        }
        if (!dataSink.getId().equals(id)) {
            throw exception(DATA_SINK_NAME_EXISTS);
        }
    }

    /**
     * 校验数据目的配置：只有「转发到设备」「转发到 Topic」关联了平台内的数据，需要校验
     *
     * @param config 数据目的配置
     */
    @VisibleForTesting
    void validateDataSinkConfig(IotAbstractDataSinkConfig config) {
        if (config instanceof IotDataSinkDeviceConfig) {
            validateDeviceConfig((IotDataSinkDeviceConfig) config);
        } else if (config instanceof IotDataSinkTopicConfig) {
            validateTopicConfig((IotDataSinkTopicConfig) config);
        }
    }

    /**
     * 校验「转发到设备」的配置
     *
     * @param config 数据目的配置
     */
    @VisibleForTesting
    void validateDeviceConfig(IotDataSinkDeviceConfig config) {
        // 1.1 校验产品存在
        IotProductDO product = productService.validateProductExists(config.getProductId());
        // 1.2 校验接入协议支持主动下发
        if (!DEVICE_PROTOCOL_TYPES.contains(product.getProtocolType())) {
            throw exception(DATA_SINK_DEVICE_PROTOCOL_NOT_SUPPORTED, product.getProtocolType());
        }
        // 1.3 校验不是网关子设备：子设备通过网关设备接入，没有自己的连接
        if (IotProductDeviceTypeEnum.isGatewaySub(product.getDeviceType())) {
            throw exception(DATA_SINK_DEVICE_GATEWAY_SUB_NOT_SUPPORTED);
        }

        // 2. 校验设备存在，且属于该产品
        IotDeviceDO device = deviceService.validateDeviceExists(config.getDeviceId());
        if (ObjUtil.notEqual(device.getProductId(), product.getId())) {
            throw exception(DATA_SINK_DEVICE_PRODUCT_NOT_MATCH);
        }
    }

    /**
     * 校验「转发到 Topic」的配置
     *
     * @param config 数据目的配置
     */
    @VisibleForTesting
    void validateTopicConfig(IotDataSinkTopicConfig config) {
        productService.validateProductExists(config.getProductId());
    }

    @Override
    public IotDataSinkDO getDataSink(Long id) {
        return dataSinkMapper.selectById(id);
    }

    @Override
    @Cacheable(value = RedisKeyConstants.DATA_SINK, key = "#id")
    public IotDataSinkDO getDataSinkFromCache(Long id) {
        return dataSinkMapper.selectById(id);
    }

    @Override
    public PageResult<IotDataSinkDO> getDataSinkPage(IotDataSinkPageReqVO pageReqVO) {
        return dataSinkMapper.selectPage(pageReqVO);
    }

    @Override
    public List<IotDataSinkDO> getDataSinkListByStatus(Integer status) {
        return status == null ? dataSinkMapper.selectList() : dataSinkMapper.selectListByStatus(status);
    }

    @Override
    public void validateDataSinkList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        List<IotDataSinkDO> sinks = dataSinkMapper.selectByIds(ids);
        if (!convertSet(sinks, IotDataSinkDO::getId).containsAll(ids)) {
            throw exception(DATA_SINK_NOT_EXISTS);
        }
        // 校验未停用
        for (IotDataSinkDO sink : sinks) {
            if (CommonStatusEnum.isDisable(sink.getStatus())) {
                throw exception(DATA_SINK_IS_DISABLE, sink.getName());
            }
        }
    }

}
