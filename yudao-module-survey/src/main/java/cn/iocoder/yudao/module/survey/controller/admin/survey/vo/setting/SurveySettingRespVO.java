package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 问卷投放设置 Response VO")
@Data
public class SurveySettingRespVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long surveyId;

    @Schema(description = "访问模式，参见 SurveyAccessModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer accessMode;

    @Schema(description = "内部投放范围，参见 SurveyRespondentScopeEnum 枚举；非内部员工模式为空", example = "1")
    private Integer respondentScope;

    @Schema(description = "每人限填次数，为空表示不限", example = "1")
    private Integer perRespondentLimit;

    @Schema(description = "收集开始时间")
    private LocalDateTime startTime;

    @Schema(description = "收集截止时间")
    private LocalDateTime endTime;

    @Schema(description = "回收上限，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000")
    private Integer maxAnswerCount;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "收集设置", requiredMode = Schema.RequiredMode.REQUIRED)
    private Collect collect;

    @Schema(description = "投放渠道", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Channel> channels;

    @Schema(description = "Webhook 列表，只读权限时为空")
    private List<Webhook> webhooks;

    @Schema(description = "公开查询列表，只读权限时为空")
    private List<ShareQuery> shareQueries;

    @Schema(description = "开放数据同步 API，只读权限时为空")
    private SyncApi syncApi;

    @Schema(description = "公开统计报表，只读权限时为空")
    private ReportShare reportShare;

    @Schema(description = "测评设置")
    private SurveyEvaluationConfig evaluation;

    /**
     * 枚举 {@link SurveyPermissionLevelEnum}
     */
    @Schema(description = "当前用户的权限级别，参见 SurveyPermissionLevelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer permissionLevel;

    @Schema(description = "当前租户是否已配置微信公众号", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean wechatMpConfigured;

    @Schema(description = "收集设置")
    @Data
    public static class Collect {

        @Schema(description = "是否已设置访问密码", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean hasPassword;

        @Schema(description = "IP 限次周期，参见 SurveyIpLimitPeriodEnum 枚举；不限次时为空", example = "3")
        private Integer ipLimitPeriod;

        @Schema(description = "IP 限次次数，为空表示不限次", example = "1")
        private Integer ipLimitCount;

        @Schema(description = "设备限次周期，参见 SurveyIpLimitPeriodEnum 枚举；不限次时为空", example = "3")
        private Integer deviceLimitPeriod;

        @Schema(description = "设备限次次数，为空表示不限次", example = "1")
        private Integer deviceLimitCount;

        @Schema(description = "是否开启滑块验证", example = "false")
        private Boolean captchaEnabled;

        @Schema(description = "同一 IP 提交达到该次数后才触发滑块验证，为空表示每次提交都验证", example = "1")
        private Integer captchaAfterCount;

        @Schema(description = "是否仅允许在微信内填写", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean wechatOnly;

        @Schema(description = "是否开启微信授权填报", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean wechatAuthEnabled;

        @Schema(description = "微信号限次周期，参见 SurveyIpLimitPeriodEnum 枚举；不限次时为空", example = "3")
        private Integer wechatLimitPeriod;

        @Schema(description = "微信号限次次数，为空表示不限次", example = "1")
        private Integer wechatLimitCount;

        @Schema(description = "微信分享标题，为空表示使用问卷标题", example = "邀您填写客户满意度调查")
        private String wechatShareTitle;

        @Schema(description = "微信分享描述，为空表示使用问卷说明", example = "只需 3 分钟")
        private String wechatShareDesc;

        @Schema(description = "微信分享图标地址，为空表示使用默认图标", example = "https://www.iocoder.cn/share.png")
        private String wechatShareImage;

        @Schema(description = "停止收集提示", example = "问卷已停止收集")
        private String closedMessage;

        @Schema(description = "是否开启提交前二次确认", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean submitConfirmEnabled;

        @Schema(description = "提交前确认提示语，为空表示使用默认提示语", example = "确认提交答卷吗？")
        private String submitConfirmMessage;

        @Schema(description = "结果页类型，参见 SurveyResultTypeEnum 枚举", example = "0")
        private Integer resultType;

        @Schema(description = "感谢语，支持富文本", example = "感谢您的参与")
        private String resultMessage;

        @Schema(description = "结果页配图地址", example = "https://www.iocoder.cn/thanks.png")
        private String resultImageUrl;

        @Schema(description = "跳转地址", example = "https://www.iocoder.cn")
        private String redirectUrl;

        @Schema(description = "跳转时，是否携带答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean redirectWithAnswerId;

        @Schema(description = "是否邮件通知负责人", example = "true")
        private Boolean ownerMailEnabled;

        @Schema(description = "额外通知邮箱，为空表示只通知负责人", example = "[\"test@iocoder.cn\"]")
        private List<String> notifyEmails;

        @Schema(description = "是否允许云端暂存续填", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean tempSaveEnabled;

        @Schema(description = "再次填写时，是否自动回填上次提交的答卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean fillLastAnswer;

        @Schema(description = "答题限时，单位：分钟；为空表示不限时", example = "30")
        private Integer answerTimeLimit;

        @Schema(description = "最短答题时长，单位：秒；为空表示不限", example = "60")
        private Integer minAnswerDuration;

        @Schema(description = "是否开启切屏监测", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean switchScreenMonitorEnabled;

        @Schema(description = "允许切屏的次数，达到后自动交卷；为空表示只记录与提醒", example = "3")
        private Integer maxSwitchScreenCount;

        @Schema(description = "是否开启答卷审核", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean auditEnabled;

        @Schema(description = "是否开启签到核销", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean checkInEnabled;

        @Schema(description = "每周可填的星期，1 至 7 对应周一至周日；为空表示每天可填", example = "[1, 2, 3, 4, 5]")
        private List<Integer> allowedWeekdays;

        @Schema(description = "每日可填的开始时间，HH:mm 格式；为空表示全天可填", example = "09:00")
        private String dailyStartTime;

        @Schema(description = "每日可填的结束时间，HH:mm 格式；为空表示全天可填", example = "18:00")
        private String dailyEndTime;

        @Schema(description = "Word 套打模板地址；为空表示没有上传", example = "https://www.iocoder.cn/print.docx")
        private String wordPrintTemplateUrl;

        @Schema(description = "Word 套打模板的原文件名；为空表示没有上传", example = "报名表.docx")
        private String wordPrintTemplateName;

    }

    @Schema(description = "投放渠道")
    @Data
    public static class Channel {

        @Schema(description = "渠道码", requiredMode = Schema.RequiredMode.REQUIRED, example = "wechat")
        private String code;

        @Schema(description = "渠道名", requiredMode = Schema.RequiredMode.REQUIRED, example = "公众号")
        private String name;

        @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean enabled;

        @Schema(description = "累计有效答卷数，匿名问卷不返回", example = "128")
        private Long answerCount;

    }

    @Schema(description = "Webhook")
    @Data
    public static class Webhook {

        @Schema(description = "Webhook 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "a1b2c3")
        private String id;

        @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "推送到 CRM")
        private String name;

        @Schema(description = "渠道预设，参见 SurveyWebhookPresetEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        private Integer preset;

        @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean enabled;

        @Schema(description = "订阅事件，参见 SurveyWebhookEventEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "[0]")
        private List<Integer> events;

        @Schema(description = "请求方式，参见 SurveyWebhookMethodEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "POST")
        private String method;

        @Schema(description = "推送地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/webhook")
        private String url;

        @Schema(description = "签名密钥；未设置时为空", example = "SEC123456")
        private String secret;

    }

    @Schema(description = "公开查询")
    @Data
    public static class ShareQuery {

        @Schema(description = "查询码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH_a1b2c3d4e5")
        private String queryCode;

        @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "报名查询")
        private String name;

        @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean enabled;

        @Schema(description = "是否已设置查询密码", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean hasPassword;

        @Schema(description = "开始时间")
        private LocalDateTime startTime;

        @Schema(description = "结束时间")
        private LocalDateTime endTime;

        @Schema(description = "查询条件题", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"q1\"]")
        private List<String> conditionKeys;

        @Schema(description = "字段权限，Key 为题目 Key，Value 参见 SurveyShareQueryFieldPermissionEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":1}")
        private Map<String, Integer> fields;

        @Schema(description = "是否允许自助修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean allowUpdate;

    }

    @Schema(description = "开放数据同步 API")
    @Data
    public static class SyncApi {

        @Schema(description = "是否开启", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean enabled;

        @Schema(description = "密钥，尚未生成时为空", example = "9f8e7d6c5b4a39281706f5e4d3c28a6f")
        private String apiKey;

    }

    @Schema(description = "公开统计报表")
    @Data
    public static class ReportShare {

        @Schema(description = "是否开启", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean enabled;

        @Schema(description = "访问密码，为空表示无需密码", example = "123456")
        private String password;

    }

}
