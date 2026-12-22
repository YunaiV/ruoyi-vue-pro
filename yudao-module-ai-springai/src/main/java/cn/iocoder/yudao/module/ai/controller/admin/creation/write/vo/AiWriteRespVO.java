package cn.iocoder.yudao.module.ai.controller.admin.creation.write.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 写作 Response VO")
@Data
public class AiWriteRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "5311")
    private Long id;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "28404")
    private Long userId;

    @Schema(description = "写作类型，参见 AiWriteTypeEnum 枚举", example = "1")
    private Integer type;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "ALIBABA")
    private String platform;

    @Schema(description = "模型", requiredMode = Schema.RequiredMode.REQUIRED, example = "qwen")
    private String model;

    @Schema(description = "生成内容提示", requiredMode = Schema.RequiredMode.REQUIRED, example = "撰写：田忌赛马")
    private String prompt;

    @Schema(description = "生成的内容", example = "你非常不错")
    private String generatedContent;

    @Schema(description = "原文", example = "真的么？")
    private String originalContent;

    @Schema(description = "长度，参见 ai_write_length 字典", example = "1")
    private Integer length;

    @Schema(description = "格式，参见 ai_write_format 字典", example = "2")
    private Integer format;

    @Schema(description = "语气，参见 ai_write_tone 字典", example = "3")
    private Integer tone;

    @Schema(description = "输出语言，参见 ai_write_language 字典", example = "4")
    private Integer language;

    @Schema(description = "场景参数")
    private AiWriteGenerateReqVO.SceneParams sceneParams;

    @Schema(description = "错误信息", example = "服务商审核未通过")
    private String errorMessage;

    @Schema(description = "请求编号", example = "0b4f6c0e-7d3c-4f0e-9a3c-1f2a3b4c5d6e")
    private String requestId;

    @Schema(description = "输入 Token 数", example = "120")
    private Long inputTokens;

    @Schema(description = "输出 Token 数", example = "800")
    private Long outputTokens;

    @Schema(description = "合计 Token 数", example = "920")
    private Long totalTokens;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}