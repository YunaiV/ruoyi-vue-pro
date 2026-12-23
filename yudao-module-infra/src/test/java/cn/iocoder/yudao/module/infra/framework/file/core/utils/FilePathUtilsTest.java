package cn.iocoder.yudao.module.infra.framework.file.core.utils;

import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_PATH_INVALID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FilePathUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class FilePathUtilsTest {

    /**
     * 控制字符：空字符、制表符、换行、回车、DEL、NEL
     */
    private static final char[] CONTROL_CHARS = {'\0', '\t', '\n', '\r', (char) 0x7F, (char) 0x85};

    @Test
    public void testValidatePath_success() {
        // 调用，并断言：单文件、多级目录、中文、空格和常见符号都是正常路径
        String[] paths = {"tudou.jpg", "avatar/20261223/tudou_1.jpg", "项目 资料/2026 年/报 告（终稿）.docx",
                "a-b_c/d+e@f,g#h%20.txt", ".well-known/a..b.txt"};
        for (String path : paths) {
            assertDoesNotThrow(() -> FilePathUtils.validatePath(path), path);
        }
    }

    @Test
    public void testValidatePath_controlChar() {
        // 调用，并断言异常：控制字符在目录、文件名中都不允许
        for (char ch : CONTROL_CHARS) {
            assertServiceException(() -> FilePathUtils.validatePath("avatar" + ch + "/tudou.jpg"), FILE_PATH_INVALID);
            assertServiceException(() -> FilePathUtils.validatePath("avatar/tudou" + ch + ".jpg"), FILE_PATH_INVALID);
        }
    }

    @Test
    public void testValidatePath_invalid() {
        // 调用，并断言异常：空路径、绝对路径、盘符、反斜杠、空路径段和目录穿越
        String[] paths = {null, "", "/etc/tudou.jpg", "C:/tudou.jpg", "a\\tudou.jpg", "a//tudou.jpg", "a/",
                "./tudou.jpg", "a/../tudou.jpg"};
        for (String path : paths) {
            assertServiceException(() -> FilePathUtils.validatePath(path), FILE_PATH_INVALID);
        }
    }

    @Test
    public void testIsDirectoryValid() {
        // 调用，并断言：目录允许为空
        assertTrue(FilePathUtils.isDirectoryValid(null));
        assertTrue(FilePathUtils.isDirectoryValid(""));
        assertTrue(FilePathUtils.isDirectoryValid("项目 资料/avatar"));

        // 调用，并断言：控制字符不允许
        for (char ch : CONTROL_CHARS) {
            assertFalse(FilePathUtils.isDirectoryValid("avatar" + ch));
        }
    }

    @Test
    public void testValidateFileName() {
        // 调用，并断言
        assertEquals("报 告.docx", FilePathUtils.validateFileName("报 告.docx"));

        // 调用，并断言异常
        assertServiceException(() -> FilePathUtils.validateFileName("a\r\nb.docx"), FILE_PATH_INVALID);
    }

    @Test
    public void testValidateNoControlChar() {
        // 调用，并断言：允许绝对路径
        assertDoesNotThrow(() -> FilePathUtils.validateNoControlChar("/home/ftp/项目 资料/a.txt"));

        // 调用，并断言异常
        assertServiceException(() -> FilePathUtils.validateNoControlChar("/home/ftp\n/a.txt"), FILE_PATH_INVALID);
    }

}
