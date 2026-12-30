package cn.iocoder.yudao.module.ai.tool.todo;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageTodoStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolExecutionException;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 任务清单的工具提供者：提供 todo_write，清单结构、状态与校验由本类实现
 *
 * 1. 每次调用提交完整清单，覆盖上一次；清单快照随本次 tool 分块保存，前端展示当前回复里最新的一份
 * 2. 只在本轮回复内有效，不跨轮保存；业务预算（条数、长度）在结构校验之后检查
 *
 * @author 芋道源码
 */
@Component
public class AiTodoWriteToolProvider implements AiToolProvider {

    /**
     * 工具名
     */
    public static final String NAME = "todo_write";
    /**
     * 工具标题
     */
    public static final String TITLE = "更新任务";

    /**
     * 事项数上限
     */
    static final int TODO_MAX_COUNT = 20;
    /**
     * 单条 content、activeForm 的长度上限
     */
    static final int TEXT_MAX_LENGTH = 200;
    /**
     * 整份清单的文字总长上限
     */
    static final int TOTAL_MAX_LENGTH = 4000;

    /**
     * 更新成功的返回值
     */
    static final String SUCCESS_RESULT = "任务已更新。请继续按任务清单推进，并及时更新各事项的状态。";

    /**
     * 入参 schema：完整清单，每项必填 content、activeForm、status
     */
    static final String INPUT_SCHEMA = "{\"type\":\"object\",\"properties\":{\"todos\":{\"type\":\"array\",\"items\":{\"type\":\"object\",\"properties\":{\"content\":{\"type\":\"string\",\"minLength\":1},\"activeForm\":{\"type\":\"string\",\"minLength\":1},\"status\":{\"type\":\"string\",\"enum\":[\"pending\",\"in_progress\",\"completed\"]}},\"required\":[\"content\",\"activeForm\",\"status\"],\"additionalProperties\":false}}},\"required\":[\"todos\"],\"additionalProperties\":false}";

    /**
     * 工具描述
     */
    private static final String DESCRIPTION = "创建并维护本次回复的任务清单，让用户看到进度。用于需要 3 步及以上的复杂任务，简单任务不要使用。\n"
            + "使用说明：\n"
            + "- 每次提交完整清单，覆盖上一次；每项包含 content（要做的事）、activeForm（进行中的描述）、status（pending、in_progress、completed）\n"
            + "- 同一时间最多一项 in_progress；开始一项前标记为 in_progress，完成后立即标记为 completed\n"
            + "- 最多 20 项，每项文字不超过 200 个字符";

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public List<AiToolCallback> getToolCallbacks(AiToolContext context) {
        // 全局未开启、或 Agent 关闭了任务时不提供（全局配置有默认值，不为空）
        if (!aiProperties.getSession().getTool().getTaskEnabled()
                || (context.getAgent() != null && Boolean.FALSE.equals(context.getAgent().getTaskEnabled()))) {
            return Collections.emptyList();
        }
        context.getToolTitles().put(NAME, TITLE);
        return Collections.singletonList(new TodoWriteToolCallback(context));
    }

    /**
     * 解析清单并校验：结构（必填、状态取值、in_progress 数量）→ 业务预算（条数、单条长度、总长度）
     *
     * @param toolInput 工具入参 JSON
     * @return 清单
     */
    static List<AiSessionMessageDO.Todo> buildTodos(String toolInput) {
        // 1. 解析入参、校验条数
        JsonNode input = JsonUtils.parseTreeQuietly(toolInput);
        JsonNode todos = input != null ? input.get("todos") : null;
        if (todos == null || !todos.isArray()) {
            throw new IllegalArgumentException("todos 不能为空，且必须是数组");
        }
        if (todos.size() > TODO_MAX_COUNT) {
            throw new IllegalArgumentException("任务最多 " + TODO_MAX_COUNT + " 项");
        }
        List<AiSessionMessageDO.Todo> result = new ArrayList<>(todos.size());
        int total = 0;
        int inProgressCount = 0;
        // 2. 逐项校验必填、状态与长度并转换
        for (JsonNode todo : todos) {
            String content = getText(todo, "content");
            String activeForm = getText(todo, "activeForm");
            String status = getText(todo, "status");
            if (StrUtil.hasBlank(content, activeForm)) {
                throw new IllegalArgumentException("每一项的 content、activeForm 不能为空");
            }
            if (!ArrayUtil.contains(AiSessionMessageTodoStatusEnum.ARRAYS, status)) {
                throw new IllegalArgumentException("status 只能是 pending、in_progress、completed");
            }
            if (AiSessionMessageTodoStatusEnum.IN_PROGRESS.getStatus().equals(status)) {
                inProgressCount++;
            }
            checkLength(content, "content");
            checkLength(activeForm, "activeForm");
            total += StrUtil.length(content) + StrUtil.length(activeForm);
            result.add(new AiSessionMessageDO.Todo(content, activeForm, status));
        }
        // 3. 校验 in_progress 数量与总长
        if (inProgressCount > 1) {
            throw new IllegalArgumentException("同一时间最多一项 in_progress");
        }
        if (total > TOTAL_MAX_LENGTH) {
            throw new IllegalArgumentException("任务的文字总长不能超过 " + TOTAL_MAX_LENGTH + " 个字符");
        }
        return result;
    }

    /**
     * 读取字符串字段；字段不存在或不是字符串时返回 null
     */
    private static String getText(JsonNode node, String field) {
        JsonNode value = node != null ? node.get(field) : null;
        return value != null && value.isTextual() ? value.asText() : null;
    }

    /**
     * 校验单条文字的长度，超出时抛出
     *
     * @param text  文字
     * @param field 字段名，用于错误提示
     */
    private static void checkLength(String text, String field) {
        if (StrUtil.length(text) > TEXT_MAX_LENGTH) {
            throw new IllegalArgumentException(field + " 不能超过 " + TEXT_MAX_LENGTH + " 个字符");
        }
    }

    /**
     * todo_write 工具回调：解析并校验清单，写入本次 tool 分块的结构化数据
     */
    @RequiredArgsConstructor
    private static class TodoWriteToolCallback implements AiToolCallback {

        /**
         * 工具定义：名称、描述与入参 Schema
         */
        private static final AiToolDefinition DEFINITION = AiToolDefinition.builder().name(NAME)
                .description(DESCRIPTION).inputSchema(INPUT_SCHEMA).build();

        /**
         * 本轮的工具上下文
         */
        private final AiToolContext context;

        @Override
        public AiToolDefinition getToolDefinition() {
            return DEFINITION;
        }

        @Override
        public String call(String toolInput) {
            // 1. 解析并校验清单：不通过时把原因返回给模型
            List<AiSessionMessageDO.Todo> todos;
            try {
                todos = buildTodos(toolInput);
            } catch (IllegalArgumentException exception) {
                throw new AiToolExecutionException(exception.getMessage(), exception);
            }
            // 2. 写入结构化数据：由记录器随本次 tool 分块保存
            context.getToolCallData().set(new AiSessionMessageDO.ToolCall().setTodos(todos));
            // 3. 返回中文结果
            return SUCCESS_RESULT;
        }

    }

}
