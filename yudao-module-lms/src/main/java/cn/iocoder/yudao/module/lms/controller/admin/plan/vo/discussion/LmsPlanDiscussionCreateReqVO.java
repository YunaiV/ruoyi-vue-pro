package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 培训计划讨论发布 Request VO")
@Data
public class LmsPlanDiscussionCreateReqVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "所属主题编号，为空或 0 表示发布主题", example = "0")
    @Min(value = 0, message = "所属主题编号不能小于 0")
    private Long parentId;

    @Schema(description = "主题标题，发布主题时必填", example = "第一周学习心得")
    @Size(max = 100, message = "主题标题长度不能超过 100 个字符")
    private String title;

    @Schema(description = "内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "大家第一周的课程都学完了吗？")
    @NotBlank(message = "内容不能为空")
    @Size(max = 2000, message = "内容长度不能超过 2000 个字符")
    private String content;

    @Schema(description = "提及的用户编号列表", example = "[1, 2]")
    private List<Long> mentionUserIds;

    @AssertTrue(message = "发布主题时，主题标题不能为空")
    @JsonIgnore
    public boolean isTitleValid() {
        return (parentId != null && parentId > 0) || StrUtil.isNotBlank(title);
    }

}
