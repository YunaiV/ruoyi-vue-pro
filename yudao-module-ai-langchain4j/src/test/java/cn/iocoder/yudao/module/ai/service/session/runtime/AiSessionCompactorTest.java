package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionCompactionTriggerEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesOutputItem;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionCompactor} 的单元测试：回复开始前压缩的覆盖范围只推进连续、已闭合的轮次，当前提问与最近一轮（含待答、已答待续的提问）不进摘要；
 * 摘要输入不带工具原文；连续两次压缩后，边界之后的原文、附件与提问续接不漏不重
 *
 * @author 芋道源码
 */
public class AiSessionCompactorTest extends BaseMockitoUnitTest {

    private static final Long SESSION_ID = 10L;
    private static final Long USER_ID = 100L;
    /**
     * 本轮助手消息编号：大于所有历史消息
     */
    private static final Long ASSISTANT_MESSAGE_ID = 1000L;

    @InjectMocks
    private AiSessionCompactor sessionCompactor;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();
    @Mock
    private AiSessionMessageService sessionMessageService;
    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;
    @Mock
    private StreamingChatModel chatModel;

    /**
     * 会话里已落库的普通消息与摘要消息，按编号升序；查询桩按它过滤
     */
    private final List<AiSessionMessageDO> messages = new ArrayList<>();
    private final AtomicLong summaryId = new AtomicLong(900);

