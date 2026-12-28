package cn.iocoder.yudao.module.survey.controller.admin.open.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

import java.util.Map;

@Schema(description = "管理后台 - 公开查询 Request VO")
@Data
public class SurveyPublicQueryReqVO {

    @Schema(description = "查询码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH_a1b2c3d4e5")
    @NotBlank(message = "查询码不能为空")
    @Size(max = 64, message = "查询码不正确")
    private String queryCode;

    @Schema(description = "查询密码", example = "123456")
    @Size(max = 32, message = "查询密码长度不能超过 32 个字符")
    @ToString.Exclude
    private String password;

    @Schema(description = "条件值，键为题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    @NotNull(message = "查询条件不能为空")
    @ToString.Exclude
    private Map<String, Object> conditions;

}
