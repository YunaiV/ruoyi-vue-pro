package cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.vertx.core.buffer.Buffer;
import io.vertx.mqtt.MqttEndpoint;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IoT 网关 MQTT 连接管理器
 * <p>
 * 统一管理 MQTT 连接的认证状态、设备会话和消息发送功能：
 * 1. 管理 MQTT 连接的认证状态
 * 2. 管理设备会话和在线状态
 * 3. 管理消息发送到设备
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class IotMqttConnectionManager {

    /**
     * 未知地址常量（当获取端点地址失败时使用）
     */
    private static final String UNKNOWN_ADDRESS = "unknown";
    /**
     * 每个连接最多订阅的公共 Topic 数量
     */
    private static final int MAX_BROADCAST_TOPIC_COUNT = 100;

    /**
     * 连接信息映射：MqttEndpoint -> 连接信息
     */
    private final Map<MqttEndpoint, ConnectionInfo> connectionMap = new ConcurrentHashMap<>();

    /**
     * 设备 ID -> MqttEndpoint 的映射
     */
    private final Map<Long, MqttEndpoint> deviceEndpointMap = new ConcurrentHashMap<>();

    /**
     * 公共 Topic 的订阅关系：Topic -> 订阅的连接 -> 订阅的 QoS
     */
    private final Map<String, Map<MqttEndpoint, MqttQoS>> topicSubscriberMap = new ConcurrentHashMap<>();

    /**
     * 安全获取 endpoint 地址
     * <p>
     * 优先从缓存获取地址，缓存为空时再尝试实时获取
     *
     * @param endpoint MQTT 连接端点
     * @return 地址字符串，获取失败时返回 "unknown"
     */
    public String getEndpointAddress(MqttEndpoint endpoint) {
        String realTimeAddress = UNKNOWN_ADDRESS;
        if (endpoint == null) {
            return realTimeAddress;
        }

        // 1. 优先从缓存获取（避免连接关闭时的异常）
        ConnectionInfo connectionInfo = connectionMap.get(endpoint);
        if (connectionInfo != null && StrUtil.isNotBlank(connectionInfo.getRemoteAddress())) {
            return connectionInfo.getRemoteAddress();
        }

        // 2. 缓存为空时尝试实时获取
        try {
            realTimeAddress = endpoint.remoteAddress().toString();
        } catch (Exception ignored) {
            // 连接已关闭，忽略异常
        }
        return realTimeAddress;
    }

    /**
     * 注册设备连接（包含认证信息）
     *
     * @param endpoint       MQTT 连接端点
     * @param connectionInfo 连接信息
     */
    public void registerConnection(MqttEndpoint endpoint, ConnectionInfo connectionInfo) {
        Long deviceId = connectionInfo.getDeviceId();
        // 如果设备已有其他连接，先清理旧连接
        MqttEndpoint oldEndpoint = deviceEndpointMap.get(deviceId);
        if (oldEndpoint != null && oldEndpoint != endpoint) {
            log.info("[registerConnection][设备已有其他连接，断开旧连接，设备 ID({})，旧连接({})]",
                    deviceId, getEndpointAddress(oldEndpoint));
            // 先清理映射，再关闭连接（避免旧连接处理器干扰）
            removeTopicSubscribers(oldEndpoint, connectionMap.remove(oldEndpoint));
            try {
                if (oldEndpoint.isConnected()) {
                    oldEndpoint.close();
                }
            } catch (Exception ignored) {
                // 连接可能已关闭，忽略异常
            }
        }

        // 注册新连接
        connectionMap.put(endpoint, connectionInfo);
        deviceEndpointMap.put(deviceId, endpoint);
        log.info("[registerConnection][注册设备连接，设备 ID({})，连接({})，productKey({})，deviceName({})]",
                deviceId, getEndpointAddress(endpoint), connectionInfo.getProductKey(), connectionInfo.getDeviceName());
    }

    /**
     * 注销设备连接
     *
     * @param endpoint MQTT 连接端点
     */
    public void unregisterConnection(MqttEndpoint endpoint) {
        ConnectionInfo connectionInfo = connectionMap.remove(endpoint);
        if (connectionInfo == null) {
            return;
        }
        removeTopicSubscribers(endpoint, connectionInfo);
        Long deviceId = connectionInfo.getDeviceId();
        // 仅当 deviceEndpointMap 中的 endpoint 是当前 endpoint 时才移除，避免误删新连接
        deviceEndpointMap.remove(deviceId, endpoint);
        log.info("[unregisterConnection][注销设备连接，设备 ID({})，连接({})]", deviceId, getEndpointAddress(endpoint));
    }

    /**
     * 获取连接信息
     */
    public ConnectionInfo getConnectionInfo(MqttEndpoint endpoint) {
        return connectionMap.get(endpoint);
    }

    /**
     * 根据设备 ID 获取连接信息
     *
     * @param deviceId 设备 ID
     * @return 连接信息
     */
    public ConnectionInfo getConnectionInfoByDeviceId(Long deviceId) {
        // 通过设备 ID 获取连接端点
        MqttEndpoint endpoint = getDeviceEndpoint(deviceId);
        if (endpoint == null) {
            return null;
        }
        // 获取连接信息
        return getConnectionInfo(endpoint);
    }

    /**
     * 发送消息到设备（标准下行、透传下行共用）
     * <p>
     * 不等待写出完成：返回 true 只表示 publish 已提交（设备在线、没有同步异常），不代表已写出或设备已收到；
     * 之后的写出失败（例如连接已关闭）只记日志
     *
     * @param deviceId 设备 ID
     * @param topic    主题
     * @param payload  消息内容
     * @param qos      服务质量
     * @param retain   是否保留消息
     * @return 是否已提交发送
     */
    public boolean sendToDevice(Long deviceId, String topic, byte[] payload, int qos, boolean retain) {
        MqttEndpoint endpoint = deviceEndpointMap.get(deviceId);
        if (endpoint == null) {
            log.warn("[sendToDevice][设备离线，无法发送消息，设备 ID({})，主题({})]", deviceId, topic);
            return false;
        }
        return sendToEndpoint(endpoint, deviceId, topic, payload, qos, retain);
    }

    /**
     * 发送消息到设备的指定连接，返回值含义同 {@link #sendToDevice}
     *
     * @param endpoint MQTT 连接端点
     * @param deviceId 设备 ID
     * @param topic    主题
     * @param payload  消息内容
     * @param qos      服务质量
     * @param retain   是否保留消息
     * @return 是否已提交发送
     */
    public boolean sendToEndpoint(MqttEndpoint endpoint, Long deviceId, String topic, byte[] payload,
                                  int qos, boolean retain) {
        try {
            endpoint.publish(topic, Buffer.buffer(payload), MqttQoS.valueOf(qos), false, retain)
                    .onFailure(e -> log.warn("[sendToEndpoint][发送消息失败，设备 ID({})，主题({})，错误({})]",
                            deviceId, topic, e.getMessage()));
            log.debug("[sendToEndpoint][发送消息成功，设备 ID({})，主题({})，QoS({})]", deviceId, topic, qos);
            return true;
        } catch (Exception e) {
            log.error("[sendToEndpoint][发送消息失败，设备 ID({})，主题({})，错误({})]", deviceId, topic, e.getMessage());
            return false;
        }
    }

    /**
     * 获取设备连接端点
     */
    public MqttEndpoint getDeviceEndpoint(Long deviceId) {
        return deviceEndpointMap.get(deviceId);
    }

    // ========== 公共 Topic 的订阅、推送 ==========

    /**
     * 添加公共 Topic 的订阅；重复订阅时，更新 QoS
     *
     * @param topic    Topic
     * @param endpoint MQTT 连接端点
     * @param qos      订阅的 QoS
     * @return 是否添加成功；连接已断开，或者订阅数量达到上限时，返回 false
     */
    public boolean addTopicSubscriber(String topic, MqttEndpoint endpoint, MqttQoS qos) {
        // 1. 记录到连接
        ConnectionInfo connectionInfo = connectionMap.get(endpoint);
        if (connectionInfo == null) {
            return false;
        }
        Set<String> broadcastTopics = connectionInfo.getBroadcastTopics();
        if (!broadcastTopics.contains(topic) && broadcastTopics.size() >= MAX_BROADCAST_TOPIC_COUNT) {
            log.warn("[addTopicSubscriber][设备({}) 订阅的公共 Topic 达到上限({})，Topic({}) 订阅失败]",
                    connectionInfo.getDeviceId(), MAX_BROADCAST_TOPIC_COUNT, topic);
            return false;
        }
        broadcastTopics.add(topic);

        // 2.1 添加订阅关系
        topicSubscriberMap.compute(topic, (key, subscribers) -> {
            if (subscribers == null) {
                subscribers = new ConcurrentHashMap<>();
            }
            subscribers.put(endpoint, qos);
            return subscribers;
        });
        // 2.2 添加期间连接已经断开：移除刚添加的订阅，避免残留
        if (!connectionMap.containsKey(endpoint)) {
            removeTopicSubscriber(topic, endpoint);
            return false;
        }
        return true;
    }

    /**
     * 移除公共 Topic 的订阅
     *
     * @param topic    Topic
     * @param endpoint MQTT 连接端点
     */
    public void removeTopicSubscriber(String topic, MqttEndpoint endpoint) {
        ConnectionInfo connectionInfo = connectionMap.get(endpoint);
        if (connectionInfo != null) {
            connectionInfo.getBroadcastTopics().remove(topic);
        }
        topicSubscriberMap.computeIfPresent(topic, (key, subscribers) -> {
            subscribers.remove(endpoint);
            return subscribers.isEmpty() ? null : subscribers;
        });
    }

    /**
     * 移除连接的所有公共 Topic 订阅；需要先从 {@link #connectionMap} 移除连接，避免同时添加的订阅残留
     *
     * @param endpoint       MQTT 连接端点
     * @param connectionInfo 移除的连接信息，为空时说明已经处理过
     */
    private void removeTopicSubscribers(MqttEndpoint endpoint, ConnectionInfo connectionInfo) {
        if (connectionInfo == null) {
            return;
        }
        connectionInfo.getBroadcastTopics().forEach(topic -> removeTopicSubscriber(topic, endpoint));
    }

    /**
     * 推送消息给订阅公共 Topic 的设备：单个设备推送失败时，不影响其它设备
     *
     * @param topic    Topic
     * @param tenantId Topic 所属的租户编号：只推送给该租户的设备
     * @param payload  消息内容
     */
    public void sendToTopicSubscribers(String topic, Long tenantId, byte[] payload) {
        Map<MqttEndpoint, MqttQoS> subscribers = topicSubscriberMap.get(topic);
        if (CollUtil.isEmpty(subscribers)) {
            log.debug("[sendToTopicSubscribers][Topic({}) 没有设备订阅]", topic);
            return;
        }
        subscribers.forEach((endpoint, qos) -> {
            // 1. 校验设备的租户
            ConnectionInfo connectionInfo = connectionMap.get(endpoint);
            if (connectionInfo == null) {
                return;
            }
            if (ObjUtil.notEqual(connectionInfo.getTenantId(), tenantId)) {
                log.warn("[sendToTopicSubscribers][设备({}) 和 Topic({}) 不属于同一个租户，不推送]",
                        connectionInfo.getDeviceId(), topic);
                return;
            }

            // 2. 推送消息：平台按 QoS 1 发布，所以实际的 QoS 不超过 1
            MqttQoS publishQos = qos == MqttQoS.AT_MOST_ONCE ? MqttQoS.AT_MOST_ONCE : MqttQoS.AT_LEAST_ONCE;
            try {
                endpoint.publish(topic, Buffer.buffer(payload), publishQos, false, false)
                        .onFailure(e -> log.warn("[sendToTopicSubscribers][推送失败，设备({}) Topic({}) 错误({})]",
                                connectionInfo.getDeviceId(), topic, e.getMessage()));
            } catch (Exception e) {
                log.warn("[sendToTopicSubscribers][推送失败，设备({}) Topic({}) 错误({})]",
                        connectionInfo.getDeviceId(), topic, e.getMessage());
            }
        });
    }

    /**
     * 关闭所有连接
     */
    public void closeAll() {
        // 1. 先复制再清空，避免 closeHandler 回调时并发修改
        List<MqttEndpoint> endpoints = new ArrayList<>(connectionMap.keySet());
        connectionMap.clear();
        deviceEndpointMap.clear();
        topicSubscriberMap.clear();
        // 2. 关闭所有连接（closeHandler 中 unregisterConnection 发现 map 为空会安全跳过）
        for (MqttEndpoint endpoint : endpoints) {
            try {
                endpoint.close();
            } catch (Exception ignored) {
                // 连接可能已关闭，忽略异常
            }
        }
    }

    /**
     * 连接信息
     */
    @Data
    public static class ConnectionInfo {

        /**
         * 设备 ID
         */
        private Long deviceId;
        /**
         * 租户编号
         */
        private Long tenantId;
        /**
         * 产品 Key
         */
        private String productKey;
        /**
         * 设备名称
         */
        private String deviceName;

        /**
         * 连接地址
         */
        private String remoteAddress;

        /**
         * 能收到「消息转发」主题的订阅：订阅的主题（可能带通配符） -> 订阅的 QoS
         * <p>
         * 跟随连接，断开后失效
         */
        private final Map<String, MqttQoS> forwardSubscriptions = new ConcurrentHashMap<>();
        /**
         * 订阅的公共 Topic；用于限制数量，以及断开时移除订阅
         */
        private final Set<String> broadcastTopics = ConcurrentHashMap.newKeySet();

    }

}
