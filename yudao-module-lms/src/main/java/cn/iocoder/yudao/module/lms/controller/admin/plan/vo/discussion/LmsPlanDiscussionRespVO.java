package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 培训计划讨论 Response VO")
@Data
public class LmsPlanDiscussionRespVO {

    @Schema(description = "讨论编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long planId;

    @Schema(description = "所属主题编号，0 表示主题", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long parentId;

    @Schema(description = "发布人用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "发布人昵称", example = "张三")
    private String nickname;

    @Schema(description = "发布人头像", example = "https://www.iocoder.cn/a.png")
    private String avatar;

    @Schema(description = "主题标题；回复为空", example = "第一周学习心得")
    private String title;

    @Schema(description = "内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "大家第一周的课程都学完了吗？")
    private String content;

    @Schema(description = "提及的用户编号列表", example = "[1, 2]")
    private List<Long> mentionUserIds;

    @Schema(description = "提及的用户昵称列表，与提及的用户编号列表一一对应", example = "[\"张三\", \"李四\"]")
    private List<String> mentionUserNicknames;

    @Schema(description = "未隐藏回复数", example = "3")
    private Integer replyCount;

    @Schema(description = "最近回复时间")
    private LocalDateTime lastReplyTime;

    @Schema(description = "是否置顶", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean top;

    @Schema(description = "是否隐藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean hidden;

    @Schema(description = "发布时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
