package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 模型供应商连通测试 Response VO")
@Data
public class AiModelProviderConnectRespVO {

    @Schema(description = "是否连通", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean connectable;

    @Schema(description = "HTTP 状态码，未获得可信状态码时为空", example = "200")
    private Integer httpCode;

    @Schema(description = "结果说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "连通正常")
    private String message;

    @Schema(description = "耗时，单位：毫秒", example = "320")
    private Long elapsedMs;

}
