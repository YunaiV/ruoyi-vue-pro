package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkStrategyEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库文档分段规则 Request VO（联动校验在 Service 中完成）")
@Data
public class AiKnowledgeChunkRuleReqVO {

    @Schema(description = "分段方式，参见 AiKnowledgeChunkStrategyEnum 枚举，缺省 1", example = "1")
    @InEnum(AiKnowledgeChunkStrategyEnum.class)
    private Integer chunkStrategy;

    @Schema(description = "分段的最大 Token 数", example = "800")
    @Min(value = 1, message = "分段的最大 Token 数不能小于 1")
    @Max(value = 100000, message = "分段的最大 Token 数不能大于 100000")
    private Integer chunkMaxTokens;

    @Schema(description = "分段重叠 Token 数，空值按切分器默认", example = "50")
    @Min(value = 0, message = "分段重叠不能小于 0")
    private Integer chunkOverlapTokens;

    @Schema(description = "分隔符（单个字面量，允许换行），按分隔符时必填", example = "\n\n")
    @Size(max = 255, message = "分隔符不能超过 255 个字符")
    private String delimiter;

    @Schema(description = "正则表达式（Java 正则语法），正则时必填", example = "(?m)^#{1,3} ")
    @Size(max = 200, message = "正则不能超过 200 个字符")
    private String chunkRegex;

    @Schema(description = "智能分段使用的对话模型编号，智能时必填", example = "1")
    private Long chunkModelId;

}
