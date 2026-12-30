package cn.iocoder.yudao.module.ai.tool.sandbox;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient;
import com.google.common.collect.ImmutableList;
import lombok.Value;
import lombok.experimental.Accessors;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Docker 沙箱的文件工具：Read、Write、Edit，都在容器内以容器用户执行
 *
 * 1. 不在宿主 JVM 中访问挂载目录，因此不复用 Agent Utils 的 FileSystemTools（Runner 使用）：它用 java.nio 直接读写宿主文件，
 *    没有可接入 docker exec 的执行后端；容器内的 Bash 可以随时创建、替换符号链接，宿主侧先校验路径、再打开文件的间隙里即可越过工作目录
 *    读写宿主文件，写出的文件属主也是应用进程用户。这里经 docker exec 在容器内解析路径（realpath）、读写文件，符号链接只能解析到容器自己的文件系统
 * 2. 容器内执行的是固定脚本，路径只作为位置参数、写入内容只经标准输入传入，不拼进命令文本
 * 3. 范围：Read 限于本会话工作目录与本轮的技能快照，Write、Edit 限于本会话工作目录；先按规范化后的路径校验，
 *    容器内再按解析符号链接后的真实路径复核。只是工具层的范围，不是会话间隔离：共享容器内的 Bash 仍能访问其它会话的目录
 * 4. 只处理 UTF-8 文本：含 NUL 的二进制文件、非 UTF-8 内容、目录与特殊文件（FIFO、设备）都拒绝；读取有字节与行数上限
 *
 * @author 芋道源码
 */
public class AiSandboxDockerFileToolCallback implements ToolCallback {

    /**
     * 工具名：读取文件
     */
    public static final String READ = "Read";
    /**
     * 工具名：写入文件
     */
    public static final String WRITE = "Write";
    /**
     * 工具名：编辑文件
     */
    public static final String EDIT = "Edit";

    /**
     * Read 最多读取的字节数
     */
    static final int READ_MAX_BYTES = 256 * 1024;
    /**
     * Write 写入、Edit 编辑的最大字节数
     */
    static final int WRITE_MAX_BYTES = 1024 * 1024;
    /**
     * Read 默认读取的行数
     */
    static final int DEFAULT_LINE_LIMIT = 2000;
    /**
     * 单行最多返回的字符数
     */
    static final int LINE_MAX_LENGTH = 2000;
    /**
     * 容器内命令的超时时间
     */
    private static final long TIMEOUT_MILLIS = 30_000;

    /**
     * 读取脚本：$1 文件路径，$2 最多读取的字节数，其后为允许的目录；解析符号链接后须位于允许的目录内、且是可读的普通文件
     */
    static final String READ_SCRIPT = String.join("\n",
            "f=$1; max=$2; shift 2",
            "p=$(realpath \"$f\" 2>/dev/null) || exit 3",
            "ok=0",
            "for r in \"$@\"; do case \"$p/\" in \"$r\"/*) ok=1;; esac; done",
            "[ \"$ok\" = 1 ] || exit 4",
            "[ -f \"$p\" ] || exit 3",
            "[ -r \"$p\" ] || exit 6",
            "exec head -c \"$max\" \"$p\"");
    /**
     * 写入脚本：$1 文件路径，$2 允许的目录，内容来自标准输入。从允许的目录起逐级进入上级目录：已存在的一级解析符号链接后
     * 须仍位于允许的目录内，不存在的一级才在已校验的上一级下创建，越界时不留下任何目录或文件；目标不能是符号链接或非普通文件；
     * 在已校验的目录下用 mktemp 独占创建临时文件写入再改名，写入失败不破坏原文件
     */
    static final String WRITE_SCRIPT = String.join("\n",
            "f=$1; r=$2",
            "d=${f%/*}; [ -n \"$d\" ] || d=/",
            "b=${f##*/}",
            // 1. 允许的目录本身须是真实目录，上级目录须在其下
            "[ \"$(realpath \"$r\" 2>/dev/null)\" = \"$r\" ] || exit 4",
            "case \"$d/\" in \"$r\"/*) ;; *) exit 4;; esac",
            // 2. 逐级校验后再创建：先校验，再在已校验的目录下 mkdir
            "cur=$r; rest=${d#\"$r\"}",
            "set -f; IFS=/",
            "for c in $rest; do",
            "  [ -n \"$c\" ] || continue",
            "  n=\"$cur/$c\"",
            "  if [ ! -e \"$n\" ] && [ ! -L \"$n\" ]; then mkdir \"$n\" 2>/dev/null || [ -d \"$n\" ] || exit 3; fi",
            "  n=$(realpath \"$n\" 2>/dev/null) || exit 3",
            "  case \"$n/\" in \"$r\"/*) ;; *) exit 4;; esac",
            "  [ -d \"$n\" ] || exit 3",
            "  cur=$n",
            "done",
            "unset IFS",
            // 3. 目标不能是符号链接或非普通文件
            "t=\"$cur/$b\"",
            "[ -L \"$t\" ] && exit 5",
            "if [ -e \"$t\" ] && [ ! -f \"$t\" ]; then exit 5; fi",
            // 4. 独占创建临时文件写入，再改名覆盖
            "tmp=$(mktemp \"$cur/.ai-write-XXXXXX\" 2>/dev/null) || exit 7",
            "cat > \"$tmp\" || { rm -f \"$tmp\"; exit 7; }",
            // 覆盖已有文件时保留原权限（例如说脚本的可执行位）；新文件按 umask 的默认权限（mktemp 创建时为 0600）
            "if [ -f \"$t\" ]; then m=$(stat -c %a \"$t\" 2>/dev/null) && chmod \"$m\" \"$tmp\" 2>/dev/null;",
            "else chmod \"$(printf %o $((0666 & ~$(umask))))\" \"$tmp\" 2>/dev/null; fi",
            "if mv -f \"$tmp\" \"$t\"; then exit 0; fi",
            "rm -f \"$tmp\"; exit 7");

