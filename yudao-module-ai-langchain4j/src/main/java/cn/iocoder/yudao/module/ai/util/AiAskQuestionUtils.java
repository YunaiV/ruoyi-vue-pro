package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesOutputItem;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * ask_question 与工具调用确认的工具类：查找提问、组装回答，以及历史回放、摘要使用的消息与文本
 *
 * 工具调用确认复用提问的续接：登记原始调用后本轮结束，用户允许、拒绝后按原 tool call 续接，结果是工具的执行结果或拒绝说明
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
     * 工具调用确认：用户拒绝时，原 tool call 的结果
     */
    public static final String CONFIRM_REJECTED_RESPONSE = "用户拒绝了这次工具（{}）调用，没有执行。请不要重复调用，除非用户明确要求";
    /**
     * 工具调用确认：用户已允许、但执行被中断（停止生成、节点重启）时，原 tool call 的结果
     */
    public static final String CONFIRM_UNKNOWN_RESPONSE = "工具（{}）已获用户允许并开始执行，但执行被中断，结果未知。请不要直接重试，先向用户说明情况";
    /**
     * 工具调用确认：已允许的工具保存的结果上限，超出时截断
     */
    public static final int CONFIRM_RESULT_MAX_LENGTH = 20000;
    /**
     * 工具调用确认：保存的结果被截断时追加的后缀
     */
    private static final String CONFIRM_RESULT_TRUNCATED_SUFFIX = "\n…（结果过长，已截断）";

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
     * 是否为工具调用前的用户确认
     *
     * @param ask 提问或确认
     * @return 是否为确认
     */
    public static boolean isConfirm(AiSessionMessageDO.Ask ask) {
        return ask != null && Boolean.TRUE.equals(ask.getConfirm());
    }

    /**
     * 获得消息中指定分块上的工具调用确认
     *
     * @param parts  内容分块
     * @param partId 分块编号
     * @return 带确认的 tool 分块；没有时返回 null
     */
    public static AiSessionMessageDO.Part getConfirmPart(List<AiSessionMessageDO.Part> parts, String partId) {
        return CollUtil.findOne(parts, part -> part.getToolCall() != null && isConfirm(part.getToolCall().getAsk())
                && StrUtil.equals(part.getId(), partId));
    }

    /**
     * 提问是否已回答：回答已持久（逐题跳过也是一条回答）；工具调用确认是用户已做出决定
     *
     * @param ask 提问
     * @return 是否已回答
     */
    public static boolean isAnswered(AiSessionMessageDO.Ask ask) {
        if (isConfirm(ask)) {
            return ask.getApproved() != null;
        }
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
        // 工具调用确认：已允许时是工具的执行结果，已拒绝时是固定说明
        if (isConfirm(ask)) {
            return buildConfirmToolResponse(ask);
        }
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
     * 工具调用确认的原 tool call 结果：已拒绝时是固定说明；已允许时是保存的执行结果，没有结果（执行被中断）时注明结果未知
     *
     * @param ask 已决定的工具调用确认
     * @return 结果文本
     */
    public static String buildConfirmToolResponse(AiSessionMessageDO.Ask ask) {
        if (!Boolean.TRUE.equals(ask.getApproved())) {
            return StrUtil.format(CONFIRM_REJECTED_RESPONSE, ask.getToolName());
        }
        return ask.getResult() != null ? ask.getResult() : StrUtil.format(CONFIRM_UNKNOWN_RESPONSE, ask.getToolName());
    }

    /**
     * 整理已允许的工具返回给模型的结果：超出上限时截断并注明，保存与回放用同一份
     *
     * @param result 工具结果
     * @return 整理后的结果，不为 null
     */
    public static String buildConfirmResult(String result) {
        String text = StrUtil.nullToEmpty(result);
        return text.length() <= CONFIRM_RESULT_MAX_LENGTH ? text
                : text.substring(0, CONFIRM_RESULT_MAX_LENGTH) + CONFIRM_RESULT_TRUNCATED_SUFFIX;
    }

    /**
     * 已回答的提问回放为模型协议里相邻的一对消息：带原 tool call 的助手消息 + 同一编号的工具结果
     *
     * @param text 助手消息的正文，可为空
     * @param ask  已回答的提问，需满足 {@link #isReplayable}
     * @return 两条消息
     */
    public static List<ChatMessage> buildToolCallMessages(String text, AiSessionMessageDO.Ask ask) {
        // 1. 助手消息：正文 + 模型给出的原始调用（编号、名称、入参原样回放）
        ToolExecutionRequest toolCall = ToolExecutionRequest.builder().id(ask.getToolCallId())
                .name(ask.getToolName()).arguments(StrUtil.blankToDefault(ask.getArguments(), "{}")).build();
        AiMessage.Builder assistantMessage = AiMessage.builder().toolExecutionRequests(Collections.singletonList(toolCall));
        if (StrUtil.isNotEmpty(text)) {
            assistantMessage.text(text);
        }
        // 2. 工具结果：同一编号、同一工具名，内容为用户的回答
        ToolExecutionResultMessage toolResultMessage = ToolExecutionResultMessage.from(ask.getToolCallId(),
                ask.getToolName(), buildToolResponse(ask));
        return ImmutableList.of(assistantMessage.build(), toolResultMessage);
    }

    // ========== OpenAI Responses 的输出项 ==========

    /**
     * 输出项类型：reasoning、正文、工具调用、工具结果
     */
    public static final String RESPONSES_ITEM_REASONING = "reasoning";
    /**
     * Responses 条目类型：文本
     */
    public static final String RESPONSES_ITEM_TEXT = "text";
    /**
     * Responses 条目类型：工具调用
     */
    public static final String RESPONSES_ITEM_TOOL_CALL = "tool_call";
    /**
     * Responses 条目类型：工具结果
     */
    public static final String RESPONSES_ITEM_TOOL_RESULT = "tool_result";
    /**
     * 输出项类型：这批工具结果之后读到的后台子 Agent 通知，只记位置，内容在消息的通知分块里
     */
    public static final String RESPONSES_ITEM_NOTICE = "notice";
    /**
     * 输出项属性：Responses 的输出项编号（rs_xxx、msg_xxx、fc_xxx），回放时原样带上，与 Spring AI 制品的分块属性一致
     */
    public static final String RESPONSES_ATTRIBUTE_ITEM_ID = "itemId";

    /**
     * 汇总发起提问时需要保存的 OpenAI Responses 输出项：本次生成中之前已执行完的工具批次，加上发起提问的这次模型输出，按原顺序
     *
     * 1. 只在 OpenAI Responses 路由记录（见 AiSessionStreamRuntime 的工具循环），其它平台传入为空
     * 2. 之前有执行完的工具批次，或带加密 reasoning 时才保存：都没有时，按原始调用回放已经足够，不保存
     * 3. 只保留带加密内容的 reasoning、非空正文、完整的工具调用与工具结果
     *
     * @param completedItems 之前已执行完的工具批次，见 {@link #buildResponsesBatchItems}
     * @param outputItems    发起提问的这次模型输出项，见 {@link OpenAiResponsesDelegateStreamingChatModel#getOutputItems}
     * @return 输出项；不需要保存时返回 null
     */
    public static List<AiSessionMessageDO.ResponsesItem> buildResponsesItems(List<AiSessionMessageDO.ResponsesItem> completedItems,
                                                                             List<OpenAiResponsesOutputItem> outputItems) {
        List<AiSessionMessageDO.ResponsesItem> items = new ArrayList<>(CollUtil.emptyIfNull(completedItems));
        items.addAll(convertResponsesItems(outputItems));
        boolean needed = items.stream().anyMatch(item -> isEncryptedReasoningItem(item)
                || RESPONSES_ITEM_TOOL_RESULT.equals(item.getType()));
        return needed ? items : null;
    }

    /**
     * 一批执行完的工具转换为输出项：模型输出（reasoning、正文、工具调用）在前，工具结果在后，均按原顺序
     *
     * @param outputItems 这批工具调用所在的模型输出项
     * @param toolResults 这批工具的结果
     * @return 输出项；没有工具调用或结果时为空列表
     */
    public static List<AiSessionMessageDO.ResponsesItem> buildResponsesBatchItems(List<OpenAiResponsesOutputItem> outputItems,
                                                                                  List<ToolExecutionResultMessage> toolResults) {
        List<AiSessionMessageDO.ResponsesItem> items = convertResponsesItems(outputItems);
        if (CollUtil.isEmpty(toolResults)
                || items.stream().noneMatch(item -> RESPONSES_ITEM_TOOL_CALL.equals(item.getType()))) {
            return Collections.emptyList();
        }
        for (ToolExecutionResultMessage toolResult : toolResults) {
            items.add(new AiSessionMessageDO.ResponsesItem().setType(RESPONSES_ITEM_TOOL_RESULT)
                    .setToolCallId(toolResult.id()).setToolName(toolResult.toolName()).setResult(toolResult.text()));
        }
        return items;
    }

    /**
     * 模型输出项按原顺序转换为保存的输出项：输出项编号放在属性上
     */
    private static List<AiSessionMessageDO.ResponsesItem> convertResponsesItems(List<OpenAiResponsesOutputItem> outputItems) {
        List<AiSessionMessageDO.ResponsesItem> items = new ArrayList<>();
        for (OpenAiResponsesOutputItem outputItem : CollUtil.emptyIfNull(outputItems)) {
            Map<String, String> attributes = new LinkedHashMap<>();
            if (StrUtil.isNotEmpty(outputItem.getId())) {
                attributes.put(RESPONSES_ATTRIBUTE_ITEM_ID, outputItem.getId());
            }
            if (OpenAiResponsesOutputItem.TYPE_REASONING.equals(outputItem.getType())) {
                if (StrUtil.isEmpty(outputItem.getEncryptedContent())) {
                    continue;
                }
                items.add(new AiSessionMessageDO.ResponsesItem().setType(RESPONSES_ITEM_REASONING)
                        .setSummary(outputItem.getSummary()).setEncryptedContent(outputItem.getEncryptedContent())
                        .setAttributes(attributes));
            } else if (OpenAiResponsesOutputItem.TYPE_MESSAGE.equals(outputItem.getType())) {
                if (StrUtil.isEmpty(outputItem.getText())) {
                    continue;
                }
                items.add(new AiSessionMessageDO.ResponsesItem().setType(RESPONSES_ITEM_TEXT)
                        .setText(outputItem.getText()).setAttributes(attributes));
            } else if (OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL.equals(outputItem.getType())) {
                items.add(new AiSessionMessageDO.ResponsesItem().setType(RESPONSES_ITEM_TOOL_CALL)
                        .setToolCallId(outputItem.getCallId()).setToolName(outputItem.getName())
                        .setArguments(outputItem.getArguments()).setAttributes(attributes));
            }
        }
        return items;
    }

    /**
     * 已回答的提问是否可按 OpenAI Responses 的原始输出项回放
     * 1. 工具调用与结果一致，见 {@link #isResponsesItemsMatched}
     * 2. 消息的正文都来自输出项：正文分块按思考、工具、通知切开，所以逐字比较拼接后的正文；不一致时按原 tool call 回放，不丢正文
     *
     * @param parts 消息的内容分块
     * @param ask   提问
     * @return 是否可回放
     */
    public static boolean isResponsesReplayable(List<AiSessionMessageDO.Part> parts, AiSessionMessageDO.Ask ask) {
        if (!isReplayable(ask) || !isResponsesItemsMatched(ask.getResponsesItems(), ask)) {
            return false;
        }
        StringBuilder partsText = new StringBuilder();
        for (AiSessionMessageDO.Part part : CollUtil.emptyIfNull(parts)) {
            if (part != null && AiSessionMessagePartTypeEnum.isText(part.getType())) {
                partsText.append(StrUtil.nullToEmpty(part.getText()));
            }
        }
        StringBuilder itemsText = new StringBuilder();
        for (AiSessionMessageDO.ResponsesItem item : ask.getResponsesItems()) {
            if (RESPONSES_ITEM_TEXT.equals(item.getType())) {
                itemsText.append(StrUtil.nullToEmpty(item.getText()));
            }
        }
        return partsText.toString().equals(itemsText.toString());
    }

    /**
     * 输出项中记录的通知位置数，见 {@link #RESPONSES_ITEM_NOTICE}
     */
    public static int getResponsesNoticeCount(AiSessionMessageDO.Ask ask) {
        return (int) CollUtil.emptyIfNull(ask.getResponsesItems()).stream()
                .filter(item -> RESPONSES_ITEM_NOTICE.equals(item.getType())).count();
    }

    /**
     * 已回答的提问按 OpenAI Responses 的原始输出项回放：之前已执行完的每批工具（带 reasoning 加密内容、原 call_id 的助手消息 + 工具结果，
     * 及其后读到的通知），最后是发起提问的助手消息 + 同一编号的回答。正文取自输出项，与 reasoning、工具调用保持原顺序
     *
     * 只在续接、且仍走 OpenAI Responses 的同一模型时使用，其它平台不会收到加密内容
     *
     * @param ask            已回答的提问，需满足 {@link #isResponsesReplayable}
     * @param noticeMessages 按顺序对应输出项中各通知位置的通知消息；缺少时跳过该位置
     * @return 消息列表
     */
    public static List<ChatMessage> buildResponsesToolCallMessages(AiSessionMessageDO.Ask ask, List<ChatMessage> noticeMessages) {
        List<ChatMessage> messages = new ArrayList<>();
        List<OpenAiResponsesOutputItem> outputItems = new ArrayList<>();
        List<ToolExecutionResultMessage> toolResults = new ArrayList<>();
        int noticeIndex = 0;
        for (AiSessionMessageDO.ResponsesItem item : ask.getResponsesItems()) {
            if (RESPONSES_ITEM_TOOL_RESULT.equals(item.getType())) {
                toolResults.add(ToolExecutionResultMessage.from(item.getToolCallId(), item.getToolName(),
                        StrUtil.nullToEmpty(item.getResult())));
                continue;
            }
            // 工具结果之后的通知或模型输出：先收尾上一批的助手消息与工具结果
            if (!toolResults.isEmpty()) {
                messages.add(buildResponsesAiMessage(outputItems));
                messages.addAll(toolResults);
                outputItems = new ArrayList<>();
                toolResults = new ArrayList<>();
            }
            if (RESPONSES_ITEM_NOTICE.equals(item.getType())) {
                ChatMessage noticeMessage = CollUtil.get(noticeMessages, noticeIndex++);
                if (noticeMessage != null) {
                    messages.add(noticeMessage);
                }
                continue;
            }
            String itemId = MapUtil.emptyIfNull(item.getAttributes()).get(RESPONSES_ATTRIBUTE_ITEM_ID);
            if (RESPONSES_ITEM_REASONING.equals(item.getType())) {
                outputItems.add(new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_REASONING)
                        .setId(itemId).setSummary(item.getSummary()).setEncryptedContent(item.getEncryptedContent()));
            } else if (RESPONSES_ITEM_TEXT.equals(item.getType())) {
                outputItems.add(new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_MESSAGE)
                        .setId(itemId).setText(item.getText()));
            } else if (RESPONSES_ITEM_TOOL_CALL.equals(item.getType())) {
                outputItems.add(new OpenAiResponsesOutputItem().setType(OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL)
                        .setId(itemId).setCallId(item.getToolCallId()).setName(item.getToolName())
                        .setArguments(StrUtil.blankToDefault(item.getArguments(), "{}")));
            }
        }
        // 发起提问的助手消息 + 回答：同一编号、同一工具名，内容为用户的回答
        messages.add(buildResponsesAiMessage(outputItems));
        messages.add(ToolExecutionResultMessage.from(ask.getToolCallId(), ask.getToolName(), buildToolResponse(ask)));
        return messages;
    }

    /**
     * 按输出项回放时，消息正文与提问文本之外另外发给模型的字符数：之前各批的工具调用入参、工具结果、reasoning 摘要；
     * 加密内容不计（供应商侧解密，长度与 Token 无关），发起提问的入参已按原始调用另计
     *
     * @param ask 提问，需满足 {@link #isResponsesReplayable}
     * @return 字符数
     */
    public static long getResponsesReplayChars(AiSessionMessageDO.Ask ask) {
        long chars = 0;
        for (AiSessionMessageDO.ResponsesItem item : ask.getResponsesItems()) {
            if (RESPONSES_ITEM_TOOL_RESULT.equals(item.getType())) {
                chars += StrUtil.length(item.getResult());
            } else if (RESPONSES_ITEM_REASONING.equals(item.getType())) {
                chars += StrUtil.length(item.getSummary());
            } else if (RESPONSES_ITEM_TOOL_CALL.equals(item.getType())
                    && !StrUtil.equals(item.getToolCallId(), ask.getToolCallId())) {
                chars += StrUtil.length(item.getArguments());
            }
        }
        return chars;
    }

    /**
     * 一批输出项构建为助手消息：正文、工具调用取自输出项，供文本统计、工具结果配对使用；发送时按输出项原顺序回放
     */
    private static AiMessage buildResponsesAiMessage(List<OpenAiResponsesOutputItem> outputItems) {
        StringBuilder text = new StringBuilder();
        List<ToolExecutionRequest> toolCalls = new ArrayList<>();
        for (OpenAiResponsesOutputItem outputItem : outputItems) {
            if (OpenAiResponsesOutputItem.TYPE_MESSAGE.equals(outputItem.getType())) {
                text.append(StrUtil.nullToEmpty(outputItem.getText()));
            } else if (OpenAiResponsesOutputItem.TYPE_FUNCTION_CALL.equals(outputItem.getType())) {
                toolCalls.add(ToolExecutionRequest.builder().id(outputItem.getCallId()).name(outputItem.getName())
                        .arguments(outputItem.getArguments()).build());
            }
        }
        return OpenAiResponsesDelegateStreamingChatModel.buildAiMessage(text.toString(), toolCalls, outputItems);
    }

    /**
     * 输出项是否可回放：以工具调用与结果为准，有无加密 reasoning 都可以
     * 1. 之前的每批工具：每个调用都有同一编号的结果，结果都对应本批的调用；通知只能在工具结果之后
     * 2. 最后一批（发起提问）没有结果，只有一个调用，编号、工具名与原始调用一致
     */
    private static boolean isResponsesItemsMatched(List<AiSessionMessageDO.ResponsesItem> items, AiSessionMessageDO.Ask ask) {
        if (CollUtil.isEmpty(items)) {
            return false;
        }
        Set<String> pendingCallIds = new HashSet<>();
        List<AiSessionMessageDO.ResponsesItem> batchCalls = new ArrayList<>();
        boolean resulted = false;
        for (AiSessionMessageDO.ResponsesItem item : items) {
            if (RESPONSES_ITEM_TOOL_RESULT.equals(item.getType())) {
                if (!pendingCallIds.remove(item.getToolCallId())) {
                    return false;
                }
                resulted = true;
                continue;
            }
            if (RESPONSES_ITEM_NOTICE.equals(item.getType())) {
                if (!resulted) {
                    return false;
                }
                continue;
            }
            // 新的一批：上一批的调用须全部有结果
            if (resulted) {
                if (!pendingCallIds.isEmpty()) {
                    return false;
                }
                batchCalls.clear();
                resulted = false;
            }
            if (RESPONSES_ITEM_TOOL_CALL.equals(item.getType())) {
                if (StrUtil.isEmpty(item.getToolCallId()) || !pendingCallIds.add(item.getToolCallId())) {
                    return false;
                }
                batchCalls.add(item);
            }
        }
        return !resulted && batchCalls.size() == 1
                && StrUtil.equals(batchCalls.get(0).getToolCallId(), ask.getToolCallId())
                && StrUtil.equals(batchCalls.get(0).getToolName(), ask.getToolName());
    }

    /**
     * 是否为带加密内容的 reasoning 输出项
     */
    private static boolean isEncryptedReasoningItem(AiSessionMessageDO.ResponsesItem item) {
        return RESPONSES_ITEM_REASONING.equals(item.getType()) && StrUtil.isNotEmpty(item.getEncryptedContent());
    }

    /**
     * 去掉提问中仅服务端使用的数据：OpenAI Responses 输出项（含加密 reasoning）；工具确认的原始入参（展示用已脱敏的入参）、
     * 已允许的工具返回给模型的结果。下发前端、结果流之前调用
     *
     * @param parts 内容分块，不修改
     * @return 新的分块列表：带这些数据的分块，连同其工具调用、提问浅拷贝后去掉；其余分块原样
     */
    public static List<AiSessionMessageDO.Part> removeResponsesItems(List<AiSessionMessageDO.Part> parts) {
        if (parts == null) {
            return null;
        }
        List<AiSessionMessageDO.Part> result = new ArrayList<>(parts.size());
        for (AiSessionMessageDO.Part part : parts) {
            AiSessionMessageDO.ToolCall toolCall = part != null ? part.getToolCall() : null;
            if (toolCall == null || toolCall.getAsk() == null
                    || (toolCall.getAsk().getResponsesItems() == null && !isConfirm(toolCall.getAsk()))) {
                result.add(part);
                continue;
            }
            AiSessionMessageDO.Ask ask = BeanUtils.toBean(toolCall.getAsk(), AiSessionMessageDO.Ask.class)
                    .setResponsesItems(null).setResult(null);
            if (isConfirm(ask)) {
                ask.setArguments(null);
            }
            result.add(BeanUtils.toBean(part, AiSessionMessageDO.Part.class)
                    .setToolCall(BeanUtils.toBean(toolCall, AiSessionMessageDO.ToolCall.class).setAsk(ask)));
        }
        return result;
    }

    /**
     * 提问用于摘要输入的纯文本：工具调用确认只有工具名与用户的决定，不带原始入参与执行结果，
     * 它们仅服务端使用（见 {@link #removeResponsesItems}），而摘要正文会下发前端；ask_question 与 {@link #buildText} 相同。
     * 已允许且有结果时只写「用户已允许」：结果也可能是拒绝执行的说明（如入参被改写、目标有变化）或异常信息，不能据此断定工具已执行
     *
     * @param ask 提问
     * @return 文本；没有题目时为空串
     */
    public static String buildSummaryText(AiSessionMessageDO.Ask ask) {
        if (!isConfirm(ask)) {
            return buildText(ask);
        }
        String decision = ask.getApproved() == null ? "用户没有确认，工具没有执行"
                : !Boolean.TRUE.equals(ask.getApproved()) ? "用户已拒绝，工具没有执行"
                : ask.getResult() != null ? "用户已允许"
                : ask.getExecuteTime() != null ? "用户已允许，执行被中断，结果未知" : "用户已允许，工具没有执行";
        return StrUtil.format("【工具调用确认】{}\n（{}）", ask.getToolName(), decision);
    }

    /**
     * 提问的纯文本：用于估算回放占用，以及没回答、已放弃的提问（只回放正文，不回放 tool call）
     *
     * @param ask 提问
     * @return 文本；没有题目时为空串
     */
    public static String buildText(AiSessionMessageDO.Ask ask) {
        // 0. 工具调用确认：工具名、入参与用户的决定；没有确认时注明工具没有执行
        if (isConfirm(ask)) {
            String decision = ask.getApproved() == null ? "用户没有确认，工具没有执行"
                    : Boolean.TRUE.equals(ask.getApproved()) ? "用户已允许，结果：" + buildConfirmToolResponse(ask)
                    : "用户已拒绝，工具没有执行";
            return StrUtil.format("【工具调用确认】{}（入参：{}）\n（{}）", ask.getToolName(),
                    StrUtil.blankToDefault(ask.getArguments(), "{}"), decision);
        }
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
