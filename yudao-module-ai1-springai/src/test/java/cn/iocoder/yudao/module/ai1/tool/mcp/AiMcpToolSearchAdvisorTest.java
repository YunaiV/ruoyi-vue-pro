package cn.iocoder.yudao.module.ai1.tool.mcp;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai1.tool.AiToolCallCaptureManager;
import cn.iocoder.yudao.module.ai1.tool.AiToolCallbackRecorder;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiMcpToolSearchAdvisor} 的单元测试类：经 ChatClient 驱动脚本化的模型，覆盖同步与流式两条工具循环
 *
 * @author 芋道源码
 */
public class AiMcpToolSearchAdvisorTest {

    /**
     * 装配顺序：平台工具、延迟的订单查询、需要确认的删除（常驻）、延迟的天气查询
     */
    private static final List<String> DEFERRED = Arrays.asList("mcp_order_query", "mcp_weather");

    private final AtomicInteger orderCalls = new AtomicInteger();
    private final AtomicInteger weatherCalls = new AtomicInteger();
    private final AtomicInteger platformCalls = new AtomicInteger();

    // ==================== 检索后按需加入 ====================

    @Test
    public void testCall_searchThenCallDeferred() {
        assertSearchThenCallDeferred(false);
    }

    @Test
    public void testStream_searchThenCallDeferred() {
        assertSearchThenCallDeferred(true);
    }

