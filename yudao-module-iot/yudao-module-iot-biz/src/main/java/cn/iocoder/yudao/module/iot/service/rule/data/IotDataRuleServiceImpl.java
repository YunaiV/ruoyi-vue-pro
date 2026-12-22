package cn.iocoder.yudao.module.iot.service.rule.data;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.spring.SpringUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.rule.IotDataRulePageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.rule.IotDataRuleSaveReqVO;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataRuleDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.mysql.rule.IotDataRuleMapper;
import cn.iocoder.yudao.module.iot.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import cn.iocoder.yudao.module.iot.service.rule.data.action.IotDataRuleAction;
import cn.iocoder.yudao.module.iot.service.thingmodel.IotThingModelService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_RULE_NAME_EXISTS;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DATA_RULE_NOT_EXISTS;

/**
 * IoT 数据流转规则 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class IotDataRuleServiceImpl implements IotDataRuleService {

    @Resource
    private IotDataRuleMapper dataRuleMapper;

    @Resource
    private IotProductService productService;
    @Resource
    private IotDeviceService deviceService;
    @Resource
    private IotThingModelService thingModelService;
    @Resource
    private IotDataSinkService dataSinkService;

    @Resource
    private List<IotDataRuleAction> dataRuleActions;

    @Override
    @CacheEvict(value = RedisKeyConstants.DATA_RULE_LIST, allEntries = true)
    public Long createDataRule(IotDataRuleSaveReqVO createReqVO) {
        // 校验名称唯一
        validateDataRuleNameUnique(null, createReqVO.getName());
        // 校验数据源配置和数据目的
        validateDataRuleConfig(createReqVO);
        // 新增
        IotDataRuleDO dataRule = BeanUtils.toBean(createReqVO, IotDataRuleDO.class);
        dataRuleMapper.insert(dataRule);
        return dataRule.getId();
    }

    @Override
    @CacheEvict(value = RedisKeyConstants.DATA_RULE_LIST, allEntries = true)
    public void updateDataRule(IotDataRuleSaveReqVO updateReqVO) {
        // 校验存在
        validateDataRuleExists(updateReqVO.getId());
        // 校验名称唯一
        validateDataRuleNameUnique(updateReqVO.getId(), updateReqVO.getName());
        // 校验数据源配置和数据目的
        validateDataRuleConfig(updateReqVO);

        // 更新
        IotDataRuleDO updateObj = BeanUtils.toBean(updateReqVO, IotDataRuleDO.class);
        dataRuleMapper.updateById(updateObj);
    }

    @Override
    @CacheEvict(value = RedisKeyConstants.DATA_RULE_LIST, allEntries = true)
    public void deleteDataRule(Long id) {
        // 校验存在
        validateDataRuleExists(id);
        // 删除
        dataRuleMapper.deleteById(id);
    }

    /**
     * 校验数据流转规则是否存在
     *
     * @param id 数据流转规则编号
     */
    @VisibleForTesting
    void validateDataRuleExists(Long id) {
        if (dataRuleMapper.selectById(id) == null) {
            throw exception(DATA_RULE_NOT_EXISTS);
        }
    }

    /**
     * 校验数据流转规则名称唯一性
     *
     * @param id   数据流转规则编号（用于更新时排除自身）
     * @param name 数据流转规则名称
     */
    @VisibleForTesting
    void validateDataRuleNameUnique(Long id, String name) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        IotDataRuleDO dataRule = dataRuleMapper.selectByName(name);
        if (dataRule == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的规则
        if (id == null) {
            throw exception(DATA_RULE_NAME_EXISTS);
        }
        if (!dataRule.getId().equals(id)) {
            throw exception(DATA_RULE_NAME_EXISTS);
        }
    }

    /**
     * 校验数据流转规则配置
     *
     * @param reqVO 数据流转规则保存请求VO
     */
    @VisibleForTesting
    void validateDataRuleConfig(IotDataRuleSaveReqVO reqVO) {
        // 1. 校验数据源配置
        validateSourceConfigs(reqVO.getSourceConfigs());
        // 2. 校验数据目的
        dataSinkService.validateDataSinkList(reqVO.getSinkIds());
    }

    /**
     * 校验数据源配置
     *
     * @param sourceConfigs 数据源配置列表
     */
    @VisibleForTesting
    void validateSourceConfigs(List<IotDataRuleDO.SourceConfig> sourceConfigs) {
        // 1. 校验产品
        productService.validateProductList(
                convertSet(sourceConfigs, IotDataRuleDO.SourceConfig::getProductId));

        // 2. 校验设备
        deviceService.validateDeviceList(convertSet(sourceConfigs, IotDataRuleDO.SourceConfig::getDeviceId,
                config -> ObjUtil.notEqual(config.getDeviceId(), IotDeviceDO.DEVICE_ID_ALL)));

        // 3. 校验物模型存在
        validateThingModelsExist(sourceConfigs);
    }

    /**
     * 校验物模型存在
     *
     * @param sourceConfigs 数据源配置列表
     */
    @VisibleForTesting
    void validateThingModelsExist(List<IotDataRuleDO.SourceConfig> sourceConfigs) {
        Map<Long, Set<String>> productIdIdentifiers = new HashMap<>();
        for (IotDataRuleDO.SourceConfig config : sourceConfigs) {
            if (StrUtil.isEmpty(config.getIdentifier())) {
                continue;
            }
            productIdIdentifiers.computeIfAbsent(config.getProductId(),
                            productId -> new HashSet<>()).add(config.getIdentifier());
        }
        for (Map.Entry<Long, Set<String>> entry : productIdIdentifiers.entrySet()) {
            thingModelService.validateThingModelList(entry.getKey(), entry.getValue());
        }
    }

    @Override
    public IotDataRuleDO getDataRule(Long id) {
        return dataRuleMapper.selectById(id);
    }

    @Override
    public PageResult<IotDataRuleDO> getDataRulePage(IotDataRulePageReqVO pageReqVO) {
        return dataRuleMapper.selectPage(pageReqVO);
    }

    @Override
    public List<IotDataRuleDO> getDataRuleListBySinkId(Long sinkId) {
        return dataRuleMapper.selectListBySinkId(sinkId);
    }

    /**
     * 从缓存中查询匹配指定设备、消息方法和标识符的数据流转规则列表
     *
     * 只返回规则的编号和数据目的编号数组；需要经过 {@link #getSelf()} 调用，缓存才会生效
     *
     * @param deviceId   设备编号
     * @param method     消息方法
     * @param identifier 标识符，为空时只匹配未限定标识符的规则
     * @return 数据流转规则列表
     */
    @Cacheable(value = RedisKeyConstants.DATA_RULE_LIST,
               key = "#deviceId + '_' + #method + '_' + (#identifier ?: '')")
    public List<IotDataRuleDO> getDataRuleListByConditionFromCache(Long deviceId, String method, String identifier) {
        // 1. 查询所有开启的数据流转规则
        List<IotDataRuleDO> rules = dataRuleMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
        // 2. 内存里过滤匹配的规则
        IotDeviceDO device = deviceService.getDeviceFromCache(deviceId);
        Long productId = device != null ? device.getProductId() : null;
        List<IotDataRuleDO> matchedRules = new ArrayList<>();
        for (IotDataRuleDO rule : rules) {
            IotDataRuleDO.SourceConfig found = CollUtil.findOne(rule.getSourceConfigs(),
                    config -> isDeviceMatched(config, productId, deviceId)
                            && Objects.equals(config.getMethod(), method)
                            && (StrUtil.isEmpty(config.getIdentifier()) || ObjUtil.equal(config.getIdentifier(), identifier)));
            if (found != null) {
                matchedRules.add(new IotDataRuleDO().setId(rule.getId()).setSinkIds(rule.getSinkIds()));
            }
        }
        return matchedRules;
    }

    /**
     * 判断数据源配置是否匹配设备；「全部设备」只匹配所选产品下的设备，没有选择产品时匹配当前租户的全部设备
     *
     * @param config    数据源配置
     * @param productId 设备所属的产品编号，设备不存在时为空
     * @param deviceId  设备编号
     * @return 是否匹配
     */
    private boolean isDeviceMatched(IotDataRuleDO.SourceConfig config, Long productId, Long deviceId) {
        if (IotDeviceDO.DEVICE_ID_ALL.equals(config.getDeviceId())) {
            return config.getProductId() == null || config.getProductId().equals(productId);
        }
        return ObjUtil.equal(config.getDeviceId(), deviceId);
    }

    @Override
    public void executeDataRule(IotDeviceMessage message) {
        try {
            Long deviceId = message.getDeviceId();
            String method = message.getMethod();
            // 1. 匹配命中的数据目的，跨规则去重，避免多条规则命中同一数据目的时重复推送
            Map<Long, Set<String>> sinkPropertiesMap;
            Object identifierForLog;
            if (IotDeviceMessageMethodEnum.PROPERTY_POST.getMethod().equals(method)) {
                // 属性上报：params 含多个属性 key，每个 key 都可能命中规则
                Set<String> identifiers = IotDeviceMessageUtils.getPropertyIdentifiers(message);
                sinkPropertiesMap = matchPropertyPostDataSinks(deviceId, method, identifiers);
                identifierForLog = identifiers;
            } else {
                // 其他消息（事件 / 服务调用 / 状态）：单一 identifier
                String identifier = IotDeviceMessageUtils.getIdentifier(message);
                sinkPropertiesMap = new LinkedHashMap<>();
                getSelf().getDataRuleListByConditionFromCache(deviceId, method, identifier)
                        .forEach(rule -> rule.getSinkIds().forEach(sinkId -> sinkPropertiesMap.put(sinkId, null)));
                identifierForLog = identifier;
            }
            if (CollUtil.isEmpty(sinkPropertiesMap)) {
                log.debug("[executeDataRule][设备({}) 方法({}) 标识符({}) 没有匹配的数据流转规则]",
                        deviceId, method, identifierForLog);
                return;
            }
            log.info("[executeDataRule][设备({}) 方法({}) 标识符({}) 匹配到数据目的({})]",
                    deviceId, method, identifierForLog, sinkPropertiesMap.keySet());

            // 2. 逐个数据目的执行；限定了属性时，只转发这些属性
            sinkPropertiesMap.forEach((sinkId, properties) -> executeDataSink(properties == null ? message
                    : IotDeviceMessageUtils.copyWithProperties(message, properties), sinkId));
        } catch (Exception e) {
            // 状态事务内，数据访问异常不吞掉，交给事务回滚（见 IotDeviceMessageServiceImpl#handleStateUpdateMessage）
            JdbcUtils.throwIfDataAccessExceptionInTransaction(e);
            log.error("[executeDataRule][消息({}) 执行数据流转规则异常]", message, e);
        }
    }

    /**
     * 匹配属性上报场景下命中的数据目的，以及每个数据目的要转发的属性
     *
     * 多条规则命中同一数据目的时，属性取并集；只要有一条规则未限定属性，就转发全部属性
     *
     * @param deviceId    设备编号
     * @param method      消息方法
     * @param identifiers 上报消息中包含的属性标识符集合
     * @return 命中的数据目的；key 为数据目的编号，value 为要转发的属性标识符集合，为 null 时转发原消息
     */
    private Map<Long, Set<String>> matchPropertyPostDataSinks(Long deviceId, String method, Set<String> identifiers) {
        // 情况一：先匹配未填 identifier 的「全部属性」规则，转发原消息
        Map<Long, Set<String>> sinkPropertiesMap = new LinkedHashMap<>();
        List<IotDataRuleDO> allPropertyRules = getSelf().getDataRuleListByConditionFromCache(deviceId, method, null);
        allPropertyRules.forEach(rule -> rule.getSinkIds().forEach(sinkId -> sinkPropertiesMap.put(sinkId, null)));
        // 情况二：再针对每个上报的属性标识符，匹配限定具体 identifier 的规则，只转发命中的属性
        Set<Long> allPropertySinkIds = new HashSet<>(sinkPropertiesMap.keySet());
        for (String identifier : identifiers) {
            // 说明：这里也会查询到「全部属性」规则，它的数据目的都在 allPropertySinkIds 里，不会重复处理
            getSelf().getDataRuleListByConditionFromCache(deviceId, method, identifier).forEach(rule ->
                    rule.getSinkIds().forEach(sinkId -> {
                        if (!allPropertySinkIds.contains(sinkId)) {
                            sinkPropertiesMap.computeIfAbsent(sinkId, key -> new HashSet<>()).add(identifier);
                        }
                    }));
        }
        return sinkPropertiesMap;
    }

    /**
     * 为指定数据目的执行数据流转
     *
     * @param message 设备消息
     * @param sinkId  数据目的编号
     */
    private void executeDataSink(IotDeviceMessage message, Long sinkId) {
        try {
            // 获取数据目的配置
            IotDataSinkDO dataSink = dataSinkService.getDataSinkFromCache(sinkId);
            if (dataSink == null) {
                log.error("[executeDataSink][消息({}) 对应的数据目的({}) 不存在]", message.getId(), sinkId);
                return;
            }
            if (CommonStatusEnum.isDisable(dataSink.getStatus())) {
                log.info("[executeDataSink][消息({}) 对应的数据目的({}) 状态为禁用]", message.getId(), sinkId);
                return;
            }

            // 执行数据流转动作
            executeDataRuleAction(message, dataSink);
        } catch (Exception e) {
            // 状态事务内，数据访问异常不吞掉，交给事务回滚
            JdbcUtils.throwIfDataAccessExceptionInTransaction(e);
            log.error("[executeDataSink][消息({}) 数据目的({}) 执行异常]", message.getId(), sinkId, e);
        }
    }

    /**
     * 执行数据流转操作
     *
     * @param message  设备消息
     * @param dataSink 数据目的
     */
    private void executeDataRuleAction(IotDeviceMessage message, IotDataSinkDO dataSink) {
        dataRuleActions.forEach(action -> {
            if (ObjUtil.notEqual(action.getType(), dataSink.getType())) {
                return;
            }
            if (CommonStatusEnum.isDisable(dataSink.getStatus())) {
                log.warn("[executeDataRuleAction][消息({}) 数据目的({}) 状态为禁用]", message.getId(), dataSink.getId());
                return;
            }
            try {
                action.execute(message, dataSink);
                log.info("[executeDataRuleAction][消息({}) 数据目的({}) 执行成功]", message.getId(), dataSink.getId());
            } catch (Exception e) {
                // 状态事务内，数据访问异常不吞掉，交给事务回滚；外部数据目的自身的异常，由各数据目的内部记录，不会到这里
                JdbcUtils.throwIfDataAccessExceptionInTransaction(e);
                log.error("[executeDataRuleAction][消息({}) 数据目的({}) 执行异常]", message.getId(), dataSink.getId(), e);
            }
        });
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private IotDataRuleServiceImpl getSelf() {
        return SpringUtils.getBean(IotDataRuleServiceImpl.class);
    }

}