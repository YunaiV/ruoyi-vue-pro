package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.PostgreDialect;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_PARAM_INCOMPLETE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_DYNAMIC_INVALID;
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

    // 原版示例模板（doc/example、文档）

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
        // 调用
        BoundSql boundSql = parse("select * from t where a = '${a}' and b = '${b}'", ctx("b", null));
        // 断言：同源，参数缺失或为 null 时拼入文本 null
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

        for (String url : new String[]{"jdbc:oracle:thin:@//127.0.0.1:1521/orcl", MYSQL_URL, PG_URL}) {
            // 调用：Oracle、MySQL、PostgreSQL 都有 N'…' 字符串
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
        // 断言：PostgreSQL 系的 E'…' 前缀一并换成 NULL；有值时前缀一并换成 ?
        assertEquals("select * from t where a = NULL and b = NULL and c = ? and d = 'x'||NULL", boundSql.getSql());
        assertEquals(Collections.singletonList("alice"), AjSqlTemplate.getArgs(boundSql));
        // 断言：E 前缀只认 PostgreSQL 系；MySQL 的 E'…' 不是字符串前缀，原样保留
        assertEquals("select * from t where a = E NULL", AjSqlTemplate.parse("select * from t where a = E'${u}'",
                MYSQL_URL, values, values, null, serverNames).getSql());
    }

    @Test
    public void testParse_postgresEscapeString_boundValue() {
        // 调用：含参数的 E'…'、e'…' 整段换成一个 ?；不含参数的 E'…' 原样
        BoundSql boundSql = AjSqlTemplate.parse("select E'it\\'s' as a from t where b = e'${v}' and c like E'%${v}%'",
                PG_URL, ctx("v", "it's"), null, null);
        // 断言：不留下 E?，绑定值保留原值和整段文字
        assertEquals("select E'it\\'s' as a from t where b = ? and c like ?", boundSql.getSql());
        assertEquals(Arrays.asList("it's", "%it's%"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_postgresEscapeString_skippedAsLiteral() {
        // 调用：PostgreSQL 系的 E'…'（大小写均可）里反斜杠转义引号、反斜杠；普通字符串里的反斜杠只是文字
        String template = "select E'it\\'s' as a, e'C:\\\\' as b, 'C:\\' as c, E'\\'' as d from t"
                + " where id = ${id} and name = '${name}'";
        for (String url : Arrays.asList(PG_URL, "jdbc:opengauss://h:5432/d", "jdbc:kingbase8://h:54321/d")) {
            BoundSql boundSql = AjSqlTemplate.parse(template, url, ctx("id", 1, "name", "n"), null, null);
            // 断言：E'…' 整段原样，之后的占位符照常绑定
            assertEquals("select E'it\\'s' as a, e'C:\\\\' as b, 'C:\\' as c, E'\\'' as d from t where id = ? and name = ?",
                    boundSql.getSql(), url);
            assertEquals(Arrays.asList(1, "n"), AjSqlTemplate.getArgs(boundSql), url);
        }

        // 调用
        BoundSql like = AjSqlTemplate.parse("select * from t where p LIKE'C:\\' and id = ${id}", PG_URL, ctx("id", 1), null, null);
        // 断言：前缀须完整，LIKE'C:\' 的 E 属于关键字，字符串仍到 \' 结束
        assertEquals("select * from t where p LIKE'C:\\' and id = ?", like.getSql());
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(like));

        // 调用
        BoundSql dynamic = AjSqlTemplate.parse("--#dynamic\nselect E'--#if \\'' as a from t\n--#if id\nwhere id = ${id}\n--#end",
                PG_URL, ctx("id", 1), null, null);
        // 断言：动态 SQL 同样跳过 E'…'，里面的 --# 只是文字
        assertEquals("select E'--#if \\'' as a from t\nwhere id = ?\n", dynamic.getSql());
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(dynamic));

        // 调用
        BoundSql escaped = AjSqlTemplate.parse("select * from t where a like E'%${k}%'", PG_URL, ctx("k", "x"), null, null);
        // 断言：E'…' 含参数时没有反斜杠转义照常绑定；有反斜杠转义时报错（E'\%' 是 %，换成绑定值含义会变）
        assertEquals("select * from t where a like ?", escaped.getSql());
        assertEquals(Collections.singletonList("%x%"), AjSqlTemplate.getArgs(escaped));
        assertServiceExceptionCode(() -> AjSqlTemplate.parse("select * from t where a like E'\\%${k}'", PG_URL,
                ctx("k", "x"), null, null), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        // 断言：非 PostgreSQL 系没有 E'…'，同原来
        assertEquals("select * from t where a like E?", AjSqlTemplate.parse("select * from t where a like E'\\%${k}'",
                "jdbc:oracle:thin:@//127.0.0.1:1521/orcl", ctx("k", "x"), null, null).getSql());
    }

    @Test
    public void testParse_quotedValue_nullableNames_executeOnH2() throws SQLException {
        // H2 内存库，有一行 name 恰好是文本 'null'
        String url = "jdbc:h2:mem:ajsql_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t(id int, name varchar(20))");
            statement.execute("insert into t values (1, 'null'), (2, 'alice'), (3, null)");
            String template = "select id from t where name = '${u}' order by id";
            Map<String, Object> values = ctx("u", null);

            // 可空参数为 null 时比较不成立，查不到文本 'null' 的行，也查不到 SQL NULL 的行
            assertEquals(Collections.emptyList(), queryIds(connection,
                    AjSqlTemplate.parse(template, url, values, values, null, Collections.singleton("u"))));
            // 普通参数按同源约定，匹配文本 'null' 的行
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
        // H2 内存库，角色标识 001、1、01 是不同的字符串
        String url = "jdbc:h2:mem:ajsql_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table t(id int, role_code varchar(20))");
            statement.execute("insert into t values (1, '001'), (2, '1'), (3, '01')");
            String template = "select id from t where role_code in (${r}) order by id";
            Set<String> serverNames = Collections.singleton("r");

            // 按字符串比较，只查到标识完全相同的行
            Map<String, Object> values = ctx("r", Collections.singletonList("001"));
            assertEquals(Collections.singletonList(1), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null, serverNames)));
            values = ctx("r", Arrays.asList("1", "admin"));
            assertEquals(Collections.singletonList(2), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null, serverNames)));

            // 普通参数同源按数字绑定，数据库按数字比较，三行都匹配
            values = ctx("r", Collections.singletonList("001"));
            assertEquals(Arrays.asList(1, 2, 3), queryIds(connection, AjSqlTemplate.parse(template, url, values, values, null)));
        }
    }

    @Test
    public void testParse_quotedValue_invalid() {
        // 调用，并断言异常：MySQL 字符串里除 \% \_ 外的反斜杠转义、没有闭合的引号
        assertServiceExceptionCode(() -> parse("select * from t where a = '\\n${a}'", ctx("a", "1")), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        assertServiceExceptionCode(() -> parse("select * from t where a = '${a}", ctx("a", "1")), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        // 断言
        // 不含参数的字符串原样保留，由数据库判断
        assertEquals("select 'a\\'b'", parse("select 'a\\'b'", ctx()).getSql());
    }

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
        // 调用
        BoundSql boundSql = parse("select ${fn}(1) from ${tbl} order by ${col}", ctx("fn", "sleep", "tbl", "t where 1=1", "col", "id"));
        // 断言：表名、列名、函数名的位置也只得到绑定值，由数据库报语法错误
        assertEquals("select ?(1) from ? order by ?", boundSql.getSql());

        // 调用，并断言异常：引号里的标识符不能绑定
        assertServiceExceptionCode(() -> parse("select `${col}` from t", ctx("col", "id")), AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        assertServiceExceptionCode(() -> AjSqlTemplate.parse("select \"${col}\" from t", PG_URL, ctx("col", "id"), null, null),
                AJ_DATA_SET_SQL_TEMPLATE_INVALID);
    }

    @Test
    public void testParse_standardDialects_damengAndOracle() {
        // 达梦、Oracle 等没有单独区分的数据库，按标准 SQL 的词法：单引号是字符串（反斜杠不转义）、双引号是标识符、只认 -- 与 /* */ 注释
        String template = "select \"NAME\" from t where p = 'C:\\' and a = '${a}' and b = ${b} -- ${a}\n# ${b} /* '${a}' */";
        for (String url : new String[]{"jdbc:dm://127.0.0.1:5236", "jdbc:oracle:thin:@//127.0.0.1:1521/orcl"}) {
            // 调用
            BoundSql boundSql = AjSqlTemplate.parse(template, url, ctx("a", "x", "b", 2), null, null);
            // 断言：反斜杠之后的 '${a}' 仍在引号外开始，绑定为字符串；# 不是注释
            assertEquals("select \"NAME\" from t where p = 'C:\\' and a = ? and b = ? -- ${a}\n# ? /* '${a}' */", boundSql.getSql(), url);
            assertEquals(Arrays.asList("x", 2, 2), AjSqlTemplate.getArgs(boundSql), url);

            // 调用，并断言异常：双引号里是标识符，不能绑定
            assertServiceExceptionCode(() -> AjSqlTemplate.parse("select \"${col}\" from t", url, ctx("col", "id"), null, null),
                    AJ_DATA_SET_SQL_TEMPLATE_INVALID);
        }
    }

    @Test
    public void testParse_commentsAndPlaceholderErrors() {
        // 调用
        BoundSql boundSql = parse("select 1 -- ${a} '\n# ${a}\n/* '${a}' */ from t where a = ${a}", ctx("a", "x"));
        // 断言：注释原样保留，不取参数值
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
        // 断言
        // 没有参数、空白模板
        assertEquals("select 1", parse("select 1", null).getSql());
        assertEquals("", parse(null, null).getSql());
    }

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

    // 动态 SQL（UP-F15）

    @Test
    public void testParse_dynamic_ifKeepsWhenHasValue() {
        // 准备参数：可选条件，--#if 独占一行、带缩进
        String template = "--#dynamic\n"
                + "select id from t\n"
                + "where 1 = 1\n"
                + "  --#if status\n"
                + "  and status = ${status}\n"
                + "  --#end\n"
                + "  --#if flag\n"
                + "  and flag = ${flag}\n"
                + "  --#end\n"
                + "  --#if name\n"
                + "  and name like '%${name}%'\n"
                + "  --#end\n"
                + "  --#if ids\n"
                + "  and id in (${ids})\n"
                + "  --#end\n"
                + "order by id";

        // 调用：0、false 有值；空白字符串、空列表没有值
        BoundSql zero = parse(template, ctx("status", 0, "flag", false, "name", "  ", "ids", Collections.emptyList()));
        // 调用：都没有值（缺失、null）
        BoundSql none = parse(template, ctx("status", null));
        // 调用：字符串、列表有值
        BoundSql all = parse(template, ctx("name", "张", "ids", Arrays.asList(1, 2)));
        // 断言：只保留有值的条件，指令行整行去掉；参数值仍是绑定值
        assertEquals("select id from t\nwhere 1 = 1\n  and status = ?\n  and flag = ?\norder by id", zero.getSql());
        assertEquals(Arrays.asList(0, false), AjSqlTemplate.getArgs(zero));
        assertEquals("select id from t\nwhere 1 = 1\norder by id", none.getSql());
        assertTrue(AjSqlTemplate.getArgs(none).isEmpty());
        assertEquals("select id from t\nwhere 1 = 1\n  and name like ?\n  and id in (?, ?)\norder by id", all.getSql());
        assertEquals(Arrays.asList("%张%", 1, 2), AjSqlTemplate.getArgs(all));
    }

    @Test
    public void testParse_dynamic_nestedIfElseifElse() {
        // 准备参数：嵌套的 --#if !、--#else，外层 --#elseif、--#else
        String template = "--#dynamic\n"
                + "select id from t where 1 = 1\n"
                + "--#if type\n"
                + "  --#if !sub\n"
                + "  and type = ${type}\n"
                + "  --#else\n"
                + "  and type = ${type} and sub = '${sub}'\n"
                + "  --#end\n"
                + "--#elseif kw\n"
                + "  and name like '%${kw}%'\n"
                + "--#else\n"
                + "  and status = 'A'\n"
                + "--#end\n"
                + "order by id";

        // 调用
        BoundSql typeOnly = parse(template, ctx("type", 1, "kw", "k"));
        BoundSql typeAndSub = parse(template, ctx("type", "2", "sub", "x"));
        BoundSql kwOnly = parse(template, ctx("kw", "k"));
        BoundSql none = parse(template, ctx());
        // 断言：只保留第一个成立的分支；内层分支按 sub 选择；都不成立时保留 --#else
        assertEquals("select id from t where 1 = 1\n  and type = ?\norder by id", typeOnly.getSql());
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(typeOnly));
        assertEquals("select id from t where 1 = 1\n  and type = ? and sub = ?\norder by id", typeAndSub.getSql());
        assertEquals(Arrays.asList(2L, "x"), AjSqlTemplate.getArgs(typeAndSub));
        assertEquals("select id from t where 1 = 1\n  and name like ?\norder by id", kwOnly.getSql());
        assertEquals(Collections.singletonList("%k%"), AjSqlTemplate.getArgs(kwOnly));
        assertEquals("select id from t where 1 = 1\n  and status = 'A'\norder by id", none.getSql());
        assertTrue(AjSqlTemplate.getArgs(none).isEmpty());
    }

    @Test
    public void testParse_dynamic_forKeepsItemOrder() {
        // 按关键字列表重复 like 条件，用 or 连接；前后各有普通参数
        String template = "--#dynamic\n"
                + "select id from t where status = '${status}'\n"
                + "--#if kws\n"
                + "and (\n"
                + "  --#for kw in kws join or\n"
                + "  name like '%${kw}%'\n"
                + "  --#end\n"
                + ")\n"
                + "--#end\n"
                + "and id > ${min}";
        String expectedSql = "select id from t where status = ?\nand (\n  name like ?\n or name like ?\n or name like ?\n)\nand id > ?";
        List<Object> expectedArgs = Arrays.asList("A", "%b%", "%a%", "%c%", 5);

        // 列表、数组、逗号分隔的字符串（预览的示例值）结果相同，绑定值按列表顺序，循环体里的值不拼进 SQL
        for (Object kws : new Object[]{Arrays.asList("b", "a", "c"), new String[]{"b", "a", "c"}, "b, a,'c'"}) {
            BoundSql boundSql = parse(template, ctx("status", "A", "kws", kws, "min", 5));
            assertEquals(expectedSql, boundSql.getSql());
            assertEquals(expectedArgs, AjSqlTemplate.getArgs(boundSql));
        }

        // 列表项是 SQL 文本时仍只是绑定值
        BoundSql injected = parse(template, ctx("status", "A", "kws", Collections.singletonList("x' or '1'='1"), "min", 5));
        assertEquals("select id from t where status = ?\nand (\n  name like ?\n)\nand id > ?", injected.getSql());
        assertEquals(Arrays.asList("A", "%x' or '1'='1%", 5), AjSqlTemplate.getArgs(injected));
        // 空列表、空串时整段条件去掉
        assertEquals("select id from t where status = ?\nand id > ?",
                parse(template, ctx("status", "A", "kws", "", "min", 5)).getSql());
    }

    @Test
    public void testParse_dynamic_forWithIfSkipsBlankItems() {
        // 准备参数：循环体里按当前项判断；数字串按数字绑定
        String template = "--#dynamic\n"
                + "select id from t where\n"
                + "--#for v in vals join or\n"
                + "  --#if v\n"
                + "  id = ${v}\n"
                + "  --#end\n"
                + "--#end";

        // 调用
        BoundSql boundSql = parse(template, ctx("vals", Arrays.asList(3, null, "", 0, "7")));
        // 断言：null、空串这两项的循环体为空，不留下连续的 or；0 有值
        assertEquals("select id from t where\n  id = ?\n or id = ?\n or id = ?\n", boundSql.getSql());
        assertEquals(Arrays.asList(3, 0, 7L), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_dynamic_nestedForAndShadow() {
        // 准备参数：嵌套循环，内层用同名变量；循环结束后变量恢复为同名参数
        String template = "--#dynamic\n"
                + "select ${x} as a from t where\n"
                + "--#for x in groups join and\n"
                + "(\n"
                + "--#for x in x join ,\n"
                + "${x}\n"
                + "--#end\n"
                + ")\n"
                + "--#end\n"
                + "and b = ${x}";

        // 调用
        BoundSql boundSql = parse(template, ctx("x", "p", "groups", Arrays.asList(Arrays.asList(1, 2), Collections.singletonList(3))));
        // 断言：外层按组、内层按组内元素，绑定顺序同列表顺序
        assertEquals("select ? as a from t where\n(\n?\n , ?\n)\n and (\n?\n)\nand b = ?", boundSql.getSql());
        assertEquals(Arrays.asList("p", 1, 2, 3, "p"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testParse_dynamic_serverListItemsBoundAsServerValues() {
        // 准备参数：登录用户的角色标识列表，与普通参数列表对比
        String template = "--#dynamic\n"
                + "select id from t where\n"
                + "--#for r in %s join or\n"
                + "role = ${r}\n"
                + "--#end";
        Map<String, Object> values = ctx("loginRoleCodes", Arrays.asList("001", "1"), "codes", "001, 1");

        // 调用
        BoundSql server = AjSqlTemplate.parse(String.format(template, "loginRoleCodes"), MYSQL_URL, values, values, null,
                Collections.singleton("loginRoleCodes"));
        BoundSql normal = AjSqlTemplate.parse(String.format(template, "codes"), MYSQL_URL, values, values, null,
                Collections.singleton("loginRoleCodes"));
        // 断言：服务端参数的项原样按字符串绑定；普通参数的项同引号外的规则，数字串转数字
        assertEquals("select id from t where\nrole = ?\n or role = ?\n", server.getSql());
        assertEquals(Arrays.asList("001", "1"), AjSqlTemplate.getArgs(server));
        assertEquals(Arrays.asList(1L, 1L), AjSqlTemplate.getArgs(normal));
    }

    @Test
    public void testParse_dynamic_emptyListInStillNull() {
        // 调用
        BoundSql boundSql = parse("--#dynamic\nselect id from t where id in (${ids})", ctx("ids", Collections.emptyList()));
        // 断言：动态 SQL 里没有用 --#if 包起来的 in 列表，空列表照旧为 in (NULL)
        assertEquals("select id from t where id in (NULL)", boundSql.getSql());
        assertTrue(AjSqlTemplate.getArgs(boundSql).isEmpty());
    }

    @Test
    public void testParse_notDynamic_unchanged() {
        // 没有 --#dynamic 的旧 SQL 里碰巧有 --# 注释
        String template = "select id from t where 1 = 1\n--#if a\n and a = ${a}\n--#end\n and id in (${ids})";
        Map<String, Object> values = ctx("a", null, "ids", Collections.emptyList());

        // 注释原样保留，占位符同原来绑定（null 为 NULL、空列表为 NULL）
        BoundSql old = parse(template, values);
        assertEquals("select id from t where 1 = 1\n--#if a\n and a = NULL\n--#end\n and id in (NULL)", old.getSql());
        assertTrue(AjSqlTemplate.getArgs(old).isEmpty());
        // --#dynamic 不在第一行、后面还有其他文字时都不开启
        assertEquals("select 1\n--#dynamic\n" + old.getSql(), parse("select 1\n--#dynamic\n" + template, values).getSql());
        assertEquals("--#dynamic on\n" + old.getSql(), parse("--#dynamic on\n" + template, values).getSql());
    }

    @Test
    public void testParse_dynamic_directiveOnlyOutsideStringsAndComments() {
        // 调用：字符串、块注释、普通行注释里的 --#，以及 SQL 片段里的 --#
        BoundSql boundSql = parse("--#dynamic\nselect '--#if x' as a /* --#end */ from t\n-- --#else\nwhere b = ${b}", ctx("b", 1));
        Map<String, Object> values = ctx("cond", "and c = ${c} --#end", "c", 2);
        BoundSql fragment = AjSqlTemplate.parse("--#dynamic\nselect id from t where 1 = 1 ${cond}", MYSQL_URL, values,
                values, Collections.singleton("cond"));
        // 断言：都不是指令，原样保留
        assertEquals("select '--#if x' as a /* --#end */ from t\n-- --#else\nwhere b = ?", boundSql.getSql());
        assertEquals("select id from t where 1 = 1 and c = ? --#end", fragment.getSql());
        assertEquals(Collections.singletonList(2), AjSqlTemplate.getArgs(fragment));
    }

    @Test
    public void testParse_dynamic_invalid() {
        // 调用，并断言异常：没有闭合、多余的结束、else 之后的分支、无法识别的指令、循环里的 else、不支持的分隔符
        String[] templates = {
                "select 1\n--#if a\nand 1",
                "select 1\n--#end",
                "select 1\n--#if a\n--#else\n--#elseif b\n--#end",
                "select 1\n--#unless a\n--#end",
                "select 1\n--#if ${a}\n--#end",
                "select 1\n--#for x in xs\n${x}\n--#else\n--#end",
                "select 1\n--#for x in xs join ;\n--#end",
                "select 1\n--#for x in xs\n${x}",
                // 外层 --#if 不成立、内层列表为空：结构错误照样报出，不随参数值时有时无
                "select 1\n--#if a\n--#for x in xs\n--#end",
        };
        for (String template : templates) {
            assertServiceExceptionCode(() -> parse("--#dynamic\n" + template, ctx()), AJ_DATA_SET_SQL_DYNAMIC_INVALID);
        }

        // 调用，并断言异常：不成立的分支里的绑定错误同样报出
        assertServiceExceptionCode(() -> parse("--#dynamic\nselect 1\n--#if a\nselect `${a}`\n--#end", ctx()),
                AJ_DATA_SET_SQL_TEMPLATE_INVALID);
    }

    @Test
    public void testParse_dynamic_inListDecidedAfterExpansion() {
        // 准备参数：指令写在 in 括号里，保留的分支只有 ${ids}
        String template = "--#dynamic\nselect id from t where id in (\n--#if ids\n${ids}\n--#else\nNULL\n--#end\n) order by id";

        // 调用
        BoundSql csv = parse(template, ctx("ids", "2,3"));
        // 断言：展开后是 in 括号里的唯一元素，逗号分隔的字符串照旧拆成多个值，带引号的元素按字符串
        assertEquals("select id from t where id in (\n?, ?\n) order by id", csv.getSql());
        assertEquals(Arrays.asList(2L, 3L), AjSqlTemplate.getArgs(csv));
        assertEquals(Arrays.asList("007", "a"), AjSqlTemplate.getArgs(parse(template, ctx("ids", "'007', 'a'"))));

        // 调用
        BoundSql none = parse(template, ctx("ids", ""));
        // 断言：没有值时走 --#else
        assertEquals("select id from t where id in (\nNULL\n) order by id", none.getSql());
        assertTrue(AjSqlTemplate.getArgs(none).isEmpty());

        // 准备参数：括号里另有按条件保留的元素
        String withExtra = "--#dynamic\nselect id from t where id in (\n${ids}\n--#if extra\n, ${extra}\n--#end\n)";

        // 调用
        BoundSql extra = parse(withExtra, ctx("ids", "2,3", "extra", 9));
        // 断言：保留了其他元素时同单个值（同 in (${ids}, ${extra})）；没有保留时仍是唯一元素
        assertEquals("select id from t where id in (\n?\n, ?\n)", extra.getSql());
        assertEquals(Arrays.asList("2,3", 9), AjSqlTemplate.getArgs(extra));
        BoundSql noExtra = parse(withExtra, ctx("ids", "2,3"));
        assertEquals("select id from t where id in (\n?, ?\n)", noExtra.getSql());
        assertEquals(Arrays.asList(2L, 3L), AjSqlTemplate.getArgs(noExtra));

        // 调用
        BoundSql loop = parse("--#dynamic\nselect id from t where id in (\n--#for i in ids join ,\n${i}\n--#end\n)",
                ctx("ids", "2,3"));
        // 断言：in 括号里用 --#for 逐项写时，每一项都不是唯一元素，同单个值
        assertEquals("select id from t where id in (\n?\n , ?\n)", loop.getSql());
        assertEquals(Arrays.asList(2L, 3L), AjSqlTemplate.getArgs(loop));
    }

    @Test
    public void testParse_dynamic_forQuotedCsvItemsKeepStrings() {
        // 准备参数：循环项在引号外、引号里各用一次；逗号分隔的字符串里有带引号、不带引号、空的元素
        String template = "--#dynamic\n"
                + "select id from t where\n"
                + "--#for c in codes join or\n"
                + "--#if c\n"
                + "(code = ${c} or name = '${c}')\n"
                + "--#end\n"
                + "--#end";

        // 调用
        BoundSql boundSql = parse(template, ctx("codes", "'007', 008, '', 'O''Brien'"));
        // 断言：带引号的元素引号内外都按字符串（保留前导零、还原转义的引号），'' 没有值；不带引号的元素引号外按数字
        assertEquals("select id from t where\n(code = ? or name = ?)\n or (code = ? or name = ?)\n or (code = ? or name = ?)\n",
                boundSql.getSql());
        assertEquals(Arrays.asList("007", "007", 8L, "008", "O'Brien", "O'Brien"), AjSqlTemplate.getArgs(boundSql));
        // 断言：PostgreSQL 系同 in 列表的带引号元素，按未指定类型绑定
        BoundSql pg = AjSqlTemplate.parse(template, PG_URL, ctx("codes", "'007'"), null, null);
        assertEquals(JdbcType.OTHER, pg.getParameterMappings().get(0).getJdbcType());
    }

    @Test
    public void testParse_dynamic_postgresqlDollarQuoted() {
        // 准备参数：不带 tag、带 tag 的美元引用里有 --# 指令、单引号、换行
        String template = "--#dynamic\nselect $$ a --#end ' $$ as a, $fn$ x\n--#else\n--#end\n $fn$ as b from t\n"
                + "--#if id\nwhere id = ${id}\n--#end";

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse(template, PG_URL, ctx("id", 1), null, null);
        // 断言：美元引用原样保留，里面的 --# 不是指令；外面的指令照常
        assertEquals("select $$ a --#end ' $$ as a, $fn$ x\n--#else\n--#end\n $fn$ as b from t\nwhere id = ?\n", boundSql.getSql());
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(boundSql));

        // 调用，并断言异常：美元引用里的占位符绑定不上，报错
        assertServiceExceptionCode(() -> AjSqlTemplate.parse("--#dynamic\nselect $q$ ${id} $q$", PG_URL, ctx("id", 1), null, null),
                AJ_DATA_SET_SQL_TEMPLATE_INVALID);

        // 调用
        BoundSql old = AjSqlTemplate.parse("select $$ '${id}' $$", PG_URL, ctx("id", 1), null, null);
        // 断言：旧模式（没有 --#dynamic）同原来，美元引用不单独识别
        assertEquals("select $$ ? $$", old.getSql());

        // 调用
        String result = AjSqlTemplate.parse("--#dynamic\nselect ${id}", PG_URL, ctx("id", 1), null, null).getSql();
        // 断言：${ 是占位符，不是美元引用
        assertEquals("select ?", result);
    }

    @Test
    public void testParse_dynamic_discardedNotExpanded() {
        // 准备参数：记录取值；不成立的分支里有大列表的循环、SQL 片段、引号里的占位符、嵌套的 --#if
        List<Object> big = new ArrayList<>();
        for (int i = 0; i < 100000; i++) {
            big.add(i);
        }
        List<Object> readNames = new ArrayList<>();
        Map<String, Object> values = new HashMap<String, Object>() {
            @Override
            public Object get(Object key) {
                readNames.add(key);
                return super.get(key);
            }
        };
        values.put("big", big);
        values.put("frag", "and 1 = 1");
        values.put("inner", "x");
        values.put("loginUsername", null);
        String template = "--#dynamic\nselect 1\n--#if flag\n--#for i in big join or\nid = ${i} ${frag}\n--#end\n"
                + "and name like '%${name}%' and owner = '${loginUsername}'\n"
                + "--#if inner\nand a = '${inner}'\n--#elseif !other\nand b = 1\n--#end\n--#end";

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse(template, MYSQL_URL, values, ctx("frag", "and 1 = 1"), Collections.singleton("frag"),
                Collections.singleton("loginUsername"));
        // 断言：只取了外层条件的值；循环列表、片段、引号里的占位符、嵌套 --#if 的条件都没有取值
        assertTrue(AjSqlTemplate.getArgs(boundSql).isEmpty());
        assertEquals("select 1\n", boundSql.getSql());
        assertEquals(Collections.singletonList("flag"), readNames);
    }

    @Test
    public void testParse_dynamic_executeOnH2() throws SQLException {
        // H2 内存库，编号字符串带前导零
        String url = "jdbc:h2:mem:ajsqldyn_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("create table t(id int, code varchar(10))");
                statement.execute("insert into t values (1, '007'), (2, '7'), (3, '008'), (4, '8')");
            }
            BoundSql in = AjSqlTemplate.parse("--#dynamic\nselect id from t where id in (\n--#if ids\n${ids}\n--#else\nNULL\n--#end\n)"
                    + " order by id", url, ctx("ids", "2,3"), null, null);
            BoundSql loop = AjSqlTemplate.parse("--#dynamic\nselect id from t where\n--#for c in codes join or\ncode = ${c}\n--#end\n"
                    + "order by id", url, ctx("codes", "'007', '008'"), null, null);

            // in 括号里的指令不影响拆分；带引号的循环项按字符串比较，不会匹配 7、8
            assertEquals(Arrays.asList(2, 3), queryIds(connection, in));
            assertEquals(Arrays.asList(1, 3), queryIds(connection, loop));
        }
    }

    @Test
    public void testParse_dynamic_countAndPageShareBinding() {
        // 准备参数：PostgreSQL，分支 + 循环
        String template = "--#dynamic\n"
                + "select id from t where 1 = 1\n"
                + "--#if status\n"
                + "and status = '${status}'\n"
                + "--#end\n"
                + "--#if ids\n"
                + "and id in (\n"
                + "--#for id in ids join ,\n"
                + "${id}\n"
                + "--#end\n"
                + ")\n"
                + "--#end\n"
                + "order by id";
        BoundSql boundSql = AjSqlTemplate.parse(template, PG_URL, ctx("status", "A", "ids", Arrays.asList(9, 8)), null, null);

        // 调用：同 AjJdbcManager#query，count 与当页基于同一次解析
        BoundSql count = AjSqlTemplate.wrap(boundSql, "select count(1) as count from (", "\n) as gaeaExecute");
        BoundSql page = AjSqlTemplate.paginate(boundSql, new PostgreDialect(), 10, 5);
        // 断言：count、当页的模板部分完全相同；分页的绑定值追加在模板的绑定值之后
        String body = "select id from t where 1 = 1\nand status = ?\nand id in (\n?\n , ?\n)\norder by id";
        assertEquals("select count(1) as count from (" + body + "\n) as gaeaExecute", count.getSql());
        assertEquals(body + "\n LIMIT ? OFFSET ?", page.getSql());
        assertEquals(Arrays.asList("A", 9, 8), AjSqlTemplate.getArgs(count));
        assertEquals(Arrays.asList("A", 9, 8, 5L, 10L), AjSqlTemplate.getArgs(page));
    }

    @Test
    public void testParse_manyPlaceholders_inListAndPageUnchanged() {
        // 准备参数：常见批量查询规模的长 SQL，10000 个引号外占位符：in 括号里的唯一元素、单值、
        // 前面是 bin ( 的单值（in 前紧挨标识符字符不是 in 列表）、in 括号里还有其他元素的单值
        StringBuilder template = new StringBuilder("select id from t where 1 = 1");
        StringBuilder expected = new StringBuilder("select id from t where 1 = 1");
        Map<String, Object> values = new HashMap<>();
        List<Object> expectedArgs = new ArrayList<>();
        for (int i = 0; i < 10000; i++) {
            String name = "p" + i;
            if (i % 100 == 0) {
                template.append("\n or id IN ( ${").append(name).append("} )");
                expected.append("\n or id IN ( ?, ? )");
                values.put(name, i + ",'" + i + "'");
                expectedArgs.add((long) i);
                expectedArgs.add(String.valueOf(i));
            } else if (i % 3 == 1) {
                template.append(" or code = ${").append(name).append('}');
                expected.append(" or code = ?");
                values.put(name, "c" + i);
                expectedArgs.add("c" + i);
            } else if (i % 3 == 2) {
                template.append(" or bin (${").append(name).append("})");
                expected.append(" or bin (?)");
                values.put(name, "1,2");
                expectedArgs.add("1,2");
            } else {
                template.append(" or code in(x, ${").append(name).append("})");
                expected.append(" or code in(x, ?)");
                values.put(name, "a,b");
                expectedArgs.add("a,b");
            }
        }

        // 调用：同 AjJdbcManager#query，解析后分页
        BoundSql boundSql = AjSqlTemplate.parse(template.toString(), PG_URL, values, null, null);
        BoundSql page = AjSqlTemplate.paginate(boundSql, new PostgreDialect(), 10, 5);
        // 断言：结果同逐个绑定；分页的绑定值追加在模板的绑定值之后
        assertEquals(expected.toString(), boundSql.getSql());
        assertEquals(expectedArgs, AjSqlTemplate.getArgs(boundSql));
        assertEquals(expected + "\n LIMIT ? OFFSET ?", page.getSql());
        List<Object> pageArgs = new ArrayList<>(expectedArgs);
        pageArgs.addAll(Arrays.asList(5L, 10L));
        assertEquals(pageArgs, AjSqlTemplate.getArgs(page));
    }

    @Test
    public void testParse_dynamic_manyInListsDecidedAfterExpansion() {
        // 准备参数：动态 SQL 里 2000 处待定的 in 列表，交替为括号里的唯一元素、括号里另有元素
        StringBuilder template = new StringBuilder("--#dynamic\nselect id from t where 1 = 1");
        StringBuilder expected = new StringBuilder("select id from t where 1 = 1");
        Map<String, Object> values = new HashMap<>();
        List<Object> expectedArgs = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            String name = "p" + i;
            values.put(name, i + "," + (i + 1));
            template.append("\nor id in (\n--#if ").append(name).append("\n${").append(name).append("}\n--#end\n");
            if (i % 2 == 0) {
                template.append(')');
                expected.append("\nor id in (\n?, ?\n)");
                expectedArgs.add((long) i);
                expectedArgs.add((long) (i + 1));
            } else {
                template.append(", 0)");
                expected.append("\nor id in (\n?\n, 0)");
                expectedArgs.add(i + "," + (i + 1));
            }
        }

        // 调用
        BoundSql boundSql = AjSqlTemplate.parse(template.toString(), MYSQL_URL, values, values, null);
        // 断言：每处按展开后的 SQL 判断，标记与绑定值一一对应
        assertEquals(expected.toString(), boundSql.getSql());
        assertEquals(expectedArgs, AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testBindAndWrap_executeOnH2() throws SQLException {
        // H2 内存库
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

            // 字符串、列表、日期字符串、NULL、数字都能绑定执行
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
