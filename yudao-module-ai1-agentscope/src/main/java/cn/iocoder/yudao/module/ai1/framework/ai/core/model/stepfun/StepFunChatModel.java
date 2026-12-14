package cn.iocoder.yudao.module.ai1.framework.ai.core.model.stepfun;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;

/**
 * 阶跃星辰的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * @author 芋道源码
 */
public class StepFunChatModel extends OpenAiCompatibleChatModel {

    /**
     * 默认地址
     */
    public static final String BASE_URL = "https://api.stepfun.com";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "step-3.7-flash";

    /**
     * @param apiKey API 密钥
     * @param url    供应商填写的地址，为空时使用默认地址
     */
    public StepFunChatModel(String apiKey, String url) {
        super(apiKey, StrUtil.blankToDefault(url, BASE_URL), null, null, MODEL_DEFAULT);
    }

}
