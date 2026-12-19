package cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;

/**
 * 腾讯混元 {@link ChatModel} 实现类
 *
 * 基于 <a href="https://cloud.tencent.com/document/product/1823/132252">TokenHub OpenAI 兼容接口</a> 实现
 *
 * @author fansili
 */
@Slf4j
public class HunYuanChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://tokenhub.tencentmaas.com";
    public static final String COMPLETE_PATH = "/v1/chat/completions";

    public static final String MODEL_DEFAULT = "hy3-preview";

    public HunYuanChatModel(ChatModel openAiChatModel) {
        super(openAiChatModel);
    }

}
