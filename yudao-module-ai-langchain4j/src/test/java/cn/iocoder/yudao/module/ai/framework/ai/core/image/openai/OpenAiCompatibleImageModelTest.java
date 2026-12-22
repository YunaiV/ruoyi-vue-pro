package cn.iocoder.yudao.module.ai.framework.ai.core.image.openai;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageOptions;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.ImageStubServer;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.image.Image;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link OpenAiCompatibleImageModel} 的单元测试类：非 gpt-image 型号固定以 b64_json 返回
 *
 * 使用本地桩服务 {@link ImageStubServer}，不会请求真实的平台接口
 *
 * @author 芋道源码
 */
public class OpenAiCompatibleImageModelTest {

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
    public void testGenerate_success() {
        // 准备参数
        OpenAiCompatibleImageModel imageModel = new OpenAiCompatibleImageModel("sk-test", server.getBaseUrl() + "/v1/",
                AiImageOptions.builder().model("custom-image").width(1024).height(768).quality("hd").build());
        // mock 方法
        server.respond(200, "{\"created\":1,\"data\":[{\"b64_json\":\"aGVsbG8=\"}]}");

        // 调用
        Image image = imageModel.generate("一只猫").content();
        // 断言：请求地址、尺寸、画质，以及固定的 response_format
        ImageStubServer.StubRequest request = server.getRequests().get(0);
        assertEquals("/v1/images/generations", request.getPath());
        assertEquals("Bearer sk-test", request.getAuthorization());
        JsonNode body = JsonUtils.parseTree(request.getBody());
        assertEquals("custom-image", body.path("model").asText());
        assertEquals("一只猫", body.path("prompt").asText());
        assertEquals(1, body.path("n").asInt());
        assertEquals("1024x768", body.path("size").asText());
        assertEquals("hd", body.path("quality").asText());
        assertEquals("b64_json", body.path("response_format").asText());
        // 断言：解析 Base64 图片
        assertEquals("aGVsbG8=", image.base64Data());
        assertNull(image.url());
    }

    @Test
    public void testGenerate_base64WithInvalidUrl() {
        // 准备参数
        OpenAiCompatibleImageModel imageModel = new OpenAiCompatibleImageModel("sk-test", server.getBaseUrl() + "/v1",
                AiImageOptions.builder().model("custom-image").build());
        // mock 方法：同时返回有效 Base64 与无效地址
        server.respond(200, "{\"created\":1,\"data\":[{\"b64_json\":\"aGVsbG8=\",\"url\":\"http://bad host/1.png\"}]}");

        // 调用
        Image image = imageModel.generate("一只猫").content();
        // 断言：优先 Base64，无效地址不导致失败
        assertEquals("aGVsbG8=", image.base64Data());
        assertNull(image.url());
    }

    @Test
    public void testGenerate_httpError() {
        // 准备参数
        OpenAiCompatibleImageModel imageModel = new OpenAiCompatibleImageModel("sk-test", server.getBaseUrl() + "/v1",
                AiImageOptions.builder().model("custom-image").build());
        // mock 方法：返回 400
        server.respond(400, "{\"error\":{\"message\":\"size 不支持\",\"type\":\"invalid_request_error\"}}");

        // 调用，并断言异常：带上 HTTP 状态码与平台的错误说明，不重试
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> imageModel.generate("一只猫"));
        // 断言
        assertEquals("绘图服务返回 HTTP 400：size 不支持", ex.getMessage());
        assertEquals(1, server.getRequests().size());
    }

}
