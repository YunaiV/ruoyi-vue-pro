package cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - AI 工作流单节点试跑 Request VO")
@Data
public class AiWorkflowNodeDebugReqVO {

    @Schema(description = "工作流编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    @NotNull(message = "工作流编号不能为空")
    private Long workflowId;

    @Schema(description = "当前画布的图 JSON，可以是未保存的修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"nodes\":[],\"edges\":[]}")
    @NotEmpty(message = "工作流模型不能为空")
    private String graph;

    @Schema(description = "试跑的节点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "llm_1")
    @NotEmpty(message = "节点编号不能为空")
    private String nodeKey;

    @Schema(description = "手填的上游输出：key 为节点编号，value 为该节点的输出", example = "{\"start\": {\"city\": \"杭州\"}}")
    private Map<String, Object> state;

}
