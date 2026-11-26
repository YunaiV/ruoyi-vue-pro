package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.alibaba.druid.wall.spi.SQLServerWallProvider;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjSqlServerPageSql} 的单元测试
 *
 * @author 芋道源码
 */
public class AjSqlServerPageSqlTest extends BaseMockitoUnitTest {

    private static final String RAW = "SELECT qa_id FROM (VALUES (1),(2),(3),(4)) AS qa(qa_id)";

    @Test
    public void testParse_ordered() {
        // 断言：最外层查询（含 UNION）的 ORDER BY；ORDER 与 BY 之间的换行、注释，单独 CR 结尾的行注释不吞掉 ORDER BY
        for (String sql : Arrays.asList(
                RAW + " ORDER BY qa_id",
                RAW + "\nORDER\n/* 注释 */ BY qa_id DESC",
                RAW + " -- comment\rORDER BY qa_id",
                RAW + " -- comment\r\nORDER BY qa_id",
                RAW + " WHERE qa_id IN (?, ?) ORDER BY qa_id -- 末尾注释",
                "SELECT [a)b], N'it''s (' AS s FROM t ORDER BY 1",
                RAW + " UNION ALL SELECT 6 AS qa_id ORDER BY qa_id")) {
            AjSqlServerPageSql pageSql = AjSqlServerPageSql.parse(sql);
            assertNotNull(pageSql, sql);
            assertTrue(pageSql.isOrdered(), sql);
            assertEquals("", pageSql.getWith(), sql);
            assertEquals(sql, pageSql.getQuery(), sql);
        }
    }

    @Test
    public void testParse_notOrdered() {
        // 断言：ORDER BY 只在子查询、开窗函数、字符串、注释、标识符里
        for (String sql : Arrays.asList(
                RAW,
                RAW + " WHERE 'ORDER BY' = 'ORDER BY'",
                "SELECT o.id FROM (SELECT TOP 5 id FROM t ORDER BY id) o",
                "SELECT id, SUM(v) OVER (PARTITION BY g ORDER BY id) AS s FROM t",
                "SELECT id FROM t -- ORDER BY id",
                "SELECT id AS [order by] FROM t /* order by id */",
                "\n  /* 前导注释 */ -- 说明\n" + RAW)) {
            AjSqlServerPageSql pageSql = AjSqlServerPageSql.parse(sql);
            assertNotNull(pageSql, sql);
            assertFalse(pageSql.isOrdered(), sql);
        }
    }

    @Test
    public void testParse_trailingSemicolon() {
        // 断言：去掉单条语句末尾的分号，之后的空白、注释保留；字符串、标识符里的分号不动
        String[][] cases = {
                {RAW + " ORDER BY qa_id;", RAW + " ORDER BY qa_id"},
                {RAW + " ORDER BY qa_id; -- report", RAW + " ORDER BY qa_id -- report"},
                {RAW + " ORDER BY qa_id ;\n/* c */\n", RAW + " ORDER BY qa_id \n/* c */\n"},
                {"SELECT N'a;' AS [b;] FROM t ORDER BY 1", "SELECT N'a;' AS [b;] FROM t ORDER BY 1"},
                // 前导空白、注释：整条都是主查询，原样保留
                {"\n  " + RAW + " ORDER BY qa_id;", "\n  " + RAW + " ORDER BY qa_id"},
                {"/* 报表 */\n-- 说明\n" + RAW + " ORDER BY qa_id; -- 末尾注释",
                        "/* 报表 */\n-- 说明\n" + RAW + " ORDER BY qa_id -- 末尾注释"},
        };
        for (String[] c : cases) {
            AjSqlServerPageSql pageSql = AjSqlServerPageSql.parse(c[0]);
            assertNotNull(pageSql, c[0]);
            assertEquals("", pageSql.getWith(), c[0]);
            assertTrue(pageSql.isOrdered(), c[0]);
            assertEquals(c[1], pageSql.getQuery(), c[0]);
        }
    }

    @Test
    public void testParse_cte() {
        // 断言：WITH 子句与主查询在原文上切开，? 的先后不变；多个 CTE、列清单、方括号里的 select 不当作主查询
        AjSqlServerPageSql pageSql = AjSqlServerPageSql.parse(
                "WITH items AS (" + RAW + " WHERE qa_id > ?)\nSELECT qa_id FROM items WHERE qa_id < ? ORDER BY qa_id;");
        assertNotNull(pageSql);
        assertTrue(pageSql.isOrdered());
        assertEquals("WITH items AS (" + RAW + " WHERE qa_id > ?)\n", pageSql.getWith());
        assertEquals("SELECT qa_id FROM items WHERE qa_id < ? ORDER BY qa_id", pageSql.getQuery());

        pageSql = AjSqlServerPageSql.parse("WITH a(x) AS (SELECT 1), [select] AS (SELECT x FROM a) select x FROM [select] ORDER BY x");
        assertNotNull(pageSql);
        assertEquals("WITH a(x) AS (SELECT 1), [select] AS (SELECT x FROM a) ", pageSql.getWith());
        assertEquals("select x FROM [select] ORDER BY x", pageSql.getQuery());

        // 断言：CTE 里有 ORDER BY、主查询没有，不算
        pageSql = AjSqlServerPageSql.parse("WITH a AS (SELECT TOP 3 x FROM t ORDER BY x) SELECT x FROM a");
        assertNotNull(pageSql);
        assertFalse(pageSql.isOrdered());
    }

    @Test
    public void testParse_notSupported() {
        // 断言：多条语句、非 SELECT、Druid 解析不了的写法返回 null，由 WallFilter、数据库按原 SQL 报错
        for (String sql : Arrays.asList(
                RAW + " ORDER BY qa_id; SELECT 1",
                "UPDATE t SET a = 1",
                "SELECT [x]] y] FROM t ORDER BY 1")) {
            assertNull(AjSqlServerPageSql.parse(sql), sql);
        }
    }

    @Test
    public void testWallFilter() {
        // 断言：末尾分号后再追加分页，被 WallFilter（SQL Server 方言的默认配置，同 AjJdbcManager）当作多条语句拒绝，即去掉分号的原因
        assertFalse(wallAllows(RAW + " ORDER BY qa_id;\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"));
        // 断言：去掉分号的分页、CTE 的 count 都能通过；原有的尾注释接上分页后不再位于末尾
        for (String sql : Arrays.asList(
                RAW + " ORDER BY qa_id -- 末尾注释\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                "WITH items AS (" + RAW + " WHERE qa_id > ?)\nselect count_big(1) as count from (SELECT qa_id FROM items"
                        + " ORDER BY qa_id\nOFFSET 0 ROWS\n) as gaeaExecute")) {
            assertTrue(wallAllows(sql), sql);
        }
        // 断言：WallFilter 原有的注释规则不变（与分页无关）：末尾的注释、含 or 等关键字的注释（如 report）拒绝
        assertFalse(wallAllows(RAW + " ORDER BY qa_id; -- 末尾注释"));
        assertFalse(wallAllows(RAW + " -- report\nORDER BY qa_id"));
        assertFalse(wallAllows(RAW + " ORDER BY qa_id -- report\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"));
    }

    /**
     * WallFilter 是否放行；每次新建：它按参数化后的 SQL 缓存结论，只差注释、分号的 SQL 会共用一个结论
     */
    private static boolean wallAllows(String sql) {
        return new SQLServerWallProvider().check(sql).getViolations().isEmpty();
    }

}
