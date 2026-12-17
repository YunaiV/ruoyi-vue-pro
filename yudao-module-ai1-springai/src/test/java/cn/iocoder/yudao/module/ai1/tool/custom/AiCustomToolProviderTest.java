package cn.iocoder.yudao.module.ai1.tool.custom;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai1.service.tool.AiToolService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.ToolExecutionException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiCustomToolProvider} 的单元测试：装配条件、工具定义与确认登记、执行与失败
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
public class AiCustomToolProviderTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;

    @InjectMocks
    private AiCustomToolProvider provider;

    @Mock
    private AiToolService toolService;

    @Test
    public void testGetToolCallbacks_notProvided() {
        assertTrue(provider.getToolCallbacks(buildContext(new AiAgentDO().setId(1L).setToolEnabled(false)
                .setToolIds(ImmutableList.of(1L)))).isEmpty());
        assertTrue(provider.getToolCallbacks(buildContext(new AiAgentDO().setId(1L).setToolEnabled(true)
                .setToolIds(ImmutableList.of()))).isEmpty());
        verifyNoInteractions(toolService);
    }

    @Test
    public void testGetToolCallbacks_definitionAndConfirm() {
        AiAgentDO agent = buildAgent();
        AiToolDO weather = buildTool(1L, "weather", false).setInputSchema(null);
        AiToolDO refund = buildTool(2L, "refund", true);
        when(toolService.getUsableToolList(agent, USER_ID)).thenReturn(ImmutableList.of(weather, refund));
        AiToolContext context = buildContext(agent);

        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        assertEquals(2, callbacks.size());
        assertEquals("weather", callbacks.get(0).getToolDefinition().name());
        assertEquals("{\"type\":\"object\",\"properties\":{}}", callbacks.get(0).getToolDefinition().inputSchema());
        assertEquals("工具 · 退款", context.getToolTitles().get("refund"));
        assertTrue(context.getConfirmToolNames().contains("refund"));
        assertFalse(context.getConfirmToolNames().contains("weather"));
    }

    @Test
    public void testCall_success() {
        AiAgentDO agent = buildAgent();
        AiToolDO tool = buildTool(1L, "weather", false);
        when(toolService.getUsableToolList(agent, USER_ID)).thenReturn(ImmutableList.of(tool));
        when(toolService.executeTool(tool, "{\"city\":\"杭州\"}")).thenReturn("晴");
        ToolCallback callback = provider.getToolCallbacks(buildContext(agent)).get(0);

        assertEquals("晴", callback.call("{\"city\":\"杭州\"}"));
    }

    @Test
    public void testCall_serviceException() {
        // 执行失败（ServiceException）：抛出 ToolExecutionException，带工具定义，原因不变
        AiAgentDO agent = buildAgent();
        AiToolDO tool = buildTool(1L, "weather", false);
        when(toolService.getUsableToolList(agent, USER_ID)).thenReturn(ImmutableList.of(tool));
        ServiceException cause = new ServiceException(new ErrorCode(1_040_000_000, "接口返回 500"));
        when(toolService.executeTool(eq(tool), any())).thenThrow(cause);
        ToolCallback callback = provider.getToolCallbacks(buildContext(agent)).get(0);

        ToolExecutionException exception = assertThrows(ToolExecutionException.class, () -> callback.call("{}"));
        assertEquals("weather", exception.getToolDefinition().name());
        assertSame(cause, exception.getCause());
        assertEquals("接口返回 500", exception.getMessage());
    }

    @Test
    public void testCall_toolNoLongerUsable() {
        // 调用时工具已禁用、删除：抛出 ToolExecutionException，不再执行
        AiAgentDO agent = buildAgent();
        AiToolDO tool = buildTool(1L, "weather", false);
        when(toolService.getUsableToolList(agent, USER_ID)).thenReturn(ImmutableList.of(tool), ImmutableList.of());
        ToolCallback callback = provider.getToolCallbacks(buildContext(agent)).get(0);

        ToolExecutionException exception = assertThrows(ToolExecutionException.class, () -> callback.call("{}"));
        assertEquals("weather", exception.getToolDefinition().name());
        assertEquals("工具已删除、禁用或不再对你可见", exception.getMessage());
        verify(toolService, never()).executeTool(any(), any());
    }

    private static AiAgentDO buildAgent() {
        return new AiAgentDO().setId(1L).setToolEnabled(true).setToolIds(ImmutableList.of(1L, 2L));
    }

    private static AiToolDO buildTool(Long id, String code, boolean needConfirm) {
        return new AiToolDO().setId(id).setCode(code).setName("refund".equals(code) ? "退款" : "天气")
                .setDescription(code + " 工具").setNeedConfirm(needConfirm)
                .setInputSchema("{\"type\":\"object\",\"properties\":{\"city\":{\"type\":\"string\"}}}");
    }

    private static AiToolContext buildContext(AiAgentDO agent) {
        return AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).agent(agent).sessionId(10L)
                .messageId(1000L).partUpdater(mock(AiToolContext.PartUpdater.class)).build();
    }

}
