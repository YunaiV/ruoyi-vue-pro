package cn.iocoder.yudao.module.ai1.framework.ai.core.model.doubao;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;

/**
 * 字节豆包（火山方舟）的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址；地址带 /v3，AgentScope 不再追加 /v1
 *
 * @author 芋道源码
 */
public class DouBaoChatModel extends OpenAiCompatibleChatModel {

    /**
     * 默认地址
     */
    public static final String BASE_URL = "https://ark.cn-beijing.volces.com/api/v3";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "doubao-seed-2-1-turbo-260628";

    /**
     * @param apiKey API 密钥
     */
    public DouBaoChatModel(String apiKey) {
        super(apiKey, BASE_URL, null, null, MODEL_DEFAULT);
    }

}
