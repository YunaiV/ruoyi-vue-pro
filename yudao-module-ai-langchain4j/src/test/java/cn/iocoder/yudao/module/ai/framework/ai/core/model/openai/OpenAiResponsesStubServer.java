package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.io.IoUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 本机临时端口的 OpenAI Responses 流式接口桩：记录实际收到的请求，按顺序返回给定的 SSE 内容（用完后重复最后一个）
 *
 * SSE 内容一般由 {@link OpenAiResponsesSseFixture} 拼接；也可以传入不完整的内容，模拟中转截断
 *
 * @author 芋道源码
 */
public class OpenAiResponsesStubServer implements AutoCloseable {

    /**
     * JSON 解析器
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final HttpServer server;
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();

    private OpenAiResponsesStubServer(String... responses) throws IOException {
        ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
        Collections.addAll(queue, responses);
        String last = responses[responses.length - 1];
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String raw = new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8);
            Map<String, String> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values.get(0)));
            requests.add(new RecordedRequest(exchange.getRequestURI().getRawPath(), exchange.getRequestURI().getRawQuery(),
                    headers, raw, OBJECT_MAPPER.readTree(raw)));
            String content = queue.poll();
            byte[] response = (content != null ? content : last).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
    }

    /**
     * 启动桩
     *
     * @param responses 依次返回的 SSE 内容
     * @return 桩
     */
    public static OpenAiResponsesStubServer start(String... responses) throws IOException {
        return new OpenAiResponsesStubServer(responses);
    }

    /**
     * 接口地址：http://127.0.0.1:{端口}{path}
     */
    public String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    public List<RecordedRequest> getRequests() {
        return requests;
    }

    @Override
    public void close() {
        server.stop(0);
    }

    /**
     * 实际收到的请求
     */
    public static class RecordedRequest {

        /**
         * 请求路径
         */
        private final String path;
        /**
         * 查询参数
         */
        private final String query;
        /**
         * 请求头
         */
        private final Map<String, String> headers;
        /**
         * 请求内容的原文
         */
        private final String raw;
        /**
         * 解析后的请求内容
         */
        private final JsonNode body;

        RecordedRequest(String path, String query, Map<String, String> headers, String raw, JsonNode body) {
            this.path = path;
            this.query = query;
            this.headers = headers;
            this.raw = raw;
            this.body = body;
        }

        public String path() {
            return path;
        }

        public String query() {
            return query;
        }

        /**
         * @param name Header 名称，小写
         */
        public String header(String name) {
            return headers.get(name);
        }

        public String raw() {
            return raw;
        }

        public JsonNode body() {
            return body;
        }

    }

}
