package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionNoticeStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.client.RedisTimeoutException;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// TODO @AI：单测也融合下；
/**
 * {@link AiSessionSubAgentServiceImpl} 的单元测试：子会话创建、嵌套深度、后台结果通知与根会话自动续轮
 *
 * @author 芋道源码
 */
@Import({AiSessionSubAgentServiceImpl.class, YudaoAiProperties.class})
public class AiSessionSubAgentServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long AGENT_ID = 1L;
    private static final Long CHILD_AGENT_ID = 2L;

    @Resource
    private AiSessionSubAgentServiceImpl subAgentService;

    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;
    @Resource
    private YudaoAiProperties aiProperties;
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

    @BeforeEach
    public void setUp() {
        when(sessionService.lockSession(any())).thenReturn(true);
    }

    // ========== 创建 ==========

    @Test
    public void testCreateSubAgentSession() {
        AiSessionDO parent = insertSession(null, null);
        AiSessionMessageDO parentMessage = insertMessage(parent.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null);
        when(modelService.validateChatModel(10L, 20L)).thenReturn(new AiModelDO().setId(20L).setModel("gpt-4o"));
        AiAgentDO agent = new AiAgentDO().setId(CHILD_AGENT_ID).setProviderId(10L).setModelId(20L).setWebSearchEnabled(true);
        AiToolContext context = AiToolContext.builder().userId(USER_ID).sessionId(parent.getId())
                .messageId(parentMessage.getId()).webSearch(true).build();

        // 后台执行：子会话关联父链，等待通知；提问 + assistant 占位
        AiSessionMessageDO message = subAgentService.createSubAgentSession(context, "call_1", agent,
                " 调研\n竞品 ", "调研 A 与 B", true);
        AiSessionDO child = sessionMapper.selectById(message.getSessionId());
        assertEquals(USER_ID, child.getUserId());
        assertEquals(CHILD_AGENT_ID, child.getAgentId());
        assertEquals("调研竞品", child.getTitle());
        assertTrue(child.getWebSearch());
        assertEquals(parent.getId(), child.getParentSessionId());
        assertEquals(parentMessage.getId(), child.getParentMessageId());
        assertEquals("call_1", child.getParentToolCallId());
        assertEquals(AiSessionNoticeStatusEnum.PENDING.getStatus(), child.getNoticeStatus());
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(child.getId());
        assertEquals(2, messages.size());
        assertEquals("调研 A 与 B", AiSessionUtils.getText(messages.get(0).getParts()));
        assertEquals("gpt-4o", messages.get(0).getModel());
        assertEquals(message.getId(), messages.get(1).getId());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), messages.get(1).getStatus());

        // 同步执行：不等待通知
        AiSessionMessageDO sync = subAgentService.createSubAgentSession(context, "call_2", agent, "调研", "调研", false);
        assertNull(sessionMapper.selectById(sync.getSessionId()).getNoticeStatus());

        // 上层回复已结束：不再创建
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(parentMessage.getId())
                .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus()));
        assertThrows(IllegalStateException.class, () -> subAgentService.createSubAgentSession(context, "call_3",
                agent, "调研", "调研", true));
    }

    @Test
    public void testGetChain() {
        AiSessionDO root = insertSession(null, null);
        AiSessionDO child = insertSession(root.getId(), null);
        AiSessionDO grandchild = insertSession(child.getId(), null);

        assertEquals(new AiSessionSubAgentService.Chain(0, root.getId()), subAgentService.getChain(root));
        assertEquals(new AiSessionSubAgentService.Chain(2, root.getId()), subAgentService.getChain(grandchild));
        // 上层已删除：链路异常，按已达上限处理，不再提供 call_agent
        sessionMapper.deleteById(root.getId());
        assertEquals(aiProperties.getSession().getSubAgent().getMaxDepth(), subAgentService.getChain(grandchild).depth());
    }

    // ========== 通知 ==========

    @Test
    public void testConsumeNotices() {
        AiSessionDO root = insertSession(null, null);
        AiSessionMessageDO reply = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, "正在处理");
        // 已结束的后台子会话
        AiSessionDO finished = insertSession(root.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        AiSessionMessageDO finishedMessage = insertMessage(finished.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.SUCCESS, "结论：A 更快");
        // 仍在生成的后台子会话、已结束的同步子会话：都不通知
        AiSessionDO generating = insertSession(root.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        insertMessage(generating.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        AiSessionDO sync = insertSession(root.getId(), null);
        insertMessage(sync.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "同步结果");
        when(agentService.getAgentList(any())).thenReturn(List.of(new AiAgentDO().setId(CHILD_AGENT_ID).setName("调研")));

        List<AiSessionMessageDO.Notice> notices = subAgentService.consumeNotices(root.getId(), reply.getId());

        assertEquals(1, notices.size());
        AiSessionMessageDO.Notice notice = notices.get(0);
        assertEquals(finished.getId(), notice.getSessionId());
        assertEquals(finishedMessage.getId(), notice.getMessageId());
        assertEquals("call_" + finished.getId(), notice.getToolCallId());
        assertEquals("调研", notice.getAgentName());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), notice.getStatus());
        assertEquals("结论：A 更快", notice.getText());
        // 已通知，并与「已通知」一起落到读取它的回复：原有分块不变，通知分块按子会话消息编号固定
        assertEquals(AiSessionNoticeStatusEnum.NOTIFIED.getStatus(), sessionMapper.selectById(finished.getId()).getNoticeStatus());
        List<AiSessionMessageDO.Part> parts = sessionMessageMapper.selectById(reply.getId()).getParts();
        assertEquals(2, parts.size());
        assertEquals("正在处理", parts.get(0).getText());
        assertEquals("notice-" + finishedMessage.getId(), parts.get(1).getId());
        assertEquals("结论：A 更快", parts.get(1).getNotice().getText());
        // 不再重复读取
        assertTrue(subAgentService.consumeNotices(root.getId(), reply.getId()).isEmpty());
        assertEquals(2, sessionMessageMapper.selectById(reply.getId()).getParts().size());
        assertEquals(AiSessionNoticeStatusEnum.PENDING.getStatus(), sessionMapper.selectById(generating.getId()).getNoticeStatus());
    }

    @Test
    public void testConsumeNotices_replyFinished() {
        // 读取通知的回复已结束：不读取，结果保留到之后的轮次
        AiSessionDO root = insertSession(null, null);
        AiSessionMessageDO reply = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.STOPPED, "已停止");
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());

        assertTrue(subAgentService.consumeNotices(root.getId(), reply.getId()).isEmpty());
        assertEquals(AiSessionNoticeStatusEnum.PENDING.getStatus(),
                sessionMapper.selectById(childMessage.getSessionId()).getNoticeStatus());
        assertEquals(1, sessionMessageMapper.selectById(reply.getId()).getParts().size());
    }

    // ========== 自动续轮 ==========

    @Test
    public void testHandleAssistantMessageFinished_wakeRoot() {
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());

        // 后台子 Agent 结束、根会话空闲：创建续轮占位并投递
        subAgentService.handleAssistantMessageFinished(childMessage.getId());

        AiSessionMessageDO wake = getLastMessage(root.getId());
        assertEquals(AiSessionMessageRoleEnum.ASSISTANT.getRole(), wake.getRole());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), wake.getStatus());
        verify(sessionService).touchSession(root.getId());
        verify(sessionStreamRuntime).submitModelOnly(wake.getId(), AGENT_ID, root.getId());

        // 已有生成中、已开始执行（结果流已存在）的回复：不重复续轮；重复检查（例如接管时）也是幂等的
        when(sessionStreamRuntime.isResultStreamExists(wake.getId())).thenReturn(true);
        subAgentService.handleAssistantMessageFinished(childMessage.getId());
        subAgentService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(1)).submitModelOnly(any(), any(), any());
    }

    @Test
    public void testHandleAssistantMessageFinished_rootFinished() {
        // 根会话的回复结束时，已有结束的后台结果：续轮
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        insertFinishedBackgroundChild(root.getId());

        subAgentService.handleAssistantMessageFinished(getLastMessage(root.getId()).getId());

        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(root.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_failedOrStoppedRoot() {
        // 本轮回复失败、已停止（含不能再回答的提问）：之后结束的后台结果仍然续轮
        AiSessionDO failedRoot = insertIdleRoot(AiSessionMessageStatusEnum.FAILED);
        subAgentService.handleAssistantMessageFinished(insertFinishedBackgroundChild(failedRoot.getId()).getId());
        AiSessionDO stoppedRoot = insertSession(null, null);
        insertMessage(stoppedRoot.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertAskMessage(stoppedRoot.getId(), AiSessionMessageStatusEnum.STOPPED, false);
        subAgentService.handleAssistantMessageFinished(insertFinishedBackgroundChild(stoppedRoot.getId()).getId());

        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(failedRoot.getId()));
        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(stoppedRoot.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_askPending() {
        // 最后一条回复是仍可回答的提问：等待回答，不续轮
        AiSessionDO root = insertSession(null, null);
        insertMessage(root.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        AiSessionMessageDO ask = insertAskMessage(root.getId(), AiSessionMessageStatusEnum.SUCCESS, false);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        subAgentService.handleAssistantMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, never()).submitModelOnly(any(), any(), any());

        // 回答后的续接结束：续轮，结果接在原工具结果之后
        sessionMessageMapper.deleteById(ask.getId());
        AiSessionMessageDO answered = insertAskMessage(root.getId(), AiSessionMessageStatusEnum.SUCCESS, true);
        AiSessionMessageDO continuation = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.SUCCESS, "按回答继续");
        linkContinuation(answered, continuation.getId());
        subAgentService.handleAssistantMessageFinished(continuation.getId());
        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(root.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_maxWakes() {
        int maxWakes = aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes();
        // 回答提问后的续接不计入自动续轮：本轮回复 + (提问、续接) + (max - 1) 次自动续轮，仍可再续轮一次
        AiSessionDO root = insertSession(null, null);
        insertMessage(root.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        AiSessionMessageDO answered = insertAskMessage(root.getId(), AiSessionMessageStatusEnum.SUCCESS, true);
        linkContinuation(answered, insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.SUCCESS, "按回答继续").getId());
        for (int i = 0; i < maxWakes - 1; i++) {
            insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "续轮");
        }
        subAgentService.handleAssistantMessageFinished(insertFinishedBackgroundChild(root.getId()).getId());
        AiSessionMessageDO wake = getLastMessage(root.getId());
        verify(sessionStreamRuntime).submitModelOnly(wake.getId(), AGENT_ID, root.getId());

        // 自动续轮已达上限：不再续轮，结果保留到下一轮
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(wake.getId())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        subAgentService.handleAssistantMessageFinished(insertFinishedBackgroundChild(root.getId()).getId());
        verify(sessionStreamRuntime, times(1)).submitModelOnly(any(), any(), any());
    }

    @Test
    public void testHandleAssistantMessageFinished_notRoot() {
        // A → B → C：C 结束时 B 已结束，B 不重开，A 也不越级续轮
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionDO middle = insertSession(root.getId(), null);
        insertMessage(middle.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "子任务");
        insertMessage(middle.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "已后台启动 C");
        subAgentService.handleAssistantMessageFinished(insertFinishedBackgroundChild(middle.getId()).getId());

        verify(sessionStreamRuntime, never()).submitModelOnly(any(), any(), any());
        assertEquals(2, sessionMessageMapper.selectListBySessionId(middle.getId()).size());
    }

    @Test
    public void testWakeAfterMessageFinished_resubmitFailedKeepsGenerating() {
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        // 第一次投递成功：任务已入队，worker 还没创建结果流
        subAgentService.wakeAfterMessageFinished(childMessage.getId());
        AiSessionMessageDO wake = getLastMessage(root.getId());
        int count = sessionMessageMapper.selectListBySessionId(root.getId()).size();

        // 确认前的检查按同一编号补投，补投超时（结果不确定）：原样抛出，任务记录保留；占位不终态化
        doThrow(new RedisTimeoutException("XADD 超时")).when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        assertThrows(RedisTimeoutException.class, () -> subAgentService.wakeAfterMessageFinished(childMessage.getId()));
        // 兄弟子 Agent 结束时的检查同样失败：只记录日志
        subAgentService.handleAssistantMessageFinished(childMessage.getId());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), sessionMessageMapper.selectById(wake.getId()).getStatus());
        assertEquals(count, sessionMessageMapper.selectListBySessionId(root.getId()).size());

        // 接管时恢复：仍按同一编号补投，不创建新占位
        doNothing().when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        subAgentService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(4)).submitModelOnly(wake.getId(), AGENT_ID, root.getId());
        verify(sessionStreamRuntime, times(4)).submitModelOnly(any(), any(), any());
        assertEquals(count, sessionMessageMapper.selectListBySessionId(root.getId()).size());

        // 原先入队的 worker 照常生成：读取通知、回填终态都成功
        assertEquals(1, subAgentService.consumeNotices(root.getId(), wake.getId()).size());
        assertEquals(1, sessionMessageMapper.updateByIdAndStatus(wake.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus(),
                new AiSessionMessageDO().setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())));
    }

    @Test
    public void testHandleAssistantMessageFinished_placeholderCommittedBeforeSubmit() {
        // 子 Agent 在事务内回填终态，提交回调中续轮：投递时同库的新连接已能读到占位
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionDO child = insertSession(root.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        AiSessionMessageDO childMessage = insertMessage(child.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, "结论");
        List<AiSessionMessageDO> visible = new ArrayList<>();
        doAnswer(invocation -> {
            visible.add(newTransactionTemplate().execute(status -> sessionMessageMapper.selectById(invocation.getArgument(0))));
            return null;
        }).when(sessionStreamRuntime).submitModelOnly(any(), any(), any());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            sessionMessageMapper.updateById(new AiSessionMessageDO().setId(childMessage.getId())
                    .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
            subAgentService.handleAssistantMessageFinished(childMessage.getId());
        });

        assertEquals(1, visible.size());
        assertNotNull(visible.get(0));
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), visible.get(0).getStatus());
        assertEquals(root.getId(), visible.get(0).getSessionId());
    }

    @Test
    public void testHandleAssistantMessageFinished_submitFailedAfterCommit() {
        // 提交回调中投递失败：占位已在独立事务提交，保持生成中，不标记失败
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        doThrow(new RedisTimeoutException("XADD 超时")).when(sessionStreamRuntime).submitModelOnly(any(), any(), any());

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                subAgentService.handleAssistantMessageFinished(childMessage.getId()));

        AiSessionMessageDO wake = newTransactionTemplate().execute(status -> getLastMessage(root.getId()));
        assertNotNull(wake);
        assertEquals(AiSessionMessageRoleEnum.ASSISTANT.getRole(), wake.getRole());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), wake.getStatus());
        // 确认任务前的检查：按同一编号补投
        doNothing().when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        subAgentService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(2)).submitModelOnly(wake.getId(), AGENT_ID, root.getId());
    }

    @Test
    public void testWakeAfterMessageFinished_resubmitUnsubmittedRound() {
        int maxWakes = aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes();
        // 本轮回复 + (max - 1) 次已结束的自动续轮 + 第 max 次：占位已提交、投递前进程退出，结果流不存在
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        for (int i = 0; i < maxWakes - 1; i++) {
            insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "续轮");
        }
        AiSessionMessageDO unsubmitted = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        int count = sessionMessageMapper.selectListBySessionId(root.getId()).size();

        // 接管原任务、确认前的检查：按同一编号重新投递；已批准的续轮不受上限影响，也不再创建新占位
        subAgentService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime).submitModelOnly(unsubmitted.getId(), AGENT_ID, root.getId());
        assertEquals(count, sessionMessageMapper.selectListBySessionId(root.getId()).size());
        verify(sessionService, never()).touchSession(any());

        // 已开始执行（结果流已存在）：不再投递
        when(sessionStreamRuntime.isResultStreamExists(unsubmitted.getId())).thenReturn(true);
        subAgentService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(1)).submitModelOnly(any(), any(), any());
    }

    @Test
    public void testWakeAfterMessageFinished_notResubmitReplyOrContinuation() {
        // 用户发送的本轮回复仍在生成中（结果流不存在）：不是自动续轮，不重新投递，由它在工具调用之间读取
        AiSessionDO replying = insertSession(null, null);
        insertMessage(replying.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertMessage(replying.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        subAgentService.wakeAfterMessageFinished(insertFinishedBackgroundChild(replying.getId()).getId());

        // 回答提问后的续接仍在生成中：由回答的恢复投递，续轮不重新投递
        AiSessionDO continuing = insertSession(null, null);
        insertMessage(continuing.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        AiSessionMessageDO answered = insertAskMessage(continuing.getId(), AiSessionMessageStatusEnum.SUCCESS, true);
        linkContinuation(answered, insertMessage(continuing.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null).getId());
        subAgentService.wakeAfterMessageFinished(insertFinishedBackgroundChild(continuing.getId()).getId());

        verify(sessionStreamRuntime, never()).submitModelOnly(any(), any(), any());
        assertEquals(2, sessionMessageMapper.selectListBySessionId(replying.getId()).size());
        assertEquals(3, sessionMessageMapper.selectListBySessionId(continuing.getId()).size());
    }

    // ========== 工具方法 ==========

    private AiSessionDO insertIdleRoot(AiSessionMessageStatusEnum lastStatus) {
        AiSessionDO root = insertSession(null, null);
        insertMessage(root.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT, lastStatus, "已在后台调研");
        return root;
    }

    private AiSessionMessageDO insertFinishedBackgroundChild(Long parentSessionId) {
        AiSessionDO child = insertSession(parentSessionId, AiSessionNoticeStatusEnum.PENDING.getStatus());
        return insertMessage(child.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "结论");
    }

    private AiSessionMessageDO insertAskMessage(Long sessionId, AiSessionMessageStatusEnum status, boolean answered) {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question")
                .setArguments("{}").setQuestions(new ArrayList<>(List.of(new AiSessionMessageDO.AskQuestion("选哪个？", "方案",
                        List.of(new AiSessionMessageDO.AskOption("A", "快")), false))));
        if (answered) {
            AiSessionMessageDO.AskAnswer answer = new AiSessionMessageDO.AskAnswer();
            answer.setOptions(List.of("A"));
            ask.setAnswers(List.of(answer));
        }
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status.getStatus())
                .setParts(new ArrayList<>(List.of(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask)))));
        sessionMessageMapper.insert(message);
        return message;
    }

    private void linkContinuation(AiSessionMessageDO askMessage, Long continuationMessageId) {
        AiAskQuestionUtils.getAsk(askMessage.getParts()).setContinuationMessageId(continuationMessageId);
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(askMessage.getId()).setParts(askMessage.getParts()));
    }

    private TransactionTemplate newTransactionTemplate() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private AiSessionDO insertSession(Long parentSessionId, Integer noticeStatus) {
        AiSessionDO session = new AiSessionDO().setUserId(USER_ID).setTitle("会话").setPinned(false).setWebSearch(false)
                .setAgentId(parentSessionId == null ? AGENT_ID : CHILD_AGENT_ID)
                .setParentSessionId(parentSessionId).setNoticeStatus(noticeStatus);
        sessionMapper.insert(session);
        if (parentSessionId != null) {
            sessionMapper.updateById(new AiSessionDO().setId(session.getId()).setParentMessageId(1L)
                    .setParentToolCallId("call_" + session.getId()));
        }
        return session;
    }

    private AiSessionMessageDO insertMessage(Long sessionId, AiSessionMessageRoleEnum role,
                                             AiSessionMessageStatusEnum status, String text) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId).setRole(role.getRole())
                .setStatus(status.getStatus()).setParts(text != null ? AiSessionUtils.buildTextParts(text) : new ArrayList<>());
        sessionMessageMapper.insert(message);
        return message;
    }

    private AiSessionMessageDO getLastMessage(Long sessionId) {
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(sessionId);
        return messages.get(messages.size() - 1);
    }

}
