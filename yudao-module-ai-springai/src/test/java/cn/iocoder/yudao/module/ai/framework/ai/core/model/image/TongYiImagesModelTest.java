package cn.iocoder.yudao.module.ai.framework.ai.core.model.image;

import cn.hutool.system.SystemUtil;
import com.alibaba.cloud.ai.dashscope.api.DashScopeImageApi;
import com.alibaba.cloud.ai.dashscope.image.DashScopeImageModel;
import com.alibaba.cloud.ai.dashscope.image.DashScopeImageOptions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.ai.image.ImageOptions;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;

/**
 * {@link DashScopeImageModel} 集成测试类
 *
 * @author fansili
 */
public class TongYiImagesModelTest {

    private final DashScopeImageModel imageModel = DashScopeImageModel.builder()
            .dashScopeApi(DashScopeImageApi.builder()
                    .apiKey(SystemUtil.get("DASHSCOPE_API_KEY", "sk-xxxx")) // 从环境变量 DASHSCOPE_API_KEY 读取，https://bailian.console.aliyun.com/cn-beijing/?tab=model#/api-key 获取密钥
                    .build())
            .build();

    // TODO @芋艿：
    @Test
    @Disabled("需要可用的 DashScope API 密钥并访问外网，会真实生成图片，手动执行")
    public void testCall() {
        // 准备参数
        ImageOptions options = DashScopeImageOptions.builder()
                .model("wan2.7-image")
//                .withSize("2k")
                .height(768).width(768)
                .n(1)
                .build();
        ImagePrompt prompt = new ImagePrompt("中国长城!", options);

        // 方法调用
        ImageResponse response = imageModel.call(prompt);
        // 打印结果
        System.out.println(response);
    }

}
