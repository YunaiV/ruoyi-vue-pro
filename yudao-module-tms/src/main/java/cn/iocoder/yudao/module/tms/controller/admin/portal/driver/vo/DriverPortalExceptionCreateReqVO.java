package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 司机端上报异常 Request VO")
@Data
public class DriverPortalExceptionCreateReqVO {

    @Schema(description = "任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "任务编号不能为空")
    private Long tripId;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "异常类型不能为空")
    @InEnum(TmsExceptionTypeEnum.class)
    private Integer type;

    @Schema(description = "描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "厂区排队")
    @NotBlank(message = "描述不能为空")
    @Size(max = 500, message = "描述长度不能超过 500 个字符")
    private String description;

    @Schema(description = "现场照片地址", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://www.iocoder.cn/1.jpg")
    @NotEmpty(message = "现场照片不能为空")
    @Size(max = 9, message = "照片最多 9 张")
    private List<@NotBlank(message = "照片地址不能为空") String> fileUrls;

}
