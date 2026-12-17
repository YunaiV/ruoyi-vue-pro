package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolDefinition;
import com.google.common.collect.ImmutableList;
import lombok.Value;
import lombok.experimental.Accessors;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Runner 沙箱的文件工具：Read、Write、Edit，在应用所在的宿主机上直接读写
 *
 * 1. 范围：Read 限于本会话目录与本轮的技能快照，Write、Edit 限于本会话目录；先按规范化后的路径校验，
 *    再按解析符号链接后的真实路径复核，会话目录里指向外部的符号链接不能读写
 * 2. 只是工具层的范围，不是隔离：Runner 的 Bash 以应用的系统用户在宿主机执行，能访问该用户可见的全部文件
 * 3. 只处理 UTF-8 文本，上限、返回格式与 {@link AiSandboxDockerFileToolCallback} 一致：含 NUL 的二进制文件、非 UTF-8 内容、
 *    目录与特殊文件都拒绝
 * 4. Write、Edit 先写入同目录下的临时文件再改名，写入失败不破坏原文件
 *
 * @author 芋道源码
 */
public class AiSandboxRunnerFileToolCallback implements AiToolCallback {

    /**
     * 工具名：Read、Write、Edit
     */
    private final String name;
    /**
     * 工具定义：名称、描述与参数结构
     */
    private final AiToolDefinition toolDefinition;
    /**
     * 会话目录（规范化后的绝对路径）：相对路径按它解析，也是 Write、Edit 的写入范围
     */
    private final Path workingDirectory;
    /**
     * Read 允许的目录：会话目录、本轮的技能快照
     */
    private final List<Path> readRoots;

    private AiSandboxRunnerFileToolCallback(String name, String description, String schema, Path workingDirectory,
                                            List<Path> readRoots) {
        this.name = name;
        this.toolDefinition = AiToolDefinition.builder().name(name).description(description).inputSchema(schema).build();
        this.workingDirectory = workingDirectory;
        this.readRoots = readRoots;
    }

    /**
     * 构建 Read、Write、Edit
     *
     * @param workingDirectory 宿主机上的会话目录
     * @param skillsPath       宿主机上本轮的技能快照目录；没有时为空
     * @return 工具列表
     */
    public static List<AiToolCallback> build(Path workingDirectory, Path skillsPath) {
        Path directory = workingDirectory.toAbsolutePath().normalize();
        List<Path> readRoots = new ArrayList<>(ImmutableList.of(directory));
        if (skillsPath != null) {
            readRoots.add(skillsPath.toAbsolutePath().normalize());
        }
        return Arrays.asList(
                new AiSandboxRunnerFileToolCallback(AiSandboxDockerFileToolCallback.READ,
                        "读取 UTF-8 文本文件，返回带行号的内容（cat -n 格式，行号从 1 开始）。"
                                + "可读取本会话工作目录与技能目录下的文件；二进制文件、目录不能读取。单次最多读取 256KB",
                        AiSandboxDockerFileToolCallback.READ_SCHEMA, directory, readRoots),
                new AiSandboxRunnerFileToolCallback(AiSandboxDockerFileToolCallback.WRITE,
                        "把 UTF-8 文本写入本会话工作目录下的文件：不存在时创建（含上级目录），已存在时整体覆盖；不能写入技能目录。单次最多 1MB",
                        AiSandboxDockerFileToolCallback.WRITE_SCHEMA, directory, readRoots),
                new AiSandboxRunnerFileToolCallback(AiSandboxDockerFileToolCallback.EDIT,
                        "在本会话工作目录下的 UTF-8 文本文件中做精确替换：old_string 须与文件内容完全一致，"
                                + "默认只允许唯一匹配，replace_all 为 true 时替换全部。编辑前先用 Read 读取文件",
                        AiSandboxDockerFileToolCallback.EDIT_SCHEMA, directory, readRoots));
    }

    @Override
    public AiToolDefinition getToolDefinition() {
        return toolDefinition;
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
        Map<String, Object> args;
        try {
            args = JsonUtils.parseMap(toolInput);
        } catch (RuntimeException e) {
            args = null;
        }
        if (args == null) {
            return "Error: 参数格式不正确";
        }
        // 2. 规范化路径：相对路径按会话目录解析，范围由各工具校验
        String rawPath = MapUtil.getStr(args, "file_path");
        Path path = normalizePath(rawPath);
        if (path == null) {
            return StrUtil.format("Error: 路径({})不合法：不能为空，不能包含换行等控制字符", rawPath);
        }
        // 3. 按工具名分派
        switch (name) {
            case AiSandboxDockerFileToolCallback.READ:
                return read(path, MapUtil.getInt(args, "offset"), MapUtil.getInt(args, "limit"));
            case AiSandboxDockerFileToolCallback.WRITE:
                return write(path, StrUtil.nullToEmpty(MapUtil.getStr(args, "content")));
            default:
                return edit(path, MapUtil.getStr(args, "old_string"), MapUtil.getStr(args, "new_string"),
                    Boolean.TRUE.equals(MapUtil.getBool(args, "replace_all")));
        }
    }

