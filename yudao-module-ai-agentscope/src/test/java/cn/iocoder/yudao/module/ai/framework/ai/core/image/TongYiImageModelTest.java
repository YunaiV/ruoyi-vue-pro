package cn.iocoder.yudao.module.ai.framework.ai.core.image;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link TongYiImageModel} 的单元测试类：提交异步任务、轮询、解析结果与失败处理，以及万相 2.7 的同步调用
 *
 * 使用本地桩服务 {@link ImageStubServer}，不会请求真实的通义万相接口
 *
 * @author 芋道源码
 */
public class TongYiImageModelTest {

    private static final String SUBMIT_PATH = "/api/v1/services/aigc/text2image/image-synthesis";
    private static final String SUBMIT_OK = "{\"request_id\":\"r1\",\"output\":{\"task_id\":\"task-1\",\"task_status\":\"PENDING\"}}";
    private static final String WAN27_PATH = "/api/v1/services/aigc/multimodal-generation/generation";
    /**
     * 万相 2.7 同步调用的成功响应：结构取自官方文档
     */
    private static final String WAN27_OK = "{\"output\":{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\","
            + "\"content\":[{\"image\":\"https://example.com/wan27.png\",\"type\":\"image\"}]}}],\"finished\":true},"
            + "\"usage\":{\"image_count\":1,\"size\":\"1024*1024\"},\"request_id\":\"r1\"}";

    private ImageStubServer server;
    private TongYiImageModel imageModel;

    @BeforeEach
    public void setUp() throws IOException {
        server = new ImageStubServer();
        imageModel = new TongYiImageModel("sk-tongyi", server.getBaseUrl(), Duration.ofMillis(10), Duration.ofSeconds(5));
    }

    @AfterEach
    public void tearDown() {
        server.close();
    }

    @Test
    public void testCall_success() {
        // mock 方法：提交、查询进行中、查询成功
        server.respond(200, SUBMIT_OK)
                .respond(200, "{\"output\":{\"task_id\":\"task-1\",\"task_status\":\"RUNNING\"}}")
                .respond(200, "{\"output\":{\"task_id\":\"task-1\",\"task_status\":\"SUCCEEDED\","
                        + "\"results\":[{\"url\":\"https://example.com/1.png\"}]}}");
        // 准备参数：反向提示词、随机种子与 Spring AI 制品一致，不提交
        AiImageRequest request = new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")
                .setNegativePrompt("模糊").setSeed(42L).setWidth(1024).setHeight(768);

        // 调用
        AiImageResponse response = imageModel.call(request);
        // 断言：提交的地址、请求头、请求体
        List<ImageStubServer.StubRequest> requests = server.getRequests();
        assertEquals(3, requests.size());
        ImageStubServer.StubRequest submit = requests.get(0);
        assertEquals("POST", submit.getMethod());
        assertEquals(SUBMIT_PATH, submit.getPath());
        assertEquals("Bearer sk-tongyi", submit.getAuthorization());
        assertEquals("enable", submit.getAsync());
        JsonNode body = JsonUtils.parseTree(submit.getBody());
        assertEquals("wanx2.1-t2i-turbo", body.path("model").asText());
        assertEquals("一只猫", body.path("input").path("prompt").asText());
        assertFalse(body.path("input").has("negative_prompt"));
        assertEquals("1024*768", body.path("parameters").path("size").asText());
        assertEquals(1, body.path("parameters").path("n").asInt());
        assertFalse(body.path("parameters").has("seed"));
        // 断言：按任务编号查询，不带异步请求头
        assertEquals("GET", requests.get(1).getMethod());
        assertEquals("/api/v1/tasks/task-1", requests.get(1).getPath());
        assertEquals("Bearer sk-tongyi", requests.get(1).getAuthorization());
        assertNull(requests.get(1).getAsync());
        // 断言：解析第一张图片的地址
        assertEquals("https://example.com/1.png", response.getUrl());
        assertNull(response.getB64Json());
    }

    @Test
    public void testCall_successFromChoices() {
        // mock 方法：结果在 choices[].message.content[].image 中
        server.respond(200, SUBMIT_OK)
                .respond(200, "{\"output\":{\"task_status\":\"SUCCEEDED\",\"choices\":[{\"message\":{\"content\":"
                        + "[{\"text\":\"说明\"},{\"image\":\"https://example.com/2.png\"}]}}]}}");

        // 调用
        AiImageResponse response = imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫"));
        // 断言：未传宽高时不提交 size
        JsonNode body = JsonUtils.parseTree(server.getRequests().get(0).getBody());
        assertFalse(body.path("parameters").has("size"));
        assertEquals("https://example.com/2.png", response.getUrl());
    }

    @Test
    public void testCall_taskFailed() {
        // mock 方法：任务失败
        server.respond(200, SUBMIT_OK)
                .respond(200, "{\"output\":{\"task_status\":\"FAILED\",\"code\":\"DataInspectionFailed\","
                        + "\"message\":\"提示词不合规\"}}");

        // 调用，并断言异常：带上平台返回的错误说明
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图任务失败（FAILED）：提示词不合规", ex.getMessage());
    }

    @Test
    public void testCall_taskUnknown() {
        // mock 方法：任务不存在或已过期
        server.respond(200, SUBMIT_OK).respond(200, "{\"output\":{\"task_status\":\"UNKNOWN\"}}");

        // 调用，并断言异常：不能视为成功
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图任务失败（UNKNOWN）", ex.getMessage());
    }

