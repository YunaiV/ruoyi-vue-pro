package cn.iocoder.yudao.module.iot.core.messagebus.core.local;

import cn.iocoder.yudao.module.iot.core.messagebus.config.IotMessageBusAutoConfiguration;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageBus;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageSubscriber;
import cn.iocoder.yudao.module.iot.core.messagebus.core.TestMessage;
import cn.iocoder.yudao.module.iot.core.messagebus.core.TestMessageSubscriber;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link IotLocalMessageBus} 集成测试
 *
 * @author 芋道源码
 */
@SpringBootTest(classes = LocalIotMessageBusIntegrationTest.class)
@Import(IotMessageBusAutoConfiguration.class)
@TestPropertySource(properties = {
    "yudao.iot.message-bus.type=local"
})
@Slf4j
public class LocalIotMessageBusIntegrationTest {

    @Resource
    private IotMessageBus messageBus;

    /**
     * 1 topic 2 subscriber
     */
    @Test
    public void testSendMessageWithTwoSubscribers() throws InterruptedException {
        // 准备参数
        String topic = "test-topic";
        String testMessage = "Hello IoT Message Bus!";
        // 用于等待消息处理完成
        CountDownLatch latch = new CountDownLatch(2);
        // 用于记录接收到的消息
        AtomicInteger subscriber1Count = new AtomicInteger(0);
        AtomicInteger subscriber2Count = new AtomicInteger(0);

        // 创建第一个订阅者
        IotMessageSubscriber<String> subscriber1 = new IotMessageSubscriber<String>() {

            @Override
            public String getTopic() {
                return topic;
            }

            @Override
            public String getGroup() {
                return "group1";
            }

            @Override
            public void onMessage(String message) {
                log.info("[订阅者1] 收到消息 - Topic: {}, Message: {}", getTopic(), message);
                subscriber1Count.incrementAndGet();
                assertEquals(testMessage, message);
                latch.countDown();
            }

        };
        // 创建第二个订阅者
        IotMessageSubscriber<String> subscriber2 = new IotMessageSubscriber<String>() {

            @Override
            public String getTopic() {
                return topic;
            }

            @Override
            public String getGroup() {
                return "group2";
            }

            @Override
            public void onMessage(String message) {
                log.info("[订阅者2] 收到消息 - Topic: {}, Message: {}", getTopic(), message);
                subscriber2Count.incrementAndGet();
                assertEquals(testMessage, message);
                latch.countDown();
            }

        };
        // 注册订阅者
        messageBus.register(subscriber1);
        messageBus.register(subscriber2);

        // 调用：发送消息
        log.info("[testSendMessageWithTwoSubscribers][测试 发送消息 - Topic({}), Message({})]", topic, testMessage);
        messageBus.post(topic, testMessage);
        // 等待消息处理完成（最多等待 10 秒）
        boolean completed = latch.await(10, TimeUnit.SECONDS);
        // 断言
        assertTrue(completed, "消息处理超时");
        assertEquals(1, subscriber1Count.get(), "订阅者 1 应该收到 1 条消息");
        assertEquals(1, subscriber2Count.get(), "订阅者 2 应该收到 1 条消息");
        log.info("[testSendMessageWithTwoSubscribers][测试完成，订阅者 1 收到消息数({}) 订阅者 2 收到消息数({})]", subscriber1Count.get(), subscriber2Count.get());
    }

    /**
     * 取消注册后，由重新注册的订阅者消费
     */
    @Test
    public void testUnregister() {
        // 准备参数
        TestMessageSubscriber oldSubscriber = new TestMessageSubscriber();
        TestMessageSubscriber newSubscriber = new TestMessageSubscriber();
        messageBus.register(oldSubscriber);

        // 调用
        messageBus.unregister(oldSubscriber);
        messageBus.unregister(oldSubscriber); // 重复取消，忽略
        messageBus.register(newSubscriber);
        messageBus.post(newSubscriber.getTopic(), new TestMessage());
        // 断言
        assertEquals(0, oldSubscriber.getMessages().size());
        assertEquals(1, newSubscriber.getMessages().size());

        // 清理：避免影响使用同一个 Topic 的其它测试
        messageBus.unregister(newSubscriber);
    }

