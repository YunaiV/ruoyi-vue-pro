package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 考试中心的简答题自评 Request VO")
@Data
public class ExamPortalPracticeSelfJudgeReqVO {

    @Schema(description = "刷题分组 UUID", requiredMode = Schema.RequiredMode.REQUIRED, example = "b2f1")
    @NotEmpty(message = "刷题分组 UUID 不能为空")
    private String groupUuid;

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试题编号不能为空")
    private Long questionId;

    @Schema(description = "是否答对", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "自评结果不能为空")
    private Boolean right;

}
