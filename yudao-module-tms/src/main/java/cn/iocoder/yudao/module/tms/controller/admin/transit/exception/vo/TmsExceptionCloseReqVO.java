package cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 异常关闭 Request VO")
@Data
public class TmsExceptionCloseReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "审核意见", requiredMode = Schema.RequiredMode.REQUIRED, example = "随便")
    @NotBlank(message = "审核意见不能为空")
    @Size(max = 500, message = "审核意见长度不能超过 500 个字符")
    private String auditRemark;

}
