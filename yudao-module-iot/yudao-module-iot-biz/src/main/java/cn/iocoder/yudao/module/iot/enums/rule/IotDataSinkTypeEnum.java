package cn.iocoder.yudao.module.iot.enums.rule;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * IoT 数据目的的类型枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum IotDataSinkTypeEnum implements ArrayValuable<Integer> {

    HTTP(1, "HTTP"),
    TCP(2, "TCP"),
    WEBSOCKET(3, "WebSocket"),

    MQTT(10, "MQTT"),

    DATABASE(20, "Database"),
    REDIS(21, "Redis"),

    ROCKETMQ(30, "RocketMQ"),
    RABBITMQ(31, "RabbitMQ"),
    KAFKA(32, "Kafka"),

    DEVICE(40, "转发到设备"),
    TOPIC(41, "转发到 Topic");

    /**
     * 类型
     */
    private final Integer type;

    /**
     * 名字
     */
    private final String name;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(IotDataSinkTypeEnum::getType).toArray(Integer[]::new);

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
