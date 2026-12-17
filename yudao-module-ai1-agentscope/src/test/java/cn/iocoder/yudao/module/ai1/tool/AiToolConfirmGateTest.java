package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionStreamEventEnum;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import com.google.common.collect.ImmutableList;
import io.agentscope.core.message.ToolUseBlock;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiToolConfirmGate} 的单元测试
 *
 * @author 芋道源码
 */
public class AiToolConfirmGateTest {

    private static final String TOOL_NAME = "send_notice";
    private static final String TOOL_INPUT = "{\"receiver\":\"法务部\",\"token\":\"secret-token\"}";
    private static final String TOOL_CALL_ID = "call_1";

    /**
     * 下发的 tool 分块，按下发顺序
     */
    private final List<AiSessionMessageDO.Part> emittedParts = new ArrayList<>();
    private final AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer((event, data) -> {
        if (AiSessionStreamEventEnum.PART.getEvent().equals(event)) {
            emittedParts.add((AiSessionMessageDO.Part) data);
        }
    });

    @Test
    public void testCheck_notRequired() {
        // 准备参数：工具没有登记为需要确认
        AiToolContext context = AiToolContext.builder().toolConfirmEnabled(true).build();

        // 调用
        AiToolConfirmGate.Result result = AiToolConfirmGate.check(context, buffer, TOOL_NAME, null, TOOL_INPUT);
        // 断言：不需要确认，没有登记分块
        assertNull(result);
        assertTrue(buffer.getParts().isEmpty());
    }

    @Test
    public void testCheck_confirmDisabled() {
        // 准备参数：没有用户可以确认的场景（子 Agent、工作流）
        AiToolContext context = AiToolContext.builder().build();
        context.getConfirmToolNames().add(TOOL_NAME);

        // 调用
        AiToolConfirmGate.Result result = AiToolConfirmGate.check(context, buffer, TOOL_NAME, "通知", TOOL_INPUT);
        // 断言：不执行，分块登记为失败，没有确认状态
        assertNull(result.getPartId());
        assertTrue(result.getRejectMessage().contains("当前场景无法确认"));
        AiSessionMessageDO.ToolCall toolCall = getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertNull(toolCall.getConfirmStatus());
        assertEquals(result.getRejectMessage(), toolCall.getError());
        assertFalse(context.isAskPending());
    }

