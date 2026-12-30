package cn.iocoder.yudao.module.ai.tool.ask;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolExecutionException;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 向用户提问的工具提供者：提供 ask_question，题目结构、入参 schema 与校验由本类实现
 *
 * 1. 不阻塞会话 worker：只登记提问，由 AiSessionAgentMiddleware 在这批工具结束后、下一次模型请求之前结束本轮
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
     * 题目数上限
     */
    static final int QUESTION_MAX_COUNT = 4;
    /**
     * 单题选项数的下限、上限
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

    /**
     * 入参 schema：答案由用户提交，不由模型填写，所以没有 answers 参数
     */
    static final String INPUT_SCHEMA = "{\"type\":\"object\",\"properties\":{\"questions\":{\"type\":\"array\",\"minItems\":1,\"maxItems\":4,\"items\":{\"type\":\"object\",\"properties\":{\"question\":{\"type\":\"string\"},\"header\":{\"type\":\"string\"},\"options\":{\"type\":\"array\",\"minItems\":2,\"maxItems\":4,\"items\":{\"type\":\"object\",\"properties\":{\"label\":{\"type\":\"string\"},\"description\":{\"type\":\"string\"}},\"required\":[\"label\",\"description\"],\"additionalProperties\":false}},\"multiSelect\":{\"type\":\"boolean\"}},\"required\":[\"question\",\"header\",\"options\",\"multiSelect\"],\"additionalProperties\":false}}},\"required\":[\"questions\"],\"additionalProperties\":false}";

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public List<AiToolCallback> getToolCallbacks(AiToolContext context) {
        // 未开启时不提供（配置有默认值，不为空）；子 Agent 不提供：子会话只读，同步执行时也不能停下父回复等待用户。
        // 与 ZCode（subagent 默认禁用 AskUserQuestion）、DSH（拒绝运行中仍归属父 Agent 的子级提问，未决问题写进最终结果）一致：
        // 需要用户决定时写进子 Agent 的结果，由根会话提问
        // 全局未开启、或 Agent 关闭了向用户提问时同样不提供
        if (!aiProperties.getSession().getTool().getAskQuestionEnabled() || context.getDepth() > 0
                || (context.getAgent() != null && Boolean.FALSE.equals(context.getAgent().getAskQuestionEnabled()))) {
            return Collections.emptyList();
        }
        context.getToolTitles().put(NAME, TITLE);
        return Collections.singletonList(new AskQuestionToolCallback(context));
    }

    /**
     * 解析题目并校验：必填、题数、选项数，题目、标签、选项的长度
     *
     * @param toolInput 工具入参 JSON
     * @return 题目列表
     */
    static List<AiSessionMessageDO.AskQuestion> buildQuestions(String toolInput) {
        // 1. 解析入参、校验题数
        JsonNode input = JsonUtils.parseTreeQuietly(toolInput);
        JsonNode questions = input != null ? input.get("questions") : null;
        if (questions == null || !questions.isArray() || questions.isEmpty() || questions.size() > QUESTION_MAX_COUNT) {
            throw new IllegalArgumentException("每次提问 1-" + QUESTION_MAX_COUNT + " 个问题");
        }
        List<AiSessionMessageDO.AskQuestion> result = new ArrayList<>(questions.size());
        for (JsonNode question : questions) {
            // 2.1 校验题目、标签的必填与长度，以及选项数
            String text = JsonUtils.getText(question, "question");
            String header = JsonUtils.getText(question, "header");
            if (StrUtil.hasBlank(text, header)) {
                throw new IllegalArgumentException("每个问题的 question、header 不能为空");
            }
            checkLength(text, QUESTION_MAX_LENGTH, "问题");
            checkLength(header, HEADER_MAX_LENGTH, "标签 header");
            JsonNode optionNodes = question.get("options");
            if (optionNodes == null || !optionNodes.isArray() || optionNodes.size() < OPTION_MIN_COUNT
                    || optionNodes.size() > OPTION_MAX_COUNT) {
                throw new IllegalArgumentException("每个问题需要 " + OPTION_MIN_COUNT + "-" + OPTION_MAX_COUNT + " 个选项");
            }
            // 2.2 转换选项：校验必填与长度，同一题的 label 不能重复（用户按 label 作答）
            List<AiSessionMessageDO.AskOption> options = new ArrayList<>(optionNodes.size());
            Set<String> labels = new HashSet<>();
            for (JsonNode option : optionNodes) {
                String label = JsonUtils.getText(option, "label");
                String description = JsonUtils.getText(option, "description");
                if (StrUtil.isBlank(label)) {
                    throw new IllegalArgumentException("选项 label 不能为空");
                }
                checkLength(label, LABEL_MAX_LENGTH, "选项 label");
                checkLength(description, DESCRIPTION_MAX_LENGTH, "选项 description");
                if (!labels.add(label)) {
                    throw new IllegalArgumentException("同一问题的选项 label 不能重复：" + label);
                }
                options.add(new AiSessionMessageDO.AskOption(label, description));
            }
            // 2.3 转换题目
            JsonNode multiSelect = question.get("multiSelect");
            result.add(new AiSessionMessageDO.AskQuestion(text, header, options,
                    multiSelect != null && multiSelect.asBoolean()));
        }
        return result;
    }

    /**
     * 校验模型给出的文字长度，超出时抛出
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
     * 模型给出的原始入参：没有入参时按空对象处理
     */
    static String getArguments(ToolExecutionRequest toolCall) {
        return StrUtil.blankToDefault(toolCall.arguments(), "{}");
    }

    /**
     * ask_question 工具回调：只在单独调用时登记提问
     */
    @RequiredArgsConstructor
    private static class AskQuestionToolCallback implements AiToolCallback {

        /**
         * 工具定义：名称、描述与入参 Schema
         */
        private static final AiToolDefinition DEFINITION = AiToolDefinition.builder().name(NAME)
                .description(DESCRIPTION).inputSchema(INPUT_SCHEMA).build();

        /**
         * 本轮回复的工具上下文：取本批原始调用，判断是否已登记提问
         */
        private final AiToolContext context;

        @Override
        public AiToolDefinition getToolDefinition() {
            return DEFINITION;
        }

        @Override
        public String call(String toolInput) {
            // 1.1 拿不到原始调用：无法续接，不登记
            List<ToolExecutionRequest> toolCalls = context.getCurrentToolCalls().get();
            if (CollUtil.isEmpty(toolCalls)) {
                return NO_TOOL_CALL_RESULT;
            }
            // 1.2 同批还有其他调用：不登记，返回须单独调用；同批其他工具照常执行
            ToolExecutionRequest toolCall = toolCalls.get(0);
            if (toolCalls.size() > 1 || !NAME.equals(toolCall.name()) || StrUtil.isBlank(toolCall.id())) {
                return MIXED_CALL_RESULT;
            }
            // 1.3 已登记过提问（同一回复内再次提问）：不重复登记
            if (context.isAskPending()) {
                return MIXED_CALL_RESULT;
            }
            // 1.4 原始入参超出预算：续接时需要原样回放，不登记
            String arguments = getArguments(toolCall);
            if (StrUtil.length(arguments) > ARGUMENTS_MAX_LENGTH) {
                return "提问内容过长（超过 " + ARGUMENTS_MAX_LENGTH + " 个字符），请精简问题与选项后再单独调用 ask_question。";
            }
            // 2. 解析并校验题目：不通过时把原因返回给模型
            List<AiSessionMessageDO.AskQuestion> questions;
            try {
                questions = buildQuestions(toolInput);
            } catch (IllegalArgumentException exception) {
                throw new AiToolExecutionException(exception.getMessage(), exception);
            }
            // 3. 写入结构化数据（由记录器随分块保存；answers 为空即待回答），并标记本轮有待回答的提问
            // OpenAI Responses 路由：连同之前已执行完的工具批次一并保存这批输出项，回答后续接时按原顺序回放
            AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId(toolCall.id())
                    .setToolName(toolCall.name()).setArguments(arguments).setQuestions(questions)
                    .setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                            context.getCompletedResponsesItems().get(), context.getCurrentOutputItems().get()));
            context.getToolCallData().set(new AiSessionMessageDO.ToolCall().setAsk(ask));
            context.getAskPending().set(true);
            // 4. 返回值只是占位：本轮随即结束，真正的回答在用户提交后，作为原 tool call 的结果续接
            return PENDING_RESULT;
        }

    }

}
