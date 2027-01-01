package cn.iocoder.yudao.module.ai.tool;

import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.hook.AiHookContext;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionMessagePartBuffer;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.Collections.singletonMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiToolCallbackRecorder} 的单元测试类：非平台工具（不继承 {@link AiAgentTool}）的 Hook 改参
 *
 * @author 芋道源码
 */
public class AiToolCallbackRecorderTest {

    private static final String TOOL_NAME = "mcp_query";
    private static final String TOOL_CALL_ID = "call_1";
    private static final String ORIGINAL_INPUT = "{\"query\":\"退款\"}";
    private static final String REWRITTEN_INPUT = "{\"query\":\"换货\",\"limit\":3}";

    @Test
    public void testCallAsync_hookRewriteInput() {
        // 准备参数：Hook 改写入参；原调用带供应商元数据、入参无法解析的标记，并要求传播异常
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        CapturingTool tool = new CapturingTool();
        AiToolCallbackRecorder recorder = new AiToolCallbackRecorder(tool, buffer,
                AiToolContext.builder().messageId(1L).hookChain(rewriteHookChain(REWRITTEN_INPUT)).build(), 5, null);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put(ToolUseBlock.METADATA_THOUGHT_SIGNATURE, "sig");
        metadata.put(ToolUseBlock.METADATA_MALFORMED_ARGUMENTS, true);
        ToolCallParam origin = buildParam(ORIGINAL_INPUT, metadata);
        ToolCallParam param = ToolCallParam.builder(origin).propagateErrors(true).build();

        // 调用
        String result = getText(recorder.callAsync(param).block());
        // 断言：工具读 input 与 toolUseBlock 拿到的都是改写后的入参
        assertEquals("query=换货", result);
        ToolCallParam actual = tool.param.get();
        assertNotSame(param, actual);
        assertEquals("换货", actual.getInput().get("query"));
        assertEquals(3, actual.getInput().get("limit"));
        ToolUseBlock toolUse = actual.getToolUseBlock();
        assertEquals(REWRITTEN_INPUT, toolUse.getContent());
        assertEquals(actual.getInput(), toolUse.getInput());
        assertEquals(REWRITTEN_INPUT, AiAgentTool.getToolInput(actual));
        // 断言：调用编号、工具名、状态、元数据、异常传播方式保留，入参无法解析的标记去掉
        assertEquals(TOOL_CALL_ID, toolUse.getId());
        assertEquals(TOOL_NAME, toolUse.getName());
        assertEquals(param.getToolUseBlock().getState(), toolUse.getState());
        assertEquals("sig", toolUse.getMetadata().get(ToolUseBlock.METADATA_THOUGHT_SIGNATURE));
        assertFalse(toolUse.getMetadata().containsKey(ToolUseBlock.METADATA_MALFORMED_ARGUMENTS));
        assertTrue(actual.isPropagateErrors());
        // 断言：分块登记模型给出的原入参
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), toolCall.getStatus());
        assertEquals("退款", toolCall.getInput().get("query"));
    }

    @Test
    public void testCallAsync_hookNotRewrite() {
        // 准备参数：Hook 不改写入参
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        CapturingTool tool = new CapturingTool();
        AiToolCallbackRecorder recorder = new AiToolCallbackRecorder(tool, buffer,
                AiToolContext.builder().hookChain(rewriteHookChain(null)).build(), 5, null);
        ToolCallParam param = buildParam(ORIGINAL_INPUT, null);

        // 调用
        String result = getText(recorder.callAsync(param).block());
        // 断言：原样传递 param，不重建
        assertEquals("query=退款", result);
        assertSame(param, tool.param.get());
    }

    @Test
    public void testCallAsync_hookRewriteInvalidInput() {
        // 准备参数：Hook 把入参改写成非 JSON 对象
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        CapturingTool tool = new CapturingTool();
        AiToolCallbackRecorder recorder = new AiToolCallbackRecorder(tool, buffer,
                AiToolContext.builder().hookChain(rewriteHookChain("[1,2]")).build(), 5, null);

        // 调用
        String result = getText(recorder.callAsync(buildParam(ORIGINAL_INPUT, null)).block());
        // 断言：不执行工具，原因作为工具结果返回给模型，分块登记失败
        assertEquals("工具（" + TOOL_NAME + "）的入参被 Hook 改写为非 JSON 对象，没有执行", result);
        assertEquals(0, tool.calls.get());
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals(result, toolCall.getError());
    }

    @Test
    public void testCallAsync_hookRewriteApprovedInput() {
        // 准备参数：工具需要确认，续接时用户已允许，Hook 随后改写入参
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        CapturingTool tool = new CapturingTool();
        AiToolContext context = AiToolContext.builder().toolConfirmEnabled(true)
                .hookChain(rewriteHookChain(REWRITTEN_INPUT)).build();
        context.getConfirmToolNames().add(TOOL_NAME);
        context.getApprovedToolName().set(TOOL_NAME);
        AiToolCallbackRecorder recorder = new AiToolCallbackRecorder(tool, buffer, context, 5, null);

        // 调用
        String result = getText(recorder.callAsync(buildParam(ORIGINAL_INPUT, null)).block());
        // 断言：仍然拦截，不执行工具；分块是已允许、失败
        assertEquals("工具（" + TOOL_NAME + "）的入参在用户允许之后被改写，与用户允许的不一致，没有执行", result);
        assertEquals(0, tool.calls.get());
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus(), toolCall.getConfirmStatus());
    }

    @Test
    public void testCallAsync_approvedNotRewrite() {
        // 准备参数：工具需要确认，续接时用户已允许，Hook 不改写入参
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        CapturingTool tool = new CapturingTool();
        AiToolContext context = AiToolContext.builder().toolConfirmEnabled(true)
                .hookChain(rewriteHookChain(null)).build();
        context.getConfirmToolNames().add(TOOL_NAME);
        context.getApprovedToolName().set(TOOL_NAME);
        AiToolCallbackRecorder recorder = new AiToolCallbackRecorder(tool, buffer, context, 5, null);
        ToolCallParam param = buildParam(ORIGINAL_INPUT, null);

        // 调用
        String result = getText(recorder.callAsync(param).block());
        // 断言：按允许时的入参执行
        assertEquals("query=退款", result);
        assertSame(param, tool.param.get());
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), buffer.getParts().get(0).getToolCall().getStatus());
    }

    /**
     * 构建工具调用参数：toolUseBlock 带原始 JSON 字符串，与 Toolkit 的流式聚合一致
     */
    private static ToolCallParam buildParam(String toolInput, Map<String, Object> metadata) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("query", "退款");
        return ToolCallParam.builder().input(input).toolUseBlock(ToolUseBlock.builder().id(TOOL_CALL_ID)
                .name(TOOL_NAME).input(input).content(toolInput).metadata(metadata).build()).build();
    }

    /**
     * 构建改写工具入参的 Hook 链
     *
     * @param rewrittenInput 改写后的入参；为空时不改写
     */
    private static AiAgentHookChain rewriteHookChain(String rewrittenInput) {
        return new AiAgentHookChain(singletonMap("改参", new AiAgentHook() {

            @Override
            public void beforeTool(AiHookContext context) {
                if (rewrittenInput != null) {
                    context.setToolInput(rewrittenInput);
                }
            }

        }), Runnable::run, null, null, null, null, 1L);
    }

    private static String getText(ToolResultBlock result) {
        StringBuilder text = new StringBuilder();
        result.getOutput().forEach(block -> text.append(((TextBlock) block).getText()));
        return text.toString();
    }

    /**
     * 非平台工具：记下收到的调用参数，结果按 toolUseBlock 的入参拼出，用于核对两处入参一致
     */
    private static class CapturingTool implements AgentTool {

        private final AtomicReference<ToolCallParam> param = new AtomicReference<>();
        private final AtomicInteger calls = new AtomicInteger();

        @Override
        public String getName() {
            return TOOL_NAME;
        }

        @Override
        public String getDescription() {
            return "查询";
        }

        @Override
        public Map<String, Object> getParameters() {
            return Collections.emptyMap();
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            this.param.set(param);
            calls.incrementAndGet();
            return Mono.just(ToolResultBlock.text("query=" + param.getToolUseBlock().getInput().get("query")));
        }

    }

}
