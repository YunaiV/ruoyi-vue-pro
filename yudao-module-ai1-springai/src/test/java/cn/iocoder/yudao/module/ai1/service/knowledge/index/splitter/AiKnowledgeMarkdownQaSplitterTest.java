package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeMarkdownQaSplitter} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiKnowledgeMarkdownQaSplitterTest {

    // ========== 空内容、降级切分 ==========

    @Test
    public void testSplitText_empty() {
        // 准备参数
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100);

        // 调用，并断言
        assertEquals(ImmutableList.of(), splitter.splitText(null));
        assertEquals(ImmutableList.of(), splitter.splitText(""));
    }

    @Test
    public void testSplitText_noHeadingFallback() {
        // 准备参数：没有二级标题，按段落累积，超过上限时换块
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(10);
        String text = "一二三四五\n\n六七八九十\n\n甲乙丙";

        // 调用
        List<String> result = splitter.splitText(text);
        // 断言
        assertEquals(ImmutableList.of("一二三四五\n\n六七八九十", "甲乙丙"), result);
    }

    @Test
    public void testSplitText_englishTokenEstimate() {
        // 准备参数：英文 1 单词 ≈ 1.3 Token，“hello world”、“foo bar” 各约 2 Token
        String text = "hello world\n\nfoo bar";

        // 调用，并断言：上限 4 时合并，上限 3 时分开
        assertEquals(ImmutableList.of(text), new AiKnowledgeMarkdownQaSplitter(4).splitText(text));
        assertEquals(ImmutableList.of("hello world", "foo bar"), new AiKnowledgeMarkdownQaSplitter(3).splitText(text));
    }

    // ========== 标题识别 ==========

    @Test
    public void testSplitText_shortQaKeptWhole() {
        // 准备参数：问答对不超过上限时保持完整；只有二级标题（## ）是问题，一级、三级标题不是
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100);
        String text = "# 一级标题\n## 问题一\n### 小节\n答案一\n\n## 问题二\n答案二";

        // 调用
        List<String> result = splitter.splitText(text);
        // 断言：首个二级标题之前的内容作为前导块保留
        assertEquals(ImmutableList.of("# 一级标题", "## 问题一\n### 小节\n答案一", "## 问题二\n答案二"), result);
    }

    @Test
    public void testSplitText_preambleBeforeFirstHeadingIsKept() {
        // 准备参数
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100);

        // 调用
        List<String> result = splitter.splitText("前言：本文档说明\n\n## 问题一\n答案一\n## 问题二\n答案二");
        // 断言
        assertEquals(ImmutableList.of("前言：本文档说明", "## 问题一\n答案一", "## 问题二\n答案二"), result);
    }

    @Test
    public void testSplitText_doesNotTreatNextLineAsHeading() {
        // 准备参数：“##” 后直接换行不是标题，不能把下一行当成标题内容
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100);
        String question = "##\t有效标题\r\n回答";

        // 调用
        List<String> result = splitter.splitText("##\r\n正文\r\n\r\n" + question);
        // 断言：前面的 “##” 行与正文一起作为前导块保留
        assertEquals(ImmutableList.of("##\r\n正文", question), result);
    }

    @Test
    public void testSplitText_nonBreakingSpaceStaysInAnswer() {
        // 准备参数：“##” 后是不换行空格（NBSP），不是标题
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(200);
        String first = "## 问题一\n上半段\n##\u00A0普通文本\n下半段";
        String second = "## 问题二\n答案";

        // 调用
        List<String> result = splitter.splitText(first + "\n" + second);
        // 断言：NBSP 行留在上一个答案中
        assertEquals(ImmutableList.of(first, second), result);
    }

    @Test
    public void testSplitText_trailingHeadingWithoutNewline() {
        // 准备参数：文件末尾的标题行没有换行
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100);

        // 调用，并断言：识别为标题，不能把标题行同时当成答案重复输出
        assertEquals(ImmutableList.of("## 问题一\n答案一", "## 末尾问题"), splitter.splitText("## 问题一\n答案一\n## 末尾问题"));
        assertEquals(ImmutableList.of("## 唯一问题"), splitter.splitText("## 唯一问题"));
    }

    @Test
    public void testSplitText_longSeparatorRun() {
        // 准备参数：标题后超长的空格、制表符
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100);
        String text = "##" + StrUtil.repeat(" \t", 50_000) + "问题\r\n答案";

        // 调用
        List<String> result = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> splitter.splitText(text));
        // 断言：线性时间完成，不发生回溯
        assertEquals(ImmutableList.of(text), result);
    }

    @Test
    public void testSplitText_longBareHeadingLinesNotHeading() {
        // 准备参数：大量没有分隔符的 ## 行，以及 NBSP 分隔的长行，都不应识别为标题
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(100_000);
        String body = StrUtil.repeat("##\n", 20_000) + "##\u00A0" + StrUtil.repeat("\u00A0", 50_000) + "正文";
        String text = body + "\n## 问题\n答案";

        // 调用
        List<String> result = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> splitter.splitText(text));
        // 断言：首个有效标题之前的内容作为前导块保留，不丢失
        assertEquals(2, result.size());
        assertEquals(body.trim(), result.get(0));
        assertEquals("## 问题\n答案", result.get(1));
    }

    // ========== 长答案切分 ==========

    @Test
    public void testSplitText_longAnswerByParagraph() {
        // 准备参数：标题后混合多个空格、制表符，答案超过上限，按段落切分
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(30);
        String paragraph1 = "一二三四五六七八九十一二三四五";
        String paragraph2 = "五四三二一十九八七六五四三二一";
        String text = "## \t  \t问题\r\n" + paragraph1 + "\n\n" + paragraph2;

        // 调用
        List<String> result = splitter.splitText(text);
        // 断言：每个片段都带上去除前导空白的问题
        assertEquals(ImmutableList.of("## 问题\n" + paragraph1, "## 问题\n" + paragraph2), result);
    }

    @Test
    public void testSplitText_longParagraphBySentence() {
        // 准备参数：单个段落超过可用 Token（30 - 问题 2 - 缓冲 10 = 18），按句子累积切分
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(30);
        String answer = "一二三四五六七八九十。甲乙丙丁戊己！子丑寅卯辰巳午未申酉？春夏秋冬。";

        // 调用
        List<String> result = splitter.splitText("## 问题\n" + answer);
        // 断言：句末标点保留在句子中
        assertEquals(ImmutableList.of("## 问题\n一二三四五六七八九十。甲乙丙丁戊己！",
                "## 问题\n子丑寅卯辰巳午未申酉？春夏秋冬。"), result);
    }

    @Test
    public void testSplitText_hardSplitKeepsSurrogatePair() {
        // 准备参数：单个句子超过可用 Token（13 - 问题 1 - 缓冲 10 = 2），按字符窗口强制切分
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(13);
        String answer = "一😀二😀三😀四😀五😀六😀七😀八😀九😀十😀甲😀乙😀丙😀";

        // 调用
        List<String> result = splitter.splitText("## 问\n" + answer);
        // 断言：不会把 emoji 等代理对从中间切开，正文完整
        assertTrue(result.size() > 1);
        StringBuilder body = new StringBuilder();
        for (String chunk : result) {
            assertTrue(chunk.startsWith("## 问\n"));
            String part = chunk.substring("## 问\n".length());
            assertFalse(Character.isHighSurrogate(part.charAt(part.length() - 1)), part);
            assertFalse(Character.isLowSurrogate(part.charAt(0)), part);
            body.append(part);
        }
        assertEquals(answer, body.toString());
    }

    @Test
    public void testSplitText_overlongQuestionStillWithinLimit() {
        // 准备参数：标题本身（200 字）远超 chunkSize = 40
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(40);
        String question = StrUtil.repeat("问", 200);
        String answer = StrUtil.repeat("一二三四五六七八九十", 10) + "\n\n" + StrUtil.repeat("甲乙丙丁戊己庚辛壬癸", 3);

        // 调用
        List<String> result = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> splitter.splitText("## " + question + "\n" + answer));
        // 断言：截断标题，正文不丢、不死循环，每块不超过上限
        assertTrue(result.size() > 1);
        StringBuilder body = new StringBuilder();
        for (String chunk : result) {
            assertTrue(chunk.startsWith("## 问"));
            assertTrue(estimateChinese(chunk) <= 40, "片段超过上限：" + chunk.length());
            body.append(chunk.substring(chunk.indexOf('\n') + 1));
        }
        // 断言：正文完整保留（段落之间的空行除外）
        assertEquals(answer.replace("\n", "").length(), body.toString().replace("\n", "").length());
    }

    @Test
    public void testSplitText_overlongQuestionWithoutBody() {
        // 准备参数
        AiKnowledgeMarkdownQaSplitter splitter = new AiKnowledgeMarkdownQaSplitter(40);

        // 调用
        List<String> result = splitter.splitText("## " + StrUtil.repeat("问", 200));
        // 断言：只有超长标题、没有正文时，仅保留截断后的标题
        assertEquals(1, result.size());
        assertTrue(estimateChinese(result.get(0)) <= 40);
    }

    private static int estimateChinese(String text) {
        return (int) text.chars().filter(c -> c >= 0x4E00 && c <= 0x9FA5).count();
    }

}
