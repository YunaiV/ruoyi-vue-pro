package cn.iocoder.yudao.module.iot.gateway.protocol.udp.manager;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.datagram.DatagramSocket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.iot.gateway.enums.ErrorCodeConstants.DEVICE_OFFLINE_OR_WRITE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link IotUdpSessionManager} 的单元测试
 *
 * @author 芋道源码
 */
public class IotUdpSessionManagerTest extends BaseMockitoUnitTest {

    private static final Long DEVICE_ID = 1024L;
    private static final byte[] DATA = new byte[]{0x49, 0x52, 0x01, 0x00, 0x00, 0x01};
    private static final InetSocketAddress ADDRESS = new InetSocketAddress("127.0.0.1", 18093);

    @Mock
    private DatagramSocket socket;

    private IotUdpSessionManager sessionManager;

    @BeforeEach
    public void setUp() {
        sessionManager = new IotUdpSessionManager(10, 60000L);
    }

    @Test
    public void testSendToDeviceAsync_success() {
        // mock 方法：会话存在，send 成功
        registerSession();
        when(socket.send(any(Buffer.class), anyInt(), anyString())).thenReturn(Future.succeededFuture());

        // 调用
        Future<Void> future = sessionManager.sendToDeviceAsync(DEVICE_ID, DATA, socket);
        // 断言：发送到会话地址
        assertTrue(future.succeeded());
        ArgumentCaptor<Buffer> dataCaptor = ArgumentCaptor.forClass(Buffer.class);
        verify(socket).send(dataCaptor.capture(), eq(ADDRESS.getPort()), eq(ADDRESS.getHostString()));
        assertArrayEquals(DATA, dataCaptor.getValue().getBytes());
    }

    @Test
    public void testSendToDeviceAsync_notWait() {
        // mock 方法：会话存在，send 一直未完成
        registerSession();
        Promise<Void> promise = Promise.promise();
        when(socket.send(any(Buffer.class), anyInt(), anyString())).thenReturn(promise.future());

        // 调用：不等待发送结果，立即返回未完成的 Future（不走 sendToDevice 的 5 秒同步等待）
        Future<Void> future = sessionManager.sendToDeviceAsync(DEVICE_ID, DATA, socket);
        // 断言
        assertFalse(future.isComplete());
        // 发送失败后，转成 106
        promise.fail(new IllegalStateException("Socket closed"));
        assertFailed(future, DEVICE_OFFLINE_OR_WRITE_FAILED);
    }

    @Test
    public void testSendToDeviceAsync_sessionNotExists() {
        // 调用：会话不存在（或已过期）
        Future<Void> future = sessionManager.sendToDeviceAsync(DEVICE_ID, DATA, socket);
        // 断言
        assertFailed(future, DEVICE_OFFLINE_OR_WRITE_FAILED);
        verifyNoInteractions(socket);
    }

    @Test
    public void testSendToDeviceAsync_socketNotAvailable() {
        // mock 方法：会话存在，但 UDP Socket 不可用
        registerSession();

        // 调用，并断言
        assertFailed(sessionManager.sendToDeviceAsync(DEVICE_ID, DATA, null), DEVICE_OFFLINE_OR_WRITE_FAILED);
    }

    @Test
    public void testSendToDeviceAsync_sendFailed() {
        // mock 方法：会话存在，但 send 异步失败
        registerSession();
        when(socket.send(any(Buffer.class), anyInt(), anyString()))
                .thenReturn(Future.failedFuture(new IllegalStateException("Socket closed")));

        // 调用
        Future<Void> future = sessionManager.sendToDeviceAsync(DEVICE_ID, DATA, socket);
        // 断言：异步失败转成 106，而不是成功
        assertFailed(future, DEVICE_OFFLINE_OR_WRITE_FAILED);
    }

    @Test
    public void testSendToDevice_interrupted() {
        // mock 方法：会话存在，send 一直未回调
        registerSession();

        // 调用：等待发送结果时被中断
        boolean success;
        Thread.currentThread().interrupt();
        try {
            success = sessionManager.sendToDevice(DEVICE_ID, DATA, socket);
            // 断言：恢复中断标记
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        // 断言：按发送失败返回
        assertFalse(success);
        verify(socket).send(any(Buffer.class), eq(ADDRESS.getPort()), eq(ADDRESS.getHostString()), any());
    }

    @Test
    public void testRefreshSession_exists() {
        // mock 方法：会话存在
        registerSession();
        InetSocketAddress newAddress = new InetSocketAddress("127.0.0.1", 18094);

        // 调用：设备地址变化
        sessionManager.refreshSession(DEVICE_ID, buildSessionInfo(DEVICE_ID, newAddress));
        // 断言
        assertEquals(newAddress, sessionManager.getSession(DEVICE_ID).getAddress());
    }

    @Test
    public void testRefreshSession_notExists() {
        // 调用：会话不存在（或已过期）
        sessionManager.refreshSession(DEVICE_ID, buildSessionInfo(DEVICE_ID, ADDRESS));
        // 断言：重新注册
        assertEquals(ADDRESS, sessionManager.getSession(DEVICE_ID).getAddress());
    }

    @Test
    public void testRefreshSession_maxSessions() {
        // 准备参数：最多 0 个会话
        IotUdpSessionManager fullSessionManager = new IotUdpSessionManager(0, 60000L);

        // 调用，并断言：不抛出异常，不影响设备上报
        assertDoesNotThrow(() -> fullSessionManager.refreshSession(DEVICE_ID, buildSessionInfo(DEVICE_ID, ADDRESS)));
        assertNull(fullSessionManager.getSession(DEVICE_ID));
    }

    @Test
    public void testGetSession_notRefreshExpireTime() throws InterruptedException {
        // 准备参数：会话 200 毫秒过期
        IotUdpSessionManager shortSessionManager = new IotUdpSessionManager(10, 200L);
        shortSessionManager.registerSession(DEVICE_ID, buildSessionInfo(DEVICE_ID, ADDRESS));

        // 调用：期间一直读取会话（例如下发消息）
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(400);
        while (System.nanoTime() < deadline) {
            shortSessionManager.getSession(DEVICE_ID);
            Thread.sleep(20);
        }
        // 断言：读取不刷新过期时间
        assertNull(shortSessionManager.getSession(DEVICE_ID));
    }

    private void registerSession() {
        sessionManager.registerSession(DEVICE_ID, buildSessionInfo(DEVICE_ID, ADDRESS));
    }

    private static IotUdpSessionManager.SessionInfo buildSessionInfo(Long deviceId, InetSocketAddress address) {
        return new IotUdpSessionManager.SessionInfo()
                .setDeviceId(deviceId).setProductKey("pk").setDeviceName("dn").setAddress(address);
    }

    private static void assertFailed(Future<Void> future, ErrorCode errorCode) {
        assertTrue(future.failed());
        ServiceException exception = assertInstanceOf(ServiceException.class, future.cause());
        assertEquals(errorCode.getCode(), exception.getCode());
    }

}
