package cn.iocoder.yudao.module.ai.util;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiRequestLogSanitizer} 的单元测试
 *
 * @author 芋道源码
 */
public class AiRequestLogSanitizerTest {

    @Test
    public void testSanitizeText() {
        String text = AiRequestLogSanitizer.sanitizeText("Incorrect API key: Authorization: Bearer abc.def-123; "
                + "{\"apiKey\":\"sk-live-0123456789\",\"headers\":{\"X-Auth\":\"v1\"}} x-api-key=zzz token=t1 sk-abcdefghijk");
        assertFalse(text.contains("abc.def-123"));
        assertFalse(text.contains("sk-live"));
        assertFalse(text.contains("v1"));
        assertFalse(text.contains("zzz"));
        assertFalse(text.contains("t1"));
        assertFalse(text.contains("sk-abcdefghijk"));
        assertTrue(text.contains("Incorrect API key"));
    }

    @Test
    public void testSanitizeText_keepNormalText() {
        assertEquals("max_tokens: 4096 exceeds limit, inputTokens=3", AiRequestLogSanitizer.sanitizeText("max_tokens: 4096 exceeds limit, inputTokens=3"));
        assertNull(AiRequestLogSanitizer.sanitizeText(null));
        assertEquals(AiRequestLogSanitizer.ERROR_MAX_LENGTH, AiRequestLogSanitizer.sanitizeText("a".repeat(5000)).length());
    }

    @Test
    public void testSanitizeMetadata() {
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("inputTokens", 3);
        usage.put("totalTokens", 7);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("usage", usage);
        metadata.put("authorization", "Bearer abc");
        metadata.put("headers", Map.of("X-Custom", "secret"));
        metadata.put("generations", List.of(Map.of("text", "Bearer xyz ok")));

        Map<String, Object> result = AiRequestLogSanitizer.sanitizeMetadata(metadata);
        assertEquals(usage, result.get("usage"));
        assertEquals("***", result.get("authorization"));
        assertEquals(Map.of("X-Custom", "***"), result.get("headers"));
        assertEquals(List.of(Map.of("text", "Bearer *** ok")), result.get("generations"));
        // 不修改入参
        assertEquals("Bearer abc", metadata.get("authorization"));
        assertNull(AiRequestLogSanitizer.sanitizeMetadata(null));
    }

}
