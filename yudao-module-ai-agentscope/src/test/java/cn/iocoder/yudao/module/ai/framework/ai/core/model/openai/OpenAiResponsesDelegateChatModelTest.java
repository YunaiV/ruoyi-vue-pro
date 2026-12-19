package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolChoice;
import io.agentscope.core.model.ToolSchema;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link OpenAiResponsesDelegateChatModel} 的单元测试：请求发到本机临时端口，返回模拟的 Responses SSE，经 openai-java 真实编解码
 *
 * @author 芋道源码
 */
public class OpenAiResponsesDelegateChatModelTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final String API_KEY = "sk-test";
    private static final List<ToolSchema> TOOLS = ImmutableList.of(ToolSchema.builder().name("get_weather")
            .description("查询天气").parameters(ImmutableMap.<String, Object>of("type", "object",
                    "properties", ImmutableMap.of("city", ImmutableMap.of("type", "string")))).build());

    @Test
    public void testStream_request() throws Exception {
        // 准备参数：推理摘要分两段下发，之后是正文，结束时带用量（含缓存、推理 Token）
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-5").reasoning("rs_1", null, "先查", "天气")
                        .text("msg_1", "杭州", "晴").completed(100, 40, 20, 8))) {
            OpenAiResponsesDelegateChatModel model = OpenAiResponsesDelegateChatModel.build(server.url("/v1"), API_KEY,
                    ImmutableMap.of("X-Trace", "trace-1"), "gpt-5-mini", false);
            // 思考参数：reasoning 对象的 effort、扩展可发送的顶层键
            GenerateOptions options = GenerateOptions.builder().modelName("gpt-5").temperature(0.7).maxTokens(128)
                    .toolChoice(new ToolChoice.Specific("get_weather"))
                    .additionalBodyParams(ImmutableMap.<String, Object>of("reasoning", ImmutableMap.of("effort", "low"),
                            "prompt_cache_key", "session-1")).build();

            // 调用
            List<ChatResponse> chunks = model.stream(ImmutableList.of(AiChatUtils.buildSystemMsg("你是助手"),
                    AiChatUtils.buildUserMsg("杭州天气")), TOOLS, options).collectList().block(TIMEOUT);
            // 断言：请求路径、鉴权与自定义 Header
            assertEquals(1, server.getRequests().size());
            OpenAiResponsesStubServer.RecordedRequest request = server.getRequests().get(0);
            assertEquals("/v1/responses", request.path());
            assertNull(request.query());
            assertEquals(Collections.singletonList("Bearer " + API_KEY), request.headers("authorization"));
            assertEquals(Collections.singletonList("trace-1"), request.headers("x-trace"));
            // 断言：无状态流式调用；推理型号去掉 temperature，最大输出 Token 以 max_output_tokens 发送
            JsonNode body = request.body();
            assertEquals("gpt-5", body.path("model").asText());
            assertFalse(body.path("store").asBoolean(true));
            assertTrue(body.path("stream").asBoolean());
            assertTrue(body.path("temperature").isMissingNode());
            assertEquals(128, body.path("max_output_tokens").asInt());
            // 断言：reasoning 对象的 effort 并入推理强度，并请求推理摘要；扩展可发送的顶层键原样发送
            assertEquals("low", body.path("reasoning").path("effort").asText());
            assertEquals("auto", body.path("reasoning").path("summary").asText());
            assertEquals("session-1", body.path("prompt_cache_key").asText());
            // 断言：工具与指定工具
            assertEquals("function", body.path("tools").path(0).path("type").asText());
            assertEquals("get_weather", body.path("tools").path(0).path("name").asText());
            assertEquals("get_weather", body.path("tool_choice").path("name").asText());
            assertEquals("system", body.path("input").path(0).path("role").asText());
            assertEquals("user", body.path("input").path(1).path("role").asText());

            // 断言：推理摘要以 ThinkingBlock 返回，正文按增量返回；用量含缓存、推理 Token
            assertNotNull(chunks);
            assertEquals("先查天气", getThinking(chunks));
            assertEquals("杭州晴", getText(chunks));
            ChatUsage usage = chunks.get(chunks.size() - 1).getUsage();
            assertNotNull(usage);
            assertEquals(100, usage.getInputTokens());
            assertEquals(20, usage.getOutputTokens());
            assertEquals(40, usage.getCachedTokens());
            assertEquals(8, usage.getReasoningTokens());
        }
    }

    @Test
    public void testStream_toolContinuation() throws Exception {
        // 准备参数：第一次返回推理摘要（没有加密内容）与工具调用，第二次返回正文
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-5").reasoning("rs_1", null, "需要查天气")
                        .functionCall("fc_1", "call_1", "get_weather", "{\"city\":\"杭州\"}").completed(50, 0, 10, 5),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-5").text("msg_2", "杭州晴").completed(80, 0, 5, 0))) {
            OpenAiResponsesDelegateChatModel model = OpenAiResponsesDelegateChatModel.build(server.url("/v1"), API_KEY,
                    null, "gpt-5-mini", false);
            GenerateOptions options = GenerateOptions.builder().modelName("gpt-5").build();
            Msg userMessage = AiChatUtils.buildUserMsg("杭州天气");

            // 调用：第一次请求，取模型的推理摘要与工具调用
            List<ChatResponse> chunks = model.stream(ImmutableList.of(userMessage), TOOLS, options)
                    .collectList().block(TIMEOUT);
            assertNotNull(chunks);
            assertEquals("需要查天气", getThinking(chunks));
            List<ToolUseBlock> toolCalls = new ArrayList<>();
            for (ChatResponse chunk : chunks) {
                for (ContentBlock block : CollUtil.emptyIfNull(chunk.getContent())) {
                    if (block instanceof ToolUseBlock) {
                        toolCalls.add((ToolUseBlock) block);
                    }
                }
            }
            assertEquals(1, toolCalls.size());
            assertEquals("call_1", toolCalls.get(0).getId());
            assertEquals("get_weather", toolCalls.get(0).getName());
            String arguments = toolCalls.get(0).getContent();
            assertEquals("{\"city\":\"杭州\"}", arguments);
            // 调用：带工具结果续答；助手消息与 ReActAgent 聚合后的一致：推理摘要（没有加密内容）+ 解析好入参的工具调用
            Msg assistantMessage = Msg.builder().role(MsgRole.ASSISTANT).name("assistant").content(ImmutableList.<ContentBlock>of(
                    ThinkingBlock.builder().thinking(getThinking(chunks)).build(),
                    ToolUseBlock.builder().id("call_1").name("get_weather")
                            .input(AiAskQuestionUtils.parseArguments(arguments)).content(arguments).build())).build();
            Msg toolMessage = Msg.builder().role(MsgRole.TOOL).name("get_weather").content(ToolResultBlock.of("call_1",
                    "get_weather", TextBlock.builder().text("晴 25℃").build())).build();
            List<String> texts = AiChatUtils.streamText(model, ImmutableList.of(userMessage, assistantMessage, toolMessage),
                    options).collectList().block(TIMEOUT);
            assertEquals("杭州晴", String.join("", texts));

            // 断言：续答请求按原 call_id 回放工具调用与结果；没有加密内容的推理摘要不回放（扩展遇到会报错）
            assertEquals(2, server.getRequests().size());
            List<String> types = new ArrayList<>();
            for (JsonNode item : server.getRequests().get(1).body().path("input")) {
                types.add(item.hasNonNull("role") ? item.path("role").asText() : item.path("type").asText());
                if ("function_call".equals(item.path("type").asText())) {
                    assertEquals("call_1", item.path("call_id").asText());
                    assertEquals("get_weather", item.path("name").asText());
                    assertEquals("{\"city\":\"杭州\"}", item.path("arguments").asText());
                } else if ("function_call_output".equals(item.path("type").asText())) {
                    assertEquals("call_1", item.path("call_id").asText());
                    assertTrue(item.path("output").toString().contains("晴 25℃"), item.toString());
                }
            }
            assertEquals(ImmutableList.of("user", "function_call", "function_call_output"),
                    types.subList(types.size() - 3, types.size()));
            assertFalse(types.contains("reasoning"), String.valueOf(types));
        }
    }

    @Test
    public void testStream_contextLengthExceeded() throws Exception {
        // 准备参数：HTTP 400，结构化错误码为超窗
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.startError(400, "{\"error\":{\"message\":"
                + "\"Your input exceeds the context window of this model.\",\"type\":\"invalid_request_error\","
                + "\"param\":\"input\",\"code\":\"context_length_exceeded\"}}")) {
            OpenAiResponsesDelegateChatModel model = OpenAiResponsesDelegateChatModel.build(server.url("/v1"), API_KEY,
                    null, "gpt-5-mini", false);

            // 调用
            RuntimeException e = assertThrows(RuntimeException.class, () -> AiChatUtils.streamText(model,
                    ImmutableList.of(AiChatUtils.buildUserMsg("你好")), GenerateOptions.builder().modelName("gpt-4.1").build())
                    .collectList().block(TIMEOUT));
            // 断言：按 openai-java 解析的错误码识别为输入超窗，不按文案推断
            assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, e), String.valueOf(e));
            assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.AZURE, e));
        }
    }

    @Test
    public void testStream_truncated() throws Exception {
        // 准备参数：两次响应都没有 response.completed，服务端正常关闭连接：第一次截断在正文之后，第二次截断在工具调用之后
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-5").text("msg_1", "杭州", "晴").truncated(),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-5").text("msg_2", "先查")
                        .functionCall("fc_1", "call_1", "get_weather", "{\"city\":\"杭州\"}").truncated())) {
            OpenAiResponsesDelegateChatModel model = OpenAiResponsesDelegateChatModel.build(server.url("/v1"), API_KEY,
                    null, "gpt-5-mini", false);
            GenerateOptions options = GenerateOptions.builder().modelName("gpt-5").build();

            // 调用，并断言：已下发的增量照常返回，流结束时报错，不按成功处理（正文、工具调用都不会被当作完整结果）
            List<ChatResponse> chunks = new ArrayList<>();
            IllegalStateException textError = assertThrows(IllegalStateException.class, () -> model.stream(
                    ImmutableList.of(AiChatUtils.buildUserMsg("杭州天气")), TOOLS, options).doOnNext(chunks::add)
                    .then().block(TIMEOUT));
            assertTrue(textError.getMessage().contains("终态事件"), textError.getMessage());
            assertEquals("杭州晴", getText(chunks));
            IllegalStateException toolError = assertThrows(IllegalStateException.class, () -> model.stream(
                    ImmutableList.of(AiChatUtils.buildUserMsg("杭州天气")), TOOLS, options).collectList().block(TIMEOUT));
            assertTrue(toolError.getMessage().contains("终态事件"), toolError.getMessage());
            // 断言：截断不重试，各只发出一次请求
            assertEquals(2, server.getRequests().size());
        }
    }

    @Test
    public void testBuildResponsesOptions_sampling() {
        // 准备参数
        OpenAiResponsesDelegateChatModel openAi = buildModel(false);
        OpenAiResponsesDelegateChatModel azure = buildModel(true);

        // 断言：官方推理型号去掉 temperature 时，top_p 一起去掉；非推理型号原样保留
        GenerateOptions reasoning = openAi.buildResponsesOptions(GenerateOptions.builder().modelName("gpt-5")
                .temperature(0.7).topP(0.9).build());
        assertNull(reasoning.getTemperature());
        assertNull(reasoning.getTopP());
        GenerateOptions plain = openAi.buildResponsesOptions(GenerateOptions.builder().modelName("gpt-4.1")
                .temperature(0.7).topP(0.9).build());
        assertEquals(Double.valueOf(0.7), plain.getTemperature());
        assertEquals(Double.valueOf(0.9), plain.getTopP());
        // 断言：Azure 自定义部署名，推理强度写在 reasoning 对象里（AiChatUtils 读不到）时，不发送采样参数，推理强度照常发送
        GenerateOptions objectEffort = azure.buildResponsesOptions(GenerateOptions.builder().modelName("my-deploy")
                .temperature(0.3).topP(0.9).additionalBodyParams(ImmutableMap.<String, Object>of("reasoning",
                        ImmutableMap.of("effort", "high"))).build());
        assertNull(objectEffort.getTemperature());
        assertNull(objectEffort.getTopP());
        assertEquals("high", objectEffort.getReasoningEffort());
        // 断言：Azure 顶层 reasoning_effort、已知推理模型 ID 的部署，已由 AiChatUtils 按 Azure 语义决定，原样发送
        GenerateOptions topEffort = azure.buildResponsesOptions(GenerateOptions.builder().modelName("my-deploy")
                .temperature(0.3).reasoningEffort("high").build());
        assertEquals(Double.valueOf(0.3), topEffort.getTemperature());
        GenerateOptions knownModel = azure.buildResponsesOptions(GenerateOptions.builder().modelName("gpt-6-astra")
                .temperature(0.3).additionalBodyParams(ImmutableMap.<String, Object>of("reasoning",
                        ImmutableMap.of("effort", "high"))).build());
        assertEquals(Double.valueOf(0.3), knownModel.getTemperature());
    }

    @Test
    public void testBuildResponsesOptions_reasoningSummary() {
        // 准备参数
        OpenAiResponsesDelegateChatModel openAi = buildModel(false);
        OpenAiResponsesDelegateChatModel azure = buildModel(true);

        // 断言：默认会推理的官方型号请求摘要；非推理型号、推理强度为 none 时不请求（没有任何请求体参数），temperature 原样保留
        // GenerateOptions 把置空的请求体参数读成空 Map，按「为空」断言
        assertEquals("auto", getBodyParam(openAi, GenerateOptions.builder().modelName("gpt-5-2025-08-07").build(),
                "reasoning.summary"));
        GenerateOptions plain = openAi.buildResponsesOptions(GenerateOptions.builder().modelName("gpt-4.1")
                .temperature(0.5).build());
        assertTrue(CollUtil.isEmpty(plain.getAdditionalBodyParams()), String.valueOf(plain.getAdditionalBodyParams()));
        assertNull(plain.getReasoningEffort());
        assertEquals(Double.valueOf(0.5), plain.getTemperature());
        GenerateOptions none = openAi.buildResponsesOptions(GenerateOptions.builder().modelName("gpt-5.1")
                .reasoningEffort("none").build());
        assertTrue(CollUtil.isEmpty(none.getAdditionalBodyParams()), String.valueOf(none.getAdditionalBodyParams()));
        assertEquals("none", none.getReasoningEffort());
        // 断言：已配置摘要时以配置为准；reasoning.字段 的写法同样转换
        assertEquals("detailed", getBodyParam(openAi, GenerateOptions.builder().modelName("gpt-5")
                .additionalBodyParams(ImmutableMap.<String, Object>of("reasoning.summary", "detailed")).build(), "reasoning.summary"));
        // 断言：Azure 只对已知推理模型 ID 的部署请求摘要，自定义别名不请求，temperature 由 Azure 语义决定、原样发送
        assertEquals("auto", getBodyParam(azure, GenerateOptions.builder().modelName("o3-mini").build(), "reasoning.summary"));
        GenerateOptions alias = azure.buildResponsesOptions(GenerateOptions.builder().modelName("my-deploy")
                .temperature(0.3).build());
        assertTrue(CollUtil.isEmpty(alias.getAdditionalBodyParams()), String.valueOf(alias.getAdditionalBodyParams()));
        assertEquals(Double.valueOf(0.3), alias.getTemperature());
    }

    @Test
    public void testBuildResponsesOptions_unsupportedParam() {
        // 准备参数
        OpenAiResponsesDelegateChatModel model = buildModel(false);

        // 调用，并断言：扩展发不出的键直接报错，不静默丢弃
        for (Map<String, Object> params : ImmutableList.<Map<String, Object>>of(
                ImmutableMap.<String, Object>of("enable_thinking", true),
                ImmutableMap.<String, Object>of("store", true),
                ImmutableMap.<String, Object>of("previous_response_id", "resp_1"),
                ImmutableMap.<String, Object>of("reasoning", ImmutableMap.of("budget_tokens", 1024)))) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> model.buildResponsesOptions(
                    GenerateOptions.builder().modelName("gpt-5").additionalBodyParams(params).build()));
            assertTrue(e.getMessage().contains("OpenAI Responses 不支持思考参数"), e.getMessage());
        }
        // 调用，并断言：reasoning.effort 与 reasoning_effort 不一致时报错，一致时可以
        assertThrows(IllegalArgumentException.class, () -> model.buildResponsesOptions(GenerateOptions.builder()
                .modelName("gpt-5").reasoningEffort("high")
                .additionalBodyParams(ImmutableMap.<String, Object>of("reasoning", ImmutableMap.of("effort", "low"))).build()));
        assertEquals("high", model.buildResponsesOptions(GenerateOptions.builder().modelName("gpt-5").reasoningEffort("high")
                .additionalBodyParams(ImmutableMap.<String, Object>of("reasoning", ImmutableMap.of("effort", "high"))).build())
                .getReasoningEffort());
    }

    @Test
    public void testBuildRequestMessages() {
        // 准备参数：助手消息依次是没有加密内容的推理摘要、带加密内容的推理、正文；用户消息不处理
        ThinkingBlock summary = ThinkingBlock.builder().thinking("摘要").build();
        ThinkingBlock encrypted = ThinkingBlock.builder().thinking("")
                .metadata(Collections.<String, Object>singletonMap(OpenAiResponsesDelegateChatModel.ENCRYPTED_REASONING_KEY, "enc-1"))
                .build();
        TextBlock text = TextBlock.builder().text("正文").build();
        Msg assistant = Msg.builder().role(MsgRole.ASSISTANT).name("assistant")
                .content(ImmutableList.<ContentBlock>of(summary, encrypted, text)).build();
        Msg plainAssistant = AiChatUtils.buildAssistantMsg("你好");
        Msg user = AiChatUtils.buildUserMsg("你好");

        // 调用
        List<Msg> messages = OpenAiResponsesDelegateChatModel.buildRequestMessages(ImmutableList.of(user, plainAssistant, assistant));
        // 断言：只去掉没有加密内容的 ThinkingBlock，带加密内容的由扩展按 reasoning 输入项回放；其它消息原样保留
        assertSame(user, messages.get(0));
        assertSame(plainAssistant, messages.get(1));
        assertEquals(ImmutableList.of(encrypted, text), messages.get(2).getContent());
    }

    @Test
    public void testStream_azureRequireDeployment() throws Exception {
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                OpenAiResponsesSseFixture.response("resp_1", "my-deploy").text("msg_1", "ok").completed(1, 0, 1, 0))) {
            // 准备参数
            OpenAiResponsesDelegateChatModel model = OpenAiResponsesDelegateChatModel.build(server.url("/openai/v1"),
                    API_KEY, ImmutableMap.of("api-key", API_KEY), "default", true);

            // 调用，并断言：请求没有部署名时拒绝，不发出请求
            assertThrows(IllegalArgumentException.class, () -> AiChatUtils.streamText(model,
                    ImmutableList.of(AiChatUtils.buildUserMsg("你好")), null).collectList().block(TIMEOUT));
            assertThrows(IllegalArgumentException.class, () -> AiChatUtils.streamText(model,
                    ImmutableList.of(AiChatUtils.buildUserMsg("你好")), GenerateOptions.builder().modelName(" ").build())
                    .collectList().block(TIMEOUT));
            assertTrue(server.getRequests().isEmpty());
        }
    }

    // ========== 工具方法 ==========

    private static OpenAiResponsesDelegateChatModel buildModel(boolean azure) {
        return OpenAiResponsesDelegateChatModel.build("http://127.0.0.1:1/v1", API_KEY, null, "gpt-5-mini", azure);
    }

    private static Object getBodyParam(OpenAiResponsesDelegateChatModel model, GenerateOptions options, String key) {
        Map<String, Object> params = model.buildResponsesOptions(options).getAdditionalBodyParams();
        return params != null ? params.get(key) : null;
    }

    private static String getThinking(List<ChatResponse> chunks) {
        StringBuilder text = new StringBuilder();
        for (ChatResponse chunk : chunks) {
            String reasoning = AiChatUtils.getChatResponseReasoningContent(chunk);
            if (reasoning != null) {
                text.append(reasoning);
            }
        }
        return text.toString();
    }

    private static String getText(List<ChatResponse> chunks) {
        StringBuilder text = new StringBuilder();
        for (ChatResponse chunk : chunks) {
            String content = AiChatUtils.getChatResponseContent(chunk);
            if (content != null) {
                text.append(content);
            }
        }
        return text.toString();
    }

}
