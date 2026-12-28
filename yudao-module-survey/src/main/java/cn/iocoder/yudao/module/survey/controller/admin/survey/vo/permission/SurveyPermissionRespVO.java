package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷协作者 Response VO")
@Data
public class SurveyPermissionRespVO {

    @Schema(description = "权限编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long userId;
    @Schema(description = "用户昵称", example = "芋道")
    private String nickname;
    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "权限级别，参见 SurveyPermissionLevelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer level;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
