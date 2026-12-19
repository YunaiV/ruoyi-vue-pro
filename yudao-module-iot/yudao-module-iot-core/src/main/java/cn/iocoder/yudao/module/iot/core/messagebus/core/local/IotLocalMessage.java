package cn.iocoder.yudao.module.iot.core.messagebus.core.local;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * {@link IotLocalMessageBus} 在进程内发布的 Spring 事件
 */
@Data
@AllArgsConstructor
public class IotLocalMessage {

    /**
     * 主题
     */
    private String topic;
    /**
     * 消息内容
     */
    private Object message;

}
