package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Schema(description = "管理后台 - 考试中心的简答题自评 Request VO")
@Data
public class ExamPortalPracticeSelfJudgeReqVO {

    @Schema(description = "刷题分组 UUID", requiredMode = Schema.RequiredMode.REQUIRED, example = "9f0c2d4e6a8b4c1d9e3f5a7b1c2d3e4f")
    @NotEmpty(message = "刷题分组 UUID 不能为空")
    @Pattern(regexp = "[0-9a-f]{32}", message = "刷题分组 UUID 格式不正确")
    private String groupUuid;

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试题编号不能为空")
    private Long questionId;

    @Schema(description = "是否答对", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "自评结果不能为空")
    private Boolean right;

}
