package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 考试中心的考试 Response VO")
@Data
public class ExamPortalExamRespVO {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
    private String name;

    @Schema(description = "开考时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "截止时间，已包含个人调整", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "最晚进场时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime entryEndTime;

    @Schema(description = "作答限时，已包含个人加时，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer durationMinutes;

    @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private BigDecimal fullScore;

    @Schema(description = "及格分数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private BigDecimal passScore;

    @Schema(description = "已考次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer attemptCount;

    @Schema(description = "剩余次数，为空表示不限", example = "1")
    private Integer remainingCount;

    @Schema(description = "是否需要考场口令", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean passwordRequired;

    @Schema(description = "考试状态，参见 ExamPortalExamStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer displayStatus;

    @Schema(description = "答题中的答卷编号", example = "1024")
    private Long answeringAnswerId;

    @Schema(description = "答题中答卷的截止时间")
    private LocalDateTime deadlineTime;

    @Schema(description = "最终成绩；成绩未公布时为空", example = "92")
    private BigDecimal finalScore;

    @Schema(description = "考核结果，参见 ExamPassStatusEnum 枚举；成绩未公布时为空", example = "1")
    private Integer passStatus;

    @Schema(description = "成绩排名是否可见", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean rankVisible;

    @Schema(description = "是否已收藏；考前确认信息不返回", example = "true")
    private Boolean favorite;

    @Schema(description = "参考人数；考前确认信息不返回", example = "36")
    private Long attemptUserCount;

    @Schema(description = "收藏人数；考前确认信息不返回", example = "12")
    private Long favoriteCount;

}
