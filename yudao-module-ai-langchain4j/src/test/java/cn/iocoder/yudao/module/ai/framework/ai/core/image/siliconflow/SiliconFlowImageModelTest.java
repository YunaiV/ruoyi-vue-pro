package cn.iocoder.yudao.module.ai.framework.ai.core.image.siliconflow;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageOptions;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.ImageStubServer;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.image.Image;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SiliconFlowImageModel} 的单元测试类：请求地址、请求体与返回解析
 *
 * 使用本地桩服务 {@link ImageStubServer}，不会请求真实的硅基流动接口
 *
 * @author 芋道源码
 */
public class SiliconFlowImageModelTest {

    /**
     * 参考图，data URL 格式
     */
    private static final String REFERENCE_IMAGE = "data:image/png;base64,aGVsbG8=";

    @Test
    public void testGenerate_widthHeightAndReferenceImage() throws IOException {
        try (ImageStubServer server = new ImageStubServer()) {
            // mock 方法
            server.respond(200, "{\"created\":1,\"data\":[{\"url\":\"https://example.com/1.png\"}]}");
            // 准备参数
            SiliconFlowImageModel imageModel = new SiliconFlowImageModel("sk-test", server.getBaseUrl(),
                    AiImageOptions.builder().model("Qwen/Qwen-Image").width(1664).height(928)
                            .negativePrompt("文字").image(REFERENCE_IMAGE).build());

            // 调用
            Image image = imageModel.generate("年度报告封面").content();
            // 断言：请求体带上宽高对应的 image_size、反向提示词与参考图
            ImageStubServer.StubRequest request = server.getRequests().get(0);
            assertEquals("POST", request.getMethod());
            assertEquals("/v1/images/generations", request.getPath());
            assertEquals("Bearer sk-test", request.getAuthorization());
            JsonNode body = JsonUtils.parseTree(request.getBody());
            assertEquals("年度报告封面", body.path("prompt").asText());
            assertEquals("Qwen/Qwen-Image", body.path("model").asText());
            assertEquals("1664x928", body.path("image_size").asText());
            assertEquals(1, body.path("batch_size").asInt());
            assertEquals("文字", body.path("negative_prompt").asText());
            assertEquals(REFERENCE_IMAGE, body.path("image").asText());
            // 断言：解析第一张图片
            assertEquals("https://example.com/1.png", image.url().toString());
            assertNull(image.base64Data());
        }
    }

    @Test
    public void testBuildEndpoint_withoutVersion() {
        // 调用
        String endpoint = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn/",
                AiImageOptions.builder().build()).buildEndpoint();
        // 断言
        assertEquals("https://api.siliconflow.cn/v1/images/generations", endpoint);
    }

    @Test
    public void testBuildEndpoint_withVersion() {
        // 调用：按 OpenAI 兼容习惯填写的地址已带 /v1
        String endpoint = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn/v1/",
                AiImageOptions.builder().build()).buildEndpoint();
        // 断言：不重复拼接 /v1
        assertEquals("https://api.siliconflow.cn/v1/images/generations", endpoint);
    }

    @Test
    public void testBuildBody_optionalParamsOmitted() {
        // 准备参数：未传随机种子、步数、引导系数
        SiliconFlowImageModel imageModel = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn",
                AiImageOptions.builder().model("black-forest-labs/FLUX.1-schnell").build());

        // 调用
        Map<String, Object> body = imageModel.buildBody("一只猫");
        // 断言：未传的可选参数不发送，由平台按模型取默认值
        assertEquals("black-forest-labs/FLUX.1-schnell", body.get("model"));
        assertEquals("一只猫", body.get("prompt"));
        assertFalse(body.containsKey("image_size"));
        assertFalse(body.containsKey("seed"));
        assertFalse(body.containsKey("num_inference_steps"));
        assertFalse(body.containsKey("guidance_scale"));
    }

    @Test
    public void testBuildBody_optionalParamsExplicit() {
        // 准备参数：显式传递随机种子、步数、引导系数
        SiliconFlowImageModel imageModel = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn",
                AiImageOptions.builder().model("Kwai-Kolors/Kolors").seed(42L).steps(20).cfgScale(7.5F).build());

        // 调用
        Map<String, Object> body = imageModel.buildBody("一只猫");
        // 断言：显式配置原样发送
        assertEquals(42L, body.get("seed"));
        assertEquals(20, body.get("num_inference_steps"));
        assertEquals(7.5F, body.get("guidance_scale"));
    }

}
