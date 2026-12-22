package cn.iocoder.yudao.module.iot.gateway.protocol.websocket.handler.downstream;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.gateway.protocol.websocket.manager.IotWebSocketConnectionManager;
import cn.iocoder.yudao.module.iot.gateway.serialize.IotMessageSerializer;
import io.vertx.core.http.ServerWebSocket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link IotWebSocketDownstreamHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotWebSocketDownstreamHandlerTest extends BaseMockitoUnitTest {

    private static final Long DEVICE_ID = 1024L;
    private static final String CONTENT = "{\"method\":\"thing.message.forward\"}";

    @Mock
    private IotMessageSerializer serializer;
    @Mock
    private ServerWebSocket socket;

    private IotWebSocketConnectionManager connectionManager;
    private IotWebSocketDownstreamHandler downstreamHandler;

    @BeforeEach
    public void setUp() {
        connectionManager = new IotWebSocketConnectionManager();
        downstreamHandler = new IotWebSocketDownstreamHandler(serializer, connectionManager);
    }

    @Test
    public void testHandle_messageForward() {
        // mock 方法
        registerConnection();
        IotDeviceMessage message = buildMessage(IotDeviceMessageMethodEnum.MESSAGE_FORWARD);
        when(serializer.serialize(message)).thenReturn(StrUtil.utf8Bytes(CONTENT));

        // 调用
        downstreamHandler.handle(message);
        // 断言
        verify(socket).writeTextMessage(CONTENT);
    }

    @Test
    public void testHandle_messageForward_writeQueueFull() {
        // mock 方法：发送缓冲已满
        registerConnection();
        when(socket.writeQueueFull()).thenReturn(true);

        // 调用
        downstreamHandler.handle(buildMessage(IotDeviceMessageMethodEnum.MESSAGE_FORWARD));
        // 断言：丢弃，不序列化也不写出
        verifyNoInteractions(serializer);
        verify(socket, never()).writeTextMessage(anyString());
    }

    @Test
    public void testHandle_propertySet() {
        // mock 方法
        registerConnection();
        IotDeviceMessage message = buildMessage(IotDeviceMessageMethodEnum.PROPERTY_SET);
        when(serializer.serialize(message)).thenReturn(StrUtil.utf8Bytes(CONTENT));

        // 调用
        downstreamHandler.handle(message);
        // 断言：不检查发送缓冲
        verify(socket).writeTextMessage(CONTENT);
        verify(socket, never()).writeQueueFull();
    }

    @Test
    public void testHandle_offline() {
        // 调用：设备未连接
        downstreamHandler.handle(buildMessage(IotDeviceMessageMethodEnum.MESSAGE_FORWARD));
        // 断言：不序列化也不写出
        verifyNoInteractions(serializer, socket);
    }

    private void registerConnection() {
        connectionManager.registerConnection(socket, DEVICE_ID, new IotWebSocketConnectionManager.ConnectionInfo()
                .setDeviceId(DEVICE_ID).setProductKey("pk").setDeviceName("dn"));
    }

    private static IotDeviceMessage buildMessage(IotDeviceMessageMethodEnum method) {
        return new IotDeviceMessage().setId("m1").setDeviceId(DEVICE_ID).setMethod(method.getMethod());
    }

}
