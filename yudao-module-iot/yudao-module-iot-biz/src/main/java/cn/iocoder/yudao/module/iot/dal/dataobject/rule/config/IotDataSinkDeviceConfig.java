package cn.iocoder.yudao.module.iot.dal.dataobject.rule.config;

import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * IoT 转发到设备配置 {@link IotAbstractDataSinkConfig} 实现类
 *
 * 将设备消息转发给平台内的另一台设备，由目标设备所在的网关进行下发
 *
 * @author 芋道源码
 */
@Data
public class IotDataSinkDeviceConfig extends IotAbstractDataSinkConfig {

    /**
     * 目标产品编号
     *
     * 关联 {@link IotProductDO#getId()}
     */
    @NotNull(message = "目标产品不能为空")
    private Long productId;
    /**
     * 目标设备编号
     *
     * 关联 {@link IotDeviceDO#getId()}
     */
    @NotNull(message = "目标设备不能为空")
    private Long deviceId;

}
