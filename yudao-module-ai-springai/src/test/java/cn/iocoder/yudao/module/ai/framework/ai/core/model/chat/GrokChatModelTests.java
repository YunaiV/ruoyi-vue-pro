package cn.iocoder.yudao.module.ai.framework.ai.core.model.chat;

import cn.hutool.system.SystemUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokChatModel;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelTestUtils.validateModelProvider;

/**
 * {@link GrokChatModel} 集成测试
 *
 * @author 芋道源码
 */
public class GrokChatModelTests {

    /**
     * Grok API Key，从环境变量读取
     */
    private static final String API_KEY = SystemUtil.get("GROK_API_KEY",
            "sk-xxxx");
    /**
     * 测试用的模型标识
     */
    private static final String MODEL = SystemUtil.get("GROK_MODEL",
            GrokChatModel.MODEL_DEFAULT);

    private final GrokChatModel chatModel = new GrokChatModel(OpenAiChatModel.builder()
            .options(OpenAiChatOptions.builder()
                    .baseUrl(GrokChatModel.BASE_URL + "/v1")
                    .apiKey(API_KEY)
                    .model(MODEL)
                    .temperature(0.7)
                    .build())
            .build());

    @Test
    @Disabled("需要可用的 Grok API 密钥并访问外网，手动执行")
    public void testCall() {
        validateModelProvider(API_KEY);
        // 准备参数
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage("你是一个优质的文言文作者，用文言文描述着各城市的人文风景。"));
        messages.add(new UserMessage("1 + 1 = ？"));

        // 调用
        ChatResponse response = chatModel.call(new Prompt(messages));
        // 打印结果
        System.out.println(response);
        System.out.println(Objects.requireNonNull(response.getResult()).getOutput());
    }

    @Test
    @Disabled("需要可用的 Grok API 密钥并访问外网，手动执行")
    public void testStream() {
        validateModelProvider(API_KEY);
        // 准备参数
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage("你是一个优质的文言文作者，用文言文描述着各城市的人文风景。"));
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
