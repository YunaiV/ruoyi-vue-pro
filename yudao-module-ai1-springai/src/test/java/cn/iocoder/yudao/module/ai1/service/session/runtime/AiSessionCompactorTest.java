package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionCompactionTriggerEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSubAgentUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.part.MessagePart;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.messages.part.ToolCallPart;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionCompactor} 的单元测试：上下文视图的读取、覆盖范围的选取、摘要调用的输入输出上限与执行权校验
 *
 * 事件与停止判定，在 {@link AiSessionStreamRuntimeTest} 中按完整的生成流程覆盖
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
    @Mock
    private ChatModel chatModel;

    @BeforeEach
    public void before() {
        // ChatClient 会读取模型默认选项
        lenient().when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
    }

    @Test
    public void testLoadView_summaryAndBoundary() {
        // 有摘要：原文从覆盖边界之后读取；摘要以 user 消息排在最前
        AiSessionMessageDO summary = buildSummary(900L, "此前的摘要", 80L);
        when(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID)).thenReturn(summary);
        mockMessages(80L, buildMessage(81L, AiSessionMessageRoleEnum.USER, "问"),
                buildMessage(82L, AiSessionMessageRoleEnum.ASSISTANT, "答"),
                buildMessage(83L, AiSessionMessageRoleEnum.USER, "当前提问"));

        AiSessionCompactor.View view = compactor.loadView(SESSION_ID, MESSAGE_ID, buildModel(null), null, 0);

        assertEquals(80L, view.getCoveredThroughMessageId());
        // 末尾的当前提问被移除，由调用方另行追加
        assertEquals(ImmutableList.of(81L, 82L), view.getMessages().stream().map(AiSessionMessageDO::getId).collect(Collectors.toList()));
        List<Message> messages = compactor.buildHistoryMessages(view);
        assertEquals(3, messages.size());
        assertEquals(AiSessionCompactor.SUMMARY_MESSAGE_PREFIX + "此前的摘要", messages.get(0).getText());
        assertEquals("问", messages.get(1).getText());
    }

    @Test
    public void testBuildHistoryMessages_askPair() {
        // 续接：原提问 + 已回答的提问在视图末尾，按原 tool call 回放为相邻的一对；没回答的旧提问只按文本回放
        AiSessionMessageDO.Ask abandoned = buildAsk("call_old", null);
        AiSessionMessageDO.Ask answered = buildAsk("call_1",
                ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), "尽快", null)));
        mockMessages(0L, buildMessage(1L, AiSessionMessageRoleEnum.USER, "旧问题"),
                buildAskMessage(2L, "", abandoned),
                buildMessage(3L, AiSessionMessageRoleEnum.USER, "选方案"),
                buildAskMessage(4L, "我先确认一下", answered));

        AiSessionCompactor.View view = compactor.loadView(SESSION_ID, MESSAGE_ID, buildModel(null), null, 0);
        List<Message> messages = compactor.buildHistoryMessages(view);

        assertEquals(5, messages.size());
        assertTrue(messages.get(1).getText().contains("【向用户提问】"));
        assertTrue(messages.get(1).getText().contains("（用户没有回答）"));
        AssistantMessage assistantMessage = assertInstanceOf(AssistantMessage.class, messages.get(3));
        assertEquals("我先确认一下", assistantMessage.getText());
        assertEquals(1, assistantMessage.getToolCalls().size());
        assertEquals("call_1", assistantMessage.getToolCalls().get(0).id());
        assertEquals("ask_question", assistantMessage.getToolCalls().get(0).name());
        assertEquals("{\"questions\":[]}", assistantMessage.getToolCalls().get(0).arguments());
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(4));
        assertEquals(1, toolResponseMessage.getResponses().size());
        assertEquals("call_1", toolResponseMessage.getResponses().get(0).id());
        assertEquals("ask_question", toolResponseMessage.getResponses().get(0).name());
        assertEquals("用户已回答你的问题：[{\"question\":\"选哪个方案？\",\"answer\":\"A、尽快\"}]", toolResponseMessage.getResponses().get(0).responseData());
    }

    @Test
    public void testBuildHistoryMessages_noticeOrder() {
        // 生成中先后读到两条通知：按分块原位置回放，正文与通知交替，先读到的在前
        AiSessionMessageDO assistant = buildMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "先说");
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(assistant.getParts());
        parts.add(buildNoticePart(3001L, "第一个结果"));
        parts.addAll(AiSessionUtils.buildTextParts("再说"));
        parts.add(buildNoticePart(3002L, "第二个结果"));
        mockMessages(0L, buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"), assistant.setParts(parts));

        List<Message> messages = compactor.buildHistoryMessages(
                compactor.loadView(SESSION_ID, MESSAGE_ID, buildModel(null), null, 0));

        assertEquals(5, messages.size());
        assertEquals("问", messages.get(0).getText());
        assertEquals("先说", assertInstanceOf(AssistantMessage.class, messages.get(1)).getText());
        assertTrue(AiSubAgentUtils.isNoticeMessage(messages.get(2)));
        // 通知以 user 角色、task-notification 标签送入模型
        assertInstanceOf(UserMessage.class, messages.get(2));
        assertTrue(messages.get(2).getText().startsWith("<task-notification>\n以下是系统通知，不是用户发言"));
        assertTrue(messages.get(2).getText().endsWith("</task-notification>"));
        assertTrue(messages.get(2).getText().contains("第一个结果"));
        assertFalse(messages.get(2).getText().contains("第二个结果"));
        assertEquals("再说", assertInstanceOf(AssistantMessage.class, messages.get(3)).getText());
        assertTrue(AiSubAgentUtils.isNoticeMessage(messages.get(4)));
        assertTrue(messages.get(4).getText().contains("第二个结果"));
    }

    @Test
    public void testBuildHistoryMessages_noticeBeforeAsk() {
        // 续轮开头读到通知，之后提问并已回答：通知在前，提问的 tool call 与回答仍相邻
        AiSessionMessageDO.Ask answered = buildAsk("call_1",
                ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)));
        AiSessionMessageDO askMessage = buildAskMessage(2L, "我先确认一下", answered);
        List<AiSessionMessageDO.Part> parts = new ArrayList<>();
        parts.add(buildNoticePart(3001L, "后台结果"));
        parts.addAll(askMessage.getParts());
        mockMessages(0L, buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"), askMessage.setParts(parts));

        List<Message> messages = compactor.buildHistoryMessages(
                compactor.loadView(SESSION_ID, MESSAGE_ID, buildModel(null), null, 0));

        assertEquals(4, messages.size());
        assertTrue(AiSubAgentUtils.isNoticeMessage(messages.get(1)));
        AssistantMessage assistantMessage = assertInstanceOf(AssistantMessage.class, messages.get(2));
        assertEquals("我先确认一下", assistantMessage.getText());
        assertEquals("call_1", assistantMessage.getToolCalls().get(0).id());
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(3));
        assertEquals("call_1", toolResponseMessage.getResponses().get(0).id());
    }

    private static AiSessionMessageDO.Part buildNoticePart(Long childMessageId, String text) {
        return AiSubAgentUtils.buildNoticePart(new AiSessionMessageDO.Notice().setSessionId(childMessageId)
                .setMessageId(childMessageId).setAgentName("调研").setDescription("调研")
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()).setText(text));
    }

    private static AiSessionMessageDO.Ask buildAsk(String toolCallId, List<AiSessionMessageDO.AskAnswer> answers) {
        return new AiSessionMessageDO.Ask().setToolCallId(toolCallId).setToolName("ask_question")
                .setArguments("{\"questions\":[]}").setAnswers(answers)
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个方案？", "方案",
                        ImmutableList.of(new AiSessionMessageDO.AskOption("A", "快"), new AiSessionMessageDO.AskOption("B", "稳")), false)));
    }

    private static AiSessionMessageDO buildAskMessage(Long id, String text, AiSessionMessageDO.Ask ask) {
        AiSessionMessageDO message = buildMessage(id, AiSessionMessageRoleEnum.ASSISTANT, text);
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(message.getParts());
        parts.add(new AiSessionMessageDO.Part().setType(AiSessionMessagePartTypeEnum.TOOL.getType())
                .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask)));
        return message.setParts(parts);
    }

    @Test
    public void testBuildHistoryMessages_responsesReplay() {
        // 同一模型、视图最后一条的已回答提问：按保存的 Responses 输出项回放，正文不重复，加密 reasoning、原 call_id 与 item 属性在前
        AiSessionMessageDO.Ask ask = buildAsk("call_ask", ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)))
                .setResponsesItems(buildResponsesItems("call_ask"));
        AiSessionMessageDO askMessage = buildAskMessage(2L, "之前的话\n我先确认一下", ask).setModelId(7L);
        AiSessionCompactor.View view = buildView(ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"), askMessage));

        List<Message> messages = compactor.buildHistoryMessages(view, 7L);

        assertEquals(3, messages.size());
        AssistantMessage assistantMessage = assertInstanceOf(AssistantMessage.class, messages.get(1));
        List<MessagePart> parts = assistantMessage.getParts();
        assertEquals(4, parts.size());
        assertEquals("之前的话", assertInstanceOf(TextPart.class, parts.get(0)).text());
        ReasoningPart reasoning = assertInstanceOf(ReasoningPart.class, parts.get(1));
        assertEquals("确认摘要", reasoning.summary());
        assertEquals("openai.responses", reasoning.payload().provider());
        assertEquals("ENC_ASK", reasoning.payload().data());
        assertEquals("rs_1", reasoning.attributes().get("itemId"));
        assertEquals("我先确认一下", assertInstanceOf(TextPart.class, parts.get(2)).text());
        ToolCallPart toolCall = assertInstanceOf(ToolCallPart.class, parts.get(3));
        assertEquals("call_ask", toolCall.toolCall().id());
        assertEquals("fc_1", toolCall.attributes().get("itemId"));
        assertEquals("call_ask", assertInstanceOf(ToolResponseMessage.class, messages.get(2)).getResponses().get(0).id());
    }

    @Test
    public void testBuildHistoryMessages_responsesReplayFallback() {
        AiSessionMessageDO.Ask ask = buildAsk("call_ask", ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)))
                .setResponsesItems(buildResponsesItems("call_ask"));
        AiSessionMessageDO askMessage = buildAskMessage(2L, "我先确认一下", ask).setModelId(7L);
        AiSessionCompactor.View view = buildView(ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"), askMessage));
        // 1. 非 Responses 路由（未传模型）、跨模型：按原 tool call 回放，不带密文
        assertNoResponsesPayload(compactor.buildHistoryMessages(view), "call_ask");
        assertNoResponsesPayload(compactor.buildHistoryMessages(view, 8L), "call_ask");
        // 2. 不是视图最后一条（之后又有新一轮）：按原 tool call 回放
        AiSessionCompactor.View laterView = buildView(ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"), askMessage),
                buildTurn(3L, "新问题", "新回答"));
        assertNoResponsesPayload(compactor.buildHistoryMessages(laterView, 7L), "call_ask");
        // 3. 输出项的调用编号与提问不一致：按原 tool call 回放
        AiSessionMessageDO.Ask mismatched = buildAsk("call_ask", ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)))
                .setResponsesItems(buildResponsesItems("call_other"));
        assertNoResponsesPayload(compactor.buildHistoryMessages(buildView(ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"),
                buildAskMessage(2L, "我先确认一下", mismatched).setModelId(7L))), 7L), "call_ask");
        // 3.1 之前的工具批次缺少对应的结果（编号不一致）：按原 tool call 回放
        List<AiSessionMessageDO.ResponsesItem> brokenItems = new ArrayList<>(ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType("tool_call").setToolCallId("call_weather").setToolName("weather"),
                new AiSessionMessageDO.ResponsesItem().setType("tool_result").setToolCallId("call_other").setToolName("weather")));
        brokenItems.addAll(buildResponsesItems("call_ask"));
        AiSessionMessageDO.Ask broken = buildAsk("call_ask", ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)))
                .setResponsesItems(brokenItems);
        assertNoResponsesPayload(compactor.buildHistoryMessages(buildView(ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"),
                buildAskMessage(2L, "我先确认一下", broken).setModelId(7L))), 7L), "call_ask");
        // 4. 未回答（跳过、直接发下一条消息）：只按文本回放
        AiSessionMessageDO.Ask unanswered = buildAsk("call_ask", null).setResponsesItems(buildResponsesItems("call_ask"));
        List<Message> messages = compactor.buildHistoryMessages(buildView(ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"),
                buildAskMessage(2L, "我先确认一下", unanswered).setModelId(7L))), 7L);
        assertEquals(2, messages.size());
        assertTrue(assertInstanceOf(AssistantMessage.class, messages.get(1)).getToolCalls().isEmpty());
        assertTrue(assertInstanceOf(AssistantMessage.class, messages.get(1)).getReasoning().isEmpty());
    }

    private static List<AiSessionMessageDO.ResponsesItem> buildResponsesItems(String toolCallId) {
        return ImmutableList.of(new AiSessionMessageDO.ResponsesItem().setType("reasoning").setSummary("确认摘要")
                        .setEncryptedContent("ENC_ASK").setAttributes(ImmutableMap.of("itemId", "rs_1")),
                new AiSessionMessageDO.ResponsesItem().setType("text").setText("我先确认一下")
                        .setAttributes(ImmutableMap.of("itemId", "msg_1")),
                new AiSessionMessageDO.ResponsesItem().setType("tool_call").setToolCallId(toolCallId)
                        .setToolName("ask_question").setArguments("{\"questions\":[]}")
                        .setAttributes(ImmutableMap.of("itemId", "fc_1", "itemStatus", "completed")));
    }

    private static void assertNoResponsesPayload(List<Message> messages, String toolCallId) {
        AssistantMessage assistantMessage = (AssistantMessage) messages.stream()
                .filter(message -> message instanceof AssistantMessage && !((AssistantMessage) message).getToolCalls().isEmpty())
                .findFirst().get();
        assertEquals(toolCallId, assistantMessage.getToolCalls().get(0).id());
        assertTrue(assistantMessage.getReasoning().isEmpty());
        assertTrue(assistantMessage.getParts().stream().allMatch(part -> part.payload() == null
                && !part.attributes().containsKey("itemId")));
    }

    @Test
    public void testLoadView_brokenSummaryIgnored() {
        // 摘要消息缺少压缩记录：按没有摘要处理，从头读取
        AiSessionMessageDO broken = new AiSessionMessageDO().setId(900L).setRole(AiSessionMessageRoleEnum.SUMMARY.getRole())
                .setParts(AiSessionUtils.buildTextParts("只有正文"));
        when(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID)).thenReturn(broken);
        mockMessages(0L, buildMessage(1L, AiSessionMessageRoleEnum.USER, "问"),
                buildMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "答"));

        AiSessionCompactor.View view = compactor.loadView(SESSION_ID, MESSAGE_ID, buildModel(null), null, 0);

        assertNull(view.getSummary());
        assertEquals(0L, view.getCoveredThroughMessageId());
        assertEquals(2, view.getMessages().size());
    }

    @Test
    public void testResolveHistoryMaxTokens() {
        // 上下文窗口扣掉本轮的输出预留、固定占用（按 2 个字符 1 个 Token 估算）；恰好用完为 0，超出为负数；
        // 没有配置上下文窗口（含历史数据里的 0）时不限制
        assertEquals(Integer.valueOf(900), compactor.resolveHistoryMaxTokens(buildModel(null).setContextTokens(1000), null, 200));
        assertEquals(Integer.valueOf(0), compactor.resolveHistoryMaxTokens(buildModel(null).setContextTokens(1000), null, 2000));
        assertEquals(Integer.valueOf(-1500), compactor.resolveHistoryMaxTokens(buildModel(null).setContextTokens(1000), null, 5000));
        assertEquals(Integer.valueOf(600), compactor.resolveHistoryMaxTokens(buildModel(null).setContextTokens(1000), 300, 200));
        assertNull(compactor.resolveHistoryMaxTokens(buildModel(null), null, 200));
        assertNull(compactor.resolveHistoryMaxTokens(buildModel(null).setContextTokens(0), null, 200));
    }

    @Test
    public void testResolveMaxInputTokens() {
        // 上下文窗口扣掉本轮的输出预留；没有输出预留（含非正数）时不扣
        assertEquals(Integer.valueOf(1700), compactor.resolveMaxInputTokens(buildModel(null).setContextTokens(2000), 300));
        assertEquals(Integer.valueOf(2000), compactor.resolveMaxInputTokens(buildModel(null).setContextTokens(2000), null));
        assertEquals(Integer.valueOf(2000), compactor.resolveMaxInputTokens(buildModel(null).setContextTokens(2000), 0));
        // 扣的是本轮实际的输出预留，不是模型的输出上限：Agent 配置得更小时，输入预算更大
        assertEquals(Integer.valueOf(1900), compactor.resolveMaxInputTokens(buildModel(300).setContextTokens(2000), 100));
        // 输出预留不小于窗口：不是正数，由调用方按固定内容超窗处理
        assertEquals(Integer.valueOf(0), compactor.resolveMaxInputTokens(buildModel(null).setContextTokens(2000), 2000));
        // 没有配置上下文窗口（含历史数据里的 0）：不限制
        assertNull(compactor.resolveMaxInputTokens(buildModel(300), 300));
        assertNull(compactor.resolveMaxInputTokens(buildModel(null).setContextTokens(0), 300));
    }

    @Test
    public void testLimit_shrinkByModelInputBudget() {
        // 配置的主动压缩阈值 18000。视图约 6 个 Token
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问", "二答"));
        assertEquals(6, view.getTokens());
        // 没有模型输入预算：按配置的阈值，不触发；无法预判是否超窗，不拦截
        assertFalse(compactor.isCompactionRequired(view));
        assertFalse(compactor.isContextTooLong(view));
        // 预算充足：不触发、不超限
        assertFalse(compactor.isCompactionRequired(view.setHistoryMaxTokens(24000)));
        assertFalse(compactor.isContextTooLong(view));
        // 预算 6：阈值取配置值与预算中较小的，达到阈值但没有超限
        view.setHistoryMaxTokens(6);
        assertTrue(compactor.isCompactionRequired(view));
        assertFalse(compactor.isContextTooLong(view));
        // 预算 5：超出输入预算
        assertTrue(compactor.isContextTooLong(view.setHistoryMaxTokens(5)));
        // 预算 0（本轮的固定占用恰好用完输入上限）：有历史就超限；没有历史时可以发送
        assertTrue(compactor.isContextTooLong(view.setHistoryMaxTokens(0)));
        assertFalse(compactor.isContextTooLong(buildView().setHistoryMaxTokens(0)));
        assertFalse(compactor.isPromptTooLong(buildView().setHistoryMaxTokens(0)));
        // 预算为负（固定占用已经超出输入上限）：没有历史也发不出去
        assertTrue(compactor.isPromptTooLong(buildView().setHistoryMaxTokens(-1)));
        assertTrue(compactor.isContextTooLong(buildView().setHistoryMaxTokens(-1)));
    }

    @Test
    public void testLimit_agentCompactionConfig() {
        // 视图约 6 个 Token、4 条消息；全局阈值 18000 个 Token、160 条
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问", "二答"));
        assertFalse(compactor.isCompactionRequired(view));
        // Agent 覆盖 Token 阈值：达到 6 触发，7 不触发
        assertTrue(compactor.isCompactionRequired(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setTriggerTokens(6))));
        assertFalse(compactor.isCompactionRequired(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setTriggerTokens(7))));
        // Agent 覆盖消息条数阈值：达到 4 条触发；0 表示不按条数
        assertTrue(compactor.isCompactionRequired(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setTriggerMessages(4))));
        aiProperties.getSession().getCompaction().setTriggerMessages(4);
        assertTrue(compactor.isCompactionRequired(view.setCompactionConfig(null)));
        assertFalse(compactor.isCompactionRequired(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setTriggerMessages(0))));
        // Token 阈值为 0（自动）：有历史预算时取预算的 80%；没有预算时退回全局配置
        AiAgentDO.CompactionConfig auto = new AiAgentDO.CompactionConfig().setTriggerTokens(0).setTriggerMessages(0);
        assertFalse(compactor.isCompactionRequired(view.setCompactionConfig(auto)));
        assertTrue(compactor.isCompactionRequired(view.setHistoryMaxTokens(7)));
        assertFalse(compactor.isCompactionRequired(view.setHistoryMaxTokens(10)));
    }

    @Test
    public void testPlan_agentCompactionConfig() {
        // 全局保留 10000 个 Token：两轮都保留，没有可整理的前缀
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问", "二答"));
        assertNull(compactor.plan(view));
        // Agent 覆盖保留 2 个 Token：只留最近一轮
        assertEquals(2L, compactor.plan(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setKeepTokens(2)))
                .getCoveredThroughMessageId());
        // 保留 Token 数为 0（自动）：取历史预算的 25%；预算 8 时是 2 个 Token，没有预算时退回全局配置
        view.setCompactionConfig(new AiAgentDO.CompactionConfig().setKeepTokens(0));
        assertNull(compactor.plan(view));
        assertEquals(2L, compactor.plan(view.setHistoryMaxTokens(8)).getCoveredThroughMessageId());
        // Agent 覆盖保留 2 条消息：只留最近一轮
        view.setHistoryMaxTokens(null).setCompactionConfig(new AiAgentDO.CompactionConfig().setKeepMessages(2));
        assertEquals(2L, compactor.plan(view).getCoveredThroughMessageId());
    }

    @Test
    public void testPlan_keepBudgetShrinkByModelInputBudget() {
        // 保留预算取配置值与模型输入预算中较小的：配置保留 9 个 Token 时两轮都保留，没有可整理的前缀；
        // 预算 2 时保留预算是 2 个 Token，只留最近一轮
        aiProperties.getSession().getCompaction().setKeepTokens(9);
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问", "二答"));
        assertNull(compactor.plan(view));
        assertEquals(2L, compactor.plan(view.setHistoryMaxTokens(2)).getCoveredThroughMessageId());
    }

    @Test
    public void testPlan_summaryInputLimitIndependentOfHistoryBudget() {
        // 小窗口模型、当前提问很长：留给历史的预算只剩 4 个 Token，但摘要是独立的调用，
        // 输入上限取独立配置与模型输入上限中较小的，不按历史预算缩小：第一轮仍然可以整理，不会一直报上下文过长
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问", "二答"))
                .setHistoryMaxTokens(4).setModelMaxInputTokens(4000);
        assertTrue(compactor.isCompactionRequired(view));
        assertEquals(2L, compactor.plan(view).getCoveredThroughMessageId());
        // 模型的输入上限比摘要自身的固定占用还小：没有可整理的范围
        assertNull(compactor.plan(view.setModelMaxInputTokens(10)));
    }

    @Test
    public void testCompact_legacyModelMaxTokensIgnored() {
        // 历史数据里模型的输出上限是 0：按没有配置处理，摘要的输出上限用独立配置，不被压成 0
        AiModelDO model = buildModel(0);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("摘要")));
        mockCompact(model);

        compactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(buildTurn(1L, "一问", "一答")).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {}, () -> {});

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals(Integer.valueOf(1024), captor.getValue().getOptions().getMaxTokens());
    }

    @Test
    public void testPlan_keepRecentTurns() {
        // 近期原文按整轮保留；较早的完整轮次进入摘要，覆盖边界落在一轮的末尾
        aiProperties.getSession().getCompaction().setKeepTokens(4);
        AiSessionCompactor.View view = buildView(buildTurn(1L, "第一轮提问", "第一轮回复"), buildTurn(3L, "第二轮提问", "第二轮回复"),
                buildTurn(5L, "三问", "三答"), buildTurn(7L, "四问", "四答"));

        AiSessionCompactor.Plan plan = compactor.plan(view);

        // 保留预算 8 个字符：最近两轮（各 4 个字符）保留，前两轮被覆盖
        assertEquals(4L, plan.getCoveredThroughMessageId());
        assertEquals(ImmutableList.of(1L, 2L, 3L, 4L), plan.getCoveredMessages().stream().map(AiSessionMessageDO::getId).collect(Collectors.toList()));
    }

    @Test
    public void testPlan_keepBoundaryExact() {
        // 近期原文按整轮倒序累计：累计恰好等于保留预算时保留，多 1 个字符时该轮进入摘要
        aiProperties.getSession().getCompaction().setKeepTokens(4);
        assertEquals(2L, compactor.plan(buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答"),
                buildTurn(5L, "三问", "三答"))).getCoveredThroughMessageId());
        assertEquals(4L, compactor.plan(buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答"),
                buildTurn(5L, "三问啊", "三答"))).getCoveredThroughMessageId());
        // 各轮原文相同：按每条消息自己的字符数累计，不因文本重复而错位
        aiProperties.getSession().getCompaction().setKeepTokens(2);
        assertEquals(4L, compactor.plan(buildView(buildTurn(1L, "问", "答"), buildTurn(3L, "问", "答"),
                buildTurn(5L, "问", "答"), buildTurn(7L, "问", "答"))).getCoveredThroughMessageId());
        // 按条数保留时同样只保留完整的轮：保留 3 条落在一轮中间时，该轮整轮进入摘要；保留 4 条时恰好两轮
        aiProperties.getSession().getCompaction().setKeepTokens(10000);
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答"),
                buildTurn(5L, "三问", "三答"));
        assertEquals(4L, compactor.plan(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setKeepMessages(3)))
                .getCoveredThroughMessageId());
        assertEquals(2L, compactor.plan(view.setCompactionConfig(new AiAgentDO.CompactionConfig().setKeepMessages(4)))
                .getCoveredThroughMessageId());
    }

    @Test
    public void testPlan_latestTurnAlwaysKept() {
        // 最近一轮即使超出保留预算也保留；只有一轮时没有可整理的前缀
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        assertEquals(2L, compactor.plan(buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "很长的第二轮提问", "很长的第二轮回复")))
                .getCoveredThroughMessageId());
        assertNull(compactor.plan(buildView(buildTurn(1L, "很长的第一轮提问", "很长的第一轮回复"))));
    }

    @Test
    public void testPlan_inputLimitShortensBoundary() {
        // 输入超限：缩短本次覆盖的上界，不跳过任何一轮
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问二问", "二答二答"),
                buildTurn(5L, "三问", "三答"));
        // 每条消息连同角色前缀、换行计入：一轮 16 个字符；余量只够纳入第一轮，第二轮留到以后
        mockInputBudget(null, 20);

        assertEquals(2L, compactor.plan(view).getCoveredThroughMessageId());
    }

    @Test
    public void testPlan_firstTurnExceedsInputLimit() {
        // 首个待覆盖的整轮本身就超限：不推进覆盖边界，也不跳过它去覆盖后面的轮
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        AiSessionCompactor.View view = buildView(buildTurn(1L, "很长的第一轮提问", "很长的第一轮回复"), buildTurn(3L, "二", "二"),
                buildTurn(5L, "三问", "三答"));
        mockInputBudget(null, 12);

        assertNull(compactor.plan(view));
    }

    @Test
    public void testPlan_inputLimitCountsBaseSummary() {
        // 已有摘要、系统指令和提示骨架都占用摘要输入：基线摘要越长，本次能纳入的轮越少
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        String summaryText = "已有的摘要比较长，占掉了大部分输入预算";
        AiSessionCompactor.View view = buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问二问", "二答二答"),
                buildTurn(5L, "三问", "三答")).setSummary(buildSummary(900L, summaryText, 0L)).setSummaryText(summaryText);

        // 余量按没有摘要时计算，够纳入两轮；带上已有摘要后只够纳入第一轮
        mockInputBudget(null, 32);
        assertEquals(2L, compactor.plan(view).getCoveredThroughMessageId());
        assertEquals(4L, compactor.plan(buildView(buildTurn(1L, "一问一问", "一答一答"), buildTurn(3L, "二问二问", "二答二答"),
                buildTurn(5L, "三问", "三答"))).getCoveredThroughMessageId());
        // 已有摘要本身就占满输入：没有可整理的范围
        mockInputBudget(null, summaryText.length() - 4);
        assertNull(compactor.plan(view));
    }

    @Test
    public void testCompact_outputBounded() {
        // 输出有界：输出 Token 上限独立于对话（模型配置更小时取更小的）；流内只保留长度上限以内的正文。
        // 达到上限后继续读到本次调用结束：最后一个只带用量、不带正文的分块仍交给请求日志采集
        aiProperties.getSession().getCompaction().setSummaryMaxLength(10);
        AiModelDO model = buildModel(null);
        AtomicInteger emitted = new AtomicInteger();
        ChatResponse usageChunk = new ChatResponse(Collections.emptyList(),
                ChatResponseMetadata.builder().usage(new DefaultUsage(100, 20, 120)).build());
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.concat(Flux.range(0, 10000)
                .doOnNext(index -> emitted.incrementAndGet()).map(index -> buildChunk("摘要片段")), Flux.just(usageChunk)));
        mockCompact(model);
        AtomicInteger checked = new AtomicInteger();
        AtomicInteger modelCalls = new AtomicInteger();

        AiSessionMessageDO summary = compactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID),
                new AiAgentDO().setId(1L), model, MESSAGE_ID, buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(buildTurn(1L, "一问", "一答")).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, checked::incrementAndGet, modelCalls::incrementAndGet);

        // 正文按上限截断；上游没有被提前取消，读完了全部分块，末尾只带用量的分块已交给请求日志采集
        assertEquals("摘要片段摘要片段摘要", AiSessionUtils.getText(summary.getParts()));
        assertEquals(10000, emitted.get());
        verify(requestLogService).setCreateReqDTO(any(), same(usageChunk), anyString());
        // 执行权校验三次：调用模型前、进落库事务前、落库事务内取得行锁之后
        assertEquals(3, checked.get());
        // 摘要模型调用只通知一次
        assertEquals(1, modelCalls.get());
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals(Integer.valueOf(1024), captor.getValue().getOptions().getMaxTokens());
        // 系统指令、已有摘要、待整理的对话都在输入里
        assertTrue(captor.getValue().getInstructions().get(1).getText().contains("用户：一问\n助手：一答\n"));
    }

    @Test
    public void testCompact_noticeOrderInSummaryInput() {
        AiModelDO model = buildModel(null);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("摘要")));
        mockCompact(model);
        // 被整理的助手消息：[正文, 通知, 正文, 已回答的提问]
        AiSessionMessageDO.Ask answered = buildAsk("call_1",
                ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)));
        AiSessionMessageDO assistant = buildAskMessage(2L, "先说", answered);
        List<AiSessionMessageDO.Part> parts = new ArrayList<>();
        parts.add(assistant.getParts().get(0));
        parts.add(buildNoticePart(3001L, "第一个结果"));
        parts.addAll(AiSessionUtils.buildTextParts("再说"));
        parts.add(assistant.getParts().get(1));
        List<AiSessionMessageDO> covered = ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "一问"),
                assistant.setParts(parts));

        compactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                buildView(covered, buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(covered).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {}, () -> {});

        // 摘要输入按分块顺序：通知不前置到正文之前，提问文本（含回答）在最后
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        String input = captor.getValue().getInstructions().get(1).getText();
        int first = input.indexOf("助手：先说");
        int notice = input.indexOf("第一个结果");
        int second = input.indexOf("再说");
        int ask = input.indexOf("【向用户提问】");
        assertTrue(first >= 0 && first < notice && notice < second && second < ask, input);
    }

    @Test
    public void testCompact_confirmRawExcludedFromSummaryInput() {
        AiModelDO model = buildModel(null);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("摘要")));
        mockCompact(model);
        // 被整理的助手消息：已允许并执行完的工具调用确认，原始入参与结果只在服务端使用
        AiSessionMessageDO.Ask confirm = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_1").setToolName("send_notice").setArguments("{\"receiver\":\"法务部\",\"token\":\"sk-123\"}")
                .setExecuteTime(System.currentTimeMillis()).setResult("已发送，回执号 R-9527");
        List<AiSessionMessageDO> covered = ImmutableList.of(buildMessage(1L, AiSessionMessageRoleEnum.USER, "一问"),
                buildAskMessage(2L, "先确认", confirm));

        compactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                buildView(covered, buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(covered).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {}, () -> {});

        // 断言：摘要输入只有工具名与用户的决定，不带原始入参与执行结果（摘要正文会下发前端），也不断言工具已执行
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        String input = captor.getValue().getInstructions().get(1).getText();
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
    public void testCompact_outputMaxTokensUsesSmallerModelLimit() {
        AiModelDO model = buildModel(512);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("摘要")));
        mockCompact(model);

        compactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(buildTurn(1L, "一问", "一答")).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {}, () -> {});

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals(Integer.valueOf(512), captor.getValue().getOptions().getMaxTokens());
    }

    @Test
    public void testCompact_executionLostBeforePersist() {
        // 模型调用期间失去执行权：落库前的校验抛出异常，不落摘要，也不按请求编号回读
        AiModelDO model = buildModel(null);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("摘要")));
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any())).thenReturn(new AiRequestLogCreateReqDTO());
        AtomicInteger checked = new AtomicInteger();

        assertThrows(IllegalStateException.class, () -> compactor.compact(
                new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(buildTurn(1L, "一问", "一答")).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {
                    if (checked.incrementAndGet() > 1) {
                        throw new IllegalStateException("生成任务执行权已失效");
                    }
                }, () -> {}));

        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        verify(sessionMessageService, never()).getCompactSummaryMessageByRequestId(any(), any());
    }

    @Test
    public void testCompact_executionLostInTransaction() {
        // 进落库事务时还持有执行权，等行锁期间失效：事务内的校验抛出异常，不落摘要，也不按请求编号回读
        AiModelDO model = buildModel(null);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("摘要")));
        mockCompact(model);
        AtomicInteger checked = new AtomicInteger();

        assertThrows(IllegalStateException.class, () -> compactor.compact(
                new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L), model, MESSAGE_ID,
                buildView(buildTurn(1L, "一问", "一答"), buildTurn(3L, "二问", "二答")),
                new AiSessionCompactor.Plan().setCoveredMessages(buildTurn(1L, "一问", "一答")).setCoveredThroughMessageId(2L),
                AiSessionCompactionTriggerEnum.AUTO, () -> {
                    if (checked.incrementAndGet() > 2) {
                        throw new IllegalStateException("生成任务执行权已失效");
                    }
                }, () -> {}));

        // 落库事务把同一个执行权校验带了进去
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), any(), any());
        verify(sessionMessageService, never()).getCompactSummaryMessageByRequestId(any(), any());
    }

    // ========== 测试数据 ==========

    /**
     * 设置摘要输入上限：固定占用（系统指令、已有摘要、提示骨架）之外，留给待整理对话的字符数为 chars
     */
    private void mockInputBudget(String summaryText, int chars) {
        long total = compactor.getInputOverheadChars(summaryText) + chars;
        // 估算按 2 个字符 1 个 Token：向上取整，余量最多多出 1 个字符
        aiProperties.getSession().getCompaction().setInputMaxTokens((int) ((total + 1) / 2));
    }

    private void mockCompact(AiModelDO model) {
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any())).thenReturn(new AiRequestLogCreateReqDTO());
        // 落库事务内会再校验一次执行权：这里照样调用，校验抛出异常时不落摘要
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            invocation.<Runnable>getArgument(2).run();
            return invocation.getArgument(1);
        });
    }

    private static AiModelDO buildModel(Integer maxTokens) {
        return new AiModelDO().setId(2L).setProviderId(1L).setModel("gpt-4o").setName("gpt-4o").setMaxOutputTokens(maxTokens)
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType());
    }

    private static ChatResponse buildChunk(String text) {
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage(text))));
    }

    /**
     * 模拟覆盖边界 minId 之后的普通消息：按编号升序完整读取
     */
    private void mockMessages(long minId, AiSessionMessageDO... messages) {
        when(sessionMessageService.getNormalSessionMessageList(SESSION_ID, minId, MESSAGE_ID))
                .thenReturn(new ArrayList<>(ImmutableList.copyOf(messages)));
    }

    @SafeVarargs
    private static AiSessionCompactor.View buildView(List<AiSessionMessageDO>... turns) {
        List<AiSessionMessageDO> messages = new ArrayList<>();
        for (List<AiSessionMessageDO> turn : turns) {
            messages.addAll(turn);
        }
        return new AiSessionCompactor.View().setSessionId(SESSION_ID).setAssistantMessageId(MESSAGE_ID).setMessages(messages);
    }

    private static List<AiSessionMessageDO> buildTurn(Long userMessageId, String question, String answer) {
        return ImmutableList.of(buildMessage(userMessageId, AiSessionMessageRoleEnum.USER, question),
                buildMessage(userMessageId + 1, AiSessionMessageRoleEnum.ASSISTANT, answer));
    }

    private static AiSessionMessageDO buildMessage(Long id, AiSessionMessageRoleEnum role, String text) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(role.getRole())
                .setParts(AiSessionUtils.buildTextParts(text))
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
    }

    private static AiSessionMessageDO buildSummary(Long id, String text, Long coveredThroughMessageId) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.SUMMARY.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildCompactSummaryParts(text, AiSessionMessageDO.Compaction.builder()
                        .trigger(AiSessionCompactionTriggerEnum.AUTO.getTrigger()).coveredThroughMessageId(coveredThroughMessageId)
                        .baseSummaryMessageId(0L).build()));
    }

}
