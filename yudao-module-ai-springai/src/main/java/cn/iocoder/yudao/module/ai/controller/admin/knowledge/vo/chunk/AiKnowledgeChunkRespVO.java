package cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 知识库文档分段 Response VO")
@Data
public class AiKnowledgeChunkRespVO {

    @Schema(description = "编号", example = "24790")
    private Long id;

    @Schema(description = "知识库编号", example = "24790")
    private Long knowledgeId;

    @Schema(description = "文档编号", example = "24790")
    private Long documentId;

    @Schema(description = "文档名称", example = "产品使用手册")
    private String documentName;

    @Schema(description = "向量库编号", example = "1858496a-1dde-4edf-a43e-0aed08f37f8c")
    private String vectorId;

    @Schema(description = "分段内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "Java 开发手册")
    private String content;

    @Schema(description = "分段内容长度", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Integer contentLength;

    @Schema(description = "token 数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Integer tokens;

    @Schema(description = "召回次数", example = "10")
    private Integer retrievalCount;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;

    @Schema(description = "文档内排序，从 1 开始", example = "1")
    private Integer sort;

    @Schema(description = "原文段落序号，从 0 开始", example = "0")
    private Integer paragraphIndex;

    @Schema(description = "来源，参见 AiKnowledgeChunkSourceEnum 枚举", example = "10")
    private Integer source;

    @Schema(description = "内容哈希（SHA-256）", example = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    private String contentHash;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
