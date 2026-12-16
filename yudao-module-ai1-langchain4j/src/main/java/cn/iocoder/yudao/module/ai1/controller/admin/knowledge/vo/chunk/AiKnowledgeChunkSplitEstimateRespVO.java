package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库智能分段调用预估 Response VO")
@Data
public class AiKnowledgeChunkSplitEstimateRespVO {

    @Schema(description = "预计调用分段模型的次数；非智能分段为 0。调用按所选模型计费，重新分段会再次调用", example = "3")
    private Integer estimatedModelCalls;

}
