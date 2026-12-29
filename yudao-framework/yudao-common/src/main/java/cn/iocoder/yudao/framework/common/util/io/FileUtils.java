package cn.iocoder.yudao.framework.common.util.io;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import lombok.SneakyThrows;

import java.io.File;
import java.util.regex.Pattern;

/**
 * 文件工具类
 *
 * @author 芋道源码
 */
public class FileUtils {

    /**
     * 文件名的非法字符：Windows 不支持的 \ / : * ? " < > |，以及换行等控制字符
     */
    private static final Pattern FILE_NAME_INVALID_PATTERN = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");

    /**
     * 创建临时文件
     * 该文件会在 JVM 退出时，进行删除
     *
     * @param data 文件内容
     * @return 文件
     */
    @SneakyThrows
    public static File createTempFile(String data) {
        File file = createTempFile();
        // 写入内容
        FileUtil.writeUtf8String(data, file);
        return file;
    }

    /**
     * 创建临时文件
     * 该文件会在 JVM 退出时，进行删除
     *
     * @param data 文件内容
     * @return 文件
     */
    @SneakyThrows
    public static File createTempFile(byte[] data) {
        File file = createTempFile();
        // 写入内容
        FileUtil.writeBytes(data, file);
        return file;
    }

    /**
     * 创建临时文件，无内容
     * 该文件会在 JVM 退出时，进行删除
     *
     * @return 文件
     */
    @SneakyThrows
    public static File createTempFile() {
        // 创建文件，通过 UUID 保证唯一
        File file = File.createTempFile(IdUtil.simpleUUID(), null);
        // 标记 JVM 退出时，自动删除
        file.deleteOnExit();
        return file;
    }

    /**
     * 清理文件名的非法字符，替换为下划线
     *
     * 与 {@link cn.hutool.core.io.file.FileNameUtil#cleanInvalid(String)} 直接删除不同，替换可以保留原有的字符位置；
     * 同时替换路径分隔符，避免下载或打包 ZIP 时出现目录
     *
     * @param fileName 文件名
     * @return 清理后的文件名；为空时原样返回
     */
    // TODO @AI：是不是直接使用 hutool 的，直接清理掉噢；
    public static String cleanInvalidFileName(String fileName) {
        if (StrUtil.isEmpty(fileName)) {
            return fileName;
        }
        return ReUtil.replaceAll(fileName, FILE_NAME_INVALID_PATTERN, "_");
    }

}
