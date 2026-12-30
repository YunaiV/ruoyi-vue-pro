package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划讨论可提及成员 Response VO")
@Data
public class LmsPlanDiscussionMemberRespVO {

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "昵称", example = "张三")
    private String nickname;

    @Schema(description = "角色名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "学员")
    private String roleLabel;

}
