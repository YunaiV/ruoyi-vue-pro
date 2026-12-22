package cn.iocoder.yudao.module.iot.gateway.protocol.emqx.handler.downstream;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.TypeUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageBus;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.gateway.protocol.emqx.IotEmqxProtocol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link IotEmqxTopicForwardSubscriber} 的单元测试
 *
 * @author 芋道源码
 */
public class IotEmqxTopicForwardSubscriberTest extends BaseMockitoUnitTest {

    private static final String TOPIC = "/broadcast/1024/alarm";

    @Mock
    private IotEmqxProtocol protocol;
    @Mock
    private IotMessageBus messageBus;

    private IotEmqxTopicForwardSubscriber subscriber;

    @BeforeEach
    public void setUp() {
        subscriber = new IotEmqxTopicForwardSubscriber(protocol, messageBus);
    }

    @Test
    public void testStart() {
        // mock 方法
        when(protocol.getId()).thenReturn("emqx-1");

        // 调用
        subscriber.start();
        // 断言：使用同一个协议配置的网关，共用消费组
        verify(messageBus).register(subscriber);
        assertEquals("iot_topic_forward", subscriber.getTopic());
        assertEquals("iot_topic_forward_emqx_emqx-1", subscriber.getGroup());
        // 断言：消息总线可以解析出消息类型
        assertEquals(IotDeviceMessage.class, TypeUtil.getTypeArgument(subscriber.getClass(), 0));
    }

    @Test
    public void testOnMessage_success() {
        // 准备参数：模拟消息总线传输，序列化后再反序列化
        IotDeviceMessage message = buildMessage(LocalDateTime.now());
        String json = JsonUtils.toJsonString(message);

        // 调用
        subscriber.onMessage(JsonUtils.parseObject(json, IotDeviceMessage.class));
        // 断言：按总线消息的 Topic 发布；发布的内容不带 Topic、租户，其它内容不变
        ArgumentCaptor<byte[]> payloadCaptor = ArgumentCaptor.forClass(byte[].class);
        verify(protocol).publishMessage(eq(TOPIC), payloadCaptor.capture());
        IotDeviceMessage payload = JsonUtils.parseObject(payloadCaptor.getValue(), IotDeviceMessage.class);
        assertEquals(message.getId(), payload.getId());
        assertEquals(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(), payload.getMethod());
        assertEquals(message.getParams(), payload.getParams());
        assertNull(payload.getTopic());
        assertNull(payload.getTenantId());
    }

    @Test
    public void testOnMessage_expired() {
        // 调用：2 分钟之前的消息
        subscriber.onMessage(buildMessage(LocalDateTime.now().minusMinutes(2)));
        // 断言：不发布
        verify(protocol, never()).publishMessage(any(), any());
    }

    @Test
    public void testOnMessage_publishFailed() {
        // mock 方法：发布失败
        doThrow(new IllegalStateException("boom")).when(protocol).publishMessage(any(), any());

        // 调用，并断言：不抛出异常，避免消息总线重试
        assertDoesNotThrow(() -> subscriber.onMessage(buildMessage(LocalDateTime.now())));
    }

    private static IotDeviceMessage buildMessage(LocalDateTime reportTime) {
        return IotDeviceMessage.requestOf(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(),
                MapUtil.of("temperature", 25)).setReportTime(reportTime).setTenantId(1L).setTopic(TOPIC);
    }

}
