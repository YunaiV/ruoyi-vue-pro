package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.SftpATTRS;
import com.jcraft.jsch.SftpException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_WORKSPACE_FILE_OPERATE_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxSshWorkspace} 的单元测试：控制命令由本机 bash 执行，SFTP 通道映射到本机文件系统，远端即本机的另一个临时目录；
 * 远端 Windows 的用例只模拟 PowerShell 的返回，SFTP 的 /C:/... 路径映射到本机目录
 *
 * @author 芋道源码
 */
@DisabledOnOs(OS.WINDOWS)
public class AiSandboxSshWorkspaceTest {

    @TempDir
    Path tempDir;

    private Path workspace;
    private Path skills;
    private AiSandboxSshClient client;
    private ChannelSftp sftp;
    /**
     * mktemp 创建的远程临时根，用例结束后兜底清理
     */
    private final List<String> remoteRoots = new ArrayList<>();

    @BeforeEach
    public void setUp() throws Exception {
        workspace = Files.createDirectory(tempDir.resolve("workspace"));
        skills = Files.createDirectory(tempDir.resolve("skills"));
        sftp = mockSftp();
        client = mock(AiSandboxSshClient.class);
        when(client.openSftp()).thenReturn(sftp);
        when(client.execute(anyString())).thenAnswer(invocation -> {
            String command = invocation.getArgument(0);
            String output = bash(command);
            if (AiSandboxSshWorkspace.MKTEMP_COMMAND.equals(command)) {
                remoteRoots.add(output.trim());
            }
            return output;
        });
    }

    @AfterEach
    public void tearDown() throws Exception {
        for (String root : remoteRoots) {
            bash("chmod -R u+w '" + root + "' 2>/dev/null; rm -rf '" + root + "'");
        }
    }

