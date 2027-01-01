package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingChatModel;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiReasoningUtils;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.extensions.model.openaiofficial.OpenAIResponsesChatModel;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * OpenAI Responses API 的模型包装：委托给 AgentScope 官方扩展的 {@link OpenAIResponsesChatModel}（基于 openai-java）
 *
 * 由 AiModelFactoryImpl 按端点选择，只用于：
 * 1. OpenAI 平台的官方端点（默认地址、api.openai.com 及其数据驻留子域名，见 {@link OpenAiDelegateChatModel#isOfficialEndpoint(String)}）
 * 2. Azure OpenAI 平台配置为 v1 接口地址（以 /openai/v1 结尾）时，见 {@link #azure}
 * 厂商中转、Azure 根地址等仍走 Chat Completions；没有配置密钥时也仍走 Chat Completions：官方扩展缺少密钥时会读取 OPENAI_API_KEY 环境变量，不能把它发给供应商。
 * 路由规则见 AiModelFactoryImpl#isResponsesRoute
 *
 * 业务按平台统一构建 GenerateOptions（见 AiChatUtils#buildGenerateOptions），这里在发送前转换，调用方不需要判断端点：
 * 1. 型号、最大输出 Token（max_completion_tokens 优先，其次 max_tokens）、推理强度、工具选择原样交给扩展；
 *    temperature、top_p：推理时不接受，一起去掉，见 {@link #isSamplingUnsupported}
 * 2. 会推理时请求可展示的推理摘要（reasoning.summary=auto），摘要增量以 ThinkingBlock 返回
 * 3. 思考参数的其它键：reasoning 对象及扩展可发送的键转换后发送；扩展发不出的键直接报错，不静默丢弃，见 {@link #buildBodyParams}
 * 4. 流在终态事件之前结束（被截断）时报错，不按成功处理
 *
 * 无状态调用（store=false，由扩展固定）；用量（含缓存、推理 Token）由扩展解析为 ChatUsage
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】OpenAIResponsesChatModel 在 store=false 时不请求 include=reasoning.encrypted_content（additionalBodyParams 白名单也不含 include），
//  一次响应里也只保留第一个 reasoning 的加密内容 https://github.com/agentscope-ai/agentscope-java/issues/4511 ；
//  所以按分级回放：发送前去掉没有加密内容的 ThinkingBlock（扩展遇到会直接报错），提问续接只按已完成的工具批次回放、不带 reasoning。
//  扩展支持请求加密 reasoning 并按原顺序保留全部 reasoning 后，删除 buildRequestMessages，并在 AiAskQuestionUtils 保存、回放 reasoning 输出项
public class OpenAiResponsesDelegateChatModel extends DelegatingChatModel {

    /**
     * 扩展在 ThinkingBlock 上存放 reasoning 加密内容的元数据键，与 OpenAIResponsesChatModel 一致
     */
    static final String ENCRYPTED_REASONING_KEY = "openai.reasoning.encrypted_content";
    /**
     * 扩展在终态响应的元数据上存放响应状态（completed、incomplete）的键，与 OpenAIResponsesChatModel 一致
     */
    private static final String RESPONSE_STATUS_KEY = "openai.response.status";

    /**
     * 推理摘要：由模型选择详略
     */
    private static final String REASONING_SUMMARY_AUTO = "auto";
    private static final String REASONING_EFFORT_NONE = "none";

    /**
     * 思考参数里的 reasoning 对象，及扩展以「reasoning.字段」接收的字段
     */
    private static final String REASONING_KEY = "reasoning";
    private static final String REASONING_KEY_PREFIX = "reasoning.";
    private static final String REASONING_FIELD_EFFORT = "effort";
    private static final String REASONING_FIELD_SUMMARY = "summary";
    private static final Set<String> REASONING_FIELDS = SetUtils.asSet(REASONING_FIELD_SUMMARY, "context", "mode");
    /**
     * 思考参数中扩展可发送的其它顶层键：扩展白名单去掉 store、previous_response_id（无状态调用不能覆盖）
     */
    private static final Set<String> BODY_PARAM_KEYS = SetUtils.asSet("max_tool_calls", "prompt_cache_key",
            "prompt_cache_options", "service_tier", "safety_identifier");

    /**
     * 是否为 Azure OpenAI：型号为部署名（可为任意别名），必须由请求指定；温度与最大输出已由 AiChatUtils#buildGenerateOptions 按 Azure 语义决定，
     * 这里不再按 OpenAI 官方型号去掉 temperature（只补上 reasoning 对象里的推理强度，见 {@link #isSamplingUnsupported}）；推理摘要按 Azure 推理模型判断
     */
    private final boolean azure;

    public OpenAiResponsesDelegateChatModel(Model delegate, boolean azure) {
        super(delegate);
        this.azure = azure;
    }

    /**
     * 创建 Responses API 的模型
     *
     * @param baseUrl   接口地址，请求路径为 baseUrl + /responses
     * @param apiKey    API 密钥，不能为空
     * @param headers   请求 Header，可为空；Azure 已带上 api-key
     * @param modelName 默认型号：请求没有型号时使用
     * @param azure     是否为 Azure OpenAI
     * @return 模型
     */
    public static OpenAiResponsesDelegateChatModel build(String baseUrl, String apiKey, Map<String, String> headers,
                                                         String modelName, boolean azure) {
        Model delegate = OpenAIResponsesChatModel.builder().apiKey(apiKey).baseUrl(baseUrl).modelName(modelName)
                .stream(true).additionalHeaders(CollUtil.isEmpty(headers) ? null : headers).build();
        return new OpenAiResponsesDelegateChatModel(delegate, azure);
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        return Flux.defer(() -> {
            // 部署名必须由请求指定：Azure 没有可用的默认部署，不假造
            if (azure && (options == null || StrUtil.isBlank(options.getModelName()))) {
                throw new IllegalArgumentException("Azure OpenAI 的部署名不能为空");
            }
            // 流在终态事件之前结束（连接被截断）时报错：扩展只在 response.completed、response.incomplete 时返回带状态的终态响应，
            // 截断时流也正常完成，不报错、没有用量；按成功处理会执行半截的工具调用、保存半截的摘要
            AtomicBoolean terminated = new AtomicBoolean();
            return delegate.stream(buildRequestMessages(messages), tools, buildResponsesOptions(options))
                    .doOnNext(response -> {
                        if (isTerminalResponse(response)) {
                            terminated.set(true);
                        }
                    })
                    .concatWith(Flux.defer(() -> terminated.get() ? Flux.<ChatResponse>empty()
                            : Flux.<ChatResponse>error(new IllegalStateException(
                            "OpenAI Responses 流式响应在终态事件（response.completed、response.incomplete）之前结束，响应不完整"))));
        });
    }

    /**
     * 是否为终态响应：扩展处理 response.completed、response.incomplete 时，带上响应状态（finishReason 与元数据）和用量
     */
    private static boolean isTerminalResponse(ChatResponse response) {
        return response.getFinishReason() != null || response.getUsage() != null
                || (response.getMetadata() != null && response.getMetadata().containsKey(RESPONSE_STATUS_KEY));
    }

    // ========== 请求参数 ==========

    /**
     * 业务的请求参数转换为扩展的请求参数，见类注释
     */
    GenerateOptions buildResponsesOptions(GenerateOptions options) {
        if (options == null) {
            return null;
        }
        // 1. 思考参数：reasoning 对象的推理强度并入强类型字段，其余转换为扩展接收的键
        String model = StrUtil.blankToDefault(options.getModelName(), delegate.getModelName());
        String[] reasoningEffort = {options.getReasoningEffort()};
        Map<String, Object> bodyParams = buildBodyParams(options.getAdditionalBodyParams(), reasoningEffort);
        // 2. 会推理时请求可展示的推理摘要：已配置时以配置为准
        if (!bodyParams.containsKey(REASONING_KEY_PREFIX + REASONING_FIELD_SUMMARY)
                && isReasoningSummaryEnabled(model, reasoningEffort[0], azure)) {
            bodyParams.put(REASONING_KEY_PREFIX + REASONING_FIELD_SUMMARY, REASONING_SUMMARY_AUTO);
        }
        // 3. 采样参数（temperature、top_p）：推理时不接受，一起去掉
        boolean removeSampling = isSamplingUnsupported(model, options.getReasoningEffort(), reasoningEffort[0]);
        return copyOptions(options).reasoningEffort(reasoningEffort[0])
                .temperature(removeSampling ? null : options.getTemperature())
                .topP(removeSampling ? null : options.getTopP())
                .additionalBodyParams(bodyParams.isEmpty() ? null : bodyParams).build();
    }

    /**
     * 是否去掉采样参数（temperature、top_p）
     *
     * 1. OpenAI 官方：型号及推理强度不接受 temperature 时，top_p 同样不接受，见 {@link OpenAiDelegateChatModel#isTemperatureUnsupported}
     * 2. Azure：已由 AiChatUtils#buildGenerateOptions 按顶层 reasoning_effort、部署名决定；推理强度写在 reasoning 对象里时它读不到，
     *    这里按同一规则补上：指定了推理强度、部署名不是已知推理模型 ID（已知的已按型号处理）时，不发送采样参数
     *
     * @param model                 型号标识；Azure 为部署名
     * @param requestReasoningEffort 请求的顶层推理强度
     * @param reasoningEffort       合并 reasoning 对象之后的推理强度
     * @return 是否去掉
     */
    private boolean isSamplingUnsupported(String model, String requestReasoningEffort, String reasoningEffort) {
        if (!azure) {
            return OpenAiDelegateChatModel.isTemperatureUnsupported(model, reasoningEffort);
        }
        return requestReasoningEffort == null && reasoningEffort != null && !AiChatUtils.isAzureReasoningModel(model);
    }

    /**
     * 校验思考参数能否通过 Responses 发送，与发送时的转换规则一致（见 {@link #buildBodyParams}）：保存模型、会话调用前使用
     *
     * @param reasoningOptions 思考参数（reasoning_effort 写强类型字段，其余键追加到请求体），可为空
     * @throws IllegalArgumentException 有扩展发不出的键，或 reasoning.effort 与 reasoning_effort 不一致
     */
    public static void validateReasoningOptions(Map<String, Object> reasoningOptions) {
        if (CollUtil.isEmpty(reasoningOptions)) {
            return;
        }
        Map<String, Object> params = new LinkedHashMap<>(reasoningOptions);
        Object reasoningEffort = params.remove(AiReasoningUtils.OPENAI_REASONING_EFFORT);
        buildBodyParams(params, new String[]{reasoningEffort instanceof String ? (String) reasoningEffort : null});
    }

    /**
     * 思考参数转换为扩展接收的请求体参数
     *
     * 1. reasoning 对象（或 reasoning.字段）：effort 并入推理强度；summary、context、mode 转为 reasoning.字段
     * 2. 扩展可发送的其它键原样保留，见 {@link #BODY_PARAM_KEYS}
     * 3. 其它键（含无状态调用不能使用的 store、previous_response_id）：扩展只按白名单构建请求体，无法发送，直接报错
     *
     * @param params          思考参数追加的请求体，可为空
     * @param reasoningEffort 推理强度，长度为 1：reasoning 对象带 effort 时写回
     * @return 请求体参数，不为 null
     */
    private static Map<String, Object> buildBodyParams(Map<String, Object> params, String[] reasoningEffort) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (CollUtil.isEmpty(params)) {
            return result;
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String key = entry.getKey();
            if (REASONING_KEY.equals(key) && entry.getValue() instanceof Map) {
                for (Map.Entry<?, ?> field : ((Map<?, ?>) entry.getValue()).entrySet()) {
                    putReasoningField(result, String.valueOf(field.getKey()), field.getValue(), reasoningEffort);
                }
            } else if (StrUtil.startWith(key, REASONING_KEY_PREFIX)) {
                putReasoningField(result, key.substring(REASONING_KEY_PREFIX.length()), entry.getValue(), reasoningEffort);
            } else if (BODY_PARAM_KEYS.contains(key)) {
                result.put(key, entry.getValue());
            } else {
                throw buildUnsupportedException(key);
            }
        }
        return result;
    }

    private static void putReasoningField(Map<String, Object> result, String field, Object value, String[] reasoningEffort) {
        if (REASONING_FIELD_EFFORT.equals(field) && value instanceof String) {
            // 与 reasoning_effort 同时配置且不一致时，无法确定以哪个为准
            if (reasoningEffort[0] != null && !reasoningEffort[0].equals(value)) {
                throw new IllegalArgumentException(StrUtil.format("思考参数 reasoning.effort({}) 与 reasoning_effort({}) 不一致",
                        value, reasoningEffort[0]));
            }
            reasoningEffort[0] = (String) value;
            return;
        }
        if (!REASONING_FIELDS.contains(field)) {
            throw buildUnsupportedException(REASONING_KEY_PREFIX + field);
        }
        result.put(REASONING_KEY_PREFIX + field, value);
    }

    private static IllegalArgumentException buildUnsupportedException(String key) {
        return new IllegalArgumentException(StrUtil.format(
                "OpenAI Responses 不支持思考参数 {}：只能发送 reasoning_effort、reasoning（effort、summary、context、mode）及 {}，请调整模型的思考参数",
                key, BODY_PARAM_KEYS));
    }

    /**
     * 是否请求可展示的推理摘要（reasoning.summary=auto）
     *
     * 1. 指定了推理强度：none 以外的强度都会推理，请求摘要
     * 2. 未指定推理强度：OpenAI 官方只有默认就会推理的型号请求摘要，见 {@link OpenAiDelegateChatModel#isDefaultReasoningModel(String)}；
     *    Azure 按部署名是否为已知推理模型 ID（{@link AiChatUtils#isAzureReasoningModel(String)}），自定义别名无法判断真实型号，不请求；
     *    其它型号（例如 gpt-4.1）不接受 reasoning 参数，保持不发送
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

    // ========== 请求消息 ==========

    /**
     * 分级回放：助手消息去掉没有加密内容的 ThinkingBlock（只有摘要、或只有原始推理文本），其余原样保留
     *
     * 无状态调用下没有加密内容的 reasoning 无法回放，扩展遇到会直接报错；带加密内容的由扩展按 reasoning 输入项回放
     */
    static List<Msg> buildRequestMessages(List<Msg> messages) {
        if (messages == null) {
            return null;
        }
        List<Msg> result = new ArrayList<>(messages.size());
        for (Msg message : messages) {
            if (message == null || message.getRole() != MsgRole.ASSISTANT || !message.hasContentBlocks(ThinkingBlock.class)) {
                result.add(message);
                continue;
            }
            List<ContentBlock> blocks = new ArrayList<>(message.getContent().size());
            for (ContentBlock block : message.getContent()) {
                if (block instanceof ThinkingBlock && !hasEncryptedContent((ThinkingBlock) block)) {
                    continue;
                }
                blocks.add(block);
            }
            result.add(blocks.size() == message.getContent().size() ? message : message.withContent(blocks));
        }
        return result;
    }

    private static boolean hasEncryptedContent(ThinkingBlock block) {
        Map<String, Object> metadata = block.getMetadata();
        Object encryptedContent = metadata != null ? metadata.get(ENCRYPTED_REASONING_KEY) : null;
        return encryptedContent instanceof String && !((String) encryptedContent).isEmpty();
    }

}
