package cn.iocoder.yudao.framework.common.util.string;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link StrUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class StrUtilsTest {

    @Test
    public void testRandomReadableString() {
        // 调用
        String str = StrUtils.randomReadableString(1000);
        // 断言：长度正确，只包含大写字母与数字，且没有易混淆字符
        assertEquals(1000, str.length());
        assertTrue(str.matches("[A-HJKMNP-TV-Z2-9]+"), str);

        // 调用，并断言：每次结果不同；长度为 0 时返回空字符串
        assertNotEquals(StrUtils.randomReadableString(12), StrUtils.randomReadableString(12));
        assertEquals("", StrUtils.randomReadableString(0));
    }

    @Test
    public void testMaskName() {
        // 调用，并断言：保留首字，其余每个字替换为 *，单字姓名为首字加 *
        assertEquals("张*", StrUtils.maskName("张三"));
        assertEquals("张*", StrUtils.maskName("张"));
        assertEquals("欧***", StrUtils.maskName("欧阳娜娜"));

        // 调用，并断言：去除首尾空白
        assertEquals("李*", StrUtils.maskName("  李四 "));

        // 调用，并断言：按码点截取，不拆开代理对
        assertEquals("𠮷*", StrUtils.maskName("𠮷野"));

        // 调用，并断言：为空时返回空字符串
        assertEquals("", StrUtils.maskName(null));
        assertEquals("", StrUtils.maskName(" "));
    }

}
