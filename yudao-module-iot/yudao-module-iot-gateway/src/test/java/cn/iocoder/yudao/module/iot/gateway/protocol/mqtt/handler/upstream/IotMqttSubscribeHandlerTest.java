package cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.handler.upstream;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager.ConnectionInfo;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.util.IotWorkerTaskQueue;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.vertx.core.Context;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.mqtt.MqttEndpoint;
import io.vertx.mqtt.MqttTopicSubscription;
import io.vertx.mqtt.messages.MqttSubscribeMessage;
import io.vertx.mqtt.messages.MqttUnsubscribeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link IotMqttSubscribeHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotMqttSubscribeHandlerTest extends BaseMockitoUnitTest {

    private static final long TIMEOUT_MILLIS = 5000;
    private static final String BROADCAST_TOPIC = "/broadcast/100/alarm";
    private static final String OTHER_BROADCAST_TOPIC = "/broadcast/200/alarm";
    private static final String SYS_TOPIC = "/sys/pk/dn/thing/message/forward";

    @Mock
    private IotDeviceService deviceService;
    @Mock
    private MqttEndpoint endpoint;

    private final IotMqttConnectionManager connectionManager = new IotMqttConnectionManager();
    private IotMqttSubscribeHandler subscribeHandler;
    private Vertx vertx;
    private Context context;
    private IotWorkerTaskQueue queue;

    @BeforeEach
    public void setUp() {
        subscribeHandler = new IotMqttSubscribeHandler(connectionManager, deviceService);
        lenient().when(endpoint.clientIdentifier()).thenReturn("client-1");
        lenient().when(endpoint.isConnected()).thenReturn(true);
        connectionManager.registerConnection(endpoint, new ConnectionInfo().setDeviceId(1L).setTenantId(1L)
                .setProductKey("pk").setDeviceName("dn").setRemoteAddress("127.0.0.1:1883"));
        vertx = Vertx.vertx();
        context = vertx.getOrCreateContext();
        queue = new IotWorkerTaskQueue(context);
    }

    @AfterEach
    public void tearDown() throws Exception {
        vertx.close().toCompletionStage().toCompletableFuture().get(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Test
    public void testHandleSubscribe_sysTopic() {
        // 准备参数：自己的主题、其它设备的主题、通配符
        MqttSubscribeMessage message = mockSubscribeMessage(1, SYS_TOPIC, "/sys/pk/other/#", "#");

        // 调用
        subscribeHandler.handleSubscribe(endpoint, queue, message);
        // 断言：只允许自己的主题；不查询产品
        verify(endpoint).subscribeAcknowledge(1, Arrays.asList(MqttQoS.AT_LEAST_ONCE, MqttQoS.FAILURE, MqttQoS.FAILURE));
        verifyNoInteractions(deviceService);
    }

    @Test
    public void testHandleSubscribe_broadcastTopic() {
        // 准备参数：同一个租户的 Topic、其它租户的 Topic、自己的主题
        MqttSubscribeMessage message = mockSubscribeMessage(1, BROADCAST_TOPIC, OTHER_BROADCAST_TOPIC, SYS_TOPIC);
        // mock 方法
        when(deviceService.isBroadcastTopicSubscribeAllowed(BROADCAST_TOPIC, "pk", "dn")).thenReturn(true);
        when(deviceService.isBroadcastTopicSubscribeAllowed(OTHER_BROADCAST_TOPIC, "pk", "dn")).thenReturn(false);
        mockPublish();

        // 调用
        context.runOnContext(v -> subscribeHandler.handleSubscribe(endpoint, queue, message));
        // 断言：按顺序返回每个主题的结果
        verify(endpoint, timeout(TIMEOUT_MILLIS)).subscribeAcknowledge(1,
                Arrays.asList(MqttQoS.AT_LEAST_ONCE, MqttQoS.FAILURE, MqttQoS.AT_LEAST_ONCE));
        // 断言：只有允许的 Topic 可以收到消息
        connectionManager.sendToTopicSubscribers(OTHER_BROADCAST_TOPIC, 1L, new byte[0]);
        verifyPublished(0);
        connectionManager.sendToTopicSubscribers(BROADCAST_TOPIC, 1L, new byte[0]);
        verifyPublished(1);
    }

    @Test
    public void testHandleSubscribe_disconnected() throws Exception {
        // 准备参数
        MqttSubscribeMessage message = mock(MqttSubscribeMessage.class);
        List<MqttTopicSubscription> subscriptions = mockSubscriptions(BROADCAST_TOPIC);
        when(message.topicSubscriptions()).thenReturn(subscriptions);
        // mock 方法：校验期间连接断开
        when(deviceService.isBroadcastTopicSubscribeAllowed(BROADCAST_TOPIC, "pk", "dn")).thenAnswer(invocation -> {
            connectionManager.unregisterConnection(endpoint);
            when(endpoint.isConnected()).thenReturn(false);
            return true;
        });

        // 调用
        context.runOnContext(v -> subscribeHandler.handleSubscribe(endpoint, queue, message));
        verify(deviceService, timeout(TIMEOUT_MILLIS)).isBroadcastTopicSubscribeAllowed(BROADCAST_TOPIC, "pk", "dn");
        awaitQueue();
        // 断言：不确认
        verify(endpoint, never()).subscribeAcknowledge(anyInt(), any());
    }

    @Test
    public void testHandleUnsubscribe_afterPendingSubscribe() {
        // 准备参数
        MqttSubscribeMessage subscribeMessage = mockSubscribeMessage(1, BROADCAST_TOPIC);
        MqttUnsubscribeMessage unsubscribeMessage = mockUnsubscribeMessage(2, BROADCAST_TOPIC);
        // mock 方法：校验耗时较长，期间收到取消订阅
        when(deviceService.isBroadcastTopicSubscribeAllowed(BROADCAST_TOPIC, "pk", "dn")).thenAnswer(invocation -> {
            Thread.sleep(200);
            return true;
        });

        // 调用
        context.runOnContext(v -> {
            subscribeHandler.handleSubscribe(endpoint, queue, subscribeMessage);
            subscribeHandler.handleUnsubscribe(endpoint, queue, unsubscribeMessage);
        });
        // 断言：先确认订阅，再确认取消订阅
        verify(endpoint, timeout(TIMEOUT_MILLIS)).unsubscribeAcknowledge(2);
        InOrder inOrder = inOrder(endpoint);
        inOrder.verify(endpoint).subscribeAcknowledge(1, Collections.singletonList(MqttQoS.AT_LEAST_ONCE));
        inOrder.verify(endpoint).unsubscribeAcknowledge(2);
        // 断言：不再收到消息
        connectionManager.sendToTopicSubscribers(BROADCAST_TOPIC, 1L, new byte[0]);
        verifyPublished(0);
    }

    @Test
    public void testHandleUnsubscribe_sysTopic() {
        // 准备参数
        MqttUnsubscribeMessage message = mockUnsubscribeMessage(1, SYS_TOPIC);

        // 调用
        subscribeHandler.handleUnsubscribe(endpoint, queue, message);
        // 断言：直接确认
        verify(endpoint).unsubscribeAcknowledge(1);
    }

    @Test
    public void testHandleSubscribe_forwardSubscription() {
        // 准备参数：前三个能收到转发的消息；后三个是其它主题、其它设备的主题
        MqttSubscribeMessage message = mockSubscribeMessage(1, SYS_TOPIC, "/sys/pk/dn/#", "/sys/pk/dn/thing/+/forward",
                "/sys/pk/dn/thing/property/set", "/sys/pk/other/thing/message/forward", "/sys/#");

        // 调用
        subscribeHandler.handleSubscribe(endpoint, queue, message);
        // 断言
        assertEquals(asSet(SYS_TOPIC, "/sys/pk/dn/#", "/sys/pk/dn/thing/+/forward"), getForwardTopics());
    }

    @Test
    public void testHandleUnsubscribe_forwardSubscription() {
        // mock 方法：已订阅两个主题
        subscribeHandler.handleSubscribe(endpoint, queue, mockSubscribeMessage(1, SYS_TOPIC, "/sys/pk/dn/#"));

        // 调用，并断言：取消其中一个，另一个仍然有效
        subscribeHandler.handleUnsubscribe(endpoint, queue, mockUnsubscribeMessage(2, SYS_TOPIC));
        assertEquals(asSet("/sys/pk/dn/#"), getForwardTopics());

        // 调用，并断言：全部取消
        subscribeHandler.handleUnsubscribe(endpoint, queue, mockUnsubscribeMessage(3, "/sys/pk/dn/#"));
        assertTrue(getForwardTopics().isEmpty());
    }

    @Test
    public void testHandleUnsubscribe_forwardAfterPendingSubscribe() {
        // 准备参数：和公共 Topic 一起订阅，确认订阅需要等待校验
        MqttSubscribeMessage subscribeMessage = mockSubscribeMessage(1, BROADCAST_TOPIC, SYS_TOPIC);
        MqttUnsubscribeMessage unsubscribeMessage = mockUnsubscribeMessage(2, SYS_TOPIC);
        // mock 方法：校验耗时较长，期间收到取消订阅
        when(deviceService.isBroadcastTopicSubscribeAllowed(BROADCAST_TOPIC, "pk", "dn")).thenAnswer(invocation -> {
            Thread.sleep(200);
            return true;
        });

        // 调用
        context.runOnContext(v -> {
            subscribeHandler.handleSubscribe(endpoint, queue, subscribeMessage);
            subscribeHandler.handleUnsubscribe(endpoint, queue, unsubscribeMessage);
        });
        verify(endpoint, timeout(TIMEOUT_MILLIS)).subscribeAcknowledge(1,
                Arrays.asList(MqttQoS.AT_LEAST_ONCE, MqttQoS.AT_LEAST_ONCE));
        // 断言：订阅确认后，不会恢复已取消的订阅
        assertTrue(getForwardTopics().isEmpty());
    }

    private Set<String> getForwardTopics() {
        return connectionManager.getConnectionInfo(endpoint).getForwardSubscriptions().keySet();
    }

    /**
     * 等待队列中已有的任务处理完成
     */
    private void awaitQueue() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        context.runOnContext(v -> queue.submit(() -> null).onComplete(ar -> latch.countDown()));
        assertTrue(latch.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
    }

    private void mockPublish() {
        when(endpoint.publish(anyString(), any(Buffer.class), any(), anyBoolean(), anyBoolean()))
                .thenReturn(Future.succeededFuture(1));
    }

    private void verifyPublished(int times) {
        verify(endpoint, times(times)).publish(anyString(), any(Buffer.class), any(), anyBoolean(), anyBoolean());
    }

    private static MqttSubscribeMessage mockSubscribeMessage(int messageId, String... topics) {
        List<MqttTopicSubscription> subscriptions = mockSubscriptions(topics);
        MqttSubscribeMessage message = mock(MqttSubscribeMessage.class);
        when(message.messageId()).thenReturn(messageId);
        when(message.topicSubscriptions()).thenReturn(subscriptions);
        return message;
    }

    private static List<MqttTopicSubscription> mockSubscriptions(String... topics) {
        List<MqttTopicSubscription> subscriptions = new ArrayList<>();
        for (String topic : topics) {
            MqttTopicSubscription subscription = mock(MqttTopicSubscription.class);
            when(subscription.topicName()).thenReturn(topic);
            lenient().when(subscription.qualityOfService()).thenReturn(MqttQoS.AT_LEAST_ONCE);
            subscriptions.add(subscription);
        }
        return subscriptions;
    }

    private static MqttUnsubscribeMessage mockUnsubscribeMessage(int messageId, String topic) {
        MqttUnsubscribeMessage message = mock(MqttUnsubscribeMessage.class);
        when(message.messageId()).thenReturn(messageId);
        when(message.topics()).thenReturn(Collections.singletonList(topic));
        return message;
    }

}
