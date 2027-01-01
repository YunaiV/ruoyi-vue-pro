package cn.iocoder.yudao.module.ai.framework.ai.core.model.azure;

import cn.hutool.core.util.StrUtil;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;

import java.time.Duration;
import java.util.function.Function;

/**
 * Azure OpenAI 按部署名路由的 {@link StreamingChatModel}：根地址的请求发到 /openai/deployments/{部署名}/chat/completions
 *
 * 1. 部署名取每次请求的型号，接口路径里的部署名只能在构建客户端时指定，所以每个部署名一个原生客户端
 * 2. 原生客户端由 {@link #clientFactory} 创建（带 api-version 查询参数、api-key 请求 Header），放入有上限、按访问过期的缓存，
 *    避免部署名越来越多时客户端无限增长；同一部署名的请求复用同一个客户端
 * 3. 本实例由 AiModelFactoryImpl 按供应商（密钥、地址、Header）缓存，不同供应商的部署互不共用
 *
 * @author 芋道源码
 */
public class AzureDeploymentStreamingChatModel implements StreamingChatModel {

    /**
     * 每个供应商缓存的部署客户端上限
     */
    private static final int MAX_DEPLOYMENT_CLIENTS = 32;
    /**
     * 部署客户端多久未使用后过期
     */
    private static final Duration DEPLOYMENT_CLIENT_EXPIRE = Duration.ofMinutes(30);

    /**
     * 按部署名创建原生客户端：入参是去掉首尾空白的部署名
     */
    private final Function<String, StreamingChatModel> clientFactory;
    /**
     * 部署名 → 原生客户端
     */
    private final Cache<String, StreamingChatModel> clients = CacheBuilder.newBuilder()
            .maximumSize(MAX_DEPLOYMENT_CLIENTS).expireAfterAccess(DEPLOYMENT_CLIENT_EXPIRE).build();

    public AzureDeploymentStreamingChatModel(Function<String, StreamingChatModel> clientFactory) {
        this.clientFactory = clientFactory;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        // 部署名必须由请求指定：Azure 没有可用的默认部署，不假造
        String deployment = StrUtil.trim(request.parameters().modelName());
        if (StrUtil.isEmpty(deployment)) {
            throw new IllegalArgumentException("Azure OpenAI 的部署名不能为空");
        }
        clients.asMap().computeIfAbsent(deployment, clientFactory).chat(request, handler);
    }

    @Override
    public ChatRequestParameters defaultRequestParameters() {
        // 与 v1 接口地址的客户端一致：没有默认型号
        return OpenAiChatRequestParameters.builder().build();
    }

    @Override
    public ModelProvider provider() {
        return ModelProvider.OPEN_AI;
    }

}
