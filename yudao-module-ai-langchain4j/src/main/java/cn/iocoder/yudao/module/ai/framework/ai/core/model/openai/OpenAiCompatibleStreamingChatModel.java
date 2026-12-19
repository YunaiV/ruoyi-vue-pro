package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.RequestBodyRewritingHttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * OpenAI 兼容协议的供应商模型基类：委托给 LangChain4j 的 {@link OpenAiStreamingChatModel}
 *
 * 1. 各供应商子类只声明默认地址、默认型号、是否回传思考内容，其余请求、流式、工具、思考的处理都由原生客户端完成
 * 2. 客户端的默认请求参数带默认型号：每次请求参数里的型号优先；请求没有型号时（供应商连通测试）使用默认型号
 *
 * @author 芋道源码
 */
public abstract class OpenAiCompatibleStreamingChatModel extends DelegatingStreamingChatModel {

    /**
     * 模型请求的超时时间：流式响应两次数据之间的最长等待
     */
    public static final Duration CHAT_TIMEOUT = Duration.ofMinutes(3);

    /**
     * @param baseUrl      接口地址，请求路径为 baseUrl + /chat/completions
     * @param apiKey       API 密钥
     * @param sendThinking 工具调用的续调用是否回传思考内容（reasoning_content）
     * @param defaultModel 默认型号
     */
    protected OpenAiCompatibleStreamingChatModel(String baseUrl, String apiKey, boolean sendThinking, String defaultModel) {
        super(buildChatModel(baseUrl, apiKey, Collections.emptyMap(), sendThinking, defaultModel));
    }

    /**
     * 创建 OpenAI 兼容协议的原生客户端
     *
     * @param baseUrl      接口地址，请求路径为 baseUrl + /chat/completions
     * @param apiKey       API 密钥，为空时不发送 Authorization
     * @param headers      供应商的请求 Header，可为空 Map
     * @param sendThinking 工具调用的续调用是否回传思考内容（reasoning_content）：DeepSeek 等平台开启思考时要求回传
     * @param modelName    默认型号，可为空；每次请求参数里的型号优先
     * @return 原生客户端
     */
    public static OpenAiStreamingChatModel buildChatModel(String baseUrl, String apiKey, Map<String, String> headers,
                                                          boolean sendThinking, String modelName) {
        return buildChatModel(baseUrl, apiKey, headers, Collections.emptyMap(), sendThinking, modelName);
    }

    /**
     * 创建 OpenAI 兼容协议的原生客户端，每个请求带固定的查询参数（如 Azure OpenAI 部署路径的 api-version）
     *
     * @param baseUrl      接口地址，请求路径为 baseUrl + /chat/completions
     * @param apiKey       API 密钥，为空时不发送 Authorization
     * @param headers      供应商的请求 Header，可为空 Map
     * @param queryParams  固定的查询参数，可为空 Map
     * @param sendThinking 工具调用的续调用是否回传思考内容（reasoning_content）
     * @param modelName    默认型号，可为空；每次请求参数里的型号优先
     * @return 原生客户端
     */
    public static OpenAiStreamingChatModel buildChatModel(String baseUrl, String apiKey, Map<String, String> headers,
                                                          Map<String, String> queryParams, boolean sendThinking,
                                                          String modelName) {
        return buildChatModel(baseUrl, apiKey, headers, queryParams, sendThinking, modelName, null);
    }

    /**
     * 创建 OpenAI 兼容协议的原生客户端，流式请求的监听器经 listenerDecorator 装饰（如通义的流内错误帧）
     *
     * @param listenerDecorator 流式请求的监听器装饰，为空时不装饰；其余参数同 {@link #buildChatModel(String, String, Map, Map, boolean, String)}
     * @return 原生客户端
     */
    public static OpenAiStreamingChatModel buildChatModel(String baseUrl, String apiKey, Map<String, String> headers,
                                                          Map<String, String> queryParams, boolean sendThinking,
                                                          String modelName, UnaryOperator<ServerSentEventListener> listenerDecorator) {
        OpenAiStreamingChatModel.OpenAiStreamingChatModelBuilder builder = OpenAiStreamingChatModel.builder()
                .baseUrl(baseUrl).timeout(CHAT_TIMEOUT)
                // 解析响应里的思考内容（reasoning_content），通过 onPartialThinking 回调
                .returnThinking(true).sendThinking(sendThinking);
        if (StrUtil.isNotBlank(apiKey)) {
            builder.apiKey(apiKey);
        }
        if (StrUtil.isNotBlank(modelName)) {
            builder.modelName(modelName);
        }
        if (CollUtil.isNotEmpty(headers)) {
            builder.customHeaders(headers);
        }
        if (CollUtil.isNotEmpty(queryParams)) {
            builder.customQueryParams(queryParams);
        }
        if (listenerDecorator != null) {
            builder.httpClientBuilder(new RequestBodyRewritingHttpClientBuilder(HttpClientBuilderLoader.loadHttpClientBuilder(),
                    UnaryOperator.identity(), listenerDecorator));
        }
        return builder.build();
    }

    /**
     * 获得带 /v1 的接口地址
     *
     * API 秘钥配置的 url 不含 /v1（原请求路径为 url + /v1/chat/completions），LangChain4j 为 baseUrl + /chat/completions，
     * 所以补上 /v1，保持已配置的 url 可用；已以 /v1 结尾的 url 不重复补
     *
     * @param url        API 秘钥配置的 url，为空时使用默认地址
     * @param defaultUrl 默认地址，不含 /v1
     * @return 接口地址
     */
    public static String buildVersionedBaseUrl(String url, String defaultUrl) {
        String baseUrl = StrUtil.removeSuffix(StrUtil.blankToDefault(url, defaultUrl), "/");
        return StrUtil.endWith(baseUrl, "/v1") ? baseUrl : baseUrl + "/v1";
    }

}
