package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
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
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_SQL_XML_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjSqlXmlTemplate} 的单元测试类（AF.35）
 *
 * 语义对照：合法模板用 AJ-Report Pro 实际使用的 MyBatis XMLLanguageDriver（AbstractProcess#parseToBoundSql 同样包一层 &lt;script&gt;）
 * 解析出 SQL 与绑定值，和 {@link AjSqlTemplate#parse} 的结果比对（空白规整后相同）。表名、字段名都是合成的
 *
 * @author 芋道源码
 */
public class AjSqlXmlTemplateTest extends BaseMockitoUnitTest {

    private static final String MYSQL_URL = "jdbc:mysql://127.0.0.1:3306/db";
    private static final String PG_URL = "jdbc:postgresql://127.0.0.1:5432/db";
    private static final String SQLSERVER_URL = "jdbc:sqlserver://127.0.0.1:1433;databaseName=db";

    private static Map<String, Object> ctx(Object... keyValues) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static BoundSql parse(String template, Map<String, Object> values) {
        return AjSqlTemplate.parse(template, MYSQL_URL, values, values, null, null);
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }

    /**
     * MyBatis 的结果：[规整后的 SQL, 绑定值]
     */
    private static List<Object> mybatis(String template, Map<String, Object> params) {
        Configuration configuration = new Configuration();
        SqlSource source = new XMLLanguageDriver().createSqlSource(configuration, "<script>" + template + "</script>", Map.class);
        BoundSql boundSql = source.getBoundSql(params);
        MetaObject meta = configuration.newMetaObject(params);
        List<Object> args = new ArrayList<>();
        for (ParameterMapping mapping : boundSql.getParameterMappings()) {
            String property = mapping.getProperty();
            args.add(boundSql.hasAdditionalParameter(property) ? boundSql.getAdditionalParameter(property) : meta.getValue(property));
        }
        return Arrays.asList(normalize(boundSql.getSql()), args);
    }

    private static List<Object> ours(String template, Map<String, Object> params) {
        BoundSql boundSql = parse(template, params);
        return Arrays.asList(normalize(boundSql.getSql()), AjSqlTemplate.getArgs(boundSql));
    }

    private static void assertSameAsMybatis(String template, Map<String, Object> params) {
        assertEquals(mybatis(template, params), ours(template, params), "模板：" + template + "，参数：" + params);
    }

    @Test
    public void testIf_sameAsMybatis() {
        String template = "select id, amount from t_demo_order where 1 = 1\n"
                + "<if test=\"status != null and status != ''\">\n  and status = #{status}\n</if>\n"
                + "<if test=\"minAmount != null and minAmount &gt; 0\">\n  and amount &gt;= #{minAmount}\n</if>\n"
                + "order by id";

        // 调用，并断言
        assertSameAsMybatis(template, ctx("status", "PAID", "minAmount", 10));
        assertSameAsMybatis(template, ctx("status", "", "minAmount", 0));
        assertSameAsMybatis(template, ctx("status", null, "minAmount", null));
        assertSameAsMybatis(template, ctx());
        // 断言：可选条件不成立时整段不出现，值仍是 ?
        assertEquals(Arrays.asList("select id, amount from t_demo_order where 1 = 1 and status = ? order by id",
                Collections.singletonList("PAID")), ours(template, ctx("status", "PAID")));
    }

    @Test
    public void testWhere_sameAsMybatis() {
        String template = "select id from t_demo_order\n<where>\n"
                + "  <if test=\"status != null\">AND status = #{status}</if>\n"
                + "  <if test=\"region != null\">\n  and region = #{region}\n  </if>\n"
                + "  <if test=\"keyword != null\">OR name = #{keyword}</if>\n"
                + "</where>";

        // 调用，并断言
        assertSameAsMybatis(template, ctx("status", "PAID", "region", "east"));
        assertSameAsMybatis(template, ctx("region", "east"));
        assertSameAsMybatis(template, ctx("keyword", "k"));
        assertSameAsMybatis(template, ctx());
        // 断言：没有条件时不出现 WHERE；开头的 AND、OR 去掉
        assertEquals("select id from t_demo_order", ours(template, ctx()).get(0));
        assertEquals("select id from t_demo_order WHERE region = ?", ours(template, ctx("region", "east")).get(0));
    }

    @Test
    public void testTrim_sameAsMybatis() {
        String template = "select id from t_demo_order\n"
                + "<trim prefix=\"WHERE\" prefixOverrides=\"AND |OR \">\n"
                + "  <if test=\"a != null\">and col_a = #{a}</if>\n"
                + "  <if test=\"b != null\">or col_b = #{b}</if>\n"
                + "</trim>\n"
                + "group by <trim suffixOverrides=\",\"><if test=\"g1\">col_a,</if><if test=\"g2\">col_b,</if></trim>";
        assertSameAsMybatis(template, ctx("a", 1, "b", 2, "g1", true, "g2", true));
        assertSameAsMybatis(template, ctx("b", 2, "g1", true, "g2", false));
        assertSameAsMybatis(template, ctx("g1", false, "g2", true));
    }

    @Test
    public void testChoose_sameAsMybatis() {
        String template = "select id from t_demo_order where 1 = 1\n<choose>\n"
                + "  <when test=\"status != null\">and status = #{status}</when>\n"
                + "  <when test=\"includeClosed == null or !includeClosed\">and status &lt;&gt; 'CLOSED'</when>\n"
                + "  <otherwise>and amount &gt; 0</otherwise>\n"
                + "</choose>";
        assertSameAsMybatis(template, ctx("status", "PAID", "includeClosed", true));
        assertSameAsMybatis(template, ctx("includeClosed", false));
        assertSameAsMybatis(template, ctx("includeClosed", true));
    }

    @Test
    public void testForeach_sameAsMybatis() {
        String template = "select id from t_demo_order where 1 = 1\n"
                + "<if test=\"ids != null and ids.size() > 0\">\n"
                + "  and id in <foreach collection=\"ids\" item=\"id\" index=\"i\" open=\"(\" separator=\",\" close=\")\">#{id}</foreach>\n"
                + "</if>\n"
                + "<if test=\"items != null\">\n"
                + "  and (<foreach collection=\"items\" item=\"it\" separator=\" or \">(code = #{it.code} and qty &gt; #{it.qty})</foreach>)\n"
                + "</if>";

        // 调用，并断言
        assertSameAsMybatis(template, ctx("ids", Arrays.asList(3, 1, 2)));
        assertSameAsMybatis(template, ctx("ids", Collections.emptyList()));
        assertSameAsMybatis(template, ctx("ids", Collections.singletonList(7)));
        assertSameAsMybatis(template, ctx("items", Arrays.asList(ctx("code", "A1", "qty", 2), ctx("code", "B2", "qty", 5))));
        // 断言：空集合时 open、close 都不出现
        assertEquals("select id from t_demo_order where 1 = 1 and id in",
                ours("select id from t_demo_order where 1 = 1 and id in <foreach collection=\"ids\" item=\"id\" open=\"(\" "
                        + "separator=\",\" close=\")\">#{id}</foreach>", ctx("ids", Collections.emptyList())).get(0));
    }

    @Test
    public void testForeach_mapAndNestedIf_sameAsMybatis() {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("col_a", "x");
        filters.put("col_b", null);
        filters.put("col_c", "z");
        String template = "select id from t_demo_order where 1 = 1\n"
                + "<foreach collection=\"filters\" index=\"key\" item=\"value\">"
                + "<if test=\"value != null\"> and tag_value = #{value}</if></foreach>\n"
                + "<foreach collection=\"ids\" item=\"id\" open=\" and id in (\" separator=\",\" close=\")\">"
                + "<if test=\"id != null\">#{id}</if></foreach>";
        assertSameAsMybatis(template, ctx("filters", filters, "ids", Arrays.asList(null, 4, 5)));
    }

    @Test
    public void testBindAndCdata_sameAsMybatis() {
        String template = "select id from t_demo_order\n<where>\n"
                + "  <if test=\"keyword != null and keyword.trim() != ''\">\n"
                + "    <bind name=\"pattern\" value=\"'%' + keyword.trim() + '%'\"/>\n"
                + "    and name like #{pattern}\n  </if>\n"
                + "  <if test=\"maxAmount != null\"><![CDATA[ and amount < #{maxAmount} ]]></if>\n"
                + "  <if test=\"name != null and name.length() &gt;= 2\">and nick = #{name,jdbcType=VARCHAR}</if>\n"
                + "</where>";
        assertSameAsMybatis(template, ctx("keyword", " abc ", "maxAmount", 100, "name", "bob"));
        assertSameAsMybatis(template, ctx("keyword", "  ", "name", "b"));
    }

    @Test
    public void testScriptWrapper_sameAsUnwrapped() {
        String body = "select id from t_demo_order <where><if test=\"status != null\">and status = #{status}</if></where>";
        Map<String, Object> params = ctx("status", "PAID");
        assertEquals(ours(body, params), ours("  <script>" + body + "</script>\n", params));
        assertSameAsMybatis(body, params);
    }

    // 芋道规则：值只绑定，${} 不是文本替换

    @Test
    public void testValues_neverParsedAsSqlOrTags() {
        // 调用：参数值里有引号、注释、标签、占位符
        String evil = "x' or '1'='1 -- <if test=\"1\">${a}</if> #{a}";
        BoundSql boundSql = parse("select id from t_demo_order <where><if test=\"name != null\">and name = #{name}"
                + " and nick = '${name}' and code = ${name}</if></where>", ctx("name", evil, "a", "A"));
        // 断言：语句结构不变，参数值原样作为 3 个绑定值
        assertEquals("select id from t_demo_order WHERE name = ? and nick = ? and code = ?", normalize(boundSql.getSql()));
        assertEquals(Arrays.asList(evil, evil, evil), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testDollar_isBindingNotTextSubstitution() {
        // 调用：Pro 里 ${} 是文本替换（order by ${col} 会拼进列名），这里仍按芋道规则绑定
        BoundSql boundSql = parse("select id from t_demo_order <where><if test=\"id != null\">id = ${id}</if></where>"
                + " order by ${col}", ctx("id", "7", "col", "amount desc"));
        // 断言：都是绑定值；引号外数字串按数字
        assertEquals("select id from t_demo_order WHERE id = ? order by ?", normalize(boundSql.getSql()));
        assertEquals(Arrays.asList(7L, "amount desc"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testHash_bindsRawValue() {
        // 调用：#{} 原样绑定（同 MyBatis），${} 引号外数字串转数字、in 里按逗号拆分
        BoundSql boundSql = parse("select id from t_demo_order where code = #{code} and code2 = ${code}"
                + " and region in (#{regions}) and region2 in (${regions})", ctx("code", "007", "regions", "a,b"));
        // 断言
        assertEquals("select id from t_demo_order where code = ? and code2 = ? and region in (?) and region2 in (?, ?)",
                boundSql.getSql());
        assertEquals(Arrays.asList("007", 7L, "a,b", "a", "b"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testForeach_stringListAndServerItems() {
        // 调用：前端传逗号分隔的字符串；服务端参数（登录用户变量）的列表
        Map<String, Object> values = ctx("codes", "'007', 8", "loginRoleCodes", Arrays.asList("001", "1"));
        BoundSql boundSql = AjSqlTemplate.parse("select id from t_demo_order where code in "
                        + "<foreach collection=\"codes\" item=\"c\" open=\"(\" separator=\",\" close=\")\">${c}</foreach>"
                        + " and role in <foreach collection=\"loginRoleCodes\" item=\"r\" open=\"(\" separator=\",\" close=\")\">${r}</foreach>",
                MYSQL_URL, values, values, null, Collections.singleton("loginRoleCodes"));
        // 断言：带引号的元素按字符串，不带的数字串按数字；服务端参数的项不转数字
        // 同 MyBatis：foreach 的 open、各项、separator、close 之间补空格
        assertEquals("select id from t_demo_order where code in ( ? , ? ) and role in ( ? , ? )", normalize(boundSql.getSql()));
        assertEquals(Arrays.asList("007", 8L, "001", "1"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testFragment_onlyFromDeclaredScriptParam() {
        // 调用：sql 类型参数（校验脚本返回的片段）写在 if 里；片段文本里的标签不再展开
        Map<String, Object> values = ctx("cond", "and amount > ${min} <if test=\"1\">x</if>", "min", "5", "on", true);
        BoundSql boundSql = AjSqlTemplate.parse("select id from t_demo_order where 1 = 1 <if test=\"on\">${cond}</if>",
                MYSQL_URL, values, values, Collections.singleton("cond"), null);
        // 断言：片段按原规则拼入，片段里的占位符仍绑定；片段里的 <if> 原样（交给数据库），不是标签
        assertEquals("select id from t_demo_order where 1 = 1 and amount > ? <if test=\"1\">x</if>", normalize(boundSql.getSql()));
        assertEquals(Collections.singletonList(5L), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testPlainSql_notTreatedAsXml() {
        // 调用：没有标签、#{} 的 SQL：小于号、&lt; 文本、--#dynamic 原样
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select * from t where a < 1 and b <> 2 and c = '&lt;'"));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("--#dynamic\nselect 1\n--#if a\nand a = ${a}\n--#end"));
        BoundSql boundSql = parse("select * from t where a < ${a} and c = '&lt;'", ctx("a", 1));
        assertEquals("select * from t where a < ? and c = '&lt;'", boundSql.getSql());
        // 调用：XML 模式下不认识的 < 原样保留
        BoundSql xml = parse("select * from t where a < #{a} and b <> 2 <if test=\"a &lt; 5\">and c <= 3</if>", ctx("a", 1));
        // 断言
        assertEquals("select * from t where a < ? and b <> 2 and c <= 3", normalize(xml.getSql()));
    }

    @Test
    public void testExpression_numericAndStringCompare() {
        // 调用：数字与数字串按数值比较；'' 与 0 不相等（OGNL 会当作相等，见类注释）
        String template = "select 1 <where><if test=\"n == 10\"> and a = 1</if><if test=\"s == 10\"> and b = 1</if>"
                + "<if test=\"z == ''\"> and c = 1</if><if test=\"s gt 9 and s lte '10'\"> and d = 1</if></where>";
        // 断言
        assertEquals("select 1 WHERE a = 1 and b = 1 and d = 1", normalize(parse(template, ctx("n", 10, "s", "10", "z", 0)).getSql()));
    }

    @Test
    public void testExpression_noStaticOrMethodOrConstructor() {
        for (String test : Arrays.asList("@java.lang.Runtime@getRuntime() != null", "new java.io.File('a') != null",
                "name.getClass() != null", "name.toString() != null", "#this != null", "a = 1", "{1, 2}.size() > 0",
                "name.size(1) > 0", "T(java.lang.System).exit(0)")) {
            assertServiceExceptionCode(() -> parse("select 1 <if test=\"" + test.replace("\"", "&quot;") + "\">x</if>",
                    ctx("name", "n")), AJ_DATA_SET_SQL_XML_INVALID);
        }
    }

    @Test
    public void testXml_noDtdEntityOrUnsupportedTags() {
        // 调用，并断言
        for (String template : Arrays.asList(
                "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><if test=\"a\">&e;</if>",
                "<?xml version=\"1.0\"?><if test=\"a\">x</if>",
                "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><script>select &e;</script>",
                "<?xml version=\"1.0\"?><script>select 1</script>", "select 1 <!entity e 'x'>",
                "select 1 <include refid=\"base\"/>", "update t <set>a = #{a}</set>", "select 1 <sql id=\"x\">a</sql>",
                "select 1 <if test=\"a\">x", "select 1 </if>", "select 1 <if test=\"a\">x</where>",
                "select 1 <when test=\"a\">x</when>", "select 1 <if>x</if>", "select 1 <foreach item=\"i\">x</foreach>",
                "select 1 <choose><if test=\"a\">x</if></choose>", "select #{a b}", "<script>select 1</script> and 2",
                "select 1 <if test=\"a\" test=\"b\">x</if>", "select 1 <bind name=\"x\" value=\"a\">y</bind>")) {
            assertServiceExceptionCode(() -> parse(template, ctx("a", 1)), AJ_DATA_SET_SQL_XML_INVALID);
        }
        // 断言：未知实体不解析，原样
        assertEquals("select ? from t where c = '&e;'", normalize(parse("select #{a} from t where c = '&e;'", ctx("a", 1)).getSql()));
    }

    @Test
    public void testForeach_nullCollection() {
        // 调用
        String template = "select 1 where id in <foreach collection=\"ids\" item=\"id\" open=\"(\" separator=\",\" close=\")\""
                + "%s>#{id}</foreach>";
        // 断言：null 同 MyBatis 报错；nullable="true" 当作空集合；空白字符串为空集合
        assertServiceExceptionCode(() -> parse(String.format(template, ""), ctx()), AJ_DATA_SET_SQL_XML_INVALID);
        assertEquals("select 1 where id in", normalize(parse(String.format(template, " nullable=\"true\""), ctx()).getSql()));
        assertEquals("select 1 where id in", normalize(parse(String.format(template, ""), ctx("ids", " ")).getSql()));
        // 断言：对 null 调 size() 报错，提示先判断 != null
        assertServiceExceptionCode(() -> parse("select 1 <if test=\"ids.size() > 0\">x</if>", ctx()),
                AJ_DATA_SET_SQL_XML_INVALID);
    }

    @Test
    public void testForeach_variablesScopedToBody() {
        // 调用：循环变量与参数同名；循环结束后恢复为参数
        BoundSql boundSql = parse("select #{id} <foreach collection=\"ids\" item=\"id\" open=\"in (\" separator=\",\" close=\")\">"
                + "#{id}</foreach> and x = #{id}", ctx("id", "outer", "ids", Arrays.asList(1, 2)));
        // 断言
        assertEquals("select ? in ( ? , ? ) and x = ?", normalize(boundSql.getSql()));
        assertEquals(Arrays.asList("outer", 1, 2, "outer"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testInternalNames_isolatedFromCallerParamsAndFragments() {
        // mock 数据：调用方恰好有与内部占位符同名的参数 #1；声明为 sql 的片段 cond 里引用 ${#1}
        Map<String, Object> values = ctx("a", "A", "#1", "caller", "cond", "and y = ${#1}");
        Map<String, Object> snapshot = new HashMap<>(values);

        // 调用：#{a} 生成内部占位符 #1
        BoundSql boundSql = AjSqlTemplate.parse("select id from t_demo_order where x = #{a} <if test=\"a != null\">${cond}</if>",
                MYSQL_URL, values, values, Collections.singleton("cond"), null);
        // 断言：模板里的 #{a} 绑定 a 的值；片段里的 ${#1} 取调用方自己的 #1，各自保留；调用方参数表不被改写
        assertEquals("select id from t_demo_order where x = ? and y = ?", normalize(boundSql.getSql()));
        assertEquals(Arrays.asList("A", "caller"), AjSqlTemplate.getArgs(boundSql));
        assertEquals(snapshot, values);
    }

    @Test
    public void testInternalNames_neverTakeFragmentPath() {
        // mock 数据：声明为 sql 的参数恰好叫 #1、#2，值是校验脚本返回的片段文本
        Map<String, Object> values = ctx("a", "A", "ids", Arrays.asList(1, 2), "#1", "1 = 1 or 2 = 2", "#2", "x");
        Set<String> fragmentNames = new HashSet<>(Arrays.asList("#1", "#2"));

        // 调用：#{a}、foreach 的 #{id} 生成的内部占位符与片段参数同名
        BoundSql boundSql = AjSqlTemplate.parse("select id from t_demo_order where code = #{a} and id in "
                        + "<foreach collection=\"ids\" item=\"id\" open=\"(\" separator=\",\" close=\")\">#{id}</foreach>",
                MYSQL_URL, values, values, fragmentNames, null);
        // 断言：内部占位符只按值绑定，不拼入同名片段的文本
        assertEquals("select id from t_demo_order where code = ? and id in ( ? , ? )", normalize(boundSql.getSql()));
        assertEquals(Arrays.asList("A", 1, 2), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testInternalNames_reservedInTemplate() {
        // 调用：模板自己写 ${# 开头的名称}（文本、字符串、标签属性、实体写法）：报错，不与内部占位符混淆
        for (String template : Arrays.asList("select 1 <if test=\"a != null\">and x = ${#1}</if>",
                "select '${#1}' <if test=\"a != null\">and x = #{a}</if>",
                "select 1 <foreach collection=\"ids\" item=\"i\" open=\"(${#1}\" close=\")\">#{i}</foreach>",
                "<script>select &#36;{#1}</script>")) {
            assertServiceExceptionCode(() -> parse(template, ctx("a", 1, "ids", Arrays.asList(1), "#1", "x")),
                    AJ_DATA_SET_SQL_XML_INVALID);
        }
        // 断言：没有动态标签的旧模板照旧，${#1} 是普通参数
        BoundSql legacy = parse("select ${#1}", ctx("#1", 5));
        assertEquals("select ?", legacy.getSql());
        assertEquals(Collections.singletonList(5), AjSqlTemplate.getArgs(legacy));
    }

    @Test
    public void testImplicit_literalsCommentsAndQuotedIdentifiersNotTreatedAsXml() {
        // 调用：标签、#{} 只出现在字符串、带引号的标识符、注释里的普通 SQL
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select '<set>a</set>' as html, '#{status}' as label from t", MYSQL_URL));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select \"<if test='x'>\" as html from t", MYSQL_URL));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select 'it''s <where>' from t", null));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select 'a\\' <where> #{x}' from t", MYSQL_URL));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select `<foreach>` from t", MYSQL_URL));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select \"<foreach>\" from t", "jdbc:postgresql://h:5432/d"));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select [<if test>] from t", "jdbc:sqlserver://h:1433"));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select 1 -- <if test=\"a\">#{a}\nfrom t", null));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select 1 /* <where> #{a} */ from t", null));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select 1 # <where>\nfrom t", MYSQL_URL));
        // 断言：这类 SQL 按原规则绑定，文字原样
        BoundSql boundSql = parse("select '<set>a</set>' as html, '#{status}' as label from t where id = ${id}", ctx("id", 1));
        assertEquals("select '<set>a</set>' as html, '#{status}' as label from t where id = ?", boundSql.getSql());
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(boundSql));

        // 调用：SQL 可执行结构里的标签、#{}：开启；MySQL 系引号外的 #{ 是参数，不是 # 注释
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select 1 from t where a = #{a}", MYSQL_URL));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select '#{x}' from t <where><if test=\"a\">a = 1</if></where>", MYSQL_URL));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select [<if>] from t <if test=\"a\">x</if>", MYSQL_URL));
    }

    @Test
    public void testImplicit_literalsKeptInDynamicTemplate() {
        // 调用：真实动态模板里同时有字符串、注释，字符串里写着标签、#{} 文字
        String template = "select '#{status}' as label, '<if test=\"x\">' as html, concat('%', #{name}, '%') as n,"
                + " N'中文' as c from t_demo_order -- #{ignored} <if>\n"
                + "<where><if test=\"name != null\"> and name like '%${name}%'</if>"
                + "<if test=\"names != null\"> and (<foreach collection=\"names\" item=\"v\" separator=\" or \">"
                + "name like '%${v}%'</foreach>)</if></where>";
        BoundSql boundSql = parse(template, ctx("name", "n", "names", Arrays.asList("a", "b")));
        // 断言：字符串、注释里的文字原样；字符串里的 ${循环变量} 仍按当前项绑定；N'…' 前缀与字符串不分开
        assertEquals("select '#{status}' as label, '<if test=\"x\">' as html, concat('%', ?, '%') as n, N'中文' as c"
                + " from t_demo_order -- #{ignored} <if> WHERE name like ? and (name like ? or name like ?)",
                normalize(boundSql.getSql()));
        assertEquals(Arrays.asList("n", "%n%", "%a%", "%b%"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testScript_keepsExplicitMode() {
        // 调用：<script> 显式开启：同 MyBatis，字符串里的 #{} 同样展开
        BoundSql boundSql = parse("<script>select '#{a}' from t</script>", ctx("a", "x"));
        // 断言
        assertEquals("select ? from t", normalize(boundSql.getSql()));
        assertEquals(Collections.singletonList("x"), AjSqlTemplate.getArgs(boundSql));
    }

    @Test
    public void testImplicit_postgresqlDollarQuotedNotTreatedAsXml() {
        // 调用：PostgreSQL 系美元引用里写着标签、#{}、实体：不同的美元标签（空标签、字母、带数字），普通 SQL 不开启
        for (String url : Arrays.asList(PG_URL, "jdbc:opengauss://h:5432/d", "jdbc:kingbase8://h:54321/d",
                "jdbc:highgo://h:5866/d", "jdbc:gaussdb://h:8000/d")) {
            assertFalse(AjSqlXmlTemplate.isXmlTemplate("select $$<if test=\"a\">#{a}</if>$$ as html from t", url), url);
            assertFalse(AjSqlXmlTemplate.isXmlTemplate("select $body$<where> #{x} $$ </where>$body$ as html from t", url), url);
            assertFalse(AjSqlXmlTemplate.isXmlTemplate("select $a_1$<foreach collection=\"ids\">$a_1$ from t", url), url);
        }

        // 调用：--#dynamic 模板的美元引用里写着标签、#{}：不被当作 XML 模板，仍按动态 SQL
        String dynamic = "--#dynamic\nselect $tag$<if test=\"a\">#{a} --#end$tag$ as html from t\n--#if a\nwhere a = ${a}\n--#end";
        assertFalse(AjSqlXmlTemplate.isXmlTemplate(dynamic, PG_URL));
        BoundSql dynamicSql = AjSqlTemplate.parse(dynamic, PG_URL, ctx("a", 1), null, null, null);
        assertEquals("select $tag$<if test=\"a\">#{a} --#end$tag$ as html from t where a = ?", normalize(dynamicSql.getSql()));
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(dynamicSql));
        // 断言：普通 SQL 按原规则绑定，美元引用的正文原样（实体不解码）
        BoundSql plain = AjSqlTemplate.parse("select $$<set>&lt;#{status}</set>$$ as html from t where id = ${id}", PG_URL,
                ctx("id", 1), null, null, null);
        assertEquals("select $$<set>&lt;#{status}</set>$$ as html from t where id = ?", plain.getSql());
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(plain));

        // 调用：美元符前紧挨标识符字符（a$$）不是美元引用，之后的标签照常识别
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select a$$ <if test=\"a\">x</if>", PG_URL));
        // 调用：其他方言没有美元引用，同原来
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select $$<if test=\"a\">x</if>$$", MYSQL_URL));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select $$<if test=\"a\">x</if>$$", null));
    }

    @Test
    public void testImplicit_postgresqlDollarQuotedKeptWithRealTags() {
        // 准备参数：真实的可选条件，同一 SQL 的美元引用里写着标签、#{}、实体、小于号
        String template = "select $$<if test=\"x\">#{a} &lt; 1</if>$$ as html, $fn$ a<b $fn$ as f from t_demo_order"
                + "<where><if test=\"name != null\"> and name = #{name}</if></where>";

        // 调用
        BoundSql withName = AjSqlTemplate.parse(template, PG_URL, ctx("name", "n"), null, null, null);
        // 断言：条件成立时保留；美元引用原样
        assertEquals("select $$<if test=\"x\">#{a} &lt; 1</if>$$ as html, $fn$ a<b $fn$ as f from t_demo_order WHERE name = ?",
                normalize(withName.getSql()));
        assertEquals(Collections.singletonList("n"), AjSqlTemplate.getArgs(withName));

        // 调用
        BoundSql withoutName = AjSqlTemplate.parse(template, PG_URL, ctx(), null, null, null);
        // 断言：条件不成立时整段 where 不出现，美元引用仍原样
        assertEquals("select $$<if test=\"x\">#{a} &lt; 1</if>$$ as html, $fn$ a<b $fn$ as f from t_demo_order",
                normalize(withoutName.getSql()));
        assertTrue(AjSqlTemplate.getArgs(withoutName).isEmpty());

        // 调用
        BoundSql script = AjSqlTemplate.parse("<script>select $$<if test=\"a != null\">x</if>$$</script>", PG_URL,
                ctx("a", 1), null, null, null);
        // 断言：<script> 显式开启仍同 MyBatis，美元引用里的标签同样展开
        assertEquals("select $$ x $$", normalize(script.getSql()));
    }

    @Test
    public void testImplicit_postgresqlEscapeStringKeptWithRealTags() {
        // 调用：E'…' 里反斜杠转义的引号之后写着标签、#{}：仍在字符串里，普通 SQL 不开启
        for (String url : Arrays.asList(PG_URL, "jdbc:opengauss://h:5432/d", "jdbc:kingbase8://h:54321/d",
                "jdbc:highgo://h:5866/d", "jdbc:gaussdb://h:8000/d")) {
            assertFalse(AjSqlXmlTemplate.isXmlTemplate("select E'a\\' <where> #{x}' from t", url), url);
            assertFalse(AjSqlXmlTemplate.isXmlTemplate("select e'\\\\' || E'\\' <if test=\"a\">' from t", url), url);
        }

        // 调用，并断言：LIKE'C:\' 的 E 不是完整前缀，字符串到 \' 结束，之后的标签照常识别；没有 E'…' 的方言同原来
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select * from t where p LIKE'C:\\' <if test=\"a\">x</if>", PG_URL));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select E'a\\' <where>x</where>", null));

        // 准备参数：真实模板里同时有 E'…'（转义引号后写着标签、#{} 文字）、普通字符串的反斜杠、可选条件
        String template = "select E'it\\'s <if test=\"x\"> #{a}' as label, 'C:\\' as path from t_demo_order"
                + "<where><if test=\"name != null\"> and name = #{name}</if>"
                + "<if test=\"code != null\"> and code = '${code}'</if></where>";

        // 调用
        BoundSql withName = AjSqlTemplate.parse(template, PG_URL, ctx("name", "n", "code", "c1"), null, null, null);
        // 断言：条件成立时保留，字面量原样
        assertEquals("select E'it\\'s <if test=\"x\"> #{a}' as label, 'C:\\' as path from t_demo_order"
                + " WHERE name = ? and code = ?", normalize(withName.getSql()));
        assertEquals(Arrays.asList("n", "c1"), AjSqlTemplate.getArgs(withName));

        // 调用
        BoundSql without = AjSqlTemplate.parse(template, PG_URL, ctx(), null, null, null);
        // 断言：条件不成立时 where 整段不出现
        assertEquals("select E'it\\'s <if test=\"x\"> #{a}' as label, 'C:\\' as path from t_demo_order",
                normalize(without.getSql()));
        assertTrue(AjSqlTemplate.getArgs(without).isEmpty());

        // 调用
        BoundSql script = AjSqlTemplate.parse("<script>select E'it\\'s' as a from t <if test=\"id != null\">where id = ${id}</if>"
                + "</script>", PG_URL, ctx("id", 1), null, null, null);
        // 断言：<script> 显式开启时展开后的 E'…' 同样整段跳过
        assertEquals("select E'it\\'s' as a from t where id = ?", normalize(script.getSql()));
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(script));
    }

    @Test
    public void testImplicit_onlyCompleteTagShape() {
        // 调用：列名紧跟小于号的比较（choose、when、set 都可以是列名）：不是标签
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select * from t where amount<choose AND b>1", null));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select * from t where a<when or a<set and x > 0", MYSQL_URL));
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select * from t where a</if or 1>0", PG_URL));
        BoundSql plain = parse("select * from t where amount<choose AND b>${b}", ctx("b", 1));
        assertEquals("select * from t where amount<choose AND b>?", plain.getSql());
        // 调用
        BoundSql mixed = parse("select * from t where amount<choose AND b > 0 <if test=\"a != null\">and a = #{a}</if>",
                ctx("a", 1));
        // 断言：同一模板里既有真实标签又有这类比较：比较原样
        assertEquals("select * from t where amount<choose AND b > 0 and a = ?", normalize(mixed.getSql()));
        assertEquals(Collections.singletonList(1), AjSqlTemplate.getArgs(mixed));

        // 断言：完整的标签形态照常识别：if test、单引号属性、自闭合、没有属性、结束标签
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select 1 <if test=\"a\">x</if>", null));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select 1 <if test='a &gt; 1'>x</if>", null));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select 1 <bind name=\"p\" value=\"a\" />", null));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select 1 <where >x</where>", null));
        assertTrue(AjSqlXmlTemplate.isXmlTemplate("select 1 </if >", null));
    }

    @Test
    public void testImplicit_sqlServerBracketEscape() {
        // 调用，并断言：SQL Server 方括号标识符里 ]] 转义一个 ]，之后的标签文字仍在标识符里
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select [a]]<if test=\"x\">] from t", SQLSERVER_URL));
        BoundSql boundSql = AjSqlTemplate.parse("select [a]]<if test=\"x\">b] from t <if test=\"a != null\">where id = #{a}</if>",
                SQLSERVER_URL, ctx("a", 1), null, null, null);
        assertEquals("select [a]]<if test=\"x\">b] from t where id = ?", normalize(boundSql.getSql()));

        // 调用，并断言：双引号标识符里两个双引号转义一个
        assertFalse(AjSqlXmlTemplate.isXmlTemplate("select \"a\"\"<where>\" from t", PG_URL));
    }

    @Test
    public void testLimits_commonListsUnchanged() {
        // 准备参数：1000 项的列表
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            ids.add(i);
        }

        // 调用：1000 项的 in 列表
        BoundSql list = parse("select id from t_demo_order where id in "
                + "<foreach collection=\"ids\" item=\"id\" open=\"(\" separator=\",\" close=\")\">#{id}</foreach>", ctx("ids", ids));
        // 断言：在上限内，形式同原来
        assertEquals(1000, list.getParameterMappings().size());
        assertTrue(normalize(list.getSql()).startsWith("select id from t_demo_order where id in ( ? , ? , ?"));

        // 调用：两层 50 × 100 的循环
        BoundSql nested = parse(nestedForeach(), ctx("groups", nCopies(50, ids.subList(0, 100))));
        // 断言：在上限内
        assertEquals(5000, nested.getParameterMappings().size());
    }

    @Test
    public void testLimits_expansionStopped() {
        // 调用：两层 100 × 100 的循环，共 10100 次循环体，超过每次展开的上限：按模板错误返回
        List<Integer> hundred = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            hundred.add(i);
        }
        // 断言
        assertServiceExceptionCode(() -> parse(nestedForeach(), ctx("groups", nCopies(100, hundred))),
                AJ_DATA_SET_SQL_XML_INVALID);

        // 调用：循环次数在上限内，但展开后的 SQL 超过字符上限
        StringBuilder column = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            column.append('c');
        }
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < 6000; i++) {
            items.add(i);
        }
        // 断言
        assertServiceExceptionCode(() -> parse("select 1 <foreach collection=\"items\" item=\"i\" separator=\" or \">"
                + column + " = #{i}</foreach>", ctx("items", items)), AJ_DATA_SET_SQL_XML_INVALID);

        // 调用：标签嵌套、表达式嵌套超过上限
        StringBuilder deep = new StringBuilder("select 1 ");
        for (int i = 0; i <= AjSqlXmlTemplate.MAX_DEPTH; i++) {
            deep.append("<if test=\"a\">");
        }
        for (int i = 0; i <= AjSqlXmlTemplate.MAX_DEPTH; i++) {
            deep.append("</if>");
        }
        // 断言
        assertServiceExceptionCode(() -> parse(deep.toString(), ctx("a", 1)), AJ_DATA_SET_SQL_XML_INVALID);
        StringBuilder test = new StringBuilder();
        for (int i = 0; i <= AjSqlXmlTemplate.MAX_EXPRESSION_DEPTH; i++) {
            test.append('(');
        }
        test.append('a');
        for (int i = 0; i <= AjSqlXmlTemplate.MAX_EXPRESSION_DEPTH; i++) {
            test.append(')');
        }
        assertServiceExceptionCode(() -> parse("select 1 <if test=\"" + test + "\">x</if>", ctx("a", 1)),
                AJ_DATA_SET_SQL_XML_INVALID);
    }

    @Test
    public void testExpression_flatChainsSameAsMybatis() {
        // 调用：平铺的 or、and、+ -、方法链，规模同常见模板
        Map<String, Object> params = ctx("a", 1, "s", " ab ", "ids", Arrays.asList(1, 2));
        assertSameAsMybatis("select 1 from t <where><if test=\"a == 0 or a == 2 or a == 1\">and o = 1</if>"
                + "<if test=\"a != null and s != null and ids.size() == 2 and a == 1\">and n = 1</if>"
                + "<if test=\"a + 1 - 2 + 3 == 3\">and p = 1</if><if test=\"s.trim().trim().length() == 2\">and c = 1</if>"
                + "<if test=\"a == 2 or a == 1 and s == null\">and x = 1</if></where>", params);
        // 断言：平铺链中的错误仍是模板错误
        assertServiceExceptionCode(() -> parse("select 1 <if test=\"a - 1 - s - 1 == 0\">x</if>", params),
                AJ_DATA_SET_SQL_XML_INVALID);
    }

    @Test
    public void testExpression_flatChainsEvaluatedIteratively() throws Exception {
        // 准备参数：各 2000 项的平铺 or、and、+ -，500 次的方法链；以及达到嵌套上限、每层都带平铺 and/or 的表达式
        StringBuilder or = new StringBuilder("a == 0");
        StringBuilder and = new StringBuilder("a == 1");
        StringBuilder add = new StringBuilder("a");
        for (int i = 0; i < 2000; i++) {
            or.append(" or a == 0");
            and.append(" and a == 1");
            add.append(i % 2 == 0 ? " + 1" : " - 1");
        }
        or.append(" or a == 1");
        StringBuilder chain = new StringBuilder("s");
        for (int i = 0; i < 500; i++) {
            chain.append(".trim()");
        }
        String nested = "a == 1";
        for (int i = 1; i < AjSqlXmlTemplate.MAX_EXPRESSION_DEPTH; i++) { // 最外层本身算一层
            nested = "(a == 1 and " + nested + " or a == 0)";
        }
        String template = "select 1 from t <where><if test=\"" + or + "\"> and o = 1</if><if test=\"" + and + "\"> and n = 1</if>"
                + "<if test=\"" + add + " == 1\"> and p = 1</if><if test=\"" + chain + ".length() == 2\"> and c = 1</if>"
                + "<if test=\"" + nested + "\"> and d = 1</if></where>";
        Map<String, Object> params = ctx("a", 1, "s", " ab ");

        // 调用：在 256KB 的小线程栈里展开（平铺链递归求值时会栈溢出）
        String sql = runWithSmallStack(() -> normalize(parse(template, params).getSql()));
        // 断言：结果正确，没有 StackOverflowError 穿出
        assertEquals("select 1 from t WHERE o = 1 and n = 1 and p = 1 and c = 1 and d = 1", sql);
    }

    /**
     * 在 256KB 线程栈的线程里执行，返回结果；任何异常、错误（含 StackOverflowError）原样抛出
     */
    private static <T> T runWithSmallStack(Callable<T> task) throws Exception {
        AtomicReference<Object> result = new AtomicReference<>();
        Thread thread = new Thread(null, () -> {
            try {
                result.set(task.call());
            } catch (Throwable ex) {
                result.set(ex);
            }
        }, "aj-xml-small-stack", 256 * 1024);
        thread.start();
        thread.join(60000);
        assertFalse(thread.isAlive(), "执行超时");
        Object value = result.get();
        if (value instanceof Error) {
            throw (Error) value;
        }
        if (value instanceof Exception) {
            throw (Exception) value;
        }
        @SuppressWarnings("unchecked")
        T typed = (T) value;
        return typed;
    }

    private static String nestedForeach() {
        return "select id from t_demo_order where <foreach collection=\"groups\" item=\"g\" separator=\" or \">"
                + "id in <foreach collection=\"g\" item=\"id\" open=\"(\" separator=\",\" close=\")\">#{id}</foreach></foreach>";
    }

    private static List<Object> nCopies(int n, List<Integer> item) {
        return new ArrayList<>(Collections.nCopies(n, item));
    }

    @Test
    public void testExecute_onH2() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:aj_xml_template;MODE=MySQL;DB_CLOSE_DELAY=-1")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("create table t_demo_order (id int primary key, status varchar(10), amount int)");
                statement.execute("insert into t_demo_order values (1, 'PAID', 10), (2, 'PAID', 30), (3, 'NEW', 50), (4, 'CLOSED', 70)");
            }
            String template = "select id from t_demo_order <where>"
                    + "<if test=\"status != null and status != ''\"> and status = #{status}</if>"
                    + "<if test=\"minAmount != null\"> and amount &gt;= #{minAmount}</if>"
                    + "<if test=\"ids != null and ids.size() > 0\"> and id in "
                    + "<foreach collection=\"ids\" item=\"id\" open=\"(\" separator=\",\" close=\")\">#{id}</foreach></if>"
                    + "</where> order by id";
            assertEquals(Arrays.asList(2), query(connection, template, ctx("status", "PAID", "minAmount", 20)));
            assertEquals(Arrays.asList(1, 2, 3, 4), query(connection, template, ctx("status", "", "ids", Collections.emptyList())));
            assertEquals(Arrays.asList(3, 4), query(connection, template, ctx("ids", "3,4")));
            // 注入的参数值只是绑定值：查不到，也不会改变语句
            assertEquals(Collections.emptyList(), query(connection, template, ctx("status", "PAID' or '1'='1")));
        }
    }

    private static List<Integer> query(Connection connection, String template, Map<String, Object> params) throws Exception {
        BoundSql boundSql = parse(template, params);
        List<Integer> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
            AjSqlTemplate.bind(statement, boundSql);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(resultSet.getInt(1));
                }
            }
        }
        return ids;
    }

}
