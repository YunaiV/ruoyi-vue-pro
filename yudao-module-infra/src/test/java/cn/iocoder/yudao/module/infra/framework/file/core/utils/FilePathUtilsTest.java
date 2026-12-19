package cn.iocoder.yudao.module.infra.framework.file.core.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FilePathUtils} 的单元测试
 */
public class FilePathUtilsTest {

    @Test
    public void testIsDirectoryValid_normal() {
        // 允许为空
        assertTrue(FilePathUtils.isDirectoryValid(null));
        assertTrue(FilePathUtils.isDirectoryValid(""));
        // 允许普通的多级相对目录、空格与非 ASCII 字符
        assertTrue(FilePathUtils.isDirectoryValid("2026/11"));
        assertTrue(FilePathUtils.isDirectoryValid("avatar/用户头像"));
        assertTrue(FilePathUtils.isDirectoryValid("my dir"));
    }

    @Test
    public void testIsDirectoryValid_traversalAndAbsolute() {
        assertFalse(FilePathUtils.isDirectoryValid("/etc"));
        assertFalse(FilePathUtils.isDirectoryValid("\\windows"));
        assertFalse(FilePathUtils.isDirectoryValid("C:/windows"));
        assertFalse(FilePathUtils.isDirectoryValid("a\\b"));
        assertFalse(FilePathUtils.isDirectoryValid(".."));
        assertFalse(FilePathUtils.isDirectoryValid("2026/../etc"));
        assertFalse(FilePathUtils.isDirectoryValid("2026//11"));
    }

    /**
     * 控制字符（CR / LF / TAB 等）不允许出现在目录里：FtpFileClient 会把目录拼进 FTP 控制命令，
     * 换行会让目录里的内容变成一条新的 FTP 命令。
     */
    @Test
    public void testIsDirectoryValid_isoControlCharacters() {
        assertFalse(FilePathUtils.isDirectoryValid("x\r\nMKD victim.txt"));
        assertFalse(FilePathUtils.isDirectoryValid("2026/11\r\nDELE master.png"));
        assertFalse(FilePathUtils.isDirectoryValid("a\nb"));
        assertFalse(FilePathUtils.isDirectoryValid("a\rb"));
        assertFalse(FilePathUtils.isDirectoryValid("a\tb"));
        assertFalse(FilePathUtils.isDirectoryValid("a\u007fb"));
    }

}
