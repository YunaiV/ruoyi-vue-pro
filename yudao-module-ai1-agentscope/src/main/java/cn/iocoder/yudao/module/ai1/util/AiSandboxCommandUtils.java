package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI 沙箱命令的工具类：按沙箱配置「允许执行的命令」校验 Bash 的命令行
 *
 * 1. 只校验命令名，不解析参数：命令行按换行、;、&amp;、&amp;&amp;、|、||、圆括号拆成多段，每一段的命令名（跳过前面的环境变量赋值、Shell 关键字）
 *    都必须在允许的列表里；带路径的命令（例如说 /usr/bin/python3、./run.sh）、以变量开头的命令一律不通过
 * 2. 拒绝命令替换（$(...)、反引号）与进程替换（&lt;(...)、&gt;(...)）：其中的命令不经过上面的拆分
 * 3. 引号、反斜杠转义内的分隔符不拆分；注释、here-document 的正文不当作命令（结束标记不带引号时正文会展开，其中的命令替换同样拒绝）；重定向里的 &amp;（2&gt;&amp;1）不当作分隔符
 * 4. 识别不了的写法按不通过处理，由模型换一种写法：例如说函数定义、case 的多个分支、算术展开 $((...))
 * 5. 这是防止模型随手执行无关命令的约束，不是安全边界：把 bash、sh、env、xargs、find 这类可以再执行其它命令的程序加入列表，
 *    等于不限制；隔离仍由容器（Docker）或部署环境（Runner）保证
 *
 * @author 芋道源码
 */
public class AiSandboxCommandUtils {

    /**
     * 段首可以跳过的 Shell 关键字：其后才是命令名
     */
    private static final Set<String> SKIP_KEYWORDS = ImmutableSet.of("if", "then", "else", "elif", "fi", "do", "done", "while", "until",
            "time", "!", "{", "}");
    /**
     * 整段都不执行命令的 Shell 关键字：for / select 的循环变量、case 的匹配值、条件测试（[ ... ]、[[ ... ]]）
     */
    private static final Set<String> SKIP_SEGMENT_KEYWORDS = ImmutableSet.of("for", "select", "case", "esac", "in", "[", "[[");
    /**
     * 环境变量赋值，例如说 LANG=C
     */
    private static final Pattern ENV_ASSIGNMENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*=.*$", Pattern.DOTALL);

    /**
     * 按允许执行的命令校验命令行
     *
     * @param commandLine     命令行
     * @param allowedCommands 允许执行的命令名；为空表示不限制
     * @return 不通过的原因；通过时返回 null
     */
    public static String validateCommand(String commandLine, Collection<String> allowedCommands) {
        if (CollUtil.isEmpty(allowedCommands) || StrUtil.isBlank(commandLine)) {
            return null;
        }
        // 1. 拆分成多段；含命令替换、进程替换时直接拒绝
        List<List<String>> segments = splitSegments(commandLine);
        if (segments == null) {
            return "沙箱配置限制了可执行的命令，不能使用命令替换（$(...)、反引号）或进程替换";
        }
        // 2. 逐段校验命令名
        for (List<String> words : segments) {
            String command = getCommandName(words);
            if (command != null && !allowedCommands.contains(command)) {
                return StrUtil.format("命令 {} 不在沙箱配置允许执行的命令里，允许的命令：{}",
                        StrUtil.maxLength(command, 64), CollUtil.join(allowedCommands, "、"));
            }
        }
        return null;
    }

    /**
     * 取一段的命令名：跳过环境变量赋值与段首关键字；这一段不执行命令时返回 null
     */
    private static String getCommandName(List<String> words) {
        for (String word : words) {
            if (SKIP_SEGMENT_KEYWORDS.contains(word)) {
                return null;
            }
            if (SKIP_KEYWORDS.contains(word) || ENV_ASSIGNMENT.matcher(word).matches()) {
                continue;
            }
            return word;
        }
        return null;
    }

