package cn.iocoder.yudao.module.survey.service.webhook.bo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

/**
 * 已签名的 Webhook 请求
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class SurveyWebhookRequestBuildRespBO {

    /**
     * 地址
     */
    private String url;
    /**
     * 请求头
     */
    private Map<String, String> headers;
    /**
     * 请求体
     */
    private String body;

}
