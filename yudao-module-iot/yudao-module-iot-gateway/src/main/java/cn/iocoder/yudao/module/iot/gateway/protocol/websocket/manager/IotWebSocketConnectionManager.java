package cn.iocoder.yudao.module.iot.gateway.protocol.websocket.manager;

import io.vertx.core.Future;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.ServerWebSocket;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.iot.gateway.enums.ErrorCodeConstants.DEVICE_OFFLINE_OR_WRITE_FAILED;

/**
 * IoT 网关 WebSocket 连接管理器
 * <p>
 * 统一管理 WebSocket 连接的认证状态、设备会话和消息发送功能：
 * 1. 管理 WebSocket 连接的认证状态
 * 2. 管理设备会话和在线状态
 * 3. 管理消息发送到设备
 *
 * @author 芋道源码
 */
@Slf4j
public class IotWebSocketConnectionManager {

    /**
     * 连接信息映射：ServerWebSocket -> 连接信息
     */
    private final Map<ServerWebSocket, ConnectionInfo> connectionMap = new ConcurrentHashMap<>();

    /**
     * 设备 ID -> ServerWebSocket 的映射
     */
    private final Map<Long, ServerWebSocket> deviceSocketMap = new ConcurrentHashMap<>();

    /**
     * 注册设备连接（包含认证信息）
     *
     * @param socket         WebSocket 连接
     * @param deviceId       设备 ID
     * @param connectionInfo 连接信息
     */
    public void registerConnection(ServerWebSocket socket, Long deviceId, ConnectionInfo connectionInfo) {
        // 如果设备已有其他连接，先清理旧连接
        ServerWebSocket oldSocket = deviceSocketMap.get(deviceId);
        if (oldSocket != null && oldSocket != socket) {
            log.info("[registerConnection][设备已有其他连接，断开旧连接，设备 ID({})，旧连接({})]",
                    deviceId, oldSocket.remoteAddress());
            // 先清理映射，再关闭连接
            connectionMap.remove(oldSocket);
            try {
                oldSocket.close();
            } catch (Exception ignored) {
                // 连接可能已关闭，忽略异常
            }
        }

        // 注册新连接
        connectionMap.put(socket, connectionInfo);
        deviceSocketMap.put(deviceId, socket);
        log.info("[registerConnection][注册设备连接，设备 ID({})，连接({})，product key({})，device name({})]",
                deviceId, socket.remoteAddress(), connectionInfo.getProductKey(), connectionInfo.getDeviceName());
    }

    /**
     * 注销设备连接
     *
     * @param socket WebSocket 连接
     */
    public void unregisterConnection(ServerWebSocket socket) {
        ConnectionInfo connectionInfo = connectionMap.remove(socket);
        if (connectionInfo == null) {
            return;
        }
        Long deviceId = connectionInfo.getDeviceId();
        // 仅当 deviceSocketMap 中的 socket 是当前 socket 时才移除，避免误删新连接
        deviceSocketMap.remove(deviceId, socket);
        log.info("[unregisterConnection][注销设备连接，设备 ID({})，连接({})]",
                deviceId, socket.remoteAddress());
    }

    /**
     * 获取连接信息
     */
    public ConnectionInfo getConnectionInfo(ServerWebSocket socket) {
        return connectionMap.get(socket);
    }

    /**
     * 根据设备 ID 获取连接信息
     */
    public ConnectionInfo getConnectionInfoByDeviceId(Long deviceId) {
        ServerWebSocket socket = deviceSocketMap.get(deviceId);
        return socket != null ? connectionMap.get(socket) : null;
    }

    /**
     * 判断设备连接的发送缓冲是否已满：设备接收慢时，待发送的数据会一直占用网关内存
     *
     * @param deviceId 设备 ID
     * @return 是否已满；设备未连接时，返回 false
     */
    public boolean isWriteQueueFull(Long deviceId) {
        ServerWebSocket socket = deviceSocketMap.get(deviceId);
        return socket != null && socket.writeQueueFull();
    }

    /**
     * 发送消息到设备（文本消息）
     *
     * @param deviceId 设备 ID
     * @param message  JSON 消息
     * @return 是否发送成功
     */
    public boolean sendToDevice(Long deviceId, String message) {
        ServerWebSocket socket = deviceSocketMap.get(deviceId);
        if (socket == null) {
            log.warn("[sendToDevice][设备未连接，设备 ID({})]", deviceId);
            return false;
        }

        try {
            socket.writeTextMessage(message);
            log.debug("[sendToDevice][发送消息成功，设备编号({}) 数据长度({}) 字节]", deviceId, message.length());
            return true;
        } catch (Exception e) {
            log.error("[sendToDevice][发送消息失败，设备 ID({})]", deviceId, e);
            // 发送失败时清理连接
            unregisterConnection(socket);
            return false;
        }
    }

    /**
     * 异步发送 binary 消息到设备：返回 writeBinaryMessage 真实的写出结果（透传下发使用）
     * <p>
     * 成功只表示本地写出完成，不代表设备已收到或已执行；设备未连接或写出失败时，返回 ServiceException(DEVICE_OFFLINE_OR_WRITE_FAILED)
     *
     * @param deviceId 设备 ID
     * @param data     原始字节
     * @return 写出结果
     */
    public Future<Void> sendBinaryToDeviceAsync(Long deviceId, byte[] data) {
        ServerWebSocket socket = deviceSocketMap.get(deviceId);
        if (socket == null) {
            log.warn("[sendBinaryToDeviceAsync][设备未连接，设备 ID({})]", deviceId);
            return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
        }

        try {
            return socket.writeBinaryMessage(Buffer.buffer(data))
                    .recover(e -> {
                        log.warn("[sendBinaryToDeviceAsync][发送消息失败，设备 ID({})，错误({})]", deviceId, e.getMessage());
                        return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
                    });
        } catch (Exception e) {
            log.error("[sendBinaryToDeviceAsync][发送消息异常，设备 ID({})]", deviceId, e);
            return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
        }
    }

    /**
     * 关闭所有连接
     */
    public void closeAll() {
        // 1. 先复制再清空，避免 closeHandler 回调时并发修改
        List<ServerWebSocket> sockets = new ArrayList<>(connectionMap.keySet());
        connectionMap.clear();
        deviceSocketMap.clear();
        // 2. 关闭所有连接（closeHandler 中 unregisterConnection 发现 map 为空会安全跳过）
        for (ServerWebSocket socket : sockets) {
            try {
                socket.close();
            } catch (Exception ignored) {
                // 连接可能已关闭，忽略异常
            }
        }
    }

    /**
     * 连接信息（包含认证信息）
     */
    @Data
    @Accessors(chain = true)
    public static class ConnectionInfo {

        /**
         * 设备 ID
         */
        private Long deviceId;
        /**
         * 产品 Key
         */
        private String productKey;
        /**
         * 设备名称
         */
        private String deviceName;

    }

}
