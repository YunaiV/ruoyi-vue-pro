package cn.iocoder.yudao.module.iot.core.mq.message;

import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.enums.device.IotDeviceStateEnum;
import cn.iocoder.yudao.module.iot.core.topic.state.IotDeviceStateUpdateReqDTO;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * IoT 设备消息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IotDeviceMessage {

    /**
     * 【消息总线】应用的设备消息 Topic，由 iot-gateway 发给 iot-biz 进行消费
     */
    public static final String MESSAGE_BUS_DEVICE_MESSAGE_TOPIC = "iot_device_message";

    /**
     * 【消息总线】设备消息 Topic，由 iot-biz 发送给 iot-gateway 的某个 "server"(protocol) 进行消费
     *
     * 其中，%s 就是该"server"(protocol) 的标识
     */
    public static final String MESSAGE_BUS_GATEWAY_DEVICE_MESSAGE_TOPIC = MESSAGE_BUS_DEVICE_MESSAGE_TOPIC + "_%s";

    /**
     * 【消息总线】「转发到 Topic」的消息 Topic，由 iot-biz 发给 iot-gateway 的内置 MQTT、EMQX 协议进行消费
     */
    public static final String MESSAGE_BUS_TOPIC_FORWARD_TOPIC = "iot_topic_forward";

    /**
     * 消息编号
     *
     * 由后端生成，通过 {@link IotDeviceMessageUtils#generateMessageId()}
     */
    private String id;
    /**
     * 上报时间
     *
     * 由后端生成，当前时间
     */
    private LocalDateTime reportTime;

    /**
     * 设备编号
     */
    private Long deviceId;
    /**
     * 租户编号
     */
    private Long tenantId;

    /**
     * 服务编号，该消息由哪个 server 发送
     */
    private String serverId;

    // ========== serialize（序列化）相关字段 ==========

    /**
     * 请求编号
     *
     * 由设备生成，对应阿里云 IoT 的 Alink 协议中的 id、华为云 IoTDA 协议的 request_id
     */
    private String requestId;
    /**
     * 请求方法
     *
     * 枚举 {@link IotDeviceMessageMethodEnum}
     * 例如说：thing.property.post 属性上报
     */
    private String method;
    /**
     * 请求参数
     *
     * 例如说：属性上报的 properties、事件上报的 params
     */
    private Object params;
    /**
     * 响应结果
     */
    private Object data;
    /**
     * 响应错误码
     */
    private Integer code;
    /**
     * 返回结果信息
     */
    private String msg;

    // ========== 透传（raw）相关字段 ==========

    /**
     * 与设备之间实际收发的原始字节（Base64）
     *
     * 只由服务端可信赋值：网关的透传上行（解析成功的业务消息、或未解析的 thing.raw.post）、Modbus 设备的实际响应，
     * 以及 biz 下发的 thing.raw.push；设备经标准路径上报的消息，网关会清空该字段
     */
    private String raw;

    // ========== 离线暂存（spool）相关字段 ==========

    /**
     * 网关接收时刻（毫秒时间戳），与 {@link #reportTime} 是同一次取样；非空表示该消息经网关的离线暂存（SQLite）补传
     *
     * 只由网关可信赋值：设备、数据解析脚本带上的一律清空；批量上报（pack）拆出的子消息，沿用 pack 的值
     */
    private Long spoolTime;

    // ========== MQTT 专属字段 ==========

    /**
     * 公共 Topic，格式见 {@link IotDeviceMessageUtils#buildBroadcastTopic(Long, String)}
     *
     * 只用于数据流转「转发到 Topic」：由 biz 赋值，网关的内置 MQTT、EMQX 协议推送给订阅该 Topic 的设备，推送的内容不带该字段；
     * 设备、数据解析脚本带上的，网关一律清空
     */
    @JsonInclude(JsonInclude.Include.NON_NULL) // 为空时不输出，保持其它消息的 JSON 不变
    private String topic;

    // ========== 基础方法：只传递"serialize（序列化）相关字段" ==========

    public static IotDeviceMessage requestOf(String method) {
        return requestOf(null, method, null);
    }

    public static IotDeviceMessage requestOf(String method, Object params) {
        return requestOf(null, method, params);
    }

    public static IotDeviceMessage requestOf(String requestId, String method, Object params) {
        return of(requestId, method, params, null, null, null);
    }

    /**
     * 创建设备请求消息（包含设备信息）
     *
     * @param deviceId 设备编号
     * @param tenantId 租户编号
     * @param serverId 服务标识
     * @param method   消息方法
     * @param params   消息参数
     * @return 消息对象
     */
    public static IotDeviceMessage requestOf(Long deviceId, Long tenantId, String serverId,
                                             String method, Object params) {
        IotDeviceMessage message = of(null, method, params, null, null, null);
        return message.setId(IotDeviceMessageUtils.generateMessageId())
                .setDeviceId(deviceId).setTenantId(tenantId).setServerId(serverId);
    }

    public static IotDeviceMessage replyOf(String requestId, String method,
                                           Object data, Integer code, String msg) {
        if (code == null) {
            code = GlobalErrorCodeConstants.SUCCESS.getCode();
            msg = GlobalErrorCodeConstants.SUCCESS.getMsg();
        }
        return of(requestId, method, null, data, code, msg);
    }

    public static IotDeviceMessage of(String requestId, String method,
                                      Object params, Object data, Integer code, String msg) {
        // 通用参数
        IotDeviceMessage message = new IotDeviceMessage()
                .setId(IotDeviceMessageUtils.generateMessageId()).setReportTime(LocalDateTime.now());
        // 当前参数
        message.setRequestId(requestId).setMethod(method).setParams(params)
                .setData(data).setCode(code).setMsg(msg);
        return message;
    }

    // ========== 核心方法：在 of 基础方法之上，添加对应 method ==========

    public static IotDeviceMessage buildStateUpdateOnline() {
        return requestOf(IotDeviceMessageMethodEnum.STATE_UPDATE.getMethod(),
                new IotDeviceStateUpdateReqDTO(IotDeviceStateEnum.ONLINE.getState()));
    }

    public static IotDeviceMessage buildStateOffline() {
        return requestOf(IotDeviceMessageMethodEnum.STATE_UPDATE.getMethod(),
                new IotDeviceStateUpdateReqDTO(IotDeviceStateEnum.OFFLINE.getState()));
    }

}
