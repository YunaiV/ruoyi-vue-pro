package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.util.CharUtil;
import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 问卷文本工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyTextUtils {

    /**
     * 双端统一的空白字符集，不用各语言自带的 trim
     */
    private static final String BLANK_CHARS = " \t\n\r\f\u000B\u00A0\u3000";
    /**
     * 连续的空白字符
     */
    private static final Pattern BLANK_PATTERN = Pattern.compile("[" + BLANK_CHARS + "]+");
    /**
     * HTML 实体，支持常用命名实体与十进制、十六进制数字实体
     */
    private static final Pattern ENTITY_PATTERN = Pattern.compile("&(nbsp|lt|gt|quot|apos|amp|#\\d{1,7}|#x[0-9a-fA-F]{1,6});");
    /**
     * HTML 注释的开始标记
     */
    private static final String COMMENT_START = "<!--";
    /**
     * HTML 注释的结束标记
     */
    private static final String COMMENT_END = "-->";

    /**
     * 去首尾空白
     */
    public static String trimBlank(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && BLANK_CHARS.indexOf(text.charAt(start)) >= 0) {
            start++;
        }
        while (end > start && BLANK_CHARS.indexOf(text.charAt(end - 1)) >= 0) {
            end--;
        }
        return text.substring(start, end);
    }

    /**
     * 去掉全部空白
     */
    public static String removeBlank(String text) {
        return BLANK_PATTERN.matcher(text).replaceAll("");
    }

    /**
     * 是否为空或仅含空白
     */
    public static boolean isBlank(String text) {
        return text == null || trimBlank(text).isEmpty();
    }

    /**
     * 去掉 HTML 标签与注释，不解码实体
     */
    public static String stripTags(String text) {
        return removeTags(removeComments(text));
    }

    /**
     * 去掉注释，没有闭合的注释保留原文；逐段查找，耗时与文本长度成正比
     */
    private static String removeComments(String text) {
        StringBuilder result = new StringBuilder(text.length());
        int index = 0;
        int start = text.indexOf(COMMENT_START);
        while (start >= 0) {
            int end = text.indexOf(COMMENT_END, start + COMMENT_START.length());
            if (end < 0) {
                break;
            }
            result.append(text, index, start);
            index = end + COMMENT_END.length();
            start = text.indexOf(COMMENT_START, index);
        }
        return result.append(text, index, text.length()).toString();
    }

    /**
     * 去掉标签，没有闭合的标签保留原文；逐段查找，耗时与文本长度成正比
     */
    private static String removeTags(String text) {
        StringBuilder result = new StringBuilder(text.length());
        int index = 0;
        int start = text.indexOf('<');
        while (start >= 0) {
            if (!isTagStart(text, start)) {
                start = text.indexOf('<', start + 1);
                continue;
            }
            int end = text.indexOf('>', start);
            if (end < 0) {
                break;
            }
            result.append(text, index, start);
            index = end + 1;
            start = text.indexOf('<', index);
        }
        return result.append(text, index, text.length()).toString();
    }

    /**
     * 「<」之后是否为标签名，允许以「/」开头
     */
    private static boolean isTagStart(String text, int start) {
        int index = start + 1 < text.length() && text.charAt(start + 1) == '/' ? start + 2 : start + 1;
        return index < text.length() && CharUtil.isLetter(text.charAt(index));
    }

    /**
     * 富文本转纯文本：去标签、解码实体、去首尾空白
     */
    public static String toPlainText(String html) {
        if (StrUtil.isEmpty(html)) {
            return "";
        }
        Matcher matcher = ENTITY_PATTERN.matcher(stripTags(html));
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(decodeEntity(matcher.group(), matcher.group(1))));
        }
        matcher.appendTail(result);
        return trimBlank(result.toString());
    }

    /**
     * 解码 HTML 实体，不支持的实体原样返回
     */
    private static String decodeEntity(String entity, String name) {
        switch (name) {
            case "nbsp":
                return " ";
            case "lt":
                return "<";
            case "gt":
                return ">";
            case "quot":
                return "\"";
            case "apos":
                return "'";
            case "amp":
                return "&";
            default:
                boolean hex = name.charAt(1) == 'x';
                int code = Integer.parseInt(name.substring(hex ? 2 : 1), hex ? 16 : 10);
                // 代理码位不是完整字符，解码后会产生乱码
                boolean valid = code > 0 && code <= Character.MAX_CODE_POINT
                        && (code < Character.MIN_SURROGATE || code > Character.MAX_SURROGATE);
                return valid ? new String(Character.toChars(code)) : entity;
        }
    }

    /**
     * 转义 HTML 特殊字符
     */
    public static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#039;");
    }

    /**
     * 码点数
     */
    public static int getCodePointLength(String text) {
        return text.codePointCount(0, text.length());
    }

    /**
     * 按码点截断，超出时追加省略号；为空时原样返回
     */
    public static String truncate(String text, int max) {
        if (text == null || getCodePointLength(text) <= max) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, max)) + "…";
    }

}
