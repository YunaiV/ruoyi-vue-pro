package cn.iocoder.yudao.module.ai.framework.ai.core.model.chat;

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

/**
 * 微软 Azure OpenAI 集成测试：基于 {@link OpenAiChatModel} 的 Azure 模式
 *
 * @author 芋道源码
 */
public class AzureOpenAIChatModelTests {

    // TODO @芋艿：晚点在调整
    /**
     * Azure 的模型部署名
     */
    private static final String DEPLOYMENT_NAME = "gpt-4o";

    private final OpenAiChatModel chatModel = OpenAiChatModel.builder()
            .options(OpenAiChatOptions.builder()
                    .baseUrl("https://eastusprejade.openai.azure.com")
                    .apiKey("xxx")
                    .azure(true)
                    .deploymentName(DEPLOYMENT_NAME)
                    .model(DEPLOYMENT_NAME)
                    .build())
            .build();

    @Test
    @Disabled("需要可用的 Azure OpenAI 资源地址、密钥与模型部署，手动执行")
    public void testCall() {
        // 准备参数
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage("你是一个优质的文言文作者，用文言文描述着各城市的人文风景。"));
        messages.add(new UserMessage("1 + 1 = ？"));

        // 调用
        ChatResponse response = chatModel.call(new Prompt(messages));
        // 打印结果
        System.out.println(response);
        System.out.println(response.getResult().getOutput());
    }

    @Test
    @Disabled("需要可用的 Azure OpenAI 资源地址、密钥与模型部署，手动执行")
    public void testStream() {
        // 准备参数
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage("你是一个优质的文言文作者，用文言文描述着各城市的人文风景。"));
        messages.add(new UserMessage("1 + 1 = ？"));

        // 调用
        Flux<ChatResponse> flux = chatModel.stream(new Prompt(messages));
        // 打印结果
        flux.doOnNext(response -> {
//            System.out.println(response);
            System.out.println(response.getResult().getOutput());
        }).then().block();
    }

}
