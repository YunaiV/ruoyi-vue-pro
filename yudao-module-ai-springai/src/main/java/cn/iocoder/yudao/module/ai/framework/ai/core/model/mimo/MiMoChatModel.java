package cn.iocoder.yudao.module.ai.framework.ai.core.model.mimo;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * 小米 MiMo {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class MiMoChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://api.xiaomimimo.com";

    public static final String COMPLETE_PATH = "/v1/chat/completions";

    public static final String MODEL_DEFAULT = "mimo-v2.6-flash";

    public MiMoChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
