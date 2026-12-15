package cn.iocoder.yudao.module.ai1.enums.sandbox;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 沙箱实例状态的枚举
 *
 * 1. 初始化：首次启动，或在原实例上重建；结果不明时保留，由同一会话的下一次执行接管核对
 * 2. 使用中：已有容器可用，包含正在执行和执行结束后等待复用；是否在执行由会话的执行状态判断，不由本状态判断
 * 3. 已回收：没有容器，container_id 为空；下一次执行在原实例上重新初始化，挂回原目录
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSandboxInstanceStatusEnum implements ArrayValuable<Integer> {

    INITIALIZING(1, "初始化"),
    ACTIVE(2, "使用中"),
    RECYCLED(3, "已回收");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiSandboxInstanceStatusEnum::getStatus).toArray(Integer[]::new);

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

    public static AiSandboxInstanceStatusEnum valueOf(Integer status) {
        return ArrayUtil.firstMatch(item -> item.getStatus().equals(status), values());
    }

}
