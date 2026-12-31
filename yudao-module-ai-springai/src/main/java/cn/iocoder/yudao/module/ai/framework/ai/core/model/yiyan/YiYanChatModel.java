package cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * 文心一言 {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class YiYanChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://qianfan.baidubce.com/v2";

    public static final String MODEL_DEFAULT = "ernie-5.1";

    public YiYanChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