    private void assertSearchThenCallDeferred(boolean stream) {
        // 准备参数：先检索订单工具，再调用它，最后回答
        ScriptedChatModel chatModel = new ScriptedChatModel(
                toolCall("call_1", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"),
                toolCall("call_2", "mcp_order_query", "{}"),
                new AssistantMessage("订单已发货"));
        AtomicInteger searchCalls = new AtomicInteger();
        AiMcpToolSearchAdvisor advisor = new AiMcpToolSearchAdvisor(buildManager(), null, DEFERRED,
                callback -> counting(callback, searchCalls));

        // 调用
        String text = run(chatModel, advisor, stream);
        // 断言：最终回答；检索工具、订单工具各执行一次，其它工具不执行
        assertEquals("订单已发货", text);
        assertEquals(1, searchCalls.get());
        assertEquals(1, orderCalls.get());
        assertEquals(0, weatherCalls.get());
        assertEquals(0, platformCalls.get());
        // 断言：第一次只发常驻工具与检索工具（排在第一个延迟工具的位置）；检索后按装配顺序加入订单工具
        assertEquals(3, chatModel.prompts.size());
        assertEquals(Arrays.asList("platform_tool", "toolSearchTool", "mcp_delete"), chatModel.getToolNames(0));
        assertEquals(Arrays.asList("platform_tool", "toolSearchTool", "mcp_order_query", "mcp_delete"), chatModel.getToolNames(1));
        assertEquals(Arrays.asList("platform_tool", "toolSearchTool", "mcp_order_query", "mcp_delete"), chatModel.getToolNames(2));
        // 断言：检索结果是工具名数组，原样交回模型
        assertEquals("[\"mcp_order_query\"]", getLastToolResponse(chatModel.prompts.get(1)).responseData());
        // 断言：系统指令不由官方顾问追加英文提示（由 AiMcpToolProvider 追加中文提示）
        for (Message message : chatModel.prompts.get(0).getInstructions()) {
            assertFalse(String.valueOf(message.getText()).contains("toolSearchTool"), message.getText());
        }
    }

    @Test
    public void testCall_deferredWithoutSearch() {
        assertDeferredWithoutSearch(false);
    }

    @Test
    public void testStream_deferredWithoutSearch() {
        assertDeferredWithoutSearch(true);
    }

    private void assertDeferredWithoutSearch(boolean stream) {
        // 准备参数：模型未经检索直接调用延迟工具（与原先经代理按名称调用一致）
        ScriptedChatModel chatModel = new ScriptedChatModel(
                toolCall("call_1", "mcp_weather", "{}"),
                new AssistantMessage("晴"));
        AiMcpToolSearchAdvisor advisor = new AiMcpToolSearchAdvisor(buildManager(), null, DEFERRED, UnaryOperator.identity());

        // 调用
        String text = run(chatModel, advisor, stream);
        // 断言：由解析器找到同一个工具，只执行一次
        assertEquals("晴", text);
        assertEquals(1, weatherCalls.get());
        assertEquals("\"天气 1\"", getLastToolResponse(chatModel.prompts.get(1)).responseData());
    }

    // ==================== 检索工具经调用方包装 ====================

    @Test
    public void testCall_searchRecordedAndLimited() {
        assertSearchRecordedAndLimited(false);
    }

    @Test
    public void testStream_searchRecordedAndLimited() {
        assertSearchRecordedAndLimited(true);
    }

    private void assertSearchRecordedAndLimited(boolean stream) {
        // 准备参数：每条回复最多 1 次工具调用；模型连续检索两次
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext toolContext = AiToolContext.builder().build();
        ScriptedChatModel chatModel = new ScriptedChatModel(
                toolCall("call_1", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"),
                toolCall("call_2", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"weather\"}"),
                new AssistantMessage("直接回答"));
        AiMcpToolSearchAdvisor advisor = new AiMcpToolSearchAdvisor(
                new AiToolCallCaptureManager(buildManager(), toolContext), null, DEFERRED,
                callback -> AiToolCallbackRecorder.wrap(Collections.singletonList(callback), buffer, toolContext, 1,
                        Collections.singletonMap(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "检索 MCP 工具")).get(0));

        // 调用
        String text = run(chatModel, advisor, stream);
        // 断言：本轮正常结束；超出上限的提示不是工具名数组，不参与选取、不中断本轮
        assertEquals("直接回答", text);
        String overLimit = getLastToolResponse(chatModel.prompts.get(2)).responseData();
        assertTrue(overLimit.contains("已达上限"), overLimit);
        assertEquals(Arrays.asList("platform_tool", "toolSearchTool", "mcp_order_query", "mcp_delete"), chatModel.getToolNames(2));
        // 断言：两次检索都登记分块（带标题），第二次失败
        List<AiSessionMessageDO.Part> parts = buffer.getParts();
        assertEquals(2, parts.size());
        assertEquals("toolSearchTool", parts.get(0).getToolCall().getName());
        assertEquals("检索 MCP 工具", parts.get(0).getToolCall().getTitle());
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), parts.get(0).getToolCall().getStatus());
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), parts.get(1).getToolCall().getStatus());
        // 断言：执行仍经过采集 manager，每批工具记一轮，执行后清除
        assertEquals(2, toolContext.getIteration().get());
        assertTrue(toolContext.getCurrentToolCalls().get().isEmpty());
    }

    @Test
    public void testCall_searchStopped() {
        // 准备参数：已停止
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        buffer.freeze();
        AiToolContext toolContext = AiToolContext.builder().build();
        ScriptedChatModel chatModel = new ScriptedChatModel(
                toolCall("call_1", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"),
                new AssistantMessage("不应到达"));
        AiMcpToolSearchAdvisor advisor = new AiMcpToolSearchAdvisor(
                new AiToolCallCaptureManager(buildManager(), toolContext), null, DEFERRED,
                callback -> AiToolCallbackRecorder.wrap(Collections.singletonList(callback), buffer, toolContext, 5, null).get(0));

        // 调用，并断言：检索工具不执行，本轮中断，不再请求模型
        assertThrows(RuntimeException.class, () -> run(chatModel, advisor, false));
        assertEquals(1, chatModel.prompts.size());
    }

    @Test
    public void testCall_invalidSearchResult() {
        // 准备参数：检索工具被改写为非数组的说明（例如 Hook 改写、执行失败）
        ScriptedChatModel chatModel = new ScriptedChatModel(
                toolCall("call_1", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"),
                new AssistantMessage("改用其它方式"));
        AiMcpToolSearchAdvisor advisor = new AiMcpToolSearchAdvisor(buildManager(), null, DEFERRED,
                callback -> rewritten(callback, "工具检索暂不可用"));

        // 调用
        String text = run(chatModel, advisor, false);
        // 断言：不中断；没有加入延迟工具，结果原样交回模型
        assertEquals("改用其它方式", text);
        assertEquals(Arrays.asList("platform_tool", "toolSearchTool", "mcp_delete"), chatModel.getToolNames(1));
        assertEquals("工具检索暂不可用", getLastToolResponse(chatModel.prompts.get(1)).responseData());
    }

    // ==================== 只挂一个工具循环 ====================

    @Test
    public void testChatClient_singleToolAdvisor() {
        // 准备参数：同时挂检索顾问与默认的工具循环
        ScriptedChatModel chatModel = new ScriptedChatModel(new AssistantMessage("不应到达"));
        AiMcpToolSearchAdvisor advisor = new AiMcpToolSearchAdvisor(buildManager(), null, DEFERRED, UnaryOperator.identity());

        // 调用，并断言：ChatClient 拒绝两个工具循环，工具不可能被执行两次
        assertThrows(RuntimeException.class, () -> ChatClient.create(chatModel).prompt(buildPrompt())
                .advisors(advisor, ToolCallingAdvisor.builder().build()).call().content());
        assertEquals(0, chatModel.prompts.size());
    }

    // ==================== 普通工具与延迟加载工具的选择：会话（流式）与工作流（同步）共用 ====================

    @Test
    public void testCall_buildToolCallingAdvisor_normal() {
        assertBuildToolCallingAdvisor(false, false);
    }

    @Test
    public void testStream_buildToolCallingAdvisor_normal() {
        assertBuildToolCallingAdvisor(true, false);
    }

    @Test
    public void testCall_buildToolCallingAdvisor_deferred() {
        assertBuildToolCallingAdvisor(false, true);
    }

    @Test
    public void testStream_buildToolCallingAdvisor_deferred() {
        assertBuildToolCallingAdvisor(true, true);
    }

    private void assertBuildToolCallingAdvisor(boolean stream, boolean deferred) {
        // 准备参数：模型直接调用天气工具，再回答；执行经调用方包装的采集 manager
        List<String> deferredToolNames = deferred ? DEFERRED : Collections.<String>emptyList();
        AiToolContext toolContext = AiToolContext.builder().build();
        ScriptedChatModel chatModel = new ScriptedChatModel(
                toolCall("call_1", "mcp_weather", "{}"),
                new AssistantMessage("晴"));
        AtomicInteger wrapCount = new AtomicInteger();
        ToolCallingAdvisor advisor = AiMcpToolSearchAdvisor.buildToolCallingAdvisor(new AiToolCallCaptureManager(
                AiMcpToolSearchAdvisor.buildToolCallingManager(buildToolCallbacks(), deferredToolNames), toolContext),
                null, deferredToolNames, callback -> {
                    wrapCount.incrementAndGet();
                    return callback;
                });

        // 调用
        String text = run(chatModel, advisor, stream);
        // 断言：只挂一个工具循环，工具只执行一次，执行经过传入的 manager（每批工具记一轮）
        assertEquals("晴", text);
        assertEquals(1, weatherCalls.get());
        assertEquals(1, toolContext.getIteration().get());
        assertEquals("\"天气 1\"", getLastToolResponse(chatModel.prompts.get(1)).responseData());
        if (deferred) {
            // 断言：有延迟加载的工具时是检索顾问，检索工具经调用方包装，第一次只发常驻工具与检索工具
            assertInstanceOf(AiMcpToolSearchAdvisor.class, advisor);
            assertEquals(1, wrapCount.get());
            assertEquals(Arrays.asList("platform_tool", "toolSearchTool", "mcp_delete"), chatModel.getToolNames(0));
        } else {
            // 断言：没有时是普通的工具循环，不包装检索工具，每次都按装配顺序发全部工具
            assertEquals(ToolCallingAdvisor.class, advisor.getClass());
            assertEquals(0, wrapCount.get());
            assertEquals(Arrays.asList("platform_tool", "mcp_order_query", "mcp_delete", "mcp_weather"), chatModel.getToolNames(0));
            assertEquals(Arrays.asList("platform_tool", "mcp_order_query", "mcp_delete", "mcp_weather"), chatModel.getToolNames(1));
        }
    }

    @Test
    public void testBuildToolCallingAdvisor_eligibilityChecker() {
        for (List<String> deferredToolNames : Arrays.asList(Collections.<String>emptyList(), DEFERRED)) {
            // 准备参数：调用方的判断不执行本轮工具（工作流的轮数兜底）
            ScriptedChatModel chatModel = new ScriptedChatModel(toolCall("call_1", "mcp_weather", "{}"));
            ToolCallingAdvisor advisor = AiMcpToolSearchAdvisor.buildToolCallingAdvisor(
                    AiMcpToolSearchAdvisor.buildToolCallingManager(buildToolCallbacks(), deferredToolNames),
                    chatResponse -> false, deferredToolNames, UnaryOperator.identity());

            // 调用，并断言：普通与延迟两种工具循环都按传入的判断结束，不执行工具、不再请求模型
            run(chatModel, advisor, false);
            assertEquals(1, chatModel.prompts.size(), String.valueOf(deferredToolNames));
            assertEquals(0, weatherCalls.get(), String.valueOf(deferredToolNames));
        }
    }

    @Test
    public void testBuildToolCallingManager_noDeferred() {
        // 没有延迟加载的工具：默认配置，每次新建、不依赖会话的采集类；执行行为见 testCall/testStream_buildToolCallingAdvisor_normal
        ToolCallingManager manager = AiMcpToolSearchAdvisor.buildToolCallingManager(buildToolCallbacks(), Collections.<String>emptyList());
        assertInstanceOf(DefaultToolCallingManager.class, manager);
        assertNotSame(manager, AiMcpToolSearchAdvisor.buildToolCallingManager(buildToolCallbacks(), Collections.<String>emptyList()));
    }

    @Test
    public void testToolSearchDefinition() {
        assertEquals(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, AiMcpToolSearchAdvisor.TOOL_SEARCH_DEFINITION.name());
        assertTrue(AiMcpToolSearchAdvisor.TOOL_SEARCH_DEFINITION.inputSchema().contains("query"));
    }

    // ==================== 辅助方法 ====================

    private String run(ScriptedChatModel chatModel, ToolCallingAdvisor advisor, boolean stream) {
        if (!stream) {
            return ChatClient.create(chatModel).prompt(buildPrompt()).advisors(advisor).call().content();
        }
        StringBuilder text = new StringBuilder();
        List<ChatResponse> chunks = ChatClient.create(chatModel).prompt(buildPrompt()).advisors(advisor)
                .stream().chatResponse().collectList().block();
        for (ChatResponse chunk : chunks) {
            if (chunk.getResult() != null && chunk.getResult().getOutput().getText() != null) {
                text.append(chunk.getResult().getOutput().getText());
            }
        }
        return text.toString();
    }

    private Prompt buildPrompt() {
        return new Prompt(Collections.<Message>singletonList(new UserMessage("查一下订单")),
                ToolCallingChatOptions.builder().toolCallbacks(buildToolCallbacks()).build());
    }

    private List<ToolCallback> buildToolCallbacks() {
        return Arrays.asList(
                tool("platform_tool", "平台工具", platformCalls, "平台"),
                tool("mcp_order_query", "Query order status by order number", orderCalls, "订单"),
                tool("mcp_delete", "Delete an order", new AtomicInteger(), "删除"),
                tool("mcp_weather", "Query weather by city", weatherCalls, "天气"));
    }

    private ToolCallingManager buildManager() {
        return AiMcpToolSearchAdvisor.buildToolCallingManager(buildToolCallbacks(), DEFERRED);
    }

    private static ToolCallback tool(String name, String description, AtomicInteger counter, String result) {
        Function<Map<String, Object>, String> function = arguments -> result + " " + counter.incrementAndGet();
        return FunctionToolCallback.builder(name, function).description(description)
                .inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
    }

    private static AssistantMessage toolCall(String id, String name, String arguments) {
        return AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall(id, "function", name, arguments))).build();
    }

    private static ToolResponseMessage.ToolResponse getLastToolResponse(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();
        ToolResponseMessage message = (ToolResponseMessage) messages.get(messages.size() - 1);
        return message.getResponses().get(message.getResponses().size() - 1);
    }

    private static ToolCallback counting(ToolCallback delegate, AtomicInteger counter) {
        return new DelegatingToolCallback(delegate) {

            @Override
            public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
                counter.incrementAndGet();
                return super.call(toolInput, toolContext);
            }

        };
    }

    private static ToolCallback rewritten(ToolCallback delegate, String result) {
        return new DelegatingToolCallback(delegate) {

            @Override
            public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
                super.call(toolInput, toolContext);
                return result;
            }

        };
    }

    private static class DelegatingToolCallback implements ToolCallback {

        private final ToolCallback delegate;

        DelegatingToolCallback(ToolCallback delegate) {
            this.delegate = delegate;
        }

        @Override
        public org.springframework.ai.tool.definition.ToolDefinition getToolDefinition() {
            return delegate.getToolDefinition();
        }

        @Override
        public org.springframework.ai.tool.metadata.ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
            return delegate.call(toolInput, toolContext);
        }

    }

    /**
     * 脚本化的模型：按顺序返回预设的回复，记录每次请求
     */
    private static class ScriptedChatModel implements ChatModel {

        private final List<AssistantMessage> script;
        private final List<Prompt> prompts = new CopyOnWriteArrayList<>();

        ScriptedChatModel(AssistantMessage... script) {
            this.script = Arrays.asList(script);
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            return new ChatResponse(Collections.singletonList(new Generation(script.get(prompts.size() - 1))));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.defer(() -> Flux.just(call(prompt)));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().build();
        }

        List<String> getToolNames(int index) {
            ChatOptions options = prompts.get(index).getOptions();
            List<String> names = new ArrayList<>();
            Collection<ToolCallback> callbacks = ((ToolCallingChatOptions) options).getToolCallbacks();
            for (ToolCallback callback : callbacks) {
                names.add(callback.getToolDefinition().name());
            }
            return names;
        }

    }

}
