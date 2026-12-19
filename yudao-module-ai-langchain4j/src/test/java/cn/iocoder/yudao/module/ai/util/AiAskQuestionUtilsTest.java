package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesOutputItem;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAskQuestionUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiAskQuestionUtilsTest {

    @Test
    public void testBuildSummaryText_confirmDecision() {
        // 断言：没有决定、已拒绝、已允许但没有认领、执行被中断
        assertEquals("【工具调用确认】send_notice\n（用户没有确认，工具没有执行）", AiAskQuestionUtils.buildSummaryText(buildConfirm(null)));
        assertEquals("【工具调用确认】send_notice\n（用户已拒绝，工具没有执行）", AiAskQuestionUtils.buildSummaryText(buildConfirm(false)));
        assertEquals("【工具调用确认】send_notice\n（用户已允许，工具没有执行）", AiAskQuestionUtils.buildSummaryText(buildConfirm(true)));
        assertEquals("【工具调用确认】send_notice\n（用户已允许，执行被中断，结果未知）",
                AiAskQuestionUtils.buildSummaryText(buildConfirm(true).setExecuteTime(1L)));
    }

    @Test
    public void testBuildSummaryText_approvedWithResult() {
        // 已允许且有结果：结果可能是正常输出、拒绝执行的说明（入参被改写、目标有变化）或异常信息，一律只写「用户已允许」，不断言已执行、不带结果
        String[] results = {"已发送给法务部", "MCP 工具（github__search）在请求用户确认之后，Agent 的绑定或 MCP 的设置有变化，没有执行",
                "工具（send_notice）的入参在用户允许之后被改写，与用户允许的不一致，没有执行", "工具执行失败：连接超时", ""};
        for (String result : results) {
            String text = AiAskQuestionUtils.buildSummaryText(buildConfirm(true).setExecuteTime(1L).setResult(result));
            assertEquals("【工具调用确认】send_notice\n（用户已允许）", text);
            assertFalse(StrUtil.isNotEmpty(result) && text.contains(result), result);
        }
    }

    // ========== OpenAI Responses 的输出项 ==========

    @Test
    public void testBuildResponsesItems() {
        // 准备参数：之前执行完的一批工具（reasoning + 工具调用 + 结果），发起提问的这次输出（reasoning + 正文 + 提问）
        List<AiSessionMessageDO.ResponsesItem> batch = AiAskQuestionUtils.buildResponsesBatchItems(
                ImmutableList.of(reasoning("rs_1", "enc-1", "先查订单"), call("fc_1", "call_1", "order_query", "{\"id\":1}")),
                ImmutableList.of(ToolExecutionResultMessage.from("call_1", "order_query", "已发货")));
        List<OpenAiResponsesOutputItem> askOutput = ImmutableList.of(reasoning("rs_2", "enc-2", null),
                message("msg_2", "请确认："), call("fc_2", "call_ask", "ask_question", "{}"));

        // 调用
        List<AiSessionMessageDO.ResponsesItem> items = AiAskQuestionUtils.buildResponsesItems(batch, askOutput);
        // 断言：按原顺序保存，编号放在属性上；工具结果是模型实际收到的内容
        assertEquals(6, items.size());
        assertResponsesItem(items.get(0), AiAskQuestionUtils.RESPONSES_ITEM_REASONING, "rs_1");
        assertEquals("enc-1", items.get(0).getEncryptedContent());
        assertEquals("先查订单", items.get(0).getSummary());
        assertResponsesItem(items.get(1), AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL, "fc_1");
        assertEquals("call_1", items.get(1).getToolCallId());
        assertEquals("{\"id\":1}", items.get(1).getArguments());
        assertEquals(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_RESULT, items.get(2).getType());
        assertEquals("call_1", items.get(2).getToolCallId());
        assertEquals("已发货", items.get(2).getResult());
        assertResponsesItem(items.get(3), AiAskQuestionUtils.RESPONSES_ITEM_REASONING, "rs_2");
        assertResponsesItem(items.get(4), AiAskQuestionUtils.RESPONSES_ITEM_TEXT, "msg_2");
        assertResponsesItem(items.get(5), AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL, "fc_2");
        // 断言：加密内容不出现在 toString（日志）里
        assertFalse(items.toString().contains("enc-1"));
        // 断言：没有加密 reasoning、也没有之前的工具批次时不保存；没有加密内容的 reasoning 不保存
        assertNull(AiAskQuestionUtils.buildResponsesItems(null, ImmutableList.of(reasoning("rs_3", null, "无密文"),
                message("msg_3", "请确认"), call("fc_3", "call_ask", "ask_question", "{}"))));
        assertNull(AiAskQuestionUtils.buildResponsesItems(Collections.<AiSessionMessageDO.ResponsesItem>emptyList(),
                Collections.<OpenAiResponsesOutputItem>emptyList()));
        // 断言：一批没有工具结果时不记录
        assertTrue(AiAskQuestionUtils.buildResponsesBatchItems(ImmutableList.of(call("fc_1", "call_1", "order_query", "{}")),
                Collections.<ToolExecutionResultMessage>emptyList()).isEmpty());
    }

    @Test
    public void testBuildResponsesToolCallMessages() {
        // 准备参数：正文A → order_query → 后台子 Agent 通知 → 正文B1 → 推理 → 正文B2 → ask_question
        List<AiSessionMessageDO.ResponsesItem> items = new ArrayList<>(AiAskQuestionUtils.buildResponsesBatchItems(
                ImmutableList.of(message("msg_1", "正文A"), reasoning("rs_1", "enc-1", "先查订单"),
                        call("fc_1", "call_1", "order_query", "{}")),
                ImmutableList.of(ToolExecutionResultMessage.from("call_1", "order_query", "已发货"))));
        items.add(new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_NOTICE));
        AiSessionMessageDO.Ask ask = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(items,
                ImmutableList.of(message("msg_2", "正文B1"), reasoning("rs_2", "enc-2", "要问用户"),
                        message("msg_3", "正文B2"), call("fc_2", "call_ask", "ask_question", "{}"))));
        List<AiSessionMessageDO.Part> parts = ImmutableList.of(textPart("正文A"), toolPart(null), noticePart(),
                textPart("正文B1"), new AiSessionMessageDO.Part().setType("reasoning").setText("要问用户"),
                textPart("正文B2"), toolPart(ask));
        ChatMessage notice = UserMessage.from("通知");

        // 调用
        assertTrue(AiAskQuestionUtils.isResponsesReplayable(parts, ask));
        assertEquals(1, AiAskQuestionUtils.getResponsesNoticeCount(ask));
        List<ChatMessage> messages = AiAskQuestionUtils.buildResponsesToolCallMessages(ask, ImmutableList.of(notice));
        // 断言：第一批（正文A 在前）、结果、通知、发起提问的一批（正文与推理交错）、回答，正文不重复
        assertEquals(5, messages.size());
        AiMessage first = assertInstanceOf(AiMessage.class, messages.get(0));
        assertEquals(ImmutableList.of("message:msg_1", "reasoning:rs_1", "function_call:fc_1"),
                describeOutputItems(OpenAiResponsesDelegateStreamingChatModel.getOutputItems(first)));
        assertEquals("正文A", first.text());
        assertEquals("已发货", assertInstanceOf(ToolExecutionResultMessage.class, messages.get(1)).text());
        assertSame(notice, messages.get(2));
        AiMessage second = assertInstanceOf(AiMessage.class, messages.get(3));
        assertEquals(ImmutableList.of("message:msg_2", "reasoning:rs_2", "message:msg_3", "function_call:fc_2"),
                describeOutputItems(OpenAiResponsesDelegateStreamingChatModel.getOutputItems(second)));
        assertEquals("enc-2", OpenAiResponsesDelegateStreamingChatModel.getOutputItems(second).get(1).getEncryptedContent());
        ToolExecutionResultMessage answer = assertInstanceOf(ToolExecutionResultMessage.class, messages.get(4));
        assertEquals("call_ask", answer.id());
        assertTrue(answer.text().startsWith(AiAskQuestionUtils.TOOL_RESPONSE_PREFIX));
        // 断言：估算之前批次的入参、结果与推理摘要，不计加密内容与提问自身的入参
        assertEquals("{}".length() + "已发货".length() + "先查订单".length() + "要问用户".length(),
                AiAskQuestionUtils.getResponsesReplayChars(ask));
    }

    @Test
    public void testIsResponsesReplayable_false() {
        // 准备参数：没有输出项；发起提问的调用编号不一致；之前的工具调用没有结果；通知不在工具结果之后
        AiSessionMessageDO.Ask noItems = buildAnsweredAsk();
        AiSessionMessageDO.Ask otherCall = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(null,
                ImmutableList.of(reasoning("rs_1", "enc-1", null), call("fc_1", "call_other", "ask_question", "{}"))));
        AiSessionMessageDO.Ask missingResult = buildAnsweredAsk().setResponsesItems(ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId("call_1").setToolName("order_query"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_REASONING)
                        .setEncryptedContent("enc-2"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId("call_ask").setToolName("ask_question")));
        AiSessionMessageDO.Ask earlyNotice = buildAnsweredAsk().setResponsesItems(ImmutableList.of(
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_NOTICE),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_REASONING)
                        .setEncryptedContent("enc-2"),
                new AiSessionMessageDO.ResponsesItem().setType(AiAskQuestionUtils.RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId("call_ask").setToolName("ask_question")));
        // 断言：都不按输出项回放
        for (AiSessionMessageDO.Ask ask : ImmutableList.of(noItems, otherCall, missingResult, earlyNotice)) {
            assertFalse(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(toolPart(ask)), ask));
        }
        // 断言：消息正文不全来自输出项时不按输出项回放，避免丢正文
        AiSessionMessageDO.Ask matched = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(null,
                ImmutableList.of(reasoning("rs_1", "enc-1", null), message("msg_1", "请确认"),
                        call("fc_1", "call_ask", "ask_question", "{}"))));
        assertTrue(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(textPart("请确认"), toolPart(matched)), matched));
        assertFalse(AiAskQuestionUtils.isResponsesReplayable(ImmutableList.of(textPart("另一段"), toolPart(matched)), matched));
    }

    @Test
    public void testRemoveResponsesItems() {
        // 准备参数：带输出项的提问分块
        AiSessionMessageDO.Ask ask = buildAnsweredAsk().setResponsesItems(AiAskQuestionUtils.buildResponsesItems(null,
                ImmutableList.of(reasoning("rs_1", "enc-1", null), call("fc_1", "call_ask", "ask_question", "{}"))));
        AiSessionMessageDO.Part part = new AiSessionMessageDO.Part().setId("p1").setType("tool")
                .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask));

        // 调用
        List<AiSessionMessageDO.Part> parts = AiAskQuestionUtils.removeResponsesItems(ImmutableList.of(part));
        // 断言：下发的分块去掉输出项，原分块不修改
        assertNull(parts.get(0).getToolCall().getAsk().getResponsesItems());
        assertFalse(JsonUtils.toJsonString(parts).contains("enc-1"));
        assertNotNull(ask.getResponsesItems());
    }

    private static AiSessionMessageDO.Part textPart(String text) {
        return new AiSessionMessageDO.Part().setType("text").setText(text);
    }

    private static AiSessionMessageDO.Part toolPart(AiSessionMessageDO.Ask ask) {
        return new AiSessionMessageDO.Part().setType("tool").setToolCall(new AiSessionMessageDO.ToolCall().setAsk(ask));
    }

    private static AiSessionMessageDO.Part noticePart() {
        return new AiSessionMessageDO.Part().setType("notice").setNotice(new AiSessionMessageDO.Notice());
    }

    /**
     * 输出项摘要：「类型:编号」
     */
    private static List<String> describeOutputItems(List<OpenAiResponsesOutputItem> items) {
        List<String> result = new ArrayList<>();
        for (OpenAiResponsesOutputItem item : items) {
            result.add(item.getType() + ":" + item.getId());
        }
        return result;
    }

    private static AiSessionMessageDO.Ask buildAnsweredAsk() {
        return new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question").setArguments("{}")
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion().setQuestion("发往哪里？")))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer().setText("杭州")));
    }

    private static OpenAiResponsesOutputItem reasoning(String id, String encryptedContent, String summary) {
        return new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_REASONING).setId(id)
                .setEncryptedContent(encryptedContent).setSummary(summary);
    }

    private static OpenAiResponsesOutputItem message(String id, String text) {
        return new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_MESSAGE).setId(id).setText(text);
    }

    private static OpenAiResponsesOutputItem call(String id, String callId, String name, String arguments) {
        return new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL).setId(id)
                .setCallId(callId).setName(name).setArguments(arguments);
    }

    private static void assertResponsesItem(AiSessionMessageDO.ResponsesItem item, String type, String itemId) {
        assertEquals(type, item.getType());
        assertEquals(itemId, item.getAttributes().get(AiAskQuestionUtils.RESPONSES_ATTRIBUTE_ITEM_ID));
    }

    private static AiSessionMessageDO.Ask buildConfirm(Boolean approved) {
        return new AiSessionMessageDO.Ask().setConfirm(true).setApproved(approved).setToolCallId("call_confirm")
                .setToolName("send_notice").setArguments("{\"receiver\":\"法务部\"}");
    }

}
