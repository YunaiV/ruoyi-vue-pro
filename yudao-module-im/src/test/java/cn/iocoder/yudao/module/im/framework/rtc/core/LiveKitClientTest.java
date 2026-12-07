package cn.iocoder.yudao.module.im.framework.rtc.core;

import cn.hutool.core.codec.Base64;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.iocoder.yudao.module.im.framework.config.ImProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LiveKitClient} 的单元测试类：只测 Token 签发、Webhook 验签和 identity 解析，不调用 LiveKit 的 Server API
 *
 * @author 芋道源码
 */
public class LiveKitClientTest {

    /**
     * 测试专用的密钥，不是任何环境的真实配置
     */
    private static final String API_KEY = "unit-test-key";
    private static final String API_SECRET = "unit-test-secret-0123456789-0123456789";

    private LiveKitClient liveKitClient;

    @BeforeEach
    public void setUp() {
        ImProperties imProperties = new ImProperties();
        imProperties.getRtc().setApiKey(API_KEY).setApiSecret(API_SECRET).setTokenTtlHours(2);
        liveKitClient = new LiveKitClient(imProperties);
    }

    @Test
    public void testVerifyWebhookSignature_success() {
        // 准备参数
        String body = "{\"event\":\"room_finished\",\"room\":{\"name\":\"room-1\"}}";
        String authHeader = "Bearer " + signWebhookToken(API_SECRET, body);

        // 调用
        boolean result = liveKitClient.verifyWebhookSignature(authHeader, body);
        // 断言
        assertTrue(result);
    }

    @Test
    public void testVerifyWebhookSignature_bodyTampered() {
        // 准备参数：Token 按原始 body 签发，请求里的 body 被改过
        String body = "{\"event\":\"room_finished\",\"room\":{\"name\":\"room-1\"}}";
        String authHeader = "Bearer " + signWebhookToken(API_SECRET, body);
        String tamperedBody = body.replace("room-1", "room-2");

        // 调用
        boolean result = liveKitClient.verifyWebhookSignature(authHeader, tamperedBody);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testVerifyWebhookSignature_wrongSecret() {
        // 准备参数：用别的密钥签发
        String body = "{\"event\":\"room_finished\"}";
        String authHeader = "Bearer " + signWebhookToken("another-secret-0123456789-0123456789", body);

        // 调用
        boolean result = liveKitClient.verifyWebhookSignature(authHeader, body);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testVerifyWebhookSignature_withoutBodyHash() {
        // 准备参数：签名正确，但 Token 里没有 body 的摘要
        String body = "{\"event\":\"room_finished\"}";
        String token = JWT.create().setIssuer(API_KEY)
                .setSigner(JWTSignerUtil.hs256(API_SECRET.getBytes(StandardCharsets.UTF_8))).sign();

        // 调用
        boolean result = liveKitClient.verifyWebhookSignature("Bearer " + token, body);
        // 断言
        assertFalse(result);
    }

    @Test
    public void testVerifyWebhookSignature_invalidHeader() {
        // 没有请求头、不是 JWT 的请求头都不通过
        assertFalse(liveKitClient.verifyWebhookSignature(null, "{}"));
        assertFalse(liveKitClient.verifyWebhookSignature("", "{}"));
        assertFalse(liveKitClient.verifyWebhookSignature("Bearer not-a-jwt", "{}"));
    }

    @Test
    public void testSignJoinToken() {
        // 调用
        String token = liveKitClient.signJoinToken("1024", "芋道", "room-1");
        // 断言：能用配置的密钥验签，签发方是 API Key，主体是 identity
        JWT jwt = JWT.of(token);
        assertTrue(jwt.setKey(API_SECRET.getBytes(StandardCharsets.UTF_8)).verify());
        assertEquals(API_KEY, jwt.getPayload("iss"));
        assertEquals("1024", jwt.getPayload("sub"));
        assertEquals("芋道", jwt.getPayload("name"));
        // 断言：只能加入指定的房间
        JSONObject video = (JSONObject) jwt.getPayload("video");
        assertEquals("room-1", video.getStr("room"));
        assertTrue(video.getBool("roomJoin"));
        // 断言：有效期取配置的小时数
        long expiresSeconds = ((Number) jwt.getPayload("exp")).longValue();
        long notBeforeSeconds = ((Number) jwt.getPayload("nbf")).longValue();
        assertEquals(2 * 3600L, expiresSeconds - notBeforeSeconds);
        assertTrue(new Date(expiresSeconds * 1000).after(new Date()));
    }

    @Test
    public void testParseUserId() {
        // 纯数字、预留的多端格式都取用户编号，其它返回 null
        assertEquals(1024L, liveKitClient.parseUserId(liveKitClient.buildIdentity(1024L)));
        assertEquals(1024L, liveKitClient.parseUserId("1024#web"));
        assertNull(liveKitClient.parseUserId("abc"));
        assertNull(liveKitClient.parseUserId(""));
        assertNull(liveKitClient.parseUserId(null));
    }

    /**
     * 按 LiveKit Webhook 的约定签发 Token：HS256 签名，sha256 字段是 body 摘要的 Base64
     */
    private static String signWebhookToken(String secret, String body) {
        return JWT.create().setIssuer(API_KEY)
                .setPayload("sha256", Base64.encode(DigestUtil.sha256(body)))
                .setSigner(JWTSignerUtil.hs256(secret.getBytes(StandardCharsets.UTF_8)))
                .sign();
    }

}
