package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * 纯委托的 {@link ChatModel} 基类：平台兼容 OpenAI 接口，call、stream、getOptions 原样交给被委托的 {@link ChatModel}
 *
 * 子类只用于区分平台（Spring Bean 类型），并承载各平台的地址、路径、默认模型等常量
 *
 * @author 芋道源码
 */
public abstract class AbstractAiDelegateChatModel implements ChatModel {

    /**
     * 被委托的 {@link ChatModel}，一般为兼容 OpenAI 接口的 DeepSeekChatModel
     */
    private final ChatModel delegate;

    protected AbstractAiDelegateChatModel(ChatModel delegate) {
        this.delegate = delegate;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return delegate.call(prompt);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return delegate.stream(prompt);
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

}
