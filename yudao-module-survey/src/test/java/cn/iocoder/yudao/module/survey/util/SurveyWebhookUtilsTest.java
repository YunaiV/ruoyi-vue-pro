package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookRequestBuildRespBO;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.WEBHOOK_URL_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyWebhookUtils} 的单元测试类；签名用 JDK 独立计算后比对
 *
 * @author 芋道源码
 */
public class SurveyWebhookUtilsTest {

    private static final String URL = "https://www.iocoder.cn/hook?access_token=1";
    private static final String SECRET = "SEC123";
    private static final String TOKEN = "693axxx6-7aoc-4bc4-97a0-0ec2sifa5aaa";
    private static final String PAYLOAD = "{\"a\":1}";
    private static final long TIMESTAMP = 1700000000123L;

    @Test
    public void testMaskUrl_robot() {
        // 企业微信：令牌在 key 参数
        assertMasked("https://qyapi.weixin.qq.com/******",
                "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=" + TOKEN);
        // 钉钉：令牌在 access_token 参数
        assertMasked("https://oapi.dingtalk.com/******",
                "https://oapi.dingtalk.com/robot/send?access_token=" + TOKEN);
        // 飞书：令牌在路径末尾
        assertMasked("https://open.feishu.cn/******",
                "https://open.feishu.cn/open-apis/bot/v2/hook/" + TOKEN);
    }

    @Test
    public void testMaskUrl_generic() {
        // 保留非默认端口
        assertMasked("http://127.0.0.1:48080/******", "http://127.0.0.1:48080/survey/hook?token=" + TOKEN);
        // 令牌在首段路径，不论长短都不保留
        assertMasked("https://www.iocoder.cn/******", "https://www.iocoder.cn/" + TOKEN + "/hook");
        assertEquals("https://www.iocoder.cn/******", SurveyWebhookUtils.maskUrl("https://www.iocoder.cn/abc123"));
        // 没有路径
        assertMasked("https://www.iocoder.cn/******", "https://www.iocoder.cn?token=" + TOKEN);
        // 账号密码、锚点不展示
        assertMasked("https://www.iocoder.cn/******", "https://user:" + TOKEN + "@www.iocoder.cn/hook#" + TOKEN);
        // 无法解析时整体隐藏
        assertMasked("******", "not-a-url-" + TOKEN);
        // 未配置
        assertNull(SurveyWebhookUtils.maskUrl(null));
        assertEquals("", SurveyWebhookUtils.maskUrl(""));
    }

    @Test
    public void testValidateUrl() {
        // 调用，并断言：IP、域名与内网地址不抛异常
        SurveyWebhookUtils.validateUrl("https://1.1.1.1/hook");
        SurveyWebhookUtils.validateUrl("https://[2606:4700:4700::1111]/hook");
        SurveyWebhookUtils.validateUrl("https://survey.invalid/hook");
        SurveyWebhookUtils.validateUrl("http://127.0.0.1:48080/hook");

        // 调用，并断言异常
        assertServiceException(() -> SurveyWebhookUtils.validateUrl(" "), WEBHOOK_URL_INVALID, "不能为空");
        assertServiceException(() -> SurveyWebhookUtils.validateUrl("https://www.iocoder.cn/" + StrUtil.repeat('a', 500)),
                WEBHOOK_URL_INVALID, "长度不能超过 500");
        assertServiceException(() -> SurveyWebhookUtils.validateUrl("ftp://www.iocoder.cn"),
                WEBHOOK_URL_INVALID, "仅支持 http 或 https 地址");
        assertServiceException(() -> SurveyWebhookUtils.validateUrl("https://user:pwd@www.iocoder.cn"),
                WEBHOOK_URL_INVALID, "不能包含账号密码");
    }

    @Test
    public void testBuildRequest_generic() throws Exception {
        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                URL, SECRET, "10", "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
        // 断言
        StringBuilder sign = new StringBuilder();
        for (byte item : hmac(SECRET, TIMESTAMP + "." + PAYLOAD)) {
            sign.append(String.format("%02x", item));
        }
        assertEquals("sha256=" + sign, request.getHeaders().get("X-Survey-Signature"));
        assertEquals("10", request.getHeaders().get("X-Survey-Delivery"));
        assertEquals("ANSWER_SUBMIT", request.getHeaders().get("X-Survey-Event"));
        assertEquals(String.valueOf(TIMESTAMP), request.getHeaders().get("X-Survey-Timestamp"));
        assertEquals(PAYLOAD, request.getBody());
        assertEquals(URL, request.getUrl());
    }

    @Test
    public void testBuildRequest_dingtalk() throws Exception {
        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.DINGTALK.getPreset(),
                URL, SECRET, "10", "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
        // 断言
        String prefix = URL + "&timestamp=" + TIMESTAMP + "&sign=";
        assertTrue(request.getUrl().startsWith(prefix));
        assertEquals(Base64.getEncoder().encodeToString(hmac(SECRET, TIMESTAMP + "\n" + SECRET)),
                URLDecoder.decode(request.getUrl().substring(prefix.length()), "UTF-8"));
        assertEquals(PAYLOAD, request.getBody());
    }

    @Test
    public void testBuildRequest_feishu() throws Exception {
        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.FEISHU.getPreset(),
                URL, SECRET, "10", "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
        // 断言
        Map<String, Object> body = JsonUtils.parseMap(request.getBody());
        assertEquals("1700000000", body.get("timestamp"));
        assertEquals(Base64.getEncoder().encodeToString(hmac("1700000000\n" + SECRET, "")), body.get("sign"));
        assertEquals(1, body.get("a"));
    }

    @Test
    public void testBuildRequest_withoutSecret() {
        for (Integer preset : SurveyWebhookPresetEnum.ARRAYS) {
            // 调用
            SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(preset, URL, null, "10",
                    "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
            // 断言
            assertEquals(URL, request.getUrl());
            assertEquals(PAYLOAD, request.getBody());
            assertNull(request.getHeaders().get("X-Survey-Signature"));
        }
    }

    @Test
    public void testEscapeMarkdown() {
        assertEquals("＠所有人 点我 https://a.cn",
                SurveyWebhookUtils.escapeMarkdown("@所有人\n[点我](https://a.cn)").replaceAll(" +", " "));
    }

    @Test
    public void testGetPlatformCode() {
        assertEquals("0", SurveyWebhookUtils.getPlatformCode(SurveyWebhookPresetEnum.WECOM.getPreset(), "{\"errcode\":0}"));
        assertEquals("19021",
                SurveyWebhookUtils.getPlatformCode(SurveyWebhookPresetEnum.FEISHU.getPreset(), "{\"code\":19021}"));
        assertNull(SurveyWebhookUtils.getPlatformCode(SurveyWebhookPresetEnum.DINGTALK.getPreset(), "<html>"));
    }

    private static void assertMasked(String expected, String url) {
        String mask = SurveyWebhookUtils.maskUrl(url);
        assertEquals(expected, mask);
        assertFalse(mask.contains(TOKEN));
    }

    private static byte[] hmac(String secret, String content) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(content.getBytes(StandardCharsets.UTF_8));
    }

}
