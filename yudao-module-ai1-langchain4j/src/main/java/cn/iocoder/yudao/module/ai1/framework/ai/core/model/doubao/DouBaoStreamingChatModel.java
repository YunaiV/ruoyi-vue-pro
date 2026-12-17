package cn.iocoder.yudao.module.ai1.framework.ai.core.model.doubao;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;

/**
 * 字节豆包（火山方舟）的对话模型：OpenAI 兼容协议，委托给 LangChain4j 的 OpenAiStreamingChatModel；工具调用的续调用回传思考内容（reasoning_content）
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * @author 芋道源码
 */
public class DouBaoStreamingChatModel extends OpenAiCompatibleStreamingChatModel {

    /**
     * 默认地址，请求路径为该地址 + /chat/completions
     */
    public static final String BASE_URL = "https://ark.cn-beijing.volces.com/api/v3";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "doubao-seed-2-1-turbo-260628";

    /**
     * @param apiKey API 密钥
     */
    public DouBaoStreamingChatModel(String apiKey) {
        super(BASE_URL, apiKey, true, MODEL_DEFAULT);
    }

}
