package cn.iocoder.yudao.module.ai1.framework.ai.core.model.hunyuan;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;

/**
 * 腾讯混元的对话模型：OpenAI 兼容协议，委托给 LangChain4j 的 OpenAiStreamingChatModel；工具调用的续调用回传思考内容（reasoning_content）
 *
 * @author 芋道源码
 */
public class HunYuanStreamingChatModel extends OpenAiCompatibleStreamingChatModel {

    /**
     * 默认地址，不含 /v1：请求时补上 /v1
     */
    public static final String BASE_URL = "https://tokenhub.tencentmaas.com";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "hy3-preview";

    /**
     * @param apiKey API 密钥
     * @param url    供应商填写的地址，为空时使用默认地址
     */
    public HunYuanStreamingChatModel(String apiKey, String url) {
        super(buildVersionedBaseUrl(url, BASE_URL), apiKey, true, MODEL_DEFAULT);
    }

}
