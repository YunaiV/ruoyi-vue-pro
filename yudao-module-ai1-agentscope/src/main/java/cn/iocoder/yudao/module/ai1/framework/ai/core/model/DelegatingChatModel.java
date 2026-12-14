package cn.iocoder.yudao.module.ai1.framework.ai.core.model;

import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.search.ToolSearchMode;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 委托给 AgentScope 原生 {@link Model} 的模型包装基类
 *
 * 1. 默认把请求原样交给 {@link #delegate}；子类只在发送前改写请求参数、或按请求路由到其它客户端
 * 2. 型号与客户端能力（工具选择、结构化输出、上下文窗口等）取 {@link #delegate}，与原生扩展按类声明的能力一致
 *
 * 由 {@link AiModelFactoryImpl} 按供应商缓存，持有的原生客户端随实例复用，不在每次请求时重建
 *
 * @author 芋道源码
 */
public abstract class DelegatingChatModel implements Model {

    /**
     * 原生客户端
     */
    protected final Model delegate;

    protected DelegatingChatModel(Model delegate) {
        this.delegate = delegate;
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        return delegate.stream(messages, tools, options);
    }

    @Override
    public String getModelName() {
        return delegate.getModelName();
    }

    @Override
    public boolean observesProviderAttempts() {
        return delegate.observesProviderAttempts();
    }

    @Override
    public ToolSearchMode getToolSearchMode() {
        return delegate.getToolSearchMode();
    }

    @Override
    public boolean supportsNativeStructuredOutput() {
        return delegate.supportsNativeStructuredOutput();
    }

    @Override
    public boolean supportsNativeStructuredOutputWithTools() {
        return delegate.supportsNativeStructuredOutputWithTools();
    }

    @Override
    public boolean supportsToolChoiceSpecific() {
        return delegate.supportsToolChoiceSpecific();
    }

    @Override
    public int getContextWindowSize() {
        return delegate.getContextWindowSize();
    }

    /**
     * 复制请求参数的全部字段到新的构建器：GenerateOptions#mergeOptions 只用非空值覆盖，不能清空已有的值，
     * 需要去掉某个参数时，先复制再把该字段置空
     *
     * @param options 请求参数，非空
     * @return 带全部字段的构建器
     */
    protected static GenerateOptions.Builder copyOptions(GenerateOptions options) {
        GenerateOptions.Builder builder = GenerateOptions.builder().apiKey(options.getApiKey()).baseUrl(options.getBaseUrl())
                .endpointPath(options.getEndpointPath()).modelName(options.getModelName()).stream(options.getStream())
                .temperature(options.getTemperature()).topP(options.getTopP()).topK(options.getTopK())
                .maxTokens(options.getMaxTokens()).maxCompletionTokens(options.getMaxCompletionTokens())
                .frequencyPenalty(options.getFrequencyPenalty()).presencePenalty(options.getPresencePenalty())
                .thinkingBudget(options.getThinkingBudget()).includeThoughts(options.getIncludeThoughts())
                .reasoningEffort(options.getReasoningEffort()).executionConfig(options.getExecutionConfig())
                .toolChoice(options.getToolChoice()).seed(options.getSeed()).cacheControl(options.getCacheControl())
                .parallelToolCalls(options.getParallelToolCalls()).responseFormat(options.getResponseFormat());
        if (options.getAdditionalHeaders() != null) {
            builder.additionalHeaders(options.getAdditionalHeaders());
        }
        if (options.getAdditionalBodyParams() != null) {
            builder.additionalBodyParams(options.getAdditionalBodyParams());
        }
        if (options.getAdditionalQueryParams() != null) {
            builder.additionalQueryParams(options.getAdditionalQueryParams());
        }
        return builder;
    }

}
