package cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;

/**
 * 硅基流动的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * 默认地址、默认型号见 {@link SiliconFlowApiConstants}
 *
 * @author 芋道源码
 */
public class SiliconFlowChatModel extends OpenAiCompatibleChatModel {

    /**
     * @param apiKey API 密钥
     */
    public SiliconFlowChatModel(String apiKey) {
        super(apiKey, SiliconFlowApiConstants.DEFAULT_BASE_URL, null, null, SiliconFlowApiConstants.MODEL_DEFAULT);
    }

}
