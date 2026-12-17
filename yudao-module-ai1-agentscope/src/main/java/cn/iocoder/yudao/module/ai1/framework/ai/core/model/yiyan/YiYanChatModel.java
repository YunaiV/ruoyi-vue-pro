package cn.iocoder.yudao.module.ai1.framework.ai.core.model.yiyan;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;

/**
 * 百度文心一言（千帆）的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * @author 芋道源码
 */
public class YiYanChatModel extends OpenAiCompatibleChatModel {

    /**
     * 默认地址
     */
    public static final String BASE_URL = "https://qianfan.baidubce.com/v2";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "ernie-5.1";

    /**
     * @param apiKey API 密钥
     */
    public YiYanChatModel(String apiKey) {
        super(apiKey, BASE_URL, null, null, MODEL_DEFAULT);
    }

}
