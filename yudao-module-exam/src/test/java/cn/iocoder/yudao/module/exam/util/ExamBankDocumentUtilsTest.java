package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.util.StrUtil;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamBankDocumentUtils} 的单元测试；附件文本提取在 ExamBankDocumentServiceImplTest 中验证
 *
 * @author 芋道源码
 */
public class ExamBankDocumentUtilsTest {

    @Test
    public void testToPlainText() {
        // 调用，并断言：去除标签，还原转义，合并空白
        assertEquals("灭火器 使用 & 检查", ExamBankDocumentUtils.toPlainText(
                "<p class=\"title\">灭火器</p>\n\n<br/>使用&nbsp;&amp;　检查"));

        // 调用，并断言：保留正文中不是标签的尖括号
        assertEquals("当 x<y 且 y>z 时，使用 List<String>", ExamBankDocumentUtils.toPlainText(
                "当 x<y 且 y>z 时，使用 List<String>"));

        // 调用，并断言：空正文
        assertEquals("", ExamBankDocumentUtils.toPlainText(null));
    }

    @Test
    public void testBuildSummary() {
        // 调用，并断言：没有超长、超长、空正文
        assertEquals("消防安全", ExamBankDocumentUtils.buildSummary(" 消防安全 "));
        assertEquals(StrUtil.repeat('消', 120) + "...", ExamBankDocumentUtils.buildSummary(StrUtil.repeat('消', 121)));
        assertEquals("", ExamBankDocumentUtils.buildSummary(null));

        // 调用，并断言：边界在表情中间时，不保留半个表情
        assertEquals(StrUtil.repeat('消', 119) + "...",
                ExamBankDocumentUtils.buildSummary(StrUtil.repeat('消', 119) + "😀安全"));
    }

    @Test
    public void testBuildSnippets_context() {
        // 准备参数
        String content = StrUtil.repeat('前', 80) + "灭火器" + StrUtil.repeat('后', 80);

        // 调用
        List<String> snippets = ExamBankDocumentUtils.buildSnippets(content, "灭火器");
        // 断言：前后各保留 50 个字
        assertEquals(Collections.singletonList("..." + StrUtil.repeat('前', 50) + "灭火器"
                + StrUtil.repeat('后', 50) + "..."), snippets);
        // 断言：正文较短时，不加省略号
        assertEquals(Collections.singletonList("检查灭火器"), ExamBankDocumentUtils.buildSnippets("检查灭火器", "灭火器"));
    }

    @Test
    public void testBuildSnippets_maxCount() {
        // 准备参数：命中 3 处，大小写不同，间隔较远
        String content = "PDF" + StrUtil.repeat('一', 200) + "pdf" + StrUtil.repeat('二', 200) + "Pdf";

        // 调用
        List<String> snippets = ExamBankDocumentUtils.buildSnippets(content, "pdf");
        // 断言：最多 2 段，忽略大小写，保留原文
        assertEquals(2, snippets.size());
        assertTrue(snippets.get(0).startsWith("PDF一"));
        assertTrue(snippets.get(1).contains("一pdf二"));
    }

    @Test
    public void testBuildSnippets_notOverlap() {
        // 调用，并断言：相邻的命中合并在同一段
        assertEquals(Collections.singletonList("灭火器与灭火器箱"),
                ExamBankDocumentUtils.buildSnippets("灭火器与灭火器箱", "灭火器"));
    }

    @Test
    public void testBuildSnippets_html() {
        // 调用，并断言：去除标签；转义后的脚本还原为纯文本，由前端按文本渲染
        List<String> snippets = ExamBankDocumentUtils.buildSnippets(
                "<p>检查</p><p>灭火器 &lt;script&gt;</p>", "灭火器");
        assertEquals(Collections.singletonList("检查 灭火器 <script>"), snippets);
    }

    @Test
    public void testBuildSnippets_empty() {
        // 调用，并断言：关键词为空、正文为空、没有命中
        assertTrue(ExamBankDocumentUtils.buildSnippets("灭火器", " ").isEmpty());
        assertTrue(ExamBankDocumentUtils.buildSnippets(null, "灭火器").isEmpty());
        assertTrue(ExamBankDocumentUtils.buildSnippets("用电安全", "灭火器").isEmpty());

        // 调用，并断言：关键词包含正则特殊字符时，按普通文本匹配
        assertFalse(ExamBankDocumentUtils.buildSnippets("合格率 (100%)", "(100%)").isEmpty());
    }

}
