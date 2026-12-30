package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划公告新增/修改 Request VO")
@Data
public class LmsPlanNoticeSaveReqVO {

    @Schema(description = "公告编号", example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "公告标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "开班须知")
    @NotBlank(message = "公告标题不能为空")
    @Size(max = 100, message = "公告标题长度不能超过 100 个字符")
    private String title;

    @Schema(description = "公告内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "周五 9 点统一开班")
    @NotBlank(message = "公告内容不能为空")
    @Size(max = 2000, message = "公告内容长度不能超过 2000 个字符")
    private String content;

    @Schema(description = "是否置顶", example = "false")
    private Boolean top;

    @Schema(description = "是否向在训学员发送站内信，仅新增时生效", example = "true")
    private Boolean sendNotify;

}
