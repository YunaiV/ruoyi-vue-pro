package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiMailChannelConfig;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiWebhookChannelConfig;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_CONFIG_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiChannelUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiChannelUtilsTest {

    @Test
    public void testValidateWebhookUrl() {
        assertEquals("https://oapi.dingtalk.com/robot/send?access_token=abc",
                AiChannelUtils.validateWebhookUrl("  https://oapi.dingtalk.com/robot/send?access_token=abc "));
        // 允许内网地址
        assertEquals("http://127.0.0.1:8080/hook", AiChannelUtils.validateWebhookUrl("http://127.0.0.1:8080/hook"));

        assertServiceException(() -> AiChannelUtils.validateWebhookUrl(" "),
                CHANNEL_CONFIG_INVALID, "Webhook 地址不能为空");
        assertServiceException(() -> AiChannelUtils.validateWebhookUrl("ftp://example.com/hook"),
                CHANNEL_CONFIG_INVALID, "Webhook 地址只支持 http / https");
        assertServiceException(() -> AiChannelUtils.validateWebhookUrl("file:///etc/passwd"),
                CHANNEL_CONFIG_INVALID, "Webhook 地址只支持 http / https");
        assertServiceException(() -> AiChannelUtils.validateWebhookUrl("https:///hook"),
                CHANNEL_CONFIG_INVALID, "Webhook 地址缺少主机名");
        assertServiceException(() -> AiChannelUtils.validateWebhookUrl("https://user:pass@example.com/hook"),
                CHANNEL_CONFIG_INVALID, "Webhook 地址不允许携带用户名、密码");
        assertServiceException(() -> AiChannelUtils.validateWebhookUrl("https://exa mple.com/hook"),
                CHANNEL_CONFIG_INVALID, "Webhook 地址格式不正确");
        assertServiceException(() -> AiChannelUtils.validateWebhookUrl("https://example.com/" + StrUtil.repeat("a", 1024)),
                CHANNEL_CONFIG_INVALID, "Webhook 地址长度不能超过 1024 个字符");
    }

    @Test
    public void testSign() {
        // 对照值由独立实现（Python hmac）计算
        assertEquals("OrBzY1Y01Gq+HgJsl+7OfWcMVwc7YocohQm5iiZwjhU=",
                AiChannelUtils.signFeishu(1700000000L, "feishu-secret"));
        assertEquals("fu5jSCt0ww6IRNRAT%2F18bSeoHhGKquVSOKsEvSa%2F2P8%3D",
                AiChannelUtils.signDingTalk(1700000000000L, "SECdingtalk"));
    }

    @Test
    public void testBuildText() {
        assertEquals("内容", AiChannelUtils.buildText(null, "内容"));
        assertEquals("内容", AiChannelUtils.buildText(" ", "内容"));
        assertEquals("标题", AiChannelUtils.buildText("标题", null));
        assertEquals("标题\n\n内容", AiChannelUtils.buildText("标题", "内容"));
        assertEquals("", AiChannelUtils.buildText(null, null));
    }

    @Test
    public void testTruncateUtf8() {
        assertEquals("abc", AiChannelUtils.truncateUtf8("abc", 3));
        assertNull(AiChannelUtils.truncateUtf8(null, 3));

        // 超出时截断并补说明，总长度不超过上限；不会截断在一个字符中间
        String text = StrUtil.repeat("芋道", 100) + StrUtil.repeat("😀", 100);
        String truncated = AiChannelUtils.truncateUtf8(text, 100);
        assertTrue(truncated.getBytes(StandardCharsets.UTF_8).length <= 100);
        assertTrue(truncated.endsWith("…（内容过长，已截断）"));
        assertTrue(truncated.startsWith("芋道芋道"));
        assertEquals(truncated, new String(truncated.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        String emoji = AiChannelUtils.truncateUtf8(StrUtil.repeat("😀", 100), 50);
        assertTrue(emoji.getBytes(StandardCharsets.UTF_8).length <= 50);
        assertFalse(emoji.contains("�"));
        assertEquals(0, emoji.replace("…（内容过长，已截断）", "").length() % 2);
    }

    @Test
    public void testBuildMessage() {
        // Webhook：去掉地址、路径里的令牌、查询参数的值、加签密钥
        AiWebhookChannelConfig config = new AiWebhookChannelConfig();
        config.setWebhookUrl("https://open.feishu.cn/open-apis/bot/v2/hook/abcdef12-3456-7890?token=query-token-1");
        config.setSecret("SEC0123456789abcdef");
        String message = AiChannelUtils.buildMessage("请求 https://open.feishu.cn/open-apis/bot/v2/hook/abcdef12-3456-7890?token=query-token-1 失败\n"
                + "abcdef12-3456-7890 query-token-1 SEC0123456789abcdef", config);
        assertFalse(message.contains("abcdef12-3456-7890"));
        assertFalse(message.contains("query-token-1"));
        assertFalse(message.contains("SEC0123456789abcdef"));
        assertFalse(message.contains("\n"));
        // 邮件：去掉 SMTP 密码
        AiMailChannelConfig mailConfig = new AiMailChannelConfig();
        mailConfig.setPassword("mail-password-1");
        assertFalse(AiChannelUtils.buildMessage("535 认证失败 mail-password-1", mailConfig).contains("mail-password-1"));
        // 限制长度：超出时保留前 200 个字符，并以 ... 结尾
        assertEquals(StrUtil.repeat("a", 200) + "...", AiChannelUtils.buildMessage(StrUtil.repeat("a", 500), config));
        assertEquals(StrUtil.repeat("a", 200), AiChannelUtils.buildMessage(StrUtil.repeat("a", 200), config));
        assertEquals("", AiChannelUtils.buildMessage(null, null));
    }

}
