package cn.iocoder.yudao.module.ai.tool.ask;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springaicommunity.agent.tools.AskUserQuestionTool;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 向用户提问的工具提供者：复用自有 Agent Utils 的 {@link AskUserQuestionTool}（题目结构、入参 schema 与校验），提供 ask_question
 *
 * 1. 不阻塞会话 worker：handler 只登记提问、返回空答案，由 InterruptAdvisor 在下一次模型请求之前结束本轮
 * 2. 提问连同模型给出的原始调用（编号、名称、入参）保存在 tool 分块里；用户回答后，另起后台任务按原 tool call 续接
 * 3. 必须单独调用：同一批还有其他工具调用（含多个 ask_question）时不登记，返回“须单独调用”的结果，同批其他工具照常执行，每个调用都有结果
 *
 * @author 芋道源码
 */
@Component
public class AiAskQuestionToolProvider implements AiToolProvider {

    /**
     * 工具名
     */
    public static final String NAME = "ask_question";
    /**
     * 工具标题
     */
    public static final String TITLE = "向用户提问";

    /**
     * 题目数上限，与 {@link AskUserQuestionTool} 的校验一致
     */
    static final int QUESTION_MAX_COUNT = 4;
    /**
     * 单题选项数的下限、上限，与 {@link AskUserQuestionTool} 的描述一致
     */
    static final int OPTION_MIN_COUNT = 2;
    /**
     * 每个问题的最多选项数
     */
    static final int OPTION_MAX_COUNT = 4;
    /**
     * 题目、标签、选项文字、选项说明的长度上限
     */
    static final int QUESTION_MAX_LENGTH = 300;
    /**
     * 问题标题的最大长度
     */
    static final int HEADER_MAX_LENGTH = 30;
    /**
     * 选项名称的最大长度
     */
    static final int LABEL_MAX_LENGTH = 60;
    /**
     * 选项说明的最大长度
     */
    static final int DESCRIPTION_MAX_LENGTH = 200;
    /**
     * 原始入参的长度上限：续接时原样回放，超出时不登记
     */
    static final int ARGUMENTS_MAX_LENGTH = 8000;

    /**
     * 须单独调用的提示
     */
    static final String MIXED_CALL_RESULT = "ask_question 必须单独调用：本次与其他工具同时调用，提问没有发出。"
            + "请先根据其他工具的结果继续；仍需要用户决定时，再单独调用 ask_question。";
    /**
     * 拿不到原始调用时的提示：无法在回答后续接，不登记
     */
    static final String NO_TOOL_CALL_RESULT = "当前无法向用户发起提问，请直接在回复中用文字向用户提问。";
    /**
     * 已登记提问的返回值：本轮随即结束，不会发给模型
     */
    static final String PENDING_RESULT = "已向用户提问，等待用户回答。";

