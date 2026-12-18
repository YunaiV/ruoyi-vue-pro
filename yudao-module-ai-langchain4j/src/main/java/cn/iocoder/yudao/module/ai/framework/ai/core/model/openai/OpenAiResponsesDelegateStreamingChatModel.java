package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.RequestBodyRewritingHttpClientBuilder;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.ImmutableSet;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.chat.response.CompleteToolCall;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.PartialThinkingContext;
import dev.langchain4j.model.chat.response.PartialToolCall;
import dev.langchain4j.model.chat.response.PartialToolCallContext;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import dev.langchain4j.model.openai.OpenAiResponsesChatRequestParameters;
import dev.langchain4j.model.openai.OpenAiResponsesChatResponseMetadata;
import dev.langchain4j.model.openai.OpenAiResponsesStreamingChatModel;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * OpenAI Responses API 的 {@link StreamingChatModel} 委托实现：复用 LangChain4j 的 {@link OpenAiResponsesStreamingChatModel}
 *
 * 由 AiModelFactoryImpl 按端点选择，只用于：
 * 1. OpenAI 平台的官方端点（默认地址、api.openai.com 及其数据驻留子域名，见 {@link OpenAiDelegateStreamingChatModel#isOfficialEndpoint(String)}）
 * 2. Azure OpenAI 平台配置为 v1 接口地址（以 /openai/v1 结尾）时，见 {@link #azure}
 * 厂商中转、Azure 根地址等仍走 Chat Completions
 *
 * 业务按平台统一构建 {@link OpenAiChatRequestParameters}（见 AiChatUtils#buildChatRequestParameters），这里在发送前转换，调用方不需要判断端点：
 * 1. 型号、temperature（OpenAI 官方：不接受 temperature 的型号与推理强度去掉；Azure：已按 Azure 语义决定，原样发送）、top_p、
 *    最大输出 Token（max_completion_tokens 优先，其次 max_tokens，发送为 max_output_tokens）；Responses 不支持的 top_k、惩罚项、停止词不发送
 * 2. 推理强度原样发送；会推理时请求可展示的推理摘要（reasoning.summary=auto），摘要增量经 onPartialThinking 回调
 * 3. 工具、工具选择、并行工具调用、结构化输出原样带上；思考参数的其它键追加到请求体顶层，不能覆盖无状态调用的字段，见 {@link #PROTECTED_FIELDS}
 *
 * 无状态调用（store=false，include reasoning.encrypted_content）。LangChain4j 只保留一次响应里第一个 reasoning 的加密内容、回放时不带 reasoning 的编号，
 * 由本类在业务层补齐：
 * 1. 响应结束时从完整响应（response.completed）按原顺序解析全部输出项，挂在助手消息的属性上，见 {@link #OUTPUT_ITEMS_KEY}
 * 2. 再次发送带输出项的助手消息时，按原顺序拆成 LangChain4j 能转换的助手消息；reasoning 的编号随加密内容编码，
 *    由请求体改写（{@link RequestBodyRewritingHttpClientBuilder}）还原为 reasoning 的 id
 *
 * 实例由 AiModelFactoryImpl 按供应商缓存；思考参数追加的请求体只能在构建客户端时指定，按其内容路由到各自的客户端（有上限、按访问过期）
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】AiMessage 提供按原顺序、可持久化的回放项（每个 reasoning 的加密内容、摘要与 call_id）并按序回放后，删除 OUTPUT_ITEMS_KEY 的解析、挂载与展开，OpenAiResponsesOutputItem 改用官方类型 https://github.com/langchain4j/langchain4j/issues/7661
@Slf4j
public class OpenAiResponsesDelegateStreamingChatModel extends DelegatingStreamingChatModel {

    /**
     * 助手消息上 Responses 输出项的属性键：值为 {@link OpenAiResponsesOutputItem} 列表，按原顺序
     */
    public static final String OUTPUT_ITEMS_KEY = "yudao_responses_output_items";
    /**
     * LangChain4j 回放 reasoning 加密内容使用的属性键，与 OpenAiResponsesClient 一致
     */
    static final String ENCRYPTED_REASONING_KEY = "encrypted_reasoning";
    /**
     * 无状态调用时返回 reasoning 加密内容的 include 项
     */
    public static final String INCLUDE_ENCRYPTED_REASONING = "reasoning.encrypted_content";
    // TODO @AI：【等官方库】回放 reasoning 时带上它的 id 后，删除编号编码及 rewriteRequestBody 中的还原；https://github.com/langchain4j/langchain4j/issues/7661 未写明 reasoning id，实现后仍要核对
    /**
     * 编码进加密内容的 reasoning 编号的前缀与分隔：只在本类与请求体改写之间使用，发出前还原，不会发给供应商
     */
    private static final String REASONING_ID_PREFIX = "yudao-reasoning-id:";
    private static final char REASONING_ID_SEPARATOR = '|';

    /**
     * 推理摘要：由模型选择详略
     */
    private static final String REASONING_SUMMARY_AUTO = "auto";
    private static final String REASONING_EFFORT_NONE = "none";
    /**
     * 思考参数追加到请求体时不能覆盖的字段：无状态调用相关字段由本类固定（store=false、回传加密 reasoning），
     * 型号、输入、流式、工具由 SDK 负责
     */
    private static final Set<String> PROTECTED_FIELDS = ImmutableSet.of("store", "include", "previous_response_id",
            "conversation", "background", "model", "input", "stream", "tools", "tool_choice");

    // TODO @AI：【等官方库】Responses 请求参数支持按请求追加自定义字段后，删除按追加请求体路由的客户端缓存及 rewriteRequestBody 中的追加 https://github.com/langchain4j/langchain4j/issues/7662
    /**
     * 每个供应商缓存的客户端上限：按思考参数追加的请求体区分
     */
    private static final int MAX_CLIENTS = 16;
    /**
     * 客户端多久未使用后过期
     */
    private static final Duration CLIENT_EXPIRE = Duration.ofMinutes(30);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * 按追加的请求体创建原生客户端：入参为空 Map 时即 {@link #delegate}
     */
    private final Function<Map<String, Object>, StreamingChatModel> clientFactory;
    /**
     * 追加的请求体（JSON）→ 原生客户端
     */
    private final Cache<String, StreamingChatModel> clients = CacheBuilder.newBuilder()
            .maximumSize(MAX_CLIENTS).expireAfterAccess(CLIENT_EXPIRE).build();
    /**
     * 是否为 Azure OpenAI：型号为部署名（可为任意别名），必须由请求指定；温度与最大输出已由 AiChatUtils#buildChatRequestParameters 按 Azure 语义决定，
     * 这里不再按 OpenAI 官方型号去掉 temperature；推理摘要按 Azure 推理模型判断
     */
    private final boolean azure;

    /**
     * @param clientFactory 按追加的请求体创建原生客户端，见 {@link #buildClient}
     * @param azure         是否为 Azure OpenAI
     */
    public OpenAiResponsesDelegateStreamingChatModel(Function<Map<String, Object>, StreamingChatModel> clientFactory,
                                                     boolean azure) {
        super(clientFactory.apply(Collections.<String, Object>emptyMap()));
        this.clientFactory = clientFactory;
        this.azure = azure;
    }

    /**
     * 创建 Responses API 的原生客户端：无状态调用，回传 reasoning 加密内容；请求体按 {@link #rewriteRequestBody} 改写；
     * 流在终态事件之前关闭时补一次失败通知，见 {@link OpenAiResponsesTerminalGuardListener}
     *
     * @param baseUrl   接口地址，请求路径为 baseUrl + /responses
     * @param apiKey    API 密钥，为空时不发送 Authorization（如 Azure 用 api-key Header 鉴权）
     * @param headers   供应商的请求 Header，可为空 Map
     * @param modelName 默认型号：请求没有型号时使用；不能为空（LangChain4j 构建时校验）
     * @param extraBody 追加到请求体顶层的字段，可为空 Map
     * @param timeout   超时时间：连接、两次数据之间的最长等待
     * @return 原生客户端
     */
    public static StreamingChatModel buildClient(String baseUrl, String apiKey, Map<String, String> headers,
                                                 String modelName, Map<String, Object> extraBody, Duration timeout) {
        HttpClientBuilder httpClientBuilder = HttpClientBuilderLoader.loadHttpClientBuilder()
                .connectTimeout(timeout).readTimeout(timeout);
        OpenAiResponsesStreamingChatModel.Builder builder = OpenAiResponsesStreamingChatModel.builder()
                .httpClientBuilder(new RequestBodyRewritingHttpClientBuilder(httpClientBuilder,
                        body -> rewriteRequestBody(body, extraBody), OpenAiResponsesTerminalGuardListener::new))
                .baseUrl(baseUrl).modelName(modelName)
                .store(false).include(Collections.singletonList(INCLUDE_ENCRYPTED_REASONING))
                .logRequests(false).logResponses(false);
        if (StrUtil.isNotBlank(apiKey)) {
            builder.apiKey(apiKey);
        }
        if (CollUtil.isNotEmpty(headers)) {
            builder.customHeaders(headers);
        }
        return builder.build();
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        // 1. 部署名必须由请求指定：Azure 没有可用的默认部署，不假造
        ChatRequestParameters parameters = request.parameters() != null ? request.parameters()
                : ChatRequestParameters.builder().build();
        if (azure && StrUtil.isBlank(parameters.modelName())) {
            throw new IllegalArgumentException("Azure OpenAI 的部署名不能为空");
        }
        // 2. 请求参数转换为 Responses 的；带输出项的助手消息按原顺序展开
        ChatRequest apiRequest = ChatRequest.builder().messages(buildRequestMessages(request.messages()))
                .parameters(buildResponsesParameters(parameters)).build();
        // 3. 按思考参数追加的请求体路由到各自的客户端；响应结束时补上全部输出项
        Map<String, Object> extraBody = getExtraBody(parameters);
        StreamingChatModel client = extraBody.isEmpty() ? delegate
                : clients.asMap().computeIfAbsent(toJson(new TreeMap<>(extraBody)), key -> clientFactory.apply(extraBody));
        client.chat(apiRequest, new OutputItemsResponseHandler(handler));
    }

    @Override
    public ChatRequestParameters defaultRequestParameters() {
        // Azure 没有默认型号：原生客户端构建时必须有型号，请求时总是用请求的部署名覆盖
        ChatRequestParameters defaults = delegate.defaultRequestParameters();
        return azure ? OpenAiResponsesChatRequestParameters.builder().overrideWith(defaults).modelName(null).build()
                : defaults;
    }

    // ========== 请求参数 ==========

    /**
     * 业务的请求参数转换为 Responses 的请求参数，见类注释；已是 Responses 的参数原样使用
     */
    ChatRequestParameters buildResponsesParameters(ChatRequestParameters parameters) {
        if (parameters instanceof OpenAiResponsesChatRequestParameters) {
            return parameters;
        }
        OpenAiChatRequestParameters openAiParameters = parameters instanceof OpenAiChatRequestParameters
                ? (OpenAiChatRequestParameters) parameters : null;
        // 1.1 型号与推理强度：请求没有型号时（供应商连通测试），按客户端的默认型号判断
        String reasoningEffort = openAiParameters != null ? openAiParameters.reasoningEffort() : null;
        String model = StrUtil.blankToDefault(parameters.modelName(), delegate.defaultRequestParameters().modelName());
        OpenAiResponsesChatRequestParameters.Builder builder = OpenAiResponsesChatRequestParameters.builder()
                .modelName(parameters.modelName()).topP(parameters.topP())
                .toolSpecifications(parameters.toolSpecifications()).toolChoice(parameters.toolChoice())
                .responseFormat(parameters.responseFormat()).reasoningEffort(reasoningEffort);
        // 1.2 温度：官方型号及推理强度不接受时不发送；Azure 已按 Azure 语义决定，原样发送
        if (parameters.temperature() != null
                && (azure || !OpenAiDelegateStreamingChatModel.isTemperatureUnsupported(model, reasoningEffort))) {
            builder.temperature(parameters.temperature());
        }
        // 1.3 最大输出 Token：max_completion_tokens 优先，其次 max_tokens
        Integer maxOutputTokens = parameters.maxOutputTokens();
        if (openAiParameters != null) {
            if (openAiParameters.maxCompletionTokens() != null) {
                maxOutputTokens = openAiParameters.maxCompletionTokens();
            }
            builder.parallelToolCalls(openAiParameters.parallelToolCalls());
        }
        builder.maxOutputTokens(maxOutputTokens);
        // 2. 会推理时请求可展示的推理摘要
        if (isReasoningSummaryEnabled(model, reasoningEffort, azure)) {
            builder.reasoningSummary(REASONING_SUMMARY_AUTO);
        }
        return builder.build();
    }

    /**
     * 思考参数追加到请求体的字段：去掉不能覆盖的字段，见 {@link #PROTECTED_FIELDS}
     */
    private static Map<String, Object> getExtraBody(ChatRequestParameters parameters) {
        Map<String, Object> customParameters = parameters instanceof OpenAiChatRequestParameters
                ? ((OpenAiChatRequestParameters) parameters).customParameters() : null;
        if (CollUtil.isEmpty(customParameters)) {
            return Collections.emptyMap();
        }
        Map<String, Object> extraBody = new LinkedHashMap<>(customParameters);
        extraBody.keySet().removeAll(PROTECTED_FIELDS);
        return extraBody;
    }

    /**
     * 是否请求可展示的推理摘要（reasoning.summary=auto）
     *
     * 1. 指定了推理强度：none 以外的强度都会推理，请求摘要
     * 2. 未指定推理强度：OpenAI 官方只有默认就会推理的型号请求摘要，见 {@link OpenAiDelegateStreamingChatModel#isDefaultReasoningModel(String)}；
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
        return azure ? AiChatUtils.isAzureReasoningModel(model) : OpenAiDelegateStreamingChatModel.isDefaultReasoningModel(model);
    }

    // ========== 请求消息：按原顺序回放输出项 ==========

    /**
     * 带输出项的助手消息按原顺序展开，其余消息原样保留
     */
    static List<ChatMessage> buildRequestMessages(List<ChatMessage> messages) {
        List<ChatMessage> result = new ArrayList<>(messages.size());
        for (ChatMessage message : messages) {
            List<OpenAiResponsesOutputItem> items = message instanceof AiMessage
                    ? getOutputItems((AiMessage) message) : Collections.<OpenAiResponsesOutputItem>emptyList();
            if (items.isEmpty() || !isToolCallsMatched((AiMessage) message, items)) {
                result.add(message);
                continue;
            }
            result.addAll(expandOutputItems(items));
        }
        return result;
    }

    /**
     * 输出项里的工具调用与助手消息的工具调用是否一致（编号、顺序）：不一致时不按输出项回放，避免工具结果对不上调用
     */
    private static boolean isToolCallsMatched(AiMessage message, List<OpenAiResponsesOutputItem> items) {
        List<String> itemCallIds = new ArrayList<>();
        for (OpenAiResponsesOutputItem item : items) {
            if (OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL.equals(item.getType())) {
                itemCallIds.add(item.getCallId());
            }
        }
        List<String> messageCallIds = new ArrayList<>();
        if (message.hasToolExecutionRequests()) {
            for (ToolExecutionRequest toolCall : message.toolExecutionRequests()) {
                messageCallIds.add(toolCall.id());
            }
        }
        return itemCallIds.equals(messageCallIds);
    }

    /**
     * 输出项按原顺序拆成 LangChain4j 能转换的助手消息：LangChain4j 把一条助手消息转换为「reasoning、正文、工具调用」的固定顺序，
     * 所以遇到排在正文、工具调用之后的 reasoning，或排在工具调用之后的正文时，另起一条
     *
     * 没有加密内容的 reasoning 不回放：无状态调用下只有编号的 reasoning 会被拒绝
     */
    private static List<ChatMessage> expandOutputItems(List<OpenAiResponsesOutputItem> items) {
        List<ChatMessage> messages = new ArrayList<>();
        OpenAiResponsesOutputItem reasoning = null;
        String text = null;
        List<ToolExecutionRequest> toolCalls = new ArrayList<>();
        for (OpenAiResponsesOutputItem item : items) {
            if (OpenAiResponsesOutputItem.TYPE_REASONING.equals(item.getType())) {
                if (StrUtil.isEmpty(item.getEncryptedContent())) {
                    continue;
                }
                if (reasoning != null || text != null || !toolCalls.isEmpty()) {
                    messages.add(buildAiMessage(reasoning, text, toolCalls));
                    text = null;
                    toolCalls = new ArrayList<>();
                }
                reasoning = item;
            } else if (OpenAiResponsesOutputItem.TYPE_MESSAGE.equals(item.getType())) {
                if (StrUtil.isEmpty(item.getText())) {
                    continue;
                }
                if (text != null || !toolCalls.isEmpty()) {
                    messages.add(buildAiMessage(reasoning, text, toolCalls));
                    reasoning = null;
                    toolCalls = new ArrayList<>();
                }
                text = item.getText();
            } else if (OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL.equals(item.getType())) {
                toolCalls.add(ToolExecutionRequest.builder().id(item.getCallId()).name(item.getName())
                        .arguments(StrUtil.blankToDefault(item.getArguments(), "{}")).build());
            }
        }
        if (reasoning != null || text != null || !toolCalls.isEmpty()) {
            messages.add(buildAiMessage(reasoning, text, toolCalls));
        }
        return messages;
    }

    /**
     * 构建一条交给 LangChain4j 的助手消息：reasoning 的加密内容放在 LangChain4j 回放使用的属性上，编号编码在前，发出前还原
     */
    private static AiMessage buildAiMessage(OpenAiResponsesOutputItem reasoning, String text,
                                            List<ToolExecutionRequest> toolCalls) {
        AiMessage.Builder builder = AiMessage.builder().text(text).toolExecutionRequests(toolCalls);
        if (reasoning != null) {
            builder.thinking(StrUtil.emptyToNull(reasoning.getSummary())).attributes(Collections.<String, Object>singletonMap(
                    ENCRYPTED_REASONING_KEY, encodeReasoning(reasoning.getId(), reasoning.getEncryptedContent())));
        }
        return builder.build();
    }

    private static String encodeReasoning(String id, String encryptedContent) {
        return StrUtil.isEmpty(id) ? encryptedContent : REASONING_ID_PREFIX + id + REASONING_ID_SEPARATOR + encryptedContent;
    }

    /**
     * 获得助手消息上的 Responses 输出项
     *
     * @param message 助手消息
     * @return 输出项，按原顺序；没有时返回空列表
     */
    @SuppressWarnings("unchecked")
    public static List<OpenAiResponsesOutputItem> getOutputItems(AiMessage message) {
        Object items = message != null ? message.attributes().get(OUTPUT_ITEMS_KEY) : null;
        return items instanceof List ? (List<OpenAiResponsesOutputItem>) items : Collections.<OpenAiResponsesOutputItem>emptyList();
    }

    /**
     * 构建带 Responses 输出项的助手消息：正文、工具调用供其它逻辑（文本统计、工具执行）使用，发送时按输出项回放
     *
     * @param text      正文，可为空
     * @param toolCalls 工具调用，须与输出项里的工具调用一致
     * @param items     输出项，按原顺序
     * @return 助手消息
     */
    public static AiMessage buildAiMessage(String text, List<ToolExecutionRequest> toolCalls,
                                           List<OpenAiResponsesOutputItem> items) {
        return AiMessage.builder().text(StrUtil.emptyToNull(text)).toolExecutionRequests(toolCalls)
                .attributes(Collections.<String, Object>singletonMap(OUTPUT_ITEMS_KEY,
                        Collections.unmodifiableList(new ArrayList<>(items)))).build();
    }

    // ========== 请求体改写 ==========

    /**
     * 改写 Responses 的请求体：还原 reasoning 的编号，追加思考参数的字段（不覆盖 {@link #PROTECTED_FIELDS}）
     *
     * @param body      LangChain4j 生成的请求体
     * @param extraBody 追加的字段，可为空 Map
     * @return 发出的请求体；不需要改写时原样返回
     */
    static String rewriteRequestBody(String body, Map<String, Object> extraBody) {
        if (!body.contains(REASONING_ID_PREFIX) && CollUtil.isEmpty(extraBody)) {
            return body;
        }
        JsonNode root = readTree(body);
        if (!(root instanceof ObjectNode)) {
            return body;
        }
        ObjectNode payload = (ObjectNode) root;
        // 1. reasoning：编号编码在加密内容前，拆开后分别写回
        for (JsonNode item : payload.path("input")) {
            JsonNode encryptedContent = item.get("encrypted_content");
            if (!(item instanceof ObjectNode) || encryptedContent == null || !encryptedContent.isTextual()
                    || !encryptedContent.asText().startsWith(REASONING_ID_PREFIX)) {
                continue;
            }
            String value = encryptedContent.asText().substring(REASONING_ID_PREFIX.length());
            int separator = value.indexOf(REASONING_ID_SEPARATOR);
            if (separator < 0) {
                continue;
            }
            ((ObjectNode) item).put("id", value.substring(0, separator));
            ((ObjectNode) item).put("encrypted_content", value.substring(separator + 1));
        }
        // 2. 思考参数的其它字段：追加到顶层，同名时覆盖
        if (CollUtil.isNotEmpty(extraBody)) {
            for (Map.Entry<String, Object> entry : extraBody.entrySet()) {
                if (!PROTECTED_FIELDS.contains(entry.getKey())) {
                    payload.set(entry.getKey(), OBJECT_MAPPER.valueToTree(entry.getValue()));
                }
            }
        }
        return toJson(payload);
    }

    // ========== 响应：按原顺序解析输出项 ==========

    /**
     * 从完整响应（response.completed、response.incomplete 事件）按原顺序解析输出项：
     * 带加密内容的 reasoning、非空正文、工具调用；托管工具等其它输出项不保存
     *
     * @param metadata 响应元数据
     * @return 输出项；拿不到完整响应时返回 null
     */
    static List<OpenAiResponsesOutputItem> parseOutputItems(ChatResponseMetadata metadata) {
        if (!(metadata instanceof OpenAiResponsesChatResponseMetadata)) {
            return null;
        }
        List<ServerSentEvent> events = ((OpenAiResponsesChatResponseMetadata) metadata).rawServerSentEvents();
        JsonNode output = null;
        for (int i = CollUtil.size(events) - 1; i >= 0 && output == null; i--) {
            String data = events.get(i).data();
            if (StrUtil.isBlank(data) || !data.trim().startsWith("{")) {
                continue;
            }
            // 解析失败的事件跳过：LangChain4j 同样不处理
            JsonNode event;
            try {
                event = OBJECT_MAPPER.readTree(data);
            } catch (JsonProcessingException ex) {
                continue;
            }
            String type = getText(event, "type");
            if ("response.completed".equals(type) || "response.incomplete".equals(type)) {
                output = event.path("response").path("output");
            }
        }
        if (output == null || !output.isArray()) {
            return null;
        }
        List<OpenAiResponsesOutputItem> items = new ArrayList<>();
        for (JsonNode node : output) {
            OpenAiResponsesOutputItem item = parseOutputItem(node);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    /**
     * 解析单个输出项：字段缺失或为 null 时按没有处理（不会成为字面量 "null"）；没有加密内容的 reasoning、空正文、
     * 缺少 call_id 或名称的工具调用不保存，回放时与 LangChain4j 的工具调用对不上，按原 tool call 回放
     */
    private static OpenAiResponsesOutputItem parseOutputItem(JsonNode node) {
        String type = getText(node, "type");
        String id = StrUtil.emptyToNull(getText(node, "id"));
        if (OpenAiResponsesOutputItem.TYPE_REASONING.equals(type)) {
            String encryptedContent = getText(node, "encrypted_content");
            if (StrUtil.isEmpty(encryptedContent)) {
                return null;
            }
            StringBuilder summary = new StringBuilder();
            for (JsonNode summaryItem : node.path("summary")) {
                if ("summary_text".equals(getText(summaryItem, "type"))) {
                    summary.append(StrUtil.nullToEmpty(getText(summaryItem, "text")));
                }
            }
            return new OpenAiResponsesOutputItem().setType(type).setId(id)
                    .setSummary(StrUtil.emptyToNull(summary.toString())).setEncryptedContent(encryptedContent);
        }
        if (OpenAiResponsesOutputItem.TYPE_MESSAGE.equals(type)) {
            StringBuilder text = new StringBuilder();
            for (JsonNode content : node.path("content")) {
                if ("output_text".equals(getText(content, "type"))) {
                    text.append(StrUtil.nullToEmpty(getText(content, "text")));
                }
            }
            return text.length() > 0 ? new OpenAiResponsesOutputItem().setType(type).setId(id).setText(text.toString()) : null;
        }
        if (OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL.equals(type)) {
            String callId = getText(node, "call_id");
            String name = getText(node, "name");
            if (StrUtil.hasBlank(callId, name)) {
                return null;
            }
            return new OpenAiResponsesOutputItem().setType(type).setId(id).setCallId(callId).setName(name)
                    .setArguments(StrUtil.blankToDefault(getText(node, "arguments"), "{}"));
        }
        return null;
    }

    /**
     * 字符串字段的值：缺失、为 null 或不是字符串时返回 null
     */
    private static String getText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    /**
     * 完整响应补上全部输出项：替换 LangChain4j 只保留第一个 reasoning 的加密内容属性；
     * 去掉元数据里的原始事件与原始响应（含加密内容），用量、编号、结束原因不变
     */
    static ChatResponse withOutputItems(ChatResponse response) {
        List<OpenAiResponsesOutputItem> items = response.metadata() != null
                ? parseOutputItems(response.metadata()) : null;
        if (items == null || response.aiMessage() == null) {
            return response;
        }
        AiMessage aiMessage = response.aiMessage();
        Map<String, Object> attributes = new LinkedHashMap<>(aiMessage.attributes());
        attributes.remove(ENCRYPTED_REASONING_KEY);
        attributes.put(OUTPUT_ITEMS_KEY, Collections.unmodifiableList(items));
        OpenAiResponsesChatResponseMetadata metadata = ((OpenAiResponsesChatResponseMetadata) response.metadata()).toBuilder()
                .rawServerSentEvents(null).rawHttpResponse(null).build();
        return ChatResponse.builder().aiMessage(aiMessage.toBuilder().attributes(attributes).build())
                .metadata(metadata).build();
    }

    private static JsonNode readTree(String json) {
        try {
            return OBJECT_MAPPER.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("OpenAI Responses 的 JSON 解析失败", ex);
        }
    }

    private static String toJson(Object value) {
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("OpenAI Responses 的 JSON 序列化失败", ex);
        }
    }

    /**
     * 完整响应到达时补上全部输出项的回调，其余回调原样转交（含流式句柄，取消仍可用）
     */
    private static class OutputItemsResponseHandler implements StreamingChatResponseHandler {

        private final StreamingChatResponseHandler delegate;

        OutputItemsResponseHandler(StreamingChatResponseHandler delegate) {
            this.delegate = delegate;
        }

        @Override
        public void onPartialResponse(String partialResponse) {
            delegate.onPartialResponse(partialResponse);
        }

        @Override
        public void onPartialResponse(PartialResponse partialResponse, PartialResponseContext context) {
            delegate.onPartialResponse(partialResponse, context);
        }

        @Override
        public void onPartialThinking(PartialThinking partialThinking) {
            delegate.onPartialThinking(partialThinking);
        }

        @Override
        public void onPartialThinking(PartialThinking partialThinking, PartialThinkingContext context) {
            delegate.onPartialThinking(partialThinking, context);
        }

        @Override
        public void onPartialToolCall(PartialToolCall partialToolCall) {
            delegate.onPartialToolCall(partialToolCall);
        }

        @Override
        public void onPartialToolCall(PartialToolCall partialToolCall, PartialToolCallContext context) {
            delegate.onPartialToolCall(partialToolCall, context);
        }

        @Override
        public void onCompleteToolCall(CompleteToolCall completeToolCall) {
            delegate.onCompleteToolCall(completeToolCall);
        }

        @Override
        public void onUnmappedRawEvent(Object rawEvent) {
            delegate.onUnmappedRawEvent(rawEvent);
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            ChatResponse response;
            try {
                response = withOutputItems(completeResponse);
            } catch (RuntimeException ex) {
                // 解析失败不影响本轮：按 LangChain4j 的原始响应继续，回放时退回 LangChain4j 的默认行为。
                // 只记异常类型，异常信息可能带响应片段（含加密内容）
                log.warn("[onCompleteResponse][OpenAI Responses 输出项解析失败({})，按原始响应继续]",
                        ex.getClass().getSimpleName());
                response = completeResponse;
            }
            delegate.onCompleteResponse(response);
        }

        @Override
        public void onError(Throwable error) {
            delegate.onError(error);
        }

    }

}
