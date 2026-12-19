package cn.iocoder.yudao.module.ai.util;

import com.google.common.collect.ImmutableList;
import reactor.core.publisher.Flux;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import com.fasterxml.jackson.databind.JsonNode;
import com.openai.errors.OpenAIServiceException;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolChoice;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.model.transport.HttpTransportException;
import io.agentscope.extensions.model.dashscope.DashScopeHttpClient;
import io.agentscope.extensions.model.openai.exception.OpenAIException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI 对话的工具类
 *
 * 构建对话的 GenerateOptions、Msg，读取对话响应的内容，识别供应商拒绝的「输入上下文超窗」。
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

    public static GenerateOptions buildGenerateOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens) {
        return buildGenerateOptions(platform, model, temperature, maxTokens, null, null, null);
    }

    /**
     * 构建 GenerateOptions（带思考参数、采样参数）
     *
     * 工具不在这里设置：AgentScope 的工具由 Toolkit 注册到 HarnessAgent，随每次模型请求下发
     *
     * @param reasoningOptions 思考参数（{@link AiReasoningUtils#getReasoningOptions} 返回的深拷贝），null 表示未配置思考。
     *                       OpenAI 路由（含 Azure）reasoning_effort 写强类型字段、其余键追加到请求体；DeepSeek 族整体追加到请求体；
     *                       通义、Anthropic、Ollama 见各分支
     * @param topP 核采样参数 Top-P，null 表示使用厂商默认值。跟随 temperature 的发送规则：
     *             Azure 推理模型、Anthropic 已配置思考时不发送
     * @param topK Top-K 候选词采样参数，null 表示使用厂商默认值。只有通义、Anthropic（未配置思考）、Ollama 发送；
     *             OpenAI Chat Completions 协议没有 top_k，OpenAI 兼容的平台不发送。
     *             Anthropic 使用扩展默认 API 版本时，temperature、top_p、top_k 由模型工厂在发送前去掉
     */
    public static GenerateOptions buildGenerateOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens,
                                                       Map<String, Object> reasoningOptions, Double topP, Integer topK) {
        // 模型调用只尝试一次：重试由业务侧决定，避免工具循环中重复计费（AgentScope 默认重试 3 次）
        GenerateOptions.Builder builder = GenerateOptions.builder().modelName(model)
                .executionConfig(ExecutionConfig.builder().maxAttempts(1).build());
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                builder.temperature(temperature).topP(topP).topK(topK).maxTokens(maxTokens);
                if (reasoningOptions != null) {
                    // 已配置思考：保存时已保证 enable_thinking 为布尔值、thinking_budget 为正整数
                    // 1. enable_thinking 追加到请求体（DashScope 扩展把请求体参数合并进 parameters）；为 true 时，
                    //  模型工厂按请求路由到 enableThinking(true) 的客户端，见 AiModelFactoryImpl#buildDashScopeChatModel
                    Object enableThinking = reasoningOptions.get(AiReasoningUtils.ALIBABA_ENABLE_THINKING);
                    builder.additionalBodyParam(AiReasoningUtils.ALIBABA_ENABLE_THINKING, enableThinking);
                    // 2. thinking_budget：开启思考时写 thinkingBudget，由扩展放进 parameters；关闭思考时原样追加到请求体，与 Spring AI 一致
                    //  （扩展只允许开启思考的客户端使用 thinkingBudget，关闭思考时写它会在本地抛异常）
                    Object budget = reasoningOptions.get(AiReasoningUtils.ALIBABA_THINKING_BUDGET);
                    if (budget instanceof Integer && Boolean.TRUE.equals(enableThinking)) {
                        builder.thinkingBudget((Integer) budget);
                    } else if (budget != null) {
                        builder.additionalBodyParam(AiReasoningUtils.ALIBABA_THINKING_BUDGET, budget);
                    }
                }
                return builder.build();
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
            case XIAOMI: // OpenAI 兼容协议
                builder.temperature(temperature).topP(topP).maxTokens(maxTokens);
                // 思考参数整体追加到请求体：每次请求各自携带
                if (reasoningOptions != null) {
                    builder.additionalBodyParams(reasoningOptions);
                }
                return builder.build();
            case OPENAI:
            case GEMINI: // OpenAI 兼容协议
            case GROK: // OpenAI 兼容协议
                builder.temperature(temperature).topP(topP).maxTokens(maxTokens);
                applyOpenAiReasoningOptions(builder, reasoningOptions);
                return builder.build();
            case AZURE: // OpenAI 兼容协议（Azure 模式），model 为部署名
                String azureReasoningEffort = reasoningOptions != null
                        ? (String) reasoningOptions.get(AiReasoningUtils.OPENAI_REASONING_EFFORT) : null;
                String azureBaseModel = getBaseModel(model);
                if (azureReasoningEffort == null && !AZURE_REASONING_MODELS.contains(azureBaseModel)) {
                    // 未指定推理强度，部署名也不是已知推理模型 ID：无法判断真实型号，与原有普通对话一致
                    builder.temperature(temperature).topP(topP).maxTokens(maxTokens);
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
            case ANTHROPIC:
                builder.maxTokens(maxTokens);
                if (reasoningOptions == null) {
                    // 未配置思考：与原有行为一致。扩展默认 API 版本不接受采样参数时，由模型工厂在发送前去掉，见 AiModelFactoryImpl#buildAnthropicChatModel
                    builder.temperature(temperature).topP(topP).topK(topK);
                } else {
                    // 已配置思考：不传模型上的默认温度，较新的 Claude 型号对非默认 temperature 返回 400，开启思考时也不兼容
                    // thinking（enabled 的 budget_tokens、adaptive 的 display）与 output_config 整体追加到请求体：
                    // Anthropic 扩展不读取 GenerateOptions#thinkingBudget，请求体参数原样发出
                    builder.additionalBodyParams(reasoningOptions);
                }
                return builder.build();
            case OLLAMA:
                builder.temperature(temperature).topP(topP).topK(topK).maxTokens(maxTokens);
                if (reasoningOptions != null) {
                    // 已配置思考：保存时已保证 think 为布尔值，或 low / medium / high
                    builder.additionalBodyParam(AiReasoningUtils.OLLAMA_THINK, reasoningOptions.get(AiReasoningUtils.OLLAMA_THINK));
                }
                return builder.build();
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    /**
     * OpenAI 路由：reasoning_effort 写强类型字段；其余键只追加到请求体（保存时已拒绝与强类型字段同名的键和 null）
     *
     * @param reasoningOptions 思考参数，null 表示未配置思考，不做处理
     */
    private static void applyOpenAiReasoningOptions(GenerateOptions.Builder builder, Map<String, Object> reasoningOptions) {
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
            builder.additionalBodyParams(extraBody);
        }
    }

    // ========== 消息 ==========

    /**
     * 按工具选择策略设置 tool_choice：返回带 tool_choice 的新 GenerateOptions；不需要设置时返回原对象
     *
     * 1. 没有工具、策略为自动或未配置：不设置，由模型决定
     * 2. 指定工具：指定的工具不在本次下发的工具里（已停用、无权使用）时不设置
     * 3. 各平台是否支持、如何发送由 AgentScope 的 Formatter 决定；Ollama 没有 tool_choice，不使用时由模型工厂不下发工具、指定工具时只下发该工具，
     *    见 AiModelFactoryImpl#buildOllamaChatModel
     *
     * @param options            对话参数，可为空
     * @param tools              本次下发的工具
     * @param toolChoiceStrategy 工具选择策略，见 {@link AiToolChoiceStrategyEnum}
     * @param toolChoiceName     指定的工具名称，策略为指定工具时使用
     * @return 对话参数
     */
    public static GenerateOptions applyToolChoice(GenerateOptions options, List<ToolSchema> tools,
                                                  Integer toolChoiceStrategy, String toolChoiceName) {
        if (CollUtil.isEmpty(tools)) {
            return options;
        }
        ToolChoice toolChoice = null;
        if (AiToolChoiceStrategyEnum.isNone(toolChoiceStrategy)) {
            toolChoice = new ToolChoice.None();
        } else if (AiToolChoiceStrategyEnum.isRequired(toolChoiceStrategy)) {
            toolChoice = new ToolChoice.Required();
        } else if (AiToolChoiceStrategyEnum.isSpecific(toolChoiceStrategy)
                && CollUtil.contains(tools, tool -> tool.getName().equals(toolChoiceName))) {
            toolChoice = new ToolChoice.Specific(toolChoiceName);
        }
        if (toolChoice == null) {
            return options;
        }
        return GenerateOptions.mergeOptions(GenerateOptions.builder().toolChoice(toolChoice).build(), options);
    }

    /**
     * 构建系统消息；text 为空时按空字符串
     */
    public static Msg buildSystemMsg(String text) {
        return Msg.builder().role(MsgRole.SYSTEM).name("system").textContent(StrUtil.nullToEmpty(text)).build();
    }

    /**
     * 构建用户消息；text 为空时按空字符串
     */
    public static Msg buildUserMsg(String text) {
        return Msg.builder().role(MsgRole.USER).name("user").textContent(StrUtil.nullToEmpty(text)).build();
    }

    /**
     * 构建助手消息；text 为空时按空字符串
     */
    public static Msg buildAssistantMsg(String text) {
        return Msg.builder().role(MsgRole.ASSISTANT).name("assistant").textContent(StrUtil.nullToEmpty(text)).build();
    }

    /**
     * 按消息类型构建消息：user、assistant、system；暂不支持 tool
     */
    public static Msg buildMessage(String type, String content) {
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
     * 获得消息的全部文本：按顺序拼接 {@link TextBlock}
     *
     * @param msg 消息
     * @return 文本；没有时返回空字符串
     */
    public static String getText(Msg msg) {
        return msg != null ? StrUtil.nullToEmpty(getBlocksText(msg.getContent())) : "";
    }

    // ========== 模型调用 ==========

    /**
     * 流式调用一次对话模型（不带工具），只返回正文增量
     *
     * 每个原生 chunk 对应一个增量，没有正文的 chunk（只有思考、用量）返回空字符串，调用方可以在每个增量上读取最新的用量
     *
     * @param model    对话模型
     * @param messages 消息列表
     * @param options  模型参数
     * @return 正文增量
     */
    public static Flux<String> streamText(Model model, List<Msg> messages, GenerateOptions options) {
        return model.stream(messages, null, options).map(chunk -> StrUtil.nullToEmpty(getChatResponseContent(chunk)));
    }

    /**
     * 同步调用模型一次（不带工具）：聚合流式 chunk 的正文与用量；模型的异常原样抛出
     *
     * @param model    模型
     * @param messages 消息列表，含系统消息
     * @param options  模型参数
     * @return 聚合后的响应：content 只有一个 {@link TextBlock}（正文），usage 为最后一个有效用量
     */
    public static ChatResponse call(Model model, List<Msg> messages, GenerateOptions options) {
        StringBuilder text = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        ChatResponse[] last = new ChatResponse[2];
        model.stream(messages, null, options).doOnNext(chunk -> {
            text.append(StrUtil.nullToEmpty(getChatResponseContent(chunk)));
            reasoning.append(StrUtil.nullToEmpty(getChatResponseReasoningContent(chunk)));
            last[0] = chunk;
            if (AiUsageUtils.isUsagePresent(chunk.getUsage())) {
                last[1] = chunk;
            }
        }).blockLast();
        ChatUsage usage = last[1] != null ? last[1].getUsage() : null;
        List<ContentBlock> content = reasoning.length() > 0
                ? ImmutableList.of(ThinkingBlock.builder().thinking(reasoning.toString()).build(), TextBlock.builder().text(text.toString()).build())
                : ImmutableList.of(TextBlock.builder().text(text.toString()).build());
        return ChatResponse.builder().id(last[0] != null ? last[0].getId() : null).content(content).usage(usage)
                .metadata(last[0] != null ? last[0].getMetadata() : null)
                .finishReason(last[0] != null ? last[0].getFinishReason() : null).build();
    }

    public static String getChatResponseContent(ChatResponse response) {
        return response != null ? getBlocksText(response.getContent()) : null;
    }

    /**
     * 读取响应里的思考内容：AgentScope 各模型扩展统一用 {@link ThinkingBlock} 表示，流式时每个 chunk 只带本次增量，原样拼接，不做 trim
     *
     * @param response 模型响应
     * @return 思考内容；没有时返回 null
     */
    public static String getChatResponseReasoningContent(ChatResponse response) {
        if (response == null || CollUtil.isEmpty(response.getContent())) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        for (ContentBlock block : response.getContent()) {
            if (block instanceof ThinkingBlock && StrUtil.isNotEmpty(((ThinkingBlock) block).getThinking())) {
                text.append(((ThinkingBlock) block).getThinking());
            }
        }
        return text.length() > 0 ? text.toString() : null;
    }

    /**
     * 按顺序拼接内容块中的 {@link TextBlock} 文本
     */
    private static String getBlocksText(List<ContentBlock> blocks) {
        if (CollUtil.isEmpty(blocks)) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        for (ContentBlock block : blocks) {
            if (block instanceof TextBlock && StrUtil.isNotEmpty(((TextBlock) block).getText())) {
                text.append(((TextBlock) block).getText());
            }
        }
        return text.length() > 0 ? text.toString() : null;
    }

    // ========== 输入上下文超窗的识别 ==========
    // 只认各平台结构化返回的精确错误码：
    // 1. 取码入口：AgentScope OpenAI 扩展的 OpenAIException（错误码、响应体）；openai-java 的 OpenAIServiceException（Responses 路由）；
    //  DashScope 扩展的 DashScopeHttpException（流内错误帧）、
    //  传输层的 HttpTransportException（HTTP 非 2xx 的响应体）
    // 2. 按「平台 + 精确错误码」匹配：不根据 HTTP 状态码、错误文案或 finish_reason 推断，没有返回该字段时一律不算
    // 3. 没有列出的平台不识别：未证实不等于不支持，拿到实证后再加

    /**
     * 输入上下文超窗的错误码：OpenAI、Azure OpenAI、豆包（火山方舟）、阿里百炼
     */
    private static final String CODE_CONTEXT_LENGTH_EXCEEDED = "context_length_exceeded";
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
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getOpenAiErrorCode(e));
            case ZHIPU:
                return CODE_ZHIPU_PROMPT_TOO_LONG.equals(getOpenAiErrorCode(e));
            case ALIBABA:
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getDashScopeErrorCode(e));
            default:
                return false;
        }
    }

    /**
     * 从异常链中取 OpenAI 扩展的错误码：优先用解析好的 errorCode，没有时取响应体的 /error/code
     *
     * OpenAI 官方端点、Azure v1 的 Responses 路由（openai-java）：HTTP 非 2xx 时取 SDK 解析好的 error.code
     */
    // TODO @AI：【等官方库】OpenAIResponsesChatModel 把流内的 response.failed、error 事件转成只带文案的 OpenAIOfficialModelException，
    //  错误码只拼在文案里，这里不按文案识别；扩展在异常上提供结构化错误码后，在此补上流内超窗的识别
    private static String getOpenAiErrorCode(Throwable e) {
        int depth = 0;
        for (Throwable cause = e; cause != null && depth < CAUSE_MAX_DEPTH; cause = cause.getCause(), depth++) {
            if (cause instanceof OpenAIException) {
                OpenAIException exception = (OpenAIException) cause;
                return StrUtil.isNotBlank(exception.getErrorCode()) ? exception.getErrorCode()
                        : getBodyErrorCode(exception.getResponseBody(), "/error/code");
            }
            if (cause instanceof OpenAIServiceException) {
                return ((OpenAIServiceException) cause).code().orElse(null);
            }
        }
        return null;
    }

    /**
     * 从异常链中取 DashScope 原生协议的错误码（响应体根节点的 code）
     *
     * 1. HTTP 200 的流内错误帧：DashScope 扩展抛 DashScopeHttpException，优先用解析好的 errorCode
     * 2. HTTP 非 2xx：传输层抛 HttpTransportException，只带响应体
     */
    private static String getDashScopeErrorCode(Throwable e) {
        int depth = 0;
        for (Throwable cause = e; cause != null && depth < CAUSE_MAX_DEPTH; cause = cause.getCause(), depth++) {
            if (cause instanceof DashScopeHttpClient.DashScopeHttpException) {
                DashScopeHttpClient.DashScopeHttpException exception = (DashScopeHttpClient.DashScopeHttpException) cause;
                return StrUtil.isNotBlank(exception.getErrorCode()) ? exception.getErrorCode()
                        : getBodyErrorCode(exception.getResponseBody(), "/code");
            }
            if (cause instanceof HttpTransportException) {
                return getBodyErrorCode(((HttpTransportException) cause).getResponseBody(), "/code");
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
