package cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - AI 工作流调试 Request VO")
@Data
public class AiWorkflowRunDebugReqVO {

    @Schema(description = "工作流编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    @NotNull(message = "工作流编号不能为空")
    private Long workflowId;

    @Schema(description = "当前画布的图 JSON，可以是未保存的修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"nodes\":[],\"edges\":[]}")
    @NotEmpty(message = "工作流模型不能为空")
    private String graph;

    @Schema(description = "调用参数", example = "{\"question\": \"耳机无法配对\"}")
    private Map<String, Object> inputs;

}
