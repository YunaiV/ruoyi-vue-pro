package cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;

/**
 * 硅基流动的对话模型：OpenAI 兼容协议，委托给 LangChain4j 的 OpenAiStreamingChatModel；工具调用的续调用回传思考内容（reasoning_content）
 *
 * 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * 默认地址、默认型号见 {@link SiliconFlowApiConstants}
 *
 * @author 芋道源码
 */
public class SiliconFlowStreamingChatModel extends OpenAiCompatibleStreamingChatModel {

    /**
     * @param apiKey API 密钥
     */
    public SiliconFlowStreamingChatModel(String apiKey) {
        super(buildVersionedBaseUrl(null, SiliconFlowApiConstants.DEFAULT_BASE_URL), apiKey, true,
                SiliconFlowApiConstants.MODEL_DEFAULT);
    }

}
