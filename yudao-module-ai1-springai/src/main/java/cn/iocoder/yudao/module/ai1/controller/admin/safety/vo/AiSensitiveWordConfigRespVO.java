package cn.iocoder.yudao.module.ai1.controller.admin.safety.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 敏感词配置 Response VO")
@Data
public class AiSensitiveWordConfigRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "分类，字典 ai1_sensitive_word_category", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer category;

    @Schema(description = "配置名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "商业机密保护")
    private String name;

    @Schema(description = "描述", example = "防止泄露价格底线与客户名单")
    private String description;

    @Schema(description = "敏感词", example = "[\"底价\", \"成本价\"]")
    private List<String> words;

    @Schema(description = "命中动作，参见 AiSensitiveWordActionEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer action;

    @Schema(description = "替换文本", example = "***")
    private String replacement;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
