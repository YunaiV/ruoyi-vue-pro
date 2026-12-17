package cn.iocoder.yudao.module.ai1.service.channel.sender;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiWebhookChannelConfig;
import cn.iocoder.yudao.module.ai1.service.channel.sender.dingtalk.AiDingTalkChannelSender;
import cn.iocoder.yudao.module.ai1.service.channel.sender.feishu.AiFeishuChannelSender;
import cn.iocoder.yudao.module.ai1.service.channel.sender.wecom.AiWeComChannelSender;
import cn.iocoder.yudao.module.ai1.util.AiChannelUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_CONFIG_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 飞书、钉钉、企业微信发送器的单元测试：用本机 HTTP 服务核对报文、加签与结果解析
 *
 * @author 芋道源码
 */
public class AiWebhookChannelSenderTest {

    private final AiFeishuChannelSender feishuSender = new AiFeishuChannelSender();
    private final AiDingTalkChannelSender dingTalkSender = new AiDingTalkChannelSender();
    private final AiWeComChannelSender weComSender = new AiWeComChannelSender();

    private HttpServer server;
    private String baseUrl;

    /**
     * 最近一次请求：地址（含查询参数）、报文
     */
    private final AtomicReference<String> requestUri = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicInteger requestCount = new AtomicInteger();
    /**
     * 下一次响应：状态码、报文、Location
     */
    private volatile int responseStatus;
    private volatile String responseBody;
    private volatile String responseLocation;

    @BeforeEach
    public void setUp() throws Exception {
        responseStatus = 200;
        responseBody = "{\"errcode\":0,\"errmsg\":\"ok\"}";
        responseLocation = null;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestCount.incrementAndGet();
            requestUri.set(exchange.getRequestURI().toString());
            requestBody.set(new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8));
            if (responseLocation != null) {
                exchange.getResponseHeaders().add("Location", responseLocation);
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
    }

    private static AiWebhookChannelConfig config(String webhookUrl, String secret) {
        AiWebhookChannelConfig config = new AiWebhookChannelConfig();
        config.setWebhookUrl(webhookUrl);
        config.setSecret(secret);
        return config;
    }

    // ========== 凭证配置 ==========

    @Test
    public void testBuildConfig() {
        // 去掉首尾空白
        AiWebhookChannelConfig config = dingTalkSender.buildConfig(config(" " + baseUrl + "/hook ", " SEC-1 "));
        assertEquals(baseUrl + "/hook", config.getWebhookUrl());
        assertEquals("SEC-1", config.getSecret());

        // 企业微信没有加签，忽略提交的密钥
        assertNull(weComSender.buildConfig(config(baseUrl + "/hook", "SEC-1")).getSecret());
        // 空白密钥视为没有开启加签
        assertNull(feishuSender.buildConfig(config(baseUrl + "/hook", " ")).getSecret());

        assertServiceException(() -> feishuSender.buildConfig(config(null, null)),
                CHANNEL_CONFIG_INVALID, "Webhook 地址不能为空");
        assertServiceException(() -> feishuSender.buildConfig(config(baseUrl + "/hook", StrUtil.repeat("s", 256))),
                CHANNEL_CONFIG_INVALID, "加签密钥长度不能超过 255 个字符");
    }

    // ========== 飞书 ==========

    @Test
    public void testFeishu_send() {
        responseBody = "{\"StatusCode\":0,\"StatusMessage\":\"success\",\"code\":0,\"data\":{},\"msg\":\"success\"}";

        AiChannelSendResult result = feishuSender.send(config(baseUrl + "/open-apis/bot/v2/hook/token-1", null),
                "日报", "今日完成 3 项");

        assertTrue(result.isSuccess());
        assertEquals("code 0 · success", result.getMessage());
        assertEquals("/open-apis/bot/v2/hook/token-1", requestUri.get());
        JsonNode body = JsonUtils.parseTree(requestBody.get());
        assertEquals("text", body.get("msg_type").asText());
        assertEquals("日报\n\n今日完成 3 项", body.get("content").get("text").asText());
        // 没有开启加签时不带签名
        assertFalse(body.has("sign"));
        assertFalse(body.has("timestamp"));
    }

    @Test
    public void testFeishu_sendWithSecret() {
        responseBody = "{\"code\":0,\"msg\":\"success\"}";

        AiChannelSendResult result = feishuSender.send(config(baseUrl + "/hook", "feishu-secret"), null, "内容");

        assertTrue(result.isSuccess());
        JsonNode body = JsonUtils.parseTree(requestBody.get());
        long timestamp = Long.parseLong(body.get("timestamp").asText());
        assertTrue(Math.abs(System.currentTimeMillis() / 1000 - timestamp) < 60, "时间戳单位是秒");
        assertEquals(AiChannelUtils.signFeishu(timestamp, "feishu-secret"), body.get("sign").asText());
        assertEquals("内容", body.get("content").get("text").asText());
    }

    @Test
    public void testFeishu_fail() {
        responseBody = "{\"code\":19021,\"msg\":\"sign match fail or timestamp is not within one hour from current time\"}";
        AiChannelSendResult result = feishuSender.send(config(baseUrl + "/hook", "wrong"), null, "内容");
        assertFalse(result.isSuccess());
        assertEquals("code 19021 · sign match fail or timestamp is not within one hour from current time", result.getMessage());

        // 旧版响应
        responseBody = "{\"StatusCode\":0,\"StatusMessage\":\"success\"}";
        result = feishuSender.send(config(baseUrl + "/hook", null), null, "内容");
        assertTrue(result.isSuccess());
        assertEquals("StatusCode 0 · success", result.getMessage());
    }

    // ========== 钉钉 ==========

