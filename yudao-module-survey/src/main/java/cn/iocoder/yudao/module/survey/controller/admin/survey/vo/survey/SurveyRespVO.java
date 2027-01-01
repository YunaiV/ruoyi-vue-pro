package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 问卷 Response VO")
@Data
public class SurveyRespVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "公开短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "k7QfM9tXwd")
    private String code;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    private String title;

    @Schema(description = "问卷简介", example = "用时约 3 分钟")
    private String description;

    @Schema(description = "分组编号，为空表示未分组", example = "1024")
    private Long groupId;

    @Schema(description = "负责人用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long ownerId;

    @Schema(description = "负责人昵称", example = "芋道")
    private String ownerName;

    @Schema(description = "状态，参见 SurveyStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "访问模式，参见 SurveyAccessModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer accessMode;

    @Schema(description = "内部投放范围，参见 SurveyRespondentScopeEnum 枚举；非内部员工模式为空", example = "1")
    private Integer respondentScope;

    @Schema(description = "每人限填次数，为空表示不限", example = "1")
    private Integer perRespondentLimit;

    @Schema(description = "收集开始时间")
    private LocalDateTime startTime;

    @Schema(description = "收集截止时间")
    private LocalDateTime endTime;

    @Schema(description = "回收上限，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000")
    private Integer maxAnswerCount;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "匿名设置是否已锁定，存在任意答卷后锁定", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymousLocked;

    @Schema(description = "线上版本号，为空表示未发布", example = "2")
    private Integer version;

    @Schema(description = "草稿修订号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer draftRevision;

    @Schema(description = "是否有未发布的修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean hasUnpublishedChange;

    @Schema(description = "标签列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> tags;

    @Schema(description = "有效答卷数", example = "120")
    private Integer answerCount;

    @Schema(description = "浏览数", example = "560")
    private Integer viewCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间，回收站内为删除时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

    /**
     * 枚举 {@link SurveyPermissionLevelEnum}
     */
    @Schema(description = "当前用户的权限级别，参见 SurveyPermissionLevelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer permissionLevel;

}
