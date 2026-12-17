package cn.iocoder.yudao.module.ai1.service.channel.sender.mail;

import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiMailChannelConfig;
import cn.iocoder.yudao.module.ai1.service.channel.sender.AiChannelSendResult;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_CONFIG_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiMailChannelSender} 的单元测试：凭证配置校验、连接失败时的结果；真实的 SMTP 收发由联调脚本覆盖
 *
 * @author 芋道源码
 */
public class AiMailChannelSenderTest {

    private final AiMailChannelSender sender = new AiMailChannelSender();

    private static AiMailChannelConfig config(Consumer<AiMailChannelConfig> consumer) {
        AiMailChannelConfig config = new AiMailChannelConfig();
        config.setHost("smtp.example.com");
        config.setPort(465);
        config.setUsername("bot@example.com");
        config.setPassword("mail-password-1");
        config.setSslEnable(true);
        config.setReceivers(ImmutableList.of("a@example.com"));
        consumer.accept(config);
        return config;
    }

    @Test
    public void testBuildConfig() {
        AiMailChannelConfig config = sender.buildConfig(config(item -> {
            item.setHost(" smtp.example.com ");
            item.setFrom(" notice@example.com ");
            item.setReceivers(Arrays.asList(" a@example.com ", "b@example.com", "a@example.com", " ", null));
        }));

        assertEquals("smtp.example.com", config.getHost());
        assertEquals(465, config.getPort());
        assertEquals("bot@example.com", config.getUsername());
        assertEquals("mail-password-1", config.getPassword());
        assertTrue(config.getSslEnable());
        assertEquals("notice@example.com", config.getFrom());
        // 收件人去空白、去重
        assertEquals(ImmutableList.of("a@example.com", "b@example.com"), config.getReceivers());

        // 没有填写是否开启 SSL 时按不开启
        assertFalse(sender.buildConfig(config(item -> item.setSslEnable(null))).getSslEnable());
        // 没有填写发件人时使用 SMTP 账号
        assertNull(sender.buildConfig(config(item -> item.setFrom(" "))).getFrom());
    }

    @Test
    public void testBuildConfig_invalid() {
        assertServiceException(() -> sender.buildConfig(config(item -> item.setHost(" "))),
                CHANNEL_CONFIG_INVALID, "SMTP 主机不能为空");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setPort(null))),
                CHANNEL_CONFIG_INVALID, "SMTP 端口需要在 1 ~ 65535 之间");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setPort(70000))),
                CHANNEL_CONFIG_INVALID, "SMTP 端口需要在 1 ~ 65535 之间");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setUsername(null))),
                CHANNEL_CONFIG_INVALID, "SMTP 账号不能为空");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setPassword(""))),
                CHANNEL_CONFIG_INVALID, "SMTP 密码不能为空");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setUsername("bot"))),
                CHANNEL_CONFIG_INVALID, "SMTP 账号不是邮箱时，需要填写发件人邮箱");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setFrom("not-mail"))),
                CHANNEL_CONFIG_INVALID, "发件人邮箱格式不正确：not-mail");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setReceivers(null))),
                CHANNEL_CONFIG_INVALID, "收件人邮箱不能为空");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setReceivers(ImmutableList.of("a@example.com", "bad")))),
                CHANNEL_CONFIG_INVALID, "收件人邮箱格式不正确：bad");
        assertServiceException(() -> sender.buildConfig(config(item -> item.setReceivers(
                        IntStream.range(0, 21).mapToObj(i -> "u" + i + "@example.com").collect(Collectors.toList())))),
                CHANNEL_CONFIG_INVALID, "收件人邮箱不能超过 20 个");

        // SMTP 账号不是邮箱，但填写了发件人：允许
        assertEquals("notice@example.com", sender.buildConfig(config(item -> {
            item.setUsername("bot");
            item.setFrom("notice@example.com");
        })).getFrom());
    }

    @Test
    public void testCheckAndSend_connectFail() throws Exception {
        // 找一个没有监听的本机端口
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        AiMailChannelConfig config = config(item -> {
            item.setHost("127.0.0.1");
            item.setPort(port);
            item.setSslEnable(false);
        });

        AiChannelSendResult result = sender.check("邮件通知", config);
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().startsWith("SMTP 连接失败："), result.getMessage());
        assertFalse(result.getMessage().contains("mail-password-1"));

        result = sender.send(config, "标题", "内容");
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().startsWith("邮件发送失败："), result.getMessage());
        assertFalse(result.getMessage().contains("mail-password-1"));
    }

}
