package cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.handler.upstream;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager.ConnectionInfo;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.util.IotMqttTopicUtils;
import cn.iocoder.yudao.module.iot.gateway.util.IotWorkerTaskQueue;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.vertx.mqtt.MqttEndpoint;
import io.vertx.mqtt.MqttTopicSubscription;
import io.vertx.mqtt.messages.MqttSubscribeMessage;
import io.vertx.mqtt.messages.MqttUnsubscribeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * IoT 网关 MQTT 协议：订阅、取消订阅处理器
 * <p>
 * 1. 设备自己的主题：/sys/{productKey}/{deviceName}/，直接校验
 * 2. 公共 Topic：/broadcast/{productId}/{后缀}，需要查询所属产品的租户，所以放到连接的 worker 队列执行
 *
 * @author 芋道源码
 */
@Slf4j
@RequiredArgsConstructor
public class IotMqttSubscribeHandler {

    private final IotMqttConnectionManager connectionManager;

    private final IotDeviceService deviceService;

    /**
     * 处理订阅
     *
     * @param endpoint MQTT 连接端点
     * @param queue    本连接的 worker 队列
     * @param message  订阅消息
     */
    public void handleSubscribe(MqttEndpoint endpoint, IotWorkerTaskQueue queue, MqttSubscribeMessage message) {
        // 记录「消息转发」主题的订阅：收到时就处理，和取消订阅保持先后顺序
        ConnectionInfo connectionInfo = connectionManager.getConnectionInfo(endpoint);
        if (connectionInfo != null) {
            addForwardSubscriptions(connectionInfo, message.topicSubscriptions());
        }

        // 情况一：没有公共 Topic，直接处理
        Set<String> broadcastTopics = convertSet(message.topicSubscriptions(), MqttTopicSubscription::topicName,
                subscription -> IotDeviceMessageUtils.isBroadcastTopic(subscription.topicName()));
        if (connectionInfo == null || CollUtil.isEmpty(broadcastTopics)) {
            acknowledgeSubscribe(endpoint, message, Collections.emptySet());
            return;
        }

        // 情况二：有公共 Topic，先在 worker 上校验
        queue.submit(() -> getAllowedBroadcastTopics(broadcastTopics, connectionInfo)).onComplete(ar -> {
            if (ar.failed()) { // 队列已满或已关闭
                log.error("[handleSubscribe][订阅处理失败，断开连接，客户端 ID({})，错误({})]",
                        endpoint.clientIdentifier(), ar.cause().getMessage());
                endpoint.close();
                return;
            }
            acknowledgeSubscribe(endpoint, message, ar.result());
        });
    }

    /**
     * 记录能收到「消息转发」主题的订阅
     */
    private static void addForwardSubscriptions(ConnectionInfo connectionInfo, List<MqttTopicSubscription> subscriptions) {
        String productKey = connectionInfo.getProductKey();
        String deviceName = connectionInfo.getDeviceName();
        String forwardTopic = IotMqttTopicUtils.buildTopicByMethod(
                IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(), productKey, deviceName, false);
        for (MqttTopicSubscription subscription : subscriptions) {
            String topic = subscription.topicName();
            if (IotMqttTopicUtils.isTopicSubscribeAllowed(topic, productKey, deviceName)
                    && IotMqttTopicUtils.isTopicMatched(topic, forwardTopic)) {
                connectionInfo.getForwardSubscriptions().put(topic, subscription.qualityOfService());
            }
        }
    }

    /**
     * 筛选设备允许订阅的公共 Topic
     */
    private Set<String> getAllowedBroadcastTopics(Set<String> topics, ConnectionInfo connectionInfo) {
        return convertSet(topics, topic -> topic, topic -> deviceService.isBroadcastTopicSubscribeAllowed(
                topic, connectionInfo.getProductKey(), connectionInfo.getDeviceName()));
    }

    /**
     * 确认订阅，并记录公共 Topic 的订阅关系
     *
     * @param endpoint               MQTT 连接端点
     * @param message                订阅消息
     * @param allowedBroadcastTopics 允许订阅的公共 Topic
     */
    private void acknowledgeSubscribe(MqttEndpoint endpoint, MqttSubscribeMessage message,
                                      Set<String> allowedBroadcastTopics) {
        // 校验期间连接已断开：无需处理
        if (!endpoint.isConnected()) {
            return;
        }
        ConnectionInfo connectionInfo = connectionManager.getConnectionInfo(endpoint);
        List<MqttQoS> grantedQosLevels = new ArrayList<>();
        for (MqttTopicSubscription subscription : message.topicSubscriptions()) {
            String topic = subscription.topicName();
            // 1. 不允许订阅
            boolean broadcastAllowed = allowedBroadcastTopics.contains(topic);
            if (connectionInfo == null || (!broadcastAllowed && !IotMqttTopicUtils.isTopicSubscribeAllowed(
                    topic, connectionInfo.getProductKey(), connectionInfo.getDeviceName()))) {
                log.warn("[acknowledgeSubscribe][订阅被拒绝，客户端 ID({})，主题({})]", endpoint.clientIdentifier(), topic);
                grantedQosLevels.add(MqttQoS.FAILURE);
                continue;
            }
            // 2. 允许订阅；公共 Topic 的订阅数量达到上限时，返回失败
            if (broadcastAllowed
                    && !connectionManager.addTopicSubscriber(topic, endpoint, subscription.qualityOfService())) {
                grantedQosLevels.add(MqttQoS.FAILURE);
                continue;
            }
            grantedQosLevels.add(subscription.qualityOfService());
            log.debug("[acknowledgeSubscribe][订阅成功，客户端 ID({})，主题({})]", endpoint.clientIdentifier(), topic);
        }
        endpoint.subscribeAcknowledge(message.messageId(), grantedQosLevels);
    }

    /**
     * 处理取消订阅
     *
     * @param endpoint MQTT 连接端点
     * @param queue    本连接的 worker 队列
     * @param message  取消订阅消息
     */
    public void handleUnsubscribe(MqttEndpoint endpoint, IotWorkerTaskQueue queue, MqttUnsubscribeMessage message) {
        log.debug("[handleUnsubscribe][设备取消订阅，客户端 ID({})，主题({})]", endpoint.clientIdentifier(), message.topics());
        // 移除「消息转发」主题的订阅
        ConnectionInfo connectionInfo = connectionManager.getConnectionInfo(endpoint);
        if (connectionInfo != null) {
            message.topics().forEach(topic -> connectionInfo.getForwardSubscriptions().remove(topic));
        }

        // 情况一：没有公共 Topic，直接确认
        if (!CollUtil.contains(message.topics(), IotDeviceMessageUtils::isBroadcastTopic)) {
            endpoint.unsubscribeAcknowledge(message.messageId());
            return;
        }

        // 情况二：有公共 Topic，需要排在之前的订阅之后处理，避免先取消、后订阅成功
        queue.submit(() -> null).onComplete(ar -> {
            if (ar.failed()) { // 队列已满或已关闭
                log.error("[handleUnsubscribe][取消订阅处理失败，断开连接，客户端 ID({})，错误({})]",
                        endpoint.clientIdentifier(), ar.cause().getMessage());
                endpoint.close();
                return;
            }
            message.topics().forEach(topic -> connectionManager.removeTopicSubscriber(topic, endpoint));
            if (endpoint.isConnected()) {
                endpoint.unsubscribeAcknowledge(message.messageId());
            }
        });
    }

}
