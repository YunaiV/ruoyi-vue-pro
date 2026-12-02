package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：40、60 要不先枚举起来？
/**
 * AI 工作流节点运行状态的枚举
 *
 * 40 不使用（没有执行到的节点不写记录）；60 等待确认属于人工确认节点，暂未使用
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowNodeRunStatusEnum implements ArrayValuable<Integer> {

    RUNNING(10, "运行中"),
    SUCCESS(20, "成功"),
    FAILED(30, "失败"),
    CANCELED(50, "已取消");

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
