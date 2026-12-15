package cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.log;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 定时任务执行记录分页 Request VO")
@Data
public class AiAutomationLogPageReqVO extends PageParam {

    @Schema(description = "定时任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "定时任务编号不能为空")
    private Long automationId;

    @Schema(description = "执行状态，参见 AiAutomationLogStatusEnum 枚举", example = "20")
    private Integer status;

    @Schema(description = "触发方式，参见 AiAutomationTriggerModeEnum 枚举", example = "1")
    private Integer triggerMode;

}
