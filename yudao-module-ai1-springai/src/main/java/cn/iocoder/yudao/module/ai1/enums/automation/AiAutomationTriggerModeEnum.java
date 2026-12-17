package cn.iocoder.yudao.module.ai1.enums.automation;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 定时任务触发方式的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiAutomationTriggerModeEnum implements ArrayValuable<Integer> {

    CRON(1, "定时触发"), // 调度 Job 按 Cron 触发
    MANUAL(2, "手动执行"); // 用户点击「立即执行」

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiAutomationTriggerModeEnum::getMode).toArray(Integer[]::new);

    /**
     * 方式
     */
    private final Integer mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
