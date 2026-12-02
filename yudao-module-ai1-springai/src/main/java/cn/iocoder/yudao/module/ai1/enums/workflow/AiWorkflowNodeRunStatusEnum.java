package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：有没可能，相同的值，编号尽量一致；
/**
 * AI 工作流节点运行状态的枚举
 *
 * 值与 {@link AiWorkflowRunStatusEnum} 不同，见其说明
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowNodeRunStatusEnum implements ArrayValuable<Integer> {

    RUNNING(10, "运行中"),
    SUCCESS(20, "成功"),
    FAILED(30, "失败"),
    /**
     * 未执行：没有执行到的节点目前不写节点运行，暂未使用
     */
    NOT_EXECUTED(40, "未执行"),
    CANCELED(50, "已取消"),
    /**
     * 等待确认：人工确认节点挂起时使用，暂未使用
     */
    WAITING(60, "等待确认");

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
