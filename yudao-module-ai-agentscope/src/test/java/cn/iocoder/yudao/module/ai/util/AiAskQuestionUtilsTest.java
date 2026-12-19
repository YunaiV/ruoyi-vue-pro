package cn.iocoder.yudao.module.ai.util;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import com.google.common.collect.ImmutableList;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAskQuestionUtils} 的单元测试：OpenAI Responses 路由下，提问保存之前已执行完的工具批次，续接时按原顺序回放
 *
 * @author 芋道源码
 */
public class AiAskQuestionUtilsTest {

    @Test
    public void testBuildResponsesItems() {
        // 准备参数：正文 + order_query → 结果 → 读到通知 → 下一批 logistics → 结果
        List<Msg> messages = ImmutableList.of(assistant("先查订单", call("call_1", "order_query", "{\"id\":1}")),
                toolResult("call_1", "order_query", "已发货"),
                assistant(null, call("call_2", "logistics", "{}")), toolResult("call_2", "logistics", "运输中"));

        // 调用
        List<AiSessionMessageDO.ResponsesItem> batch = AiAskQuestionUtils.buildResponsesBatchItems(messages,
                Collections.singletonList(2));
        List<AiSessionMessageDO.ResponsesItem> items = AiAskQuestionUtils.buildResponsesItems(batch,
                call("call_ask", "ask_question", "{\"q\":1}"));
        // 断言：按原顺序保存，通知记在读取时的位置；工具结果是模型实际收到的内容；最后是发起提问的原始调用
        assertEquals(ImmutableList.of("text", "tool_call", "tool_result", "notice", "tool_call", "tool_result", "tool_call"),
                describe(items));
        assertEquals("先查订单", items.get(0).getText());
        assertEquals("call_1", items.get(1).getToolCallId());
        assertEquals("{\"id\":1}", items.get(1).getArguments());
        assertEquals("已发货", items.get(2).getResult());
        assertEquals("call_ask", items.get(6).getToolCallId());
        assertEquals("{\"q\":1}", items.get(6).getArguments());
        // 断言：之前没有执行完的工具批次时不保存，按原始调用回放已经足够
        assertNull(AiAskQuestionUtils.buildResponsesItems(null, call("call_ask", "ask_question", "{}")));
        assertNull(AiAskQuestionUtils.buildResponsesItems(AiAskQuestionUtils.buildResponsesBatchItems(
                ImmutableList.of(assistant("只有正文", null)), Collections.<Integer>emptyList()),
                call("call_ask", "ask_question", "{}")));
    }

