package cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.image;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库文档图片 Response VO")
@Data
public class AiKnowledgeDocumentImageRespVO {

    @Schema(description = "图片编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "知识库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long knowledgeId;

    @Schema(description = "文档编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long documentId;

    @Schema(description = "文档内顺序，从 1 开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "来源页码，从 1 开始；PPTX 为幻灯片序号，无可靠分页时为空", example = "3")
    private Integer pageNo;

    @Schema(description = "完整图注", example = "图 5 合格证列表")
    private String caption;

    @Schema(description = "图号", example = "图 5")
    private String figureNo;

    @Schema(description = "图题", example = "合格证列表")
    private String figureTitle;

    @Schema(description = "所属章节标题", example = "2.3 证照管理")
    private String sectionTitle;

    @Schema(description = "关联的图片检索分段编号", example = "4096")
    private Long chunkId;

    @Schema(description = "OCR 识别文本", example = "发票金额：100.00 元")
    private String ocrText;

    @Schema(description = "图片临时访问地址（私有存储为预签名地址，有时效）", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/ai/knowledge/1.png")
    private String url;

}
