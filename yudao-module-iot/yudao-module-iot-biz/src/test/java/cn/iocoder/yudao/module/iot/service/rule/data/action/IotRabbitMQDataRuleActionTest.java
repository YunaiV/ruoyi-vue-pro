package cn.iocoder.yudao.module.iot.service.rule.data.action;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkRabbitMQConfig;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedConstruction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/**
 * {@link IotRabbitMQDataRuleAction} 的单元测试类：mock RabbitMQ 客户端，不连接 RabbitMQ
 *
 * @author 芋道源码
 */
public class IotRabbitMQDataRuleActionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private IotRabbitMQDataRuleAction rabbitMQDataRuleAction;

    @Mock
    private Channel channel;
    @Mock
    private Connection connection;

    @Test
    public void testExecute() throws Exception {
        // 准备参数
        IotDataSinkRabbitMQConfig config = buildConfig();
        IotDeviceMessage message = new IotDeviceMessage();
        message.setId("message-1");
        // mock 方法
        when(connection.createChannel()).thenReturn(channel);

        try (MockedConstruction<ConnectionFactory> factories = mockConstruction(ConnectionFactory.class,
                (factory, context) -> when(factory.newConnection()).thenReturn(connection))) {
            // 调用：相同配置发送两次
            rabbitMQDataRuleAction.execute(message, config);
            rabbitMQDataRuleAction.execute(message, config);
            // 断言：只创建一次连接，使用配置的连接信息
            assertEquals(1, factories.constructed().size());
            ConnectionFactory factory = factories.constructed().get(0);
            verify(factory).setHost("127.0.0.1");
            verify(factory).setPort(5672);
            verify(factory).setVirtualHost("/iot");
            verify(factory).setUsername("user");
            verify(factory).setPassword("password");
            verify(factory).newConnection();
        }
        // 断言：声明交换机、队列、绑定关系，并发送消息
        verify(channel, times(2)).exchangeDeclare("exchange", "direct", true);
        verify(channel, times(2)).queueDeclare("queue", true, false, false, null);
        verify(channel, times(2)).queueBind("queue", "exchange", "routing-key");
        verify(channel, times(2)).basicPublish("exchange", "routing-key", null, JsonUtils.toJsonByte(message));
    }

    @Test
    public void testCloseProducer() throws Exception {
        // mock 方法
        when(channel.isOpen()).thenReturn(true);
        when(channel.getConnection()).thenReturn(connection);
        when(connection.isOpen()).thenReturn(true);

        // 调用
        rabbitMQDataRuleAction.closeProducer(channel);
        // 断言：信道、连接都关闭
        verify(channel).close();
        verify(connection).close();
    }

    private static IotDataSinkRabbitMQConfig buildConfig() {
        IotDataSinkRabbitMQConfig config = new IotDataSinkRabbitMQConfig();
        config.setHost("127.0.0.1");
        config.setPort(5672);
        config.setVirtualHost("/iot");
        config.setUsername("user");
        config.setPassword("password");
        config.setExchange("exchange");
        config.setRoutingKey("routing-key");
        config.setQueue("queue");
        return config;
    }

}
