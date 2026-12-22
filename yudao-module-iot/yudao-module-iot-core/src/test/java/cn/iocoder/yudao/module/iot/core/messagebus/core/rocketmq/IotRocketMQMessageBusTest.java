package cn.iocoder.yudao.module.iot.core.messagebus.core.rocketmq;

import cn.iocoder.yudao.module.iot.core.messagebus.core.TestMessageSubscriber;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import static org.mockito.Mockito.*;

/**
 * {@link IotRocketMQMessageBus} 注册、取消注册的单元测试：消费者为 mock，不连接 RocketMQ
 *
 * @author 芋道源码
 */
public class IotRocketMQMessageBusTest {

    @Test
    public void testUnregister() {
        try (MockedConstruction<DefaultMQPushConsumer> consumers = mockConstruction(DefaultMQPushConsumer.class)) {
            // 准备参数
            IotRocketMQMessageBus messageBus = new IotRocketMQMessageBus(new RocketMQProperties(), mock(RocketMQTemplate.class));
            TestMessageSubscriber oldSubscriber = new TestMessageSubscriber();
            TestMessageSubscriber newSubscriber = new TestMessageSubscriber();
            messageBus.register(oldSubscriber);
            messageBus.register(newSubscriber);

            // 调用
            messageBus.unregister(oldSubscriber);
            messageBus.unregister(oldSubscriber); // 重复取消，忽略
            // 断言：只关闭该订阅者的消费者
            verify(consumers.constructed().get(0)).shutdown();
            verify(consumers.constructed().get(1), never()).shutdown();
        }
    }

}
