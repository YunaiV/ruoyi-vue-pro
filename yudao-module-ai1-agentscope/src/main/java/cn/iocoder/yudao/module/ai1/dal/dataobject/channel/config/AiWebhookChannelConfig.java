package cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

/**
 * 群机器人 Webhook 渠道的凭证配置：飞书、钉钉、企业微信共用
 *
 * @author 芋道源码
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AiWebhookChannelConfig implements AiChannelConfig {

    /**
     * 群机器人 Webhook 地址；地址本身带有令牌，按密钥对待
     */
    private String webhookUrl;
    /**
     * 加签密钥，只有飞书、钉钉使用；为空表示机器人没有开启加签
     */
    private String secret;

}
