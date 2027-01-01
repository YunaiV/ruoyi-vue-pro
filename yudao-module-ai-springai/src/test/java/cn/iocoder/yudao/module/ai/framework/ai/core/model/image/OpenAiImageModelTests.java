package cn.iocoder.yudao.module.ai.framework.ai.core.model.image;

import cn.hutool.system.SystemUtil;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.ai.image.ImageOptions;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.ai.openai.OpenAiImageModel;
import org.springframework.ai.openai.OpenAiImageOptions;

import static cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelTestUtils.validateModelProvider;

/**
 * {@link OpenAiImageModel} 集成测试类
 *
 * @author fansili
 */
public class OpenAiImageModelTests {

    /**
     * OpenAI API Key，从环境变量读取
     */
    private static final String API_KEY = SystemUtil.get("OPENAI_API_KEY", "sk-xxxx");

    private final OpenAiImageModel imageModel = new OpenAiImageModel(OpenAiImageOptions.builder()
            .baseUrl("https://api.holdai.top/v1") // apiKey
            .apiKey(API_KEY)
            .build());

    @Test
    @Disabled("需要可用的 OpenAI 中转地址与密钥，会真实生成图片，手动执行")
    public void testCall() {
        validateModelProvider(API_KEY);
        // 准备参数
        ImageOptions options = OpenAiImageOptions.builder()
                .model("gpt-image-1")
                .height(256).width(256)
                .build();
        ImagePrompt prompt = new ImagePrompt("中国长城!", options);

        // 调用
        ImageResponse response = imageModel.call(prompt);
        // 打印结果
        System.out.println(response);
    }

}
