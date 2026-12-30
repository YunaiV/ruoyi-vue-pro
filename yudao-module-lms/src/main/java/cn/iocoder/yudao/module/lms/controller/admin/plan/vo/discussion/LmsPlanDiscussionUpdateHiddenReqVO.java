package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划讨论隐藏 Request VO")
@Data
public class LmsPlanDiscussionUpdateHiddenReqVO {

    @Schema(description = "讨论编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "讨论编号不能为空")
    private Long id;

    @Schema(description = "是否隐藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否隐藏不能为空")
    private Boolean hidden;

}
