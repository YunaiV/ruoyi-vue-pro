package cn.iocoder.yudao.module.ai1.tool.todo;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageTodoStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.tool.AiHarnessNativeTool;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolExecutionException;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.builtin.TodoTools;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 任务清单：使用 AgentScope 原生的 todo_write（状态在本次回复的 AgentState 里），平台只做开关、业务预算与分块映射
 *
 * 1. 每次调用提交完整清单，覆盖上一次；清单快照随本次 tool 分块保存，前端展示当前回复里最新的一份
 * 2. 只在本轮回复内有效：框架状态每条回复新建，不跨轮保存
 * 3. 原生清单没有 activeForm（进行中的描述），分块里取 content；结构校验（状态取值、in_progress 数量）由原生工具负责，
 *    业务预算（条数、单条长度、总长度）在执行前检查
 *
 * @author 芋道源码
 */
@Component
public class AiTodoWriteNativeTool implements AiHarnessNativeTool {

    /**
     * 工具名：原生与平台同名
     */
    public static final String NAME = "todo_write";
    /**
     * 工具标题
     */
    public static final String TITLE = "更新任务";
    /**
     * 原生 todo_write 的定义：与 HarnessAgent 注册的同一实现，名称、描述、入参结构随请求发给模型，用于估算工具定义的占用
     */
    public static final AgentTool DEFINITION = buildDefinition();

    /**
     * 事项数上限
     */
    static final int TODO_MAX_COUNT = 20;
    /**
     * 单条 content 的长度上限
     */
    static final int TEXT_MAX_LENGTH = 200;
    /**
     * 整份清单的文字总长上限：content 与 activeForm 合计，与分块保存的内容一致
     */
    static final int TOTAL_MAX_LENGTH = 4000;

    @Resource
    private YudaoAiProperties aiProperties;

    /**
     * 本次回复是否启用任务清单：全局开启，且 Agent 没有关闭
     */
    public boolean isEnabled(AiToolContext context) {
        return aiProperties.getSession().getTool().getTaskEnabled()
                && (context.getAgent() == null || !Boolean.FALSE.equals(context.getAgent().getTaskEnabled()));
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDisplayName() {
        return NAME;
    }

    @Override
    public String getTitle() {
        return TITLE;
    }

    @Override
    public void beforeCall(Map<String, Object> input, AiToolContext context) {
        // 1. 校验业务预算：不通过时把原因返回给模型，不执行原生工具
        List<AiSessionMessageDO.Todo> todos;
        try {
            todos = buildTodos(input);
        } catch (IllegalArgumentException exception) {
            throw new AiToolExecutionException(exception.getMessage(), exception);
        }
        // 2. 清单快照：由记录器随本次 tool 分块保存；原生工具执行失败时由记录器丢弃
        context.getToolCallData().set(new AiSessionMessageDO.ToolCall().setTodos(todos));
    }

    /**
     * 从原生 {@link TodoTools} 取 todo_write 的定义：与框架注册时一样解析注解，不另外维护一份描述与入参结构
     */
    private static AgentTool buildDefinition() {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new TodoTools());
        return toolkit.getTool(NAME);
    }

    /**
     * 原生入参转换为分块的清单，并检查业务预算：条数、单条长度、总长度
     *
     * @param input 原生 todo_write 的入参：todos 数组，每项 content、status（空为 pending）、priority
     * @return 清单
     */
    static List<AiSessionMessageDO.Todo> buildTodos(Map<String, Object> input) {
        // 1. 解析入参、校验条数
        Object todos = input != null ? input.get("todos") : null;
        if (!(todos instanceof List)) {
            throw new IllegalArgumentException("todos 不能为空，且必须是数组");
        }
        List<?> items = (List<?>) todos;
        if (items.size() > TODO_MAX_COUNT) {
            throw new IllegalArgumentException("任务最多 " + TODO_MAX_COUNT + " 项");
        }
        // 2. 逐项转换并校验长度；状态取值不合法的留给原生工具拒绝
        List<AiSessionMessageDO.Todo> result = new ArrayList<>(items.size());
        int total = 0;
        for (Object item : items) {
            Map<?, ?> todo = item instanceof Map ? (Map<?, ?>) item : null;
            String content = todo != null && todo.get("content") instanceof String ? (String) todo.get("content") : null;
            String status = todo != null && todo.get("status") instanceof String ? StrUtil.trim((String) todo.get("status")) : null;
            if (StrUtil.isBlank(content)) {
                throw new IllegalArgumentException("每一项的 content 不能为空");
            }
            if (StrUtil.length(content) > TEXT_MAX_LENGTH) {
                throw new IllegalArgumentException("content 不能超过 " + TEXT_MAX_LENGTH + " 个字符");
            }
            if (StrUtil.isBlank(status)) {
                status = AiSessionMessageTodoStatusEnum.PENDING.getStatus();
            }
            if (!ArrayUtil.contains(AiSessionMessageTodoStatusEnum.ARRAYS, status)) {
                throw new IllegalArgumentException("status 只能是 pending、in_progress、completed");
            }
            total += StrUtil.length(content) * 2;
            result.add(new AiSessionMessageDO.Todo(content, content, status));
        }
        // 3. 校验总长
        if (total > TOTAL_MAX_LENGTH) {
            throw new IllegalArgumentException("任务的文字总长不能超过 " + TOTAL_MAX_LENGTH + " 个字符");
        }
        return result;
    }

}
