package cn.iocoder.yudao.module.ai.service.sandbox.runner;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai.util.AiSessionWorkspaceUtils;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.SftpATTRS;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_WORKSPACE_FILE_OPERATE_FAIL;

/**
 * AI 沙箱远程 Runner 的工作目录：每条 Shell 命令执行前，经 SFTP 把会话工作目录、Skills 快照到远端临时目录；执行后把工作目录的变更回写本地
 *
 * 1. 远端用 mktemp -d 按固定模板创建唯一的临时根，其下 workspace 为工作目录，skills 为只读的技能目录；执行位随文件保留
 * 2. 回写按快照的内容哈希比对新增、修改、删除（修改时间只到秒，不可靠）：执行期间本地有改动的保留本地，远端版本另存为冲突副本；Skills 不回写
 * 3. 冲突与单个文件的失败汇总后抛出异常，其余变更照常回写
 * 4. 不信任远端：不跟随、不同步符号链接和特殊文件，文件名逐个校验，文件数、层级、总大小都有上限，超出时整体放弃，不改本地
 * 5. Windows 远端：临时根建在远端用户的临时目录下，按固定模板校验；Windows 不允许的文件名、只有大小写不同的重名不上传也不计入快照，
 *    留在本地不受回写影响；不设置执行位与只读权限；清理时不进入符号链接、目录联接
 *
 * @author 芋道源码
 */
@Slf4j
public class AiSandboxSshWorkspace implements AutoCloseable {

    /**
     * 单个目录树（工作目录或 Skills）的最大文件与目录数
     */
    static final int MAX_FILE_COUNT = 10000;
    /**
     * 单个目录树的最大层级
     */
    static final int MAX_DEPTH = AiSessionWorkspaceUtils.LIST_MAX_DEPTH;
    /**
     * 单个目录树的文件总大小上限：256 MB
     */
    static final long MAX_TOTAL_SIZE = 256L * 1024 * 1024;

