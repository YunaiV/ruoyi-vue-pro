package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.lang.PatternPool;
import cn.hutool.core.util.StrUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 正则分段器：使用 Java 正则语法，编译结果由 Hutool {@link PatternPool} 缓存
 *
 * 语义：每次匹配的位置作为新段的开头，匹配到的文字保留在新段里，因此按标题切分不会丢标题；
 * 只有消耗字符的匹配才作为切分点，纯断言等零长度匹配会被忽略
 *
 * @author 芋道源码
 */
public class AiKnowledgeRegexChunkSplitter {

    /**
     * 正则最大长度
     */
    public static final int MAX_REGEX_LENGTH = 200;
    /**
     * 一级切分最大段数
     */
    public static final int MAX_PIECE_COUNT = 5000;

    /**
     * 校验正则：长度、Java 正则语法、不能匹配空字符串
     *
     * @param regex 正则
     * @return 错误原因；通过返回 null
     */
    public static String validate(String regex) {
        if (StrUtil.isEmpty(regex)) {
            return "正则不能为空";
        }
        if (regex.length() > MAX_REGEX_LENGTH) {
            return "正则不能超过 " + MAX_REGEX_LENGTH + " 个字符";
        }
        Pattern pattern;
        try {
            pattern = PatternPool.get(regex);
        } catch (PatternSyntaxException ex) {
            return "正则语法错误：" + ex.getDescription();
        }
        if (pattern.matcher("").find()) {
            return "正则不能匹配空字符串";
        }
        return null;
    }

    /**
     * 按正则一级切分
     *
     * @param text  文本
     * @param regex 正则，需先通过 {@link #validate(String)}
     * @return 分段；超过 {@link #MAX_PIECE_COUNT} 段抛出 {@link IllegalArgumentException}
     */
    // TODO DONE @AI：方法内注释；
    public static List<String> split(String text, String regex) {
        // 1. 校验正则
        String error = validate(regex);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        List<String> pieces = new ArrayList<>();
        if (StrUtil.isEmpty(text)) {
            return pieces;
        }
        // 2. 每次匹配的位置作为新段的开头
        Matcher matcher = PatternPool.get(regex).matcher(text);
        int start = 0;
        while (matcher.find()) {
            if (matcher.end() == matcher.start()) { // 零长度匹配（如纯断言）不作为切分点
                continue;
            }
            if (matcher.start() > start) {
                addPiece(pieces, text.substring(start, matcher.start()));
                start = matcher.start();
            }
        }
        // 3. 最后一段
        addPiece(pieces, text.substring(start));
        return pieces;
    }

    /**
     * 添加一段：丢弃空白段，去掉首尾空白；超过 {@link #MAX_PIECE_COUNT} 段抛出 {@link IllegalArgumentException}
     *
     * @param pieces 已切出的分段
     * @param piece  待添加的分段
     */
    private static void addPiece(List<String> pieces, String piece) {
        if (StrUtil.isBlank(piece)) {
            return;
        }
        if (pieces.size() >= MAX_PIECE_COUNT) {
            throw new IllegalArgumentException("按该正则切出的段数超过 " + MAX_PIECE_COUNT + " 段，请调整正则");
        }
        pieces.add(StrUtil.trim(piece));
    }

}