    @BeforeEach
    public void setUp() {
        // 查询桩：普通消息按编号区间（不含两端）过滤；最新摘要取编号最大的摘要消息
        lenient().when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), anyLong()))
                .thenAnswer(invocation -> messages.stream()
                        .filter(message -> !AiSessionMessageRoleEnum.isSummary(message.getRole()))
                        .filter(message -> message.getId() > (Long) invocation.getArgument(1)
                                && message.getId() < (Long) invocation.getArgument(2))
                        .collect(Collectors.toCollection(ArrayList::new)));
        lenient().when(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID)).thenAnswer(invocation -> {
            AiSessionMessageDO latest = null;
            for (AiSessionMessageDO message : messages) {
                if (AiSessionMessageRoleEnum.isSummary(message.getRole())) {
                    latest = message;
                }
            }
            return latest;
        });
        // 摘要落库桩：追加为摘要消息
        lenient().when(sessionMessageService.createCompactSummaryMessage(eq(ASSISTANT_MESSAGE_ID), any(), any()))
                .thenAnswer(invocation -> {
                    AiSessionMessageDO summary = ((AiSessionMessageDO) invocation.getArgument(1)).setId(summaryId.incrementAndGet());
                    messages.add(summary);
                    return summary;
                });
        lenient().when(modelService.getChatModel(any(), eq(SESSION_ID))).thenReturn(chatModel);
        lenient().when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new AiRequestLogCreateReqDTO());
    }

    // ========== 覆盖范围 ==========

    @Test
    public void testPlan_keepLatestTurnWithAnsweredAsk() {
        // 准备参数：保留的近期原文只够一轮；最近一轮是已回答、待续接的提问
        aiProperties.getSession().getCompaction().setKeepMessages(1);
        addMessage(1L, AiSessionMessageRoleEnum.USER, "第一问");
        addMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一答");
        addMessage(3L, AiSessionMessageRoleEnum.USER, "发通知");
        messages.add(buildConfirmMessage(4L, "{\"receiver\":\"法务部\"}", "已发送"));
        addMessage(5L, AiSessionMessageRoleEnum.USER, "选一个方案");
        messages.add(buildAnsweredAskMessage(6L));

        // 调用：续接占位之前的视图
        AiSessionCompactor.View view = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0);
        AiSessionCompactor.Plan plan = sessionCompactor.plan(view);
        // 断言：只覆盖已闭合的前两轮，边界落在第二轮末尾；最近一轮（原提问与已回答的提问）不进摘要
        assertEquals(ImmutableList.of(1L, 2L, 3L, 4L), getIds(plan.getCoveredMessages()));
        assertEquals(4L, plan.getCoveredThroughMessageId());
    }

    @Test
    public void testPlan_onlyLatestTurn() {
        // 准备参数：视图里只有最近一轮（单轮很长也不切开）
        aiProperties.getSession().getCompaction().setKeepMessages(1);
        addMessage(1L, AiSessionMessageRoleEnum.USER, "唯一的一问");
        addMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "很长的回答");

        // 调用，并断言：没有可整理的完整前缀，不推进边界
        assertNull(sessionCompactor.plan(sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0)));
    }

    @Test
    public void testLoadView_excludeCurrentQuestionAndGenerating() {
        // 准备参数：末尾是本轮的当前提问；中间有异常残留的生成中占位
        addMessage(1L, AiSessionMessageRoleEnum.USER, "第一问");
        addMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一答");
        messages.add(buildMessage(3L, AiSessionMessageRoleEnum.ASSISTANT, "半截回复")
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
        addMessage(4L, AiSessionMessageRoleEnum.USER, "当前提问");

        // 调用
        AiSessionCompactor.View view = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0);
        // 断言：当前提问由调用方另行追加，生成中的占位不进视图，也就不会进摘要
        assertEquals(ImmutableList.of(1L, 2L), getIds(view.getMessages()));
    }

    // ========== 摘要输入 ==========

    @Test
    public void testCompact_summaryInputExcludeToolRaw() {
        // 准备参数：第一轮带普通工具调用（展示用的入参、结果）与已允许并执行的确认（仅服务端使用的原始入参、结果）
        aiProperties.getSession().getCompaction().setKeepMessages(2);
        addMessage(1L, AiSessionMessageRoleEnum.USER, "查订单并通知法务");
        AiSessionMessageDO answered = buildConfirmMessage(2L, "{\"receiver\":\"RAW_ARGUMENT\"}", "RAW_RESULT");
        List<AiSessionMessageDO.Part> parts = new ArrayList<>();
        parts.add(new AiSessionMessageDO.Part().setId("t1").setType("tool").setToolCall(new AiSessionMessageDO.ToolCall()
                .setName("query_order").setInput(ImmutableMap.<String, Object>of("orderNo", "TOOL_INPUT")).setOutput("TOOL_OUTPUT")));
        parts.add(new AiSessionMessageDO.Part().setId("x1").setType("text").setText("订单已查到"));
        parts.addAll(answered.getParts());
        answered.setParts(parts);
        messages.add(answered);
        addMessage(3L, AiSessionMessageRoleEnum.USER, "第二问");
        addMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "第二答");
        mockSummaryModel("第一轮的摘要");
        // 断言：没进摘要时，回放给模型的历史仍按原 tool call 带上执行结果，重建与现状一致
        List<ChatMessage> history = sessionCompactor.buildHistoryMessages(
                sessionCompactor.loadView(SESSION_ID, 3L, buildModel(), null, 0));
        assertEquals(3, history.size());
        assertEquals("call_confirm", ((AiMessage) history.get(1)).toolExecutionRequests().get(0).id());
        assertEquals("RAW_RESULT", ((ToolExecutionResultMessage) history.get(2)).text());
        AiSessionCompactor.View view = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0);
        AiSessionCompactor.Plan plan = sessionCompactor.plan(view);

        // 调用
        AiSessionMessageDO summary = compact(view, plan);
        // 断言：摘要输入有正文与确认的工具名、决定，没有工具原文
        String prompt = captureSummaryPrompt();
        assertTrue(prompt.contains("查订单并通知法务"));
        assertTrue(prompt.contains("订单已查到"));
        assertTrue(prompt.contains("【工具调用确认】send_notice"));
        assertTrue(prompt.contains("（用户已允许）"));
        for (String raw : ImmutableList.of("TOOL_INPUT", "TOOL_OUTPUT", "RAW_ARGUMENT", "RAW_RESULT", "工具已执行")) {
            assertFalse(prompt.contains(raw), raw);
        }
        assertEquals(2L, AiSessionUtils.getCompaction(summary.getParts()).getCoveredThroughMessageId());
    }

    // ========== 连续压缩 ==========

    @Test
    public void testCompact_twiceThenContinueAsk() {
        // 准备参数：四轮对话，最后一轮带附件、提问已回答待续接；每次只保留最近一轮
        aiProperties.getSession().getCompaction().setKeepMessages(2);
        addMessage(1L, AiSessionMessageRoleEnum.USER, "第一问");
        addMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一答");
        addMessage(3L, AiSessionMessageRoleEnum.USER, "第二问");
        addMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "第二答");
        messages.add(buildMessage(5L, AiSessionMessageRoleEnum.USER, "看附件后选方案")
                .setAttachmentUrls(ImmutableList.of("https://example.com/plan.pdf")));
        messages.add(buildAnsweredAskMessage(6L));

        // 调用：第一次压缩覆盖前两轮
        mockSummaryModel("摘要一");
        AiSessionCompactor.View view = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0);
        AiSessionMessageDO first = compact(view, sessionCompactor.plan(view));
        // 断言：边界在第二轮末尾，没有已有摘要
        assertEquals(4L, AiSessionUtils.getCompaction(first.getParts()).getCoveredThroughMessageId());
        assertEquals(0L, AiSessionUtils.getCompaction(first.getParts()).getBaseSummaryMessageId());

        // 调用：重读视图，只剩最近一轮，没有可整理的前缀，第二次不推进
        AiSessionCompactor.View reloaded = sessionCompactor.reloadView(view);
        assertEquals(ImmutableList.of(5L, 6L), getIds(reloaded.getMessages()));
        assertNull(sessionCompactor.plan(reloaded));

        // 准备参数：又多了一轮（续接完成后用户继续提问），再次压缩
        addMessage(7L, AiSessionMessageRoleEnum.ASSISTANT, "已按方案 A 处理");
        addMessage(8L, AiSessionMessageRoleEnum.USER, "第四问");
        addMessage(9L, AiSessionMessageRoleEnum.ASSISTANT, "第四答");
        mockSummaryModel("摘要二");
        AiSessionCompactor.View third = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0);
        AiSessionMessageDO second = compact(third, sessionCompactor.plan(third));
        // 断言：基于第一次的摘要，边界前进到附件那一轮的末尾（含续接的回复）
        assertEquals(first.getId(), AiSessionUtils.getCompaction(second.getParts()).getBaseSummaryMessageId());
        assertEquals(7L, AiSessionUtils.getCompaction(second.getParts()).getCoveredThroughMessageId());
        assertTrue(captureSummaryPrompt().contains("摘要一"));

        // 断言：最终视图是「摘要二 + 第四轮」，首条是用户消息，之前各轮不重复回放
        List<ChatMessage> history = sessionCompactor.buildHistoryMessages(sessionCompactor.reloadView(third));
        assertEquals(3, history.size());
        assertEquals(AiSessionCompactor.SUMMARY_MESSAGE_PREFIX + "摘要二", ((UserMessage) history.get(0)).singleText());
        assertEquals("第四问", ((UserMessage) history.get(1)).singleText());
        assertEquals("第四答", ((AiMessage) history.get(2)).text());
    }

    @Test
    public void testLoadView_attachmentTurnKeptForContinuation() {
        // 准备参数：已有摘要覆盖到第二轮；最近一轮带附件、提问已回答待续接
        addMessage(1L, AiSessionMessageRoleEnum.USER, "第一问");
        addMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一答");
        messages.add(buildSummaryMessage(3L, 2L));
        messages.add(buildMessage(4L, AiSessionMessageRoleEnum.USER, "看附件后选方案")
                .setAttachmentUrls(ImmutableList.of("https://example.com/plan.pdf")));
        messages.add(buildAnsweredAskMessage(5L));

        // 调用
        AiSessionCompactor.View view = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0);
        List<ChatMessage> history = sessionCompactor.buildHistoryMessages(view);
        // 断言：摘要 + 带附件的原提问（续接时由运行时替换为恢复了附件的提问）+ 原 tool call 与回答，各一次
        assertEquals(ImmutableList.of(4L, 5L), getIds(view.getMessages()));
        assertEquals(4, history.size());
        assertTrue(((UserMessage) history.get(0)).singleText().startsWith(AiSessionCompactor.SUMMARY_MESSAGE_PREFIX));
        assertEquals("看附件后选方案", ((UserMessage) history.get(1)).singleText());
        assertEquals("call_ask", ((AiMessage) history.get(2)).toolExecutionRequests().get(0).id());
        assertEquals("call_ask", ((ToolExecutionResultMessage) history.get(3)).id());
        assertEquals(ImmutableList.of("https://example.com/plan.pdf"), view.getMessages().get(0).getAttachmentUrls());
    }

    @Test
    public void testBuildHistoryMessages_responsesReplayChain() {
        // 准备参数：上一轮同一模型的已回答提问；本轮先 ask_question（之前执行过 order_query），回答后再工具调用确认，同一模型连续暂停
        addMessage(1L, AiSessionMessageRoleEnum.USER, "上一轮");
        messages.add(buildResponsesAskMessage(2L, "call_old", "enc-old"));
        addMessage(3L, AiSessionMessageRoleEnum.USER, "查订单");
        AiSessionMessageDO asked = buildResponsesAskMessage(4L, "call_ask", "enc-ask");
        AiSessionMessageDO confirmed = buildConfirmMessage(5L, "{}", "已发送").setModelId(2L);
        AiAskQuestionUtils.getAsk(confirmed.getParts()).setResponsesItems(AiAskQuestionUtils.buildResponsesItems(null,
                ImmutableList.of(reasoning("enc-confirm"), call("call_confirm", "send_notice"))));
        messages.add(asked);
        messages.add(confirmed);
        AiSessionCompactor.View view = sessionCompactor.loadView(SESSION_ID, ASSISTANT_MESSAGE_ID, buildModel(), null, 0)
                .setResponsesReplayModelId(2L);

        // 调用，并断言：本轮连续两次暂停都按输出项原顺序回放；上一轮只回放原 tool call，不带密文
        assertEquals(ImmutableList.of("user", "ai:call_old", "result:call_old", "user", "ai:enc-1|call_1", "result:call_1",
                "ai:enc-ask|call_ask", "result:call_ask", "ai:enc-confirm|call_confirm", "result:call_confirm"),
                describeHistory(sessionCompactor.buildHistoryMessages(view)));
        // 断言：估算计入实际回放的之前批次（工具结果）
        long replayTokens = view.getTokens();
        assertTrue(replayTokens > view.setResponsesReplayModelId(null).getTokens());

        // 调用，并断言：中途切换模型，切换之前的暂停不回放密文；最后一次暂停是其它模型时都不回放
        view.setResponsesReplayModelId(2L);
        asked.setModelId(3L);
        assertEquals(ImmutableList.of("ai:call_ask", "result:call_ask", "ai:enc-confirm|call_confirm", "result:call_confirm"),
                describeHistory(sessionCompactor.buildHistoryMessages(view)).subList(4, 8));
        asked.setModelId(2L);
        confirmed.setModelId(3L);
        List<String> history = describeHistory(sessionCompactor.buildHistoryMessages(view));
        assertFalse(String.join(",", history).contains("enc-"));
        // 断言：没有回放时不计输出项，上一轮同一模型的输出项也不计
        assertEquals(view.getTokens(), view.setResponsesReplayModelId(null).getTokens());
    }

    // ========== 测试数据 ==========

    private AiSessionMessageDO compact(AiSessionCompactor.View view, AiSessionCompactor.Plan plan) {
        assertNotNull(plan);
        return sessionCompactor.compact(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID), new AiAgentDO().setId(1L),
                buildModel(), ASSISTANT_MESSAGE_ID, view, plan, AiSessionCompactionTriggerEnum.AUTO, () -> { }, () -> { });
    }

    /**
     * 摘要模型：按固定正文回复
     */
    private void mockSummaryModel(String text) {
        reset(chatModel);
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onPartialResponse(text);
            handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(text)).build());
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
    }

    /**
     * 取最近一次摘要请求的用户提示
     */
    private String captureSummaryPrompt() {
        ArgumentCaptor<ChatRequest> captor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(captor.capture(), any(StreamingChatResponseHandler.class));
        List<ChatMessage> requestMessages = captor.getValue().messages();
        return ((UserMessage) requestMessages.get(requestMessages.size() - 1)).singleText();
    }

    private void addMessage(Long id, AiSessionMessageRoleEnum role, String text) {
        messages.add(buildMessage(id, role, text));
    }

    private static AiSessionMessageDO buildMessage(Long id, AiSessionMessageRoleEnum role, String text) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(role.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()).setParts(AiSessionUtils.buildTextParts(text));
    }

    /**
     * 已允许并执行过的工具调用确认
     */
    private static AiSessionMessageDO buildConfirmMessage(Long id, String arguments, String result) {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments(arguments)
                .setExecuteTime(System.currentTimeMillis()).setResult(result).setContinuationMessageId(id + 1);
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(new ArrayList<>(Collections.singletonList(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("send_notice").setAsk(ask)))));
    }

    /**
     * 已回答的 ask_question
     */
    private static AiSessionMessageDO buildAnsweredAskMessage(Long id) {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question")
                .setArguments("{}").setQuestions(new ArrayList<>(Collections.singletonList(new AiSessionMessageDO.AskQuestion(
                        "选哪个？", "方案", ImmutableList.of(new AiSessionMessageDO.AskOption("A", "快")), false))))
                .setAnswers(new ArrayList<>(Collections.singletonList(new AiSessionMessageDO.AskAnswer(
                        ImmutableList.of("A"), null, null))));
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(new ArrayList<>(Collections.singletonList(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask)))));
    }

    /**
     * 同一模型（编号 2）生成的已回答 ask_question：之前执行过 order_query（结果较长），保存了 Responses 输出项
     */
    private static AiSessionMessageDO buildResponsesAskMessage(Long id, String toolCallId, String encryptedContent) {
        AiSessionMessageDO message = buildAnsweredAskMessage(id).setModelId(2L);
        AiSessionMessageDO.Ask ask = AiAskQuestionUtils.getAsk(message.getParts()).setToolCallId(toolCallId);
        ask.setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                AiAskQuestionUtils.buildResponsesBatchItems(ImmutableList.of(reasoning("enc-1"), call("call_1", "order_query")),
                        ImmutableList.of(ToolExecutionResultMessage.from("call_1", "order_query", StrUtil.repeat("货", 400)))),
                ImmutableList.of(reasoning(encryptedContent), call(toolCallId, "ask_question"))));
        return message;
    }

    private static OpenAiResponsesOutputItem reasoning(String encryptedContent) {
        return new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_REASONING).setId("rs_" + encryptedContent)
                .setEncryptedContent(encryptedContent);
    }

    private static OpenAiResponsesOutputItem call(String callId, String name) {
        return new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL).setId("fc_" + callId)
                .setCallId(callId).setName(name).setArguments("{}");
    }

    /**
     * 历史消息摘要：用户消息为 user；助手消息为「ai:」+ 输出项（reasoning 为加密内容、调用为 call_id），没有输出项时为调用编号；工具结果为「result:编号」
     */
    private static List<String> describeHistory(List<ChatMessage> history) {
        List<String> result = new ArrayList<>();
        for (ChatMessage message : history) {
            if (message instanceof ToolExecutionResultMessage) {
                result.add("result:" + ((ToolExecutionResultMessage) message).id());
            } else if (message instanceof AiMessage) {
                List<String> keys = new ArrayList<>();
                List<OpenAiResponsesOutputItem> items = OpenAiResponsesDelegateStreamingChatModel.getOutputItems((AiMessage) message);
                for (OpenAiResponsesOutputItem item : items) {
                    keys.add(item.getEncryptedContent() != null ? item.getEncryptedContent() : item.getCallId());
                }
                if (items.isEmpty() && ((AiMessage) message).hasToolExecutionRequests()) {
                    ((AiMessage) message).toolExecutionRequests().forEach(toolCall -> keys.add(toolCall.id()));
                }
                result.add("ai:" + String.join("|", keys));
            } else {
                result.add("user");
            }
        }
        return result;
    }

    private static AiSessionMessageDO buildSummaryMessage(Long id, Long coveredThroughMessageId) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.SUMMARY.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildCompactSummaryParts("已有摘要", AiSessionMessageDO.Compaction.builder()
                        .trigger(AiSessionCompactionTriggerEnum.AUTO.getTrigger())
                        .coveredThroughMessageId(coveredThroughMessageId).baseSummaryMessageId(0L).build()));
    }

    private static AiModelDO buildModel() {
        return new AiModelDO().setId(2L).setProviderId(1L).setModel("gpt-4o").setName("gpt-4o")
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType());
    }

    private static List<Long> getIds(List<AiSessionMessageDO> list) {
        return list.stream().map(AiSessionMessageDO::getId).collect(Collectors.toList());
    }

}
