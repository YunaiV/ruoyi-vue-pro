package cn.iocoder.yudao.module.ai.framework.ai.core.model.baichuan;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * 百川 {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class BaiChuanChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://api.baichuan-ai.com";

    public static final String COMPLETE_PATH = "/v1/chat/completions";

    public static final String MODEL_DEFAULT = "Baichuan-M3";

    public BaiChuanChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
