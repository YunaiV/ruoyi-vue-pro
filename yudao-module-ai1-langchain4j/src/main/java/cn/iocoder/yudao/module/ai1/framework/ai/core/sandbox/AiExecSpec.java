package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import cn.hutool.core.util.StrUtil;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 命令执行参数：创建后不可修改
 *
 * @author 芋道源码
 */
@EqualsAndHashCode
@ToString
public final class AiExecSpec {

    /**
     * 默认超时时间，单位：毫秒
     */
    public static final long DEFAULT_TIMEOUT_MILLIS = 120_000;
    /**
     * 超时时间上限，单位：毫秒
     */
    public static final long MAX_TIMEOUT_MILLIS = 600_000;

    /**
     * Shell 命令
     */
    private final String command;
    /**
     * 超时时间，单位：毫秒；小于等于 0 时使用默认值，超过上限时取上限
     */
    private final long timeoutMillis;
    /**
     * 环境变量，只读
     */
    private final Map<String, String> env;

    public AiExecSpec(String command, long timeoutMillis, Map<String, String> env) {
        if (StrUtil.isBlank(command)) {
            throw new IllegalArgumentException("command 不能为空");
        }
        this.command = command;
        this.timeoutMillis = timeoutMillis > 0 ? Math.min(timeoutMillis, MAX_TIMEOUT_MILLIS) : DEFAULT_TIMEOUT_MILLIS;
        this.env = env != null ? Collections.unmodifiableMap(new LinkedHashMap<>(env)) : Collections.emptyMap();
    }

    public static AiExecSpec of(String command) {
        return new AiExecSpec(command, DEFAULT_TIMEOUT_MILLIS, Collections.emptyMap());
    }

    public String command() {
        return command;
    }

    public long timeoutMillis() {
        return timeoutMillis;
    }

    public Map<String, String> env() {
        return env;
    }

}
