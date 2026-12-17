package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.redisson.Redisson;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.MessageListener;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.redisson.config.NameMapper;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants.SESSION_EVENT_TOPIC;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionEventManager} 的单元测试：按会话下发子 Agent 结束并触发复查、只触发复查、心跳、断开后移除、并发登记、跨节点广播
 *
 * 跨节点用例默认禁用，使用 -Dai.integration.redis=true 启用；Key 使用本用例独立前缀，不会访问业务通知
 *
 * @author 芋道源码
 */
@Timeout(30)
public class AiSessionEventManagerTest extends BaseMockitoUnitTest {

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RTopic topic;

    @Test
    @SuppressWarnings("unchecked")
    public void testHandle_subAgentAndTrigger() throws IOException {
        when(redissonClient.getTopic(SESSION_EVENT_TOPIC, StringCodec.INSTANCE)).thenReturn(topic);
        when(topic.addListener(eq(String.class), any(MessageListener.class))).thenReturn(1);
        AiSessionEventManager manager = createManager(redissonClient);
        manager.start();
        ArgumentCaptor<MessageListener<String>> listener = ArgumentCaptor.forClass(MessageListener.class);
        verify(topic).addListener(eq(String.class), listener.capture());
        try {
            // mock 方法：两个会话各一条跟随连接
            SseEmitter first = mock(SseEmitter.class);
            SseEmitter second = mock(SseEmitter.class);
            Runnable firstTrigger = mock(Runnable.class);
            Runnable secondTrigger = mock(Runnable.class);
            manager.addSubscriber(1L, first, firstTrigger);
            manager.addSubscriber(2L, second, secondTrigger);
            // 断言：登记时不下发、不注册连接回调（由跟随连接自己注册）
            verify(first, never()).send(any(SseEmitter.SseEventBuilder.class));
            verify(first, never()).onCompletion(any());

            // 调用：会话 1 的子 Agent 结束（发布的内容经 Redis 原样送到各节点）
            manager.publishSubAgent(1L, ImmutableMap.of("sessionId", 11, "status", 20));
            ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
            verify(topic).publish(payload.capture());
            listener.getValue().onMessage(SESSION_EVENT_TOPIC, payload.getValue());
            // 断言：只送达会话 1：先下发 subagent_done（不带事件编号，不影响续传位置），再触发复查
            verify(firstTrigger, timeout(5000)).run();
            verify(first).send(argThat((SseEmitter.SseEventBuilder builder) -> {
                String text = toText(builder);
                return text.contains("event:subagent_done\n") && text.contains("\"sessionId\":11") && !text.contains("id:");
            }));
            verifyNoInteractions(second, secondTrigger);

            // 调用：会话 2 有新的回复（例如自动续轮）
            manager.publish(2L);
            // 断言：广播到主题
            verify(topic, times(2)).publish(payload.capture());

            // 调用：收到广播
            listener.getValue().onMessage(SESSION_EVENT_TOPIC, payload.getValue());
            // 断言：只触发复查，不下发事件
            verify(secondTrigger, timeout(5000)).run();
            verify(second, never()).send(any(SseEmitter.SseEventBuilder.class));

            // 调用：心跳
            ReflectionTestUtils.invokeMethod(manager, "sendHeartbeats");
            // 断言：每个连接都发送
            verify(first).send(event("ping"));
            verify(second).send(event("ping"));

            // 调用：会话 1 的连接移除后再有事件
            manager.removeSubscriber(1L, first);
            listener.getValue().onMessage(SESSION_EVENT_TOPIC, "{\"sessionId\":1}");
            listener.getValue().onMessage(SESSION_EVENT_TOPIC, "{\"sessionId\":2}");
            // 断言：发送线程按顺序处理，会话 2 触发时会话 1 的事件已处理完，已移除的不再送达
            verify(secondTrigger, timeout(5000).times(2)).run();
            verify(firstTrigger, times(1)).run();
        } finally {
            manager.stop();
        }
        verify(topic).removeListener(1);
    }

    @Test
    public void testSend_failedRemoved() throws IOException {
        AiSessionEventManager manager = createManager(redissonClient);
        SseEmitter emitter = mock(SseEmitter.class);
        Runnable trigger = mock(Runnable.class);
        // mock 方法：连接已结束（再发送抛出），或客户端已断开
        doThrow(new IllegalStateException("ResponseBodyEmitter has already completed")).when(emitter)
                .send(any(SseEmitter.SseEventBuilder.class));
        manager.addSubscriber(1L, emitter, trigger);

        // 调用：心跳发送失败
        ReflectionTestUtils.invokeMethod(manager, "sendHeartbeats");
        ReflectionTestUtils.invokeMethod(manager, "sendHeartbeats");
        ReflectionTestUtils.invokeMethod(manager, "handle", "{\"sessionId\":1}");
        // 断言：已移除，之后的心跳、事件都不再送达
        verify(emitter, times(1)).send(any(SseEmitter.SseEventBuilder.class));
        verifyNoInteractions(trigger);
    }

