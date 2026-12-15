package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.workspace.AiSessionWorkspaceRespVO;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI 会话工作空间的文件工具类：在会话目录（宿主侧）之内解析路径、列出、上传、解压、删除、打包
 *
 * 会话目录同时挂载在沙箱里，沙箱内的命令可以创建指向任意位置的符号链接，所以：
 * 1. 路径逐级解析，途经的每一级都不能是符号链接，最终位置的真实路径必须仍在会话目录之内
 * 2. 列出、打包、删除都不跟随符号链接：链接不展示、不打包，删除时只删链接本身
 *
 * @author 芋道源码
 */
@Slf4j
public class AiSessionWorkspaceUtils {

    /**
     * 路径的最大长度（字符）
     */
    public static final int PATH_MAX_LENGTH = 1000;
    /**
     * 文件名的最大长度（字符）
     */
    public static final int NAME_MAX_LENGTH = 255;
    /**
     * 列出时的最大层级
     */
    public static final int LIST_MAX_DEPTH = 20;

    /**
     * 压缩包里不解压的系统文件：macOS 打包时附带的资源目录、目录属性
     */
    private static final String ZIP_IGNORED_DIRECTORY = "__MACOSX/";
    private static final String ZIP_IGNORED_NAME = ".DS_Store";
    /**
     * 压缩包文件名的备选编码：Windows 上的压缩工具常用 GBK
     */
    private static final Charset ZIP_FALLBACK_CHARSET = Charset.forName("GBK");

    // ==================== 路径 ====================

