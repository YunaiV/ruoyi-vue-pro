package cn.iocoder.yudao.module.iot.core.messagebus.core;

import lombok.Getter;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 消息总线测试用的订阅者：记录收到的消息
 *
 * @author 芋道源码
 */
@Getter
public class TestMessageSubscriber implements IotMessageSubscriber<TestMessage> {

    private final List<TestMessage> messages = new CopyOnWriteArrayList<>();

    @Override
    public String getTopic() {
        return "test-topic";
    }

    @Override
    public String getGroup() {
        return "test-group";
    }

    @Override
    public void onMessage(TestMessage message) {
        messages.add(message);
    }

}
