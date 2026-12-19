package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionCompactionTriggerEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import com.google.common.collect.ImmutableList;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link AiSessionCompactor} 的单元测试（AgentScope 实现）：摘要输入不带工具调用确认的原始入参与执行结果
 *
 * @author 芋道源码
 */
public class AiSessionCompactorTest extends BaseMockitoUnitTest {

    private static final Long SESSION_ID = 10L;
    private static final Long MESSAGE_ID = 1024L;
    private static final Long USER_ID = 100L;

    @InjectMocks
    private AiSessionCompactor compactor;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();
    @Mock
    private AiSessionMessageService sessionMessageService;
    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;

    @Test
    public void testCompact_confirmRawExcludedFromSummaryInput() {
        AiModelDO model = buildModel();
        RecordingModel chatModel = new RecordingModel();
        mockCompact(chatModel);
        // 被整理的助手消息：已允许并执行完的工具调用确认，原始入参与结果只在服务端使用
        AiSessionMessageDO.Ask confirm = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_1").setToolName("send_notice").setArguments("{\"receiver\":\"法务部\",\"token\":\"sk-123\"}")
                .setExecuteTime(System.currentTimeMillis()).setResult("已发送，回执号 R-9527");
        List<AiSessionMessageDO> covered = ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "一问"),
                buildAskMessage(2L, "先确认", confirm));
        List<AiSessionMessageDO> messages = new ArrayList<>(covered);
        messages.add(buildMessage(3L, AiSessionMessageRoleEnum.USER, "二问"));
        messages.add(buildMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "二答"));

        compactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                new AiSessionCompactor.View().setSessionId(SESSION_ID).setAssistantMessageId(MESSAGE_ID).setMessages(messages),
                new AiSessionCompactor.Plan().setCoveredMessages(covered).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {}, () -> {});

        // 断言：摘要输入只有工具名与用户的决定，不带原始入参与执行结果（摘要正文会下发前端）
        assertEquals(1, chatModel.requests.size());
        String input = AiChatUtils.getText(chatModel.requests.get(0).get(1));
        assertTrue(input.contains("【工具调用确认】send_notice\n（用户已允许）"), input);
        assertFalse(input.contains("已执行"), input);
        assertFalse(input.contains("sk-123"), input);
        assertFalse(input.contains("法务部"), input);
        assertFalse(input.contains("R-9527"), input);
        // 断言：已允许但结果是拒绝执行的说明或异常信息时，同样只写「用户已允许」，不带结果
        assertEquals("【工具调用确认】send_notice\n（用户已允许）", AiAskQuestionUtils.buildSummaryText(
                confirm.setResult("工具（send_notice）的入参在用户允许之后被改写，与用户允许的不一致，没有执行")));
        assertEquals("【工具调用确认】send_notice\n（用户已允许）", AiAskQuestionUtils.buildSummaryText(
                confirm.setResult("连接超时：notice.example.com")));
        // 断言：其余状态的说明
        assertEquals("【工具调用确认】send_notice\n（用户已允许，执行被中断，结果未知）",
                AiAskQuestionUtils.buildSummaryText(confirm.setResult(null)));
        assertEquals("【工具调用确认】send_notice\n（用户已允许，工具没有执行）",
                AiAskQuestionUtils.buildSummaryText(confirm.setExecuteTime(null)));
        assertEquals("【工具调用确认】send_notice\n（用户已拒绝，工具没有执行）",
                AiAskQuestionUtils.buildSummaryText(confirm.setApproved(false)));
        assertEquals("【工具调用确认】send_notice\n（用户没有确认，工具没有执行）",
                AiAskQuestionUtils.buildSummaryText(confirm.setApproved(null)));
    }

    @Test
    public void testBuildHistoryMessages_responsesReplay() {
        // 准备参数：本轮同一模型连续两次暂停：先工具调用确认，续接后再提问；每条只保存自己这次生成中执行完的工具批次
        AiSessionMessageDO.Ask confirm = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setExecuteTime(1L).setResult("已发送")
                .setResponsesItems(buildResponsesItems("先查订单", "call_1", "已发货", "call_confirm", "send_notice"));
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question")
                .setArguments("{}").setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion().setQuestion("发往哪里？")))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer().setText("杭州")))
                .setResponsesItems(buildResponsesItems("再查物流", "call_2", "运输中", "call_ask", "ask_question"));
        AiSessionMessageDO first = buildResponsesAskMessage(2L, "先查订单", "需要确认", confirm);
        AiSessionMessageDO second = buildResponsesAskMessage(3L, "再查物流", "请回答", ask);
        List<AiSessionMessageDO> messages = ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "查订单并通知"),
                first, second);
        AiSessionCompactor.View view = new AiSessionCompactor.View().setMessages(messages).setResponsesReplayModelId(2L);

        // 调用
        List<Msg> replay = compactor.buildHistoryMessages(view);
        // 断言：两次暂停各自的工具批次按原顺序回放，每个调用只出现一次，不重复回放
        assertEquals(9, replay.size());
        assertEquals(ImmutableList.of("call_1", "call_confirm", "call_2", "call_ask"), getToolCallIds(replay, ToolUseBlock.class));
        assertEquals(ImmutableList.of("call_1", "call_confirm", "call_2", "call_ask"), getToolCallIds(replay, ToolResultBlock.class));
        assertEquals("先查订单", AiChatUtils.getText(replay.get(1)));
        assertEquals("需要确认", AiChatUtils.getText(replay.get(3)));
        assertEquals("已发送", ((TextBlock) replay.get(4).getFirstContentBlock(ToolResultBlock.class).getOutput().get(0)).getText());
        // 断言：之前批次的入参与结果计入视图的估算
        long tokens = view.getTokens();
        assertTrue(tokens > view.setResponsesReplayModelId(null).getTokens());

        // 调用：不走 Responses（中转等），按原 tool call 回放
        List<Msg> fallback = compactor.buildHistoryMessages(view);
        // 断言：之前的工具批次不回放，正文合并
        assertEquals(5, fallback.size());
        assertEquals(ImmutableList.of("call_confirm", "call_ask"), getToolCallIds(fallback, ToolUseBlock.class));
        assertEquals("先查订单\n\n需要确认", AiChatUtils.getText(fallback.get(1)));

        // 调用：最后一次暂停换了模型，只回放末尾同一模型的暂停，更早的按原 tool call 回放
        second.setModelId(3L);
        List<Msg> switched = compactor.buildHistoryMessages(view.setResponsesReplayModelId(3L));
        // 断言
        assertEquals(ImmutableList.of("call_confirm", "call_2", "call_ask"), getToolCallIds(switched, ToolUseBlock.class));
    }

    // ========== 测试数据 ==========

    private static List<AiSessionMessageDO.ResponsesItem> buildResponsesItems(String text, String toolCallId, String result,
                                                                              String askToolCallId, String askToolName) {
        return ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TEXT).setText(text),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId(toolCallId).setToolName("query").setArguments("{\"id\":1}"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_RESULT)
                        .setToolCallId(toolCallId).setToolName("query").setResult(result),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId(askToolCallId).setToolName(askToolName).setArguments("{}"));
    }

    /**
     * 暂停的助手消息：之前一批工具的正文与工具分块，发起提问的正文与提问分块；由模型 2 生成
     */
    private static AiSessionMessageDO buildResponsesAskMessage(Long id, String batchText, String askText,
                                                               AiSessionMessageDO.Ask ask) {
        AiSessionMessageDO message = buildMessage(id, AiSessionMessageRoleEnum.ASSISTANT, batchText).setModelId(2L);
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(message.getParts());
        parts.add(new AiSessionMessageDO.Part().setType(AiSessionMessagePartTypeEnum.TOOL.getType())
                .setToolCall(new AiSessionMessageDO.ToolCall().setName("query")));
        parts.addAll(AiSessionUtils.buildTextParts(askText));
        parts.add(new AiSessionMessageDO.Part().setType(AiSessionMessagePartTypeEnum.TOOL.getType())
                .setToolCall(new AiSessionMessageDO.ToolCall().setName(ask.getToolName()).setAsk(ask)));
        return message.setParts(parts);
    }

    private static List<String> getToolCallIds(List<Msg> messages, Class<? extends ContentBlock> blockClass) {
        List<String> ids = new ArrayList<>();
        for (Msg message : messages) {
            for (ContentBlock block : message.getContentBlocks(blockClass)) {
                ids.add(block instanceof ToolUseBlock ? ((ToolUseBlock) block).getId() : ((ToolResultBlock) block).getId());
            }
        }
        return ids;
    }

    private void mockCompact(Model chatModel) {
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any())).thenReturn(new AiRequestLogCreateReqDTO());
        // 落库事务内会再校验一次执行权：这里照样调用
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            invocation.<Runnable>getArgument(2).run();
            return invocation.getArgument(1);
        });
    }

    private static AiModelDO buildModel() {
        return new AiModelDO().setId(2L).setProviderId(1L).setModel("gpt-4o").setName("gpt-4o")
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType());
    }

    private static AiSessionMessageDO buildMessage(Long id, AiSessionMessageRoleEnum role, String text) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(role.getRole())
                .setParts(AiSessionUtils.buildTextParts(text))
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
    }

    private static AiSessionMessageDO buildAskMessage(Long id, String text, AiSessionMessageDO.Ask ask) {
        AiSessionMessageDO message = buildMessage(id, AiSessionMessageRoleEnum.ASSISTANT, text);
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(message.getParts());
        parts.add(new AiSessionMessageDO.Part().setType(AiSessionMessagePartTypeEnum.TOOL.getType())
                .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask)));
        return message.setParts(parts);
    }

    /**
     * 记录请求的假模型：返回固定的摘要
     */
    private static class RecordingModel implements Model {

        private final List<List<Msg>> requests = new ArrayList<>();

        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.defer(() -> {
                requests.add(new ArrayList<>(messages));
                return Flux.just(ChatResponse.builder().content(Collections.<ContentBlock>singletonList(
                        TextBlock.builder().text("摘要").build())).build());
            });
        }

        @Override
        public String getModelName() {
            return "gpt-4o";
        }

    }

}
