package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 考试中心的历史答卷 Response VO")
@Data
public class ExamPortalAnswerRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long examinationId;
    @Schema(description = "考试名称", example = "安全生产考核")
    private String examName;

    @Schema(description = "第几次作答", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer attemptIndex;

    @Schema(description = "交卷时间")
    private LocalDateTime submitTime;

    @Schema(description = "交卷方式，参见 ExamSubmitTypeEnum 枚举", example = "1")
    private Integer submitType;

    @Schema(description = "是否违纪作废", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean invalid;

    @Schema(description = "成绩是否已公布", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean scoreVisible;

    @Schema(description = "成绩排名是否可见", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean rankVisible;

    @Schema(description = "满分", example = "100")
    private BigDecimal fullScore;

    @Schema(description = "成绩；未公布时为空", example = "92")
    private BigDecimal totalScore;

    @Schema(description = "是否及格；未公布时为空", example = "true")
    private Boolean passed;

    @Schema(description = "是否已收藏该考试", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean favorite;

}
