package cn.iocoder.yudao.module.ai.tool.sandbox;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecBackend;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecSpec;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolDefinition;
import com.google.common.collect.ImmutableMap;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.PatternSyntaxException;

/**
 * 沙箱的命令执行工具：Bash、BashOutput、KillShell，命令经 {@link AiExecBackend} 在容器内或宿主机的会话目录执行
 *
 * 1. Bash：前台执行并等待结束（默认 2 分钟，最长 10 分钟），输出过长时截断；runInBackground 为 true 时后台启动，返回 bash_id
 * 2. BashOutput：读取后台命令自上次读取之后新增的输出，可按正则只保留匹配的行
 * 3. KillShell：结束后台命令
 * 4. 三个工具共用一份后台命令表，只在本次回复内有效；回复结束时仍在运行的后台命令由运行时统一结束
 * 5. 失败时返回 Error: 开头的说明，不抛出异常
 *
 * @author 芋道源码
 */
public class AiSandboxShellToolCallback implements AiToolCallback {

    /**
     * 工具名：执行命令
     */
    public static final String BASH = "Bash";
    /**
     * 工具名：读取后台命令的输出
     */
    public static final String BASH_OUTPUT = "BashOutput";
    /**
     * 工具名：结束后台命令
     */
    public static final String KILL_SHELL = "KillShell";

    /**
     * Bash 结果最多返回的字符数
     */
    static final int MAX_OUTPUT_LENGTH = 30_000;
    /**
     * 结束后台命令后等待其退出的时长
     */
    private static final long KILL_WAIT_MILLIS = 500;

    /**
     * 执行命令的入参 JSON Schema
     */
    private static final String BASH_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"command\": { \"type\": \"string\", \"description\": \"要执行的命令\" },\n"
            + "    \"timeout\": { \"type\": \"integer\", \"description\": \"超时时间，单位：毫秒；默认 120000，最大 600000\" },\n"
            + "    \"description\": { \"type\": \"string\", \"description\": \"用 5 到 10 个词说明这条命令的用途\" },\n"
            + "    \"runInBackground\": { \"type\": \"boolean\", \"description\": \"是否后台执行；后台执行时用 BashOutput 读取输出\" }\n"
            + "  },\n"
            + "  \"required\": [\"command\"]\n"
            + "}";
    /**
     * 读取后台命令输出的入参 JSON Schema
     */
    private static final String BASH_OUTPUT_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"bash_id\": { \"type\": \"string\", \"description\": \"后台命令的编号，由 Bash 后台执行时返回\" },\n"
            + "    \"filter\": { \"type\": \"string\", \"description\": \"正则表达式，只返回匹配的行；不匹配的行不再保留\" }\n"
            + "  },\n"
            + "  \"required\": [\"bash_id\"]\n"
            + "}";
    /**
     * 结束后台命令的入参 JSON Schema
     */
    private static final String KILL_SHELL_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"bash_id\": { \"type\": \"string\", \"description\": \"后台命令的编号，由 Bash 后台执行时返回\" }\n"
            + "  },\n"
            + "  \"required\": [\"bash_id\"]\n"
            + "}";

    /**
     * 工具名：{@link #BASH}、{@link #BASH_OUTPUT}、{@link #KILL_SHELL}
     */
    private final String name;
    /**
     * 工具定义：名称、描述与参数结构
     */
    private final AiToolDefinition toolDefinition;
    /**
     * 执行后端
     */
    private final AiExecBackend execBackend;
    /**
     * 后台命令：编号 → 句柄，三个工具共用
     */
    private final Map<String, AiExecHandle> backgroundShells;

    private AiSandboxShellToolCallback(String name, String description, String schema, AiExecBackend execBackend,
                                       Map<String, AiExecHandle> backgroundShells) {
        this.name = name;
        this.toolDefinition = AiToolDefinition.builder().name(name).description(description).inputSchema(schema).build();
        this.execBackend = execBackend;
        this.backgroundShells = backgroundShells;
    }

    /**
     * 构建 Bash、BashOutput、KillShell
     *
     * @param execBackend 执行后端
     * @return 工具列表
     */
    public static List<AiToolCallback> build(AiExecBackend execBackend) {
        Map<String, AiExecHandle> backgroundShells = new ConcurrentHashMap<>();
        return Arrays.asList(
                new AiSandboxShellToolCallback(BASH, "执行一条 Shell 命令并返回输出，用于运行程序、脚本与命令行工具。"
                        + "默认超时 2 分钟，最长 10 分钟；输出超过 30000 个字符时截断。耗时长的命令传入 runInBackground=true 后台执行，"
                        + "再用 BashOutput 读取输出。路径含空格时用双引号括起来",
                        BASH_SCHEMA, execBackend, backgroundShells),
                new AiSandboxShellToolCallback(BASH_OUTPUT, "读取后台命令的输出与状态：只返回上次读取之后新增的输出，"
                        + "可用 filter 按正则只保留匹配的行",
                        BASH_OUTPUT_SCHEMA, execBackend, backgroundShells),
                new AiSandboxShellToolCallback(KILL_SHELL, "结束一条后台命令",
                        KILL_SHELL_SCHEMA, execBackend, backgroundShells));
    }

