package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划学员退班 Request VO")
@Data
public class LmsPlanUserQuitReqVO {

    @Schema(description = "培训计划学员编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "培训计划学员编号不能为空")
    private Long id;

    @Schema(description = "退班原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "岗位调整")
    @NotBlank(message = "退班原因不能为空")
    @Size(max = 255, message = "退班原因长度不能超过 255 个字符")
    private String reason;

}
