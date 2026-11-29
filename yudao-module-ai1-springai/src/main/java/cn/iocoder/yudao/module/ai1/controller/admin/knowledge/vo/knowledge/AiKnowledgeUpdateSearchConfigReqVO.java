package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.knowledge;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库保存检索配置（召回测试“保存为库配置”）Request VO")
@Data
public class AiKnowledgeUpdateSearchConfigReqVO {

    @Schema(description = "知识库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1204")
    @NotNull(message = "知识库编号不能为空")
    private Long id;

    @Schema(description = "检索配置，与库配置逐字段合并", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "检索配置不能为空")
    @Valid
    private AiKnowledgeSaveReqVO.SearchConfig searchConfig;

    @Schema(description = "重排模型编号，为空表示关闭重排", example = "2")
    private Long rerankModelId;

}
