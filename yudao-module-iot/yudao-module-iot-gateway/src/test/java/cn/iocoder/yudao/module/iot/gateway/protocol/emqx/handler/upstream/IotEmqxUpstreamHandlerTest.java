package cn.iocoder.yudao.module.iot.gateway.protocol.emqx.handler.upstream;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.gateway.service.device.message.IotDeviceMessageService;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.mqtt.messages.MqttPublishMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.*;

/**
 * {@link IotEmqxUpstreamHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotEmqxUpstreamHandlerTest extends BaseMockitoUnitTest {

    private static final long TIMEOUT_MILLIS = 5000;

    @Mock
    private IotDeviceMessageService deviceMessageService;

    private MockedStatic<SpringUtil> springUtilMockedStatic;
    private IotEmqxUpstreamHandler upstreamHandler;
    private Vertx vertx;

    @BeforeEach
    public void setUp() {
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceMessageService.class)).thenReturn(deviceMessageService);
        upstreamHandler = new IotEmqxUpstreamHandler("server-1");
        vertx = Vertx.vertx();
    }

    @AfterEach
    public void tearDown() throws Exception {
        springUtilMockedStatic.close();
        vertx.close().toCompletionStage().toCompletableFuture().get(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Test
    public void testHandle_ignoreDownstreamLoop() {
        // 准备参数：网关自己发布的消息转发、透传下发；设备上报的属性
        MqttPublishMessage forwardMessage = mockPublishMessage("/sys/pk/dn/thing/message/forward", "forward");
        MqttPublishMessage rawPushMessage = mockPublishMessage("/sys/pk/dn/thing/raw/push", "raw");
        MqttPublishMessage postMessage = mockPublishMessage("/sys/pk/dn/thing/property/post", "post");

        // 调用
        vertx.getOrCreateContext().runOnContext(v -> {
            upstreamHandler.handle(forwardMessage);
            upstreamHandler.handle(rawPushMessage);
            upstreamHandler.handle(postMessage);
        });
        // 断言：标准消息按顺序处理，所以处理到属性上报时，前面的消息已经被忽略
        verify(deviceMessageService, timeout(TIMEOUT_MILLIS)).deserializeDeviceMessage("post".getBytes(), "pk", "dn");
        verifyNoMoreInteractions(deviceMessageService);
    }

    private static MqttPublishMessage mockPublishMessage(String topic, String payload) {
        MqttPublishMessage message = mock(MqttPublishMessage.class);
        when(message.topicName()).thenReturn(topic);
        when(message.payload()).thenReturn(Buffer.buffer(payload));
        return message;
    }

}
