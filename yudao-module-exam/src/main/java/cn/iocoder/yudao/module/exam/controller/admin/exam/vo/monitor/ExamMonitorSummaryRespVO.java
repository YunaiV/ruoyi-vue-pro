package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 在考监控汇总 Response VO")
@Data
public class ExamMonitorSummaryRespVO {

    @Schema(description = "应考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
    private Long candidateCount;

    @Schema(description = "未开考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
    private Long notStartedCount;

    @Schema(description = "答题中的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "34")
    private Long answeringCount;

    @Schema(description = "答题中且在线的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "33")
    private Long onlineCount;

    @Schema(description = "已交卷，且没有再次答题的人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "68")
    private Long submittedCount;

    @Schema(description = "切屏次数达到 2 次的在考答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long warnCount;

}
