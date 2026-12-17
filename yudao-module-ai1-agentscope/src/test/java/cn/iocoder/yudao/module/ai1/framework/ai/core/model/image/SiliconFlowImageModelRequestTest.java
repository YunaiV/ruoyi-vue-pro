package cn.iocoder.yudao.module.ai1.framework.ai.core.model.image;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowImageModel;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SiliconFlowImageModel} 的单元测试类：断言合并参数后，实际提交给硅基流动的请求体
 *
 * 使用本地 {@link HttpServer}，不会请求真实的硅基流动接口
 *
 * @author 芋道源码
 */
public class SiliconFlowImageModelRequestTest {

    private static final String REFERENCE_IMAGE = "data:image/png;base64,aGVsbG8=";

    private HttpServer server;
    private final AtomicReference<String> requestMethod = new AtomicReference<>();
    private final AtomicReference<String> requestPath = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private SiliconFlowImageModel imageModel;

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestPath.set(exchange.getRequestURI().getPath());
            requestBody.set(new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8));
            byte[] body = "{\"created\":1,\"data\":[{\"url\":\"https://example.com/1.png\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        imageModel = new SiliconFlowImageModel("sk-test", "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    public void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void testCall_widthHeightAndReferenceImage() {
        // 准备参数
        AiImageRequest request = new AiImageRequest().setPrompt("一只猫").setModel("Kwai-Kolors/Kolors")
                .setWidth(1024).setHeight(768).setImage(REFERENCE_IMAGE);

        // 调用
        imageModel.call(request);
        // 断言：请求体带上宽高对应的 image_size，以及参考图 image
        Map<String, Object> body = assertRequest();
        assertEquals("一只猫", body.get("prompt"));
        assertEquals("Kwai-Kolors/Kolors", body.get("model"));
        assertEquals("1024x768", body.get("image_size"));
        assertEquals(REFERENCE_IMAGE, body.get("image"));
    }

    @Test
    public void testCall_imageSizeOnly() {
        // 准备参数：未设置宽高
        AiImageRequest request = new AiImageRequest().setPrompt("一只猫").setModel("Kwai-Kolors/Kolors");

        // 调用
        imageModel.call(request);
        // 断言：未设置宽高时不提交 image_size，由平台按模型取默认值
        Map<String, Object> body = assertRequest();
        assertEquals("一只猫", body.get("prompt"));
        assertEquals("Kwai-Kolors/Kolors", body.get("model"));
        assertFalse(body.containsKey("image_size"));
        assertFalse(body.containsKey("image"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> assertRequest() {
        assertEquals("POST", requestMethod.get());
        assertTrue(requestPath.get().endsWith("v1/images/generations"));
        Map<String, Object> body = JsonUtils.parseObject(requestBody.get(), Map.class);
        assertNotNull(body);
        return body;
    }

}
