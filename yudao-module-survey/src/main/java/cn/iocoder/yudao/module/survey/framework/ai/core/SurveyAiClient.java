package cn.iocoder.yudao.module.survey.framework.ai.core;

import cn.hutool.core.lang.Assert;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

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
        // 密钥为空时 SDK 会读取服务器环境变量，可能误用平台自己的密钥
        Assert.notBlank(ai.getApiKey(), "AI 密钥不能为空");
        Assert.notBlank(ai.getBaseUrl(), "AI 接口地址不能为空");
        ChatModel chatModel = OpenAiChatModel.builder().options(OpenAiChatOptions.builder()
                .baseUrl(ai.getBaseUrl()).apiKey(ai.getApiKey()).model(ai.getModel())
                .temperature(TEMPERATURE).timeout(timeout).maxRetries(0).build()).build();
        return chatModel.call(new Prompt(Arrays.asList(new SystemMessage(systemPrompt), new UserMessage(userPrompt))))
                .getResult().getOutput().getText();
    }

}
