package cn.iocoder.yudao.module.ai1.tool.ask;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAskQuestionToolProvider} 的单元测试：工具定义、单独调用时登记提问、混合调用与预算校验
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
public class AiAskQuestionToolProviderTest {

    private static final String ARGUMENTS = "{\"questions\":[{\"question\":\"选哪个方案？\",\"header\":\"方案\","
            + "\"options\":[{\"label\":\"A（推荐）\",\"description\":\"快\"},{\"label\":\"B\",\"description\":\"稳\"}],"
            + "\"multiSelect\":false}]}";

    @InjectMocks
    private AiAskQuestionToolProvider provider;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    @Test
    public void testGetToolCallbacks() {
        // 关闭时不提供
        aiProperties.getSession().getTool().setAskQuestionEnabled(false);
        assertTrue(provider.getToolCallbacks(AiToolContext.builder().build()).isEmpty());

        // 开启时：改名、中文描述，入参去掉 answers
        aiProperties.getSession().getTool().setAskQuestionEnabled(true);
        AiToolContext context = AiToolContext.builder().build();
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);
        assertEquals(1, callbacks.size());
        assertEquals(AiAskQuestionToolProvider.NAME, callbacks.get(0).getToolDefinition().name());
        assertEquals(AiAskQuestionToolProvider.TITLE, context.getToolTitles().get(AiAskQuestionToolProvider.NAME));
        JsonNode schema = JsonUtils.parseTree(callbacks.get(0).getToolDefinition().inputSchema());
        assertTrue(schema.get("properties").has("questions"));
        assertFalse(schema.get("properties").has("answers"));
        schema.path("required").forEach(item -> assertNotEquals("answers", item.asText()));

        // Agent 关闭了向用户提问：不提供；没有设置（历史数据）时按开启
        assertTrue(provider.getToolCallbacks(AiToolContext.builder()
                .agent(new AiAgentDO().setAskQuestionEnabled(false)).build()).isEmpty());
        assertEquals(1, provider.getToolCallbacks(AiToolContext.builder().agent(new AiAgentDO()).build()).size());
    }

    @Test
    public void testCall_single() {
        // 单独调用：登记原始调用与题目，标记待回答
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        context.getCurrentToolCalls().set(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function",
                AiAskQuestionToolProvider.NAME, ARGUMENTS)));

        assertEquals(AiAskQuestionToolProvider.PENDING_RESULT, callback.call(ARGUMENTS));

        assertTrue(context.isAskPending());
        AiSessionMessageDO.Ask ask = context.takeToolCallData().getAsk();
        assertEquals("call_1", ask.getToolCallId());
        assertEquals(AiAskQuestionToolProvider.NAME, ask.getToolName());
        assertEquals(ARGUMENTS, ask.getArguments());
        assertNull(ask.getAnswers());
        assertEquals(1, ask.getQuestions().size());
        assertEquals("选哪个方案？", ask.getQuestions().get(0).getQuestion());
        assertEquals("A（推荐）", ask.getQuestions().get(0).getOptions().get(0).getLabel());
        assertFalse(ask.getQuestions().get(0).getMultiSelect());
    }

    @Test
    public void testCall_mixed() {
        // 同批还有其他工具：不登记，返回须单独调用
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        context.getCurrentToolCalls().set(ImmutableList.of(
                new AssistantMessage.ToolCall("call_1", "function", AiAskQuestionToolProvider.NAME, ARGUMENTS),
                new AssistantMessage.ToolCall("call_2", "function", "web_search", "{}")));

        assertEquals(AiAskQuestionToolProvider.MIXED_CALL_RESULT, callback.call(ARGUMENTS));
        assertFalse(context.isAskPending());
        assertNull(context.takeToolCallData());
    }

    @Test
    public void testCall_noToolCall() {
        // 拿不到原始调用：无法续接，不登记
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);

        assertEquals(AiAskQuestionToolProvider.NO_TOOL_CALL_RESULT, callback.call(ARGUMENTS));
        assertFalse(context.isAskPending());
    }

    @Test
    public void testCall_invalidOptions() {
        // 只有一个选项：校验不通过，由工具循环把错误返回给模型，不登记
        String arguments = "{\"questions\":[{\"question\":\"选哪个？\",\"header\":\"方案\","
                + "\"options\":[{\"label\":\"A\",\"description\":\"快\"}],\"multiSelect\":false}]}";
        AiToolContext context = AiToolContext.builder().build();
        ToolCallback callback = provider.getToolCallbacks(context).get(0);
        context.getCurrentToolCalls().set(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function",
                AiAskQuestionToolProvider.NAME, arguments)));

        assertThrows(RuntimeException.class, () -> callback.call(arguments));
        assertFalse(context.isAskPending());
        assertNull(context.takeToolCallData());
    }

}
