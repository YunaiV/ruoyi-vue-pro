package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI Agent 草稿 Response VO：只用于填充未保存的表单")
@Data
public class AiAgentDraftRespVO {

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "售后助手")
    private String name;

    @Schema(description = "描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "解答退换货问题")
    private String description;

    @Schema(description = "欢迎语", example = "你好，我可以帮你处理退换货问题")
    private String welcomeMessage;

    @Schema(description = "预设问题", example = "[\"如何申请退货？\"]")
    private List<String> presetQuestions;

    @Schema(description = "系统指令", requiredMode = Schema.RequiredMode.REQUIRED, example = "你是一名售后客服……")
    private String systemPrompt;

}
