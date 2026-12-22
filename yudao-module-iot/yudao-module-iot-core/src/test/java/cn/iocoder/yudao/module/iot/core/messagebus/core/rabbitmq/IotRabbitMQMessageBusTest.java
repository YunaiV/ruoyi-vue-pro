package cn.iocoder.yudao.module.iot.core.messagebus.core.rabbitmq;

import cn.iocoder.yudao.module.iot.core.messagebus.core.TestMessageSubscriber;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;

import java.time.Duration;

import static org.mockito.Mockito.*;

/**
 * {@link IotRabbitMQMessageBus} 注册、取消注册的单元测试：消费容器为 mock，不连接 RabbitMQ
 *
 * @author 芋道源码
 */
public class IotRabbitMQMessageBusTest {

    @Test
    public void testUnregister() {
        try (MockedConstruction<SimpleMessageListenerContainer> containers = mockConstruction(SimpleMessageListenerContainer.class)) {
            // 准备参数
            IotRabbitMQMessageBus messageBus = new IotRabbitMQMessageBus(new RabbitTemplate(mock(ConnectionFactory.class)),
                    mock(RabbitAdmin.class), Duration.ofSeconds(5));
            TestMessageSubscriber oldSubscriber = new TestMessageSubscriber();
            TestMessageSubscriber newSubscriber = new TestMessageSubscriber();
            messageBus.register(oldSubscriber);
            messageBus.register(newSubscriber);

            // 调用：取消旧的订阅者
            messageBus.unregister(oldSubscriber);
            messageBus.unregister(oldSubscriber); // 重复取消，忽略
            // 断言：只关闭该订阅者的消费容器
            verify(containers.constructed().get(0)).stop();
            verify(containers.constructed().get(0)).destroy();
            verify(containers.constructed().get(1), never()).stop();

            // 调用：取消新的订阅者
            messageBus.unregister(newSubscriber);
            // 断言：同组的新订阅者仍然是注册状态，可以取消
            verify(containers.constructed().get(1)).stop();
            verify(containers.constructed().get(1)).destroy();
        }
    }

}