    @Test
    public void testSyncBack_success() throws Exception {
        // mock 数据（本地工作目录：普通文件、可执行文件、空目录、指向外部的链接；Skills）
        write(workspace.resolve("keep.txt"), "keep");
        write(workspace.resolve("edit.txt"), "old");
        write(workspace.resolve("remove.txt"), "remove");
        write(workspace.resolve("bin/run.sh"), "echo hi");
        Files.setPosixFilePermissions(workspace.resolve("bin/run.sh"), PosixFilePermissions.fromString("rwxr-xr-x"));
        Files.createDirectory(workspace.resolve("empty"));
        Files.createSymbolicLink(workspace.resolve("link"), skills);
        write(skills.resolve("demo/SKILL.md"), "skill");

        Path root;
        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, skills)) {
            // 断言：快照上传到同一临时根下的工作目录与 Skills，执行位保留，链接不上传，Skills 只读
            Path directory = Paths.get(remote.getDirectory());
            Path skillsDirectory = Paths.get(remote.getSkillsDirectory());
            root = directory.getParent();
            assertTrue(root.toString().matches("/tmp/ai1-sandbox-[A-Za-z0-9]{8}"), root.toString());
            assertEquals(root, skillsDirectory.getParent());
            assertEquals("keep", read(directory.resolve("keep.txt")));
            assertTrue(getPermissions(directory.resolve("bin/run.sh")).contains(PosixFilePermission.OWNER_EXECUTE));
            assertFalse(getPermissions(directory.resolve("keep.txt")).contains(PosixFilePermission.OWNER_EXECUTE));
            assertTrue(Files.isDirectory(directory.resolve("empty")));
            assertFalse(Files.exists(directory.resolve("link"), LinkOption.NOFOLLOW_LINKS));
            assertEquals("skill", read(skillsDirectory.resolve("demo/SKILL.md")));
            assertFalse(getPermissions(skillsDirectory.resolve("demo/SKILL.md")).contains(PosixFilePermission.OWNER_WRITE));
            assertFalse(getPermissions(skillsDirectory.resolve("demo")).contains(PosixFilePermission.OWNER_WRITE));
            // 准备参数：远端命令修改、新增、删除，加执行位，并创建指向外部的链接
            bash("cd '" + directory + "' && echo new >> edit.txt && mkdir -p out/sub && echo b > out/sub/b.txt"
                    + " && rm remove.txt && rmdir empty && chmod +x keep.txt && ln -s /etc/hosts evil");

            // 调用
            remote.syncBack();
            // 断言：变更回写本地
            assertEquals("keep", read(workspace.resolve("keep.txt")));
            assertTrue(getPermissions(workspace.resolve("keep.txt")).contains(PosixFilePermission.OWNER_EXECUTE));
            assertEquals("oldnew\n", read(workspace.resolve("edit.txt")));
            assertEquals("b\n", read(workspace.resolve("out/sub/b.txt")));
            assertFalse(Files.exists(workspace.resolve("remove.txt")));
            assertFalse(Files.exists(workspace.resolve("empty")));
            // 断言：远端的链接不回写，本地的链接与 Skills 不受影响
            assertFalse(Files.exists(workspace.resolve("evil"), LinkOption.NOFOLLOW_LINKS));
            assertTrue(Files.isSymbolicLink(workspace.resolve("link")));
            assertEquals("skill", read(skills.resolve("demo/SKILL.md")));
        }
        // 断言：关闭后远程临时根被清理（包括只读的 Skills）
        assertFalse(Files.exists(root));
    }

    @Test
    public void testSyncBack_sameSizeAndMtime() throws Exception {
        // mock 数据
        write(workspace.resolve("input.txt"), "input");

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, null)) {
            // 准备参数：远端写入等长的内容，并还原修改时间
            bash("cd '" + remote.getDirectory() + "' && cp -p input.txt ../input.ref"
                    + " && printf other > input.txt && touch -r ../input.ref input.txt");

            // 调用
            remote.syncBack();
            // 断言：按内容识别出修改
            assertEquals("other", read(workspace.resolve("input.txt")));
        }
    }

    @Test
    public void testSyncBack_conflict() throws Exception {
        // mock 数据
        write(workspace.resolve("a.txt"), "a");
        write(workspace.resolve("b.txt"), "b");
        FileTime mtime = Files.getLastModifiedTime(workspace.resolve("a.txt"));

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, null)) {
            assertNull(remote.getSkillsDirectory());
            // 准备参数：远端修改 a、删除 b、新增 c 与 d；执行期间本地把 a 改成等长内容且修改时间不变，修改 b，新建 c
            bash("cd '" + remote.getDirectory() + "' && echo remote > a.txt && rm b.txt"
                    + " && echo remote > c.txt && echo remote > d.txt");
            write(workspace.resolve("a.txt"), "A");
            Files.setLastModifiedTime(workspace.resolve("a.txt"), mtime);
            write(workspace.resolve("b.txt"), "local-b");
            write(workspace.resolve("c.txt"), "local-c");

            // 调用，并断言异常
            assertServiceException(remote::syncBack, SESSION_WORKSPACE_FILE_OPERATE_FAIL,
                    "命令已执行，以下文件未按远端结果回写："
                            + "b.txt（远端已删除，执行期间本地有改动，保留本地）；"
                            + "a.txt（执行期间本地有改动，保留本地，远端版本另存为 a.txt.remote）；"
                            + "c.txt（执行期间本地有改动，保留本地，远端版本另存为 c.txt.remote）");
            // 断言：本地改动保留，远端版本另存，没有冲突的 d 照常回写
            assertEquals("A", read(workspace.resolve("a.txt")));
            assertEquals("remote\n", read(workspace.resolve("a.txt.remote")));
            assertEquals("local-b", read(workspace.resolve("b.txt")));
            assertEquals("local-c", read(workspace.resolve("c.txt")));
            assertEquals("remote\n", read(workspace.resolve("c.txt.remote")));
            assertEquals("remote\n", read(workspace.resolve("d.txt")));
        }
    }

    @Test
    public void testSyncBack_unsafePath() throws Exception {
        // mock 数据（本地 link 是指向外部目录的链接，不上传）
        Path outside = Files.createDirectory(tempDir.resolve("outside"));
        Files.createSymbolicLink(workspace.resolve("link"), outside);

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, null)) {
            // 准备参数：远端在同名位置创建目录和文件
            bash("cd '" + remote.getDirectory() + "' && mkdir link && echo x > link/f.txt");

            // 调用，并断言异常：不只记录日志
            assertServiceException(remote::syncBack, SESSION_WORKSPACE_FILE_OPERATE_FAIL,
                    "命令已执行，以下文件未按远端结果回写："
                            + "link（路径不正确：不支持符号链接）；link/f.txt（路径不正确：不支持符号链接）");
            // 断言：没有写到链接指向的位置
            assertFalse(Files.exists(outside.resolve("f.txt")));
        }
    }

    @Test
    public void testSyncBack_tooDeep() throws Exception {
        // mock 数据
        write(workspace.resolve("a.txt"), "a");

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, null)) {
            // 准备参数：远端删除 a、新增文件，并创建超过层级上限的目录
            bash("cd '" + remote.getDirectory() + "' && rm a.txt && echo x > new.txt && mkdir -p "
                    + StrUtil.repeatAndJoin("d", AiSandboxSshWorkspace.MAX_DEPTH + 1, "/"));

            // 调用，并断言异常
            assertServiceException(remote::syncBack, SANDBOX_UNAVAILABLE,
                    "工作目录的层级超过 " + AiSandboxSshWorkspace.MAX_DEPTH + " 级");
            // 断言：整体放弃，本地不变
            assertEquals("a", read(workspace.resolve("a.txt")));
            assertFalse(Files.exists(workspace.resolve("new.txt")));
            assertFalse(Files.exists(workspace.resolve("d")));
        }
    }

    @Test
    public void testSyncBack_skippedEntriesNotCounted() throws Exception {
        // mock 数据
        write(workspace.resolve("a.txt"), "a");

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, null)) {
            // 准备参数：远端创建超过数量上限的符号链接，列目录时排在 a.txt 之前
            Path directory = Paths.get(remote.getDirectory());
            for (int i = 0; i <= AiSandboxSshWorkspace.MAX_FILE_COUNT; i++) {
                Files.createSymbolicLink(directory.resolve(String.format("%05d", i)), Paths.get("/etc/hosts"));
            }

            // 调用
            remote.syncBack();
            // 断言：跳过的链接不占数量，a.txt 没有因列表截断被误删，链接不回写
            assertEquals("a", read(workspace.resolve("a.txt")));
            assertFalse(Files.exists(workspace.resolve("00000"), LinkOption.NOFOLLOW_LINKS));
        }
    }

    @Test
    public void testSyncBack_tooManyFiles() throws Exception {
        // mock 数据
        write(workspace.resolve("a.txt"), "a");

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(client, workspace, null)) {
            // 准备参数：远端删除 a，并创建超过数量上限的文件
            Path directory = Paths.get(remote.getDirectory());
            Files.delete(directory.resolve("a.txt"));
            for (int i = 0; i <= AiSandboxSshWorkspace.MAX_FILE_COUNT; i++) {
                Files.createFile(directory.resolve(String.format("%05d", i)));
            }

            // 调用，并断言异常
            assertServiceException(remote::syncBack, SANDBOX_UNAVAILABLE,
                    "工作目录的文件数超过 " + AiSandboxSshWorkspace.MAX_FILE_COUNT + " 个");
            // 断言：列表截断时整体拒绝回写，本地不变
            assertEquals("a", read(workspace.resolve("a.txt")));
            assertFalse(Files.exists(workspace.resolve("00000")));
        }
    }

    @Test
    public void testPrepare_workspaceNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> AiSandboxSshWorkspace.prepare(client, tempDir.resolve("missing"), null),
                SANDBOX_UNAVAILABLE, "读取工作目录失败");
        // 断言：远程临时根已清理，不打开 SFTP
        assertEquals(1, remoteRoots.size());
        assertFalse(Files.exists(Paths.get(remoteRoots.get(0))));
        verify(client, never()).openSftp();
    }

    @Test
    public void testPrepare_uploadFail() throws Exception {
        // mock 数据
        write(workspace.resolve("a.txt"), "a");
        // mock 方法（上传失败）
        doThrow(new SftpException(ChannelSftp.SSH_FX_FAILURE, "failure")).when(sftp).put(anyString());

        // 调用，并断言异常
        assertServiceException(() -> AiSandboxSshWorkspace.prepare(client, workspace, null),
                SANDBOX_UNAVAILABLE, "远程工作目录上传失败");
        // 断言：远程临时根已清理，SFTP 通道已断开，本地不变
        assertEquals(1, remoteRoots.size());
        assertFalse(Files.exists(Paths.get(remoteRoots.get(0))));
        verify(sftp).disconnect();
        assertEquals("a", read(workspace.resolve("a.txt")));
    }

    @Test
    public void testPrepare_invalidRemoteRoot() throws Exception {
        // mock 方法（mktemp 返回不符合模板的目录、混入其它输出）
        doReturn("/tmp/ai1-sandbox-abc\n", "motd\n/tmp/ai1-sandbox-AbCd1234")
                .when(client).execute(AiSandboxSshWorkspace.MKTEMP_COMMAND);

        // 调用，并断言异常
        assertServiceException(() -> AiSandboxSshWorkspace.prepare(client, workspace, null),
                SANDBOX_UNAVAILABLE, "远程临时目录不正确");
        assertServiceException(() -> AiSandboxSshWorkspace.prepare(client, workspace, null),
                SANDBOX_UNAVAILABLE, "远程临时目录不正确");
        // 断言：不打开 SFTP，也不执行清理命令
        verify(client, never()).openSftp();
        verify(client, times(2)).execute(anyString());
    }

    @Test
    public void testPrepare_windows() throws Exception {
        // mock 数据（本地工作目录：普通文件、Windows 不允许的文件名；Skills）
        write(workspace.resolve("a.txt"), "a");
        write(workspace.resolve("中文.txt"), "中文");
        write(workspace.resolve("bad:name.txt"), "keep");
        write(workspace.resolve("CON.txt"), "keep");
        write(skills.resolve("demo/SKILL.md"), "skill");
        // mock 方法（远端 Windows：临时根在用户临时目录下，SFTP 的 /C:/... 映射到本机目录）
        String windowsRoot = "C:\\Users\\张三\\AppData\\Local\\Temp\\ai1-sandbox-ab12cd34";
        String sftpRoot = "/C:/Users/张三/AppData/Local/Temp/ai1-sandbox-ab12cd34";
        Path remoteRoot = Files.createDirectory(tempDir.resolve("remote"));
        ChannelSftp windowsSftp = mockSftp(path -> {
            assertTrue(path.startsWith(sftpRoot), path);
            return Paths.get(remoteRoot + path.substring(sftpRoot.length()));
        });
        AiSandboxSshClient windowsClient = mock(AiSandboxSshClient.class);
        when(windowsClient.isWindows()).thenReturn(true);
        when(windowsClient.openSftp()).thenReturn(windowsSftp);
        when(windowsClient.execute(anyString())).thenReturn(windowsRoot + "\r\n", "");

        try (AiSandboxSshWorkspace remote = AiSandboxSshWorkspace.prepare(windowsClient, workspace, skills)) {
            // 断言：远端路径按 Windows 格式；Windows 不允许的文件名不上传；不设置权限
            assertEquals(windowsRoot, remote.getRoot());
            assertEquals(windowsRoot + "\\workspace", remote.getDirectory());
            assertEquals(windowsRoot + "\\skills", remote.getSkillsDirectory());
            assertEquals("中文", read(remoteRoot.resolve("workspace/中文.txt")));
            assertEquals("skill", read(remoteRoot.resolve("skills/demo/SKILL.md")));
            assertFalse(Files.exists(remoteRoot.resolve("workspace/bad:name.txt")));
            assertFalse(Files.exists(remoteRoot.resolve("workspace/CON.txt")));
            verify(windowsSftp, never()).chmod(anyInt(), anyString());
            // 准备参数：远端修改 a.txt（SFTP 报告执行位）、新增 b.txt
            write(remoteRoot.resolve("workspace/a.txt"), "remote");
            Files.setPosixFilePermissions(remoteRoot.resolve("workspace/a.txt"), PosixFilePermissions.fromString("rwxr-xr-x"));
            write(remoteRoot.resolve("workspace/b.txt"), "b");

            // 调用
            remote.syncBack();
            // 断言：变更回写本地，不带 Windows 模拟的执行位；没有上传的文件不当作远端已删除
            assertEquals("remote", read(workspace.resolve("a.txt")));
            assertFalse(getPermissions(workspace.resolve("a.txt")).contains(PosixFilePermission.OWNER_EXECUTE));
            assertEquals("b", read(workspace.resolve("b.txt")));
            assertEquals("keep", read(workspace.resolve("bad:name.txt")));
            assertEquals("keep", read(workspace.resolve("CON.txt")));

            // 调用：在临时根下写入执行脚本
            assertEquals(windowsRoot + "\\exec.ps1", remote.writeRootFile("exec.ps1", "Write-Output '中文'"));
            assertEquals("Write-Output '中文'", read(remoteRoot.resolve("exec.ps1")));
        }
        // 断言：创建与清理都经 PowerShell，清理只针对本次临时根，且不进入链接
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(windowsClient, times(2)).execute(captor.capture());
        assertTrue(AiSandboxSshClientTest.decodePowerShell(captor.getAllValues().get(0)).contains("'ai1-sandbox-'"));
        String cleanup = AiSandboxSshClientTest.decodePowerShell(captor.getAllValues().get(1));
        assertTrue(cleanup.contains("$root = '" + windowsRoot + "'") && cleanup.contains("ReparsePoint"), cleanup);
    }

    @Test
    public void testPrepare_windowsInvalidRemoteRoot() {
        // mock 方法（远端 Windows 返回不符合模板的目录）
        AiSandboxSshClient windowsClient = mock(AiSandboxSshClient.class);
        when(windowsClient.isWindows()).thenReturn(true);
        when(windowsClient.execute(anyString())).thenReturn("C:\\Windows\\..\\ai1-sandbox-ab12cd34", "/tmp/ai1-sandbox-AbCd1234");

        // 调用，并断言异常
        assertServiceException(() -> AiSandboxSshWorkspace.prepare(windowsClient, workspace, null),
                SANDBOX_UNAVAILABLE, "远程临时目录不正确");
        assertServiceException(() -> AiSandboxSshWorkspace.prepare(windowsClient, workspace, null),
                SANDBOX_UNAVAILABLE, "远程临时目录不正确");
        // 断言：不打开 SFTP，也不执行清理命令
        verify(windowsClient, never()).openSftp();
        verify(windowsClient, times(2)).execute(anyString());
    }

    // ==================== 远端模拟 ====================

    private static String bash(String command) throws Exception {
        Process process = new ProcessBuilder("/bin/bash", "-c", command).redirectErrorStream(true).start();
        String output = IoUtil.readUtf8(process.getInputStream());
        if (process.waitFor() != 0) {
            throw new IllegalStateException("命令执行失败：" + output);
        }
        return output;
    }

    /**
     * 模拟 SFTP 通道：远程路径即本机路径
     */
    private static ChannelSftp mockSftp() throws Exception {
        return mockSftp(Paths::get);
    }

    /**
     * 模拟 SFTP 通道：远程路径按 resolver 映射到本机路径
     */
    private static ChannelSftp mockSftp(Function<String, Path> resolver) throws Exception {
        ChannelSftp sftp = mock(ChannelSftp.class);
        doAnswer(invocation -> Files.createDirectory(resolver.apply(invocation.getArgument(0))))
                .when(sftp).mkdir(anyString());
        when(sftp.put(anyString())).thenAnswer(invocation -> Files.newOutputStream(resolver.apply(invocation.getArgument(0))));
        doAnswer(invocation -> Files.copy(invocation.<InputStream>getArgument(0), resolver.apply(invocation.getArgument(1))))
                .when(sftp).put(any(InputStream.class), anyString());
        when(sftp.get(anyString())).thenAnswer(invocation -> Files.newInputStream(resolver.apply(invocation.getArgument(0))));
        doAnswer(invocation -> Files.setLastModifiedTime(resolver.apply(invocation.getArgument(0)),
                FileTime.from(invocation.<Integer>getArgument(1), TimeUnit.SECONDS)))
                .when(sftp).setMtime(anyString(), anyInt());
        doAnswer(invocation -> Files.setPosixFilePermissions(resolver.apply(invocation.getArgument(1)),
                toPermissions(invocation.<Integer>getArgument(0))))
                .when(sftp).chmod(anyInt(), anyString());
        doAnswer(invocation -> {
            ls(resolver.apply(invocation.getArgument(0)), invocation.getArgument(1));
            return null;
        }).when(sftp).ls(anyString(), any(ChannelSftp.LsEntrySelector.class));
        return sftp;
    }

    /**
     * 模拟 SFTP 列目录：含 . 条目，其余按名称排序，属性不跟随符号链接
     */
    private static void ls(Path directory, ChannelSftp.LsEntrySelector selector) throws IOException {
        List<Path> children = new ArrayList<>();
        children.add(directory);
        try (Stream<Path> stream = Files.list(directory)) {
            stream.sorted().forEach(children::add);
        }
        for (int i = 0; i < children.size(); i++) {
            PosixFileAttributes attributes = Files.readAttributes(children.get(i), PosixFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            SftpATTRS attrs = mock(SftpATTRS.class);
            when(attrs.isDir()).thenReturn(attributes.isDirectory());
            when(attrs.isReg()).thenReturn(attributes.isRegularFile());
            when(attrs.isLink()).thenReturn(attributes.isSymbolicLink());
            when(attrs.getSize()).thenReturn(attributes.size());
            when(attrs.getMTime()).thenReturn((int) attributes.lastModifiedTime().to(TimeUnit.SECONDS));
            when(attrs.getPermissions()).thenReturn(toMode(attributes.permissions()));
            ChannelSftp.LsEntry entry = mock(ChannelSftp.LsEntry.class);
            when(entry.getFilename()).thenReturn(i == 0 ? "." : children.get(i).getFileName().toString());
            when(entry.getAttrs()).thenReturn(attrs);
            if (selector.select(entry) == ChannelSftp.LsEntrySelector.BREAK) {
                return;
            }
        }
    }

    /**
     * 权限位转换：PosixFilePermission 的声明顺序与 rwxrwxrwx 一致
     */
    private static Set<PosixFilePermission> toPermissions(int mode) {
        Set<PosixFilePermission> permissions = EnumSet.noneOf(PosixFilePermission.class);
        for (PosixFilePermission permission : PosixFilePermission.values()) {
            if ((mode & (1 << (8 - permission.ordinal()))) != 0) {
                permissions.add(permission);
            }
        }
        return permissions;
    }

    private static int toMode(Set<PosixFilePermission> permissions) {
        int mode = 0;
        for (PosixFilePermission permission : permissions) {
            mode |= 1 << (8 - permission.ordinal());
        }
        return mode;
    }

    // ==================== 本地文件 ====================

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private static Set<PosixFilePermission> getPermissions(Path file) throws IOException {
        return Files.getPosixFilePermissions(file, LinkOption.NOFOLLOW_LINKS);
    }

}
