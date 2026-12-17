package cn.iocoder.yudao.module.ai1.util;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAskQuestionUtils} 的单元测试：已回答的判断、旧数据兼容、按原 tool call 回放
 *
 * @author 芋道源码
 */
public class AiAskQuestionUtilsTest {

    @Test
    public void testIsAnswered_legacyJson() {
        // 旧数据带 status 字段：忽略未知字段照常读取，按 answers 判断是否已回答
        AiSessionMessageDO.Ask pending = JsonUtils.parseObject("{\"toolCallId\":\"call_1\",\"toolName\":\"ask_question\","
                + "\"status\":10,\"questions\":[{\"question\":\"选哪个？\"}]}", AiSessionMessageDO.Ask.class);
        assertFalse(AiAskQuestionUtils.isAnswered(pending));
        assertFalse(AiAskQuestionUtils.isReplayable(pending));
        AiSessionMessageDO.Ask answered = JsonUtils.parseObject("{\"toolCallId\":\"call_1\",\"toolName\":\"ask_question\","
                + "\"status\":20,\"questions\":[{\"question\":\"选哪个？\"}],\"answers\":[{\"options\":[\"A\"]}]}",
                AiSessionMessageDO.Ask.class);
        assertTrue(AiAskQuestionUtils.isAnswered(answered));
        assertTrue(AiAskQuestionUtils.isReplayable(answered));
        // 原始调用不完整：不按 tool call 回放
        assertFalse(AiAskQuestionUtils.isReplayable(answered.setToolCallId(" ")));
    }

    @Test
    public void testBuildToolCallMessages() {
        String arguments = "{\"questions\":[{\"question\":\"选哪个？\"},{\"question\":\"什么时候？\"}]}";
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("toolu_01AbC").setToolName("ask_question")
                .setArguments(arguments)
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个？", null, ImmutableList.of(), true),
                        new AiSessionMessageDO.AskQuestion("选哪个？", null, ImmutableList.of(), false)))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A", "B"), null, null),
                        new AiSessionMessageDO.AskAnswer(null, " 下周\"一\"🚀 ", null)));

        List<Message> messages = AiAskQuestionUtils.buildToolCallMessages("我先确认一下", ask);

        // 相邻的一对：原 tool call（编号、名称、入参原样）+ 同一编号的工具结果；
        // 回答是按题目顺序的 JSON 数组：题干相同也逐条保留，转义正确、不丢多字节
        assertEquals(2, messages.size());
        AssistantMessage assistantMessage = assertInstanceOf(AssistantMessage.class, messages.get(0));
        assertEquals("我先确认一下", assistantMessage.getText());
        assertEquals(new AssistantMessage.ToolCall("toolu_01AbC", "function", "ask_question", arguments),
                assistantMessage.getToolCalls().get(0));
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(1));
        assertEquals(1, toolResponseMessage.getResponses().size());
        ToolResponseMessage.ToolResponse response = toolResponseMessage.getResponses().get(0);
        assertEquals("toolu_01AbC", response.id());
        assertEquals("ask_question", response.name());
        assertTrue(response.responseData().startsWith(AiAskQuestionUtils.TOOL_RESPONSE_PREFIX));
        assertEquals("[{\"question\":\"选哪个？\",\"answer\":\"A、B\"},"
                        + "{\"question\":\"选哪个？\",\"answer\":\"下周\\\"一\\\"🚀\"}]",
                response.responseData().substring(AiAskQuestionUtils.TOOL_RESPONSE_PREFIX.length()));
    }

    @Test
    public void testBuildToolCallMessages_allSkipped() {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("toolu_01AbC").setToolName("ask_question")
                .setArguments("{}")
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个？", null, ImmutableList.of(), false),
                        new AiSessionMessageDO.AskQuestion("选哪个？", null, ImmutableList.of(), false)))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(null, null, true),
                        new AiSessionMessageDO.AskAnswer(null, null, true)));
        assertTrue(AiAskQuestionUtils.isAnswered(ask));
        assertTrue(AiAskQuestionUtils.isReplayable(ask));

        List<Message> messages = AiAskQuestionUtils.buildToolCallMessages("", ask);

        // 全部跳过：同一原 tool call 的一条结果，按题序逐题标 skipped，不编造回答
        assertEquals("toolu_01AbC", assertInstanceOf(AssistantMessage.class, messages.get(0)).getToolCalls().get(0).id());
        ToolResponseMessage.ToolResponse response = assertInstanceOf(ToolResponseMessage.class, messages.get(1)).getResponses().get(0);
        assertEquals("toolu_01AbC", response.id());
        assertEquals(AiAskQuestionUtils.TOOL_RESPONSE_PREFIX + "[{\"question\":\"选哪个？\",\"skipped\":true},"
                + "{\"question\":\"选哪个？\",\"skipped\":true}]", response.responseData());
        assertEquals("【向用户提问】\n1. 选哪个？\n   （未回答）\n2. 选哪个？\n   （未回答）", AiAskQuestionUtils.buildText(ask));
    }

    @Test
    public void testBuildToolCallMessages_partialSkipped() {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("toolu_02").setToolName("ask_question")
                .setArguments("{}")
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个？", null, ImmutableList.of(), false),
                        new AiSessionMessageDO.AskQuestion("何时？", null, ImmutableList.of(), false),
                        new AiSessionMessageDO.AskQuestion("选哪个？", null, ImmutableList.of(), false)))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null),
                        new AiSessionMessageDO.AskAnswer(null, null, true),
                        new AiSessionMessageDO.AskAnswer(null, "B", null)));
        assertTrue(AiAskQuestionUtils.isReplayable(ask));

        List<Message> messages = AiAskQuestionUtils.buildToolCallMessages("", ask);

        // 部分跳过：同一原 tool call 的一条结果，按题序保留回答，跳过的题只标 skipped，不编造回答
        assertEquals("toolu_02", assertInstanceOf(AssistantMessage.class, messages.get(0)).getToolCalls().get(0).id());
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(1));
        assertEquals(1, toolResponseMessage.getResponses().size());
        assertEquals("toolu_02", toolResponseMessage.getResponses().get(0).id());
        assertEquals(AiAskQuestionUtils.TOOL_RESPONSE_PREFIX + "[{\"question\":\"选哪个？\",\"answer\":\"A\"},"
                        + "{\"question\":\"何时？\",\"skipped\":true},{\"question\":\"选哪个？\",\"answer\":\"B\"}]",
                toolResponseMessage.getResponses().get(0).responseData());
        assertEquals("【向用户提问】\n1. 选哪个？\n   回答：A\n2. 何时？\n   （未回答）\n3. 选哪个？\n   回答：B",
                AiAskQuestionUtils.buildText(ask));
    }

    @Test
    public void testBuildText() {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion(
                "选哪个？", null, ImmutableList.of(new AiSessionMessageDO.AskOption("A", null), new AiSessionMessageDO.AskOption("B", null)), false)));
        // 没回答：注明
        assertEquals("【向用户提问】\n1. 选哪个？（选项：A / B）\n（用户没有回答）", AiAskQuestionUtils.buildText(ask));
        // 已回答：附上回答
        ask.setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("B"), null, null)));
        assertEquals("【向用户提问】\n1. 选哪个？（选项：A / B）\n   回答：B", AiAskQuestionUtils.buildText(ask));
        assertEquals("", AiAskQuestionUtils.buildText(null));
    }

}
