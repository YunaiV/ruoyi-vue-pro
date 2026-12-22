package cn.iocoder.yudao.module.iot.controller.admin.opcuaserver.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - IoT OPC UA Server 配置分页 Request VO")
@Data
public class IotOpcUaServerConfigPageReqVO extends PageParam {

    @Schema(description = "配置名称（模糊匹配）", example = "车间")
    private String name;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