    /**
     * 把命令行拆成多段，每一段再按空白拆成单词（去掉引号）；含命令替换、进程替换时返回 null
     */
    private static List<List<String>> splitSegments(String commandLine) {
        List<List<String>> segments = new ArrayList<>();
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        // 单词是否已开始：区分空字符串参数（''）与没有单词
        boolean wordStarted = false;
        // 待跳过正文的 here-document 结束标记（原始写法，用于区分正文是否展开）
        List<String> heredocDelimiters = new ArrayList<>();
        char quote = 0;
        int length = commandLine.length();
        for (int i = 0; i < length; i++) {
            char c = commandLine.charAt(i);
            // 1. 单引号内：原样，直到下一个单引号
            if (quote == '\'') {
                if (c == '\'') {
                    quote = 0;
                } else {
                    word.append(c);
                }
                continue;
            }
            // 2. 命令替换：双引号内同样生效
            if (c == '`' || (c == '$' && i + 1 < length && commandLine.charAt(i + 1) == '(')) {
                return null;
            }
            // 3. 反斜杠转义：下一个字符原样
            if (c == '\\' && i + 1 < length) {
                word.append(commandLine.charAt(++i));
                wordStarted = true;
                continue;
            }
            // 4. 双引号内：除命令替换、转义外原样
            if (quote == '"') {
                if (c == '"') {
                    quote = 0;
                } else {
                    word.append(c);
                }
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
                wordStarted = true;
                continue;
            }
            // 5. 进程替换
            if ((c == '<' || c == '>') && i + 1 < length && commandLine.charAt(i + 1) == '(') {
                return null;
            }
            // 6. here-document：记下结束标记，正文在本行结束后跳过
            if (c == '<' && i + 1 < length && commandLine.charAt(i + 1) == '<'
                    && !(i + 2 < length && commandLine.charAt(i + 2) == '<')) {
                int start = i + 2;
                if (start < length && commandLine.charAt(start) == '-') {
                    start++;
                }
                while (start < length && (commandLine.charAt(start) == ' ' || commandLine.charAt(start) == '\t')) {
                    start++;
                }
                int end = start;
                while (end < length && !Character.isWhitespace(commandLine.charAt(end)) && ";&|()<>".indexOf(commandLine.charAt(end)) < 0) {
                    end++;
                }
                String delimiter = commandLine.substring(start, end);
                if (StrUtil.isNotEmpty(StrUtil.removeAll(delimiter, '\'', '"', '\\'))) {
                    heredocDelimiters.add(delimiter);
                }
                wordStarted = endWord(words, word, wordStarted);
                i = end - 1;
                continue;
            }
            // 7.1 注释：单词开头的 # 到行尾不是命令
            if (c == '#' && !wordStarted) {
                int lineEnd = commandLine.indexOf('\n', i);
                i = (lineEnd < 0 ? length : lineEnd) - 1;
                continue;
            }
            // 7.2 重定向里的 &（2>&1、<&0、&>file）不是分隔符
            if (c == '&' && ((i > 0 && (commandLine.charAt(i - 1) == '>' || commandLine.charAt(i - 1) == '<'))
                    || (i + 1 < length && commandLine.charAt(i + 1) == '>'))) {
                word.append(c);
                wordStarted = true;
                continue;
            }
            // 7.3 段分隔符：换行、;、&、|、圆括号（&&、|| 按两个分隔符处理）
            if (c == '\n' || c == ';' || c == '&' || c == '|' || c == '(' || c == ')') {
                wordStarted = endWord(words, word, wordStarted);
                if (!words.isEmpty()) {
                    segments.add(words);
                    words = new ArrayList<>();
                }
                // 本行结束：跳过 here-document 的正文；会展开的正文含命令替换时拒绝
                if (c == '\n' && !heredocDelimiters.isEmpty()) {
                    int bodyEnd = skipHeredocs(commandLine, i + 1, heredocDelimiters);
                    if (bodyEnd < 0) {
                        return null;
                    }
                    i = bodyEnd - 1;
                    heredocDelimiters.clear();
                }
                continue;
            }
            // 8. 空白：结束当前单词
            if (Character.isWhitespace(c)) {
                wordStarted = endWord(words, word, wordStarted);
                continue;
            }
            word.append(c);
            wordStarted = true;
        }
        endWord(words, word, wordStarted);
        if (!words.isEmpty()) {
            segments.add(words);
        }
        return segments;
    }

    /**
     * 结束当前单词：已开始时加入单词列表
     *
     * @return 新的「单词是否已开始」，始终为 false
     */
    private static boolean endWord(List<String> words, StringBuilder word, boolean wordStarted) {
        if (wordStarted) {
            words.add(word.toString());
        }
        word.setLength(0);
        return false;
    }

    /**
     * 跳过 here-document 的正文：按结束标记的顺序，逐个跳到只含该标记的那一行之后
     *
     * 结束标记不带引号、反斜杠时，Bash 会展开正文，其中的命令替换照样执行，所以要检查
     *
     * @param commandLine 命令行
     * @param index       正文开始的位置
     * @param delimiters  结束标记的原始写法，按出现顺序
     * @return 正文之后的位置；没有找到结束标记时为命令行末尾；会展开的正文含命令替换时为 -1
     */
    private static int skipHeredocs(String commandLine, int index, List<String> delimiters) {
        for (String rawDelimiter : delimiters) {
            String delimiter = StrUtil.removeAll(rawDelimiter, '\'', '"', '\\');
            boolean expand = delimiter.equals(rawDelimiter);
            while (index < commandLine.length()) {
                int lineEnd = commandLine.indexOf('\n', index);
                String line = lineEnd < 0 ? commandLine.substring(index) : commandLine.substring(index, lineEnd);
                index = lineEnd < 0 ? commandLine.length() : lineEnd + 1;
                if (line.trim().equals(delimiter)) {
                    break;
                }
                if (expand && hasCommandSubstitution(line)) {
                    return -1;
                }
            }
        }
        return index;
    }

    /**
     * 判断会展开的 here-document 正文的一行是否含命令替换（$(...)、反引号）；反斜杠转义的不算
     */
    private static boolean hasCommandSubstitution(String line) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                // 行尾反斜杠续行：$ 会和下一行的 ( 拼成命令替换
                if (i == line.length() - 1 && i > 0 && line.charAt(i - 1) == '$') {
                    return true;
                }
                i++;
                continue;
            }
            if (c == '`' || (c == '$' && i + 1 < line.length() && line.charAt(i + 1) == '(')) {
                return true;
            }
        }
        return false;
    }

}
