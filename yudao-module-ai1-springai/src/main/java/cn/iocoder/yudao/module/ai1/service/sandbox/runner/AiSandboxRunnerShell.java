package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.util.StrUtil;
import cn.hutool.system.SystemUtil;
import org.springaicommunity.agent.exec.LocalExecBackend;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// TODO @yunai：【要评审！！！】
/**
 * AI 沙箱 Runner（宿主机）的 Shell 与环境变量
 *
 * 1. Shell 按应用所在宿主机的实际系统：Windows 为 cmd.exe /c；Linux 等类 Unix 系统为 /bin/bash -c，缺少时明确不可用，不改用其它 Shell
 * 2. 环境变量只保留运行命令必需的几项，不继承应用进程的其它变量（数据库密码、密钥等常经环境变量注入）
 *
 * @author 芋道源码
 */
public class AiSandboxRunnerShell {

    /**
     * 类 Unix 系统的 Shell
     */
    private static final String BASH = "/bin/bash";

    /**
     * 类 Unix 系统保留的环境变量
     */
    private static final List<String> POSIX_ENV_NAMES = Arrays.asList("PATH", "LANG", "LC_ALL", "TZ");
    /**
     * Windows 保留的环境变量：缺少 SystemRoot、ComSpec 等时，cmd.exe 与常用命令无法正常运行
     */
    private static final List<String> WINDOWS_ENV_NAMES = Arrays.asList("PATH", "PATHEXT", "SystemRoot", "SystemDrive",
            "WINDIR", "ComSpec", "TEMP", "TMP");

    /**
     * 判断应用所在宿主机是否为 Windows
     */
    public static boolean isWindows() {
        return SystemUtil.getOsInfo().isWindows();
    }

    /**
     * 获得宿主机的系统名称，例如说 Linux、Windows 11
     */
    public static String getOsName() {
        return SystemUtil.getOsInfo().getName();
    }

    /**
     * 获得 Shell 名称，用于提示模型
     */
    public static String getShellName() {
        return isWindows() ? "cmd.exe" : "bash";
    }

    /**
     * 获得 Shell 命令：命令文本作为最后一个参数追加
     */
    public static String[] getShellCommand() {
        return isWindows() ? new String[]{getWindowsCommandShell(), "/c"} : new String[]{BASH, "-c"};
    }

    /**
     * 获得宿主机不能运行 Runner 的原因
     *
     * @return 原因；可以运行时为 null
     */
    public static String getUnavailableReason() {
        Path shell = Paths.get(getShellCommand()[0]);
        if (isWindows()) {
            // ComSpec 未设置时按名称从 PATH 查找，交给进程启动时校验
            return shell.isAbsolute() && !Files.isRegularFile(shell) ? "宿主机找不到 cmd.exe（" + shell + "）" : null;
        }
        return Files.isExecutable(shell) ? null : "宿主机缺少 " + shell + "，Runner 需要 bash";
    }

    /**
     * 构建 Runner 的执行后端：当前目录为会话工作目录，只传入必需的环境变量
     *
     * @param workingDirectory 会话工作目录
     * @return 执行后端
     */
    public static LocalExecBackend buildExecBackend(Path workingDirectory) {
        return LocalExecBackend.builder().workingDirectory(workingDirectory)
                .cleanEnvironment(true).environment(buildEnvironment(workingDirectory))
                .shellCommand(getShellCommand()).build();
    }

    /**
     * 构建环境变量：类 Unix 系统的 HOME 指向会话工作目录，工具缓存、配置写在工作目录里
     */
    static Map<String, String> buildEnvironment(Path workingDirectory) {
        Map<String, String> env = new LinkedHashMap<>();
        boolean windows = isWindows();
        for (String name : windows ? WINDOWS_ENV_NAMES : POSIX_ENV_NAMES) {
            // System.getenv(name) 在 Windows 上不区分大小写（如 Path 与 PATH），类 Unix 系统区分
            String value = System.getenv(name);
            if (value != null) {
                env.put(name, value);
            }
        }
        if (!windows) {
            env.put("HOME", workingDirectory.toString());
            env.putIfAbsent("LANG", "C.UTF-8");
        }
        return env;
    }

    /**
     * 获得 Windows 的命令行 Shell：ComSpec 指向 cmd.exe 时用它，否则按名称从 PATH 查找
     */
    private static String getWindowsCommandShell() {
        String comSpec = System.getenv("ComSpec");
        return StrUtil.endWithIgnoreCase(comSpec, "cmd.exe") ? comSpec : "cmd.exe";
    }

}
