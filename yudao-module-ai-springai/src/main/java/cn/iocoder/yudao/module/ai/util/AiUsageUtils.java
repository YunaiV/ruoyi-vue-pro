package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.lang.Opt;
import cn.hutool.core.lang.func.Func0;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import com.alibaba.cloud.ai.dashscope.spec.DashScopeApiSpec;
import com.anthropic.models.messages.MessageDeltaUsage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.openai.models.completions.CompletionUsage;
import com.openai.models.responses.ResponseUsage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.EmptyRateLimit;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.PromptMetadata;
import org.springframework.ai.chat.metadata.RateLimit;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.deepseek.api.DeepSeekApi;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * AI Token 用量与响应元数据的工具类
 *
 * 1. {@link #extractUsage(ChatResponse, String)}：从单个 {@link ChatResponse} 提取标准用量快照，未知为 null，不做估算
 * 2. {@link #extractResponseMetadata(ChatResponse)}：把响应元数据转换为与 SDK 对象脱钩的 JSON 值
 *
 * 无状态，不负责流式 chunk 之间的合并，由请求日志按请求维护
 *
 * @author 芋道源码
 */
public class AiUsageUtils {

    /**
     * 原生用量 Map 中输入 Token 的候选 KEY，按优先级排列：OpenAI 兼容为 prompt_tokens，Anthropic、通义为 input_tokens，及其驼峰写法
     */
    private static final List<String> NATIVE_INPUT_KEYS = ListUtil.of("prompt_tokens", "input_tokens", "promptTokens", "inputTokens");
    /**
     * 原生用量 Map 中输出 Token 的候选 KEY，按优先级排列：OpenAI 兼容为 completion_tokens，Anthropic、通义为 output_tokens，及其驼峰写法
     */
    private static final List<String> NATIVE_OUTPUT_KEYS = ListUtil.of("completion_tokens", "output_tokens", "completionTokens", "outputTokens");
    /**
     * Anthropic 原生用量 Map 中缓存读取 Token 的候选 KEY，计入完整输入
     */
    private static final List<String> ANTHROPIC_CACHE_READ_KEYS = ListUtil.of("cache_read_input_tokens", "cacheReadInputTokens");
    /**
     * Anthropic 原生用量 Map 中缓存写入 Token 的候选 KEY，计入完整输入
     */
    private static final List<String> ANTHROPIC_CACHE_CREATION_KEYS = ListUtil.of("cache_creation_input_tokens", "cacheCreationInputTokens");
    /**
     * OpenAI 兼容原生用量 Map 中输入明细的候选 KEY，其下的 cached_tokens / cachedTokens 为缓存读取，已包含在 prompt_tokens 内
     */
    private static final List<String> NATIVE_PROMPT_DETAILS_KEYS = ListUtil.of("prompt_tokens_details", "promptTokensDetails");
    /**
     * OpenAI 兼容原生用量 Map 输入明细中缓存读取的候选 KEY
     */
    private static final List<String> NATIVE_CACHED_KEYS = ListUtil.of("cached_tokens", "cachedTokens");
    /**
     * DeepSeek 原生用量 Map 中缓存命中的候选 KEY，已包含在 prompt_tokens 内
     */
    private static final List<String> DEEPSEEK_CACHE_HIT_KEYS = ListUtil.of("prompt_cache_hit_tokens", "promptCacheHitTokens");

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
     * 从单个 {@link ChatResponse} 提取标准用量快照，不做估算，不合并流式 chunk
     *
     * 1. 无有效 usage 时为未知，不是 0，参见 {@link #isUsagePresent(Usage)}
     * 2. 优先读取原生用量，原生字段为 null 时保持未知
     * 3. Anthropic 完整输入 = input_tokens + cache_read_input_tokens + cache_creation_input_tokens，基础输入未知时仍未知
     * 4. 不读取厂商返回的合计，缓存、推理等分量不重复计入
     * 5. 缓存读取只取已核实「包含在完整输入内」的显式字段：
     *    Anthropic 官方 SDK cache_read_input_tokens（流式 message_delta 未返回时沿用同一轮 message_start 的值）、
     *    OpenAI 官方 SDK（含复用其客户端的厂商）prompt_tokens_details.cached_tokens、OpenAI Responses input_tokens_details.cached_tokens、
     *    DeepSeek SDK prompt_tokens_details.cached_tokens（SDK 的 Usage 不含顶层 prompt_cache_hit_tokens，解码时丢弃，保持未知）、
     *    原生用量 Map 的 prompt_tokens_details.cached_tokens / prompt_cache_hit_tokens；
     *    其余厂商、框架聚合后丢失原生用量、字段无法解析时为 null。除 Anthropic message_delta 外不使用 {@link Usage#getCacheReadInputTokens()} 兜底，
     *    避免框架累加（null 按 0 补齐）或未知实现的默认值被当成明确返回
     * 6. 空的原生用量 Map 为未知
     *
     * @param response 模型响应，可以为 null
     * @param platform 平台，参见 {@link AiPlatformEnum#getPlatform()}
     * @return 用量快照，不会返回 null
     */
    public static UsageSnapshot extractUsage(ChatResponse response, String platform) {
        // 1. 无有效 usage，用量未知
        Usage usage = response != null && response.getMetadata() != null ? response.getMetadata().getUsage() : null;
        if (!isUsagePresent(usage)) {
            return UsageSnapshot.unknown();
        }
        Object nativeUsage = Opt.ofTry(usage::getNativeUsage).get();
        // 空的原生用量 Map：没有任何用量字段，用量未知，不使用标准 getter（null 已被补成 0）
        if (nativeUsage instanceof Map && ((Map<?, ?>) nativeUsage).isEmpty()) {
            return UsageSnapshot.unknown();
        }

        // 2.1 Anthropic 官方 SDK 原生用量：Spring AI 的 promptTokens 已是 input_tokens + 缓存读取 + 缓存写入
        // 消息级 Usage：缓存读取直接取原生 Optional（未返回为 null，明确 0 为 0）
        if (nativeUsage instanceof com.anthropic.models.messages.Usage) {
            com.anthropic.models.messages.Usage anthropicUsage = (com.anthropic.models.messages.Usage) nativeUsage;
            return new UsageSnapshot(Convert.toLong(usage.getPromptTokens()), Convert.toLong(usage.getCompletionTokens()),
                    getOptionalLong(anthropicUsage::cacheReadInputTokens, null));
        }
        // 流式 message_delta：明确返回的缓存读取优先；未返回时取 Spring AI 的映射值，它只来自同一轮（同一次 stream）message_start
        // 或之前 delta 的明确字段，message_start 未返回时为 null；Spring AI 的 stream() 不跨轮累计用量（previousChatResponse 恒为 null）
        if (nativeUsage instanceof MessageDeltaUsage) {
            MessageDeltaUsage deltaUsage = (MessageDeltaUsage) nativeUsage;
            return new UsageSnapshot(Convert.toLong(usage.getPromptTokens()), Convert.toLong(usage.getCompletionTokens()),
                    getOptionalLong(deltaUsage::cacheReadInputTokens, () -> Opt.ofTry(usage::getCacheReadInputTokens).get()));
        }
        if (StrUtil.equals(platform, AiPlatformEnum.ANTHROPIC.getPlatform())) {
            // 2.2 Anthropic 原生 Map：同样归一缓存；基础输入未知时完整输入未知，缓存读取也不记录。
            // 输入、输出沿用宽松转换（展示、聚合口径不变）；缓存读取只在基础输入、输出、缓存写入都是合法非负整数时返回，避免非法值计入命中率分母
            if (nativeUsage instanceof Map && containsAnyStandardKey((Map<?, ?>) nativeUsage)) {
                Map<?, ?> nativeMap = (Map<?, ?>) nativeUsage;
                Long inputTokens = sumAnthropicInput(getFirstLong(nativeMap, NATIVE_INPUT_KEYS),
                        getFirstLong(nativeMap, ANTHROPIC_CACHE_READ_KEYS), getFirstLong(nativeMap, ANTHROPIC_CACHE_CREATION_KEYS));
                boolean cacheReadUsable = inputTokens != null && isStrictTokens(nativeMap)
                        && isStrictTokenOrAbsent(nativeMap, ANTHROPIC_CACHE_CREATION_KEYS);
                return new UsageSnapshot(inputTokens, getFirstLong(nativeMap, NATIVE_OUTPUT_KEYS),
                        cacheReadUsable ? getFirstCacheLong(nativeMap, ANTHROPIC_CACHE_READ_KEYS) : null);
            }
            // 2.3 原生用量丢失（例如框架聚合），无法确认缓存部分，输入、缓存读取未知
            return new UsageSnapshot(null, Convert.toLong(Opt.ofTry(usage::getCompletionTokens).get()));
        }

        // 3. 已知厂商的原生 record，保留 null 语义（OpenAI 官方 SDK 的用量字段必填，走第 5 步的标准 getter）
        if (nativeUsage instanceof DeepSeekApi.Usage) {
            DeepSeekApi.Usage deepSeekUsage = (DeepSeekApi.Usage) nativeUsage;
            DeepSeekApi.Usage.PromptTokensDetails details = deepSeekUsage.promptTokensDetails();
            return new UsageSnapshot(Convert.toLong(deepSeekUsage.promptTokens()), Convert.toLong(deepSeekUsage.completionTokens()),
                    details != null ? Convert.toLong(details.cachedTokens()) : null);
        }
        if (nativeUsage instanceof DashScopeApiSpec.TokenUsage) {
            // 通义的缓存明细口径未核实，缓存读取保持未知
            DashScopeApiSpec.TokenUsage dashScopeUsage = (DashScopeApiSpec.TokenUsage) nativeUsage;
            return new UsageSnapshot(Convert.toLong(dashScopeUsage.inputTokens()), Convert.toLong(dashScopeUsage.outputTokens()));
        }

        // 4. Map 原生用量，含任一标准 KEY 时以 Map 为准，缺少的一项保持未知；缓存读取只取 OpenAI / DeepSeek 兼容的、包含在输入内的字段。
        // 输入、输出沿用宽松转换；缓存读取只在输入、输出都是合法非负整数时返回
        if (nativeUsage instanceof Map && containsAnyStandardKey((Map<?, ?>) nativeUsage)) {
            Map<?, ?> nativeMap = (Map<?, ?>) nativeUsage;
            return new UsageSnapshot(getFirstLong(nativeMap, NATIVE_INPUT_KEYS), getFirstLong(nativeMap, NATIVE_OUTPUT_KEYS),
                    isStrictTokens(nativeMap) ? getNativeMapCacheReadTokens(nativeMap) : null);
        }

        // 5. 无原生用量或未知类型，使用标准 getter；OpenAI 官方 SDK 的缓存读取直接读原生 Optional，其余未知。
        // SDK 的 Optional 访问器遇到类型不符的字段会抛异常：只把缓存读取视为未知，保留输入、输出
        Long cacheReadTokens = null;
        if (nativeUsage instanceof CompletionUsage) {
            CompletionUsage completionUsage = (CompletionUsage) nativeUsage;
            cacheReadTokens = Opt.ofTry(() -> completionUsage.promptTokensDetails()
                    .flatMap(CompletionUsage.PromptTokensDetails::cachedTokens).orElse(null)).get();
        } else if (nativeUsage instanceof ResponseUsage) {
            // OpenAI Responses：input_tokens_details.cached_tokens，包含在 input_tokens 内；未返回时未知
            ResponseUsage responseUsage = (ResponseUsage) nativeUsage;
            cacheReadTokens = getOptionalLong(() -> responseUsage._inputTokensDetails().asKnown()
                    .flatMap(details -> details._cachedTokens().asKnown()), null);
        }
        return new UsageSnapshot(Convert.toLong(Opt.ofTry(usage::getPromptTokens).get()),
                Convert.toLong(Opt.ofTry(usage::getCompletionTokens).get()), cacheReadTokens);
    }

    /**
     * 读取 SDK 原生用量的 Optional 字段
     *
     * @param accessor 字段访问器；字段类型不符时 SDK 抛出异常
     * @param absent   字段未返回时的取值，为空时未返回即未知
     * @return 明确返回的值（含 0）；未返回时取 absent；访问异常时为 null，不使用 absent，避免把无法解析的字段当作未返回
     */
    private static Long getOptionalLong(Func0<Optional<Long>> accessor, Supplier<Long> absent) {
        Optional<Long> value;
        try {
            value = accessor.call();
        } catch (Exception ex) {
            return null;
        }
        if (value != null && value.isPresent()) {
            return value.get();
        }
        return absent != null ? absent.get() : null;
    }

    /**
     * 读取 OpenAI / DeepSeek 兼容原生用量 Map 中的缓存读取 Token：prompt_tokens_details.cached_tokens 优先，其次 prompt_cache_hit_tokens
     *
     * @param map 原生用量
     * @return 缓存读取 Token；都不存在或值为 null 时为 null
     */
    private static Long getNativeMapCacheReadTokens(Map<?, ?> map) {
        String detailsKey = CollUtil.findOne(NATIVE_PROMPT_DETAILS_KEYS, map::containsKey);
        Object details = detailsKey != null ? map.get(detailsKey) : null;
        if (details instanceof Map) {
            Long cachedTokens = getFirstCacheLong((Map<?, ?>) details, NATIVE_CACHED_KEYS);
            if (cachedTokens != null) {
                return cachedTokens;
            }
        }
        return getFirstCacheLong(map, DEEPSEEK_CACHE_HIT_KEYS);
    }

    /**
     * 原生用量 Map 的基础输入、输出是否都是合法非负整数，参见 {@link #parseNonNegativeLong(Object)}
     */
    private static boolean isStrictTokens(Map<?, ?> map) {
        return getFirstCacheLong(map, NATIVE_INPUT_KEYS) != null && getFirstCacheLong(map, NATIVE_OUTPUT_KEYS) != null;
    }

    /**
     * 原生用量 Map 的可选字段是否未提供、为 null，或为合法非负整数
     */
    private static boolean isStrictTokenOrAbsent(Map<?, ?> map, List<String> keys) {
        String key = CollUtil.findOne(keys, map::containsKey);
        return key == null || map.get(key) == null || parseNonNegativeLong(map.get(key)) != null;
    }

    /**
     * 按候选 KEY 顺序，严格读取原生用量 Map 中的缓存 Token
     *
     * 与 {@link #getFirstLong(Map, List)} 不同，不做宽松转换：Boolean、小数、负数、溢出、非法类型都为 null，
     * 避免 false、0.5 等被转换成明确返回的 0
     */
    private static Long getFirstCacheLong(Map<?, ?> map, List<String> keys) {
        String key = CollUtil.findOne(keys, map::containsKey);
        return key != null ? parseNonNegativeLong(map.get(key)) : null;
    }

    /**
     * 严格解析非负整数：整数类型、整数值的小数类型（如 3.0）、纯数字字符串
     *
     * 不使用 Hutool 的 Convert.toLong：它会把 0.5 截断为 0、false 与 NaN 转为 0、"12abc" 转为 12，
     * 超出 long 的值回绕或封顶，会把未知值误记为缓存 0 或错误的 Token 数
     *
     * @return 非负整数；其余情况为 null
     */
    private static Long parseNonNegativeLong(Object value) {
        BigDecimal number;
        try {
            if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
                number = BigDecimal.valueOf(((Number) value).longValue());
            } else if (value instanceof BigInteger) {
                number = new BigDecimal((BigInteger) value);
            } else if (value instanceof Number) {
                // Double、Float、BigDecimal：NaN、Infinity 构造时抛异常
                number = new BigDecimal(value.toString());
            } else if (value instanceof CharSequence && StrUtil.isNumeric((CharSequence) value)) {
                number = new BigDecimal(value.toString());
            } else {
                return null;
            }
            if (number.signum() < 0 || number.stripTrailingZeros().scale() > 0) {
                return null;
            }
            return number.longValueExact();
        } catch (NumberFormatException | ArithmeticException ex) {
            return null;
        }
    }

    /**
     * 是否为有效用量
     *
     * 1. null、{@link EmptyUsage} 无效
     * 2. Spring AI 2.x 的 OpenAI（及复用其客户端的 Grok 等）流式 chunk 没有 usage 时，用只含三项 0 的 {@link CompletionUsage} 占位，
     *    同样无效。厂商明确返回的 usage 带 prompt_tokens_details 等字段时，与占位不相等，仍然有效；
     *    只返回三项 0 时，SDK 解析结果与占位完全相同，无法区分，按未知处理
     *
     * @param usage 用量，可以为 null
     * @return 是否有效
     */
    public static boolean isUsagePresent(Usage usage) {
        if (usage == null || usage instanceof EmptyUsage) {
            return false;
        }
        Object nativeUsage = Opt.ofTry(usage::getNativeUsage).get();
        return !OPENAI_STREAM_PLACEHOLDER_USAGE.equals(nativeUsage);
    }

    /**
     * Spring AI 2.x 的 OpenAI 流式 chunk 没有 usage 时的占位用量，与 OpenAiChatModel 的构建方式一致
     *
     * {@link CompletionUsage#equals(Object)} 比较全部字段（含 details、额外属性），只有完全相同才视为占位
     */
    private static final CompletionUsage OPENAI_STREAM_PLACEHOLDER_USAGE = CompletionUsage.builder()
            .promptTokens(0).completionTokens(0).totalTokens(0).build();

    /**
     * 计算 Anthropic 完整输入 Token
     *
     * @param inputTokens         基础输入，null 时完整输入未知
     * @param cacheReadTokens     缓存读取，null 表示没有缓存分量
     * @param cacheCreationTokens 缓存写入，null 表示没有缓存分量
     * @return 完整输入 Token
     */
    private static Long sumAnthropicInput(Long inputTokens, Long cacheReadTokens, Long cacheCreationTokens) {
        if (inputTokens == null) {
            return null;
        }
        return inputTokens + ObjUtil.defaultIfNull(cacheReadTokens, 0L) + ObjUtil.defaultIfNull(cacheCreationTokens, 0L);
    }

    /**
     * 原生用量 Map 是否包含任一输入、输出 KEY
     *
     * @param map 原生用量
     * @return 是否包含
     */
    private static boolean containsAnyStandardKey(Map<?, ?> map) {
        return CollUtil.containsAny(map.keySet(), NATIVE_INPUT_KEYS)
                || CollUtil.containsAny(map.keySet(), NATIVE_OUTPUT_KEYS);
    }

    /**
     * 按 KEY 优先级，读取第一个存在的 KEY 的 Token 数
     *
     * @param map  原生用量
     * @param keys 候选 KEY，按优先级排列
     * @return Token 数；KEY 都不存在或值为 null 时为 null
     */
    private static Long getFirstLong(Map<?, ?> map, List<String> keys) {
        String key = CollUtil.findOne(keys, map::containsKey);
        return key != null ? Convert.toLong(map.get(key)) : null;
    }

    // ========== 响应元数据 ==========

    /**
     * usage 快照的 KEY：流式时有效 usage 整体替换
     */
    public static final String USAGE_KEY = "usage";
    /**
     * generation 列表快照的 KEY：流式时按 {@link #GENERATION_INDEX_KEY} 合并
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
     * generation 扩展属性中排除的 KEY：属于生成正文，已在业务表保存
     */
    private static final Set<String> EXCLUDED_GENERATION_METADATA_KEYS = SetUtils.asSet(
            OpenAiDelegateChatModel.REASONING_CONTENT, OpenAiDelegateChatModel.REASONING_CONTENT_DELTA);

    /**
     * 将 {@link ChatResponse} 的元数据转换为 JSON 值快照
     *
     * 包含 id、model、usage（含 nativeUsage）、rateLimit、promptMetadata、扩展属性，及每个 generation 的
     * finishReason、contentFilters、扩展属性；不包含 prompt、生成正文。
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
        ChatResponseMetadata metadata = response.getMetadata();
        if (metadata != null) {
            putSafely(result, errors, "id", metadata::getId, "id");
            putSafely(result, errors, "model", metadata::getModel, "model");
            putSafely(result, errors, USAGE_KEY, () -> buildUsageSnapshot(metadata.getUsage(), errors), USAGE_KEY);
            putSafely(result, errors, "rateLimit", () -> buildRateLimitSnapshot(metadata.getRateLimit()), "rateLimit");
            putSafely(result, errors, "promptMetadata",
                    () -> buildPromptMetadataSnapshot(metadata.getPromptMetadata(), errors), "promptMetadata");
            putSafely(result, errors, "extensions",
                    () -> buildEntrySnapshot(metadata.entrySet(), Collections.emptySet(), "extensions", errors), "extensions");
        }
        // 2. 每个 generation 的元数据
        putSafely(result, errors, GENERATIONS_KEY, () -> buildGenerationsSnapshot(response.getResults(), errors), GENERATIONS_KEY);
        // 3. 记录转换失败的部分
        if (!errors.isEmpty()) {
            result.put(SNAPSHOT_ERRORS_KEY, errors);
        }
        return result;
    }

    /**
     * 构建 usage 快照，包含标准 getter 与原生用量
     *
     * @param usage  用量
     * @param errors 转换失败记录
     * @return usage 快照
     */
    private static Map<String, Object> buildUsageSnapshot(Usage usage, List<Map<String, Object>> errors) {
        if (usage == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        // 1. 类型，及是否为 EmptyUsage（其 getter 返回的 0 不代表真实用量）
        result.put("type", usage.getClass().getName());
        result.put("empty", usage instanceof EmptyUsage);
        // 2. 标准 getter、原生用量逐项转换
        putSafely(result, errors, "promptTokens", usage::getPromptTokens, "usage.promptTokens");
        putSafely(result, errors, "completionTokens", usage::getCompletionTokens, "usage.completionTokens");
        putSafely(result, errors, "totalTokens", usage::getTotalTokens, "usage.totalTokens");
        putSafely(result, errors, "cacheReadInputTokens", usage::getCacheReadInputTokens, "usage.cacheReadInputTokens");
        putSafely(result, errors, "cacheWriteInputTokens", usage::getCacheWriteInputTokens, "usage.cacheWriteInputTokens");
        putSafely(result, errors, "nativeUsage", () -> toJsonValue(usage.getNativeUsage()), "usage.nativeUsage");
        return result;
    }

    /**
     * 构建限流快照，{@link EmptyRateLimit} 不保存
     *
     * @param rateLimit 限流信息
     * @return 限流快照
     */
    private static Map<String, Object> buildRateLimitSnapshot(RateLimit rateLimit) {
        if (rateLimit == null || rateLimit instanceof EmptyRateLimit) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", rateLimit.getClass().getName());
        result.put("requestsLimit", rateLimit.getRequestsLimit());
        result.put("requestsRemaining", rateLimit.getRequestsRemaining());
        result.put("requestsReset", StrUtil.toStringOrNull(rateLimit.getRequestsReset()));
        result.put("tokensLimit", rateLimit.getTokensLimit());
        result.put("tokensRemaining", rateLimit.getTokensRemaining());
        result.put("tokensReset", StrUtil.toStringOrNull(rateLimit.getTokensReset()));
        return result;
    }

    /**
     * 构建 prompt 内容过滤元数据快照
     *
     * @param promptMetadata prompt 元数据
     * @param errors         转换失败记录
     * @return 每个 prompt 的过滤结果
     */
    private static List<Map<String, Object>> buildPromptMetadataSnapshot(PromptMetadata promptMetadata,
                                                                        List<Map<String, Object>> errors) {
        if (promptMetadata == null) {
            return null;
        }
        List<Map<String, Object>> result = new ArrayList<>();
        int index = 0;
        for (PromptMetadata.PromptFilterMetadata filterMetadata : promptMetadata) {
            // 逐个 prompt 转换过滤结果，失败时记录带下标的路径
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("promptIndex", filterMetadata.getPromptIndex());
            putSafely(item, errors, "contentFilterMetadata", () -> toJsonValue(filterMetadata.getContentFilterMetadata()),
                    "promptMetadata[" + index + "].contentFilterMetadata");
            result.add(item);
            index++;
        }
        return result;
    }

    /**
     * 构建 generation 元数据快照，不包含生成正文
     *
     * @param generations generation 列表
     * @param errors      转换失败记录
     * @return 每个 generation 的 finishReason、contentFilters、扩展属性
     */
    private static List<Map<String, Object>> buildGenerationsSnapshot(List<Generation> generations,
                                                                     List<Map<String, Object>> errors) {
        if (generations == null) {
            return null;
        }
        List<Map<String, Object>> result = new ArrayList<>(generations.size());
        for (int i = 0; i < generations.size(); i++) {
            // 1. 记录下标，便于流式按 index 合并
            Generation generation = generations.get(i);
            ChatGenerationMetadata metadata = generation != null ? generation.getMetadata() : null;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(GENERATION_INDEX_KEY, i);
            // 2. 逐项转换元数据，扩展属性排除推理正文
            if (metadata != null) {
                String path = GENERATIONS_KEY + "[" + i + "]";
                putSafely(item, errors, "finishReason", metadata::getFinishReason, path + ".finishReason");
                putSafely(item, errors, "contentFilters", () -> toJsonValue(metadata.getContentFilters()),
                        path + ".contentFilters");
                putSafely(item, errors, "metadata", () -> buildEntrySnapshot(metadata.entrySet(),
                        EXCLUDED_GENERATION_METADATA_KEYS, path + ".metadata", errors), path + ".metadata");
            }
            result.add(item);
        }
        return result;
    }

    /**
     * 构建扩展属性快照，按 KEY 排序
     *
     * @param entries      扩展属性
     * @param excludedKeys 排除的 KEY
     * @param path         失败记录的路径前缀
     * @param errors       转换失败记录
     * @return 扩展属性快照
     */
    private static Map<String, Object> buildEntrySnapshot(Set<Map.Entry<String, Object>> entries, Set<String> excludedKeys,
                                                          String path, List<Map<String, Object>> errors) {
        if (entries == null) {
            return null;
        }
        // 1. 按 KEY 排序，保证快照稳定
        Map<String, Object> result = new TreeMap<>();
        for (Map.Entry<String, Object> entry : entries) {
            String key = entry.getKey();
            if (key == null || excludedKeys.contains(key)) {
                continue;
            }
            // 2. 逐个 KEY 转换，单个失败不影响其它
            putSafely(result, errors, key, () -> toJsonValue(entry.getValue()), path + "." + key);
        }
        return new LinkedHashMap<>(result);
    }

    /**
     * 将 SDK 对象转换为 Map / List / 基础类型，与原对象脱钩
     *
     * @param value SDK 对象
     * @return JSON 值
     */
    private static Object toJsonValue(Object value) {
        return value != null ? getMetadataObjectMapper().convertValue(value, Object.class) : null;
    }

    /**
     * 获得元数据转换使用的 ObjectMapper
     *
     * Spring 创建的全局 ObjectMapper 已注册 Jdk8Module，直接复用；未注册时（例如单测未初始化 JsonUtils）
     * 复制一份再注册，用于展开原生用量里的 Optional，不修改全局配置
     *
     * @return ObjectMapper
     */
    private static ObjectMapper getMetadataObjectMapper() {
        ObjectMapper objectMapper = JsonUtils.getObjectMapper();
        if (objectMapper.getRegisteredModuleIds().contains(Jdk8Module.class.getName())) {
            return objectMapper;
        }
        return objectMapper.copy().registerModule(new Jdk8Module());
    }

    /**
     * 执行 supplier 并写入 target；失败时跳过，并记录路径与异常信息
     *
     * @param target   写入目标
     * @param errors   转换失败记录
     * @param key      写入的 KEY
     * @param supplier 值的提供者
     * @param path     失败记录的路径
     */
    private static void putSafely(Map<String, Object> target, List<Map<String, Object>> errors,
                                  String key, Supplier<?> supplier, String path) {
        try {
            target.put(key, supplier.get());
        } catch (Exception ex) {
            errors.add(MapUtil.builder(new LinkedHashMap<String, Object>())
                    .put("path", path).put("error", ExceptionUtil.getMessage(ex)).build());
        }
    }

}
