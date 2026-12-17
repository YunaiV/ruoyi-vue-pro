package cn.iocoder.yudao.module.ai1.controller.admin.automation.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 定时任务新增/修改 Request VO")
@Data
public class AiAutomationSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "任务名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "每日 SQL 巡检")
    @NotBlank(message = "任务名称不能为空")
    @Size(max = 128, message = "任务名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "任务描述", example = "每天 9 点巡检慢 SQL，结果推送到研发群")
    @Size(max = 512, message = "任务描述长度不能超过 512 个字符")
    private String description;

    @Schema(description = "Cron 表达式", requiredMode = Schema.RequiredMode.REQUIRED, example = "0 0 9 * * ?")
    @NotBlank(message = "Cron 表达式不能为空")
    @Size(max = 64, message = "Cron 表达式长度不能超过 64 个字符")
    private String cronExpression;

    @Schema(description = "目标类型，参见 AiAutomationTargetTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "目标类型不能为空")
    @InEnum(AiAutomationTargetTypeEnum.class)
    private Integer targetType;

    @Schema(description = "目标编号：Agent 编号或工作流编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "目标不能为空")
    private Long targetId;

    @Schema(description = "触发输入：Agent 为发送的消息文本，必填；工作流为开始节点参数，JSON 对象",
            example = "巡检昨天的慢 SQL，列出前 10 条")
    @Size(max = 10000, message = "触发输入长度不能超过 10000 个字符")
    private String inputPayload;

    @Schema(description = "结果通知的消息渠道编号；为空时不推送", example = "1")
    private Long notifyChannelId;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
