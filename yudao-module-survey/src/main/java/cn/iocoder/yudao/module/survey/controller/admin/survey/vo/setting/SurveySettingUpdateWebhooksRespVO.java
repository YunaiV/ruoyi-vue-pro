package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 问卷 Webhook 更新 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveySettingUpdateWebhooksRespVO {

    @Schema(description = "新生成的签名密钥，仅返回这一次", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Secret> secrets;

    @Schema(description = "签名密钥")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Secret {

        @Schema(description = "Webhook 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "a1b2c3")
        private String id;

        @Schema(description = "签名密钥", requiredMode = Schema.RequiredMode.REQUIRED, example = "9f8e7d")
        private String secret;

    }

}
