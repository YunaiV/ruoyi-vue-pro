package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - AI 工作流图校验 Response VO")
@Data
public class AiWorkflowValidateRespVO {

    @Schema(description = "是否通过", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean valid;

    @Schema(description = "错误列表，通过时为空数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<GraphError> errors;

    @Schema(description = "管理后台 - AI 工作流图校验错误")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GraphError {

        @Schema(description = "出错的节点编号；与整图相关时为空", example = "template_1")
        private String nodeId;

        @Schema(description = "出错的边编号；不是边的错误时为空", example = "start->template_1")
        private String edgeId;

        @Schema(description = "出错的字段：节点的 id、type、data.config 内的配置路径，或边的 source、target", example = "outputs[0].name")
        private String field;

        @Schema(description = "错误信息", requiredMode = Schema.RequiredMode.REQUIRED, example = "结束节点(end)的输出缺少名称")
        private String message;

    }

}
