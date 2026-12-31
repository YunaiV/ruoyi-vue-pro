package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.google.common.collect.ImmutableSet;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import reactor.core.publisher.Flux;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * OpenAI Responses API 的 {@link ChatModel} 实现类：复用 {@link OpenAiResponsesChatModel}
 *
 * 由 AiModelFactoryImpl 按端点选择，只用于：
 * 1. OpenAI 平台的官方端点（默认地址、api.openai.com 及其数据驻留子域名，见 {@link OpenAiDelegateChatModel#isOfficialEndpoint(String)}）
 * 2. Azure OpenAI 平台配置为 v1 接口地址（以 /openai/v1 结尾）时，见 {@link #azure}
 * 厂商中转、Azure 根地址、Gemini、Grok 等仍走 {@link OpenAiDelegateChatModel} 的 Chat Completions
 *
 * 业务按平台统一构建 {@link OpenAiChatOptions}（见 AiChatUtils#buildChatOptions），这里在发送前转换为 {@link OpenAiResponsesChatOptions}，
 * 选项随 ChatModel 的路由切换，调用方不需要判断端点：
 * 1. 型号、temperature（OpenAI 官方：不接受 temperature 的型号与推理强度去掉，同 {@link OpenAiDelegateChatModel}；
 *    Azure：已由 AiChatUtils#buildChatOptions 按 Azure 语义决定，原样发送）、top_p、
 *    最大输出 Token（max_completion_tokens 优先，其次 max_tokens，发送为 max_output_tokens）
 * 2. 推理强度原样发送；会推理时请求可展示的推理摘要（reasoning.summary=auto），见 {@link #isReasoningSummaryEnabled(String, String)}
 * 3. 工具、工具上下文、并行工具调用、结构化输出、verbosity、服务层级、缓存键、元数据、extraBody 原样带上；
 *    extraBody 不能覆盖无状态调用的字段，见 {@link #STATELESS_FIELDS}
 *
 * 工具调用的每一轮由 SDK 按 AssistantMessage 的分块回放 reasoning 加密内容与 call_id（store=false，include reasoning.encrypted_content）
 *
 * @author 芋道源码
 */
public class OpenAiResponsesDelegateChatModel implements ChatModel {

    /**
     * OpenAI Responses 在分块 payload、UnknownPart 中使用的 provider 标识，与 Spring AI 的 ResponsesItemMapper 一致
     */
    public static final String PROVIDER = "openai.responses";
    /**
     * reasoning 加密内容在 payload 中的 kind，与 Spring AI 的 ResponsesItemMapper 一致
     */
    public static final String PAYLOAD_KIND_ENCRYPTED_CONTENT = "encrypted_content";

    /**
     * 推理摘要：由模型选择详略
     */
    private static final String REASONING_SUMMARY_AUTO = "auto";
    /**
     * 思考强度：关闭思考
     */
    private static final String REASONING_EFFORT_NONE = "none";
    /**
     * 无状态调用相关的请求字段：由 SDK 固定发送（store=false、include reasoning.encrypted_content），
     * 不使用服务端存储的会话与上一次响应；extraBody 中的同名字段丢弃，避免改为有状态调用或不再回传加密 reasoning
     */
    private static final Set<String> STATELESS_FIELDS = ImmutableSet.of("store", "include", "previous_response_id",
            "conversation", "background");

    /**
     * 被复用的 {@link OpenAiResponsesChatModel}
     */
    private final OpenAiResponsesChatModel responsesChatModel;
    /**
     * 业务类型的默认选项（型号、采样、最大输出等），可为空：例如 spring.ai.openai 配置的默认模型。
     * 每次请求先以它为底合并本次选项，再转换为 Responses 选项；为空时不合并
     */
    private final OpenAiChatOptions defaultOptions;
    /**
     * 是否为 Azure OpenAI：型号为部署名（可为任意别名），温度与最大输出已由 AiChatUtils#buildChatOptions 按 Azure 语义决定，
     * 这里不再按 OpenAI 官方型号去掉 temperature；推理摘要按 Azure 推理模型判断，见 {@link #isReasoningSummaryEnabled(String, String, boolean)}
     */
    private final boolean azure;

    public OpenAiResponsesDelegateChatModel(OpenAiResponsesChatModel responsesChatModel) {
        this(responsesChatModel, null);
    }

    public OpenAiResponsesDelegateChatModel(OpenAiResponsesChatModel responsesChatModel, OpenAiChatOptions defaultOptions) {
        this(responsesChatModel, defaultOptions, false);
    }

    public OpenAiResponsesDelegateChatModel(OpenAiResponsesChatModel responsesChatModel, OpenAiChatOptions defaultOptions,
                                            boolean azure) {
        this.responsesChatModel = responsesChatModel;
        this.defaultOptions = defaultOptions;
        this.azure = azure;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return responsesChatModel.call(buildRequestPrompt(prompt));
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return responsesChatModel.stream(buildRequestPrompt(prompt));
    }

    /**
     * 对外暴露的默认选项为 {@link OpenAiChatOptions}：ChatClient 以它为底合并本次请求的选项（combineWith），
     * 合并结果仍是 {@link OpenAiChatOptions}，再由 {@link #buildRequestPrompt(Prompt)} 统一转换。
     * 若暴露 {@link OpenAiResponsesChatOptions}，合并时会丢弃推理强度、max_completion_tokens 等 OpenAI 专属参数
     *
     * 地址、密钥、请求 Header 等客户端配置不在这里，转换时取自 {@link OpenAiResponsesChatModel} 的默认选项
     */
    @Override
    public ChatOptions getOptions() {
        return defaultOptions != null ? defaultOptions : OpenAiChatOptions.builder().build();
    }

    /**
     * 请求选项为 {@link OpenAiChatOptions} 时转换为 {@link OpenAiResponsesChatOptions}；有业务默认选项时，先以它为底合并本次选项，
     * 没有本次选项时直接使用它。其它情况（已是 Responses 选项、其它通用选项）原样交给 {@link OpenAiResponsesChatModel} 合并默认选项
     */
    private Prompt buildRequestPrompt(Prompt prompt) {
        if (prompt == null) {
            return null;
        }
        ChatOptions options = prompt.getOptions();
        if (defaultOptions != null && (options == null || options instanceof OpenAiChatOptions)) {
            options = options == null ? defaultOptions
                    : defaultOptions.mutate().combineWith(options.mutate()).build();
        }
        if (!(options instanceof OpenAiChatOptions)) {
            return prompt;
        }
        return prompt.mutate().chatOptions(buildResponsesOptions((OpenAiChatOptions) options)).build();
    }

    /**
     * 把 {@link OpenAiChatOptions} 转换为 {@link OpenAiResponsesChatOptions}：以模型的默认选项（地址、密钥、请求 Header 等）为底，
     * 覆盖本次请求的选项
     *
     * @param options 本次请求的选项
     * @return Responses 选项
     */
    OpenAiResponsesChatOptions buildResponsesOptions(OpenAiChatOptions options) {
        OpenAiResponsesChatOptions defaults = responsesChatModel.getOptions();
        OpenAiResponsesChatOptions.Builder builder = defaults.mutate();
        // 1.1 型号、采样参数：官方型号及推理强度不接受 temperature 时不发送；Azure 已按 Azure 语义决定，原样发送
        String model = StrUtil.blankToDefault(options.getModel(), defaults.getModel());
        String reasoningEffort = options.getReasoningEffort();
        builder.model(model);
        if (options.getTemperature() != null
                && (azure || !OpenAiDelegateChatModel.isTemperatureUnsupported(model, reasoningEffort))) {
            builder.temperature(options.getTemperature());
        }
        if (options.getTopP() != null) {
            builder.topP(options.getTopP());
        }
        // 1.2 最大输出 Token：max_completion_tokens 优先，其次 max_tokens
        Integer maxOutputTokens = ObjUtil.defaultIfNull(options.getMaxCompletionTokens(), options.getMaxTokens());
        if (maxOutputTokens != null) {
            builder.maxOutputTokens(maxOutputTokens);
        }
        // 2. 推理强度与可展示的推理摘要
        if (reasoningEffort != null) {
            builder.reasoningEffort(reasoningEffort);
        }
        if (isReasoningSummaryEnabled(model, reasoningEffort, azure)) {
            builder.reasoningSummary(REASONING_SUMMARY_AUTO);
        }
        // 3.1 工具：定义、上下文、并行调用；tool_choice 只认字符串（auto、none、required 或 JSON）
        if (options.getToolCallbacks() != null) {
            builder.toolCallbacks(options.getToolCallbacks());
        }
        if (options.getToolContext() != null) {
            builder.toolContext(options.getToolContext());
        }
        if (options.getParallelToolCalls() != null) {
            builder.parallelToolCalls(options.getParallelToolCalls());
        }
        if (options.getToolChoice() instanceof String) {
            builder.toolChoice(options.getToolChoice());
        }
        if (options.getStrict() != null) {
            builder.strict(options.getStrict());
        }
        // 3.2 输出格式与其它常用参数
        if (options.getResponseFormat() != null) {
            builder.responseFormat(options.getResponseFormat());
        }
        if (options.getVerbosity() != null) {
            builder.verbosity(options.getVerbosity());
        }
        if (options.getServiceTier() != null) {
            builder.serviceTier(options.getServiceTier());
        }
        if (options.getPromptCacheKey() != null) {
            builder.promptCacheKey(options.getPromptCacheKey());
        }
        if (MapUtil.isNotEmpty(options.getMetadata())) {
            builder.metadata(options.getMetadata());
        }
        // 3.3 请求 Header 与 extraBody：在默认值之上合并
        if (MapUtil.isNotEmpty(options.getCustomHeaders())) {
            builder.customHeaders(merge(defaults.getCustomHeaders(), options.getCustomHeaders()));
        }
        if (MapUtil.isNotEmpty(options.getExtraBody())) {
            Map<String, Object> extraBody = merge(defaults.getExtraBody(), options.getExtraBody());
            // 无状态调用由 SDK 固定（store=false、回传加密 reasoning），extraBody 不得覆盖
            STATELESS_FIELDS.forEach(extraBody::remove);
            builder.extraBody(extraBody);
        }
        return builder.build();
    }

    /**
     * 是否请求可展示的推理摘要（reasoning.summary=auto）
     *
     * 1. 指定了推理强度：none 以外的强度都会推理，请求摘要
     * 2. 未指定推理强度：只有默认就会推理的官方型号请求摘要，见 {@link OpenAiDelegateChatModel#isDefaultReasoningModel(String)}；
     *    其它型号（例如 gpt-4.1）不接受 reasoning 参数，保持不发送
     *
     * @param model           型号标识
     * @param reasoningEffort 推理强度，null 表示使用型号默认值
     * @return 是否请求摘要
     */
    public static boolean isReasoningSummaryEnabled(String model, String reasoningEffort) {
        return isReasoningSummaryEnabled(model, reasoningEffort, false);
    }

    /**
     * 是否请求可展示的推理摘要（reasoning.summary=auto），区分 OpenAI 官方与 Azure
     *
     * 未指定推理强度时：OpenAI 官方按 {@link OpenAiDelegateChatModel#isDefaultReasoningModel(String)}；
     * Azure 按部署名是否为已知推理模型 ID（{@link AiChatUtils#isAzureReasoningModel(String)}），自定义别名无法判断真实型号，不请求
     *
     * @param model           型号标识；Azure 为部署名
     * @param reasoningEffort 推理强度，null 表示使用型号默认值
     * @param azure           是否为 Azure OpenAI
     * @return 是否请求摘要
     */
    public static boolean isReasoningSummaryEnabled(String model, String reasoningEffort, boolean azure) {
        if (reasoningEffort != null) {
            return !StrUtil.equalsIgnoreCase(REASONING_EFFORT_NONE, reasoningEffort);
        }
        return azure ? AiChatUtils.isAzureReasoningModel(model) : OpenAiDelegateChatModel.isDefaultReasoningModel(model);
    }

    /**
     * 合并两个 Map，返回新的 Map：override 里的同名键覆盖 base
     */
    private static <V> Map<String, V> merge(Map<String, V> base, Map<String, V> override) {
        Map<String, V> result = new HashMap<>();
        if (CollUtil.isNotEmpty(base)) {
            result.putAll(base);
        }
        result.putAll(override);
        return result;
    }

}
