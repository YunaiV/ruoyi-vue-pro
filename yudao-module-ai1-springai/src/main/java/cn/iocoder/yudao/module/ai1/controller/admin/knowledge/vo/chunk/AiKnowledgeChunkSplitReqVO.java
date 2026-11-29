package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk;

import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document.AiKnowledgeChunkRuleReqVO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.URL;

@Schema(description = "管理后台 - AI 知识库分段预览 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeChunkSplitReqVO extends AiKnowledgeChunkRuleReqVO {

    @Schema(description = "知识库编号（按该库的解析配置解析）", requiredMode = Schema.RequiredMode.REQUIRED, example = "1204")
    @NotNull(message = "知识库编号不能为空")
    private Long knowledgeId;

    @Schema(description = "文档 URL", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://doc.iocoder.cn")
    @NotBlank(message = "文档 URL 不能为空")
    @URL(message = "文档 URL 格式不正确")
    private String url;

    @Schema(description = "文件格式", example = "pdf")
    private String fileType;

}
