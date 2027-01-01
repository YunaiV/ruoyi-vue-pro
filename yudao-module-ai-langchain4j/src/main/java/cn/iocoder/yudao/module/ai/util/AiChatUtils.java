package cn.iocoder.yudao.module.ai.util;

import reactor.core.publisher.Flux;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.PartialResponse;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.exception.HttpException;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.anthropic.AnthropicReasoningChatRequestParameters;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.ollama.OllamaThinkChatRequestParameters;
import dev.langchain4j.model.anthropic.AnthropicChatRequestParameters;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.ollama.OllamaChatRequestParameters;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * AI 对话的工具类
 *
 * 构建对话的请求参数、消息，读取对话响应的内容，识别供应商拒绝的「输入上下文超窗」。
 * 思考档位见 {@link AiReasoningUtils}，Token 用量与响应元数据见 {@link AiUsageUtils}
 *
 * @author 芋道源码
 */
public class AiChatUtils {

    /**
     * 通义千问支持多模态的模型
     *
     * @see <a href="https://bailian.console.aliyun.com/cn-beijing/?tab=model#/model-market/all?providers=qwen&capabilities=VU">模型广场</a>
     * @see <a href="https://help.aliyun.com/zh/model-studio/error-code#error-url">必须开启 withMultiModel 参数</a>
     */
    public static final Set<String> TONG_YI_MULTI_MODELS = SetUtils.asSet(
            // qwen3.5 / 3.6 / 3.7 / 3.8 系列（统一多模态主干）
            "qwen3.8-max", "qwen3.8-flash",
            "qwen3.7-max", "qwen3.7-plus", "qwen3.7-flash",
            "qwen3.6-plus", "qwen3.6-flash",
            "qwen3.5-plus", "qwen3.5-flash",
            // qwen-vl 视觉理解
            "qwen3-vl-plus", "qwen3-vl-flash",
            "qwen-vl-max", "qwen-vl-plus",
            "qwen2.5-vl-72b-instruct", "qwen2.5-vl-32b-instruct",
            "qwen2.5-vl-7b-instruct", "qwen2.5-vl-3b-instruct",
            // qvq 视觉推理
            "qvq-max", "qvq-plus",
            // qwen-omni 全模态
            "qwen3.8-omni-flash",
            "qwen3.5-omni-plus", "qwen3.5-omni-flash",
            "qwen3-omni-flash", "qwen-omni-turbo"
    );

    /**
     * Azure OpenAI 的推理模型 ID：Chat Completions 只接受 max_completion_tokens，不接受 max_tokens
     *
     * 部署名与模型 ID 一致（可带日期快照后缀）时才能识别；自定义部署名无法判断真实型号
     *
     * @see <a href="https://learn.microsoft.com/en-us/azure/foundry/openai/how-to/reasoning#api-and-feature-support">API and feature support</a>
     */
    private static final Set<String> AZURE_REASONING_MODELS = SetUtils.asSet(
            // GPT-6
            "gpt-6-astra", "gpt-6-sol", "gpt-6-luna", "gpt-6.1-sol", "gpt-6.1-terra", "gpt-6.2-astra", "gpt-6.2-sol",
            // GPT-5
            "gpt-5.6-sol", "gpt-5.6-terra", "gpt-5.6-luna", "gpt-5.5",
            "gpt-5.4", "gpt-5.4-mini", "gpt-5.4-nano", "gpt-5.4-pro",
            "gpt-5.3-codex", "gpt-5.2", "gpt-5.2-codex",
            "gpt-5.1", "gpt-5.1-chat", "gpt-5.1-codex", "gpt-5.1-codex-max", "gpt-5.1-codex-mini",
            "gpt-5", "gpt-5-mini", "gpt-5-nano", "gpt-5-pro", "gpt-5-codex",
            // o 系列
            "o1", "o3", "o3-mini", "o3-pro", "o4-mini", "codex-mini");
    /**
     * Azure OpenAI 推理模型中，文档明确接受 temperature 的型号
     *
     * Azure 文档的 GPT-6 表格标注各型号均支持 temperature，但「Unsupported parameters」只排除 GPT-6 Astra，
     * 两处都允许的只有 gpt-6-astra；其它推理模型保守不发送
     */
    private static final Set<String> AZURE_TEMPERATURE_REASONING_MODELS = SetUtils.asSet("gpt-6-astra");

