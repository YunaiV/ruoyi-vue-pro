package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 工作流运行状态的枚举
 *
 * 与 {@link AiWorkflowNodeRunStatusEnum} 分开定义：运行没有「未执行」，两者已取消、等待确认的值不同（运行 40、50，节点 50、60），
 * 值已经写入 ai1_workflow_run.status 并作为接口字段返回，合并为一套需要同时迁移数据与前端，暂不合并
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
     * 等待确认：人工确认节点挂起时使用，暂未使用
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
