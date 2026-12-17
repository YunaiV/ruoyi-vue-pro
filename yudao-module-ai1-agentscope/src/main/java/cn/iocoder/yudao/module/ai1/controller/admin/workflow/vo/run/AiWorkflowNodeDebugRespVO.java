package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - AI 工作流单节点试跑 Response VO")
@Data
public class AiWorkflowNodeDebugRespVO {

    @Schema(description = "状态，参见 AiWorkflowNodeRunStatusEnum 枚举：成功、失败", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer status;

    @Schema(description = "输入；准备输入就失败时为空")
    private Map<String, Object> inputs;

    @Schema(description = "输出；失败时为空")
    private Map<String, Object> outputs;

    @Schema(description = "失败原因", example = "执行超时（60 秒）")
    private String errorMessage;

    @Schema(description = "耗时（毫秒）", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200")
    private Long duration;

}
