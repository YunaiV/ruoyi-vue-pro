package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import cn.hutool.core.util.StrUtil;

import java.util.Map;

/**
 * 命令执行参数
 *
 * @param command       Shell 命令
 * @param timeoutMillis 超时时间，单位：毫秒；小于等于 0 时使用默认值，超过上限时取上限
 * @param env           环境变量
 * @author 芋道源码
 */
public record AiExecSpec(String command, long timeoutMillis, Map<String, String> env) {

    /**
     * 默认超时时间，单位：毫秒
     */
    public static final long DEFAULT_TIMEOUT_MILLIS = 120_000;
    /**
     * 超时时间上限，单位：毫秒
     */
    public static final long MAX_TIMEOUT_MILLIS = 600_000;

    public AiExecSpec {
        if (StrUtil.isBlank(command)) {
            throw new IllegalArgumentException("command 不能为空");
        }
        if (timeoutMillis <= 0) {
            timeoutMillis = DEFAULT_TIMEOUT_MILLIS;
        }
        timeoutMillis = Math.min(timeoutMillis, MAX_TIMEOUT_MILLIS);
        env = env != null ? Map.copyOf(env) : Map.of();
    }

    public static AiExecSpec of(String command) {
        return new AiExecSpec(command, DEFAULT_TIMEOUT_MILLIS, Map.of());
    }

}
