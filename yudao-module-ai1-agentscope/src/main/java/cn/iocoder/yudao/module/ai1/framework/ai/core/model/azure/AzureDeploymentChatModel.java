package cn.iocoder.yudao.module.ai1.framework.ai.core.model.azure;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.DelegatingChatModel;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * Azure OpenAI 按部署名路由的模型包装：接口路径里的部署名取每次请求的型号
 *
 * 请求发到 /openai/deployments/{部署名}/chat/completions，api-version 查询参数与 api-key 请求 Header 由原生客户端携带
 *
 * @author 芋道源码
 */
public class AzureDeploymentChatModel extends DelegatingChatModel {

    private static final String DEPLOYMENTS_PATH = "/openai/deployments/";
    private static final String CHAT_COMPLETIONS_PATH = "/chat/completions";

    public AzureDeploymentChatModel(Model delegate) {
        super(delegate);
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        String deployment = options != null ? options.getModelName() : null;
        if (StrUtil.isBlank(deployment)) {
            return Flux.error(new IllegalArgumentException("Azure OpenAI 的部署名不能为空"));
        }
        GenerateOptions endpoint = GenerateOptions.builder()
                .endpointPath(DEPLOYMENTS_PATH + deployment + CHAT_COMPLETIONS_PATH).build();
        return delegate.stream(messages, tools, GenerateOptions.mergeOptions(endpoint, options));
    }

}
