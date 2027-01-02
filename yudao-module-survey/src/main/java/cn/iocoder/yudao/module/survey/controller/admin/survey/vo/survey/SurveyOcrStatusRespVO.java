package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - OCR 服务商配置状态 Response VO")
@Data
public class SurveyOcrStatusRespVO {

    @Schema(description = "是否已配置 OCR 服务商", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean enabled;

    @Schema(description = "客户端编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "mock")
    private String client;

    @Schema(description = "客户端名", requiredMode = Schema.RequiredMode.REQUIRED, example = "Mock 演示模式")
    private String clientName;

}
