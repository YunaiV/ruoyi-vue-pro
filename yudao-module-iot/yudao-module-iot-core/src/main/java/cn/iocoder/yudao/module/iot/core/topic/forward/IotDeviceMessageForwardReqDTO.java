package cn.iocoder.yudao.module.iot.core.topic.forward;

import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * IoT 设备消息转发 Request DTO
 * <p>
 * 用于 {@link IotDeviceMessageMethodEnum#MESSAGE_FORWARD} 消息的 params 参数；
 * 不带来源的租户编号、设备编号、服务编号和原始报文
 *
 * @author 芋道源码
 */
@Data
public class IotDeviceMessageForwardReqDTO {

    /**
     * 来源消息编号
     */
    private String id;
    /**
     * 来源消息方法
     *
     * 枚举 {@link IotDeviceMessageMethodEnum}
     */
    private String method;
    /**
     * 来源设备的产品标识
     */
    private String productKey;
    /**
     * 来源设备的名称
     */
    private String deviceName;
    /**
     * 来源消息的参数
     */
    private Object params;
    /**
     * 来源消息的上报时间
     */
    private LocalDateTime reportTime;

    /**
     * 创建消息转发 DTO
     *
     * @param message    来源消息
     * @param productKey 来源设备的产品标识
     * @param deviceName 来源设备的名称
     * @return DTO 对象
     */
    public static IotDeviceMessageForwardReqDTO of(IotDeviceMessage message, String productKey, String deviceName) {
        return new IotDeviceMessageForwardReqDTO().setId(message.getId()).setMethod(message.getMethod())
                .setProductKey(productKey).setDeviceName(deviceName)
                .setParams(message.getParams()).setReportTime(message.getReportTime());
    }

}
