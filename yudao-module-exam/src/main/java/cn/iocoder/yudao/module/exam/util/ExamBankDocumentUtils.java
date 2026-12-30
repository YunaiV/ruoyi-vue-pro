package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 题库参考资料工具类：正文摘要、关键词命中片段与附件文本提取
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamBankDocumentUtils {

    /**
     * 支持提取文本的文件扩展名
     */
    public static final List<String> EXTRACT_FILE_TYPES = Collections.unmodifiableList(
            Arrays.asList("txt", "md", "pdf", "docx"));

    /**
     * 摘要的最大长度
     */
    private static final int SUMMARY_MAX_LENGTH = 120;
    /**
     * 命中片段的最大数量
     */
    private static final int SNIPPET_MAX_COUNT = 2;
    /**
     * 命中片段中，关键词前后各保留的长度
     */
    private static final int SNIPPET_CONTEXT_LENGTH = 50;
    /**
     * 省略号
     */
    private static final String ELLIPSIS = "...";

    /**
     * PDF 每次提取的页数；分批提取，达到正文的最大长度后提前结束
     */
    private static final int PDF_PAGE_BATCH_SIZE = 50;
    /**
     * 不是 UTF-8 编码的文本，按 GB18030 读取；兼容 GBK、GB2312
     */
    private static final Charset GB18030 = Charset.forName("GB18030");

    /**
     * 常见的 HTML 标签；只匹配已知标签，避免误删正文中的 {@code x<y}、{@code List<String>} 等内容
     */
    // TODO @AI：jsoup 会不会更好噢？
    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("</?(?:a|article|audio|b|blockquote|br|caption"
            + "|code|col|colgroup|dd|del|div|dl|dt|em|figcaption|figure|font|footer|h[1-6]|header|hr|i|iframe|img|ins"
            + "|label|li|mark|ol|p|pre|s|script|section|small|source|span|strong|style|sub|sup|table|tbody|td|tfoot"
            + "|th|thead|tr|u|ul|video)(?:\\s[^<>]*)?/?>", Pattern.CASE_INSENSITIVE);
    /**
     * 连续的空白字符，包含不换行空格、全角空格
     */
    private static final Pattern BLANK_PATTERN = Pattern.compile("[\\s\\u00A0\\u3000]+");
    /**
     * 连续 3 个及以上的换行，中间可以有空白
     */
    private static final Pattern BLANK_LINE_PATTERN = Pattern.compile("\\n(?:[ \\t]*\\n){2,}");

    // ========== 摘要与命中片段 ==========

    /**
     * 正文转换成纯文本：去除 HTML 标签，合并多余空白
     *
     * @param content 正文
     * @return 纯文本
     */
    public static String toPlainText(String content) {
        if (StrUtil.isBlank(content)) {
            return StrUtil.EMPTY;
        }
        String text = HTML_TAG_PATTERN.matcher(content).replaceAll(" ");
        return mergeBlank(HtmlUtil.unescape(text));
    }

    /**
     * 截取正文开头作为摘要
     *
     * @param content 正文
     * @return 摘要，纯文本
     */
    public static String buildSummary(String content) {
        String text = toPlainText(content);
        String summary = subText(text, 0, SUMMARY_MAX_LENGTH);
        return summary.length() < text.length() ? summary + ELLIPSIS : summary;
    }

    /**
     * 提取正文命中关键词的片段；忽略大小写，片段之间不重叠
     *
     * @param content 正文
     * @param keyword 关键词
     * @return 片段列表，纯文本；关键词为空或正文没有命中时，返回空列表
     */
    public static List<String> buildSnippets(String content, String keyword) {
        if (StrUtil.isBlank(content) || StrUtil.isBlank(keyword)) {
            return Collections.emptyList();
        }
        String text = toPlainText(content);
        String word = mergeBlank(keyword);
        List<String> snippets = new ArrayList<>();
        int fromIndex = 0;
        while (snippets.size() < SNIPPET_MAX_COUNT) {
            int index = StrUtil.indexOfIgnoreCase(text, word, fromIndex);
            if (index < 0) {
                break;
            }
            int startIndex = Math.max(fromIndex, index - SNIPPET_CONTEXT_LENGTH);
            int endIndex = Math.min(text.length(), index + word.length() + SNIPPET_CONTEXT_LENGTH);
            snippets.add((startIndex > 0 ? ELLIPSIS : "") + subText(text, startIndex, endIndex)
                    + (endIndex < text.length() ? ELLIPSIS : ""));
            fromIndex = endIndex;
        }
        return snippets;
    }

    private static String mergeBlank(String text) {
        return BLANK_PATTERN.matcher(text).replaceAll(" ").trim();
    }

    /**
     * 截取文本；边界落在表情等占 2 个 char 的字符中间时，不保留半个字符，否则响应无法序列化成 JSON
     */
    private static String subText(String text, int startIndex, int endIndex) {
        int start = isInsideSurrogatePair(text, startIndex) ? startIndex + 1 : startIndex;
        int end = Math.min(endIndex, text.length());
        end = isInsideSurrogatePair(text, end) ? end - 1 : end;
        return text.substring(start, end);
    }

    private static boolean isInsideSurrogatePair(String text, int index) {
        return index > 0 && index < text.length()
                && Character.isSurrogatePair(text.charAt(index - 1), text.charAt(index));
    }

    // ========== 附件文本提取 ==========

    /**
     * 提取文件的文本；超过正文的最大长度时截断
     *
     * @param fileType 文件扩展名，参见 {@link #EXTRACT_FILE_TYPES}
     * @param bytes 文件内容
     * @return 纯文本，保留换行；扫描件等没有文字的文件返回空字符串
     * @throws IOException 文件损坏、加密等无法解析时
     */
    public static String extractText(String fileType, byte[] bytes) throws IOException {
        String text;
        switch (fileType) {
            case "txt":
            case "md":
                text = decodeText(bytes);
                break;
            case "pdf":
                text = extractPdfText(bytes);
                break;
            case "docx":
                text = extractDocxText(bytes);
                break;
            default:
                throw new IllegalArgumentException("不支持的文件类型：" + fileType);
        }
        // 统一换行，去除字节顺序标记与空字符，合并多余空行
        text = text.replace("\r\n", "\n").replace('\r', '\n').replace("\uFEFF", "").replace("\u0000", "");
        text = BLANK_LINE_PATTERN.matcher(text).replaceAll("\n\n").trim();
        return subText(text, 0, ExamBankDocumentDO.CONTENT_MAX_LENGTH);
    }

    /**
     * 读取文本：优先识别 UTF-16 的字节顺序标记，其次 UTF-8，都不是时按 GB18030
     */
    private static String decodeText(byte[] bytes) {
        if (bytes.length >= 2 && ((bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE)
                || (bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF))) {
            return new String(bytes, StandardCharsets.UTF_16);
        }
        try {
            // newDecoder 遇到非法字节时抛出异常，用于判断是否为 UTF-8
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ex) {
            return new String(bytes, GB18030);
        }
    }

    private static String extractPdfText(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            StringBuilder text = new StringBuilder();
            int pageCount = document.getNumberOfPages();
            for (int page = 1; page <= pageCount; page += PDF_PAGE_BATCH_SIZE) {
                if (text.length() >= ExamBankDocumentDO.CONTENT_MAX_LENGTH) {
                    break;
                }
                stripper.setStartPage(page);
                stripper.setEndPage(page + PDF_PAGE_BATCH_SIZE - 1);
                text.append(stripper.getText(document));
            }
            return text.toString();
        }
    }

    private static String extractDocxText(byte[] bytes) throws IOException {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return extractor.getText();
        }
    }

}
