package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.util.AiUsageUtils.UsageSnapshot;
import com.anthropic.models.messages.MessageDeltaUsage;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.openai.models.completions.CompletionUsage;
import lombok.SneakyThrows;
import lombok.Value;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.PromptMetadata;
import org.springframework.ai.chat.metadata.RateLimit;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.deepseek.api.DeepSeekApi;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiUsageUtils} 的单元测试类
 *
 * 直接构造真实的 Spring AI 对象，不启动 Spring 容器，不请求外部模型
 *
 * @author 芋道源码
 */
public class AiUsageUtilsTest {

    private static final String ANTHROPIC = AiPlatformEnum.ANTHROPIC.getPlatform();
    private static final String OPENAI = AiPlatformEnum.OPENAI.getPlatform();
    private static final String DEEP_SEEK = AiPlatformEnum.DEEPSEEK.getPlatform();

    // ========== extractUsage ==========

    @Test
    public void testExtractUsage_nullResponse() {
        // 调用，并断言
        assertUsage(AiUsageUtils.extractUsage(null, OPENAI), null, null);
    }

    @Test
    public void testExtractUsage_emptyUsageIsUnknown() {
        // 调用，并断言：默认 ChatResponseMetadata 的 usage 即为 EmptyUsage
        assertUsage(AiUsageUtils.extractUsage(new ChatResponse(Collections.emptyList()), OPENAI), null, null);
        // 调用，并断言：显式 EmptyUsage
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new EmptyUsage()), OPENAI), null, null);
    }

    @Test
    public void testExtractUsage_realZeroKept() {
        // 准备参数
        ChatResponse response = buildResponse(new DefaultUsage(0, 0, 0));

        // 调用
        UsageSnapshot usage = AiUsageUtils.extractUsage(response, OPENAI);
        // 断言：厂商明确返回 0，保留 0
        assertUsage(usage, 0L, 0L);
    }

    @Test
    public void testExtractUsage_providedTotalIgnored() {
        // 调用，并断言：标准 getter，厂商给的 total 与 input + output 不同，不读取，只取输入、输出
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(10, 5, 999)), OPENAI), 10L, 5L);
        // 调用，并断言：OpenAI 官方 SDK 原生用量，同样归一
        CompletionUsage nativeUsage = CompletionUsage.builder().promptTokens(10).completionTokens(5).totalTokens(999).build();
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(10, 5, 999, nativeUsage)), OPENAI),
                10L, 5L);
    }

    @Test
    public void testExtractUsage_openAiStreamPlaceholderIsUnknown() {
        // 准备参数：Spring AI 2.x 的 OpenAI 流式正文 chunk 没有 usage 时，用只含三项 0 的 CompletionUsage 占位；
        // 厂商只返回三项 0 时，SDK 解析结果与占位完全相同，同样按未知处理（无法区分的边界）
        CompletionUsage placeholder = CompletionUsage.builder().promptTokens(0).completionTokens(0).totalTokens(0).build();
        Usage placeholderUsage = new DefaultUsage(0, 0, 0, placeholder);

        // 调用，并断言：不是厂商明确返回的用量，输入、输出未知；复用 OpenAI 客户端的 Grok 同样
        assertFalse(AiUsageUtils.isUsagePresent(placeholderUsage));
        assertUsage(AiUsageUtils.extractUsage(buildResponse(placeholderUsage), OPENAI), null, null);
        assertUsage(AiUsageUtils.extractUsage(buildResponse(placeholderUsage), AiPlatformEnum.GROK.getPlatform()),
                null, null);
        // 调用，并断言：厂商明确返回的用量，输出为 0 也保留
        CompletionUsage realUsage = CompletionUsage.builder().promptTokens(3).completionTokens(0).totalTokens(3).build();
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(3, 0, 3, realUsage)), OPENAI), 3L, 0L);
        // 调用，并断言：厂商明确返回三项 0，且带 details，与占位不相等，保留 0
        CompletionUsage zeroWithDetails = CompletionUsage.builder().promptTokens(0).completionTokens(0).totalTokens(0)
                .promptTokensDetails(CompletionUsage.PromptTokensDetails.builder().cachedTokens(0).build()).build();
        assertTrue(AiUsageUtils.isUsagePresent(new DefaultUsage(0, 0, 0, zeroWithDetails)));
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(0, 0, 0, zeroWithDetails)), OPENAI), 0L, 0L);
        // 调用，并断言：null、EmptyUsage 无效；没有原生用量的 0 是有效用量
        assertFalse(AiUsageUtils.isUsagePresent(null));
        assertFalse(AiUsageUtils.isUsagePresent(new EmptyUsage()));
        assertTrue(AiUsageUtils.isUsagePresent(new DefaultUsage(0, 0, 0)));
    }

    @Test
    public void testExtractUsage_anthropicSdkUsageWithCache() {
        // 准备参数：Spring AI 的 promptTokens 已是 input_tokens + 缓存读取 + 缓存写入 = 100 + 40 + 30
        com.anthropic.models.messages.Usage nativeUsage = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20,\"cache_creation_input_tokens\":30,\"cache_read_input_tokens\":40}",
                com.anthropic.models.messages.Usage.class);

        // 调用
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, nativeUsage, 40L, 30L)), ANTHROPIC);
        // 断言：完整输入取 promptTokens，不重复加缓存
        assertUsage(usage, 170L, 20L);
    }

    @Test
    public void testExtractUsage_anthropicSdkUsageWithoutCacheFields() {
        // 准备参数
        com.anthropic.models.messages.Usage nativeUsage = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20}", com.anthropic.models.messages.Usage.class);

        // 调用，并断言：缓存字段未返回，视为没有缓存分量
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 20, 120, nativeUsage)), ANTHROPIC),
                100L, 20L);
    }

    @Test
    public void testExtractUsage_anthropicSdkStreamDeltaUsage() {
        // 准备参数：流式 message_delta 的用量，Spring AI 已沿用 message_start 的输入、缓存，计入 promptTokens
        MessageDeltaUsage nativeUsage = parseAnthropicUsage("{\"output_tokens\":20}", MessageDeltaUsage.class);

        // 调用，并断言
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, nativeUsage, 40L, 30L)), ANTHROPIC),
                170L, 20L);
    }

    @Test
    public void testExtractUsage_anthropicWithoutNativeUsage() {
        // 调用，并断言：框架聚合后丢失原生用量，无法确认缓存部分，输入未知，输出取 getter
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(10, 5)), ANTHROPIC), null, 5L);
    }

    @Test
    public void testExtractUsage_partialNativeMap() {
        // 调用，并断言：只有输出 KEY，输入保持未知，不能退回 getter 当成 0
        Map<String, Object> outputOnly = MapUtil.of("completion_tokens", 7);
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(null, 7, null, outputOnly)), OPENAI),
                null, 7L);
        // 调用，并断言：输入 KEY 明确为 null
        Map<String, Object> explicitNull = new HashMap<>();
        explicitNull.put("prompt_tokens", null);
        explicitNull.put("completion_tokens", 3);
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(null, 3, null, explicitNull)), OPENAI),
                null, 3L);
        // 调用，并断言：只有输入 KEY
        Map<String, Object> inputOnly = MapUtil.of("input_tokens", 9);
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(9, null, null, inputOnly)), OPENAI),
                9L, null);
    }

    @Test
    public void testExtractUsage_anthropicNativeMap() {
        // 调用，并断言：Map 原生用量同样归一缓存
        Map<String, Object> nativeUsage = MapUtil.<String, Object>builder()
                .put("input_tokens", 50).put("output_tokens", 8)
                .put("cache_read_input_tokens", 10).put("cache_creation_input_tokens", 5).build();
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(50, 8, 58, nativeUsage)), ANTHROPIC),
                65L, 8L);
        // 调用，并断言：基础输入缺失，输入未知，输出保留
        Map<String, Object> missingBase = MapUtil.<String, Object>builder()
                .put("output_tokens", 8).put("cache_read_input_tokens", 10).build();
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(0, 8, 8, missingBase)), ANTHROPIC),
                null, 8L);
    }

    @Test
    public void testExtractUsage_unknownNativeRecordUsesGetter() {
        // 准备参数：未知厂商的原生 record
        CustomNativeUsage nativeUsage = new CustomNativeUsage(10, Optional.of(3), Optional.empty(), new HashMap<>());

        // 调用，并断言：使用标准 getter
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(10, 2, null, nativeUsage)), OPENAI),
                10L, 2L);
    }

    // ========== extractUsage：缓存读取 ==========

    @Test
    public void testExtractUsage_openAiCacheRead() {
        // 调用，并断言：prompt_tokens_details.cached_tokens 明确返回
        CompletionUsage cached = CompletionUsage.builder().promptTokens(100).completionTokens(5).totalTokens(105)
                .promptTokensDetails(CompletionUsage.PromptTokensDetails.builder().cachedTokens(40).build()).build();
        assertEquals(40L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, cached)), OPENAI)
                .getCacheReadInputTokens());
        // 调用，并断言：明确返回 0，保留 0
        CompletionUsage zero = CompletionUsage.builder().promptTokens(100).completionTokens(5).totalTokens(105)
                .promptTokensDetails(CompletionUsage.PromptTokensDetails.builder().cachedTokens(0).build()).build();
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, zero)), OPENAI)
                .getCacheReadInputTokens());
        // 调用，并断言：有 details 但没有 cached_tokens、没有 details，都为未知
        CompletionUsage noCachedTokens = CompletionUsage.builder().promptTokens(100).completionTokens(5).totalTokens(105)
                .promptTokensDetails(CompletionUsage.PromptTokensDetails.builder().audioTokens(1).build()).build();
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, noCachedTokens)), OPENAI)
                .getCacheReadInputTokens());
        CompletionUsage noDetails = CompletionUsage.builder().promptTokens(100).completionTokens(5).totalTokens(105).build();
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, noDetails)), OPENAI)
                .getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_cacheReadWithoutNativeUsage() {
        // 调用，并断言：没有原生用量时，不使用 Usage#getCacheReadInputTokens() 兜底（可能是框架累加或默认值）
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, null, 40L, 0L)), OPENAI);
        assertUsage(usage, 100L, 5L);
        assertNull(usage.getCacheReadInputTokens());
        // 调用，并断言：未知厂商的原生 record 同样不兜底
        CustomNativeUsage customUsage = new CustomNativeUsage(100, Optional.of(40), Optional.empty(), new HashMap<>());
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, customUsage, 40L, 0L)), OPENAI)
                .getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_deepSeekCacheRead() {
        // 调用，并断言：原生 prompt_tokens_details.cached_tokens
        DeepSeekApi.Usage cached = new DeepSeekApi.Usage(5, 100, 105, new DeepSeekApi.Usage.PromptTokensDetails(60));
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, cached)), DEEP_SEEK);
        assertUsage(usage, 100L, 5L);
        assertEquals(60L, usage.getCacheReadInputTokens());
        // 调用，并断言：明确返回 0
        DeepSeekApi.Usage zero = new DeepSeekApi.Usage(5, 100, 105, new DeepSeekApi.Usage.PromptTokensDetails(0));
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, zero)), DEEP_SEEK)
                .getCacheReadInputTokens());
        // 调用，并断言：没有 details、details 内为 null，都为未知
        DeepSeekApi.Usage noDetails = new DeepSeekApi.Usage(5, 100, 105);
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, noDetails)), DEEP_SEEK)
                .getCacheReadInputTokens());
        DeepSeekApi.Usage nullCached = new DeepSeekApi.Usage(5, 100, 105, new DeepSeekApi.Usage.PromptTokensDetails(null));
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, nullCached)), DEEP_SEEK)
                .getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_anthropicCacheRead() {
        // 调用，并断言：官方 SDK，缓存读取取 Spring AI 从原生 Optional 转换的值，缓存写入不计入
        com.anthropic.models.messages.Usage cached = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20,\"cache_creation_input_tokens\":30,\"cache_read_input_tokens\":40}",
                com.anthropic.models.messages.Usage.class);
        assertEquals(40L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, cached, 40L, 30L)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：官方 SDK，没有返回缓存字段时为未知
        com.anthropic.models.messages.Usage noCache = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20}", com.anthropic.models.messages.Usage.class);
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 20, 120, noCache)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：原生 Map，明确返回 0
        Map<String, Object> zeroMap = MapUtil.<String, Object>builder()
                .put("input_tokens", 50).put("output_tokens", 8).put("cache_read_input_tokens", 0).build();
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(50, 8, 58, zeroMap)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：原生 Map 基础输入缺失，完整输入未知，缓存读取也不记录
        Map<String, Object> missingBase = MapUtil.<String, Object>builder()
                .put("output_tokens", 8).put("cache_read_input_tokens", 10).build();
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(0, 8, 8, missingBase)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：原生用量丢失，即使 getter 有缓存读取也为未知
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, null, 40L, 30L)), ANTHROPIC)
                .getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_anthropicMessageCacheReadFromNative() {
        // 调用，并断言：消息级用量以原生 Optional 为准，明确 0 为 0，不受映射值影响
        com.anthropic.models.messages.Usage zero = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20,\"cache_read_input_tokens\":0}", com.anthropic.models.messages.Usage.class);
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 20, 120, zero, 40L, null)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：原生未返回，即使映射值为 40 也为未知
        com.anthropic.models.messages.Usage noCache = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20}", com.anthropic.models.messages.Usage.class);
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 20, 120, noCache, 40L, null)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：原生字段类型不符，访问器抛异常，缓存读取未知，输入、输出保留
        com.anthropic.models.messages.Usage malformed = parseAnthropicUsage(
                "{\"input_tokens\":100,\"output_tokens\":20,\"cache_read_input_tokens\":{\"bad\":true}}",
                com.anthropic.models.messages.Usage.class);
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 20, 120, malformed, 40L, null)), ANTHROPIC);
        assertUsage(usage, 100L, 20L);
        assertNull(usage.getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_anthropicDeltaCacheRead() {
        // 调用，并断言：delta 明确返回的缓存读取优先，明确 0 为 0
        MessageDeltaUsage explicitZero = parseAnthropicUsage("{\"output_tokens\":20,\"cache_read_input_tokens\":0}",
                MessageDeltaUsage.class);
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, explicitZero, 40L, 30L)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：delta 未返回，取同一轮 message_start 映射的值
        MessageDeltaUsage absent = parseAnthropicUsage("{\"output_tokens\":20}", MessageDeltaUsage.class);
        assertEquals(40L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, absent, 40L, 30L)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：delta、message_start 都未返回，未知
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 20, 120, absent)), ANTHROPIC)
                .getCacheReadInputTokens());
        // 调用，并断言：delta 字段类型不符，未知，不退回映射值；输入、输出保留
        MessageDeltaUsage malformed = parseAnthropicUsage("{\"output_tokens\":20,\"cache_read_input_tokens\":{\"bad\":true}}",
                MessageDeltaUsage.class);
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(170, 20, 190, malformed, 40L, 30L)), ANTHROPIC);
        assertUsage(usage, 170L, 20L);
        assertNull(usage.getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_openAiMalformedCacheRead() {
        // 准备参数：prompt_tokens_details.cached_tokens 类型不符，SDK 的 Optional 访问器会抛异常
        CompletionUsage malformed = parseOpenAiUsage("{\"prompt_tokens\":10,\"completion_tokens\":5,\"total_tokens\":15,"
                + "\"prompt_tokens_details\":{\"cached_tokens\":{\"bad\":true}}}");

        // 调用
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(10, 5, 15, malformed)), OPENAI);
        // 断言：只有缓存读取未知，输入、输出保留
        assertUsage(usage, 10L, 5L);
        assertNull(usage.getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_nativeMapCacheReadStrict() {
        // 调用，并断言：false、小数、负数、溢出、非法类型不能转换成明确的 0 或截断值
        for (Object invalid : ImmutableList.of(false, true, 0.5, 3.7f, -1, "99999999999999999999", "1.5", "abc", ImmutableMap.of("v", 1))) {
            Map<String, Object> nativeMap = MapUtil.<String, Object>builder()
                    .put("prompt_tokens", 100).put("completion_tokens", 5)
                    .put("prompt_tokens_details", MapUtil.of("cached_tokens", invalid)).build();
            assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, nativeMap)), OPENAI)
                    .getCacheReadInputTokens(), String.valueOf(invalid));
        }
        // 调用，并断言：嵌套字段无效时，不影响读取 DeepSeek 兼容的 prompt_cache_hit_tokens
        Map<String, Object> fallback = MapUtil.<String, Object>builder()
                .put("prompt_tokens", 100).put("completion_tokens", 5)
                .put("prompt_tokens_details", MapUtil.of("cached_tokens", false)).put("prompt_cache_hit_tokens", 0).build();
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, fallback)), OPENAI)
                .getCacheReadInputTokens());
        // 调用，并断言：合法整数（含 0、整数值小数、数字字符串）保留
        for (Object valid : ImmutableList.of(0, 12L, 12.0, "12")) {
            Map<String, Object> nativeMap = MapUtil.<String, Object>builder()
                    .put("prompt_tokens", 100).put("completion_tokens", 5).put("prompt_cache_hit_tokens", valid).build();
            Long expected = "0".equals(String.valueOf(valid)) ? 0L : 12L;
            assertEquals(expected, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, nativeMap)), OPENAI)
                    .getCacheReadInputTokens(), String.valueOf(valid));
        }
        // 调用，并断言：Anthropic 原生 Map，缓存读取为 false、小数时未知，完整输入的历史计算不变
        for (Object invalid : ImmutableList.of(false, 0.5)) {
            Map<String, Object> anthropicMap = MapUtil.<String, Object>builder()
                    .put("input_tokens", 50).put("output_tokens", 8).put("cache_read_input_tokens", invalid).build();
            UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(50, 8, 58, anthropicMap)), ANTHROPIC);
            assertEquals(50L, usage.getInputTokens());
            assertNull(usage.getCacheReadInputTokens(), String.valueOf(invalid));
        }
    }

    @Test
    public void testExtractUsage_nativeMapCacheReadRequiresStrictBase() {
        // 调用，并断言：OpenAI 兼容 Map，输入或输出不是合法非负整数时，缓存读取不可用于统计；输入、输出仍按原有宽松转换
        for (Object[] base : ImmutableList.of(new Object[]{true, 5}, new Object[]{100, 0.5}, new Object[]{-1, 5})) {
            Map<String, Object> nativeMap = MapUtil.<String, Object>builder()
                    .put("prompt_tokens", base[0]).put("completion_tokens", base[1])
                    .put("prompt_tokens_details", MapUtil.of("cached_tokens", 1)).build();
            UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(1, 5, 6, nativeMap)), OPENAI);
            assertNotNull(usage.getInputTokens());
            assertNull(usage.getCacheReadInputTokens(), base[0] + "/" + base[1]);
        }
    }

    @Test
    public void testExtractUsage_anthropicMapCacheReadRequiresStrictCreation() {
        // 调用，并断言：缓存写入为 true、小数时，缓存读取不可用于统计；完整输入仍按原有宽松转换
        for (Object creation : ImmutableList.of(true, 0.5)) {
            Map<String, Object> nativeMap = new HashMap<>();
            nativeMap.put("input_tokens", 50);
            nativeMap.put("output_tokens", 8);
            nativeMap.put("cache_read_input_tokens", 10);
            nativeMap.put("cache_creation_input_tokens", creation);
            UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(60, 8, 68, nativeMap)), ANTHROPIC);
            assertNotNull(usage.getInputTokens());
            assertNull(usage.getCacheReadInputTokens(), String.valueOf(creation));
        }
        // 调用，并断言：缓存写入为 null、合法整数时可用；基础输入为 true 时不可用
        Map<String, Object> nullCreation = new HashMap<>();
        nullCreation.put("input_tokens", 50);
        nullCreation.put("output_tokens", 8);
        nullCreation.put("cache_read_input_tokens", 10);
        nullCreation.put("cache_creation_input_tokens", null);
        assertEquals(10L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(60, 8, 68, nullCreation)), ANTHROPIC)
                .getCacheReadInputTokens());
        nullCreation.put("cache_creation_input_tokens", 0);
        assertEquals(10L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(60, 8, 68, nullCreation)), ANTHROPIC)
                .getCacheReadInputTokens());
        nullCreation.put("input_tokens", true);
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(60, 8, 68, nullCreation)), ANTHROPIC)
                .getCacheReadInputTokens());
    }

    @Test
    public void testExtractUsage_emptyNativeMapIsUnknown() {
        // 调用，并断言：空的原生用量 Map 没有任何字段，不能退回 getter（null 已补成 0）当成 0
        UsageSnapshot usage = AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(0, 0, 0, new HashMap<>())), OPENAI);
        assertUsage(usage, null, null);
        assertNull(usage.getCacheReadInputTokens());
        assertUsage(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(0, 0, 0, new HashMap<>())), ANTHROPIC), null, null);
    }

    @Test
    public void testExtractUsage_nativeMapCacheRead() {
        // 调用，并断言：嵌套 prompt_tokens_details.cached_tokens 优先
        Map<String, Object> nested = MapUtil.<String, Object>builder()
                .put("prompt_tokens", 100).put("completion_tokens", 5)
                .put("prompt_tokens_details", MapUtil.of("cached_tokens", 30))
                .put("prompt_cache_hit_tokens", 99).build();
        assertEquals(30L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, nested)), OPENAI)
                .getCacheReadInputTokens());
        // 调用，并断言：DeepSeek 兼容的 prompt_cache_hit_tokens，明确返回 0
        Map<String, Object> hitZero = MapUtil.<String, Object>builder()
                .put("prompt_tokens", 100).put("completion_tokens", 5).put("prompt_cache_hit_tokens", 0).build();
        assertEquals(0L, AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, hitZero)), OPENAI)
                .getCacheReadInputTokens());
        // 调用，并断言：没有缓存字段为未知
        Map<String, Object> noCache = MapUtil.<String, Object>builder()
                .put("prompt_tokens", 100).put("completion_tokens", 5).build();
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(100, 5, 105, noCache)), OPENAI)
                .getCacheReadInputTokens());
        // 调用，并断言：输入未知时缓存读取也不记录
        Map<String, Object> noInput = MapUtil.<String, Object>builder()
                .put("completion_tokens", 5).put("prompt_tokens_details", MapUtil.of("cached_tokens", 30)).build();
        assertNull(AiUsageUtils.extractUsage(buildResponse(new DefaultUsage(null, 5, null, noInput)), OPENAI)
                .getCacheReadInputTokens());
    }

    // ========== extractResponseMetadata ==========

    @Test
    public void testExtractResponseMetadata_null() {
        // 调用，并断言
        assertNull(AiUsageUtils.extractResponseMetadata(null));
    }

    @Test
    public void testExtractResponseMetadata_full() {
        // 准备参数
        CompletionUsage nativeUsage = CompletionUsage.builder().promptTokens(10).completionTokens(5).totalTokens(15)
                .promptTokensDetails(CompletionUsage.PromptTokensDetails.builder().cachedTokens(4).build()).build();
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .id("resp-1").model("gpt-test")
                .usage(new DefaultUsage(10, 5, 15, nativeUsage))
                .rateLimit(new TestRateLimit())
                .promptMetadata(PromptMetadata.of(PromptMetadata.PromptFilterMetadata.from(0, MapUtil.of("hate", "safe"))))
                .keyValue("created", 123L)
                .keyValue("apiKey", "sk-vendor-metadata")
                .build();
        ChatGenerationMetadata generationMetadata = ChatGenerationMetadata.builder()
                .finishReason("STOP").contentFilter("violence")
                .metadata("role", "ASSISTANT")
                .metadata("reasoningContent", "推理正文不应保存")
                .build();
        ChatResponse response = new ChatResponse(Collections.singletonList(
                new Generation(new AssistantMessage("生成正文不应保存"), generationMetadata)), metadata);

        // 调用
        Map<String, Object> result = AiUsageUtils.extractResponseMetadata(response);

        // 断言：响应级独立 getter
        assertEquals("resp-1", result.get("id"));
        assertEquals("gpt-test", result.get("model"));
        // 断言：usage 标准 getter + 原生用量
        Map<String, Object> usage = asMap(result.get("usage"));
        assertEquals(DefaultUsage.class.getName(), usage.get("type"));
        assertEquals(false, usage.get("empty"));
        assertEquals(10, usage.get("promptTokens"));
        assertEquals(5, usage.get("completionTokens"));
        assertEquals(15, usage.get("totalTokens"));
        Map<String, Object> nativeUsageMap = asMap(usage.get("nativeUsage"));
        assertEquals(10L, nativeUsageMap.get("prompt_tokens"));
        assertEquals(5L, nativeUsageMap.get("completion_tokens"));
        assertEquals(4L, asMap(nativeUsageMap.get("prompt_tokens_details")).get("cached_tokens"));
        // 断言：rateLimit
        Map<String, Object> rateLimit = asMap(result.get("rateLimit"));
        assertEquals(100L, rateLimit.get("requestsLimit"));
        assertEquals(99L, rateLimit.get("requestsRemaining"));
        assertEquals("PT1S", rateLimit.get("requestsReset"));
        assertEquals(1000L, rateLimit.get("tokensLimit"));
        assertEquals(900L, rateLimit.get("tokensRemaining"));
        assertEquals("PT1M", rateLimit.get("tokensReset"));
        // 断言：promptMetadata
        List<Map<String, Object>> promptMetadata = asList(result.get("promptMetadata"));
        assertEquals(1, promptMetadata.size());
        assertEquals(0, promptMetadata.get(0).get("promptIndex"));
        assertEquals("safe", asMap(promptMetadata.get(0).get("contentFilterMetadata")).get("hate"));
        // 断言：扩展属性，厂商 metadata 原样保存
        Map<String, Object> extensions = asMap(result.get("extensions"));
        assertEquals(123L, ((Number) extensions.get("created")).longValue());
        assertEquals("sk-vendor-metadata", extensions.get("apiKey"));
        // 断言：generation
        List<Map<String, Object>> generations = asList(result.get("generations"));
        assertEquals(1, generations.size());
        assertEquals(0, generations.get(0).get("index"));
        assertEquals("STOP", generations.get(0).get("finishReason"));
        assertEquals(ListUtil.of("violence"), generations.get(0).get("contentFilters"));
        Map<String, Object> generationMap = asMap(generations.get(0).get("metadata"));
        assertEquals("ASSISTANT", generationMap.get("role"));
        assertFalse(generationMap.containsKey("reasoningContent"));
        // 断言：不保存生成正文、推理正文；无快照错误
        String text = String.valueOf(result);
        assertFalse(text.contains("生成正文不应保存"));
        assertFalse(text.contains("推理正文不应保存"));
        assertFalse(result.containsKey(AiUsageUtils.SNAPSHOT_ERRORS_KEY));
    }

    @Test
    public void testExtractResponseMetadata_usageCacheTokens() {
        // 调用：返回缓存读取 40、缓存写入 30（例如 Anthropic）
        Map<String, Object> usage = asMap(AiUsageUtils.extractResponseMetadata(
                buildResponse(new DefaultUsage(170, 20, 190, null, 40L, 30L))).get("usage"));
        // 断言：两种缓存用量与标准 getter 一起保存
        assertEquals(170L, ((Number) usage.get("promptTokens")).longValue());
        assertEquals(40L, ((Number) usage.get("cacheReadInputTokens")).longValue());
        assertEquals(30L, ((Number) usage.get("cacheWriteInputTokens")).longValue());

        // 调用，并断言：未返回缓存用量时为 null，不是 0
        Map<String, Object> noCacheUsage = asMap(AiUsageUtils.extractResponseMetadata(
                buildResponse(new DefaultUsage(10, 5, 15))).get("usage"));
        assertNull(noCacheUsage.get("cacheReadInputTokens"));
        assertNull(noCacheUsage.get("cacheWriteInputTokens"));
    }

    @Test
    public void testExtractResponseMetadata_emptyUsage() {
        // 调用
        Map<String, Object> result = AiUsageUtils.extractResponseMetadata(buildResponse(new EmptyUsage()));

        // 断言：标记为 EmptyUsage
        assertEquals(true, asMap(result.get("usage")).get("empty"));
        // 断言：默认 EmptyRateLimit 不保存
        assertNull(result.get("rateLimit"));
    }

    @Test
    public void testExtractResponseMetadata_nativeRecordOptionalNestedMapDetached() {
        // 准备参数：原生用量为 record，含 Optional 与可变嵌套 Map
        Map<String, Object> nested = new HashMap<>();
        nested.put("audio_tokens", 1);
        Map<String, Object> details = new HashMap<>();
        details.put("reasoning_tokens", 7);
        details.put("nested", nested);
        CustomNativeUsage nativeUsage = new CustomNativeUsage(10, Optional.of(3), Optional.empty(), details);
        ChatResponse response = buildResponse(new DefaultUsage(10, 2, null, nativeUsage));

        // 调用
        Map<String, Object> result = AiUsageUtils.extractResponseMetadata(response);
        // 快照后修改原对象
        details.put("reasoning_tokens", 999);
        details.put("added", true);
        nested.put("audio_tokens", 888);

        // 断言：原生字段完整保留，Optional 展开，快照与原对象脱钩
        Map<String, Object> nativeUsageMap = asMap(asMap(result.get("usage")).get("nativeUsage"));
        assertEquals(10, nativeUsageMap.get("inputTokens"));
        assertEquals(3, nativeUsageMap.get("cachedTokens"));
        assertTrue(nativeUsageMap.containsKey("missingTokens"));
        assertNull(nativeUsageMap.get("missingTokens"));
        Map<String, Object> detailsSnapshot = asMap(nativeUsageMap.get("details"));
        assertEquals(7, detailsSnapshot.get("reasoning_tokens"));
        assertFalse(detailsSnapshot.containsKey("added"));
        assertEquals(1, asMap(detailsSnapshot.get("nested")).get("audio_tokens"));
    }

    @Test
    public void testExtractResponseMetadata_partialFailure() {
        // 准备参数：一个扩展属性序列化时抛出异常
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .id("resp-2").model("m")
                .usage(new DefaultUsage(1, 2))
                .keyValue("broken", new BrokenValue())
                .keyValue("ok", "fine")
                .build();
        ChatResponse response = new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("x"),
                ChatGenerationMetadata.builder().finishReason("STOP").build())), metadata);

        // 调用
        Map<String, Object> result = AiUsageUtils.extractResponseMetadata(response);

        // 断言：其余字段正常
        assertEquals("resp-2", result.get("id"));
        assertEquals(1, asMap(result.get("usage")).get("promptTokens"));
        Map<String, Object> extensions = asMap(result.get("extensions"));
        assertEquals("fine", extensions.get("ok"));
        assertFalse(extensions.containsKey("broken"));
        assertEquals("STOP", asList(result.get("generations")).get(0).get("finishReason"));
        // 断言：错误记录路径与异常信息
        List<Map<String, Object>> errors = asList(result.get(AiUsageUtils.SNAPSHOT_ERRORS_KEY));
        assertEquals(1, errors.size());
        assertEquals(2, errors.get(0).size());
        assertEquals("extensions.broken", errors.get(0).get("path"));
        assertTrue(String.valueOf(errors.get(0).get("error")).contains(BrokenValue.MESSAGE));
    }


    // ========== 辅助方法 ==========

    private static ChatResponse buildResponse(Usage usage) {
        ChatResponseMetadata metadata = ChatResponseMetadata.builder().id("id").model("model").usage(usage).build();
        return new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("content"))), metadata);
    }

    @SneakyThrows
    private static <T> T parseAnthropicUsage(String json, Class<T> clazz) {
        return com.anthropic.core.ObjectMappers.jsonMapper().readValue(json, clazz);
    }

    @SneakyThrows
    private static CompletionUsage parseOpenAiUsage(String json) {
        return com.openai.core.ObjectMappers.jsonMapper().readValue(json, CompletionUsage.class);
    }

    private static void assertUsage(UsageSnapshot usage, Long input, Long output) {
        assertNotNull(usage);
        assertEquals(input, usage.getInputTokens());
        assertEquals(output, usage.getOutputTokens());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        assertInstanceOf(Map.class, value);
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asList(Object value) {
        assertInstanceOf(List.class, value);
        return (List<Map<String, Object>>) value;
    }

    /**
     * 模拟未知厂商的原生用量 record（Spring AI 各厂商原生用量均为 record，需覆盖 record 转换）
     */
    @Value
    public static class CustomNativeUsage {

        Integer inputTokens;
        Optional<Integer> cachedTokens;
        Optional<Integer> missingTokens;
        Map<String, Object> details;

    }

    /**
     * 序列化时抛出异常的扩展属性
     */
    public static class BrokenValue {

        public static final String MESSAGE = "broken-value-getter";

        public String getValue() {
            throw new IllegalStateException(MESSAGE);
        }

    }

    private static class TestRateLimit implements RateLimit {

        @Override
        public Long getRequestsLimit() {
            return 100L;
        }

        @Override
        public Long getRequestsRemaining() {
            return 99L;
        }

        @Override
        public Duration getRequestsReset() {
            return Duration.ofSeconds(1);
        }

        @Override
        public Long getTokensLimit() {
            return 1000L;
        }

        @Override
        public Long getTokensRemaining() {
            return 900L;
        }

        @Override
        public Duration getTokensReset() {
            return Duration.ofMinutes(1);
        }

    }

}
