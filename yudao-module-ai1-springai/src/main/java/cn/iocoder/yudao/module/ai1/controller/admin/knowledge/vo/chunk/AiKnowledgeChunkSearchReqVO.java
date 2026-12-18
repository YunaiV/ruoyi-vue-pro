package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.knowledge.AiKnowledgeSaveReqVO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库召回测试 Request VO")
@Data
public class AiKnowledgeChunkSearchReqVO {

    @Schema(description = "知识库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "知识库编号不能为空")
    private Long knowledgeId;

    @Schema(description = "内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "如何使用这个产品")
    @NotEmpty(message = "内容不能为空")
    private String content;

    @Schema(description = "本次检索参数，字段全部可空，逐字段回落到库配置")
    @Valid
    private AiKnowledgeSaveReqVO.SearchConfig searchConfig;

    @Schema(description = "本次使用的重排模型编号，空值使用库配置", example = "2")
    private Long rerankModelId;

    @Schema(description = "本次使用的检索模式（不保存到库配置），空值使用库配置，参见 AiKnowledgeRetrievalModeEnum 枚举", example = "HYBRID")
    @InEnum(AiKnowledgeRetrievalModeEnum.class)
    private String retrievalMode;

}
