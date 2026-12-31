package cn.iocoder.yudao.module.survey.framework.ai.core;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.util.SurveyAiUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import reactor.core.Disposable;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyAiClient} 的单元测试类；在本机启动 HTTP 服务，按 OpenAI 协议返回内容
 *
 * @author 芋道源码
 */
public class SurveyAiClientTest {

    /**
     * 调用的超时时间
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final SurveyAiClient aiClient = new SurveyAiClient();

    private HttpServer server;
    private ExecutorService executor;
    private SurveyProperties.Ai ai;

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
        ai = new SurveyProperties.Ai().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                .setApiKey("test").setModel("test");
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    public void testStream_success() {
        // mock 方法：先返回思考内容，再返回正文，最后为没有消息的用量统计
        server.createContext("/v1/chat/completions", exchange -> {
            String request = IoUtil.readUtf8(exchange.getRequestBody());
            assertTrue(request.contains("系统提示词") && request.contains("用户提示词"));
            startStream(exchange);
            writeChunk(exchange, "{\"role\":\"assistant\",\"reasoning_content\":\"先分析\"}");
            writeChunk(exchange, "{\"reasoning_content\":\" 再设计\"}");
            writeChunk(exchange, "{\"content\":\"{\\\"questions\\\":\"}");
            writeChunk(exchange, "{\"content\":\" []}\"}");
            write(exchange, "{\"id\":\"1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test\",\"choices\":[],"
                    + "\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1,\"total_tokens\":2}}");
            write(exchange, "[DONE]");
            exchange.close();
        });

        // 调用
        List<AssistantMessage> messages = aiClient.stream(ai, "系统提示词", "用户提示词", TIMEOUT).collectList().block(TIMEOUT);
        // 断言：正文与思考内容均为增量，不重复
        assertEquals("{\"questions\": []}", String.join("",
                convertList(messages, message -> StrUtil.nullToEmpty(message.getText()))));
        assertEquals("先分析 再设计", String.join("", convertList(messages, SurveyAiUtils::getReasoningText)));
    }

    @Test
    public void testStream_cancel() throws InterruptedException {
        // 准备参数
        CountDownLatch disconnected = new CountDownLatch(1);
        // mock 方法：持续返回，直到连接断开
        server.createContext("/v1/chat/completions", exchange -> {
            IoUtil.readUtf8(exchange.getRequestBody());
            startStream(exchange);
            try {
                for (int i = 0; i < 500; i++) {
                    writeChunk(exchange, "{\"content\":\"题\"}");
                    Thread.sleep(20);
                }
            } catch (IOException ex) {
                disconnected.countDown();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });

        // 调用：收到第一段后，由其它线程取消订阅，与浏览器断开连接时一致
        CountDownLatch received = new CountDownLatch(1);
        Disposable disposable = aiClient.stream(ai, "系统提示词", "用户提示词", TIMEOUT)
                .subscribe(message -> received.countDown());
        assertTrue(received.await(5, TimeUnit.SECONDS));
        disposable.dispose();
        // 断言：与模型的连接随之断开，不再继续生成
        assertTrue(disconnected.await(5, TimeUnit.SECONDS));
    }

    @Test
    public void testStream_fail() {
        // mock 方法
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });

        // 调用，并断言异常：接口报错
        assertThrows(RuntimeException.class,
                () -> aiClient.stream(ai, "系统提示词", "用户提示词", TIMEOUT).blockLast(TIMEOUT));

        // 调用，并断言异常：缺少密钥、地址
        for (SurveyProperties.Ai invalidAi : Arrays.asList(
                new SurveyProperties.Ai().setBaseUrl(ai.getBaseUrl()).setModel("test"),
                new SurveyProperties.Ai().setBaseUrl("").setApiKey("test").setModel("test"))) {
            assertThrows(IllegalArgumentException.class,
                    () -> aiClient.stream(invalidAi, "系统提示词", "用户提示词", TIMEOUT));
        }
    }

    private static void startStream(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
        exchange.sendResponseHeaders(200, 0);
    }

    private static void writeChunk(HttpExchange exchange, String delta) throws IOException {
        write(exchange, "{\"id\":\"1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test\","
                + "\"choices\":[{\"index\":0,\"delta\":" + delta + ",\"finish_reason\":null}]}");
    }

    private static void write(HttpExchange exchange, String data) throws IOException {
        OutputStream output = exchange.getResponseBody();
        output.write(("data: " + data + "\n\n").getBytes(StandardCharsets.UTF_8));
        output.flush();
    }

}
