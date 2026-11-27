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
import java.util.*;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_PARAM_INCOMPLETE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_TEMPLATE_INVALID;

/**
 * AJ 数据集 SQL 的参数绑定：把 ${参数名} 解析成 JDBC 的 ? 占位符，参数值只作为绑定值交给 PreparedStatement，不改变语句结构
 * （上游跟进 UP-01）。解析结果是 MyBatis 的 {@link BoundSql}，绑定使用它的 {@link ParameterMapping} 与 TypeHandler
 *
 * 兼容 AJ 原版模板的写法（P2.T3.C01：旧模板的参数写法照常可用），按占位符所在的位置决定怎么绑定：
 * 1. 单引号字符串里：整个字符串换成一个 ?，绑定值是替换后的字符串内容，例如 '${startTime}'、'%${name}%'；
 *    参数缺失或为 null 时同源拼入文本 "null"；MySQL 系的字符串含参数时，除 \% \_ 外不能有反斜杠转义（转义后的含义无法等价换成绑定值）。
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
// TODO @AI：使用 sqltemplate，如果要兼容更多的 sql，例如说 dm 等等；是不是要抽象一下？
public class AjSqlTemplate {

    /**
     * 构建 {@link ParameterMapping} 用的 MyBatis 配置：只用它的 TypeHandler 注册表
     */
    private static final Configuration CONFIGURATION = new Configuration();

    private static final String PLACEHOLDER_PREFIX = "${";
    private static final char PLACEHOLDER_SUFFIX = '}';

    /**
     * 按数字绑定的取值：十进制整数或小数，不认指数、十六进制
     */
    private static final Pattern NUMBER_PATTERN = Pattern.compile("[+-]?[0-9]+(?:\\.[0-9]+)?");
    /**
     * in 列表的开头：占位符前面是 in (
     */
    private static final Pattern IN_LIST_PREFIX = Pattern.compile("(?:^|[^\\w$])in\\s*\\(\\s*$", Pattern.CASE_INSENSITIVE);
    /**
     * in 列表的结尾：占位符后面是 )
     */
    private static final Pattern IN_LIST_SUFFIX = Pattern.compile("^\\s*\\)");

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

    private final StringBuilder sql = new StringBuilder();
    /**
     * 绑定值；字符串字面量换成的绑定值用 {@link StringLiteral} 标记
     */
    private final List<Object> args = new ArrayList<>();

    private AjSqlTemplate(String jdbcUrl, Map<String, Object> values, Map<String, Object> rawValues, Set<String> fragmentNames,
                          Set<String> serverNames) {
        String url = StrUtil.trim(jdbcUrl);
        this.mysql = StrUtil.startWithAnyIgnoreCase(url, "jdbc:mysql:", "jdbc:mariadb:");
        this.postgresql = StrUtil.startWithAnyIgnoreCase(url, "jdbc:postgresql:", "jdbc:opengauss:", "jdbc:kingbase8:",
                "jdbc:highgo:", "jdbc:gaussdb:");
        this.sqlServer = StrUtil.startWithAnyIgnoreCase(url, "jdbc:sqlserver:", "jdbc:jtds:sqlserver:");
        this.values = values == null ? Collections.emptyMap() : values;
        this.fragmentNames = fragmentNames == null ? Collections.emptySet() : fragmentNames;
        this.serverNames = serverNames == null ? Collections.emptySet() : serverNames;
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
        AjSqlTemplate parser = new AjSqlTemplate(jdbcUrl, values, rawValues, fragmentNames, serverNames);
        parser.append(StrUtil.nullToEmpty(template), true);
        return parser.build(parser.sql.toString());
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
     * @param topLevel 是否 SQL 模板本身：SQL 片段里的占位符不再按片段展开
     */
    private void append(String text, boolean topLevel) {
        int i = 0;
        int length = text.length();
        while (i < length) {
            char c = text.charAt(i);
            if (c == '\'' || (c == '"' && mysql)) { // 字符串
                i = appendString(text, i, topLevel);
            } else if (c == '"' || c == '`') { // 标识符
                i = appendIdentifier(text, i);
            } else if (c == '-' && text.startsWith("--", i) && sqlServer) { // 注释：原样保留
                i = appendLineComment(text, i);
            } else if ((c == '-' && text.startsWith("--", i)) || (c == '#' && mysql)) {
                i = appendComment(text, i, "\n", 1);
            } else if (c == '/' && text.startsWith("/*", i)) {
                i = appendComment(text, i, "*/", 2);
            } else if (text.startsWith(PLACEHOLDER_PREFIX, i)) { // 引号外的占位符
                int end = placeholderEnd(text, i);
                String name = text.substring(i + 2, end);
                appendBare(name, topLevel, text.substring(end + 1));
                i = end + 1;
            } else {
                sql.append(c);
                i++;
            }
        }
    }

    /**
     * SQL Server 的 -- 行注释：原样追加到 CR 或 LF（含）为止，单独的 CR 也结束行注释（同 SQL Server、Druid）；
     * CRLF 的 LF 随后按普通字符追加。没有换行时追加到末尾。其他方言（如 MySQL 把单独的 CR 仍当作注释内容）只认 LF
     *
     * @return 注释结束后的位置
     */
    private int appendLineComment(String text, int start) {
        int stop = start + 2;
        while (stop < text.length() && text.charAt(stop) != '\r' && text.charAt(stop) != '\n') {
            stop++;
        }
        stop = Math.min(stop + 1, text.length());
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
        int end = text.indexOf(endMark, start + startLength);
        int stop = end < 0 ? text.length() : end + endMark.length();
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
                    throw exception(AJ_DATA_SET_SQL_TEMPLATE_INVALID, "含参数的字符串里不能有 \\% \\_ 以外的反斜杠转义");
                }
                if (hasPlaceholder && !otherText && serverNames.contains(soleName)
                        && (topLevel ? values : fragmentValues).get(soleName) == null) {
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
                    sql.append('?');
                    args.add(new StringLiteral(content.toString()));
                } else {
                    sql.append(text, start, i + 1);
                }
                return i + 1;
            }
            if (c == '\\' && mysql && i + 1 < text.length()) { // MySQL 的反斜杠转义
                char next = text.charAt(i + 1);
                // \% \_ 在 MySQL 里保留反斜杠，绑定值同样保留；其余转义换成绑定值时含义会变，含参数时报错
                backslashEscape |= next != '%' && next != '_';
                content.append(c).append(next);
                otherText = true;
                i += 2;
                continue;
            }
            if (text.startsWith(PLACEHOLDER_PREFIX, i)) {
                int end = placeholderEnd(text, i);
                String name = text.substring(i + 2, end);
                Object value = (topLevel ? values : fragmentValues).get(name);
                content.append(value); // 同源：null 拼入 "null"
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
        if (quoteIndex == 0 || text.charAt(quoteIndex) != '\'') {
            return false;
        }
        char prefix = Character.toUpperCase(text.charAt(quoteIndex - 1));
        if (prefix != 'N' && !(prefix == 'E' && postgresql)) {
            return false;
        }
        if (quoteIndex == 1) {
            return true;
        }
        return !isIdentifierChar(text.charAt(quoteIndex - 2));
    }

    private static boolean isIdentifierChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /**
     * 标识符：原样追加；含占位符时报错，标识符位置不能绑定参数值
     */
    private int appendIdentifier(String text, int start) {
        char quote = text.charAt(start);
        int end = text.indexOf(quote, start + 1);
        int stop = end < 0 ? text.length() : end + 1;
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
     * @param after 占位符后面的文本，用于判断 in 列表
     */
    private void appendBare(String name, boolean topLevel, String after) {
        // 1. SQL 片段：作者声明、脚本返回的文本作为语句结构，片段里的占位符再按值绑定
        if (topLevel && fragmentNames.contains(name)) {
            Object fragment = values.get(name);
            append(fragment == null ? "" : fragment.toString(), false);
            return;
        }
        Object value = (topLevel ? values : fragmentValues).get(name);
        // 服务端参数（登录用户变量）原样绑定，见类注释的 2
        boolean server = serverNames.contains(name);
        // 2. 集合、数组：展开成多个值
        if (value instanceof Collection || ArrayUtil.isArray(value)) {
            List<Object> items = new ArrayList<>();
            for (Object item : value instanceof Collection ? (Collection<?>) value : Arrays.asList(ArrayUtil.wrap(value))) {
                items.add(server ? toServerValue(item) : toBareValue(item));
            }
            appendList(items);
            return;
        }
        // 3. in (${ids}) 的唯一元素：字符串按逗号拆分
        if (!server && value instanceof CharSequence && IN_LIST_PREFIX.matcher(sql).find()
                && IN_LIST_SUFFIX.matcher(after).find()) {
            List<Object> items = new ArrayList<>();
            for (String item : StrUtil.split(value.toString(), ',')) {
                item = item.trim();
                if (item.length() >= 2 && item.startsWith("'") && item.endsWith("'")) { // 带引号的元素是字符串字面量
                    items.add(new StringLiteral(item.substring(1, item.length() - 1).replace("''", "'")));
                } else {
                    items.add(toBareValue(item));
                }
            }
            appendList(items);
            return;
        }
        // 4. 单个值
        appendValue(server ? toServerValue(value) : toBareValue(value));
    }

    /**
     * 列表：元素间用逗号分隔；空列表为 NULL，in (NULL) 不匹配任何行
     *
     * @param items 已转换好的值
     */
    private void appendList(List<Object> items) {
        if (items.isEmpty()) {
            sql.append("NULL");
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            appendValue(items.get(i));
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

        private final String value;

        private StringLiteral(String value) {
            this.value = value;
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