    // ========== Read ==========

    /**
     * Read：校验读取范围后，按行号区间返回带行号的内容
     */
    private String read(Path path, Integer offset, Integer limit) {
        // 1. 先按规范化后的路径校验范围
        if (readRoots.stream().noneMatch(path::startsWith)) {
            return StrUtil.format("Error: 只能读取本会话工作目录、技能目录下的文件：{}", path);
        }
        // 2. 读取
        ReadResult result = readBytes(path, readRoots, AiSandboxDockerFileToolCallback.READ_MAX_BYTES);
        if (result.error != null) {
            return result.error;
        }
        String text = AiSandboxDockerFileToolCallback.decodeText(result.bytes, result.truncated);
        if (text == null) {
            return StrUtil.format("Error: 文件({})不是 UTF-8 文本（可能是二进制文件），不能用 Read 读取；需要时用 Bash 处理", path);
        }
        // 3. 按行截取，cat -n 格式
        return AiSandboxDockerFileToolCallback.formatLines(path.toString(), text, offset, limit, result.truncated);
    }

    /**
     * 读取文件的原始字节：多读 1 字节，用于判断是否超出上限
     *
     * @param path     规范化后的路径
     * @param roots    允许的目录：解析符号链接后须位于其中之一
     * @param maxBytes 最多保留的字节数
     * @return 读取结果；失败时 error 为 Error: 开头的说明
     */
    private static ReadResult readBytes(Path path, List<Path> roots, int maxBytes) {
        // 1. 解析符号链接后复核范围，须是可读的普通文件
        Path real;
        try {
            real = path.toRealPath();
        } catch (IOException | RuntimeException e) {
            return ReadResult.error(StrUtil.format("Error: 文件不存在，或不是普通文件：{}", path));
        }
        if (roots.stream().noneMatch(root -> isUnderRealPath(real, root))) {
            return ReadResult.error(StrUtil.format("Error: 路径解析符号链接后不在允许的目录内：{}", path));
        }
        if (!Files.isRegularFile(real)) {
            return ReadResult.error(StrUtil.format("Error: 文件不存在，或不是普通文件：{}", path));
        }
        if (!Files.isReadable(real)) {
            return ReadResult.error(StrUtil.format("Error: 文件不可读：{}", path));
        }
        // 2. 读取，超出上限时截断到 maxBytes
        byte[] bytes;
        try (InputStream stream = Files.newInputStream(real)) {
            bytes = IoUtil.readBytes(stream, maxBytes + 1);
        } catch (IOException | RuntimeException e) {
            return ReadResult.error(StrUtil.format("Error: 读取失败：{}", StrUtil.blankToDefault(e.getMessage(), path.toString())));
        }
        boolean truncated = bytes.length > maxBytes;
        return new ReadResult(truncated ? Arrays.copyOf(bytes, maxBytes) : bytes, truncated, null);
    }

    // ========== Write、Edit ==========

