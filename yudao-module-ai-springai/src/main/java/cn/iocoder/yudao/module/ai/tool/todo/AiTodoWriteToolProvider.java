package cn.iocoder.yudao.module.ai.tool.todo;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springaicommunity.agent.tools.TodoWriteTool;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 任务清单的工具提供者：复用自有 Agent Utils 的 {@link TodoWriteTool}（清单结构、状态与校验），提供 todo_write
 *
 * 1. 每次调用提交完整清单，覆盖上一次；清单快照随本次 tool 分块保存，前端展示当前回复里最新的一份
 * 2. 只在本轮回复内有效，不跨轮保存；业务预算（条数、长度）在库的校验之后检查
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
     * 更新成功的返回值，与库的返回语义一致
     */
    static final String SUCCESS_RESULT = "任务已更新。请继续按任务清单推进，并及时更新各事项的状态。";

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
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 全局未开启、或 Agent 关闭了任务时不提供（全局配置有默认值，不为空）
        if (!aiProperties.getSession().getTool().getTaskEnabled()
                || (context.getAgent() != null && Boolean.FALSE.equals(context.getAgent().getTaskEnabled()))) {
            return Collections.emptyList();
        }
        // 每轮一个库工具实例：handler 闭包捕获本轮的工具上下文
        TodoWriteTool tool = TodoWriteTool.builder()
                .todoEventHandler(todos -> handleTodos(context, todos)).build();
        // 改名、中文描述，包装成 todo_write；入参 schema 沿用库工具
        ToolCallback delegate = ToolCallbacks.from(tool)[0];
        ToolDefinition definition = ToolDefinition.builder().name(NAME).description(DESCRIPTION)
                .inputSchema(delegate.getToolDefinition().inputSchema()).build();
        context.getToolTitles().put(NAME, TITLE);
        return Collections.singletonList(new TodoWriteToolCallback(delegate, definition));
    }

    /**
     * 登记清单：库已校验必填与 in_progress 数量 → 校验业务预算 → 写入分块的结构化数据（由记录器随分块保存）
     */
    private void handleTodos(AiToolContext context, TodoWriteTool.Todos todos) {
        // 1. 转换并校验业务预算：不通过时抛出，由工具循环把错误返回给模型
        List<AiSessionMessageDO.Todo> items = buildTodos(todos);
        // 2. 写入结构化数据：由记录器随本次 tool 分块保存
        context.getToolCallData().set(new AiSessionMessageDO.ToolCall().setTodos(items));
    }

    /**
     * 转换清单并校验预算：条数、单条长度、总长度
     */
    static List<AiSessionMessageDO.Todo> buildTodos(TodoWriteTool.Todos todos) {
        // 1. 校验条数
        List<TodoWriteTool.Todos.TodoItem> items = todos != null ? CollUtil.emptyIfNull(todos.todos()) : Collections.emptyList();
        if (items.size() > TODO_MAX_COUNT) {
            throw new IllegalArgumentException("任务最多 " + TODO_MAX_COUNT + " 项");
        }
        List<AiSessionMessageDO.Todo> result = new ArrayList<>(items.size());
        int total = 0;
        // 2. 逐项校验长度并转换；状态取库枚举名，即 AiSessionMessageTodoStatusEnum 的取值
        for (TodoWriteTool.Todos.TodoItem item : items) {
            checkLength(item.content(), "content");
            checkLength(item.activeForm(), "activeForm");
            total += StrUtil.length(item.content()) + StrUtil.length(item.activeForm());
            result.add(new AiSessionMessageDO.Todo(item.content(), item.activeForm(), item.status().name()));
        }
        // 3. 校验总长
        if (total > TOTAL_MAX_LENGTH) {
            throw new IllegalArgumentException("任务的文字总长不能超过 " + TOTAL_MAX_LENGTH + " 个字符");
        }
        return result;
    }

    /**
     * 校验单条文字的长度，超出时抛出，由工具循环把错误返回给模型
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
     * todo_write 工具回调：改名、中文描述与返回值；入参 schema、解析与校验沿用库工具
     */
    @RequiredArgsConstructor
    private static class TodoWriteToolCallback implements ToolCallback {

        /**
         * 库工具的回调：解析、校验入参，并调用 handler 登记清单
         */
        private final ToolCallback delegate;
        /**
         * 对模型暴露的定义：todo_write、中文描述、库工具的入参 schema
         */
        private final ToolDefinition definition;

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
            // 1. 交给库工具：解析与校验清单，handler 登记清单；校验失败时抛出，由工具循环返回给模型
            if (toolContext != null) {
                delegate.call(toolInput, toolContext);
            } else {
                delegate.call(toolInput);
            }
            // 2. 返回中文结果
            return SUCCESS_RESULT;
        }

    }

}
