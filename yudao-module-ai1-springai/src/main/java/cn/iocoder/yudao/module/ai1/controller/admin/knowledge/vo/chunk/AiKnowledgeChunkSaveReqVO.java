package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - AI 新增/修改知识库分段 Request VO")
@Data
public class AiKnowledgeChunkSaveReqVO {

    @Schema(description = "编号（修改必填）", example = "24790")
    private Long id;

    @Schema(description = "知识库文档编号（新增必填）", example = "1024")
    private Long documentId;

    @Schema(description = "分段内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "Java 开发手册")
    @NotEmpty(message = "分段内容不能为空")
    private String content;

}
