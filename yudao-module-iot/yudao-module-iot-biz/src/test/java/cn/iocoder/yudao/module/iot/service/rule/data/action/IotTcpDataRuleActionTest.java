package cn.iocoder.yudao.module.iot.service.rule.data.action;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkTcpConfig;
import cn.iocoder.yudao.module.iot.service.rule.data.action.tcp.IotTcpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedConstruction;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link IotTcpDataRuleAction} 的单元测试
 *
 * @author HUIHUI
 */
class IotTcpDataRuleActionTest {

    private IotTcpDataRuleAction tcpDataRuleAction;

    @BeforeEach
    public void setUp() {
        tcpDataRuleAction = new IotTcpDataRuleAction();
    }

    @Test
    public void testGetType() {
        // 准备参数
        Integer expectedType = 2; // 数据接收类型枚举中 TCP 类型的值

        // 调用
        Integer actualType = tcpDataRuleAction.getType();
        // 断言：结果
        assertEquals(expectedType, actualType);
    }

    @Test
    public void testInitProducer_success() throws Exception {
        // 准备参数
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost("localhost");
        config.setPort(8080);
        config.setConnectTimeoutMs(3000);
        config.setReadTimeoutMs(6000);
        config.setSsl(true);
        config.setDataFormat("BINARY");
        // mock 方法（TCP 客户端替身，不建立真实连接）
        List<List<?>> arguments = new ArrayList<>();
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class,
                (mock, context) -> arguments.add(context.arguments()))) {
            // 调用
            IotTcpClient client = tcpDataRuleAction.initProducer(config);
            // 断言：按配置创建客户端并连接
            assertEquals(1, construction.constructed().size());
            assertSame(construction.constructed().get(0), client);
            assertEquals(Arrays.asList("localhost", 8080, 3000, 6000, true, "BINARY"), arguments.get(0));
            verify(client, times(1)).connect();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    public void testInitProducer_invalidHost(String host) {
        // 准备参数
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost(host);
        config.setPort(8080);
        // mock 方法（TCP 客户端替身，不建立真实连接）
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class)) {
            // 调用，并断言异常
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> tcpDataRuleAction.initProducer(config));
            // 断言：校验失败时不创建客户端
            assertEquals("TCP 服务器地址不能为空", exception.getMessage());
            assertTrue(construction.constructed().isEmpty());
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1, 65536})
    public void testInitProducer_invalidPort(Integer port) {
        // 准备参数
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost("localhost");
        config.setPort(port);
        // mock 方法（TCP 客户端替身，不建立真实连接）
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class)) {
            // 调用，并断言异常
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> tcpDataRuleAction.initProducer(config));
            // 断言：校验失败时不创建客户端
            assertEquals("TCP 服务器端口无效", exception.getMessage());
            assertTrue(construction.constructed().isEmpty());
        }
    }

    @Test
    public void testInitProducer_connectFail() {
        // 准备参数
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost("localhost");
        config.setPort(8080);
        // mock 方法（TCP 客户端替身，连接失败）
        IOException exception = new IOException("连接失败");
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class,
                (mock, context) -> doThrow(exception).when(mock).connect())) {
            // 调用，并断言异常
            assertSame(exception, assertThrows(IOException.class, () -> tcpDataRuleAction.initProducer(config)));
        }
    }

    @Test
    public void testCloseProducer() throws Exception {
        // 准备参数
        IotTcpClient client = mock(IotTcpClient.class);

        // 调用
        tcpDataRuleAction.closeProducer(client);
        // 断言：结果
        verify(client, times(1)).close();
    }

    @Test
    public void testCloseProducer_null() {
        // 调用，并断言：不抛异常
        assertDoesNotThrow(() -> tcpDataRuleAction.closeProducer(null));
    }

    @Test
    public void testExecute_connected() throws Exception {
        // 准备参数
        IotDeviceMessage message = IotDeviceMessage.requestOf("thing.property.report",
                "{\"temperature\": 25.5, \"humidity\": 60}");
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost("localhost");
        config.setPort(8080);
        // mock 方法（TCP 客户端替身，连接保持中）
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class,
                (mock, context) -> when(mock.isConnected()).thenReturn(true))) {
            // 调用：同一配置连续发送两次
            tcpDataRuleAction.execute(message, config);
            tcpDataRuleAction.execute(message, config);
            // 断言：复用同一客户端，只在创建时连接一次
            assertEquals(1, construction.constructed().size());
            IotTcpClient client = construction.constructed().get(0);
            verify(client, times(1)).connect();
            verify(client, times(2)).sendMessage(message);
        }
    }

    @Test
    public void testExecute_reconnect() throws Exception {
        // 准备参数
        IotDeviceMessage message = IotDeviceMessage.requestOf("thing.property.report",
                "{\"temperature\": 25.5, \"humidity\": 60}");
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost("localhost");
        config.setPort(8080);
        // mock 方法（TCP 客户端替身，连接已断开）
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class,
                (mock, context) -> when(mock.isConnected()).thenReturn(false))) {
            // 调用
            tcpDataRuleAction.execute(message, config);
            // 断言：创建时连接一次，发送前重连一次
            assertEquals(1, construction.constructed().size());
            IotTcpClient client = construction.constructed().get(0);
            verify(client, times(2)).connect();
            verify(client, times(1)).sendMessage(message);
        }
    }

    @Test
    public void testExecute_sendFail() {
        // 准备参数
        IotDeviceMessage message = IotDeviceMessage.requestOf("thing.property.report",
                "{\"temperature\": 25.5, \"humidity\": 60}");
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();
        config.setHost("localhost");
        config.setPort(8080);
        // mock 方法（TCP 客户端替身，发送失败）
        IOException exception = new IOException("发送失败");
        try (MockedConstruction<IotTcpClient> construction = mockConstruction(IotTcpClient.class,
                (mock, context) -> {
                    when(mock.isConnected()).thenReturn(true);
                    doThrow(exception).when(mock).sendMessage(message);
                })) {
            // 调用，并断言异常
            assertSame(exception, assertThrows(IOException.class, () -> tcpDataRuleAction.execute(message, config)));
        }
    }

    @Test
    public void testConfig_defaultValues() {
        // 准备参数
        IotDataSinkTcpConfig config = new IotDataSinkTcpConfig();

        // 调用，并断言：默认值
        assertEquals("JSON", config.getDataFormat());
        assertEquals(5000, config.getConnectTimeoutMs());
        assertEquals(10000, config.getReadTimeoutMs());
        assertEquals(false, config.getSsl());
        assertEquals(30000L, config.getHeartbeatIntervalMs());
        assertEquals(5000L, config.getReconnectIntervalMs());
        assertEquals(3, config.getMaxReconnectAttempts());
    }

    @Test
    public void testMessageSerialization() {
        // 准备参数
        IotDeviceMessage message = IotDeviceMessage.builder()
                .deviceId(123L)
                .method("thing.property.report")
                .params(MapUtil.of("temperature", 25.5))
                .build();

        // 调用
        String json = JsonUtils.toJsonString(message);
        // 断言：结果
        assertNotNull(json);
        assertTrue(json.contains("\"deviceId\":123"));
        assertTrue(json.contains("\"method\":\"thing.property.report\""));
        assertTrue(json.contains("\"temperature\":25.5"));
    }

}
