package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionStreamEventEnum;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * AI 会话事件：跟随会话的连接（{@link AiSessionStreamRuntime#openFollow}）在回复结束后不关闭，由这里送达会话的事件
 *
 * 1. 触发：会话有新的回复（例如自动续轮）、子 Agent 结束时，触发连接复查，由连接自己转发新的回复、判断是否结束
 * 2. 子 Agent 结束：先向连接下发 subagent_done 事件（子会话、终态、Token），再触发复查
 * 3. 跨节点：经 Redis 发布订阅广播，每个节点只送达本节点登记的连接，多实例部署时任一节点发布都能送达
 * 4. 不持久：不另存事件，断线重连时由前端回读消息列表、连接按数据库复查补上；发布失败时同样等下一次事件或重连
 * 5. 不占线程：等待期间连接只登记在本节点的表里；由发送线程统一下发子 Agent 事件与心跳，发送失败即移除
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiSessionEventManager implements SmartLifecycle {

    /**
     * 心跳间隔，单位：毫秒：防止网关、浏览器因长时间无数据断开，也用于清理已断开的连接
     */
    private static final long HEARTBEAT_INTERVAL_MILLIS = 15000;
    /**
     * 发送线程的名称
     */
    private static final String SEND_THREAD_NAME = "ai1-session-event";

    @Resource
    private RedissonClient redissonClient;

    /**
     * 本节点跟随会话的连接，key 为会话编号；value 的 key 为连接，value 为连接的复查
     */
    private final Map<Long, Map<SseEmitter, Runnable>> subscribers = new ConcurrentHashMap<>();
    /**
     * 发送线程：下发子 Agent 事件、心跳，触发复查；不在 Redisson 订阅线程里写连接
     */
    private ScheduledExecutorService sender;
    /**
     * 事件的订阅编号
     */
    private Integer listenerId;
    /**
     * 是否已启动：{@link SmartLifecycle} 的运行状态
     */
    private volatile boolean running = false;

    @Override
    public void start() {
        // 1. 发送线程：定时心跳
        sender = Executors.newSingleThreadScheduledExecutor(ThreadUtil.newNamedThreadFactory(SEND_THREAD_NAME, true));
        sender.scheduleWithFixedDelay(this::sendHeartbeats, HEARTBEAT_INTERVAL_MILLIS, HEARTBEAT_INTERVAL_MILLIS,
                TimeUnit.MILLISECONDS);
        // 2. 订阅事件：交给发送线程处理，不在 Redisson 订阅线程里写连接
        listenerId = getTopic().addListener(String.class, (channel, message) -> sender.execute(() -> handle(message)));
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        // 1. 取消订阅、停止发送线程
        if (listenerId != null) {
            try {
                getTopic().removeListener(listenerId);
            } catch (Exception e) {
                log.warn("[stop][会话事件取消订阅失败]", e);
            }
        }
        if (sender != null) {
            sender.shutdownNow();
        }
        // 2. 关闭本节点的连接：前端重连到其他节点后回读
        subscribers.values().forEach(map -> map.keySet().forEach(SseEmitter::complete));
        subscribers.clear();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 登记跟随会话的连接：调用方已校验会话归属，并在连接结束、超时、出错时调用 {@link #removeSubscriber}
     *
     * @param sessionId 会话编号
     * @param emitter   SSE 连接
     * @param trigger   复查：会话有新的回复、子 Agent 结束时执行，须很快返回
     */
    public void addSubscriber(Long sessionId, SseEmitter emitter, Runnable trigger) {
        // 在同一会话的 compute 内加入：与移除最后一个连接（删除该会话的表项）互斥，不会加到已删除的表里
        subscribers.compute(sessionId, (key, map) -> {
            Map<SseEmitter, Runnable> result = map != null ? map : new ConcurrentHashMap<>();
            result.put(emitter, trigger);
            return result;
        });
    }

    /**
     * 移除跟随会话的连接
     *
     * @param sessionId 会话编号
     * @param emitter   SSE 连接
     */
    public void removeSubscriber(Long sessionId, SseEmitter emitter) {
        subscribers.computeIfPresent(sessionId, (key, map) -> {
            map.remove(emitter);
            return map.isEmpty() ? null : map;
        });
    }

    /**
     * 广播会话有新的回复（例如自动续轮）：须在变更提交之后调用；失败只记录日志
     *
     * @param sessionId 会话编号
     */
    public void publish(Long sessionId) {
        publish(sessionId, null);
    }

    /**
     * 广播子 Agent 结束：须在子会话的终态提交之后调用；失败只记录日志，前端在重连时回读
     *
     * @param rootSessionId 根会话编号：界面只跟随根会话，多层子 Agent 都送到根会话
     * @param subAgent      subagent_done 事件的 data
     */
    public void publishSubAgent(Long rootSessionId, Object subAgent) {
        publish(rootSessionId, JsonUtils.toJsonString(subAgent));
    }

    /**
     * 广播会话事件：失败只记录日志
     *
     * @param sessionId 会话编号
     * @param subAgent  subagent_done 事件的 data（JSON）；为空时只触发复查
     */
    private void publish(Long sessionId, String subAgent) {
        if (sessionId == null) {
            return;
        }
        try {
            getTopic().publish(JsonUtils.toJsonString(new Event(sessionId, subAgent)));
        } catch (Exception e) {
            log.warn("[publish][会话({}) 事件发布失败]", sessionId, e);
        }
    }

    /**
     * 处理收到的会话事件：送达本节点跟随该会话的连接，在发送线程中执行
     *
     * @param message 事件 JSON
     */
    private void handle(String message) {
        // 1. 解析事件，找到本节点跟随该会话的连接；没有时忽略
        Event event = JsonUtils.parseObject(message, Event.class);
        if (event == null || event.getSessionId() == null) {
            return;
        }
        Map<SseEmitter, Runnable> map = subscribers.get(event.getSessionId());
        if (map == null) {
            return;
        }
        // 2. 逐个连接：子 Agent 结束时先下发 subagent_done，再触发复查
        map.forEach((emitter, trigger) -> {
            if (StrUtil.isNotEmpty(event.getSubAgent())) {
                send(event.getSessionId(), emitter, AiSessionStreamEventEnum.SUBAGENT_DONE.getEvent(), event.getSubAgent());
            }
            try {
                trigger.run();
            } catch (Exception e) {
                log.warn("[handle][会话({}) 连接复查失败]", event.getSessionId(), e);
            }
        });
    }

    /**
     * 向本节点的所有连接下发心跳，在发送线程中定时执行
     */
    private void sendHeartbeats() {
        subscribers.forEach((sessionId, map) -> map.keySet().forEach(emitter ->
                send(sessionId, emitter, AiSessionStreamEventEnum.PING.getEvent(), "\"\"")));
    }

    /**
     * 向连接下发事件：发送失败时移除该连接
     *
     * @param sessionId 会话编号
     * @param emitter   SSE 连接
     * @param event     事件名
     * @param data      事件的 data（JSON）
     */
    private void send(Long sessionId, SseEmitter emitter, String event, String data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (Exception e) {
            // 客户端已断开、连接已结束：移除，由 Servlet 容器清理连接
            removeSubscriber(sessionId, emitter);
        }
    }

    /**
     * 获得会话事件的广播主题
     */
    private RTopic getTopic() {
        return redissonClient.getTopic(RedisKeyConstants.SESSION_EVENT_TOPIC, StringCodec.INSTANCE);
    }

    /**
     * 广播的事件
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    static class Event {

        /**
         * 会话编号
         */
        private Long sessionId;
        /**
         * 子 Agent 结束时为 subagent_done 事件的 data（JSON）；为空时只触发复查
         */
        private String subAgent;

    }

}
