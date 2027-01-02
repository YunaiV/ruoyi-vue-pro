package cn.iocoder.yudao.module.survey.dal.dataobject.survey;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyShareQueryFieldPermissionEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 问卷主档 DO
 *
 * @author 芋道源码
 */
@TableName(value = "survey_survey", autoResultMap = true)
@KeySequence("survey_survey_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyDO extends TenantBaseDO {

    /**
     * 问卷标题的最大长度
     */
    public static final int TITLE_MAX_LENGTH = 200;
    /**
     * 问卷说明的最大长度
     */
    public static final int DESCRIPTION_MAX_LENGTH = 1000;
    /**
     * 答题限时的最大值，单位：分钟
     */
    public static final int ANSWER_TIME_LIMIT_MAX = 1440;
    /**
     * 最短答题时长的最大值，单位：秒
     */
    public static final int MIN_ANSWER_DURATION_MAX = 3600;
    /**
     * 设备限次次数的最大值
     */
    public static final int DEVICE_LIMIT_COUNT_MAX = 1000;
    /**
     * 滑块验证触发次数的最大值
     */
    public static final int CAPTCHA_AFTER_COUNT_MAX = 1000;
    /**
     * 微信号限次次数的最大值
     */
    public static final int WECHAT_LIMIT_COUNT_MAX = 1000;
    /**
     * 微信分享标题的最大长度
     */
    public static final int WECHAT_SHARE_TITLE_MAX_LENGTH = 100;
    /**
     * 微信分享描述的最大长度
     */
    public static final int WECHAT_SHARE_DESC_MAX_LENGTH = 200;
    /**
     * 感谢语的最大长度，包含富文本标签
     */
    public static final int RESULT_MESSAGE_MAX_LENGTH = 5000;
    /**
     * 提交前确认提示语的最大长度
     */
    public static final int SUBMIT_CONFIRM_MESSAGE_MAX_LENGTH = 200;
    /**
     * 额外通知邮箱的最大数量
     */
    public static final int NOTIFY_EMAIL_MAX_COUNT = 20;
    /**
     * 允许切屏次数的最大值
     */
    public static final int SWITCH_SCREEN_COUNT_MAX = 99;
    /**
     * Word 套打模板文件名的最大长度
     */
    public static final int WORD_PRINT_TEMPLATE_NAME_MAX_LENGTH = 200;

    /**
     * 问卷编号
     */
    @TableId
    private Long id;
    /**
     * 公开短码
     *
     * 8~10 位安全随机码，全局永不复用
     */
    private String code;
    /**
     * 问卷标题
     */
    private String title;
    /**
     * 问卷简介
     */
    private String description;
    /**
     * 分组编号；NULL 表示未分组
     *
     * 关联 {@link SurveyGroupDO#getId()}
     */
    private Long groupId;
    /**
     * 当前负责人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long ownerId;
    /**
     * 状态
     *
     * 枚举 {@link SurveyStatusEnum}
     */
    private Integer status;
    /**
     * 访问模式
     *
     * 枚举 {@link SurveyAccessModeEnum}
     */
    private Integer accessMode;
    /**
     * 内部投放范围；NULL 表示不适用
     *
     * 枚举 {@link SurveyRespondentScopeEnum}
     */
    private Integer respondentScope;
    /**
     * 每人限填次数；NULL 表示不限次
     */
    private Integer perRespondentLimit;
    /**
     * 收集开始时间；NULL 表示立即开始
     */
    private LocalDateTime startTime;
    /**
     * 收集截止时间；NULL 表示长期有效
     */
    private LocalDateTime endTime;
    /**
     * 最大有效回收总数；0 表示不限制
     */
    private Integer maxAnswerCount;
    /**
     * 是否匿名展示
     *
     * 草稿态生效，发布时固化进版本；存在任意答卷含作废/已删（绕过逻辑删除）后永久不可逆
     */
    private Boolean anonymous;
    /**
     * 草稿定义
     *
     * 题目、逻辑、Piping、外观、测评；发布时写入 {@link SurveyVersionDO#getContent()}
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private SurveySchema content;
    /**
     * 收集设置
     *
     * 只放整读整写的收集、结果、通知配置；参与 SQL 过滤或原子更新的投放配置放在顶层列
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Collect collect;
    /**
     * 投放渠道列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Channel> channels;
    /**
     * Webhook 订阅列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Webhook> webhooks;
    /**
     * 分享查询列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<ShareQuery> shareQueries;
    /**
     * 线上版本号；从 1 开始，NULL 表示尚未发布
     *
     * 关联 {@link SurveyVersionDO#getVersion()}
     */
    private Integer version;
    /**
     * 草稿修订号；从 0 开始，草稿每次修改后加 1
     */
    private Integer draftRevision;
    /**
     * 标签
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> tags;
    /**
     * 正式有效答卷数
     *
     * 仅统计 {@link SurveyAnswerStatusEnum#VALID} 的答卷
     */
    private Integer answerCount;
    /**
     * 累计浏览数
     */
    private Integer viewCount;

    /**
     * 问卷收集设置
     *
     * @author 芋道源码
     */
    @Data
    public static class Collect {

        /**
         * 访问密码
         */
        private String password;
        /**
         * IP 限次周期
         *
         * 枚举 {@link SurveyIpLimitPeriodEnum}
         */
        private Integer ipLimitPeriod;
        /**
         * IP 限次次数
         *
         * NULL 表示不限次
         */
        private Integer ipLimitCount;
        /**
         * 设备限次周期
         *
         * 枚举 {@link SurveyIpLimitPeriodEnum}
         */
        private Integer deviceLimitPeriod;
        /**
         * 设备限次次数；NULL 表示不限次
         */
        private Integer deviceLimitCount;
        /**
         * 是否开启滑块验证
         */
        private Boolean captchaEnabled;
        /**
         * 同一 IP 提交达到该次数后才触发滑块验证；NULL 表示每次提交都验证
         */
        private Integer captchaAfterCount;
        /**
         * 是否仅允许在微信内填写；内部问卷始终关闭
         */
        private Boolean wechatOnly;
        /**
         * 是否开启微信授权填报；开启时 {@link #wechatOnly} 同时开启
         */
        private Boolean wechatAuthEnabled;
        /**
         * 微信号限次周期，仅开启微信授权填报时生效
         *
         * 枚举 {@link SurveyIpLimitPeriodEnum}
         */
        private Integer wechatLimitPeriod;
        /**
         * 微信号限次次数；NULL 表示不限次
         */
        private Integer wechatLimitCount;
        /**
         * 微信分享标题；NULL 表示使用问卷标题
         */
        private String wechatShareTitle;
        /**
         * 微信分享描述；NULL 表示使用问卷说明
         */
        private String wechatShareDesc;
        /**
         * 微信分享图标地址；NULL 表示使用默认图标
         */
        private String wechatShareImage;
        /**
         * 停止收集提示
         */
        private String closedMessage;
        /**
         * 是否开启提交前二次确认
         */
        private Boolean submitConfirmEnabled;
        /**
         * 提交前确认提示语，纯文本；NULL 表示使用默认提示语
         */
        private String submitConfirmMessage;
        /**
         * 结果页类型
         *
         * 枚举 {@link SurveyResultTypeEnum}
         */
        private Integer resultType;
        /**
         * 感谢语，支持富文本；保存时按白名单清洗
         */
        private String resultMessage;
        /**
         * 结果页配图地址；NULL 表示没有配图
         */
        private String resultImageUrl;
        /**
         * 跳转地址
         */
        private String redirectUrl;
        /**
         * 跳转时，是否携带答卷编号；匿名问卷始终不携带
         */
        private Boolean redirectWithAnswerId;
        /**
         * 是否邮件通知负责人
         */
        private Boolean ownerMailEnabled;
        /**
         * 额外通知邮箱，仅开启邮件通知时生效；NULL 表示只通知负责人
         */
        private List<String> notifyEmails;
        /**
         * 是否允许云端暂存续填
         */
        private Boolean tempSaveEnabled;
        /**
         * 再次填写时，是否自动回填上次提交的答卷
         */
        private Boolean fillLastAnswer;
        /**
         * 答题限时，单位：分钟；NULL 表示不限时
         */
        private Integer answerTimeLimit;
        /**
         * 最短答题时长，单位：秒；NULL 表示不限
         */
        private Integer minAnswerDuration;
        /**
         * 是否开启切屏监测，记录作答期间的切屏次数
         */
        private Boolean switchScreenMonitorEnabled;
        /**
         * 允许切屏的次数，达到后自动交卷，仅开启切屏监测时生效；NULL 表示只记录与提醒
         */
        private Integer maxSwitchScreenCount;
        /**
         * 是否开启答卷审核，开启后新提交的有效答卷为待审核
         */
        private Boolean auditEnabled;
        /**
         * 是否开启签到核销，开启后新提交的有效答卷生成核销码；匿名问卷不支持
         */
        private Boolean checkInEnabled;
        /**
         * 每周可填的星期；1 至 7 对应周一至周日，NULL 表示每天可填
         */
        private List<Integer> allowedWeekdays;
        /**
         * 每日可填的开始时间（HH:mm 格式）；NULL 表示全天可填
         */
        private String dailyStartTime;
        /**
         * 每日可填的结束时间（HH:mm 格式）；NULL 表示全天可填
         */
        private String dailyEndTime;
        /**
         * 是否开启开放数据同步 API
         */
        private Boolean syncApiEnabled;
        /**
         * 开放数据同步 API 密钥；NULL 表示尚未生成
         */
        private String syncApiKey;
        /**
         * 是否开启公开统计报表
         */
        private Boolean reportShareEnabled;
        /**
         * 公开统计报表的访问密码；NULL 表示无需密码
         */
        private String reportSharePassword;
        /**
         * Word 套打模板地址（.docx 格式）；NULL 表示没有上传
         */
        private String wordPrintTemplateUrl;
        /**
         * Word 套打模板的原文件名；NULL 表示没有上传
         */
        private String wordPrintTemplateName;

    }

    /**
     * 问卷投放渠道
     *
     * @author 芋道源码
     */
    @Data
    public static class Channel {

        /**
         * 渠道码，用户自定义渠道的唯一标识（非固定枚举）
         */
        private String code;
        /**
         * 渠道名
         */
        private String name;
        /**
         * 是否启用；NULL 表示启用，停用后携带该渠道码的链接不能再填写
         */
        private Boolean enabled;

    }

    /**
     * Webhook 订阅
     *
     * @author 芋道源码
     */
    @Data
    public static class Webhook {

        /**
         * 订阅编号
         */
        private String id;
        /**
         * 名称
         */
        private String name;
        /**
         * 渠道预设
         *
         * 枚举 {@link SurveyWebhookPresetEnum}
         */
        private Integer preset;
        /**
         * 是否启用
         */
        private Boolean enabled;
        /**
         * 订阅事件
         *
         * 枚举 {@link SurveyWebhookEventEnum}
         */
        private List<Integer> events;
        /**
         * 请求方式；NULL 表示 POST
         *
         * 枚举 {@link SurveyWebhookMethodEnum}
         */
        private String method;
        /**
         * 推送地址
         */
        private String url;
        /**
         * 签名密钥
         */
        private String secret;

    }

    /**
     * 分享查询
     *
     * @author 芋道源码
     */
    @Data
    public static class ShareQuery {

        /**
         * 查询码
         */
        private String queryCode;
        /**
         * 名称
         */
        private String name;
        /**
         * 是否启用
         */
        private Boolean enabled;
        /**
         * 查询密码
         */
        private String password;
        /**
         * 开始时间
         */
        private LocalDateTime startTime;
        /**
         * 结束时间
         */
        private LocalDateTime endTime;
        /**
         * 查询条件题，1 至 3 道
         */
        private List<String> conditionKeys;
        /**
         * 字段权限
         *
         * KEY：题目 Key，VALUE：枚举 {@link SurveyShareQueryFieldPermissionEnum}
         */
        private Map<String, Integer> fields;
        /**
         * 是否允许自助修改
         */
        private Boolean allowUpdate;

    }

}
