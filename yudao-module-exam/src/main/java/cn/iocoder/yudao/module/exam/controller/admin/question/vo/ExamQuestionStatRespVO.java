package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试试题统计 Response VO")
@Data
public class ExamQuestionStatRespVO {

    @Schema(description = "使用该试题的试卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long paperCount;

    @Schema(description = "已判分的作答人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long answerCount;

    @Schema(description = "正确人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "80")
    private Long rightCount;

    @Schema(description = "部分正确人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Long partialCount;

    @Schema(description = "错题本收录人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "15")
    private Long wrongUserCount;

}
