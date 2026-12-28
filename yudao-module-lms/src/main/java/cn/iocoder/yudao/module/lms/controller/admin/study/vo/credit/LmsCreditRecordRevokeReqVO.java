package cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学分冲正 Request VO")
@Data
public class LmsCreditRecordRevokeReqVO {

    @Schema(description = "流水编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "流水编号不能为空")
    private Long id;

    @Schema(description = "冲正原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "录入有误")
    @NotBlank(message = "冲正原因不能为空")
    @Size(max = 255, message = "冲正原因长度不能超过 255 个字符")
    private String reason;

}
