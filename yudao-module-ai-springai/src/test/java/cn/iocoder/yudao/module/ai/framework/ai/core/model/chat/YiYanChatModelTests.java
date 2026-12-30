package cn.iocoder.yudao.module.ai.framework.ai.core.model.chat;

import cn.hutool.system.SystemUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan.YiYanChatModel;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelTestUtils.validateModelProvider;

/**
 * {@link YiYanChatModel} 的集成测试
 *
 * @author fansili
 */
public class YiYanChatModelTests {

    /**
     * 文心一言 API Key，从环境变量读取
     */
    private static final String API_KEY = SystemUtil.get("YIYAN_API_KEY",
            "sk-xxxx"); // 按需改成你的文心一言 API Key
    /**
     * 测试用的模型标识
     */
    private static final String MODEL = SystemUtil.get("YIYAN_MODEL",
            YiYanChatModel.MODEL_DEFAULT);

    private final YiYanChatModel chatModel = new YiYanChatModel(DeepSeekChatModel.builder()
            .deepSeekApi(DeepSeekApi.builder()
                    .baseUrl(YiYanChatModel.BASE_URL)
                    .apiKey(API_KEY)
                    .build())
            .options(DeepSeekChatOptions.builder()
                    .model(MODEL)
                    .build())
            .build());

    @Test
    @Disabled("需要可用的文心一言 API Key 并访问外网，手动执行")
    public void testCall() {
        validateModelProvider(API_KEY);
        // 准备参数
        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("1 + 1 = ？"));

        // 调用
        ChatResponse response = chatModel.call(new Prompt(messages));
        // 打印结果
        System.out.println(response);
        System.out.println(Objects.requireNonNull(response.getResult()).getOutput());
    }

    @Test
    @Disabled("需要可用的文心一言 API Key 并访问外网，手动执行")
    public void testStream() {
        validateModelProvider(API_KEY);
        // 准备参数
        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("1 + 1 = ？"));

        // 调用
        Flux<ChatResponse> flux = chatModel.stream(new Prompt(messages));
        // 打印结果
        flux.doOnNext(response -> {
//            System.out.println(response);
            System.out.println(Objects.requireNonNull(response.getResult()).getOutput());
        }).then().block();
    }

}
