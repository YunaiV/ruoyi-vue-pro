package cn.iocoder.yudao.module.ai.framework.ai.core.embedding;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.azure.AzureOpenAiUtils;

import java.util.Map;

/**
 * 微软 Azure OpenAI 的向量模型：请求体、响应与 OpenAI 兼容协议一致，地址与鉴权按 Azure 的规则
 *
 * 1. v1 接口地址（路径以 /openai/v1 结尾）：POST {endpoint}/embeddings，请求体的 model 为部署名
 * 2. 根地址：POST {endpoint}/openai/deployments/{部署名}/embeddings?api-version=...
 *
 * 两种地址都用 api-key 请求 Header 鉴权，不发送 Authorization；供应商的自定义请求 Header 一并发出。
 * endpoint、部署名的校验与 api-key 的规则见 {@link AzureOpenAiUtils}
 *
 * @author 芋道源码
 */
public class AzureOpenAiEmbeddingModel extends OpenAiCompatibleEmbeddingModel {

    /**
     * 是否为 v1 接口地址：v1 不带 api-version
     */
    private final boolean v1;

    /**
     * @param apiKey     API KEY，为空时不发送 api-key，由供应商的 Header 鉴权
     * @param endpoint   Azure 的 endpoint：根地址，或以 /openai/v1 结尾的 v1 接口地址
     * @param headers    供应商的请求 Header，可为空
     * @param deployment 部署名
     */
    public AzureOpenAiEmbeddingModel(String apiKey, String endpoint, Map<String, String> headers, String deployment) {
        this(AzureOpenAiUtils.buildEndpoint(endpoint), AzureOpenAiUtils.buildDeploymentName(deployment),
                AzureOpenAiUtils.buildHeaders(apiKey, headers));
    }

    private AzureOpenAiEmbeddingModel(String endpoint, String deployment, Map<String, String> headers) {
        super(null, buildBaseUrl(endpoint, deployment), headers, deployment);
        this.v1 = AzureOpenAiUtils.isV1Endpoint(endpoint);
    }

    @Override
    protected String buildEndpoint() {
        String endpoint = super.buildEndpoint();
        return v1 ? endpoint : endpoint + "?api-version=" + AzureOpenAiUtils.EMBEDDING_API_VERSION;
    }

    /**
     * 获得接口地址，请求路径为该地址 + /embeddings
     *
     * 向量化请求的 HTTP 客户端原样发送地址，部署名在这里按路径段编码
     */
    private static String buildBaseUrl(String endpoint, String deployment) {
        if (AzureOpenAiUtils.isV1Endpoint(endpoint)) {
            return endpoint;
        }
        return AzureOpenAiUtils.buildRootUrl(endpoint) + AzureOpenAiUtils.DEPLOYMENTS_PATH
                + AzureOpenAiUtils.encodeDeploymentName(deployment);
    }

}
