package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.Set;

@Schema(description = "管理后台 - 问卷催填 Request VO")
@Data
public class SurveyRespondentRemindReqVO {

    /**
     * 催填方式：站内信
     */
    public static final String CHANNEL_NOTIFY = "NOTIFY";
    /**
     * 催填方式：邮件
     */
    public static final String CHANNEL_MAIL = "MAIL";

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "催填方式：NOTIFY 站内信，MAIL 邮件", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"NOTIFY\"]")
    @NotEmpty(message = "催填方式不能为空")
    private Set<@NotNull(message = "催填方式不能为空") @Pattern(regexp = "NOTIFY|MAIL", message = "催填方式不正确") String> channels;

}
