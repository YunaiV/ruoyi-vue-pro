package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.DialectModel;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.IDialect;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.JdbcType;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_PARAM_INCOMPLETE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_DYNAMIC_INVALID;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_TEMPLATE_INVALID;

/**
 * AJ 数据集 SQL 的参数绑定：把 ${参数名} 解析成 JDBC 的 ? 占位符，参数值只作为绑定值交给 PreparedStatement，不改变语句结构
 * （上游跟进 UP-01）。解析结果是 MyBatis 的 {@link BoundSql}，绑定使用它的 {@link ParameterMapping} 与 TypeHandler
 *
 * 兼容 AJ 原版模板的写法（P2.T3.C01：旧模板的参数写法照常可用），按占位符所在的位置决定怎么绑定：
 * 1. 单引号字符串里：整个字符串换成一个 ?，绑定值是替换后的字符串内容，例如 '${startTime}'、'%${name}%'；
 *    参数缺失或为 null 时同源拼入文本 "null"；MySQL 系的字符串含参数时，除 \% \_ 外不能有反斜杠转义（转义后的含义无法等价换成绑定值）。
 *    PostgreSQL 系的 E'…'（前缀前面不是标识符的字符）同样按反斜杠转义识别字符串的结束，含参数时不能有反斜杠转义；其余字符串反斜杠只是文字。
 *    例外：调用方指定的服务端参数（登录用户变量），字符串只由它一个占位符组成且值为 null 时，整个字符串写成 NULL 关键字，
 *    比较不成立，不会匹配到值恰好是文本 "null" 的行；与其他文字写在同一个字符串里时仍拼入文本 "null"。
 *    写成 NULL 时字符串的前缀 N（如 N'${loginUsername}'）、PostgreSQL 系的 E 一并换掉
 * 2. 引号外：绑定一个值。数字串按数字绑定（如 id = ${id}、limit ${n}），其余按字符串；null 写成 NULL 关键字（同源替换结果，
 *    也避免 PostgreSQL 推断不出 NULL 参数的类型）；集合、数组展开成多个 ?（空集合为 NULL）；作为 in (${ids}) 的唯一元素时，
 *    字符串按逗号拆成多个值，元素两侧的单引号去掉（同源文本替换的列表写法）。
 *    例外：服务端参数（登录用户变量）的值是服务端写入的，原样绑定：字符串（如角色标识 001）不转数字，in 里的字符串不按逗号拆分
 * 3. SQL 片段：参数类型声明为 sql、且参数值是它的校验脚本返回的替换值时，引号外的占位符原样拼入脚本返回的文本，
 *    用于原版文档「不传参则查询全部」的写法（脚本按参数返回 where 条件或空串）、脚本里限定的白名单列名。
 *    类型由数据集作者声明，脚本需要脚本权限才能保存；没有声明的参数，脚本返回值也只是绑定值。
 *    片段里的 ${参数名} 按 1、2 绑定，取参数校验前的原始值；脚本不要把参数值直接拼进片段
 * 4. 双引号里：MySQL 系按字符串处理，同 1；其他数据库是标识符。反引号里是标识符。标识符位置不能绑定参数值，报错
 * 5. 注释里的占位符原样保留，不取参数值
 * 6. PostgreSQL 系（PostgreSQL、openGauss、人大金仓，以及瀚高 jdbc:highgo:、GaussDB jdbc:gaussdb: 的原生驱动；
 *    MogDB 用 jdbc:opengauss:）：1 的绑定值按未指定类型（Types.OTHER）传给驱动，由数据库按上下文推断类型，
 *    同字符串字面量；按 varchar 绑定时 timestamp、date、数字、布尔列与它比较会报 operator does not exist
 * 7. 动态 SQL（上游跟进 UP-F15）：SQL 的第一行写 --#dynamic 显式开启，之后以 --# 开头的行注释是指令，按参数值决定保留哪段 SQL、
 *    重复几次；指令本身不进入执行的 SQL（独占一行时连同缩进、换行一起去掉）。没有开启时 --# 只是普通注释，按 5 原样保留
 *    - --#if 参数名、--#if !参数名：参数有值、没有值时，保留到对应的 --#elseif、--#else 或 --#end 之间的 SQL；可以嵌套。
 *      有值：不为 null、不是空白字符串、不是空集合或空数组；0、false 算有值
 *    - --#elseif 参数名（同样可写 !）、--#else：分支，只保留第一个成立的分支
 *    - --#for 变量名 in 参数名 [join 分隔符]：按列表的每一项依次重复一遍循环体，循环体里的 ${变量名} 是当前项，同其他参数按 1、2 绑定，
 *      --#if 变量名 同样取当前项；循环里的变量名优先于同名参数。分隔符只能是逗号或关键字（如 or、and、union all），写在两次重复之间，
 *      只有空白的循环体（如里面的 --#if 不成立）不计入，不会留下连续的分隔符。
 *      列表取值：没有值时为空列表，循环体不出现；集合、数组按元素；字符串按逗号拆分，同 2 的 in 列表：元素去掉首尾空白，
 *      两侧带单引号的元素去掉引号后按字符串绑定（'007' 引号内外都是字符串 007，'' 没有值），不带引号的元素同普通参数
 *      （引号外数字串按数字，007 为 7；引号里原样）；其他单个值为一项。服务端参数（登录用户变量）的项按服务端参数绑定，字符串不拆分
 *    - 指令只来自保存的 SQL 模板，参数值、循环项只决定保留哪段、重复几次，本身仍按 1、2 绑定；3 的 SQL 片段里的 --# 不是指令。
 *      2 的空列表照旧为 NULL：in (${ids}) 的 ids 为空时仍是 in (NULL)，需要「为空不过滤」时用 --#if ids 包起来
 *    - 2 的「in (${ids}) 的唯一元素」按展开后的 SQL 判断：指令写在 in 括号里（如 in ( --#if ids / ${ids} / --#else / NULL / --#end )）、
 *      保留的分支里只有 ${ids} 时，字符串仍按逗号拆分；展开后括号里还有其他内容时同单个值
 *    - 字符串、注释同 1～5；PostgreSQL 系另认美元引用 $$…$$、$tag$…$tag$，里面的 --#、引号、注释都只是文本，
 *      不能写 ${} 占位符（驱动不把其中的 ? 当参数），报错。没有开启动态 SQL 时美元引用按原来的规则扫描
 *    - 不论参数值如何，每个分支、循环体都至少解析一遍（不成立的分支、空列表的循环体解析后丢弃），没有闭合等错误不随参数值时有时无；
 *      丢弃的内容只检查结构：里面的 --#if 不判断条件、循环只解析一遍，引号内外的占位符都不取值、不展开 SQL 片段
 *    为什么不直接用 MyBatis 的 XMLLanguageDriver？它的 OGNL 表达式能调用任意静态方法，等同脚本；它的 ${} 是文本替换，
 *    与这里的绑定规则冲突。注释指令保持 SQL 原样可编辑；需要兼容 AJ-Report Pro 模板的标签写法时见 8
 * 8. MyBatis 动态标签（AF.35，兼容 AJ-Report Pro 的 SQL 模板）：模板以 &lt;script&gt; 开头，或在 SQL 的字符串、带引号的标识符、注释、
 *    PostgreSQL 系的美元引用之外含 if、where、trim、choose、foreach、bind 的完整标签、#{参数名} 时，先由 {@link AjSqlXmlTemplate} 按受限表达式展开（不用 XML 解析器、
 *    不用 OGNL），再按 1～7 绑定；#{参数} 按服务端参数原样绑定，${参数} 仍是这里的绑定规则，SQL 片段仍只来自校验脚本，
 *    片段里的文本不再按标签展开。展开生成的内部占位符（# 开头）的值单独存放，只在模板的占位符处取用：不是 SQL 片段、
 *    不与同名的调用方参数互相覆盖，SQL 片段、--# 指令里同名的引用仍取调用方参数
 *
 * 与源的差异：源把参数值直接文本替换进 SQL，参数值可以改变语句结构（SQL 注入）；这里参数值不再拼进语句，
 * 也不再解析参数值里的 ${}。引号外的表名、列名、函数名等结构位置不能再由参数值决定，需要时用 3 的 SQL 片段；
 * 注意 order by ${列名} 不报错，绑定后按常量排序，等于不排序
 *
 * 为什么不用 Druid 的 Lexer 识别引号、注释？实测 1.2.24：PGLexer 把反斜杠当转义符（PostgreSQL 默认 standard_conforming_strings
 * 下 'C:\' 已经结束，会把后面的 '${x}' 错认成引号外）；双引号不分字符串与标识符；注释直接跳过；Impala 没有对应的 DbType；
 * 取 token 起始位置的 startPos 不是公开 API。这里只需要识别引号、注释、占位符三种边界，按方言手工扫描
 *
 * @author 芋道源码
 */
