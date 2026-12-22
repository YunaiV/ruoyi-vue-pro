package cn.iocoder.yudao.module.iot.gateway.protocol.emqx.handler.downstream;

import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageBus;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageSubscriber;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.gateway.protocol.emqx.IotEmqxProtocol;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * IoT 网关 EMQX 协议：「转发到 Topic」消息的订阅者，收到后发布到 EMQX，由 EMQX 推送给订阅该 Topic 的设备
 *
 * @author 芋道源码
 */
@Slf4j
@RequiredArgsConstructor
public class IotEmqxTopicForwardSubscriber implements IotMessageSubscriber<IotDeviceMessage> {

    private final IotEmqxProtocol protocol;

    private final IotMessageBus messageBus;

    @Override
    public String getTopic() {
        return IotDeviceMessage.MESSAGE_BUS_TOPIC_FORWARD_TOPIC;
    }

    @Override
    public String getGroup() {
        // 多个网关使用同一个协议配置（连接同一套 EMQX）时，共用消费组，每条消息只由其中一个发布
        return getTopic() + "_emqx_" + protocol.getId();
    }

    @Override
    public void start() {
        messageBus.register(this);
        log.info("[start][Topic({}) Group({}) 订阅成功]", getTopic(), getGroup());
    }

    @Override
    public void stop() {
        messageBus.unregister(this);
        log.info("[stop][Topic({}) Group({}) 订阅已停止]", getTopic(), getGroup());
    }

    @Override
    public void onMessage(IotDeviceMessage message) {
        try {
            // 1. 过期的消息不再发布，例如说网关停止期间积压的消息
            if (IotDeviceMessageUtils.isBroadcastMessageExpired(message)) {
                log.warn("[onMessage][消息({}) Topic({}) 已过期，不再发布]", message.getId(), message.getTopic());
                return;
            }

            // 2. 发布到 EMQX：设备的租户，在订阅时由 ACL 校验
            protocol.publishMessage(message.getTopic(), IotDeviceMessageUtils.buildBroadcastPayload(message));
        } catch (Exception e) {
            // 不抛出异常，避免消息总线重试，导致设备重复收到
            log.error("[onMessage][消息({}) 发布失败]", message, e);
        }
    }

}
