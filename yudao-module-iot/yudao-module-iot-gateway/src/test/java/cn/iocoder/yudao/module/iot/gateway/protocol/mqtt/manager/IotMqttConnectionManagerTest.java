package cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager.ConnectionInfo;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.vertx.core.Future;
import io.vertx.core.buffer.Buffer;
import io.vertx.mqtt.MqttEndpoint;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link IotMqttConnectionManager} 的单元测试
 *
 * @author 芋道源码
 */
public class IotMqttConnectionManagerTest extends BaseMockitoUnitTest {

    private static final String TOPIC = "/broadcast/1024/alarm";
    private static final byte[] PAYLOAD = "{}".getBytes();

    @Mock
    private MqttEndpoint endpoint1;
    @Mock
    private MqttEndpoint endpoint2;

    private final IotMqttConnectionManager connectionManager = new IotMqttConnectionManager();

    @Test
    public void testSendToTopicSubscribers_success() {
        // 准备参数：两个设备订阅，QoS 不同
        registerConnection(endpoint1, 1L, 1L);
        registerConnection(endpoint2, 2L, 1L);
        connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_MOST_ONCE);
        connectionManager.addTopicSubscriber(TOPIC, endpoint2, MqttQoS.EXACTLY_ONCE);
        // mock 方法：第一个设备推送失败
        when(endpoint1.publish(anyString(), any(Buffer.class), any(), anyBoolean(), anyBoolean()))
                .thenThrow(new IllegalStateException("Connection is closed"));
        when(endpoint2.publish(anyString(), any(Buffer.class), any(), anyBoolean(), anyBoolean()))
                .thenReturn(Future.succeededFuture(1));

        // 调用
        connectionManager.sendToTopicSubscribers(TOPIC, 1L, PAYLOAD);
        // 断言：QoS 不超过 1；第一个设备失败，不影响第二个设备
        verify(endpoint1).publish(TOPIC, Buffer.buffer(PAYLOAD), MqttQoS.AT_MOST_ONCE, false, false);
        verify(endpoint2).publish(TOPIC, Buffer.buffer(PAYLOAD), MqttQoS.AT_LEAST_ONCE, false, false);
    }

    @Test
    public void testSendToTopicSubscribers_otherTenant() {
        // 准备参数：第二个设备属于其它租户
        registerConnection(endpoint1, 1L, 1L);
        registerConnection(endpoint2, 2L, 2L);
        connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE);
        connectionManager.addTopicSubscriber(TOPIC, endpoint2, MqttQoS.AT_LEAST_ONCE);
        // mock 方法
        when(endpoint1.publish(anyString(), any(Buffer.class), any(), anyBoolean(), anyBoolean()))
                .thenReturn(Future.succeededFuture(1));

        // 调用
        connectionManager.sendToTopicSubscribers(TOPIC, 1L, PAYLOAD);
        // 断言：只推送给同一个租户的设备
        verifyPublished(endpoint1, 1);
        verifyPublished(endpoint2, 0);
    }

    @Test
    public void testSendToTopicSubscribers_topicNotMatch() {
        // 准备参数
        registerConnection(endpoint1, 1L, 1L);
        connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE);

        // 调用：推送到其它 Topic
        connectionManager.sendToTopicSubscribers("/broadcast/1024/other", 1L, PAYLOAD);
        // 断言
        verifyPublished(endpoint1, 0);
    }

    @Test
    public void testRemoveTopicSubscriber() {
        // 准备参数
        registerConnection(endpoint1, 1L, 1L);
        connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE);

        // 调用
        connectionManager.removeTopicSubscriber(TOPIC, endpoint1);
        connectionManager.sendToTopicSubscribers(TOPIC, 1L, PAYLOAD);
        // 断言
        verifyPublished(endpoint1, 0);
    }

    @Test
    public void testUnregisterConnection_removeTopicSubscriber() {
        // 准备参数
        registerConnection(endpoint1, 1L, 1L);
        connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE);

        // 调用：断开后重新连接，但没有重新订阅
        connectionManager.unregisterConnection(endpoint1);
        registerConnection(endpoint1, 1L, 1L);
        connectionManager.sendToTopicSubscribers(TOPIC, 1L, PAYLOAD);
        // 断言
        verifyPublished(endpoint1, 0);
    }

    @Test
    public void testAddTopicSubscriber_disconnected() {
        // 调用：连接已经断开，之后重新连接
        connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE);
        registerConnection(endpoint1, 1L, 1L);
        connectionManager.sendToTopicSubscribers(TOPIC, 1L, PAYLOAD);
        // 断言：没有残留的订阅
        verifyPublished(endpoint1, 0);
    }

    @Test
    public void testAddTopicSubscriber_exceedLimit() {
        // 准备参数：已经订阅 100 个 Topic
        registerConnection(endpoint1, 1L, 1L);
        registerConnection(endpoint2, 2L, 1L);
        for (int i = 0; i < 100; i++) {
            assertTrue(connectionManager.addTopicSubscriber(TOPIC + i, endpoint1, MqttQoS.AT_LEAST_ONCE));
        }

        // 调用，并断言：不能订阅新的 Topic；可以重复订阅；不影响其它连接
        assertFalse(connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE));
        assertTrue(connectionManager.addTopicSubscriber(TOPIC + 0, endpoint1, MqttQoS.AT_MOST_ONCE));
        assertTrue(connectionManager.addTopicSubscriber(TOPIC, endpoint2, MqttQoS.AT_LEAST_ONCE));

        // 调用，并断言：取消一个后，可以订阅新的 Topic
        connectionManager.removeTopicSubscriber(TOPIC + 0, endpoint1);
        assertTrue(connectionManager.addTopicSubscriber(TOPIC, endpoint1, MqttQoS.AT_LEAST_ONCE));
    }

    private void registerConnection(MqttEndpoint endpoint, Long deviceId, Long tenantId) {
        connectionManager.registerConnection(endpoint, new ConnectionInfo().setDeviceId(deviceId).setTenantId(tenantId)
                .setProductKey("pk").setDeviceName("dn" + deviceId).setRemoteAddress("127.0.0.1:1883"));
    }

    private static void verifyPublished(MqttEndpoint endpoint, int times) {
        verify(endpoint, times(times)).publish(anyString(), any(Buffer.class), any(), anyBoolean(), anyBoolean());
    }

}
