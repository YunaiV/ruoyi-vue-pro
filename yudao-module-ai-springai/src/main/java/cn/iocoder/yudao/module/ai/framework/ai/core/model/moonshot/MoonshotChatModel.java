package cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * 月之暗面 {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class MoonshotChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://api.moonshot.cn";

    public static final String COMPLETE_PATH = "/v1/chat/completions";

    public static final String MODEL_DEFAULT = "kimi-k3.1-pro";

    public MoonshotChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
