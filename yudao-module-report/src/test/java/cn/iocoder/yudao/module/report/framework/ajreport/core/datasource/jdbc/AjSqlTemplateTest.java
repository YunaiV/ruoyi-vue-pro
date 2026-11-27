package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.apache.ibatis.mapping.BoundSql;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_PARAM_INCOMPLETE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_TEMPLATE_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjSqlTemplate} 的单元测试类
 *
 * @author 芋道源码
 */
public class AjSqlTemplateTest extends BaseMockitoUnitTest {

    private static final String MYSQL_URL = "jdbc:mysql://127.0.0.1:3306/db";
    private static final String PG_URL = "jdbc:postgresql://127.0.0.1:5432/db";

    private static Map<String, Object> ctx(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static BoundSql parse(String template, Map<String, Object> values) {
        return AjSqlTemplate.parse(template, MYSQL_URL, values, values, null);
    }

    // ========== 原版示例模板（doc/example、文档） ==========

    @Test
    public void testParse_ajExampleTemplates() {
        // 调用：原版示例数据集 aj_report_city_total、aj_report_single_city
        BoundSql total = parse("SELECT city_name,sum(nums) sum_nums  FROM aj_report_city where create_time>='${startTime}'"
                + " and create_time < '${endTime}' group by city_name", ctx("startTime", "2023-05-12", "endTime", "2023-05-13"));
        BoundSql single = parse("SELECT DATE_FORMAT(create_time,'%Y-%m-%d') create_time,sum(nums) sum_nums  FROM aj_report_city"
                + " where city_name ='${city_name}' group by create_time ;", ctx("city_name", "北京"));

        // 断言：引号里的参数整个换成 ?，不含参数的字符串（日期格式）原样保留
        assertEquals("SELECT city_name,sum(nums) sum_nums  FROM aj_report_city where create_time>=? and create_time < ? group by city_name",
                total.getSql());
        assertEquals(Arrays.asList("2023-05-12", "2023-05-13"), AjSqlTemplate.getArgs(total));
        assertEquals("SELECT DATE_FORMAT(create_time,'%Y-%m-%d') create_time,sum(nums) sum_nums  FROM aj_report_city"
                + " where city_name =? group by create_time ;", single.getSql());
        assertEquals(Collections.singletonList("北京"), AjSqlTemplate.getArgs(single));
    }

    // ========== 引号里的参数 ==========

    @Test
    public void testParse_quotedValue_structureUnchanged() {
        // 调用：参数值含引号、注释符、分号、占位符
        BoundSql boundSql = parse("select * from t where a = '${a}' and b = 'x'", ctx("a", "1' or '1'='1; -- ${b}"));

        // 断言：只是一个绑定值，参数值里的占位符不再解析
        assertEquals("select * from t where a = ? and b = 'x'", boundSql.getSql());
        assertEquals(Collections.singletonList("1' or '1'='1; -- ${b}"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_quotedValue_mixedTextAndEscapes() {
        // 调用：LIKE、多个参数、两个单引号转义、MySQL 的 \% 与双引号字符串
        BoundSql like = parse("select * from t where name like '%${k}%' or code = '${a}-''${b}'''", ctx("k", "张", "a", 1, "b", 2));
        BoundSql escape = parse("select * from t where name like '\\%${k}' or n = \"${k}\"", ctx("k", "x"));

        // 断言
        assertEquals("select * from t where name like ? or code = ?", like.getSql());
        assertEquals(Arrays.asList("%张%", "1-'2'"), AjSqlTemplate.getArgs(like));
        assertEquals("select * from t where name like ? or n = ?", escape.getSql());
        assertEquals(Arrays.asList("\\%x", "x"), AjSqlTemplate.getArgs(escape));
    }

    @Test
    public void testParse_quotedValue_nullLikeAj() {
        // 调用，并断言：同源，参数缺失或为 null 时拼入文本 null
        BoundSql boundSql = parse("select * from t where a = '${a}' and b = '${b}'", ctx("b", null));
        assertEquals(Arrays.asList("null", "null"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_quotedValue_nullableNames() {
        // 准备参数：u 是可空参数（登录用户变量），值为 null；v 是可空参数，有值；p 是普通参数，值为 null
        Set<String> serverNames = new HashSet<>(Arrays.asList("u", "v"));
        Map<String, Object> values = ctx("u", null, "v", "alice", "p", null);

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse("select * from t where a = '${u}' and b = \"${u}\" and c = '${v}'"
                + " and d like '%${u}%' and e = '${u}${u}' and f = '${u}''' and g = '${p}'", MYSQL_URL, values, values, null, serverNames);

        // 断言：只由一个可空参数组成、值为 null 的字符串写成 NULL（单引号、MySQL 双引号都是）；有值时同普通参数绑定；
        // 与其他文字、第二个占位符、转义引号写在一起时，以及普通参数，仍按同源拼入文本 null
        assertEquals("select * from t where a = NULL and b = NULL and c = ? and d like ? and e = ? and f = ? and g = ?",
                boundSql.getSql());
        assertEquals(Arrays.asList("alice", "%null%", "nullnull", "null'", "null"), AjSqlTemplate.getArgs(boundSql));
        // 断言：不传可空参数名时与原约定一致
        assertEquals(Arrays.asList("null", "null"), AjSqlTemplate.getArgs(
                AjSqlTemplate.parse("select * from t where a = '${u}' and b = '${p}'", MYSQL_URL, values, values, null)));
    }

    @Test
    public void testParse_quotedValue_serverNullWithPrefix() {
        // 准备参数：u 是服务端参数（登录用户变量），值为 null；v 是服务端参数，有值；p 是普通参数，值为 null
        Set<String> serverNames = new HashSet<>(Arrays.asList("u", "v"));
        Map<String, Object> values = ctx("u", null, "v", "alice", "p", null);
        String template = "select * from t where a = N'${u}' and b = n'${u}' and c in (N'${u}') and d = N'${v}' and e = N'${p}'"
                + " and f = N'%${u}%' and g = case when x = 1 then'${u}'end and h = colN'${u}'";

        // 调用：Oracle、MySQL、PostgreSQL 都有 N'…' 字符串
        for (String url : new String[]{"jdbc:oracle:thin:@//127.0.0.1:1521/orcl", MYSQL_URL, PG_URL}) {
            BoundSql boundSql = AjSqlTemplate.parse(template, url, values, values, null, serverNames);

            // 断言：只由服务端参数组成、值为 null 时，N 前缀一并换成 NULL；有值、普通参数、与其他文字写在一起时同原约定（N 后接 ?）；
            // then'…' 的 N 属于关键字，不是前缀，NULL 与前后的关键字之间补空格；colN 也不是前缀
            assertEquals("select * from t where a = NULL and b = NULL and c in (NULL) and d = N? and e = N?"
                    + " and f = N? and g = case when x = 1 then NULL end and h = colN NULL", boundSql.getSql(), url);
            assertEquals(Arrays.asList("alice", "null", "%null%"), AjSqlTemplate.getArgs(boundSql), url);
        }
    }

    @Test
    public void testParse_quotedValue_serverNullWithPostgresEscapePrefix() {
        // 准备参数：u 是服务端参数，值为 null；v 是服务端参数，有值
        Set<String> serverNames = new HashSet<>(Arrays.asList("u", "v"));
        Map<String, Object> values = ctx("u", null, "v", "alice");
        String template = "select * from t where a = E'${u}' and b = e'${u}' and c = E'${v}' and d = 'x'||E'${u}'";

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse(template, PG_URL, values, values, null, serverNames);

        // 断言：PostgreSQL 系的 E'…' 前缀一并换成 NULL；有值时同原约定
        assertEquals("select * from t where a = NULL and b = NULL and c = E? and d = 'x'||NULL", boundSql.getSql());
        assertEquals(Collections.singletonList("alice"), AjSqlTemplate.getArgs(boundSql));
        // 断言：E 前缀只认 PostgreSQL 系；MySQL 的 E'…' 不是字符串前缀，原样保留
        assertEquals("select * from t where a = E NULL", AjSqlTemplate.parse("select * from t where a = E'${u}'",
                MYSQL_URL, values, values, null, serverNames).getSql());
    }

    @Test
    public void testParse_quotedValue_nullableNames_executeOnH2() throws SQLException {
        // 准备参数：H2 内存库，有一行 name 恰好是文本 'null'
        String url = "jdbc:h2:mem:ajsql_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t(id int, name varchar(20))");
            statement.execute("insert into t values (1, 'null'), (2, 'alice'), (3, null)");
            String template = "select id from t where name = '${u}' order by id";
            Map<String, Object> values = ctx("u", null);

            // 调用，并断言：可空参数为 null 时比较不成立，查不到文本 'null' 的行，也查不到 SQL NULL 的行
            assertEquals(Collections.emptyList(), queryIds(connection,
                    AjSqlTemplate.parse(template, url, values, values, null, Collections.singleton("u"))));
            // 调用，并断言：普通参数按同源约定，匹配文本 'null' 的行
            assertEquals(Collections.singletonList(1), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null)));
        }
    }

    @Test
    public void testParse_serverNames_bindRawValues() {
        // 准备参数：r 是服务端参数（登录角色标识），元素是数字形式的字符串；p 是普通参数；e 是服务端参数的空列表
        Set<String> serverNames = new HashSet<>(Arrays.asList("r", "u", "e"));
        Map<String, Object> values = ctx("r", Arrays.asList("001", "1", "admin"), "u", "007", "p", "001",
                "e", Collections.emptyList(), "cond", "and role_code in (${r})");
        String template = "select * from t where role_code in (${r}) and owner = ${u} and id = ${p} and x in (${e}) ${cond}";

        for (String url : new String[]{MYSQL_URL, PG_URL}) {
            // 调用：cond 是 SQL 片段，片段里的服务端参数同样原样绑定
            BoundSql boundSql = AjSqlTemplate.parse(template, url, values, values, Collections.singleton("cond"), serverNames);

            // 断言：服务端参数的字符串原样绑定，不转数字；普通参数的数字串仍按数字；空列表仍为 NULL
            assertEquals("select * from t where role_code in (?, ?, ?) and owner = ? and id = ? and x in (NULL) and role_code in (?, ?, ?)",
                    boundSql.getSql(), url);
            assertEquals(Arrays.asList("001", "1", "admin", "007", 1L, "001", "1", "admin"), AjSqlTemplate.getArgs(boundSql), url);
            assertEquals(String.class, boundSql.getParameterMappings().get(0).getJavaType(), url);
        }
        // 断言：服务端参数的字符串在 in 里不按逗号拆分
        Map<String, Object> single = ctx("u", "a,b");
        assertEquals(Collections.singletonList("a,b"), AjSqlTemplate.getArgs(AjSqlTemplate.parse(
                "select * from t where owner in (${u})", MYSQL_URL, single, single, null, serverNames)));
    }

    @Test
    public void testParse_serverNames_roleCodesOnH2() throws SQLException {
        // 准备参数：H2 内存库，角色标识 001、1、01 是不同的字符串
        String url = "jdbc:h2:mem:ajsql_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t(id int, role_code varchar(20))");
            statement.execute("insert into t values (1, '001'), (2, '1'), (3, '01')");
            String template = "select id from t where role_code in (${r}) order by id";
            Set<String> serverNames = Collections.singleton("r");

            // 调用，并断言：按字符串比较，只查到标识完全相同的行
            Map<String, Object> values = ctx("r", Collections.singletonList("001"));
            assertEquals(Collections.singletonList(1), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null, serverNames)));
            values = ctx("r", Arrays.asList("1", "admin"));
            assertEquals(Collections.singletonList(2), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null, serverNames)));
            // 调用，并断言：普通参数同源按数字绑定，数据库按数字比较，三行都匹配
            values = ctx("r", Collections.singletonList("001"));
            assertEquals(Arrays.asList(1, 2, 3), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null)));
        }
    }

    @Test
    public void testParse_quotedValue_invalid() {
        // 调用，并断言异常：MySQL 字符串里除 \% \_ 外的反斜杠转义、没有闭合的引号
        assertServiceExceptionCode(() -> parse("select * from t where a = '\\n${a}'", ctx("a", "1")), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        assertServiceExceptionCode(() -> parse("select * from t where a = '${a}", ctx("a", "1")), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        // 不含参数的字符串原样保留，由数据库判断
        assertEquals("select 'a\\'b'", parse("select 'a\\'b'", ctx()).getSql());
    }

    // ========== 引号外的参数 ==========

    @Test
    public void testParse_bareValue_types() {
        // 调用
        BoundSql boundSql = parse("select * from t where id = ${id} and amount > ${amount} and big = ${big} and flag = ${flag}"
                        + " and n = ${n} and s = ${s} and m = ${missing} limit ${size}",
                ctx("id", "5", "amount", "-1.50", "big", "123456789012345678901234567890", "flag", true, "n", 7, "s", "1 or 1=1",
                        "size", "10"));

        // 断言：数字串按数字绑定，数字、布尔原样，其余按字符串，缺失为 NULL 关键字
        assertEquals("select * from t where id = ? and amount > ? and big = ? and flag = ? and n = ? and s = ? and m = NULL limit ?",
                boundSql.getSql());
        assertEquals(Arrays.asList(5L, new BigDecimal("-1.50"), new BigDecimal("123456789012345678901234567890"), true, 7,
                "1 or 1=1", 10L), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_bareValue_lists() {
        // 调用：in (${ids}) 的逗号字符串、带单引号的元素、集合、数组、空集合
        BoundSql text = parse("select * from t where id in (${ids}) and code IN ( ${codes} )", ctx("ids", "1, 2,3", "codes", "'a','b''c'"));
        BoundSql collection = parse("select * from t where id in (${ids}) or k = ${arr}", ctx("ids", Arrays.asList("1", "x"),
                "arr", new String[]{"a", "b"}));
        BoundSql empty = parse("select * from t where id in (${ids})", ctx("ids", Collections.emptyList()));
        // 不是 in 列表的唯一元素时，逗号字符串是一个值
        BoundSql notList = parse("select * from t where id in (0, ${ids}) or v = ${ids}", ctx("ids", "1,2"));

        // 断言
        assertEquals("select * from t where id in (?, ?, ?) and code IN ( ?, ? )", text.getSql());
        assertEquals(Arrays.asList(1L, 2L, 3L, "a", "b'c"), AjSqlTemplate.getArgs(text));
        assertEquals("select * from t where id in (?, ?) or k = ?, ?", collection.getSql());
        assertEquals(Arrays.asList(1L, "x", "a", "b"), AjSqlTemplate.getArgs(collection));
        assertEquals("select * from t where id in (NULL)", empty.getSql());
        assertTrue(AjSqlTemplate.getArgs(empty).isEmpty());
        assertEquals("select * from t where id in (0, ?) or v = ?", notList.getSql());
        assertEquals(Arrays.asList("1,2", "1,2"), AjSqlTemplate.getArgs(notList));
    }

    @Test
    public void testParse_structurePositions() {
        // 调用，并断言：表名、列名、函数名的位置也只得到绑定值，由数据库报语法错误
        BoundSql boundSql = parse("select ${fn}(1) from ${tbl} order by ${col}", ctx("fn", "sleep", "tbl", "t where 1=1", "col", "id"));
        assertEquals("select ?(1) from ? order by ?", boundSql.getSql());
        // 调用，并断言异常：引号里的标识符不能绑定
        assertServiceExceptionCode(() -> parse("select `${col}` from t", ctx("col", "id")), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        assertServiceExceptionCode(() -> AjSqlTemplate.parse("select \"${col}\" from t", PG_URL, ctx("col", "id"), null, null),
                AJ_DATA_SET_SQL_TEMPLATE_INVALID);
    }

    @Test
    public void testParse_commentsAndPlaceholderErrors() {
        // 调用，并断言：注释原样保留，不取参数值
        BoundSql boundSql = parse("select 1 -- ${a} '\n# ${a}\n/* '${a}' */ from t where a = ${a}", ctx("a", "x"));
        assertEquals("select 1 -- ${a} '\n# ${a}\n/* '${a}' */ from t where a = ?", boundSql.getSql());
        assertEquals(Collections.singletonList("x"), AjSqlTemplate.getArgs(boundSql));
        // SQL Server：-- 行注释到 CR 或 LF 结束，单独的 CR、CRLF 原样保留，之后的列表参数按顺序绑定
        String crTemplate = "select id from t -- ${a}\rwhere id in (${members}) -- ${a}\r\nand b = ${b} -- ${a}\nand c = ${a}";
        Map<String, Object> crValues = ctx("a", "x", "b", 3, "members", Arrays.asList(2, "6"));
        boundSql = AjSqlTemplate.parse(crTemplate, "jdbc:sqlserver://127.0.0.1:1433", crValues, null, null);
        assertEquals("select id from t -- ${a}\rwhere id in (?, ?) -- ${a}\r\nand b = ? -- ${a}\nand c = ?", boundSql.getSql());
        assertEquals(Arrays.asList(2, 6L, 3, "x"), AjSqlTemplate.getArgs(boundSql));
        // jTDS 写法同 SQL Server，大小写不敏感
        assertEquals(boundSql.getSql(), AjSqlTemplate.parse(crTemplate, "JDBC:JTDS:SQLSERVER://127.0.0.1:1433", crValues, null, null).getSql());
        // MySQL 对照：单独的 CR 不结束行注释（MySQL 仍当作注释内容），注释只到 LF，CR 后的参数不绑定
        boundSql = AjSqlTemplate.parse(crTemplate, MYSQL_URL, crValues, null, null);
        assertEquals("select id from t -- ${a}\rwhere id in (${members}) -- ${a}\r\nand b = ? -- ${a}\nand c = ?", boundSql.getSql());
        assertEquals(Arrays.asList(3, "x"), AjSqlTemplate.getArgs(boundSql));
        // 非 MySQL 系：# 不是注释
        assertEquals("select a # ?", AjSqlTemplate.parse("select a # ${b}", PG_URL, ctx("b", 1), null, null).getSql());
        // 调用，并断言异常：占位符没有闭合、嵌套，同源报参数替换不完整
        assertServiceException(() -> parse("select ${a", ctx()), AJ_DATA_SET_PARAM_INCOMPLETE);
        assertServiceException(() -> parse("select '${a'", ctx()), AJ_DATA_SET_PARAM_INCOMPLETE);
        assertServiceException(() -> parse("select ${a${b}}", ctx()), AJ_DATA_SET_PARAM_INCOMPLETE);
        // 没有参数、空白模板
        assertEquals("select 1", parse("select 1", null).getSql());
        assertEquals("", parse(null, null).getSql());
    }

    // ========== SQL 片段 ==========

    @Test
    public void testParse_sqlFragment() {
        // 准备参数：校验脚本把 city_name 换成 where 条件（原版文档「不传参则查询全部」的写法），片段里引用参数自身
        Map<String, Object> raw = ctx("city_name", "北京", "n", "3");
        Map<String, Object> values = ctx("city_name", "where city_name = '${city_name}' and n > ${n}", "n", "3");
        Set<String> fragments = new HashSet<>(Collections.singletonList("city_name"));

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse("select * from aj_report_city ${city_name} group by create_time",
                MYSQL_URL, values, raw, fragments);

        // 断言：片段是语句结构，片段里的参数取原始值绑定
        assertEquals("select * from aj_report_city where city_name = ? and n > ? group by create_time", boundSql.getSql());
        assertEquals(Arrays.asList("北京", 3L), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_sqlFragment_emptyAndQuoted() {
        // 准备参数：片段参数 cond 为空串；片段参数 d 出现在引号里
        Set<String> fragments = new HashSet<>(Arrays.asList("cond", "d"));
        Map<String, Object> values = ctx("cond", "", "d", "2026-01-01");

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse("select * from t ${cond} where d = '${d}'", MYSQL_URL,
                values, ctx("cond", "x", "d", "today"), fragments);

        // 断言：空串片段去掉条件；引号里只是绑定值，取替换值（同源，例如脚本把日期换成当天）
        assertEquals("select * from t  where d = ?", boundSql.getSql());
        assertEquals(Collections.singletonList("2026-01-01"), AjSqlTemplate.getArgs(boundSql));
        // 不是片段参数时，即使值像 SQL 也只是绑定值
        assertEquals(Collections.singletonList("where 1=1"), AjSqlTemplate.getArgs(AjSqlTemplate.parse("select * from t ${cond}",
                MYSQL_URL, ctx("cond", "where 1=1"), null, null)));
    }

    @Test
    public void testBind_postgresqlStringLiteralUntyped() throws SQLException {
        // 准备参数：PostgreSQL 数据源，引号里的参数、in 列表里带引号的元素、引号外的参数
        BoundSql boundSql = AjSqlTemplate.parse("select * from t where d >= '${d}' and code in (${codes}) and id = ${id} and n = ${n}",
                PG_URL, ctx("d", "2024-01-01", "codes", "'a',2", "id", "3", "n", "x"), null, null);
        PreparedStatement statement = org.mockito.Mockito.mock(PreparedStatement.class);

        // 调用
        AjSqlTemplate.bind(statement, boundSql);

        // 断言：字符串字面量按未指定类型绑定（同字面量由数据库推断类型），其余按值的类型绑定
        org.mockito.Mockito.verify(statement).setObject(1, "2024-01-01", java.sql.Types.OTHER);
        org.mockito.Mockito.verify(statement).setObject(2, "a", java.sql.Types.OTHER);
        org.mockito.Mockito.verify(statement).setLong(3, 2L);
        org.mockito.Mockito.verify(statement).setLong(4, 3L);
        org.mockito.Mockito.verify(statement).setString(5, "x");
        // MySQL：字符串字面量按字符串绑定
        PreparedStatement mysql = org.mockito.Mockito.mock(PreparedStatement.class);
        AjSqlTemplate.bind(mysql, parse("select * from t where d >= '${d}'", ctx("d", "2024-01-01")));
        org.mockito.Mockito.verify(mysql).setString(1, "2024-01-01");
    }

    @Test
    public void testBind_domesticPostgresqlUrlsUntyped() throws SQLException {
        // 准备参数：瀚高、GaussDB、MogDB 的原生驱动连接串（UP-F16），同 PostgreSQL 系
        Set<String> serverNames = Collections.singleton("u");
        Map<String, Object> nullValues = ctx("u", null);
        for (String url : Arrays.asList(" JDBC:HIGHGO://h:5866/highgo", "jdbc:gaussdb://h:8000/postgres", "jdbc:opengauss://h:15432/postgres")) {
            BoundSql boundSql = AjSqlTemplate.parse("select * from t where d >= '${d}' and n = '${n}'", url,
                    ctx("d", "2024-01-01", "n", "a"), null, null);
            PreparedStatement statement = org.mockito.Mockito.mock(PreparedStatement.class);

            // 调用
            AjSqlTemplate.bind(statement, boundSql);

            // 断言：字符串字面量按未指定类型绑定
            org.mockito.Mockito.verify(statement).setObject(1, "2024-01-01", java.sql.Types.OTHER);
            org.mockito.Mockito.verify(statement).setObject(2, "a", java.sql.Types.OTHER);
            // 断言：E'…' 按 PostgreSQL 系的字符串前缀，服务端参数为 null 时一并换成 NULL
            assertEquals("select * from t where a = NULL", AjSqlTemplate.parse("select * from t where a = E'${u}'",
                    url, nullValues, nullValues, null, serverNames).getSql(), url);
        }
        // 神通不是 PostgreSQL 系：字符串字面量按字符串绑定
        PreparedStatement oscar = org.mockito.Mockito.mock(PreparedStatement.class);
        AjSqlTemplate.bind(oscar, AjSqlTemplate.parse("select * from t where d >= '${d}'", "jdbc:oscar://h:2003/OSRDB",
                ctx("d", "2024-01-01"), null, null));
        org.mockito.Mockito.verify(oscar).setString(1, "2024-01-01");
    }

    // ========== 绑定、包装 ==========

    @Test
    public void testBindAndWrap_executeOnH2() throws SQLException {
        // 准备参数：H2 内存库
        String url = "jdbc:h2:mem:ajsql_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("create table t(id int, name varchar(20), d date)");
                statement.execute("insert into t values (1, 'a', date '2024-01-01'), (2, 'b''x', date '2024-02-01'), (3, null, null)");
            }
            BoundSql boundSql = AjSqlTemplate.parse("select id from t where (name = '${name}' or id in (${ids}) or d >= '${d}'"
                    + " or name = ${missing}) and id < ${max} order by id", url, ctx("name", "b'x", "ids", "1", "d", "2024-02-01",
                    "max", "9"), null, null);
            BoundSql count = AjSqlTemplate.wrap(boundSql, "select count(1) from (", "\n) as c");

            // 调用，并断言：字符串、列表、日期字符串、NULL、数字都能绑定执行
            assertEquals(Arrays.asList(1, 2), queryIds(connection, boundSql));
            assertEquals(Collections.singletonList(2), queryIds(connection, count));
        }
    }

    private static List<Integer> queryIds(Connection connection, BoundSql boundSql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
            AjSqlTemplate.bind(statement, boundSql);
            List<Integer> ids = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt(1));
                }
            }
            return ids;
        }
    }

}