    @Test
    public void testCall_succeededWithoutImage() {
        // mock 方法：任务成功，但子任务失败、没有图片地址
        server.respond(200, SUBMIT_OK)
                .respond(200, "{\"output\":{\"task_status\":\"SUCCEEDED\",\"results\":[{\"code\":\"InternalError\","
                        + "\"message\":\"子任务失败\"}]}}");

        // 调用，并断言异常
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图服务没有返回图片：子任务失败", ex.getMessage());
    }

    @Test
    public void testCall_submitHttpError() {
        // mock 方法：提交返回 400
        server.respond(400, "{\"code\":\"InvalidParameter\",\"message\":\"size 不支持\",\"request_id\":\"r1\"}");

        // 调用，并断言异常：带上 HTTP 状态码与平台的错误说明，不再查询
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图服务返回 HTTP 400：size 不支持", ex.getMessage());
        assertEquals(1, server.getRequests().size());
    }

    @Test
    public void testCall_submitWithoutTaskId() {
        // mock 方法：提交成功，但没有返回合法的任务编号
        server.respond(200, "{\"output\":{\"task_id\":\"../x\"}}");

        // 调用，并断言异常：不拼接到查询地址中
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图服务没有返回任务编号", ex.getMessage());
        assertEquals(1, server.getRequests().size());
    }

    @Test
    public void testCall_timeout() {
        // 准备参数：等待上限小于查询间隔
        TongYiImageModel model = new TongYiImageModel("sk-tongyi", server.getBaseUrl(),
                Duration.ofMillis(200), Duration.ofMillis(100));
        // mock 方法：任务一直进行中
        server.respond(200, SUBMIT_OK).respond(200, "{\"output\":{\"task_status\":\"RUNNING\"}}");

        // 调用，并断言异常：查询一次后超时，带上任务编号
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> model.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图任务等待超时，任务编号(task-1)", ex.getMessage());
        assertEquals(2, server.getRequests().size());
    }

    @Test
    public void testCall_wan27Sync() {
        // mock 方法：同步调用，直接返回图片
        server.respond(200, WAN27_OK);
        // 准备参数
        AiImageRequest request = new AiImageRequest().setModel("wan2.7-image").setPrompt("一只猫")
                .setNegativePrompt("模糊").setSeed(42L).setWidth(1024).setHeight(1024);

        // 调用
        AiImageResponse response = imageModel.call(request);
        // 断言：只请求一次同步接口，不带异步请求头
        List<ImageStubServer.StubRequest> requests = server.getRequests();
        assertEquals(1, requests.size());
        ImageStubServer.StubRequest submit = requests.get(0);
        assertEquals("POST", submit.getMethod());
        assertEquals(WAN27_PATH, submit.getPath());
        assertEquals("Bearer sk-tongyi", submit.getAuthorization());
        assertNull(submit.getAsync());
        // 断言：请求体为 input.messages，parameters 只有 size、n
        JsonNode body = JsonUtils.parseTree(submit.getBody());
        assertEquals("wan2.7-image", body.path("model").asText());
        assertFalse(body.path("input").has("prompt"));
        JsonNode message = body.path("input").path("messages").path(0);
        assertEquals(1, body.path("input").path("messages").size());
        assertEquals("user", message.path("role").asText());
        assertEquals(1, message.path("content").size());
        assertEquals("一只猫", message.path("content").path(0).path("text").asText());
        assertEquals("1024*1024", body.path("parameters").path("size").asText());
        assertEquals(1, body.path("parameters").path("n").asInt());
        assertEquals(2, body.path("parameters").size());
        // 断言：解析 output.choices[].message.content[].image
        assertEquals("https://example.com/wan27.png", response.getUrl());
        assertNull(response.getB64Json());
    }

    @Test
    public void testCall_wan27ProSyncWithoutSize() {
        // mock 方法：同步调用，直接返回图片
        server.respond(200, WAN27_OK);

        // 调用
        AiImageResponse response = imageModel.call(new AiImageRequest().setModel("wan2.7-image-pro").setPrompt("一只猫"));
        // 断言：同步接口；未传宽高时不提交 size，由平台使用默认档位
        ImageStubServer.StubRequest submit = server.getRequests().get(0);
        assertEquals(WAN27_PATH, submit.getPath());
        assertNull(submit.getAsync());
        JsonNode body = JsonUtils.parseTree(submit.getBody());
        assertEquals("wan2.7-image-pro", body.path("model").asText());
        assertFalse(body.path("parameters").has("size"));
        assertEquals("https://example.com/wan27.png", response.getUrl());
    }

    @Test
    public void testCall_wan27HttpError() {
        // mock 方法：同步调用返回 400
        server.respond(400, "{\"request_id\":\"r1\",\"code\":\"InvalidParameter\",\"message\":\"size 超出范围\"}");

        // 调用，并断言异常：带上 HTTP 状态码与平台的错误说明，不查询任务
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wan2.7-image").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图服务返回 HTTP 400：size 超出范围", ex.getMessage());
        assertEquals(1, server.getRequests().size());
    }

    @Test
    public void testCall_wan27WithoutImage() {
        // mock 方法：同步调用成功，但没有图片
        server.respond(200, "{\"output\":{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\","
                + "\"content\":[]}}],\"finished\":true},\"request_id\":\"r1\"}");

        // 调用，并断言异常
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wan2.7-image").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图服务没有返回图片", ex.getMessage());
    }

    @Test
    public void testCall_unreachable() {
        // 准备参数：桩服务已关闭
        server.close();

        // 调用，并断言异常：不包含地址、密钥
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> imageModel.call(new AiImageRequest().setModel("wanx2.1-t2i-turbo").setPrompt("一只猫")));
        // 断言
        assertEquals("绘图服务不可达或超时", ex.getMessage());
    }

}
