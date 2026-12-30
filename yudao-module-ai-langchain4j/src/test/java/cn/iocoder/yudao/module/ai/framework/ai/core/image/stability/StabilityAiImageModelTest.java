package cn.iocoder.yudao.module.ai.framework.ai.core.image.stability;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageOptions;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.ImageStubServer;
import cn.iocoder.yudao.module.ai.util.AiImageUtils;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.image.Image;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link StabilityAiImageModel} 的单元测试类：请求地址、请求体的默认值、返回解析与失败处理
 *
 * 使用本地桩服务 {@link ImageStubServer}，不会请求真实的 Stability AI 接口
 *
 * @author 芋道源码
 */
public class StabilityAiImageModelTest {

    /**
     * 出图成功的响应
     */
    private static final String RESPONSE_OK = "{\"artifacts\":[{\"base64\":\"aGVsbG8=\",\"seed\":1,\"finishReason\":\"SUCCESS\"}]}";

    private ImageStubServer server;

    @BeforeEach
    public void setUp() throws IOException {
        server = new ImageStubServer();
    }

    @AfterEach
    public void tearDown() {
        server.close();
    }

    @Test
    public void testGenerate_defaultOptions() {
        // 准备参数：未传高级参数；反向提示词与 Spring AI 制品一致，不提交
        StabilityAiImageModel imageModel = new StabilityAiImageModel("sk-stability", server.getBaseUrl() + "/v1/",
                AiImageOptions.builder().model("stable-diffusion-xl-1024-v1-0").negativePrompt("模糊")
                        .width(1024).height(1024).build());
        // mock 方法
        server.respond(200, RESPONSE_OK);

        // 调用
        Image image = imageModel.generate("一只猫").content();
        // 断言：模型拼接在请求路径中，以 JSON 返回
        ImageStubServer.StubRequest stubRequest = server.getRequests().get(0);
        assertEquals("POST", stubRequest.getMethod());
        assertEquals("/v1/generation/stable-diffusion-xl-1024-v1-0/text-to-image", stubRequest.getPath());
        assertEquals("Bearer sk-stability", stubRequest.getAuthorization());
        assertEquals("application/json", stubRequest.getAccept());
        // 断言：未传的参数使用默认值，风格预设不提交
        JsonNode body = JsonUtils.parseTree(stubRequest.getBody());
        assertEquals(1, body.path("text_prompts").size());
        assertEquals("一只猫", body.path("text_prompts").path(0).path("text").asText());
        assertFalse(body.path("text_prompts").path(0).has("weight"));
        assertEquals(1024, body.path("width").asInt());
        assertEquals(1024, body.path("height").asInt());
        assertEquals(7.0, body.path("cfg_scale").asDouble());
        assertEquals("NONE", body.path("clip_guidance_preset").asText());
        assertEquals("K_DPMPP_2M", body.path("sampler").asText());
        assertEquals(0L, body.path("seed").asLong());
        assertEquals(30, body.path("steps").asInt());
        assertFalse(body.has("style_preset"));
        assertFalse(body.has("negative_prompt"));
        assertFalse(body.has("samples"));
        // 断言：解析 Base64 图片
        assertEquals("aGVsbG8=", image.base64Data());
        assertNull(image.url());
    }

    @Test
    public void testGenerate_explicitOptions() {
        // 准备参数：显式传递高级参数
        StabilityAiImageModel imageModel = new StabilityAiImageModel("sk-stability", server.getBaseUrl() + "/v1",
                AiImageOptions.builder().model("stable-diffusion-v1-6").seed(42L).steps(20).cfgScale(5.5F)
                        .sampler("DDIM").stylePreset("anime").clipGuidancePreset("FAST_BLUE").build());
        // mock 方法
        server.respond(200, RESPONSE_OK);

        // 调用
        imageModel.generate("一只猫");
        // 断言：显式配置原样发送；未传宽高时不提交
        JsonNode body = JsonUtils.parseTree(server.getRequests().get(0).getBody());
        assertEquals(42L, body.path("seed").asLong());
        assertEquals(20, body.path("steps").asInt());
        assertEquals(5.5, body.path("cfg_scale").asDouble());
        assertEquals("DDIM", body.path("sampler").asText());
        assertEquals("anime", body.path("style_preset").asText());
        assertEquals("FAST_BLUE", body.path("clip_guidance_preset").asText());
        assertFalse(body.has("width"));
        assertFalse(body.has("height"));
    }

