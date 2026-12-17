package cn.iocoder.yudao.module.ai1.enums.session;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：应该是 task 了，看看 spring ai utils 有没提供噢；
/**
 * AI 会话消息中 todo_write 任务项状态的枚举
 *
 * 取值与自有 Agent Utils 的 TodoWriteTool.Todos.Status 的枚举名一致，按字符串保存
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionMessageTodoStatusEnum implements ArrayValuable<String> {

    PENDING("pending", "待处理"),
    IN_PROGRESS("in_progress", "进行中"),
    COMPLETED("completed", "已完成");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiSessionMessageTodoStatusEnum::getStatus).toArray(String[]::new);

    /**
     * 状态
     */
    private final String status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
