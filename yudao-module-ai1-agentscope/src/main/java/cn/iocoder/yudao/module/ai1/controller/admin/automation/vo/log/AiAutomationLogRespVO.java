package cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.log;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 定时任务执行记录 Response VO")
@Data
public class AiAutomationLogRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "定时任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long automationId;

    @Schema(description = "触发方式，参见 AiAutomationTriggerModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer triggerMode;

    @Schema(description = "执行状态，参见 AiAutomationLogStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer status;

    @Schema(description = "生成的会话编号：目标为 Agent 时", example = "2048")
    private Long refSessionId;

    @Schema(description = "生成的运行编号：目标为工作流时", example = "4096")
    private Long refWorkflowRunId;

    @Schema(description = "输出摘要", example = "巡检完成，发现 3 条慢 SQL")
    private String outputSummary;

    @Schema(description = "失败原因", example = "模型调用失败")
    private String errorMessage;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间")
    private LocalDateTime endTime;

    @Schema(description = "耗时，单位：毫秒", example = "1200")
    private Long durationMs;

}
