package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.collection.CollUtil;
import lombok.AllArgsConstructor;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 自定义正则工具类：检查正则是否可用，并安全地匹配文本
 *
 * 与浏览器的 RegExp 保持一致：只要求部分匹配，需要整体匹配时由正则自己写 ^ 和 $
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyPatternUtils {

    /**
     * 正则的最大码点数
     */
    public static final int MAX_PATTERN_LENGTH = 200;
    /**
     * 正则不匹配时提示的最大码点数
     */
    public static final int MAX_PATTERN_MESSAGE_LENGTH = 100;

    /**
     * 外层重复次数不超过它时，内层可以有不定长的重复
     */
    private static final int MAX_SAFE_REPEAT = 4;
    /**
     * 单次匹配最多读取的字符数，超出时停止回溯
     */
    private static final int MAX_READ_COUNT = 5_000_000;

    /**
     * 判断两段重复是否重叠时使用的固定样本：ASCII 字符，以及常见的中文、全角字符
     */
    private static final String SAMPLES = buildSamples();
    /**
     * 浏览器的 \s 比 Java 多匹配的空白
     */
    private static final String EXTRA_BLANKS = "\\x{a0}\\x{1680}\\x{2000}-\\x{200a}\\x{2028}\\x{2029}\\x{202f}\\x{205f}\\x{3000}\\x{feff}";

    /**
     * 获得正则不可用的原因
     *
     * @param pattern 正则
     * @return 原因；可用时返回 null
     */
    public static String getPatternError(String pattern) {
        if (SurveyTextUtils.getCodePointLength(pattern) > MAX_PATTERN_LENGTH) {
            return "不能超过 " + MAX_PATTERN_LENGTH + " 个字符";
        }
        try {
            // 先按原文编译，保证解析时括号与转义是完整的
            Pattern.compile(pattern);
            PatternParser parser = new PatternParser(pattern);
            Pattern.compile(parser.parse());
            return parser.unsafe ? "包含嵌套的重复，可能导致校验卡顿，请简化" : null;
        } catch (UnsupportedSyntaxException e) {
            return "包含浏览器不支持的写法";
        } catch (IllegalArgumentException | StackOverflowError e) {
            return "语法不正确";
        }
    }

    /**
     * 判断文本是否匹配正则；正则不可用时不限制，避免填写者无法提交
     *
     * @param pattern 正则
     * @param text 文本
     * @return 是否匹配；回溯过多时视为不匹配
     */
    public static boolean isMatched(String pattern, String text) {
        Pattern compiledPattern;
        try {
            Pattern.compile(pattern);
            compiledPattern = Pattern.compile(new PatternParser(pattern).parse());
        } catch (UnsupportedSyntaxException | IllegalArgumentException | StackOverflowError e) {
            return true;
        }
        try {
            return compiledPattern.matcher(new LimitedText(text, new int[]{MAX_READ_COUNT})).find();
        } catch (ReadLimitException | StackOverflowError e) {
            return false;
        }
    }

    /**
     * 构建固定样本
     */
    private static String buildSamples() {
        StringBuilder samples = new StringBuilder();
        for (char ch = 0; ch < 128; ch++) {
            samples.append(ch);
        }
        return samples.append("\u00a0\u00e9\u03a9\u3000\u3002\uff0c\u4e00\u4e2d\u56fd\u9fa5\uff10\uff21").toString();
    }

    /**
     * 正则使用了 Java 与浏览器含义不同，或浏览器不支持的写法
     *
     * @author 芋道源码
     */
    private static class UnsupportedSyntaxException extends RuntimeException {

        UnsupportedSyntaxException() {
            super(null, null, false, false);
        }

    }

    /**
     * 匹配读取的字符数超出上限
     *
     * @author 芋道源码
     */
    private static class ReadLimitException extends RuntimeException {

        ReadLimitException() {
            super(null, null, false, false);
        }

    }

    /**
     * 限制读取次数的文本，用于中止回溯过多的匹配
     *
     * @author 芋道源码
     */
    @AllArgsConstructor
    private static class LimitedText implements CharSequence {

        /**
         * 原始文本
         */
        private final String text;
        /**
         * 剩余的可读取次数，截取的子文本共用
         */
        private final int[] remaining;

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public char charAt(int index) {
            if (--remaining[0] < 0) {
                throw new ReadLimitException();
            }
            return text.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new LimitedText(text.substring(start, end), remaining);
        }

        @Override
        public String toString() {
            return text;
        }

    }

    /**
     * 正则中的一个匹配项：单个字符、字符集或分组，连同它的重复次数
     *
     * @author 芋道源码
     */
    private static class PatternItem {

        /**
         * 能匹配的样本，值为样本下标；分组取全部分支的并集
         */
        private final BitSet chars = new BitSet();
        /**
         * 分组的各个分支；不是分组时为空
         */
        private List<List<PatternItem>> branches;
        /**
         * 最少重复次数
         */
        private int min = 1;
        /**
         * 最多重复次数；不限时为 Integer.MAX_VALUE
         */
        private int max = 1;
        /**
         * 自身或内部是否有不定长的重复
         */
        private boolean variable;

        /**
         * 是否为没有重复次数的分组，可以直接展开
         */
        boolean isPlainGroup() {
            return branches != null && min == 1 && max == 1;
        }

    }

    /**
     * 正则解析器：转换为与浏览器含义一致的 Java 写法，并检查嵌套的重复
     *
     * 入参须已通过 Java 编译，因此不再检查括号是否完整
     *
     * @author 芋道源码
     */
    private static class PatternParser {

        /**
         * 正则原文
         */
        private final String source;
        /**
         * 判断重叠的样本，包含正则自身出现的字符
         */
        private final List<String> samples = new ArrayList<>();
        /**
         * 转换后的正则
         */
        private final StringBuilder output = new StringBuilder();
        /**
         * 当前解析的位置
         */
        private int index;
        /**
         * 已出现的捕获组数量
         */
        private int groupCount;
        /**
         * 是否包含容易造成大量回溯的嵌套重复
         */
        private boolean unsafe;

        PatternParser(String source) {
            this.source = source;
            (SAMPLES + source).codePoints().distinct()
                    .forEach(codePoint -> samples.add(new String(Character.toChars(codePoint))));
        }

        /**
         * 解析正则
         *
         * @return 转换后的正则
         */
        String parse() {
            parseBranches();
            return output.toString();
        }

        /**
         * 解析由 | 分隔的各个分支，到分组结尾或正则结尾为止
         */
        private List<List<PatternItem>> parseBranches() {
            List<List<PatternItem>> branches = new ArrayList<>();
            List<PatternItem> items = new ArrayList<>();
            branches.add(items);
            while (index < source.length() && source.charAt(index) != ')') {
                if (source.charAt(index) == '|') {
                    output.append(source.charAt(index++));
                    items = new ArrayList<>();
                    branches.add(items);
                    continue;
                }
                PatternItem item = parseItem();
                parseQuantifier(item);
                if (item != null) {
                    items.add(item);
                }
            }
            return branches;
        }

        /**
         * 解析一个匹配项，不含重复次数
         *
         * @return 匹配项；只判断位置、不占用字符时返回 null
         */
        private PatternItem parseItem() {
            char ch = source.charAt(index);
            switch (ch) {
                case '^':
                    output.append(source.charAt(index++));
                    return null;
                case '$':
                    // Java 的 $ 还能匹配末尾换行之前的位置
                    index++;
                    output.append("\\z");
                    return null;
                case '(':
                    return parseGroup();
                case '[':
                    return parseCharClass();
                case '\\':
                    return parseEscape();
                default:
                    int codePoint = source.codePointAt(index);
                    index += Character.charCount(codePoint);
                    return buildItem(new String(Character.toChars(codePoint)));
            }
        }

        /**
         * 解析分组与前后查找
         */
        private PatternItem parseGroup() {
            // 1. 分组的开头
            boolean lookaround = false;
            int start = index++;
            if (source.startsWith("?", index)) {
                if (source.startsWith("?:", index)) {
                    index += 2;
                } else if (source.startsWith("?=", index) || source.startsWith("?!", index)) {
                    lookaround = true;
                    index += 2;
                } else if (source.startsWith("?<=", index) || source.startsWith("?<!", index)) {
                    lookaround = true;
                    index += 3;
                } else if (source.startsWith("?<", index)) {
                    groupCount++;
                    index = source.indexOf('>', index) + 1;
                } else {
                    throw new UnsupportedSyntaxException();
                }
            } else {
                groupCount++;
            }
            output.append(source, start, index);

            // 2. 分组的内容
            PatternItem item = new PatternItem();
            item.branches = parseBranches();
            for (List<PatternItem> branch : item.branches) {
                for (PatternItem child : branch) {
                    item.chars.or(child.chars);
                    item.variable |= child.variable;
                }
            }
            index++;
            output.append(')');
            return lookaround ? null : item;
        }

        /**
         * 解析字符集；Java 独有的嵌套与交集写法，在浏览器中含义不同
         */
        private PatternItem parseCharClass() {
            StringBuilder result = new StringBuilder().append(source.charAt(index++));
            boolean negated = source.charAt(index) == '^';
            if (negated) {
                result.append(source.charAt(index++));
            }
            if (source.charAt(index) == ']') {
                throw new UnsupportedSyntaxException();
            }
            while (source.charAt(index) != ']') {
                char ch = source.charAt(index);
                if (ch == '[' || source.startsWith("&&", index)) {
                    throw new UnsupportedSyntaxException();
                }
                if (ch != '\\') {
                    result.append(source.charAt(index++));
                    continue;
                }
                String escape = readEscape();
                if (Character.isDigit(escape.charAt(1))) {
                    throw new UnsupportedSyntaxException();
                }
                if ("\\s".equals(escape)) {
                    result.append(EXTRA_BLANKS);
                }
                result.append("\\S".equals(escape) && !negated ? "[^" + EXTRA_BLANKS + "\\s]" : escape);
            }
            index++;
            return buildItem(result.append(']').toString());
        }

        /**
         * 解析字符集以外的转义
         */
        private PatternItem parseEscape() {
            String escape = readEscape();
            char ch = escape.charAt(1);
            if (ch == 'b' || ch == 'B') {
                output.append(escape);
                return null;
            }
            if (ch == 's' || ch == 'S') {
                return buildItem((ch == 's' ? "[" : "[^") + EXTRA_BLANKS + "\\s]");
            }
            if (Character.isDigit(ch) || ch == 'k') {
                // 反向引用的内容不确定，视为可以匹配任意字符
                if (Character.isDigit(ch) && (ch == '0' || ch - '0' > groupCount)) {
                    throw new UnsupportedSyntaxException();
                }
                PatternItem item = new PatternItem();
                item.chars.set(0, samples.size());
                output.append(escape);
                return item;
            }
            return buildItem(escape);
        }

        /**
         * 读取一个转义；只接受 Java 与浏览器含义一致的写法
         */
        private String readEscape() {
            int start = index;
            int codePoint = source.codePointAt(index + 1);
            index += 1 + Character.charCount(codePoint);
            if (codePoint == 'x' || codePoint == 'u') {
                if (source.startsWith("{", index)) {
                    throw new UnsupportedSyntaxException();
                }
                index += codePoint == 'x' ? 2 : 4;
            } else if (codePoint == 'k') {
                index = source.indexOf('>', index) + 1;
            } else if (codePoint < 128 && Character.isLetter(codePoint) && "dDwWsSbBnrtf".indexOf(codePoint) < 0) {
                throw new UnsupportedSyntaxException();
            }
            return source.substring(start, index);
        }

        /**
         * 构建匹配单个字符的匹配项，并记录它能匹配的样本
         */
        private PatternItem buildItem(String text) {
            output.append(text);
            PatternItem item = new PatternItem();
            Pattern pattern = Pattern.compile(text);
            for (int i = 0; i < samples.size(); i++) {
                item.chars.set(i, pattern.matcher(samples.get(i)).matches());
            }
            return item;
        }

        /**
         * 解析匹配项之后的重复次数，并检查是否形成嵌套的重复
         *
         * @param item 匹配项；只判断位置时为空，不能设置重复次数
         */
        private void parseQuantifier(PatternItem item) {
            if (!isQuantifier()) {
                return;
            }
            if (item == null) {
                throw new UnsupportedSyntaxException();
            }
            // 1. 读取重复次数
            int start = index;
            char ch = source.charAt(index);
            if (ch == '{') {
                int end = source.indexOf('}', index);
                String[] counts = source.substring(index + 1, end).split(",", -1);
                item.min = Integer.parseInt(counts[0]);
                item.max = counts.length == 1 ? item.min
                        : counts[1].isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(counts[1]);
                index = end + 1;
            } else {
                item.min = ch == '+' ? 1 : 0;
                item.max = ch == '?' ? 1 : Integer.MAX_VALUE;
                index++;
            }
            if (source.startsWith("?", index)) {
                index++;
            }
            // 连续的重复符号是 Java 独有的占有模式
            if (isQuantifier()) {
                throw new UnsupportedSyntaxException();
            }
            output.append(source, start, index);

            // 2. 检查嵌套的重复
            if (item.branches != null && item.max > MAX_SAFE_REPEAT && isAmbiguous(expandBranches(item.branches))) {
                unsafe = true;
            }
            item.variable |= item.min != item.max;
        }

        /**
         * 当前位置是否为重复符号
         */
        private boolean isQuantifier() {
            return index < source.length() && "*+?{".indexOf(source.charAt(index)) >= 0;
        }

        /**
         * 展开没有重复次数的分组，例如 ((a+)) 与 (a+) 等价
         */
        private static List<List<PatternItem>> expandBranches(List<List<PatternItem>> branches) {
            List<List<PatternItem>> result = new ArrayList<>();
            for (List<PatternItem> branch : branches) {
                if (branch.size() == 1 && branch.get(0).isPlainGroup()) {
                    result.addAll(expandBranches(branch.get(0).branches));
                } else {
                    result.add(expandItems(branch));
                }
            }
            return result;
        }

        /**
         * 展开分支中没有重复次数、也没有其它分支的分组
         */
        private static List<PatternItem> expandItems(List<PatternItem> items) {
            List<PatternItem> result = new ArrayList<>();
            for (PatternItem item : items) {
                if (item.isPlainGroup() && item.branches.size() == 1) {
                    result.addAll(expandItems(item.branches.get(0)));
                } else {
                    result.add(item);
                }
            }
            return result;
        }

        /**
         * 判断分组重复时，同一段文本是否有多种拆分方式
         */
        private static boolean isAmbiguous(List<List<PatternItem>> branches) {
            for (int i = 0; i < branches.size(); i++) {
                List<PatternItem> branch = branches.get(i);
                // 1. 分支内有不定长的重复，且没有能隔开每一轮的固定内容，例如 (a+)+
                if (CollUtil.contains(branch, item -> item.variable) && !hasSeparator(branch)) {
                    return true;
                }
                // 2. 分支能由其它单字符分支拼出，例如 (a|aa)+
                BitSet singleChars = new BitSet();
                for (int j = 0; j < branches.size(); j++) {
                    if (i != j && branches.get(j).size() == 1) {
                        singleChars.or(branches.get(j).get(0).chars);
                    }
                }
                if (!branch.isEmpty() && branch.stream().allMatch(item -> item.chars.intersects(singleChars))) {
                    return true;
                }
                // 3. 与后面的分支逐项重叠，例如 (ab|a[bc])+
                for (int j = i + 1; j < branches.size(); j++) {
                    if (isOverlapped(branch, branches.get(j))) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * 分支内是否有必须出现、且不会被不定长重复匹配到的固定内容，例如 (-\w+)* 中的 -
         */
        private static boolean hasSeparator(List<PatternItem> items) {
            BitSet variableChars = new BitSet();
            items.stream().filter(item -> item.variable).forEach(item -> variableChars.or(item.chars));
            return items.stream().anyMatch(item -> !item.variable && item.min > 0
                    && !item.chars.isEmpty() && !item.chars.intersects(variableChars));
        }

        /**
         * 两个分支是否项数相同，且每一项都能匹配相同的字符
         */
        private static boolean isOverlapped(List<PatternItem> items, List<PatternItem> others) {
            if (items.isEmpty() || items.size() != others.size()) {
                return false;
            }
            for (int i = 0; i < items.size(); i++) {
                if (!items.get(i).chars.intersects(others.get(i).chars)) {
                    return false;
                }
            }
            return true;
        }

    }

}
