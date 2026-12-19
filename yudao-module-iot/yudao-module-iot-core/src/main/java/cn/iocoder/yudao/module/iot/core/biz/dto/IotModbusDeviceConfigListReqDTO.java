package cn.iocoder.yudao.module.iot.core.biz.dto;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.iot.core.enums.IotProtocolTypeEnum;
import cn.iocoder.yudao.module.iot.core.enums.modbus.IotModbusModeEnum;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Set;

/**
 * IoT Modbus 设备配置列表查询 Request DTO
 *
 * @author 芋道源码
 */
@Data
@Accessors(chain = true)
public class IotModbusDeviceConfigListReqDTO {

    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

    /**
     * 工作模式
     *
     * 枚举 {@link IotModbusModeEnum}
     */
    private Integer mode;

    /**
     * 协议类型
     *
     * 枚举 {@link IotProtocolTypeEnum}
     */
    private String protocolType;

    /**
     * 设备 ID 集合
     */
    private Set<Long> deviceIds;

}
