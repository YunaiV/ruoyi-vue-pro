package cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax;

import cn.hutool.core.util.HexUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.SpeechMockServer;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MiniMaxTextToSpeechModel} 的协议测试
 *
 * @author 芋道源码
 */
public class MiniMaxTextToSpeechModelTest {

    private static final String API_KEY = "minimax-test-key";
    private static final String MODEL = "speech-2.8-hd";

    private static MiniMaxTextToSpeechModel createModel(SpeechMockServer server, Duration timeout) {
        return new MiniMaxTextToSpeechModel(server.url(), API_KEY, MODEL, timeout, 1024 * 1024);
    }

    private static SpeechRequest prompt(String text, String format, Double speed) {
        return new SpeechRequest(text, "male-qn-qingse", format, speed);
    }

    /**
     * 按请求参数合成，返回音频
     */
    private static byte[] call(AiTextToSpeechModel model, SpeechRequest request) {
        return model.synthesize(request.text(), request.voice(), request.format(), request.speed(), null);
    }

    /**
     * 合成请求参数
     */
    @Value
    @Accessors(fluent = true)
    private static class SpeechRequest {

        String text;
        String voice;
        String format;
        Double speed;

    }

    private static String success(String hex) {
        return "{\"data\":{\"audio\":\"" + hex + "\",\"status\":2},\"extra_info\":{\"audio_format\":\"mp3\"},"
                + "\"trace_id\":\"trace-1\",\"base_resp\":{\"status_code\":0,\"status_msg\":\"success\"}}";
    }

    @Test
    public void testCall_success() throws Exception {
        byte[] mp3 = SpeechMockServer.mp3(256);
        try (SpeechMockServer server = new SpeechMockServer((request, out) ->
                SpeechMockServer.writeJson(out, 200, success(HexUtil.encodeHexStr(mp3))))) {
            byte[] response = call(createModel(server, Duration.ofSeconds(5)), prompt("你好", null, 1.25));

            assertArrayEquals(mp3, response);
            SpeechMockServer.Request request = server.requests().get(0);
            assertEquals("/v1/t2a_v2", request.path());
            assertEquals("Bearer " + API_KEY, request.header("Authorization"));
            JsonNode body = AiTextToSpeechUtils.parseJson(request.body());
            assertEquals(MODEL, body.get("model").asText());
            assertEquals("你好", body.get("text").asText());
            assertFalse(body.get("stream").asBoolean());
            assertEquals("hex", body.get("output_format").asText());
            assertEquals("male-qn-qingse", body.at("/voice_setting/voice_id").asText());
            assertEquals("1.25", body.at("/voice_setting/speed").decimalValue().toPlainString());
            assertEquals("mp3", body.at("/audio_setting/format").asText());
            // 不传未开放的参数
            assertTrue(body.at("/voice_setting/emotion").isMissingNode());
            assertTrue(body.at("/voice_setting/vol").isMissingNode());
        }
    }