    /**
     * 读取文件的入参 JSON Schema
     */
    private static final String READ_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"file_path\": { \"type\": \"string\", \"description\": \"文件路径：绝对路径，或相对当前工作目录的路径\" },\n"
            + "    \"offset\": { \"type\": \"integer\", \"description\": \"从第几行开始读取，从 1 开始；文件较大时才需要\" },\n"
            + "    \"limit\": { \"type\": \"integer\", \"description\": \"最多读取的行数，默认 2000；文件较大时才需要\" }\n"
            + "  },\n"
            + "  \"required\": [\"file_path\"]\n"
            + "}";
    /**
     * 写入文件的入参 JSON Schema
     */
    private static final String WRITE_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"file_path\": { \"type\": \"string\", \"description\": \"文件路径：绝对路径，或相对当前工作目录的路径，须位于本会话工作目录内\" },\n"
            + "    \"content\": { \"type\": \"string\", \"description\": \"要写入的完整内容（UTF-8 文本）\" }\n"
            + "  },\n"
            + "  \"required\": [\"file_path\", \"content\"]\n"
            + "}";
    /**
     * 编辑文件的入参 JSON Schema
     */
    private static final String EDIT_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"file_path\": { \"type\": \"string\", \"description\": \"文件路径：绝对路径，或相对当前工作目录的路径，须位于本会话工作目录内\" },\n"
            + "    \"old_string\": { \"type\": \"string\", \"description\": \"要替换的原文，须与文件内容完全一致\" },\n"
            + "    \"new_string\": { \"type\": \"string\", \"description\": \"替换后的内容，须与原文不同\" },\n"
            + "    \"replace_all\": { \"type\": \"boolean\", \"description\": \"是否替换全部匹配，默认 false（此时原文须只出现一次）\" }\n"
            + "  },\n"
            + "  \"required\": [\"file_path\", \"old_string\", \"new_string\"]\n"
            + "}";

    /**
     * 工具名：{@link #READ}、{@link #WRITE}、{@link #EDIT}
     */
    private final String name;
    /**
     * 工具定义：名称、描述与参数结构
     */
    private final ToolDefinition toolDefinition;
    /**
     * Docker 客户端：经 docker exec 在容器内执行读写脚本
     */
    private final AiSandboxDockerClient dockerClient;
    /**
     * 本会话使用的容器编号
     */
    private final String containerId;
    /**
     * 当前工作目录：相对路径按它解析，也是 Write、Edit 的写入范围
     */
    private final String workingDirectory;
    /**
     * Read 允许的目录：本会话工作目录、本轮的技能快照
     */
    private final List<String> readRoots;

