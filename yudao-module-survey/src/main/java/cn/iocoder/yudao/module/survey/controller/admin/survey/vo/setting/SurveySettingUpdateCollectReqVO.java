package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷收集设置更新 Request VO")
@Data
public class SurveySettingUpdateCollectReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "访问模式，参见 SurveyAccessModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "访问模式不能为空")
    @InEnum(value = SurveyAccessModeEnum.class, message = "访问模式必须是 {value}")
    private Integer accessMode;

    @Schema(description = "内部投放范围，参见 SurveyRespondentScopeEnum 枚举；仅内部员工模式使用", example = "1")
    @InEnum(value = SurveyRespondentScopeEnum.class, message = "内部投放范围必须是 {value}")
    private Integer respondentScope;

    @Schema(description = "每人限填次数，为空表示不限", example = "1")
    @Min(value = 1, message = "每人限填次数最小值为 1")
    @Max(value = 1000, message = "每人限填次数最大值为 1000")
    private Integer perRespondentLimit;

    @Schema(description = "收集开始时间")
    private LocalDateTime startTime;

    @Schema(description = "收集截止时间")
    private LocalDateTime endTime;

    @Schema(description = "回收上限，0 或为空表示不限", example = "1000")
    @Min(value = 0, message = "回收上限最小值为 0")
    private Integer maxAnswerCount;

    @Schema(description = "收集设置", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "收集设置不能为空")
    @Valid
    private Collect collect;

    @AssertTrue(message = "开始时间必须早于结束时间")
    @JsonIgnore
    public boolean isTimeValid() {
        return startTime == null || endTime == null || startTime.isBefore(endTime);
    }

    @Schema(description = "收集设置")
    @Data
    public static class Collect {

        @Schema(description = "访问密码，缺省时不修改，空串时清除", example = "123456")
        @Size(max = 32, message = "访问密码长度不能超过 32 个字符")
        private String password;

        @Schema(description = "IP 限次周期，参见 SurveyIpLimitPeriodEnum 枚举；限次时必填", example = "3")
        @InEnum(value = SurveyIpLimitPeriodEnum.class, message = "IP 限次周期必须是 {value}")
        private Integer ipLimitPeriod;

        @Schema(description = "IP 限次次数，为空表示不限次", example = "1")
        @Min(value = 1, message = "IP 限次次数最小值为 1")
        @Max(value = 1000, message = "IP 限次次数最大值为 1000")
        private Integer ipLimitCount;

        @Schema(description = "是否开启滑块验证", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        @NotNull(message = "是否开启滑块验证不能为空")
        private Boolean captchaEnabled;

        @Schema(description = "停止收集提示", example = "问卷已停止收集")
        @Size(max = 2000, message = "停止收集提示长度不能超过 2000 个字符")
        private String closedMessage;

        @Schema(description = "结果页类型，参见 SurveyResultTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        @NotNull(message = "结果页类型不能为空")
        @InEnum(value = SurveyResultTypeEnum.class, message = "结果页类型必须是 {value}")
        private Integer resultType;

        @Schema(description = "感谢语", example = "感谢您的参与")
        @Size(max = 2000, message = "感谢语长度不能超过 2000 个字符")
        private String resultMessage;

        @Schema(description = "跳转地址", example = "https://www.iocoder.cn")
        @Size(max = 500, message = "跳转地址长度不能超过 500 个字符")
        private String redirectUrl;

        @Schema(description = "是否邮件通知负责人", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @NotNull(message = "是否邮件通知负责人不能为空")
        private Boolean ownerMailEnabled;

        @Schema(description = "是否允许云端暂存续填，为空表示关闭；仅内部员工、外部白名单模式生效", example = "false")
        private Boolean tempSaveEnabled;

        @Schema(description = "再次填写时，是否自动回填上次提交的答卷，为空表示关闭；仅内部员工、外部白名单模式的非匿名问卷生效", example = "false")
        private Boolean fillLastAnswer;

        @AssertTrue(message = "请选择 IP 限次周期")
        @JsonIgnore
        public boolean isIpLimitValid() {
            return ipLimitCount == null || ipLimitPeriod != null;
        }

    }

}
