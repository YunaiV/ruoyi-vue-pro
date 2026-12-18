package cn.iocoder.yudao.module.ai.framework.ai.core.model.anthropic;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingStreamingChatModel;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import lombok.Value;
import lombok.experimental.Accessors;

import java.time.Duration;
import java.util.function.Function;

/**
 * Anthropic 按 thinking.display、output_config.effort 路由的 {@link StreamingChatModel}
 *
 * 1. LangChain4j 的 Anthropic 客户端只在构建时接受 thinkingDisplay 与 customParameters（合并到请求体顶层），
 *    所以每种 display、effort 组合一个客户端，由 {@link #clientFactory} 创建，放入有上限、按访问过期的缓存
 * 2. 请求参数是 {@link AnthropicReasoningChatRequestParameters} 时取出这两个值路由，并把原生参数交给客户端；
 *    两个值都为空、或是普通请求参数时，交给不带它们的 {@link #delegate}
 * 3. 客户端的构建参数不随请求变化，不同 display、effort 的请求互不影响；thinking.type、budget_tokens 仍由每次请求的参数携带
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】AnthropicChatRequestParameters 支持按请求设置 effort、且与结构化输出合并到同一 output_config 后，effort 改走原生参数，去掉按 effort 路由与有 JSON Schema 时不发送的处理 https://github.com/langchain4j/langchain4j/issues/7638 ；
//  thinking.display 不在该 issue 范围，也支持按请求设置后，删除本类与 AnthropicReasoningChatRequestParameters
public class AnthropicReasoningStreamingChatModel extends DelegatingStreamingChatModel {

    /**
     * 缓存的客户端上限：display 2 种 × effort 5 种，再留余量
     */
    private static final int MAX_CLIENTS = 32;
    /**
     * 客户端多久未使用后过期
     */
    private static final Duration CLIENT_EXPIRE = Duration.ofMinutes(30);

    /**
     * 按 display、effort 创建客户端
     */
    private final Function<ClientKey, StreamingChatModel> clientFactory;
    /**
     * display、effort → 客户端
     */
    private final Cache<ClientKey, StreamingChatModel> clients = CacheBuilder.newBuilder()
            .maximumSize(MAX_CLIENTS).expireAfterAccess(CLIENT_EXPIRE).build();

    /**
     * @param delegate      不带 display、effort 的客户端
     * @param clientFactory 按 display、effort 创建客户端
     */
    public AnthropicReasoningStreamingChatModel(StreamingChatModel delegate,
                                                Function<ClientKey, StreamingChatModel> clientFactory) {
        super(delegate);
        this.clientFactory = clientFactory;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        if (!(request.parameters() instanceof AnthropicReasoningChatRequestParameters)) {
            delegate.chat(request, handler);
            return;
        }
        // 1. 取出 display、effort，原生客户端只收原生参数
        AnthropicReasoningChatRequestParameters parameters = (AnthropicReasoningChatRequestParameters) request.parameters();
        ChatRequest apiRequest = ChatRequest.builder().messages(request.messages())
                .parameters(parameters.getDelegate()).build();
        // 2. 结构化输出已占用 output_config.format：customParameters 再写 output_config 会产生重复字段，此时不发送 effort
        String effort = hasJsonSchema(parameters.responseFormat()) ? null : parameters.getEffort();
        ClientKey key = new ClientKey(parameters.getThinkingDisplay(), effort);
        if (key.thinkingDisplay() == null && key.effort() == null) {
            delegate.chat(apiRequest, handler);
            return;
        }
        // 3. 按 display、effort 路由到各自的客户端
        clients.asMap().computeIfAbsent(key, clientFactory).chat(apiRequest, handler);
    }

    private static boolean hasJsonSchema(ResponseFormat responseFormat) {
        return responseFormat != null && responseFormat.jsonSchema() != null;
    }

    /**
     * 客户端的路由键
     */
    @Value
    @Accessors(fluent = true)
    public static class ClientKey {

        /**
         * thinking.display，可为空
         */
        String thinkingDisplay;
        /**
         * output_config.effort，可为空
         */
        String effort;

    }

}
