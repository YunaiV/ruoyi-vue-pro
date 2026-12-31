package cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;

/**
 * 硅基流动 {@link ChatModel} 实现类
 *
 * 1. API 文档：<a href="https://docs.siliconflow.cn/cn/api-reference/chat-completions/chat-completions">API 文档</a>
 *
 * @author fansili
 */
@Slf4j
public class SiliconFlowChatModel extends AbstractAiDelegateChatModel {

    /**
     * 对话接口路径：地址为 {@link SiliconFlowApiConstants#DEFAULT_BASE_URL}，不带 /v1
     */
    public static final String COMPLETE_PATH = "/v1/chat/completions";

    public SiliconFlowChatModel(ChatModel openAiChatModel) {
        super(openAiChatModel);
    }

}
