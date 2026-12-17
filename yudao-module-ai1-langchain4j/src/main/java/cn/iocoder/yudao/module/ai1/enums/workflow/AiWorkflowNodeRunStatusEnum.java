package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 工作流节点运行状态的枚举
 *
 * 与 {@link AiWorkflowRunStatusEnum} 含义相同的状态取相同的值（10 ~ 50）；60 未执行只有节点有
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowNodeRunStatusEnum implements ArrayValuable<Integer> {

    RUNNING(10, "运行中"),
    SUCCESS(20, "成功"),
    FAILED(30, "失败"),
    CANCELED(40, "已取消"),
    /**
     * 等待确认：执行到人工确认节点时挂起，提交确认后继续
     */
    WAITING(50, "等待确认"),
    /**
     * 未执行：没有执行到的节点目前不写节点运行，暂未使用
     */
    NOT_EXECUTED(60, "未执行");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiWorkflowNodeRunStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
