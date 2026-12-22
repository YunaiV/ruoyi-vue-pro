package cn.iocoder.yudao.module.iot.core.messagebus.core.redis;

import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.messagebus.core.TestMessage;
import cn.iocoder.yudao.module.iot.core.messagebus.core.TestMessageSubscriber;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.data.redis.stream.Subscription;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link IotRedisMessageBus} 的单元测试：Redis 为 mock，不连接 Redis
 *
 * @author 芋道源码
 */
public class IotRedisMessageBusTest extends BaseMockitoUnitTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private StreamOperations<String, Object, Object> streamOperations;
    @Mock
    private StreamMessageListenerContainer<String, ObjectRecord<String, String>> container;
    @Mock
    private Subscription subscription;

    private final TestMessageSubscriber subscriber = new TestMessageSubscriber();
    private IotRedisMessageBus messageBus;

    @BeforeEach
    public void setUp() {
        Properties info = new Properties();
        info.setProperty("redis_version", "7.0.0");
        when(redisTemplate.execute(any(RedisCallback.class))).thenReturn(info);
        when(redisTemplate.getRequiredConnectionFactory()).thenReturn(mock(RedisConnectionFactory.class));
        doReturn(streamOperations).when(redisTemplate).opsForStream();
        messageBus = new IotRedisMessageBus(redisTemplate);
        // 替换为 mock 的容器，不启动拉取线程
        ReflectUtil.setFieldValue(messageBus, "redisStreamMessageListenerContainer", container);
        when(container.register(any(), any())).thenReturn(subscription);
    }

    @Test
    public void testRegister_onMessage() {
        // 准备参数
        StreamListener<String, ObjectRecord<String, String>> listener = register();
        ObjectRecord<String, String> record = buildRecord();

        // 调用
        listener.onMessage(record);
        // 断言：消费消息，并 ack
        assertEquals(1, subscriber.getMessages().size());
        verify(streamOperations).acknowledge(eq(subscriber.getGroup()), eq(record));
    }

    @Test
    public void testUnregister() {
        // 准备参数
        StreamListener<String, ObjectRecord<String, String>> listener = register();
        ObjectRecord<String, String> record = buildRecord();

        // 调用
        messageBus.unregister(subscriber);
        messageBus.unregister(subscriber); // 重复取消，忽略
        // 断言：取消订阅
        verify(container).remove(subscription);
        assertTrue(messageBus.getSubscribers().isEmpty());

        // 调用：取消注册前已开始的拉取，返回了消息
        listener.onMessage(record);
        // 断言：不消费、不 ack，等待重新投递
        assertTrue(subscriber.getMessages().isEmpty());
        verify(streamOperations, never()).acknowledge(any(), eq(record));
    }

    /**
     * 注册订阅者，返回传给容器的监听器
     */
    @SuppressWarnings("unchecked")
    private StreamListener<String, ObjectRecord<String, String>> register() {
        messageBus.register(subscriber);
        ArgumentCaptor<StreamListener<String, ObjectRecord<String, String>>> captor = ArgumentCaptor.forClass(StreamListener.class);
        verify(container).register(any(), captor.capture());
        return captor.getValue();
    }

    private ObjectRecord<String, String> buildRecord() {
        return StreamRecords.newRecord().ofObject(JsonUtils.toJsonString(new TestMessage()))
                .withStreamKey(subscriber.getTopic());
    }

}