    @Test
    public void testHandle_triggerFailed() {
        AiSessionEventManager manager = createManager(redissonClient);
        Runnable failed = mock(Runnable.class);
        Runnable other = mock(Runnable.class);
        doThrow(new IllegalStateException("复查失败")).when(failed).run();
        manager.addSubscriber(1L, mock(SseEmitter.class), failed);
        manager.addSubscriber(1L, mock(SseEmitter.class), other);

        // 调用：一个连接的复查失败
        ReflectionTestUtils.invokeMethod(manager, "handle", "{\"sessionId\":1}");
        // 断言：只记录日志，同一会话的其他连接照常触发
        verify(other).run();
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testAddSubscriber_concurrentWithLastRemoved() throws Exception {
        // 会话的最后一个连接移除（删除表项）与新连接登记并发：新连接不会落到已删除的表里
        AiSessionEventManager manager = createManager(redissonClient);
        Map<Long, Map<SseEmitter, Runnable>> subscribers = (Map<Long, Map<SseEmitter, Runnable>>)
                ReflectionTestUtils.getField(manager, "subscribers");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Runnable trigger = () -> {
        };
        try {
            for (int i = 0; i < 500; i++) {
                SseEmitter old = new SseEmitter();
                SseEmitter latest = new SseEmitter();
                manager.addSubscriber(1L, old, trigger);
                CyclicBarrier barrier = new CyclicBarrier(2);
                Future<?> remove = executor.submit(() -> {
                    barrier.await();
                    manager.removeSubscriber(1L, old);
                    return null;
                });
                Future<?> add = executor.submit(() -> {
                    barrier.await();
                    manager.addSubscriber(1L, latest, trigger);
                    return null;
                });
                remove.get(5, TimeUnit.SECONDS);
                add.get(5, TimeUnit.SECONDS);
                assertTrue(subscribers.get(1L).containsKey(latest));
                assertFalse(subscribers.get(1L).containsKey(old));
                manager.removeSubscriber(1L, latest);
                assertNull(subscribers.get(1L));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testPublish() {
        AiSessionEventManager manager = createManager(redissonClient);
        // 会话编号为空：不发布
        manager.publish(null);
        verifyNoInteractions(redissonClient);

        // 发布失败：只记录日志，不影响已提交的业务
        when(redissonClient.getTopic(SESSION_EVENT_TOPIC, StringCodec.INSTANCE)).thenReturn(topic);
        when(topic.publish(anyString())).thenThrow(new IllegalStateException("Redis 不可用"));
        assertDoesNotThrow(() -> manager.publish(1L));
        assertDoesNotThrow(() -> manager.publishSubAgent(1L, ImmutableMap.of("sessionId", 11)));
    }

    @Test
    @EnabledIfSystemProperty(named = "ai.integration.redis", matches = "true")
    public void testPublish_crossNode() throws IOException {
        String keyPrefix = "ai1:session-event-test:" + UUID.randomUUID() + ":";
        RedissonClient firstClient = createClient(keyPrefix);
        RedissonClient secondClient = createClient(keyPrefix);
        AiSessionEventManager first = createManager(firstClient);
        AiSessionEventManager second = createManager(secondClient);
        first.start();
        second.start();
        try {
            // mock 方法：连接在节点 1
            SseEmitter emitter = mock(SseEmitter.class);
            SseEmitter other = mock(SseEmitter.class);
            Runnable trigger = mock(Runnable.class);
            Runnable otherTrigger = mock(Runnable.class);
            first.addSubscriber(1L, emitter, trigger);
            first.addSubscriber(2L, other, otherTrigger);

            // 调用：节点 2 发布（例如子 Agent 在节点 2 结束）
            second.publishSubAgent(1L, ImmutableMap.of("sessionId", 11));
            // 断言：经 Redis 送达节点 1 的连接；其他会话不收到
            verify(trigger, timeout(5000)).run();
            verify(emitter).send(event("subagent_done"));
            second.publish(2L);
            verify(otherTrigger, timeout(5000)).run();
            verify(other, never()).send(any(SseEmitter.SseEventBuilder.class));
            verify(trigger, times(1)).run();
        } finally {
            first.stop();
            second.stop();
            firstClient.shutdown();
            secondClient.shutdown();
        }
    }

    // ========== 工具方法 ==========

    private static AiSessionEventManager createManager(RedissonClient client) {
        AiSessionEventManager manager = new AiSessionEventManager();
        ReflectionTestUtils.setField(manager, "redissonClient", client);
        return manager;
    }

    private static String toText(SseEmitter.SseEventBuilder builder) {
        return builder.build().stream().map(data -> String.valueOf(data.getData())).collect(Collectors.joining());
    }

    private static SseEmitter.SseEventBuilder event(String name) {
        return argThat(builder -> builder != null && toText(builder).contains("event:" + name + "\n"));
    }

    private static RedissonClient createClient(String keyPrefix) {
        Config config = new Config();
        config.setNameMapper(new NameMapper() {
            @Override
            public String map(String name) {
                return name == null ? null : keyPrefix + name;
            }

            @Override
            public String unmap(String name) {
                return name != null && name.startsWith(keyPrefix) ? name.substring(keyPrefix.length()) : name;
            }
        });
        config.useSingleServer().setAddress(System.getProperty("ai.integration.redis.address", "redis://127.0.0.1:6379"));
        return Redisson.create(config);
    }

}
