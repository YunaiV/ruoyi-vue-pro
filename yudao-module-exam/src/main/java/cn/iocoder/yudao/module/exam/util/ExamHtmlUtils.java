package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.util.Locale;

/**
 * 试题富文本工具类
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamHtmlUtils {

    /**
     * 摘要的最大长度
     */
    private static final int SUMMARY_MAX_LENGTH = 80;

    /**
     * 纯文本转换成富文本：转义特殊字符，换行转换成 br 标签
     *
     * @param text 纯文本
     * @return 富文本
     */
    public static String fromText(String text) {
        if (StrUtil.isBlank(text)) {
            return StrUtil.EMPTY;
        }
        String normalized = text.trim().replace("\r\n", "\n").replace("\r", "\n");
        return HtmlUtil.escape(normalized).replace("\n", "<br>");
    }

    /**
     * 富文本转换成纯文本；只有图片时返回“[图片]”
     *
     * @param html 富文本
     * @return 纯文本
     */
    public static String toText(String html) {
        if (StrUtil.isBlank(html)) {
            return StrUtil.EMPTY;
        }
        Document document = Jsoup.parseBodyFragment(html);
        String text = StrUtil.trim(document.body().text());
        return StrUtil.isEmpty(text) && !document.select("img").isEmpty() ? "[图片]" : text;
    }

    /**
     * 富文本转换成列表展示用的摘要
     *
     * @param html 富文本
     * @return 摘要
     */
    public static String toSummary(String html) {
        return StrUtil.maxLength(toText(html), SUMMARY_MAX_LENGTH);
    }

    /**
     * 富文本转换成查重用的文本：忽略标签、空白与大小写
     *
     * @param html 富文本
     * @return 查重文本
     */
    public static String toCompareText(String html) {
        if (StrUtil.isBlank(html)) {
            return StrUtil.EMPTY;
        }
        // 图片地址参与比较，避免只有图片的试题互相判为重复
        Document document = Jsoup.parseBodyFragment(html);
        StringBuilder text = new StringBuilder(document.body().text());
        document.select("img").forEach(image -> text.append(image.attr("src")));
        return StrUtil.cleanBlank(text).toLowerCase(Locale.ROOT);
    }

}
