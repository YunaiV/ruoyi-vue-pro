package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 培训计划学员 Response VO")
@Data
public class LmsPlanUserRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long planId;

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "入班时部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "来源，参见 LmsPlanUserSourceEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer source;

    @Schema(description = "学员状态，参见 LmsPlanUserStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "最近入班时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime enrollTime;

    @Schema(description = "退班时间")
    private LocalDateTime quitTime;

    @Schema(description = "退班原因", example = "岗位调整")
    private String quitReason;

    @Schema(description = "最近催学时间")
    private LocalDateTime lastRemindTime;

    @Schema(description = "必修进度", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer progress;

    @Schema(description = "结业时间")
    private LocalDateTime finishTime;

}
