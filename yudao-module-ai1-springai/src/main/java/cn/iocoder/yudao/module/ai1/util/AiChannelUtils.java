package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.AiChannelDO;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_CONFIG_INVALID;

/**
 * AI 消息渠道工具类：Webhook 地址校验、机器人加签、消息文本
 *
 * @author 芋道源码
 */
public class AiChannelUtils {

    /**
     * Webhook 地址的最大长度
     */
    public static final int WEBHOOK_URL_MAX_LENGTH = 1024;
    /**
     * 检测信息、失败原因保留的最大长度；超出时截断
     */
    public static final int MESSAGE_MAX_LENGTH = 200;
    /**
     * Webhook 地址最后一段路径达到该长度时，按令牌脱敏（例如说飞书的令牌在路径里）
     */
    private static final int PATH_TOKEN_MIN_LENGTH = 16;

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String TRUNCATED_SUFFIX = "…（内容过长，已截断）";

    /**
     * 校验 Webhook 地址：只允许 http / https，不允许在地址里携带用户名、密码
     *
     * 渠道由有权限的用户登记，口径与 MCP 一致：允许访问内网服务，不限定官方域名
     *
     * @param url Webhook 地址
     * @return 去掉首尾空白的地址
     */
    // TODO @AI：validator 校验，可以么？
    public static String validateWebhookUrl(String url) {
        String value = StrUtil.trim(url);
        if (StrUtil.isEmpty(value)) {
            throw exception(CHANNEL_CONFIG_INVALID, "Webhook 地址不能为空");
        }
        if (value.length() > WEBHOOK_URL_MAX_LENGTH) {
            throw exception(CHANNEL_CONFIG_INVALID, "Webhook 地址长度不能超过 " + WEBHOOK_URL_MAX_LENGTH + " 个字符");
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            throw exception(CHANNEL_CONFIG_INVALID, "Webhook 地址格式不正确");
        }
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw exception(CHANNEL_CONFIG_INVALID, "Webhook 地址只支持 http / https");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(CHANNEL_CONFIG_INVALID, "Webhook 地址缺少主机名");
        }
        if (uri.getRawUserInfo() != null) {
            throw exception(CHANNEL_CONFIG_INVALID, "Webhook 地址不允许携带用户名、密码");
        }
        return value;
    }

    /**
     * 列出凭证配置里的秘密值，用于从失败原因、日志里去掉它们
     *
     * @param config 凭证配置
     * @return 秘密值
     */
    public static List<String> listSecrets(AiChannelDO.Config config) {
        List<String> secrets = new ArrayList<>();
        if (config == null) {
            return secrets;
        }
        CollUtil.addAll(secrets, new String[]{config.getWebhookUrl(), config.getSecret(), config.getPassword()});
        if (StrUtil.isNotBlank(config.getWebhookUrl())) {
            // 地址可能被拆开打印：查询参数的值、最后一段路径单独算
            String url = config.getWebhookUrl();
            String query = StrUtil.subAfter(url, "?", false);
            for (String param : StrUtil.split(query, '&')) {
                secrets.add(StrUtil.subAfter(param, "=", false));
            }
            String lastSegment = StrUtil.subAfter(StrUtil.subBefore(url, "?", false), "/", true);
            if (lastSegment.length() >= PATH_TOKEN_MIN_LENGTH) {
                secrets.add(lastSegment);
            }
        }
        return secrets;
    }

    /**
     * 飞书机器人加签：以「时间戳 + 换行 + 密钥」作为 HmacSHA256 的密钥，对空内容签名后做 Base64
     *
     * @param timestampSeconds 时间戳，单位：秒
     * @param secret           加签密钥
     * @return 签名
     */
    public static String signFeishu(long timestampSeconds, String secret) {
        String stringToSign = timestampSeconds + "\n" + secret;
        return Base64.encode(hmacSha256(stringToSign.getBytes(StandardCharsets.UTF_8), new byte[0]));
    }

    /**
     * 钉钉机器人加签：以密钥作为 HmacSHA256 的密钥，对「时间戳 + 换行 + 密钥」签名后做 Base64，再做 URL 编码
     *
     * @param timestampMillis 时间戳，单位：毫秒
     * @param secret          加签密钥
     * @return 签名，已做 URL 编码
     */
    public static String signDingTalk(long timestampMillis, String secret) {
        String stringToSign = timestampMillis + "\n" + secret;
        byte[] sign = hmacSha256(secret.getBytes(StandardCharsets.UTF_8), stringToSign.getBytes(StandardCharsets.UTF_8));
        return URLEncoder.encode(Base64.encode(sign), StandardCharsets.UTF_8);
    }

    /**
     * 计算 HmacSHA256 摘要
     *
     * @param key  密钥
     * @param data 待签名内容
     * @return 摘要字节
     */
    // TODO @AI：hutool 简化；
    private static byte[] hmacSha256(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(key, HMAC_SHA256));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("计算 HmacSHA256 失败", e);
        }
    }

    /**
     * 拼接消息文本：有标题时标题单独一行
     *
     * @param title   标题，可以为空
     * @param content 内容
     * @return 消息文本
     */
    public static String buildText(String title, String content) {
        if (StrUtil.isBlank(title)) {
            return StrUtil.nullToEmpty(content);
        }
        return StrUtil.isBlank(content) ? title : title + "\n\n" + content;
    }

    /**
     * 按 UTF-8 字节数截断文本，不会截断在一个字符中间；超出时在末尾补上截断说明
     *
     * @param text     文本
     * @param maxBytes 最大字节数
     * @return 截断后的文本
     */
    // TODO @AI：是不是可以抽到 utils 里。
    public static String truncateUtf8(String text, int maxBytes) {
        if (text == null || text.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return text;
        }
        int limit = maxBytes - TRUNCATED_SUFFIX.getBytes(StandardCharsets.UTF_8).length;
        StringBuilder result = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int length = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + length > limit) {
                break;
            }
            result.appendCodePoint(codePoint);
            bytes += length;
            i += Character.charCount(codePoint);
        }
        return result + TRUNCATED_SUFFIX;
    }

    /**
     * 整理检测信息、失败原因：去掉凭证里的秘密值、换行，超过 {@link #MESSAGE_MAX_LENGTH} 个字符时截断并以 ... 结尾
     *
     * @param message 原始信息
     * @param config  凭证配置
     * @return 整理后的信息
     */
    public static String buildMessage(String message, AiChannelDO.Config config) {
        String text = AiSanitizerUtils.redactSecrets(StrUtil.nullToEmpty(message), listSecrets(config));
        return StrUtil.maxLength(StrUtil.trim(StrUtil.replace(text, "\n", " ")), MESSAGE_MAX_LENGTH);
    }

}