    /**
     * Write：校验写入范围与大小后，整体覆盖写入
     */
    private String write(Path path, String content) {
        // 1. 校验范围与大小
        String error = validateWritePath(path);
        if (error != null) {
            return error;
        }
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > AiSandboxDockerFileToolCallback.WRITE_MAX_BYTES) {
            return StrUtil.format("Error: 内容超过 {}KB，请分多个文件写入，或用 Bash 生成",
                    AiSandboxDockerFileToolCallback.WRITE_MAX_BYTES / 1024);
        }
        // 2. 写入
        error = writeBytes(path, bytes);
        return error != null ? error : StrUtil.format("已写入 {}（{} 字节）", path, bytes.length);
    }

    /**
     * Edit：精确替换；默认要求 oldString 唯一匹配，replaceAll 为 true 时替换全部
     */
    private String edit(Path path, String oldString, String newString, boolean replaceAll) {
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
        int maxBytes = AiSandboxDockerFileToolCallback.WRITE_MAX_BYTES;
        ReadResult read = readBytes(path, ImmutableList.of(workingDirectory), maxBytes);
        if (read.error != null) {
            return read.error;
        }
        if (read.truncated) {
            return StrUtil.format("Error: 文件超过 {}KB，不能用 Edit 编辑，请用 Bash 处理", maxBytes / 1024);
        }
        String text = AiSandboxDockerFileToolCallback.decodeText(read.bytes, false);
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
        byte[] bytes = text.replace(oldString, newString).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            return StrUtil.format("Error: 编辑后的内容超过 {}KB，请用 Bash 处理", maxBytes / 1024);
        }
        // 4. 写回
        error = writeBytes(path, bytes);
        return error != null ? error : StrUtil.format("已编辑 {}：替换 {} 处", path, replaceAll ? count : 1);
    }

    /**
     * 校验写入范围（按规范化后的路径）：须位于会话目录之下，不能是会话目录本身；真实路径由 {@link #writeBytes} 复核
     *
     * @param path 规范化后的路径
     * @return 错误说明；通过时为 null
     */
    private String validateWritePath(Path path) {
        if (!path.startsWith(workingDirectory) || path.equals(workingDirectory)) {
            return StrUtil.format("Error: 只能写入本会话工作目录（{}）下的文件，技能目录只读：{}", workingDirectory, path);
        }
        return null;
    }

    /**
     * 写入文件。从会话目录起逐级进入上级目录：已存在的一级解析符号链接后须仍位于会话目录内，不存在的一级才在已校验的上一级下创建；
     * 目标不能是符号链接或非普通文件；在已校验的目录下写入临时文件再改名
     *
     * @param path  规范化后的路径，已通过 {@link #validateWritePath} 校验
     * @param bytes 写入的内容
     * @return 错误说明；成功时为 null
     */
    private String writeBytes(Path path, byte[] bytes) {
        // 1. 会话目录本身须是真实目录
        Path root;
        try {
            root = workingDirectory.toRealPath();
        } catch (IOException | RuntimeException e) {
            return StrUtil.format("Error: 本会话工作目录不可用：{}", workingDirectory);
        }
        // 2. 逐级校验后再创建上级目录
        Path current = root;
        try {
            for (Path part : workingDirectory.relativize(path.getParent())) {
                Path next = current.resolve(part);
                if (!Files.exists(next, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectory(next);
                }
                next = next.toRealPath();
                if (!next.startsWith(root)) {
                    return StrUtil.format("Error: 路径解析符号链接后不在本会话工作目录内，拒绝写入：{}", path);
                }
                if (!Files.isDirectory(next)) {
                    return StrUtil.format("Error: 无法创建上级目录：{}", path);
                }
                current = next;
            }
        } catch (IOException | RuntimeException e) {
            return StrUtil.format("Error: 无法创建上级目录：{}", path);
        }
        // 3. 目标不能是符号链接或非普通文件
        Path target = current.resolve(path.getFileName());
        boolean exists = Files.exists(target, LinkOption.NOFOLLOW_LINKS);
        if (exists && !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            return StrUtil.format("Error: 目标是符号链接、目录或特殊文件，拒绝写入：{}", path);
        }
        // 4. 独占创建临时文件写入，再改名覆盖；覆盖已有文件时保留原权限（例如说脚本的可执行位）
        Path temp = current.resolve(".ai1-write-" + IdUtil.fastSimpleUUID());
        try {
            Files.write(temp, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            if (exists && Files.getFileStore(target).supportsFileAttributeView("posix")) {
                Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(target));
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return null;
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException | RuntimeException ignored) {
                // 临时文件清理失败不覆盖写入的错误
            }
            return StrUtil.format("Error: 写入失败：{}", StrUtil.blankToDefault(e.getMessage(), path.toString()));
        }
    }

    // ========== 公共 ==========

    /**
     * 规范化路径：相对路径按会话目录解析，消去 . 与 ..；拒绝空路径与控制字符
     *
     * @return 规范化后的绝对路径；不合法时为 null
     */
    private Path normalizePath(String path) {
        if (StrUtil.isBlank(path) || path.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            return null;
        }
        try {
            return workingDirectory.resolve(Paths.get(path)).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * 真实路径是否为 root 本身或位于其下：root 同样解析符号链接后比较（例如说 macOS 的 /tmp → /private/tmp）
     */
    private static boolean isUnderRealPath(Path real, Path root) {
        try {
            return real.startsWith(root.toRealPath());
        } catch (IOException | RuntimeException e) {
            return false;
        }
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

        byte[] bytes;
        boolean truncated;
        String error;

        static ReadResult error(String error) {
            return new ReadResult(null, false, error);
        }

    }

}
