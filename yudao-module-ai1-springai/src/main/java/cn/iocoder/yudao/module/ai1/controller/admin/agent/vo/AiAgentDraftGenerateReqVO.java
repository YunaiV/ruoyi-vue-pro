package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI Agent 草稿生成 Request VO")
@Data
public class AiAgentDraftGenerateReqVO {

    @Schema(description = "Agent 描述：希望 Agent 做什么", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "帮助电商客服回答退换货问题")
    @NotBlank(message = "描述不能为空")
    @Size(max = 500, message = "描述长度不能超过 500 个字符")
    private String description;

    @Schema(description = "生成所用的模型编号；为空时使用默认对话模型", example = "1")
    private Long modelId;

    @Schema(description = "现有的系统指令；不为空时在它的基础上优化，草稿里的 systemPrompt 是优化后的结果", example = "你是客服助手")
    @Size(max = 4000, message = "待优化的系统指令长度不能超过 4000 个字符")
    private String systemPrompt;

}
