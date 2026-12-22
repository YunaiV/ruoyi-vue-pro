package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.dashscope.common.DashScopeException;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.ThinkingConfigAdaptive;
import com.anthropic.models.messages.ThinkingConfigEnabled;
import com.anthropic.models.messages.ToolChoice;
import com.anthropic.models.messages.ToolChoiceAny;
import com.anthropic.models.messages.ToolChoiceNone;
import com.fasterxml.jackson.databind.JsonNode;
import com.openai.errors.OpenAIServiceException;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.deepseek.DeepSeekAssistantMessage;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.ThinkOption;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI 对话的工具类
 *
 * 构建对话的 ChatOptions、Message、工具上下文，读取对话响应的内容，识别供应商拒绝的「输入上下文超窗」。
 * 思考档位见 {@link AiReasoningUtils}，Token 用量与响应元数据见 {@link AiUsageUtils}
 *
 * @author 芋道源码
 */
public class AiChatUtils {

    public static final String TOOL_CONTEXT_LOGIN_USER = "LOGIN_USER";
    public static final String TOOL_CONTEXT_TENANT_ID = "TENANT_ID";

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
        return AZURE_REASONING_MODELS.contains(OpenAiDelegateChatModel.getBaseModel(deploymentName));
    }

    /**
     * 构建 ChatOptions：不带工具，Prompt 不含 Media，不配置思考
     */
    public static ChatOptions buildChatOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens) {
        return buildChatOptions(platform, model, temperature, maxTokens, null, null);
    }

    /**
     * 构建 ChatOptions：带工具，Prompt 不含 Media，不配置思考
     */
    public static ChatOptions buildChatOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens,
                                               List<ToolCallback> toolCallbacks, Map<String, Object> toolContext) {
        return buildChatOptions(platform, model, temperature, maxTokens, toolCallbacks, toolContext, false);
    }

    /**
     * 构建 ChatOptions
     *
     * @param hasMedia 本次 Prompt 是否含 Media（包括选入上下文的历史消息）。通义含 Media 时必须走多模态接口
     */
    public static ChatOptions buildChatOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens,
                                               List<ToolCallback> toolCallbacks, Map<String, Object> toolContext,
                                               boolean hasMedia) {
        return buildChatOptions(platform, model, temperature, maxTokens, toolCallbacks, toolContext, hasMedia, null);
    }

    /**
     * 构建 ChatOptions（带思考参数）
     *
     * @param hasMedia 本次 Prompt 是否含 Media（包括选入上下文的历史消息）。通义含 Media 时必须走多模态接口
     * @param reasoningOptions 思考参数（{@link AiReasoningUtils#getReasoningOptions} 返回的深拷贝），null 表示未配置思考，与原有行为一致。
     *                       通义、Anthropic、Ollama 映射到原生字段；OpenAI 路由（含 Azure）reasoning_effort 写强类型字段、
     *                       其余键追加到 extraBody；DeepSeek 族整体作为 extraBody
     */
    public static ChatOptions buildChatOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens,
                                               List<ToolCallback> toolCallbacks, Map<String, Object> toolContext,
                                               boolean hasMedia, Map<String, Object> reasoningOptions) {
        return buildChatOptions(platform, model, temperature, maxTokens, toolCallbacks, toolContext, hasMedia,
                reasoningOptions, null, null);
    }

    /**
     * 构建 ChatOptions（带思考参数、采样参数）
     *
     * @param hasMedia 本次 Prompt 是否含 Media，见上方同名方法
     * @param reasoningOptions 思考参数，见上方同名方法
     * @param topP 核采样参数 Top-P，null 表示使用厂商默认值。跟随 temperature 的发送规则：
     *             Azure 推理模型、Anthropic 已配置思考时不发送
     * @param topK Top-K 候选词采样参数，null 表示使用厂商默认值。只有通义、Anthropic（未配置思考）、Ollama 发送；
     *             OpenAI Chat Completions 协议没有 top_k，OpenAI 路由与复用 DeepSeek 客户端的平台不发送
     */
    public static ChatOptions buildChatOptions(AiPlatformEnum platform, String model, Double temperature, Integer maxTokens,
                                               List<ToolCallback> toolCallbacks, Map<String, Object> toolContext,
                                               boolean hasMedia, Map<String, Object> reasoningOptions,
                                               Double topP, Integer topK) {
        toolCallbacks = ObjUtil.defaultIfNull(toolCallbacks, Collections.emptyList());
        toolContext = ObjUtil.defaultIfNull(toolContext, Collections.emptyMap());
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                DashScopeChatOptions.DashScopeChatOptionsBuilder dashScopeBuilder = DashScopeChatOptions.builder()
                        .model(model).temperature(temperature).topP(topP).topK(topK).maxToken(maxTokens)
                        .enableThinking(true) // TODO 芋艿：默认都开启 thinking 模式，后续可以让用户配置
                        .multiModel(hasMedia || TONG_YI_MULTI_MODELS.contains(model)) // 含 Media 必须走多模态接口；纯文本按名单保持原通道
                        .toolCallbacks(toolCallbacks).toolContext(toolContext);
                if (reasoningOptions != null) {
                    // 已配置思考：保存时已保证 enable_thinking 为布尔值、thinking_budget 为正整数
                    dashScopeBuilder.enableThinking(
                            (Boolean) reasoningOptions.get(AiReasoningUtils.ALIBABA_ENABLE_THINKING));
                    Object budget = reasoningOptions.get(AiReasoningUtils.ALIBABA_THINKING_BUDGET);
                    if (budget instanceof Integer) {
                        dashScopeBuilder.thinkingBudget((Integer) budget);
                    }
                }
                return dashScopeBuilder.build();
            case DEEPSEEK:
            case BYTEDANCE: // 复用 DeepSeek 客户端
            case TENCENT: // 复用 DeepSeek 客户端
            case SILICONFLOW: // 复用 DeepSeek 客户端
            case BAIDU: // 复用 DeepSeek 客户端
            case ZHIPU: // 复用 DeepSeek 客户端
            case IFLYTEK: // 复用 DeepSeek 客户端
            case MINIMAX: // 复用 DeepSeek 客户端
            case MOONSHOT: // 复用 DeepSeek 客户端
            case BAICHUAN: // 复用 DeepSeek 客户端
            case STEPFUN: // 复用 DeepSeek 客户端
            case XIAOMI: // 复用 DeepSeek 客户端
                // 思考参数整体作为 extraBody：每次请求各自携带，同步、流式、工具续调用由 SDK 在序列化前合并到请求体
                return DeepSeekChatOptions.builder().model(model).temperature(temperature).topP(topP).maxTokens(maxTokens)
                        .extraBody(reasoningOptions)
                        .toolCallbacks(toolCallbacks).toolContext(toolContext).build();
            case OPENAI:
            case GEMINI: // 复用 OpenAI 客户端
            case GROK: // 复用 OpenAI 客户端
                OpenAiChatOptions.Builder openAiBuilder = OpenAiChatOptions.builder().model(model).temperature(temperature).topP(topP).maxTokens(maxTokens)
                        .streamUsage(platform == AiPlatformEnum.OPENAI) // OpenAI 流式需开启才返回用量；复用客户端的厂商保持不发送
                        .toolCallbacks(toolCallbacks).toolContext(toolContext);
                applyOpenAiReasoningOptions(openAiBuilder, reasoningOptions);
                return openAiBuilder.build();
            case AZURE: // 复用 OpenAI 客户端（Azure 模式），model 为部署名
                OpenAiChatOptions.Builder azureBuilder = OpenAiChatOptions.builder().model(model)
                        .toolCallbacks(toolCallbacks).toolContext(toolContext);
                String azureReasoningEffort = reasoningOptions != null
                        ? (String) reasoningOptions.get(AiReasoningUtils.OPENAI_REASONING_EFFORT) : null;
                String azureBaseModel = OpenAiDelegateChatModel.getBaseModel(model);
                if (azureReasoningEffort == null && !AZURE_REASONING_MODELS.contains(azureBaseModel)) {
                    // 未指定推理强度，部署名也不是已知推理模型 ID：无法判断真实型号，与原有普通对话一致
                    azureBuilder.temperature(temperature).topP(topP).maxTokens(maxTokens);
                } else {
                    // 指定了推理强度（部署名可为任意别名），或部署名就是已知推理模型 ID：Chat Completions 只认 max_completion_tokens
                    azureBuilder.maxCompletionTokens(maxTokens);
                    // 温度：只有 Azure 文档明确允许的型号发送；其它推理模型、无法确定真实型号的别名，不发送模型上的默认温度
                    if (AZURE_TEMPERATURE_REASONING_MODELS.contains(azureBaseModel)) {
                        azureBuilder.temperature(temperature);
                    }
                }
                applyOpenAiReasoningOptions(azureBuilder, reasoningOptions);
                return azureBuilder.build();
            case ANTHROPIC:
                AnthropicChatOptions.Builder anthropicBuilder = AnthropicChatOptions.builder().model(model).maxTokens(maxTokens)
                        .toolCallbacks(toolCallbacks).toolContext(toolContext);
                if (reasoningOptions == null) {
                    // 未配置思考：与原有行为一致
                    anthropicBuilder.temperature(temperature).topP(topP).topK(topK);
                } else {
                    // 已配置思考：不传模型上的默认温度，较新的 Claude 型号对非默认 temperature 返回 400，开启思考时也不兼容
                    applyAnthropicReasoningOptions(anthropicBuilder, reasoningOptions);
                }
                return anthropicBuilder.build();
            case OLLAMA:
                OllamaChatOptions.Builder ollamaBuilder = OllamaChatOptions.builder().model(model).temperature(temperature).topP(topP).topK(topK).numPredict(maxTokens)
                        .toolCallbacks(toolCallbacks).toolContext(toolContext);
                if (reasoningOptions != null) {
                    // 已配置思考：保存时已保证 think 为布尔值，或 low / medium / high
                    Object think = reasoningOptions.get(AiReasoningUtils.OLLAMA_THINK);
                    ollamaBuilder.thinkOption(think instanceof Boolean
                            ? ((Boolean) think ? ThinkOption.ThinkBoolean.ENABLED : ThinkOption.ThinkBoolean.DISABLED)
                            : new ThinkOption.ThinkLevel((String) think));
                }
                return ollamaBuilder.build();
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    /**
     * OpenAI 路由：reasoning_effort 写强类型字段；其余键只追加到 extraBody（保存时已拒绝与强类型字段同名的键和 null）
     *
     * @param reasoningOptions 思考参数，null 表示未配置思考，不做处理
     */
    private static void applyOpenAiReasoningOptions(OpenAiChatOptions.Builder builder, Map<String, Object> reasoningOptions) {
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
            builder.extraBody(extraBody);
        }
    }

    /**
     * Anthropic 路由：thinking 映射到 thinkingAdaptive / thinkingEnabled / thinkingDisabled，output_config.effort 映射到 effort
     *
     * 保存时已校验 type、display、budget_tokens、effort 的取值
     */
    @SuppressWarnings("unchecked")
    private static void applyAnthropicReasoningOptions(AnthropicChatOptions.Builder builder, Map<String, Object> reasoningOptions) {
        Map<String, Object> thinking = (Map<String, Object>) reasoningOptions.get(AiReasoningUtils.ANTHROPIC_THINKING);
        if (thinking != null) {
            String type = (String) thinking.get(AiReasoningUtils.ANTHROPIC_THINKING_TYPE);
            String display = (String) thinking.get(AiReasoningUtils.ANTHROPIC_THINKING_DISPLAY);
            if (AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE.equals(type)) {
                if (display != null) {
                    builder.thinkingAdaptive(ThinkingConfigAdaptive.Display.of(display));
                } else {
                    builder.thinkingAdaptive();
                }
            } else if (AiReasoningUtils.ANTHROPIC_THINKING_ENABLED.equals(type)) {
                long budgetTokens = ((Integer) thinking.get(AiReasoningUtils.ANTHROPIC_THINKING_BUDGET_TOKENS)).longValue();
                if (display != null) {
                    builder.thinkingEnabled(budgetTokens, ThinkingConfigEnabled.Display.of(display));
                } else {
                    builder.thinkingEnabled(budgetTokens);
                }
            } else if (AiReasoningUtils.ANTHROPIC_THINKING_DISABLED.equals(type)) {
                builder.thinkingDisabled();
            }
        }
        Map<String, Object> outputConfig = (Map<String, Object>) reasoningOptions.get(AiReasoningUtils.ANTHROPIC_OUTPUT_CONFIG);
        if (outputConfig != null) {
            builder.effort(OutputConfig.Effort.of((String) outputConfig.get(AiReasoningUtils.ANTHROPIC_EFFORT)));
        }
    }

    /**
     * 按工具选择策略设置 tool_choice：返回带 tool_choice 的新 ChatOptions；不需要设置时返回原对象
     *
     * 1. 没有工具、策略为自动或未配置：不设置，由模型决定
     * 2. 指定工具：指定的工具不在本次下发的工具里（已停用、无权使用）时不设置
     * 3. OpenAI 路由（含 Azure、Responses）、复用 DeepSeek 客户端的平台：按 OpenAI 协议发送 none、required 或指定的函数，
     *    个别厂商不接受 required 或指定函数时由厂商返回错误
     * 4. 通义：不支持 required，「必须使用」不设置
     * 5. Anthropic：已配置思考时只接受 auto、none，「必须使用 / 指定工具」不设置
     * 6. Ollama：没有 tool_choice，不设置
     *
     * @param options            对话参数
     * @param toolChoiceStrategy 工具选择策略，见 {@link AiToolChoiceStrategyEnum}
     * @param toolChoiceName     指定的工具名称，策略为指定工具时使用
     * @return 对话参数
     */
    public static ChatOptions applyToolChoice(ChatOptions options, Integer toolChoiceStrategy, String toolChoiceName) {
        // 1. 没有工具、不需要设置时，返回原对象
        if (!(options instanceof ToolCallingChatOptions)
                || CollUtil.isEmpty(((ToolCallingChatOptions) options).getToolCallbacks())) {
            return options;
        }
        boolean none = AiToolChoiceStrategyEnum.isNone(toolChoiceStrategy);
        boolean required = AiToolChoiceStrategyEnum.isRequired(toolChoiceStrategy);
        boolean specific = AiToolChoiceStrategyEnum.isSpecific(toolChoiceStrategy)
                && CollUtil.contains(((ToolCallingChatOptions) options).getToolCallbacks(),
                        toolCallback -> toolCallback.getToolDefinition().name().equals(toolChoiceName));
        if (!none && !required && !specific) {
            return options;
        }
        // 2. 按平台设置
        if (options instanceof OpenAiChatOptions) {
            // 字符串形式：Chat Completions、Responses 两条路由都能解析
            return ((OpenAiChatOptions) options).mutate().toolChoice(none ? "none" : required ? "required"
                    : JsonUtils.toJsonString(DeepSeekApi.ChatCompletionRequest.ToolChoiceBuilder.FUNCTION(toolChoiceName))).build();
        }
        if (options instanceof DeepSeekChatOptions) {
            return ((DeepSeekChatOptions) options).mutate().toolChoice(none ? "none" : required ? "required"
                    : DeepSeekApi.ChatCompletionRequest.ToolChoiceBuilder.FUNCTION(toolChoiceName)).build();
        }
        if (options instanceof DashScopeChatOptions) {
            if (required) {
                return options;
            }
            return ((DashScopeChatOptions) options).mutate().toolChoice(none ? "none"
                    : DeepSeekApi.ChatCompletionRequest.ToolChoiceBuilder.FUNCTION(toolChoiceName)).build();
        }
        if (options instanceof AnthropicChatOptions) {
            AnthropicChatOptions anthropicOptions = (AnthropicChatOptions) options;
            if (!none && anthropicOptions.getThinking() != null) {
                return options;
            }
            return anthropicOptions.mutate().toolChoice(none ? ToolChoice.ofNone(ToolChoiceNone.builder().build())
                    : required ? ToolChoice.ofAny(ToolChoiceAny.builder().build()) : ToolChoice.ofTool(toolChoiceName)).build();
        }
        return options;
    }

    public static Message buildMessage(String type, String content) {
        if (MessageType.USER.getValue().equals(type)) {
            return new UserMessage(content);
        }
        if (MessageType.ASSISTANT.getValue().equals(type)) {
            return new AssistantMessage(content);
        }
        if (MessageType.SYSTEM.getValue().equals(type)) {
            return new SystemMessage(content);
        }
        if (MessageType.TOOL.getValue().equals(type)) {
            throw new UnsupportedOperationException("暂不支持 tool 消息：" + content);
        }
        throw new IllegalArgumentException(StrUtil.format("未知消息类型({})", type));
    }

    /**
     * 构建通用的工具上下文：当前线程的登录用户、租户编号
     *
     * 为 null 的项不写入：关闭多租户时租户编号为 null，没有登录用户的线程登录用户为 null；
     * 部分平台的 ChatOptions（如 DeepSeek）用 Map.copyOf 复制工具上下文，不接受 null 值
     */
    public static Map<String, Object> buildCommonToolContext() {
        Map<String, Object> context = new HashMap<>();
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser != null) {
            context.put(TOOL_CONTEXT_LOGIN_USER, loginUser);
        }
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId != null) {
            context.put(TOOL_CONTEXT_TENANT_ID, tenantId);
        }
        return context;
    }

    /**
     * 构建一次回复的工具上下文：AI 工具上下文，以及其中的租户编号
     *
     * 租户编号为 null（关闭多租户）时不写入，原因见 {@link #buildCommonToolContext()}
     *
     * @param toolContext AI 工具上下文
     * @return 工具上下文
     */
    public static Map<String, Object> buildToolContext(AiToolContext toolContext) {
        Map<String, Object> context = new HashMap<>();
        context.put(AiToolContext.TOOL_CONTEXT_KEY, toolContext);
        if (toolContext.getTenantId() != null) {
            context.put(TOOL_CONTEXT_TENANT_ID, toolContext.getTenantId());
        }
        return context;
    }

    /**
     * 读取对话响应的正文
     *
     * @param response 对话响应
     * @return 正文；响应或输出为空时返回 null
     */
    @SuppressWarnings("ConstantValue")
    public static String getChatResponseContent(ChatResponse response) {
        if (response == null
                || response.getResult() == null
                || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    /**
     * 读取对话响应的思考内容：按平台从专属消息、元数据或 ReasoningPart 中取
     *
     * @param response 对话响应
     * @return 思考内容；没有时返回 null
     */
    @SuppressWarnings("ConstantValue")
    public static String getChatResponseReasoningContent(ChatResponse response) {
        if (response == null
                || response.getResult() == null
                || response.getResult().getOutput() == null) {
            return null;
        }
        AssistantMessage output = response.getResult().getOutput();
        // DeepSeek 通过专属 AssistantMessage 暴露 reasoningContent
        if (output instanceof DeepSeekAssistantMessage) {
            return ((DeepSeekAssistantMessage) output).getReasoningContent();
        }
        // OpenAI 兼容平台：取 OpenAiDelegateChatModel 计算的本次增量
        if (output.getMetadata().containsKey(OpenAiDelegateChatModel.REASONING_CONTENT_DELTA)) {
            return MapUtil.getStr(output.getMetadata(), OpenAiDelegateChatModel.REASONING_CONTENT_DELTA);
        }
        // 通义千问等通过 metadata 透传 reasoningContent
        if (output.getMetadata().containsKey(OpenAiDelegateChatModel.REASONING_CONTENT)) {
            return MapUtil.getStr(output.getMetadata(), OpenAiDelegateChatModel.REASONING_CONTENT);
        }
        // Claude、Ollama、OpenAI Responses 等：取 ReasoningPart 的可展示文本
        return getReasoningPartsText(output);
    }

    /**
     * 拼接 AssistantMessage 中 ReasoningPart 的可展示文本
     *
     * 1. 流式时每个 chunk 只带本次增量（Claude 的 thinking_delta、Ollama 的 thinking、OpenAI Responses 的推理摘要增量），
     *    原样拼接，不做 trim
     * 2. 有原文（text）时取原文；没有原文时取推理摘要（summary）：OpenAI Responses 只返回推理摘要，
     *    流式已下发过的摘要，SDK 在输出项结束时不会再带上，不会重复追加
     * 3. 只有签名、opaque 密文（Claude 的 signature、redacted_thinking，OpenAI Responses 的 encrypted_content）的 part 跳过
     *
     * @param output 模型输出
     * @return 可展示文本；没有时返回 null
     */
    private static String getReasoningPartsText(AssistantMessage output) {
        List<ReasoningPart> parts = output.getReasoning();
        if (parts == null || parts.isEmpty()) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        for (ReasoningPart part : parts) {
            String partText = StrUtil.isNotEmpty(part.text()) ? part.text() : part.summary();
            if (StrUtil.isNotEmpty(partText)) {
                text.append(partText);
            }
        }
        return text.length() > 0 ? text.toString() : null;
    }

    // ========== 输入上下文超窗的识别 ==========
    // 只认各平台结构化返回的精确错误码：
    // 1. 取码入口只有四种：OpenAI Java SDK 的类型化异常、WebClient 响应体的 /error/code、DashScope 响应体根节点的 /code、
    //    DashScope 流内错误帧转成的 DashScopeException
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
            // OpenAI Java SDK：Gemini、Grok 复用同一 SDK，同样只在返回精确错误码时才算
            case OPENAI:
            case AZURE:
            case GEMINI:
            case GROK:
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getOpenAiErrorCode(e));
            case ZHIPU:
                return CODE_ZHIPU_PROMPT_TOO_LONG.equals(getWebClientErrorCode(e, "/error/code"));
            case BYTEDANCE:
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getWebClientErrorCode(e, "/error/code"));
            case ALIBABA:
                // 两条路径取的是同一个结构化错误码：HTTP 非 2xx 的响应体根节点，以及 HTTP 200 的流内错误帧（客户端转成 DashScopeException）。
                // InvalidParameter 是通用参数错误，输入超长只体现在文案里，不识别
                return CODE_CONTEXT_LENGTH_EXCEEDED.equals(getWebClientErrorCode(e, "/code"))
                        || CODE_CONTEXT_LENGTH_EXCEEDED.equals(getDashScopeErrorCode(e));
            default:
                return false;
        }
    }

    /**
     * 从异常链中取 OpenAI Java SDK 的错误码
     */
    private static String getOpenAiErrorCode(Throwable e) {
        int depth = 0;
        for (Throwable cause = e; cause != null && depth < CAUSE_MAX_DEPTH; cause = cause.getCause(), depth++) {
            if (cause instanceof OpenAIServiceException) {
                return ((OpenAIServiceException) cause).code().orElse(null);
            }
        }
        return null;
    }

    /**
     * 从异常链中取 DashScope 客户端的错误码：流内错误帧带 code 时，客户端按该 code 抛出 DashScopeException；
     * 客户端自身的错误（没有服务端错误码）固定是 DashScopeError，不会命中
     */
    private static String getDashScopeErrorCode(Throwable e) {
        int depth = 0;
        for (Throwable cause = e; cause != null && depth < CAUSE_MAX_DEPTH; cause = cause.getCause(), depth++) {
            if (cause instanceof DashScopeException) {
                return ((DashScopeException) cause).getCode();
            }
        }
        return null;
    }

    /**
     * 从异常链中取 WebClient 响应体里的错误码
     *
     * @param pointer 错误码在响应体 JSON 中的位置，例如 /error/code
     */
    private static String getWebClientErrorCode(Throwable e, String pointer) {
        int depth = 0;
        for (Throwable cause = e; cause != null && depth < CAUSE_MAX_DEPTH; cause = cause.getCause(), depth++) {
            if (!(cause instanceof WebClientResponseException)) {
                continue;
            }
            String body = ((WebClientResponseException) cause).getResponseBodyAsString();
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
        return null;
    }

}
