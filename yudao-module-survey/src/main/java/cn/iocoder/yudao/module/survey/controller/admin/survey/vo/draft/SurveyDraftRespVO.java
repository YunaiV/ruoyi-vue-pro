package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷草稿 Response VO")
@Data
public class SurveyDraftRespVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "公开短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "k7QfM9tXwd")
    private String code;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    private String title;

    @Schema(description = "问卷简介", example = "用时约 3 分钟")
    private String description;

    @Schema(description = "状态，参见 SurveyStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "线上版本号，为空表示未发布", example = "2")
    private Integer version;

    @Schema(description = "草稿修订号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer draftRevision;

    @Schema(description = "问卷内容", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema content;

    @Schema(description = "最后更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

    @Schema(description = "是否有未发布的修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean hasUnpublishedChange;

    /**
     * 枚举 {@link SurveyPermissionLevelEnum}
     */
    @Schema(description = "当前用户的权限级别，参见 SurveyPermissionLevelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer permissionLevel;

}
