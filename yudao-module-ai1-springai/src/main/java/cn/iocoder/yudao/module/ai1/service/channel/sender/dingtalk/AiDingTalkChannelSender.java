package cn.iocoder.yudao.module.ai1.service.channel.sender.dingtalk;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiWebhookChannelConfig;
import cn.iocoder.yudao.module.ai1.enums.channel.AiChannelTypeEnum;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiAbstractWebhookChannelSender;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiChannelSendResult;
import cn.iocoder.yudao.module.ai1.util.AiChannelUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 钉钉群自定义机器人的发送器
 *
 * @author 芋道源码
 */
@Component
public class AiDingTalkChannelSender extends AiAbstractWebhookChannelSender {

    @Override
    public Integer getType() {
        return AiChannelTypeEnum.DING_TALK.getType();
    }

    @Override
    protected boolean isSecretSupported() {
        return true;
    }

    @Override
    protected int getTextMaxBytes() {
        return 18_000; // 钉钉要求请求体不超过 20000 字节，留出余量
    }

    @Override
    protected String buildUrl(AiWebhookChannelConfig config) {
        String url = config.getWebhookUrl();
        if (StrUtil.isEmpty(config.getSecret())) {
            return url;
        }
        // 开启加签时，时间戳（毫秒）与签名放在地址里
        long timestamp = System.currentTimeMillis();
        return url + (url.contains("?") ? "&" : "?") + "timestamp=" + timestamp
                + "&sign=" + AiChannelUtils.signDingTalk(timestamp, config.getSecret());
    }

    @Override
    protected Map<String, Object> buildBody(AiWebhookChannelConfig config, String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msgtype", "text");
        body.put("text", MapUtil.of("content", text));
        return body;
    }

    @Override
    protected AiChannelSendResult parseResult(JsonNode json, AiWebhookChannelConfig config) {
        return parseResult(json, config, "errcode", "errmsg");
    }

}