    @Test
    public void testDingTalk_send() {
        AiChannelSendResult result = dingTalkSender.send(config(baseUrl + "/robot/send?access_token=token-1", null),
                null, "内容");

        assertTrue(result.isSuccess());
        assertEquals("errcode 0 · ok", result.getMessage());
        assertEquals("/robot/send?access_token=token-1", requestUri.get());
        JsonNode body = JsonUtils.parseTree(requestBody.get());
        assertEquals("text", body.get("msgtype").asText());
        assertEquals("内容", body.get("text").get("content").asText());
    }

    @Test
    public void testDingTalk_sendWithSecret() {
        AiChannelSendResult result = dingTalkSender.send(
                config(baseUrl + "/robot/send?access_token=token-1", "SECdingtalk"), null, "内容");

        assertTrue(result.isSuccess());
        // 加签参数放在地址里：时间戳单位是毫秒，签名已做 URL 编码
        String uri = requestUri.get();
        assertTrue(uri.startsWith("/robot/send?access_token=token-1&timestamp="), uri);
        long timestamp = Long.parseLong(StrUtil.subBetween(uri, "timestamp=", "&sign="));
        assertTrue(Math.abs(System.currentTimeMillis() - timestamp) < 60_000, "时间戳单位是毫秒");
        assertEquals(AiChannelUtils.signDingTalk(timestamp, "SECdingtalk"), StrUtil.subAfter(uri, "&sign=", true));

        // 地址没有查询参数时用 ? 拼接
        dingTalkSender.send(config(baseUrl + "/robot/send", "SECdingtalk"), null, "内容");
        assertTrue(requestUri.get().startsWith("/robot/send?timestamp="), requestUri.get());
    }

    @Test
    public void testDingTalk_fail() {
        responseBody = "{\"errcode\":310000,\"errmsg\":\"keywords not in content\"}";
        AiChannelSendResult result = dingTalkSender.send(config(baseUrl + "/robot/send", null), null, "内容");
        assertFalse(result.isSuccess());
        assertEquals("errcode 310000 · keywords not in content", result.getMessage());
    }

    // ========== 企业微信 ==========

    @Test
    public void testWeCom_send() {
        AiChannelSendResult result = weComSender.send(config(baseUrl + "/cgi-bin/webhook/send?key=key-1", null),
                "标题", "内容");

        assertTrue(result.isSuccess());
        assertEquals("errcode 0 · ok", result.getMessage());
        assertEquals("/cgi-bin/webhook/send?key=key-1", requestUri.get());
        JsonNode body = JsonUtils.parseTree(requestBody.get());
        assertEquals("text", body.get("msgtype").asText());
        assertEquals("标题\n\n内容", body.get("text").get("content").asText());
    }

    @Test
    public void testWeCom_truncate() {
        // 企业微信文本不超过 2048 字节：超出时截断
        weComSender.send(config(baseUrl + "/send?key=key-1", null), null, StrUtil.repeat("芋", 2000));

        String content = JsonUtils.parseTree(requestBody.get()).get("text").get("content").asText();
        assertTrue(content.getBytes(StandardCharsets.UTF_8).length <= 2048);
        assertTrue(content.endsWith("…（内容过长，已截断）"));
    }

    // ========== 检测、异常响应 ==========

    @Test
    public void testCheck() {
        AiChannelSendResult result = weComSender.check("研发群", config(baseUrl + "/send?key=key-1", null));

        assertTrue(result.isSuccess());
        assertEquals("渠道「研发群」连接检测：这是一条测试消息",
                JsonUtils.parseTree(requestBody.get()).get("text").get("content").asText());
    }

    @Test
    public void testSend_httpError() {
        responseStatus = 404;
        responseBody = "{\"error\":\"secret-detail\"}";
        AiChannelSendResult result = dingTalkSender.send(config(baseUrl + "/robot/send", null), null, "内容");
        assertFalse(result.isSuccess());
        // 只返回状态码，不回显原始响应
        assertEquals("HTTP 404", result.getMessage());
    }

    @Test
    public void testSend_notJson() {
        responseBody = "<html>login page with internal-detail</html>";
        AiChannelSendResult result = dingTalkSender.send(config(baseUrl + "/robot/send", null), null, "内容");
        assertFalse(result.isSuccess());
        assertEquals("响应不是 JSON，请检查 Webhook 地址", result.getMessage());

        // 是 JSON 但没有约定的编码字段
        responseBody = "{\"data\":\"internal-detail\"}";
        result = dingTalkSender.send(config(baseUrl + "/robot/send", null), null, "内容");
        assertFalse(result.isSuccess());
        assertEquals("响应里没有 errcode，请检查 Webhook 地址", result.getMessage());
    }

    @Test
    public void testSend_notFollowRedirect() {
        // 重定向不跟随：只请求一次
        responseStatus = 302;
        responseBody = "";
        responseLocation = baseUrl + "/other";
        AiChannelSendResult result = dingTalkSender.send(config(baseUrl + "/robot/send", null), null, "内容");
        assertFalse(result.isSuccess());
        assertEquals("HTTP 302", result.getMessage());
        assertEquals(1, requestCount.get());
    }

    @Test
    public void testSend_connectFail() {
        // 服务不可达：失败原因里不带令牌、密钥
        server.stop(0);
        AiChannelSendResult result = dingTalkSender.send(
                config(baseUrl + "/robot/send?access_token=token-secret-1", "SECdingtalk"), null, "内容");
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().startsWith("请求失败："), result.getMessage());
        assertFalse(result.getMessage().contains("token-secret-1"));
        assertFalse(result.getMessage().contains("SECdingtalk"));
    }

}