    @Test
    public void testCheck_pending() {
        // 准备参数：用户会话，本批只有这一次调用
        AiToolContext context = buildContext(ImmutableList.of(ToolUseBlock.builder().id(TOOL_CALL_ID).name(TOOL_NAME).input(new LinkedHashMap<>()).content(TOOL_INPUT).build()));

        // 调用
        AiToolConfirmGate.Result result = AiToolConfirmGate.check(context, buffer, TOOL_NAME, "通知", TOOL_INPUT);
        // 断言：不执行，本轮标记为有待处理的提问
        assertNull(result.getPartId());
        assertEquals(AiToolConfirmGate.PENDING_RESULT, result.getRejectMessage());
        assertTrue(context.isAskPending());
        // 断言：分块「待确认」，确认请求保存原始调用
        AiSessionMessageDO.ToolCall toolCall = getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.RUNNING.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.WAITING.getStatus(), toolCall.getConfirmStatus());
        AiSessionMessageDO.Ask ask = toolCall.getAsk();
        assertTrue(AiAskQuestionUtils.isConfirm(ask));
        assertEquals(TOOL_CALL_ID, ask.getToolCallId());
        assertEquals(TOOL_NAME, ask.getToolName());
        assertEquals(TOOL_INPUT, ask.getArguments());
        assertNull(ask.getApproved());
        assertFalse(AiAskQuestionUtils.isAnswered(ask));
        assertTrue(buffer.hasPendingAsk());
        // 断言：下发的分块不含原始入参
        AiSessionMessageDO.Part emitted = emittedParts.get(emittedParts.size() - 1);
        assertTrue(AiAskQuestionUtils.isConfirm(emitted.getToolCall().getAsk()));
        assertNull(emitted.getToolCall().getAsk().getArguments());
        // 断言：正常结束时保留「待确认」，停止时才改为没有执行
        AiSessionMessageDO.ToolCall frozen = buffer.freeze(true).get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.RUNNING.getStatus(), frozen.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.WAITING.getStatus(), frozen.getConfirmStatus());
    }

    @Test
    public void testCheck_pendingThenStopped() {
        // 准备参数：登记待确认后，本轮被停止
        AiToolContext context = buildContext(ImmutableList.of(ToolUseBlock.builder().id(TOOL_CALL_ID).name(TOOL_NAME).input(new LinkedHashMap<>()).content(TOOL_INPUT).build()));
        AiToolConfirmGate.check(context, buffer, TOOL_NAME, null, TOOL_INPUT);

        // 调用
        AiSessionMessageDO.ToolCall toolCall = buffer.freeze(false).get(0).getToolCall();
        // 断言：改为失败、已取消，而不是「结果未知」
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.CANCELED.getStatus(), toolCall.getConfirmStatus());
        assertNotNull(toolCall.getError());
    }

    @Test
    public void testCheck_batchWithOtherCalls() {
        // 准备参数：同一批还有其他工具调用
        AiToolContext context = buildContext(ImmutableList.of(
                ToolUseBlock.builder().id(TOOL_CALL_ID).name(TOOL_NAME).input(new LinkedHashMap<>()).content(TOOL_INPUT).build(),
                ToolUseBlock.builder().id("call_2").name("get_weather").input(new LinkedHashMap<>()).content("{}").build()));

        // 调用
        AiToolConfirmGate.Result result = AiToolConfirmGate.check(context, buffer, TOOL_NAME, null, TOOL_INPUT);
        // 断言：不登记、不执行，提示单独调用
        assertTrue(result.getRejectMessage().contains("必须单独调用"));
        assertFalse(context.isAskPending());
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), getToolCall().getStatus());
        assertNull(getToolCall().getConfirmStatus());
    }

    @Test
    public void testCheck_askAlreadyPending() {
        // 准备参数：本轮已登记过提问
        AiToolContext context = buildContext(ImmutableList.of(ToolUseBlock.builder().id(TOOL_CALL_ID).name(TOOL_NAME).input(new LinkedHashMap<>()).content(TOOL_INPUT).build()));
        context.getAskPending().set(true);

        // 调用
        AiToolConfirmGate.Result result = AiToolConfirmGate.check(context, buffer, TOOL_NAME, null, TOOL_INPUT);
        // 断言：不登记
        assertTrue(result.getRejectMessage().contains("必须单独调用"));
        assertNull(getToolCall().getAsk());
    }

    @Test
    public void testCheck_approved() {
        // 准备参数：续接时用户已允许
        AiToolContext context = buildContext(ImmutableList.of());
        context.getApprovedToolName().set(new String(TOOL_NAME)); // 不同的字符串实例：续接时工具名来自库里的 JSON

        // 调用
        AiToolConfirmGate.Result result = AiToolConfirmGate.check(context, buffer, TOOL_NAME, "通知", TOOL_INPUT);
        // 断言：沿用新登记的分块执行，已允许，只放行一次
        assertNull(result.getRejectMessage());
        assertNotNull(result.getPartId());
        assertNull(context.getApprovedToolName().get());
        AiSessionMessageDO.ToolCall toolCall = getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.RUNNING.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus(), toolCall.getConfirmStatus());
        assertEquals("法务部", toolCall.getInput().get("receiver"));
        assertFalse(context.isAskPending());
        // 断言：之后按普通工具结束
        buffer.finishTool(result.getPartId(), true, "已发送", null);
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), getToolCall().getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus(), getToolCall().getConfirmStatus());
    }

    @Test
    public void testCheck_frozen() {
        // 准备参数：已停止
        AiToolContext context = buildContext(ImmutableList.of(ToolUseBlock.builder().id(TOOL_CALL_ID).name(TOOL_NAME).input(new LinkedHashMap<>()).content(TOOL_INPUT).build()));
        buffer.freeze();

        // 调用，并断言异常
        assertThrows(CancellationException.class,
                () -> AiToolConfirmGate.check(context, buffer, TOOL_NAME, null, TOOL_INPUT));
    }

    @Test
    public void testFreeze_runningToolUnknown() {
        // 准备参数：普通工具执行中
        buffer.startTool(TOOL_NAME, null, new LinkedHashMap<>());

        // 调用
        AiSessionMessageDO.ToolCall toolCall = buffer.freeze(true).get(0).getToolCall();
        // 断言：仍按「结果未知」
        assertEquals(AiSessionMessageToolStatusEnum.UNKNOWN.getStatus(), toolCall.getStatus());
        assertNull(toolCall.getConfirmStatus());
    }

    private AiToolContext buildContext(List<ToolUseBlock> toolCalls) {
        AiToolContext context = AiToolContext.builder().toolConfirmEnabled(true).build();
        context.getConfirmToolNames().add(TOOL_NAME);
        context.getCurrentToolCalls().set(toolCalls);
        return context;
    }

    private AiSessionMessageDO.ToolCall getToolCall() {
        return buffer.getParts().get(0).getToolCall();
    }

}
