package cn.iocoder.yudao.module.ai1.framework.ai.core.model;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import cn.iocoder.yudao.module.ai1.util.AiReasoningUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpRequest;
import io.agentscope.core.model.transport.HttpResponse;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.HttpTransportFactory;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：通义、Anthropic、Ollama 的对话模型按请求型号路由后，实际发出的请求
 *
 * 1. 通义、Ollama：替换 AgentScope 的默认传输层，记录请求，不发网络请求
 * 2. Anthropic：扩展走自己的 HTTP 客户端，用本机临时端口的 HTTP 服务记录请求
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final List<Msg> MESSAGES = ImmutableList.of(AiChatUtils.buildUserMsg("你好"));

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

    private HttpTransport originalTransport;
    private RecordingHttpTransport recordingTransport;

    @BeforeEach
    public void setUp() {
        originalTransport = HttpTransportFactory.getDefault();
        recordingTransport = new RecordingHttpTransport();
        HttpTransportFactory.setDefault(recordingTransport);
    }

    @AfterEach
    public void tearDown() {
        HttpTransportFactory.setDefault(originalTransport);
        HttpTransportFactory.unregister(recordingTransport);
    }

    // ========== 通义 ==========

    @Test
    public void testGetOrCreateChatModel_alibaba() throws IOException {
        // 准备参数：密钥每个用例不同，避免命中其它用例缓存的客户端
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.ALIBABA, "fake-" + IdUtil.fastSimpleUUID(),
                null, null, null);

        // 调用：开启思考带预算
        stream(model, AiChatUtils.buildGenerateOptions(AiPlatformEnum.ALIBABA, "qwen-plus", 0.3, 1024,
                reasoning(AiReasoningUtils.ALIBABA_ENABLE_THINKING, true, AiReasoningUtils.ALIBABA_THINKING_BUDGET, 2048),
                0.8, 40));
        // 断言：本地不抛异常，型号为请求的型号，enable_thinking、thinking_budget 在 parameters 里
        JsonNode thinking = OBJECT_MAPPER.readTree(recordingTransport.requests.get(0).getBody());
        assertEquals("qwen-plus", thinking.path("model").asText());
        assertTrue(thinking.path("parameters").path("enable_thinking").asBoolean());
        assertEquals(2048, thinking.path("parameters").path("thinking_budget").asInt());
        assertEquals(0.3, thinking.path("parameters").path("temperature").asDouble());
        assertEquals(40, thinking.path("parameters").path("top_k").asInt());

        // 调用：关闭思考带预算
        stream(model, AiChatUtils.buildGenerateOptions(AiPlatformEnum.ALIBABA, "qwen-turbo", 0.3, 1024,
                reasoning(AiReasoningUtils.ALIBABA_ENABLE_THINKING, false, AiReasoningUtils.ALIBABA_THINKING_BUDGET, 512),
                null, null));
        // 断言：预算原样追加到 parameters，不在本地抛异常
        JsonNode disabled = OBJECT_MAPPER.readTree(recordingTransport.requests.get(1).getBody());
        assertEquals("qwen-turbo", disabled.path("model").asText());
        assertFalse(disabled.path("parameters").path("enable_thinking").asBoolean(true));
        assertEquals(512, disabled.path("parameters").path("thinking_budget").asInt());

        // 调用：未配置思考
        stream(model, AiChatUtils.buildGenerateOptions(AiPlatformEnum.ALIBABA, "qwen-max", null, null,
                null, null, null));
        // 断言：不带思考参数
        assertEquals(3, recordingTransport.requests.size());
        JsonNode plain = OBJECT_MAPPER.readTree(recordingTransport.requests.get(2).getBody());
        assertEquals("qwen-max", plain.path("model").asText());
        assertTrue(plain.path("parameters").path("enable_thinking").isMissingNode());
        assertTrue(plain.path("parameters").path("thinking_budget").isMissingNode());
    }

    // ========== Ollama ==========

    @Test
    public void testGetOrCreateChatModel_ollamaHeaders() throws IOException {
        // 准备参数：同一供应商两个会话，Header 带 {session}；另一个供应商不配置 Header
        String apiKey = "fake-" + IdUtil.fastSimpleUUID();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Tenant", "tenant-{session}");
        headers.put("X-Fixed", "fixed");
        Model session7 = modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, apiKey, "http://127.0.0.1:11434", headers, 7L);
        Model session8 = modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, apiKey, "http://127.0.0.1:11434", headers, 8L);
        Model noHeaders = modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, apiKey, "http://127.0.0.1:11435", null, 7L);

        // 调用
        stream(session7, AiChatUtils.buildGenerateOptions(AiPlatformEnum.OLLAMA, "qwen3:8b", 0.3, 256,
                reasoning(AiReasoningUtils.OLLAMA_THINK, true), 0.9, 20));
        stream(session8, AiChatUtils.buildGenerateOptions(AiPlatformEnum.OLLAMA, "llama3.2", null, null, null, null, null));
        stream(noHeaders, AiChatUtils.buildGenerateOptions(AiPlatformEnum.OLLAMA, "gemma3", null, null, null, null, null));
        // 断言：自定义 Header 随请求发出、{session} 按会话替换，扩展自己的 Header 保留；型号为每次请求的型号
        assertEquals(3, recordingTransport.requests.size());
        HttpRequest request7 = recordingTransport.requests.get(0);
        assertEquals("http://127.0.0.1:11434/api/chat", request7.getUrl());
        assertEquals("tenant-7", request7.getHeaders().get("X-Tenant"));
        assertEquals("fixed", request7.getHeaders().get("X-Fixed"));
        assertEquals("application/json", request7.getHeaders().get("Content-Type"));
        JsonNode body7 = OBJECT_MAPPER.readTree(request7.getBody());
        assertEquals("qwen3:8b", body7.path("model").asText());
        assertTrue(body7.path("think").asBoolean());
        assertEquals(0.3, body7.path("options").path("temperature").asDouble());
        assertEquals(20, body7.path("options").path("top_k").asInt());
        HttpRequest request8 = recordingTransport.requests.get(1);
        assertEquals("tenant-8", request8.getHeaders().get("X-Tenant"));
        assertEquals("llama3.2", OBJECT_MAPPER.readTree(request8.getBody()).path("model").asText());
        // 断言：未配置 Header 的供应商不带其它供应商的 Header
        HttpRequest requestNoHeaders = recordingTransport.requests.get(2);
        assertNull(requestNoHeaders.getHeaders().get("X-Tenant"));
        assertNull(requestNoHeaders.getHeaders().get("X-Fixed"));
        assertEquals("gemma3", OBJECT_MAPPER.readTree(requestNoHeaders.getBody()).path("model").asText());
    }

    // ========== Anthropic ==========

    @Test
    public void testGetOrCreateChatModel_anthropic() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startAnthropicServer(requests);
        try {
            // 准备参数：默认 API 版本的供应商带 {session} Header；另一个供应商指定 anthropic-version
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            String apiKey = "fake-" + IdUtil.fastSimpleUUID();
            Model defaultVersion = modelFactory.getOrCreateChatModel(AiPlatformEnum.ANTHROPIC, apiKey, url,
                    ImmutableMap.of("X-Trace", "trace-{session}"), 5L);
            Model customVersion = modelFactory.getOrCreateChatModel(AiPlatformEnum.ANTHROPIC, apiKey, url,
                    ImmutableMap.of("anthropic-version", "2023-06-01"), null);
            Map<String, Object> thinking = new LinkedHashMap<>();
            thinking.put(AiReasoningUtils.ANTHROPIC_THINKING_TYPE, AiReasoningUtils.ANTHROPIC_THINKING_ENABLED);
            thinking.put(AiReasoningUtils.ANTHROPIC_THINKING_BUDGET_TOKENS, 1024);

            // 调用：默认 API 版本，带采样参数
            String text = stream(defaultVersion, AiChatUtils.buildGenerateOptions(AiPlatformEnum.ANTHROPIC,
                    "claude-sonnet-test", 0.7, 1024, null, 0.9, 40));
            // 断言：不再在本地抛异常，采样参数不发送，型号与 {session} Header 正确
            assertEquals("ok", text);
            RecordedRequest plain = findByModel(requests, "claude-sonnet-test");
            assertEquals("/v1/messages", plain.path());
            assertEquals("trace-5", plain.header("x-trace"));
            assertTrue(plain.body().path("temperature").isMissingNode());
            assertTrue(plain.body().path("top_p").isMissingNode());
            assertTrue(plain.body().path("top_k").isMissingNode());
            assertEquals(1024, plain.body().path("max_tokens").asInt());

            // 调用：预算档位
            text = stream(defaultVersion, AiChatUtils.buildGenerateOptions(AiPlatformEnum.ANTHROPIC,
                    "claude-opus-test", 0.7, 2048, reasoning(AiReasoningUtils.ANTHROPIC_THINKING, thinking), null, null));
            // 断言：thinking 原样发送
            assertEquals("ok", text);
            RecordedRequest budget = findByModel(requests, "claude-opus-test");
            assertEquals("enabled", budget.body().path("thinking").path("type").asText());
            assertEquals(1024, budget.body().path("thinking").path("budget_tokens").asInt());
            assertTrue(budget.body().path("temperature").isMissingNode());

            // 调用：供应商指定其它 API 版本
            text = stream(customVersion, AiChatUtils.buildGenerateOptions(AiPlatformEnum.ANTHROPIC,
                    "claude-haiku-test", 0.7, 512, null, 0.9, 40));
            // 断言：采样参数照常发送，不带其它供应商的 Header
            assertEquals("ok", text);
            assertEquals(3, requests.size());
            RecordedRequest custom = findByModel(requests, "claude-haiku-test");
            assertEquals("2023-06-01", custom.header("anthropic-version"));
            assertNull(custom.header("x-trace"));
            assertEquals(0.7, custom.body().path("temperature").asDouble());
            assertEquals(0.9, custom.body().path("top_p").asDouble());
            assertEquals(40, custom.body().path("top_k").asInt());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateChatModel_anthropicConcurrentModels() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startAnthropicServer(requests);
        try {
            // 准备参数：同一个客户端，3 个型号轮流共 6 个请求
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.ANTHROPIC, "fake-" + IdUtil.fastSimpleUUID(),
                    url, null, null);
            List<String> models = ImmutableList.of("claude-a", "claude-b", "claude-c", "claude-a", "claude-b", "claude-c");

            // 调用：并发发送
            List<String> texts = Flux.fromIterable(models)
                    .flatMap(name -> Mono.fromCallable(() -> stream(model, AiChatUtils.buildGenerateOptions(
                            AiPlatformEnum.ANTHROPIC, name, null, 128, null, null, null))).subscribeOn(Schedulers.boundedElastic()))
                    .collectList().block(Duration.ofSeconds(30));
            // 断言：每个请求的型号都是自己的，没有串到占位型号或其它型号
            assertNotNull(texts);
            assertEquals(6, texts.size());
            assertEquals(6, requests.size());
            Map<String, Integer> counts = new TreeMap<>();
            requests.forEach(request -> counts.merge(request.body().path("model").asText(), 1, Integer::sum));
            assertEquals(ImmutableMap.of("claude-a", 2, "claude-b", 2, "claude-c", 2), counts);
        } finally {
            server.stop(0);
        }
    }

    // ========== 工具方法 ==========

    /**
     * 发送一次流式对话，返回拼接后的正文；本地抛出的异常直接让用例失败
     */
    private static String stream(Model model, GenerateOptions options) {
        List<String> texts = AiChatUtils.streamText(model, MESSAGES, options).collectList().block(Duration.ofSeconds(20));
        return texts == null ? null : String.join("", texts);
    }

    /**
     * 按键值对构建思考参数，保留顺序；值可以是嵌套的 Map
     */
    private static Map<String, Object> reasoning(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    /**
     * 按请求体的型号找到记录的请求：并发或顺序不固定时，不按下标断言
     */
    private static RecordedRequest findByModel(List<RecordedRequest> requests, String model) {
        return requests.stream().filter(request -> model.equals(request.body().path("model").asText()))
                .findFirst().orElseThrow(() -> new AssertionError("没有型号为 " + model + " 的请求：" + requests));
    }

    /**
     * 启动本机临时端口的 Anthropic Messages 流式接口：记录请求，固定返回文本 ok
     */
    private static HttpServer startAnthropicServer(List<RecordedRequest> requests) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
            Map<String, String> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values.get(0)));
            requests.add(new RecordedRequest(exchange.getRequestURI().getPath(), headers,
                    OBJECT_MAPPER.readTree(new String(body, StandardCharsets.UTF_8))));
            String sse = event("message_start", "{\"type\":\"message_start\",\"message\":{\"id\":\"msg_1\",\"type\":\"message\","
                    + "\"role\":\"assistant\",\"model\":\"stub\",\"content\":[],\"stop_reason\":null,\"stop_sequence\":null,"
                    + "\"usage\":{\"input_tokens\":3,\"output_tokens\":0}}}")
                    + event("content_block_start", "{\"type\":\"content_block_start\",\"index\":0,"
                    + "\"content_block\":{\"type\":\"text\",\"text\":\"\"}}")
                    + event("content_block_delta", "{\"type\":\"content_block_delta\",\"index\":0,"
                    + "\"delta\":{\"type\":\"text_delta\",\"text\":\"ok\"}}")
                    + event("content_block_stop", "{\"type\":\"content_block_stop\",\"index\":0}")
                    + event("message_delta", "{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\","
                    + "\"stop_sequence\":null},\"usage\":{\"output_tokens\":1}}")
                    + event("message_stop", "{\"type\":\"message_stop\"}");
            byte[] response = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        return server;
    }

    /**
     * 拼一条 SSE 事件
     */
    private static String event(String name, String data) {
        return "event: " + name + "\ndata: " + data + "\n\n";
    }

    /**
     * Anthropic 本机接口记录的请求
     *
     * @param path    请求路径
     * @param headers 请求 Header，名称小写
     * @param body    请求体
     */
    @Value
    @Accessors(fluent = true)
    private static class RecordedRequest {

        String path;
        Map<String, String> headers;
        JsonNode body;

        String header(String name) {
            return headers.get(name);
        }

    }

    /**
     * 记录请求的传输层：流式请求直接结束，不发网络请求
     */
    private static class RecordingHttpTransport implements HttpTransport {

        private final List<HttpRequest> requests = new CopyOnWriteArrayList<>();

        @Override
        public HttpResponse execute(HttpRequest request) {
            throw new UnsupportedOperationException("单测只记录流式请求");
        }

        @Override
        public Flux<String> stream(HttpRequest request) {
            requests.add(request);
            return Flux.empty();
        }

        @Override
        public void close() {
        }

    }

}
