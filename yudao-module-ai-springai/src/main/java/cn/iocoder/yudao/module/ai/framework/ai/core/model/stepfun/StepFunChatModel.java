package cn.iocoder.yudao.module.ai.framework.ai.core.model.stepfun;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.AbstractAiDelegateChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;

/**
 * 阶跃星辰 {@link ChatModel} 实现类
 *
 * @author 芋道源码
 */
@Slf4j
public class StepFunChatModel extends AbstractAiDelegateChatModel {

    public static final String BASE_URL = "https://api.stepfun.com";

    public static final String COMPLETE_PATH = "/v1/chat/completions";

    public static final String MODEL_DEFAULT = "step-3.7-flash";

    public StepFunChatModel(DeepSeekChatModel deepSeekChatModel) {
        super(deepSeekChatModel);
    }

}