    /**
     * 解析文件或目录的路径：不能为空，不能是会话目录本身
     *
     * @param root 会话目录
     * @param path 相对会话目录的路径
     * @return 宿主侧路径
     */
    public static Path resolvePath(Path root, String path) {
        Path target = resolveDirectory(root, path);
        if (target.equals(root)) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "路径不能为空");
        }
        return target;
    }

    /**
     * 解析目录的路径：为空时表示会话目录本身
     *
     * @param root 会话目录
     * @param path 相对会话目录的路径，以 / 或 \ 分隔；不去除首尾空格，文件名可以以空格开头或结尾
     * @return 宿主侧路径
     */
    public static Path resolveDirectory(Path root, String path) {
        String normalized = StrUtil.replace(StrUtil.nullToEmpty(path), "\\", "/");
        if (normalized.length() > PATH_MAX_LENGTH || normalized.indexOf('\0') >= 0) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "路径过长或包含非法字符");
        }
        if (normalized.startsWith("/")) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "只能使用相对路径");
        }
        // 1. 逐级解析：不能跳出会话目录，途经的每一级都不能是符号链接
        Path current = root;
        for (String name : StrUtil.split(normalized, '/')) {
            if (name.isEmpty() || ".".equals(name)) {
                continue;
            }
            if ("..".equals(name)) {
                throw exception(SESSION_WORKSPACE_PATH_INVALID, "不能包含 ..");
            }
            if (name.length() > NAME_MAX_LENGTH) {
                throw exception(SESSION_WORKSPACE_PATH_INVALID, "文件名不能超过 " + NAME_MAX_LENGTH + " 个字符");
            }
            try {
                current = current.resolve(name);
            } catch (InvalidPathException e) {
                throw exception(SESSION_WORKSPACE_PATH_INVALID, "包含非法字符");
            }
            if (!current.startsWith(root) || current.equals(root)) {
                throw exception(SESSION_WORKSPACE_PATH_INVALID, "只能使用相对路径");
            }
            if (Files.isSymbolicLink(current)) {
                throw exception(SESSION_WORKSPACE_PATH_INVALID, "不支持符号链接");
            }
        }
        // 2. 已存在时再按真实路径复核一次
        if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
            try {
                if (!current.toRealPath().startsWith(root.toRealPath())) {
                    throw exception(SESSION_WORKSPACE_PATH_INVALID, "不支持符号链接");
                }
            } catch (IOException e) {
                throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "读取路径失败");
            }
        }
        return current;
    }

    /**
     * 校验上传的文件名：只取最后一级，不去除首尾空格；不能为空白、不能是 . 或 ..
     *
     * @param originalFilename 浏览器给出的文件名，可能带路径
     * @return 文件名
     */
    public static String validateFileName(String originalFilename) {
        // 浏览器拖入文件夹时文件名可能带路径：只取最后一段
        String name = StrUtil.replace(StrUtil.nullToEmpty(originalFilename), "\\", "/");
        if (name.contains("/")) {
            name = StrUtil.subAfter(name, "/", true);
        }
        if (StrUtil.isBlank(name) || ".".equals(name) || "..".equals(name) || name.indexOf('\0') >= 0) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "文件名不正确");
        }
        if (name.length() > NAME_MAX_LENGTH) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "文件名不能超过 " + NAME_MAX_LENGTH + " 个字符");
        }
        return name;
    }

    /**
     * 获得相对会话目录的路径，以 / 分隔
     */
    public static String getRelativePath(Path root, Path path) {
        return StrUtil.replace(root.relativize(path).toString(), "\\", "/");
    }

    // ==================== 列出 ====================

    /**
     * 列出会话目录下的文件与目录：不跟随、不展示符号链接；按路径排序
     *
     * @param root     会话目录
     * @param maxCount 最多返回的条数
     * @param files    结果
     * @return 是否超出上限、只返回了一部分
     */
    public static boolean listFiles(Path root, int maxCount, List<AiSessionWorkspaceRespVO.File> files) {
        boolean[] truncated = new boolean[1];
        try {
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), LIST_MAX_DEPTH, new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                    return directory.equals(root) || add(directory, attributes) ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    // 符号链接、设备等不展示；到达最大层级的目录在这里出现，只展示目录本身
                    if (!attributes.isRegularFile() && !attributes.isDirectory()) {
                        return FileVisitResult.CONTINUE;
                    }
                    return add(file, attributes) ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    // 读不到的（权限、刚被删除）跳过
                    return FileVisitResult.CONTINUE;
                }

                /**
                 * 加入一个文件或目录；达到数量上限时标记截断，并返回 false 结束遍历
                 */
                private boolean add(Path path, BasicFileAttributes attributes) {
                    if (files.size() >= maxCount) {
                        truncated[0] = true;
                        return false;
                    }
                    files.add(new AiSessionWorkspaceRespVO.File().setPath(getRelativePath(root, path))
                            .setDirectory(attributes.isDirectory())
                            .setSize(attributes.isDirectory() ? null : attributes.size())
                            .setUpdateTime(LocalDateTime.ofInstant(attributes.lastModifiedTime().toInstant(), ZoneId.systemDefault())));
                    return true;
                }

            });
        } catch (IOException e) {
            log.warn("[listFiles][目录({}) 读取失败]", root, e);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "读取目录失败");
        }
        files.sort(Comparator.comparing(AiSessionWorkspaceRespVO.File::getPath));
        return truncated[0];
    }

    // ==================== 写入 ====================

    /**
     * 逐级创建目录：已存在的沿用，同名位置不是目录（文件、符号链接）时拒绝
     *
     * @param root      会话目录
     * @param directory 目标目录，须由 {@link #resolveDirectory} 解析得到
     * @param onCreate  每新建一个目录后的回调，可为空
     */
    public static void createDirectories(Path root, Path directory, Consumer<Path> onCreate) {
        Path current = root;
        for (Path name : root.relativize(directory)) {
            if (name.toString().isEmpty()) {
                continue;
            }
            current = current.resolve(name);
            if (Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                throw exception(SESSION_WORKSPACE_PATH_INVALID, "「" + getRelativePath(root, current) + "」不是目录");
            }
            try {
                Files.createDirectory(current);
            } catch (IOException e) {
                log.warn("[createDirectories][目录({}) 创建失败]", current, e);
                throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "创建目录失败");
            }
            if (onCreate != null) {
                onCreate.accept(current);
            }
        }
    }

    /**
     * 写入文件：同名文件覆盖，同名位置是目录时拒绝
     *
     * @param root     会话目录
     * @param target   目标文件，其上级目录已存在
     * @param in       内容
     * @param maxSize  最多写入的字节数，超出时删除已写入的部分并抛出异常；不限制时传 Long.MAX_VALUE
     * @param onCreate 写入后的回调，可为空
     * @return 写入的字节数
     */
    public static long writeFile(Path root, Path target, InputStream in, long maxSize, Consumer<Path> onCreate) {
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "已存在同名目录「" + getRelativePath(root, target) + "」");
        }
        long size = 0;
        try {
            // 先删除再新建：同名位置是符号链接时删除的是链接本身，不会写到链接指向的位置
            Files.deleteIfExists(target);
            try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                byte[] buffer = new byte[8192];
                int length;
                while ((length = in.read(buffer)) != -1) {
                    size += length;
                    if (size > maxSize) {
                        break;
                    }
                    out.write(buffer, 0, length);
                }
            }
            if (size > maxSize) {
                Files.deleteIfExists(target);
            }
        } catch (IOException e) {
            log.warn("[writeFile][文件({}) 写入失败]", target, e);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "写入文件失败");
        }
        if (size > maxSize) {
            throw exception(SESSION_WORKSPACE_ZIP_INVALID, "解压后的内容过大");
        }
        if (onCreate != null) {
            onCreate.accept(target);
        }
        return size;
    }

    /**
     * 把压缩包（ZIP）解压到目标目录：先整体校验，再写入；同名文件覆盖
     *
     * @param root      会话目录
     * @param directory 目标目录，已存在
     * @param zipPath   压缩包
     * @param maxCount  最多解压的文件数；目录条目单独计数，也不能超过它
     * @param maxSize   解压后的总字节数上限
     * @param onCreate  每新建一个目录、写入一个文件后的回调，可为空
     * @return 解压的文件数
     */
    public static int unzip(Path root, Path directory, Path zipPath, int maxCount, long maxSize, Consumer<Path> onCreate) {
        try (ZipFile zipFile = openZip(zipPath)) {
            // 1. 整体校验：路径、文件数、目录数、声明的大小
            List<ZipEntry> entries = new ArrayList<>();
            int fileCount = 0;
            int directoryCount = 0;
            long declaredSize = 0;
            for (Enumeration<? extends ZipEntry> enumeration = zipFile.entries(); enumeration.hasMoreElements(); ) {
                ZipEntry entry = enumeration.nextElement();
                String name = StrUtil.replace(entry.getName(), "\\", "/");
                if (name.startsWith(ZIP_IGNORED_DIRECTORY) || name.equals(ZIP_IGNORED_NAME) || name.endsWith("/" + ZIP_IGNORED_NAME)) {
                    continue;
                }
                if (name.startsWith("/") || CollUtil.contains(StrUtil.split(name, '/'), "..")) {
                    throw exception(SESSION_WORKSPACE_ZIP_INVALID, "包含不安全的路径「" + StrUtil.maxLength(name, 100) + "」");
                }
                entries.add(entry);
                if (entry.isDirectory()) {
                    if (++directoryCount > maxCount) {
                        throw exception(SESSION_WORKSPACE_ZIP_INVALID, "目录数不能超过 " + maxCount + " 个");
                    }
                    continue;
                }
                declaredSize += Math.max(entry.getSize(), 0);
                if (++fileCount > maxCount) {
                    throw exception(SESSION_WORKSPACE_ZIP_INVALID, "文件数不能超过 " + maxCount + " 个");
                }
                if (declaredSize > maxSize) {
                    throw exception(SESSION_WORKSPACE_ZIP_INVALID, "解压后的内容过大");
                }
            }
            // 2. 逐个写入：按实际读到的字节数再限制一次，声明的大小不可信
            int count = 0;
            long remaining = maxSize;
            String prefix = getRelativePath(root, directory);
            for (ZipEntry entry : entries) {
                String name = StrUtil.replace(entry.getName(), "\\", "/");
                String path = StrUtil.isEmpty(prefix) ? name : prefix + "/" + name;
                // 目录条目可能就是目标目录本身（如 ./），按目录解析
                if (entry.isDirectory()) {
                    createDirectories(root, resolveDirectory(root, path), onCreate);
                    continue;
                }
                Path target = resolvePath(root, path);
                createDirectories(root, target.getParent(), onCreate);
                try (InputStream in = zipFile.getInputStream(entry)) {
                    remaining -= writeFile(root, target, in, remaining, onCreate);
                }
                count++;
            }
            return count;
        } catch (ZipException e) {
            throw exception(SESSION_WORKSPACE_ZIP_INVALID, "不是有效的 ZIP 文件");
        } catch (IOException e) {
            log.warn("[unzip][压缩包({}) 解压失败]", zipPath, e);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "解压失败");
        }
    }

    /**
     * 打开压缩包：文件名先按 UTF-8 读取，读不出来时按 GBK
     */
    private static ZipFile openZip(Path zipPath) throws IOException {
        ZipFile zipFile = null;
        try {
            // 遍历一遍文件名：编码不对时在打开或遍历时抛出
            zipFile = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8);
            for (Enumeration<? extends ZipEntry> enumeration = zipFile.entries(); enumeration.hasMoreElements(); ) {
                enumeration.nextElement();
            }
            return zipFile;
        } catch (ZipException | IllegalArgumentException e) {
            IoUtil.close(zipFile);
            return new ZipFile(zipPath.toFile(), ZIP_FALLBACK_CHARSET);
        }
    }

    // ==================== 删除 ====================

    /**
     * 删除文件或目录（连同其下的内容）；不跟随符号链接，已不存在时不处理
     *
     * @param path 文件或目录
     */
    public static void delete(Path path) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            Files.walkFileTree(path, new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException e) throws IOException {
                    if (e != null) {
                        throw e;
                    }
                    Files.deleteIfExists(directory);
                    return FileVisitResult.CONTINUE;
                }

            });
        } catch (IOException e) {
            log.warn("[delete][路径({}) 删除失败]", path, e);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "删除失败，文件可能正在使用或没有权限");
        }
    }

    /**
     * 清空目录：删除其下的全部文件与目录，保留目录本身
     *
     * @param root 目录
     */
    public static void clear(Path root) {
        List<Path> children = new ArrayList<>();
        try (Stream<Path> stream = Files.list(root)) {
            stream.forEach(children::add);
        } catch (IOException e) {
            log.warn("[clear][目录({}) 读取失败]", root, e);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "读取目录失败");
        }
        children.forEach(AiSessionWorkspaceUtils::delete);
    }

    // ==================== 打包 ====================

    /**
     * 把文件、目录打包成 ZIP 写出：条目名是相对会话目录的路径；不跟随、不打包符号链接；重复选中的（目录与其下的文件）只写一次
     *
     * @param root  会话目录
     * @param paths 要打包的文件、目录；为空表示会话目录下的全部
     * @param out   输出流，由调用方关闭
     */
    public static void zip(Path root, List<Path> paths, OutputStream out) throws IOException {
        Set<String> names = new LinkedHashSet<>();
        ZipOutputStream zipOut = new ZipOutputStream(out, StandardCharsets.UTF_8);
        for (Path path : CollUtil.isEmpty(paths) ? Collections.singletonList(root) : paths) {
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            Files.walkFileTree(path, new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                    // 目录也写一个条目，空目录才不会丢
                    if (!directory.equals(root) && names.add(getRelativePath(root, directory) + "/")) {
                        zipOut.putNextEntry(new ZipEntry(getRelativePath(root, directory) + "/"));
                        zipOut.closeEntry();
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    if (!attributes.isRegularFile() || !names.add(getRelativePath(root, file))) {
                        return FileVisitResult.CONTINUE;
                    }
                    ZipEntry entry = new ZipEntry(getRelativePath(root, file));
                    entry.setLastModifiedTime(attributes.lastModifiedTime());
                    zipOut.putNextEntry(entry);
                    Files.copy(file, zipOut);
                    zipOut.closeEntry();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    // 读不到的（权限、刚被删除）跳过
                    return FileVisitResult.CONTINUE;
                }

            });
        }
        zipOut.finish();
    }

}
