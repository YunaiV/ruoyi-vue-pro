package cn.iocoder.yudao.module.survey.dal.dataobject.webhook;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 问卷 Webhook 投递日志 DO
 *
 * @author 芋道源码
 */
@TableName("survey_webhook_log")
@KeySequence("survey_webhook_log_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyWebhookLogDO extends TenantBaseDO {

    /**
     * {@link #responseBody} 的最大长度
     */
    public static final Integer RESPONSE_BODY_MAX_LENGTH = 1000;
    /**
     * {@link #errorMessage} 的最大长度
     */
    public static final Integer ERROR_MESSAGE_MAX_LENGTH = 500;

    /**
     * 投递编号
     */
    @TableId
    private Long id;
    /**
     * 问卷编号
     *
     * 关联 {@link SurveyDO#getId()}
     */
    private Long surveyId;
    /**
     * 订阅配置 ID
     *
     * 对应 {@link SurveyDO#getWebhooks()} 中的 id
     */
    private String webhookId;
    /**
     * 渠道预设
     *
     * 枚举 {@link SurveyWebhookPresetEnum}
     */
    private Integer preset;
    /**
     * 事件类型
     *
     * 枚举 {@link SurveyWebhookEventEnum}
     */
    private Integer eventType;
    /**
     * 关联答卷编号
     *
     * 关联 {@link SurveyAnswerDO#getId()}
     */
    private Long answerId;
    /**
     * 请求地址
     */
    private String requestUrl;
    /**
     * 请求体
     */
    private String requestBody;
    /**
     * 状态
     *
     * 枚举 {@link SurveyWebhookLogStatusEnum}
     */
    private Integer status;
    /**
     * HTTP 状态码
     */
    private Integer httpStatus;
    /**
     * 已发送次数
     */
    private Integer sendCount;
    /**
     * 下次补偿重试时间
     */
    private LocalDateTime nextRetryTime;
    /**
     * HTTP 响应结果
     */
    private String responseBody;
    /**
     * 错误信息
     */
    private String errorMessage;
    /**
     * 最后发送时间
     */
    private LocalDateTime lastSendTime;

}