    @Override
    public AiToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    /**
     * 执行工具：解析参数后按工具名分派
     *
     * @param toolInput 模型传入的 JSON 参数
     * @return 工具结果；失败时为 Error: 开头的说明，不抛出异常
     */
    @Override
    public String call(String toolInput) {
        Map<String, Object> args;
        try {
            args = JsonUtils.parseMap(toolInput);
        } catch (RuntimeException e) {
            args = null;
        }
        if (args == null) {
            return "Error: 参数格式不正确";
        }
        switch (name) {
            case BASH:
                return bash(MapUtil.getStr(args, "command"), MapUtil.getLong(args, "timeout"),
                        Boolean.TRUE.equals(MapUtil.getBool(args, "runInBackground")));
            case BASH_OUTPUT:
                return bashOutput(MapUtil.getStr(args, "bash_id"), MapUtil.getStr(args, "filter"));
            default:
                return killShell(MapUtil.getStr(args, "bash_id"));
        }
    }

    // ========== Bash ==========

    /**
     * Bash：前台执行并等待结束或超时；后台执行时登记句柄，返回 bash_id
     */
    private String bash(String command, Long timeout, boolean runInBackground) {
        if (StrUtil.isBlank(command)) {
            return "Error: command 不能为空";
        }
        AiExecSpec spec = new AiExecSpec(command, timeout != null ? timeout : AiExecSpec.DEFAULT_TIMEOUT_MILLIS, ImmutableMap.of());
        // 1. 后台执行：登记句柄，返回编号
        if (runInBackground) {
            AiExecHandle handle;
            try {
                handle = execBackend.start(spec);
            } catch (RuntimeException e) {
                return "Error: 命令启动失败：" + e.getMessage();
            }
            backgroundShells.put(handle.id(), handle);
            return StrUtil.format("bash_id: {}\n\n命令已在后台启动，用 BashOutput 传入 bash_id={} 读取输出", handle.id(), handle.id());
        }
        // 2. 前台执行：等待结束或超时
        AiExecResult result = execBackend.run(spec);
        switch (result.status()) {
            case TIMED_OUT:
                return truncate(StrUtil.format("Error: 命令执行超过 {} 毫秒，已结束\n{}", spec.timeoutMillis(),
                        formatOutput(result)));
            case LAUNCH_FAILED:
                return "Error: 命令启动失败：" + result.stderr();
            case INTERRUPTED:
                return "Error: 命令执行被中断：" + result.stderr();
            case COMPLETED:
                return truncate(formatOutput(result));
            default:
                throw new IllegalStateException("未知的执行状态：" + result.status());
        }
    }

    /**
     * 拼接输出：标准输出在前，标准错误以 STDERR: 开头，非 0 的退出码单独一行
     */
    private static String formatOutput(AiExecResult result) {
        StringBuilder builder = new StringBuilder(result.stdout());
        if (!result.stderr().isEmpty()) {
            appendLine(builder).append("STDERR:\n").append(result.stderr());
        }
        if (result.status() == AiExecResult.Status.COMPLETED && result.exitCode() != 0) {
            appendLine(builder).append("Exit code: ").append(result.exitCode());
        }
        if (builder.length() == 0 && result.status() == AiExecResult.Status.COMPLETED) {
            return "（命令执行完成，没有输出）";
        }
        return builder.toString();
    }

    /**
     * 已有内容不以换行结尾时先补一个换行
     */
    private static StringBuilder appendLine(StringBuilder builder) {
        if (builder.length() > 0 && builder.charAt(builder.length() - 1) != '\n') {
            builder.append('\n');
        }
        return builder;
    }

    /**
     * 超过 {@link #MAX_OUTPUT_LENGTH} 个字符时截断，并注明已截断
     */
    private static String truncate(String output) {
        return output.length() <= MAX_OUTPUT_LENGTH ? output
                : output.substring(0, MAX_OUTPUT_LENGTH) + "\n...（输出过长，已截断）";
    }

    // ========== BashOutput、KillShell ==========

    /**
     * BashOutput：读取后台命令上次读取之后新增的输出，连同运行状态、退出码返回
     */
    private String bashOutput(String bashId, String filter) {
        AiExecHandle handle = bashId != null ? backgroundShells.get(bashId) : null;
        if (handle == null) {
            return "Error: 找不到后台命令：" + bashId;
        }
        // 1. 读取新增的输出
        String output;
        try {
            output = handle.newOutput(filter);
        } catch (PatternSyntaxException e) {
            return "Error: filter 不是合法的正则表达式：" + e.getDescription();
        }
        // 2. 状态与输出
        boolean alive = handle.isAlive();
        StringBuilder builder = new StringBuilder();
        builder.append("Shell ID: ").append(bashId).append('\n');
        builder.append("Status: ").append(alive ? "Running" : "Completed").append('\n');
        if (!alive) {
            builder.append("Exit code: ").append(handle.exitCode()).append('\n');
        }
        builder.append(output.isEmpty() ? "\n上次读取之后没有新的输出" : "\nNew output:\n" + output);
        return truncate(builder.toString());
    }

    /**
     * KillShell：结束后台命令并移出后台命令表
     */
    private String killShell(String bashId) {
        AiExecHandle handle = bashId != null ? backgroundShells.get(bashId) : null;
        if (handle == null) {
            return "Error: 找不到后台命令：" + bashId;
        }
        if (!handle.isAlive()) {
            backgroundShells.remove(bashId);
            return "后台命令 " + bashId + " 已经结束";
        }
        handle.kill();
        // 等待片刻，让进程退出
        try {
            Thread.sleep(KILL_WAIT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        backgroundShells.remove(bashId);
        return "已结束后台命令 " + bashId;
    }

}
