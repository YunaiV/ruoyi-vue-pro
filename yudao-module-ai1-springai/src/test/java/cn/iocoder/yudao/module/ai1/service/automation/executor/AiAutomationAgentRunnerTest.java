package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessageSendReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_NOT_ACCESSIBLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_MESSAGE_GENERATING;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiAutomationAgentRunner} 的单元测试：新建会话并改标题、发送、等待回复结束、超时停止
 *
 * @author 芋道源码
 */
public class AiAutomationAgentRunnerTest extends BaseMockitoUnitTest {

    private static final Long AGENT_ID = 10L;
    private static final Long USER_ID = 1L;
    private static final Long SESSION_ID = 100L;
    private static final Long MESSAGE_ID = 200L;

    @InjectMocks
    private AiAutomationAgentRunner agentRunner;

    @Mock
    private AiSessionService sessionService;
    @Mock
    private AiSessionMessageService sessionMessageService;

    @Test
    public void testRun_success() {
        // mock 方法（新建会话、发送）
        when(sessionService.createSessionMy(eq(USER_ID), any())).thenReturn(SESSION_ID);
        when(sessionMessageService.sendSessionMessage(eq(USER_ID), any())).thenReturn(MESSAGE_ID);
        // mock 方法（助手消息：第一次查询仍在生成，第二次完成）
        when(sessionMessageService.getSessionMessage(eq(MESSAGE_ID))).thenReturn(
                buildMessage(AiSessionMessageStatusEnum.GENERATING.getStatus(), "生成中"),
                buildMessage(AiSessionMessageStatusEnum.SUCCESS.getStatus(), "发现 3 条慢 SQL"));

        // 调用
        AiAutomationAgentRunner.Result result = agentRunner.run(AGENT_ID, USER_ID, "定时任务 · 巡检", "巡检", 60_000L);
        // 断言：执行结果
        assertTrue(result.isSuccess());
        assertEquals(SESSION_ID, result.getSessionId());
        assertEquals("发现 3 条慢 SQL", result.getText());
        assertNull(result.getErrorMessage());
        // 断言：以该用户的身份新建会话并改标题
        ArgumentCaptor<AiSessionCreateMyReqVO> createCaptor = ArgumentCaptor.forClass(AiSessionCreateMyReqVO.class);
        verify(sessionService).createSessionMy(eq(USER_ID), createCaptor.capture());
        assertEquals(AGENT_ID, createCaptor.getValue().getAgentId());
        verify(sessionService).updateSessionTitle(eq(SESSION_ID), eq("定时任务 · 巡检"));
        // 断言：以该用户的身份发送触发输入
        ArgumentCaptor<AiSessionMessageSendReqVO> sendCaptor = ArgumentCaptor.forClass(AiSessionMessageSendReqVO.class);
        verify(sessionMessageService).sendSessionMessage(eq(USER_ID), sendCaptor.capture());
        assertEquals(SESSION_ID, sendCaptor.getValue().getSessionId());
        assertEquals("巡检", sendCaptor.getValue().getContent());
    }

    @Test
    public void testRun_createSessionFailed() {
        // mock 方法（Agent 不可用）
        when(sessionService.createSessionMy(eq(USER_ID), any())).thenThrow(exception(AGENT_NOT_ACCESSIBLE, AGENT_ID));

        // 调用
        AiAutomationAgentRunner.Result result = agentRunner.run(AGENT_ID, USER_ID, "标题", "内容", 60_000L);
        // 断言：不抛出业务异常，记为失败
        assertFalse(result.isSuccess());
        assertNull(result.getSessionId());
        assertEquals("Agent(10)不可用：不存在或无权使用", result.getErrorMessage());
        // 断言：没有发送
        verifyNoInteractions(sessionMessageService);
    }

    @Test
    public void testRun_sendFailed() {
        // mock 方法（新建会话成功，发送失败）
        when(sessionService.createSessionMy(eq(USER_ID), any())).thenReturn(SESSION_ID);
        when(sessionMessageService.sendSessionMessage(eq(USER_ID), any())).thenThrow(exception(SESSION_MESSAGE_GENERATING));

        // 调用
        AiAutomationAgentRunner.Result result = agentRunner.run(AGENT_ID, USER_ID, "标题", "内容", 60_000L);
        // 断言：记为失败，保留已创建的会话
        assertFalse(result.isSuccess());
        assertEquals(SESSION_ID, result.getSessionId());
        assertEquals(SESSION_MESSAGE_GENERATING.getMsg(), result.getErrorMessage());
    }

    @Test
    public void testRun_timeout() {
        // mock 方法（新建会话、发送）
        when(sessionService.createSessionMy(eq(USER_ID), any())).thenReturn(SESSION_ID);
        when(sessionMessageService.sendSessionMessage(eq(USER_ID), any())).thenReturn(MESSAGE_ID);
        // mock 方法（助手消息一直在生成）
        when(sessionMessageService.getSessionMessage(eq(MESSAGE_ID)))
                .thenReturn(buildMessage(AiSessionMessageStatusEnum.GENERATING.getStatus(), "半截"));

        // 调用：超时为 0，首次查询即超时
        AiAutomationAgentRunner.Result result = agentRunner.run(AGENT_ID, USER_ID, "标题", "内容", 0L);
        // 断言：记为失败，保留已生成的文本
        assertFalse(result.isSuccess());
        assertEquals("半截", result.getText());
        assertEquals("Agent 回复超过 0 分钟没有结束，已停止", result.getErrorMessage());
        // 断言：停止生成
        verify(sessionMessageService).stopSessionMessageMy(eq(USER_ID), eq(MESSAGE_ID));
    }

    @Test
    public void testBuildResult_stopped() {
        // 准备参数
        AiSessionMessageDO message = buildMessage(AiSessionMessageStatusEnum.STOPPED.getStatus(), "部分");

        // 调用
        AiAutomationAgentRunner.Result result = AiAutomationAgentRunner.buildResult(SESSION_ID, message);
        // 断言
        assertEquals("Agent 回复已停止", result.getErrorMessage());
    }

    @Test
    public void testBuildResult_failed() {
        // 准备参数
        AiSessionMessageDO message = buildMessage(AiSessionMessageStatusEnum.FAILED.getStatus(), null);

        // 调用
        AiAutomationAgentRunner.Result result = AiAutomationAgentRunner.buildResult(SESSION_ID, message);
        // 断言
        assertEquals("Agent 回复失败，请到会话中查看", result.getErrorMessage());
    }

    @Test
    public void testBuildResult_messageNull() {
        // 调用
        AiAutomationAgentRunner.Result result = AiAutomationAgentRunner.buildResult(SESSION_ID, null);
        // 断言
        assertFalse(result.isSuccess());
    }

    /**
     * 构建本轮的助手消息
     *
     * @param status 消息状态
     * @param text   正文；为空时不设置分块
     * @return 助手消息
     */
    private static AiSessionMessageDO buildMessage(Integer status, String text) {
        return new AiSessionMessageDO().setId(MESSAGE_ID).setSessionId(SESSION_ID).setStatus(status)
                .setParts(text != null ? AiSessionUtils.buildTextParts(text) : null);
    }

}
