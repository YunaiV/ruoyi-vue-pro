package cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 知识库文档 Response VO")
@Data
public class AiKnowledgeDocumentRespVO {

    @Schema(description = "文档编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "24790")
    private Long id;

    @Schema(description = "知识库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "24790")
    private Long knowledgeId;

    @Schema(description = "文档名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "Java 开发手册")
    private String name;

    @Schema(description = "文档 URL", example = "https://doc.iocoder.cn")
    private String url;

    @Schema(description = "文件格式", example = "pdf")
    private String fileType;

    @Schema(description = "原文件字节数", example = "1024")
    private Long fileSize;

    @Schema(description = "导入方式，参见 AiKnowledgeDocumentSourceEnum 枚举", example = "10")
    private Integer source;

    @Schema(description = "处理状态，参见 AiKnowledgeProcessStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer processStatus;

    @Schema(description = "处理失败消息", example = "文档加载失败!")
    private String processErrorMessage;

    @Schema(description = "最近一次处理耗时，毫秒", example = "1500")
    private Long processDuration;

    @Schema(description = "分段数", example = "10")
    private Integer chunkCount;

    @Schema(description = "图片数", example = "2")
    private Integer imageCount;

    @Schema(description = "页数", example = "20")
    private Integer pageCount;

    @Schema(description = "结构元素数", example = "100")
    private Integer elementCount;

    @Schema(description = "表格数", example = "3")
    private Integer tableCount;

    @Schema(description = "文档内容长度", example = "2048")
    private Integer contentLength;

    @Schema(description = "文档 Token 数量", example = "1024")
    private Integer tokens;

    @Schema(description = "召回次数", example = "10")
    private Integer retrievalCount;

    @Schema(description = "解析文本的 SHA-256", example = "e3b0c442...")
    private String contentHash;

    @Schema(description = "分段方式，参见 AiKnowledgeChunkStrategyEnum 枚举", example = "1")
    private Integer chunkStrategy;

    @Schema(description = "分段最大 Token 数", example = "800")
    private Integer chunkMaxTokens;

    @Schema(description = "分段重叠 Token 数", example = "50")
    private Integer chunkOverlapTokens;

    @Schema(description = "分隔符", example = "\n\n")
    private String delimiter;

    @Schema(description = "分段正则", example = "(?m)^#{1,3} ")
    private String chunkRegex;

    @Schema(description = "智能分段模型编号", example = "1024")
    private Long chunkModelId;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
