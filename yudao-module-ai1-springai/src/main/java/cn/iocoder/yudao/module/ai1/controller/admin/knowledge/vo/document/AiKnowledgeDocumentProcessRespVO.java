package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库文档处理进度 Response VO")
@Data
public class AiKnowledgeDocumentProcessRespVO {

    @Schema(description = "文档编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "处理状态，参见 AiKnowledgeProcessStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer processStatus;

    @Schema(description = "处理失败消息")
    private String processErrorMessage;

    @Schema(description = "最近一次处理耗时，毫秒")
    private Long processDuration;

    @Schema(description = "分段数")
    private Integer chunkCount;

    @Schema(description = "图片数")
    private Integer imageCount;

}
