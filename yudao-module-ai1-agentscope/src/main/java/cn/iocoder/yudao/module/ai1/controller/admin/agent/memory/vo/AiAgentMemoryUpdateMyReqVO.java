package cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 长期记忆修改【我的】 Request VO")
@Data
public class AiAgentMemoryUpdateMyReqVO {

    @Schema(description = "Agent 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "Agent 编号不能为空")
    private Long agentId;

    @Schema(description = "记忆正文", requiredMode = Schema.RequiredMode.REQUIRED, example = "## 用户画像\n- 后端工程师")
    @NotBlank(message = "记忆正文不能为空")
    private String content;

}