    /**
     * 工具描述
     */
    private static final String DESCRIPTION = "向用户提问，并在用户回答后继续。用于：了解用户的偏好或需求、澄清含糊的指令、在多个方案之间做决定、让用户选择接下来的方向。\n"
            + "使用说明：\n"
            + "- 每次 1-4 个问题；每题 2-4 个互斥的选项，multiSelect 为 true 时可多选\n"
            + "- 用户总能输入自定义的回答，不需要提供“其他”选项\n"
            + "- 推荐某个选项时，把它放在第一位，并在选项文字末尾加上“（推荐）”\n"
            + "- 必须单独调用，不能与其他工具同时调用；调用后本轮回复结束，等用户回答后再继续";

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 未开启时不提供（配置有默认值，不为空）；子 Agent 不提供：子会话只读，同步执行时也不能停下父回复等待用户。
        // 与 ZCode（subagent 默认禁用 AskUserQuestion）、DSH（拒绝运行中仍归属父 Agent 的子级提问，未决问题写进最终结果）一致：
        // 需要用户决定时写进子 Agent 的结果，由根会话提问
        // 全局未开启、或 Agent 关闭了向用户提问时同样不提供
        if (!aiProperties.getSession().getTool().getAskQuestionEnabled() || context.getDepth() > 0
                || (context.getAgent() != null && Boolean.FALSE.equals(context.getAgent().getAskQuestionEnabled()))) {
            return Collections.emptyList();
        }
        // 每轮一个库工具实例：handler 闭包捕获本轮的工具上下文
        AskUserQuestionTool tool = AskUserQuestionTool.builder()
                .questionHandler(questions -> handleQuestions(context, questions)).build();
        // 改名、中文描述、去掉 answers 参数，包装成 ask_question
        ToolCallback delegate = ToolCallbacks.from(tool)[0];
        ToolDefinition definition = ToolDefinition.builder().name(NAME).description(DESCRIPTION)
                .inputSchema(buildInputSchema(delegate.getToolDefinition().inputSchema())).build();
        context.getToolTitles().put(NAME, TITLE);
        return Collections.singletonList(new AskQuestionToolCallback(delegate, definition, context));
    }

    /**
     * 登记提问：校验预算 → 写入分块的结构化数据 → 标记待回答 → 返回空答案（库的答案校验允许空字符串）
     */
    private Map<String, String> handleQuestions(AiToolContext context, List<AskUserQuestionTool.Question> questions) {
        // 1. 原始调用：执行前已由调用方确认这批只有这一个 ask_question
        AssistantMessage.ToolCall toolCall = CollUtil.getFirst(context.getCurrentToolCalls().get());
        // 2. 预算校验：不通过时抛出，由工具循环把错误返回给模型
        List<AiSessionMessageDO.AskQuestion> askQuestions = buildQuestions(questions);
        // 3. 写入结构化数据（由记录器随分块保存；answers 为空即待回答），并标记本轮有待回答的提问。
        // OpenAI Responses 路由：连同之前已执行完的工具批次一并保存这批输出项，回答后续接时按原顺序回放
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId(toolCall.id()).setToolName(toolCall.name())
                .setArguments(toolCall.arguments()).setQuestions(askQuestions)
                .setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                        context.getCompletedResponsesItems().get(), context.getCurrentOutputParts().get()));
        context.getToolCallData().set(new AiSessionMessageDO.ToolCall().setAsk(ask));
        context.getAskPending().set(true);
        // 4. 空答案：真正的回答在用户提交后，作为原 tool call 的结果续接
        Map<String, String> answers = new LinkedHashMap<>();
        questions.forEach(question -> answers.put(question.question(), ""));
        return answers;
    }

    /**
     * 转换题目并校验预算：题数、选项数，题目、标签、选项的长度
     */
    static List<AiSessionMessageDO.AskQuestion> buildQuestions(List<AskUserQuestionTool.Question> questions) {
        // 1. 校验题数
        if (CollUtil.isEmpty(questions) || questions.size() > QUESTION_MAX_COUNT) {
            throw new IllegalArgumentException("每次提问 1-" + QUESTION_MAX_COUNT + " 个问题");
        }
        List<AiSessionMessageDO.AskQuestion> result = new ArrayList<>(questions.size());
        for (AskUserQuestionTool.Question question : questions) {
            // 2.1 校验题目、标签的长度，以及选项数
            checkLength(question.question(), QUESTION_MAX_LENGTH, "问题");
            checkLength(question.header(), HEADER_MAX_LENGTH, "标签 header");
            if (question.options() == null || question.options().size() < OPTION_MIN_COUNT
                    || question.options().size() > OPTION_MAX_COUNT) {
                throw new IllegalArgumentException("每个问题需要 " + OPTION_MIN_COUNT + "-" + OPTION_MAX_COUNT + " 个选项");
            }
            // 2.2 转换选项：校验长度，同一题的 label 不能重复（用户按 label 作答）
            List<AiSessionMessageDO.AskOption> options = new ArrayList<>(question.options().size());
            Set<String> labels = new HashSet<>();
            for (AskUserQuestionTool.Question.Option option : question.options()) {
                checkLength(option.label(), LABEL_MAX_LENGTH, "选项 label");
                checkLength(option.description(), DESCRIPTION_MAX_LENGTH, "选项 description");
                if (!labels.add(option.label())) {
                    throw new IllegalArgumentException("同一问题的选项 label 不能重复：" + option.label());
                }
                options.add(new AiSessionMessageDO.AskOption(option.label(), option.description()));
            }
            // 2.3 转换题目
            result.add(new AiSessionMessageDO.AskQuestion(question.question(), question.header(), options,
                    Boolean.TRUE.equals(question.multiSelect())));
        }
        return result;
    }

    /**
     * 校验模型给出的文字长度，超出时抛出，由工具循环把错误返回给模型
     *
     * @param text      文字
     * @param maxLength 长度上限
     * @param field     字段名，用于错误提示
     */
    private static void checkLength(String text, int maxLength, String field) {
        if (StrUtil.length(text) > maxLength) {
            throw new IllegalArgumentException(field + "不能超过 " + maxLength + " 个字符");
        }
    }

    /**
     * 去掉库 schema 中的 answers 参数：答案由用户提交，不由模型填写
     */
    static String buildInputSchema(String inputSchema) {
        // 1. 不是 JSON 对象：原样返回
        JsonNode schema = JsonUtils.parseTree(inputSchema);
        if (!(schema instanceof ObjectNode)) {
            return inputSchema;
        }
        // 2. 从 properties 中去掉 answers
        JsonNode properties = schema.get("properties");
        if (properties instanceof ObjectNode) {
            ((ObjectNode) properties).remove("answers");
        }
        // 3. 从 required 中去掉 answers
        JsonNode required = schema.get("required");
        if (required instanceof ArrayNode) {
            ArrayNode filtered = JsonNodeFactory.instance.arrayNode();
            required.forEach(item -> {
                if (!"answers".equals(item.asText())) {
                    filtered.add(item);
                }
            });
            ((ObjectNode) schema).set("required", filtered);
        }
        return JsonUtils.toJsonString(schema);
    }

    /**
     * ask_question 工具回调：改名、中文描述、去掉 answers 参数；只在单独调用时交给库工具登记提问
     */
    @RequiredArgsConstructor
    private static class AskQuestionToolCallback implements ToolCallback {

        /**
         * 库工具的回调：解析、校验入参，并调用 handler 登记提问
         */
        private final ToolCallback delegate;
        /**
         * 对模型暴露的定义：ask_question、中文描述、去掉 answers 的入参 schema
         */
        private final ToolDefinition definition;
        /**
         * 本轮回复的工具上下文：取本批原始调用，判断是否已登记提问
         */
        private final AiToolContext context;

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            // 1.1 拿不到原始调用（例如模型不经 ChatClient 的工具循环）：无法续接，不登记
            List<AssistantMessage.ToolCall> toolCalls = context.getCurrentToolCalls().get();
            if (CollUtil.isEmpty(toolCalls)) {
                return NO_TOOL_CALL_RESULT;
            }
            // 1.2 同批还有其他调用：不登记，返回须单独调用；同批其他工具照常执行
            AssistantMessage.ToolCall toolCall = toolCalls.get(0);
            if (toolCalls.size() > 1 || !NAME.equals(toolCall.name()) || StrUtil.isBlank(toolCall.id())) {
                return MIXED_CALL_RESULT;
            }
            // 1.3 已登记过提问（同一回复内再次提问）：不重复登记
            if (context.isAskPending()) {
                return MIXED_CALL_RESULT;
            }
            // 1.4 原始入参超出预算：续接时需要原样回放，不登记
            if (StrUtil.length(toolCall.arguments()) > ARGUMENTS_MAX_LENGTH) {
                return "提问内容过长（超过 " + ARGUMENTS_MAX_LENGTH + " 个字符），请精简问题与选项后再单独调用 ask_question。";
            }
            // 2. 交给库工具：解析与校验题目，handler 登记提问；返回值只是占位，本轮随即结束
            if (toolContext != null) {
                delegate.call(toolInput, toolContext);
            } else {
                delegate.call(toolInput);
            }
            return PENDING_RESULT;
        }

    }

}