    /**
     * Azure OpenAI 的部署名是否为已知推理模型 ID（可带日期快照后缀）；自定义部署名无法判断真实型号，返回 false
     *
     * @param deploymentName 部署名
     * @return 是否为已知推理模型
     */
    public static boolean isAzureReasoningModel(String deploymentName) {
        return AZURE_REASONING_MODELS.contains(getBaseModel(deploymentName));
    }

    /**
     * 型号标识的日期快照后缀，例如 gpt-5-2025-08-07
     */
    private static final Pattern SNAPSHOT_SUFFIX = Pattern.compile("-\\d{4}-\\d{2}-\\d{2}$");

    /**
     * 型号标识去掉首尾空白、转小写，并去掉日期快照后缀，例如 gpt-5-2025-08-07 转为 gpt-5
     *
     * @param model 型号标识
     * @return 基础型号标识；model 为 null 时返回 null
     */
    public static String getBaseModel(String model) {
        return model == null ? null : SNAPSHOT_SUFFIX.matcher(model.trim().toLowerCase(Locale.ROOT)).replaceFirst("");
    }

    public static ChatRequestParameters buildChatRequestParameters(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens) {
        return buildChatRequestParameters(platform, model, temperature, maxTokens, null, null, null);
    }

    /**
     * 构建模型请求参数（带思考参数、采样参数）
     *
     * 工具不在这里设置：由会话的工具循环在每次模型请求时带上工具定义
     *
     * @param reasoningOptions 思考参数（{@link AiReasoningUtils#getReasoningOptions} 返回的深拷贝），null 表示未配置思考。
     *                       OpenAI 路由（含 Azure）reasoning_effort 写强类型字段、其余键追加到请求体；DeepSeek 族、通义整体追加到请求体；
     *                       Anthropic、Ollama 见各分支
     * @param topP 核采样参数 Top-P，null 表示使用厂商默认值。跟随 temperature 的发送规则：
     *             Azure 推理模型、Anthropic 已配置思考时不发送
     * @param topK Top-K 候选词采样参数，null 表示使用厂商默认值。只有通义、Anthropic（未配置思考）、Ollama 发送；
     *             OpenAI Chat Completions 协议没有 top_k，OpenAI 兼容的平台不发送
     */
    @SuppressWarnings("unchecked")
    public static ChatRequestParameters buildChatRequestParameters(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens,
                                                                   Map<String, Object> reasoningOptions, Double topP, Integer topK) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA: {
                // 通义走 OpenAI 兼容模式：enable_thinking、thinking_budget、top_k 都是请求体的扩展参数
                Map<String, Object> customParameters = new LinkedHashMap<>();
                if (topK != null) {
                    customParameters.put("top_k", topK);
                }
                if (reasoningOptions != null) {
                    customParameters.putAll(reasoningOptions);
                }
                OpenAiChatRequestParameters.Builder builder = OpenAiChatRequestParameters.builder().modelName(model)
                        .temperature(temperature).topP(topP).maxOutputTokens(maxTokens);
                if (!customParameters.isEmpty()) {
                    builder.customParameters(customParameters);
                }
                return builder.build();
            }
            case DEEPSEEK:
            case BYTEDANCE: // OpenAI 兼容协议
            case TENCENT: // OpenAI 兼容协议
            case SILICONFLOW: // OpenAI 兼容协议
            case BAIDU: // OpenAI 兼容协议
            case ZHIPU: // OpenAI 兼容协议
            case IFLYTEK: // OpenAI 兼容协议
            case MINIMAX: // OpenAI 兼容协议
            case MOONSHOT: // OpenAI 兼容协议
            case BAICHUAN: // OpenAI 兼容协议
            case STEPFUN: // OpenAI 兼容协议
            case XIAOMI: { // OpenAI 兼容协议
                OpenAiChatRequestParameters.Builder builder = OpenAiChatRequestParameters.builder().modelName(model)
                        .temperature(temperature).topP(topP).maxOutputTokens(maxTokens);
                // 思考参数整体追加到请求体：每次请求各自携带
                if (reasoningOptions != null) {
                    builder.customParameters(reasoningOptions);
                }
                return builder.build();
            }
            case OPENAI:
            case GEMINI: // OpenAI 兼容协议
            case GROK: { // OpenAI 兼容协议
                OpenAiChatRequestParameters.Builder builder = OpenAiChatRequestParameters.builder().modelName(model)
                        .temperature(temperature).topP(topP).maxOutputTokens(maxTokens);
                applyOpenAiReasoningOptions(builder, reasoningOptions);
                return builder.build();
            }
            case AZURE: { // OpenAI 兼容协议（Azure 模式），model 为部署名
                OpenAiChatRequestParameters.Builder builder = OpenAiChatRequestParameters.builder().modelName(model);
                String azureReasoningEffort = reasoningOptions != null
                        ? (String) reasoningOptions.get(AiReasoningUtils.OPENAI_REASONING_EFFORT) : null;
                String azureBaseModel = getBaseModel(model);
                if (azureReasoningEffort == null && !AZURE_REASONING_MODELS.contains(azureBaseModel)) {
                    // 未指定推理强度，部署名也不是已知推理模型 ID：无法判断真实型号，与原有普通对话一致
                    builder.temperature(temperature).topP(topP).maxOutputTokens(maxTokens);
                } else {
                    // 指定了推理强度（部署名可为任意别名），或部署名就是已知推理模型 ID：Chat Completions 只认 max_completion_tokens
                    builder.maxCompletionTokens(maxTokens);
                    // 温度：只有 Azure 文档明确允许的型号发送；其它推理模型、无法确定真实型号的别名，不发送模型上的默认温度
                    if (AZURE_TEMPERATURE_REASONING_MODELS.contains(azureBaseModel)) {
                        builder.temperature(temperature);
                    }
                }
                applyOpenAiReasoningOptions(builder, reasoningOptions);
                return builder.build();
            }
            case ANTHROPIC: {
                AnthropicChatRequestParameters.Builder builder = AnthropicChatRequestParameters.builder().modelName(model)
                        .maxOutputTokens(maxTokens);
                if (reasoningOptions == null) {
                    // 未配置思考：与原有行为一致
                    builder.temperature(temperature).topP(topP).topK(topK);
                    return builder.build();
                }
                // 已配置思考：不传模型上的默认温度，较新的 Claude 型号对非默认 temperature 返回 400，开启思考时也不兼容
                // 1. thinking.type、budget_tokens 是请求级参数
                Map<String, Object> thinking = (Map<String, Object>) reasoningOptions.get(AiReasoningUtils.ANTHROPIC_THINKING);
                Object display = null;
                if (thinking != null) {
                    Object type = thinking.get(AiReasoningUtils.ANTHROPIC_THINKING_TYPE);
                    Object budgetTokens = thinking.get(AiReasoningUtils.ANTHROPIC_THINKING_BUDGET_TOKENS);
                    display = thinking.get(AiReasoningUtils.ANTHROPIC_THINKING_DISPLAY);
                    if (type instanceof String) {
                        builder.thinkingType((String) type);
                    }
                    if (budgetTokens instanceof Integer) {
                        builder.thinkingBudgetTokens((Integer) budgetTokens);
                    }
                }
                // 2. thinking.display、output_config.effort 只能在构建客户端时指定：随请求携带，由模型按它们路由到对应的客户端，
                //    见 AnthropicReasoningStreamingChatModel；只配置 effort 时同样生效
                Map<String, Object> outputConfig = (Map<String, Object>) reasoningOptions.get(AiReasoningUtils.ANTHROPIC_OUTPUT_CONFIG);
                Object effort = outputConfig != null ? outputConfig.get(AiReasoningUtils.ANTHROPIC_EFFORT) : null;
                if (!(display instanceof String) && !(effort instanceof String)) {
                    return builder.build();
                }
                return new AnthropicReasoningChatRequestParameters(builder.build(),
                        display instanceof String ? (String) display : null, effort instanceof String ? (String) effort : null);
            }
            case OLLAMA: {
                OllamaChatRequestParameters.Builder builder = OllamaChatRequestParameters.builder().modelName(model)
                        .temperature(temperature).topP(topP).topK(topK).maxOutputTokens(maxTokens);
                // 未配置思考：不发送 think，由模型决定
                if (reasoningOptions == null) {
                    return builder.build();
                }
                // 已配置思考：保存时已保证 think 为布尔值，或 low / medium / high
                Object think = reasoningOptions.get(AiReasoningUtils.OLLAMA_THINK);
                if (think instanceof Boolean) {
                    builder.think((Boolean) think);
                    return builder.build();
                }
                if (!(think instanceof String)) {
                    return builder.build();
                }
                // 档位：原生参数的 think 只有布尔值，先按开启处理；档位随请求携带，
                // 由 OllamaThinkStreamingChatModel 路由到把 think 改为档位字符串的客户端
                return new OllamaThinkChatRequestParameters(builder.think(true).build(), (String) think);
            }
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    /**
     * OpenAI 路由：reasoning_effort 写强类型字段；其余键只追加到请求体（保存时已拒绝与强类型字段同名的键和 null）
     *
     * @param reasoningOptions 思考参数，null 表示未配置思考，不做处理
     */
    private static void applyOpenAiReasoningOptions(OpenAiChatRequestParameters.Builder builder, Map<String, Object> reasoningOptions) {
        if (reasoningOptions == null) {
            return;
        }
        Map<String, Object> extraBody = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : reasoningOptions.entrySet()) {
            if (AiReasoningUtils.OPENAI_REASONING_EFFORT.equals(entry.getKey())) {
                builder.reasoningEffort((String) entry.getValue());
            } else {
                extraBody.put(entry.getKey(), entry.getValue());
            }
        }
        if (!extraBody.isEmpty()) {
            builder.customParameters(extraBody);
        }
    }

    // ========== 消息 ==========

    /**
     * 把工具定义与工具选择策略合并到对话参数
     *
     * 1. 没有工具：返回原对象
     * 2. 不使用：带着工具定义发送 tool_choice=none；Ollama 没有 tool_choice，不下发工具定义
     * 3. 必须使用：发送 tool_choice=required
     * 4. 指定工具：LangChain4j 的 tool_choice 不能指定函数名，改为只下发这一个工具并发送 tool_choice=required（Ollama 只下发这一个工具）；
     *    指定的工具不在本次的工具里（已停用、无权使用）时按自动
     * 5. 自动、未配置，以及 Ollama 的「必须使用」：只下发工具定义，由模型决定
     *
     * @param options            对话参数
     * @param toolSpecifications 本次可用的工具定义
     * @param toolChoiceStrategy 工具选择策略，见 {@link AiToolChoiceStrategyEnum}
     * @param toolChoiceName     指定的工具名称，策略为指定工具时使用
     * @return 对话参数
     */
    public static ChatRequestParameters applyTools(ChatRequestParameters options, List<ToolSpecification> toolSpecifications,
                                                   Integer toolChoiceStrategy, String toolChoiceName) {
        if (toolSpecifications.isEmpty()) {
            return options;
        }
        boolean toolChoiceSupported = !(options instanceof OllamaChatRequestParameters)
                && !(options instanceof OllamaThinkChatRequestParameters);
        if (AiToolChoiceStrategyEnum.isNone(toolChoiceStrategy)) {
            return toolChoiceSupported ? options.overrideWith(ChatRequestParameters.builder()
                    .toolSpecifications(toolSpecifications).toolChoice(ToolChoice.NONE).build()) : options;
        }
        if (toolChoiceSupported && AiToolChoiceStrategyEnum.isRequired(toolChoiceStrategy)) {
            return options.overrideWith(ChatRequestParameters.builder()
                    .toolSpecifications(toolSpecifications).toolChoice(ToolChoice.REQUIRED).build());
        }
        if (AiToolChoiceStrategyEnum.isSpecific(toolChoiceStrategy)) {
            List<ToolSpecification> specific = toolSpecifications.stream()
                    .filter(toolSpecification -> toolSpecification.name().equals(toolChoiceName)).collect(Collectors.toList());
            if (!specific.isEmpty()) {
                return options.overrideWith(ChatRequestParameters.builder().toolSpecifications(specific)
                        .toolChoice(toolChoiceSupported ? ToolChoice.REQUIRED : null).build());
            }
        }
        return options.overrideWith(ChatRequestParameters.builder().toolSpecifications(toolSpecifications).build());
    }

    public static ChatMessage buildSystemMsg(String text) {
        return SystemMessage.from(StrUtil.nullToEmpty(text));
    }

    public static ChatMessage buildUserMsg(String text) {
        return UserMessage.from(StrUtil.nullToEmpty(text));
    }

    public static ChatMessage buildAssistantMsg(String text) {
        return AiMessage.from(StrUtil.nullToEmpty(text));
    }

    public static ChatMessage buildMessage(String type, String content) {
        if ("user".equals(type)) {
            return buildUserMsg(content);
        }
        if ("assistant".equals(type)) {
            return buildAssistantMsg(content);
        }
        if ("system".equals(type)) {
            return buildSystemMsg(content);
        }
        if ("tool".equals(type)) {
            throw new UnsupportedOperationException("暂不支持 tool 消息：" + content);
        }
        throw new IllegalArgumentException(StrUtil.format("未知消息类型({})", type));
    }

    /**
     * 获得消息的全部文本：用户消息按顺序拼接 {@link TextContent}
     *
     * @param message 消息
     * @return 文本；没有时返回空字符串
     */
    public static String getText(ChatMessage message) {
        if (message instanceof SystemMessage) {
            return StrUtil.nullToEmpty(((SystemMessage) message).text());
        }
        if (message instanceof AiMessage) {
            return StrUtil.nullToEmpty(((AiMessage) message).text());
        }
        if (message instanceof ToolExecutionResultMessage) {
            return StrUtil.nullToEmpty(((ToolExecutionResultMessage) message).text());
        }
        if (message instanceof UserMessage) {
            StringBuilder text = new StringBuilder();
            for (Content content : ((UserMessage) message).contents()) {
                if (content instanceof TextContent) {
                    text.append(((TextContent) content).text());
                }
            }
            return text.toString();
        }
        return "";
    }

    // ========== 模型调用 ==========

    /**
     * 同步调用模型一次（不带工具）：等流式响应结束后返回完整响应；模型的异常原样抛出
     *
     * @param model      模型
     * @param messages   消息列表，含系统消息
     * @param parameters 模型参数，可为 null
     * @return 完整响应
     */
    public static ChatResponse call(StreamingChatModel model, List<ChatMessage> messages, ChatRequestParameters parameters) {
        ChatRequest.Builder request = ChatRequest.builder().messages(messages);
        if (parameters != null) {
            request.parameters(parameters);
        }
        CompletableFuture<ChatResponse> future = new CompletableFuture<>();
        model.chat(request.build(), new StreamingChatResponseHandler() {

            @Override
            public void onCompleteResponse(ChatResponse response) {
                future.complete(response);
            }

            @Override
            public void onError(Throwable error) {
                future.completeExceptionally(error);
            }

        });
        return await(future, null);
    }

    /**
     * 流式调用一次对话模型（不带工具），只返回正文增量
     *
     * 完整响应（含用量）到达时补一个空字符串的增量，调用方可以在每个增量上读取最新的用量；下游取消后取消上游的流
     *
     * @param model      对话模型
     * @param messages   消息列表
     * @param parameters 模型参数
     * @return 正文增量
     */
    public static Flux<String> streamText(StreamingChatModel model, List<ChatMessage> messages, ChatRequestParameters parameters) {
        return Flux.create(sink -> {
            ChatRequest.Builder request = ChatRequest.builder().messages(messages);
            if (parameters != null) {
                request.parameters(parameters);
            }
            model.chat(request.build(), new StreamingChatResponseHandler() {

                @Override
                public void onPartialResponse(String partialResponse) {
                    sink.next(StrUtil.nullToEmpty(partialResponse));
                }

                @Override
                public void onPartialResponse(PartialResponse partialResponse, PartialResponseContext context) {
                    if (sink.isCancelled()) {
                        context.streamingHandle().cancel();
                        return;
                    }
                    sink.next(StrUtil.nullToEmpty(partialResponse.text()));
                }

                @Override
                public void onCompleteResponse(ChatResponse response) {
                    sink.next("");
                    sink.complete();
                }

                @Override
                public void onError(Throwable error) {
                    sink.error(error);
                }

            });
        });
    }

    /**
     * 等待流式调用结束：模型的异常原样抛出；超时抛出 {@link IllegalStateException}
     *
     * @param future  流式调用的结果
     * @param timeout 超时时间；null 表示一直等待
     * @return 完整响应
     */
    public static <T> T await(CompletableFuture<T> future, Duration timeout) {
        try {
            return timeout != null ? future.get(timeout.toMillis(), TimeUnit.MILLISECONDS) : future.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException) {
                throw (RuntimeException) e.getCause();
            }
            throw new IllegalStateException(e.getCause());
        } catch (TimeoutException e) {
            throw new IllegalStateException("模型调用超时（" + timeout.toMillis() + " 毫秒）");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("模型调用被中断");
        }
    }

    public static String getChatResponseContent(ChatResponse response) {
        return response != null && response.aiMessage() != null ? StrUtil.emptyToNull(response.aiMessage().text()) : null;
    }

    /**
     * 读取响应里的思考内容
     *
     * @param response 模型响应
     * @return 思考内容；没有时返回 null
     */
    public static String getChatResponseReasoningContent(ChatResponse response) {
        return response != null && response.aiMessage() != null ? StrUtil.emptyToNull(response.aiMessage().thinking()) : null;
    }

    // ========== 输入上下文超窗的识别 ==========
    // 只认各平台结构化返回的精确错误码：
    // 1. 取码入口：LangChain4j 的 HttpException（非 2xx 响应，消息即响应体）；通义 HTTP 200 的流内错误帧由 TongYiStreamErrorListener
    //  转为同样的 HttpException
    // 2. 按「平台 + 精确错误码」匹配：不根据 HTTP 状态码、错误文案或 finish_reason 推断，没有返回该字段时一律不算
    // 3. 没有列出的平台不识别：未证实不等于不支持，拿到实证后再加

    /**
     * 输入上下文超窗的错误码：OpenAI、Azure OpenAI、豆包（火山方舟）、阿里百炼
     */
    public static final String CODE_CONTEXT_LENGTH_EXCEEDED = "context_length_exceeded";
    /**
     * 智谱：Prompt 超长；1210 是通用参数错误，不算
     */
    private static final String CODE_ZHIPU_PROMPT_TOO_LONG = "1261";

    /**
     * 异常链的最大遍历层数，避免循环引用
     */
    private static final int CAUSE_MAX_DEPTH = 16;

    /**
     * 判断模型调用的异常，是否为供应商明确拒绝的「输入上下文超窗」
     *
     * @param platform 平台
     * @param e        模型调用抛出的异常
     * @return 是否为输入上下文超窗
     */
    public static boolean isContextLengthExceeded(AiPlatformEnum platform, Throwable e) {
        if (platform == null || e == null) {
            return false;
        }
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case OPENAI:
            case AZURE:
            case GEMINI:
            case GROK:
            case BYTEDANCE:
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getBodyErrorCode(getHttpErrorBody(e), "/error/code"));
            case ALIBABA:
                // 通义走 OpenAI 兼容模式，错误体为 error.code；流内错误帧也可能是 DashScope 原生的根节点 code
                String body = getHttpErrorBody(e);
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getBodyErrorCode(body, "/error/code"))
                        || CODE_CONTEXT_LENGTH_EXCEEDED.equals(getBodyErrorCode(body, "/code"));
            case ZHIPU:
                return CODE_ZHIPU_PROMPT_TOO_LONG.equals(getBodyErrorCode(getHttpErrorBody(e), "/error/code"));
            default:
                return false;
        }
    }

    /**
     * 从异常链中取 HTTP 异常的响应体（LangChain4j 的 HttpException 消息即响应体）
     */
    private static String getHttpErrorBody(Throwable e) {
        int depth = 0;
        for (Throwable cause = e; cause != null && depth < CAUSE_MAX_DEPTH; cause = cause.getCause(), depth++) {
            if (cause instanceof HttpException) {
                return cause.getMessage();
            }
        }
        return null;
    }

    /**
     * 从响应体里取错误码
     *
     * @param pointer 错误码在响应体 JSON 中的位置，例如 /error/code
     */
    private static String getBodyErrorCode(String body, String pointer) {
        if (StrUtil.isBlank(body)) {
            return null;
        }
        try {
            JsonNode node = JsonUtils.parseTree(body).at(pointer);
            // 只取标量：字符串或数字都按文本比较
            return node.isValueNode() && !node.isNull() ? node.asText() : null;
        } catch (Exception ignored) {
            // 响应体不是 JSON：不算
            return null;
        }
    }

}
