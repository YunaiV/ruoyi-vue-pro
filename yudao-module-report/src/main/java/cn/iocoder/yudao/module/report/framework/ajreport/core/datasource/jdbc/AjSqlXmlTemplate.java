package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_XML_INVALID;

/**
 * AJ 数据集 SQL 的 MyBatis 动态标签（AF.35，兼容 AJ-Report Pro 的 SQL 模板）：展开 if、where、trim、choose/when/otherwise、
 * foreach、bind 标签和 #{参数}，得到只含 ${占位符} 的 SQL，再交给 {@link AjSqlTemplate} 按原规则绑定成 PreparedStatement 的 ? 参数。
 * 参数值、循环项只决定保留哪段 SQL、重复几次，本身只是绑定值，不会拼进语句
 *
 * Pro 的做法：AbstractProcess#parseToBoundSql 把整段 SQL 包进 &lt;script&gt;，交给 MyBatis 的 XMLLanguageDriver 解析，
 * 表达式是 OGNL（可以调用任意静态方法、new 任意类，等同脚本），${} 是文本替换。这里不用 XMLLanguageDriver、XML 解析器和 OGNL：
 * 1. 标签由本类按字符扫描识别，不解析 DTD、外部实体、处理指令（遇到 &lt;!DOCTYPE、&lt;!ENTITY、&lt;? 报错），不读文件、不访问网络；
 *    实体只认 XML 预定义的 &amp;lt; &amp;gt; &amp;amp; &amp;quot; &amp;apos; 和 &amp;#数字;，其余原样
 * 2. test、collection、bind 的 value 是受限表达式，见 {@link ExpressionParser}：只有字面量、参数名、属性路径（Map 取键、列表下标）、
 *    比较、and/or/not、+ -，以及 size()、length()、isEmpty()、trim() 四个无参方法；没有 @类@方法、new、赋值、其它方法调用
 * 3. #{参数} 按服务端参数的规则原样绑定（同 MyBatis 的 #{}：字符串 001 不转数字、逗号文本不拆分）；
 *    ${参数} 仍是芋道的绑定规则（不是 MyBatis 的文本替换），参数类型为 sql 的 SQL 片段照旧只来自校验脚本，见 {@link AjSqlTemplate} 的 3。
 *    foreach、bind 里的变量各自换成内部占位符（# 开头），值单独存放（{@link Result#getInternalValues()}），同样按值绑定。
 *    内部占位符与调用方参数隔离：调用方有同名参数时两边各自保留；内部占位符不会被当作 SQL 片段；
 *    模板自己写的 ${# 开头的名称} 报错（# 开头的名称留给内部占位符）
 *
 * 开启分两种：
 * 1. 显式：模板以 &lt;script&gt; 开头，整段按 XML 标签展开（同 MyBatis：标签、#{} 不区分是否在 SQL 的引号、注释里），再按 SQL 规则绑定
 * 2. 隐式：没有 &lt;script&gt; 时，只认 SQL 的字符串、带引号的标识符（含 SQL Server 的方括号）、注释、
 *    PostgreSQL 系的美元引用（$$…$$、$tag$…$tag$）之外的上述标签、#{参数名}；
 *    字符串、标识符、注释、美元引用按 {@link AjSqlTemplate#skipQuotedOrComment} 的边界原样保留：里面的标签、#{…}、实体都是文字，
 *    字符串里的 ${foreach、bind 的变量} 仍换成内部占位符（同 AjSqlTemplate 引号里的绑定），美元引用里的整段原样。
 *    例如返回 '&lt;set&gt;' 文本、把 '#{status}' 作为报表内容的普通 SQL 不会被当作模板。MySQL 系引号外的 #{ 是参数，不是 # 注释。
 *    标签只认完整的标签形态：&lt;标签名&gt;、&lt;标签名/&gt;、&lt;标签名 属性="值" …&gt;、&lt;/标签名&gt;；
 *    amount&lt;choose AND … 这类列名紧跟小于号的比较不是标签，原样作为 SQL
 * 都没有时 SQL 原样交给 {@link AjSqlTemplate}，现有写法不受影响。
 * 展开的止损（每次展开共计，超过时按模板错误返回）：标签嵌套 {@value #MAX_DEPTH} 层、表达式嵌套 {@value #MAX_EXPRESSION_DEPTH} 层、
 * foreach 循环 {@value #MAX_ITERATIONS} 次、展开后的 SQL（及 bind 拼接的字符串）{@value #MAX_SQL_LENGTH} 个字符。
 * 表达式嵌套只计括号、not、负号、下标；平铺的 and/or、+ -、方法链按项循环求值，不加深语法树，不计层数。
 * 与 MyBatis 的语义对齐：
 * - if test 成立时保留；choose 只保留第一个成立的 when，都不成立时 otherwise
 * - trim：内容去首尾空白后为空则整段不出现；否则去掉 prefixOverrides、suffixOverrides（以 | 分隔，忽略大小写）中匹配的开头、结尾，
 *   再加 prefix、suffix；where 等于 prefix="WHERE" prefixOverrides="AND |OR |AND\n|OR\n|AND\r|OR\r|AND\t|OR\t" 的 trim
 * - foreach：集合为空时 open、close 都不出现；separator 只写在两次非空白的循环体之间；item、index 只在循环体内可见；Map 的 index 是键
 * - 标签前后的文本之间补一个空格（同 MyBatis DynamicContext），trim、where 的内容里不补
 * - test 的真假同 MyBatis ExpressionEvaluator：布尔取值，数字非 0 为真，其余非 null 为真
 * 与 MyBatis 的差异（更严格或更宽松，都写在这里）：
 * - 数字与字符串比较时，字符串须是数字才按数值比较，'' == 0 不成立（OGNL 会把 '' 当作 0）；单引号的单个字符也是字符串
 * - 属性路径的中间为 null 时结果为 null（OGNL 报错）；对 null 调用 size() 等方法同 OGNL 报错，请写 ids != null and ids.size() &gt; 0
 * - foreach 的集合为逗号分隔的字符串时按逗号拆分（同 {@link AjSqlTemplate} 的 in 列表、--#for），两侧带单引号的元素按字符串绑定；
 *   空白字符串为空集合；null 同 MyBatis 报错，可加 nullable="true" 当作空集合；单个数字等其它值算一项
 * - 字符串的 size() 按逗号拆分后的项数（与 foreach 一致），length() 是字符数
 * - 不支持 include、sql、set、selectKey 标签（数据集只做查询，也没有 Mapper 上下文），出现时报错
 * - 不认识的 &lt; 原样保留（如 a &lt; 1、&lt;&gt;），不要求转义；需要写标签名本身时用 &amp;lt;
 *
 * @author 芋道源码
 */
public final class AjSqlXmlTemplate {

    /**
     * 识别的标签名：支持的，以及 MyBatis 有、这里不支持的（展开时报错）
     */
    private static final String TAG_NAMES = "script|if|where|trim|choose|when|otherwise|foreach|bind|include|sql|set|selectKey";
    /**
     * 完整的标签形态：结束标签 &lt;/标签名&gt;；开始标签 &lt;标签名 属性="值" …&gt; 或自闭合，属性值写在单引号或双引号里。
     * 隐式开启时只认这种形态（见类注释），amount&lt;choose AND … 不是标签
     */
    private static final String TAG_SHAPE_REGEX = "<(?:/(?:" + TAG_NAMES + ")\\s*+>|(?:" + TAG_NAMES + ")"
            + "(?:\\s++[A-Za-z_][A-Za-z0-9_.:-]*+\\s*+=\\s*+(?:\"[^\"]*+\"|'[^']*+'))*+\\s*+/?>)";
    /**
     * {@link #TAG_SHAPE_REGEX} 编译后的 Pattern：解析时在当前位置判断 &lt; 是否完整的标签形态
     */
    private static final Pattern TAG_SHAPE = Pattern.compile(TAG_SHAPE_REGEX);
    /**
     * 是否按本类展开：SQL 的字符串、标识符、注释、美元引用之外含 MyBatis 的完整标签（开始或结束，含 script 与不支持的，展开时报错）、#{，
     * 或 &lt;!DOCTYPE、&lt;!ENTITY、&lt;?xml（展开时报错，不交给数据库）；在当前位置匹配，见 {@link #isXmlTemplate(String, String)}
     */
    private static final Pattern XML_DETECT = Pattern.compile(TAG_SHAPE_REGEX
            + "|#\\{|<!(?i:DOCTYPE|ENTITY)|<\\?(?i:xml)");

    /**
     * 标签名：script
     */
    private static final String TAG_SCRIPT = "script";
    /**
     * 标签名：if
     */
    private static final String TAG_IF = "if";
    /**
     * 标签名：where
     */
    private static final String TAG_WHERE = "where";
    /**
     * 标签名：trim
     */
    private static final String TAG_TRIM = "trim";
    /**
     * 标签名：choose
     */
    private static final String TAG_CHOOSE = "choose";
    /**
     * 标签名：when
     */
    private static final String TAG_WHEN = "when";
    /**
     * 标签名：otherwise
     */
    private static final String TAG_OTHERWISE = "otherwise";
    /**
     * 标签名：foreach
     */
    private static final String TAG_FOREACH = "foreach";
    /**
     * 标签名：bind
     */
    private static final String TAG_BIND = "bind";
    /**
     * 支持的标签
     */
    private static final Set<String> TAGS = new HashSet<>(Arrays.asList(TAG_SCRIPT, TAG_IF, TAG_WHERE, TAG_TRIM,
            TAG_CHOOSE, TAG_WHEN, TAG_OTHERWISE, TAG_FOREACH, TAG_BIND));
    /**
     * MyBatis 有、这里不支持的标签：出现时报错，不当作普通文本交给数据库
     */
    private static final Set<String> UNSUPPORTED_TAGS = new HashSet<>(Arrays.asList("include", "sql", "set", "selectKey"));

