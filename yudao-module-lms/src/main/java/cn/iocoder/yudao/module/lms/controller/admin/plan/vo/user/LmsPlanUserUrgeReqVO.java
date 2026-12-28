package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 培训计划催学 Request VO")
@Data
public class LmsPlanUserUrgeReqVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "学员用户编号列表，为空时催学全部在训学员", example = "[1, 2]")
    private List<Long> userIds;

}
