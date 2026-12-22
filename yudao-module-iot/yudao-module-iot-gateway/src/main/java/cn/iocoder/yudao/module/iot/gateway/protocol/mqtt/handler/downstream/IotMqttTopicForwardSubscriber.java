package cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.handler.downstream;

import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageBus;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageSubscriber;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * IoT 网关 MQTT 协议：「转发到 Topic」消息的订阅者，收到后推送给订阅该 Topic 的设备
 *
 * @author 芋道源码
 */
@Slf4j
@RequiredArgsConstructor
public class IotMqttTopicForwardSubscriber implements IotMessageSubscriber<IotDeviceMessage> {

    private final String serverId;

    private final IotMqttConnectionManager connectionManager;

    private final IotMessageBus messageBus;

    @Override
    public String getTopic() {
        return IotDeviceMessage.MESSAGE_BUS_TOPIC_FORWARD_TOPIC;
    }

    @Override
    public String getGroup() {
        // 设备只连接其中一个协议实例，所以每个实例使用独立的消费组，各自收到全部消息
        return getTopic() + "_mqtt_" + serverId;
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
            // 1. 过期的消息不再推送，例如说网关停止期间积压的消息
            if (IotDeviceMessageUtils.isBroadcastMessageExpired(message)) {
                log.warn("[onMessage][消息({}) Topic({}) 已过期，不再推送]", message.getId(), message.getTopic());
                return;
            }

            // 2. 推送给设备
            connectionManager.sendToTopicSubscribers(message.getTopic(), message.getTenantId(),
                    IotDeviceMessageUtils.buildBroadcastPayload(message));
        } catch (Exception e) {
            // 不抛出异常，避免消息总线重试，导致已经收到的设备重复收到
            log.error("[onMessage][消息({}) 推送失败]", message, e);
        }
    }

}