    @Test
    public void testGenerate_fromImageOptions() {
        // 准备参数：绘图记录的高级参数（均为非默认值），经 AiImageUtils 构建绘图参数
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.STABILITYAI.getPlatform())
                .setModel("stable-diffusion-xl-1024-v1-0").setPrompt("一只猫").setWidth(1152).setHeight(896);
        AiImageDO.Options options = new AiImageDO.Options();
        options.setSeed(123L);
        options.setSteps(40);
        options.setCfgScale(9.5);
        options.setSampler("K_EULER_ANCESTRAL");
        options.setStylePreset("photographic");
        options.setClipGuidancePreset("FAST_GREEN");
        image.setOptions(options);
        StabilityAiImageModel imageModel = new StabilityAiImageModel("sk-stability", server.getBaseUrl() + "/v1",
                AiImageUtils.buildImageOptions(image));
        // mock 方法
        server.respond(200, RESPONSE_OK);

        // 调用
        imageModel.generate(image.getPrompt());
        // 断言：绘图记录的高级参数原样提交，不被默认值覆盖
        JsonNode body = JsonUtils.parseTree(server.getRequests().get(0).getBody());
        assertEquals("/v1/generation/stable-diffusion-xl-1024-v1-0/text-to-image", server.getRequests().get(0).getPath());
        assertEquals("一只猫", body.path("text_prompts").path(0).path("text").asText());
        assertEquals(1152, body.path("width").asInt());
        assertEquals(896, body.path("height").asInt());
        assertEquals(123L, body.path("seed").asLong());
        assertEquals(40, body.path("steps").asInt());
        assertEquals(9.5, body.path("cfg_scale").asDouble());
        assertEquals("K_EULER_ANCESTRAL", body.path("sampler").asText());
        assertEquals("photographic", body.path("style_preset").asText());
        assertEquals("FAST_GREEN", body.path("clip_guidance_preset").asText());
    }

    @Test
    public void testBuildEndpoint_default() {
        // 调用：未配置地址、模型
        String endpoint = new StabilityAiImageModel("sk-stability", null, AiImageOptions.builder().build()).buildEndpoint();
        // 断言：使用与 Spring AI 制品一致的默认地址、默认模型
        assertEquals("https://api.stability.ai/v1/generation/stable-diffusion-v1-6/text-to-image", endpoint);
    }

    @Test
    public void testBuildEndpoint_encodeModel() {
        // 调用：模型标识带路径分隔符
        String endpoint = new StabilityAiImageModel("sk-stability", "https://api.stability.ai/v1",
                AiImageOptions.builder().model("a/b").build()).buildEndpoint();
        // 断言：按路径片段编码，不改变请求路径的层级
        assertEquals("https://api.stability.ai/v1/generation/a%2Fb/text-to-image", endpoint);
    }

    @Test
    public void testGenerate_httpError() {
        // 准备参数
        StabilityAiImageModel imageModel = new StabilityAiImageModel("sk-stability", server.getBaseUrl() + "/v1",
                AiImageOptions.builder().build());
        // mock 方法：返回 400
        server.respond(400, "{\"id\":\"e1\",\"name\":\"bad_request\",\"message\":\"height must be multiple of 64\"}");

        // 调用，并断言异常：带上 HTTP 状态码与平台的错误说明
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> imageModel.generate("一只猫"));
        // 断言
        assertEquals("绘图服务返回 HTTP 400：height must be multiple of 64", ex.getMessage());
    }

    @Test
    public void testGenerate_emptyArtifacts() {
        // 准备参数
        StabilityAiImageModel imageModel = new StabilityAiImageModel("sk-stability", server.getBaseUrl() + "/v1",
                AiImageOptions.builder().build());
        // mock 方法：没有图片
        server.respond(200, "{\"artifacts\":[]}");

        // 调用，并断言异常
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> imageModel.generate("一只猫"));
        // 断言
        assertEquals("绘图服务没有返回图片", ex.getMessage());
    }

}
