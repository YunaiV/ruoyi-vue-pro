package cn.iocoder.yudao.module.survey.service.webhook.bo;

import lombok.Data;

// TODO @AI：我们一般是 req、resp bo
/**
 * Webhook 单次发送的结果
 *
 * @author 芋道源码
 */
@Data
public class SurveyWebhookSendResultBO {

    /**
     * 是否成功：HTTP 2xx，群机器人还要求平台返回码为 0
     */
    private Boolean success = false;
    /**
     * HTTP 状态码，连接失败时为空
     */
    private Integer httpStatus;
    /**
     * 平台返回码，仅群机器人
     */
    private String platformCode;
    /**
     * 响应摘要
     */
    private String responseBody;
    /**
     * 错误信息
     */
    private String errorMessage;

}
