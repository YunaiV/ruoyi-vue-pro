package cn.iocoder.yudao.module.survey.framework.ai.core;

import cn.hutool.core.lang.Assert;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Arrays;

// TODO @yunai：非 ai 模块下，ChatModel 到底怎么维护好？！待定！
/**
 * 大模型客户端
 *
 * 地址与密钥取自 {@link SurveyProperties.Ai}，不依赖 AI 模块的 ChatModel Bean，因此按次构建
 *
 * @author 芋道源码
 */
@Component
public class SurveyAiClient {

    /**
     * 采样温度；取较低值，使生成的题目格式更稳定
     */
    private static final double TEMPERATURE = 0.3;

    /**
     * 发起一次对话
     *
     * @param ai AI 配置
     * @param systemPrompt 系统提示词
     * @param userPrompt 用户提示词
     * @param timeout 超时时间
     * @return 模型返回的文本
     */
    public String call(SurveyProperties.Ai ai, String systemPrompt, String userPrompt, Duration timeout) {
        return buildChatModel(ai, timeout).call(buildPrompt(systemPrompt, userPrompt))
                .getResult().getOutput().getText();
    }

    /**
     * 发起一次流式对话；取消订阅后，下一段内容到达时断开与模型的连接
     *
     * @param ai AI 配置
     * @param systemPrompt 系统提示词
     * @param userPrompt 用户提示词
     * @param timeout 整次对话的超时时间
     * @return 模型逐段返回的消息，每段只包含新增的正文与思考内容
     */
    public Flux<AssistantMessage> stream(SurveyProperties.Ai ai, String systemPrompt, String userPrompt, Duration timeout) {
        Flux<AssistantMessage> messages = buildChatModel(ai, timeout).stream(buildPrompt(systemPrompt, userPrompt))
                .mapNotNull(ChatResponse::getResult) // 末尾的用量统计没有消息，需要跳过
                .map(Generation::getOutput);
        // 取消不能直接传给 SDK：由其它线程关闭 HTTP/1.1 连接时，会与读取线程冲突而关闭失败，模型仍会继续生成。
        // 因此取消后，由读取线程在下一段内容到达时关闭
        return Flux.create(sink -> messages.takeWhile(message -> !sink.isCancelled())
                .subscribe(sink::next, sink::error, sink::complete));
    }

    /**
     * 按配置构建模型
     */
    private static ChatModel buildChatModel(SurveyProperties.Ai ai, Duration timeout) {
        // 密钥为空时 SDK 会读取服务器环境变量，可能误用平台自己的密钥
        Assert.notBlank(ai.getApiKey(), "AI 密钥不能为空");
        Assert.notBlank(ai.getBaseUrl(), "AI 接口地址不能为空");
        return OpenAiChatModel.builder().options(OpenAiChatOptions.builder()
                .baseUrl(ai.getBaseUrl()).apiKey(ai.getApiKey()).model(ai.getModel())
                .temperature(TEMPERATURE).timeout(timeout).maxRetries(0).build()).build();
    }

    /**
     * 构建对话内容
     */
    private static Prompt buildPrompt(String systemPrompt, String userPrompt) {
        return new Prompt(Arrays.asList(new SystemMessage(systemPrompt), new UserMessage(userPrompt)));
    }

}
