package cn.iocoder.yudao.module.ai1.controller.admin.automation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 定时任务 Response VO")
@Data
public class AiAutomationRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "任务名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "每日 SQL 巡检")
    private String name;

    @Schema(description = "任务描述", example = "每天 9 点巡检慢 SQL，结果推送到研发群")
    private String description;

    @Schema(description = "Cron 表达式", requiredMode = Schema.RequiredMode.REQUIRED, example = "0 0 9 * * ?")
    private String cronExpression;

    @Schema(description = "目标类型，参见 AiAutomationTargetTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer targetType;

    @Schema(description = "目标编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long targetId;

    @Schema(description = "目标名称；目标已删除时为空", example = "SQL 巡检助手")
    private String targetName;

    @Schema(description = "触发输入", example = "巡检昨天的慢 SQL，列出前 10 条")
    private String inputPayload;

    @Schema(description = "结果通知的消息渠道编号", example = "1")
    private Long notifyChannelId;

    @Schema(description = "结果通知的消息渠道名称；渠道已删除时为空", example = "研发群机器人")
    private String notifyChannelName;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "最近一次执行时间")
    private LocalDateTime lastExecuteTime;

    @Schema(description = "最近一次执行状态", example = "20")
    private Integer lastExecuteStatus;

    @Schema(description = "下次触发时间；已暂停时为空")
    private LocalDateTime nextExecuteTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
