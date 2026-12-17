package cn.iocoder.yudao.module.ai1.framework.ai.core.model.minimax;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel;
import io.agentscope.extensions.model.openai.compat.minimax.MiniMaxFormatter;

/**
 * MiniMax 的对话模型：OpenAI 兼容协议，委托给 AgentScope 的 OpenAIChatModel
 *
 * 消息使用 AgentScope 的 {@link MiniMaxFormatter} 格式化
 *
 * @author 芋道源码
 */
public class MiniMaxChatModel extends OpenAiCompatibleChatModel {

    /**
     * 默认地址
     */
    public static final String BASE_URL = "https://api.minimaxi.com/v1";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "MiniMax-M3.1-Flash";

    /**
     * @param apiKey API 密钥
     * @param url    供应商填写的地址，为空时使用默认地址
     */
    public MiniMaxChatModel(String apiKey, String url) {
        super(apiKey, StrUtil.blankToDefault(url, BASE_URL), null, new MiniMaxFormatter(), MODEL_DEFAULT);
    }

}
