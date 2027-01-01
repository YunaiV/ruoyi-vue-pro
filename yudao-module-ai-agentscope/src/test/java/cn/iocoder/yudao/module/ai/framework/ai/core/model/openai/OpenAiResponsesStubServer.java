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
 * 本机临时端口的 OpenAI Responses 流式接口桩：记录实际收到的请求，按顺序返回给定的 SSE 内容（用完后重复最后一个），
 * 经 openai-java 真实编解码
 *
 * SSE 内容一般由 {@link OpenAiResponsesSseFixture} 拼接；也可以返回 HTTP 错误，见 {@link #startError(int, String)}
 *
 * @author 芋道源码
 */
public class OpenAiResponsesStubServer implements AutoCloseable {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final HttpServer server;
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();

    private OpenAiResponsesStubServer(int status, String contentType, String... responses) throws IOException {
        ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
        Collections.addAll(queue, responses);
        String last = responses[responses.length - 1];
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String raw = new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8);
            Map<String, List<String>> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values));
            requests.add(new RecordedRequest(exchange.getRequestURI().getRawPath(), exchange.getRequestURI().getRawQuery(),
                    headers, OBJECT_MAPPER.readTree(raw)));
            String content = queue.poll();
            byte[] response = (content != null ? content : last).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(status, response.length);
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
        return new OpenAiResponsesStubServer(200, "text/event-stream", responses);
    }

    /**
     * 启动固定返回 HTTP 错误的桩
     *
     * @param status 状态码
     * @param body   JSON 响应体
     * @return 桩
     */
    public static OpenAiResponsesStubServer startError(int status, String body) throws IOException {
        return new OpenAiResponsesStubServer(status, "application/json", body);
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

        private final String path;
        private final String query;
        private final Map<String, List<String>> headers;
        private final JsonNode body;

        RecordedRequest(String path, String query, Map<String, List<String>> headers, JsonNode body) {
            this.path = path;
            this.query = query;
            this.headers = headers;
            this.body = body;
        }

        /**
         * 请求路径原文（未解码）
         */
        public String path() {
            return path;
        }

        /**
         * 查询参数原文，没有时为 null
         */
        public String query() {
            return query;
        }

        /**
         * @param name Header 名称，小写
         * @return 全部值；没有时为 null
         */
        public List<String> headers(String name) {
            return headers.get(name);
        }

        public JsonNode body() {
            return body;
        }

    }

}
