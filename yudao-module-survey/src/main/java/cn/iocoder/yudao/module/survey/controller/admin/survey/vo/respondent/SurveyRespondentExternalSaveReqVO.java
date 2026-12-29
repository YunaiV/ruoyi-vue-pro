package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 问卷外部填报对象新增/修改 Request VO")
@Data
public class SurveyRespondentExternalSaveReqVO {

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "凭证；新增时留空自动生成，修改时留空表示不变，匿名问卷不能修改",
            example = "13800000000")
    @Size(max = 128, message = "凭证长度不能超过 128 个字符")
    private String extKey;

    @Schema(description = "姓名", example = "张三")
    @Size(max = 50, message = "姓名长度不能超过 50 个字符")
    private String extName;

    @Schema(description = "邮箱", example = "test@example.com")
    @Size(max = 128, message = "邮箱长度不能超过 128 个字符")
    private String extEmail;

}
