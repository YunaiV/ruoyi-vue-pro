package cn.iocoder.yudao.module.ai1.framework.ai.core.model;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import lombok.Value;
import lombok.experimental.Accessors;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * 按请求型号路由的模型包装：通义、Anthropic、Ollama 的 AgentScope 扩展只认构建客户端时的型号，请求级的
 * GenerateOptions#modelName 不生效，所以每个路由键各建一个客户端实例，同一路由键的请求共用
 *
 * 1. 客户端的能力（工具选择、结构化输出、上下文窗口等）取路由键为空（请求没有型号）时的客户端，与各扩展按类声明的能力一致
 * 2. 发送前按 optionsResolver 调整请求参数（Anthropic 默认 API 版本去掉采样参数），其余平台原样发送
 *
 * @author 芋道源码
 */
public class ModelRoutingChatModel extends DelegatingChatModel {

    /**
     * 每个模型包装最多缓存的客户端实例数：同一供应商的型号有限，超出时按最近最少使用淘汰
     */
    private static final int CACHE_SIZE = 64;

    private final Function<GenerateOptions, ClientKey> keyResolver;
    private final Function<ClientKey, Model> creator;
    private final UnaryOperator<GenerateOptions> optionsResolver;
    private final Cache<ClientKey, Model> models = CacheBuilder.newBuilder().maximumSize(CACHE_SIZE).build();

    /**
     * @param keyResolver     按请求参数解析路由键，请求参数可为空
     * @param creator         按路由键创建原生客户端
     * @param optionsResolver 发送前调整请求参数
     */
    public ModelRoutingChatModel(Function<GenerateOptions, ClientKey> keyResolver,
                                 Function<ClientKey, Model> creator, UnaryOperator<GenerateOptions> optionsResolver) {
        super(creator.apply(keyResolver.apply(null)));
        this.keyResolver = keyResolver;
        this.creator = creator;
        this.optionsResolver = optionsResolver;
        this.models.put(keyResolver.apply(null), delegate);
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        return getModel(keyResolver.apply(options)).stream(messages, tools, optionsResolver.apply(options));
    }

    /**
     * 获得路由键对应的客户端，没有时创建
     *
     * @param key 路由键
     * @return 客户端
     */
    private Model getModel(ClientKey key) {
        return models.asMap().computeIfAbsent(key, creator);
    }

    /**
     * 按型号路由的客户端缓存键
     *
     * @param modelName 型号
     * @param thinking  是否开启思考：只有通义区分，其余平台为 false
     */
    @Value
    @Accessors(fluent = true)
    public static class ClientKey {

        String modelName;
        boolean thinking;

    }

}
