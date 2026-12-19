package cn.iocoder.yudao.module.iot.controller.admin.device.vo.device;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import java.util.List;

@Schema(description = "管理后台 - IoT 按产品标识和设备名称查询设备 Request VO")
@Data
public class IotDeviceByProductKeyAndNamesReqVO {

    @Schema(description = "产品标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "1de24640dfe")
    @NotBlank(message = "产品标识不能为空")
    private String productKey;

    @Schema(description = "设备名称列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "device001,device002")
    @NotEmpty(message = "设备名称列表不能为空")
    private List<String> deviceNames;

}
