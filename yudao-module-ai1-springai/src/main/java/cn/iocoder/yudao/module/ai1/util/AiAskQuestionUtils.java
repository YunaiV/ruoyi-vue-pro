package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;

import java.util.*;
import java.util.stream.Collectors;

/**
 * ask_question 的工具类：查找提问、组装回答，以及历史回放、摘要使用的消息与文本
 *
 * @author 芋道源码
 */
public class AiAskQuestionUtils {

    /**
     * 原 tool call 的结果前缀：与自有 Agent Utils 的 AskUserQuestionTool 返回语义一致
     */
    public static final String TOOL_RESPONSE_PREFIX = "用户已回答你的问题：";
    /**
     * 多个选项、补充文字之间的分隔
     */
    private static final String ANSWER_SEPARATOR = "、";

    /**
     * 获得消息中的提问：取第一个带提问的工具分块
     *
     * @param parts 内容分块
     * @return 提问；没有时返回 null
     */
    public static AiSessionMessageDO.Ask getAsk(List<AiSessionMessageDO.Part> parts) {
        if (CollUtil.isEmpty(parts)) {
            return null;
        }
        for (AiSessionMessageDO.Part part : parts) {
            if (part.getToolCall() != null && part.getToolCall().getAsk() != null) {
                return part.getToolCall().getAsk();
            }
        }
        return null;
    }

    /**
     * 提问是否已回答：回答已持久（逐题跳过也是一条回答）
     *
     * @param ask 提问
     * @return 是否已回答
     */
    public static boolean isAnswered(AiSessionMessageDO.Ask ask) {
        return ask != null && CollUtil.isNotEmpty(ask.getAnswers());
    }

    /**
     * 单题是否被用户明确跳过
     *
     * @param answer 单题回答
     * @return 是否跳过
     */
    public static boolean isSkipped(AiSessionMessageDO.AskAnswer answer) {
        return answer != null && Boolean.TRUE.equals(answer.getSkipped());
    }

    /**
     * 是否为可按原 tool call 回放的提问：已回答，且原始调用完整
     *
     * @param ask 提问
     * @return 是否可回放
     */
    public static boolean isReplayable(AiSessionMessageDO.Ask ask) {
        return isAnswered(ask) && StrUtil.isNotBlank(ask.getToolCallId()) && StrUtil.isNotBlank(ask.getToolName());
    }

    /**
     * 单题回答的文本：选中的选项 + 自由输入
     *
     * @param answer 单题回答
     * @return 文本；没有回答时为空串
     */
    public static String formatAnswer(AiSessionMessageDO.AskAnswer answer) {
        if (answer == null) {
            return "";
        }
        List<String> values = new ArrayList<>();
        if (CollUtil.isNotEmpty(answer.getOptions())) {
            values.addAll(answer.getOptions());
        }
        if (StrUtil.isNotBlank(answer.getText())) {
            values.add(answer.getText().trim());
        }
        return String.join(ANSWER_SEPARATOR, values);
    }

    /**
     * 原 tool call 的结果：按题目顺序的「问题、回答」JSON 数组，前加固定说明；题干相同的问题也逐条保留各自的回答，
     * 明确跳过的题为「问题、skipped:true」，不编造回答
     *
     * @param ask 已回答的提问
     * @return 结果文本
     */
    public static String buildToolResponse(AiSessionMessageDO.Ask ask) {
        List<AiSessionMessageDO.AskQuestion> questions = CollUtil.emptyIfNull(ask.getQuestions());
        List<Map<String, Object>> answers = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("question", questions.get(i).getQuestion());
            AiSessionMessageDO.AskAnswer item = CollUtil.get(ask.getAnswers(), i);
            if (isSkipped(item)) {
                answer.put("skipped", true);
            } else {
                answer.put("answer", formatAnswer(item));
            }
            answers.add(answer);
        }
        return TOOL_RESPONSE_PREFIX + JsonUtils.toJsonString(answers);
    }

    /**
     * 已回答的提问回放为模型协议里相邻的一对消息：带原 tool call 的助手消息 + 同一编号的工具结果
     *
     * @param text 助手消息的正文，可为空
     * @param ask  已回答的提问，需满足 {@link #isReplayable}
     * @return 两条消息
     */
    public static List<Message> buildToolCallMessages(String text, AiSessionMessageDO.Ask ask) {
        // 1. 助手消息：正文 + 模型给出的原始调用（编号、名称、入参原样回放）
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(ask.getToolCallId(), "function",
                ask.getToolName(), StrUtil.blankToDefault(ask.getArguments(), "{}"));
        AssistantMessage assistantMessage = AssistantMessage.builder().content(StrUtil.nullToEmpty(text))
                .toolCalls(Collections.singletonList(toolCall)).build();
        // 2. 工具结果：同一编号、同一工具名，内容为用户的回答
        ToolResponseMessage toolResponseMessage = ToolResponseMessage.builder().responses(Collections.singletonList(
                new ToolResponseMessage.ToolResponse(ask.getToolCallId(), ask.getToolName(), buildToolResponse(ask)))).build();
        return List.of(assistantMessage, toolResponseMessage);
    }

    /**
     * 提问的纯文本：用于摘要输入，以及没回答、已放弃的提问（只回放正文，不回放 tool call）
     *
     * @param ask 提问
     * @return 文本；没有题目时为空串
     */
    public static String buildText(AiSessionMessageDO.Ask ask) {
        // 1. 没有题目：无文本
        if (ask == null || CollUtil.isEmpty(ask.getQuestions())) {
            return "";
        }
        // 2. 逐题拼接：题目、选项；已回答时附上回答，跳过的题注明未回答
        boolean answered = isAnswered(ask);
        StringBuilder text = new StringBuilder("【向用户提问】");
        for (int i = 0; i < ask.getQuestions().size(); i++) {
            AiSessionMessageDO.AskQuestion question = ask.getQuestions().get(i);
            text.append("\n").append(i + 1).append(". ").append(question.getQuestion());
            String options = CollUtil.emptyIfNull(question.getOptions()).stream()
                    .map(AiSessionMessageDO.AskOption::getLabel).collect(Collectors.joining(" / "));
            if (StrUtil.isNotEmpty(options)) {
                text.append("（选项：").append(options).append("）");
            }
            if (answered) {
                AiSessionMessageDO.AskAnswer answer = CollUtil.get(ask.getAnswers(), i);
                text.append(isSkipped(answer) ? "\n   （未回答）" : "\n   回答：" + formatAnswer(answer));
            }
        }
        // 3. 没有回答：注明，避免模型误以为用户已作答
        if (!answered) {
            text.append("\n（用户没有回答）");
        }
        return text.toString();
    }

}
