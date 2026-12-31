package cn.iocoder.yudao.module.ai.framework.ai.core.image;

import cn.hutool.core.io.IoUtil;
import com.sun.net.httpserver.HttpServer;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 绘图模型测试使用的本地桩服务：按顺序返回预置的响应，并记录收到的请求
 *
 * 使用 JDK 自带的 {@link HttpServer}，不会请求真实的平台接口
 *
 * @author 芋道源码
 */
public class ImageStubServer implements AutoCloseable {

    private final HttpServer server;
    private final Queue<StubResponse> responses = new ConcurrentLinkedQueue<>();
    private final List<StubRequest> requests = new CopyOnWriteArrayList<>();
    private final AtomicBoolean closed = new AtomicBoolean();

    public ImageStubServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.add(new StubRequest(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Accept"),
                    exchange.getRequestHeaders().getFirst("X-DashScope-Async"),
                    new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8)));
            StubResponse stub = responses.poll();
            if (stub == null) {
                stub = new StubResponse(500, "{\"message\":\"没有预置的响应\"}");
            }
            byte[] body = stub.getBody().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(stub.getStatus(), body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
    }

    /**
     * 追加一个响应
     */
    public ImageStubServer respond(int status, String body) {
        responses.add(new StubResponse(status, body));
        return this;
    }

    public String getBaseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public List<StubRequest> getRequests() {
        return requests;
    }

    /**
     * 关闭桩服务：可重复调用（用例中提前关闭，模拟不可达）
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            server.stop(0);
        }
    }

    @Data
    @AllArgsConstructor
    public static class StubResponse {

        /**
         * 响应状态码
         */
        private int status;
        /**
         * 响应内容
         */
        private String body;

    }

    @Data
    @AllArgsConstructor
    public static class StubRequest {

        /**
         * 请求方法
         */
        private String method;
        /**
         * 请求路径
         */
        private String path;
        /**
         * Authorization 请求头
         */
        private String authorization;
        /**
         * Accept 请求头
         */
        private String accept;
        /**
         * 异步调用的请求头
         */
        private String async;
        /**
         * 请求内容
         */
        private String body;

    }

}
