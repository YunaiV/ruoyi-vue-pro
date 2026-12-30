package cn.iocoder.yudao.module.iot.gateway.protocol.udp.manager;

import cn.hutool.core.util.ObjUtil;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.vertx.core.Future;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.datagram.DatagramSocket;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.iot.gateway.enums.ErrorCodeConstants.DEVICE_OFFLINE_OR_WRITE_FAILED;

/**
 * IoT 网关 UDP 会话管理器
 * <p>
 * 基于 Guava Cache 实现会话的自动过期清理：
 * 1. 管理设备会话信息（设备 ID -> 地址映射）
 * 2. 自动清理超时会话（expireAfterWrite）
 * 3. 限制最大会话数（maximumSize）
 *
 * @author 芋道源码
 */
@Slf4j
public class IotUdpSessionManager {

    /**
     * 设备会话缓存：设备 ID -> 会话信息
     * <p>
     * 使用 Guava Cache 自动管理过期：expireAfterWrite：只有设备认证、上报时，才刷新过期时间。
     * 下发消息不刷新，避免设备已经离线、地址已经失效时，会话因为一直有下发而不过期
     */
    private final Cache<Long, SessionInfo> deviceSessionCache;

    private final int maxSessions;

    public IotUdpSessionManager(int maxSessions, long sessionTimeoutMs) {
        this.maxSessions = maxSessions;
        this.deviceSessionCache = CacheBuilder.newBuilder()
                .maximumSize(maxSessions)
                .expireAfterWrite(sessionTimeoutMs, TimeUnit.MILLISECONDS)
                .build();
    }

    /**
     * 注册设备会话
     *
     * @param deviceId    设备 ID
     * @param sessionInfo 会话信息
     */
    public synchronized void registerSession(Long deviceId, SessionInfo sessionInfo) {
        // 检查是否为新设备，且会话数已达上限（同步方法确保检查和注册的原子性）；size 会包含已过期的会话，所以先清理
        if (deviceSessionCache.size() >= maxSessions) {
            deviceSessionCache.cleanUp();
        }
        if (deviceSessionCache.getIfPresent(deviceId) == null
                && deviceSessionCache.size() >= maxSessions) {
            throw new IllegalStateException("会话数已达上限: " + maxSessions);
        }
        // 注册会话
        deviceSessionCache.put(deviceId, sessionInfo);
        log.info("[registerSession][注册设备会话，设备 ID({})，地址({})，productKey({})，deviceName({})]",
                deviceId, buildAddressKey(sessionInfo.getAddress()),
                sessionInfo.getProductKey(), sessionInfo.getDeviceName());
    }

    /**
     * 获取会话信息
     *
     * @param deviceId 设备 ID
     * @return 会话信息，不存在则返回 null
     */
    public SessionInfo getSession(Long deviceId) {
        return deviceSessionCache.getIfPresent(deviceId);
    }

    /**
     * 刷新设备会话（设备每次上报时调用）：更新设备地址，刷新过期时间
     * <p>
     * 会话不存在（或已过期）时重新注册：token 的有效期比会话长，设备不会因为会话过期而重新认证。
     * 会话数已达上限时只记录日志，此时设备不能接收下行消息，但不影响上报
     *
     * @param deviceId    设备 ID
     * @param sessionInfo 会话信息
     */
    public void refreshSession(Long deviceId, SessionInfo sessionInfo) {
        // 情况一：会话存在，直接覆盖
        SessionInfo oldSessionInfo = deviceSessionCache.getIfPresent(deviceId);
        if (oldSessionInfo != null) {
            deviceSessionCache.put(deviceId, sessionInfo);
            if (ObjUtil.notEqual(oldSessionInfo.getAddress(), sessionInfo.getAddress())) {
                log.debug("[refreshSession][更新设备地址，设备 ID({})，旧地址({})，新地址({})]", deviceId,
                        buildAddressKey(oldSessionInfo.getAddress()), buildAddressKey(sessionInfo.getAddress()));
            }
            return;
        }
        // 情况二：会话不存在，重新注册
        try {
            registerSession(deviceId, sessionInfo);
        } catch (IllegalStateException e) {
            log.warn("[refreshSession][重新注册会话失败，设备 ID({})，错误({})]", deviceId, e.getMessage());
        }
    }

