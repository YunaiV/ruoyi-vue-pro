package cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - AI 知识库文档预览 Response VO")
@Data
public class AiKnowledgeDocumentPreviewRespVO {

    /**
     * Markdown 来源：Docling 产出
     */
    public static final String MD_SOURCE_DOCLING = "DOCLING";
    /**
     * Markdown 来源：Markdown 源文件的原文（内置解析）
     */
    public static final String MD_SOURCE_ORIGINAL = "ORIGINAL";

    @Schema(description = "文档编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "文档名称", example = "Java 开发手册")
    private String name;

    @Schema(description = "文档 URL", example = "https://doc.iocoder.cn")
    private String url;

    @Schema(description = "文件格式", example = "pdf")
    private String fileType;

    @Schema(description = "预览类型：ORIGINAL、MARKDOWN、SUMMARY", requiredMode = Schema.RequiredMode.REQUIRED, example = "ORIGINAL")
    private String type;

    @Schema(description = "解析后的纯文本（ORIGINAL）", example = "员工手册第一章：考勤制度")
    private String content;

    @Schema(description = "Markdown 内容（MARKDOWN）", example = "# 员工手册\n\n## 考勤制度")
    private String mdContent;

    @Schema(description = "Markdown 来源（MARKDOWN）：DOCLING Docling 产出；ORIGINAL Markdown 源文件原文", example = "ORIGINAL")
    private String mdSource;

    @Schema(description = "Markdown 为空的原因（MARKDOWN）", example = "Docling 未产出 Markdown")
    private String mdEmptyReason;

    @Schema(description = "解析摘要（SUMMARY）")
    private Summary summary;

    @Schema(description = "解析摘要")
    @Data
    public static class Summary {

        @Schema(description = "页数", example = "12")
        private Integer pageCount;

        @Schema(description = "结构元素数", example = "186")
        private Integer elementCount;

        @Schema(description = "表格数", example = "3")
        private Integer tableCount;

        @Schema(description = "图片数", example = "5")
        private Integer imageCount;

        @Schema(description = "分段数", example = "24")
        private Integer chunkCount;

        @Schema(description = "内容长度", example = "18000")
        private Integer contentLength;

        @Schema(description = "Token 数", example = "9600")
        private Integer tokens;

        @Schema(description = "本次处理实际使用的解析配置快照")
        private Map<String, Object> parseSnapshot;

        @Schema(description = "解析器返回的元数据")
        private Map<String, Object> engineMetadata;

        @Schema(description = "自动分段实际选用的切分器；其它分段方式为空", example = "semantic")
        private String splitter;

    }

}
