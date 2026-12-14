package cn.iocoder.yudao.module.ai1.framework.ai.core.model.baichuan;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;

/**
 * 百川智能的对话模型：OpenAI 兼容协议，委托给 LangChain4j 的 OpenAiStreamingChatModel；工具调用的续调用回传思考内容（reasoning_content）
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * @author 芋道源码
 */
public class BaiChuanStreamingChatModel extends OpenAiCompatibleStreamingChatModel {

    /**
     * 默认地址，请求路径为该地址 + /chat/completions
     */
    public static final String BASE_URL = "https://api.baichuan-ai.com/v1";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "Baichuan-M3";

    /**
     * @param apiKey API 密钥
     */
    public BaiChuanStreamingChatModel(String apiKey) {
        super(BASE_URL, apiKey, true, MODEL_DEFAULT);
    }

}
