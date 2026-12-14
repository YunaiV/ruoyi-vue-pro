package cn.iocoder.yudao.module.ai1.framework.ai.core.model;

import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;

import java.util.Set;

/**
 * 委托给 LangChain4j 原生 {@link StreamingChatModel} 的模型包装基类
 *
 * 1. 默认把请求原样交给 {@link #delegate}；子类只在发送前改写请求、或按请求路由到其它客户端
 * 2. 默认请求参数（含默认型号）、供应商、能力取 {@link #delegate}；监听器由原生客户端在自己的 chat 中触发
 *
 * 由 {@link AiModelFactoryImpl} 按供应商缓存，持有的原生客户端随实例复用，不在每次请求时重建
 *
 * @author 芋道源码
 */
public abstract class DelegatingStreamingChatModel implements StreamingChatModel {

    /**
     * 原生客户端
     */
    protected final StreamingChatModel delegate;

    protected DelegatingStreamingChatModel(StreamingChatModel delegate) {
        this.delegate = delegate;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        delegate.chat(request, handler);
    }

    @Override
    public ChatRequestParameters defaultRequestParameters() {
        return delegate.defaultRequestParameters();
    }

    @Override
    public ModelProvider provider() {
        return delegate.provider();
    }

    @Override
    public Set<Capability> supportedCapabilities() {
        return delegate.supportedCapabilities();
    }

}
