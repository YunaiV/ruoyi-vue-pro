package cn.iocoder.yudao.module.ai1.framework.ai.core.model.moonshot;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;
import io.agentscope.extensions.model.openai.compat.kimi.KimiFormatter;

/**
 * 月之暗面 Kimi 的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * 消息使用 AgentScope 的 {@link KimiFormatter} 格式化
 *
 * @author 芋道源码
 */
public class MoonshotChatModel extends OpenAiCompatibleChatModel {

    /**
     * 默认地址
     */
    public static final String BASE_URL = "https://api.moonshot.cn";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "kimi-k3.1-pro";

    /**
     * @param apiKey API 密钥
     * @param url    供应商填写的地址，为空时使用默认地址
     */
    public MoonshotChatModel(String apiKey, String url) {
        super(apiKey, StrUtil.blankToDefault(url, BASE_URL), null, new KimiFormatter(), MODEL_DEFAULT);
    }

}
