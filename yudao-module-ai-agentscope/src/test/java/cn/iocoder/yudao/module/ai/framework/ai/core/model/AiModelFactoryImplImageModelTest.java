package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageRequest;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.ImageStubServer;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.StabilityAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.TongYiImageModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：绘图模型按平台创建
 *
 * 使用本地桩服务 {@link ImageStubServer}，不会请求真实的平台接口
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplImageModelTest {

    private static final String RESPONSE_OK = "{\"artifacts\":[{\"base64\":\"aGVsbG8=\",\"seed\":1,\"finishReason\":\"SUCCESS\"}]}";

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
        AiImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.ALIBABA, "sk-tongyi",
                "https://dashscope.aliyuncs.com/compatible-mode/v1", "wanx2.1-t2i-turbo");
        // 断言：与 Spring AI 制品一致，固定使用通义官方地址
        assertInstanceOf(TongYiImageModel.class, imageModel);
        assertEquals(TongYiImageModel.DEFAULT_BASE_URL, ReflectUtil.getFieldValue(imageModel, "baseUrl"));
        assertEquals("sk-tongyi", ReflectUtil.getFieldValue(imageModel, "apiKey"));
    }

    @Test
    public void testGetOrCreateImageModel_stabilityModelInPath() {
        // 准备参数：同一个 API 密钥、URL，两个不同的模型
        String url = server.getBaseUrl() + "/v1";
        AiImageModel modelA = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url, "model-a");
        AiImageModel modelB = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url, "model-b");
        // mock 方法
        server.respond(200, RESPONSE_OK).respond(200, RESPONSE_OK);

        // 调用
        modelA.call(new AiImageRequest().setModel("model-a").setPrompt("一只猫"));
        modelB.call(new AiImageRequest().setModel("model-b").setPrompt("一只狗"));
        // 断言：各自使用自己的模型拼接请求路径，不会串用
        assertEquals(Arrays.asList("/v1/generation/model-a/text-to-image", "/v1/generation/model-b/text-to-image"),
                paths());
    }

    @Test
    public void testGetOrCreateImageModel_stabilityBlankModel() {
        // 准备参数：未配置模型
        AiImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test",
                server.getBaseUrl() + "/v1", null);
        // mock 方法
        server.respond(200, RESPONSE_OK);

        // 调用
        imageModel.call(new AiImageRequest().setPrompt("一只猫"));
        // 断言：使用默认模型
        assertEquals(Arrays.asList("/v1/generation/" + StabilityAiImageModel.DEFAULT_MODEL + "/text-to-image"), paths());
    }

    @Test
    public void testGetOrCreateImageModel_stabilityBlankUrl() {
        // 调用：未配置地址
        AiImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", null,
                "stable-diffusion-v1-6");
        // 断言：使用默认地址
        assertInstanceOf(StabilityAiImageModel.class, imageModel);
        assertEquals(StabilityAiImageModel.DEFAULT_BASE_URL, ReflectUtil.getFieldValue(imageModel, "baseUrl"));
    }

    @Test
    public void testGetOrCreateImageModel_unknownPlatform() {
        // 调用，并断言异常：Midjourney 走自己的客户端，不在绘图模型的范围内
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> modelFactory.getOrCreateImageModel(AiPlatformEnum.MIDJOURNEY, "sk-test", null, null));
        // 断言
        assertEquals("未知平台(" + AiPlatformEnum.MIDJOURNEY + ")", ex.getMessage());
    }

    private List<String> paths() {
        return convertList(server.getRequests(), ImageStubServer.StubRequest::getPath);
    }

}