public class AjSqlTemplate {

    /**
     * 构建 {@link ParameterMapping} 用的 MyBatis 配置：只用它的 TypeHandler 注册表
     */
    private static final Configuration CONFIGURATION = new Configuration();

    /**
     * 占位符的开头
     */
    private static final String PLACEHOLDER_PREFIX = "${";
    /**
     * 占位符的结尾
     */
    private static final char PLACEHOLDER_SUFFIX = '}';

    /**
     * 按数字绑定的取值：十进制整数或小数，不认指数、十六进制
     */
    private static final Pattern NUMBER_PATTERN = Pattern.compile("[+-]?[0-9]+(?:\\.[0-9]+)?");

    /**
     * 动态 SQL 的开关：第一行（前面可以有空白）只写 --#dynamic，见类注释的 7
     */
    private static final Pattern DYNAMIC_HEADER = Pattern.compile("^\\s*--#dynamic[ \\t]*(?:\\r\\n|\\r|\\n|$)",
            Pattern.CASE_INSENSITIVE);
    /**
     * 动态 SQL 指令的开头
     */
    private static final String DIRECTIVE_PREFIX = "--#";
    /**
     * --#if 参数名、--#elseif 参数名，参数名前可以写 ! 表示没有值
     */
    private static final Pattern IF_DIRECTIVE = Pattern.compile("(if|elseif)\\s+(!?)\\s*([^\\s!${}]+)", Pattern.CASE_INSENSITIVE);
    /**
     * --#for 变量名 in 参数名 [join 分隔符]：分隔符只能是逗号或关键字
     */
    private static final Pattern FOR_DIRECTIVE = Pattern.compile(
            "for\\s+([A-Za-z_][A-Za-z0-9_]*)\\s+in\\s+([^\\s!${}]+)(?:\\s+join\\s+(,|[A-Za-z]+(?:\\s+[A-Za-z]+)*))?",
            Pattern.CASE_INSENSITIVE);
    /**
     * 指令：if
     */
    private static final String DIRECTIVE_IF = "if";
    /**
     * 指令：elseif
     */
    private static final String DIRECTIVE_ELSEIF = "elseif";
    /**
     * 指令：else
     */
    private static final String DIRECTIVE_ELSE = "else";
    /**
     * 指令：end
     */
    private static final String DIRECTIVE_END = "end";
    /**
     * 指令：for
     */
    private static final String DIRECTIVE_FOR = "for";
    /**
     * 动态 SQL 里待定的 in 列表在 SQL 中的标记，见 {@link #resolveInLists()}；模板、SQL 片段里不能有这个字符
     */
    private static final char IN_LIST_MARK = '\0';

    /**
     * 是否 MySQL 系（MySQL、MariaDB）：双引号是字符串、反斜杠是转义符、# 开始注释
     */
    private final boolean mysql;
    /**
     * 是否 PostgreSQL 系：字符串字面量换成的绑定值按未指定类型传给驱动
     */
    private final boolean postgresql;
    /**
     * 是否 SQL Server（微软驱动、jTDS）：单独的 CR 也结束 -- 行注释（MySQL 等仍只认 LF）
     */
    private final boolean sqlServer;
    /**
     * 参数值，校验脚本的替换值已写入
     */
    private final Map<String, Object> values;
    /**
     * 片段里使用的参数值：SQL 片段参数取校验前的原始值
     */
    private final Map<String, Object> fragmentValues;
    /**
     * SQL 片段参数的参数名，见类注释的 3
     */
    private final Set<String> fragmentNames;
    /**
     * 服务端参数（登录用户变量）的参数名：引号外原样绑定，见类注释的 2；字符串只由它一个占位符组成且值为 null 时写成 NULL，见类注释的 1
     */
    private final Set<String> serverNames;
    /**
     * MyBatis 动态标签展开生成的内部占位符的值，见类注释的 8：与 {@link #values} 分开存放，只在 SQL 模板本身的占位符处取用
     */
    private final Map<String, Object> internalValues;
    /**
     * 按服务端参数原样绑定的内部占位符，见 {@link #internalValues}
     */
    private final Set<String> internalServerNames;
    /**
     * 是否动态 SQL：模板第一行写了 --#dynamic，见类注释的 7
     */
    private final boolean dynamic;
    /**
     * 动态 SQL 正在执行的循环：变量名 → 当前项
     */
    private final Map<String, LoopItem> loopItems = new HashMap<>();
    /**
     * 动态 SQL 正在解析不保留的内容（不成立的分支、空列表的循环体）：只检查结构，循环只解析一遍，引号外的占位符不取值
     */
    private boolean discarding;

    /**
     * 已生成的 SQL
     */
    private final StringBuilder sql = new StringBuilder();
    /**
     * 绑定值；字符串字面量换成的绑定值用 {@link StringLiteral} 标记
     */
    private final List<Object> args = new ArrayList<>();

    private AjSqlTemplate(String jdbcUrl, Map<String, Object> values, Map<String, Object> rawValues, Set<String> fragmentNames,
                          Set<String> serverNames, boolean dynamic, Map<String, Object> internalValues,
                          Set<String> internalServerNames) {
        this.dynamic = dynamic;
        this.mysql = isMysql(jdbcUrl);
        this.postgresql = isPostgresql(jdbcUrl);
        this.sqlServer = isSqlServer(jdbcUrl);
        this.values = values == null ? Collections.emptyMap() : values;
        this.fragmentNames = fragmentNames == null ? Collections.emptySet() : fragmentNames;
        this.serverNames = serverNames == null ? Collections.emptySet() : serverNames;
        this.internalValues = internalValues;
        this.internalServerNames = internalServerNames;
        this.fragmentValues = new HashMap<>(this.values);
        for (String name : this.fragmentNames) {
            this.fragmentValues.put(name, rawValues == null ? null : rawValues.get(name));
        }
    }

    /**
     * 解析 SQL 模板
     *
     * @param template      SQL 模板，含 ${参数名}
     * @param jdbcUrl       JDBC URL，用于判断方言：MySQL 系、PostgreSQL 系
     * @param values        参数值，校验脚本的替换值已写入；可为 null
     * @param rawValues     校验前的参数原始值，SQL 片段里的占位符使用；可为 null
     * @param fragmentNames SQL 片段参数的参数名（类型声明为 sql 且值由校验脚本返回）；可为 null
     * @return 绑定参数后的 SQL
     */
    public static BoundSql parse(String template, String jdbcUrl, Map<String, Object> values,
                                 Map<String, Object> rawValues, Set<String> fragmentNames) {
        return parse(template, jdbcUrl, values, rawValues, fragmentNames, null);
    }

