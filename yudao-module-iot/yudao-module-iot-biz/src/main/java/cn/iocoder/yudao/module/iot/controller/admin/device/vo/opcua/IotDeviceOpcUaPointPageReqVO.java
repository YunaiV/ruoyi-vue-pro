package cn.iocoder.yudao.module.iot.controller.admin.device.vo.opcua;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.iot.core.enums.opcua.IotOpcUaCollectModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - IoT 设备 OPC UA 点位配置分页 Request VO")
@Data
public class IotDeviceOpcUaPointPageReqVO extends PageParam {

    @Schema(description = "设备编号", example = "1024")
    private Long deviceId;

    @Schema(description = "NodeId（模糊匹配）", example = "Temperature")
    private String nodeId;

    @Schema(description = "采集方式，参见 IotOpcUaCollectModeEnum 枚举", example = "1")
    @InEnum(IotOpcUaCollectModeEnum.class)
    private Integer collectMode;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
