package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - AI 工作流图校验 Request VO")
@Data
public class AiWorkflowValidateReqVO {

    @Schema(description = "工作流模型（Vue Flow 图的 JSON 字符串，可未保存）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"nodes\":[],\"edges\":[]}")
    @NotEmpty(message = "工作流模型不能为空")
    private String graph;

}
