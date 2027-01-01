package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.util.StrUtil;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyPatternUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyPatternUtilsTest {

    @Test
    public void testGetPatternError_success() {
        // 调用，并断言：设计器的预设正则，以及常见的合法写法
        for (String pattern : Arrays.asList("^[\\u4e00-\\u9fa5]+$", "^[A-Za-z0-9]+$", "^\\d{6}$", "^\\d{12,19}$",
                "^[京沪浙][A-HJ-NP-Z](?:[A-HJ-NP-Z0-9]{4}[A-HJ-NP-Z0-9挂学警港澳]|[DF][A-HJ-NP-Z0-9]\\d{4}|\\d{5}[DF])$",
                "^\\w+([-+.]\\w+)*@\\w+([-.]\\w+)*\\.\\w+([-.]\\w+)*$", "^(\\d{1,3}\\.){3}\\d{1,3}$", "^\\d+(,\\d{3})*$",
                "^(?=.*\\d)(?=.*[a-z]).{8,}$", "^(?<year>\\d{4})-\\k<year>$", "^(a)\\1$", "^(ab|cd)+$", "^(a|b)+$",
                "^(a{3})+$", "[\\s\\S]*", "^.+?$", "^(\\(\\w+\\))*$", "^[^<>&]+$")) {
            assertNull(SurveyPatternUtils.getPatternError(pattern), pattern);
        }
    }

    @Test
    public void testGetPatternError_nestedRepeat() {
        // 调用，并断言
        for (String pattern : Arrays.asList("(a+)+", "(a*)+", "(a+)*", "(a*)*", "(a+){10}", "(a+){2,}", "((a+))+", "(?:a+)+",
                "(?<n>a+)+", "(\\w+\\s?)+", "([a-z]+)*", "(a|aa)+", "(a|a)*", "(\\w|\\d)+", "(ab|a[bc])+", "(.*a){20}",
                "(a+b?)+", "^(([a-z])+.)+[A-Z]([a-z])+$", "(?=(a+)+b)", "x(y(a+)+)", "(\\d{1,3})+")) {
            assertEquals("包含嵌套的重复，可能导致校验卡顿，请简化", SurveyPatternUtils.getPatternError(pattern), pattern);
        }
    }

    @Test
    public void testGetPatternError_invalid() {
        // 调用，并断言：语法不正确
        for (String pattern : Arrays.asList("(", "[a-z", "a)", "*a", "a{2,1}", "\\")) {
            assertEquals("语法不正确", SurveyPatternUtils.getPatternError(pattern), pattern);
        }

        // 调用，并断言：Java 支持，但浏览器不支持或含义不同
        for (String pattern : Arrays.asList("a++", "(?i)abc", "(?>a)", "\\p{L}", "^a\\z", "\\Qa\\E", "[a-z&&[^b]]", "[]a]",
                "\\x{4e00}", "\\h", "^*a", "\\1(a)")) {
            assertEquals("包含浏览器不支持的写法", SurveyPatternUtils.getPatternError(pattern), pattern);
        }

        // 调用，并断言：长度
        assertNull(SurveyPatternUtils.getPatternError(StrUtil.repeat('a', 200)));
        assertEquals("不能超过 200 个字符", SurveyPatternUtils.getPatternError(StrUtil.repeat('a', 201)));
    }

    @Test
    public void testIsMatched() {
        // 调用，并断言：部分匹配即可，由正则决定是否匹配整段
        assertTrue(SurveyPatternUtils.isMatched("\\d{2}", "a12b"));
        assertFalse(SurveyPatternUtils.isMatched("^\\d{2}$", "a12b"));

        // 调用，并断言：与浏览器一致，$ 不匹配末尾换行之前，\s 包含全角空格
        assertFalse(SurveyPatternUtils.isMatched("^\\d+$", "12\n"));
        assertTrue(SurveyPatternUtils.isMatched("^[\\s]$", "\u3000"));
        assertFalse(SurveyPatternUtils.isMatched("^[^\\s]$", "\u3000"));
        assertFalse(SurveyPatternUtils.isMatched("^\\S$", "\u3000"));

        // 调用，并断言：正则不可用时不限制
        assertTrue(SurveyPatternUtils.isMatched("([", "任意"));
        assertTrue(SurveyPatternUtils.isMatched("a++", "任意"));
    }

    @Test
    public void testIsMatched_backtrack() {
        // 调用，并断言：未经检查的正则大量回溯时及时中止，不抛出异常
        String text = StrUtil.repeat('a', 5000) + "!";
        for (String pattern : Arrays.asList("^(a|aa)+$", "^(a+)+$", "^(.*a){20}$", "^(a|b|ab)*c$")) {
            assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> assertFalse(SurveyPatternUtils.isMatched(pattern, text)), pattern);
        }
    }

}
