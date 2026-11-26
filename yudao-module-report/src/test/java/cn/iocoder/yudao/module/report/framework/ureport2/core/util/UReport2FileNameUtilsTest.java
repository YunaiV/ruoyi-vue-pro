package cn.iocoder.yudao.module.report.framework.ureport2.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link UReport2FileNameUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class UReport2FileNameUtilsTest {

    @Test
    public void testNormalize_null() {
        assertNull(UReport2FileNameUtils.normalize(null));
    }

    @Test
    public void testNormalize_trailingSpace() {
        // 去掉尾部的 ASCII 空格，与 MySQL PAD SPACE 的比较规则一致
        assertEquals("demo.ureport.xml", UReport2FileNameUtils.normalize("demo.ureport.xml "));
        assertEquals("demo.ureport.xml", UReport2FileNameUtils.normalize("demo.ureport.xml   "));
        // 包含存储前缀的名称
        assertEquals("db:demo.ureport.xml", UReport2FileNameUtils.normalize("db:demo.ureport.xml  "));
    }

    @Test
    public void testNormalize_leadingSpace() {
        // 开头的空格保留
        assertEquals(" demo.ureport.xml", UReport2FileNameUtils.normalize(" demo.ureport.xml"));
        assertEquals(" demo.ureport.xml", UReport2FileNameUtils.normalize(" demo.ureport.xml "));
    }

    @Test
    public void testNormalize_otherWhitespace() {
        // 制表符等其它空白字符保留，只去掉其后的 ASCII 空格
        assertEquals("demo.ureport.xml\t", UReport2FileNameUtils.normalize("demo.ureport.xml\t"));
        assertEquals("demo.ureport.xml\t", UReport2FileNameUtils.normalize("demo.ureport.xml\t "));
        assertEquals("demo.ureport.xml\u3000", UReport2FileNameUtils.normalize("demo.ureport.xml\u3000"));
    }

    @Test
    public void testNormalize_allSpace() {
        assertEquals("", UReport2FileNameUtils.normalize("   "));
        assertEquals("", UReport2FileNameUtils.normalize(""));
    }

    @Test
    public void testNormalize_unchanged() {
        // 不需要规范化时，返回原对象；大小写不变
        String name = "Demo.UReport.xml";
        assertSame(name, UReport2FileNameUtils.normalize(name));
    }

    @Test
    public void testAddPrefix() {
        assertEquals("db:demo.ureport.xml", UReport2FileNameUtils.addPrefix("demo.ureport.xml"));
    }

    @Test
    public void testRemovePrefix() {
        // 包含存储前缀
        assertEquals("demo.ureport.xml", UReport2FileNameUtils.removePrefix("db:demo.ureport.xml"));
        // 不包含存储前缀、大小写不一致：原样返回
        assertEquals("demo.ureport.xml", UReport2FileNameUtils.removePrefix("demo.ureport.xml"));
        assertEquals("DB:demo.ureport.xml", UReport2FileNameUtils.removePrefix("DB:demo.ureport.xml"));
    }

}
