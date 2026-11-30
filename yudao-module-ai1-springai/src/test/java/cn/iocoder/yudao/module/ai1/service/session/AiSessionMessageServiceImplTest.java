package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageRespVO;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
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
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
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
    private AiSessionStreamRuntime sessionStreamRuntime;
    @MockitoBean
    private AiKnowledgeChunkService knowledgeChunkService;
    @MockitoBean
    private AiKnowledgeDocumentService knowledgeDocumentService;

    private final SseEmitter openEmitter = new SseEmitter();
    private final SseEmitter errorEmitter = new SseEmitter();

    @BeforeEach
    public void setUp() {
        when(sessionStreamRuntime.open(any(), any())).thenReturn(openEmitter);
        when(sessionStreamRuntime.error(anyString())).thenReturn(errorEmitter);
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
                eq("你好，介绍一下自己"), eq(false), isNull(), isNull());
        verify(sessionStreamRuntime).open(assistantMessage.getId(), null);
    }

    @Test
    public void testSendSessionMessageStream_attachmentNormalized() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        String url = "https://s3.example.com/ai/a.pdf?X-Amz-Signature=abc";

        sessionMessageService.sendSessionMessageStream(USER_ID,
                buildSendReqVO().setAttachmentUrls(List.of(" " + url + " ", url, "  ")));

        AiSessionMessageDO userMessage = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(0);
        assertEquals(List.of(url), userMessage.getAttachmentUrls());
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(), eq(false),
                eq(List.of(url)), isNull());
    }

    @Test
    public void testBuildSessionMessageRespList_attachments() {
        String signed = "https://s3.example.com/ai/a.pdf?X-Amz-Signature=temp";
        String plain = "https://example.com/docs/guide.pdf";
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()).setAttachmentUrls(List.of(signed, plain));
        sessionMessageMapper.insert(message);

        List<AiSessionMessageRespVO> list = sessionMessageService.buildSessionMessageRespList(List.of(message));

        List<AiSessionMessageRespVO.Attachment> attachments = list.get(0).getAttachments();
        assertEquals("a.pdf", attachments.get(0).getName());
        assertEquals(signed, attachments.get(0).getUrl());
        assertEquals("guide.pdf", attachments.get(1).getName());
        assertEquals(plain, attachments.get(1).getUrl());
    }

    @Test
    public void testCancelSessionMessageGeneration() {
        sessionMessageService.cancelSessionMessageGeneration(List.of(1L, 2L));
        // 删除会话前的取消不接受延后生效
        verify(sessionStreamRuntime).cancel(1L, false);
        verify(sessionStreamRuntime).cancel(2L, false);
        sessionMessageService.cancelSessionMessageGeneration(List.of());
        verify(sessionStreamRuntime, times(2)).cancel(any(), anyBoolean());
    }

    @Test
    public void testCancelSessionMessageGeneration_failedNotSwallowed() {
        // 正在整理上下文，停止被拒绝：原样抛出，由删除会话的调用方中止删除
        doThrow(exception(SESSION_MESSAGE_COMPACTING)).when(sessionStreamRuntime).cancel(1L, false);
        assertServiceException(() -> sessionMessageService.cancelSessionMessageGeneration(List.of(1L)), SESSION_MESSAGE_COMPACTING);

        // 停止意图没有落地的其他失败同样不吞掉
        doThrow(new IllegalStateException("redis down")).when(sessionStreamRuntime).cancel(2L, false);
        assertThrows(IllegalStateException.class, () -> sessionMessageService.cancelSessionMessageGeneration(List.of(2L)));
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
        when(sessionService.validateSessionMy(USER_ID, SESSION_ID)).thenThrow(exception(SESSION_NOT_EXISTS));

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
        verify(sessionStreamRuntime, never()).submit(any(), any(), any(), any(), anyBoolean(), any(), any());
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

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO().setWebSearch(true));
        verify(sessionStreamRuntime).submit(any(), eq(AGENT_ID), eq(SESSION_ID), any(), eq(true), isNull(), isNull());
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
        verify(sessionStreamRuntime, never()).submit(any(), any(), any(), any(), anyBoolean(), any(), any());
        assertEquals(1, sessionMessageMapper.selectCount());
    }

    @Test
    public void testSendSessionMessageStream_submitFail() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        doThrow(new IllegalStateException("redis down")).when(sessionStreamRuntime)
                .submit(any(), any(), any(), any(), anyBoolean(), any(), any());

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
        verify(sessionStreamRuntime).open(assistantMessage.getId(), "3");
    }

    @Test
    public void testStopSessionMessageMy() {
        sessionMessageService.stopSessionMessageMy(USER_ID, SESSION_ID);
        verify(sessionService).validateSessionMy(USER_ID, SESSION_ID);
        verify(sessionStreamRuntime).cancel(SESSION_ID);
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
        assertNull(sessionMessageService.getMaxSessionMessageId(List.of(), success));
        assertEquals(message.getId(), sessionMessageService.getMaxSessionMessageId(List.of(SESSION_ID), success));

        sessionMessageService.deleteSessionMessageListBySessionIds(List.of(SESSION_ID));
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
        }).when(sessionStreamRuntime).submit(any(), any(), any(), any(), anyBoolean(), any(), any());

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());

        // 补偿只更新生成中的消息，已有终态和内容不被覆盖
        AiSessionMessageDO assistant = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        assertEquals(status, assistant.getStatus());
        assertEquals("worker 已回填", assistant.getParts().get(0).getText());
        verify(sessionStreamRuntime, never()).open(any(), any());
    }

    @Test
    public void testSendSessionMessageStream_openFailedKeepsGenerating() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        when(sessionStreamRuntime.open(any(), any())).thenThrow(new IllegalStateException("SSE 不可用"));

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());

        // 已投递任务不因 SSE 异常而被标失败
        AiSessionMessageDO assistant = sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1);
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), assistant.getStatus());
        verify(sessionStreamRuntime).submit(eq(assistant.getId()), eq(AGENT_ID), eq(SESSION_ID), eq("你好"), eq(false), isNull(), isNull());
        verify(sessionStreamRuntime).error("会话提交失败，请稍后重试");
    }

    @Test
    public void testSendSessionMessageStream_compensationFailedKeepsOriginalError() {
        mockSession(AiSessionDO.TITLE_DEFAULT);
        mockAgent(false);
        doThrow(exception(SESSION_NOT_EXISTS)).when(sessionStreamRuntime)
                .submit(any(), any(), any(), any(), anyBoolean(), any(), any());
        doThrow(new IllegalStateException("数据库不可用")).when(sessionMessageMapper)
                .updateByIdAndStatus(any(), any(), any());

        sessionMessageService.sendSessionMessageStream(USER_ID, buildSendReqVO());

        // 补偿异常不替换原投递业务异常
        verify(sessionStreamRuntime).error(SESSION_NOT_EXISTS.getMsg());
        verify(sessionStreamRuntime, never()).open(any(), any());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(),
                sessionMessageMapper.selectListBySessionId(SESSION_ID).get(1).getStatus());
    }

    @ParameterizedTest
    @ValueSource(ints = {47, 48, 49, 50, 51, 100})
    public void testCreateRoundMessages_titleLength(int length) {
        AiSessionDO session = new AiSessionDO().setId(SESSION_ID).setTitle(AiSessionDO.TITLE_DEFAULT);
        String title = "问".repeat(length);

        sessionMessageService.createRoundMessages(session, "  " + title + "  ", null);

        verify(sessionService).updateSessionTitle(SESSION_ID, length > 50 ? "问".repeat(47) + "..." : title);
    }

    @Test
    public void testCreateRoundMessages_existingMessagesKeepTitle() {
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        AiSessionDO session = new AiSessionDO().setId(SESSION_ID).setTitle(AiSessionDO.TITLE_DEFAULT);

        sessionMessageService.createRoundMessages(session, "已有消息不覆盖标题", null);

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
        assertEquals(List.of("原提问", "原提问", "编辑后的提问"), List.of(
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
        verify(sessionStreamRuntime, never()).open(any(), any());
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
            when(sessionStreamRuntime.open(any(), any())).thenThrow(new IllegalStateException("SSE 不可用"));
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
        assertEquals(List.of(message1.getId(), message2.getId(), message3.getId()), convertList(
                sessionMessageService.getNormalSessionMessageList(SESSION_ID, 0L, message4.getId()), AiSessionMessageDO::getId));
        // 覆盖边界之后：不含边界本身
        assertEquals(List.of(message3.getId()), convertList(
                sessionMessageService.getNormalSessionMessageList(SESSION_ID, message2.getId(), message4.getId()), AiSessionMessageDO::getId));
        // 最新摘要按编号倒序取一条
        assertEquals(summary2.getId(), sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID).getId());
        // 消息数、长期记忆归档读取、最大编号都不含摘要；会话展示的列表包含摘要
        assertEquals(4L, sessionMessageService.getSessionMessageCountMap(List.of(SESSION_ID)).get(SESSION_ID));
        assertEquals(List.of(message1.getId(), message2.getId(), message3.getId(), message4.getId()), convertList(
                sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(List.of(SESSION_ID),
                        AiSessionMessageStatusEnum.SUCCESS.getStatus(), 0L, null, 10), AiSessionMessageDO::getId));
        assertEquals(message4.getId(), sessionMessageService.getMaxSessionMessageId(List.of(SESSION_ID),
                AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        assertEquals(6, sessionMessageService.getSessionMessageListBySessionId(SESSION_ID).size());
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
    }

    @Test
    public void testGetGeneratingAssistantMessageIdList() {
        insertMessage(SESSION_ID, AiSessionMessageRoleEnum.USER);
        AiSessionMessageDO generating = new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(generating);
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));

        assertEquals(List.of(generating.getId()), sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID));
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

    private AiSessionMessageDO insertMessage(Long sessionId, AiSessionMessageRoleEnum role) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId).setRole(role.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
        sessionMessageMapper.insert(message);
        return message;
    }

    private void mockSession(String title) {
        when(sessionService.validateSessionMy(USER_ID, SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID)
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
