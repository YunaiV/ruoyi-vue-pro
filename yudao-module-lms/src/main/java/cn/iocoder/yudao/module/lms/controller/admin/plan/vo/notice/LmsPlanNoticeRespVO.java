package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 培训计划公告 Response VO")
@Data
public class LmsPlanNoticeRespVO {

    @Schema(description = "公告编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long planId;

    @Schema(description = "公告标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "开班须知")
    private String title;

    @Schema(description = "公告内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "周五 9 点统一开班")
    private String content;

    @Schema(description = "是否置顶", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean top;

    @Schema(description = "是否发送站内信", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean sendNotify;

    @Schema(description = "站内信发送成功人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer notifyCount;

    @Schema(description = "发布人用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long publisherUserId;

    @Schema(description = "发布人昵称", example = "芋道")
    private String publisherUserNickname;

    @Schema(description = "发布时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
