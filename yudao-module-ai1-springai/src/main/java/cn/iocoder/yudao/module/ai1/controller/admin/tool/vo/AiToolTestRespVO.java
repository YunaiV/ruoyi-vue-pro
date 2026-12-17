package cn.iocoder.yudao.module.ai1.controller.admin.tool.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 工具试运行 Response VO")
@Data
public class AiToolTestRespVO {

    @Schema(description = "是否执行成功", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean success;

    @Schema(description = "执行结果；失败时为错误信息", example = "{\"status\":\"已发货\"}")
    private String result;

    @Schema(description = "耗时，单位：毫秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Long elapsedMs;

}
