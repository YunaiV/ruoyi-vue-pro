package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - AI 工作流人工确认 Request VO")
@Data
public class AiWorkflowRunConfirmReqVO {

    @Schema(description = "运行编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "10086")
    @NotNull(message = "运行编号不能为空")
    private Long runId;

    @Schema(description = "确认节点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "confirm_1")
    @NotEmpty(message = "确认节点编号不能为空")
    private String nodeKey;

    @Schema(description = "循环轮次，从 0 开始；循环外为 -1，缺省为 -1", example = "-1")
    private Integer iterationIndex;

    @Schema(description = "表单字段的值，key 为字段名", example = "{\"approved\": true, \"comment\": \"可以发布\"}")
    private Map<String, Object> values;

}
