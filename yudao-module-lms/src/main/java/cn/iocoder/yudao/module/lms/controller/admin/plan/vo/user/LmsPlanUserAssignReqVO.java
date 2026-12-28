package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 培训计划指派学员 Request VO")
@Data
public class LmsPlanUserAssignReqVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "学员用户编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1, 2]")
    @NotEmpty(message = "学员用户编号列表不能为空")
    @Size(max = 1000, message = "学员用户编号列表数量不能超过 1000 个")
    private List<Long> userIds;

}