    /**
     * 解析 SQL 模板
     *
     * @param serverNames 服务端参数（登录用户变量）的参数名：引号外原样绑定；字符串只由它一个占位符组成且值为 null 时写成 NULL；可为 null
     * @see #parse(String, String, Map, Map, Set)
     */
    public static BoundSql parse(String template, String jdbcUrl, Map<String, Object> values,
                                 Map<String, Object> rawValues, Set<String> fragmentNames, Set<String> serverNames) {
        // JDBC URL 在入口去一次首尾空白，之后 MySQL、PostgreSQL、SQL Server 等方言判断都读这个值
        String url = StrUtil.trim(jdbcUrl);
        // 含 MyBatis 动态标签、#{参数} 时先展开（见类注释的 8），得到只含 ${占位符} 的 SQL 和内部占位符的值；否则原样
        String text = StrUtil.nullToEmpty(template);
        Map<String, Object> internalValues = Collections.emptyMap();
        Set<String> internalServerNames = Collections.emptySet();
        if (AjSqlXmlTemplate.isXmlTemplate(text, url)) {
            AjSqlXmlTemplate.Result xml = AjSqlXmlTemplate.expand(text, url, values, serverNames);
            text = xml.getSql();
            internalValues = xml.getInternalValues();
            internalServerNames = xml.getInternalServerNames();
        }
        // 第一行是 --#dynamic 时按动态 SQL 解析，从它的下一行开始；否则同原来整段解析
        Matcher header = DYNAMIC_HEADER.matcher(text);
        boolean dynamic = header.lookingAt();
        if (dynamic && text.indexOf(IN_LIST_MARK) >= 0) { // 标记字符用于待定的 in 列表，见 resolveInLists
            throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, "动态 SQL 里不能有 NUL 字符");
        }
        AjSqlTemplate parser = new AjSqlTemplate(url, values, rawValues, fragmentNames, serverNames, dynamic,
                internalValues, internalServerNames);
        Directive unmatched = parser.append(text, dynamic ? header.end() : 0, true);
        if (unmatched != null) { // 顶层出现 --#elseif、--#else、--#end：前面没有对应的 --#if、--#for
            throw exception(AJ_DATA_SET_SQL_DYNAMIC_INVALID, DIRECTIVE_PREFIX + unmatched.keyword + " 前面没有对应的 --#if 或 --#for");
        }
        parser.resolveInLists();
        return parser.build(parser.sql.toString());
    }

    /**
     * 是否 MySQL 系（MySQL、MariaDB）的 JDBC URL：双引号是字符串、反斜杠是转义符、# 开始注释
     */
    static boolean isMysql(String jdbcUrl) {
        return StrUtil.startWithAnyIgnoreCase(jdbcUrl, "jdbc:mysql:", "jdbc:mariadb:");
    }

    /**
     * 是否 PostgreSQL 系（PostgreSQL、openGauss、人大金仓、瀚高、GaussDB 原生驱动）的 JDBC URL，见类注释的 6
     */
    static boolean isPostgresql(String jdbcUrl) {
        return StrUtil.startWithAnyIgnoreCase(jdbcUrl, "jdbc:postgresql:", "jdbc:opengauss:", "jdbc:kingbase8:",
                "jdbc:highgo:", "jdbc:gaussdb:");
    }

    /**
     * 是否 SQL Server（微软驱动、jTDS）的 JDBC URL：单独的 CR 也结束 -- 行注释
     */
    static boolean isSqlServer(String jdbcUrl) {
        return StrUtil.startWithAnyIgnoreCase(jdbcUrl, "jdbc:sqlserver:", "jdbc:jtds:sqlserver:");
    }

    /**
     * 从 start 开始的字符串、带引号的标识符或注释的结束位置，供 {@link AjSqlXmlTemplate} 区分 SQL 可执行结构与其中的文字。
     * 边界同 {@link #append}：单引号字符串（两个引号转义一个；MySQL 系、PostgreSQL 系的 E'…' 另认反斜杠转义；
     * 里面的 ${…} 整体跳过，同 appendString）、
     * MySQL 系的双引号字符串、其他数据库的双引号标识符、反引号标识符、-- 行注释（SQL Server 单独的 CR 也结束）、
     * MySQL 系的 # 注释、块注释。另认 SQL Server 的 [标识符]（]] 转义一个 ]），PostgreSQL 系的美元引用 $$…$$、$tag$…$tag$
     * （同动态 SQL 的 {@link #dollarTag}；这里的绑定只在动态 SQL 里区分美元引用，其余两种只在识别动态标签时跳过）
     *
     * @return 结束后的位置（没有闭合时为末尾）；start 处不是字符串、标识符、注释时返回 -1
     */
    static int skipQuotedOrComment(String text, int start, boolean mysql, boolean sqlServer, boolean postgresql) {
        char c = text.charAt(start);
        if (c == '$' && postgresql) {
            String tag = dollarTag(text, start);
            if (tag != null) {
                return dollarQuotedEnd(text, start, tag);
            }
        }
        if (c == '\'' || (c == '"' && mysql)) {
            return stringEnd(text, start, mysql || isEscapeString(text, start, postgresql));
        }
        if (c == '"' || c == '`') {
            return identifierEnd(text, start, c);
        }
        if (c == '[' && sqlServer) {
            return identifierEnd(text, start, ']');
        }
        if (c == '-' && text.startsWith("--", start)) {
            return sqlServer ? lineCommentEnd(text, start) : commentEnd(text, start, "\n", 1);
        }
        if (c == '#' && mysql) {
            return commentEnd(text, start, "\n", 1);
        }
        if (c == '/' && text.startsWith("/*", start)) {
            return commentEnd(text, start, "*/", 2);
        }
        return -1;
    }

    /**
     * 字符串的结束位置，同 {@link #appendString} 的扫描：两个引号转义一个，${…} 整体跳过；没有闭合时为末尾
     *
     * @param backslash 反斜杠是否转义下一个字符：MySQL 系的字符串、PostgreSQL 系的 E'…'（见 {@link #isEscapeString}）
     */
    private static int stringEnd(String text, int start, boolean backslash) {
        char quote = text.charAt(start);
        int i = start + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == quote) {
                if (i + 1 < text.length() && text.charAt(i + 1) == quote) {
                    i += 2;
                    continue;
                }
                return i + 1;
            }
            if (c == '\\' && backslash && i + 1 < text.length()) {
                i += 2;
                continue;
            }
            if (text.startsWith(PLACEHOLDER_PREFIX, i)) {
                int end = text.indexOf(PLACEHOLDER_SUFFIX, i + PLACEHOLDER_PREFIX.length());
                if (end >= 0) {
                    i = end + 1;
                    continue;
                }
            }
            i++;
        }
        return text.length();
    }

    /**
     * 带引号的标识符的结束位置：到结束引号（含）为止，两个结束引号转义一个（如 "a""b"、[a]]b]）；没有时为末尾
     */
    private static int identifierEnd(String text, int start, char closeQuote) {
        int i = start + 1;
        while (true) {
            int end = text.indexOf(closeQuote, i);
            if (end < 0) {
                return text.length();
            }
            if (end + 1 < text.length() && text.charAt(end + 1) == closeQuote) {
                i = end + 2;
                continue;
            }
            return end + 1;
        }
    }

    /**
     * 注释的结束位置：到结束标记（含）为止，没有时为末尾
     */
    private static int commentEnd(String text, int start, String endMark, int startLength) {
        int end = text.indexOf(endMark, start + startLength);
        return end < 0 ? text.length() : end + endMark.length();
    }

    /**
     * SQL Server 的 -- 行注释的结束位置：到 CR 或 LF（含）为止，没有换行时为末尾
     */
    private static int lineCommentEnd(String text, int start) {
        int stop = start + 2;
        while (stop < text.length() && text.charAt(stop) != '\r' && text.charAt(stop) != '\n') {
            stop++;
        }
        return Math.min(stop + 1, text.length());
    }

    /**
     * 在绑定好的 SQL 前后加上固定文本，参数不变；用于分页的 count 子查询、limit
     */
    public static BoundSql wrap(BoundSql boundSql, String prefix, String suffix) {
        return replaceSql(boundSql, prefix + boundSql.getSql() + suffix);
    }

    /**
     * 换成另一段 SQL 文本，绑定值不变；调用方保证新文本里 ? 的个数、先后与原来一致
     * （只删改原文中不含 ? 的部分、加固定文本，如 SQL Server 分页去掉末尾分号、在 CTE 与主查询之间插入 count）
     */
    public static BoundSql replaceSql(BoundSql boundSql, String sql) {
        return new BoundSql(CONFIGURATION, sql, boundSql.getParameterMappings(), boundSql.getParameterObject());
    }

    /**
     * 按宿主 MyBatis Plus 的分页方言给绑定好的 SQL 加分页：偏移量、条数作为绑定值追加在原有绑定值之后，
     * 两者的先后由方言决定（如 PostgreSQL 的 LIMIT ? OFFSET ? 先条数、Oracle 12c 的 OFFSET ? ROWS FETCH NEXT ? ROWS ONLY 先偏移量）
     *
     * @param boundSql 绑定好的 SQL
     * @param dialect  分页方言
     * @param offset   跳过的行数
     * @param limit    每页条数
     * @return 分页后的 SQL
     */
    @SuppressWarnings("unchecked")
    public static BoundSql paginate(BoundSql boundSql, IDialect dialect, long offset, long limit) {
        // 换行隔开：语句末尾若是行注释，不会吞掉方言追加的分页子句
        DialectModel model = dialect.buildPaginationSql(boundSql.getSql() + "\n", offset, limit);
        List<ParameterMapping> mappings = new ArrayList<>(boundSql.getParameterMappings());
        Map<String, Object> parameter = new HashMap<>((Map<String, Object>) boundSql.getParameterObject());
        model.consumers(mappings, CONFIGURATION, parameter);
        return new BoundSql(CONFIGURATION, model.getDialectSql(), mappings, parameter);
    }

    /**
     * 按顺序取出绑定值，用于日志、测试
     */
    @SuppressWarnings("unchecked")
    public static List<Object> getArgs(BoundSql boundSql) {
        Map<String, Object> parameter = (Map<String, Object>) boundSql.getParameterObject();
        List<Object> list = new ArrayList<>(boundSql.getParameterMappings().size());
        for (ParameterMapping mapping : boundSql.getParameterMappings()) {
            list.add(parameter.get(mapping.getProperty()));
        }
        return list;
    }

    /**
     * 把绑定值设置到 PreparedStatement，按 {@link ParameterMapping} 的 TypeHandler 设置；
     * JdbcType 为 OTHER 的字符串（PostgreSQL 系的字符串字面量）按未指定类型设置
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void bind(PreparedStatement statement, BoundSql boundSql) throws SQLException {
        Map<String, Object> parameter = (Map<String, Object>) boundSql.getParameterObject();
        List<ParameterMapping> mappings = boundSql.getParameterMappings();
        for (int i = 0; i < mappings.size(); i++) {
            ParameterMapping mapping = mappings.get(i);
            Object value = parameter.get(mapping.getProperty());
            if (mapping.getJdbcType() == JdbcType.OTHER && value instanceof String) {
                statement.setObject(i + 1, value, Types.OTHER);
                continue;
            }
            try {
                ((org.apache.ibatis.type.TypeHandler) mapping.getTypeHandler()).setParameter(statement, i + 1,
                        value, mapping.getJdbcType());
            } catch (RuntimeException ex) { // TypeHandler 把 SQLException 包成 TypeException，还原成 SQLException 交给调用方统一处理
                Throwable cause = ex.getCause();
                if (cause instanceof SQLException) {
                    throw (SQLException) cause;
                }
                throw new SQLException("第 " + (i + 1) + " 个参数绑定失败", ex);
            }
        }
    }

    /**
     * 按 {@link #args} 构建 BoundSql：参数名 p1、p2…，按值的类型取 TypeHandler；PostgreSQL 系的字符串字面量标记为 OTHER
     */
    private BoundSql build(String text) {
        List<ParameterMapping> mappings = new ArrayList<>(args.size());
        Map<String, Object> parameter = new HashMap<>();
        for (int i = 0; i < args.size(); i++) {
            String property = "p" + (i + 1);
            Object value = args.get(i);
            boolean literal = value instanceof StringLiteral;
            if (literal) {
                value = ((StringLiteral) value).value;
            }
            ParameterMapping.Builder builder = new ParameterMapping.Builder(CONFIGURATION, property, value.getClass());
            if (literal && postgresql) {
                builder.jdbcType(JdbcType.OTHER);
            }
            mappings.add(builder.build());
            parameter.put(property, value);
        }
        return new BoundSql(CONFIGURATION, text, mappings, parameter);
    }

    // ========== 解析 ==========

    /**
     * 解析一段 SQL，结果追加到 {@link #sql}、{@link #args}
     *
     * @param text     SQL 模板或 SQL 片段
     * @param start    开始解析的位置
     * @param topLevel 是否 SQL 模板本身：SQL 片段里的占位符不再按片段展开，--# 也不是指令
     * @return 动态 SQL 遇到的 --#elseif、--#else、--#end，交给所在的 --#if、--#for 处理；解析到末尾时为 null
     */
    private Directive append(String text, int start, boolean topLevel) {
        int i = start;
        int length = text.length();
        while (i < length) {
            char c = text.charAt(i);
            if (c == '\'' || (c == '"' && mysql)) { // 字符串
                i = appendString(text, i, topLevel);
            } else if (c == '"' || c == '`') { // 标识符
                i = appendIdentifier(text, i);
            } else if (c == '$' && dynamic && topLevel && postgresql && dollarTag(text, i) != null) { // 美元引用，见类注释的 7
                i = appendDollarQuoted(text, i, dollarTag(text, i));
            } else if (c == '-' && dynamic && topLevel && text.startsWith(DIRECTIVE_PREFIX, i)) { // 动态 SQL 指令，见类注释的 7
                Directive directive = readDirective(text, i);
                if (directive.isBranchEnd()) {
                    return directive;
                }
                i = DIRECTIVE_IF.equals(directive.keyword) ? appendIf(text, directive) : appendFor(text, directive);
            } else if (c == '-' && text.startsWith("--", i) && sqlServer) { // 注释：原样保留
                i = appendLineComment(text, i);
            } else if ((c == '-' && text.startsWith("--", i)) || (c == '#' && mysql)) {
                i = appendComment(text, i, "\n", 1);
            } else if (c == '/' && text.startsWith("/*", i)) {
                i = appendComment(text, i, "*/", 2);
            } else if (text.startsWith(PLACEHOLDER_PREFIX, i)) { // 引号外的占位符
                int end = placeholderEnd(text, i);
                String name = text.substring(i + 2, end);
                appendBare(name, topLevel, text, end + 1);
                i = end + 1;
            } else {
                sql.append(c);
                i++;
            }
        }
        return null;
    }

    // ========== 动态 SQL ==========

    /**
     * PostgreSQL 系的美元引用开始标记 $tag$（tag 可为空，同不加引号的标识符，不能以数字开头）；不是时为 null。
     * 前面紧挨着标识符的字符（如 a$b$）、$1（位置参数）、${（占位符）都不是
     *
     * @param start $ 的位置
     */
    private static String dollarTag(String text, int start) {
        if (start > 0 && isIdentifierChar(text.charAt(start - 1))) {
            return null;
        }
        int i = start + 1;
        while (i < text.length() && (Character.isLetter(text.charAt(i)) || text.charAt(i) == '_'
                || (i > start + 1 && Character.isDigit(text.charAt(i))))) {
            i++;
        }
        return i < text.length() && text.charAt(i) == '$' ? text.substring(start, i + 1) : null;
    }

    /**
     * 美元引用：到同样的结束标记（含）为止原样追加，里面的引号、注释、--# 都只是文本；没有结束标记时追加到末尾，交给数据库报错。
     * 里面不能写占位符：驱动不会把美元引用里的 ? 当作参数，绑定不上
     *
     * @return 美元引用结束后的位置
     */
    private int appendDollarQuoted(String text, int start, String tag) {
        int stop = dollarQuotedEnd(text, start, tag);
        String quoted = text.substring(start, stop);
        if (quoted.contains(PLACEHOLDER_PREFIX)) {
            throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, "美元引用 " + tag + " 里的参数不能绑定，请写在美元引用之外");
        }
        sql.append(quoted);
        return stop;
    }

    /**
     * 美元引用的结束位置：到同样的结束标记（含）为止，没有时为末尾
     */
    private static int dollarQuotedEnd(String text, int start, String tag) {
        int end = text.indexOf(tag, start + tag.length());
        return end < 0 ? text.length() : end + tag.length();
    }

    /**
     * 读取一条指令：从 --# 到行尾。指令独占一行时，已追加的缩进去掉，指令后的换行一并跳过，执行的 SQL 不留空行；
     * 与 SQL 写在同一行时（如 and a = 1 --#end）只去掉指令本身
     *
     * @param start --# 的位置
     */
    private Directive readDirective(String text, int start) {
        // 1. 指令到行尾为止
        int end = start;
        while (end < text.length() && text.charAt(end) != '\r' && text.charAt(end) != '\n') {
            end++;
        }
        String body = text.substring(start + DIRECTIVE_PREFIX.length(), end).trim();
        // 2. 独占一行：去掉缩进、跳过换行
        int lineStart = sql.length();
        while (lineStart > 0 && (sql.charAt(lineStart - 1) == ' ' || sql.charAt(lineStart - 1) == '\t')) {
            lineStart--;
        }
        if (lineStart == 0 || sql.charAt(lineStart - 1) == '\n' || sql.charAt(lineStart - 1) == '\r') {
            sql.setLength(lineStart);
            if (text.startsWith("\r\n", end)) {
                end += 2;
            } else if (end < text.length()) {
                end++;
            }
        }
        // 3. 解析指令
        Matcher matcher = IF_DIRECTIVE.matcher(body);
        if (matcher.matches()) {
            return new Directive(matcher.group(1).toLowerCase(Locale.ROOT), matcher.group(3), !matcher.group(2).isEmpty(),
                    null, null, end);
        }
        matcher = FOR_DIRECTIVE.matcher(body);
        if (matcher.matches()) {
            String join = matcher.group(3) == null ? null : matcher.group(3).replaceAll("\\s+", " ");
            return new Directive(DIRECTIVE_FOR, matcher.group(2), false, matcher.group(1), join, end);
        }
        if (DIRECTIVE_ELSE.equalsIgnoreCase(body) || DIRECTIVE_END.equalsIgnoreCase(body)) {
            return new Directive(body.toLowerCase(Locale.ROOT), null, false, null, null, end);
        }
        throw exception(AJ_DATA_SET_SQL_DYNAMIC_INVALID, "无法识别 " + DIRECTIVE_PREFIX + body
                + "，支持 --#if、--#elseif、--#else、--#end、--#for 变量名 in 参数名 [join 分隔符]");
    }

    /**
     * --#if：依次判断 --#if、--#elseif，保留第一个成立的分支，都不成立时保留 --#else。
     * 每个分支都解析一遍，不成立的分支解析后丢弃，见类注释的 7
     *
     * @param directive --#if 指令
     * @return 对应的 --#end 之后的位置
     */
    private int appendIf(String text, Directive directive) {
        boolean matched = false;
        Directive branch = directive;
        while (true) {
            // 1. 解析分支，直到下一个 --#elseif、--#else、--#end
            // 所在的内容不保留时（外层分支不成立、空列表的循环体）不判断条件，只检查结构
            boolean active = !discarding && !matched && (DIRECTIVE_ELSE.equals(branch.keyword)
                    || hasValue(valueOf(branch.name, true)) != branch.negate);
            int sqlMark = sql.length();
            int argMark = args.size();
            boolean outerDiscarding = discarding;
            discarding = outerDiscarding || !active;
            Directive next = append(text, branch.end, true);
            discarding = outerDiscarding;
            if (next == null) {
                throw exception(AJ_DATA_SET_SQL_DYNAMIC_INVALID, "--#if " + directive.name + " 没有对应的 --#end");
            }
            // 2. 不成立的分支丢弃
            if (!active) {
                truncate(sqlMark, argMark);
            }
            matched |= active;
            // 3. 下一个分支
            if (DIRECTIVE_END.equals(next.keyword)) {
                return next.end;
            }
            if (DIRECTIVE_ELSE.equals(branch.keyword)) {
                throw exception(AJ_DATA_SET_SQL_DYNAMIC_INVALID, "--#else 之后只能是 --#end");
            }
            branch = next;
        }
    }

    /**
     * --#for：按列表的每一项重复解析循环体，两次之间写入分隔符；列表为空、或循环本身在不保留的内容里时，
     * 只解析一遍（找到 --#end、检查结构），结果丢弃，见类注释的 7
     *
     * @param directive --#for 指令
     * @return 对应的 --#end 之后的位置
     */
    private int appendFor(String text, Directive directive) {
        boolean server = isServerName(directive.name, true);
        List<Object> items = discarding ? Collections.emptyList() : toLoopItems(valueOf(directive.name, true), server);
        LoopItem outer = loopItems.get(directive.var); // 嵌套循环用了同名变量：结束后还原
        boolean outerDiscarding = discarding;
        discarding = outerDiscarding || items.isEmpty();
        int end = directive.end;
        boolean written = false; // 是否已写入过非空的循环体：之后的循环体前面要加分隔符
        for (int i = 0; i < Math.max(items.size(), 1); i++) {
            // 1. 解析循环体，直到 --#end
            int sqlMark = sql.length();
            int argMark = args.size();
            loopItems.put(directive.var, new LoopItem(items.isEmpty() ? null : items.get(i), server));
            Directive next = append(text, directive.end, true);
            if (next == null || !DIRECTIVE_END.equals(next.keyword)) {
                throw exception(AJ_DATA_SET_SQL_DYNAMIC_INVALID, "--#for " + directive.var + " 需要以 --#end 结束"
                        + (next == null ? "" : "，循环体里不能直接写 --#" + next.keyword));
            }
            end = next.end;
            // 2. 列表为空：解析结果丢弃
            if (items.isEmpty()) {
                truncate(sqlMark, argMark);
                continue;
            }
            // 3. 有分隔符时：只有空白的循环体（如里面的 --#if 不成立）跳过；之后的循环体把行首缩进换成分隔符
            if (directive.join == null) {
                continue;
            }
            int contentStart = sqlMark;
            while (contentStart < sql.length() && Character.isWhitespace(sql.charAt(contentStart))) {
                contentStart++;
            }
            if (contentStart == sql.length()) {
                truncate(sqlMark, argMark);
                continue;
            }
            if (written) {
                sql.replace(sqlMark, contentStart, " " + directive.join + " ");
            }
            written = true;
        }
        discarding = outerDiscarding;
        if (outer != null) {
            loopItems.put(directive.var, outer);
        } else {
            loopItems.remove(directive.var);
        }
        return end;
    }

    /**
     * 丢弃标记之后追加的 SQL 和绑定值
     */
    private void truncate(int sqlMark, int argMark) {
        sql.setLength(sqlMark);
        args.subList(argMark, args.size()).clear();
    }

    /**
     * 占位符、指令里的名称对应的值：SQL 模板里循环变量优先，其次是参数值；SQL 片段里取片段使用的参数值
     */
    private Object valueOf(String name, boolean topLevel) {
        if (!topLevel) {
            return fragmentValues.get(name);
        }
        LoopItem item = loopItems.get(name);
        return item != null ? item.value : values.get(name);
    }

    /**
     * 是否按服务端参数绑定：循环变量取所循环列表的参数，其余按 {@link #serverNames}
     */
    private boolean isServerName(String name, boolean topLevel) {
        LoopItem item = topLevel ? loopItems.get(name) : null;
        return item != null ? item.server : serverNames.contains(name);
    }

    /**
     * 是否 MyBatis 动态标签展开生成的内部占位符（见类注释的 8）：只认 SQL 模板本身，SQL 片段里同名的占位符仍是调用方参数
     */
    private boolean isInternalName(String name, boolean topLevel) {
        return topLevel && internalValues.containsKey(name);
    }

    /**
     * 占位符的值：内部占位符取 {@link #internalValues}，其余同 {@link #valueOf}
     */
    private Object placeholderValue(String name, boolean topLevel) {
        return isInternalName(name, topLevel) ? internalValues.get(name) : valueOf(name, topLevel);
    }

    /**
     * 占位符是否按服务端参数绑定：内部占位符按 {@link #internalServerNames}，其余同 {@link #isServerName}
     */
    private boolean isServerPlaceholder(String name, boolean topLevel) {
        return isInternalName(name, topLevel) ? internalServerNames.contains(name) : isServerName(name, topLevel);
    }

    /**
     * 是否有值：不为 null、不是空白字符串、不是空集合或空数组；0、false 算有值。
     * 循环项是带引号的字符串（{@link StringLiteral}）时按引号里的内容判断，'' 没有值
     */
    private static boolean hasValue(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof CharSequence || value instanceof StringLiteral) {
            return StrUtil.isNotBlank(value.toString());
        }
        if (value instanceof Collection) {
            return !((Collection<?>) value).isEmpty();
        }
        if (ArrayUtil.isArray(value)) {
            return ArrayUtil.length(value) > 0;
        }
        return true;
    }

    /**
     * 循环的列表：没有值时为空；集合、数组按元素；字符串按 {@link #splitList} 拆分（服务端参数不拆分）；其他单个值为一项
     */
    private static List<Object> toLoopItems(Object value, boolean server) {
        if (!hasValue(value)) {
            return Collections.emptyList();
        }
        if (value instanceof Collection) {
            return new ArrayList<>((Collection<?>) value);
        }
        if (ArrayUtil.isArray(value)) {
            return Arrays.asList(ArrayUtil.wrap(value));
        }
        if (value instanceof CharSequence && !server) {
            return splitList(value.toString());
        }
        return Collections.singletonList(value);
    }

    /**
     * 逗号分隔的字符串拆成列表（同源文本替换的列表写法），in (${ids}) 与 --#for 共用：元素去掉首尾空白；
     * 两侧带单引号的元素是字符串字面量（{@link StringLiteral}），去掉引号、两个单引号还原成一个，按字符串绑定（'007' 保留前导零）；
     * 其余元素是原样的字符串，由使用的位置决定怎么绑定（引号外数字串按数字）
     */
    private static List<Object> splitList(String text) {
        List<Object> items = new ArrayList<>();
        for (String item : StrUtil.split(text, ',')) {
            item = item.trim();
            if (item.length() >= 2 && item.startsWith("'") && item.endsWith("'")) {
                items.add(new StringLiteral(item.substring(1, item.length() - 1).replace("''", "'")));
            } else {
                items.add(item);
            }
        }
        return items;
    }

    /**
     * 确定动态 SQL 里待定的 in 列表（见 {@link #appendBare} 的 3）：in ( 与 ${ids} 之间、或 ${ids} 与 ) 之间有指令时，
     * 解析到占位符时还不知道它是不是 in 括号里的唯一元素，先写入标记 {@link #IN_LIST_MARK}；整段解析完后按最终的 SQL 判断，
     * 标记后紧跟右括号时同 in 列表按逗号拆成多个值，否则同单个值。标记与绑定值同时写入、同时丢弃，先后一一对应
     */
    private void resolveInLists() {
        if (!dynamic) {
            return;
        }
        // 一遍拼出替换后的 SQL：标记之后的判断看原 SQL，后面尚未替换的标记同原来仍是标记字符
        List<Object> resolved = new ArrayList<>(args.size());
        StringBuilder result = null;
        int from = 0;
        for (Object arg : args) {
            if (!(arg instanceof InListCandidate)) {
                resolved.add(arg);
                continue;
            }
            InListCandidate candidate = (InListCandidate) arg;
            int mark = sql.indexOf(String.valueOf(IN_LIST_MARK), from);
            boolean inList = isInListSuffix(sql, mark + 1);
            if (result == null) {
                result = new StringBuilder(sql.length());
            }
            result.append(sql, from, mark)
                    .append(listText(inList ? candidate.items : Collections.singletonList(candidate.value), resolved));
            from = mark + 1;
        }
        if (result != null) {
            result.append(sql, from, sql.length());
            sql.setLength(0);
            sql.append(result);
        }
        args.clear();
        args.addAll(resolved);
    }

    /**
     * 动态 SQL 指令，见类注释的 7
     */
    private static final class Directive {

        /**
         * 指令：if、elseif、else、end、for
         */
        private final String keyword;
        /**
         * if、elseif 判断的名称；for 循环的列表参数名
         */
        private final String name;
        /**
         * if、elseif 是否写了 !：没有值时成立
         */
        private final boolean negate;
        /**
         * for 的循环变量名
         */
        private final String var;
        /**
         * for 的分隔符，没有时为 null
         */
        private final String join;
        /**
         * 指令之后的位置：指令独占一行时含换行
         */
        private final int end;

        private Directive(String keyword, String name, boolean negate, String var, String join, int end) {
            this.keyword = keyword;
            this.name = name;
            this.negate = negate;
            this.var = var;
            this.join = join;
            this.end = end;
        }

        /**
         * 是否结束当前分支或循环体：elseif、else、end
         */
        private boolean isBranchEnd() {
            return DIRECTIVE_ELSEIF.equals(keyword) || DIRECTIVE_ELSE.equals(keyword) || DIRECTIVE_END.equals(keyword);
        }

    }

    /**
     * 循环的当前项
     */
    private static final class LoopItem {

        /**
         * 当前项的值
         */
        private final Object value;
        /**
         * 所循环的列表是否服务端参数：是时当前项按服务端参数绑定
         */
        private final boolean server;

        private LoopItem(Object value, boolean server) {
            this.value = value;
            this.server = server;
        }

    }

    /**
     * SQL Server 的 -- 行注释：原样追加到 CR 或 LF（含）为止，单独的 CR 也结束行注释（同 SQL Server、Druid）；
     * CRLF 的 LF 随后按普通字符追加。没有换行时追加到末尾。其他方言（如 MySQL 把单独的 CR 仍当作注释内容）只认 LF
     *
     * @return 注释结束后的位置
     */
    private int appendLineComment(String text, int start) {
        int stop = lineCommentEnd(text, start);
        sql.append(text, start, stop);
        return stop;
    }

    /**
     * 注释：原样追加到结束标记（含）为止；没有结束标记时追加到末尾
     *
     * @param startLength 开始标记的长度，从它之后查找结束标记
     * @return 注释结束后的位置
     */
    private int appendComment(String text, int start, String endMark, int startLength) {
        int stop = commentEnd(text, start, endMark, startLength);
        sql.append(text, start, stop);
        return stop;
    }

    /**
     * 占位符的结束位置，即 } 的下标；没有闭合时同源报参数替换不完整
     */
    private static int placeholderEnd(String text, int start) {
        int end = text.indexOf(PLACEHOLDER_SUFFIX, start + PLACEHOLDER_PREFIX.length());
        if (end < 0) {
            throw exception(AJ_DATA_SET_PARAM_INCOMPLETE);
        }
        String name = text.substring(start + PLACEHOLDER_PREFIX.length(), end);
        if (name.contains(PLACEHOLDER_PREFIX)) { // 嵌套占位符
            throw exception(AJ_DATA_SET_PARAM_INCOMPLETE);
        }
        return end;
    }

    /**
     * 字符串：不含占位符时原样追加；含占位符时整个字符串换成一个 ?，绑定替换后的内容
     *
     * @return 字符串结束后的位置
     */
    private int appendString(String text, int start, boolean topLevel) {
        char quote = text.charAt(start);
        // PostgreSQL 系的 E'…'：反斜杠转义下一个字符，同 MySQL 系的字符串
        boolean escapeString = isEscapeString(text, start, postgresql);
        boolean backslash = mysql || escapeString;
        StringBuilder content = new StringBuilder();
        boolean hasPlaceholder = false;
        boolean backslashEscape = false;
        // 字符串只由一个占位符组成时，它的参数名：出现其他文字或第二个占位符时 otherText 为 true
        String soleName = null;
        boolean otherText = false;
        int i = start + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == quote) {
                if (i + 1 < text.length() && text.charAt(i + 1) == quote) { // 两个引号转义一个引号
                    content.append(quote);
                    otherText = true;
                    i += 2;
                    continue;
                }
                // 字符串结束
                if (hasPlaceholder && backslashEscape) {
                    throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, escapeString ? "含参数的 E'…' 字符串里不能有反斜杠转义"
                            : "含参数的字符串里不能有 \\% \\_ 以外的反斜杠转义");
                }
                if (hasPlaceholder && !otherText && !discarding && isServerPlaceholder(soleName, topLevel)
                        && placeholderValue(soleName, topLevel) == null) {
                    // 服务端参数为 null：见类注释的 1。字符串的前缀一并换成 NULL，不留下 NNULL、ENULL；
                    // 与前后的关键字、列名之间补空格，如 then'${loginUsername}' 不写成 thenNULL
                    if (isStringPrefix(text, start)) {
                        sql.setLength(sql.length() - 1);
                    }
                    if (sql.length() > 0 && isIdentifierChar(sql.charAt(sql.length() - 1))) {
                        sql.append(' ');
                    }
                    sql.append("NULL");
                    if (i + 1 < text.length() && isIdentifierChar(text.charAt(i + 1))) {
                        sql.append(' ');
                    }
                } else if (hasPlaceholder) {
                    if (escapeString) { // E'…' 的 E 前缀一并去掉，不留下数据库无法执行的 E?
                        sql.setLength(sql.length() - 1);
                    }
                    sql.append('?');
                    args.add(new StringLiteral(content.toString()));
                } else {
                    sql.append(text, start, i + 1);
                }
                return i + 1;
            }
            if (c == '\\' && backslash && i + 1 < text.length()) { // MySQL、PostgreSQL E'…' 的反斜杠转义
                char next = text.charAt(i + 1);
                // \% \_ 在 MySQL 里保留反斜杠，绑定值同样保留；其余转义换成绑定值时含义会变，含参数时报错。
                // E'…' 的任何反斜杠转义都会被数据库处理（E'\%' 是 %），含参数时都报错
                backslashEscape |= escapeString || (next != '%' && next != '_');
                content.append(c).append(next);
                otherText = true;
                i += 2;
                continue;
            }
            if (text.startsWith(PLACEHOLDER_PREFIX, i)) {
                int end = placeholderEnd(text, i);
                String name = text.substring(i + 2, end);
                if (!discarding) { // 动态 SQL 不保留的内容：结果会丢弃，只检查占位符闭合，不取值
                    content.append(placeholderValue(name, topLevel)); // 同源：null 拼入 "null"
                }
                otherText |= hasPlaceholder; // 第二个占位符
                soleName = name;
                hasPlaceholder = true;
                i = end + 1;
                continue;
            }
            content.append(c);
            otherText = true;
            i++;
        }
        // 没有闭合的字符串：不含占位符时原样交给数据库报错；含占位符时无法确定字符串范围
        if (hasPlaceholder) {
            throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, "引号没有闭合");
        }
        sql.append(text, start, text.length());
        return text.length();
    }

    /**
     * 字符串前是否紧挨着前缀：N'…'（国家字符集字符串），PostgreSQL 系的 E'…'（转义字符串），大小写均可；
     * 前缀前面不能是标识符的字符，如 THEN'…' 的 N 不是前缀
     *
     * @param quoteIndex 字符串开始的引号的下标
     */
    private boolean isStringPrefix(String text, int quoteIndex) {
        return hasStringPrefix(text, quoteIndex, 'N') || isEscapeString(text, quoteIndex, postgresql);
    }

    /**
     * 是否 PostgreSQL 系的转义字符串 E'…'（大小写均可）：里面的反斜杠转义下一个字符（如 E'it\'s'），
     * 同 standard_conforming_strings 下 PostgreSQL 的词法。前缀前面不能是标识符的字符，如 LIKE'C:\' 的 E 不是前缀
     *
     * @param quoteIndex 字符串开始的引号的下标
     */
    private static boolean isEscapeString(String text, int quoteIndex, boolean postgresql) {
        return postgresql && hasStringPrefix(text, quoteIndex, 'E');
    }

    /**
     * 单引号前是否紧挨着完整的字符串前缀 prefix（大小写均可）：前缀前面是开头或不是标识符的字符
     */
    private static boolean hasStringPrefix(String text, int quoteIndex, char prefix) {
        if (quoteIndex == 0 || text.charAt(quoteIndex) != '\''
                || Character.toUpperCase(text.charAt(quoteIndex - 1)) != prefix) {
            return false;
        }
        return quoteIndex == 1 || !isIdentifierChar(text.charAt(quoteIndex - 2));
    }

    private static boolean isIdentifierChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /**
     * 标识符：原样追加；含占位符时报错，标识符位置不能绑定参数值
     */
    private int appendIdentifier(String text, int start) {
        int stop = identifierEnd(text, start, text.charAt(start));
        String identifier = text.substring(start, stop);
        if (identifier.contains(PLACEHOLDER_PREFIX)) {
            throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, "标识符 " + identifier + " 里的参数不能绑定，表名、列名不能由参数值决定");
        }
        sql.append(identifier);
        return stop;
    }

    /**
     * 引号外的占位符：SQL 片段、列表或单个值，见类注释的 2、3
     *
     * @param text  占位符所在的 SQL 模板或片段
     * @param after 占位符之后的位置，用于判断 in 列表；按位置判断，不复制之后的文本（长 SQL 的每个占位符都复制会重复分配）
     */
    private void appendBare(String name, boolean topLevel, String text, int after) {
        // 0. 动态 SQL 不保留的内容：结果会丢弃，不取值、不展开片段
        if (discarding) {
            return;
        }
        // 1. SQL 片段：作者声明、脚本返回的文本作为语句结构，片段里的占位符再按值绑定。
        // 循环变量、动态标签的内部占位符不是片段：即使与声明为 sql 的参数同名，也只按值绑定
        boolean internal = isInternalName(name, topLevel);
        if (topLevel && !internal && !loopItems.containsKey(name) && fragmentNames.contains(name)) {
            Object fragment = values.get(name);
            String fragmentText = fragment == null ? "" : fragment.toString();
            if (dynamic && fragmentText.indexOf(IN_LIST_MARK) >= 0) { // 标记字符用于待定的 in 列表，见 resolveInLists
                throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, "SQL 片段里不能有 NUL 字符");
            }
            append(fragmentText, 0, false);
            return;
        }
        Object value = placeholderValue(name, topLevel);
        // 服务端参数（登录用户变量）原样绑定，见类注释的 2；循环变量按所循环的列表
        boolean server = isServerPlaceholder(name, topLevel);
        // 2. 集合、数组：展开成多个值
        if (value instanceof Collection || ArrayUtil.isArray(value)) {
            List<Object> items = new ArrayList<>();
            for (Object item : value instanceof Collection ? (Collection<?>) value : Arrays.asList(ArrayUtil.wrap(value))) {
                items.add(server ? toServerValue(item) : toBareValue(item));
            }
            appendList(items);
            return;
        }
        // 3. in (${ids}) 的唯一元素：字符串按逗号拆分。动态 SQL 里后面先遇到指令时待定，整段解析完再判断，见 resolveInLists
        if (!server && value instanceof CharSequence && isInListPrefix(sql)) {
            List<Object> items = new ArrayList<>();
            for (Object item : splitList(value.toString())) {
                items.add(item instanceof StringLiteral ? item : toBareValue(item));
            }
            if (isInListSuffix(text, after)) {
                appendList(items);
                return;
            }
            if (dynamic && topLevel) {
                sql.append(IN_LIST_MARK);
                args.add(new InListCandidate(toBareValue(value), items));
                return;
            }
        }
        // 4. 单个值。--#for 从逗号分隔的字符串取出的带引号元素按字符串绑定，见 splitList
        if (value instanceof StringLiteral) {
            appendValue(value);
            return;
        }
        appendValue(server ? toServerValue(value) : toBareValue(value));
    }

    /**
     * in 列表的开头：已追加的 SQL 以 in ( 结尾（in 不区分大小写，前面不是标识符的字符，括号前后可有空白）。
     * 从末尾往前扫描，不随 SQL 变长而重新扫描整段
     */
    private static boolean isInListPrefix(CharSequence sql) {
        int i = skipSpaceBackward(sql, sql.length());
        if (i == 0 || sql.charAt(i - 1) != '(') {
            return false;
        }
        i = skipSpaceBackward(sql, i - 1);
        char in1 = i < 2 ? 0 : sql.charAt(i - 2);
        char in2 = i < 2 ? 0 : sql.charAt(i - 1);
        if ((in1 != 'i' && in1 != 'I') || (in2 != 'n' && in2 != 'N')) {
            return false;
        }
        if (i == 2) {
            return true;
        }
        char before = sql.charAt(i - 3);
        return !(before == '$' || before == '_' || (before < 128 && Character.isLetterOrDigit(before)));
    }

    /**
     * in 列表的结尾：from 开始（可有空白）是 )
     */
    private static boolean isInListSuffix(CharSequence text, int from) {
        int i = from;
        while (i < text.length() && isSpace(text.charAt(i))) {
            i++;
        }
        return i < text.length() && text.charAt(i) == ')';
    }

    /**
     * 从 end 往前跳过空白（见 {@link #isSpace}）
     *
     * @param text 文本
     * @param end  开始往前找的位置（不含）
     * @return 跳过空白后的位置：text[返回值 - 1] 是 end 之前最后一个非空白字符；全是空白时为 0
     */
    private static int skipSpaceBackward(CharSequence text, int end) {
        int i = end;
        while (i > 0 && isSpace(text.charAt(i - 1))) {
            i--;
        }
        return i;
    }

    /**
     * 空白：空格、制表符、换行等 ASCII 空白（同正则的 \s）
     */
    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == '\u000B';
    }

    /**
     * 列表：元素间用逗号分隔；空列表为 NULL，in (NULL) 不匹配任何行
     *
     * @param items 已转换好的值
     */
    private void appendList(List<Object> items) {
        sql.append(listText(items, args));
    }

    /**
     * 列表的 SQL 文本：元素间用逗号分隔，null 写 NULL、其余写 ? 并把值追加到 target；空列表为 NULL
     */
    private static String listText(List<Object> items, List<Object> target) {
        if (items.isEmpty()) {
            return "NULL";
        }
        StringBuilder text = new StringBuilder();
        for (Object item : items) {
            if (text.length() > 0) {
                text.append(", ");
            }
            if (item == null) {
                text.append("NULL");
                continue;
            }
            text.append('?');
            target.add(item);
        }
        return text.toString();
    }

    /**
     * 动态 SQL 里待定的 in 列表，见 {@link #resolveInLists()}
     */
    private static final class InListCandidate {

        /**
         * 不是唯一元素时的绑定值，同单个值
         */
        private final Object value;
        /**
         * 是唯一元素时的绑定值，同 in 列表按逗号拆分
         */
        private final List<Object> items;

        private InListCandidate(Object value, List<Object> items) {
            this.value = value;
            this.items = items;
        }

    }

    /**
     * 一个值：null 写 NULL 关键字（固定文本，不来自参数值），其余换成 ? 绑定
     */
    private void appendValue(Object value) {
        if (value == null) {
            sql.append("NULL");
            return;
        }
        sql.append('?');
        args.add(value);
    }

    /**
     * 字符串字面量换成的绑定值：PostgreSQL 系按未指定类型绑定，见类注释的 6
     */
    private static final class StringLiteral {

        /**
         * 字符串内容
         */
        private final String value;

        private StringLiteral(String value) {
            this.value = value;
        }

        /**
         * 字符串内容：--#for 的循环项写在引号里（如 '%${v}%'）时拼入的文本
         */
        @Override
        public String toString() {
            return value;
        }

    }

    /**
     * 引号外的绑定值：数字串转成数字（同源替换后是数字字面量），数字、布尔、null 原样，其余转成字符串
     */
    private static Object toBareValue(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        String text = value.toString();
        String trimmed = text.trim();
        if (!isNumber(trimmed)) {
            return text;
        }
        BigDecimal number = new BigDecimal(trimmed);
        if (number.scale() <= 0) {
            try {
                return number.longValueExact();
            } catch (ArithmeticException ignored) { // 超出 long 范围
            }
        }
        return number;
    }

    /**
     * 服务端参数的绑定值：数字、布尔、null 原样，其余转成字符串，不按数字串转换
     */
    private static Object toServerValue(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        return value.toString();
    }

    private static boolean isNumber(String text) {
        return NUMBER_PATTERN.matcher(text.trim()).matches();
    }

}
