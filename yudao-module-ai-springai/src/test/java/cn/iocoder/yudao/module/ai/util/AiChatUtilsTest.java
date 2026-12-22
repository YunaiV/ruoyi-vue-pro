package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokChatModel;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.dashscope.common.DashScopeException;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.ThinkingConfigAdaptive;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientAsync;
import com.openai.core.JsonValue;
import com.openai.core.http.Headers;
import com.openai.errors.OpenAIServiceException;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.services.async.chat.ChatCompletionServiceAsync;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.part.MessagePart;
import org.springframework.ai.chat.messages.part.OpaquePayload;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.ThinkOption;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiChatUtils} 的单元测试类
 *
 * 直接构造真实的 Spring AI 对象，不启动 Spring 容器，不请求外部模型
 *
 * @author 芋道源码
 */
public class AiChatUtilsTest {

    /**
     * 自定义型号：不在 {@link AiChatUtils#TONG_YI_MULTI_MODELS} 名单中
     */
    private static final String CUSTOM_MODEL = "my-qwen-vl";
    /**
     * 名单内的型号
     */
    private static final String LISTED_MODEL = "qwen3-vl-plus";

    private static final String OPENAI = AiPlatformEnum.OPENAI.getPlatform();

    // ========== buildChatOptions ==========

