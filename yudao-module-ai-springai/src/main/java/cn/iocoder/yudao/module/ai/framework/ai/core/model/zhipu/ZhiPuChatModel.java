package cn.iocoder.yudao.module.ai.framework.ai.core.model.zhipu;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * 智谱 {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class ZhiPuChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://open.bigmodel.cn/api/paas/v4";

    public static final String MODEL_DEFAULT = "glm-5.3-flash";

    public ZhiPuChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