    private AiSandboxDockerFileToolCallback(String name, String description, String schema, AiSandboxDockerClient dockerClient,
                                            String containerId, String workingDirectory, List<String> readRoots) {
        this.name = name;
        this.toolDefinition = ToolDefinition.builder().name(name).description(description).inputSchema(schema).build();
        this.dockerClient = dockerClient;
        this.containerId = containerId;
        this.workingDirectory = workingDirectory;
        this.readRoots = readRoots;
    }

    /**
     * 构建 Read、Write、Edit
     *
     * @param dockerClient     Docker 客户端
     * @param containerId      容器编号
     * @param workingDirectory 容器内的会话工作目录
     * @param skillsPath       容器内本轮的技能快照目录；没有时为空
     * @return 工具列表
     */
    public static List<ToolCallback> build(AiSandboxDockerClient dockerClient, String containerId,
                                           String workingDirectory, String skillsPath) {
        List<String> readRoots = new ArrayList<>(ImmutableList.of(workingDirectory));
        if (skillsPath != null) {
            readRoots.add(skillsPath);
        }
        return Arrays.asList(
                new AiSandboxDockerFileToolCallback(READ, "读取 UTF-8 文本文件，返回带行号的内容（cat -n 格式，行号从 1 开始）。"
                        + "可读取本会话工作目录与技能目录下的文件；二进制文件、目录不能读取，可改用 Bash。单次最多读取 256KB",
                        READ_SCHEMA, dockerClient, containerId, workingDirectory, readRoots),
                new AiSandboxDockerFileToolCallback(WRITE, "把 UTF-8 文本写入本会话工作目录下的文件：不存在时创建（含上级目录），"
                        + "已存在时整体覆盖；不能写入技能目录。单次最多 1MB",
                        WRITE_SCHEMA, dockerClient, containerId, workingDirectory, readRoots),
                new AiSandboxDockerFileToolCallback(EDIT, "在本会话工作目录下的 UTF-8 文本文件中做精确替换：old_string 须与文件内容完全一致，"
                        + "默认只允许唯一匹配，replace_all 为 true 时替换全部。编辑前先用 Read 读取文件",
                        EDIT_SCHEMA, dockerClient, containerId, workingDirectory, readRoots));
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return call(toolInput);
    }

    /**
     * 执行工具：解析参数、规范化路径后，按工具名分派到 Read、Write、Edit
     *
     * @param toolInput 模型传入的 JSON 参数
     * @return 工具结果；失败时为 Error: 开头的说明，不抛出异常
     */
    @Override
    public String call(String toolInput) {
        // 1. 解析参数
        Map<String, Object> args = JsonUtils.parseMap(toolInput);
        if (args == null) {
            return "Error: 参数格式不正确";
        }
        // 2. 规范化路径：相对路径按工作目录解析，范围由各工具校验
        String rawPath = MapUtil.getStr(args, "file_path");
        String path = normalizePath(rawPath, workingDirectory);
        if (path == null) {
            return StrUtil.format("Error: 路径({})不合法：不能为空，不能包含换行等控制字符", rawPath);
        }
        // 3. 按工具名分派
        switch (name) {
            case READ:
                return read(path, MapUtil.getInt(args, "offset"), MapUtil.getInt(args, "limit"));
            case WRITE:
                return write(path, StrUtil.nullToEmpty(MapUtil.getStr(args, "content")));
            default:
                return edit(path, MapUtil.getStr(args, "old_string"), MapUtil.getStr(args, "new_string"),
                    Boolean.TRUE.equals(MapUtil.getBool(args, "replace_all")));
        }
    }

    // ========== Read ==========

    /**
     * Read：读取工作目录或技能快照下的 UTF-8 文本文件，按行返回 cat -n 格式
     *
     * @param path   规范化后的容器内路径
     * @param offset 起始行，从 1 开始；为空时从第 1 行
     * @param limit  最多读取的行数；为空时为 {@link #DEFAULT_LINE_LIMIT}
     * @return 带行号的内容，或 Error: 开头的说明
     */
    private String read(String path, Integer offset, Integer limit) {
        // 1. 先按规范化后的路径校验范围
        if (readRoots.stream().noneMatch(root -> isUnder(path, root))) {
            return StrUtil.format("Error: 只能读取本会话工作目录、技能目录下的文件：{}", path);
        }
        // 2. 容器内读取
        ReadResult result = readBytes(path, readRoots, READ_MAX_BYTES);
        if (result.error != null) {
            return result.error;
        }
        String text = decodeText(result.bytes, result.truncated);
        if (text == null) {
            return StrUtil.format("Error: 文件({})不是 UTF-8 文本（可能是二进制文件），不能用 Read 读取；需要时用 Bash 处理", path);
        }
        // 3. 按行截取，cat -n 格式
        return formatLines(path, text, offset, limit, result.truncated);
    }