    @Test
    public void testBuildResponsesToolCallMessages() {
        // 准备参数：正文A → order_query → 结果 → 通知 → 正文B → 提问；之前生成时还读到一条通知（在第一次模型请求之前）
        AiSessionMessageDO.Ask ask = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                AiAskQuestionUtils.buildResponsesBatchItems(ImmutableList.of(
                        assistant("正文A", call("call_1", "order_query", "{\"id\":1}")),
                        toolResult("call_1", "order_query", "已发货")), Collections.singletonList(2)),
                call("call_ask", "ask_question", "{}")));
        List<AiSessionMessageDO.Part> parts = ImmutableList.of(textPart("正文A"), toolPart(null), noticePart(),
                textPart("正文B"), toolPart(ask));
        Msg notice = AiChatUtils.buildUserMsg("通知");

        // 调用
        assertTrue(AiAskQuestionUtils.isResponsesReplayable(parts, ask));
        assertEquals(1, AiAskQuestionUtils.getResponsesNoticeCount(ask));
        List<Msg> messages = AiAskQuestionUtils.buildResponsesToolCallMessages(parts, ask, ImmutableList.of(notice));
        // 断言：第一批（正文 + 原 call_id 的调用）、结果、通知、发起提问的正文 + 调用、回答，正文不重复
        assertEquals(5, messages.size());
        assertEquals(MsgRole.ASSISTANT, messages.get(0).getRole());
        assertEquals("正文A", AiChatUtils.getText(messages.get(0)));
        ToolUseBlock firstCall = messages.get(0).getFirstContentBlock(ToolUseBlock.class);
        assertEquals("call_1", firstCall.getId());
        assertEquals("{\"id\":1}", firstCall.getContent());
        assertEquals(1, firstCall.getInput().get("id"));
        ToolResultBlock firstResult = messages.get(1).getFirstContentBlock(ToolResultBlock.class);
        assertEquals("call_1", firstResult.getId());
        assertEquals("已发货", ((TextBlock) firstResult.getOutput().get(0)).getText());
        assertSame(notice, messages.get(2));
        assertEquals("正文B", AiChatUtils.getText(messages.get(3)));
        assertEquals("call_ask", messages.get(3).getFirstContentBlock(ToolUseBlock.class).getId());
        ToolResultBlock answer = messages.get(4).getFirstContentBlock(ToolResultBlock.class);
        assertEquals("call_ask", answer.getId());
        assertTrue(((TextBlock) answer.getOutput().get(0)).getText().startsWith(AiAskQuestionUtils.TOOL_RESPONSE_PREFIX));
        // 断言：估算之前批次的入参与结果，不计提问自身的入参（已按原始调用另计）
        assertEquals("{\"id\":1}".length() + "已发货".length(), AiAskQuestionUtils.getResponsesReplayChars(ask));
    }

    @Test
    public void testBuildResponsesToolCallMessages_textPartsNotAligned() {
        // 准备参数：同一次响应的正文被思考隔开（分块为两段，输出项为一段「段1段2」）
        AiSessionMessageDO.Ask split = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                AiAskQuestionUtils.buildResponsesBatchItems(ImmutableList.of(
                        assistant(ImmutableList.<ContentBlock>of(TextBlock.builder().text("段1").build(),
                                TextBlock.builder().text("段2").build(), call("call_1", "order_query", "{}"))),
                        toolResult("call_1", "order_query", "已发货")), Collections.<Integer>emptyList()),
                call("call_ask", "ask_question", "{}")));
        List<AiSessionMessageDO.Part> splitParts = ImmutableList.of(textPart("段1"), reasoningPart("想一想"), textPart("段2"),
                toolPart(null), textPart("提问前"), toolPart(split));

        // 调用，并断言：按字符对齐可回放；之前的批次取输出项的正文，发起提问的正文不重复
        assertTrue(AiAskQuestionUtils.isResponsesReplayable(splitParts, split));
        List<Msg> splitMessages = AiAskQuestionUtils.buildResponsesToolCallMessages(splitParts, split, null);
        assertEquals(4, splitMessages.size());
        assertEquals("段1段2", AiChatUtils.getText(splitMessages.get(0)));
        assertEquals("提问前", AiChatUtils.getText(splitMessages.get(2)));

        // 准备参数：被拒绝执行的未登记工具不写分块，前后两批与发起提问的正文合为一个分块
        AiSessionMessageDO.Ask merged = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                AiAskQuestionUtils.buildResponsesBatchItems(ImmutableList.of(
                        assistant("正文A", call("call_x", "load_skill_through_path", "{}")),
                        toolResult("call_x", "load_skill_through_path", "不允许"),
                        assistant("正文B", call("call_y", "load_skill_through_path", "{}")),
                        toolResult("call_y", "load_skill_through_path", "不允许")), Collections.<Integer>emptyList()),
                call("call_ask", "ask_question", "{}")));
        List<AiSessionMessageDO.Part> mergedParts = ImmutableList.of(textPart("正文A正文B正文C"), toolPart(merged));

        // 调用，并断言：两批按原顺序回放，发起提问的正文取分块的剩余部分
        assertTrue(AiAskQuestionUtils.isResponsesReplayable(mergedParts, merged));
        List<Msg> mergedMessages = AiAskQuestionUtils.buildResponsesToolCallMessages(mergedParts, merged, null);
        assertEquals(6, mergedMessages.size());
        assertEquals("正文A", AiChatUtils.getText(mergedMessages.get(0)));
        assertEquals("call_x", mergedMessages.get(1).getFirstContentBlock(ToolResultBlock.class).getId());
        assertEquals("正文B", AiChatUtils.getText(mergedMessages.get(2)));
        assertEquals("call_y", mergedMessages.get(3).getFirstContentBlock(ToolResultBlock.class).getId());
        assertEquals("正文C", AiChatUtils.getText(mergedMessages.get(4)));
        assertEquals("call_ask", mergedMessages.get(4).getFirstContentBlock(ToolUseBlock.class).getId());
    }

    @Test
    public void testIsResponsesReplayable_false() {
        // 准备参数：没有输出项；发起提问的调用编号不一致；之前的调用没有结果；通知不在工具结果之后
        AiSessionMessageDO.ResponsesItem result = new AiSessionMessageDO.ResponsesItem()
                .setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_RESULT).setToolCallId("call_1").setResult("已发货");
        AiSessionMessageDO.Ask noItems = buildAnsweredAsk();
        AiSessionMessageDO.Ask otherCall = buildAnsweredAsk().setResponsesItems(ImmutableList.of(
                toolCallItem("call_1"), result, toolCallItem("call_other")));
        AiSessionMessageDO.Ask missingResult = buildAnsweredAsk().setResponsesItems(ImmutableList.of(
                toolCallItem("call_1"), toolCallItem("call_2"), result, toolCallItem("call_ask")));
        AiSessionMessageDO.Ask earlyNotice = buildAnsweredAsk().setResponsesItems(ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_NOTICE),
                toolCallItem("call_1"), result, toolCallItem("call_ask")));
        // 断言：都不按输出项回放
        for (AiSessionMessageDO.Ask ask : ImmutableList.of(noItems, otherCall, missingResult, earlyNotice)) {
            assertFalse(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(toolPart(ask)), ask));
        }
        // 断言：输出项的正文与消息的正文分块对不上时不按输出项回放，避免丢正文
        AiSessionMessageDO.Ask matched = buildAnsweredAsk().setResponsesItems(ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TEXT).setText("先查订单"),
                toolCallItem("call_1"), result, toolCallItem("call_ask")));
        assertTrue(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(textPart("先查订单"), toolPart(matched)), matched));
        assertFalse(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(textPart("另一段"), toolPart(matched)), matched));
        // 断言：没有回答时不回放
        AiSessionMessageDO.Ask unanswered = matched.setAnswers(null);
        assertFalse(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(textPart("先查订单"), toolPart(unanswered)), unanswered));
    }

    @Test
    public void testRemoveResponsesItems() {
        // 准备参数：带输出项的提问分块
        AiSessionMessageDO.Ask ask = buildAnsweredAsk().setResponsesItems(ImmutableList.of(toolCallItem("call_1"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_RESULT)
                        .setToolCallId("call_1").setResult("内部订单号 SO-9527"), toolCallItem("call_ask")));
        AiSessionMessageDO.Part part = toolPart(ask).setId("p1");

        // 调用
        List<AiSessionMessageDO.Part> parts = AiAskQuestionUtils.removeResponsesItems(ImmutableList.of(part));
        // 断言：下发的分块去掉输出项，原分块不修改；提问对象的日志也不带输出项
        assertNull(parts.get(0).getToolCall().getAsk().getResponsesItems());
        assertFalse(JsonUtils.toJsonString(parts).contains("SO-9527"));
        assertNotNull(ask.getResponsesItems());
        assertFalse(ask.toString().contains("SO-9527"));
    }

    // ========== 工具方法 ==========

    private static Msg assistant(String text, ToolUseBlock toolCall) {
        List<ContentBlock> blocks = new ArrayList<>();
        if (text != null) {
            blocks.add(TextBlock.builder().text(text).build());
        }
        if (toolCall != null) {
            blocks.add(toolCall);
        }
        return assistant(blocks);
    }

    private static Msg assistant(List<ContentBlock> blocks) {
        return Msg.builder().role(MsgRole.ASSISTANT).name("assistant").content(blocks).build();
    }

    private static ToolUseBlock call(String id, String name, String arguments) {
        return ToolUseBlock.builder().id(id).name(name).input(AiAskQuestionUtils.parseArguments(arguments))
                .content(arguments).build();
    }

    private static Msg toolResult(String id, String name, String result) {
        return Msg.builder().role(MsgRole.TOOL).name(name)
                .content(ToolResultBlock.of(id, name, TextBlock.builder().text(result).build())).build();
    }

    private static AiSessionMessageDO.ResponsesItem toolCallItem(String toolCallId) {
        return new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                .setToolCallId(toolCallId).setToolName(toolCallId.equals("call_ask") ? "ask_question" : "order_query")
                .setArguments("{}");
    }

    private static AiSessionMessageDO.Part textPart(String text) {
        return new AiSessionMessageDO.Part().setType("text").setText(text);
    }

    private static AiSessionMessageDO.Part reasoningPart(String text) {
        return new AiSessionMessageDO.Part().setType("reasoning").setText(text);
    }

    private static AiSessionMessageDO.Part toolPart(AiSessionMessageDO.Ask ask) {
        return new AiSessionMessageDO.Part().setType("tool").setToolCall(new AiSessionMessageDO.ToolCall().setAsk(ask));
    }

    private static AiSessionMessageDO.Part noticePart() {
        return new AiSessionMessageDO.Part().setType("notice").setNotice(new AiSessionMessageDO.Notice());
    }

    private static List<String> describe(List<AiSessionMessageDO.ResponsesItem> items) {
        List<String> result = new ArrayList<>();
        for (AiSessionMessageDO.ResponsesItem item : items) {
            result.add(item.getType());
        }
        return result;
    }

    private static AiSessionMessageDO.Ask buildAnsweredAsk() {
        return new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question").setArguments("{}")
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion().setQuestion("发往哪里？")))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer().setText("杭州")));
    }

}
