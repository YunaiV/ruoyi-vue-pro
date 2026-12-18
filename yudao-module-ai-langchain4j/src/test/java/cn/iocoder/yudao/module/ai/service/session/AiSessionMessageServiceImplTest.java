package cn.iocoder.yudao.module.ai.service.session;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageAnswerReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageToolConfirmReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionNoticeStatusEnum;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai.util.AiSubAgentUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.redisson.client.RedisTimeoutException;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionMessageServiceImpl} 的单元测试：覆盖发送前校验（会话归属、Agent 可用、联网、并发生成）、
 * 一轮消息落库、投递失败补偿、续传与停止
 *
 * @author 芋道源码
 */
@Import(AiSessionMessageServiceImpl.class)
public class AiSessionMessageServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long SESSION_ID = 1L;
    private static final Long AGENT_ID = 10L;
    private static final Long MODEL_ID = 20L;

    @Resource
    private AiSessionMessageServiceImpl sessionMessageService;

    @MockitoSpyBean
    private AiSessionMessageMapper sessionMessageMapper;

    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private AiSessionService sessionService;
    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiSessionStreamRuntime sessionStreamRuntime;
    @MockitoBean
    private AiKnowledgeChunkService knowledgeChunkService;
    @MockitoBean
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @MockitoBean
    private AiSensitiveWordConfigService sensitiveWordConfigService;

    private final SseEmitter openEmitter = new SseEmitter();
    private final SseEmitter errorEmitter = new SseEmitter();

    @BeforeEach
    public void setUp() {
        when(sessionStreamRuntime.openFollow(any(), any(), any())).thenReturn(openEmitter);
        when(sessionStreamRuntime.error(anyString())).thenReturn(errorEmitter);
        when(modelService.validateChatModel(any(), any())).thenReturn(new AiModelDO().setId(MODEL_ID).setModel("gpt-4o"));
        // 内容安全：默认没有命中，原样返回
        when(sensitiveWordConfigService.filterSensitiveWord(any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
        when(sessionService.validateSessionMy(any(), any())).thenAnswer(invocation -> new AiSessionDO()
                .setId(invocation.getArgument(1)).setAgentId(AGENT_ID).setUserId(USER_ID));
    }

    // ========== 发送 ==========

    @Test
    public void testSendSessionMessageStream_success() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);

        SseEmitter emitter = sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setContent("你好，介绍一下自己"));

        // 断言：返回结果流
        assertSame(openEmitter, emitter);
        // 断言：用户消息（完成，text part）+ 助手占位（生成中）
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(SESSION_ID);
        assertEquals(2, messages.size());
        AiSessionMessageDO userMessage = messages.get(0);
        assertEquals(AiSessionMessageRoleEnum.USER.getRole(), userMessage.getRole());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), userMessage.getStatus());
        assertEquals("你好，介绍一下自己", userMessage.getParts().get(0).getText());
        AiSessionMessageDO assistantMessage = messages.get(1);
        assertEquals(AiSessionMessageRoleEnum.ASSISTANT.getRole(), assistantMessage.getRole());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), assistantMessage.getStatus());
        // 断言：首条消息生成标题、刷新活跃时间、按助手消息编号投递（携带 Agent 与会话，用于请求日志）
        verify(sessionService).updateSessionTitle(SESSION_ID, "你好，介绍一下自己");
        verify(sessionService).touchSession(SESSION_ID);
        verify(sessionStreamRuntime).submit(eq(assistantMessage.getId()), eq(AGENT_ID), eq(SESSION_ID),
                eq("你好，介绍一下自己"), isNull());
        // 断言：跟随会话，回复结束后同一连接继续接收子 Agent 结束与新的回复
        verify(sessionStreamRuntime).openFollow(SESSION_ID, assistantMessage.getId(), null);
        verify(sessionStreamRuntime, never()).open(any(), any());
    }

    @Test
    public void testSendSessionMessageStream_sensitiveWordReplaced() {
        mockSession("已有标题");
        mockAgent(false);
        when(sensitiveWordConfigService.filterSensitiveWord(any(), eq("底价是多少"))).thenReturn("***是多少");

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setContent("底价是多少"));

        // 断言：落库与投递的都是替换后的内容
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(SESSION_ID);
        assertEquals("***是多少", messages.get(0).getParts().get(0).getText());
        verify(sessionStreamRuntime).submit(eq(messages.get(1).getId()), eq(AGENT_ID), eq(SESSION_ID), eq("***是多少"), isNull());
    }

    @Test
    public void testSendSessionMessageStream_sensitiveWordBlocked() {
        mockSession("已有标题");
        mockAgent(false);
        when(sensitiveWordConfigService.filterSensitiveWord(any(), any())).thenThrow(exception(SENSITIVE_WORD_BLOCKED));

        // 断言：返回错误流，不落库、不投递
        assertSame(errorEmitter, sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setContent("底价是多少")));
        verify(sessionStreamRuntime).error(SENSITIVE_WORD_BLOCKED.getMsg());
        assertTrue(sessionMessageMapper.selectListBySessionId(SESSION_ID).isEmpty());
        verify(sessionStreamRuntime, never()).submit(any(), any(), any(), any(), any());
    }

    @Test
    public void testSendSessionMessageStream_attachmentNormalized() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        String url = "https://s3.example.com/ai/a.pdf?X-Amz-Signature=abc";

        sessionMessageService.sendSessionMessageStream(USER_ID,
                buildSendReqVO().setAttachmentUrls(ImmutableList.of(" " + url + " ", url, "  ")));

        AiSessionMessageDO userMessage = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(0);
        assertEquals(ImmutableList.of(url), userMessage.getAttachmentUrls());
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(),
                eq(ImmutableList.of(url)));
    }

    @Test
    public void testSendSessionMessageStream_ollamaImageRejected() {
        // mock 方法（本轮模型是 Ollama）
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        when(modelService.validateChatModel(any(), any())).thenReturn(new AiModelDO().setId(MODEL_ID)
                .setModel("qwen2.5vl").setPlatform(AiPlatformEnum.OLLAMA.getPlatform()));
        // 准备参数
        AiSessionMessageSendReqVO reqVO = buildSendReqVO().setAttachmentUrls(ImmutableList.of("https://s3.example.com/ai/cat.png"));

        // 调用
        SseEmitter emitter = sessionMessageService.sendSessionMessageStream(USER_ID, reqVO);
        // 断言：返回明确的错误，不落库、不投递（不会调用模型）
        assertSame(errorEmitter, emitter);
        verify(sessionStreamRuntime).error(exception(SESSION_MESSAGE_IMAGE_URL_NOT_SUPPORTED,
                AiPlatformEnum.OLLAMA.getName()).getMessage());
        assertTrue(sessionMessageMapper.selectListBySessionId(SESSION_ID).isEmpty());
        verify(sessionStreamRuntime, never()).submit(any(), any(), any(), any(), any());
    }

    @Test
    public void testSendSessionMessageStream_ollamaNonImageAttachment() {
        // mock 方法（本轮模型是 Ollama）
        mockSession("已有标题");
        mockAgent(false);
        when(modelService.validateChatModel(any(), any())).thenReturn(new AiModelDO().setId(MODEL_ID)
                .setModel("qwen2.5").setPlatform(AiPlatformEnum.OLLAMA.getPlatform()));
        // 准备参数：非图片附件按文本读取，不受图片限制
        String url = "https://s3.example.com/ai/guide.pdf";

        // 调用
        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setAttachmentUrls(ImmutableList.of(url)));
        // 断言：照常落库、投递
        assertEquals(2, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(), eq(ImmutableList.of(url)));
    }

    @Test
    public void testSendSessionMessageStream_imageOtherPlatform() {
        // mock 方法（本轮模型是 OpenAI）
        mockSession("已有标题");
        mockAgent(false);
        when(modelService.validateChatModel(any(), any())).thenReturn(new AiModelDO().setId(MODEL_ID)
                .setModel("gpt-4o").setPlatform(AiPlatformEnum.OPENAI.getPlatform()));
        // 准备参数
        String url = "https://s3.example.com/ai/cat.png";

        // 调用
        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setAttachmentUrls(ImmutableList.of(url)));
        // 断言：图片链接原样落库并投递
        AiSessionMessageDO userMessage = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(0);
        assertEquals(ImmutableList.of(url), userMessage.getAttachmentUrls());
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(), eq(ImmutableList.of(url)));
    }

    @Test
    public void testBuildSessionMessageRespList_attachments() {
        String signed = "https://s3.example.com/ai/a.pdf?X-Amz-Signature=temp";
        String plain = "https://example.com/docs/guide.pdf";
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()).setAttachmentUrls(ImmutableList.of(signed, plain));
        sessionMessageMapper.insert(message);

        List<AiSessionMessageRespVO> list = sessionMessageService.buildSessionMessageRespList(ImmutableList.of(message));

        List<AiSessionMessageRespVO.Attachment> attachments = list.get(0).getAttachments();
        assertEquals("a.pdf", attachments.get(0).getName());
        assertEquals(signed, attachments.get(0).getUrl());
        assertEquals("guide.pdf", attachments.get(1).getName());
        assertEquals(plain, attachments.get(1).getUrl());
    }

    @Test
    public void testBuildSessionMessageRespList_removeResponsesItems() {
        // 准备参数：提问保存了 OpenAI Responses 输出项（同一轮多份加密 reasoning、之前的工具批次）
        List<AiSessionMessageDO.ResponsesItem> items = ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_REASONING)
                        .setEncryptedContent("enc-1").setSummary("先查订单")
                        .setAttributes(ImmutableMap.of(AiAskQuestionUtils.RESPONSES_ATTRIBUTE_ITEM_ID, "rs_1")),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_REASONING)
                        .setEncryptedContent("enc-1b")
                        .setAttributes(ImmutableMap.of(AiAskQuestionUtils.RESPONSES_ATTRIBUTE_ITEM_ID, "rs_1b")),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId("call_1").setToolName("order_query").setArguments("{}"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_RESULT)
                        .setToolCallId("call_1").setToolName("order_query").setResult("订单已发货"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_REASONING)
                        .setEncryptedContent("enc-2")
                        .setAttributes(ImmutableMap.of(AiAskQuestionUtils.RESPONSES_ATTRIBUTE_ITEM_ID, "rs_2")),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId("call_ask").setToolName("ask_question").setArguments("{}"));
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question")
                .setArguments("{}").setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("发货方式？", "发货",
                        ImmutableList.of(new AiSessionMessageDO.AskOption("快递", "次日达"),
                                new AiSessionMessageDO.AskOption("自提", "到店取")), false)))
                .setResponsesItems(items);
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(ImmutableList.of(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask))));
        sessionMessageMapper.insert(message);
        AiSessionMessageDO saved = sessionMessageMapper.selectById(message.getId());

        // 调用
        List<AiSessionMessageRespVO> list = sessionMessageService.buildSessionMessageRespList(ImmutableList.of(saved));
        // 断言：下发的提问没有输出项与加密内容，题目照常下发
        AiSessionMessageDO.Ask respAsk = AiAskQuestionUtils.getAsk(list.get(0).getParts());
        assertNotNull(respAsk);
        assertNull(respAsk.getResponsesItems());
        assertEquals("发货方式？", respAsk.getQuestions().get(0).getQuestion());
        String json = JsonUtils.toJsonString(list.get(0).getParts());
        assertFalse(json.contains("enc-"));
        assertFalse(json.contains("rs_1"));
        // 断言：落库的数据不受影响，续接时仍可回放
        assertEquals(6, AiAskQuestionUtils.getAsk(saved.getParts()).getResponsesItems().size());
        assertEquals("enc-1b", AiAskQuestionUtils.getAsk(saved.getParts()).getResponsesItems().get(1).getEncryptedContent());
    }

    @Test
    public void testCancelSessionMessageGeneration_failedNotSwallowed() {
        AiSessionMessageDO compacting = insertGeneratingAssistant(1L);
        AiSessionMessageDO redisDown = insertGeneratingAssistant(2L);
        // 正在整理上下文，停止被拒绝：原样抛出，由删除会话的调用方中止删除
        doThrow(exception(SESSION_MESSAGE_COMPACTING)).when(sessionStreamRuntime).cancelMessage(compacting.getId(), false);
        // 删除会话在事务内调用：锁定读取需要事务
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        assertServiceException(() -> transactionTemplate.executeWithoutResult(status ->
                sessionMessageService.cancelSessionMessageGeneration(ImmutableList.of(1L))), SESSION_MESSAGE_COMPACTING);

        // 停止意图没有落地的其他失败同样不吞掉
        doThrow(new IllegalStateException("redis down")).when(sessionStreamRuntime).cancelMessage(redisDown.getId(), false);
        assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(status ->
                sessionMessageService.cancelSessionMessageGeneration(ImmutableList.of(2L))));
    }

    @Test
    public void testSendSessionMessageStream_notFirstNoTitle() {
        mockSession("已有标题");
        mockAgent(false);

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());
        verify(sessionService, never()).updateSessionTitle(any(), any());
    }

    @Test
    public void testSendSessionMessageStream_sessionNotMine() {
        when(sessionService.validateSessionMyWritable(USER_ID, SESSION_ID)).thenThrow(exception(SESSION_NOT_EXISTS));

        assertSame(errorEmitter, sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO()));
        verify(sessionStreamRuntime).error(SESSION_NOT_EXISTS.getMsg());
        assertEquals(0, sessionMessageMapper.selectCount());
    }

    @Test
    public void testSendSessionMessageStream_agentNotAccessible() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenThrow(exception(AGENT_NOT_ACCESSIBLE, "私有 Agent"));

        assertSame(errorEmitter, sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO()));
        verify(sessionStreamRuntime).error("Agent(私有 Agent)不可用：不存在或无权使用");
        verify(sessionStreamRuntime, never()).submit(any(), any(), any(), any(), any());
        assertEquals(0, sessionMessageMapper.selectCount());
    }

    @Test
    public void testSendSessionMessageStream_webSearchDisabled() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setWebSearch(true));
        verify(sessionStreamRuntime).error(SESSION_WEB_SEARCH_DISABLED.getMsg());
        assertEquals(0, sessionMessageMapper.selectCount());
    }

    @Test
    public void testSendSessionMessageStream_webSearchEnabled() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(true);

        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setModelId(MODEL_ID));
        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setWebSearch(true).setReasoningLevel(" high "));

        // 断言：用户消息记录本轮快照：锁内读取的会话模型、联网、思考档位
        AiSessionMessageDO userMessage = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(0);
        assertEquals(MODEL_ID, userMessage.getModelId());
        assertEquals("gpt-4o", userMessage.getModel());
        assertTrue(userMessage.getWebSearch());
        assertEquals("high", userMessage.getReasoningLevel());
        verify(modelService).validateChatModel(null, MODEL_ID);
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(), isNull());
    }

    @Test
    public void testSendSessionMessageStream_reasoningLevelLong() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        String reasoningLevel = StrUtil.repeat("x", 33);

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setReasoningLevel(reasoningLevel));

        // 断言：超过 32 个字符的档位原样保存，不截断、不置空；无效档位在执行时回退模型默认档位
        AiSessionMessageDO userMessage = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(0);
        assertEquals(reasoningLevel, userMessage.getReasoningLevel());
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(), isNull());
    }

    @Test
    public void testSendSessionMessageStream_generating() {
        mockSession("已有标题");
        mockAgent(false);
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setParts(new ArrayList<>()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());
        verify(sessionStreamRuntime).error(SESSION_MESSAGE_GENERATING.getMsg());
        assertEquals(1, sessionMessageMapper.selectCount());
    }

    @Test
    public void testSendSessionMessageStream_concurrentGenerating() {
        mockSession("已有标题");
        mockAgent(false);
        // 模拟并发：第一次检查（事务外）时没有生成中的回复，等本请求拿到会话行锁（刷新活跃时间）时，另一个请求已提交了生成中的占位
        // 另一个请求的占位在独立事务中提交，不随本请求的事务回滚
        TransactionTemplate otherTransaction = new TransactionTemplate(transactionManager);
        otherTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        doAnswer(invocation -> {
            otherTransaction.executeWithoutResult(status -> sessionMessageMapper.insert(new AiSessionMessageDO()
                    .setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                    .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus())));
            return null;
        }).when(sessionService).touchSession(SESSION_ID);

        assertSame(errorEmitter, sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO()));
        // 断言：第二个请求返回明确错误，不落库用户消息与第二条占位，也不投递生成任务
        verify(sessionStreamRuntime).error(SESSION_MESSAGE_GENERATING.getMsg());
        verify(sessionStreamRuntime, never()).submit(any(), any(), any(), any(), any());
        assertEquals(1, sessionMessageMapper.selectCount());
    }

    @Test
    public void testSendSessionMessageStream_submitFail() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        doThrow(new IllegalStateException("redis down")).when(sessionStreamRuntime)
                .submit(any(), any(), any(), any(), any());

        assertSame(errorEmitter, sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO()));
        verify(sessionStreamRuntime).error("会话提交失败，请稍后重试");
        // 断言：助手占位回填为失败，不会一直停留在生成中
        AiSessionMessageDO assistantMessage = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), assistantMessage.getStatus());
    }

    // ========== 续传、停止 ==========

    @Test
    public void testResumeSessionMessageStream_notAssistant() {
        AiSessionMessageDO userMessage = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        sessionMessageMapper.insert(userMessage);

        assertSame(errorEmitter, sessionMessageService.resumeSessionMessageStream(USER_ID, userMessage.getId(), null));
        verify(sessionStreamRuntime).error(SESSION_MESSAGE_NOT_EXISTS.getMsg());
    }

    @Test
    public void testResumeSessionMessageStream_success() {
        AiSessionMessageDO assistantMessage = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistantMessage);

        assertSame(openEmitter, sessionMessageService.resumeSessionMessageStream(USER_ID, assistantMessage.getId(), "3"));
        verify(sessionService).validateSessionMy(USER_ID, SESSION_ID);
        // 根会话跟随：从断点之后续传（检查任务丢失），回复结束后同一连接继续接收
        verify(sessionStreamRuntime).openFollow(SESSION_ID, assistantMessage.getId(), "3");
        verify(sessionStreamRuntime, never()).open(any(), any());
    }

    @Test
    public void testResumeSessionMessageStream_subAgentSession() {
        // 子 Agent 会话（只读，例如直接调用续传）：后台子 Agent 可能仍在排队，不判定任务丢失；也不跟随会话
        Long childSessionId = SESSION_ID + 1;
        AiSessionMessageDO assistantMessage = new AiSessionMessageDO().setSessionId(childSessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistantMessage);
        when(sessionService.validateSessionMy(USER_ID, childSessionId)).thenReturn(new AiSessionDO().setId(childSessionId)
                .setParentSessionId(SESSION_ID).setUserId(USER_ID));
        when(sessionStreamRuntime.open(any(), any(), anyBoolean())).thenReturn(openEmitter);

        assertSame(openEmitter, sessionMessageService.resumeSessionMessageStream(USER_ID, assistantMessage.getId(), null));
        verify(sessionStreamRuntime).open(assistantMessage.getId(), null, false);
        verify(sessionStreamRuntime, never()).open(any(), any());
        verify(sessionStreamRuntime, never()).openFollow(any(), any(), any());
    }

    @Test
    public void testStopSessionMessageMy() {
        AiSessionMessageDO generating = insertAssistantMessage(SESSION_ID, AiSessionMessageStatusEnum.GENERATING.getStatus());

        sessionMessageService.stopSessionMessageMy(USER_ID, generating.getId());

        // 按消息所属会话校验归属；只停止这一条，可延后到压缩结束，不按会话查找
        verify(sessionService).validateSessionMy(USER_ID, SESSION_ID);
        verify(sessionStreamRuntime).cancelMessage(generating.getId(), true);
        verify(sessionStreamRuntime, never()).cancel(any(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    public void testStopSessionMessageMy_finished(int status) {
        // 迟到的停止：指定的消息已结束（完成、失败、已停止），之后又有生成中的新一轮
        AiSessionMessageDO finished = insertAssistantMessage(SESSION_ID, status);
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        insertAssistantMessage(SESSION_ID, AiSessionMessageStatusEnum.GENERATING.getStatus());

        sessionMessageService.stopSessionMessageMy(USER_ID, finished.getId());

        // 校验归属后不处理：新一轮不受影响
        verify(sessionService).validateSessionMy(USER_ID, SESSION_ID);
        verify(sessionStreamRuntime, never()).cancelMessage(any(), anyBoolean());
        verify(sessionStreamRuntime, never()).cancel(any(), anyBoolean());
    }

    @Test
    public void testStopSessionMessageMy_invalidMessage() {
        // 用户消息、不存在的消息：不能停止，也不校验会话
        AiSessionMessageDO user = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        assertServiceException(() -> sessionMessageService.stopSessionMessageMy(USER_ID, user.getId()),
                SESSION_MESSAGE_NOT_EXISTS);
        assertServiceException(() -> sessionMessageService.stopSessionMessageMy(USER_ID, -1L),
                SESSION_MESSAGE_NOT_EXISTS);
        verify(sessionService, never()).validateSessionMy(any(), any());
        verify(sessionStreamRuntime, never()).cancelMessage(any(), anyBoolean());
    }

    @Test
    public void testStopSessionMessageMy_subAgent() {
        // 同步子 Agent：只随上层回复停止，不能单独停止
        AiSessionMessageDO sync = insertAssistantMessage(SESSION_ID + 1, AiSessionMessageStatusEnum.GENERATING.getStatus());
        when(sessionService.validateSessionMy(USER_ID, SESSION_ID + 1)).thenReturn(new AiSessionDO().setId(SESSION_ID + 1)
                .setParentSessionId(SESSION_ID));
        assertServiceException(() -> sessionMessageService.stopSessionMessageMy(USER_ID, sync.getId()),
                SESSION_SUB_AGENT_READ_ONLY);
        verify(sessionStreamRuntime, never()).cancelMessage(any(), anyBoolean());

        // 后台子 Agent：可以单独停止
        AiSessionMessageDO background = insertAssistantMessage(SESSION_ID + 2, AiSessionMessageStatusEnum.GENERATING.getStatus());
        when(sessionService.validateSessionMy(USER_ID, SESSION_ID + 2)).thenReturn(new AiSessionDO().setId(SESSION_ID + 2)
                .setParentSessionId(SESSION_ID).setNoticeStatus(AiSessionNoticeStatusEnum.PENDING.getStatus()));
        sessionMessageService.stopSessionMessageMy(USER_ID, background.getId());
        verify(sessionStreamRuntime).cancelMessage(background.getId(), true);
    }

    @Test
    public void testStopSessionMessageMy_notOwner() {
        // 其他用户会话中的消息：按消息所属会话校验归属时拒绝，不停止
        AiSessionMessageDO generating = insertAssistantMessage(SESSION_ID + 1, AiSessionMessageStatusEnum.GENERATING.getStatus());
        when(sessionService.validateSessionMy(USER_ID, SESSION_ID + 1)).thenThrow(exception(SESSION_NOT_EXISTS));

        assertServiceException(() -> sessionMessageService.stopSessionMessageMy(USER_ID, generating.getId()),
                SESSION_NOT_EXISTS);
        verify(sessionStreamRuntime, never()).cancelMessage(any(), anyBoolean());
    }

    private AiSessionMessageDO insertAssistantMessage(Long sessionId, Integer status) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>()).setStatus(status);
        sessionMessageMapper.insert(message);
        return message;
    }

    // ========== 查询、删除 ==========

    @Test
    public void testGetSessionMessagePage_latestPageAscending() {
        for (int i = 0; i < 3; i++) {
            sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                    .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        }
        AiSessionMessagePageReqVO reqVO = new AiSessionMessagePageReqVO();
        reqVO.setSessionId(SESSION_ID);
        reqVO.setPageNo(1);
        reqVO.setPageSize(2);

        PageResult<AiSessionMessageDO> page = sessionMessageService.getSessionMessagePage(reqVO);
        assertEquals(3, page.getTotal());
        assertEquals(2, page.getList().size());
        assertTrue(page.getList().get(0).getId() < page.getList().get(1).getId());
    }

    @Test
    public void testGetMaxSessionMessageIdAndDelete() {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        sessionMessageMapper.insert(message);
        // 生成中、失败的更大编号消息不参与：只取指定状态的最大编号
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.FAILED.getStatus()));
        Integer success = AiSessionMessageStatusEnum.SUCCESS.getStatus();
        assertNull(sessionMessageService.getMaxSessionMessageId(ImmutableList.of(), success));
        assertEquals(message.getId(), sessionMessageService.getMaxSessionMessageId(ImmutableList.of(SESSION_ID), success));

        sessionMessageService.deleteSessionMessageListBySessionIds(ImmutableList.of(SESSION_ID));
        assertEquals(0, sessionMessageMapper.selectCount());
    }

    // ========== 发送补偿、标题、续传；追加新一轮（重新生成、编辑后重发） ==========

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    public void testSendSessionMessageStream_submitTimeoutAfterWorkerCompleted(int status) {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        // 投递实际成功，worker 在投递超时前已回填终态
        doAnswer(invocation -> {
            Long messageId = invocation.getArgument(0);
            sessionMessageMapper.updateById(new AiSessionMessageDO().setId(messageId).setStatus(status)
                    .setParts(AiSessionUtils.buildTextParts("worker 已回填")));
            throw new RedisTimeoutException("投递响应丢失");
        }).when(sessionStreamRuntime).submit(any(), any(), any(), any(), any());

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());

        // 补偿只更新生成中的消息，已有终态和内容不被覆盖
        AiSessionMessageDO assistant = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        assertEquals(status, assistant.getStatus());
        assertEquals("worker 已回填", assistant.getParts().get(0).getText());
        verify(sessionStreamRuntime, never()).openFollow(any(), any(), any());
    }

    @Test
    public void testSendSessionMessageStream_openFailedKeepsGenerating() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        when(sessionStreamRuntime.openFollow(any(), any(), any())).thenThrow(new IllegalStateException("SSE 不可用"));

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());

        // 已投递任务不因 SSE 异常而被标失败
        AiSessionMessageDO assistant = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), assistant.getStatus());
        verify(sessionStreamRuntime).submit(eq(assistant.getId()), eq(AGENT_ID), eq(SESSION_ID), eq("你好"), isNull());
        verify(sessionStreamRuntime).error("会话提交失败，请稍后重试");
    }

    @Test
    public void testSendSessionMessageStream_compensationFailedKeepsOriginalError() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        doThrow(exception(SESSION_NOT_EXISTS)).when(sessionStreamRuntime)
                .submit(any(), any(), any(), any(), any());
        doThrow(new IllegalStateException("数据库不可用")).when(sessionMessageMapper)
                .updateByIdAndStatus(any(), any(), any());

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());

        // 补偿异常不替换原投递业务异常
        verify(sessionStreamRuntime).error(SESSION_NOT_EXISTS.getMsg());
        verify(sessionStreamRuntime, never()).openFollow(any(), any(), any());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(),
                sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1).getStatus());
    }

    @ParameterizedTest
    @ValueSource(ints = {47, 48, 49, 50, 51, 100})
    public void testCreateRoundMessages_titleLength(int length) {
        AiSessionDO session = new AiSessionDO().setId(SESSION_ID).setTitle(AiSessionDO.TITLE_DEFAULT);
        String title = StrUtil.repeat("问", length);

        sessionMessageService.createRoundMessages(session, new AiAgentDO(), "  " + title + "  ", null, false, null);

        verify(sessionService).updateSessionTitle(SESSION_ID, length > 50 ? StrUtil.repeat("问", 47) + "..." : title);
    }

    @Test
    public void testCreateRoundMessages_existingMessagesKeepTitle() {
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        AiSessionDO session = new AiSessionDO().setId(SESSION_ID).setTitle(AiSessionDO.TITLE_DEFAULT);

        sessionMessageService.createRoundMessages(session, new AiAgentDO(), "已有消息不覆盖标题", null, false, null);

        verify(sessionService, never()).updateSessionTitle(anyLong(), anyString());
    }

    @Test
    public void testFailGeneratingAssistantMessage() {
        AiSessionMessageDO generating = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(generating);
        AiSessionMessageDO stopped = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus());
        sessionMessageMapper.insert(stopped);
        AiSessionMessageDO user = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);

        // 只把生成中的助手消息标记为失败；已有终态、非助手消息不改动
        assertTrue(sessionMessageService.failGeneratingAssistantMessage(generating.getId()));
        assertFalse(sessionMessageService.failGeneratingAssistantMessage(generating.getId()));
        assertFalse(sessionMessageService.failGeneratingAssistantMessage(stopped.getId()));
        assertFalse(sessionMessageService.failGeneratingAssistantMessage(user.getId()));
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), sessionMessageMapper.selectById(generating.getId()).getStatus());
        assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), sessionMessageMapper.selectById(stopped.getId()).getStatus());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), sessionMessageMapper.selectById(user.getId()).getStatus());
    }

    @Test
    public void testSendSessionMessageStream_regenerateAndEditResendAppendNewRound() {
        mockSession("已有标题");
        mockAgent(false);

        // 重新生成、编辑后重发都是用同一发送接口追加新一轮：不覆盖、不删除历史消息
        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setContent("原提问"));
        AiSessionMessageDO firstAssistant = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(firstAssistant.getId())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setContent("原提问"));
        AiSessionMessageDO secondAssistant = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(3);
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(secondAssistant.getId())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setContent("编辑后的提问"));

        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(SESSION_ID);
        assertEquals(6, messages.size());
        assertEquals(ImmutableList.of("原提问", "原提问", "编辑后的提问"), ImmutableList.of(
                messages.get(0).getParts().get(0).getText(), messages.get(2).getParts().get(0).getText(),
                messages.get(4).getParts().get(0).getText()));
    }

    @Test
    public void testResumeSessionMessageStream_otherUser() {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(message);
        when(sessionService.validateSessionMy(USER_ID, SESSION_ID)).thenThrow(exception(SESSION_NOT_EXISTS));

        sessionMessageService.resumeSessionMessageStream(USER_ID, message.getId(), null);

        verify(sessionStreamRuntime).error(SESSION_NOT_EXISTS.getMsg());
        verify(sessionStreamRuntime, never()).openFollow(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"validate", "open"})
    public void testResumeSessionMessageStream_unexpectedException(String stage) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(message);
        if ("validate".equals(stage)) {
            when(sessionService.validateSessionMy(USER_ID, SESSION_ID)).thenThrow(new IllegalStateException("数据库不可用"));
        } else {
            when(sessionStreamRuntime.openFollow(any(), any(), any())).thenThrow(new IllegalStateException("SSE 不可用"));
        }

        assertSame(errorEmitter, sessionMessageService.resumeSessionMessageStream(USER_ID, message.getId(), null));
        verify(sessionStreamRuntime).error("会话续传失败，请稍后重试");
    }

    @Test
    public void testGetNormalSessionMessageList() {
        AiSessionMessageDO message1 = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO message2 = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.ASSISTANT);
        insertSummary(message2.getId(), 0L, "req-1");
        AiSessionMessageDO message3 = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO message4 = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.ASSISTANT);
        AiSessionMessageDO summary2 = insertSummary(message2.getId(), 0L, "req-2");
        insertMessage(SESSION_ID + 1, AiSessionMessageRoleEnum.USER);

        // 按编号升序完整读取：不含上界，也不含上下文摘要
        assertEquals(ImmutableList.of(message1.getId(), message2.getId(), message3.getId()), convertList(
                sessionMessageService.getNormalSessionMessageList(SESSION_ID, 0L, message4.getId()), AiSessionMessageDO::getId));
        // 覆盖边界之后：不含边界本身
        assertEquals(ImmutableList.of(message3.getId()), convertList(
                sessionMessageService.getNormalSessionMessageList(SESSION_ID, message2.getId(), message4.getId()), AiSessionMessageDO::getId));
        // 最新摘要按编号倒序取一条
        assertEquals(summary2.getId(), sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID).getId());
        // 消息数、长期记忆归档读取、最大编号都不含摘要；会话展示的列表包含摘要
        assertEquals(4L, sessionMessageService.getSessionMessageCountMap(ImmutableList.of(SESSION_ID)).get(SESSION_ID));
        assertEquals(ImmutableList.of(message1.getId(), message2.getId(), message3.getId(), message4.getId()), convertList(
                sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(ImmutableList.of(SESSION_ID),
                        AiSessionMessageStatusEnum.SUCCESS.getStatus(), 0L, null, 10), AiSessionMessageDO::getId));
        assertEquals(message4.getId(), sessionMessageService.getMaxSessionMessageId(ImmutableList.of(SESSION_ID),
                AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        assertEquals(6, sessionMessageService.getSessionMessageListBySessionId(SESSION_ID).size());
    }

    @Test
    public void testGetSessionMessageCountMap() {
        // mock 数据：会话 1 有用户、助手消息各一条，另有上下文摘要和已删除的消息
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO answer = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.ASSISTANT);
        insertSummary(answer.getId(), 0L, "req-1");
        sessionMessageMapper.deleteById(insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER).getId());
        // mock 数据：会话 2 有一条消息；会话 3 不在查询范围内
        insertMessage(SESSION_ID + 1, AiSessionMessageRoleEnum.ASSISTANT);
        insertMessage(SESSION_ID + 2, AiSessionMessageRoleEnum.USER);
        // 准备参数：会话 4 没有消息
        List<Long> sessionIds = ImmutableList.of(SESSION_ID, SESSION_ID + 1, SESSION_ID + 3);

        // 调用
        Map<Long, Long> result = sessionMessageService.getSessionMessageCountMap(sessionIds);
        // 断言：不含摘要、已删除的消息，没有消息的会话为 0，范围外的会话不返回
        assertEquals(ImmutableMap.of(SESSION_ID, 2L, SESSION_ID + 1, 1L, SESSION_ID + 3, 0L), result);
        // 断言：一次分组统计，不逐个会话计数
        verify(sessionMessageMapper).selectCountMapBySessionIds(sessionIds);
        verify(sessionMessageMapper, never()).selectCountBySessionId(any());
    }

    @Test
    public void testGetSessionMessageCountMap_empty() {
        // 调用
        Map<Long, Long> result = sessionMessageService.getSessionMessageCountMap(ImmutableList.of());
        // 断言：空集合不查库
        assertTrue(result.isEmpty());
        verify(sessionMessageMapper, never()).selectCountMapBySessionIds(any());
    }

    @Test
    public void testCreateCompactSummaryMessage() {
        when(sessionService.lockSession(SESSION_ID)).thenReturn(true);
        AiSessionMessageDO question = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO answer = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.ASSISTANT);
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistant);

        // 1. 校验通过：追加摘要消息，编号大于本轮已落库的消息；执行权在锁定会话之后、插入之前校验一次
        AtomicInteger checked = new AtomicInteger();
        Runnable checker = () -> {
            verify(sessionService, atLeastOnce()).lockSession(SESSION_ID);
            checked.incrementAndGet();
        };
        AiSessionMessageDO summary = sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(answer.getId(), 0L, "req-1"), checker);
        assertTrue(summary.getId() > assistant.getId());
        assertEquals(AiSessionMessageRoleEnum.SUMMARY.getRole(), sessionMessageMapper.selectById(summary.getId()).getRole());
        assertEquals(1, checked.get());
        // 2. 同一请求编号：复用，不重复插入
        assertEquals(summary.getId(), sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(answer.getId(), 0L, "req-1"), checker).getId());
        // 3.1 基线已过期，已有摘要的覆盖范围不小于本次：复用已有的
        assertEquals(summary.getId(), sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(question.getId(), 0L, "req-2"), checker).getId());
        // 3.2 基线已过期，本次覆盖得更多：放弃
        assertNull(sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(answer.getId() + 1, 0L, "req-3"), checker));
        // 4. 基线一致，但覆盖边界没有前进：放弃
        assertNull(sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(answer.getId(), summary.getId(), "req-4"), checker));
        // 5. 本轮助手消息不属于该会话：放弃
        AiSessionMessageDO other = new AiSessionMessageDO().setSessionId(SESSION_ID + 1)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(other);
        assertNull(sessionMessageService.createCompactSummaryMessage(other.getId(),
                buildSummary(answer.getId() + 1, summary.getId(), "req-5"), checker));
        // 6. 本轮助手消息已有终态：放弃
        assertTrue(sessionMessageService.failGeneratingAssistantMessage(assistant.getId()));
        assertNull(sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(answer.getId() + 1, summary.getId(), "req-6"), checker));

        // 只落下一条摘要；没有走到插入的，都不需要校验执行权
        assertEquals(1, sessionMessageMapper.selectList().stream()
                .filter(message -> AiSessionMessageRoleEnum.isSummary(message.getRole())).count());
        assertEquals(1, checked.get());
    }

    @Test
    public void testCreateCompactSummaryMessage_executionLost() {
        // 等行锁期间执行权已失效（被接管、已停止）：锁内的校验抛出异常，不落摘要
        when(sessionService.lockSession(SESSION_ID)).thenReturn(true);
        AiSessionMessageDO answer = insertMessage(SESSION_ID, AiSessionMessageRoleEnum.ASSISTANT);
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistant);

        assertThrows(IllegalStateException.class, () -> sessionMessageService.createCompactSummaryMessage(assistant.getId(),
                buildSummary(answer.getId(), 0L, "req-1"), () -> {
                    throw new IllegalStateException("生成任务执行权已失效");
                }));

        assertNull(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID));
        assertNull(sessionMessageService.getCompactSummaryMessageByRequestId(SESSION_ID, "req-1"));
    }

    @Test
    public void testLockByIdAndSessionIdAndStatus() {
        // 助手消息的行锁：只匹配指定会话下仍在生成中的消息，不改任何字段
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistant);
        AiSessionMessageDO before = sessionMessageMapper.selectById(assistant.getId());
        Integer generating = AiSessionMessageStatusEnum.GENERATING.getStatus();

        assertEquals(1, sessionMessageMapper.updateForLockByIdAndSessionIdAndStatus(assistant.getId(), SESSION_ID, generating));
        assertEquals(before, sessionMessageMapper.selectById(assistant.getId()));
        // 其他会话、已有终态：匹配不到
        assertEquals(0, sessionMessageMapper.updateForLockByIdAndSessionIdAndStatus(assistant.getId(), SESSION_ID + 1, generating));
        assertTrue(sessionMessageService.failGeneratingAssistantMessage(assistant.getId()));
        assertEquals(0, sessionMessageMapper.updateForLockByIdAndSessionIdAndStatus(assistant.getId(), SESSION_ID, generating));
    }

    @Test
    public void testCreateCompactSummaryMessage_sessionDeleted() {
        // 会话已删除：不落摘要
        when(sessionService.lockSession(SESSION_ID)).thenReturn(false);
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistant);

        assertNull(sessionMessageService.createCompactSummaryMessage(assistant.getId(), buildSummary(1L, 0L, "req-1"),
                () -> fail("会话已删除时不会走到执行权校验")));
        assertNull(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID));
    }

    @Test
    public void testUpdateGeneratingAssistantMessage() {
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(assistant);

        // 仍在生成中：回填成功
        assertTrue(sessionMessageService.updateGeneratingAssistantMessage(new AiSessionMessageDO().setId(assistant.getId())
                .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus())));
        // 已有终态：不覆盖
        assertFalse(sessionMessageService.updateGeneratingAssistantMessage(new AiSessionMessageDO().setId(assistant.getId())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())));
        assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), sessionMessageMapper.selectById(assistant.getId()).getStatus());
        // 写入终态之后：检查自动续轮
        verify(sessionService).handleAssistantMessageFinished(assistant.getId());
    }

    @Test
    public void testUpdateGeneratingAssistantMessage_mergeNotice() {
        // 读取后台通知时已落库的通知：结果流写入失败、执行权失效后，按结果流整份回填的分块里没有它
        AiSessionMessageDO.Notice early = new AiSessionMessageDO.Notice().setMessageId(2001L).setText("早期结果");
        AiSessionMessageDO.Notice late = new AiSessionMessageDO.Notice().setMessageId(2002L).setText("后来的结果");
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus())
                .setParts(new ArrayList<>(ImmutableList.of(AiSubAgentUtils.buildNoticePart(early), AiSubAgentUtils.buildNoticePart(late))));
        sessionMessageMapper.insert(assistant);

        // 回填：已落库、但分块中没有的通知按落库顺序插到之后第一条已有通知之前，保持 2001 在 2002 之前；分块中已有的不重复
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(AiSessionUtils.buildTextParts("最终回复"));
        parts.add(AiSubAgentUtils.buildNoticePart(late));
        assertTrue(sessionMessageService.updateGeneratingAssistantMessage(new AiSessionMessageDO().setId(assistant.getId())
                .setParts(parts).setStatus(AiSessionMessageStatusEnum.FAILED.getStatus())));

        List<AiSessionMessageDO.Part> saved = sessionMessageMapper.selectById(assistant.getId()).getParts();
        assertEquals(ImmutableList.of(parts.get(0).getId(), "notice-2001", "notice-2002"), convertList(saved, AiSessionMessageDO.Part::getId));
        assertEquals("早期结果", saved.get(1).getNotice().getText());
        // 已有终态：不再覆盖分块
        assertFalse(sessionMessageService.updateGeneratingAssistantMessage(new AiSessionMessageDO().setId(assistant.getId())
                .setParts(new ArrayList<>()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())));
        assertEquals(3, sessionMessageMapper.selectById(assistant.getId()).getParts().size());
    }

    @Test
    public void testUpdateGeneratingAssistantMessage_mergeNoticeAppend() {
        // 落库顺序：先读到 2001，再读到 2002；结果流只写入了 2001
        AiSessionMessageDO.Notice first = new AiSessionMessageDO.Notice().setMessageId(2001L).setText("先结束");
        AiSessionMessageDO.Notice second = new AiSessionMessageDO.Notice().setMessageId(2002L).setText("后结束");
        AiSessionMessageDO assistant = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus())
                .setParts(new ArrayList<>(ImmutableList.of(AiSubAgentUtils.buildNoticePart(first), AiSubAgentUtils.buildNoticePart(second))));
        sessionMessageMapper.insert(assistant);

        // 回填：缺少的 2002 之后没有已有通知，接在结果流分块的末尾
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(AiSessionUtils.buildTextParts("开始"));
        parts.add(AiSubAgentUtils.buildNoticePart(first));
        parts.addAll(AiSessionUtils.buildTextParts("继续"));
        assertTrue(sessionMessageService.updateGeneratingAssistantMessage(new AiSessionMessageDO().setId(assistant.getId())
                .setParts(parts).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())));

        List<AiSessionMessageDO.Part> saved = sessionMessageMapper.selectById(assistant.getId()).getParts();
        assertEquals(ImmutableList.of(parts.get(0).getId(), "notice-2001", parts.get(2).getId(), "notice-2002"),
                convertList(saved, AiSessionMessageDO.Part::getId));
        assertEquals("后结束", saved.get(3).getNotice().getText());
    }

    @Test
    public void testCancelSessionMessageGeneration() {
        // 两个会话各有生成中的回复；已结束的、用户消息不停止
        Long childSessionId = 2L;
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO rootGenerating = insertGeneratingAssistant(SESSION_ID);
        insertMessage(childSessionId, AiSessionMessageRoleEnum.ASSISTANT);
        AiSessionMessageDO childGenerating = insertGeneratingAssistant(childSessionId);

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                sessionMessageService.cancelSessionMessageGeneration(ImmutableList.of(SESSION_ID, childSessionId)));

        // 按会话顺序锁定读取，再按编号停止；不走按会话的普通快照读取
        verify(sessionMessageMapper).selectIdListBySessionIdAndRoleAndStatusForUpdate(SESSION_ID,
                AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        verify(sessionMessageMapper).selectIdListBySessionIdAndRoleAndStatusForUpdate(childSessionId,
                AiSessionMessageRoleEnum.ASSISTANT.getRole(), AiSessionMessageStatusEnum.GENERATING.getStatus());
        verify(sessionMessageMapper, never()).selectIdListBySessionIdAndRoleAndStatus(any(), any(), any());
        verify(sessionStreamRuntime).cancelMessage(rootGenerating.getId(), false);
        verify(sessionStreamRuntime).cancelMessage(childGenerating.getId(), false);
        verify(sessionStreamRuntime, times(2)).cancelMessage(any(), anyBoolean());
        verify(sessionStreamRuntime, never()).cancel(any(), anyBoolean());
        // 没有会话：不读取、不停止
        sessionMessageService.cancelSessionMessageGeneration(ImmutableList.of());
        verify(sessionStreamRuntime, times(2)).cancelMessage(any(), anyBoolean());
    }

    @Test
    public void testGetGeneratingAssistantMessageIdList() {
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO generating = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(generating);
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));

        assertEquals(ImmutableList.of(generating.getId()), sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID));
    }

    @Test
    public void testGetNextAssistantMessage() {
        AiSessionMessageDO first = insertAssistantMessage(SESSION_ID, AiSessionMessageStatusEnum.SUCCESS.getStatus());
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        insertAssistantMessage(SESSION_ID + 1, AiSessionMessageStatusEnum.GENERATING.getStatus());
        // 已结束的也返回：两次复查之间就结束的自动续轮不漏
        AiSessionMessageDO second = insertAssistantMessage(SESSION_ID, AiSessionMessageStatusEnum.FAILED.getStatus());
        AiSessionMessageDO third = insertAssistantMessage(SESSION_ID, AiSessionMessageStatusEnum.GENERATING.getStatus());

        // 按编号取紧接的一条：跳过用户消息、其他会话的消息
        assertEquals(second.getId(), sessionMessageService.getNextAssistantMessage(SESSION_ID, first.getId()).getId());
        assertEquals(third.getId(), sessionMessageService.getNextAssistantMessage(SESSION_ID, second.getId()).getId());
        assertNull(sessionMessageService.getNextAssistantMessage(SESSION_ID, third.getId()));
    }

    // ========== 工具方法 ==========

    private AiSessionMessageDO insertSummary(Long coveredThroughMessageId, Long baseSummaryMessageId, String requestId) {
        AiSessionMessageDO summary = buildSummary(coveredThroughMessageId, baseSummaryMessageId, requestId);
        sessionMessageMapper.insert(summary);
        return summary;
    }

    private static AiSessionMessageDO buildSummary(Long coveredThroughMessageId, Long baseSummaryMessageId, String requestId) {
        return new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.SUMMARY.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setRequestId(requestId)
                .setParts(AiSessionUtils.buildCompactSummaryParts("摘要正文", AiSessionMessageDO.Compaction.builder().trigger("auto")
                        .coveredThroughMessageId(coveredThroughMessageId).baseSummaryMessageId(baseSummaryMessageId).build()));
    }

    private AiSessionMessageDO insertGeneratingAssistant(Long sessionId) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(message);
        return message;
    }

    private AiSessionMessageDO insertMessage(Long sessionId, AiSessionMessageRoleEnum role) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId).setRole(role.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        sessionMessageMapper.insert(message);
        return message;
    }

    // ========== 回答提问 ==========

    @Test
    public void testAnswerSessionMessage_sensitiveWord() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());

        // 断言：自定义回答被阻断时不登记回答、不投递
        when(sensitiveWordConfigService.filterSensitiveWord(any(), eq("底价"))).thenThrow(exception(SENSITIVE_WORD_BLOCKED));
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), "底价")), SENSITIVE_WORD_BLOCKED);
        assertEquals(1, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        verify(sessionStreamRuntime, never()).submitContinuation(any(), any(), any());
        // 断言：登记的是替换后的自定义回答
        when(sensitiveWordConfigService.filterSensitiveWord(any(), eq("成本价"))).thenReturn("***");
        sessionMessageService.answerSessionMessage(USER_ID, buildAnswerReqVO(message.getId(), ImmutableList.of("A"), "成本价"));
        AiSessionMessageDO.Ask ask = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk();
        assertEquals("***", ask.getAnswers().get(0).getText());
    }

    @Test
    public void testAnswerSessionMessage_success() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());

        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), "  尽快  "));

        // 断言：登记回答（选项 + 去空白的自定义回答），创建续接占位并投递；不打开 SSE 连接，也不新增用户消息
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(SESSION_ID);
        assertEquals(2, messages.size());
        AiSessionMessageDO continuation = messages.get(1);
        assertEquals(continuation.getId(), continuationId);
        assertEquals(AiSessionMessageRoleEnum.ASSISTANT.getRole(), continuation.getRole());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), continuation.getStatus());
        AiSessionMessageDO.Ask ask = messages.get(0).getParts().get(0).getToolCall().getAsk();
        assertEquals(ImmutableList.of("A"), ask.getAnswers().get(0).getOptions());
        assertEquals("尽快", ask.getAnswers().get(0).getText());
        assertEquals(continuation.getId(), ask.getContinuationMessageId());
        assertNotNull(ask.getAnswerTime());
        // 断言：原始调用不变
        assertEquals("call_1", ask.getToolCallId());
        assertEquals("ask_question", ask.getToolName());
        verify(sessionService).touchSession(SESSION_ID);
        verify(sessionStreamRuntime).submitContinuation(continuation.getId(), AGENT_ID, SESSION_ID);
        verify(sessionStreamRuntime, never()).open(any(), any());
        verify(sessionStreamRuntime, never()).error(anyString());
    }

    @Test
    public void testAnswerSessionMessage_utf8() {
        mockSession("已有标题");
        mockAgent(true);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        String text = "用中文🚀、\"引号\"\n换行";

        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), null, text));

        // 断言：多字节、emoji、转义字符原样落库，投递续接
        AiSessionMessageDO.Ask ask = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk();
        assertEquals(text, ask.getAnswers().get(0).getText());
        verify(sessionStreamRuntime).submitContinuation(continuationId, AGENT_ID, SESSION_ID);
    }

    @Test
    public void testAnswerSessionMessage_submitFailThenRetry() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        // 第一次投递失败：返回明确错误码；回答已提交，续接占位保持生成中，不标记失败
        doThrow(new IllegalStateException("redis down")).when(sessionStreamRuntime)
                .submitContinuation(any(), any(), any());
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)), SESSION_MESSAGE_ANSWER_SUBMIT_FAIL);
        AiSessionMessageDO continuation = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), continuation.getStatus());

        // 再次提交（回答不同也不改写）：结果流不存在，重新投递同一占位，返回同一编号
        doNothing().when(sessionStreamRuntime).submitContinuation(any(), any(), any());
        when(sessionStreamRuntime.isResultStreamExists(continuation.getId())).thenReturn(false);
        assertEquals(continuation.getId(), sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("B"), null)));
        assertEquals(2, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        AiSessionMessageDO.Ask ask = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk();
        assertEquals(ImmutableList.of("A"), ask.getAnswers().get(0).getOptions());
        verify(sessionStreamRuntime, times(2)).submitContinuation(continuation.getId(), AGENT_ID, SESSION_ID);
    }

    @Test
    public void testAnswerSessionMessage_duplicate() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null));

        // 重复提交、已开始执行（结果流存在）：返回同一编号，不再投递、不新增消息
        when(sessionStreamRuntime.isResultStreamExists(continuationId)).thenReturn(true);
        assertEquals(continuationId, sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)));
        // 续接已结束（停止、完成）：返回同一编号，由续传接口返回终态，不再投递
        when(sessionStreamRuntime.isResultStreamExists(continuationId)).thenReturn(false);
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(continuationId)
                .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus()));
        assertEquals(continuationId, sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)));
        assertEquals(2, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        verify(sessionStreamRuntime, times(1)).submitContinuation(any(), any(), any());
    }

    @Test
    public void testAnswerSessionMessage_allSkipped() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());

        // 每题都明确跳过：逐题登记跳过、不编造回答，创建续接占位并投递
        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID, buildSkipReqVO(message.getId()));
        AiSessionMessageDO.Ask ask = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk();
        assertEquals(1, ask.getAnswers().size());
        assertTrue(ask.getAnswers().get(0).getSkipped());
        assertNull(ask.getAnswers().get(0).getOptions());
        assertEquals(continuationId, ask.getContinuationMessageId());
        verify(sessionStreamRuntime).submitContinuation(continuationId, AGENT_ID, SESSION_ID);

        // 之后再提交回答：返回同一续接占位，不改写
        assertEquals(continuationId, sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)));
        ask = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk();
        assertTrue(ask.getAnswers().get(0).getSkipped());
        assertEquals(2, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
    }

    @Test
    public void testAnswerSessionMessage_skipAfterAnswered() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null));

        // 已回答后再提交全部跳过：返回同一续接占位，不覆盖已提交的回答
        assertEquals(continuationId, sessionMessageService.answerSessionMessage(USER_ID, buildSkipReqVO(message.getId())));
        AiSessionMessageDO.Ask ask = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk();
        assertNull(ask.getAnswers().get(0).getSkipped());
        assertEquals(ImmutableList.of("A"), ask.getAnswers().get(0).getOptions());
    }

    @Test
    public void testAnswerSessionMessage_partialSkipped() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO.Ask ask = buildAsk();
        ask.getQuestions().add(new AiSessionMessageDO.AskQuestion("何时？", null, ImmutableList.of(), false));
        ask.getQuestions().add(new AiSessionMessageDO.AskQuestion("备注？", null, ImmutableList.of(), false));
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus(), ask);
        AiSessionMessageAnswerReqVO reqVO = buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null);
        AiSessionMessageAnswerReqVO.Answer skipped = buildAnswer(ImmutableList.of("C"), "忽略");
        skipped.setSkipped(true);
        reqVO.setAnswers(ImmutableList.of(reqVO.getAnswers().get(0), skipped, buildAnswer(null, " 无 ")));

        // 回答 + 逐题跳过：按题序登记同一 Ask，跳过的题不保留选项、自定义回答
        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID, reqVO);
        List<AiSessionMessageDO.AskAnswer> answers = sessionMessageMapper.selectById(message.getId())
                .getParts().get(0).getToolCall().getAsk().getAnswers();
        assertEquals(3, answers.size());
        assertEquals(ImmutableList.of("A"), answers.get(0).getOptions());
        assertNull(answers.get(0).getSkipped());
        assertTrue(answers.get(1).getSkipped());
        assertNull(answers.get(1).getOptions());
        assertNull(answers.get(1).getText());
        assertEquals("无", answers.get(2).getText());
        verify(sessionStreamRuntime).submitContinuation(continuationId, AGENT_ID, SESSION_ID);
    }

    @Test
    public void testAnswerSessionMessage_emptyAnswers() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        AiSessionMessageAnswerReqVO reqVO = buildAnswerReqVO(message.getId(), null, null);
        reqVO.setAnswers(null);

        // 没有回答：回答无效，不登记、不投递
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID, reqVO),
                SESSION_MESSAGE_ASK_ANSWER_INVALID, "回答数量与问题数量不一致");
        assertEquals(1, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        verify(sessionStreamRuntime, never()).submitContinuation(any(), any(), any());
    }

    @Test
    public void testAnswerSessionMessage_notMine() {
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        when(sessionService.validateSessionMyWritable(USER_ID, SESSION_ID)).thenThrow(exception(SESSION_NOT_EXISTS));

        // 会话不属于当前用户：走项目常规异常，不登记回答、不投递
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)), SESSION_NOT_EXISTS);
        assertEquals(1, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        assertFalse(AiAskQuestionUtils.isAnswered(sessionMessageMapper.selectById(message.getId())
                .getParts().get(0).getToolCall().getAsk()));
        verify(sessionStreamRuntime, never()).submitContinuation(any(), any(), any());
    }

    @Test
    public void testAnswerSessionMessage_notPending() {
        mockSession("已有标题");
        mockAgent(false);
        // 已停止的回复不能回答
        AiSessionMessageDO stopped = insertAskMessage(AiSessionMessageStatusEnum.STOPPED.getStatus());
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(stopped.getId(), ImmutableList.of("A"), null)), SESSION_MESSAGE_ASK_NOT_PENDING);

        // 工具调用编号不一致：不能回答
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        AiSessionMessageAnswerReqVO otherCall = buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null);
        otherCall.setToolCallId("call_other");
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID, otherCall),
                SESSION_MESSAGE_ASK_NOT_PENDING);

        // 之后已发送过新消息：提问失效
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setParts(AiSessionUtils.buildTextParts("新问题")).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)), SESSION_MESSAGE_ASK_NOT_PENDING);
        verify(sessionStreamRuntime, never()).submitContinuation(any(), any(), any());
    }

    @Test
    public void testAnswerSessionMessage_agentWebSearchDisabled() {
        mockSession("已有标题");
        // Agent 之后关闭了联网：不拦截提交，续接的设置由执行时按原提问快照还原，并按 Agent 开关过滤
        mockAgent(false);
        AiSessionMessageDO message = insertAskMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        Long continuationId = sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null));
        verify(sessionStreamRuntime).submitContinuation(continuationId, AGENT_ID, SESSION_ID);

        // 重复提交、需重新投递时：重投同一占位，同一原提问
        when(sessionStreamRuntime.isResultStreamExists(continuationId)).thenReturn(false);
        assertEquals(continuationId, sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("B"), null)));
        verify(sessionStreamRuntime, times(2)).submitContinuation(continuationId, AGENT_ID, SESSION_ID);
    }

    @Test
    public void testValidateAskAnswers() {
        AiSessionMessageDO.Ask ask = buildAsk();
        // 选项不在题目里、单选多选、空回答、数量不一致
        assertServiceException(() -> AiSessionMessageServiceImpl.validateAskAnswers(ask, ImmutableList.of(buildAnswer(ImmutableList.of("C"), null))),
                SESSION_MESSAGE_ASK_ANSWER_INVALID, "第 1 个问题的选项无效");
        assertServiceException(() -> AiSessionMessageServiceImpl.validateAskAnswers(ask, ImmutableList.of(buildAnswer(ImmutableList.of("A", "B"), null))),
                SESSION_MESSAGE_ASK_ANSWER_INVALID, "第 1 个问题只能选择一项");
        assertServiceException(() -> AiSessionMessageServiceImpl.validateAskAnswers(ask, ImmutableList.of(buildAnswer(null, "  "))),
                SESSION_MESSAGE_ASK_ANSWER_INVALID, "请回答第 1 个问题");
        assertServiceException(() -> AiSessionMessageServiceImpl.validateAskAnswers(ask, ImmutableList.of()),
                SESSION_MESSAGE_ASK_ANSWER_INVALID, "回答数量与问题数量不一致");
        // 多选：可以选多个，也可以只填自定义回答
        ask.getQuestions().get(0).setMultiSelect(true);
        assertEquals(ImmutableList.of("A", "B"), AiSessionMessageServiceImpl.validateAskAnswers(ask,
                ImmutableList.of(buildAnswer(ImmutableList.of("A", "B"), null))).get(0).getOptions());
        assertEquals("其他", AiSessionMessageServiceImpl.validateAskAnswers(ask,
                ImmutableList.of(buildAnswer(null, "其他"))).get(0).getText());
    }

    // ========== 确认工具调用 ==========

    @Test
    public void testConfirmSessionMessageTool_approved() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());

        // 调用
        Long continuationId = sessionMessageService.confirmSessionMessageTool(USER_ID, buildConfirmReqVO(message.getId(), true));
        // 断言：创建续接占位并投递
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(SESSION_ID);
        assertEquals(2, messages.size());
        assertEquals(messages.get(1).getId(), continuationId);
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), messages.get(1).getStatus());
        verify(sessionService).touchSession(SESSION_ID);
        verify(sessionStreamRuntime).submitContinuation(continuationId, AGENT_ID, SESSION_ID);
        // 断言：登记决定；分块结束为成功、已允许，原始调用不变，还没执行
        AiSessionMessageDO.ToolCall toolCall = messages.get(0).getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus(), toolCall.getConfirmStatus());
        assertNotNull(toolCall.getEndTime());
        AiSessionMessageDO.Ask ask = toolCall.getAsk();
        assertTrue(ask.getApproved());
        assertEquals(continuationId, ask.getContinuationMessageId());
        assertNotNull(ask.getAnswerTime());
        assertEquals("call_1", ask.getToolCallId());
        assertEquals("{\"receiver\":\"法务部\"}", ask.getArguments());
        assertNull(ask.getExecuteTime());
    }

    @Test
    public void testConfirmSessionMessageTool_rejected() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());

        // 调用
        Long continuationId = sessionMessageService.confirmSessionMessageTool(USER_ID, buildConfirmReqVO(message.getId(), false));
        // 断言：同样续接；分块结束为失败、已拒绝，回放给模型的是拒绝说明
        verify(sessionStreamRuntime).submitContinuation(continuationId, AGENT_ID, SESSION_ID);
        AiSessionMessageDO.ToolCall toolCall = sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.REJECTED.getStatus(), toolCall.getConfirmStatus());
        assertEquals(AiSessionMessageServiceImpl.TOOL_CONFIRM_REJECTED_ERROR, toolCall.getError());
        assertFalse(toolCall.getAsk().getApproved());
        assertTrue(AiAskQuestionUtils.buildToolResponse(toolCall.getAsk()).contains("拒绝"));
    }

    @Test
    public void testConfirmSessionMessageTool_duplicate() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        Long continuationId = sessionMessageService.confirmSessionMessageTool(USER_ID, buildConfirmReqVO(message.getId(), true));

        // 重复提交（决定不同也不改写）、已开始执行：返回同一编号，不再投递
        when(sessionStreamRuntime.isResultStreamExists(continuationId)).thenReturn(true);
        assertEquals(continuationId, sessionMessageService.confirmSessionMessageTool(USER_ID,
                buildConfirmReqVO(message.getId(), false)));
        assertTrue(sessionMessageMapper.selectById(message.getId()).getParts().get(0).getToolCall().getAsk().getApproved());
        assertEquals(2, sessionMessageMapper.selectListBySessionId(SESSION_ID).size());
        verify(sessionStreamRuntime, times(1)).submitContinuation(any(), any(), any());
    }

    @Test
    public void testConfirmSessionMessageTool_notWaiting() {
        mockSession("已有标题");
        mockAgent(false);
        // 回复已停止：不能确认
        AiSessionMessageDO stopped = insertConfirmMessage(AiSessionMessageStatusEnum.STOPPED.getStatus());
        assertServiceException(() -> sessionMessageService.confirmSessionMessageTool(USER_ID,
                buildConfirmReqVO(stopped.getId(), true)), SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
        // 之后已发送过新消息：确认已失效
        AiSessionMessageDO message = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        assertServiceException(() -> sessionMessageService.confirmSessionMessageTool(USER_ID,
                buildConfirmReqVO(message.getId(), true)), SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
        // 分块编号不对
        AiSessionMessageToolConfirmReqVO otherPart = buildConfirmReqVO(stopped.getId(), true);
        otherPart.setPartId("p9");
        assertServiceException(() -> sessionMessageService.confirmSessionMessageTool(USER_ID, otherPart),
                SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING);
        verify(sessionStreamRuntime, never()).submitContinuation(any(), any(), any());
    }

    @Test
    public void testAnswerSessionMessage_confirmNotAnswerable() {
        mockSession("已有标题");
        mockAgent(false);
        AiSessionMessageDO message = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());

        // 断言：工具调用确认不能走回答提问的接口
        assertServiceException(() -> sessionMessageService.answerSessionMessage(USER_ID,
                buildAnswerReqVO(message.getId(), ImmutableList.of("A"), null)), SESSION_MESSAGE_ASK_NOT_PENDING);
    }

    // ========== 已允许工具的认领与结果 ==========

    @Test
    public void testClaimApprovedToolCall_success() {
        // mock 数据：已允许的确认，续接占位仍在生成中
        AiSessionMessageDO continuation = insertGeneratingAssistant(SESSION_ID);
        AiSessionMessageDO message = insertApprovedConfirmMessage(continuation.getId());
        AtomicInteger checked = new AtomicInteger();

        // 调用：第一次认领
        AiSessionMessageDO.Ask ask = sessionMessageService.claimApprovedToolCall(message.getId(), continuation.getId(),
                SESSION_ID, "call_1", checked::incrementAndGet);
        // 断言：认领到锁内重读的确认，目标与原始入参不变；开始执行的时间已落库；执行权在登记前校验一次
        assertNotNull(ask);
        assertEquals("send_notice", ask.getToolName());
        assertEquals("{\"receiver\":\"法务部\"}", ask.getArguments());
        assertNotNull(ask.getExecuteTime());
        assertEquals(ask.getExecuteTime(), getConfirmAsk(message.getId()).getExecuteTime());
        assertEquals(1, checked.get());
        // 调用：重复投递、接管时再次认领
        assertNull(sessionMessageService.claimApprovedToolCall(message.getId(), continuation.getId(),
                SESSION_ID, "call_1", checked::incrementAndGet));
        // 断言：认领不到，不再校验执行权，登记的时间不变
        assertEquals(1, checked.get());
        assertEquals(ask.getExecuteTime(), getConfirmAsk(message.getId()).getExecuteTime());
    }

    @Test
    public void testClaimApprovedToolCall_notClaimable() {
        // mock 数据：续接占位已有终态；另一组的确认属于别的续接、未允许
        AiSessionMessageDO failed = insertGeneratingAssistant(SESSION_ID);
        AiSessionMessageDO failedConfirm = insertApprovedConfirmMessage(failed.getId());
        assertTrue(sessionMessageService.failGeneratingAssistantMessage(failed.getId()));
        AiSessionMessageDO continuation = insertGeneratingAssistant(SESSION_ID);
        AiSessionMessageDO message = insertApprovedConfirmMessage(continuation.getId());
        AiSessionMessageDO rejected = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        rejected.getParts().get(0).getToolCall().getAsk().setApproved(false).setContinuationMessageId(continuation.getId());
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(rejected.getId()).setParts(rejected.getParts()));
        Runnable checker = () -> fail("条件不满足时不会走到执行权校验");

        // 调用，并断言：续接占位已不在生成中、原 tool call 不一致、续接占位不是本条、会话不一致、用户拒绝，都认领不到
        assertNull(sessionMessageService.claimApprovedToolCall(failedConfirm.getId(), failed.getId(), SESSION_ID, "call_1", checker));
        assertNull(sessionMessageService.claimApprovedToolCall(message.getId(), continuation.getId(), SESSION_ID, "call_2", checker));
        assertNull(sessionMessageService.claimApprovedToolCall(failedConfirm.getId(), continuation.getId(), SESSION_ID, "call_1", checker));
        assertNull(sessionMessageService.claimApprovedToolCall(message.getId(), continuation.getId(), SESSION_ID + 1, "call_1", checker));
        assertNull(sessionMessageService.claimApprovedToolCall(rejected.getId(), continuation.getId(), SESSION_ID, "call_1", checker));
        // 断言：都没有登记开始执行
        assertNull(getConfirmAsk(failedConfirm.getId()).getExecuteTime());
        assertNull(getConfirmAsk(message.getId()).getExecuteTime());
        assertNull(getConfirmAsk(rejected.getId()).getExecuteTime());
    }

    @Test
    public void testClaimApprovedToolCall_executionLost() {
        // mock 数据
        AiSessionMessageDO continuation = insertGeneratingAssistant(SESSION_ID);
        AiSessionMessageDO message = insertApprovedConfirmMessage(continuation.getId());

        // 调用：等行锁期间失去执行权（被接管、已停止）
        assertThrows(IllegalStateException.class, () -> sessionMessageService.claimApprovedToolCall(message.getId(),
                continuation.getId(), SESSION_ID, "call_1", () -> {
                    throw new IllegalStateException("生成任务执行权已失效");
                }));
        // 断言：事务回滚，没有登记；之后持有执行权的一方仍可认领
        assertNull(getConfirmAsk(message.getId()).getExecuteTime());
        assertNotNull(sessionMessageService.claimApprovedToolCall(message.getId(), continuation.getId(),
                SESSION_ID, "call_1", () -> { }));
    }

    @Test
    public void testClaimApprovedToolCall_concurrent() throws Exception {
        // mock 数据
        AiSessionMessageDO continuation = insertGeneratingAssistant(SESSION_ID);
        AiSessionMessageDO message = insertApprovedConfirmMessage(continuation.getId());
        CountDownLatch firstLocked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger secondChecked = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // 调用：第一个执行方取得行锁后停在登记之前；第二个执行方此时认领同一次确认
            Future<AiSessionMessageDO.Ask> first = executor.submit(() -> sessionMessageService.claimApprovedToolCall(
                    message.getId(), continuation.getId(), SESSION_ID, "call_1", () -> {
                        firstLocked.countDown();
                        awaitQuietly(release);
                    }));
            assertTrue(firstLocked.await(5, TimeUnit.SECONDS));
            Future<AiSessionMessageDO.Ask> second = executor.submit(() -> sessionMessageService.claimApprovedToolCall(
                    message.getId(), continuation.getId(), SESSION_ID, "call_1", secondChecked::incrementAndGet));
            Thread.sleep(300);
            release.countDown();

            // 断言：只有一方认领到；另一方等锁后读到已登记，认领不到（或等锁超时），没有走到执行权校验
            AiSessionMessageDO.Ask firstAsk = first.get(10, TimeUnit.SECONDS);
            assertNotNull(firstAsk);
            AiSessionMessageDO.Ask secondAsk;
            try {
                secondAsk = second.get(10, TimeUnit.SECONDS);
            } catch (ExecutionException e) {
                secondAsk = null;
            }
            assertNull(secondAsk);
            assertEquals(0, secondChecked.get());
            assertEquals(firstAsk.getExecuteTime(), getConfirmAsk(message.getId()).getExecuteTime());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    public void testUpdateApprovedToolCallResult() {
        // mock 数据：已认领的确认
        AiSessionMessageDO continuation = insertGeneratingAssistant(SESSION_ID);
        AiSessionMessageDO message = insertApprovedConfirmMessage(continuation.getId());
        AiSessionMessageDO.Ask ask = sessionMessageService.claimApprovedToolCall(message.getId(), continuation.getId(),
                SESSION_ID, "call_1", () -> { });

        // 调用，并断言：不是这次认领（时间不一致）、原 tool call 不一致时不写
        assertFalse(sessionMessageService.updateApprovedToolCallResult(message.getId(), "call_1",
                ask.getExecuteTime() + 1, "其他执行方的结果", () -> { }));
        assertFalse(sessionMessageService.updateApprovedToolCallResult(message.getId(), "call_2",
                ask.getExecuteTime(), "其他执行方的结果", () -> { }));
        // 调用，并断言：失去执行权时不写
        assertThrows(IllegalStateException.class, () -> sessionMessageService.updateApprovedToolCallResult(message.getId(),
                "call_1", ask.getExecuteTime(), "旧执行方的结果", () -> {
                    throw new IllegalStateException("生成任务执行权已失效");
                }));
        assertNull(getConfirmAsk(message.getId()).getResult());
        // 调用，并断言：这次认领写入结果；已有结果时不覆盖
        assertTrue(sessionMessageService.updateApprovedToolCallResult(message.getId(), "call_1",
                ask.getExecuteTime(), "已发送给法务部", () -> { }));
        assertFalse(sessionMessageService.updateApprovedToolCallResult(message.getId(), "call_1",
                ask.getExecuteTime(), "重复的结果", () -> { }));
        AiSessionMessageDO.Ask saved = getConfirmAsk(message.getId());
        assertEquals("已发送给法务部", saved.getResult());
        assertEquals(ask.getExecuteTime(), saved.getExecuteTime());
        assertEquals("已发送给法务部", AiAskQuestionUtils.buildConfirmToolResponse(saved));
    }

    /**
     * 已允许、续接占位为 continuationId、还没执行的确认
     */
    private AiSessionMessageDO insertApprovedConfirmMessage(Long continuationId) {
        AiSessionMessageDO message = insertConfirmMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        message.getParts().get(0).getToolCall().getAsk().setApproved(true).setAnswerTime(System.currentTimeMillis())
                .setContinuationMessageId(continuationId);
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(message.getId()).setParts(message.getParts()));
        return message;
    }

    private AiSessionMessageDO.Ask getConfirmAsk(Long messageId) {
        return AiAskQuestionUtils.getAsk(sessionMessageMapper.selectById(messageId).getParts());
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private AiSessionMessageDO insertConfirmMessage(Integer status) {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setToolCallId("call_1")
                .setToolName("send_notice").setArguments("{\"receiver\":\"法务部\"}");
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status)
                .setParts(new ArrayList<>(ImmutableList.of(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("send_notice")
                                .setStatus(AiSessionMessageToolStatusEnum.RUNNING.getStatus())
                                .setConfirmStatus(AiSessionMessageToolConfirmStatusEnum.WAITING.getStatus())
                                .setStartTime(System.currentTimeMillis()).setAsk(ask)))));
        sessionMessageMapper.insert(message);
        return message;
    }

    private static AiSessionMessageToolConfirmReqVO buildConfirmReqVO(Long messageId, boolean approved) {
        AiSessionMessageToolConfirmReqVO reqVO = new AiSessionMessageToolConfirmReqVO();
        reqVO.setMessageId(messageId);
        reqVO.setPartId("p1");
        reqVO.setApproved(approved);
        return reqVO;
    }

    private AiSessionMessageDO insertAskMessage(Integer status) {
        return insertAskMessage(status, buildAsk());
    }

    private AiSessionMessageDO insertAskMessage(Integer status, AiSessionMessageDO.Ask ask) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status)
                .setParts(new ArrayList<>(ImmutableList.of(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask)))));
        sessionMessageMapper.insert(message);
        return message;
    }

    private static AiSessionMessageDO.Ask buildAsk() {
        return new AiSessionMessageDO.Ask().setToolCallId("call_1").setToolName("ask_question").setArguments("{}")
                .setQuestions(new ArrayList<>(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个？", "方案",
                        ImmutableList.of(new AiSessionMessageDO.AskOption("A", "快"), new AiSessionMessageDO.AskOption("B", "稳")), false))));
    }

    private static AiSessionMessageAnswerReqVO buildAnswerReqVO(Long messageId, List<String> options, String text) {
        AiSessionMessageAnswerReqVO reqVO = new AiSessionMessageAnswerReqVO();
        reqVO.setMessageId(messageId);
        reqVO.setToolCallId("call_1");
        reqVO.setAnswers(ImmutableList.of(buildAnswer(options, text)));
        return reqVO;
    }

    private static AiSessionMessageAnswerReqVO buildSkipReqVO(Long messageId) {
        AiSessionMessageAnswerReqVO reqVO = buildAnswerReqVO(messageId, null, null);
        reqVO.getAnswers().get(0).setSkipped(true);
        return reqVO;
    }

    private static AiSessionMessageAnswerReqVO.Answer buildAnswer(List<String> options, String text) {
        AiSessionMessageAnswerReqVO.Answer answer = new AiSessionMessageAnswerReqVO.Answer();
        answer.setOptions(options);
        answer.setText(text);
        return answer;
    }

    private void mockSession(String title) {
        when(sessionService.validateSessionMyWritable(USER_ID, SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID)
                .setAgentId(AGENT_ID).setUserId(USER_ID).setTitle(title));
    }

    private void mockAgent(boolean webSearchEnabled) {
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(new AiAgentDO().setId(AGENT_ID)
                .setWebSearchEnabled(webSearchEnabled));
    }

    private static AiSessionMessageSendReqVO buildSendReqVO() {
        AiSessionMessageSendReqVO reqVO = new AiSessionMessageSendReqVO();
        reqVO.setSessionId(SESSION_ID);
        reqVO.setContent("你好");
        return reqVO;
    }

}
