package cn.iocoder.yudao.framework.common.util.io;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link FileUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class FileUtilsTest {

    @Test
    public void testCleanInvalidFileName() {
        // 调用，并断言：Windows 不支持的字符替换为下划线，包含路径分隔符
        assertEquals("a_b_c_d_e_f_g_h_i_j", FileUtils.cleanInvalidFileName("a\\b/c:d*e?f\"g<h>i|j"));

        // 调用，并断言：换行、制表符等控制字符替换为下划线
        assertEquals("张三_李四_王五", FileUtils.cleanInvalidFileName("张三\n李四\t王五"));

        // 调用，并断言：合法字符保持不变
        assertEquals("芋道 证书-2026_01.pdf", FileUtils.cleanInvalidFileName("芋道 证书-2026_01.pdf"));

        // 调用，并断言：为空时原样返回
        assertNull(FileUtils.cleanInvalidFileName(null));
        assertEquals("", FileUtils.cleanInvalidFileName(""));
    }

}
