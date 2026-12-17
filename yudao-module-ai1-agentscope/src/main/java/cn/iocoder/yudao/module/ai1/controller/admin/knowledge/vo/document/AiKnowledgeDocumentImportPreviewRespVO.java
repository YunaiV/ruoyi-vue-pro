package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库文档导入预览 Response VO")
@Data
public class AiKnowledgeDocumentImportPreviewRespVO {

    @Schema(description = "文档名称", example = "三方登陆")
    private String name;

    @Schema(description = "文档 URL", example = "https://doc.iocoder.cn")
    private String url;

    @Schema(description = "处理结果，参见 AiKnowledgeDocumentImportResultEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer result;

    @Schema(description = "是否重复", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean duplicated;

    @Schema(description = "重复类型，参见 AiKnowledgeDocumentDuplicateTypeEnum 枚举", example = "1")
    private Integer duplicateType;

    @Schema(description = "命中的已有文档编号", example = "1024")
    private Long matchedDocumentId;

    @Schema(description = "命中的已有文档名称", example = "三方登陆")
    private String matchedDocumentName;

    @Schema(description = "解析文本的 SHA-256", example = "e3b0c442...")
    private String contentHash;

    @Schema(description = "预解析失败的原因；失败时不影响提交，提交后该文档会标记为处理失败", example = "文档加载失败!")
    private String parseError;

    @Schema(description = "本次预览实际使用的去重策略，参见 AiKnowledgeDedupStrategyEnum 枚举；提交时作为 expectedDedupStrategy 带回", example = "2")
    private Integer dedupStrategy;

    @Schema(description = "本次预览实际使用的冲突动作，参见 AiKnowledgeDedupActionEnum 枚举；提交时作为 expectedDedupAction 带回", example = "1")
    private Integer dedupAction;

    @Schema(description = "面向用户的提示", requiredMode = Schema.RequiredMode.REQUIRED, example = "文件名与已有文档重复，将被跳过")
    private String message;

}
