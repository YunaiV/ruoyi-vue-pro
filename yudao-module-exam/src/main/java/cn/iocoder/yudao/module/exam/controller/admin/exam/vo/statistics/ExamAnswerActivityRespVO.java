package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 答题活跃度 Response VO")
@Data
public class ExamAnswerActivityRespVO {

    @Schema(description = "时间粒度，单位：分钟", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer intervalMinutes;

    @Schema(description = "时间标签列表，为各时段的开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> timeLabels;

    @Schema(description = "各时段的进场人数，与时间标签按下标对应", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Integer> entryCounts;

    @Schema(description = "各时段的交卷人数，与时间标签按下标对应", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Integer> submitCounts;

    @Schema(description = "各时段的作答题次，与时间标签按下标对应", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Integer> answerCounts;

}
