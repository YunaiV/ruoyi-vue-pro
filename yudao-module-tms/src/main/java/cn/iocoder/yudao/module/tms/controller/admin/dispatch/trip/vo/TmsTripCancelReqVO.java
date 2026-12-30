package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 作废派车单 Request VO")
@Data
public class TmsTripCancelReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "作废原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "承运商爽约")
    @NotBlank(message = "作废原因不能为空")
    @Size(max = 255, message = "作废原因长度不能超过 255 个字符")
    private String reason;

}
