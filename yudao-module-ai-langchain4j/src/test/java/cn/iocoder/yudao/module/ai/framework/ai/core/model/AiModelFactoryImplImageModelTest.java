package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageOptions;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.ImageStubServer;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.openai.OpenAiCompatibleImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.stability.StabilityAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.tongyi.TongYiImageModel;
import cn.iocoder.yudao.module.ai.util.AiImageUtils;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.model.image.ImageModel;
import dev.langchain4j.model.openai.OpenAiImageModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：绘图模型按平台、本次绘图参数创建
 *
 * 使用本地桩服务 {@link ImageStubServer}，不会请求真实的平台接口
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplImageModelTest {

    /**
     * Stability 出图成功的响应
     */
    private static final String STABILITY_OK = "{\"artifacts\":[{\"base64\":\"aGVsbG8=\",\"seed\":1,\"finishReason\":\"SUCCESS\"}]}";
    /**
     * OpenAI 返回 Base64 图片的响应
     */
    private static final String OPENAI_B64_OK = "{\"created\":1,\"data\":[{\"b64_json\":\"aGVsbG8=\"}]}";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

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
    public void testGetOrCreateImageModel_alibaba() {
        // 调用：供应商配置的是对话的 OpenAI 兼容地址
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.ALIBABA, "sk-tongyi",
                "https://dashscope.aliyuncs.com/compatible-mode/v1", options("wanx2.1-t2i-turbo", null, null, null));
        // 断言：与 Spring AI 制品一致，固定使用通义官方地址
        assertInstanceOf(TongYiImageModel.class, imageModel);
        assertEquals(TongYiImageModel.DEFAULT_BASE_URL, ReflectUtil.getFieldValue(imageModel, "baseUrl"));
        assertEquals("sk-tongyi", ReflectUtil.getFieldValue(imageModel, "apiKey"));
    }

    @Test
    public void testGetOrCreateImageModel_stabilityModelInPath() {
        // 准备参数：同一个 API 密钥、URL，两个不同的模型
        String url = server.getBaseUrl() + "/v1";
        ImageModel modelA = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url,
                options("model-a", null, null, null));
        ImageModel modelB = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url,
                options("model-b", null, null, null));
        // mock 方法
        server.respond(200, STABILITY_OK).respond(200, STABILITY_OK);

        // 调用
        modelA.generate("一只猫");
        modelB.generate("一只狗");
        // 断言：各自使用自己的模型拼接请求路径，不会串用
        assertEquals(Arrays.asList("/v1/generation/model-a/text-to-image", "/v1/generation/model-b/text-to-image"),
                paths());
    }

    @Test
    public void testGetOrCreateImageModel_stabilityBlankModel() {
        // 准备参数：未配置模型
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test",
                server.getBaseUrl() + "/v1", options(null, null, null, null));
        // mock 方法
        server.respond(200, STABILITY_OK);

        // 调用
        imageModel.generate("一只猫");
        // 断言：使用默认模型
        assertEquals(Collections.singletonList("/v1/generation/" + StabilityAiImageModel.DEFAULT_MODEL + "/text-to-image"),
                paths());
    }

    @Test
    public void testGetOrCreateImageModel_stabilityBlankUrl() {
        // 调用：未配置地址
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", null,
                options("stable-diffusion-v1-6", null, null, null));
        // 断言：使用默认地址
        assertInstanceOf(StabilityAiImageModel.class, imageModel);
        assertEquals(StabilityAiImageModel.DEFAULT_BASE_URL, ReflectUtil.getFieldValue(imageModel, "baseUrl"));
    }

    @Test
    public void testGetOrCreateImageModel_unknownPlatform() {
        // 调用，并断言异常：Midjourney 走自己的客户端，不在绘图模型的范围内
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> modelFactory.getOrCreateImageModel(AiPlatformEnum.MIDJOURNEY, "sk-test", null,
                        options(null, null, null, null)));
        // 断言
        assertEquals("未知平台(" + AiPlatformEnum.MIDJOURNEY + ")", ex.getMessage());
    }

    @Test
    public void testGetOrCreateImageModel_openAiNotGptImage() {
        // 调用：非 gpt-image 型号
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("custom-image", 1024, 1024, null));
        // 断言：使用要求 b64_json 的兼容适配
        assertInstanceOf(OpenAiCompatibleImageModel.class, imageModel);
    }

    @Test
    public void testGetOrCreateImageModel_gptImageSizeAndQuality() {
        // 准备参数
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1536, 1024, "high"));
        // mock 方法
        server.respond(200, OPENAI_B64_OK);

        // 调用
        Image image = imageModel.generate("一只猫").content();
        // 断言：使用原生 OpenAiImageModel，尺寸、画质原样提交，不提交 response_format
        assertInstanceOf(OpenAiImageModel.class, imageModel);
        ImageStubServer.StubRequest request = server.getRequests().get(0);
        assertEquals("POST", request.getMethod());
        assertEquals("/v1/images/generations", request.getPath());
        assertEquals("Bearer sk-test", request.getAuthorization());
        JsonNode body = JsonUtils.parseTree(request.getBody());
        assertEquals("gpt-image-1", body.path("model").asText());
        assertEquals("一只猫", body.path("prompt").asText());
        assertEquals("1536x1024", body.path("size").asText());
        assertEquals("high", body.path("quality").asText());
        assertFalse(body.has("response_format"));
        // 断言：解析 Base64 图片
        assertEquals("aGVsbG8=", image.base64Data());
    }

    @Test
    public void testGetOrCreateImageModel_gptImageUrl() {
        // 准备参数：未传画质
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, null));
        // mock 方法：返回图片地址
        server.respond(200, "{\"created\":1,\"data\":[{\"url\":\"https://example.com/1.png\"}]}");

        // 调用
        Image image = imageModel.generate("一只猫").content();
        // 断言：未传的画质不提交；解析图片地址
        JsonNode body = JsonUtils.parseTree(server.getRequests().get(0).getBody());
        assertFalse(body.has("quality"));
        assertEquals("https://example.com/1.png", image.url().toString());
    }

    @Test
    public void testGetOrCreateImageModel_gptImageBlankQuality() {
        // 准备参数：画质为空白
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, "  "));
        // mock 方法
        server.respond(200, OPENAI_B64_OK);

        // 调用
        imageModel.generate("一只猫");
        // 断言：空白画质视为未传，不提交；与未传画质复用同一个模型
        JsonNode body = JsonUtils.parseTree(server.getRequests().get(0).getBody());
        assertFalse(body.has("quality"));
        assertSame(imageModel, modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, null)));
    }

    @Test
    public void testGetOrCreateImageModel_gptImageErrorNoRetry() {
        // 准备参数
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-secret",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, null));
        // mock 方法：返回 500，再预置一个成功响应，用于发现重试
        server.respond(500, "{\"error\":{\"message\":\"服务繁忙\",\"type\":\"server_error\"}}").respond(200, OPENAI_B64_OK);

        // 调用，并断言异常：失败直接抛出，不重试（生图按张计费），异常信息不含密钥
        RuntimeException ex = assertThrows(RuntimeException.class, () -> imageModel.generate("一只猫"));
        // 断言
        assertEquals(1, server.getRequests().size());
        assertFalse(String.valueOf(ex.getMessage()).contains("sk-secret"));
    }

    @Test
    public void testGetOrCreateImageModel_gptImageLongErrorResponse() {
        // 准备参数
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-secret",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, null));
        String longMessage = StrUtil.repeat("提示词不合规", 100);
        String longRaw = StrUtil.repeat("<html>upstream error</html>", 100);
        // mock 方法：4xx 带超长 error.message；5xx 为超长的非 JSON 响应
        server.respond(400, "{\"error\":{\"message\":\"" + longMessage + "\",\"type\":\"invalid_request_error\"}}")
                .respond(502, longRaw);

        // 调用，并断言异常：4xx 只保留状态码与限长的 error.message，不含响应其它字段
        IllegalStateException ex4xx = assertThrows(IllegalStateException.class,
                () -> AiImageUtils.generateImage(imageModel, "一只猫"));
        // 断言
        assertEquals("绘图服务返回 HTTP 400：" + StrUtil.maxLength(longMessage, 300), ex4xx.getMessage());
        assertNull(ex4xx.getCause());

        // 调用，并断言异常：5xx 非 JSON 不返回原文；不带原异常，日志链不会输出完整响应
        IllegalStateException ex5xx = assertThrows(IllegalStateException.class,
                () -> AiImageUtils.generateImage(imageModel, "一只猫"));
        // 断言
        assertEquals("绘图服务返回 HTTP 502", ex5xx.getMessage());
        assertNull(ex5xx.getCause());
        // 断言：各请求一次，不重试
        assertEquals(2, server.getRequests().size());
    }

    @Test
    public void testGetOrCreateImageModel_gptImageIsolation() {
        // 调用：同一个 API 密钥、URL、型号，不同尺寸、画质
        ImageModel square = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, "low"));
        ImageModel landscape = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1536, 1024, "high"));
        ImageModel squareAgain = modelFactory.getOrCreateImageModel(AiPlatformEnum.OPENAI, "sk-test",
                server.getBaseUrl(), options("gpt-image-1", 1024, 1024, "low"));
        // 断言：参数相同的复用同一实例，参数不同的各自独立
        assertSame(square, squareAgain);
        assertNotSame(square, landscape);

        // mock 方法
        server.respond(200, OPENAI_B64_OK).respond(200, OPENAI_B64_OK);

        // 调用：交替使用
        landscape.generate("横版");
        square.generate("方图");
        // 断言：每次请求带的是各自绑定的尺寸、画质，不会串用
        List<JsonNode> bodies = convertList(server.getRequests(), request -> JsonUtils.parseTree(request.getBody()));
        assertEquals("1536x1024", bodies.get(0).path("size").asText());
        assertEquals("high", bodies.get(0).path("quality").asText());
        assertEquals("1024x1024", bodies.get(1).path("size").asText());
        assertEquals("low", bodies.get(1).path("quality").asText());
    }

    private static AiImageOptions options(String model, Integer width, Integer height, String quality) {
        return AiImageOptions.builder().model(model).width(width).height(height).quality(quality).build();
    }

    private List<String> paths() {
        return convertList(server.getRequests(), ImageStubServer.StubRequest::getPath);
    }

}
