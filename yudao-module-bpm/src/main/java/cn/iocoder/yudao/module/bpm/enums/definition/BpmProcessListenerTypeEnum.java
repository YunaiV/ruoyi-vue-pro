package cn.iocoder.yudao.module.bpm.enums.definition;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * BPM 流程监听器的类型
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum BpmProcessListenerTypeEnum implements ArrayValuable<String> {

    EXECUTION("execution", "执行监听器"),
    TASK("task", "任务执行器");

    public static final String[] ARRAYS = Arrays.stream(values()).map(BpmProcessListenerTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
