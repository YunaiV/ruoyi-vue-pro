package cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.DelegatingChatModel;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;

import java.util.Collections;
import java.util.Map;

/**
 * OpenAI 兼容协议的供应商模型基类：委托给 AgentScope 的 {@link OpenAIChatModel}
 *
 * 1. 各供应商子类只声明默认地址、接口路径、默认型号、消息格式化器，其余请求、流式、工具、思考的处理都由原生客户端完成
 * 2. 客户端上的型号是默认型号：每次请求的 GenerateOptions#modelName 优先；请求没有型号时（供应商连通测试）使用默认型号
 *
 * @author 芋道源码
 */
public abstract class OpenAiCompatibleChatModel extends DelegatingChatModel {

    /**
     * 不带版本号的接口路径：地址本身已经定位到接口的上一级（如 Gemini 的 /v1beta/openai、星火的 /x2）
     */
    public static final String CHAT_COMPLETIONS_PATH = "/chat/completions";

    /**
     * @param apiKey       API 密钥
     * @param baseUrl      地址；带版本路径（/v1、/v3、/v4 等）时 AgentScope 不再追加 /v1
     * @param endpointPath 接口路径，null 表示 AgentScope 默认的 /v1/chat/completions
     * @param formatter    消息格式化器，null 表示标准 OpenAI 格式
     * @param defaultModel 默认型号
     */
    protected OpenAiCompatibleChatModel(String apiKey, String baseUrl, String endpointPath,
                                        OpenAIChatFormatter formatter, String defaultModel) {
        super(buildChatModel(apiKey, baseUrl, endpointPath, formatter, defaultModel, Collections.emptyMap()));
    }

    /**
     * 创建 OpenAI 兼容协议的原生客户端，开启流式
     *
     * @param apiKey       API 密钥，为 null 时不发送 Authorization
     * @param baseUrl      地址；带版本路径（/v1、/v3、/v4 等）时 AgentScope 不再追加 /v1
     * @param endpointPath 接口路径，null 表示 AgentScope 默认的 /v1/chat/completions
     * @param formatter    消息格式化器，null 表示标准 OpenAI 格式
     * @param modelName    客户端上的型号：每次请求的型号优先
     * @param headers      请求 Header，可为空集合
     * @return 原生客户端
     */
    public static OpenAIChatModel buildChatModel(String apiKey, String baseUrl, String endpointPath,
                                                 OpenAIChatFormatter formatter, String modelName,
                                                 Map<String, String> headers) {
        OpenAIChatModel.Builder builder = OpenAIChatModel.builder().apiKey(apiKey).baseUrl(baseUrl)
                .modelName(modelName).stream(true);
        if (endpointPath != null) {
            builder.endpointPath(endpointPath);
        }
        if (formatter != null) {
            builder.formatter(formatter);
        }
        if (CollUtil.isNotEmpty(headers)) {
            builder.generateOptions(GenerateOptions.builder().additionalHeaders(headers).build());
        }
        return builder.build();
    }

}
