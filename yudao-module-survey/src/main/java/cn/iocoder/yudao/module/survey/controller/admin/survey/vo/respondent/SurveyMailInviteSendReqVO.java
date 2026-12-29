package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷邮件邀请 Request VO")
@Data
public class SurveyMailInviteSendReqVO {

    /**
     * 收件范围：未填写的内部员工
     */
    public static final String RANGE_INTERNAL_UNFILLED = "INTERNAL_UNFILLED";
    /**
     * 收件范围：未填写的外部白名单
     */
    public static final String RANGE_WHITELIST_UNFILLED = "WHITELIST_UNFILLED";
    /**
     * 收件范围：手工填写邮箱
     */
    public static final String RANGE_MANUAL = "MANUAL";

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "收件范围：INTERNAL_UNFILLED 内部未填，WHITELIST_UNFILLED 白名单未填，MANUAL 手工填写",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "MANUAL")
    @NotEmpty(message = "收件范围不能为空")
    @Pattern(regexp = "INTERNAL_UNFILLED|WHITELIST_UNFILLED|MANUAL", message = "收件范围不正确")
    private String range;

    @Schema(description = "邮箱列表，手工填写时必填", example = "[\"test@example.com\"]")
    private List<String> mails;

}
