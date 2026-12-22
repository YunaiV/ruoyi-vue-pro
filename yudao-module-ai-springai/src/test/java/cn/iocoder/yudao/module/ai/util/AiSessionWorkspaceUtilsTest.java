package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.workspace.AiSessionWorkspaceRespVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_WORKSPACE_FILE_OPERATE_FAIL;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_WORKSPACE_PATH_INVALID;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_WORKSPACE_ZIP_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSessionWorkspaceUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiSessionWorkspaceUtilsTest {

    @TempDir
    Path tempDir;

    /**
     * 会话目录
     */
    private Path root;
    /**
     * 会话目录之外的目录：符号链接的目标
     */
    private Path outside;

    @BeforeEach
    public void setUp() throws IOException {
        root = Files.createDirectory(tempDir.resolve("session"));
        outside = Files.createDirectory(tempDir.resolve("outside"));
        Files.write(outside.resolve("secret.txt"), "secret".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void testResolvePath_success() {
        assertEquals(root.resolve("a").resolve("b.txt"), AiSessionWorkspaceUtils.resolvePath(root, "a/b.txt"));
        assertEquals(root.resolve("a").resolve("b.txt"), AiSessionWorkspaceUtils.resolvePath(root, "a\\./b.txt"));
        assertEquals(root, AiSessionWorkspaceUtils.resolveDirectory(root, ""));
        assertEquals(root, AiSessionWorkspaceUtils.resolveDirectory(root, null));
    }

    @Test
    public void testResolvePath_invalid() {
        // 为空、绝对路径、..、过长、空字符
        for (String path : Arrays.asList("", ".", "/etc/passwd", "../outside/secret.txt", "a/../../b", "a\\..\\b",
                StrUtil.repeat("a", 256), "a\0b")) {
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> AiSessionWorkspaceUtils.resolvePath(root, path), path);
            assertEquals(SESSION_WORKSPACE_PATH_INVALID.getCode(), exception.getCode(), path);
        }
    }

    @Test
    public void testResolvePath_symbolicLink() throws IOException {
        // 准备参数：沙箱里创建的、指向会话目录之外的链接
        Files.createSymbolicLink(root.resolve("link"), outside);
        Files.createSymbolicLink(root.resolve("file-link"), outside.resolve("secret.txt"));

        // 调用，并断言异常：途经链接、链接本身都拒绝
        for (String path : Arrays.asList("link", "link/secret.txt", "file-link")) {
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> AiSessionWorkspaceUtils.resolvePath(root, path), path);
            assertEquals(SESSION_WORKSPACE_PATH_INVALID.getCode(), exception.getCode(), path);
        }
    }

    @Test
    public void testResolvePath_keepSpaces() throws IOException {
        // 准备参数：同名、仅首尾空格不同的两个文件
        Files.write(root.resolve("a.txt"), "a".getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve(" a.txt "), "spaces".getBytes(StandardCharsets.UTF_8));

        // 调用，并断言：空格原样保留，各自解析到自己
        assertEquals(root.resolve(" a.txt "), AiSessionWorkspaceUtils.resolvePath(root, " a.txt "));
        assertEquals("spaces", new String(Files.readAllBytes(AiSessionWorkspaceUtils.resolvePath(root, " a.txt ")), StandardCharsets.UTF_8));
        assertEquals("a", new String(Files.readAllBytes(AiSessionWorkspaceUtils.resolvePath(root, "a.txt")), StandardCharsets.UTF_8));
        // 纯空格是以空格为名的文件或目录，不是会话目录本身
        assertEquals(root.resolve("  "), AiSessionWorkspaceUtils.resolvePath(root, "  "));
        assertEquals(root.resolve(" ").resolve("b.txt"), AiSessionWorkspaceUtils.resolvePath(root, " /b.txt"));
        assertNotEquals(root, AiSessionWorkspaceUtils.resolveDirectory(root, " "));
    }

    @Test
    public void testDelete_keepSpaces() throws IOException {
        // 准备参数：同名、仅末尾空格不同的两个文件
        Files.write(root.resolve("a.txt"), "a".getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("a.txt "), "space".getBytes(StandardCharsets.UTF_8));

        // 调用：删除带空格的那个
        AiSessionWorkspaceUtils.delete(AiSessionWorkspaceUtils.resolvePath(root, "a.txt "));
        // 断言：只删除了它，不带空格的还在
        assertFalse(Files.exists(root.resolve("a.txt ")));
        assertEquals("a", new String(Files.readAllBytes(root.resolve("a.txt")), StandardCharsets.UTF_8));
    }

    @Test
    public void testValidateFileName() {
        // 首尾空格原样保留
        assertEquals(" a.txt ", AiSessionWorkspaceUtils.validateFileName(" a.txt "));
        assertEquals("a.txt ", AiSessionWorkspaceUtils.validateFileName("dir/a.txt "));
        assertEquals("b.txt", AiSessionWorkspaceUtils.validateFileName("C:\\a\\b.txt"));
        assertEquals("报告.md", AiSessionWorkspaceUtils.validateFileName("dir/报告.md"));
        // 为空、空白、点段、空字符
        for (String name : Arrays.asList(null, "", "  ", ".", "..", "a/..", "a\\.", "dir/", "dir/  ", "a\0b")) {
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> AiSessionWorkspaceUtils.validateFileName(name), name);
            assertEquals(SESSION_WORKSPACE_PATH_INVALID.getCode(), exception.getCode(), name);
        }
    }

    @Test
    public void testValidateFileName_notOverwrite() throws IOException {
        // 准备参数：已有不带空格的同名文件
        Files.write(root.resolve("a.txt"), "old".getBytes(StandardCharsets.UTF_8));

        // 调用：上传首尾带空格的同名文件
        Path target = AiSessionWorkspaceUtils.resolvePath(root, AiSessionWorkspaceUtils.validateFileName(" a.txt "));
        AiSessionWorkspaceUtils.writeFile(root, target, new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8)), null);
        // 断言：写成另一个文件，没有覆盖已有文件
        assertEquals("new", new String(Files.readAllBytes(root.resolve(" a.txt ")), StandardCharsets.UTF_8));
        assertEquals("old", new String(Files.readAllBytes(root.resolve("a.txt")), StandardCharsets.UTF_8));
    }

    @Test
    public void testListFiles() throws IOException {
        // 准备参数：目录、文件、链接
        Files.createDirectories(root.resolve("src"));
        Files.write(root.resolve("src").resolve("a.py"), "print(1)".getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("README.md"), "# hi".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(root.resolve("empty"));
        Files.createSymbolicLink(root.resolve("link"), outside);

        // 调用
        List<AiSessionWorkspaceRespVO.File> files = AiSessionWorkspaceUtils.listFiles(root);
        // 断言：按路径排序，链接不展示、不跟随
        assertEquals(Arrays.asList("README.md", "empty", "src", "src/a.py"),
                files.stream().map(AiSessionWorkspaceRespVO.File::getPath).collect(Collectors.toList()));
        assertEquals(Arrays.asList(false, true, true, false),
                files.stream().map(AiSessionWorkspaceRespVO.File::getDirectory).collect(Collectors.toList()));
        assertEquals(4L, files.get(0).getSize());
        assertNull(files.get(1).getSize());
        assertNotNull(files.get(0).getUpdateTime());
    }

    @Test
    public void testCreateDirectoriesAndWriteFile() throws IOException {
        // 调用：逐级创建目录后写入，再覆盖
        List<Path> created = new ArrayList<>();
        Path directory = AiSessionWorkspaceUtils.resolveDirectory(root, "data/2026");
        AiSessionWorkspaceUtils.createDirectories(root, directory, created::add);
        Path target = directory.resolve("a.csv");
        AiSessionWorkspaceUtils.writeFile(root, target, new ByteArrayInputStream("1,2".getBytes(StandardCharsets.UTF_8)), created::add);
        AiSessionWorkspaceUtils.writeFile(root, target, new ByteArrayInputStream("3,4,5".getBytes(StandardCharsets.UTF_8)), null);
        // 断言
        assertEquals("3,4,5", new String(Files.readAllBytes(target), StandardCharsets.UTF_8));
        assertEquals(Arrays.asList(root.resolve("data"), directory, target), created);

        // 调用，并断言异常：同名位置是文件时不能当目录用
        ServiceException exception = assertThrows(ServiceException.class,
                () -> AiSessionWorkspaceUtils.createDirectories(root, target.resolve("sub"), null));
        // 断言
        assertEquals(SESSION_WORKSPACE_PATH_INVALID.getCode(), exception.getCode());
        assertEquals("路径不正确：「data/2026/a.csv」不是目录", exception.getMessage());

        // 调用，并断言异常：同名位置是目录时不能写成文件
        exception = assertThrows(ServiceException.class, () -> AiSessionWorkspaceUtils.writeFile(root, directory,
                new ByteArrayInputStream(new byte[0]), null));
        // 断言
        assertEquals(SESSION_WORKSPACE_PATH_INVALID.getCode(), exception.getCode());
        assertEquals("路径不正确：已存在同名目录「data/2026」", exception.getMessage());
    }

    @Test
    public void testWriteFile_readFail() {
        // 准备参数：读出 10 个字节后断开的输入流
        Path target = root.resolve("a.txt");
        InputStream in = new InputStream() {

            private int count;

            @Override
            public int read() throws IOException {
                if (count++ < 10) {
                    return 'a';
                }
                throw new IOException("连接断开");
            }

        };

        // 调用，并断言异常
        ServiceException exception = assertThrows(ServiceException.class,
                () -> AiSessionWorkspaceUtils.writeFile(root, target, in, null));
        // 断言
        assertEquals(SESSION_WORKSPACE_FILE_OPERATE_FAIL.getCode(), exception.getCode());
        // 断言：写了一半的文件被删除
        assertFalse(Files.exists(target, LinkOption.NOFOLLOW_LINKS));
    }

    @Test
    public void testWriteFile_replaceSymbolicLink() throws IOException {
        // 准备参数：同名位置是指向会话目录之外的链接
        Path link = Files.createSymbolicLink(root.resolve("secret.txt"), outside.resolve("secret.txt"));

        // 调用
        AiSessionWorkspaceUtils.writeFile(root, link, new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8)), null);
        // 断言：替换的是链接本身，链接指向的文件没有被改写
        assertFalse(Files.isSymbolicLink(link));
        assertEquals("new", new String(Files.readAllBytes(link), StandardCharsets.UTF_8));
        assertEquals("secret", new String(Files.readAllBytes(outside.resolve("secret.txt")), StandardCharsets.UTF_8));
    }

    @Test
    public void testUnzip_success() throws IOException {
        // 准备参数：带目录、中文文件名、macOS 附带文件的压缩包
        Path zipPath = buildZip(StandardCharsets.UTF_8, "src/", "src/a.py=print(1)", "数据/销售.csv=1,2", "__MACOSX/._a=x", "src/.DS_Store=x");
        Path directory = Files.createDirectory(root.resolve("upload"));

        // 调用
        List<Path> created = new ArrayList<>();
        int count = AiSessionWorkspaceUtils.unzip(root, directory, zipPath, created::add);
        // 断言
        assertEquals(2, count);
        assertEquals("print(1)", new String(Files.readAllBytes(directory.resolve("src").resolve("a.py")), StandardCharsets.UTF_8));
        assertEquals("1,2", new String(Files.readAllBytes(directory.resolve("数据").resolve("销售.csv")), StandardCharsets.UTF_8));
        assertFalse(Files.exists(directory.resolve("__MACOSX")));
        assertFalse(Files.exists(directory.resolve("src").resolve(".DS_Store")));
        assertEquals(4, created.size());
    }

    @Test
    public void testUnzip_gbkName() throws IOException {
        // 准备参数：文件名按 GBK 编码的压缩包
        Path zipPath = buildZip(Charset.forName("GBK"), "报告.md=# 报告");

        // 调用
        int count = AiSessionWorkspaceUtils.unzip(root, root, zipPath, null);
        // 断言
        assertEquals(1, count);
        assertEquals("# 报告", new String(Files.readAllBytes(root.resolve("报告.md")), StandardCharsets.UTF_8));
    }

    @Test
    public void testUnzip_currentDirectoryEntry() throws IOException {
        // 准备参数：在目录内打包（如 bsdtar --format zip -cf a.zip .）得到的、带 ./ 条目的压缩包
        Path zipPath = buildZip(StandardCharsets.UTF_8, "./", "./a.txt=a", "./src/", "./src/b.py=print(1)");

        // 调用：解压到会话目录本身
        int count = AiSessionWorkspaceUtils.unzip(root, root, zipPath, null);
        // 断言
        assertEquals(2, count);
        assertEquals("a", new String(Files.readAllBytes(root.resolve("a.txt")), StandardCharsets.UTF_8));
        assertEquals("print(1)", new String(Files.readAllBytes(root.resolve("src").resolve("b.py")), StandardCharsets.UTF_8));
    }

    @Test
    public void testUnzip_directoryEntry() throws IOException {
        // 准备参数：带目录条目、空目录的压缩包
        Path zipPath = buildZip(StandardCharsets.UTF_8, "a/", "b/", "c/", "a/x.txt=x", "b/y.txt=y");

        // 调用
        int count = AiSessionWorkspaceUtils.unzip(root, root, zipPath, null);
        // 断言：返回的是文件数，目录条目不计入；空目录也创建
        assertEquals(2, count);
        assertEquals("x", new String(Files.readAllBytes(root.resolve("a").resolve("x.txt")), StandardCharsets.UTF_8));
        assertTrue(Files.isDirectory(root.resolve("c")));
    }

    @Test
    public void testUnzip_invalid() throws IOException {
        // 不安全的路径：整个压缩包都不解压
        Path slip = buildZip(StandardCharsets.UTF_8, "ok.txt=ok", "../outside/evil.txt=evil");
        ServiceException exception = assertThrows(ServiceException.class,
                () -> AiSessionWorkspaceUtils.unzip(root, root, slip, null));
        assertEquals(SESSION_WORKSPACE_ZIP_INVALID.getCode(), exception.getCode());
        assertFalse(Files.exists(root.resolve("ok.txt")));
        assertFalse(Files.exists(outside.resolve("evil.txt")));

        // 不是压缩包
        Path text = Files.write(tempDir.resolve("fake.zip"), "not a zip".getBytes(StandardCharsets.UTF_8));
        exception = assertThrows(ServiceException.class, () -> AiSessionWorkspaceUtils.unzip(root, root, text, null));
        assertEquals(SESSION_WORKSPACE_ZIP_INVALID.getCode(), exception.getCode());
    }

    @Test
    public void testUnzip_throughSymbolicLink() throws IOException {
        // 准备参数：会话目录里已有指向外部的链接，压缩包里的文件途经它
        Files.createSymbolicLink(root.resolve("link"), outside);
        Path zipPath = buildZip(StandardCharsets.UTF_8, "link/evil.txt=evil");

        // 调用，并断言异常
        ServiceException exception = assertThrows(ServiceException.class,
                () -> AiSessionWorkspaceUtils.unzip(root, root, zipPath, null));
        // 断言
        assertEquals(SESSION_WORKSPACE_PATH_INVALID.getCode(), exception.getCode());
        assertEquals("路径不正确：不支持符号链接", exception.getMessage());
        assertFalse(Files.exists(outside.resolve("evil.txt")));
    }

    @Test
    public void testDeleteAndClear() throws IOException {
        // 准备参数
        Files.createDirectories(root.resolve("src").resolve("sub"));
        Files.write(root.resolve("src").resolve("sub").resolve("a.py"), "print(1)".getBytes(StandardCharsets.UTF_8));
        Files.createSymbolicLink(root.resolve("src").resolve("link"), outside);
        Files.write(root.resolve("README.md"), "# hi".getBytes(StandardCharsets.UTF_8));

        // 调用：删除目录
        AiSessionWorkspaceUtils.delete(root.resolve("src"));
        AiSessionWorkspaceUtils.delete(root.resolve("not-exists"));
        // 断言：链接只删本身，指向的内容还在
        assertFalse(Files.exists(root.resolve("src")));
        assertTrue(Files.exists(outside.resolve("secret.txt")));

        // 调用：清空
        Files.createDirectories(root.resolve("output"));
        AiSessionWorkspaceUtils.clear(root);
        // 断言：会话目录本身保留
        assertTrue(Files.isDirectory(root));
        try (Stream<Path> stream = Files.list(root)) {
            assertEquals(0, stream.count());
        }
    }

    @Test
    public void testZip() throws IOException {
        // 准备参数
        Files.createDirectories(root.resolve("src"));
        Files.write(root.resolve("src").resolve("a.py"), "print(1)".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(root.resolve("empty"));
        Files.write(root.resolve("报告.md"), "# 报告".getBytes(StandardCharsets.UTF_8));
        Files.createSymbolicLink(root.resolve("link"), outside.resolve("secret.txt"));

        // 调用，并断言：全部
        assertEquals(Arrays.asList("empty/", "src/", "src/a.py=print(1)", "报告.md=# 报告"), zipEntries(Collections.emptyList()));

        // 调用，并断言：目录与其下的文件都选中时只写一次；不存在的跳过
        assertEquals(Arrays.asList("src/", "src/a.py=print(1)"),
                zipEntries(Arrays.asList(root.resolve("src"), root.resolve("src").resolve("a.py"), root.resolve("none"))));
    }

    /**
     * 打包后读出条目：文件为「名称=内容」，目录为名称；按名称排序
     */
    private List<String> zipEntries(List<Path> paths) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AiSessionWorkspaceUtils.zip(root, paths, out);
        List<String> entries = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()), StandardCharsets.UTF_8)) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                entries.add(entry.isDirectory() ? entry.getName()
                        : entry.getName() + "=" + new String(IoUtil.readBytes(in, false), StandardCharsets.UTF_8));
            }
        }
        Collections.sort(entries);
        return entries;
    }

    /**
     * 构建压缩包：条目为「名称=内容」，以 / 结尾的是目录
     */
    private Path buildZip(Charset charset, String... entries) throws IOException {
        Path zipPath = Files.createTempFile(tempDir, "test-", ".zip");
        try (OutputStream out = Files.newOutputStream(zipPath); ZipOutputStream zipOut = new ZipOutputStream(out, charset)) {
            for (String entry : entries) {
                String[] parts = entry.split("=", 2);
                zipOut.putNextEntry(new ZipEntry(parts[0]));
                if (parts.length > 1) {
                    zipOut.write(parts[1].getBytes(StandardCharsets.UTF_8));
                }
                zipOut.closeEntry();
            }
        }
        return zipPath;
    }

}
