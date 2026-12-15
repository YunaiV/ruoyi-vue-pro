package cn.iocoder.yudao.module.ai1.service.channel.sender.wecom;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiWebhookChannelConfig;
import cn.iocoder.yudao.module.ai1.enums.channel.AiChannelTypeEnum;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiAbstractWebhookChannelSender;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiChannelSendResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 企业微信群机器人的发送器
 *
 * @author 芋道源码
 */
@Component
public class AiWeComChannelSender extends AiAbstractWebhookChannelSender {

    @Override
    public Integer getType() {
        return AiChannelTypeEnum.WE_COM.getType();
    }

    @Override
    protected boolean isSecretSupported() {
        return false; // 企业微信群机器人没有加签，令牌在地址的 key 参数里
    }

    @Override
    protected int getTextMaxBytes() {
        return 2048; // 企业微信要求文本内容不超过 2048 字节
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
