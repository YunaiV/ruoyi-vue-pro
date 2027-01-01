package cn.iocoder.yudao.module.ai.framework.ai.core.model.ollama;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.RequestBodyRewritingHttpClientBuilder;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;

import java.time.Duration;
import java.util.function.Function;

/**
 * Ollama 按 think 档位（low / medium / high）路由的 {@link StreamingChatModel}
 *
 * 1. LangChain4j 的 Ollama 客户端 think 只有布尔值：每个档位一个客户端，由 {@link #clientFactory} 创建，
 *    它们的 HTTP 客户端经 {@link #buildHttpClientBuilder(String)} 装饰，发出前把请求体顶层的 think 改为档位字符串
 * 2. 请求参数是带档位的 {@link OllamaThinkChatRequestParameters} 时按档位路由，并把原生参数交给客户端；
 *    布尔值、未配置思考、普通请求参数时，交给不改写请求体的 {@link #delegate}，行为与原生客户端一致
 * 3. 客户端的构建参数不随请求变化，不同档位的请求互不影响
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】OllamaChatRequestParameters 支持按请求设置字符串 think 档位后，AiChatUtils 直接设置档位，删除本类、OllamaThinkChatRequestParameters 及按档位创建的客户端；若只提供构建器级档位，仍需按档位路由，仅去掉请求体改写 https://github.com/langchain4j/langchain4j/issues/7403
public class OllamaThinkStreamingChatModel extends DelegatingStreamingChatModel {

    /**
     * think 字段名，与 /api/chat 请求体一致
     */
    static final String THINK_FIELD = "think";

    /**
     * 缓存的客户端上限：档位 3 种，再留余量
     */
    private static final int MAX_CLIENTS = 8;
    /**
     * 客户端多久未使用后过期
     */
    private static final Duration CLIENT_EXPIRE = Duration.ofMinutes(30);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * 按档位创建客户端
     */
    private final Function<String, StreamingChatModel> clientFactory;
    /**
     * 档位 → 客户端
     */
    private final Cache<String, StreamingChatModel> clients = CacheBuilder.newBuilder()
            .maximumSize(MAX_CLIENTS).expireAfterAccess(CLIENT_EXPIRE).build();

    /**
     * @param delegate      不改写 think 的客户端
     * @param clientFactory 按档位创建客户端，HTTP 客户端使用 {@link #buildHttpClientBuilder(String)}
     */
    public OllamaThinkStreamingChatModel(StreamingChatModel delegate, Function<String, StreamingChatModel> clientFactory) {
        super(delegate);
        this.clientFactory = clientFactory;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        if (!(request.parameters() instanceof OllamaThinkChatRequestParameters)) {
            delegate.chat(request, handler);
            return;
        }
        // 1. 取出档位，原生客户端只收原生参数
        OllamaThinkChatRequestParameters parameters = (OllamaThinkChatRequestParameters) request.parameters();
        ChatRequest apiRequest = ChatRequest.builder().messages(request.messages())
                .parameters(parameters.getDelegate()).build();
        if (parameters.getThinkLevel() == null) {
            delegate.chat(apiRequest, handler);
            return;
        }
        // 2. 按档位路由到各自的客户端
        clients.asMap().computeIfAbsent(parameters.getThinkLevel(), clientFactory).chat(apiRequest, handler);
    }

    /**
     * 创建把 think 改为档位的 HTTP 客户端 builder，交给原生客户端的 httpClientBuilder
     *
     * @param thinkLevel 档位：low / medium / high
     * @return HTTP 客户端 builder
     */
    public static HttpClientBuilder buildHttpClientBuilder(String thinkLevel) {
        return new RequestBodyRewritingHttpClientBuilder(body -> rewriteThink(body, thinkLevel));
    }

    /**
     * 把请求体顶层的 think 改为档位字符串；请求体不是 JSON 对象时原样返回
     */
    static String rewriteThink(String body, String thinkLevel) {
        JsonNode payload;
        try {
            payload = OBJECT_MAPPER.readTree(body);
        } catch (JsonProcessingException ex) {
            return body;
        }
        if (!(payload instanceof ObjectNode)) {
            return body;
        }
        ((ObjectNode) payload).put(THINK_FIELD, thinkLevel);
        try {
            return OBJECT_MAPPER.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Ollama 请求体的 JSON 序列化失败", ex);
        }
    }

}
