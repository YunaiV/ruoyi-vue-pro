package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.nacos.api.ai.model.a2a.AgentCapabilities;
import com.alibaba.nacos.api.ai.model.a2a.AgentCardDetailInfo;
import com.alibaba.nacos.api.ai.model.a2a.AgentInterface;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link AiA2aClient} 的本地 JSON-RPC 协议测试
 *
 * @author 芋道源码
 */
@Timeout(20)
public class AiA2aClientTest {

    @Test
    public void testSend_message() throws IOException {
        checkSend(false);
    }

    @Test
    public void testSend_stream() throws IOException {
        checkSend(true);
    }

    @Test
    public void testNacosCard() throws Exception {
        AgentCardDetailInfo card = new AgentCardDetailInfo();
        card.setName("test");
        card.setDescription("test");
        card.setVersion("1");
        AgentCapabilities capabilities = new AgentCapabilities();
        capabilities.setStreaming(true);
        card.setCapabilities(capabilities);
        AgentInterface endpoint = new AgentInterface();
        endpoint.setUrl("http://127.0.0.1/rpc");
        endpoint.setProtocolBinding("JSONRPC");
        endpoint.setProtocolVersion("1.0");
        card.setSupportedInterfaces(Collections.singletonList(endpoint));

        assertEquals(endpoint.getUrl(), AiA2aNacosCardResolver.toAgentCard(card).supportedInterfaces().get(0).url());
    }

    @Test
    public void testRejectLegacyCard() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/card", exchange -> respond(exchange, "application/json",
                "{\"name\":\"old\",\"version\":\"1\",\"protocolVersion\":\"0.3.0\",\"capabilities\":{},"
                        + "\"url\":\"" + baseUrl + "/rpc\"}"));
        server.start();
        try {
            AiAgentDO.A2aConfig config = new AiAgentDO.A2aConfig().setType(1).setBaseUrl(baseUrl)
                    .setRelativeCardPath("/card");
            ServiceException error = assertThrows(ServiceException.class,
                    () -> AiA2aClient.send(config, "ctx", "hi", text -> {}, () -> {}));
            assertEquals("调用远端 A2A 智能体失败：远端未提供 A2A 1.0 JSON-RPC 接口", error.getMessage());
        } finally {
            server.stop(0);
        }
    }

    /** 使用真实 SDK 读取卡片并向本地服务发送请求，校验请求和返回的正文。 */
    private void checkSend(boolean streaming) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        AtomicReference<JsonObject> request = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        server.createContext("/card", exchange -> respond(exchange, "application/json",
                "{\"name\":\"test\",\"description\":\"test\",\"version\":\"1\",\"capabilities\":{\"streaming\":" + streaming
                        + "},\"defaultInputModes\":[\"text\"],\"defaultOutputModes\":[\"text\"],\"skills\":[],"
                        + "\"supportedInterfaces\":[{\"protocolBinding\":\"JSONRPC\",\"protocolVersion\":\"1.0\",\"url\":\""
                        + baseUrl + "/rpc\"}]}"));
        server.createContext("/rpc", exchange -> {
            JsonObject body = JsonParser.parseReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            request.set(body);
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String result = "{\"jsonrpc\":\"2.0\",\"id\":" + body.get("id")
                    + ",\"result\":{\"message\":{\"role\":\"ROLE_AGENT\",\"messageId\":\"reply\","
                    + "\"contextId\":\"ctx\",\"parts\":[{\"text\":\"你好\"}]}}}";
            respond(exchange, streaming ? "text/event-stream" : "application/json",
                    streaming ? "data: " + result + "\n\n" : result);
        });
        server.start();
        try {
            AiAgentDO.A2aConfig config = new AiAgentDO.A2aConfig().setType(1).setBaseUrl(baseUrl)
                    .setRelativeCardPath("/card").setAuthHeaders(Collections.singletonMap("Authorization", "Bearer test"));
            StringBuilder delta = new StringBuilder();
            String reply = AiA2aClient.send(config, "ctx", "hi", delta::append, () -> {});

            assertEquals("你好", reply);
            assertEquals(reply, delta.toString());
            assertEquals("Bearer test", auth.get());
            assertEquals(streaming ? "SendStreamingMessage" : "SendMessage", request.get().get("method").getAsString());
            JsonObject message = request.get().getAsJsonObject("params").getAsJsonObject("message");
            assertEquals("ctx", message.get("contextId").getAsString());
            assertEquals("hi", message.getAsJsonArray("parts").get(0).getAsJsonObject().get("text").getAsString());
        } finally {
            server.stop(0);
        }
    }

    /** 写入响应并释放连接。 */
    private static void respond(HttpExchange exchange, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(200, bytes.length);
        try (java.io.OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

}
