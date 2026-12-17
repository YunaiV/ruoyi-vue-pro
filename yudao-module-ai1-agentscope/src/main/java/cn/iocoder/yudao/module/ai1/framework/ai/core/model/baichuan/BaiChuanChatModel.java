package cn.iocoder.yudao.module.ai1.framework.ai.core.model.baichuan;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;

/**
 * 百川智能的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * @author 芋道源码
 */
public class BaiChuanChatModel extends OpenAiCompatibleChatModel {

    /**
     * 默认地址
     */
    public static final String BASE_URL = "https://api.baichuan-ai.com";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "Baichuan-M3";

    /**
     * @param apiKey API 密钥
     */
    public BaiChuanChatModel(String apiKey) {
        super(apiKey, BASE_URL, null, null, MODEL_DEFAULT);
    }

}
