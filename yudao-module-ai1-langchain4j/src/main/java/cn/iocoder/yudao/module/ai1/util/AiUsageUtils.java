package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import dev.langchain4j.model.anthropic.AnthropicTokenUsage;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.openai.OpenAiTokenUsage;
import dev.langchain4j.model.output.TokenUsage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * AI Token 用量与响应元数据的工具类
 *
 * 1. {@link #extractUsage(ChatResponse, String)}：从单个 {@link ChatResponse} 提取标准用量快照，未知为 null，不做估算
 * 2. {@link #extractResponseMetadata(ChatResponse)}：把响应元数据转换为与 SDK 对象脱钩的 JSON 值
 *
 * 无状态，不负责多轮模型调用之间的合并，由请求日志按请求维护
 *
 * @author 芋道源码
 */
public class AiUsageUtils {

    /**
     * 标准用量快照
     *
     * 字段为 null 表示未知；0 表示厂商明确返回 0。合计不在这里保存，由使用方按「完整输入 + 输出」计算
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsageSnapshot {

        /**
         * 完整输入 Token（Anthropic 已包含缓存读取、缓存写入）
         */
        private Long inputTokens;
        /**
         * 输出 Token
         */
        private Long outputTokens;
        /**
         * 缓存读取 Token：完整输入中命中缓存读取的部分，应为 {@link #inputTokens} 的子集，不含缓存写入
         *
         * 只取厂商明确返回的字段：null 表示未返回或无法确认（不能当作 0）；0 表示厂商明确返回 0
         */
        private Long cacheReadInputTokens;

        public UsageSnapshot(Long inputTokens, Long outputTokens) {
            this(inputTokens, outputTokens, null);
        }

        /**
         * 创建未知用量
         *
         * @return 输入、输出都为 null 的快照
         */
        public static UsageSnapshot unknown() {
            return new UsageSnapshot();
        }

    }

    /**
     * 从单个 {@link ChatResponse} 提取标准用量快照，不做估算
     *
     * 1. 无有效 usage 时为未知，不是 0，参见 {@link #isUsagePresent(TokenUsage)}
     * 2. 输入、输出取 LangChain4j 的 {@link TokenUsage}，字段为 null 时保持未知；不读取厂商返回的合计
     * 3. Anthropic 完整输入 = input_tokens + cache_read_input_tokens + cache_creation_input_tokens，基础输入未知时仍未知
     * 4. 缓存读取只取已核实「包含在完整输入内」的显式字段：OpenAI 协议的 prompt_tokens_details.cached_tokens、
     *    Anthropic 的 cache_read_input_tokens；其余厂商为 null
     *
     * @param response 模型响应，可以为 null
     * @param platform 平台，参见 {@link AiPlatformEnum#getPlatform()}
     * @return 用量快照，不会返回 null
     */
    public static UsageSnapshot extractUsage(ChatResponse response, String platform) {
        // 1. 无有效 usage，用量未知
        TokenUsage usage = response != null ? response.tokenUsage() : null;
        if (!isUsagePresent(usage)) {
            return UsageSnapshot.unknown();
        }
        Long inputTokens = toLong(usage.inputTokenCount());
        Long outputTokens = toLong(usage.outputTokenCount());

        // 2. Anthropic：LangChain4j 的 inputTokenCount 是基础输入，完整输入需要加上缓存读取、缓存写入
        // TODO @芋艿：【LangChain4j】Anthropic 的完整输入口径（inputTokenCount 是否已含缓存分量）待真实请求核对
        if (usage instanceof AnthropicTokenUsage) {
            AnthropicTokenUsage anthropicUsage = (AnthropicTokenUsage) usage;
            Long cacheReadTokens = toLong(anthropicUsage.cacheReadInputTokens());
            Long cacheCreationTokens = toLong(anthropicUsage.cacheCreationInputTokens());
            if (inputTokens == null) {
                return new UsageSnapshot(null, outputTokens);
            }
            return new UsageSnapshot(inputTokens + ObjUtil.defaultIfNull(cacheReadTokens, 0L)
                    + ObjUtil.defaultIfNull(cacheCreationTokens, 0L), outputTokens, cacheReadTokens);
        }

        // 3. OpenAI 协议（含复用其客户端的厂商）：prompt_tokens_details.cached_tokens 包含在 prompt_tokens 内；未返回时未知
        Long cacheReadTokens = null;
        if (usage instanceof OpenAiTokenUsage) {
            OpenAiTokenUsage.InputTokensDetails details = ((OpenAiTokenUsage) usage).inputTokensDetails();
            cacheReadTokens = details != null ? toLong(details.cachedTokens()) : null;
        }
        return new UsageSnapshot(inputTokens, outputTokens, cacheReadTokens);
    }

    /**
     * 是否为有效用量：null、输入与输出都为 null 时无效
     *
     * @param usage 用量，可以为 null
     * @return 是否有效
     */
    public static boolean isUsagePresent(TokenUsage usage) {
        return usage != null && (usage.inputTokenCount() != null || usage.outputTokenCount() != null);
    }

    /**
     * Token 数转为 Long，空值保持为空
     */
    private static Long toLong(Integer value) {
        return value != null ? value.longValue() : null;
    }

    // ========== 响应元数据 ==========

    /**
     * usage 快照的 KEY：有效 usage 整体替换
     */
    public static final String USAGE_KEY = "usage";
    /**
     * generation 列表快照的 KEY：按 {@link #GENERATION_INDEX_KEY} 合并
     */
    public static final String GENERATIONS_KEY = "generations";
    /**
     * generation 下标的 KEY
     */
    public static final String GENERATION_INDEX_KEY = "index";
    /**
     * 快照失败记录的 KEY
     */
    public static final String SNAPSHOT_ERRORS_KEY = "snapshotErrors";

    /**
     * 将 {@link ChatResponse} 的元数据转换为 JSON 值快照
     *
     * 包含 id、model、usage（含 OpenAI、Anthropic 的明细分量），及 generation 的 finishReason；不包含请求、生成正文。
     * 返回值仅为 Map / List / 基础类型，与 SDK 对象脱钩；某部分转换失败时跳过，并记录到 {@link #SNAPSHOT_ERRORS_KEY}
     *
     * @param response 模型响应，可以为 null
     * @return 元数据快照；response 为 null 时返回 null
     */
    public static Map<String, Object> extractResponseMetadata(ChatResponse response) {
        if (response == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        // 1. 响应级元数据：每部分独立转换，单个失败不影响其它
        ChatResponseMetadata metadata = response.metadata();
        if (metadata != null) {
            putSafely(result, errors, "id", metadata::id);
            putSafely(result, errors, "model", metadata::modelName);
            putSafely(result, errors, USAGE_KEY, () -> buildUsageSnapshot(metadata.tokenUsage()));
        }
        // 2. generation 的元数据：LangChain4j 一次响应只有一个输出，下标固定为 0
        putSafely(result, errors, GENERATIONS_KEY, () -> {
            if (metadata == null || metadata.finishReason() == null) {
                return null;
            }
            Map<String, Object> generation = new LinkedHashMap<>();
            generation.put(GENERATION_INDEX_KEY, 0);
            generation.put("finishReason", metadata.finishReason().name());
            List<Map<String, Object>> generations = new ArrayList<>();
            generations.add(generation);
            return generations;
        });
        // 3. 记录转换失败的部分
        if (!errors.isEmpty()) {
            result.put(SNAPSHOT_ERRORS_KEY, errors);
        }
        return result;
    }

    /**
     * 构建 usage 快照：标准的输入、输出、合计，及 OpenAI、Anthropic 的明细分量
     */
    private static Map<String, Object> buildUsageSnapshot(TokenUsage usage) {
        if (usage == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        putIfNotNull(snapshot, "promptTokens", usage.inputTokenCount());
        putIfNotNull(snapshot, "completionTokens", usage.outputTokenCount());
        putIfNotNull(snapshot, "totalTokens", usage.totalTokenCount());
        Map<String, Object> nativeUsage = new LinkedHashMap<>();
        if (usage instanceof OpenAiTokenUsage) {
            OpenAiTokenUsage openAiUsage = (OpenAiTokenUsage) usage;
            if (openAiUsage.inputTokensDetails() != null) {
                putIfNotNull(nativeUsage, "cachedTokens", openAiUsage.inputTokensDetails().cachedTokens());
            }
            if (openAiUsage.outputTokensDetails() != null) {
                putIfNotNull(nativeUsage, "reasoningTokens", openAiUsage.outputTokensDetails().reasoningTokens());
            }
        } else if (usage instanceof AnthropicTokenUsage) {
            AnthropicTokenUsage anthropicUsage = (AnthropicTokenUsage) usage;
            putIfNotNull(nativeUsage, "cacheReadInputTokens", anthropicUsage.cacheReadInputTokens());
            putIfNotNull(nativeUsage, "cacheCreationInputTokens", anthropicUsage.cacheCreationInputTokens());
        }
        if (!nativeUsage.isEmpty()) {
            snapshot.put("nativeUsage", nativeUsage);
        }
        return snapshot;
    }

    /**
     * 值不为空时才写入，快照里不出现空字段
     */
    private static void putIfNotNull(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    /**
     * 转换单个部分并放入结果：值为 null 时跳过；转换失败时跳过，并记录失败的部分与原因
     */
    private static void putSafely(Map<String, Object> target, List<Map<String, Object>> errors, String key,
                                  Supplier<Object> supplier) {
        try {
            Object value = supplier.get();
            if (value != null) {
                target.put(key, value);
            }
        } catch (Exception ex) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("path", key);
            error.put("message", ex.getClass().getSimpleName());
            errors.add(error);
        }
    }

}
