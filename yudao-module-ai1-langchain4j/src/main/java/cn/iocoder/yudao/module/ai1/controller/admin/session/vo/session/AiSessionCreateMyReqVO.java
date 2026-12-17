package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 我的会话创建 Request VO")
@Data
public class AiSessionCreateMyReqVO {

    @Schema(description = "Agent 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "Agent 编号不能为空")
    private Long agentId;

    @Schema(description = "会话模型编号；为空时使用 Agent 的默认模型", example = "1")
    private Long modelId;

    @Schema(description = "是否联网搜索，默认关闭", example = "false")
    private Boolean webSearch;

    @Schema(description = "思考档位；为空时使用模型默认档位", example = "medium")
    @Size(max = 128, message = "思考档位长度不能超过 128 个字符")
    private String reasoningLevel;

}
