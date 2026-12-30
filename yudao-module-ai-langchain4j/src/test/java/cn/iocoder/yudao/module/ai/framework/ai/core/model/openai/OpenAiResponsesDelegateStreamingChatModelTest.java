package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import dev.langchain4j.model.openai.OpenAiResponsesChatResponseMetadata;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link OpenAiResponsesDelegateStreamingChatModel} 的单元测试类
 *
 * 原生客户端指向本机临时端口的 Responses 流式接口（{@link OpenAiResponsesStubServer}，SSE 由 {@link OpenAiResponsesSseFixture}
 * 按官方事件格式拼接），核对实际发出的路径、Header 与请求体，以及响应经 SDK 解码后的思考增量、用量与输出项
 *
 * @author 芋道源码
 */
public class OpenAiResponsesDelegateStreamingChatModelTest {

    /**
     * JSON 解析器
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    /**
     * 等待结果的超时时间
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Test
    public void testChat_officialRequestAndReplay() throws Exception {
        // 准备参数：第一次响应 reasoning、正文、工具调用、reasoning、工具调用；第二次响应正文
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-5")
                        .reasoning("rs_1", "enc-1", "先查", "杭州")
                        .text("msg_1", "我来查一下")
                        .functionCall("fc_1", "call_1", "get_weather", "{\"city\":\"杭州\"}")
                        .reasoning("rs_2", "enc-2", "再查上海")
                        .functionCall("fc_2", "call_2", "get_weather", "{\"city\":\"上海\"}")
                        .completed(10, 4, 20, 8),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-5").text("msg_2", "都是晴天").completed(30, 0, 5, 0))) {
            OpenAiResponsesDelegateStreamingChatModel model = new OpenAiResponsesDelegateStreamingChatModel(
                    extraBody -> OpenAiResponsesDelegateStreamingChatModel.buildClient(server.url("/v1"), "fake-key",
                            ImmutableMap.of("X-Trace", "trace-1"), "gpt-5-mini", extraBody, TIMEOUT), false);
            Map<String, Object> customParameters = new HashMap<>();
            customParameters.put("text", ImmutableMap.of("verbosity", "low"));
            customParameters.put("store", true);
            customParameters.put("include", ImmutableList.of("file_search_call.results"));
            ChatRequestParameters parameters = OpenAiChatRequestParameters.builder().modelName("gpt-5")
                    .temperature(0.7).maxCompletionTokens(256).reasoningEffort("low")
                    .customParameters(customParameters).toolSpecifications(weatherTool()).build();
            List<ChatMessage> messages = new ArrayList<>();
            messages.add(SystemMessage.from("你是天气助手"));
            messages.add(UserMessage.from(TextContent.from("看图并查天气"), ImageContent.from("https://example.com/cat.png")));

            // 调用：第一次
            RecordingHandler first = new RecordingHandler();
            model.chat(ChatRequest.builder().messages(messages).parameters(parameters).build(), first);
            ChatResponse response = first.await();
            // 断言：请求发到 /v1/responses，Bearer 鉴权，自定义 Header 原样发送
            assertEquals(1, server.getRequests().size());
            OpenAiResponsesStubServer.RecordedRequest request = server.getRequests().get(0);
            assertEquals("/v1/responses", request.path());
            assertEquals("Bearer fake-key", request.header("authorization"));
            assertEquals("trace-1", request.header("x-trace"));
            // 断言：无状态调用，回传 reasoning 加密内容；思考参数追加的字段不能覆盖它们
            JsonNode body = request.body();
            assertEquals("gpt-5", body.path("model").asText());
            assertTrue(body.path("stream").asBoolean());
            assertFalse(body.path("store").asBoolean(true));
            assertEquals(1, body.path("include").size());
            assertEquals("reasoning.encrypted_content", body.path("include").path(0).asText());
            assertEquals("low", body.path("text").path("verbosity").asText());
            // 断言：gpt-5 不接受 temperature；max_completion_tokens 发送为 max_output_tokens；推理强度与摘要
            assertTrue(body.path("temperature").isMissingNode());
            assertEquals(256, body.path("max_output_tokens").asInt());
            assertEquals("low", body.path("reasoning").path("effort").asText());
            assertEquals("auto", body.path("reasoning").path("summary").asText());
            assertEquals("get_weather", body.path("tools").path(0).path("name").asText());
            // 断言：图片按 URL 发送为 input_image
            JsonNode userContent = body.path("input").path(1).path("content");
            assertEquals("input_text", userContent.path(0).path("type").asText());
            assertEquals("input_image", userContent.path(1).path("type").asText());
            assertEquals("https://example.com/cat.png", userContent.path(1).path("image_url").asText());
            // 断言：思考摘要、正文增量按到达顺序回调
            assertEquals(ImmutableList.of("先查", "杭州", "再查上海"), first.thinking);
            assertEquals(ImmutableList.of("我来查一下"), first.texts);
            // 断言：完整响应带全部工具调用与用量；全部输出项按原顺序挂在助手消息上，原始事件不再保留
            AiMessage aiMessage = response.aiMessage();
            assertEquals("我来查一下", aiMessage.text());
            assertEquals(2, aiMessage.toolExecutionRequests().size());
            assertEquals("call_1", aiMessage.toolExecutionRequests().get(0).id());
            assertEquals("call_2", aiMessage.toolExecutionRequests().get(1).id());
            assertEquals(Integer.valueOf(10), response.tokenUsage().inputTokenCount());
            assertEquals(Integer.valueOf(20), response.tokenUsage().outputTokenCount());
            assertTrue(CollUtil.isEmpty(((OpenAiResponsesChatResponseMetadata) response.metadata()).rawServerSentEvents()));
            assertNull(((OpenAiResponsesChatResponseMetadata) response.metadata()).rawHttpResponse());
            assertNull(aiMessage.attributes().get(OpenAiResponsesDelegateStreamingChatModel.ENCRYPTED_REASONING_KEY));
            List<OpenAiResponsesOutputItem> items = OpenAiResponsesDelegateStreamingChatModel.getOutputItems(aiMessage);
            assertEquals(5, items.size());
            assertOutputItem(items.get(0), OpenAiResponsesOutputItem.TYPE_REASONING, "rs_1");
            assertEquals("enc-1", items.get(0).getEncryptedContent());
            assertEquals("先查杭州", items.get(0).getSummary());
            assertOutputItem(items.get(1), OpenAiResponsesOutputItem.TYPE_MESSAGE, "msg_1");
            assertOutputItem(items.get(2), OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL, "fc_1");
            assertEquals("call_1", items.get(2).getCallId());
            assertOutputItem(items.get(3), OpenAiResponsesOutputItem.TYPE_REASONING, "rs_2");
            assertEquals("enc-2", items.get(3).getEncryptedContent());
            assertOutputItem(items.get(4), OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL, "fc_2");
            // 断言：加密内容不出现在 toString（日志）里
            assertFalse(aiMessage.toString().contains("enc-1"));
            assertFalse(response.toString().contains("enc-2"));

            // 调用：第二次，带上助手消息与两个工具结果续调
            messages.add(aiMessage);
            messages.add(ToolExecutionResultMessage.from(aiMessage.toolExecutionRequests().get(0), "晴"));
            messages.add(ToolExecutionResultMessage.from(aiMessage.toolExecutionRequests().get(1), "晴"));
            RecordingHandler second = new RecordingHandler();
            model.chat(ChatRequest.builder().messages(messages).parameters(parameters).build(), second);
            assertEquals("都是晴天", second.await().aiMessage().text());
            // 断言：输出项按原顺序回放，reasoning 带编号与加密内容，工具调用带原 call_id
            JsonNode input = server.getRequests().get(1).body().path("input");
            assertEquals(9, input.size());
            assertReasoningInput(input.path(2), "rs_1", "enc-1", "先查杭州");
            assertEquals("message", input.path(3).path("type").asText());
            assertEquals("assistant", input.path(3).path("role").asText());
            assertEquals("我来查一下", input.path(3).path("content").path(0).path("text").asText());
            assertFunctionCall(input.path(4), "function_call", "call_1");
            assertReasoningInput(input.path(5), "rs_2", "enc-2", "再查上海");
            assertFunctionCall(input.path(6), "function_call", "call_2");
            assertFunctionCall(input.path(7), "function_call_output", "call_1");
            assertFunctionCall(input.path(8), "function_call_output", "call_2");
            // 断言：编号的编码只在服务端使用，不会发给供应商
            assertFalse(server.getRequests().get(1).raw().contains("yudao-reasoning-id"));
        }
    }

    @Test
    public void testChat_azure() throws Exception {
        // 准备参数：Azure v1 接口地址，api-key 鉴权
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                OpenAiResponsesSseFixture.response("resp_1", "o4-mini").text("msg_1", "ok").completed(1, 0, 1, 0))) {
            OpenAiResponsesDelegateStreamingChatModel model = new OpenAiResponsesDelegateStreamingChatModel(
                    extraBody -> OpenAiResponsesDelegateStreamingChatModel.buildClient(server.url("/openai/v1"), null,
                            ImmutableMap.of("api-key", "azure-key"), "placeholder", extraBody, TIMEOUT), true);

            // 调用，并断言：没有部署名时拒绝，不发请求；默认请求参数没有型号
            assertThrows(IllegalArgumentException.class, () -> model.chat(ChatRequest.builder()
                    .messages(UserMessage.from("你好")).build(), new RecordingHandler()));
            assertNull(model.defaultRequestParameters().modelName());
            assertTrue(server.getRequests().isEmpty());
            // 调用：推理部署
            RecordingHandler handler = new RecordingHandler();
            model.chat(ChatRequest.builder().messages(UserMessage.from("你好")).parameters(OpenAiChatRequestParameters
                    .builder().modelName("o4-mini").temperature(1.0).maxCompletionTokens(64).build()).build(), handler);
            handler.await();
            // 断言：请求发到 {endpoint}/responses，不带 api-version；model 为部署名，温度原样发送，推理模型请求摘要
            assertEquals(1, server.getRequests().size());
            OpenAiResponsesStubServer.RecordedRequest request = server.getRequests().get(0);
            assertEquals("/openai/v1/responses", request.path());
            assertNull(request.query());
            assertEquals("azure-key", request.header("api-key"));
            assertNull(request.header("authorization"));
            assertEquals("o4-mini", request.body().path("model").asText());
            assertEquals(1.0, request.body().path("temperature").asDouble(), 1e-9);
            assertEquals(64, request.body().path("max_output_tokens").asInt());
            assertEquals("auto", request.body().path("reasoning").path("summary").asText());
            assertFalse(request.body().path("store").asBoolean(true));
        }
    }

    @Test
    public void testIsReasoningSummaryEnabled() {
        // 调用，并断言：指定强度时 none 以外都请求；未指定时按型号判断
        assertTrue(OpenAiResponsesDelegateStreamingChatModel.isReasoningSummaryEnabled("gpt-4.1", "low", false));
        assertFalse(OpenAiResponsesDelegateStreamingChatModel.isReasoningSummaryEnabled("gpt-5", "none", false));
        assertTrue(OpenAiResponsesDelegateStreamingChatModel.isReasoningSummaryEnabled("gpt-5-mini", null, false));
        assertFalse(OpenAiResponsesDelegateStreamingChatModel.isReasoningSummaryEnabled("gpt-4.1", null, false));
        assertFalse(OpenAiResponsesDelegateStreamingChatModel.isReasoningSummaryEnabled("my-deploy", null, true));
    }

    @Test
    public void testRewriteRequestBody() throws Exception {
        // 准备参数：一个带编号编码的 reasoning、一个格式不完整的、一个普通加密内容
        String body = "{\"model\":\"gpt-5\",\"store\":false,\"input\":["
                + "{\"type\":\"reasoning\",\"encrypted_content\":\"yudao-reasoning-id:rs_1|enc-1\",\"summary\":[]},"
                + "{\"type\":\"reasoning\",\"encrypted_content\":\"yudao-reasoning-id:broken\",\"summary\":[]},"
                + "{\"type\":\"reasoning\",\"encrypted_content\":\"enc-3\",\"summary\":[]}]}";
        Map<String, Object> extraBody = ImmutableMap.<String, Object>of("store", true, "model", "other",
                "service_tier", "flex");

        // 调用
        JsonNode result = OBJECT_MAPPER.readTree(OpenAiResponsesDelegateStreamingChatModel.rewriteRequestBody(body, extraBody));
        // 断言：编号拆开写回；格式不完整、普通加密内容原样；追加字段不覆盖无状态调用与型号
        assertEquals("rs_1", result.path("input").path(0).path("id").asText());
        assertEquals("enc-1", result.path("input").path(0).path("encrypted_content").asText());
        assertEquals("yudao-reasoning-id:broken", result.path("input").path(1).path("encrypted_content").asText());
        assertTrue(result.path("input").path(2).path("id").isMissingNode());
        assertFalse(result.path("store").asBoolean(true));
        assertEquals("gpt-5", result.path("model").asText());
        assertEquals("flex", result.path("service_tier").asText());
        // 断言：没有需要改写的内容时原样返回
        String plain = "{\"model\":\"gpt-5\"}";
        assertSame(plain, OpenAiResponsesDelegateStreamingChatModel.rewriteRequestBody(plain,
                Collections.<String, Object>emptyMap()));
    }

    @Test
    public void testBuildRequestMessages_toolCallsMismatch() {
        // 准备参数：输出项里的工具调用与助手消息的不一致
        OpenAiResponsesOutputItem call = new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL)
                .setCallId("call_1").setName("get_weather").setArguments("{}");
        AiMessage message = AiMessage.from(ToolExecutionRequest.builder().id("call_other").name("get_weather")
                .arguments("{}").build());
        AiMessage withItems = message.toBuilder().attributes(Collections.<String, Object>singletonMap(
                OpenAiResponsesDelegateStreamingChatModel.OUTPUT_ITEMS_KEY, Collections.singletonList(call))).build();

        // 调用
        List<ChatMessage> messages = OpenAiResponsesDelegateStreamingChatModel.buildRequestMessages(
                Collections.<ChatMessage>singletonList(withItems));
        // 断言：不一致时不按输出项回放，原样发送
        assertEquals(1, messages.size());
        assertSame(withItems, messages.get(0));
    }

    @Test
    public void testParseOutputItems_nullFields() {
        // 准备参数：字段为显式 null 或缺失；其后还有一条截断的事件
        String completed = "{\"type\":\"response.completed\",\"response\":{\"output\":["
                + "{\"type\":\"reasoning\",\"id\":\"rs_1\",\"encrypted_content\":null,\"summary\":[]},"
                + "{\"type\":\"reasoning\",\"id\":null,\"encrypted_content\":\"enc-2\",\"summary\":[{\"type\":\"summary_text\",\"text\":null}]},"
                + "{\"type\":\"message\",\"id\":\"msg_1\",\"content\":[{\"type\":\"output_text\",\"text\":null}]},"
                + "{\"type\":\"function_call\",\"id\":\"fc_1\",\"call_id\":null,\"name\":\"get_weather\",\"arguments\":\"{}\"},"
                + "{\"type\":\"function_call\",\"id\":\"fc_2\",\"call_id\":\"call_2\",\"name\":null,\"arguments\":\"{}\"},"
                + "{\"type\":\"function_call\",\"id\":\"fc_3\",\"call_id\":\"call_3\",\"name\":\"get_weather\",\"arguments\":null}]}}";
        OpenAiResponsesChatResponseMetadata metadata = OpenAiResponsesChatResponseMetadata.builder()
                .rawServerSentEvents(ImmutableList.of(new ServerSentEvent("response.completed", completed),
                        new ServerSentEvent(null, "{\"type\":\"response.output_text.delta\",\"delta\""))).build();

        // 调用
        List<OpenAiResponsesOutputItem> items = OpenAiResponsesDelegateStreamingChatModel.parseOutputItems(metadata);
        // 断言：null 不会成为字面量 "null"：没有密文的 reasoning、空正文、缺 call_id 或名称的调用不保存，缺省入参为 {}
        assertEquals(2, items.size());
        assertNull(items.get(0).getId());
        assertEquals("enc-2", items.get(0).getEncryptedContent());
        assertNull(items.get(0).getSummary());
        assertEquals("call_3", items.get(1).getCallId());
        assertEquals("{}", items.get(1).getArguments());
    }

    private static void assertOutputItem(OpenAiResponsesOutputItem item, String type, String id) {
        assertEquals(type, item.getType());
        assertEquals(id, item.getId());
    }

    static void assertReasoningInput(JsonNode item, String id, String encryptedContent, String summary) {
        assertEquals("reasoning", item.path("type").asText());
        assertEquals(id, item.path("id").asText());
        assertEquals(encryptedContent, item.path("encrypted_content").asText());
        assertEquals("summary_text", item.path("summary").path(0).path("type").asText());
        assertEquals(summary, item.path("summary").path(0).path("text").asText());
    }

    static void assertFunctionCall(JsonNode item, String type, String callId) {
        assertEquals(type, item.path("type").asText());
        assertEquals(callId, item.path("call_id").asText());
    }

    private static ToolSpecification weatherTool() {
        return ToolSpecification.builder().name("get_weather").description("查询天气")
                .parameters(JsonObjectSchema.builder().addStringProperty("city").required("city").build()).build();
    }

    /**
     * 记录增量与完整响应的回调
     */
    static class RecordingHandler implements StreamingChatResponseHandler {

        /**
         * 收到的文本片段
         */
        final List<String> texts = new CopyOnWriteArrayList<>();
        /**
         * 收到的思考片段
         */
        final List<String> thinking = new CopyOnWriteArrayList<>();
        /**
         * 收到的异常
         */
        final List<Throwable> errors = new CopyOnWriteArrayList<>();
        /**
         * 最终结果
         */
        final CompletableFuture<ChatResponse> future = new CompletableFuture<>();

        @Override
        public void onPartialResponse(String partialResponse) {
            texts.add(partialResponse);
        }

        @Override
        public void onPartialThinking(PartialThinking partialThinking) {
            thinking.add(partialThinking.text());
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            future.complete(completeResponse);
        }

        @Override
        public void onError(Throwable error) {
            errors.add(error);
            future.completeExceptionally(error);
        }

        ChatResponse await() throws Exception {
            return future.get(TIMEOUT.getSeconds(), TimeUnit.SECONDS);
        }

    }

}