    @Test
    public void testBuildChatOptions_tongYiCustomModelWithMedia() {
        // 调用
        DashScopeChatOptions options = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                CUSTOM_MODEL, 0.7, 1024, null, null, true);
        // 断言：含 Media 走多模态接口
        assertEquals(Boolean.TRUE, options.getMultiModel());
    }

    @Test
    public void testBuildChatOptions_tongYiCustomModelTextOnly() {
        // 调用
        DashScopeChatOptions options = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                CUSTOM_MODEL, 0.7, 1024, null, null, false);
        // 断言：纯文本保持原通道
        assertEquals(Boolean.FALSE, options.getMultiModel());
    }

    @Test
    public void testBuildChatOptions_tongYiListedModelTextOnly() {
        // 调用：原有重载，默认不含 Media
        DashScopeChatOptions options = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                LISTED_MODEL, 0.7, 1024);
        // 断言：名单内型号纯文本仍按名单走多模态接口，与改动前一致
        assertEquals(Boolean.TRUE, options.getMultiModel());
    }

    @Test
    public void testBuildChatOptions_openAiStreamUsage() {
        // 调用
        OpenAiChatOptions openAiOptions = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-test", 0.7, 1024);
        OpenAiChatOptions geminiOptions = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.GEMINI,
                "gemini-test", 0.7, 1024);
        OpenAiChatOptions grokOptions = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.GROK,
                "grok-test", 0.7, 1024);
        // 断言：仅 OpenAI 开启流式用量，复用 OpenAI 客户端的厂商显式关闭
        // （Spring AI 2.x 流式总是发送 stream_options，未设置时默认 include_usage = true）
        assertTrue(openAiOptions.getStreamOptions().includeUsage());
        assertFalse(geminiOptions.getStreamOptions().includeUsage());
        assertFalse(grokOptions.getStreamOptions().includeUsage());
    }

    @Test
    public void testBuildChatOptions_streamUsageRequestBody() throws Exception {
        // 调用：经 ChatClient 发起流式请求，捕获 OpenAI SDK 实际序列化的请求体
        Map<?, ?> openAiBody = captureOpenAiStreamRequestBody(AiPlatformEnum.OPENAI, "gpt-test");
        Map<?, ?> grokBody = captureOpenAiStreamRequestBody(AiPlatformEnum.GROK, "grok-test");
        // 断言：OpenAI 请求 include_usage = true；Grok 请求 include_usage = false，而不是未设置时默认的 true
        assertEquals(Boolean.TRUE, ((Map<?, ?>) openAiBody.get("stream_options")).get("include_usage"));
        assertEquals(Boolean.FALSE, ((Map<?, ?>) grokBody.get("stream_options")).get("include_usage"));
        assertEquals("grok-test", grokBody.get("model"));
    }

    private static Map<?, ?> captureOpenAiStreamRequestBody(AiPlatformEnum platform, String model) throws Exception {
        // mock OpenAI SDK 的异步客户端：只捕获请求，不发起网络调用
        OpenAIClientAsync clientAsync = mock(OpenAIClientAsync.class, RETURNS_DEEP_STUBS);
        ChatCompletionServiceAsync completions = clientAsync.chat().completions();
        when(completions.createStreaming(any(ChatCompletionCreateParams.class), any()))
                .thenThrow(new IllegalStateException("仅捕获请求"));
        OpenAiChatModel openAiChatModel = OpenAiChatModel.builder().openAiClient(mock(OpenAIClient.class))
                .openAiClientAsync(clientAsync).build();
        ChatModel chatModel = platform == AiPlatformEnum.GROK ? new GrokChatModel(openAiChatModel) : openAiChatModel;

        // 调用：与 AiSessionStreamRuntime 一样经 ChatClient 流式调用；捕获请求后的失败忽略
        Prompt prompt = new Prompt("你好", AiChatUtils.buildChatOptions(platform, model, 0.7, 1024));
        ChatClient.create(chatModel).prompt(prompt).stream().chatResponse()
                .onErrorResume(ex -> Flux.empty()).blockLast();
        // 捕获请求
        ArgumentCaptor<ChatCompletionCreateParams> paramsCaptor = ArgumentCaptor.forClass(ChatCompletionCreateParams.class);
        verify(completions).createStreaming(paramsCaptor.capture(), any());
        return JsonUtils.parseObject(com.openai.core.ObjectMappers.jsonMapper()
                .writeValueAsString(paramsCaptor.getValue()._body()), Map.class);
    }

    // ========== applyToolChoice ==========

    @Test
    public void testApplyToolChoice_unchanged() {
        List<ToolCallback> tools = ImmutableList.of(buildToolCallback("order_query"));
        ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI, "gpt-4o", 0.7, 1024, tools, null);
        // 自动、未配置：不设置
        assertSame(options, AiChatUtils.applyToolChoice(options, AiToolChoiceStrategyEnum.AUTO.getStrategy(), null));
        assertSame(options, AiChatUtils.applyToolChoice(options, null, null));
        // 指定的工具不在本次下发的工具里：不设置
        assertSame(options, AiChatUtils.applyToolChoice(options, AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "missing"));
        // 没有工具：不设置
        ChatOptions noTools = AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI, "gpt-4o", 0.7, 1024);
        assertSame(noTools, AiChatUtils.applyToolChoice(noTools, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null));
        // Ollama 没有 tool_choice：不设置
        ChatOptions ollama = AiChatUtils.buildChatOptions(AiPlatformEnum.OLLAMA, "qwen3", 0.7, 1024, tools, null);
        assertSame(ollama, AiChatUtils.applyToolChoice(ollama, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null));
    }

    @Test
    public void testApplyToolChoice_openAi() {
        List<ToolCallback> tools = ImmutableList.of(buildToolCallback("order_query"));
        ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI, "gpt-4o", 0.7, 1024, tools, null);

        OpenAiChatOptions none = (OpenAiChatOptions) AiChatUtils.applyToolChoice(options, AiToolChoiceStrategyEnum.NONE.getStrategy(), null);
        OpenAiChatOptions required = (OpenAiChatOptions) AiChatUtils.applyToolChoice(options, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);
        OpenAiChatOptions specific = (OpenAiChatOptions) AiChatUtils.applyToolChoice(options,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query");
        // 断言：字符串形式，其它参数与工具保留；原对象不变
        assertEquals("none", none.getToolChoice());
        assertEquals("required", required.getToolChoice());
        assertEquals("function", JsonUtils.parseTree((String) specific.getToolChoice()).get("type").asText());
        assertEquals("order_query", JsonUtils.parseTree((String) specific.getToolChoice()).get("function").get("name").asText());
        assertEquals("gpt-4o", required.getModel());
        assertEquals(1, required.getToolCallbacks().size());
        assertNull(((OpenAiChatOptions) options).getToolChoice());
    }

    @Test
    public void testApplyToolChoice_deepSeekAndTongYi() {
        List<ToolCallback> tools = ImmutableList.of(buildToolCallback("order_query"));
        // DeepSeek 客户端：none、required 为字符串，指定工具为对象
        ChatOptions deepSeek = AiChatUtils.buildChatOptions(AiPlatformEnum.DEEPSEEK, "deepseek-chat", 0.7, 1024, tools, null);
        assertEquals("required", ((DeepSeekChatOptions) AiChatUtils.applyToolChoice(deepSeek,
                AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null)).getToolChoice());
        Object deepSeekSpecific = ((DeepSeekChatOptions) AiChatUtils.applyToolChoice(deepSeek,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query")).getToolChoice();
        assertEquals(ImmutableMap.of("type", "function", "function", ImmutableMap.of("name", "order_query")), deepSeekSpecific);

        // 通义：不支持 required，不设置；none、指定工具照常
        ChatOptions tongYi = AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA, LISTED_MODEL, 0.7, 1024, tools, null);
        assertSame(tongYi, AiChatUtils.applyToolChoice(tongYi, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null));
        DashScopeChatOptions tongYiNone = (DashScopeChatOptions) AiChatUtils.applyToolChoice(tongYi,
                AiToolChoiceStrategyEnum.NONE.getStrategy(), null);
        assertEquals("none", tongYiNone.getToolChoice());
        assertEquals(LISTED_MODEL, tongYiNone.getModel());
        assertEquals(1, tongYiNone.getToolCallbacks().size());
        assertEquals(ImmutableMap.of("type", "function", "function", ImmutableMap.of("name", "order_query")), ((DashScopeChatOptions)
                AiChatUtils.applyToolChoice(tongYi, AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query")).getToolChoice());
    }

    @Test
    public void testApplyToolChoice_anthropic() {
        List<ToolCallback> tools = ImmutableList.of(buildToolCallback("order_query"));
        ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC, "claude-sonnet-5-5", 0.7, 1024, tools, null);
        assertTrue(((AnthropicChatOptions) AiChatUtils.applyToolChoice(options,
                AiToolChoiceStrategyEnum.NONE.getStrategy(), null)).getToolChoice().isNone());
        assertTrue(((AnthropicChatOptions) AiChatUtils.applyToolChoice(options,
                AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null)).getToolChoice().isAny());
        assertEquals("order_query", ((AnthropicChatOptions) AiChatUtils.applyToolChoice(options,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query")).getToolChoice().asTool().name());

        // 已配置思考：只接受 auto、none，「必须使用 / 指定工具」不设置
        Map<String, Object> reasoningOptions = ImmutableMap.of(AiReasoningUtils.ANTHROPIC_THINKING,
                ImmutableMap.of(AiReasoningUtils.ANTHROPIC_THINKING_TYPE, AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE));
        ChatOptions thinking = AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC, "claude-sonnet-5-5", 0.7, 1024,
                tools, null, false, reasoningOptions);
        assertSame(thinking, AiChatUtils.applyToolChoice(thinking, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null));
        assertSame(thinking, AiChatUtils.applyToolChoice(thinking, AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query"));
        assertTrue(((AnthropicChatOptions) AiChatUtils.applyToolChoice(thinking,
                AiToolChoiceStrategyEnum.NONE.getStrategy(), null)).getToolChoice().isNone());
    }

    private static ToolCallback buildToolCallback(String name) {
        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder().name(name).description("测试").inputSchema("{}").build();
            }

            @Override
            public String call(String toolInput) {
                return "结果";
            }

        };
    }

    // ========== buildChatOptions：思考参数 ==========

    @Test
    public void testBuildChatOptions_tongYiNullOptionsKeepsDefault() {
        // 调用：未配置思考
        DashScopeChatOptions options = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                CUSTOM_MODEL, 0.7, 1024, null, null, false, null);
        // 断言：与原有行为一致，固定开启思考、不发预算
        assertEquals(Boolean.TRUE, options.getEnableThinking());
        assertNull(options.getThinkingBudget());
    }

    @Test
    public void testBuildChatOptions_tongYiOptions() {
        // 准备参数
        Map<String, Object> offReasoningOptions = new LinkedHashMap<>();
        offReasoningOptions.put("enable_thinking", false);
        Map<String, Object> budgetReasoningOptions = new LinkedHashMap<>();
        budgetReasoningOptions.put("enable_thinking", true);
        budgetReasoningOptions.put("thinking_budget", 8192);

        // 调用
        DashScopeChatOptions offOptions = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                CUSTOM_MODEL, 0.7, 1024, null, null, false, offReasoningOptions);
        DashScopeChatOptions budgetOptions = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                CUSTOM_MODEL, 0.7, 1024, null, null, true, budgetReasoningOptions);
        // 断言：映射到原生字段；多模态判断不受影响
        assertEquals(Boolean.FALSE, offOptions.getEnableThinking());
        assertNull(offOptions.getThinkingBudget());
        assertEquals(Boolean.FALSE, offOptions.getMultiModel());
        assertEquals(Boolean.TRUE, budgetOptions.getEnableThinking());
        assertEquals(8192, budgetOptions.getThinkingBudget());
        assertEquals(Boolean.TRUE, budgetOptions.getMultiModel());
    }

    @Test
    public void testBuildChatOptions_openAiNullOptionsUnchanged() {
        // 调用
        OpenAiChatOptions options = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-test", 0.7, 1024, null, null, false, null);
        // 断言：不发送思考参数
        assertNull(options.getReasoningEffort());
        assertTrue(options.getExtraBody() == null || options.getExtraBody().isEmpty());
        assertTrue(options.getStreamOptions().includeUsage());
    }

    @Test
    public void testBuildChatOptions_openAiOptions() {
        // 准备参数
        Map<String, Object> levelOptions = new LinkedHashMap<>();
        levelOptions.put("reasoning_effort", "high");
        levelOptions.put("reasoning", MapUtil.of("enabled", true));

        // 调用
        OpenAiChatOptions openAiOptions = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-test", 0.7, 1024, null, null, false, levelOptions);
        OpenAiChatOptions grokOptions = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.GROK,
                "grok-test", 0.7, 1024, null, null, false, levelOptions);
        // 断言：reasoning_effort 写强类型字段，且不重复出现在 extraBody；其余键只追加到 extraBody
        assertEquals("high", openAiOptions.getReasoningEffort());
        assertFalse(openAiOptions.getExtraBody().containsKey("reasoning_effort"));
        assertEquals(MapUtil.of("enabled", true), openAiOptions.getExtraBody().get("reasoning"));
        assertEquals(0.7, openAiOptions.getTemperature());
        // 断言：streamUsage 规则不变，仅 OpenAI 开启，复用 OpenAI 客户端的厂商显式关闭
        assertTrue(openAiOptions.getStreamOptions().includeUsage());
        assertFalse(grokOptions.getStreamOptions().includeUsage());
        assertEquals("high", grokOptions.getReasoningEffort());
        // 断言：调用方的思考参数没有被修改
        assertEquals(2, levelOptions.size());
    }

    @Test
    public void testBuildChatOptions_openAiOnlyEffortNoExtraBody() {
        // 准备参数
        Map<String, Object> levelOptions = new LinkedHashMap<>();
        levelOptions.put("reasoning_effort", "low");

        // 调用
        OpenAiChatOptions options = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.GEMINI,
                "gemini-test", 0.7, 1024, null, null, false, levelOptions);
        // 断言
        assertEquals("low", options.getReasoningEffort());
        assertTrue(options.getExtraBody() == null || options.getExtraBody().isEmpty());
    }

    @Test
    public void testBuildChatOptions_deepSeekExtraBody() {
        // 准备参数
        Map<String, Object> levelOptions = new LinkedHashMap<>();
        levelOptions.put("thinking", MapUtil.of("type", "disabled"));

        // 调用
        DeepSeekChatOptions withReasoning = (DeepSeekChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.DEEPSEEK,
                "deepseek-test", 0.7, 1024, null, null, false, levelOptions);
        DeepSeekChatOptions withoutReasoning = (DeepSeekChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.DEEPSEEK,
                "deepseek-test", 0.7, 1024);
        // 断言：思考参数整体作为 extraBody，其它选项与未配置时一致
        assertEquals(levelOptions, withReasoning.getExtraBody());
        assertTrue(MapUtil.isEmpty(withoutReasoning.getExtraBody()));
        assertEquals(withoutReasoning.getModel(), withReasoning.getModel());
        assertEquals(withoutReasoning.getTemperature(), withReasoning.getTemperature());
        assertEquals(withoutReasoning.getMaxTokens(), withReasoning.getMaxTokens());
        // 断言：extraBody 是快照，调用方之后修改原参数不影响已构建的选项
        levelOptions.put("thinking", MapUtil.of("type", "enabled"));
        assertEquals(MapUtil.of("type", "disabled"), withReasoning.getExtraBody().get("thinking"));
    }

    @Test
    public void testBuildChatOptions_azureNullOptionsUnchanged() {
        // 调用：未配置思考
        OpenAiChatOptions options = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                "my-deployment", 0.7, 1024, null, null, false, null);
        // 断言：与原有普通对话一致
        assertEquals("my-deployment", options.getModel());
        assertEquals(0.7, options.getTemperature());
        assertEquals(1024, options.getMaxTokens());
        assertNull(options.getMaxCompletionTokens());
        assertNull(options.getReasoningEffort());
        assertTrue(options.getExtraBody() == null || options.getExtraBody().isEmpty());
    }

    @Test
    public void testBuildChatOptions_azureReasoningEffort() {
        // 准备参数
        Map<String, Object> levelOptions = new LinkedHashMap<>();
        levelOptions.put("reasoning_effort", "high");

        // 调用
        OpenAiChatOptions options = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                "my-deployment", 0.7, 1024, null, null, false, levelOptions);
        // 断言：原生 reasoningEffort；推理模型改用 max_completion_tokens，不发送模型上的默认温度
        assertEquals("high", options.getReasoningEffort());
        assertEquals(1024, options.getMaxCompletionTokens());
        assertNull(options.getMaxTokens());
        assertNull(options.getTemperature());
        assertTrue(options.getExtraBody() == null || options.getExtraBody().isEmpty());
    }

    @Test
    public void testBuildChatOptions_azureWithoutEffortKeepsTokens() {
        // 准备参数：只有追加字段，没有 reasoning_effort
        Map<String, Object> levelOptions = new LinkedHashMap<>();
        levelOptions.put("reasoning", MapUtil.of("enabled", true));

        // 调用
        OpenAiChatOptions options = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                "my-deployment", 0.7, 1024, null, null, false, levelOptions);
        // 断言：未指定推理强度，温度、max_tokens 与普通对话一致；其余键追加到 extraBody
        assertNull(options.getReasoningEffort());
        assertEquals(0.7, options.getTemperature());
        assertEquals(1024, options.getMaxTokens());
        assertNull(options.getMaxCompletionTokens());
        assertEquals(MapUtil.of("enabled", true), options.getExtraBody().get("reasoning"));
    }

    @Test
    public void testBuildChatOptions_anthropicNullOptionsUnchanged() {
        // 调用：未配置思考
        AnthropicChatOptions options = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 1024, null, null, false, null);
        // 断言：与原有行为一致，不发送思考参数
        assertEquals(0.7, options.getTemperature());
        assertEquals(1024, options.getMaxTokens());
        assertNull(options.getThinking());
        assertNull(options.getOutputConfig());
    }

    @Test
    public void testBuildChatOptions_anthropicAdaptiveEffort() {
        // 准备参数
        Map<String, Object> levelOptions = new LinkedHashMap<>();
        levelOptions.put("thinking", new LinkedHashMap<>(ImmutableMap.of("type", "adaptive", "display", "summarized")));
        levelOptions.put("output_config", new LinkedHashMap<>(ImmutableMap.of("effort", "high")));

        // 调用
        AnthropicChatOptions options = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 1024, null, null, false, levelOptions);
        // 断言：adaptive + output_config.effort 映射到原生字段；不发送模型上的默认温度
        assertTrue(options.getThinking().isAdaptive());
        assertEquals(Optional.of(ThinkingConfigAdaptive.Display.SUMMARIZED), options.getThinking().asAdaptive().display());
        assertEquals(Optional.of(OutputConfig.Effort.HIGH), options.getOutputConfig().effort());
        assertNull(options.getTemperature());
        assertEquals(1024, options.getMaxTokens());
    }

    @Test
    public void testBuildChatOptions_anthropicBudgetAndDisabled() {
        // 准备参数
        Map<String, Object> budgetOptions = new LinkedHashMap<>();
        budgetOptions.put("thinking", new LinkedHashMap<>(ImmutableMap.of("type", "enabled", "budget_tokens", 2048)));
        Map<String, Object> offOptions = new LinkedHashMap<>();
        offOptions.put("thinking", new LinkedHashMap<>(ImmutableMap.of("type", "disabled")));
        Map<String, Object> effortOptions = new LinkedHashMap<>();
        effortOptions.put("output_config", new LinkedHashMap<>(ImmutableMap.of("effort", "low")));

        // 调用
        AnthropicChatOptions budget = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 4096, null, null, false, budgetOptions);
        AnthropicChatOptions off = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 4096, null, null, false, offOptions);
        AnthropicChatOptions effortOnly = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 4096, null, null, false, effortOptions);
        // 断言：旧的预算模式、关闭；只配 effort 时不发送 thinking
        assertTrue(budget.getThinking().isEnabled());
        assertEquals(2048L, budget.getThinking().asEnabled().budgetTokens());
        assertNull(budget.getOutputConfig());
        assertTrue(off.getThinking().isDisabled());
        assertNull(effortOnly.getThinking());
        assertEquals(Optional.of(OutputConfig.Effort.LOW), effortOnly.getOutputConfig().effort());
    }

    @Test
    public void testBuildChatOptions_ollamaThink() {
        // 调用
        OllamaChatOptions none = (OllamaChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OLLAMA,
                "qwen3", 0.7, 1024, null, null, false, null);
        OllamaChatOptions on = (OllamaChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OLLAMA,
                "qwen3", 0.7, 1024, null, null, false, new LinkedHashMap<>(ImmutableMap.of("think", true)));
        OllamaChatOptions off = (OllamaChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OLLAMA,
                "qwen3", 0.7, 1024, null, null, false, new LinkedHashMap<>(ImmutableMap.of("think", false)));
        OllamaChatOptions high = (OllamaChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OLLAMA,
                "gpt-oss", 0.7, 1024, null, null, false, new LinkedHashMap<>(ImmutableMap.of("think", "high")));
        // 断言：未配置时不发送 think；布尔值、档位分别映射到 ThinkOption；温度、numPredict 不变
        assertNull(none.getThinkOption());
        assertEquals(ThinkOption.ThinkBoolean.ENABLED, on.getThinkOption());
        assertEquals(ThinkOption.ThinkBoolean.DISABLED, off.getThinkOption());
        assertEquals(ThinkOption.ThinkLevel.HIGH, high.getThinkOption());
        assertEquals(0.7, high.getTemperature());
        assertEquals(1024, high.getNumPredict());
    }

    @Test
    public void testBuildChatOptions_miMo() {
        // 调用
        DeepSeekChatOptions options = (DeepSeekChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.XIAOMI,
                "mimo-v2.6-flash", 0.7, 1024);
        // 断言：复用 DeepSeek 客户端的选项
        assertEquals("mimo-v2.6-flash", options.getModel());
        assertEquals(0.7, options.getTemperature());
        assertEquals(1024, options.getMaxTokens());
    }

    @Test
    public void testBuildChatOptions_sampling() {
        // 调用：各平台带上 Top-P、Top-K
        DashScopeChatOptions dashScope = (DashScopeChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ALIBABA,
                "qwen-test", 0.7, 1024, null, null, false, null, 0.9, 40);
        DeepSeekChatOptions deepSeek = (DeepSeekChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.DEEPSEEK,
                "deepseek-test", 0.7, 1024, null, null, false, null, 0.9, 40);
        OpenAiChatOptions openAi = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-test", 0.7, 1024, null, null, false, null, 0.9, 40);
        AnthropicChatOptions anthropic = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 1024, null, null, false, null, 0.9, 40);
        OllamaChatOptions ollama = (OllamaChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OLLAMA,
                "qwen3", 0.7, 1024, null, null, false, null, 0.9, 40);
        // 断言：通义、Anthropic、Ollama 发送 Top-P、Top-K；OpenAI 协议的平台只发送 Top-P
        assertEquals(0.9, dashScope.getTopP());
        assertEquals(40, dashScope.getTopK());
        assertEquals(0.9, deepSeek.getTopP());
        assertNull(deepSeek.getTopK());
        assertEquals(0.9, openAi.getTopP());
        assertNull(openAi.getTopK());
        assertEquals(0.9, anthropic.getTopP());
        assertEquals(40, anthropic.getTopK());
        assertEquals(0.9, ollama.getTopP());
        assertEquals(40, ollama.getTopK());
    }

    @Test
    public void testBuildChatOptions_samplingSkipped() {
        // 准备参数
        Map<String, Object> anthropicOptions = new LinkedHashMap<>();
        anthropicOptions.put("thinking", new LinkedHashMap<>(ImmutableMap.of("type", "adaptive")));
        Map<String, Object> azureOptions = new LinkedHashMap<>();
        azureOptions.put("reasoning_effort", "high");

        // 调用
        AnthropicChatOptions anthropic = (AnthropicChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.ANTHROPIC,
                "claude-test", 0.7, 1024, null, null, false, anthropicOptions, 0.9, 40);
        OpenAiChatOptions azure = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                "my-deployment", 0.7, 1024, null, null, false, azureOptions, 0.9, 40);
        OpenAiChatOptions none = (OpenAiChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-test", 0.7, 1024, null, null, false, null);
        // 断言：Anthropic 已配置思考、Azure 推理模型不发送；未传入时为 null，使用厂商默认值
        assertNull(anthropic.getTopP());
        assertNull(anthropic.getTopK());
        assertNull(azure.getTopP());
        assertNull(none.getTopP());
    }

    // ========== getChatResponseReasoningContent ==========

    @Test
    public void testGetChatResponseReasoningContent_claudeStream() {
        // 准备参数：按 Claude 流式的分块构造，thinking_delta、signature_delta、最后的 message_delta
        List<ChatResponse> chunks = ImmutableList.of(
                buildReasoningResponse(ImmutableMap.of("thinking", true), ReasoningPart.of("先想")),
                buildReasoningResponse(ImmutableMap.of("thinking", true), ReasoningPart.of(" 一下\n")),
                buildReasoningResponse(ImmutableMap.of("signature", "sig"), new ReasoningPart("", null,
                        new OpaquePayload("anthropic", "signature", "sig"), ImmutableMap.of())),
                buildReasoningResponse(ImmutableMap.of(), TextPart.of("")));

        // 调用
        StringBuilder reasoning = new StringBuilder();
        for (ChatResponse chunk : chunks) {
            String delta = AiChatUtils.getChatResponseReasoningContent(chunk);
            if (delta != null) {
                reasoning.append(delta);
            }
        }
        // 断言：增量原样拼接，保留空格和换行；签名包、最后一包不产生内容
        assertEquals("先想 一下\n", reasoning.toString());
    }

    @Test
    public void testGetChatResponseReasoningContent_ollama() {
        // 准备参数：Ollama 同时写 thinking metadata 和 ReasoningPart
        ChatResponse response = buildReasoningResponse(ImmutableMap.of("thinking", " 思考 "),
                ReasoningPart.of(" 思考 "), TextPart.of("回答"));
        // 只取一份，不重复拼接
        assertEquals(" 思考 ", AiChatUtils.getChatResponseReasoningContent(response));
    }

    @Test
    public void testGetChatResponseReasoningContent_opaqueOrEmpty() {
        // Claude redacted_thinking：只有密文，没有文本
        assertNull(AiChatUtils.getChatResponseReasoningContent(buildReasoningResponse(ImmutableMap.of(),
                new ReasoningPart(null, null, new OpaquePayload("anthropic", "redacted_thinking", "secret"), ImmutableMap.of()))));
        // 没有 ReasoningPart
        assertNull(AiChatUtils.getChatResponseReasoningContent(buildReasoningResponse(ImmutableMap.of(), TextPart.of("回答"))));
        // 非流式的完整块：thinking 带签名，只取文本，签名不展示
        assertEquals("完整思考", AiChatUtils.getChatResponseReasoningContent(buildReasoningResponse(ImmutableMap.of(),
                new ReasoningPart("完整思考", null, new OpaquePayload("anthropic", "signature", "sig"), ImmutableMap.of()))));
    }

    @Test
    public void testGetChatResponseReasoningContent_metadataFirst() {
        // OpenAiDelegateChatModel 已算增量：增量为空也不回退到 ReasoningPart
        assertEquals("", AiChatUtils.getChatResponseReasoningContent(buildReasoningResponse(
                ImmutableMap.of("reasoningContent", "累计", "reasoningContentDelta", ""), ReasoningPart.of("累计"))));
        // metadata 的 reasoningContent 优先，不与 ReasoningPart 拼接
        assertEquals("meta", AiChatUtils.getChatResponseReasoningContent(buildReasoningResponse(
                ImmutableMap.of("reasoningContent", "meta"), ReasoningPart.of("part"))));
    }

    private static ChatResponse buildReasoningResponse(Map<String, Object> properties, MessagePart... parts) {
        AssistantMessage.Builder<?> builder = AssistantMessage.builder().properties(properties);
        for (MessagePart part : parts) {
            builder.part(part);
        }
        return new ChatResponse(ImmutableList.of(new Generation(builder.build())));
    }

    // ========== buildToolContext / buildCommonToolContext：为 null 的项不写入 ==========

    @Test
    public void testBuildToolContext_tenantDisabled() {
        // 准备参数：关闭多租户时租户编号为 null
        AiToolContext toolContext = AiToolContext.builder().userId(1L).build();

        // 调用
        Map<String, Object> context = AiChatUtils.buildToolContext(toolContext);
        // 断言：不写入 null 的租户编号，AI 工具上下文照常写入
        assertFalse(context.containsKey(AiChatUtils.TOOL_CONTEXT_TENANT_ID));
        assertSame(toolContext, context.get(AiToolContext.TOOL_CONTEXT_KEY));
        // 断言：DeepSeek 的 ChatOptions 复制工具上下文时不再因 null 值失败
        DeepSeekChatOptions options = (DeepSeekChatOptions) AiChatUtils.buildChatOptions(AiPlatformEnum.DEEPSEEK,
                "deepseek-chat", 0.7, 1024, null, context, false);
        assertSame(toolContext, options.getToolContext().get(AiToolContext.TOOL_CONTEXT_KEY));
    }

    @Test
    public void testBuildToolContext_tenantEnabled() {
        // 准备参数
        AiToolContext toolContext = AiToolContext.builder().tenantId(1L).userId(1L).build();

        // 调用
        Map<String, Object> context = AiChatUtils.buildToolContext(toolContext);
        // 断言：开启多租户时租户编号照常写入
        assertEquals(1L, context.get(AiChatUtils.TOOL_CONTEXT_TENANT_ID));
        assertSame(toolContext, context.get(AiToolContext.TOOL_CONTEXT_KEY));
    }

    @Test
    public void testBuildCommonToolContext() {
        try {
            // 调用：没有租户、没有登录用户
            TenantContextHolder.clear();
            Map<String, Object> empty = AiChatUtils.buildCommonToolContext();
            // 断言：两项都不写入，DeepSeek 的 ChatOptions 可以正常构建
            assertTrue(empty.isEmpty());
            assertNotNull(AiChatUtils.buildChatOptions(AiPlatformEnum.DEEPSEEK, "deepseek-chat", 0.7, 1024,
                    null, empty, false));

            // 调用：有租户
            TenantContextHolder.setTenantId(1L);
            Map<String, Object> context = AiChatUtils.buildCommonToolContext();
            // 断言：租户编号照常写入
            assertEquals(1L, context.get(AiChatUtils.TOOL_CONTEXT_TENANT_ID));
            assertFalse(context.containsKey(AiChatUtils.TOOL_CONTEXT_LOGIN_USER));
        } finally {
            TenantContextHolder.clear();
        }
    }

    // ========== isContextLengthExceeded：只认各平台结构化返回的精确错误码 ==========

    @Test
    public void testIsContextLengthExceeded_openAiSdk() {
        // OpenAI、Azure，以及复用同一 SDK 的 Gemini、Grok：只认精确错误码
        RuntimeException exceeded = new IllegalStateException("包装", buildOpenAiException("context_length_exceeded"));
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, exceeded));
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.AZURE, exceeded));
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.GEMINI, exceeded));
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.GROK, exceeded));
        // 其他错误码、没有错误码：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, buildOpenAiException("invalid_request_error")));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, buildOpenAiException(null)));
        // 没有结构化错误码、只有文案：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI,
                new IllegalStateException("This model's maximum context length is 8192 tokens, context_length_exceeded")));
    }

    @Test
    public void testIsContextLengthExceeded_zhipu() {
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ZHIPU,
                buildWebClientException(400, "{\"error\":{\"code\":\"1261\",\"message\":\"Prompt 超长\"}}")));
        // 1210 是通用参数错误
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ZHIPU,
                buildWebClientException(400, "{\"error\":{\"code\":\"1210\",\"message\":\"参数有误\"}}")));
        // 别的平台的错误码出现在智谱路径上：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ZHIPU,
                buildWebClientException(400, "{\"error\":{\"code\":\"context_length_exceeded\"}}")));
    }

    @Test
    public void testIsContextLengthExceeded_bytedance() {
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.BYTEDANCE,
                buildWebClientException(400, "{\"error\":{\"code\":\"context_length_exceeded\",\"message\":\"too long\"}}")));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.BYTEDANCE,
                buildWebClientException(400, "{\"error\":{\"code\":\"InvalidParameter\"}}")));
    }

    @Test
    public void testIsContextLengthExceeded_alibaba() {
        // 阿里百炼：错误码在响应体的根节点
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA,
                buildWebClientException(400, "{\"code\":\"context_length_exceeded\",\"message\":\"too long\"}")));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA,
                buildWebClientException(400, "{\"code\":\"InvalidParameter\",\"message\":\"Range of input length should be [1, 30720]\"}")));
        // 结构不同（错误码不在根节点）：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA,
                buildWebClientException(400, "{\"error\":{\"code\":\"context_length_exceeded\"}}")));
    }

    @Test
    public void testIsContextLengthExceeded_alibabaStreamError() {
        // 阿里百炼：HTTP 200 的流内错误帧，客户端按帧里的 code 抛出 DashScopeException
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA, new IllegalStateException("包装",
                new DashScopeException("context_length_exceeded", "[context_length_exceeded] too long (requestId: 1)"))));
        // 通用参数错误，输入超长只体现在文案里：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA,
                new DashScopeException("InvalidParameter", "Range of input length should be [1, 30720]")));
        // 客户端自身的错误没有服务端错误码，文案里出现同名字样也不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA,
                new DashScopeException("context_length_exceeded")));
        // 别的平台的路径上出现 DashScopeException：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI,
                new DashScopeException("context_length_exceeded", "too long")));
    }

    @Test
    public void testIsContextLengthExceeded_notRecognized() {
        // 普通 400、422，响应体不是 JSON 或没有错误码：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.BYTEDANCE, buildWebClientException(400, "Bad Request")));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.BYTEDANCE, buildWebClientException(422, "{}")));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.BYTEDANCE, buildWebClientException(400, "")));
        // 没有纳入识别范围的平台：即使返回同名错误码也不算
        WebClientResponseException exceeded = buildWebClientException(400, "{\"error\":{\"code\":\"context_length_exceeded\"}}");
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.DEEPSEEK, exceeded));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.TENCENT, exceeded));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.SILICONFLOW, exceeded));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ANTHROPIC, exceeded));
        // WebClient 的异常出现在 OpenAI SDK 路径上：不算
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, exceeded));
        assertFalse(AiChatUtils.isContextLengthExceeded(null, exceeded));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, null));
    }

    private static WebClientResponseException buildWebClientException(int status, String body) {
        return WebClientResponseException.create(status, "", new HttpHeaders(),
                body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    private static OpenAIServiceException buildOpenAiException(String code) {
        return new OpenAIServiceException("请求被拒绝", null) {
            @Override
            public int statusCode() {
                return 400;
            }

            @Override
            public Headers headers() {
                return Headers.builder().build();
            }

            @Override
            public JsonValue body() {
                return JsonValue.from(ImmutableMap.of());
            }

            @Override
            public Optional<String> code() {
                return Optional.ofNullable(code);
            }

            @Override
            public Optional<String> param() {
                return Optional.empty();
            }

            @Override
            public Optional<String> type() {
                return Optional.empty();
            }
        };
    }

}
