package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - AI 模型验证 Response VO")
@Data
@Accessors(chain = true)
public class AiModelTestRespVO {

    @Schema(description = "是否验证通过", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean success;

    @Schema(description = "模型类型，参见 AiModelTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "结果说明，失败时为根因，已脱敏", requiredMode = Schema.RequiredMode.REQUIRED, example = "对话正常")
    private String message;

    @Schema(description = "耗时，单位：毫秒", example = "320")
    private Long elapsedMs;

    @Schema(description = "向量维度，仅嵌入模型", example = "1024")
    private Integer dimension;

}
