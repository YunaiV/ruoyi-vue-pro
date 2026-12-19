package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDocumentImportResultEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDocumentSourceEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.URL;

import java.util.List;

@Schema(description = "管理后台 - AI 知识库文档批量创建 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeDocumentCreateListReqVO extends AiKnowledgeChunkRuleReqVO {

    @Schema(description = "知识库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1204")
    @NotNull(message = "知识库编号不能为空")
    private Long knowledgeId;

    @Schema(description = "导入预览时的去重策略，参见 AiKnowledgeDedupStrategyEnum 枚举；取自预览结果；传入时提交会核对，与知识库当前设置不一致则整批不导入、需重新预览", example = "2")
    @InEnum(AiKnowledgeDedupStrategyEnum.class)
    private Integer expectedDedupStrategy;

    @Schema(description = "导入预览时的冲突动作，参见 AiKnowledgeDedupActionEnum 枚举；取自预览结果；传入时提交会核对，与知识库当前设置不一致则整批不导入、需重新预览", example = "1")
    @InEnum(AiKnowledgeDedupActionEnum.class)
    private Integer expectedDedupAction;

    @Schema(description = "文档列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "文档列表不能为空")
    @Valid
    private List<Document> list;

    @Schema(description = "文档")
    @Data
    public static class Document {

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

        @Schema(description = "导入预览时该文件的处理结果，参见 AiKnowledgeDocumentImportResultEnum 枚举；取自预览结果；传入时提交会核对结果与命中的文档，不一致则该文件不导入、需重新预览", example = "3")
        @InEnum(AiKnowledgeDocumentImportResultEnum.class)
        private Integer expectedResult;

        @Schema(description = "导入预览时命中的已有文档编号，取自预览结果；预览没有命中时不传", example = "1024")
        private Long expectedMatchedDocumentId;

    }

}
