package cn.iocoder.yudao.module.ai1.controller.admin.creation.mindmap.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 思维导图 Response VO")
@Data
public class AiMindMapRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3373")
    private Long id;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4325")
    private Long userId;

    @Schema(description = "生成内容提示", requiredMode = Schema.RequiredMode.REQUIRED, example = "Java 学习路线")
    private String prompt;

    @Schema(description = "生成的思维导图内容")
    private String generatedContent;

<<<<<<< HEAD
    @Schema(description = "平台", requiredMode = Schema.RequiredMode.REQUIRED, example = "OPENAI")
=======
    @Schema(description = "平台，参见 AiPlatformEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "DEEPSEEK")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    private String platform;

    @Schema(description = "模型", requiredMode = Schema.RequiredMode.REQUIRED, example = "gpt-3.5-turbo-0125")
    private String model;

    @Schema(description = "错误信息")
    private String errorMessage;

    @Schema(description = "请求编号（本地 UUID）", example = "0b4f6c0e-7d3c-4f0e-9a3c-1f2a3b4c5d6e")
    private String requestId;

    @Schema(description = "输入 Token 数，未知为空", example = "120")
    private Long inputTokens;

    @Schema(description = "输出 Token 数，未知为空", example = "300")
    private Long outputTokens;

    @Schema(description = "合计 Token 数，未知为空", example = "420")
    private Long totalTokens;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}