package cn.iocoder.yudao.module.iot.gateway.protocol.udp.handler.downstream;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.gateway.protocol.udp.IotUdpProtocol;
import cn.iocoder.yudao.module.iot.gateway.protocol.udp.manager.IotUdpSessionManager;
import cn.iocoder.yudao.module.iot.gateway.serialize.IotMessageSerializer;
import io.vertx.core.Promise;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.datagram.DatagramSocket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IotUdpDownstreamHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotUdpDownstreamHandlerTest extends BaseMockitoUnitTest {

    private static final Long DEVICE_ID = 1024L;
    private static final byte[] BYTES = new byte[]{0x01, 0x02, 0x03};
    private static final InetSocketAddress ADDRESS = new InetSocketAddress("127.0.0.1", 18093);

    @Mock
    private IotUdpProtocol protocol;
    @Mock
    private IotMessageSerializer serializer;
    @Mock
    private DatagramSocket socket;

    private IotUdpSessionManager sessionManager;
    private IotUdpDownstreamHandler downstreamHandler;

    @BeforeEach
    public void setUp() {
        sessionManager = new IotUdpSessionManager(10, 60000L);
        downstreamHandler = new IotUdpDownstreamHandler(protocol, sessionManager, serializer);
    }

    @Test
    public void testHandle_messageForward() {
        // mock 方法：会话存在，send 一直未完成
        sessionManager.registerSession(DEVICE_ID, new IotUdpSessionManager.SessionInfo()
                .setDeviceId(DEVICE_ID).setProductKey("pk").setDeviceName("dn").setAddress(ADDRESS));
        IotDeviceMessage message = buildMessage();
        when(protocol.getUdpSocket()).thenReturn(socket);
        when(serializer.serialize(message)).thenReturn(BYTES);
        when(socket.send(any(Buffer.class), anyInt(), anyString())).thenReturn(Promise.<Void>promise().future());

        // 调用：不等待发送结果
        downstreamHandler.handle(message);
        // 断言：发送到会话地址
        ArgumentCaptor<Buffer> dataCaptor = ArgumentCaptor.forClass(Buffer.class);
        verify(socket).send(dataCaptor.capture(), eq(ADDRESS.getPort()), eq(ADDRESS.getHostString()));
        assertArrayEquals(BYTES, dataCaptor.getValue().getBytes());
    }

    @Test
    public void testHandle_sessionNotExists() {
        // 调用：会话不存在（或已过期）
        downstreamHandler.handle(buildMessage());
        // 断言：不序列化也不发送
        verifyNoInteractions(serializer, socket);
    }

    private static IotDeviceMessage buildMessage() {
        return new IotDeviceMessage().setId("m1").setDeviceId(DEVICE_ID)
                .setMethod(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod());
    }

}
