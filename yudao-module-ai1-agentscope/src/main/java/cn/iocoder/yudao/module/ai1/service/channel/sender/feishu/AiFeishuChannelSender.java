package cn.iocoder.yudao.module.ai1.service.channel.sender.feishu;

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
 * 飞书群自定义机器人的发送器
 *
 * @author 芋道源码
 */
@Component
public class AiFeishuChannelSender extends AiAbstractWebhookChannelSender {

    @Override
    public Integer getType() {
        return AiChannelTypeEnum.FEISHU.getType();
    }

    @Override
    protected boolean isSecretSupported() {
        return true;
    }

    @Override
    protected int getTextMaxBytes() {
        return 20_000; // 飞书要求请求体不超过 20 KB 左右，留出余量
    }

    @Override
    protected Map<String, Object> buildBody(AiWebhookChannelConfig config, String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        // 开启加签时，时间戳（秒）与签名放在报文里
        if (StrUtil.isNotEmpty(config.getSecret())) {
            long timestamp = System.currentTimeMillis() / 1000;
            body.put("timestamp", String.valueOf(timestamp));
            body.put("sign", AiChannelUtils.signFeishu(timestamp, config.getSecret()));
        }
        body.put("msg_type", "text");
        body.put("content", MapUtil.of("text", text));
        return body;
    }

    @Override
    protected AiChannelSendResult parseResult(JsonNode json, AiWebhookChannelConfig config) {
        // 旧版响应使用 StatusCode / StatusMessage
        if (!json.has("code") && json.has("StatusCode")) {
            return parseResult(json, config, "StatusCode", "StatusMessage");
        }
        return parseResult(json, config, "code", "msg");
    }

}