    /**
     * 在容器内执行 {@link #READ_SCRIPT} 读取文件的原始字节：多读 1 字节，用于判断是否超出上限
     *
     * @param path     规范化后的容器内路径
     * @param roots    允许的目录：解析符号链接后须位于其中之一
     * @param maxBytes 最多保留的字节数
     * @return 读取结果；失败时 error 为 Error: 开头的说明
     */
    private ReadResult readBytes(String path, List<String> roots, int maxBytes) {
        // 1. 容器内执行读取脚本：路径、上限、允许的目录都作为位置参数传入
        List<String> command = new ArrayList<>(Arrays.asList("/bin/sh", "-c", READ_SCRIPT, "read", path, String.valueOf(maxBytes + 1)));
        command.addAll(roots);
        AiSandboxDockerClient.ExecBytesResult result = dockerClient.exec(containerId, workingDirectory, command, null,
                maxBytes + 1, TIMEOUT_MILLIS);
        // 2. 按退出码转换为错误说明，与 READ_SCRIPT 的 exit 对应
        if (result.isTimedOut()) {
            return ReadResult.error("Error: 读取超时或被中断：" + result.getStderr());
        }
        switch (result.getExitCode()) {
            case 0:
                break;
            case 3:
                return ReadResult.error(StrUtil.format("Error: 文件不存在，或不是普通文件：{}", path));
            case 4:
                return ReadResult.error(StrUtil.format("Error: 路径解析符号链接后不在允许的目录内：{}", path));
            case 6:
                return ReadResult.error(StrUtil.format("Error: 文件不可读：{}", path));
            default:
                return ReadResult.error(execError(result));
        }
        // 3. 超出上限时截断到 maxBytes
        byte[] bytes = result.getStdout();
        boolean truncated = bytes.length > maxBytes;
        return new ReadResult(truncated ? Arrays.copyOf(bytes, maxBytes) : bytes, truncated, null);
    }

    /**
     * 按行截取文本，输出 cat -n 格式（行号右对齐 6 位 + 制表符）；过长的行截断，未显示完或读取被截断时追加提示
     *
     * @param path      路径：用于提示
     * @param text      文件文本
     * @param offset    起始行，从 1 开始；为空时从第 1 行
     * @param limit     最多返回的行数；为空时为 {@link #DEFAULT_LINE_LIMIT}
     * @param truncated 文件是否超出读取上限、只读到了开头部分
     * @return 带行号的内容，或 Error: 开头的说明
     */
    static String formatLines(String path, String text, Integer offset, Integer limit, boolean truncated) {
        // 1. 拆分行：末尾换行不算作一个空行
        List<String> lines = new ArrayList<>(Arrays.asList(text.split("\n", -1)));
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        if (lines.isEmpty()) {
            return StrUtil.format("（文件为空：{}）", path);
        }
        // 2. 计算范围：offset、limit 至少为 1
        int start = Math.max(1, offset != null ? offset : 1);
        int count = Math.max(1, limit != null ? limit : DEFAULT_LINE_LIMIT);
        if (start > lines.size()) {
            return StrUtil.format("Error: offset({})超出范围，文件{}共 {} 行", start, truncated ? "已读取的部分" : "", lines.size());
        }
        int end = Math.min(lines.size(), start - 1 + count);
        // 3. 输出行号与内容，去掉 Windows 换行的 \r
        StringBuilder builder = new StringBuilder();
        for (int i = start; i <= end; i++) {
            String line = StrUtil.removeSuffix(lines.get(i - 1), "\r");
            if (line.length() > LINE_MAX_LENGTH) {
                line = line.substring(0, LINE_MAX_LENGTH) + "…[本行过长已截断]";
            }
            builder.append(String.format("%6d\t%s", i, line)).append('\n');
        }
        // 4. 提示：还有未显示的行、文件只读取了开头部分
        if (end < lines.size()) {
            builder.append(StrUtil.format("\n[已显示第 {}-{} 行，{}共 {} 行；用 offset、limit 继续读取]", start, end,
                    truncated ? "已读取的部分" : "文件", lines.size()));
        }
        if (truncated) {
            builder.append(StrUtil.format("\n[文件超过 {}KB，只读取了开头部分；其余内容请用 Bash 处理（例如 sed -n、tail）]",
                    READ_MAX_BYTES / 1024));
        }
        return builder.toString();
    }

