package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 模型 Response VO")
@Data
public class AiModelRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2630")
    private Long id;

    @Schema(description = "模型供应商编号", example = "22042")
    private Long providerId;

    @Schema(description = "模型名字", example = "DeepSeek V4 Pro")
    private String name;

    @Schema(description = "模型简介", example = "通用推荐")
    private String description;

    @Schema(description = "模型图标地址", example = "https://www.iocoder.cn/suno.png")
    private String iconUrl;

    @Schema(description = "模型标识", example = "deepseek-v4-pro")
    private String model;

    @Schema(description = "模型平台，参见 AiPlatformEnum 枚举", example = "OPENAI")
    private String platform;

    @Schema(description = "模型类型，参见 AiModelTypeEnum 枚举", example = "1")
    private Integer type;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    private Integer status;

    @Schema(description = "温度参数", example = "1")
    private Double temperature;

    @Schema(description = "核采样参数 Top-P", example = "0.9")
    private Double topP;

    @Schema(description = "Top-K 候选词采样参数", example = "40")
    private Integer topK;

    @Schema(description = "上下文窗口 Token 数", example = "128000")
    private Integer contextTokens;

    @Schema(description = "输出 Token 上限", example = "16384")
    private Integer maxOutputTokens;

    @Schema(description = "输入模态数组，参见 AiModelInputModalityEnum 枚举", example = "[\"text\", \"image\"]")
    private List<String> inputModalities;

    @Schema(description = "思考配置", example = "{\"levels\":[{\"level\":\"off\",\"options\":{\"thinking\":{\"type\":\"disabled\"}}}],\"defaultLevel\":\"off\"}")
    private AiModelSaveReqVO.ReasoningConfig reasoningConfig;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
