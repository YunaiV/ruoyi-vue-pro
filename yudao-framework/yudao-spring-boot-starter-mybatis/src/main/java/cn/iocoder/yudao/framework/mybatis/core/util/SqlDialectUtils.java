package cn.iocoder.yudao.framework.mybatis.core.util;

import java.util.stream.Collectors;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.enums.DbTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.springframework.util.ConcurrentReferenceHashMap;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 日期统计、逗号分隔列表关联、JSON 数组匹配、行数限制、分批删除 SQL 片段的方言工具类
 *
 * 1. 每次生成 SQL 时，按当前执行时路由到的数据源选择方言（按数据源实例缓存），不使用启动时固定的 databaseId 或主库
 * 2. 只有明确识别的 PostgreSQL、Oracle、SQL Server 2012+ 输出新片段；其它已识别的数据库（MySQL、MariaDB、OceanBase、H2、
 *    达梦、神通、人大金仓、openGauss、GaussDB、瀚高、MogDB 等）保持原有 SQL 片段；完全未识别的数据库抛出异常。
 *    例外：JSON 数组匹配中，瀚高原生驱动、人大金仓、openGauss、GaussDB（含 MogDB）使用 PostgreSQL 片段，
 *    H2 使用严格的平面 Long 数组片段，见 {@link #jsonArrayContains(String, boolean)}；普通片段的分类不变
 * 3. 参数只能是代码中固定的列名，经过白名单校验；格式均为常量，业务值必须继续使用 #{} 绑定
 *
 * 在 XML 或注解中使用：${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@formatDate('create_time')}
 *
 * @author 芋道源码
 */
@SuppressWarnings("EnhancedSwitchMigration")
public class SqlDialectUtils {

    /**
     * SQL Server 2012 的主版本号
     */
    private static final int SQL_SERVER_2012_MAJOR_VERSION = 11;

    /**
     * 保持原有 SQL 片段的数据库类型
     */
    private static final Set<DbType> ORIGINAL_DB_TYPES = EnumSet.of(DbType.MYSQL, DbType.MARIADB, DbType.OCEAN_BASE,
            DbType.H2, DbType.DM, DbType.OSCAR, DbType.KINGBASE_ES, DbType.OPENGAUSS, DbType.GAUSS_DB,
            DbType.SQL_SERVER2005);

    /**
     * 兼容 PostgreSQL 的原生驱动 URL：瀚高、openGauss、GaussDB、MogDB、人大金仓
     */
    private static final Pattern POSTGRESQL_VARIANT_URL_PATTERN =
            Pattern.compile(":(highgo|opengauss|gaussdb|mogdb|kingbase\\d*):");

    /**
     * MyBatis 参数名：参数或其属性路径，例如 limit、reqVO.limit
     */
    private static final Pattern PARAM_NAME_PATTERN =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");

    /**
     * 数据源与方言的缓存；弱引用数据源，动态移除的数据源可被回收
     */
    private static final Map<DataSource, Dialect> DIALECT_CACHE =
            new ConcurrentReferenceHashMap<>(16, ConcurrentReferenceHashMap.ReferenceType.WEAK);

    /**
     * 数据源与 JSON 方言的缓存；与 {@link #DIALECT_CACHE} 分开，瀚高、人大金仓、openGauss、GaussDB、H2 仅 JSON 片段使用单独的写法
     */
    private static final Map<DataSource, Dialect> JSON_DIALECT_CACHE =
            new ConcurrentReferenceHashMap<>(16, ConcurrentReferenceHashMap.ReferenceType.WEAK);

    /**
     * 瀚高原生驱动 URL 的前缀
     */
    private static final String HIGHGO_URL_PREFIX = "jdbc:highgo:";

    /**
     * 仅 JSON 片段按 PostgreSQL 处理的数据库类型：人大金仓，以及使用 PG 兼容模式（DBCOMPATIBILITY = 'PG'）的 openGauss、GaussDB；
     * MogDB 使用 openGauss 原生驱动时，产品名同为 openGauss
     */
    private static final Set<DbType> JSON_POSTGRESQL_DB_TYPES = EnumSet.of(DbType.KINGBASE_ES,
            DbType.OPENGAUSS, DbType.GAUSS_DB);

    /**
     * openGauss、GaussDB、MogDB 原生驱动 URL 的前缀；产品名为 PostgreSQL 或未登记时，仅 JSON 片段按 PostgreSQL 处理
     */
    private static final String[] OPENGAUSS_URL_PREFIXES = {"jdbc:opengauss:", "jdbc:gaussdb:", "jdbc:mogdb:"};

    /**
     * Oracle 平面 Long / null 数组的整体格式，TAB、LF、CR 需先替换为空格：
     * 元素为 0、不含前导零的 1~19 位整数或小写 null，元素两侧可有空格；字符串、嵌套数组、对象、小数、指数、空元素均不匹配
     */
    static final String ORACLE_LONG_ARRAY_PATTERN =
            // {00,18} 保持正则量词语义，同时避开 MyBatis-Plus Wrapper 对 {0,...} 的参数占位符识别。
            "^ *\\[ *((0|-?[1-9][0-9]{00,18}|null) *(, *(0|-?[1-9][0-9]{00,18}|null) *)*)?\\] *$";

    /**
     * H2 平面 Long / null 数组的整体格式，规则同 {@link #ORACLE_LONG_ARRAY_PATTERN}
     *
     * 注意：H2 的 REGEXP_LIKE 使用 Java 正则，重复的捕获组按递归匹配，长数组（例如 1400 个元素）会栈溢出，
     * 因此使用占有量词（*+）与非捕获组；Oracle 的 POSIX 正则不支持该语法，两者不能混用
     */
    static final String H2_LONG_ARRAY_PATTERN =
            // {00,18} 保持正则量词语义，同时避开 MyBatis-Plus Wrapper 对 {0,...} 的参数占位符识别。
            "^ *+\\[ *+(?:(?:0|-?[1-9][0-9]{00,18}|null) *+(?:, *+(?:0|-?[1-9][0-9]{00,18}|null) *+)*+)?\\] *+$";

    /**
     * 超出 Long 范围的 19 位整数：负数超过 -9223372036854775808，或正数超过 9223372036854775807
     *
     * 只使用分组、字符类与固定次数，Oracle 的 POSIX 正则与 H2 的 Java 正则语义一致，两者共用
     */
    static final String LONG_OVERFLOW_PATTERN = "(^|[^0-9])" + greaterDigitsPattern("9223372036854775808")
            + "|(^|[^-0-9])9223372036854775808";

    /**
     * SQL Server 校验整个 XML（&lt;r&gt;&lt;i&gt;元素&lt;/i&gt;...&lt;/r&gt;）为平面 Long / null 数组的 XQuery：
     * 存在元素，且每个元素去掉两侧空白后非空，并且为 null，或转为 xs:long 再转回文本与原文完全相同（拒绝前导零、溢出等）。
     * 转换失败时 cast as xs:long? 返回空序列，string() 后为空串，与原文不等，因此非法元素会使整体不匹配
     */
    private static final String SQL_SERVER_LONG_ARRAY_XQUERY = "/r[i and not(i[string-length(string(xs:token(string(.)))) = 0"
            + " or (string(xs:token(string(.))) != \"null\""
            + " and string(xs:token(string(.))) != string((string(xs:token(string(.))) cast as xs:long?)))])]";

    /**
     * JSON 对象的键：模型字段编码（与 CMS 模型字段编码的校验一致：字母或下划线开头，只含字母、数字、下划线，最长 64 位），
     * 或 Long 编号的十进制文本（例如问卷题目编号）。键会拼接为 JSON 路径字面量，只允许这两种格式
     */
    private static final Pattern JSON_KEY_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}|-?[0-9]{1,19}");

    /**
     * 可比较的 JSON 数字文本：十进制数，或尾数只有一位整数（或以小数点开头）、指数最多两位的科学计数法，
     * 例如 -5、99.99、.5、1.0E+7（BigDecimal 负标度的序列化结果）、1e-7；JSON 数字与数字字符串均按此格式识别
     *
     * 配合长度不超过 {@link #JSON_NUMBER_MAX_LENGTH}，绝对值小于 1E+100，各数据库转换时不会溢出报错（Oracle NUMBER 上限约 1E+126）。
     * 只使用分组、字符类与 ?、+ 量词，MySQL、PostgreSQL、Oracle 的正则语义一致；不含 {n} 量词，避免被 Wrapper 当作编号参数
     */
    static final String JSON_NUMBER_PATTERN =
            "^-?([0-9]+([.][0-9]+)?|[.][0-9]+|([0-9]([.][0-9]+)?|[.][0-9]+)[eE][-+]?[0-9][0-9]?)$";

    /**
     * JSON 数字文本的最大长度
     */
    private static final int JSON_NUMBER_MAX_LENGTH = 64;

    /**
     * JSON 数组参数中数字按十进制文本写入的最大长度，与 CMS 字典项值的最大长度一致；超过时写为科学计数法
     */
    private static final int JSON_NUMBER_PLAIN_MAX_LENGTH = 100;

    /**
     * 可比较的 JSON 日期时间文本：yyyy-MM-dd，可带 [ T]HH:mm、:ss 与 1~9 位小数秒；年份 0001~9999，按公历校验月份天数与闰年 2 月 29 日，
     * 时 00~23、分秒 00~59；不接受时区偏移（例如 +08:00、Z）
     *
     * 格式与日历均在正则中校验，转换前即可排除 2026-02-30、25:00 等非法值，PostgreSQL、Oracle 的转换不会报错；
     * 只使用分组、字符类与 ? 量词，不含 {n} 量词，长度小于 Oracle 正则的 512 字节上限
     */
    static final String JSON_DATE_TIME_PATTERN = "^("
            // 年-月-日：大月 31 天、小月 30 天、2 月 28 天
            + "([1-9][0-9][0-9][0-9]|0[1-9][0-9][0-9]|00[1-9][0-9]|000[1-9])"
            + "-((0[13578]|1[02])-(0[1-9]|[12][0-9]|3[01])|(0[469]|11)-(0[1-9]|[12][0-9]|30)|02-(0[1-9]|1[0-9]|2[0-8]))"
            // 闰年 2 月 29 日：能被 4 整除且不能被 100 整除，或能被 400 整除，不含 0000 年
            + "|([0-9][0-9](0[48]|[2468][048]|[13579][26])|(0[48]|[2468][048]|[13579][26])00)-02-29)"
            + "([ T]([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9]([.][0-9][0-9]?[0-9]?[0-9]?[0-9]?[0-9]?[0-9]?[0-9]?[0-9]?)?)?)?$";

    /**
     * 达梦可转换为 DECIMAL(30, 10) 的 JSON 数字文本：在 {@link #JSON_NUMBER_PATTERN} 的基础上，十进制数的整数部分最多 20 位，
     * 科学计数法的正指数最多为 19（尾数只有一位整数），即绝对值小于 1E+20。
     * 达梦转换溢出时报错（MySQL 截断为最大值），超出范围的值按非法值处理为 NULL；同样不含 {n} 量词
     */
    static final String DM_NUMBER_PATTERN = "^-?([0-9]" + StrUtil.repeat("[0-9]?", 19) + "([.][0-9]+)?|[.][0-9]+"
            + "|([0-9]([.][0-9]+)?|[.][0-9]+)[eE]([-][0-9][0-9]?|[+]?1?[0-9]))$";

    /**
     * 达梦 DECIMAL(30, 10) 的范围：绝对值小于 1E+20，使用整数字面量，比较不经过浮点数
     */
    private static final String DM_NUMBER_LIMIT = "100000000000000000000";

    /**
     * 问答文本的空白字符：Unicode White_Space 的 25 个字符（含空格），与 MySQL 8 的 ICU [[:space:]] 一致；
     * SQL Server、PostgreSQL、达梦直接写入字面量的字符类，各数据库口径相同，不依赖 locale 的 POSIX [:space:]
     *
     * 直接写入字面量：JSqlParser 5.4 将 CHAR(n)、NCHAR(n) 解析为数据类型的隐式转换，不能拼接函数调用；
     * 字符中没有单引号、反斜杠与字符类的特殊字符（]、^、-），无需转义。按码位生成，源码中不出现不可见字符与 U+2028、U+2029
     */
    private static final String JSON_WHITE_SPACES = new String(new int[]{
            0x20, 0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x85, 0xA0, 0x1680,
            0x2000, 0x2001, 0x2002, 0x2003, 0x2004, 0x2005, 0x2006, 0x2007, 0x2008, 0x2009, 0x200A,
            0x2028, 0x2029, 0x202F, 0x205F, 0x3000}, 0, 25);

    /**
     * Oracle JSON 路径中的空白字符：同 {@link #JSON_WHITE_SPACES}，空格以外的字符写为 JSON 字符串的 Unicode 转义
     * （反斜杠、u 与 4 位十六进制），路径字符串的控制字符必须转义，SQL 文本也只含 ASCII；
     * 转义在 JSON 路径中还原为字符后再按 like_regex 匹配，正则为 25 个字符，远小于 512 字节上限
     */
    private static final String ORACLE_JSON_WHITE_SPACES = JSON_WHITE_SPACES.codePoints()
            .mapToObj(codePoint -> codePoint == ' ' ? " " : "\\" + 'u' + String.format("%04X", codePoint))
            .collect(Collectors.joining());

    /**
     * Oracle JSON_TABLE 的列：t 为元素的 type()（string、number、boolean、null、array、object），
     * v 为 VARCHAR2(4000) 文本（超过 4000 字节、数组与对象为 NULL），r 为 FORMAT JSON WITH WRAPPER 的原文（例如 [1.00E0]），
     * 数字按 r 的原文比较，不经过 NUMBER，见 {@link #oracleJsonNumberKey(String)}
     */
    private static final String ORACLE_JSON_TABLE_COLUMNS = "t VARCHAR2(16) PATH '$.type()', v VARCHAR2(4000) PATH '$',"
            + " r VARCHAR2(4000) FORMAT JSON WITH WRAPPER PATH '$'";

    /**
     * Oracle 包装为数组的 JSON 数字原文，例如 [-12.50e+3]：分组 1 为符号，2 为整数部分，4 为小数部分，6 为指数（可带符号）；
     * 只用于 type() 为 number 的元素，整数与小数部分不会同时为空；整数部分为空（例如 [.5]）时按 0 位整数计算。
     * 方括号用反斜杠转义（Oracle 与 Java 正则语义一致），只使用分组、字符类与 ?、*、+ 量词，不含 {n} 量词，避免被 Wrapper 当作编号参数
     */
    static final String ORACLE_JSON_NUMBER_RAW_PATTERN = "^\\[ *(-?)([0-9]*)([.]([0-9]+))?([eE]([-+]?[0-9]+))? *\\]$";

    /**
     * 方言
     */
    enum Dialect {

        /**
         * 原有 SQL 片段
         */
        ORIGINAL,
        POSTGRESQL,
        ORACLE,
        SQLSERVER,
        /**
         * H2：仅 JSON 片段使用，见 {@link #resolveJsonDialect(DatabaseMetaData)}；其它片段的 H2 仍为 {@link #ORIGINAL}
         */
        H2

    }

    // ========== 日期字符串 ==========

    /**
     * 按天格式化为 yyyy-MM-dd 字符串；原有片段为 DATE_FORMAT(column, '%Y-%m-%d')
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String formatDate(String column) {
        return formatDate(getDialect(), column);
    }

    /**
     * 按指定方言生成 yyyy-MM-dd 字符串，保留各分支原有格式。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return SQL 片段
     */
    static String formatDate(Dialect dialect, String column) {
        checkColumn(column);
        switch (dialect) {
            case POSTGRESQL:
            case ORACLE:
                return "TO_CHAR(" + column + ", 'YYYY-MM-DD')";
            case SQLSERVER:
                return "CONVERT(varchar(10), " + column + ", 23)";
            default:
                return "DATE_FORMAT(" + column + ", '%Y-%m-%d')";
        }
    }

    /**
     * 按月格式化为 yyyyMM 字符串；原有片段为 DATE_FORMAT(column, '%Y%m')
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String formatYearMonth(String column) {
        return formatYearMonth(getDialect(), column);
    }

    /**
     * 按指定方言生成 yyyyMM 字符串，供 CRM 按月统计使用。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return SQL 片段
     */
    static String formatYearMonth(Dialect dialect, String column) {
        checkColumn(column);
        switch (dialect) {
            case POSTGRESQL:
            case ORACLE:
                return "TO_CHAR(" + column + ", 'YYYYMM')";
            case SQLSERVER:
                return "CONVERT(varchar(6), " + column + ", 112)";
            default:
                return "DATE_FORMAT(" + column + ", '%Y%m')";
        }
    }

    /**
     * 按月格式化为 yyyy-MM 字符串，避免在达梦和 H2 中使用单参数 CONCAT
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String formatYearDashMonth(String column) {
        return formatYearDashMonth(getDialect(), column);
    }

    /**
     * 按指定方言生成 yyyy-MM 字符串，供交易统计月份标签使用。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return SQL 片段
     */
    static String formatYearDashMonth(Dialect dialect, String column) {
        checkColumn(column);
        switch (dialect) {
            case POSTGRESQL:
            case ORACLE:
                return "TO_CHAR(" + column + ", 'YYYY-MM')";
            case SQLSERVER:
                return "CONVERT(varchar(7), " + column + ", 120)";
            default:
                return "DATE_FORMAT(" + column + ", '%Y-%m')";
        }
    }

    /**
     * 按天分组；原有片段为 DATE(column)，新方言输出 yyyy-MM-dd 字符串
     *
     * 适用于同时兼容日期值与 yyyy-MM-dd 字符串的消费者
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String date(String column) {
        return date(getDialect(), column);
    }

    /**
     * 生成按天分组表达式；原路径保留 DATE，新分支返回日期文本。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return SQL 片段
     */
    static String date(Dialect dialect, String column) {
        checkColumn(column);
        if (dialect == Dialect.ORIGINAL) {
            return "DATE(" + column + ")";
        }
        return formatDate(dialect, column);
    }

    /**
     * 按天分组；原有片段为 CAST(column AS DATE)，新方言输出 yyyy-MM-dd 字符串
     *
     * 适用于 String 类型的消费者
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String castDateText(String column) {
        return castDateText(getDialect(), column);
    }

    /**
     * 生成 String 日期消费者所需的转换表达式，保留原路径 CAST AS DATE。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return SQL 片段
     */
    static String castDateText(Dialect dialect, String column) {
        checkColumn(column);
        if (dialect == Dialect.ORIGINAL) {
            return "CAST(" + column + " AS DATE)";
        }
        return formatDate(dialect, column);
    }

    // ========== 日期值 ==========

    /**
     * 按天截断为日期值；原有片段为 CAST(column AS DATE)
     *
     * 适用于 LocalDate 类型的消费者
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String castDate(String column) {
        return castDate(getDialect(), column);
    }

    /**
     * 生成 LocalDate 消费者所需的日期值；Oracle 用 TRUNC 去掉时分秒。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return SQL 片段
     */
    static String castDate(Dialect dialect, String column) {
        checkColumn(column);
        if (dialect == Dialect.ORACLE) {
            // Oracle 的 DATE 包含时分秒，CAST AS DATE 不会截断
            return "TRUNC(" + column + ")";
        }
        return "CAST(" + column + " AS DATE)";
    }

    // ========== 日期部件 ==========

    /**
     * 月份（1-12）；原有片段为 MONTH(column)
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String month(String column) {
        return month(getDialect(), column);
    }

    /**
     * 按指定方言提取月份。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return 月份 SQL 表达式
     */
    static String month(Dialect dialect, String column) {
        return datePart(dialect, column, "MONTH");
    }

    /**
     * 年份；原有片段为 YEAR(column)
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String year(String column) {
        return year(getDialect(), column);
    }

    /**
     * 按指定方言提取年份，供 CRM 业绩目标筛选使用。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return 年份 SQL 表达式
     */
    static String year(Dialect dialect, String column) {
        return datePart(dialect, column, "YEAR");
    }

    /**
     * 日（1-31）；原有片段为 DAYOFMONTH(column)
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String dayOfMonth(String column) {
        return dayOfMonth(getDialect(), column);
    }

    /**
     * 按指定方言提取月内日，原路径保留 DAYOFMONTH。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return 日 SQL 表达式
     */
    static String dayOfMonth(Dialect dialect, String column) {
        checkColumn(column);
        if (dialect == Dialect.ORIGINAL) {
            return "DAYOFMONTH(" + column + ")";
        }
        return datePart(dialect, column, "DAY");
    }

    /**
     * 小时（0-23）；原有片段为 HOUR(column)
     *
     * 仅适用于不带时区的日期时间列（LocalDateTime 契约）
     *
     * @param column 列名
     * @return SQL 片段
     */
    public static String hour(String column) {
        return hour(getDialect(), column);
    }

    /**
     * 按指定方言提取小时：Oracle 的 DATE 不支持 EXTRACT(HOUR)，需先转为 TIMESTAMP(9)，避免默认精度 6 将小数秒进位到下一小时；
     * SQL Server 没有 HOUR 函数。
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @return 小时 SQL 表达式
     */
    static String hour(Dialect dialect, String column) {
        checkColumn(column);
        switch (dialect) {
            case POSTGRESQL:
                return "CAST(EXTRACT(HOUR FROM " + column + ") AS INTEGER)";
            case ORACLE:
                return "EXTRACT(HOUR FROM CAST(" + column + " AS TIMESTAMP(9)))";
            case SQLSERVER:
                return "DATEPART(HOUR, " + column + ")";
            default:
                return "HOUR(" + column + ")";
        }
    }

    /**
     * 日期部件：PostgreSQL 的 EXTRACT 返回 numeric，需要转为整数；原有片段与 SQL Server 均为 field(column)
     *
     * @param dialect 已识别的数据库方言
     * @param column 代码中固定的安全列名
     * @param field 代码中固定的 YEAR、MONTH 或 DAY
     * @return 日期部件 SQL 表达式
     */
    private static String datePart(Dialect dialect, String column, String field) {
        checkColumn(column);
        switch (dialect) {
            case POSTGRESQL:
                return "CAST(EXTRACT(" + field + " FROM " + column + ") AS INTEGER)";
            case ORACLE:
                return "EXTRACT(" + field + " FROM " + column + ")";
            default:
                return field + "(" + column + ")";
        }
    }

    // ========== 聚合 ==========

    /**
     * 平均成交周期（天）：两个时间之间的完整天数（向零截断）求平均，保留 1 位小数（截断），无数据时为 0
     *
     * 原有片段为 COALESCE(TRUNCATE(AVG(TIMESTAMPDIFF(DAY, begin, end)), 1), 0)。
     * 仅适用于不带时区的日期时间列（LocalDateTime 契约）；带时区的 TIMESTAMP WITH TIME ZONE、datetimeoffset 不在适用范围内
     *
     * 1. Oracle：两列均升格为 TIMESTAMP(9)，DATE、TIMESTAMP(0~9) 均不丢失小数秒，INTERVAL 的 DAY 部分即向零截断的完整天数
     * 2. SQL Server 2012+：DATEDIFF(DAY) 按日期边界计数，按时刻修正为完整天数；先转 datetime2(7) 再取 time(7)，
     *    兼容 date、datetime、datetime2；AVG 使用 DECIMAL 避免整数平均，ROUND(..., 1, 1) 为截断
     *
     * @param beginColumn 开始时间列名
     * @param endColumn   结束时间列名
     * @return SQL 片段
     */
    public static String customerDealCycle(String beginColumn, String endColumn) {
        return customerDealCycle(getDialect(), beginColumn, endColumn);
    }

    /**
     * 按指定方言生成平均完整天数；原有路径继续使用原表达式。
     *
     * @param dialect 已识别的数据库方言
     * @param beginColumn 代码中固定的开始时间列名
     * @param endColumn 代码中固定的结束时间列名
     * @return 平均成交周期 SQL 表达式
     */
    static String customerDealCycle(Dialect dialect, String beginColumn, String endColumn) {
        checkColumn(beginColumn);
        checkColumn(endColumn);
        switch (dialect) {
            case POSTGRESQL:
                return "COALESCE(TRUNC(AVG(CAST(EXTRACT(DAY FROM (CAST(" + endColumn + " AS TIMESTAMP) - CAST("
                        + beginColumn + " AS TIMESTAMP))) AS NUMERIC)), 1), 0)";
            case ORACLE:
                return "COALESCE(TRUNC(AVG(EXTRACT(DAY FROM (CAST(" + endColumn + " AS TIMESTAMP(9)) - CAST("
                        + beginColumn + " AS TIMESTAMP(9))))), 1), 0)";
            case SQLSERVER: {
                String beginTime = "CAST(CAST(" + beginColumn + " AS datetime2(7)) AS time(7))";
                String endTime = "CAST(CAST(" + endColumn + " AS datetime2(7)) AS time(7))";
                String days = "DATEDIFF(DAY, " + beginColumn + ", " + endColumn + ")";
                // 正向时，结束时刻早于开始时刻说明最后一天不完整；反向时同理，均向零修正 1 天
                return "COALESCE(ROUND(AVG(CAST((CASE WHEN " + endColumn + " >= " + beginColumn
                        + " THEN " + days + " - CASE WHEN " + endTime + " < " + beginTime + " THEN 1 ELSE 0 END"
                        + " ELSE " + days + " + CASE WHEN " + endTime + " > " + beginTime + " THEN 1 ELSE 0 END END)"
                        + " AS DECIMAL(19, 4))), 1, 1), 0)";
            }
            default:
                return "COALESCE(TRUNCATE(AVG(TIMESTAMPDIFF(DAY, " + beginColumn + ", " + endColumn + ")), 1), 0)";
        }
    }

    // ========== 其它 ==========

    /**
     * 顶层 SELECT 无 FROM 时的补充：Oracle 为 FROM DUAL，其它为空
     *
     * @return SQL 片段
     */
    public static String fromDual() {
        return fromDual(getDialect());
    }

    /**
     * 为无顶层 FROM 的标量汇总补充 Oracle DUAL，其他分支保持空文本。
     *
     * @param dialect 已识别的数据库方言
     * @return Oracle 为 FROM DUAL，其他为空字符串
     */
    static String fromDual(Dialect dialect) {
        return dialect == Dialect.ORACLE ? "FROM DUAL" : "";
    }

    // ========== 逗号分隔列表 ==========

    /**
     * 两列之间的 FIND_IN_SET 关联条件：数值 ID 列的值是否为逗号分隔列表列中的一个元素；原有片段为 FIND_IN_SET(valueColumn, listColumn)
     *
     * 1. 列表按英文逗号分隔、元素两侧不含空格，与 FIND_IN_SET 一致；元素重复时，同一行仍只匹配一次
     * 2. 任一列为 NULL 时不匹配
     * 3. 原有片段在 MySQL 的 ON / WHERE 中按非 0 为真；其它沿用原有片段的数据库是否支持 FIND_IN_SET，未经验收
     *
     * 列与参数值比较时，使用 {@link MyBatisUtils#findInSet(String, java.util.Collection)}
     *
     * @param valueColumn 数值类型的 ID 列名，例如 cc.id、contact_id
     * @param listColumn  逗号分隔的列表列名，例如 cfur.contact_ids
     * @return SQL 条件片段
     */
    public static String findInSetColumn(String valueColumn, String listColumn) {
        return findInSetColumn(getDialect(), valueColumn, listColumn);
    }

    /**
     * 按指定方言生成两列之间的 FIND_IN_SET 关联条件；两侧补充逗号，避免 1 匹配到 11、21 等相邻 ID。
     *
     * @param dialect 已识别的数据库方言
     * @param valueColumn 代码中固定的数值 ID 列名，SQL Server 按 varchar(20) 转换，可容纳 bigint
     * @param listColumn 代码中固定的逗号分隔列表列名
     * @return SQL 条件片段
     */
    static String findInSetColumn(Dialect dialect, String valueColumn, String listColumn) {
        checkIdColumn(valueColumn);
        checkColumn(listColumn);
        switch (dialect) {
            case POSTGRESQL:
                return "POSITION(',' || CAST(" + valueColumn + " AS VARCHAR) || ',' IN ',' || " + listColumn + " || ',') > 0";
            case ORACLE:
                // Oracle 拼接时 NULL 按空串处理，需要排除 NULL，否则会匹配到列表中的空元素
                return "(" + valueColumn + " IS NOT NULL AND INSTR(',' || " + listColumn + " || ',', ',' || "
                        + valueColumn + " || ',') > 0)";
            case SQLSERVER:
                // SQL Server 2012–2016 可关闭 CONCAT_NULL_YIELDS_NULL，显式排除 NULL ID，避免匹配列表中的空元素
                return "(" + valueColumn + " IS NOT NULL AND CHARINDEX(',' + CAST(" + valueColumn
                        + " AS varchar(20)) + ',', ',' + " + listColumn + " + ',') > 0)";
            default:
                return "FIND_IN_SET(" + valueColumn + ", " + listColumn + ")";
        }
    }

    // ========== JSON 数组 ==========

    /**
     * JSON 数组列是否包含 {0} 绑定的数值 ID，供 Wrapper 的 apply 使用，ID 必须作为 apply 的参数绑定
     *
     * 1. 原有片段：wrapArray 为 false 时为 JSON_CONTAINS(column, {0})，参数为 ID 的数字文本；
     *    为 true 时为 JSON_CONTAINS(column, JSON_ARRAY({0}))，参数为 Long
     * 2. PostgreSQL、瀚高（原生驱动 jdbc:highgo:）、人大金仓、openGauss、GaussDB（含 MogDB）：
     *    CAST(column AS jsonb) @&gt; CAST(CONCAT('[', COALESCE(CAST(CAST({0} AS BIGINT) AS TEXT), 'null'), ']') AS jsonb)，
     *    兼容 jsonb、json 与 JSON 文本列；参数先转为 BIGINT（非整数文本报错），再拼成单元素 JSON 数组，按数字匹配，
     *    数组中的字符串 "1" 不匹配 1，超出 2^53 的相邻编号不会互相匹配；
     *    参数为 null 时拼成 [null]，匹配数组中的 null 元素，与原有 JSON_CONTAINS(column, JSON_ARRAY(NULL)) 一致；列为 NULL 时不匹配。
     *    不使用 jsonb_build_array：openGauss、GaussDB 没有该函数；不使用 || 拼接：openGauss 的 A、B 兼容模式下，
     *    || 会忽略 NULL 或作为逻辑或，因此使用 CONCAT，并由 COALESCE 保证拼接的值不为 NULL
     * 3. Oracle、SQL Server 2012+、H2：仅支持平面 Long / null 数组（应用以 List&lt;Long&gt; 写入的数据），元素两侧允许空白；
     *    整个数组含字符串、嵌套数组、对象、小数、空元素、超出 Long 范围等非法元素时整体不匹配，不等价于通用 JSON_CONTAINS。
     *    参数为 null 时匹配数组中的 null 元素，与原有 JSON_CONTAINS(column, JSON_ARRAY(NULL)) 一致；列为 NULL 时不匹配
     * 4. 达梦、神通等其它数据库保持原有片段
     *
     * @param column    JSON 数组列名，元素为数值 ID
     * @param wrapArray 原有片段是否使用 JSON_ARRAY 包装参数
     * @return 包含 {0} 占位符的 SQL 条件片段
     */
    public static String jsonArrayContains(String column, boolean wrapArray) {
        return jsonArrayContains(getJsonDialect(), column, wrapArray);
    }

    /**
     * 按指定方言生成 JSON 数组包含数值 ID 的条件；原有路径保持 JSON_CONTAINS 片段，{0} 在片段中只出现一次。
     *
     * @param dialect 已识别的 JSON 方言
     * @param column 代码中固定的 JSON 数组列名
     * @param wrapArray 原有片段是否使用 JSON_ARRAY 包装参数
     * @return 包含 {0} 占位符的 SQL 条件片段
     */
    static String jsonArrayContains(Dialect dialect, String column, boolean wrapArray) {
        checkColumn(column);
        switch (dialect) {
            case POSTGRESQL:
                return "CAST(" + column + " AS jsonb) @> CAST(CONCAT('[', COALESCE(CAST(CAST({0} AS BIGINT) AS TEXT), 'null'), ']') AS jsonb)";
            case ORACLE:
                return oracleJsonLongArrayContains(column);
            case SQLSERVER:
                return sqlServerJsonLongArrayContains(column);
            case H2:
                return h2JsonLongArrayContains(column);
            default:
                return wrapArray ? "JSON_CONTAINS(" + column + ", JSON_ARRAY({0}))" : "JSON_CONTAINS(" + column + ", {0})";
        }
    }

    /**
     * Oracle：先用 REGEXP_LIKE 校验整个值为平面 Long / null 数组，再去掉空白、将首尾括号换为逗号，按 ,元素, 精确匹配。
     * 数值按 TM9 格式与固定小数点字符转为文本，不受 NLS 影响；参数为 null 时匹配 null 元素，避免 Oracle 空串即 NULL 的拼接陷阱
     *
     * @param column 代码中固定的 JSON 数组列名
     * @return 包含 {0} 占位符的 SQL 条件片段
     */
    private static String oracleJsonLongArrayContains(String column) {
        // 注意：不能使用 TRANSLATE，CLOB 列超过 4000 字节时会报 ORA-22835；REPLACE 对 CLOB 返回 CLOB
        String text = "REPLACE(REPLACE(REPLACE(" + column + ", CHR(9), ' '), CHR(10), ' '), CHR(13), ' ')";
        return "(REGEXP_LIKE(" + text + ", '" + ORACLE_LONG_ARRAY_PATTERN + "')"
                + " AND NOT REGEXP_LIKE(" + column + ", '" + LONG_OVERFLOW_PATTERN + "')"
                + " AND INSTR(REPLACE(REPLACE(REPLACE(" + text + ", ' ', ''), '[', ','), ']', ','),"
                + " ',' || COALESCE(TO_CHAR(CAST({0} AS NUMBER(19, 0)), 'TM9', 'NLS_NUMERIC_CHARACTERS = ''.,'''), 'null')"
                + " || ',') > 0)";
    }

    /**
     * H2：规则同 Oracle，整体格式使用 H2 专用的 {@link #H2_LONG_ARRAY_PATTERN}，与 Oracle 相同按 INSTR 匹配 ,元素,
     *
     * @param column 代码中固定的 JSON 数组列名
     * @return 包含 {0} 占位符的 SQL 条件片段
     */
    private static String h2JsonLongArrayContains(String column) {
        String text = "REPLACE(REPLACE(REPLACE(" + column + ", CHR(9), ' '), CHR(10), ' '), CHR(13), ' ')";
        return "(REGEXP_LIKE(" + text + ", '" + H2_LONG_ARRAY_PATTERN + "')"
                + " AND NOT REGEXP_LIKE(" + column + ", '" + LONG_OVERFLOW_PATTERN + "')"
                + " AND INSTR(REPLACE(REPLACE(REPLACE(" + text + ", ' ', ''), '[', ','), ']', ','),"
                + " ',' || COALESCE(CAST(CAST({0} AS BIGINT) AS VARCHAR), 'null') || ',') > 0)";
    }

    /**
     * SQL Server 2012+：不使用 OPENJSON（要求 2016+ 且兼容级别 130+），用 XML 校验元素
     *
     * 1. TAB、LF、CR 替换为空格后修剪整个值，要求首尾为 [ ]；括号内只允许数字、-、逗号、空格及 null 的小写字母（BIN2 比较），
     *    此时不含 XML 元字符，按逗号拆成 &lt;r&gt;&lt;i&gt;...&lt;/i&gt;&lt;/r&gt;，其它值拆成空的 &lt;r/&gt;
     * 2. 用 .query('.') 物化一份 XML 副本，再对整个文档执行一次 exist 校验（见 {@link #SQL_SERVER_LONG_ARRAY_XQUERY}）：
     *    直接对内联 CAST 的 XML 执行时可能重复解析，本次验证中 1400 个元素的数组会明显变慢
     * 3. 校验通过后，去掉空格、首尾补逗号，按 ,元素, 用 CHARINDEX 匹配；参数在 SQL 内转为 bigint 再转文本，
     *    兼容 String、Long 参数；为 null 时匹配 null 元素
     *
     * 注意：最低按 SQL Server 2012 的语法编写，实际只在 SQL Server 2017（兼容级别 110）上验收。
     * 表别名使用 yd_j 前缀，避免遮蔽外层查询的别名
     *
     * @param column 代码中固定的 JSON 数组列名
     * @return 包含 {0} 占位符的 SQL 条件片段
     */
    private static String sqlServerJsonLongArrayContains(String column) {
        return "EXISTS (SELECT 1"
                + " FROM (SELECT LTRIM(RTRIM(REPLACE(REPLACE(REPLACE(CAST(" + column + " AS nvarchar(max)),"
                + "CHAR(9),N' '),CHAR(10),N' '),CHAR(13),N' '))) AS doc) yd_jd"
                + " CROSS APPLY (SELECT CASE WHEN LEFT(yd_jd.doc,1)=N'[' AND RIGHT(yd_jd.doc,1)=N']'"
                + " THEN SUBSTRING(yd_jd.doc,2,CASE WHEN LEN(yd_jd.doc)>=2 THEN LEN(yd_jd.doc)-2 ELSE 0 END)"
                + " ELSE NULL END AS body) yd_jb"
                + " CROSS APPLY (SELECT CAST(CASE WHEN yd_jb.body IS NOT NULL"
                + " AND PATINDEX(N'%[^0-9,nul -]%',COALESCE(yd_jb.body,N'') COLLATE Latin1_General_100_BIN2)=0"
                + " AND LTRIM(RTRIM(yd_jb.body))<>N''"
                + " THEN N'<r><i>'+REPLACE(yd_jb.body,N',',N'</i><i>')+N'</i></r>' ELSE N'<r/>' END AS XML) AS tokens) yd_jx"
                + " CROSS APPLY (SELECT yd_jx.tokens.query('.') AS tokens) yd_jm"
                + " WHERE yd_jm.tokens.exist('" + SQL_SERVER_LONG_ARRAY_XQUERY + "') = 1"
                + " AND CHARINDEX(N','+COALESCE(CONVERT(nvarchar(20),CAST({0} AS BIGINT)),N'null')+N',',"
                + "N','+REPLACE(yd_jb.body,N' ',N'')+N',')>0)";
    }

    /**
     * 生成与 max 位数相同、数值更大的十进制数字串的正则，例如 max 为 18 时为 (1[9-9]|[2-9][0-9]{1})
     *
     * @param max 不含符号的十进制数字串
     * @return 正则片段，不含 {0} 这样会被 Wrapper 当作占位符的文本
     */
    static String greaterDigitsPattern(String max) {
        String pattern = null;
        for (int i = max.length() - 1; i >= 0; i--) {
            char digit = max.charAt(i);
            int rest = max.length() - 1 - i;
            String greater = digit == '9' ? null
                    : "[" + (char) (digit + 1) + "-9]" + (rest > 0 ? "[0-9]{" + rest + "}" : "");
            String same = pattern == null ? null : digit + pattern;
            if (same == null) {
                pattern = greater;
            } else {
                pattern = greater == null ? same : "(" + same + "|" + greater + ")";
            }
        }
        return pattern;
    }

    // ========== 行数限制 ==========

    /**
     * 只返回前 rows 行，追加在语句末尾（ORDER BY 之后）；原有片段为 LIMIT rows
     *
     * 仅用于 XML 或注解中手写的 SQL；使用 Wrapper 查询时，使用 BaseMapperX 的 selectListLimitN(queryWrapper, limit) 分页查询
     *
     * 1. Oracle：FETCH FIRST rows ROWS ONLY，要求 Oracle 12c+
     * 2. SQL Server 2012+：OFFSET 0 ROWS FETCH NEXT rows ROWS ONLY；OFFSET 必须跟在 ORDER BY 之后，
     *    语句没有排序时补充 ORDER BY (SELECT NULL)，即不保证返回哪几行，与原有 LIMIT 无排序时一致
     *
     * @param rows    行数，不能为负数；SQL Server 的 FETCH 不支持 0 行
     * @param ordered 语句是否已有 ORDER BY
     * @return SQL 片段
     */
    public static String limitRows(int rows, boolean ordered) {
        return limitRows(getDialect(), rows, ordered);
    }

    /**
     * 生成固定行数限制；负数拒绝，SQL Server 的 FETCH 不接受 0 行。
     *
     * @param dialect 已识别的数据库方言
     * @param rows 固定行数
     * @param ordered 原查询是否已有排序
     * @return 追加在查询末尾的 SQL 片段
     */
    static String limitRows(Dialect dialect, int rows, boolean ordered) {
        if (rows < 0) {
            throw new IllegalArgumentException("行数不能为负数：" + rows);
        }
        if (rows == 0 && dialect == Dialect.SQLSERVER) {
            throw new IllegalArgumentException("SQL Server 的 FETCH 行数必须大于 0");
        }
        return limit(dialect, String.valueOf(rows), ordered);
    }

    /**
     * 只返回前 #{param} 行，行数使用 #{} 绑定；规则同 {@link #limitRows(int, boolean)}
     *
     * 在 XML 或注解中使用：${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@limitParam('limit', true)}
     *
     * @param param   行数的参数名，例如 limit
     * @param ordered 语句是否已有 ORDER BY
     * @return SQL 片段
     */
    public static String limitParam(String param, boolean ordered) {
        return limitParam(getDialect(), param, ordered);
    }

    /**
     * 生成绑定参数的行数限制，参数名通过白名单校验。
     *
     * @param dialect 已识别的数据库方言
     * @param param 行数参数名或属性路径
     * @param ordered 原查询是否已有排序
     * @return 包含 MyBatis 参数占位的 SQL 片段
     */
    static String limitParam(Dialect dialect, String param, boolean ordered) {
        checkParam(param);
        return limit(dialect, "#{" + param + "}", ordered);
    }

    /**
     * 拼装行数限制；rows 仅来自已校验的整数或 MyBatis 参数占位。
     *
     * @param dialect 已识别的数据库方言
     * @param rows 固定整数文本或已校验的参数占位
     * @param ordered 原查询是否已有排序
     * @return 行数限制 SQL 片段
     */
    private static String limit(Dialect dialect, String rows, boolean ordered) {
        switch (dialect) {
            case ORACLE:
                return "FETCH FIRST " + rows + " ROWS ONLY";
            case SQLSERVER:
                return (ordered ? "" : "ORDER BY (SELECT NULL) ") + "OFFSET 0 ROWS FETCH NEXT " + rows + " ROWS ONLY";
            default:
                return "LIMIT " + rows;
        }
    }

    // ========== 分批删除 ==========

    /**
     * 分批删除 column &lt; #{valueParam} 的记录，每次最多删除 #{limitParam} 行；
     * 原有语句为 DELETE FROM table WHERE column &lt; #{valueParam} LIMIT #{limitParam}
     *
     * 1. PostgreSQL：DELETE 不支持 LIMIT，按主键 id 的子查询选出一批
     * 2. Oracle：ROWNUM &lt;= #{limitParam}
     * 3. SQL Server 2012+：按主键 id 的子查询 SELECT TOP (#{limitParam})。
     *    不使用 DELETE TOP (n)，因为 JSqlParser 无法解析，租户、数据权限插件解析 DELETE 时会失败
     *
     * 要求表的主键列为 id；表名、列名只能是代码中固定的常量，值均使用 #{} 绑定
     *
     * 在注解中使用：${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@deleteBatchByLessThan('infra_job_log', 'create_time', 'createTime', 'limit')}
     *
     * @param table      表名
     * @param column     比较的列名
     * @param valueParam 比较值的参数名
     * @param limitParam 每批行数的参数名
     * @return SQL 语句
     */
    public static String deleteBatchByLessThan(String table, String column, String valueParam, String limitParam) {
        return deleteBatchByLessThan(getDialect(), table, column, valueParam, limitParam);
    }

    /**
     * 按方言生成主键为 id 的分批物理删除；当前用于忽略租户的全局清理任务。
     *
     * @param dialect 已识别的数据库方言
     * @param table 代码中固定的表名
     * @param column 代码中固定的时间列名
     * @param valueParam 时间阈值参数名
     * @param limitParam 每批行数参数名
     * @return 参数绑定的 DELETE 语句
     */
    static String deleteBatchByLessThan(Dialect dialect, String table, String column,
                                        String valueParam, String limitParam) {
        checkColumn(table);
        checkColumn(column);
        checkParam(valueParam);
        checkParam(limitParam);
        String condition = column + " < #{" + valueParam + "}";
        String limit = "#{" + limitParam + "}";
        switch (dialect) {
            case POSTGRESQL:
                return "DELETE FROM " + table + " WHERE id IN (SELECT id FROM " + table
                        + " WHERE " + condition + " LIMIT " + limit + ")";
            case ORACLE:
                return "DELETE FROM " + table + " WHERE " + condition + " AND ROWNUM <= " + limit;
            case SQLSERVER:
                return "DELETE FROM " + table + " WHERE id IN (SELECT TOP (" + limit + ") id FROM " + table
                        + " WHERE " + condition + ")";
            default:
                return "DELETE FROM " + table + " WHERE " + condition + " LIMIT " + limit;
        }
    }

    // ========== 方言识别 ==========

    /**
     * 取得当前执行方言；事务内复用已绑定连接，非事务按路由后的数据源缓存。
     *
     * @return 当前执行方言
     */
    static Dialect getDialect() {
        Connection connection = JdbcUtils.getTransactionalConnection();
        if (connection != null) {
            try {
                // 使用真正执行 SQL 的事务连接；不能将其方言缓存到事务内新切换的路由键上
                return resolveDialect(connection.getMetaData());
            } catch (SQLException e) {
                throw new IllegalStateException("获取数据库方言失败", e);
            }
        }
        return getDialect(JdbcUtils.getDataSource());
    }

    /**
     * 按数据源实例缓存方言；识别失败时不写入缓存。
     *
     * @param dataSource 实际路由到的数据源
     * @return 数据库方言
     */
    static Dialect getDialect(DataSource dataSource) {
        return DIALECT_CACHE.computeIfAbsent(dataSource, SqlDialectUtils::detectDialect);
    }

    /**
     * 借用一个连接识别数据源方言，并关闭该次自行获取的连接。
     *
     * @param dataSource 待识别的数据源
     * @return 数据库方言
     */
    private static Dialect detectDialect(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection()) {
            return resolveDialect(conn.getMetaData());
        } catch (SQLException e) {
            throw new IllegalStateException("获取数据库方言失败", e);
        }
    }

    /**
     * 取得当前执行的 JSON 方言；连接与缓存规则同 {@link #getDialect()}，仅 JSON 片段使用
     *
     * @return JSON 方言
     */
    static Dialect getJsonDialect() {
        Connection connection = JdbcUtils.getTransactionalConnection();
        if (connection != null) {
            try {
                return resolveJsonDialect(connection.getMetaData());
            } catch (SQLException e) {
                throw new IllegalStateException("获取数据库方言失败", e);
            }
        }
        return JSON_DIALECT_CACHE.computeIfAbsent(JdbcUtils.getDataSource(), dataSource -> {
            try (Connection conn = dataSource.getConnection()) {
                return resolveJsonDialect(conn.getMetaData());
            } catch (SQLException e) {
                throw new IllegalStateException("获取数据库方言失败", e);
            }
        });
    }

    /**
     * 识别 JSON 方言，其它与 {@link #resolveDialect(DatabaseMetaData)} 一致；日期等其它片段仍保留原有片段：
     * 1. 瀚高原生驱动（jdbc:highgo:）、人大金仓（产品名 KingbaseES）：已验收 jsonb 写法、且不支持 JSON_CONTAINS，按 PostgreSQL 处理
     * 2. openGauss、GaussDB（产品名 openGauss、GaussDB，或产品名为 PostgreSQL、未登记时的原生驱动 jdbc:opengauss:、jdbc:gaussdb:、
     *    jdbc:mogdb:）：项目要求 PG 兼容模式，原有 JSON_CONTAINS 不存在、或对超出 2^53 的相邻编号匹配不精确，按 PostgreSQL 处理
     * 3. H2：不支持 JSON_CONTAINS，使用 {@link Dialect#H2} 的严格平面 Long 数组片段
     *
     * 注意：仅 JSON 片段按上述规则调整，{@link #resolveDialect(DatabaseMetaData)} 的普通片段分类保持不变
     *
     * @param metaData 数据库元数据
     * @return JSON 方言
     * @throws SQLException 读取元数据失败
     */
    static Dialect resolveJsonDialect(DatabaseMetaData metaData) throws SQLException {
        Dialect dialect = resolveDialect(metaData);
        if (dialect != Dialect.ORIGINAL) {
            return dialect;
        }
        String url = StrUtil.nullToEmpty(metaData.getURL()).toLowerCase(Locale.ROOT);
        DbType dbType = DbTypeEnum.find(metaData.getDatabaseProductName());
        if ((url.startsWith(HIGHGO_URL_PREFIX) || StrUtil.startWithAny(url, OPENGAUSS_URL_PREFIXES))
                && (dbType == null || dbType == DbType.POSTGRE_SQL)) {
            return Dialect.POSTGRESQL;
        }
        if (JSON_POSTGRESQL_DB_TYPES.contains(dbType)) {
            return Dialect.POSTGRESQL;
        }
        if (dbType == DbType.H2) {
            return Dialect.H2;
        }
        return dialect;
    }

    /**
     * 根据数据库元数据识别方言
     *
     * 注意：使用 PostgreSQL 官方驱动（jdbc:postgresql:）连接 openGauss、瀚高等兼容 PostgreSQL 的数据库时，
     * 产品名与 URL 均与 PostgreSQL 相同，无法区分，会按 PostgreSQL 处理
     *
     * @param metaData 数据库元数据
     * @return 方言
     * @throws SQLException 读取元数据失败
     */
    static Dialect resolveDialect(DatabaseMetaData metaData) throws SQLException {
        String productName = metaData.getDatabaseProductName();
        String url = StrUtil.nullToEmpty(metaData.getURL()).toLowerCase(Locale.ROOT);
        DbType dbType = DbTypeEnum.find(productName);
        if (dbType == DbType.ORACLE) {
            return Dialect.ORACLE;
        }
        if (dbType == DbType.SQL_SERVER) {
            return metaData.getDatabaseMajorVersion() >= SQL_SERVER_2012_MAJOR_VERSION
                    ? Dialect.SQLSERVER : Dialect.ORIGINAL;
        }
        if (dbType == DbType.POSTGRE_SQL) {
            if (isPostgreSQLVariantUrl(url)) {
                return Dialect.ORIGINAL;
            }
            if (url.contains(":postgresql:")) {
                return Dialect.POSTGRESQL;
            }
            throw unsupported(productName);
        }
        if (ORIGINAL_DB_TYPES.contains(dbType)) {
            return Dialect.ORIGINAL;
        }
        // 产品名未登记时，仅按明确的原生驱动 URL 识别瀚高、MogDB 等，以及 MariaDB
        if (dbType == null && (isPostgreSQLVariantUrl(url) || url.contains(":mariadb:"))) {
            return Dialect.ORIGINAL;
        }
        throw unsupported(productName);
    }

    /**
     * 判断 URL 是否为需要保留原 SQL 路径的 PostgreSQL 兼容产品驱动。
     *
     * @param url 转为小写的 JDBC URL
     * @return 是否命中已登记的兼容产品 URL
     */
    private static boolean isPostgreSQLVariantUrl(String url) {
        return POSTGRESQL_VARIANT_URL_PATTERN.matcher(url).find();
    }

    /**
     * 创建未识别产品的异常，不将完整 JDBC URL 写入消息。
     *
     * @param productName 数据库产品名
     * @return 不支持该产品的异常
     */
    private static IllegalStateException unsupported(String productName) {
        return new IllegalStateException("SQL 方言不支持的数据库产品：" + productName);
    }

    /**
     * 校验代码中固定的表名或列名，拒绝表达式与语句片段。
     *
     * @param column 待校验的表名或列名
     */
    private static void checkColumn(String column) {
        if (!MyBatisUtils.isSafeColumnName(column)) {
            throw new IllegalArgumentException("Invalid column name: " + column);
        }
    }

    /**
     * 校验代码中固定的 ID 列名：在列名校验的基础上，最后一段需要为 id 或以 _id 结尾，避免用于任意业务字符串列。
     *
     * @param column 待校验的列名，可带表别名前缀
     */
    private static void checkIdColumn(String column) {
        checkColumn(column);
        String name = column.substring(column.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!name.equals("id") && !name.endsWith("_id")) {
            throw new IllegalArgumentException("Invalid id column name: " + column);
        }
    }

    /**
     * 校验 MyBatis 参数名或属性路径，拒绝占位符逃逸与 SQL 片段。
     *
     * @param param 待校验的参数名
     */
    private static void checkParam(String param) {
        if (param == null || !PARAM_NAME_PATTERN.matcher(param).matches()) {
            throw new IllegalArgumentException("Invalid param name: " + param);
        }
    }

}