    /**
     * where 标签去掉的开头，同 MyBatis WhereSqlNode
     */
    private static final List<String> WHERE_PREFIX_OVERRIDES = Collections.unmodifiableList(Arrays.asList(
            "AND ", "OR ", "AND\n", "OR\n", "AND\r", "OR\r", "AND\t", "OR\t"));

    /**
     * 标签名
     */
    private static final Pattern TAG_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");
    /**
     * 变量名：foreach 的 item、index，bind 的 name
     */
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    /**
     * 占位符里的属性路径：参数名或 参数名.属性
     */
    private static final Pattern PROPERTY = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)*");
    /**
     * 按数值比较的字符串：十进制整数或小数，同 {@link AjSqlTemplate}
     */
    private static final Pattern NUMBER = Pattern.compile("[+-]?[0-9]+(?:\\.[0-9]+)?");
    /**
     * 显式开启：模板以 &lt;script&gt; 开头
     */
    private static final Pattern SCRIPT_HEADER = Pattern.compile("^\\s*<script\\s*>");
    /**
     * 内部占位符的前缀：内部占位符的值单独存放（见 {@link Result#getInternalValues()}），不与调用方参数共用名称空间；
     * 模板自己写的 ${# 开头的名称} 报错，展开后 SQL 里 # 开头的占位符只来自本类
     */
    private static final String SYNTHETIC_PREFIX = "#";

    /**
     * 标签嵌套的最大层数
     */
    static final int MAX_DEPTH = 32;
    /**
     * 表达式（括号、not、负号、下标）嵌套的最大层数
     */
    static final int MAX_EXPRESSION_DEPTH = 24;
    /**
     * 每次展开 foreach 循环体的最大总次数（含嵌套的内外层）：常用的 in 列表、两层 100 × 100 的循环都在范围内
     */
    static final int MAX_ITERATIONS = 10000;
    /**
     * 展开后 SQL 的最大字符数，bind 拼接的字符串同样受限
     */
    static final int MAX_SQL_LENGTH = 1000000;

    /**
     * 文本段：标签之间的文本，#{}、${变量} 都展开
     */
    private static final int SEGMENT_XML = 0;
    /**
     * 文本段：隐式开启时 SQL 的字符串，只展开 ${foreach、bind 的变量}，#{…} 是文字
     */
    private static final int SEGMENT_STRING = 1;
    /**
     * 文本段：隐式开启时 SQL 的注释、带引号的标识符，原样
     */
    private static final int SEGMENT_RAW = 2;

    /**
     * 展开结果
     */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Result {

        /**
         * 展开后的 SQL：只含 ${占位符}
         */
        private final String sql;
        /**
         * 内部占位符（# 开头）的值：不含调用方的参数值，调用方参数与它同名时各自保留
         */
        private final Map<String, Object> internalValues;
        /**
         * 按服务端参数原样绑定的内部占位符：#{} 的、来自服务端参数的循环项
         */
        private final Set<String> internalServerNames;

    }

    /**
     * 是否需要先按本类展开，方言不确定时：字符串、标识符、注释按通用规则识别（单引号字符串，双引号、反引号标识符，-- 与块注释）
     *
     * @see #isXmlTemplate(String, String)
     */
    public static boolean isXmlTemplate(String template) {
        return isXmlTemplate(template, null);
    }

    /**
     * 是否需要先按本类展开：以 &lt;script&gt; 开头；或在 SQL 的字符串、带引号的标识符、注释、美元引用之外含 MyBatis 动态标签、#{参数}，见类注释
     *
     * @param jdbcUrl JDBC URL，决定字符串、注释的方言（MySQL 系的双引号字符串与 # 注释、SQL Server 的方括号标识符、
     *                PostgreSQL 系的美元引用）；可为 null
     */
    public static boolean isXmlTemplate(String template, String jdbcUrl) {
        // 1. 空模板不需要展开
        if (template == null) {
            return false;
        }
        // 2. 显式开启：以 <script> 开头
        if (SCRIPT_HEADER.matcher(template).lookingAt()) {
            return true;
        }
        // 3. 隐式开启：逐字符扫描，跳过 SQL 的字符串、标识符、注释、美元引用，只在其之外找标签、#{ 等
        boolean mysql = AjSqlTemplate.isMysql(jdbcUrl);
        boolean sqlServer = AjSqlTemplate.isSqlServer(jdbcUrl);
        boolean postgresql = AjSqlTemplate.isPostgresql(jdbcUrl);
        Matcher matcher = XML_DETECT.matcher(template);
        int i = 0;
        while (i < template.length()) {
            // 3.1 SQL 字面量整段跳过，里面的标签、#{ 都是文字
            int end = sqlLiteralEnd(template, i, mysql, sqlServer, postgresql);
            if (end > i) {
                i = end;
                continue;
            }
            // 3.2 字面量之外，当前位置匹配到标签形态、#{、DOCTYPE 等即需要展开
            char c = template.charAt(i);
            if ((c == '<' || c == '#') && matcher.region(i, template.length()).lookingAt()) {
                return true;
            }
            i++;
        }
        return false;
    }

    /**
     * SQL 的字符串、带引号的标识符、注释、美元引用的结束位置，同 {@link AjSqlTemplate#skipQuotedOrComment}；
     * 另外 MySQL 系的 #{ 是参数，不是 # 注释
     *
     * @return 结束后的位置；start 处不是时返回 -1
     */
    private static int sqlLiteralEnd(String text, int start, boolean mysql, boolean sqlServer, boolean postgresql) {
        if (text.startsWith("#{", start)) {
            return -1;
        }
        return AjSqlTemplate.skipQuotedOrComment(text, start, mysql, sqlServer, postgresql);
    }

    /**
     * 展开 MyBatis 动态标签
     *
     * @param template    SQL 模板
     * @param jdbcUrl     JDBC URL，隐式开启时识别 SQL 字符串、注释的方言；可为 null
     * @param values      参数值，可为 null；只读，内部占位符的值不写入
     * @param serverNames 服务端参数（登录用户变量）的参数名，可为 null
     * @return 展开结果
     */
    public static Result expand(String template, String jdbcUrl, Map<String, Object> values, Set<String> serverNames) {
        // 1. 解析标签
        MixedNode root = new Parser(StrUtil.nullToEmpty(template), jdbcUrl).parseDocument();
        // 2. 按参数值展开：内部占位符的值单独存放，不与调用方参数合并
        Evaluation evaluation = new Evaluation(values == null ? Collections.emptyMap() : values,
                serverNames == null ? Collections.emptySet() : serverNames);
        RootContext context = new RootContext();
        root.apply(evaluation, context);
        return new Result(context.getSql(), evaluation.extraValues, evaluation.extraServerNames);
    }

    // ========== 解析标签 ==========

    /**
     * 按字符扫描识别标签：只认 {@link #TAGS}，不认识的 &lt; 原样作为文本
     */
    private static final class Parser {

        /**
         * 模板全文
         */
        private final String text;
        /**
         * 方言：决定隐式开启时 SQL 字符串、注释、美元引用的边界
         */
        private final boolean mysql;
        /**
         * 方言是否 SQL Server
         */
        private final boolean sqlServer;
        /**
         * 方言是否 PostgreSQL 系
         */
        private final boolean postgresql;
        /**
         * 是否隐式开启（没有 &lt;script&gt;）：SQL 的字符串、标识符、注释原样作为文本段，见类注释
         */
        private boolean implicit;
        /**
         * 当前扫描位置
         */
        private int pos;
        /**
         * 当前标签嵌套的层数
         */
        private int depth;
        /**
         * 正在收集的文本：已完成的文本段，以及 buffer 里标签之间的文本
         */
        private final List<String> segments = new ArrayList<>();
        /**
         * segments 各段的种类：{@link #SEGMENT_XML}、{@link #SEGMENT_STRING}、{@link #SEGMENT_RAW}
         */
        private final List<Integer> segmentKinds = new ArrayList<>();
        /**
         * 标签之间尚未结束的普通文本（已解码实体）
         */
        private final StringBuilder buffer = new StringBuilder();

        private Parser(String text, String jdbcUrl) {
            this.text = text;
            this.mysql = AjSqlTemplate.isMysql(jdbcUrl);
            this.sqlServer = AjSqlTemplate.isSqlServer(jdbcUrl);
            this.postgresql = AjSqlTemplate.isPostgresql(jdbcUrl);
        }

        /**
         * 整段模板：以 &lt;script&gt; 开头时取它的内容，之后只能有空白；否则隐式开启
         */
        private MixedNode parseDocument() {
            Matcher script = SCRIPT_HEADER.matcher(text);
            if (!script.lookingAt()) {
                implicit = true;
                return parseChildren(null);
            }
            pos = script.end();
            MixedNode body = parseChildren(TAG_SCRIPT);
            if (StrUtil.isNotBlank(text.substring(pos))) {
                throw invalid("</script> 之后不能再有内容");
            }
            return body;
        }

        /**
         * 解析子节点，直到对应的结束标签（含）或末尾
         *
         * @param closing 结束标签名；null 表示解析到末尾
         */
        private MixedNode parseChildren(String closing) {
            List<Node> children = new ArrayList<>();
            while (pos < text.length()) {
                char c = text.charAt(pos);
                // 0. 隐式开启时 SQL 的字符串、带引号的标识符、注释、美元引用：原样作为文本段，里面的标签、#{}、实体都是文字
                if (implicit) {
                    int end = sqlLiteralEnd(text, pos, mysql, sqlServer, postgresql);
                    if (end > pos) {
                        boolean string = c == '\'' || (c == '"' && mysql);
                        addSegment(text.substring(pos, end), string ? SEGMENT_STRING : SEGMENT_RAW);
                        pos = end;
                        continue;
                    }
                }
                if (c == '&') {
                    pos = decodeEntity(text, pos, buffer);
                    continue;
                }
                if (c != '<') {
                    buffer.append(c);
                    pos++;
                    continue;
                }
                // 1. CDATA：原样作为文本，不解码实体
                if (text.startsWith("<![CDATA[", pos)) {
                    int end = text.indexOf("]]>", pos + 9);
                    if (end < 0) {
                        throw invalid("<![CDATA[ 没有闭合");
                    }
                    buffer.append(text, pos + 9, end);
                    pos = end + 3;
                    continue;
                }
                // 2. XML 注释：去掉，同 MyBatis
                if (text.startsWith("<!--", pos)) {
                    int end = text.indexOf("-->", pos + 4);
                    if (end < 0) {
                        throw invalid("<!-- 没有闭合");
                    }
                    pos = end + 3;
                    continue;
                }
                // 3. DTD、实体声明、处理指令：不解析
                if (text.startsWith("<!", pos) || text.startsWith("<?", pos)) {
                    throw invalid("不支持 <!DOCTYPE、<!ENTITY 等声明和 <? 处理指令");
                }
                // 4. 结束标签
                if (text.startsWith("</", pos)) {
                    String name = readTagName(pos + 2);
                    if (name != null && (TAGS.contains(name) || UNSUPPORTED_TAGS.contains(name)) && isTagShape()) {
                        int end = skipWhitespace(pos + 2 + name.length());
                        if (end >= text.length() || text.charAt(end) != '>') {
                            throw invalid("</" + name + " 缺少 >");
                        }
                        if (!name.equals(closing)) {
                            throw invalid("</" + name + "> 前面没有对应的 <" + name + ">"
                                    + (closing == null ? "" : "，应先结束 <" + closing + ">"));
                        }
                        flushText(children);
                        pos = end + 1;
                        return new MixedNode(children);
                    }
                    buffer.append(c);
                    pos++;
                    continue;
                }
                // 5. 开始标签：只认支持的标签，其余 < 原样；隐式开启时只认完整的标签形态
                String name = readTagName(pos + 1);
                if (name == null || !isTagBoundary(pos + 1 + name.length())
                        || ((TAGS.contains(name) || UNSUPPORTED_TAGS.contains(name)) && !isTagShape())) {
                    buffer.append(c);
                    pos++;
                    continue;
                }
                if (UNSUPPORTED_TAGS.contains(name)) {
                    throw invalid("不支持 <" + name + "> 标签");
                }
                if (!TAGS.contains(name)) {
                    buffer.append(c);
                    pos++;
                    continue;
                }
                flushText(children);
                Node element = parseElement(name);
                if ((element instanceof WhenNode || element instanceof OtherwiseNode) && !TAG_CHOOSE.equals(closing)) {
                    throw invalid("<" + name + "> 只能写在 <choose> 里");
                }
                children.add(element);
            }
            if (closing != null) {
                throw invalid("<" + closing + "> 没有对应的 </" + closing + ">");
            }
            flushText(children);
            return new MixedNode(children);
        }

        /**
         * 解析一个元素：pos 在 &lt; 上
         */
        private Node parseElement(String name) {
            // 1. 属性
            pos += 1 + name.length();
            Map<String, String> attributes = new HashMap<>();
            boolean selfClosing = readAttributes(name, attributes);
            // 2. 内容：嵌套层数有上限
            if (++depth > MAX_DEPTH) {
                throw invalid("标签嵌套超过 " + MAX_DEPTH + " 层");
            }
            MixedNode body = selfClosing ? new MixedNode(Collections.emptyList()) : parseChildren(name);
            depth--;
            switch (name) {
                case TAG_IF:
                    return new IfNode(TAG_IF, compile(required(name, attributes, "test"), name), body);
                case TAG_WHEN:
                    return new WhenNode(new IfNode(TAG_WHEN, compile(required(name, attributes, "test"), name), body));
                case TAG_OTHERWISE:
                    return new OtherwiseNode(body);
                case TAG_WHERE:
                    return new TrimNode("WHERE", null, WHERE_PREFIX_OVERRIDES, null, body);
                case TAG_TRIM:
                    return new TrimNode(attributes.get("prefix"), attributes.get("suffix"),
                            parseOverrides(attributes.get("prefixOverrides")), parseOverrides(attributes.get("suffixOverrides")), body);
                case TAG_CHOOSE:
                    return buildChoose(body);
                case TAG_FOREACH:
                    return buildForeach(attributes, body);
                case TAG_BIND:
                    if (!body.children.isEmpty()) {
                        throw invalid("<bind> 不能有内容");
                    }
                    return new BindNode(identifier(required(name, attributes, "name"), "bind 的 name"),
                            compile(required(name, attributes, "value"), name));
                default: // script 只能在开头
                    throw invalid("<script> 只能写在 SQL 的开头");
            }
        }

        /**
         * 组装 choose：子节点只能是 when、otherwise（空白文本忽略），when 在 otherwise 之前，otherwise 至多一个
         *
         * @param body choose 标签的内容
         */
        private Node buildChoose(MixedNode body) {
            List<IfNode> whens = new ArrayList<>();
            MixedNode otherwise = null;
            for (Node child : body.children) {
                if (child instanceof TextNode && ((TextNode) child).isBlank()) {
                    continue;
                }
                if (child instanceof WhenNode) {
                    if (otherwise != null) {
                        throw invalid("<choose> 里 <when> 要写在 <otherwise> 之前");
                    }
                    whens.add(((WhenNode) child).node);
                } else if (child instanceof OtherwiseNode) {
                    if (otherwise != null) {
                        throw invalid("<choose> 里只能有一个 <otherwise>");
                    }
                    otherwise = ((OtherwiseNode) child).body;
                } else {
                    throw invalid("<choose> 里只能写 <when>、<otherwise>");
                }
            }
            return new ChooseNode(whens, otherwise);
        }

        /**
         * 组装 foreach：item、index 至少有一个，collection 必填，item、index 须是合法变量名，nullable 为 true 时 null 当作空集合
         *
         * @param attributes foreach 标签的属性
         * @param body       循环体
         */
        private Node buildForeach(Map<String, String> attributes, MixedNode body) {
            String item = attributes.get("item");
            String index = attributes.get("index");
            if (item == null && index == null) {
                throw invalid("<foreach> 需要 item 或 index");
            }
            return new ForeachNode(compile(required(TAG_FOREACH, attributes, "collection"), TAG_FOREACH),
                    required(TAG_FOREACH, attributes, "collection"),
                    item == null ? null : identifier(item, "foreach 的 item"),
                    index == null ? null : identifier(index, "foreach 的 index"),
                    attributes.get("open"), attributes.get("close"), attributes.get("separator"),
                    "true".equalsIgnoreCase(StrUtil.trim(attributes.get("nullable"))), body);
        }

        /**
         * 读取属性，到 &gt; 或 /&gt; 为止
         *
         * @return 是否自闭合
         */
        private boolean readAttributes(String tag, Map<String, String> attributes) {
            while (true) {
                // 1. 跳过空白；到末尾仍没有 > 报错
                pos = skipWhitespace(pos);
                if (pos >= text.length()) {
                    throw invalid("<" + tag + " 缺少 >");
                }
                // 2. 标签结束：/> 是自闭合，> 后面还有内容
                if (text.startsWith("/>", pos)) {
                    pos += 2;
                    return true;
                }
                if (text.charAt(pos) == '>') {
                    pos++;
                    return false;
                }
                // 3. 属性名，之后必须是 =
                Matcher matcher = Pattern.compile("[A-Za-z_][A-Za-z0-9_.:-]*").matcher(text);
                if (!matcher.find(pos) || matcher.start() != pos) {
                    throw invalid("<" + tag + "> 的属性不合法");
                }
                String name = matcher.group();
                pos = skipWhitespace(matcher.end());
                if (pos >= text.length() || text.charAt(pos) != '=') {
                    throw invalid("<" + tag + "> 的属性 " + name + " 缺少 =");
                }
                // 4. 属性值：必须写在单引号或双引号里
                pos = skipWhitespace(pos + 1);
                char quote = pos < text.length() ? text.charAt(pos) : 0;
                if (quote != '"' && quote != '\'') {
                    throw invalid("<" + tag + "> 的属性 " + name + " 的值要写在引号里");
                }
                int end = text.indexOf(quote, pos + 1);
                if (end < 0) {
                    throw invalid("<" + tag + "> 的属性 " + name + " 的引号没有闭合");
                }
                // 5. 解码实体，检查保留写法与重复属性，再保存
                StringBuilder value = new StringBuilder();
                String raw = text.substring(pos + 1, end);
                for (int i = 0; i < raw.length(); ) {
                    if (raw.charAt(i) == '&') {
                        i = decodeEntity(raw, i, value);
                    } else {
                        value.append(raw.charAt(i++));
                    }
                }
                checkReservedPlaceholder(value.toString());
                if (attributes.put(name, value.toString()) != null) {
                    throw invalid("<" + tag + "> 的属性 " + name + " 重复");
                }
                pos = end + 1;
            }
        }

        private String readTagName(int start) {
            Matcher matcher = TAG_NAME.matcher(text);
            return matcher.find(start) && matcher.start() == start ? matcher.group() : null;
        }

        /**
         * pos 处的 &lt; 是否标签：显式开启时同 MyBatis 都按标签解析（不完整的报错）；隐式开启时只认完整的标签形态，
         * 其余（如 amount&lt;choose AND …）是 SQL 的小于号，见 {@link #TAG_SHAPE}
         */
        private boolean isTagShape() {
            return !implicit || TAG_SHAPE.matcher(text).region(pos, text.length()).lookingAt();
        }

        /**
         * 标签名之后是否是边界：空白、&gt;、/，用来排除 &lt;choosex 这类名称只是前缀相同的情况
         *
         * @param index 标签名之后的位置
         */
        private boolean isTagBoundary(int index) {
            if (index >= text.length()) {
                return false;
            }
            char c = text.charAt(index);
            return Character.isWhitespace(c) || c == '>' || c == '/';
        }

        /**
         * 跳过空白
         *
         * @return 第一个非空白字符的位置；全是空白时为文本末尾
         */
        private int skipWhitespace(int index) {
            while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
                index++;
            }
            return index;
        }

        /**
         * 结束 buffer 里标签之间的文本，追加一个文本段
         */
        private void addSegment(String segment, int kind) {
            // 1. 先把 buffer 里标签之间的普通文本结束成一段
            if (buffer.length() > 0) {
                segments.add(buffer.toString());
                segmentKinds.add(SEGMENT_XML);
                buffer.setLength(0);
            }
            // 2. 再追加这一段
            segments.add(segment);
            segmentKinds.add(kind);
        }

        /**
         * 收集的文本作为一个文本节点：同一段连续文本的各段之间直接相接，不补空格（如 N'…' 的前缀与字符串）
         */
        private void flushText(List<Node> children) {
            // 1. 先把 buffer 里的普通文本结束成一段
            if (buffer.length() > 0) {
                segments.add(buffer.toString());
                segmentKinds.add(SEGMENT_XML);
                buffer.setLength(0);
            }
            // 2. 各段合成一个文本节点，并清空，供下一段文本使用
            if (!segments.isEmpty()) {
                children.add(new TextNode(new ArrayList<>(segments), new ArrayList<>(segmentKinds)));
                segments.clear();
                segmentKinds.clear();
            }
        }

    }

    /**
     * 解码实体：XML 预定义的 5 个和 &amp;#数字;、&amp;#x十六进制;，其余 &amp; 原样
     *
     * @return 实体之后的位置
     */
    private static int decodeEntity(String text, int start, StringBuilder out) {
        // 1. 找实体的结束 ;，实体名过长的不是实体
        int end = text.indexOf(';', start + 1);
        if (end > start + 1 && end - start <= 10) {
            String name = text.substring(start + 1, end);
            String decoded = null;
            // 2. 预定义实体，或数字字符引用（十进制、十六进制）
            switch (name) {
                case "lt": decoded = "<"; break;
                case "gt": decoded = ">"; break;
                case "amp": decoded = "&"; break;
                case "quot": decoded = "\""; break;
                case "apos": decoded = "'"; break;
                default:
                    if (name.matches("#[0-9]{1,7}")) {
                        decoded = codePoint(Integer.parseInt(name.substring(1)));
                    } else if (name.matches("#[xX][0-9A-Fa-f]{1,6}")) {
                        decoded = codePoint(Integer.parseInt(name.substring(2), 16));
                    }
            }
            // 3. 识别出的实体写入解码后的字符
            if (decoded != null) {
                out.append(decoded);
                return end + 1;
            }
        }
        // 4. 不是实体：& 原样保留，从下一个字符继续
        out.append('&');
        return start + 1;
    }

    /**
     * 字符引用的码点转字符串：0 和非法码点报错
     */
    private static String codePoint(int codePoint) {
        if (codePoint == 0 || !Character.isValidCodePoint(codePoint)) {
            throw invalid("字符引用 &#" + codePoint + "; 不合法");
        }
        return new String(Character.toChars(codePoint));
    }

    /**
     * 取必填属性：缺失或空白时报错
     *
     * @param tag  标签名，用于报错信息
     * @param name 属性名
     */
    private static String required(String tag, Map<String, String> attributes, String name) {
        String value = attributes.get(name);
        if (StrUtil.isBlank(value)) {
            throw invalid("<" + tag + "> 缺少 " + name + " 属性");
        }
        return value;
    }

    /**
     * 校验变量名（foreach 的 item、index，bind 的 name）：去空白后须匹配 {@link #IDENTIFIER}
     *
     * @param what 属性说明，用于报错信息
     * @return 去空白后的变量名
     */
    private static String identifier(String value, String what) {
        String name = StrUtil.trim(value);
        if (name == null || !IDENTIFIER.matcher(name).matches()) {
            throw invalid(what + " 只能是字母、数字、下划线组成的名称：" + value);
        }
        return name;
    }

    /**
     * 模板自己写的 ${# 开头的名称}：# 开头的名称留给内部占位符，报错，不与内部占位符混淆
     */
    private static void checkReservedPlaceholder(String text) {
        if (text.contains("${" + SYNTHETIC_PREFIX)) {
            throw invalid("${" + SYNTHETIC_PREFIX + "…} 是内部保留的写法，参数名不能以 " + SYNTHETIC_PREFIX + " 开头");
        }
    }

    /**
     * trim 的 prefixOverrides、suffixOverrides：以 | 分隔，转大写比较，不去空白，同 MyBatis TrimSqlNode#parseOverrides
     */
    private static List<String> parseOverrides(String overrides) {
        if (overrides == null) {
            return null;
        }
        List<String> list = new ArrayList<>();
        for (String item : overrides.split("\\|")) {
            if (!item.isEmpty()) {
                list.add(item.toUpperCase(Locale.ENGLISH));
            }
        }
        return list;
    }

    /**
     * 编译受限表达式，见 {@link ExpressionParser}
     *
     * @param expression 表达式文本
     * @param tag        所在标签名，用于报错信息
     */
    private static Expr compile(String expression, String tag) {
        return new ExpressionParser(expression, tag).parse();
    }

    /**
     * 模板不合法的异常：错误码 {@code AJ_DATA_SET_SQL_XML_INVALID}
     */
    private static RuntimeException invalid(String message) {
        return exception(AJ_DATA_SET_SQL_XML_INVALID, message);
    }

    // ========== 展开 ==========

    /**
     * 展开时的状态：参数值、foreach 与 bind 的变量、内部占位符
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Evaluation {

        /**
         * 调用方的参数值：只读
         */
        private final Map<String, Object> values;
        /**
         * 服务端参数（登录用户变量）的参数名
         */
        private final Set<String> serverNames;
        /**
         * foreach 的 item、index 和 bind 的变量：优先于同名参数
         */
        private final Map<String, Object> bindings = new HashMap<>();
        /**
         * 来自服务端参数的 foreach item：按服务端参数绑定
         */
        private final Set<String> serverBindings = new HashSet<>();
        /**
         * 内部占位符的值
         */
        private final Map<String, Object> extraValues = new HashMap<>();
        /**
         * 按服务端参数原样绑定的内部占位符
         */
        private final Set<String> extraServerNames = new HashSet<>();
        /**
         * 内部占位符的序号：# 加序号即占位符名
         */
        private int counter;
        /**
         * 已展开的 foreach 循环体次数、SQL 字符数：本次展开共计，见 {@link #MAX_ITERATIONS}、{@link #MAX_SQL_LENGTH}
         */
        private int iterations;
        /**
         * 已展开的 SQL 字符数，见 {@link #MAX_SQL_LENGTH}
         */
        private long sqlLength;

        /**
         * 变量的值：foreach、bind 的变量优先于同名参数
         */
        private Object lookup(String name) {
            return bindings.containsKey(name) ? bindings.get(name) : values.get(name);
        }

        /**
         * 变量是否按服务端参数绑定：foreach、bind 的变量看 serverBindings，其余看 serverNames
         */
        private boolean isServer(String name) {
            return bindings.containsKey(name) ? serverBindings.contains(name) : serverNames.contains(name);
        }

        /**
         * 属性路径的值：参数名.属性.属性，中间为 null 时为 null；只能从 Map 取属性
         */
        private Object resolve(String path) {
            String[] parts = path.split("\\.");
            Object value = lookup(parts[0]);
            for (int i = 1; i < parts.length && value != null; i++) {
                value = property(unwrap(value), parts[i], parts[i - 1]);
            }
            return value;
        }

        /**
         * 新的内部占位符
         *
         * @param server 是否按服务端参数原样绑定
         * @return 占位符名
         */
        private String newPlaceholder(Object value, boolean server) {
            String name = SYNTHETIC_PREFIX + (++counter);
            boolean quoted = value instanceof QuotedItem;
            extraValues.put(name, unwrap(value));
            if (server || quoted) {
                extraServerNames.add(name);
            }
            return name;
        }

        /**
         * 计入展开后 SQL 的字符数：超过 {@link #MAX_SQL_LENGTH} 时报错
         *
         * @return 原样返回 sql
         */
        private String count(String sql) {
            sqlLength += sql == null ? 0 : sql.length();
            if (sqlLength > MAX_SQL_LENGTH) {
                throw invalid("展开后的 SQL 超过 " + MAX_SQL_LENGTH + " 个字符，请缩小列表或减少循环");
            }
            return sql;
        }

        /**
         * 计入 foreach 循环体的次数：超过 {@link #MAX_ITERATIONS} 时报错
         *
         * @param times 本次将要展开的次数
         */
        private void iterate(int times) {
            iterations += times;
            if (iterations > MAX_ITERATIONS) {
                throw invalid("<foreach> 共展开超过 " + MAX_ITERATIONS + " 次，请缩小列表或减少嵌套循环");
            }
        }

        /**
         * 文本里的占位符：#{属性路径[,选项]} 换成按服务端参数原样绑定的内部占位符；
         * ${名称} 引用 foreach、bind 的变量或属性路径时换成内部占位符，其余（普通参数、SQL 片段参数）原样交给 {@link AjSqlTemplate}。
         * ${# 开头的名称} 是内部保留的写法，报错
         *
         * @param hashParams 是否展开 #{}：隐式开启时 SQL 字符串里的 #{…} 是文字，为 false
         */
        private String render(String text, boolean hashParams) {
            // 1. 没有 { 就没有占位符；有则先检查 ${# 开头的保留写法
            if (text.indexOf('{') < 0) {
                return text;
            }
            checkReservedPlaceholder(text);
            StringBuilder out = new StringBuilder(text.length());
            int i = 0;
            while (i < text.length()) {
                // 2. #{属性路径[,选项]}：取值后换成按服务端参数绑定的内部占位符
                if (hashParams && text.startsWith("#{", i)) {
                    int end = text.indexOf('}', i + 2);
                    if (end < 0) {
                        throw invalid("#{ 没有闭合");
                    }
                    String content = text.substring(i + 2, end);
                    int comma = content.indexOf(',');
                    String property = (comma < 0 ? content : content.substring(0, comma)).trim();
                    if (!PROPERTY.matcher(property).matches()) {
                        throw invalid("#{" + content + "} 只能写参数名或 参数名.属性");
                    }
                    out.append("${").append(newPlaceholder(resolve(property), true)).append('}');
                    i = end + 1;
                    continue;
                }
                // 3. ${名称}：foreach、bind 的变量或属性路径换成内部占位符，其余原样交给 AjSqlTemplate
                if (text.startsWith("${", i)) {
                    int end = text.indexOf('}', i + 2);
                    if (end < 0) { // 交给 AjSqlTemplate 报占位符不完整
                        out.append(text, i, text.length());
                        break;
                    }
                    String name = text.substring(i + 2, end);
                    String root = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
                    if (PROPERTY.matcher(name).matches() && (bindings.containsKey(root) || !root.equals(name))) {
                        out.append("${").append(newPlaceholder(resolve(name), isServer(root))).append('}');
                    } else {
                        out.append(text, i, end + 1);
                    }
                    i = end + 1;
                    continue;
                }
                // 4. 其它字符原样
                out.append(text.charAt(i++));
            }
            return out.toString();
        }

    }

    /**
     * foreach 从逗号分隔的字符串取出、两侧带单引号的元素：按字符串原样绑定
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class QuotedItem {

        /**
         * 元素的字符串内容
         */
        private final String value;

        @Override
        public String toString() {
            return value;
        }

    }

    /**
     * 去掉 {@link QuotedItem} 的包装，取原始字符串；其它值原样返回
     */
    private static Object unwrap(Object value) {
        return value instanceof QuotedItem ? ((QuotedItem) value).value : value;
    }

    /**
     * 取属性：只能从 Map 取键，其它类型报错
     *
     * @param target 取属性的对象
     * @param name   属性名
     * @param owner  target 的路径名，用于报错信息
     */
    private static Object property(Object target, String name, String owner) {
        if (target instanceof Map) {
            return ((Map<?, ?>) target).get(name);
        }
        throw invalid(owner + " 不是对象，不能取属性 " + name);
    }

    /**
     * 拼接 SQL 的上下文，同 MyBatis DynamicContext 及其子类
     */
    private interface Context {

        /**
         * 追加一段展开后的 SQL
         */
        void append(String sql);

    }

    /**
     * 最外层：各段之间补一个空格，结果去首尾空白，同 MyBatis DynamicContext
     */
    private static final class RootContext implements Context {

        /**
         * 各段的拼接器：以空格连接
         */
        private final StringJoiner joiner = new StringJoiner(" ");

        @Override
        public void append(String sql) {
            joiner.add(sql);
        }

        private String getSql() {
            return joiner.toString().trim();
        }

    }

    /**
     * trim、where 的内容：直接相接，同 MyBatis TrimSqlNode.FilteredDynamicContext
     */
    private static final class BufferContext implements Context {

        /**
         * 已收集的内容，trim、where 展开完后整体处理
         */
        private final StringBuilder buffer = new StringBuilder();

        @Override
        public void append(String sql) {
            buffer.append(sql);
        }

    }

    /**
     * foreach 的一次循环体：第一段非空白内容之前写入分隔符，同 MyBatis ForEachSqlNode.PrefixedContext
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class PrefixedContext implements Context {

        /**
         * 外层上下文，内容最终写到这里
         */
        private final Context delegate;
        /**
         * 分隔符：第一个循环体为空串
         */
        private final String prefix;
        /**
         * 分隔符是否已写入：只在第一段非空白内容之前写一次
         */
        private boolean prefixApplied;

        @Override
        public void append(String sql) {
            if (!prefixApplied && sql != null && sql.trim().length() > 0) {
                delegate.append(prefix);
                prefixApplied = true;
            }
            delegate.append(sql);
        }

    }

    /**
     * 模板的语法树节点
     */
    private abstract static class Node {

        /**
         * 按参数值展开，结果写入 context
         */
        abstract void apply(Evaluation evaluation, Context context);

    }

    /**
     * 一组子节点：标签的内容，按顺序展开
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class MixedNode extends Node {

        /**
         * 按顺序展开的子节点
         */
        private final List<Node> children;

        @Override
        void apply(Evaluation evaluation, Context context) {
            for (Node child : children) {
                // 1. when、otherwise 只能由 choose 处理，出现在其它位置报错
                if (child instanceof WhenNode || child instanceof OtherwiseNode) {
                    throw invalid("<when>、<otherwise> 只能写在 <choose> 里");
                }
                // 2. 按顺序展开
                child.apply(evaluation, context);
            }
        }

    }

    /**
     * 一段连续的文本：标签之间的文本，隐式开启时另有 SQL 的字符串、注释、带引号的标识符，各段按种类展开后直接相接
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class TextNode extends Node {

        /**
         * 各段的文本
         */
        private final List<String> segments;
        /**
         * 各段的种类：{@link #SEGMENT_XML}、{@link #SEGMENT_STRING}、{@link #SEGMENT_RAW}
         */
        private final List<Integer> kinds;

        private boolean isBlank() {
            for (String segment : segments) {
                if (StrUtil.isNotBlank(segment)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 各段按种类展开：RAW 原样；XML 展开 #{}、${}；STRING 只展开 ${}
            StringBuilder sql = new StringBuilder();
            for (int i = 0; i < segments.size(); i++) {
                int kind = kinds.get(i);
                String segment = segments.get(i);
                sql.append(kind == SEGMENT_RAW ? segment : evaluation.render(segment, kind == SEGMENT_XML));
            }
            // 2. 计入 SQL 长度（超限报错）后追加
            context.append(evaluation.count(sql.toString()));
        }

    }

    /**
     * if（及 when 里的条件）：test 成立时展开内容
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class IfNode extends Node {

        /**
         * 标签名：if 或 when，用于报错提示
         */
        private final String tag;
        /**
         * 条件表达式
         */
        private final Expr test;
        /**
         * 条件成立时展开的内容
         */
        private final MixedNode body;

        private boolean matches(Evaluation evaluation) {
            return toBoolean(test.eval(evaluation));
        }

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. test 成立才展开内容
            if (matches(evaluation)) {
                body.apply(evaluation, context);
            }
        }

    }

    /**
     * when：只在 choose 里使用，解析时包一层，便于检查位置
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class WhenNode extends Node {

        /**
         * when 的条件及内容
         */
        private final IfNode node;

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 正常由 choose 取走 node 处理；直接被展开说明位置不对
            throw invalid("<when> 只能写在 <choose> 里");
        }

    }

    /**
     * otherwise：只在 choose 里使用，解析时单独成节点，便于检查位置
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class OtherwiseNode extends Node {

        /**
         * otherwise 的内容
         */
        private final MixedNode body;

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 正常由 choose 取走 body 处理；直接被展开说明位置不对
            throw invalid("<otherwise> 只能写在 <choose> 里");
        }

    }

    /**
     * choose：只展开第一个成立的 when，都不成立时展开 otherwise
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class ChooseNode extends Node {

        /**
         * 按顺序判断的 when
         */
        private final List<IfNode> whens;
        /**
         * 都不成立时展开的内容，可为 null
         */
        private final MixedNode otherwise;

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 第一个成立的 when，展开后结束
            for (IfNode when : whens) {
                if (when.matches(evaluation)) {
                    when.body.apply(evaluation, context);
                    return;
                }
            }
            // 2. 都不成立时展开 otherwise
            if (otherwise != null) {
                otherwise.apply(evaluation, context);
            }
        }

    }

    /**
     * trim、where，同 MyBatis TrimSqlNode
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class TrimNode extends Node {

        /**
         * 内容非空时加在前面的文本，可为 null
         */
        private final String prefix;
        /**
         * 内容非空时加在后面的文本，可为 null
         */
        private final String suffix;
        /**
         * 要去掉的内容开头，可为空
         */
        private final List<String> prefixOverrides;
        /**
         * 要去掉的内容结尾，可为空
         */
        private final List<String> suffixOverrides;
        /**
         * 标签的内容
         */
        private final MixedNode body;

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 内容先展开到缓冲（直接相接），去首尾空白
            BufferContext buffer = new BufferContext();
            body.apply(evaluation, buffer);
            StringBuilder sql = new StringBuilder(buffer.buffer.toString().trim());
            String upper = sql.toString().toUpperCase(Locale.ENGLISH);
            // 2. 内容为空则整段不出现
            if (upper.length() > 0) {
                // 2.1 去掉匹配的开头
                if (prefixOverrides != null) {
                    for (String override : prefixOverrides) {
                        if (upper.startsWith(override)) {
                            sql.delete(0, override.trim().length());
                            break;
                        }
                    }
                }
                // 2.2 加 prefix
                if (prefix != null) {
                    sql.insert(0, " ").insert(0, evaluation.count(prefix));
                }
                // 2.3 去掉匹配的结尾（按去开头之前的内容判断，同 MyBatis）
                if (suffixOverrides != null) {
                    for (String override : suffixOverrides) {
                        if (upper.endsWith(override)) {
                            int length = override.trim().length();
                            sql.delete(sql.length() - length, sql.length());
                            break;
                        }
                    }
                }
                // 2.4 加 suffix
                if (suffix != null) {
                    sql.append(' ').append(evaluation.count(suffix));
                }
            }
            // 3. 追加到外层
            context.append(sql.toString());
        }

    }

    /**
     * foreach，同 MyBatis ForEachSqlNode
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class ForeachNode extends Node {

        /**
         * 集合表达式
         */
        private final Expr collection;
        /**
         * 集合表达式的原文，用于报错提示
         */
        private final String collectionText;
        /**
         * 当前项的变量名，可为 null
         */
        private final String item;
        /**
         * 当前下标的变量名，可为 null
         */
        private final String index;
        /**
         * 集合非空时加在前面的文本
         */
        private final String open;
        /**
         * 集合非空时加在后面的文本
         */
        private final String close;
        /**
         * 各项之间的分隔文本
         */
        private final String separator;
        /**
         * 集合为 null 时是否当作空集合
         */
        private final boolean nullable;
        /**
         * 每一项展开的内容
         */
        private final MixedNode body;

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 集合：为空时 open、close 都不出现
            Object value = collection.eval(evaluation);
            boolean server = collection instanceof PathExpr && ((PathExpr) collection).isServer(evaluation);
            List<Object[]> entries = toEntries(value);
            if (entries.isEmpty()) {
                return;
            }
            // 1.1 止损：循环次数按本次展开共计（含嵌套的内外层），展开前先计入，超过时不再逐项展开
            evaluation.iterate(entries.size());
            // 2. 逐项展开：item、index 只在循环体内可见，结束后还原同名的外层变量
            Map<String, Object> saved = new HashMap<>();
            Set<String> savedServer = new HashSet<>();
            for (String name : Arrays.asList(item, index)) {
                if (name != null && evaluation.bindings.containsKey(name)) {
                    saved.put(name, evaluation.bindings.get(name));
                    if (evaluation.serverBindings.contains(name)) {
                        savedServer.add(name);
                    }
                }
            }
            // 2.1 open；之后逐项展开循环体，separator 只写在两次非空白的循环体之间
            if (open != null) {
                context.append(evaluation.count(open));
            }
            boolean first = true;
            for (Object[] entry : entries) {
                String prefix = first || separator == null ? "" : evaluation.count(separator);
                PrefixedContext itemContext = new PrefixedContext(context, prefix);
                if (index != null) {
                    evaluation.bindings.put(index, entry[0]);
                    evaluation.serverBindings.remove(index);
                }
                if (item != null) {
                    evaluation.bindings.put(item, entry[1]);
                    if (server) {
                        evaluation.serverBindings.add(item);
                    } else {
                        evaluation.serverBindings.remove(item);
                    }
                }
                body.apply(evaluation, itemContext);
                if (first) {
                    first = !itemContext.prefixApplied;
                }
            }
            // 3. close
            if (close != null) {
                context.append(evaluation.count(close));
            }
            // 4. 移除 item、index，并还原同名的外层变量
            for (String name : Arrays.asList(item, index)) {
                if (name == null) {
                    continue;
                }
                evaluation.bindings.remove(name);
                evaluation.serverBindings.remove(name);
                if (saved.containsKey(name)) {
                    evaluation.bindings.put(name, saved.get(name));
                    if (savedServer.contains(name)) {
                        evaluation.serverBindings.add(name);
                    }
                }
            }
        }

        /**
         * 集合的各项 [index, item]：Map 按键值；集合、数组按下标；逗号分隔的字符串拆分；其它单个值算一项
         */
        private List<Object[]> toEntries(Object value) {
            List<Object[]> entries = new ArrayList<>();
            Object target = unwrap(value);
            if (target == null) {
                if (nullable) {
                    return entries;
                }
                throw invalid("<foreach> 的 collection（" + collectionText + "）为 null，可加 nullable=\"true\" 或先用 <if> 判断");
            }
            if (target instanceof Map) {
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) target).entrySet()) {
                    entries.add(new Object[]{entry.getKey(), entry.getValue()});
                }
            } else if (target instanceof Iterable || ArrayUtil.isArray(target)) {
                Iterable<?> items = target instanceof Iterable ? (Iterable<?>) target : Arrays.asList(ArrayUtil.wrap(target));
                int i = 0;
                for (Object element : items) {
                    entries.add(new Object[]{i++, element});
                }
            } else if (target instanceof CharSequence) {
                List<Object> items = splitList(target.toString());
                for (int i = 0; i < items.size(); i++) {
                    entries.add(new Object[]{i, items.get(i)});
                }
            } else {
                entries.add(new Object[]{0, target});
            }
            return entries;
        }

    }

    /**
     * bind：把表达式的值绑定为变量，不输出 SQL
     */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class BindNode extends Node {

        /**
         * 变量名
         */
        private final String name;
        /**
         * 变量值的表达式
         */
        private final Expr value;

        @Override
        void apply(Evaluation evaluation, Context context) {
            // 1. 求值后绑定为变量，优先于同名参数
            evaluation.bindings.put(name, value.eval(evaluation));
            // 2. bind 的值不是服务端参数，清除可能残留的服务端标记
            evaluation.serverBindings.remove(name);
        }

    }

    /**
     * 逗号分隔的字符串拆成列表，同 {@link AjSqlTemplate} 的 in 列表：去首尾空白，两侧带单引号的元素去掉引号按字符串绑定；空白为空列表
     */
    private static List<Object> splitList(String text) {
        List<Object> items = new ArrayList<>();
        if (StrUtil.isBlank(text)) {
            return items;
        }
        for (String item : StrUtil.split(text, ',')) {
            item = item.trim();
            if (item.length() >= 2 && item.startsWith("'") && item.endsWith("'")) {
                items.add(new QuotedItem(item.substring(1, item.length() - 1).replace("''", "'")));
            } else {
                items.add(item);
            }
        }
        return items;
    }

    // ========== 受限表达式 ==========

    /**
     * 表达式的语法树节点
     */
    private interface Expr {

        Object eval(Evaluation evaluation);

    }

    /**
     * 参数名或属性路径：foreach 判断是否来自服务端参数时使用
     */
    private static final class PathExpr implements Expr {

        /**
         * 参数名
         */
        private final String root;
        /**
         * 属性路径的各段：String 为属性名，Expr 为下标表达式
         */
        private final List<Object> segments;

        private PathExpr(String root, List<Object> segments) {
            this.root = root;
            this.segments = segments;
        }

        private boolean isServer(Evaluation evaluation) {
            return evaluation.isServer(root);
        }

        @Override
        public Object eval(Evaluation evaluation) {
            Object value = evaluation.lookup(root);
            String owner = root;
            for (Object segment : segments) {
                if (value == null) {
                    return null;
                }
                Object target = unwrap(value);
                if (segment instanceof String) {
                    value = property(target, (String) segment, owner);
                    owner = (String) segment;
                    continue;
                }
                Object key = unwrap(((Expr) segment).eval(evaluation));
                value = index(target, key, owner);
            }
            return value;
        }

        private static Object index(Object target, Object key, String owner) {
            if (target instanceof Map) {
                return ((Map<?, ?>) target).get(key == null ? null : key.toString());
            }
            BigDecimal number = toNumber(key);
            if (number == null || number.scale() > 0 && number.stripTrailingZeros().scale() > 0) {
                throw invalid(owner + " 的下标须是整数");
            }
            int i = number.intValue();
            if (target instanceof List) {
                List<?> list = (List<?>) target;
                return i >= 0 && i < list.size() ? list.get(i) : null;
            }
            if (ArrayUtil.isArray(target)) {
                return i >= 0 && i < ArrayUtil.length(target) ? ArrayUtil.get(target, i) : null;
            }
            throw invalid(owner + " 不是列表或对象，不能取下标");
        }

    }

    /**
     * 平铺的 a or b or …、a and b and …：从左到右依次求值，短路；结果为布尔，同 OGNL
     */
    private static final class LogicalExpr implements Expr {

        /**
         * 参与运算的各项
         */
        private final List<Expr> operands;
        /**
         * true 为 or，false 为 and
         */
        private final boolean or;

        private LogicalExpr(List<Expr> operands, boolean or) {
            this.operands = operands;
            this.or = or;
        }

        @Override
        public Object eval(Evaluation evaluation) {
            for (Expr operand : operands) {
                if (toBoolean(operand.eval(evaluation)) == or) {
                    return or;
                }
            }
            return !or;
        }

    }

    /**
     * 平铺的 a + b - …：从左到右依次计算，同左结合
     */
    private static final class AddExpr implements Expr {

        /**
         * 第一项
         */
        private final Expr first;
        /**
         * 每一项前的运算符：true 为 +，false 为 -
         */
        private final List<Boolean> pluses;
        /**
         * 第一项之后的各项，与 pluses 一一对应
         */
        private final List<Expr> operands;

        private AddExpr(Expr first, List<Boolean> pluses, List<Expr> operands) {
            this.first = first;
            this.pluses = pluses;
            this.operands = operands;
        }

        @Override
        public Object eval(Evaluation evaluation) {
            Object value = first.eval(evaluation);
            for (int i = 0; i < operands.size(); i++) {
                if (pluses.get(i)) {
                    value = plus(unwrap(value), unwrap(operands.get(i).eval(evaluation)));
                } else {
                    BigDecimal left = requireNumber(value, "-");
                    value = left.subtract(requireNumber(operands.get(i).eval(evaluation), "-"));
                }
            }
            return value;
        }

    }

    /**
     * 方法链 x.trim().size()…：依次调用
     */
    private static final class MethodsExpr implements Expr {

        /**
         * 被调用方法的对象表达式
         */
        private final Expr target;
        /**
         * 依次调用的方法名
         */
        private final List<String> methods;

        private MethodsExpr(Expr target, List<String> methods) {
            this.target = target;
            this.methods = methods;
        }

        @Override
        public Object eval(Evaluation evaluation) {
            Object value = target.eval(evaluation);
            for (String method : methods) {
                value = invoke(method, unwrap(value));
            }
            return value;
        }

    }

    /**
     * 受限表达式的解析，语法（优先级从低到高）：
     * <pre>
     * or      := and (('or' | '||') and)*
     * and     := not (('and' | '&amp;&amp;') not)*
     * not     := ('!' | 'not') not | compare
     * compare := add (('==' | '!=' | '&lt;' | '&lt;=' | '&gt;' | '&gt;=' | 'eq' | 'neq' | 'lt' | 'lte' | 'gt' | 'gte') add)?
     * add     := unary (('+' | '-') unary)*
     * unary   := '-' unary | postfix
     * postfix := primary ('.' 名称 ['()'] | '[' or ']')*      方法只能是 size()、length()、isEmpty()、trim()
     * primary := null | true | false | 数字 | '字符串' | "字符串" | 名称 | '(' or ')'
     * </pre>
     * 其它字符（@ # = , { } ; 等）一律报错，没有静态访问、构造、赋值、任意方法调用
     */
    private static final class ExpressionParser {

        /**
         * 允许调用的方法
         */
        private static final Set<String> METHODS = new HashSet<>(Arrays.asList("size", "length", "isEmpty", "trim"));
        /**
         * 表达式关键字，不能当作变量名
         */
        private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList("and", "or", "not",
                "eq", "neq", "lt", "lte", "gt", "gte", "null", "true", "false"));

        /**
         * 表达式原文
         */
        private final String text;
        /**
         * 所在标签名，用于报错提示
         */
        private final String tag;
        /**
         * 词法分析得到的记号
         */
        private final List<String> tokens = new ArrayList<>();
        /**
         * 当前解析到的记号下标
         */
        private int index;
        /**
         * 当前嵌套的层数：括号、下标、not、负号，见 {@link #MAX_EXPRESSION_DEPTH}
         */
        private int depth;

        private ExpressionParser(String text, String tag) {
            this.text = text;
            this.tag = tag;
            tokenize();
        }

        private Expr parse() {
            if (tokens.isEmpty()) {
                throw error("表达式为空");
            }
            Expr expr = parseOr();
            if (index < tokens.size()) {
                throw error("多余的 " + tokens.get(index));
            }
            return expr;
        }

        private void tokenize() {
            int i = 0;
            while (i < text.length()) {
                char c = text.charAt(i);
                if (Character.isWhitespace(c)) {
                    i++;
                } else if (c == '\'' || c == '"') {
                    StringBuilder value = new StringBuilder();
                    int j = i + 1;
                    while (j < text.length() && text.charAt(j) != c) {
                        if (text.charAt(j) == '\\' && j + 1 < text.length()) {
                            j++;
                        }
                        value.append(text.charAt(j++));
                    }
                    if (j >= text.length()) {
                        throw error("字符串的引号没有闭合");
                    }
                    tokens.add("'" + value); // 字符串以单引号开头标记
                    i = j + 1;
                } else if (Character.isDigit(c)) {
                    Matcher matcher = Pattern.compile("[0-9]+(?:\\.[0-9]+)?").matcher(text);
                    matcher.find(i);
                    if (matcher.end() < text.length() && Character.isLetter(text.charAt(matcher.end()))) {
                        throw error("数字 " + matcher.group() + " 后不能紧跟字母");
                    }
                    tokens.add(matcher.group());
                    i = matcher.end();
                } else if (Character.isLetter(c) || c == '_') {
                    int j = i;
                    while (j < text.length() && (Character.isLetterOrDigit(text.charAt(j)) || text.charAt(j) == '_')) {
                        j++;
                    }
                    tokens.add(text.substring(i, j));
                    i = j;
                } else {
                    String two = i + 1 < text.length() ? text.substring(i, i + 2) : "";
                    if (Arrays.asList("==", "!=", "<=", ">=", "&&", "||").contains(two)) {
                        tokens.add(two);
                        i += 2;
                    } else if ("<>!+-().[]".indexOf(c) >= 0) {
                        tokens.add(String.valueOf(c));
                        i++;
                    } else {
                        throw error("不支持字符 " + c + "（只能用参数名、字面量、比较、and/or/not、+ -）");
                    }
                }
            }
        }

        private String peek() {
            return index < tokens.size() ? tokens.get(index) : null;
        }

        private boolean accept(String... candidates) {
            String token = peek();
            for (String candidate : candidates) {
                if (candidate.equals(token)) {
                    index++;
                    return true;
                }
            }
            return false;
        }

        private void expect(String token) {
            if (!accept(token)) {
                throw error("缺少 " + token);
            }
        }

        /**
         * 进入一层嵌套：超过 {@link #MAX_EXPRESSION_DEPTH} 时报错；与 {@code depth--} 成对使用
         */
        private void enter() {
            if (++depth > MAX_EXPRESSION_DEPTH) {
                throw error("嵌套超过 " + MAX_EXPRESSION_DEPTH + " 层");
            }
        }

        /**
         * 平铺的 a or b or …、a and b and …、a + b - …、x.trim().size() 各自收成一个节点、求值时循环，
         * 不按左结合一层套一层：语法树的深度只随括号、not、负号、下标的嵌套增加（受 {@link #MAX_EXPRESSION_DEPTH} 限制），
         * 不随平铺的项数增加，求值不会因项数多而栈溢出
         */
        private Expr parseOr() {
            enter();
            Expr first = parseAnd();
            List<Expr> operands = null;
            while (accept("or", "||")) {
                if (operands == null) {
                    operands = new ArrayList<>();
                    operands.add(first);
                }
                operands.add(parseAnd());
            }
            depth--;
            return operands == null ? first : new LogicalExpr(operands, true);
        }

        private Expr parseAnd() {
            Expr first = parseNot();
            List<Expr> operands = null;
            while (accept("and", "&&")) {
                if (operands == null) {
                    operands = new ArrayList<>();
                    operands.add(first);
                }
                operands.add(parseNot());
            }
            return operands == null ? first : new LogicalExpr(operands, false);
        }

        private Expr parseNot() {
            if (accept("!", "not")) {
                enter();
                Expr operand = parseNot();
                depth--;
                return e -> !toBoolean(operand.eval(e));
            }
            return parseCompare();
        }

        private Expr parseCompare() {
            Expr left = parseAdd();
            String op = peek();
            if (op == null) {
                return left;
            }
            switch (op) {
                case "==": case "eq": case "!=": case "neq":
                case "<": case "lt": case "<=": case "lte":
                case ">": case "gt": case ">=": case "gte":
                    index++;
                    break;
                default:
                    return left;
            }
            Expr right = parseAdd();
            String operator = op;
            return e -> compare(operator, unwrap(left.eval(e)), unwrap(right.eval(e)));
        }

        private Expr parseAdd() {
            Expr first = parseUnary();
            List<Boolean> pluses = null;
            List<Expr> operands = null;
            while (true) {
                boolean add = accept("+");
                if (!add && !accept("-")) {
                    return operands == null ? first : new AddExpr(first, pluses, operands);
                }
                if (operands == null) {
                    pluses = new ArrayList<>();
                    operands = new ArrayList<>();
                }
                pluses.add(add);
                operands.add(parseUnary());
            }
        }

        private Expr parseUnary() {
            if (accept("-")) {
                enter();
                Expr operand = parseUnary();
                depth--;
                return e -> requireNumber(operand.eval(e), "-").negate();
            }
            return parsePostfix();
        }

        private Expr parsePostfix() {
            String token = peek();
            if (token == null) {
                throw error("表达式不完整");
            }
            // 1. 参数名开头的属性路径：可以接 .属性、[下标]、.方法()
            if (isName(token)) {
                index++;
                List<Object> segments = new ArrayList<>();
                while (true) {
                    if (accept("[")) {
                        segments.add(parseOr());
                        expect("]");
                    } else if ("."
                            .equals(peek()) && index + 1 < tokens.size() && isName(tokens.get(index + 1))
                            && !"(".equals(index + 2 < tokens.size() ? tokens.get(index + 2) : null)) {
                        segments.add(tokens.get(index + 1));
                        index += 2;
                    } else {
                        break;
                    }
                }
                return parseMethods(new PathExpr(token, segments));
            }
            // 2. 字面量、括号
            Expr primary = parsePrimary(token);
            return parseMethods(primary);
        }

        private Expr parseMethods(Expr target) {
            List<String> methods = null;
            while (accept(".")) {
                String method = peek();
                if (method == null || !METHODS.contains(method)) {
                    throw error("只能调用 size()、length()、isEmpty()、trim()，不支持 " + method);
                }
                index++;
                expect("(");
                expect(")");
                if (methods == null) {
                    methods = new ArrayList<>();
                }
                methods.add(method);
            }
            return methods == null ? target : new MethodsExpr(target, methods);
        }

        private Expr parsePrimary(String token) {
            index++;
            switch (token) {
                case "null":
                    return e -> null;
                case "true":
                    return e -> Boolean.TRUE;
                case "false":
                    return e -> Boolean.FALSE;
                case "(":
                    Expr inner = parseOr();
                    expect(")");
                    return inner;
                default:
                    if (token.startsWith("'")) {
                        String value = token.substring(1);
                        return e -> value;
                    }
                    if (Character.isDigit(token.charAt(0))) {
                        BigDecimal value = new BigDecimal(token);
                        return e -> value;
                    }
                    throw error("不支持 " + token);
            }
        }

        private static boolean isName(String token) {
            return IDENTIFIER.matcher(token).matches() && !KEYWORDS.contains(token);
        }

        private RuntimeException error(String message) {
            return invalid("<" + tag + "> 的表达式 " + text + " 不合法：" + message);
        }

    }

    /**
     * 真假，同 MyBatis ExpressionEvaluator#evaluateBoolean：布尔取值，数字非 0 为真，其余非 null 为真
     */
    private static boolean toBoolean(Object value) {
        Object target = unwrap(value);
        if (target instanceof Boolean) {
            return (Boolean) target;
        }
        if (target instanceof Number) {
            return new BigDecimal(target.toString()).compareTo(BigDecimal.ZERO) != 0;
        }
        return target != null;
    }

    /**
     * 数值：数字，或数字形式的字符串；其余为 null
     */
    private static BigDecimal toNumber(Object value) {
        Object target = unwrap(value);
        if (target instanceof BigDecimal) {
            return (BigDecimal) target;
        }
        if (target instanceof Number) {
            try {
                return new BigDecimal(target.toString());
            } catch (NumberFormatException ex) { // NaN、Infinity
                return null;
            }
        }
        if (target instanceof CharSequence && NUMBER.matcher(target.toString().trim()).matches()) {
            return new BigDecimal(target.toString().trim());
        }
        return null;
    }

    private static BigDecimal requireNumber(Object value, String op) {
        BigDecimal number = toNumber(value);
        if (number == null) {
            throw invalid("运算 " + op + " 需要数字，实际是 " + value);
        }
        return number;
    }

    private static Object plus(Object left, Object right) {
        if (left instanceof CharSequence || right instanceof CharSequence) { // 字符串拼接：null 写作 null，同 OGNL
            String l = String.valueOf(left);
            String r = String.valueOf(right);
            if ((long) l.length() + r.length() > MAX_SQL_LENGTH) { // 止损：bind 在循环里反复拼接时不会无限变长
                throw invalid("字符串拼接超过 " + MAX_SQL_LENGTH + " 个字符");
            }
            return l + r;
        }
        return requireNumber(left, "+").add(requireNumber(right, "+"));
    }

    private static boolean compare(String op, Object left, Object right) {
        switch (op) {
            case "==": case "eq":
                return isEqual(left, right);
            case "!=": case "neq":
                return !isEqual(left, right);
            default:
                break;
        }
        // 大小比较：两侧都是数值时按数值，都是字符串时按字典序；有 null 时不成立
        if (left == null || right == null) {
            return false;
        }
        int result;
        BigDecimal l = isNumeric(left, right) ? toNumber(left) : null;
        BigDecimal r = l != null ? toNumber(right) : null;
        if (l != null && r != null) {
            result = l.compareTo(r);
        } else if (left instanceof CharSequence && right instanceof CharSequence) {
            result = left.toString().compareTo(right.toString());
        } else {
            throw invalid("不能比较 " + left + " 与 " + right + " 的大小");
        }
        switch (op) {
            case "<": case "lt":
                return result < 0;
            case "<=": case "lte":
                return result <= 0;
            case ">": case "gt":
                return result > 0;
            default:
                return result >= 0;
        }
    }

    /**
     * 是否按数值比较：至少一侧是数字，另一侧是数字或数字形式的字符串；两侧都是字符串时按字符串
     */
    private static boolean isNumeric(Object left, Object right) {
        return (left instanceof Number || right instanceof Number) && toNumber(left) != null && toNumber(right) != null;
    }

    private static boolean isEqual(Object left, Object right) {
        if (left == null || right == null) {
            return left == right;
        }
        if (isNumeric(left, right)) {
            return toNumber(left).compareTo(toNumber(right)) == 0;
        }
        if (left instanceof Boolean || right instanceof Boolean) {
            return left.toString().equalsIgnoreCase(right.toString());
        }
        if (left instanceof CharSequence && right instanceof CharSequence) {
            return left.toString().equals(right.toString());
        }
        return left.equals(right);
    }

    /**
     * 允许的四个无参方法
     */
    private static Object invoke(String method, Object target) {
        if (target == null) {
            throw invalid("值为 null，不能调用 " + method + "()，请先判断 != null");
        }
        switch (method) {
            case "size":
                if (target instanceof Collection) {
                    return ((Collection<?>) target).size();
                }
                if (target instanceof Map) {
                    return ((Map<?, ?>) target).size();
                }
                if (ArrayUtil.isArray(target)) {
                    return ArrayUtil.length(target);
                }
                if (target instanceof CharSequence) { // 逗号分隔的列表，与 foreach 一致
                    return splitList(target.toString()).size();
                }
                break;
            case "length":
                if (target instanceof CharSequence) {
                    return ((CharSequence) target).length();
                }
                if (ArrayUtil.isArray(target)) {
                    return ArrayUtil.length(target);
                }
                break;
            case "isEmpty":
                if (target instanceof Collection) {
                    return ((Collection<?>) target).isEmpty();
                }
                if (target instanceof Map) {
                    return ((Map<?, ?>) target).isEmpty();
                }
                if (ArrayUtil.isArray(target)) {
                    return ArrayUtil.length(target) == 0;
                }
                if (target instanceof CharSequence) {
                    return ((CharSequence) target).length() == 0;
                }
                break;
            default: // trim
                if (target instanceof CharSequence) {
                    return target.toString().trim();
                }
                break;
        }
        throw invalid(target + " 不能调用 " + method + "()");
    }

}
