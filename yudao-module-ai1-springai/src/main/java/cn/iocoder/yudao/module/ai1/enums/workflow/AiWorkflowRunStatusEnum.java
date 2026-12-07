package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 工作流运行状态的枚举
 *
 * 与 {@link AiWorkflowNodeRunStatusEnum} 含义相同的状态取相同的值；分开定义是因为节点多一个「未执行」，并且两者分别校验各自的取值
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowRunStatusEnum implements ArrayValuable<Integer> {

    RUNNING(10, "运行中"),
    SUCCESS(20, "成功"),
    FAILED(30, "失败"),
    CANCELED(40, "已取消"),
    /**
     * 等待确认：执行到人工确认节点时挂起，提交确认后继续
     */
    WAITING(50, "等待确认");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiWorkflowRunStatusEnum::getStatus).toArray(Integer[]::new);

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

    public static boolean isRunning(Integer status) {
        return ObjUtil.equal(RUNNING.status, status);
    }

}
