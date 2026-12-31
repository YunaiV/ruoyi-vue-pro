package cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * MiniMax {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class MiniMaxChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://api.minimaxi.com/v1";

    public static final String MODEL_DEFAULT = "MiniMax-M3.1-Flash";

    public MiniMaxChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
