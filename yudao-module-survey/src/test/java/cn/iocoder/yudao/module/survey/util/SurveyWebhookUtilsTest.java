package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.HexUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookRequestBuildRespBO;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
    private static final String POST = SurveyWebhookMethodEnum.POST.getMethod();
    private static final String GET = SurveyWebhookMethodEnum.GET.getMethod();
    private static final String PUT = SurveyWebhookMethodEnum.PUT.getMethod();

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
        // 调用，并断言：公网 IP 与域名不抛异常
        SurveyWebhookUtils.validateUrl("https://1.1.1.1/hook", false);
        SurveyWebhookUtils.validateUrl("https://[2606:4700:4700::1111]/hook", false);
        SurveyWebhookUtils.validateUrl("https://survey.invalid/hook", false);

        // 调用，并断言异常
        assertServiceException(() -> SurveyWebhookUtils.validateUrl(" ", false), WEBHOOK_URL_INVALID, "不能为空");
        assertServiceException(() -> SurveyWebhookUtils.validateUrl(
                "https://www.iocoder.cn/" + StrUtil.repeat('a', 500), false), WEBHOOK_URL_INVALID, "长度不能超过 500");
        assertServiceException(() -> SurveyWebhookUtils.validateUrl("ftp://www.iocoder.cn", false),
                WEBHOOK_URL_INVALID, "仅支持 http 或 https 地址");
        assertServiceException(() -> SurveyWebhookUtils.validateUrl("https://user:pwd@www.iocoder.cn", false),
                WEBHOOK_URL_INVALID, "不能包含账号密码");
    }

    @Test
    public void testValidateUrl_intranet() {
        // 调用，并断言异常：私网地址默认禁止
        assertServiceException(() -> SurveyWebhookUtils.validateUrl("http://192.168.1.1/hook", false),
                WEBHOOK_URL_INVALID, "不能指向内网或本机地址");

        // 调用：开启后允许
        SurveyWebhookUtils.validateUrl("http://192.168.1.1/hook", true);

        // 调用，并断言异常：回环地址与云主机元数据，开启后仍然禁止
        for (String url : Arrays.asList("http://127.0.0.1:48080/hook", "http://localhost/hook", "http://[::1]/hook",
                "http://169.254.169.254/latest/meta-data")) {
            assertServiceException(() -> SurveyWebhookUtils.validateUrl(url, true),
                    WEBHOOK_URL_INVALID, "不能指向内网或本机地址");
        }
    }

    @Test
    public void testBuildPayload_update() {
        // 准备参数
        SurveyDO survey = SurveyTestData.buildSurvey().setId(1024L);
        SurveyAnswerDO answer = buildAnswer();

        // 调用
        Map<String, Object> payload = JsonUtils.parseMap(SurveyWebhookUtils.buildPayload(
                SurveyWebhookPresetEnum.GENERIC.getPreset(), survey, answer, SurveyWebhookEventEnum.ANSWER_UPDATE, "update"));
        // 断言：与提交事件的结构一致，包含答案
        assertEquals(SurveyWebhookEventEnum.ANSWER_UPDATE.getType(), payload.get("event"));
        assertEquals("update", payload.get("action"));
        assertEquals(answer.getAnswers(), payload.get("answers"));
    }

    @Test
    public void testBuildPayload_source() {
        // 调用，并断言：按提交标识的前缀区分来源，提交与删除事件都携带
        assertSource("submit", "6f1c2f0e-3b5d-4f2a-9f57-0d6f5b1c7e11");
        assertSource("admin", "adm:6f1c2f0e3b5d4f2a9f570d6f5b1c7e11");
        assertSource("import", "imp:ca978112ca1bbdcafac231b3:3");
    }

    private static void assertSource(String expected, String clientAnswerId) {
        for (SurveyWebhookEventEnum event : Arrays.asList(SurveyWebhookEventEnum.ANSWER_SUBMIT, SurveyWebhookEventEnum.ANSWER_DELETE)) {
            assertEquals(expected, JsonUtils.parseMap(SurveyWebhookUtils.buildPayload(
                    SurveyWebhookPresetEnum.GENERIC.getPreset(), SurveyTestData.buildSurvey().setId(1024L),
                    buildAnswer().setClientAnswerId(clientAnswerId), event, "create")).get("source"));
        }
    }

    @Test
    public void testBuildPayload_delete() {
        // 准备参数
        SurveyDO survey = SurveyTestData.buildSurvey().setId(1024L);
        SurveyAnswerDO answer = buildAnswer();

        // 调用：通用 JSON
        Map<String, Object> payload = JsonUtils.parseMap(SurveyWebhookUtils.buildPayload(
                SurveyWebhookPresetEnum.GENERIC.getPreset(), survey, answer, SurveyWebhookEventEnum.ANSWER_DELETE, "delete"));
        // 断言：只含删除概要，不含答案与填写人
        assertEquals(new LinkedHashSet<>(Arrays.asList("event", "action", "surveyId", "surveyCode", "surveyTitle",
                "answerId", "status", "source", "anonymous", "deletedAt")), payload.keySet());
        assertEquals(SurveyWebhookEventEnum.ANSWER_DELETE.getType(), payload.get("event"));
        assertEquals("delete", payload.get("action"));
        assertEquals(1024, payload.get("surveyId"));
        assertEquals(survey.getCode(), payload.get("surveyCode"));
        assertEquals(survey.getTitle(), payload.get("surveyTitle"));
        assertEquals(2048, payload.get("answerId"));
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), payload.get("status"));
        assertEquals(false, payload.get("anonymous"));
        assertTrue(String.valueOf(payload.get("deletedAt")).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"));

        // 调用，并断言：群机器人只含答卷编号与删除时间
        for (SurveyWebhookPresetEnum preset : Arrays.asList(SurveyWebhookPresetEnum.WECOM,
                SurveyWebhookPresetEnum.DINGTALK, SurveyWebhookPresetEnum.FEISHU)) {
            String robotPayload = SurveyWebhookUtils.buildPayload(preset.getPreset(), survey, answer,
                    SurveyWebhookEventEnum.ANSWER_DELETE, "delete");
            assertTrue(robotPayload.contains("答卷已删除"), robotPayload);
            assertTrue(robotPayload.contains("答卷编号：2048"), robotPayload);
            assertTrue(robotPayload.contains("删除时间："), robotPayload);
            assertFalse(robotPayload.contains("提交时间："), robotPayload);
            assertFalse(robotPayload.contains("机密内容"), robotPayload);
        }
    }

    @Test
    public void testBuildRequest_generic() throws Exception {
        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                POST, URL, SECRET, "10", "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
        // 断言
        assertEquals("sha256=" + hex(hmac(SECRET, TIMESTAMP + "." + PAYLOAD)), request.getHeaders().get("X-Survey-Signature"));
        assertEquals("10", request.getHeaders().get("X-Survey-Delivery"));
        assertEquals("ANSWER_SUBMIT", request.getHeaders().get("X-Survey-Event"));
        assertEquals(String.valueOf(TIMESTAMP), request.getHeaders().get("X-Survey-Timestamp"));
        assertEquals(POST, request.getMethod());
        assertEquals(PAYLOAD, request.getBody());
        assertEquals(URL, request.getUrl());
    }

    @Test
    public void testBuildRequest_put() throws Exception {
        // 调用：不区分大小写
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                "put", URL, SECRET, "10", "0", PAYLOAD, TIMESTAMP);
        // 断言：与 POST 一样携带请求体与完整的请求头
        assertEquals(PUT, request.getMethod());
        assertEquals(URL, request.getUrl());
        assertEquals(PAYLOAD, request.getBody());
        assertEquals("10", request.getHeaders().get("X-Survey-Delivery"));
        assertEquals("0", request.getHeaders().get("X-Survey-Event"));
        assertEquals(String.valueOf(TIMESTAMP), request.getHeaders().get("X-Survey-Timestamp"));
        assertEquals("sha256=" + hex(hmac(SECRET, TIMESTAMP + "." + PAYLOAD)), request.getHeaders().get("X-Survey-Signature"));
    }

    @Test
    public void testBuildRequest_methodUnknown() {
        for (String method : new String[]{null, "", "DELETE"}) {
            // 调用
            SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                    method, URL, SECRET, "10", "0", PAYLOAD, TIMESTAMP);
            // 断言：按 POST 处理
            assertEquals(POST, request.getMethod());
            assertEquals(PAYLOAD, request.getBody());
        }
    }

    @Test
    public void testBuildRequest_get() throws Exception {
        // 准备参数：地址已有参数与锚点，载荷含需要编码的字符，总分为空
        String payload = "{\"event\":0,\"action\":\"create\",\"surveyId\":1024,\"surveyCode\":\"aB3dE6gH\",\"answerId\":2048,"
                + "\"status\":0,\"endTime\":\"2026-12-01 10:20:35\",\"totalScore\":null,\"answers\":{\"q_1\":\"a+b & c=d% 中文\"}}";

        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                GET, URL + "#top", SECRET, "10", "0", payload, TIMESTAMP);
        // 断言：没有请求体，参数拼接在原有参数之后，空值不拼接
        assertEquals(GET, request.getMethod());
        assertNull(request.getBody());
        assertTrue(request.getUrl().startsWith(URL + "&deliveryId=10&event=0&action=create&"));
        Map<String, String> params = parseQuery(request.getUrl());
        assertEquals("1024", params.get("surveyId"));
        assertEquals("aB3dE6gH", params.get("surveyCode"));
        assertEquals("2048", params.get("answerId"));
        assertEquals("0", params.get("status"));
        assertEquals("2026-12-01 10:20:35", params.get("endTime"));
        assertFalse(params.containsKey("totalScore"));
        assertEquals(payload, params.get("payload"));
        // 断言：请求头完整，且可以用解码后的 payload 验签
        assertEquals("10", request.getHeaders().get("X-Survey-Delivery"));
        assertEquals("0", request.getHeaders().get("X-Survey-Event"));
        assertEquals(String.valueOf(TIMESTAMP), request.getHeaders().get("X-Survey-Timestamp"));
        assertEquals("sha256=" + hex(hmac(SECRET, TIMESTAMP + "." + params.get("payload"))),
                request.getHeaders().get("X-Survey-Signature"));
    }

    @Test
    public void testBuildRequest_getTooLong() throws Exception {
        // 准备参数：地址没有参数，且拼接载荷后超过 2048 个字符
        String payload = "{\"action\":\"create\",\"surveyId\":1024,\"answers\":{\"q_1\":\"" + StrUtil.repeat('长', 300) + "\"}}";

        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                GET, "https://www.iocoder.cn/hook", SECRET, "10", "0", payload, TIMESTAMP);
        // 断言：省略载荷，只保留核心字段；签名仍基于完整载荷
        assertEquals("https://www.iocoder.cn/hook?deliveryId=10&event=0&action=create&surveyId=1024", request.getUrl());
        assertNull(request.getBody());
        assertEquals("sha256=" + hex(hmac(SECRET, TIMESTAMP + "." + payload)),
                request.getHeaders().get("X-Survey-Signature"));
    }

    @Test
    public void testBuildRequest_robotMethod() {
        for (String method : new String[]{GET, PUT}) {
            // 调用
            SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.WECOM.getPreset(),
                    method, URL, null, "10", "0", PAYLOAD, TIMESTAMP);
            // 断言：群机器人固定使用 POST
            assertEquals(POST, request.getMethod());
            assertEquals(URL, request.getUrl());
            assertEquals(PAYLOAD, request.getBody());
        }
    }

    @Test
    public void testBuildRequest_dingtalk() throws Exception {
        // 调用
        SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(SurveyWebhookPresetEnum.DINGTALK.getPreset(),
                POST, URL, SECRET, "10", "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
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
                POST, URL, SECRET, "10", "ANSWER_SUBMIT", PAYLOAD, TIMESTAMP);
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
            SurveyWebhookRequestBuildRespBO request = SurveyWebhookUtils.buildRequest(preset, POST, URL, null, "10",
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

    private static SurveyAnswerDO buildAnswer() {
        return SurveyTestData.buildAnswer(1024L, SurveyAnswerStatusEnum.VALID).setId(2048L)
                .setAnswers(new LinkedHashMap<>(Collections.singletonMap("q_1", "机密内容"))).setAnonymous(false);
    }

    /**
     * 解析地址中的查询参数，值已解码
     */
    private static Map<String, String> parseQuery(String url) {
        Map<String, String> params = new LinkedHashMap<>();
        for (String param : StrUtil.subAfter(url, "?", false).split("&")) {
            params.put(StrUtil.subBefore(param, "=", false), HttpUtils.decodeUtf8(StrUtil.subAfter(param, "=", false)));
        }
        return params;
    }

    private static String hex(byte[] bytes) {
        return HexUtil.encodeHexStr(bytes);
    }

    private static byte[] hmac(String secret, String content) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(content.getBytes(StandardCharsets.UTF_8));
    }

}
