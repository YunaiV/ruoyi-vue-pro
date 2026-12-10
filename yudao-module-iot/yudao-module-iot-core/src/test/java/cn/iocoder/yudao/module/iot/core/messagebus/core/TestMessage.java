package cn.iocoder.yudao.module.iot.core.messagebus.core;

import lombok.Data;

/**
 * 消息总线测试用的 POJO 消息
 */
@Data
public class TestMessage {

    private String nickname;

    private Integer age;

}