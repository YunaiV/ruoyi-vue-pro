package cn.iocoder.yudao.module.ai1.framework.ai.core.model.image;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowImageModel;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SiliconFlowImageModel} 集成测试
 */
public class SiliconFlowImageModelTests {

    @Test
    @SuppressWarnings("unchecked")
    public void testCall_imageSize() throws IOException {
        // mock 硅基流动接口：记录实际请求体
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestBody.set(new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8));
            byte[] body = "{\"created\":1,\"data\":[{\"url\":\"https://example.com/1.png\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            SiliconFlowImageModel model = new SiliconFlowImageModel("sk-test",
                    "http://127.0.0.1:" + server.getAddress().getPort());
            // 准备参数：与 AiImageUtils 一致，设置宽高
            AiImageRequest request = new AiImageRequest().setModel("Qwen/Qwen-Image").setPrompt("年度报告封面")
                    .setWidth(1664).setHeight(928);

            // 调用
            AiImageResponse response = model.call(request);
            // 断言：实际请求体带上宽高对应的 image_size
            Map<String, Object> body = JsonUtils.parseObject(requestBody.get(), Map.class);
            assertNotNull(body);
            assertEquals("Qwen/Qwen-Image", body.get("model"));
            assertEquals("1664x928", body.get("image_size"));
            assertEquals("https://example.com/1.png", response.getUrl());
        } finally {
            server.stop(0);
        }
    }

}
