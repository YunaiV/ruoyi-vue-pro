package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSanitizerUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiSanitizerUtilsTest {

    @Test
    public void testSanitizeText() {
        String text = AiSanitizerUtils.sanitizeText("Incorrect API key: Authorization: Bearer abc.def-123; "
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
        assertEquals("max_tokens: 4096 exceeds limit, inputTokens=3", AiSanitizerUtils.sanitizeText("max_tokens: 4096 exceeds limit, inputTokens=3"));
        assertNull(AiSanitizerUtils.sanitizeText(null));
        assertEquals(AiSanitizerUtils.TEXT_MAX_LENGTH, AiSanitizerUtils.sanitizeText(StrUtil.repeat("a", 5000)).length());
    }

    @Test
    public void testSanitizeMetadata() {
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("inputTokens", 3);
        usage.put("totalTokens", 7);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("usage", usage);
        metadata.put("authorization", "Bearer abc");
        metadata.put("headers", ImmutableMap.of("X-Custom", "secret"));
        metadata.put("generations", ImmutableList.of(ImmutableMap.of("text", "Bearer xyz ok")));

        Map<String, Object> result = AiSanitizerUtils.sanitizeMetadata(metadata);
        assertEquals(usage, result.get("usage"));
        assertEquals("***", result.get("authorization"));
        assertEquals(ImmutableMap.of("X-Custom", "***"), result.get("headers"));
        assertEquals(ImmutableList.of(ImmutableMap.of("text", "Bearer *** ok")), result.get("generations"));
        // 不修改入参
        assertEquals("Bearer abc", metadata.get("authorization"));
        assertNull(AiSanitizerUtils.sanitizeMetadata(null));
    }

    @Test
    public void testIsSensitiveKey() {
        assertTrue(AiSanitizerUtils.isSensitiveKey("dbPassword"));
        assertTrue(AiSanitizerUtils.isSensitiveKey("X-API-KEY"));
        assertTrue(AiSanitizerUtils.isSensitiveKey("access_token"));
        assertFalse(AiSanitizerUtils.isSensitiveKey("query"));
        assertFalse(AiSanitizerUtils.isSensitiveKey(null));
    }

    @Test
    public void testRedactSecrets() {
        // 长的秘密值先替换，空白值忽略
        assertEquals("a *** b ***", AiSanitizerUtils.redactSecrets("a abc-123 b abc", ImmutableList.of("abc", "abc-123", " ")));
        assertNull(AiSanitizerUtils.redactSecrets(null, ImmutableList.of("abc")));
        assertEquals("plain", AiSanitizerUtils.redactSecrets("plain", null));
    }

    @Test
    public void testSanitizeMessage() {
        String result = AiSanitizerUtils.sanitizeMessage("key my-key-1 Authorization: Bearer abc\r\n"
                + "data:image/png;base64,AAAAAAAAAAAAAAAAAAAA ya29.token", 300, "my-key-1");
        assertFalse(result.contains("my-key-1"), result);
        assertFalse(result.contains("abc"), result);
        assertFalse(result.contains("AAAAAAAAAAAAAAAA"), result);
        assertFalse(result.contains("ya29.token"), result);
        assertFalse(result.contains("\n"), result);
        assertTrue(AiSanitizerUtils.sanitizeMessage(StrUtil.repeat("x", 1000), 200).length() <= 203);
        assertEquals("", AiSanitizerUtils.sanitizeMessage(null, 200));
    }

}
