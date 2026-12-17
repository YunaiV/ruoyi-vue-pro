package cn.iocoder.yudao.module.ai1.enums.automation;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 定时任务执行状态的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiAutomationLogStatusEnum implements ArrayValuable<Integer> {

    RUNNING(0, "执行中"),
    SUCCESS(20, "成功"), // 工作流运行到人工确认节点时也记为成功
    FAILED(30, "失败");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiAutomationLogStatusEnum::getStatus).toArray(Integer[]::new);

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

    public static AiAutomationLogStatusEnum valueOf(Integer status) {
        return ArrayUtil.firstMatch(item -> item.getStatus().equals(status), values());
    }

}