    @Test
    public void testCall_errorResponses() throws Exception {
        try (SpeechMockServer server = new SpeechMockServer((request, out) -> {
            String text = AiTextToSpeechUtils.parseJson(request.body()).get("text").asText();
            switch (text) {
                case "auth":
                    SpeechMockServer.writeJson(out, 200, "{\"trace_id\":\"trace-a\",\"base_resp\":"
                            + "{\"status_code\":1004,\"status_msg\":\"invalid api key " + API_KEY + "\"}}");
                    break;
                case "running":
                    SpeechMockServer.writeJson(out, 200, "{\"data\":{\"audio\":\"fffb90\",\"status\":1},"
                            + "\"base_resp\":{\"status_code\":0,\"status_msg\":\"success\"}}");
                    break;
                case "badhex":
                    SpeechMockServer.writeJson(out, 200, success("fffbzz"));
                    break;
                case "oddhex":
                    SpeechMockServer.writeJson(out, 200, success("fffb9"));
                    break;
                case "empty":
                    SpeechMockServer.writeJson(out, 200, success(""));
                    break;
                case "notmp3":
                    SpeechMockServer.writeJson(out, 200, success(HexUtil.encodeHexStr(SpeechMockServer.wav(32))));
                    break;
                case "nobase":
                    SpeechMockServer.writeJson(out, 200, "{\"data\":{\"audio\":\"fffb90\",\"status\":2}}");
                    break;
                case "http500":
                    SpeechMockServer.writeResponse(out, 500, "text/plain", "gateway error".getBytes());
                    break;
                default:
                    SpeechMockServer.writeJson(out, 200, "not json");
                    break;
            }
        })) {
            MiniMaxTextToSpeechModel model = createModel(server, Duration.ofSeconds(5));
            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("auth", null, null)));
            assertTrue(ex.getMessage().contains("1004"));
            assertTrue(ex.getMessage().contains("trace-a"));
            assertFalse(ex.getMessage().contains(API_KEY));
            ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("running", null, null)));
            assertTrue(ex.getMessage().contains("未完成"));
            ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("badhex", null, null)));
            assertTrue(ex.getMessage().contains("十六进制"));
            assertThrows(IllegalStateException.class, () -> call(model, prompt("oddhex", null, null)));
            ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("empty", null, null)));
            assertTrue(ex.getMessage().contains("未返回音频"));
            ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("notmp3", null, null)));
            assertTrue(ex.getMessage().contains("不是 mp3 格式"));
            assertThrows(IllegalStateException.class, () -> call(model, prompt("nobase", null, null)));
            ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("http500", null, null)));
            assertTrue(ex.getMessage().contains("HTTP 500"));
            assertThrows(IllegalStateException.class, () -> call(model, prompt("garbage", null, null)));
            // 每次只请求一次，不自动重试
            assertEquals(9, server.requests().size());
        }
    }

    @Test
    public void testCall_timeoutNoRetry() throws Exception {
        try (SpeechMockServer server = new SpeechMockServer((request, out) -> Thread.sleep(3000))) {
            MiniMaxTextToSpeechModel model = createModel(server, Duration.ofMillis(300));
            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> call(model, prompt("你好", null, null)));
            assertTrue(ex.getMessage().contains("超时"));
            assertTrue(ex.getMessage().contains("结果未知"));
            Thread.sleep(200);
            assertEquals(1, server.requests().size());
        }
    }

    @Test
    public void testCall_connectionDroppedNoRetry() throws Exception {
        // 服务端读完完整请求后不响应、直接断开（FIN 与 RST 两种）：Reactor Netty 默认会重发一次，必须只发一次
        for (boolean reset : new boolean[]{false, true}) {
            try (SpeechMockServer server = new SpeechMockServer((request, out) -> {
                if (reset) {
                    throw new SpeechMockServer.AbortConnection();
                }
            })) {
                // 超时设得足够长：断开应当立即报错，而不是等到超时
                IllegalStateException ex = assertThrows(IllegalStateException.class,
                        () -> call(createModel(server, Duration.ofSeconds(60)), prompt("你好", null, null)));
                assertTrue(ex.getMessage().contains("结果未知"), ex.getMessage());
                assertFalse(ex.getMessage().contains("超时"), ex.getMessage());
                assertFalse(ex.getMessage().contains(API_KEY));
                Thread.sleep(500);
                assertEquals(1, server.requests().size(), "reset=" + reset);
                assertEquals("你好", AiTextToSpeechUtils.parseJson(server.requests().get(0).body()).get("text").asText());
            }
        }
    }

    @Test
    public void testSynthesize_validateBeforePaidCall() throws Exception {
        try (SpeechMockServer server = new SpeechMockServer((request, out) -> SpeechMockServer.writeJson(out, 500, "{}"))) {
            // 准备参数
            MiniMaxTextToSpeechModel model = createModel(server, Duration.ofSeconds(5));

            // 调用，并断言异常
            assertThrows(IllegalArgumentException.class, () -> call(model, prompt("你好", "ogg_opus", null)));
            assertThrows(IllegalArgumentException.class, () -> call(model, prompt("你好", "pcm", null)));
            assertThrows(IllegalArgumentException.class, () -> call(model, prompt("你好", null, 2.5)));
            assertThrows(IllegalArgumentException.class, () -> call(model, prompt("你好", null, 0.4)));
            assertThrows(IllegalArgumentException.class, () -> call(model, prompt("你好", null, 1.255)));
            assertThrows(IllegalArgumentException.class, () -> call(model, prompt(StrUtil.repeat("字", 10000), null, null)));
            // 断言：未发出请求
            assertEquals(0, server.requests().size());
        }
    }

    @Test
    public void testConstructor_unsupportedModel() {
        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> new MiniMaxTextToSpeechModel(null, API_KEY, "speech-3.0-hd"));
    }

}
