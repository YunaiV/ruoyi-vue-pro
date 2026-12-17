package cn.iocoder.yudao.module.ai1.tool.todo;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiTodoWriteToolProvider} 的单元测试：工具定义、清单快照、库校验与业务预算
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
public class AiTodoWriteToolProviderTest {

    @InjectMocks
    private AiTodoWriteToolProvider provider;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    @Test
    public void testGetToolCallbacks() {
        aiProperties.getSession().getTool().setTaskEnabled(false);
        assertTrue(provider.getToolCallbacks(AiToolContext.builder().build()).isEmpty());

        aiProperties.getSession().getTool().setTaskEnabled(true);
        AiToolContext context = AiToolContext.builder().build();
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);
        assertEquals(1, callbacks.size());
        assertEquals(AiTodoWriteToolProvider.NAME, callbacks.get(0).getToolDefinition().name());
        assertTrue(callbacks.get(0).getToolDefinition().inputSchema().contains("todos"));
        assertEquals(AiTodoWriteToolProvider.TITLE, context.getToolTitles().get(AiTodoWriteToolProvider.NAME));

        // Agent 关闭了任务：不提供；没有设置（历史数据）时按开启
        assertTrue(provider.getToolCallbacks(AiToolContext.builder()
                .agent(new AiAgentDO().setTaskEnabled(false)).build()).isEmpty());
        assertEquals(1, provider.getToolCallbacks(AiToolContext.builder().agent(new AiAgentDO()).build()).size());
    }

    @Test
    public void testCall_success() {
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);

        String result = callback.call("{\"todos\":[{\"content\":\"查资料\",\"status\":\"completed\",\"activeForm\":\"正在查资料\"},"
                + "{\"content\":\"写报告\",\"status\":\"in_progress\",\"activeForm\":\"正在写报告\"}]}");

        assertEquals(AiTodoWriteToolProvider.SUCCESS_RESULT, result);
        List<AiSessionMessageDO.Todo> todos = context.takeToolCallData().getTodos();
        assertEquals(2, todos.size());
        assertEquals("查资料", todos.get(0).getContent());
        assertEquals("completed", todos.get(0).getStatus());
        assertEquals("正在写报告", todos.get(1).getActiveForm());
        assertEquals("in_progress", todos.get(1).getStatus());
    }

    @Test
    public void testCall_libraryValidation() {
        // 库的校验：同一时间最多一项进行中
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);

        assertThrows(RuntimeException.class, () -> callback.call("{\"todos\":["
                + "{\"content\":\"a\",\"status\":\"in_progress\",\"activeForm\":\"a\"},"
                + "{\"content\":\"b\",\"status\":\"in_progress\",\"activeForm\":\"b\"}]}"));
        assertNull(context.takeToolCallData());
    }

    @Test
    public void testCall_budget() {
        // 业务预算：超过条数上限
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        StringBuilder todos = new StringBuilder("{\"todos\":[");
        for (int i = 0; i <= AiTodoWriteToolProvider.TODO_MAX_COUNT; i++) {
            todos.append(i > 0 ? "," : "").append("{\"content\":\"事项").append(i)
                    .append("\",\"status\":\"pending\",\"activeForm\":\"进行").append(i).append("\"}");
        }
        String input = todos.append("]}").toString();

        assertThrows(RuntimeException.class, () -> callback.call(input));
        assertNull(context.takeToolCallData());
    }

}
