package cn.iocoder.yudao.module.iot.service.rule.data.action;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.mq.producer.IotDeviceMessageProducer;
import cn.iocoder.yudao.module.iot.core.topic.forward.IotDeviceMessageForwardReqDTO;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkTopicConfig;
import cn.iocoder.yudao.module.iot.enums.rule.IotDataSinkTypeEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 转发到 Topic 的 {@link IotDataRuleAction} 实现类
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class IotTopicDataRuleAction implements IotDataRuleAction {

    @Resource
    private IotDeviceService deviceService;
    @Resource
    private IotProductService productService;

    @Resource
    private IotDeviceMessageProducer deviceMessageProducer;

    @Override
    public Integer getType() {
        return IotDataSinkTypeEnum.TOPIC.getType();
    }

    @Override
    public void execute(IotDeviceMessage message, IotDataSinkDO dataSink) {
        IotDataSinkTopicConfig config = (IotDataSinkTopicConfig) dataSink.getConfig();
        Assert.notNull(config, "配置({})不能为空", dataSink.getId());
        // 1.1 查询来源设备
        IotDeviceDO sourceDevice = deviceService.getDeviceFromCache(message.getDeviceId());
        if (sourceDevice == null) {
            log.warn("[execute][messageId({}) dataSinkId({}) 来源设备({}) 不存在]",
                    message.getId(), dataSink.getId(), message.getDeviceId());
            return;
        }
        // 1.2 查询 Topic 所属产品：缓存忽略租户，所以需要校验和来源设备属于同一个租户
        IotProductDO product = productService.getProductFromCache(config.getProductId());
        if (product == null || ObjUtil.notEqual(product.getTenantId(), sourceDevice.getTenantId())) {
            log.warn("[execute][messageId({}) dataSinkId({}) Topic 所属产品({}) 不存在]",
                    message.getId(), dataSink.getId(), config.getProductId());
            return;
        }

        // 2. 发送给所有内置 MQTT、EMQX 网关，由网关推送给订阅该 Topic 的设备
        String topic = IotDeviceMessageUtils.buildBroadcastTopic(product.getId(), config.getTopicSuffix());
        IotDeviceMessage forwardMessage = IotDeviceMessage.requestOf(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(),
                IotDeviceMessageForwardReqDTO.of(message, sourceDevice.getProductKey(), sourceDevice.getDeviceName()))
                .setTenantId(product.getTenantId()).setTopic(topic);
        deviceMessageProducer.sendTopicForwardMessage(forwardMessage);
        log.info("[execute][messageId({}) dataSinkId({}) 转发到 Topic({}) 成功，转发消息编号({})]",
                message.getId(), dataSink.getId(), topic, forwardMessage.getId());
    }

}
