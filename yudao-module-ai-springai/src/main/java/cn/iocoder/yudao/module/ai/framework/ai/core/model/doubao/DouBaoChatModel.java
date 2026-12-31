package cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;

/**
 * 字节豆包 {@link ChatModel} 实现类
 *
 * @author fansili
 */
@Slf4j
public class DouBaoChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://ark.cn-beijing.volces.com/api";
    public static final String COMPLETE_PATH = "/v3/chat/completions";

    public static final String MODEL_DEFAULT = "doubao-seed-2-1-turbo-260628";

    public DouBaoChatModel(ChatModel openAiChatModel) {
        super(openAiChatModel);
    }

}
