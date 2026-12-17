package cn.iocoder.yudao.module.ai1.service.channel.sender;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiChannelConfig;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiWebhookChannelConfig;
import cn.iocoder.yudao.module.ai1.util.AiChannelUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_CONFIG_INVALID;

/**
 * 群机器人 Webhook 渠道的发送器基类：飞书、钉钉、企业微信都是往 Webhook 地址 POST 一段 JSON，只有报文与加签方式不同
 *
 * @author 芋道源码
 */
@Slf4j
public abstract class AiAbstractWebhookChannelSender implements AiChannelSender {

    /**
     * 请求超时，单位：毫秒
     */
    private static final int TIMEOUT_MILLIS = 10_000;
    /**
     * 最多读取的响应长度，单位：字节
     */
    private static final int RESPONSE_MAX_BYTES = 64 * 1024;
    /**
     * 加签密钥的最大长度
     */
    private static final int SECRET_MAX_LENGTH = 255;

    @Override
    public Class<AiWebhookChannelConfig> getConfigClass() {
        return AiWebhookChannelConfig.class;
    }

    @Override
    public AiWebhookChannelConfig buildConfig(AiChannelConfig channelConfig) {
        AiWebhookChannelConfig config = (AiWebhookChannelConfig) channelConfig;
        AiWebhookChannelConfig result = new AiWebhookChannelConfig();
        result.setWebhookUrl(AiChannelUtils.validateWebhookUrl(config.getWebhookUrl()));
        if (isSecretSupported() && StrUtil.isNotBlank(config.getSecret())) {
            String secret = config.getSecret().trim();
            if (secret.length() > SECRET_MAX_LENGTH) {
                throw exception(CHANNEL_CONFIG_INVALID, "加签密钥长度不能超过 " + SECRET_MAX_LENGTH + " 个字符");
            }
            result.setSecret(secret);
        }
        return result;
    }

    @Override
    public AiChannelSendResult check(String name, AiChannelConfig config) {
        return send(config, null, StrUtil.format("渠道「{}」连接检测：这是一条测试消息", name));
    }

    @Override
    public AiChannelSendResult send(AiChannelConfig channelConfig, String title, String content) {
        AiWebhookChannelConfig config = (AiWebhookChannelConfig) channelConfig;
        String text = AiChannelUtils.truncateUtf8(AiChannelUtils.buildText(title, content), getTextMaxBytes());
        try {
            // 1. 发起请求：不跟随重定向；只读取有限长度的响应
            String body = JsonUtils.toJsonString(buildBody(config, text));
            String responseBody;
            try (HttpResponse response = HttpRequest.post(buildUrl(config))
                    .body(body, "application/json").timeout(TIMEOUT_MILLIS)
                    .setFollowRedirects(false).executeAsync()) {
                // 非 2xx（含不跟随的 3xx 重定向）直接失败，不读取响应
                if (!response.isOk()) {
                    return new AiChannelSendResult(false, "HTTP " + response.getStatus());
                }
                responseBody = new String(IoUtil.readBytes(response.bodyStream(), RESPONSE_MAX_BYTES), StandardCharsets.UTF_8);
            }

            // 2. 解析结果：只取状态码与说明，不回显原始响应
            JsonNode json = JsonUtils.isJsonObject(responseBody) ? JsonUtils.parseTreeQuietly(responseBody) : null;
            if (json == null) {
                return new AiChannelSendResult(false, "响应不是 JSON，请检查 Webhook 地址");
            }
            return parseResult(json, config);
        } catch (Exception e) {
            String message = AiChannelUtils.buildMessage("请求失败：" + ExceptionUtil.getRootCauseMessage(e), config);
            log.warn("[send][渠道类型({}) 推送失败：{}]", getType(), message);
            return new AiChannelSendResult(false, message);
        }
    }

    /**
     * 是否支持加签密钥
     */
    protected abstract boolean isSecretSupported();

    /**
     * 文本消息的最大长度，单位：UTF-8 字节；超出时截断
     */
    protected abstract int getTextMaxBytes();

    /**
     * 拼接请求地址：钉钉的加签参数放在地址里
     */
    protected String buildUrl(AiWebhookChannelConfig config) {
        return config.getWebhookUrl();
    }

    /**
     * 拼接文本消息的报文
     */
    protected abstract Map<String, Object> buildBody(AiWebhookChannelConfig config, String text);

    /**
     * 解析响应
     */
    protected abstract AiChannelSendResult parseResult(JsonNode json, AiWebhookChannelConfig config);

    /**
     * 按「编码字段、说明字段」解析响应：编码为 0 表示成功
     */
    protected static AiChannelSendResult parseResult(JsonNode json, AiWebhookChannelConfig config,
                                                     String codeField, String messageField) {
        JsonNode code = json.get(codeField);
        if (code == null || !code.canConvertToInt()) {
            return new AiChannelSendResult(false, "响应里没有 " + codeField + "，请检查 Webhook 地址");
        }
        String message = AiChannelUtils.buildMessage(
                codeField + " " + code.asInt() + " · " + json.path(messageField).asText(""), config);
        return new AiChannelSendResult(code.asInt() == 0, message);
    }

}
