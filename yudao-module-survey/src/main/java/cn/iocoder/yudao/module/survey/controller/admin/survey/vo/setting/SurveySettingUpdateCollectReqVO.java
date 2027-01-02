package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import cn.iocoder.yudao.framework.common.util.date.DateUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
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
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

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

        @Schema(description = "设备限次周期，参见 SurveyIpLimitPeriodEnum 枚举；限次时必填", example = "3")
        @InEnum(value = SurveyIpLimitPeriodEnum.class, message = "设备限次周期必须是 {value}")
        private Integer deviceLimitPeriod;

        @Schema(description = "设备限次次数，为空表示不限次", example = "1")
        @Min(value = 1, message = "设备限次次数最小值为 1")
        @Max(value = SurveyDO.DEVICE_LIMIT_COUNT_MAX, message = "设备限次次数最大值为 {value}")
        private Integer deviceLimitCount;

        @Schema(description = "是否开启滑块验证", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        @NotNull(message = "是否开启滑块验证不能为空")
        private Boolean captchaEnabled;

        @Schema(description = "同一 IP 提交达到该次数后才触发滑块验证，为空表示每次提交都验证；仅开启滑块验证时生效", example = "1")
        @Min(value = 1, message = "滑块验证触发次数最小值为 1")
        @Max(value = SurveyDO.CAPTCHA_AFTER_COUNT_MAX, message = "滑块验证触发次数最大值为 {value}")
        private Integer captchaAfterCount;

        @Schema(description = "是否仅允许在微信内填写，为空表示关闭；内部员工模式不生效", example = "false")
        private Boolean wechatOnly;

        @Schema(description = "是否开启微信授权填报，为空表示关闭；开启时自动开启仅微信内填写，内部员工模式不生效", example = "false")
        private Boolean wechatAuthEnabled;

        @Schema(description = "微信号限次周期，参见 SurveyIpLimitPeriodEnum 枚举；限次时必填", example = "3")
        @InEnum(value = SurveyIpLimitPeriodEnum.class, message = "微信号限次周期必须是 {value}")
        private Integer wechatLimitPeriod;

        @Schema(description = "微信号限次次数，为空表示不限次；仅开启微信授权填报时生效", example = "1")
        @Min(value = 1, message = "微信号限次次数最小值为 1")
        @Max(value = SurveyDO.WECHAT_LIMIT_COUNT_MAX, message = "微信号限次次数最大值为 {value}")
        private Integer wechatLimitCount;

        @Schema(description = "微信分享标题，为空表示使用问卷标题", example = "邀您填写客户满意度调查")
        @Size(max = SurveyDO.WECHAT_SHARE_TITLE_MAX_LENGTH, message = "微信分享标题长度不能超过 {max} 个字符")
        private String wechatShareTitle;

        @Schema(description = "微信分享描述，为空表示使用问卷说明", example = "只需 3 分钟")
        @Size(max = SurveyDO.WECHAT_SHARE_DESC_MAX_LENGTH, message = "微信分享描述长度不能超过 {max} 个字符")
        private String wechatShareDesc;

        @Schema(description = "微信分享图标地址，支持 http(s) 地址或站内路径，为空表示使用默认图标", example = "https://www.iocoder.cn/share.png")
        @Size(max = 1000, message = "微信分享图标地址长度不能超过 1000 个字符")
        private String wechatShareImage;

        @Schema(description = "停止收集提示", example = "问卷已停止收集")
        @Size(max = 2000, message = "停止收集提示长度不能超过 2000 个字符")
        private String closedMessage;

        @Schema(description = "是否开启提交前二次确认，为空表示关闭", example = "false")
        private Boolean submitConfirmEnabled;

        @Schema(description = "提交前确认提示语，为空表示使用默认提示语", example = "确认提交答卷吗？")
        @Size(max = SurveyDO.SUBMIT_CONFIRM_MESSAGE_MAX_LENGTH, message = "提交前确认提示语长度不能超过 {max} 个字符")
        private String submitConfirmMessage;

        @Schema(description = "结果页类型，参见 SurveyResultTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        @NotNull(message = "结果页类型不能为空")
        @InEnum(value = SurveyResultTypeEnum.class, message = "结果页类型必须是 {value}")
        private Integer resultType;

        @Schema(description = "感谢语，支持富文本", example = "感谢您的参与")
        @Size(max = SurveyDO.RESULT_MESSAGE_MAX_LENGTH, message = "感谢语长度不能超过 {max} 个字符")
        private String resultMessage;

        @Schema(description = "结果页配图地址，支持 http(s) 地址或站内路径", example = "https://www.iocoder.cn/thanks.png")
        @Size(max = 1000, message = "结果页配图地址长度不能超过 1000 个字符")
        private String resultImageUrl;

        @Schema(description = "跳转地址", example = "https://www.iocoder.cn")
        @Size(max = 500, message = "跳转地址长度不能超过 500 个字符")
        private String redirectUrl;

        @Schema(description = "跳转时，是否携带答卷编号，为空表示关闭；仅非匿名问卷生效", example = "false")
        private Boolean redirectWithAnswerId;

        @Schema(description = "是否邮件通知负责人", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @NotNull(message = "是否邮件通知负责人不能为空")
        private Boolean ownerMailEnabled;

        @Schema(description = "额外通知邮箱，为空表示只通知负责人；仅开启邮件通知时生效", example = "[\"test@iocoder.cn\"]")
        @Size(max = SurveyDO.NOTIFY_EMAIL_MAX_COUNT, message = "额外通知邮箱不能超过 {max} 个")
        private List<String> notifyEmails;

        @Schema(description = "是否允许云端暂存续填，为空表示关闭；仅内部员工、外部白名单模式，或开启微信授权时生效", example = "false")
        private Boolean tempSaveEnabled;

        @Schema(description = "再次填写时，是否自动回填上次提交的答卷，为空表示关闭；仅内部员工、外部白名单模式，或开启微信授权的非匿名问卷生效", example = "false")
        private Boolean fillLastAnswer;

        @Schema(description = "答题限时，单位：分钟；为空表示不限时", example = "30")
        @Min(value = 1, message = "答题限时最小值为 1 分钟")
        @Max(value = SurveyDO.ANSWER_TIME_LIMIT_MAX, message = "答题限时最大值为 {value} 分钟")
        private Integer answerTimeLimit;

        @Schema(description = "最短答题时长，单位：秒；为空表示不限", example = "60")
        @Min(value = 1, message = "最短答题时长最小值为 1 秒")
        @Max(value = SurveyDO.MIN_ANSWER_DURATION_MAX, message = "最短答题时长最大值为 {value} 秒")
        private Integer minAnswerDuration;

        @Schema(description = "是否开启切屏监测，为空表示关闭", example = "false")
        private Boolean switchScreenMonitorEnabled;

        @Schema(description = "允许切屏的次数，达到后自动交卷；为空表示只记录与提醒，仅开启切屏监测时生效", example = "3")
        @Min(value = 1, message = "允许切屏次数最小值为 1")
        @Max(value = SurveyDO.SWITCH_SCREEN_COUNT_MAX, message = "允许切屏次数最大值为 {value}")
        private Integer maxSwitchScreenCount;

        @Schema(description = "是否开启答卷审核，为空表示关闭", example = "false")
        private Boolean auditEnabled;

        @Schema(description = "是否开启签到核销，为空表示关闭；匿名问卷不支持", example = "false")
        private Boolean checkInEnabled;

        @Schema(description = "每周可填的星期，1 至 7 对应周一至周日；为空表示每天可填", example = "[1, 2, 3, 4, 5]")
        private List<@NotNull(message = "星期不能为空") @Min(value = 1, message = "星期不正确")
        @Max(value = 7, message = "星期不正确") Integer> allowedWeekdays;

        @Schema(description = "每日可填的开始时间，HH:mm 格式；为空表示全天可填", example = "09:00")
        @Pattern(regexp = DateUtils.REGEX_HOUR_MINUTE, message = "每日开始时间格式不正确")
        private String dailyStartTime;

        @Schema(description = "每日可填的结束时间，HH:mm 格式；为空表示全天可填", example = "18:00")
        @Pattern(regexp = DateUtils.REGEX_HOUR_MINUTE, message = "每日结束时间格式不正确")
        private String dailyEndTime;

        @Schema(description = "Word 套打模板地址，缺省时不修改，空串时移除模板", example = "https://www.iocoder.cn/print.docx")
        @Size(max = 1000, message = "Word 套打模板地址长度不能超过 1000 个字符")
        private String wordPrintTemplateUrl;

        @Schema(description = "Word 套打模板的原文件名，随模板地址一起修改", example = "报名表.docx")
        @Size(max = SurveyDO.WORD_PRINT_TEMPLATE_NAME_MAX_LENGTH, message = "Word 套打模板文件名长度不能超过 {max} 个字符")
        private String wordPrintTemplateName;

        @AssertTrue(message = "请选择 IP 限次周期")
        @JsonIgnore
        public boolean isIpLimitValid() {
            return ipLimitCount == null || ipLimitPeriod != null;
        }

        @AssertTrue(message = "设备限次的周期与次数必须同时设置")
        @JsonIgnore
        public boolean isDeviceLimitValid() {
            return (deviceLimitPeriod == null && deviceLimitCount == null)
                    || (deviceLimitPeriod != null && deviceLimitCount != null);
        }

        @AssertTrue(message = "微信号限次的周期与次数必须同时设置")
        @JsonIgnore
        public boolean isWechatLimitValid() {
            return (wechatLimitPeriod == null && wechatLimitCount == null)
                    || (wechatLimitPeriod != null && wechatLimitCount != null);
        }

        @AssertTrue(message = "每日可填时段须同时设置开始与结束时间，且开始时间早于结束时间")
        @JsonIgnore
        public boolean isDailyTimeValid() {
            // HH:mm 格式按字符串比较，结果与时间先后一致
            return (dailyStartTime == null && dailyEndTime == null)
                    || (dailyStartTime != null && dailyEndTime != null && dailyStartTime.compareTo(dailyEndTime) < 0);
        }

        @AssertTrue(message = "最短答题时长必须小于答题限时")
        @JsonIgnore
        public boolean isMinAnswerDurationValid() {
            return answerTimeLimit == null || minAnswerDuration == null || minAnswerDuration < answerTimeLimit * 60;
        }

    }

}
