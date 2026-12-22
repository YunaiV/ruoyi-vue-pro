package cn.iocoder.yudao.module.iot.core.messagebus.core.local;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageBus;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageSubscriber;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 本地的 {@link IotMessageBus} 实现类
 *
 * 注意：仅适用于单机场景！！！
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
@Slf4j
public class IotLocalMessageBus implements IotMessageBus {

    private final ApplicationContext applicationContext;

    /**
     * 订阅者映射表
     * Key: topic
     */
    private final Map<String, List<IotMessageSubscriber<?>>> subscribers = new ConcurrentHashMap<>();

    @Override
    public void post(String topic, Object message) {
        applicationContext.publishEvent(new IotLocalMessage(topic, message));
    }

    /**
     * 进程内发布：没有 broker，返回时订阅者已同步处理完成（订阅者的异常只记日志），与 {@link #post} 相同
     */
    @Override
    public void postConfirmed(String topic, Object message) {
        post(topic, message);
    }

    @Override
    public void register(IotMessageSubscriber<?> subscriber) {
        String topic = subscriber.getTopic();
        List<IotMessageSubscriber<?>> topicSubscribers = subscribers.computeIfAbsent(topic, k -> new CopyOnWriteArrayList<>());
        topicSubscribers.add(subscriber);
        log.info("[register][topic({}) group({}) 注册消费者({}) 成功]",
                topic, subscriber.getGroup(), subscriber.getClass().getName());
    }

    @Override
    public void unregister(IotMessageSubscriber<?> subscriber) {
        List<IotMessageSubscriber<?>> topicSubscribers = subscribers.get(subscriber.getTopic());
        if (topicSubscribers == null || !topicSubscribers.remove(subscriber)) {
            return;
        }
        log.info("[unregister][topic({}) group({}) 取消注册消费者({}) 成功]",
                subscriber.getTopic(), subscriber.getGroup(), subscriber.getClass().getName());
    }

    @EventListener
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void onMessage(IotLocalMessage message) {
        String topic = message.getTopic();
        List<IotMessageSubscriber<?>> topicSubscribers = subscribers.get(topic);
        if (CollUtil.isEmpty(topicSubscribers)) {
            return;
        }
        for (IotMessageSubscriber subscriber : topicSubscribers) {
            try {
                subscriber.onMessage(message.getMessage());
            } catch (Exception ex) {
                log.error("[onMessage][topic({}) group({}) message({}) 消费者({}) 处理异常]",
                        subscriber.getTopic(), subscriber.getGroup(), message.getMessage(), subscriber.getClass().getName(), ex);
            }
        }
    }

}