    /**
     * 创建远程临时根的命令：固定模板
     */
    static final String MKTEMP_COMMAND = "mktemp -d /tmp/ai-sandbox-XXXXXXXX";
    /**
     * 远程临时根：只认上述模板创建的路径，清理前也按它校验
     */
    private static final Pattern REMOTE_ROOT_PATTERN = Pattern.compile("^/tmp/ai-sandbox-[A-Za-z0-9]{8}$");
    /**
     * Windows 远程临时根的名称前缀：完整路径按 {@link AiSandboxSshClient#isWindowsTempDirectory} 校验
     */
    static final String WINDOWS_ROOT_PREFIX = "ai-sandbox-";
    /**
     * Windows 不允许的文件名：设备名（可带扩展名）、含禁用字符或控制字符、以点或空格结尾
     */
    private static final Pattern WINDOWS_INVALID_NAME_PATTERN = Pattern.compile(
            "(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?|.*[:\"<>|\\x00-\\x1F].*|.*[. ]");
    /**
     * Windows 清理临时根的脚本：%1$s 为临时根。逐项删除，不进入符号链接、目录联接，只删除链接本身；删除前去掉只读属性
     */
    private static final String WINDOWS_REMOVE_SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'Stop'",
            "function Remove-Ai1Tree([string] $path) {",
            "    foreach ($item in [IO.Directory]::GetFileSystemEntries($path)) {",
            "        $attributes = [IO.File]::GetAttributes($item)",
            "        $directory = ($attributes -band [IO.FileAttributes]::Directory) -ne 0",
            "        if (($attributes -band [IO.FileAttributes]::ReparsePoint) -eq 0) {",
            "            if ($directory) { Remove-Ai1Tree $item }",
            "            [IO.File]::SetAttributes($item, [IO.FileAttributes]::Normal)",
            "        }",
            "        if ($directory) { [IO.Directory]::Delete($item) } else { [IO.File]::Delete($item) }",
            "    }",
            "}",
            "$root = %1$s",
            "if ([IO.Directory]::Exists($root)) { Remove-Ai1Tree $root; [IO.Directory]::Delete($root) }");
    /**
     * 冲突副本的后缀：远端版本另存为「原文件名 + 后缀」
     */
    private static final String CONFLICT_SUFFIX = ".remote";
    /**
     * 异常信息里最多列出的问题数
     */
    private static final int MAX_PROBLEM_COUNT = 5;

    private final AiSandboxSshClient client;
    private final Path workspace;
    /**
     * 远端是否是 Windows
     */
    private final boolean windows;
    /**
     * 远程临时根：远端系统的路径格式，Windows 为 C:\...\ai-sandbox-XXXXXXXX
     */
    @Getter
    private final String root;
    /**
     * 远程工作目录的绝对路径
     */
    @Getter
    private final String directory;
    /**
     * 远程技能目录的绝对路径；没有 Skills 时为 null
     */
    @Getter
    private final String skillsDirectory;
    /**
     * 上传时工作目录的快照，回写时据此判断远端、本地各自的变更
     */
    private Tree<LocalFile> snapshot;
    private boolean closed;

    private AiSandboxSshWorkspace(AiSandboxSshClient client, Path workspace, String root, boolean hasSkills) {
        this.client = client;
        this.workspace = workspace;
        this.windows = client.isWindows();
        this.root = root;
        String separator = windows ? "\\" : "/";
        this.directory = root + separator + "workspace";
        this.skillsDirectory = hasSkills ? root + separator + "skills" : null;
    }

    /**
     * 创建远程临时目录，上传工作目录与 Skills 的快照；失败时清理远程临时目录
     *
     * @param client    已连接的 SSH 客户端，由调用方管理
     * @param workspace 本地会话工作目录
     * @param skills    本地 Skills 目录，可为 null
     * @return 远程工作目录
     */
    public static AiSandboxSshWorkspace prepare(AiSandboxSshClient client, Path workspace, Path skills) {
        boolean windows = client.isWindows();
        String root = StrUtil.trim(client.execute(windows ? AiSandboxSshClient.buildPowerShellCommand(
                AiSandboxSshClient.buildWindowsMktempScript(WINDOWS_ROOT_PREFIX)) : MKTEMP_COMMAND));
        if (!isRemoteRoot(root, windows)) {
            throw exception(SANDBOX_UNAVAILABLE, "远程临时目录不正确");
        }
        AiSandboxSshWorkspace result = new AiSandboxSshWorkspace(client, workspace, root, skills != null);
        try {
            Tree<LocalFile> snapshot = scan(workspace, windows);
            Tree<LocalFile> skillsTree = skills != null ? scan(skills, windows) : null;
            result.runSftp("上传", sftp -> {
                upload(sftp, workspace, result.toSftpPath(result.directory), snapshot, false, windows);
                if (skillsTree != null) {
                    upload(sftp, skills, result.toSftpPath(result.skillsDirectory), skillsTree, true, windows);
                }
            });
            result.snapshot = snapshot;
            return result;
        } catch (RuntimeException e) {
            result.close();
            throw e;
        }
    }

    /**
     * 把远程工作目录的新增、修改、删除回写本地
     *
     * 执行期间本地有改动的保留本地，远端版本另存为冲突副本；有冲突或失败时，其余变更回写完后抛出异常
     */
    public void syncBack() {
        List<String> problems = new ArrayList<>();
        runSftp("回写", sftp -> {
            // 1. 先完整列出远程工作目录：超出上限时整体放弃，不改本地
            Tree<SftpATTRS> remote = new Tree<>();
            listRemote(sftp, toSftpPath(directory), "", remote);
            // 2. 远端已删除的文件：本地未改动的才删除
            for (Map.Entry<String, LocalFile> entry : snapshot.files.entrySet()) {
                if (!remote.files.containsKey(entry.getKey())) {
                    deleteLocalFile(entry.getKey(), entry.getValue(), problems);
                }
            }
            // 3. 远端已删除的目录：深的先删，非空的保留
            List<String> deletedDirectories = new ArrayList<>(snapshot.directories);
            deletedDirectories.removeAll(remote.directories);
            for (int i = deletedDirectories.size() - 1; i >= 0; i--) {
                deleteLocalDirectory(deletedDirectories.get(i), problems);
            }
            // 4. 远端新增的目录
            for (String path : remote.directories) {
                if (!snapshot.directories.contains(path)) {
                    try {
                        AiSessionWorkspaceUtils.createDirectories(workspace,
                                AiSessionWorkspaceUtils.resolvePath(workspace, path), null);
                    } catch (ServiceException e) {
                        problems.add(path + "（" + e.getMessage() + "）");
                    }
                }
            }
            // 5. 远端的文件：逐个比对内容后回写
            for (Map.Entry<String, SftpATTRS> entry : remote.files.entrySet()) {
                syncFile(sftp, entry.getKey(), entry.getValue(), problems);
            }
        });
        if (!problems.isEmpty()) {
            log.warn("[syncBack][远程工作目录({}) 未按远端结果回写数量({}) 明细({})]", directory, problems.size(), problems);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "命令已执行，以下文件未按远端结果回写："
                    + String.join("；", problems.subList(0, Math.min(problems.size(), MAX_PROBLEM_COUNT)))
                    + (problems.size() > MAX_PROBLEM_COUNT ? " 等 " + problems.size() + " 项" : ""));
        }
    }

    /**
     * 清理本次的远程临时目录；失败时只记录日志
     */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        // 只清理本类按模板创建的目录
        if (!isRemoteRoot(root, windows)) {
            return;
        }
        try {
            // Linux 的 Skills 为只读，先恢复写权限才能删除
            client.execute(windows ? AiSandboxSshClient.buildPowerShellCommand(String.format(WINDOWS_REMOVE_SCRIPT,
                    AiSandboxSshClient.quotePowerShell(root)))
                    : "chmod -R u+w -- " + quote(root) + " 2>/dev/null; rm -rf -- " + quote(root));
        } catch (RuntimeException e) {
            log.warn("[close][远程临时目录({}) 清理失败({})]", root, e.getMessage());
        }
    }

    /**
     * 在远程临时根下写入文件（例如说 Windows 的执行脚本），不在工作目录内，不会回写
     *
     * @param name    文件名
     * @param content 文件内容，按 UTF-8 写入
     * @return 文件在远端的绝对路径
     */
    public String writeRootFile(String name, String content) {
        String path = root + (windows ? "\\" : "/") + name;
        runSftp("写入", sftp -> sftp.put(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), toSftpPath(path)));
        return path;
    }

    /**
     * 判断远程临时根是否是按固定模板创建的目录
     */
    private static boolean isRemoteRoot(String root, boolean windows) {
        return windows ? AiSandboxSshClient.isWindowsTempDirectory(root, WINDOWS_ROOT_PREFIX)
                : root != null && REMOTE_ROOT_PATTERN.matcher(root).matches();
    }

    /**
     * 远端路径转为 SFTP 路径：Windows 为 /C:/... 形式，Linux 原样返回
     */
    private String toSftpPath(String path) {
        return windows ? AiSandboxSshClient.toSftpPath(path) : path;
    }

    // ==================== 回写 ====================

    /**
     * 回写远程文件：先下载到临时文件并计算哈希，内容与执行位都未变时跳过；执行期间本地有改动时保留本地，远端版本另存为冲突副本
     *
     * 内容不能超过列出时的大小，下载总量因此受列出时的总大小上限约束
     */
    private void syncFile(ChannelSftp sftp, String path, SftpATTRS attrs, List<String> problems) throws Exception {
        Path temp = Files.createTempFile("ai-sandbox-ssh-", ".tmp");
        try {
            // 1. 下载并比对：修改时间只到秒，同一秒内写入等长的内容只能靠哈希识别
            MessageDigest digest = SecureUtil.sha256().getDigest();
            try (InputStream in = sftp.get(toSftpPath(directory) + "/" + path); OutputStream out = Files.newOutputStream(temp)) {
                copy(in, out, attrs.getSize(), digest);
            }
            LocalFile origin = snapshot.files.get(path);
            // Windows 没有执行位（SFTP 按扩展名模拟），沿用快照
            boolean executable = windows ? origin != null && origin.executable : isExecutable(attrs);
            if (origin != null && origin.executable == executable && Arrays.equals(origin.hash, digest.digest())) {
                return;
            }
            // 2. 执行期间本地有改动（含新建同名）：保留本地，远端版本另存
            Path local = AiSessionWorkspaceUtils.resolvePath(workspace, path);
            if (Files.exists(local, LinkOption.NOFOLLOW_LINKS) && (origin == null || !isLocalUnchanged(local, origin))) {
                String conflictPath = getConflictPath(path);
                writeLocal(AiSessionWorkspaceUtils.resolvePath(workspace, conflictPath), temp, executable);
                problems.add(path + "（执行期间本地有改动，保留本地，远端版本另存为 " + conflictPath + "）");
                return;
            }
            // 3. 覆盖本地
            writeLocal(local, temp, executable);
        } catch (ServiceException e) {
            // 路径不安全、写入失败，或远端文件在列出后仍在变大
            problems.add(path + "（" + e.getMessage() + "）");
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * 删除远端已删除的本地文件：执行期间本地有改动的保留
     */
    private void deleteLocalFile(String path, LocalFile origin, List<String> problems) {
        try {
            Path local = AiSessionWorkspaceUtils.resolvePath(workspace, path);
            if (!Files.exists(local, LinkOption.NOFOLLOW_LINKS)) {
                return;
            }
            if (!isLocalUnchanged(local, origin)) {
                problems.add(path + "（远端已删除，执行期间本地有改动，保留本地）");
                return;
            }
            AiSessionWorkspaceUtils.delete(local);
        } catch (ServiceException e) {
            problems.add(path + "（" + e.getMessage() + "）");
        }
    }

    /**
     * 删除远端已删除的本地目录：目录下还有保留的文件时保留
     */
    private void deleteLocalDirectory(String path, List<String> problems) {
        try {
            Path local = AiSessionWorkspaceUtils.resolvePath(workspace, path);
            if (Files.isDirectory(local, LinkOption.NOFOLLOW_LINKS)) {
                Files.deleteIfExists(local);
            }
        } catch (DirectoryNotEmptyException ignored) {
            // 目录下有保留的文件（本地改动、未同步的文件名），不算失败
        } catch (ServiceException e) {
            problems.add(path + "（" + e.getMessage() + "）");
        } catch (IOException e) {
            problems.add(path + "（删除目录失败）");
        }
    }

    /**
     * 获得冲突副本的路径：「原路径.remote」，已存在时依次加序号
     */
    private String getConflictPath(String path) {
        for (int i = 0; i < MAX_FILE_COUNT; i++) {
            String conflictPath = path + CONFLICT_SUFFIX + (i == 0 ? "" : "-" + i);
            if (!Files.exists(AiSessionWorkspaceUtils.resolvePath(workspace, conflictPath), LinkOption.NOFOLLOW_LINKS)) {
                return conflictPath;
            }
        }
        throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "冲突副本过多");
    }

    /**
     * 写入本地文件：经 {@link AiSessionWorkspaceUtils#writeFile} 写入，不会写到符号链接指向的位置
     */
    private void writeLocal(Path local, Path temp, boolean executable) throws IOException {
        try (InputStream in = Files.newInputStream(temp)) {
            AiSessionWorkspaceUtils.writeFile(workspace, local, in, null);
        }
        if (executable) {
            try {
                Files.setPosixFilePermissions(local, PosixFilePermissions.fromString("rwxr-xr-x"));
            } catch (UnsupportedOperationException ignored) {
                // 宿主机不支持 POSIX 权限（Windows）时不保留执行位
            }
        }
    }

    /**
     * 本地文件是否仍是快照时的内容：按大小与哈希比对，不依赖修改时间
     */
    private static boolean isLocalUnchanged(Path local, LocalFile origin) {
        try {
            if (!Files.isRegularFile(local, LinkOption.NOFOLLOW_LINKS) || Files.size(local) != origin.size) {
                return false;
            }
            MessageDigest digest = SecureUtil.sha256().getDigest();
            try (InputStream in = Files.newInputStream(local, LinkOption.NOFOLLOW_LINKS)) {
                copy(in, null, origin.size, digest);
            }
            return Arrays.equals(origin.hash, digest.digest());
        } catch (IOException | ServiceException e) {
            // 读不到或读取期间变大，按有改动处理，保留本地
            return false;
        }
    }

    // ==================== 本地 ====================

    /**
     * 扫描本地目录：不跟随符号链接，只收录普通文件与目录；读取失败时抛出异常，不带着缺失的文件执行
     *
     * 远端是 Windows 时，跳过 Windows 不允许的文件名，以及与已收录的路径只有大小写不同的文件、目录：
     * 它们不上传、不计入快照，回写时不会被当作远端已删除
     */
    private static Tree<LocalFile> scan(Path root, boolean windows) {
        Tree<LocalFile> tree = new Tree<>();
        Set<String> windowsPaths = new HashSet<>();
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                    if (dir.equals(root)) {
                        return FileVisitResult.CONTINUE;
                    }
                    String path = AiSessionWorkspaceUtils.getRelativePath(root, dir);
                    if (!isValidName(dir.getFileName().toString()) || !isWindowsAccepted(path)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    tree.addDirectory(path);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (!attributes.isRegularFile() || !isValidName(file.getFileName().toString())) {
                        return FileVisitResult.CONTINUE;
                    }
                    String path = AiSessionWorkspaceUtils.getRelativePath(root, file);
                    if (isWindowsAccepted(path)) {
                        tree.addFile(path, attributes.size(),
                                new LocalFile(attributes.lastModifiedTime().toMillis(), isExecutable(file)));
                    }
                    return FileVisitResult.CONTINUE;
                }

                /**
                 * 远端是 Windows 时，判断路径能否原样建在远端：最后一级名称合法，且忽略大小写后没有重名
                 */
                private boolean isWindowsAccepted(String path) {
                    if (!windows) {
                        return true;
                    }
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    return !WINDOWS_INVALID_NAME_PATTERN.matcher(name).matches()
                            && windowsPaths.add(path.toUpperCase(Locale.ROOT));
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    // 子文件刚被删除的跳过；目录本身不存在、其它失败（如没有权限）不能静默缺失
                    if (file.equals(root)) {
                        throw exception(SANDBOX_UNAVAILABLE, "读取工作目录失败");
                    }
                    if (e instanceof NoSuchFileException) {
                        return FileVisitResult.CONTINUE;
                    }
                    throw exception(SANDBOX_UNAVAILABLE, "读取「" + AiSessionWorkspaceUtils.getRelativePath(root, file) + "」失败");
                }

            });
        } catch (IOException e) {
            log.warn("[scan][目录({}) 读取失败]", root, e);
            throw exception(SANDBOX_UNAVAILABLE, "读取工作目录失败");
        }
        return tree;
    }

    private static boolean isExecutable(Path file) {
        try {
            return Files.getPosixFilePermissions(file, LinkOption.NOFOLLOW_LINKS).contains(PosixFilePermission.OWNER_EXECUTE);
        } catch (UnsupportedOperationException | IOException e) {
            return false;
        }
    }

    // ==================== 远程 ====================

    /**
     * 上传目录树，同时计算内容哈希记入快照；只读时文件、目录都去掉写权限
     *
     * Windows 不设置权限：OpenSSH 只把写权限映射为只读属性，执行位没有意义；Skills 不回写，只读由提示约束
     */
    private static void upload(ChannelSftp sftp, Path localRoot, String remoteRoot, Tree<LocalFile> tree,
                               boolean readOnly, boolean windows) throws Exception {
        sftp.mkdir(remoteRoot);
        for (String path : tree.directories) {
            sftp.mkdir(remoteRoot + "/" + path);
        }
        long remaining = MAX_TOTAL_SIZE;
        for (Map.Entry<String, LocalFile> entry : tree.files.entrySet()) {
            String remotePath = remoteRoot + "/" + entry.getKey();
            LocalFile file = entry.getValue();
            MessageDigest digest = SecureUtil.sha256().getDigest();
            try (InputStream in = Files.newInputStream(localRoot.resolve(entry.getKey()), LinkOption.NOFOLLOW_LINKS);
                 OutputStream out = sftp.put(remotePath)) {
                file.size = copy(in, out, remaining, digest);
            }
            file.hash = digest.digest();
            remaining -= file.size;
            sftp.setMtime(remotePath, (int) (file.mtime / 1000));
            if (!windows) {
                sftp.chmod((file.executable ? 0111 : 0) | (readOnly ? 0444 : 0644), remotePath);
            }
        }
        if (readOnly && !windows) {
            List<String> directories = new ArrayList<>(tree.directories);
            for (int i = directories.size() - 1; i >= 0; i--) {
                sftp.chmod(0555, remoteRoot + "/" + directories.get(i));
            }
            sftp.chmod(0555, remoteRoot);
        }
    }

    /**
     * 递归列出远程目录：不进入符号链接，跳过特殊文件与不安全的文件名
     */
    private static void listRemote(ChannelSftp sftp, String remoteDirectory, String prefix,
                                   Tree<SftpATTRS> tree) throws Exception {
        List<ChannelSftp.LsEntry> entries = new ArrayList<>();
        sftp.ls(remoteDirectory, entry -> {
            // 先过滤（含 . 与 ..）再计数：被跳过的条目不能占用数量，否则截断后漏列的文件会被当作已删除
            SftpATTRS attrs = entry.getAttrs();
            if (!isValidName(entry.getFilename()) || attrs.isLink() || !(attrs.isDir() || attrs.isReg())) {
                return ChannelSftp.LsEntrySelector.CONTINUE;
            }
            entries.add(entry);
            // 超过数量即停止读取，避免超大目录全部读入内存
            return tree.count() + entries.size() > MAX_FILE_COUNT
                    ? ChannelSftp.LsEntrySelector.BREAK : ChannelSftp.LsEntrySelector.CONTINUE;
        });
        // 列表被截断时整体拒绝回写
        if (tree.count() + entries.size() > MAX_FILE_COUNT) {
            throw exception(SANDBOX_UNAVAILABLE, "工作目录的文件数超过 " + MAX_FILE_COUNT + " 个");
        }
        for (ChannelSftp.LsEntry entry : entries) {
            SftpATTRS attrs = entry.getAttrs();
            String path = prefix + entry.getFilename();
            if (attrs.isDir()) {
                tree.addDirectory(path);
                listRemote(sftp, remoteDirectory + "/" + entry.getFilename(), path + "/", tree);
            } else {
                tree.addFile(path, attrs.getSize(), attrs);
            }
        }
    }

    /**
     * 打开 SFTP 通道执行操作：用完断开，异常统一转换为沙箱不可用
     */
    private void runSftp(String action, SftpAction callback) {
        ChannelSftp sftp = null;
        try {
            sftp = client.openSftp();
            callback.run(sftp);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[runSftp][远程工作目录({}) 操作({}) 失败]", root, action, e);
            throw exception(SANDBOX_UNAVAILABLE, "远程工作目录" + action + "失败");
        } finally {
            if (sftp != null) {
                sftp.disconnect();
            }
        }
    }

    // ==================== 工具 ====================

    /**
     * 复制内容并计算哈希，超过上限时抛出异常
     *
     * @param out 输出流；只计算哈希时为 null
     * @return 复制的字节数
     */
    private static long copy(InputStream in, OutputStream out, long maxSize, MessageDigest digest) throws IOException {
        byte[] buffer = new byte[8192];
        long size = 0;
        int length;
        while ((length = in.read(buffer)) != -1) {
            size += length;
            if (size > maxSize) {
                throw exception(SANDBOX_UNAVAILABLE, "工作目录的文件总大小超过上限，或文件在同步期间仍在变化");
            }
            digest.update(buffer, 0, length);
            if (out != null) {
                out.write(buffer, 0, length);
            }
        }
        return size;
    }

    /**
     * 校验文件名：排除 SFTP 会当作通配符的 * ? \，以及路径分隔、. 与 ..
     */
    private static boolean isValidName(String name) {
        return StrUtil.isNotEmpty(name) && !".".equals(name) && !"..".equals(name)
                && name.length() <= AiSessionWorkspaceUtils.NAME_MAX_LENGTH
                && !StrUtil.containsAny(name, '/', '\\', '*', '?', '\0');
    }

    private static boolean isExecutable(SftpATTRS attrs) {
        return (attrs.getPermissions() & 0100) != 0;
    }

    private static String quote(String value) {
        return "'" + StrUtil.replace(value, "'", "'\\''") + "'";
    }

    @FunctionalInterface
    private interface SftpAction {

        void run(ChannelSftp sftp) throws Exception;

    }

    /**
     * 本地文件在快照时的状态
     */
    private static final class LocalFile {

        /**
         * 修改时间（毫秒）：上传后远程文件的修改时间设为它的秒数，供 make 等工具使用，不用于判断变更
         */
        private final long mtime;
        /**
         * 属主是否有执行位：上传时保留到远端，回写时与远端比对
         */
        private final boolean executable;
        /**
         * 上传的字节数：上传时计算，与远端的内容一致
         */
        private long size;
        /**
         * 上传内容的哈希（SHA-256）：上传时计算，与远端的内容一致
         */
        private byte[] hash;

        private LocalFile(long mtime, boolean executable) {
            this.mtime = mtime;
            this.executable = executable;
        }

    }

    /**
     * 目录树：相对路径以 / 分隔并排序（上级目录在前）；加入时校验文件数、层级与总大小
     */
    private static final class Tree<T> {

        /**
         * 文件：相对路径到文件信息（本地为快照状态，远程为 SFTP 属性）
         */
        private final Map<String, T> files = new TreeMap<>();
        /**
         * 目录的相对路径
         */
        private final Set<String> directories = new TreeSet<>();
        /**
         * 已加入文件的总大小（字节）
         */
        private long size;

        private int count() {
            return files.size() + directories.size();
        }

        private void addDirectory(String path) {
            validate(path, 0);
            directories.add(path);
        }

        private void addFile(String path, long fileSize, T file) {
            validate(path, fileSize);
            files.put(path, file);
            size += fileSize;
        }

        private void validate(String path, long fileSize) {
            if (count() >= MAX_FILE_COUNT) {
                throw exception(SANDBOX_UNAVAILABLE, "工作目录的文件数超过 " + MAX_FILE_COUNT + " 个");
            }
            if (StrUtil.count(path, '/') >= MAX_DEPTH) {
                throw exception(SANDBOX_UNAVAILABLE, "工作目录的层级超过 " + MAX_DEPTH + " 级");
            }
            if (size + fileSize > MAX_TOTAL_SIZE) {
                throw exception(SANDBOX_UNAVAILABLE, "工作目录的文件总大小超过上限");
            }
        }

    }

}
