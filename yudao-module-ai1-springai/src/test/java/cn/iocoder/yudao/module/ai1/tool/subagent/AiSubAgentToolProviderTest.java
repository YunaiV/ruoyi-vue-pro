package cn.iocoder.yudao.module.ai1.tool.subagent;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.client.RedisTimeoutException;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.ToolExecutionException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSubAgentToolProvider} 的单元测试：提供条件、候选与入参定义、同步与后台调用
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
public class AiSubAgentToolProviderTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long PARENT_MESSAGE_ID = 1000L;

    @InjectMocks
    private AiSubAgentToolProvider provider;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();
    @Mock
    private AiAgentService agentService;
    @Mock
    private AiSessionService sessionService;
    @Mock
    private AiSessionStreamRuntime sessionStreamRuntime;

    @Test
    public void testGetToolCallbacks_notProvided() {
        // 未开启、未选择：不提供
        assertTrue(provider.getToolCallbacks(buildContext(new AiAgentDO().setId(1L).setSubAgentEnabled(false)
                .setSubAgentIds(ImmutableList.of(2L)), 0)).isEmpty());
        assertTrue(provider.getToolCallbacks(buildContext(new AiAgentDO().setId(1L).setSubAgentEnabled(true)
                .setSubAgentIds(ImmutableList.of()), 0)).isEmpty());
        // 已达最大嵌套深度：不提供
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        assertTrue(provider.getToolCallbacks(buildContext(buildParentAgent(2L), maxDepth)).isEmpty());
        verifyNoInteractions(agentService);
    }

    @Test
    public void testGetToolCallbacks_selfDepthLimited() {
        // 委派自己：未达最大深度时提供，候选是自己
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        AiAgentDO self = buildParentAgent(1L);
        when(agentService.getAgentMap(self.getSubAgentIds())).thenReturn(ImmutableMap.of(1L, buildAgent(1L, "自己")));
        when(agentService.isAgentVisible(any(), eq(USER_ID))).thenReturn(true);
        List<ToolCallback> callbacks = provider.getToolCallbacks(buildContext(self, maxDepth - 1));
        assertEquals(1, callbacks.size());
        assertTrue(callbacks.get(0).getToolDefinition().description().contains("- 自己"));

        // 已达最大深度：不再提供，自己委派自己的链路到此为止
        assertTrue(provider.getToolCallbacks(buildContext(self, maxDepth)).isEmpty());
    }

    @Test
    public void testGetToolCallbacks_candidates() {
        // 候选：按配置顺序，可以是自己；排除停用、对会话用户不可见的；同名追加编号
        AiAgentDO parent = buildParentAgent(1L, 5L, 2L, 3L, 4L, 6L);
        AiAgentDO writer = buildAgent(5L, "写作");
        AiAgentDO researcher = buildAgent(2L, "调研");
        AiAgentDO disabled = buildAgent(3L, "停用").setStatus(CommonStatusEnum.DISABLE.getStatus());
        AiAgentDO invisible = buildAgent(4L, "私有");
        AiAgentDO sameName = buildAgent(6L, "调研");
        when(agentService.getAgentMap(parent.getSubAgentIds())).thenReturn(ImmutableMap.of(1L, buildAgent(1L, "自己"),
                5L, writer, 2L, researcher, 3L, disabled, 4L, invisible, 6L, sameName));
        when(agentService.isAgentVisible(any(), eq(USER_ID))).thenAnswer(invocation ->
                !invisible.getId().equals(((AiAgentDO) invocation.getArgument(0)).getId()));

        AiToolContext context = buildContext(parent, 1);
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        assertEquals(1, callbacks.size());
        assertEquals(AiSubAgentToolProvider.NAME, callbacks.get(0).getToolDefinition().name());
        assertEquals(AiSubAgentToolProvider.TITLE, context.getToolTitles().get(AiSubAgentToolProvider.NAME));
        JsonNode schema = JsonUtils.parseTree(callbacks.get(0).getToolDefinition().inputSchema());
        List<String> keys = new ArrayList<>();
        schema.at("/properties/subagent_type/enum").forEach(item -> keys.add(item.asText()));
        assertEquals(ImmutableList.of("自己", "写作", "调研#2", "调研#6"), keys);
        assertFalse(schema.get("additionalProperties").asBoolean());
        assertTrue(callbacks.get(0).getToolDefinition().description().contains("- 调研#2"));
    }

    @Test
    public void testCall_sync() {
        AiToolContext context = mockCandidate();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        String arguments = buildArguments(false);
        context.getCurrentToolCalls().set(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function",
                AiSubAgentToolProvider.NAME, arguments)));
        context.getCurrentPartId().set("p1");
        AiSessionMessageDO child = mockCreate(context, "call_1", false);
        aiProperties.getSession().getSubAgent().setResultMaxLength(5);
        when(sessionStreamRuntime.runSubAgent(same(context), eq(child.getId()), eq(2L), eq(child.getSessionId()), eq("调研 A 与 B")))
                .thenReturn(new AiSessionMessageDO().setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                        .setParts(AiSessionUtils.buildTextParts("一二三四五六七")));

        // 同步：子 Agent 的最终回复就是工具结果，超出上限截断
        String result = callback.call(arguments);
        assertTrue(result.startsWith("一二三四五"));
        assertFalse(result.contains("六七"));
        // 子会话写到本次 tool 分块
        verify(context.getPartUpdater()).updateSubAgent(eq("p1"), argThat(subAgent -> child.getSessionId().equals(subAgent.getSessionId())
                && child.getId().equals(subAgent.getMessageId()) && !subAgent.getBackground()));
        assertTrue(context.getClaimedToolCallIds().contains("call_1"));
    }

    @Test
    public void testCall_syncStoppedOrFailed() {
        AiToolContext context = mockCandidate();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        AiSessionMessageDO child = mockCreate(context, null, false);
        // 已停止：按停止收尾
        when(sessionStreamRuntime.runSubAgent(any(), any(), any(), any(), any()))
                .thenReturn(new AiSessionMessageDO().setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus()));
        assertThrows(CancellationException.class, () -> callback.call(buildArguments(false)));
        // 失败：已生成的部分随错误返回
        when(sessionStreamRuntime.runSubAgent(any(), any(), any(), any(), any()))
                .thenReturn(new AiSessionMessageDO().setId(child.getId()).setStatus(AiSessionMessageStatusEnum.FAILED.getStatus())
                        .setParts(AiSessionUtils.buildTextParts("半截结论")));
        ToolExecutionException exception = assertThrows(ToolExecutionException.class, () -> callback.call(buildArguments(false)));
        assertTrue(exception.getMessage().contains("半截结论"));
    }

    @Test
    public void testCall_background() {
        AiToolContext context = mockCandidate();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        AiSessionMessageDO child = mockCreate(context, null, true);

        // 后台：投递任务，立即返回启动回执
        String result = callback.call(buildArguments(true));
        assertTrue(result.contains("已在后台启动子 Agent「调研」"));
        verify(sessionStreamRuntime).submit(child.getId(), 2L, child.getSessionId(), "调研 A 与 B", null);
        verify(sessionStreamRuntime, never()).runSubAgent(any(), any(), any(), any(), any());

        // 投递失败、确认尚未被接管：占位标记为失败，错误返回给模型
        doThrow(new RedisTimeoutException("XADD 超时")).when(sessionStreamRuntime).submit(any(), any(), any(), any(), any());
        when(sessionStreamRuntime.failUnclaimedMessage(child.getId())).thenReturn(true);
        assertThrows(ToolExecutionException.class, () -> callback.call(buildArguments(true)));

        // 投递超时、实际已入队并被 worker 接管（或已有终态）：保留同一占位，照常返回启动回执
        when(sessionStreamRuntime.failUnclaimedMessage(child.getId())).thenReturn(false);
        assertTrue(callback.call(buildArguments(true)).contains("已在后台启动子 Agent「调研」"));

        // 补偿本身失败：无法确认是否已入队，不给启动回执；返回明确的状态与子会话编号，提示不要重复委派
        when(sessionStreamRuntime.failUnclaimedMessage(child.getId())).thenThrow(new RedisTimeoutException("Redis 不可用"));
        ToolExecutionException unknown = assertThrows(ToolExecutionException.class, () -> callback.call(buildArguments(true)));
        assertTrue(unknown.getMessage().contains("启动状态暂无法确认"));
        assertTrue(unknown.getMessage().contains("子会话 " + child.getSessionId()));
        assertTrue(unknown.getMessage().contains("不要重复委派"));
        assertFalse(unknown.getMessage().contains("已在后台启动"));
        verify(sessionStreamRuntime, times(3)).failUnclaimedMessage(child.getId());
    }

    @Test
    public void testCall_invalidInput() {
        AiToolContext context = mockCandidate();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);

        // 缺少 prompt、子 Agent 不在候选：返回错误，不创建子会话
        assertThrows(ToolExecutionException.class, () -> callback.call("{\"description\":\"调研\",\"subagent_type\":\"调研\"}"));
        assertThrows(ToolExecutionException.class, () -> callback.call(
                "{\"description\":\"调研\",\"prompt\":\"做点事\",\"subagent_type\":\"不存在\"}"));
        // 调用时已不可用：返回错误，不创建子会话
        when(agentService.validateAgentUsable(2L, USER_ID)).thenThrow(new IllegalStateException("已停用"));
        assertThrows(ToolExecutionException.class, () -> callback.call(buildArguments(false)));
        verifyNoInteractions(sessionService);
    }

    // ========== 工具方法 ==========

    private AiToolContext mockCandidate() {
        AiAgentDO parent = buildParentAgent(2L);
        when(agentService.getAgentMap(parent.getSubAgentIds())).thenReturn(ImmutableMap.of(2L, buildAgent(2L, "调研")));
        when(agentService.isAgentVisible(any(), eq(USER_ID))).thenReturn(true);
        return buildContext(parent, 0);
    }

    private AiSessionMessageDO mockCreate(AiToolContext context, String toolCallId, boolean background) {
        AiAgentDO agent = buildAgent(2L, "调研");
        lenient().when(agentService.validateAgentUsable(2L, USER_ID)).thenReturn(agent);
        AiSessionMessageDO child = new AiSessionMessageDO().setId(2000L).setSessionId(20L);
        lenient().when(sessionService.createSubAgentSession(same(context), toolCallId != null ? eq(toolCallId) : any(),
                same(agent), eq("调研"), eq("调研 A 与 B"), eq(background))).thenReturn(child);
        return child;
    }

    private static String buildArguments(boolean background) {
        return "{\"description\":\"调研\",\"prompt\":\"调研 A 与 B\",\"subagent_type\":\"调研\",\"run_in_background\":"
                + background + "}";
    }

    private static AiToolContext buildContext(AiAgentDO agent, int depth) {
        return AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).agent(agent).sessionId(10L)
                .messageId(PARENT_MESSAGE_ID).depth(depth).rootSessionId(10L)
                .partUpdater(mock(AiToolContext.PartUpdater.class)).build();
    }

    private static AiAgentDO buildParentAgent(Long... subAgentIds) {
        return new AiAgentDO().setId(1L).setName("主 Agent").setSubAgentEnabled(true).setSubAgentIds(ImmutableList.copyOf(subAgentIds));
    }

    private static AiAgentDO buildAgent(Long id, String name) {
        return new AiAgentDO().setId(id).setName(name).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