    // ========== Write、Edit ==========

    /**
     * Write：把 UTF-8 文本整体写入工作目录下的文件，不存在时创建（含上级目录）
     *
     * @param path    规范化后的容器内路径
     * @param content 写入的内容
     * @return 写入结果，或 Error: 开头的说明
     */
    private String write(String path, String content) {
        // 1. 校验范围与大小
        String error = validateWritePath(path);
        if (error != null) {
            return error;
        }
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > WRITE_MAX_BYTES) {
            return StrUtil.format("Error: 内容超过 {}KB，请分多个文件写入，或用 Bash 生成", WRITE_MAX_BYTES / 1024);
        }
        // 2. 容器内写入
        error = writeBytes(path, bytes);
        return error != null ? error : StrUtil.format("已写入 {}（{} 字节）", path, bytes.length);
    }

    /**
     * Edit：在工作目录下的 UTF-8 文本文件中精确替换，读出全文替换后整体写回
     *
     * @param path       规范化后的容器内路径
     * @param oldString  要替换的原文
     * @param newString  替换后的内容
     * @param replaceAll 是否替换全部匹配；为 false 时原文须只出现一次
     * @return 编辑结果，或 Error: 开头的说明
     */
    private String edit(String path, String oldString, String newString, boolean replaceAll) {
        // 1. 校验参数与范围
        if (StrUtil.isEmpty(oldString) || newString == null) {
            return "Error: old_string 不能为空，new_string 必须传入";
        }
        if (oldString.equals(newString)) {
            return "Error: new_string 必须与 old_string 不同";
        }
        String error = validateWritePath(path);
        if (error != null) {
            return error;
        }
        // 2. 读取全文：只编辑完整读出的 UTF-8 文本
        ReadResult read = readBytes(path, ImmutableList.of(workingDirectory), WRITE_MAX_BYTES);
        if (read.error != null) {
            return read.error;
        }
        if (read.truncated) {
            return StrUtil.format("Error: 文件超过 {}KB，不能用 Edit 编辑，请用 Bash 处理", WRITE_MAX_BYTES / 1024);
        }
        String text = decodeText(read.bytes, false);
        if (text == null) {
            return StrUtil.format("Error: 文件({})不是 UTF-8 文本，不能用 Edit 编辑", path);
        }
        // 3. 替换：默认要求唯一匹配
        int count = StrUtil.count(text, oldString);
        if (count == 0) {
            return "Error: 文件中找不到 old_string，请先用 Read 确认原文（不含行号前缀）";
        }
        if (count > 1 && !replaceAll) {
            return StrUtil.format("Error: old_string 在文件中出现 {} 次；请补充上下文使其唯一，或传入 replace_all=true", count);
        }
        // 未传 replace_all 时上面已保证只出现一次
        String updated = text.replace(oldString, newString);
        byte[] bytes = updated.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > WRITE_MAX_BYTES) {
            return StrUtil.format("Error: 编辑后的内容超过 {}KB，请用 Bash 处理", WRITE_MAX_BYTES / 1024);
        }
        // 4. 写回
        error = writeBytes(path, bytes);
        return error != null ? error : StrUtil.format("已编辑 {}：替换 {} 处", path, replaceAll ? count : 1);
    }

    /**
     * 校验写入范围（按规范化后的路径）：须位于工作目录之下，不能是工作目录本身；真实路径由 {@link #WRITE_SCRIPT} 在容器内复核
     *
     * @param path 规范化后的容器内路径
     * @return 错误说明；通过时为 null
     */
    private String validateWritePath(String path) {
        if (!isUnder(path, workingDirectory) || path.equals(workingDirectory)) {
            return StrUtil.format("Error: 只能写入本会话工作目录（{}）下的文件，技能目录只读：{}", workingDirectory, path);
        }
        return null;
    }

    /**
     * 在容器内执行 {@link #WRITE_SCRIPT} 写入文件：内容只经标准输入传入
     *
     * @param path  规范化后的容器内路径
     * @param bytes 写入的内容
     * @return 错误说明；成功时为 null
     */
    private String writeBytes(String path, byte[] bytes) {
        // 1. 容器内执行写入脚本：路径、允许的目录作为位置参数，内容经标准输入
        AiSandboxDockerClient.ExecBytesResult result = dockerClient.exec(containerId, workingDirectory,
                Arrays.asList("/bin/sh", "-c", WRITE_SCRIPT, "write", path, workingDirectory), bytes, 0, TIMEOUT_MILLIS);
        // 2. 按退出码转换为错误说明，与 WRITE_SCRIPT 的 exit 对应；超时或被中断时结果不明
        if (result.isTimedOut()) {
            return "Error: 写入超时或被中断，文件可能未更新：" + result.getStderr();
        }
        switch (result.getExitCode()) {
            case 0:
                return null;
            case 3:
                return StrUtil.format("Error: 无法创建上级目录：{}", path);
            case 4:
                return StrUtil.format("Error: 路径解析符号链接后不在本会话工作目录内，拒绝写入：{}", path);
            case 5:
                return StrUtil.format("Error: 目标是符号链接、目录或特殊文件，拒绝写入：{}", path);
            case 7:
                return StrUtil.format("Error: 写入失败：{}", StrUtil.blankToDefault(StrUtil.trim(result.getStderr()), path));
            default:
                return execError(result);
        }
    }

    // ========== 公共 ==========

    /**
     * 未单独处理的退出码：126、127 为容器内缺少命令，其它附带标准错误
     */
    private static String execError(AiSandboxDockerClient.ExecBytesResult result) {
        if (result.getExitCode() == 126 || result.getExitCode() == 127) {
            return "Error: 容器内缺少 /bin/sh、realpath、head 或 mktemp 等命令，请更换沙箱镜像";
        }
        return "Error: 容器内执行失败（exit code " + result.getExitCode() + "）：" + StrUtil.trim(result.getStderr());
    }

    /**
     * 规范化容器内路径：相对路径按工作目录解析，消去 . 与 ..（不越过根目录）；拒绝空路径与控制字符
     *
     * @return 以 / 开头的规范化路径；不合法时为 null
     */
    static String normalizePath(String path, String workingDirectory) {
        if (StrUtil.isBlank(path) || path.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            return null;
        }
        String full = path.startsWith("/") ? path : workingDirectory + "/" + path;
        Deque<String> parts = new ArrayDeque<>();
        for (String part : full.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                parts.pollLast();
            } else {
                parts.addLast(part);
            }
        }
        return "/" + String.join("/", parts);
    }

    /**
     * 规范化后的路径是否为 root 本身或位于其下：按 / 边界判断，/workspace/12 不算在 /workspace/1 之下
     */
    static boolean isUnder(String path, String root) {
        return path.equals(root) || path.startsWith(root + "/");
    }

    /**
     * 按 UTF-8 严格解码：含 NUL 视为二进制；截断读取时，末尾被截断的多字节字符丢弃
     *
     * @return 文本；不是 UTF-8 文本时为 null
     */
    static String decodeText(byte[] bytes, boolean truncated) {
        for (byte b : bytes) {
            if (b == 0) {
                return null;
            }
        }
        int length = bytes.length;
        for (int trim = 0; trim <= (truncated ? 3 : 0) && trim <= bytes.length; trim++) {
            try {
                return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes, 0, length - trim)).toString();
            } catch (CharacterCodingException ignored) {
                // 截断时尝试去掉末尾不完整的字符
            }
        }
        return null;
    }

    /**
     * 读取结果
     *
     * @param bytes     读到的字节，最多为调用方指定的上限；失败时为 null
     * @param truncated 文件是否超出上限而被截断
     * @param error     错误说明；成功时为 null
     */
    @Value
    @Accessors(fluent = true)
    private static class ReadResult {

        /**
         * 文件内容
         */
        byte[] bytes;
        /**
         * 内容是否被截断
         */
        boolean truncated;
        /**
         * 错误信息
         */
        String error;

        static ReadResult error(String error) {
            return new ReadResult(null, false, error);
        }

    }

}
