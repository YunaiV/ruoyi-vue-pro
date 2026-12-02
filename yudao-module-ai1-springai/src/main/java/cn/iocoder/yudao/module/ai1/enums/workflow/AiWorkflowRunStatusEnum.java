package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：50 要不写下；另外 /Users/yunai/Java/yudao-agent-report-new/ruoyi-vue-pro/yudao-module-ai1-springai/src/main/java/cn/iocoder/yudao/module/ai1/enums/workflow/AiWorkflowRunStatusEnum.java
///Users/yunai/Java/yudao-agent-report-new/ruoyi-vue-pro/yudao-module-ai1-springai/src/main/java/cn/iocoder/yudao/module/ai1/enums/workflow/AiWorkflowNodeRunStatusEnum.java 是不是一套字段就好了！
/**
 * AI 工作流运行状态的枚举
 *
 * 50 等待确认属于人工确认节点，暂未使用
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowRunStatusEnum implements ArrayValuable<Integer> {

    RUNNING(10, "运行中"),
    SUCCESS(20, "成功"),
    FAILED(30, "失败"),
    CANCELED(40, "已取消");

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
