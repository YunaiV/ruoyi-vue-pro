package cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库新增/修改 Request VO")
@Data
public class AiKnowledgeSaveReqVO {

    @Schema(description = "编号", example = "1204")
    private Long id;

    @Schema(description = "知识库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "ruoyi-vue-pro 用户指南")
    @NotBlank(message = "知识库名称不能为空")
    @Size(max = 100, message = "知识库名称不能超过 100 个字符")
    private String name;

    @Schema(description = "知识库描述", example = "存储 ruoyi-vue-pro 操作文档")
    @Size(max = 500, message = "知识库描述不能超过 500 个字符")
    private String description;

    @Schema(description = "头像", example = "https://www.iocoder.cn/avatar.png")
    @Size(max = 512, message = "头像地址不能超过 512 个字符")
    private String avatar;

    @Schema(description = "向量模型编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "向量模型不能为空")
    private Long embeddingModelId;

    @Schema(description = "重排模型编号，为空表示不重排", example = "2")
    private Long rerankModelId;

    @Schema(description = "图片文字识别（OCR）模型编号", example = "3")
    private Long ocrModelId;

    @Schema(description = "检索模式，参见 AiKnowledgeRetrievalModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "VECTOR")
    @NotBlank(message = "检索模式不能为空")
    @InEnum(AiKnowledgeRetrievalModeEnum.class)
    private String retrievalMode;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "是否启用不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "检索配置", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "检索配置不能为空")
    @Valid
    private SearchConfig searchConfig;

    @Schema(description = "解析配置")
    @Valid
    private ParseConfig parseConfig;

    @Schema(description = "上传去重配置")
    @Valid
    private DedupConfig dedupConfig;

    @Schema(description = "检索配置：召回测试请求中同一类型，字段全部可空，逐字段回落到库配置")
    @Data
    public static class SearchConfig {

        @Schema(description = "返回条数（保存时必填）", example = "5")
        @Min(value = 1, message = "topK 不能小于 1")
        @Max(value = 100, message = "topK 不能大于 100")
        private Integer topK;

        @Schema(description = "相似度阈值，0 表示不过滤；只过滤向量路", example = "0.5")
        @DecimalMin(value = "0", message = "相似度阈值不能小于 0")
        @DecimalMax(value = "1", message = "相似度阈值不能大于 1")
        private Double similarityThreshold;

        @Schema(description = "邻近分段数，前后各取 N 段，0 为不扩展", example = "0")
        @Min(value = 0, message = "邻近分段数不能小于 0")
        @Max(value = 3, message = "邻近分段数不能大于 3")
        private Integer neighborChunkCount;

        @Schema(description = "每路召回候选上限，空值由 Top K 推导", example = "20")
        @Min(value = 1, message = "召回候选数不能小于 1")
        @Max(value = 500, message = "召回候选数不能大于 500")
        private Integer recallCandidateCount;

        @Schema(description = "融合策略，参见 AiKnowledgeFusionStrategyEnum 枚举", example = "1")
        @InEnum(AiKnowledgeFusionStrategyEnum.class)
        private Integer fusionStrategy;

        @Schema(description = "RRF 平滑常数", example = "60")
        @Min(value = 1, message = "RRF K 不能小于 1")
        @Max(value = 200, message = "RRF K 不能大于 200")
        private Integer rrfK;

        @Schema(description = "向量权重（加权融合）", example = "0.5")
        @DecimalMin(value = "0", message = "向量权重不能小于 0")
        @DecimalMax(value = "1", message = "向量权重不能大于 1")
        private Double denseWeight;

        @Schema(description = "送入重排的候选数", example = "20")
        @Min(value = 1, message = "重排候选数不能小于 1")
        @Max(value = 200, message = "重排候选数不能大于 200")
        private Integer rerankCandidateCount;

    }

    @Schema(description = "解析配置")
    @Data
    public static class ParseConfig {

        @Schema(description = "解析引擎，参见 AiKnowledgeParseEngineEnum 枚举", example = "1")
        @InEnum(AiKnowledgeParseEngineEnum.class)
        private Integer engine;

        @Schema(description = "扫描页 OCR（仅 Docling）", example = "true")
        private Boolean ocrEnabled;

        @Schema(description = "表格结构识别（仅 Docling）", example = "true")
        private Boolean tableStructureEnabled;

        @Schema(description = "提取图片，缺省 true", example = "true")
        private Boolean imageExtractEnabled;

        @Schema(description = "图片文字识别，缺省 false", example = "false")
        private Boolean imageOcrEnabled;

    }

    @Schema(description = "上传去重配置")
    @Data
    public static class DedupConfig {

        @Schema(description = "去重策略，参见 AiKnowledgeDedupStrategyEnum 枚举", example = "2")
        @InEnum(AiKnowledgeDedupStrategyEnum.class)
        private Integer strategy;

        @Schema(description = "冲突动作，参见 AiKnowledgeDedupActionEnum 枚举", example = "0")
        @InEnum(AiKnowledgeDedupActionEnum.class)
        private Integer action;

    }

}
