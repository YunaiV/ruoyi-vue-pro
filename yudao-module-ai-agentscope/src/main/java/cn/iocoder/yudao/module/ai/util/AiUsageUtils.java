package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
     * 1. 无有效 usage 时为未知，不是 0，参见 {@link #isUsagePresent(ChatUsage)}
     * 2. 输入、输出取 AgentScope 归一后的 {@link ChatUsage}：各模型扩展已把输入折算为完整输入
     *    （Anthropic = input_tokens + 缓存读取 + 缓存写入，OpenAI 兼容的 prompt_tokens 本身包含缓存命中）
     * 3. 缓存读取取 {@link ChatUsage#getCachedTokens()}，大于 0 时记录；等于 0 时为未知
     *
     * @param response 模型响应，可以为 null
     * @param platform 平台，参见 {@link AiPlatformEnum#getPlatform()}
     * @return 用量快照，不会返回 null
     */
    public static UsageSnapshot extractUsage(ChatResponse response, String platform) {
        // 1. 无有效 usage，用量未知
        ChatUsage usage = response != null ? response.getUsage() : null;
        if (!isUsagePresent(usage)) {
            return UsageSnapshot.unknown();
        }
        // 2. 输入、输出：AgentScope 已归一为完整输入、输出
        // TODO @AI：【等官方库】ChatUsage 的 cachedTokens 能区分「未返回」和「明确返回 0」（可空或附带原生用量）后，改为原样读取，删除这里的「0 按未知」：
        //  现在 cachedTokens 是 int，未返回时也是 0，这里 0 一律按未知，缓存命中率的分母会少算明确返回 0 的请求 https://github.com/agentscope-ai/agentscope-java/issues/5032
        Long cacheReadTokens = usage.getCachedTokens() > 0 ? (long) usage.getCachedTokens() : null;
        return new UsageSnapshot((long) usage.getInputTokens(), (long) usage.getOutputTokens(), cacheReadTokens);
    }

    /**
     * 判断是否为有效用量：为空，或输入、输出、缓存都是 0（流式中间 chunk 的占位）时无效
     *
     * @param usage 用量
     * @return 是否有效
     */
    public static boolean isUsagePresent(ChatUsage usage) {
        return usage != null && (usage.getInputTokens() != 0 || usage.getOutputTokens() != 0
                || usage.getCachedTokens() != 0 || usage.getCacheCreationTokens() != 0);
    }

    /**
     * 响应元数据快照中 usage 的 KEY
     */
    public static final String USAGE_KEY = "usage";
    /**
     * 响应元数据快照中 generations 的 KEY
     */
    public static final String GENERATIONS_KEY = "generations";
    /**
     * generations 每一项中序号的 KEY，同一序号的流式 chunk 合并为一项
     */
    public static final String GENERATION_INDEX_KEY = "index";
    /**
     * 响应元数据快照中快照失败记录的 KEY
     */
    public static final String SNAPSHOT_ERRORS_KEY = "snapshotErrors";

    /**
     * 把响应元数据转换为与 SDK 对象脱钩的 JSON 值：响应编号、用量、结束原因，以及模型扩展附带的元数据
     *
     * @param response 模型响应，可以为 null
     * @return 元数据快照；没有任何内容时返回 null
     */
    public static Map<String, Object> extractResponseMetadata(ChatResponse response) {
        if (response == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        // 1. 响应编号
        if (StrUtil.isNotBlank(response.getId())) {
            result.put("id", response.getId());
        }
        // 2. 用量：有效时记录各分量
        ChatUsage usage = response.getUsage();
        if (isUsagePresent(usage)) {
            Map<String, Object> usageMap = new LinkedHashMap<>();
            usageMap.put("inputTokens", usage.getInputTokens());
            usageMap.put("outputTokens", usage.getOutputTokens());
            usageMap.put("totalTokens", usage.getTotalTokens());
            usageMap.put("cachedTokens", usage.getCachedTokens());
            usageMap.put("cacheCreationTokens", usage.getCacheCreationTokens());
            usageMap.put("reasoningTokens", usage.getReasoningTokens());
            result.put(USAGE_KEY, usageMap);
        }
        // 3. 结束原因：AgentScope 的响应只有一个结果，序号固定为 0
        if (StrUtil.isNotBlank(response.getFinishReason())) {
            Map<String, Object> generation = new LinkedHashMap<>();
            generation.put(GENERATION_INDEX_KEY, 0);
            generation.put("finishReason", response.getFinishReason());
            result.put(GENERATIONS_KEY, Collections.singletonList(generation));
        }
        // 4. 模型扩展附带的元数据：逐项转换为 JSON 值，单项失败只记录、不影响其它项
        if (MapUtil.isNotEmpty(response.getMetadata())) {
            response.getMetadata().forEach((key, value) -> {
                if (value == null || result.containsKey(key)) {
                    return;
                }
                try {
                    result.put(key, JsonUtils.parseObject(JsonUtils.toJsonString(value), Object.class));
                } catch (Exception ex) {
                    Map<String, Object> error = new LinkedHashMap<>();
                    error.put("key", key);
                    error.put("message", StrUtil.maxLength(ex.getMessage(), 200));
                    errors.add(error);
                }
            });
        }
        if (!errors.isEmpty()) {
            result.put(SNAPSHOT_ERRORS_KEY, errors);
        }
        return result.isEmpty() ? null : result;
    }

}