    /**
     * 2 topic 2 subscriber
     */
    @Test
    public void testMultipleTopics() throws InterruptedException {
        // 准备
        String topic1 = "device-status";
        String topic2 = "device-data";
        String message1 = "设备在线";
        String message2 = "温度:25°C";
        CountDownLatch latch = new CountDownLatch(2);

        // 创建订阅者 1 - 只订阅设备状态
        IotMessageSubscriber<String> statusSubscriber = new IotMessageSubscriber<String>() {

            @Override
            public String getTopic() {
                return topic1;
            }

            @Override
            public String getGroup() {
                return "status-group";
            }

            @Override
            public void onMessage(String message) {
                log.info("[状态订阅者] 收到消息 - Topic: {}, Message: {}", getTopic(), message);
                assertEquals(message1, message);
                latch.countDown();
            }

        };
        // 创建订阅者 2 - 只订阅设备数据
        IotMessageSubscriber<String> dataSubscriber = new IotMessageSubscriber<String>() {

            @Override
            public String getTopic() {
                return topic2;
            }

            @Override
            public String getGroup() {
                return "data-group";
            }

            @Override
            public void onMessage(String message) {
                log.info("[数据订阅者] 收到消息 - Topic: {}, Message: {}", getTopic(), message);
                assertEquals(message2, message);
                latch.countDown();
            }

        };
        // 注册订阅者到不同主题
        messageBus.register(statusSubscriber);
        messageBus.register(dataSubscriber);

        // 发送消息到不同主题
        messageBus.post(topic1, message1);
        messageBus.post(topic2, message2);
        // 等待消息处理完成
        boolean completed = latch.await(10, TimeUnit.SECONDS);
        assertTrue(completed, "消息处理超时");
        log.info("[testMultipleTopics][测试 多主题测试完成]");
    }

    /**
     * 1 topic 16 subscriber 并发注册
     */
    @Test
    public void testConcurrentRegister() throws Exception {
        // 准备参数
        String topic = "concurrent-register-topic";
        String testMessage = "concurrent";
        int threadCount = 16;
        List<AtomicInteger> receivedCounts = new ArrayList<>(threadCount);
        List<IotMessageSubscriber<String>> subscribers = new ArrayList<>(threadCount);
        for (int i = 0; i < threadCount; i++) {
            AtomicInteger receivedCount = new AtomicInteger(0);
            String group = "concurrent-group-" + i;
            receivedCounts.add(receivedCount);
            subscribers.add(new IotMessageSubscriber<String>() {

                @Override
                public String getTopic() {
                    return topic;
                }

                @Override
                public String getGroup() {
                    return group;
                }

                @Override
                public void onMessage(String message) {
                    assertEquals(testMessage, message);
                    receivedCount.incrementAndGet();
                }

            });
        }

        // 调用：16 个线程同时注册
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        try {
            CountDownLatch startLatch = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>(threadCount);
            for (IotMessageSubscriber<String> subscriber : subscribers) {
                futures.add(executor.submit(() -> {
                    startLatch.await();
                    messageBus.register(subscriber);
                    return null;
                }));
            }
            startLatch.countDown();
            // 注册时抛出的异常（例如 ConcurrentModificationException），会在 get 时抛出
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
        // 调用：注册完成后，发送一次消息（本地总线同步投递）
        messageBus.post(topic, testMessage);
        // 断言：每个订阅者都收到 1 条消息，没有因并发注册而丢失
        for (int i = 0; i < threadCount; i++) {
            assertEquals(1, receivedCounts.get(i).get(), "订阅者 " + i + " 应该收到 1 条消息");
        }
    }

}