    /**
     * 发送消息到设备
     *
     * @param deviceId 设备 ID
     * @param data     数据
     * @param socket   UDP Socket
     * @return 是否发送成功
     */
    public boolean sendToDevice(Long deviceId, byte[] data, DatagramSocket socket) {
        SessionInfo sessionInfo = deviceSessionCache.getIfPresent(deviceId);
        if (sessionInfo == null || sessionInfo.getAddress() == null) {
            log.warn("[sendToDevice][设备会话不存在，设备 ID({})]", deviceId);
            return false;
        }
        InetSocketAddress address = sessionInfo.getAddress();
        try {
            // 使用 CompletableFuture 同步等待发送结果
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            socket.send(Buffer.buffer(data), address.getPort(), address.getHostString()).onComplete(result -> {
                if (result.succeeded()) {
                    log.debug("[sendToDevice][发送消息成功，设备编号({}) 地址({}) 数据长度({}) 字节]",
                            deviceId, buildAddressKey(address), data.length);
                    future.complete(true);
                } else {
                    log.error("[sendToDevice][发送消息失败，设备 ID({})，地址({})]",
                            deviceId, buildAddressKey(address), result.cause());
                    future.complete(false);
                }
            });
            // 同步等待结果，超时 5 秒
            return future.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[sendToDevice][等待发送结果被中断，设备 ID({})]", deviceId);
            return false;
        } catch (Exception e) {
            log.error("[sendToDevice][发送消息异常，设备 ID({})]", deviceId, e);
            return false;
        }
    }

    /**
     * 异步发送消息到设备：直接返回 socket.send 的结果，不等待（透传下发使用）
     * <p>
     * 与 {@link #sendToDevice} 不同，不会同步等待发送结果，可以在 event loop 上调用。
     * 成功只表示数据报已交给本机发送，UDP 不保证送达；会话不存在（或已过期）、发送失败时，返回 ServiceException(DEVICE_OFFLINE_OR_WRITE_FAILED)
     *
     * @param deviceId 设备 ID
     * @param data     数据
     * @param socket   UDP Socket
     * @return 发送结果
     */
    public Future<Void> sendToDeviceAsync(Long deviceId, byte[] data, DatagramSocket socket) {
        SessionInfo sessionInfo = deviceSessionCache.getIfPresent(deviceId);
        if (sessionInfo == null || sessionInfo.getAddress() == null) {
            log.warn("[sendToDeviceAsync][设备会话不存在，设备 ID({})]", deviceId);
            return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
        }
        if (socket == null) {
            log.warn("[sendToDeviceAsync][UDP Socket 不可用，设备 ID({})]", deviceId);
            return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
        }
        InetSocketAddress address = sessionInfo.getAddress();
        try {
            return socket.send(Buffer.buffer(data), address.getPort(), address.getHostString())
                    .recover(e -> {
                        log.warn("[sendToDeviceAsync][发送消息失败，设备 ID({})，地址({})，错误({})]",
                                deviceId, buildAddressKey(address), e.getMessage());
                        return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
                    });
        } catch (Exception e) {
            log.error("[sendToDeviceAsync][发送消息异常，设备 ID({})]", deviceId, e);
            return Future.failedFuture(exception(DEVICE_OFFLINE_OR_WRITE_FAILED));
        }
    }

    /**
     * 构建地址 Key（用于日志输出）
     *
     * @param address 地址
     * @return 地址 Key
     */
    public String buildAddressKey(InetSocketAddress address) {
        return address.getHostString() + ":" + address.getPort();
    }

    /**
     * 会话信息
     */
    @Data
    public static class SessionInfo {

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

        /**
         * 设备地址
         */
        private InetSocketAddress address;

    }

}
