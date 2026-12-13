package cn.iocoder.yudao.module.ai1.service.requestlog.advisor;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.AiModelFactoryImpl;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogServiceImpl;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import cn.iocoder.yudao.module.ai1.util.AiUsageUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link AiRequestLogAdvisor} 的单元测试类
 *
 * 使用真实的 ChatClient（含 Spring AI 自动注册的工具调用循环）、OpenAI 对话模型与 {@link AiRequestLogServiceImpl}，
 * 本机 {@link HttpServer} 按请求顺序返回预设的响应（以 data: 开头的为 SSE，其余为同步 JSON），不请求外部模型；
 * 流式用量 chunk 与 OpenAI 一致，在结束 chunk 之后单独返回（choices 为空）
 *
 * @author 芋道源码
 */
public class AiRequestLogAdvisorTest {

    /**
     * 两轮使用相同的响应编号：按响应编号区分轮次时会互相覆盖，用于验证按模型调用次数分轮
     */
    private static final String RESPONSE_ID = "chatcmpl-same";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();
    private final AiRequestLogServiceImpl requestLogService = new AiRequestLogServiceImpl();

    private HttpServer server;
    private String baseUrl;
    private MockedStatic<SpringUtil> springUtil;
    /**
     * 收到的请求体
     */
    private final List<String> requests = new CopyOnWriteArrayList<>();
    /**
     * 按请求顺序返回的响应
     */
    private List<String> scriptedResponses;

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (InputStream in = exchange.getRequestBody()) {
                requests.add(new String(cn.hutool.core.io.IoUtil.readBytes(in), StandardCharsets.UTF_8));
            }
            String response = scriptedResponses.get(requests.size() - 1);
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type",
                    response.startsWith("data:") ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        // 对话模型创建时需要 ToolCallingManager
        springUtil = mockStatic(SpringUtil.class);
        springUtil.when(() -> SpringUtil.getBean(ToolCallingManager.class))
                .thenReturn(DefaultToolCallingManager.builder().build());
    }

    @AfterEach
    public void tearDown() {
        springUtil.close();
        server.stop(0);
    }

    // ========== ChatClient 流式 ==========

    @Test
    public void testStream_toolLoopTwoRoundsCacheRead() {
        // 准备参数：第一轮调用工具，缓存读取明确为 0；第二轮多个正文 chunk，缓存读取 9
        AtomicInteger toolCalls = new AtomicInteger();
        scriptedResponses = ImmutableList.of(toolCallRound(usage(10, 3, 0)),
                textRound(ImmutableList.of("你", "好"), usage(30, 3, 9)));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-tool-loop");
        AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO);

        // 调用
        List<ChatResponse> chunks = stream(advisor, probeTool(toolCalls));
        advisor.close();

        // 断言：正文不重复，工具执行 1 次、请求 2 次
        assertEquals("你好", content(chunks));
        assertEquals(1, toolCalls.get());
        assertEquals(2, requests.size());
        // 断言：按每轮原生用量累加（10 + 30、3 + 3），缓存读取 0 + 9；ToolCallingAdvisor 改写的累计用量、末尾修正 chunk 不重复计入
        assertEquals(40L, createReqDTO.getInputTokens());
        assertEquals(6L, createReqDTO.getOutputTokens());
        assertEquals(46L, createReqDTO.getTotalTokens());
        assertEquals(9L, createReqDTO.getCacheReadInputTokens());
    }

    @Test
    public void testStream_toolLoopLastRoundWithoutUsage() {
        // 准备参数：第二轮没有返回用量
        AtomicInteger toolCalls = new AtomicInteger();
        scriptedResponses = ImmutableList.of(toolCallRound(usage(10, 3, 4)), textRound(ImmutableList.of("你", "好"), null));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-tool-loop-missing");
        AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO);

        // 调用
        List<ChatResponse> chunks = stream(advisor, probeTool(toolCalls));
        advisor.close();

        // 断言：正文照常
        assertEquals("你好", content(chunks));
        assertEquals(2, requests.size());
        // 断言：只计第一轮；ToolCallingAdvisor 末尾重发的累计用量不当作第二轮再计一次
        assertEquals(10L, createReqDTO.getInputTokens());
        assertEquals(3L, createReqDTO.getOutputTokens());
        // 断言：第二轮已开始但没有用量，缓存读取不完整，不用第一轮的 4 覆盖整次结果
        assertNull(createReqDTO.getCacheReadInputTokens());
    }

    @Test
    public void testStream_plainCallMultipleUsageChunksInRound() {
        // 准备参数：没有工具，单轮；兼容厂商在每个正文 chunk 都带当前累计用量
        scriptedResponses = ImmutableList.of(sse(RESPONSE_ID, "{\"role\":\"assistant\",\"content\":\"你\"}", null, usage(30, 1, 9))
                + sse(RESPONSE_ID, "{\"content\":\"好\"}", null, usage(30, 3, 9))
                + sse(RESPONSE_ID, "{}", "stop", null)
                + "data: [DONE]\n\n");
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-plain");
        AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO);

        // 调用
        List<ChatResponse> chunks = stream(advisor, null);
        advisor.close();

        // 断言：同一轮的多个用量 chunk 只保留最新一份，不累加
        assertEquals("你好", content(chunks));
        assertEquals(1, requests.size());
        assertEquals(30L, createReqDTO.getInputTokens());
        assertEquals(3L, createReqDTO.getOutputTokens());
        assertEquals(9L, createReqDTO.getCacheReadInputTokens());
        assertEquals(RESPONSE_ID, createReqDTO.getResponseMetadata().get("id"));
    }

    @Test
    public void testStream_closeIgnoreLaterChunks() {
        // 准备参数：先完成一次普通调用
        scriptedResponses = ImmutableList.of(textRound(ImmutableList.of("你"), usage(30, 1, 9)), textRound(ImmutableList.of("好"), usage(100, 100, 0)));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-close");
        AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO);
        stream(advisor, null);

        // 调用：关闭后同一个 Advisor 再收到的轮次与 chunk
        advisor.close();
        List<ChatResponse> chunks = stream(advisor, null);

        // 断言：正文照常返回，但不再写入请求日志
        assertEquals("好", content(chunks));
        assertEquals(30L, createReqDTO.getInputTokens());
        assertEquals(1L, createReqDTO.getOutputTokens());
        assertEquals(9L, createReqDTO.getCacheReadInputTokens());
        assertEquals(1, createReqDTO.getRoundKeys().size());
    }

    // ========== ChatClient 同步 ==========

    @Test
    public void testCall_toolLoopTwoRoundsCacheRead() {
        // 准备参数：第一轮调用工具，缓存读取明确为 0；第二轮输出正文，缓存读取 9
        AtomicInteger toolCalls = new AtomicInteger();
        scriptedResponses = ImmutableList.of(completion(TOOL_CALL_MESSAGE, "tool_calls", usage(10, 3, 0)),
                completion(textMessage("你好"), "stop", usage(30, 3, 9)));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-call-tool-loop");

        // 调用
        ChatResponse response;
        try (AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO)) {
            response = call(advisor, probeTool(toolCalls));
        }

        // 断言：原输出保留，工具执行 1 次、请求 2 次
        assertEquals("你好", AiChatUtils.getChatResponseContent(response));
        assertEquals(1, toolCalls.get());
        assertEquals(2, requests.size());
        // 断言：外层是 ToolCallingAdvisor 累计后的用量，原生用量已丢失，不能用于采集
        Usage outerUsage = response.getMetadata().getUsage();
        assertEquals(40, outerUsage.getPromptTokens());
        assertNull(outerUsage.getNativeUsage());
        // 断言：按每轮原生用量累加，缓存读取 0 + 9
        assertEquals(40L, createReqDTO.getInputTokens());
        assertEquals(6L, createReqDTO.getOutputTokens());
        assertEquals(9L, createReqDTO.getCacheReadInputTokens());
    }

    @Test
    public void testCall_toolLoopLastRoundWithoutUsage() {
        // 准备参数：第二轮没有返回用量
        AtomicInteger toolCalls = new AtomicInteger();
        scriptedResponses = ImmutableList.of(completion(TOOL_CALL_MESSAGE, "tool_calls", usage(10, 3, 4)),
                completion(textMessage("你好"), "stop", null));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-call-missing");

        // 调用
        ChatResponse response;
        try (AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO)) {
            response = call(advisor, probeTool(toolCalls));
        }

        // 断言：只计第一轮，缓存读取不完整
        assertEquals("你好", AiChatUtils.getChatResponseContent(response));
        assertEquals(10L, createReqDTO.getInputTokens());
        assertEquals(3L, createReqDTO.getOutputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
    }

    // ========== 直接调用 ChatModel ==========

    @Test
    public void testDirectCall() {
        // 准备参数
        scriptedResponses = ImmutableList.of(completion(textMessage("草稿"), "stop", usage(12, 5, 2)));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-direct-call");

        // 调用
        ChatResponse response;
        try (AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO)) {
            response = advisor.call(chatModel(), prompt(null));
        }

        // 断言：原样返回模型响应，用量、缓存读取按原生用量记录
        assertEquals("草稿", AiChatUtils.getChatResponseContent(response));
        assertEquals(12L, createReqDTO.getInputTokens());
        assertEquals(5L, createReqDTO.getOutputTokens());
        assertEquals(2L, createReqDTO.getCacheReadInputTokens());
        assertEquals(ImmutableList.of("round:1"), ImmutableList.copyOf(createReqDTO.getRoundKeys()));
    }

    @Test
    public void testDirectCall_withoutUsage() {
        // 准备参数：同步响应没有 usage
        scriptedResponses = ImmutableList.of(completion(textMessage("草稿"), "stop", null));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-direct-call-missing");

        // 调用
        try (AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO)) {
            advisor.call(chatModel(), prompt(null));
        }

        // 断言：轮次已登记，用量、缓存读取未知
        assertNull(createReqDTO.getInputTokens());
        assertNull(createReqDTO.getOutputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
        assertEquals(1, createReqDTO.getRoundKeys().size());
    }

    @Test
    public void testDirectStream_collectBeforeDownstream() {
        // 准备参数
        scriptedResponses = ImmutableList.of(textRound(ImmutableList.of("你", "好"), usage(30, 3, 9)));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-direct-stream");
        AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO);
        AtomicReference<Long> inputTokensSeen = new AtomicReference<>();

        // 调用：下游收到用量 chunk 时，记录当时请求日志里的输入 Token
        List<ChatResponse> chunks = advisor.stream(chatModel(), prompt(null)).doOnNext(chunk -> {
            if (AiUsageUtils.isUsagePresent(chunk.getMetadata().getUsage())) {
                inputTokensSeen.set(createReqDTO.getInputTokens());
            }
        }).collectList().block(Duration.ofSeconds(30));
        advisor.close();

        // 断言：采集发生在下游处理之前
        assertNotNull(chunks);
        assertEquals("你好", content(chunks));
        assertEquals(30L, inputTokensSeen.get());
        assertEquals(30L, createReqDTO.getInputTokens());
        assertEquals(3L, createReqDTO.getOutputTokens());
        assertEquals(9L, createReqDTO.getCacheReadInputTokens());
    }

    @Test
    public void testDirectStream_closeDuringStream() {
        // 准备参数
        scriptedResponses = ImmutableList.of(textRound(ImmutableList.of("你", "好"), usage(30, 3, 9)));
        AiRequestLogCreateReqDTO createReqDTO = buildCreateReqDTO("req-direct-stream-close");
        AiRequestLogAdvisor advisor = new AiRequestLogAdvisor(requestLogService, createReqDTO);

        // 调用：下游收到第一个 chunk 后关闭采集（例如业务已取消并开始收尾）
        List<ChatResponse> chunks = advisor.stream(chatModel(), prompt(null))
                .doOnNext(chunk -> advisor.close()).collectList().block(Duration.ofSeconds(30));

        // 断言：正文不受影响；关闭后到达的用量 chunk 不再写入，用量、缓存读取未知
        assertNotNull(chunks);
        assertEquals("你好", content(chunks));
        assertNull(createReqDTO.getInputTokens());
        assertNull(createReqDTO.getCacheReadInputTokens());
        assertEquals(1, createReqDTO.getRoundKeys().size());
    }

    // ========== 辅助方法 ==========

    private AiRequestLogCreateReqDTO buildCreateReqDTO(String requestId) {
        AiModelDO model = new AiModelDO().setId(7L).setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("test-model");
        return requestLogService.buildCreateReqDTO(requestId, 100L, AiRequestLogBizTypeEnum.CHAT, 2001L, model);
    }

    private ChatModel chatModel() {
        return modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl);
    }

    /**
     * @param tool 工具，可以为空
     */
    private static Prompt prompt(ToolCallback tool) {
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder().model("test-model");
        if (tool != null) {
            options.toolCallbacks(tool);
        }
        return new Prompt(new UserMessage("当前消息"), options.build());
    }

    /**
     * 与 Session 运行时一致：ChatClient 流式调用，挂载请求日志 Advisor
     */
    private List<ChatResponse> stream(AiRequestLogAdvisor advisor, ToolCallback tool) {
        List<ChatResponse> chunks = ChatClient.create(chatModel()).prompt(prompt(tool)).advisors(advisor)
                .stream().chatResponse().collectList().block(Duration.ofSeconds(30));
        assertNotNull(chunks);
        return chunks;
    }

    /**
     * 与长期记忆一致：ChatClient 同步调用，挂载请求日志 Advisor
     */
    private ChatResponse call(AiRequestLogAdvisor advisor, ToolCallback tool) {
        return ChatClient.create(chatModel()).prompt(prompt(tool)).advisors(advisor).call().chatResponse();
    }

    private static ToolCallback probeTool(AtomicInteger toolCalls) {
        return FunctionToolCallback.builder("probe_tool", (String value) -> {
            toolCalls.incrementAndGet();
            return "tool:" + value;
        }).inputType(String.class).description("探针工具").build();
    }

    private static String content(List<ChatResponse> chunks) {
        return chunks.stream().map(AiChatUtils::getChatResponseContent).filter(Objects::nonNull)
                .collect(Collectors.joining());
    }

    // ========== 同步响应 ==========

    /**
     * 调用工具的同步消息
     */
    private static final String TOOL_CALL_MESSAGE = "{\"role\":\"assistant\",\"content\":null,\"tool_calls\":"
            + "[{\"id\":\"call-probe\",\"type\":\"function\",\"function\":{\"name\":\"probe_tool\",\"arguments\":\"\\\"probe\\\"\"}}]}";

    private static String textMessage(String text) {
        return "{\"role\":\"assistant\",\"content\":" + JsonUtils.toJsonString(text) + "}";
    }

    /**
     * 同步响应
     *
     * @param usage 用量 JSON，为空时不返回
     */
    private static String completion(String message, String finishReason, String usage) {
        return "{\"id\":\"" + RESPONSE_ID + "\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"test-model\","
                + "\"choices\":[{\"index\":0,\"message\":" + message + ",\"finish_reason\":\"" + finishReason + "\"}]"
                + (usage != null ? ",\"usage\":" + usage : "") + "}";
    }

    // ========== 流式响应 ==========

    /**
     * 调用工具的一轮：工具调用 chunk、结束 chunk，之后是单独的用量 chunk
     */
    private static String toolCallRound(String usage) {
        String delta = JsonUtils.toJsonString(ImmutableMap.of("role", "assistant", "tool_calls", ImmutableList.of(ImmutableMap.of(
                "index", 0, "id", "call-probe", "type", "function", "function", ImmutableMap.of(
                        "name", "probe_tool", "arguments", "\"probe\"")))));
        return sse(RESPONSE_ID, delta, null, null)
                + sse(RESPONSE_ID, "{}", "tool_calls", null)
                + usageOnlySse(usage)
                + "data: [DONE]\n\n";
    }

    /**
     * 输出正文的一轮：多个正文 chunk、结束 chunk，之后是单独的用量 chunk
     *
     * @param usage 用量 JSON，为空时不返回用量 chunk
     */
    private static String textRound(List<String> texts, String usage) {
        StringBuilder sse = new StringBuilder(sse(RESPONSE_ID, "{\"role\":\"assistant\",\"content\":\"\"}", null, null));
        for (String text : texts) {
            sse.append(sse(RESPONSE_ID, JsonUtils.toJsonString(ImmutableMap.of("content", text)), null, null));
        }
        sse.append(sse(RESPONSE_ID, "{}", "stop", null));
        if (usage != null) {
            sse.append(usageOnlySse(usage));
        }
        return sse.append("data: [DONE]\n\n").toString();
    }

    private static String sse(String id, String delta, String finishReason, String usage) {
        return "data: {\"id\":\"" + id + "\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\","
                + "\"choices\":[{\"index\":0,\"delta\":" + delta + ",\"finish_reason\":"
                + (finishReason != null ? "\"" + finishReason + "\"" : "null") + "}]"
                + (usage != null ? ",\"usage\":" + usage : "") + "}\n\n";
    }

    private static String usageOnlySse(String usage) {
        return "data: {\"id\":\"" + RESPONSE_ID + "\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\","
                + "\"choices\":[],\"usage\":" + usage + "}\n\n";
    }

    private static String usage(int inputTokens, int outputTokens, int cachedTokens) {
        return "{\"prompt_tokens\":" + inputTokens + ",\"completion_tokens\":" + outputTokens
                + ",\"total_tokens\":" + (inputTokens + outputTokens)
                + ",\"prompt_tokens_details\":{\"cached_tokens\":" + cachedTokens + "}}";
    }

}
