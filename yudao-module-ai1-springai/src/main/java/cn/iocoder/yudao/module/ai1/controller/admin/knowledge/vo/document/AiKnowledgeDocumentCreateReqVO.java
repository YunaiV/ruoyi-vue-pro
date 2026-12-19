package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDocumentSourceEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.URL;

@Schema(description = "管理后台 - AI 知识库文档的创建 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeDocumentCreateReqVO extends AiKnowledgeChunkRuleReqVO {

    @Schema(description = "知识库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1204")
    @NotNull(message = "知识库编号不能为空")
    private Long knowledgeId;

    @Schema(description = "文档名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "三方登陆")
    @NotBlank(message = "文档名称不能为空")
    @Size(max = 255, message = "文档名称不能超过 255 个字符")
    private String name;

    @Schema(description = "文档 URL", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://doc.iocoder.cn")
    @NotBlank(message = "文档 URL 不能为空")
    @Size(max = 1024, message = "文档 URL 不能超过 1024 个字符")
    @URL(message = "文档 URL 格式不正确")
    private String url;

    @Schema(description = "导入方式，参见 AiKnowledgeDocumentSourceEnum 枚举，缺省 10", example = "10")
    @InEnum(AiKnowledgeDocumentSourceEnum.class)
    private Integer source;

    @Schema(description = "文件格式", example = "pdf")
    private String fileType;

    @Schema(description = "原文件字节数", example = "1024")
    private Long fileSize;

}
