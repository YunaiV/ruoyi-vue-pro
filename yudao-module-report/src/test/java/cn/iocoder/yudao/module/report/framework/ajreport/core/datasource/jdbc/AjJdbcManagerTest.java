package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import com.alibaba.druid.filter.Filter;
import com.alibaba.druid.filter.stat.StatFilter;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.druid.stat.JdbcSqlStat;
import com.alibaba.druid.wall.WallFilter;
import com.alibaba.fastjson2.JSONObject;
import org.apache.ibatis.mapping.BoundSql;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.TimeZone;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import cn.hutool.core.util.StrUtil;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link AjJdbcManager} 的单元测试类
 *
 * 不连外部库：用 H2 内存库当目标库
 *
 * @author 芋道源码
 */
public class AjJdbcManagerTest extends BaseMockitoUnitTest {

    private static final String H2_DRIVER = "org.h2.Driver";

    private AjReportProperties properties;
    private AjJdbcManager manager;

    private String url;
    /**
     * 保持一个连接，保证内存库在测试期间存在
     */
    private Connection keeper;

    @BeforeEach
    public void setUp() throws SQLException {
        url = "jdbc:h2:mem:ajjdbc_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        keeper = DriverManager.getConnection(url, "sa", "");
        try (Statement statement = keeper.createStatement()) {
            statement.execute("create table t_user(id int primary key, name varchar(20), age int)");
            statement.execute("insert into t_user values (1, 'tom', 10), (2, 'jerry', null), (3, '张三', 30), (4, 'x', 40)");
        }
        properties = new AjReportProperties();
        manager = new AjJdbcManager(properties);
    }

    @AfterEach
    public void tearDown() throws SQLException {
        manager.destroy();
        keeper.close();
    }

    private AjJdbcConnectionConfig config() {
        return new AjJdbcConnectionConfig("jdbc", H2_DRIVER, url, "sa", "");
    }

    /**
     * 执行一条语句，不要列名
     */
    private List<JSONObject> query(Long dataSourceId, AjJdbcConnectionConfig config, BoundSql boundSql) {
        return manager.query(dataSourceId, config, boundSql, null);
    }

    /**
     * 没有参数的语句
     */
    private static BoundSql sql(String sql) {
        return AjSqlTemplate.parse(sql, null, null, null, null);
    }

    @SuppressWarnings("unchecked")
    private DruidDataSource poolOf(Long id) {
        Map<Long, Object> pools = (Map<Long, Object>) ReflectionTestUtils.getField(manager, "pools");
        Object holder = pools.get(id);
        return holder == null ? null : (DruidDataSource) ReflectionTestUtils.getField(holder, "dataSource");
    }

    // ========== 查询 ==========

    @Test
    public void testQuery_labelsAndRows() {
        // 调用：查询带别名和不带别名的列
        List<JSONObject> rows = query(1L, config(),
                sql("select id as \"userId\", name as \"userName\", age from t_user where id <= 3 order by id"));
        // 断言：别名原样保留，未别名的列用库里的列名，NULL 值保留为 null，中文正常
        assertEquals(3, rows.size());
        assertEquals(Arrays.asList("userId", "userName", "AGE"), new ArrayList<>(rows.get(0).keySet())); // 别名原样，未别名的是库里的列名，顺序不变
        assertEquals(1, rows.get(0).get("userId"));
        assertEquals("tom", rows.get(0).get("userName"));
        assertEquals(10, rows.get(0).get("AGE"));
        assertTrue(rows.get(1).containsKey("AGE"));
        assertNull(rows.get(1).get("AGE"));
        assertEquals("张三", rows.get(2).get("userName"));
    }

    @Test
    public void testQuery_boundValues_throughPoolFilters() {
        // 参数值经连接池（stat、wall 过滤器）作为绑定值执行，引号、注释符不改变语句结构
        assertEquals(1, query(1L, config(), bind("select id from t_user where name = '${name}'", "name", "tom")).size());
        assertTrue(query(1L, config(), bind("select id from t_user where name = '${name}'", "name", "tom' or '1'='1")).isEmpty());
        assertTrue(query(1L, config(), bind("select id from t_user where name = ${name}", "name", "'tom' or 1=1 -- ")).isEmpty());
        // 列表、LIKE、数字、NULL
        List<JSONObject> rows = query(1L, config(), bind("select id from t_user where id in (${ids}) order by id", "ids", "1, 3"));
        assertEquals(Arrays.asList(1, 3), Arrays.asList(rows.get(0).get("ID"), rows.get(1).get("ID")));
        rows = query(1L, config(), bind("select name from t_user where name like '%${k}%'", "k", "err"));
        assertEquals("jerry", rows.get(0).get("NAME"));
        assertEquals(2, query(1L, config(), bind("select id from t_user where age >= ${age}", "age", "30")).size());
        assertTrue(query(1L, config(), bind("select id from t_user where age = ${age}", "age", null)).isEmpty());
    }

    private static BoundSql bind(String template, String name, Object value) {
        Map<String, Object> values = new java.util.HashMap<>();
        values.put(name, value);
        return AjSqlTemplate.parse(template, null, values, values, null);
    }

    @Test
    public void testQuery_duplicateLabels_firstColumnLikeAj() {
        // 同 AJ-Report 的 rs.getObject(label)：完全同名时取第一列（不是后一列覆盖）
        List<JSONObject> rows = query(1L, config(), sql("select 11 as \"SameAlias\", 22 as \"SameAlias\""));
        assertEquals(1, rows.get(0).size());
        assertEquals(11, rows.get(0).get("SameAlias"));

        // 只差大小写：两个键都保留，值都取第一列（H2 与 MySQL、PostgreSQL 驱动一样按列名查找不区分大小写）
        rows = query(1L, config(), sql("select 11 as \"Id\", 22 as \"id\""));
        assertEquals(Arrays.asList("Id", "id"), new ArrayList<>(rows.get(0).keySet()));
        assertEquals(11, rows.get(0).get("Id"));
        assertEquals(11, rows.get(0).get("id"));
    }

    @Test
    public void testQuery_emptyResult() {
        // 没有匹配行时返回空列表
        assertTrue(query(1L, config(), sql("select * from t_user where id < 0")).isEmpty());
    }

    @Test
    public void testQuery_columns() {
        // 调用：0 行，要列名
        List<String> columns = new ArrayList<>();
        List<JSONObject> rows = manager.query(1L, config(),
                sql("select id as \"userId\", name, age from t_user where id < 0"), columns);
        // 断言：数据行仍为空，不补行；列名取结果集元数据，同有数据时的列名、顺序
        assertTrue(rows.isEmpty());
        assertEquals(Arrays.asList("userId", "NAME", "AGE"), columns);

        // 准备参数
        List<String> dataColumns = new ArrayList<>();

        // 调用：有数据时列名与第一行的字段一致
        rows = manager.query(1L, config(), sql("select id as \"userId\", name, age from t_user where id = 1"), dataColumns);
        // 断言
        assertEquals(new ArrayList<>(rows.get(0).keySet()), dataColumns);
    }

    @Test
    public void testQuery_urlTrimmed() {
        // 准备参数
        // 连接串原样使用，只去掉首尾空白
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", H2_DRIVER, "  " + url + "  ", "sa", "");

        // 调用
        List<JSONObject> rows = query(2L, config, sql("select * from t_user"));
        // 断言：首尾空白去掉后仍能连上，返回 4 行
        assertEquals(4, rows.size());
    }

    @Test
    public void testQuery_rowsExceed() {
        // 准备参数：最大行数设为 3
        properties.getSql().setMaxRows(3);

        // 正好 3 行不报错
        assertEquals(3, query(1L, config(), sql("select * from t_user where id <= 3")).size());
        // 4 行超出，抛错而不是静默截断
        ServiceException ex = assertServiceExceptionCode(() -> query(1L, config(), sql("select * from t_user")), AJ_DATA_SOURCE_ROWS_EXCEED);
        assertTrue(ex.getMessage().contains("3"), ex.getMessage());
        // 超限后连接已归还，池仍然可用
        assertEquals(1, query(1L, config(), sql("select * from t_user where id = 1")).size());
    }

    @Test
    public void testQuery_statementError() {
        // 调用，并断言异常：表不存在，错误信息含表名且不换行
        ServiceException ex = assertServiceExceptionCode(() -> query(1L, config(), sql("select * from no_such_table")), AJ_DATA_SOURCE_EXECUTE_FAILED);
        assertTrue(ex.getMessage().toLowerCase().contains("no_such_table"), ex.getMessage());
        assertFalse(ex.getMessage().contains("\n"));
        // 语句错误不销毁池
        assertTrue(manager.hasPool(1L));
        // 语法错误先被 WallFilter 拦下，返回固定文案，不带 SQL
        ServiceException syntaxEx = assertServiceExceptionCode(() -> query(1L, config(), sql("selec 1")), AJ_DATA_SOURCE_EXECUTE_FAILED);
        assertTrue(syntaxEx.getMessage().contains(AjJdbcManager.WALL_VIOLATION_MESSAGE), syntaxEx.getMessage());
        assertFalse(syntaxEx.getMessage().contains("selec"), syntaxEx.getMessage());
    }

    @Test
    public void testQuery_timeout() {
        // 准备参数：查询超时设为 1 秒
        properties.getSql().setQueryTimeoutSeconds(1);

        // 调用，并断言异常：长时间运行的查询超时
        assertServiceExceptionCode(() -> query(1L, config(),
                sql("select count(*) from system_range(1, 1000000000) a, system_range(1, 1000000000) b")), AJ_DATA_SOURCE_QUERY_TIMEOUT);
        // 超时之后同一个池仍能执行后续查询
        assertEquals(1, query(1L, config(), sql("select 1")).size());
    }

    @Test
    public void testQuery_connectionFailed_poolNotKept() {
        // 准备参数：指向连不上的地址
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", H2_DRIVER, "jdbc:h2:tcp://127.0.0.1:1/nodb", "sa", "");

        // 调用，并断言异常：连接失败
        assertServiceExceptionCode(() -> query(5L, config, sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：连不上的池不保留
        assertFalse(manager.hasPool(5L), "连不上的池不保留");
    }

    /**
     * 连接数已满的驱动：建立连接时稍等后报错，同 MySQL 连接数达到 max_connections 时的 Too many connections
     *
     * @author 芋道源码
     */
    public static class TooManyConnectionsDriver implements java.sql.Driver {

        static final String MESSAGE = "Too many connections";

        @Override
        public Connection connect(String url, java.util.Properties info) throws SQLException {
            if (!acceptsURL(url)) {
                return null;
            }
            try {
                Thread.sleep(100); // 建立连接需要时间：其他请求在这期间进来等待同一个池
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            throw new SQLException(MESSAGE, "08004", 1040);
        }

        @Override
        public boolean acceptsURL(String url) {
            return url != null && url.startsWith("jdbc:h2:");
        }

        @Override
        public java.sql.DriverPropertyInfo[] getPropertyInfo(String url, java.util.Properties info) {
            return new java.sql.DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public java.util.logging.Logger getParentLogger() {
            return java.util.logging.Logger.getGlobal();
        }

    }

    @Test
    public void testQuery_concurrentConnectionFailed_eachReportsCause() throws Exception {
        // 准备参数：4 个请求同时查询同一个数据源，数据库连接数已满
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", TooManyConnectionsDriver.class.getName(), url, "sa", "");
        int workers = 4;
        java.util.concurrent.ExecutorService callers = java.util.concurrent.Executors.newFixedThreadPool(workers);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        try {
            // 调用：同时发起查询
            List<java.util.concurrent.Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                futures.add(callers.submit(() -> {
                    start.await();
                    ServiceException ex = assertServiceExceptionCode(() -> query(9L, config, sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);
                    return ex.getMessage();
                }));
            }
            start.countDown();
            // 断言：每个请求都报数据库返回的原因；等待中的请求不因其他请求销毁连接池而报 DataSourceDisableException、DataSourceClosedException
            for (java.util.concurrent.Future<String> future : futures) {
                String message = future.get(30, java.util.concurrent.TimeUnit.SECONDS);
                assertTrue(message.contains(TooManyConnectionsDriver.MESSAGE), message);
            }
        } finally {
            callers.shutdownNow();
        }
        // 断言：连不上的池不保留
        assertFalse(manager.hasPool(9L), "连不上的池不保留");
    }

    /**
     * 把数据源当前的池换成 mock：沿用真实池的连接配置指纹，下次查询会复用它；返回换上的 holder
     */
    private Object replacePool(Long id, DruidDataSource mockPool, String failure) throws Exception {
        query(id, config(), sql("select 1")); // 建一个真实的池，取它的指纹
        @SuppressWarnings("unchecked")
        Map<Long, Object> pools = (Map<Long, Object>) ReflectionTestUtils.getField(manager, "pools");
        Object real = pools.get(id);
        ((DruidDataSource) ReflectionTestUtils.getField(real, "dataSource")).close();
        java.lang.reflect.Constructor<?> constructor = real.getClass().getDeclaredConstructor(String.class, DruidDataSource.class);
        constructor.setAccessible(true);
        Object holder = constructor.newInstance(ReflectionTestUtils.getField(real, "fingerprint"), mockPool);
        if (failure != null) {
            failureRef(holder).set(failure);
        }
        pools.put(id, holder);
        return holder;
    }

    @SuppressWarnings("unchecked")
    private static java.util.concurrent.atomic.AtomicReference<String> failureRef(Object holder) {
        return (java.util.concurrent.atomic.AtomicReference<String>) ReflectionTestUtils.getField(holder, "failure");
    }

    @Test
    public void testQuery_poolClosingByOthers_keepsRecordedCause() throws Exception {
        // 准备参数：Druid 关闭池时先置 enable=false 再置 closed=true，其间取连接抛 DataSourceDisableException、isClosed() 仍为 false；
        // 先失败的请求已记下数据库给出的原因
        DruidDataSource pool = mock(DruidDataSource.class);
        when(pool.getConnection()).thenThrow(new com.alibaba.druid.pool.DataSourceDisableException());
        when(pool.isClosed()).thenReturn(false);
        Object holder = replacePool(12L, pool, TooManyConnectionsDriver.MESSAGE);

        // 调用，并断言异常：按记录的原因报错
        ServiceException ex = assertServiceExceptionCode(() -> query(12L, config(), sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(ex.getMessage().contains(TooManyConnectionsDriver.MESSAGE), ex.getMessage());
        // 断言：记录的原因没被 DataSourceDisableException 覆盖；按 compare-and-remove 移除的是这个池
        assertEquals(TooManyConnectionsDriver.MESSAGE, failureRef(holder).get());
        assertFalse(manager.hasPool(12L));

        // 准备参数：DataSourceClosedException 同样识别，不覆盖原因
        DruidDataSource closedPool = mock(DruidDataSource.class);
        when(closedPool.getConnection()).thenThrow(new com.alibaba.druid.pool.DataSourceClosedException("dataSource already closed"));
        Object closedHolder = replacePool(13L, closedPool, TooManyConnectionsDriver.MESSAGE);
        ServiceException closedEx = assertServiceExceptionCode(() -> query(13L, config(), sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(closedEx.getMessage().contains(TooManyConnectionsDriver.MESSAGE), closedEx.getMessage());
        assertEquals(TooManyConnectionsDriver.MESSAGE, failureRef(closedHolder).get());
    }

    @Test
    public void testQuery_poolClosedWithoutRecordedCause_reportsDruidError() throws Exception {
        // 准备参数：池被关闭但没有记录原因（例如数据源修改、删除时销毁）
        DruidDataSource pool = mock(DruidDataSource.class);
        when(pool.getConnection()).thenThrow(new com.alibaba.druid.pool.DataSourceClosedException("dataSource already closed"));
        Object holder = replacePool(14L, pool, null);

        // 调用，并断言异常：报 Druid 的原异常，不翻译成别的文案，也不当作原因记下
        ServiceException ex = assertServiceExceptionCode(() -> query(14L, config(), sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(ex.getMessage().contains("dataSource already closed"), ex.getMessage());
        // 断言
        assertNull(failureRef(holder).get());
    }

    @Test
    public void testQuery_concurrentRealFailures_keepFirstCause() throws Exception {
        // 准备参数：已记下先失败请求的原因，本请求取连接遇到另一个实质错误（池仍未关闭）
        DruidDataSource pool = mock(DruidDataSource.class);
        when(pool.getConnection()).thenThrow(new SQLException("Access denied"));
        when(pool.isClosed()).thenReturn(false);
        Object holder = replacePool(15L, pool, TooManyConnectionsDriver.MESSAGE);

        // 调用，并断言异常：本请求报自己的原因
        ServiceException ex = assertServiceExceptionCode(() -> query(15L, config(), sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(ex.getMessage().contains("Access denied"), ex.getMessage());
        // 断言：池上保留先记的原因
        assertEquals(TooManyConnectionsDriver.MESSAGE, failureRef(holder).get());
        assertFalse(manager.hasPool(15L));
    }

    @Test
    public void testQuery_sqlServerModifyStatement_rejectedBeforeExecute() throws SQLException {
        // 准备参数：SQL Server 类型（用 H2 当目标库，拒绝失效时语句会真的执行），以及通用 jdbc 类型填 jdbc:sqlserver: 连接串
        JSONObject sqlServer = new JSONObject();
        sqlServer.put("driverName", H2_DRIVER);
        sqlServer.put("jdbcUrl", url);
        sqlServer.put("username", "sa");
        sqlServer.put("password", "");
        JSONObject generic = new JSONObject();
        generic.putAll(sqlServer);
        generic.put("jdbcUrl", "jdbc:sqlserver://127.0.0.1:1;databaseName=qa");

        // 调用，并断言异常：增删改执行前拒绝，提示只支持查询
        for (String statement : Arrays.asList("delete from t_user where id = 1", "update t_user set age = 1",
                "insert into t_user values (9, 'x', 1)", "drop table t_user",
                "select id into t_copy from t_user union select 9")) {
            AjDataSourceQuery query = new AjDataSourceQuery().setQuery(statement);
            ServiceException ex = assertServiceExceptionCode(() -> manager.query(10L, AjDataSourceTypeEnum.SQL_SERVER, sqlServer, query),
                    AJ_DATA_SOURCE_EXECUTE_FAILED);
            assertTrue(ex.getMessage().contains(AjJdbcManager.QUERY_ONLY_MESSAGE), ex.getMessage());
            // 通用 jdbc 类型：同样在连接之前拒绝，不是连接失败
            assertServiceExceptionCode(() -> manager.query(11L, AjDataSourceTypeEnum.JDBC, generic, query), AJ_DATA_SOURCE_EXECUTE_FAILED);
        }
        // 断言：没有建池，数据未被修改
        assertFalse(manager.hasPool(10L));
        assertFalse(manager.hasPool(11L));
        try (Statement statement = keeper.createStatement(); ResultSet rs = statement.executeQuery("select count(*), sum(age) from t_user")) {
            assertTrue(rs.next());
            assertEquals(4, rs.getInt(1));
            assertEquals(80, rs.getInt(2));
        }
        // 断言：查询照常执行
        PageResult<JSONObject> result = manager.query(10L, AjDataSourceTypeEnum.SQL_SERVER, sqlServer,
                new AjDataSourceQuery().setQuery("select count(*) as c from t_user"));
        assertEquals(4, result.getList().get(0).getIntValue("C"));
        // 断言：普通集合查询照常执行
        PageResult<JSONObject> union = manager.query(10L, AjDataSourceTypeEnum.SQL_SERVER, sqlServer,
                new AjDataSourceQuery().setQuery("select id from t_user where id = 1 union all select id from t_user where id = 2"));
        assertEquals(2, union.getList().size());
    }

    @Test
    public void testQuery_wrongPassword_connectionFailed() {
        // 准备参数：口令错误
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", H2_DRIVER, url, "sa", "wrong");

        // 调用，并断言异常：连接失败
        assertServiceExceptionCode(() -> query(6L, config, sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 断言：不留下连接池
        assertFalse(manager.hasPool(6L));
    }

    @Test
    public void testQuery_blankUrl_noPoolCreated() {
        // 准备参数：连接串为空白
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", H2_DRIVER, " ", "sa", "");

        // 调用，并断言异常：缺少必填参数
        assertServiceExceptionCode(() -> query(7L, config, sql("select 1")), AJ_PARAM_REQUIRED);

        // 断言：没有创建连接池
        assertFalse(manager.hasPool(7L));
    }

    @Test
    public void testQuery_driverNotInstalled() {
        // 准备参数：驱动类不存在
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", "com.nope.NoDriver", url, "sa", "");

        // 调用，并断言异常：连接失败
        ServiceException ex = assertServiceExceptionCode(() -> query(8L, config, sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：提示未安装驱动，不留下连接池
        assertTrue(ex.getMessage().contains("未安装驱动 com.nope.NoDriver"), ex.getMessage());
        assertFalse(manager.hasPool(8L));
    }

    @Test
    public void testQuery_driverClassNotADriver() {
        // 准备参数：驱动类存在，但不是 JDBC 驱动
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", "java.lang.StringBuilder", url, "sa", "");

        // 调用，并断言异常：连接失败
        ServiceException ex = assertServiceExceptionCode(() -> query(8L, config, sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：提示无法加载驱动
        assertTrue(ex.getMessage().contains("无法加载"), ex.getMessage());
    }

    // ========== 连接池 ==========

    @Test
    public void testPool_reusedForSameConfig() {
        // 调用：多次查询同一个数据源（含内容相同的新配置对象）
        query(1L, config(), sql("select 1"));
        DruidDataSource first = poolOf(1L);
        query(1L, config(), sql("select 1"));
        // 内容相同的另一个配置对象也复用
        query(1L, config(), sql("select 2"));
        // 断言：始终复用同一个池，查询结束后连接已归还
        assertNotNull(first);
        assertSame(first, poolOf(1L));
        assertFalse(first.isClosed());
        assertEquals(0, first.getActiveCount(), "查询结束后连接已归还");
    }

    @Test
    public void testPool_perDataSourceId() {
        // 调用：两个数据源各查询一次
        query(1L, config(), sql("select 1"));
        query(2L, config(), sql("select 1"));
        // 断言：每个数据源有各自独立的池
        assertNotSame(poolOf(1L), poolOf(2L));
    }

    @Test
    public void testPool_replacedWhenFingerprintChanges() throws SQLException {
        // 调用：先查询建池，记录旧池
        query(1L, config(), sql("select 1"));
        DruidDataSource old = poolOf(1L);

        // 连接串变化（例如其他节点修改了数据源）：换新池，旧池关闭
        String url2 = "jdbc:h2:mem:ajjdbc_other_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
        try (Connection other = DriverManager.getConnection(url2, "sa", "")) {
            query(1L, new AjJdbcConnectionConfig("jdbc", H2_DRIVER, url2, "sa", ""), sql("select 1"));
            DruidDataSource replaced = poolOf(1L);
            // 断言：换成新池，旧池已关闭
            assertNotSame(old, replaced);
            assertTrue(old.isClosed());
            assertFalse(replaced.isClosed());
        }
    }

    @Test
    public void testPool_replacedWhenCredentialChanges() {
        // 调用：先查询建池，记录旧池
        query(1L, config(), sql("select 1"));
        DruidDataSource old = poolOf(1L);

        // 口令变化：换池；新口令错误则连接失败，且不留下池
        assertServiceExceptionCode(() -> query(1L,
                new AjJdbcConnectionConfig("jdbc", H2_DRIVER, url, "sa", "changed"), sql("select 1")), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：旧池已关闭，且失败后不留下新池
        assertTrue(old.isClosed());
        assertFalse(manager.hasPool(1L));
    }

    @Test
    public void testRemovePool_destroysPool() {
        // 调用：先查询建池
        query(1L, config(), sql("select 1"));
        DruidDataSource pool = poolOf(1L);
        assertTrue(manager.hasPool(1L));

        // 调用：移除连接池
        manager.removePool(1L);
        // 断言：池已被移除并销毁
        assertFalse(manager.hasPool(1L));
        assertTrue(pool.isClosed());
        // 之后再查会新建池
        query(1L, config(), sql("select 1"));
        assertNotSame(pool, poolOf(1L));
        // 空编号、不存在的编号不报错
        assertDoesNotThrow(() -> manager.removePool(null));
        assertDoesNotThrow(() -> manager.removePool(999L));
    }

    @Test
    public void testPoolSettings() {
        // 调用：先查询建池
        query(1L, config(), sql("select 1"));
        DruidDataSource pool = poolOf(1L);
        // 断言：连接池的名称与各项参数同 AJ-Report
        assertEquals("aj-report-1", pool.getName());
        // 同 AJ-Report 的 spring.druid：初始、最小空闲 50，最多 100，取连接等待 5 秒；建立物理连接的超时仍是 10 秒
        assertEquals(50, pool.getInitialSize());
        assertEquals(50, pool.getMinIdle());
        assertEquals(100, pool.getMaxActive());
        assertEquals(5000, pool.getMaxWait());
        assertEquals(AjJdbcManager.CONNECT_TIMEOUT_MS, pool.getConnectTimeout());
        assertEquals(50, pool.getCreateCount(), "首次取连接时建立 initialSize 个连接");
        assertEquals(50, pool.getPoolingCount());
        // 同 AJ-Report：默认不设只读、读超时；空闲检测语句 select 1
        assertNull(pool.getDefaultReadOnly());
        assertEquals(0, pool.getSocketTimeout());
        // 与 AJ-Report 不同：借出时检测，断线恢复后不会逐个取到失效连接
        assertTrue(pool.isTestOnBorrow());
        assertTrue(pool.isTestWhileIdle());
        assertEquals("select 1", pool.getValidationQuery());
        assertEquals(60_000, pool.getTimeBetweenEvictionRunsMillis());
        assertEquals(300_000, pool.getMinEvictableIdleTimeMillis());
    }

    @Test
    public void testBuildValidationQuery_oracleAddsFromDual() {
        // Oracle 驱动的检测语句加 FROM DUAL，其他驱动为 select 1
        assertEquals("select 1 FROM DUAL", AjJdbcManager.buildValidationQuery("oracle.jdbc.driver.OracleDriver"));
        assertEquals("select 1", AjJdbcManager.buildValidationQuery("com.mysql.cj.jdbc.Driver"));
        assertEquals("select 1", AjJdbcManager.buildValidationQuery("dm.jdbc.driver.DmDriver"));
    }

    @Test
    public void testSapHana_validationQueryAndDefaultDriver() throws Exception {
        // SAP HANA 驱动的检测语句用 FROM DUMMY（HANA 的 SELECT 必须带 FROM）
        assertEquals("SELECT 1 FROM DUMMY", AjJdbcManager.buildValidationQuery("com.sap.db.jdbc.Driver"));
        // 断言：枚举默认的驱动类、连接串与类路径上的 ngdbc 驱动一致（只校验驱动接受连接串，不连接数据库）
        AjDataSourceTypeEnum type = AjDataSourceTypeEnum.SAP_HANA;
        Driver driver = (Driver) Class.forName(type.getFormItems().get(0).getValue()).getDeclaredConstructor().newInstance();
        assertTrue(driver.acceptsURL(type.getFormItems().get(1).getValue()));
    }

    @Test
    public void testPoolFilters_statAndWallMounted_queriesCounted() {
        // 调用：执行两条字面量不同的查询，取出连接池
        query(1L, config(), sql("select name from t_user where id = 1"));
        query(1L, config(), sql("select name from t_user where id = 2"));
        DruidDataSource pool = poolOf(1L);

        // 过滤器：stat（合并 SQL、慢 SQL 500 毫秒）、wall，同 AJ-Report 的 spring.druid.filters=stat,wall
        List<Filter> filters = pool.getProxyFilters();
        assertEquals(2, filters.size());
        StatFilter statFilter = (StatFilter) filters.get(0);
        assertTrue(statFilter.isMergeSql());
        assertEquals(500, statFilter.getSlowSqlMillis());
        assertInstanceOf(WallFilter.class, filters.get(1));
        assertEquals("h2", ((WallFilter) filters.get(1)).getDbType());
        // 查询统计：字面量不同的两条 SQL 合并为一条，执行 2 次
        JdbcSqlStat sqlStat = pool.getDataSourceStat().getSqlStatMap().values().stream()
                .filter(stat -> stat.getSql().toLowerCase().contains("from t_user")).findFirst().orElse(null);
        assertNotNull(sqlStat, String.valueOf(pool.getDataSourceStat().getSqlStatMap().keySet()));
        assertTrue(sqlStat.getSql().contains("?"), sqlStat.getSql());
        assertEquals(2, sqlStat.getExecuteCount());
        assertTrue(((WallFilter) filters.get(1)).getProvider().getCheckCount() >= 2, "wall 检查过两条查询");
    }

    @Test
    public void testPoolFilters_wallRejectsMultiStatement_poolKept() {
        // 调用，并断言异常：多语句被 WallFilter 拦下
        ServiceException ex = assertServiceExceptionCode(() -> query(1L, config(), sql("select * from t_user; delete from t_user")), AJ_DATA_SOURCE_EXECUTE_FAILED);

        // 返回固定文案：不带 Druid 的原始消息、SQL、版本号（分享页匿名可见），详情只记服务端日志
        assertTrue(ex.getMessage().contains(AjJdbcManager.WALL_VIOLATION_MESSAGE), ex.getMessage());
        assertFalse(ex.getMessage().contains("sql injection violation"), ex.getMessage());
        assertFalse(ex.getMessage().contains("t_user"), ex.getMessage());
        assertFalse(ex.getMessage().contains("druid"), ex.getMessage());
        assertTrue(manager.hasPool(1L));
        // 没有执行删除；正常查询照常
        assertEquals(4, query(1L, config(), sql("select * from t_user")).size());
    }

    @Test
    public void testBuildFilters_wallByDialect() {
        // Druid 支持 wall 的方言：stat + wall
        for (String jdbcUrl : Arrays.asList("jdbc:mysql://127.0.0.1:3306/db", "jdbc:oracle:thin:@//127.0.0.1:1521/orcl",
                "jdbc:sqlserver://127.0.0.1:1433;DatabaseName=db", "jdbc:postgresql://127.0.0.1:5432/db",
                "jdbc:opengauss://127.0.0.1:5432/db", "jdbc:h2:mem:x")) {
            List<Filter> filters = buildFilters(jdbcUrl);
            assertEquals(2, filters.size(), jdbcUrl);
            assertInstanceOf(StatFilter.class, filters.get(0));
            assertInstanceOf(WallFilter.class, filters.get(1));
        }
        // Druid 不支持 wall 的方言：只挂 stat，不因 dbType not support 无法取数
        for (String jdbcUrl : Arrays.asList("jdbc:dm://127.0.0.1:5236", "jdbc:kingbase8://127.0.0.1:54321/test",
                "jdbc:impala://127.0.0.1:21050/ods")) {
            List<Filter> filters = buildFilters(jdbcUrl);
            assertEquals(1, filters.size(), jdbcUrl);
            assertInstanceOf(StatFilter.class, filters.get(0));
        }
    }

    private static List<Filter> buildFilters(String jdbcUrl) {
        DruidDataSource dataSource = new DruidDataSource();
        try {
            dataSource.setUrl(jdbcUrl);
            return AjJdbcManager.buildFilters(dataSource);
        } finally {
            dataSource.close();
        }
    }

    @Test
    public void testQuery_poolExhausted_waitsThenFails_poolKept() throws SQLException {
        // 调用：先查询建池
        query(1L, config(), sql("select 1"));
        DruidDataSource pool = poolOf(1L);
        // 占满 100 个连接
        List<Connection> held = new ArrayList<>();
        try {
            for (int i = 0; i < AjJdbcManager.POOL_MAX_ACTIVE; i++) {
                held.add(pool.getConnection());
            }

            // 调用：连接被占满后再查询，并记录等待时间
            long start = System.currentTimeMillis();
            ServiceException ex = assertServiceExceptionCode(() -> query(1L, config(), sql("select * from t_user where name = 'secret'")), AJ_DATA_SOURCE_CONNECTION_FAILED);
            long waited = System.currentTimeMillis() - start;

            // 等待 maxWait（5 秒）后失败；池保留、未关闭，错误信息不带运行中的 SQL
            assertTrue(waited >= 4500 && waited < 9000, "等待毫秒数：" + waited);
            assertTrue(ex.getMessage().contains("连接池繁忙"), ex.getMessage());
            assertFalse(ex.getMessage().contains("t_user"), ex.getMessage());
            assertSame(pool, poolOf(1L));
            assertFalse(pool.isClosed());
        } finally {
            for (Connection connection : held) {
                connection.close();
            }
        }
        // 连接归还后照常查询
        assertEquals(4, query(1L, config(), sql("select * from t_user")).size());
    }

    @Test
    public void testPoolSettings_readOnlyAndTimeoutConfigured() {
        // 准备参数：开启只读，查询超时设为 5 秒
        properties.getSql().setReadOnly(true);
        properties.getSql().setQueryTimeoutSeconds(5);

        // 调用：先查询建池
        query(1L, config(), sql("select 1"));
        DruidDataSource pool = poolOf(1L);
        // 断言：默认只读，socket 超时为 35 秒
        assertEquals(Boolean.TRUE, pool.getDefaultReadOnly());
        assertEquals(35_000, pool.getSocketTimeout());
        // 只读模式结束后回滚、恢复自动提交，连接可继续使用
        assertEquals(1, query(1L, config(), sql("select 1")).size());
        assertEquals(0, pool.getActiveCount());
    }

    @Test
    public void testQuery_defaultsLikeAj_noRowLimit() {
        // 默认不限行数（旧默认 10000）
        assertEquals(20000, query(1L, config(), sql("select x from system_range(1, 20000)")).size());
    }

    @Test
    public void testDestroy_closesAllPools() {
        // 调用：对两个数据源各查询一次，建两个池
        query(1L, config(), sql("select 1"));
        query(2L, config(), sql("select 1"));
        DruidDataSource p1 = poolOf(1L);
        DruidDataSource p2 = poolOf(2L);

        // 调用：销毁管理器
        manager.destroy();
        // 断言：所有池都已关闭
        assertTrue(p1.isClosed());
        assertTrue(p2.isClosed());
        assertFalse(manager.hasPool(1L));
    }

    // ========== 测试连接 ==========

    @Test
    public void testTestConnection_success() {
        // 测试连接成功
        assertDoesNotThrow(() -> manager.testConnection(config()));
        // 非池化：不会产生连接池
        assertFalse(manager.hasPool(1L));
    }

    @Test
    public void testTestConnection_wrongCredential() {
        // 调用，并断言异常：口令错误
        ServiceException ex = assertServiceExceptionCode(() -> manager.testConnection(new AjJdbcConnectionConfig("jdbc", H2_DRIVER, url, "sa", "wrong")), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：错误信息不泄露口令
        assertFalse(ex.getMessage().contains("wrong") && ex.getMessage().contains("password=wrong"));
    }

    @Test
    public void testTestConnection_unreachable() {
        // 调用，并断言异常：地址连不上
        assertServiceExceptionCode(() -> manager.testConnection(
                new AjJdbcConnectionConfig("jdbc", H2_DRIVER, "jdbc:h2:tcp://127.0.0.1:1/nodb", "sa", "")), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    @Test
    public void testTestConnection_driverNotInstalled() {
        // 调用，并断言异常：驱动未安装
        ServiceException ex = assertServiceExceptionCode(() -> manager.testConnection(new AjJdbcConnectionConfig("jdbc", "com.nope.NoDriver", url, "sa", "")), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：提示未安装驱动
        assertTrue(ex.getMessage().contains("未安装驱动"), ex.getMessage());
    }

    @Test
    public void testTestConnection_driverRejectsUrl() {
        // 准备参数
        // H2 驱动不认识 mysql 前缀：connect 返回 null
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", H2_DRIVER, "jdbc:mysql://127.0.0.1/x", "sa", "");

        // 调用，并断言异常
        ServiceException ex = assertServiceExceptionCode(() -> manager.testConnection(config), AJ_DATA_SOURCE_CONNECTION_FAILED);

        // 断言：提示驱动不接受该连接串
        assertTrue(ex.getMessage().contains("驱动不接受该连接串"), ex.getMessage());
    }

    @Test
    public void testTestConnection_blankUrl() {
        // 调用，并断言异常：连接串为空
        assertServiceExceptionCode(() -> manager.testConnection(new AjJdbcConnectionConfig("jdbc", H2_DRIVER, null, "sa", "")), AJ_PARAM_REQUIRED);
    }

    /**
     * 并发探测驱动：connect 时等另一个连接也进来，证明测试连接确实是并发执行的
     */
    public static class ConcurrencyProbeDriver implements java.sql.Driver {

        static volatile java.util.concurrent.CountDownLatch latch;

        @Override
        public Connection connect(String url, java.util.Properties info) throws SQLException {
            latch.countDown();
            try {
                if (!latch.await(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new SQLException("没有并发的连接请求");
                }
            } catch (InterruptedException ex) {
                throw new SQLException("interrupted");
            }
            return null; // 不返回连接；用 isValid 之前的空检查触发异常，这里用「驱动不接受」代替
        }

        @Override
        public boolean acceptsURL(String url) {
            return true;
        }

        @Override
        public java.sql.DriverPropertyInfo[] getPropertyInfo(String url, java.util.Properties info) {
            return new java.sql.DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public java.util.logging.Logger getParentLogger() {
            return java.util.logging.Logger.getGlobal();
        }

    }

    @Test
    public void testTestConnection_runsConcurrently() throws Exception {
        // 准备参数
        // 两个测试连接同时发起：都能进到驱动里（线程池不是只有一个工作线程）
        ConcurrencyProbeDriver.latch = new java.util.concurrent.CountDownLatch(2);
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("jdbc", ConcurrencyProbeDriver.class.getName(), url, "sa", "");
        java.util.concurrent.ExecutorService callers = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            // 调用：两个线程同时发起测试连接
            List<java.util.concurrent.Future<String>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(callers.submit(() -> {
                    try {
                        manager.testConnection(config);
                        return "ok";
                    } catch (ServiceException ex) {
                        return ex.getMessage();
                    }
                }));
            }
            // 断言：两个请求都进到驱动里，说明是并发执行的
            for (java.util.concurrent.Future<String> future : futures) {
                // 驱动返回 null：「驱动不接受该连接串」；如果不是并发，则会是「没有并发的连接请求」
                String message = future.get(20, java.util.concurrent.TimeUnit.SECONDS);
                assertTrue(message.contains("驱动不接受该连接串"), message);
            }
        } finally {
            callers.shutdownNow();
        }
    }

    // ========== 工具 ==========

    @Test
    public void testBrief() {
        // 取最内层异常信息并去掉换行，无信息取类名，null 返回「未知错误」，超长截断
        assertEquals("root cause", AjJdbcManager.brief(new RuntimeException("outer", new SQLException("middle", new IllegalStateException("root\n  cause")))));
        assertEquals("IllegalStateException", AjJdbcManager.brief(new IllegalStateException()));
        assertEquals("未知错误", AjJdbcManager.brief(null));
        String longText = AjJdbcManager.brief(new RuntimeException(StrUtil.repeat('x', 1000)));
        assertEquals(303, longText.length()); // 300 个字符 + 省略号
        assertTrue(longText.endsWith("..."));
    }

    @Test
    public void testConnectionConfig_toStringHidesSecrets() {
        // 准备参数
        AjJdbcConnectionConfig config = new AjJdbcConnectionConfig("mysql", "com.mysql.cj.jdbc.Driver", "jdbc:mysql://h/db?x=1", "root", "s3cr3t");

        // 调用
        String text = config.toString();
        // 断言：不含口令、用户名与连接串，仍含数据库类型
        assertFalse(text.contains("s3cr3t"));
        assertFalse(text.contains("root"));
        assertFalse(text.contains("jdbc:mysql://h"));
        assertTrue(text.contains("mysql"));
    }

    // ========== dealResult：日期时间转成与 AJ-Report 接口输出一致的字符串 ==========

    @Test
    public void testDealResult_null() {
        // null 返回 null
        assertNull(AjJdbcManager.dealResult(null));
    }

    @Test
    public void testDealResult_sqlDateAndTime() {
        // java.sql.Date、Time 转成日期、时间字符串
        assertEquals("2026-11-01", AjJdbcManager.dealResult(java.sql.Date.valueOf("2026-11-01")));
        assertEquals("09:12:00", AjJdbcManager.dealResult(java.sql.Time.valueOf("09:12:00")));
    }

    @Test
    public void testDealResult_timestampAndUtilDate_gmt8InAnyJvmZone() {
        // 准备参数
        // 同一绝对时刻 2024-02-29 05:06:07 UTC：同 AJ-Report 的 Jackson time-zone: GMT+8，UTC、上海两种 JVM 时区下都输出 13:06:07
        long epochMillis = Instant.parse("2024-02-29T05:06:07.123Z").toEpochMilli();
        TimeZone original = TimeZone.getDefault();
        try {
            // 调用：JVM 时区为 UTC、上海时
            for (String zone : new String[]{"UTC", "Asia/Shanghai"}) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                Object timestamp = AjJdbcManager.dealResult(new Timestamp(epochMillis));
                Object date = AjJdbcManager.dealResult(new Date(epochMillis));
                // 断言：Timestamp 和 Date 都按 GMT+8 输出
                assertEquals("2024-02-29 13:06:07", timestamp, zone);
                assertEquals("2024-02-29 13:06:07", date, zone);
            }
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void testDealResult_javaTime() {
        // 秒为 0 时也要输出秒，与 Jackson 的 ISO 输出一致
        assertEquals("2026-11-01T09:12:00", AjJdbcManager.dealResult(LocalDateTime.of(2026, 11, 1, 9, 12, 0)));
        assertEquals("2026-11-01", AjJdbcManager.dealResult(LocalDate.of(2026, 11, 1)));
        assertEquals("09:12:00", AjJdbcManager.dealResult(LocalTime.of(9, 12, 0)));
        assertEquals("2026-11-01T09:12:00+08:00",
                AjJdbcManager.dealResult(OffsetDateTime.of(2026, 11, 1, 9, 12, 0, 0, ZoneOffset.ofHours(8))));
    }

    @Test
    public void testDealResult_otherTypesUnchanged() {
        // 准备参数
        BigDecimal amount = new BigDecimal("20997.00");

        // 调用
        Object result = AjJdbcManager.dealResult(amount);
        // 断言：BigDecimal、字符串、数字原样返回
        assertSame(amount, result);
        assertEquals("华东", AjJdbcManager.dealResult("华东"));
        assertEquals(3, AjJdbcManager.dealResult(3));
    }

    @Test
    public void testReadRows_oracleTimestampWithTimeZone() throws SQLException {
        // 准备参数：Oracle 官方驱动的 TIMESTAMP WITH TIME ZONE（-101）、WITH LOCAL TIME ZONE（-102）列，及普通列。
        // JDBC Mock 模拟驱动的列类型，未连接真实 Oracle
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(3);
        when(metaData.getColumnLabel(1)).thenReturn("TZ");
        when(metaData.getColumnLabel(2)).thenReturn("LTZ");
        when(metaData.getColumnLabel(3)).thenReturn("NAME");
        when(metaData.getColumnType(1)).thenReturn(AjJdbcManager.ORACLE_TIMESTAMPTZ);
        when(metaData.getColumnType(2)).thenReturn(AjJdbcManager.ORACLE_TIMESTAMPLTZ);
        when(metaData.getColumnType(3)).thenReturn(Types.VARCHAR);
        when(rs.findColumn("TZ")).thenReturn(1);
        when(rs.findColumn("LTZ")).thenReturn(2);
        when(rs.findColumn("NAME")).thenReturn(3);
        when(rs.next()).thenReturn(true, false);
        Timestamp time = Timestamp.from(Instant.parse("2024-02-29T05:06:07Z"));
        when(rs.getTimestamp(1)).thenReturn(time);
        when(rs.getTimestamp(2)).thenReturn(time);
        when(rs.getObject("NAME")).thenReturn("华东");

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0);
        // 断言：带时区的列改用 getTimestamp，按 GMT+8 格式化；不取驱动对象
        assertEquals("2024-02-29 13:06:07", rows.get(0).get("TZ"));
        assertEquals("2024-02-29 13:06:07", rows.get(0).get("LTZ"));
        assertEquals("华东", rows.get(0).get("NAME"));
        verify(rs, never()).getObject("TZ");
        verify(rs, never()).getObject("LTZ");
    }

    @Test
    public void testReadRows_duplicateLabelFirstColumnNotTimeZone() throws SQLException {
        // 准备参数：两列同名 X，第一列是字符串，第二列是 Oracle TIMESTAMP WITH TIME ZONE。JDBC Mock，未连接真实 Oracle
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(2);
        when(metaData.getColumnLabel(1)).thenReturn("X");
        when(metaData.getColumnLabel(2)).thenReturn("X");
        when(metaData.getColumnType(1)).thenReturn(Types.VARCHAR);
        when(metaData.getColumnType(2)).thenReturn(AjJdbcManager.ORACLE_TIMESTAMPTZ);
        when(rs.findColumn("X")).thenReturn(1);
        when(rs.next()).thenReturn(true, true, false);
        // 同名列按列名取值时，驱动在同一行里都返回第一列的值；每行按列名取两次
        when(rs.getObject("X")).thenReturn("华东", "华东", "华南", "华南");

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0);
        // 断言：同源按列名取第一列的值；第一列不是时间，不对它调用 getTimestamp；列名只在读行前定位一次
        assertEquals(2, rows.size());
        assertEquals("华东", rows.get(0).get("X"));
        assertEquals("华南", rows.get(1).get("X"));
        verify(rs, never()).getTimestamp(anyInt());
        verify(rs, never()).getTimestamp(anyString());
        verify(rs, times(2)).findColumn("X");
    }

    @Test
    public void testReadRows_withoutTimeZoneColumnNoFindColumn() throws SQLException {
        // 准备参数：普通列，其中一列列名为空
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(2);
        when(metaData.getColumnLabel(1)).thenReturn("NAME");
        when(metaData.getColumnLabel(2)).thenReturn("");
        when(metaData.getColumnType(1)).thenReturn(Types.VARCHAR);
        when(metaData.getColumnType(2)).thenReturn(Types.INTEGER);
        when(rs.next()).thenReturn(true, false);
        when(rs.getObject("NAME")).thenReturn("华东");
        when(rs.getObject(2)).thenReturn(7);

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0);
        // 断言：按列名取值，列名为空时按序号；没有带时区的列时不定位列
        assertEquals("华东", rows.get(0).get("NAME"));
        assertEquals(7, rows.get(0).get(""));
        verify(rs, never()).findColumn(anyString());
    }

    @Test
    public void testReadRows_timeZoneWithEmptyLabel() throws SQLException {
        // 准备参数：Oracle TIMESTAMP WITH TIME ZONE 列，列名为空
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(1);
        when(metaData.getColumnLabel(1)).thenReturn("");
        when(metaData.getColumnType(1)).thenReturn(AjJdbcManager.ORACLE_TIMESTAMPTZ);
        when(rs.next()).thenReturn(true, false);
        when(rs.getTimestamp(1)).thenReturn(Timestamp.from(Instant.parse("2024-02-29T05:06:07Z")));

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0);
        // 断言：列名为空时按序号取，不按列名定位
        assertEquals("2024-02-29 13:06:07", rows.get(0).get(""));
        verify(rs, never()).findColumn(anyString());
    }

    // ========== readRows：无时区的日期时间列按墙上时间输出（上游跟进 UP-29、I8I9N3、IBWUCD） ==========

    /**
     * 模拟一列日期时间：列名、列类型、列类型名，列名定位到自身
     */
    private static ResultSet mockTemporalColumn(String label, int columnType, String typeName) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(1);
        when(metaData.getColumnLabel(1)).thenReturn(label);
        when(metaData.getColumnType(1)).thenReturn(columnType);
        // 不区分数据库、不是特殊读取方式时不取类型名、不定位列，宽松桩
        lenient().when(metaData.getColumnTypeName(1)).thenReturn(typeName);
        lenient().when(rs.findColumn(label)).thenReturn(1);
        when(rs.next()).thenReturn(true, false);
        return rs;
    }

    @Test
    public void testReadRows_sqlServerDatetime2_localDateTime() throws SQLException {
        // 准备参数：SQL Server datetime2，驱动 getObject(LocalDateTime) 返回墙上时间（真库 mssql-jdbc 12.10 三个 JVM 时区一致）
        ResultSet rs = mockTemporalColumn("QA_DATETIME", Types.TIMESTAMP, "datetime2");
        when(rs.getObject(1, LocalDateTime.class)).thenReturn(LocalDateTime.of(2026, 11, 28, 9, 12, 34, 123_456_700));

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433;databaseName=qa");
        // 断言：原样输出到秒，同 Timestamp 原来的格式；不按 getObject 取 Timestamp
        assertEquals("2026-11-28 09:12:34", rows.get(0).get("QA_DATETIME"));
        verify(rs, never()).getObject("QA_DATETIME");
        verify(rs, never()).getTimestamp(anyInt());
    }

    @Test
    public void testReadRows_localDateTime_null() throws SQLException {
        // 准备参数：Oracle DATE 列为 NULL
        ResultSet rs = mockTemporalColumn("QA_DATE", Types.TIMESTAMP, "DATE");
        when(rs.getObject(1, LocalDateTime.class)).thenReturn(null);

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:oracle:thin:@//127.0.0.1:1521/FREEPDB1");
        // 断言
        assertTrue(rows.get(0).containsKey("QA_DATE"));
        assertNull(rows.get(0).get("QA_DATE"));
    }

    /**
     * 模拟驱动的 getTimestamp(int, Calendar)：按传入日历的时区把墙上时间解码成 Timestamp（同 JDBC 合同），依次返回
     */
    private static Answer<Timestamp> decodeWithCalendar(LocalDateTime... values) {
        AtomicInteger next = new AtomicInteger();
        return invocation -> {
            LocalDateTime value = values[next.getAndIncrement()];
            Calendar calendar = (Calendar) ((Calendar) invocation.getArgument(1)).clone();
            calendar.clear();
            calendar.set(value.getYear(), value.getMonthValue() - 1, value.getDayOfMonth(),
                    value.getHour(), value.getMinute(), value.getSecond());
            return new Timestamp(calendar.getTimeInMillis());
        };
    }

    @Test
    public void testReadRows_localDateTime_legacyDriverFallback() throws SQLException {
        // 准备参数：PostgreSQL timestamp，两行；旧驱动不支持 getObject(LocalDateTime)，退回按日历 getTimestamp
        ResultSet rs = mockTemporalColumn("qa_ts", Types.TIMESTAMP, "timestamp");
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getObject(1, LocalDateTime.class)).thenThrow(new java.sql.SQLFeatureNotSupportedException("legacy"));
        when(rs.getTimestamp(eq(1), any(Calendar.class))).thenAnswer(decodeWithCalendar(
                LocalDateTime.of(2026, 11, 28, 9, 12, 34), LocalDateTime.of(2026, 11, 29, 23, 0, 1)));

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:postgresql://127.0.0.1:5432/qa");
        // 断言：还原墙上时间；同一次读取只尝试一次 getObject(LocalDateTime)；不按 JVM 时区 getTimestamp
        assertEquals("2026-11-28 09:12:34", rows.get(0).get("qa_ts"));
        assertEquals("2026-11-29 23:00:01", rows.get(1).get("qa_ts"));
        verify(rs, times(1)).getObject(1, LocalDateTime.class);
        verify(rs, never()).getTimestamp(1);
    }

    @Test
    public void testReadRows_localDateTime_legacyDriverDstGap() throws SQLException {
        // 准备参数：JVM 时区为洛杉矶，SQL Server datetime2 的 2026-03-08 02:30:00 落在它夏令时跳过的时段；
        // 旧驱动未实现 getObject(int, Class)（sqljdbc4 抛 AbstractMethodError，真库核对）
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
        try {
            ResultSet rs = mockTemporalColumn("QA_LA_DST_GAP", Types.TIMESTAMP, "datetime2");
            when(rs.getObject(1, LocalDateTime.class)).thenThrow(new AbstractMethodError("legacy"));
            when(rs.getTimestamp(eq(1), any(Calendar.class))).thenAnswer(decodeWithCalendar(LocalDateTime.of(2026, 3, 8, 2, 30)));

            // 调用
            List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433");
            // 断言：墙上时间不被顺延；对照：按 JVM 时区解码再 toLocalDateTime 会得到 03:30
            assertEquals("2026-03-08 02:30:00", rows.get(0).get("QA_LA_DST_GAP"));
            assertEquals(LocalDateTime.of(2026, 3, 8, 3, 30),
                    Timestamp.valueOf(LocalDateTime.of(2026, 3, 8, 2, 30)).toLocalDateTime());
            verify(rs, never()).getTimestamp(1);
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void testReadRows_oracleDateMappedToDate_dateOnly() throws SQLException {
        // 准备参数：Oracle 连接设了 mapDateToTimestamp=false，DATE 列报 Types.DATE、getObject 返回 java.sql.Date（ojdbc11 23）
        ResultSet rs = mockTemporalColumn("QA_DATE", Types.DATE, "DATE");
        ResultSetMetaData metaData = rs.getMetaData();
        when(rs.getObject("QA_DATE")).thenReturn(java.sql.Date.valueOf("2026-11-28"));

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:oracle:thin:@//127.0.0.1:1521/FREEPDB1");
        // 断言：仍只输出日期；不取 LocalDateTime，也不查列类型名
        assertEquals("2026-11-28", rows.get(0).get("QA_DATE"));
        verify(rs, never()).getObject(anyInt(), eq(LocalDateTime.class));
        verify(metaData, never()).getColumnTypeName(anyInt());
    }

    @Test
    public void testReadRows_sqlServerDatetimeOffset_isoOffset() throws SQLException {
        // 准备参数：SQL Server datetimeoffset（-155），驱动 getObject(OffsetDateTime) 保留原偏移
        ResultSet rs = mockTemporalColumn("QA_OFFSET", AjJdbcManager.SQL_SERVER_DATETIMEOFFSET, "datetimeoffset");
        when(rs.getObject(1, OffsetDateTime.class)).thenReturn(OffsetDateTime.of(2026, 11, 28, 9, 12, 34, 0, ZoneOffset.ofHours(8)));

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433");
        // 断言：ISO 8601 带原偏移，不输出驱动对象 microsoft.sql.DateTimeOffset
        assertEquals("2026-11-28T09:12:34+08:00", rows.get(0).get("QA_OFFSET"));
        verify(rs, never()).getObject("QA_OFFSET");
    }

    @Test
    public void testReadRows_sqlServerDatetimeOffset_null() throws SQLException {
        // 准备参数：datetimeoffset 列为 NULL
        ResultSet rs = mockTemporalColumn("QA_OFFSET", AjJdbcManager.SQL_SERVER_DATETIMEOFFSET, "datetimeoffset");
        when(rs.getObject(1, OffsetDateTime.class)).thenReturn(null);

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433");
        // 断言
        assertTrue(rows.get(0).containsKey("QA_OFFSET"));
        assertNull(rows.get(0).get("QA_OFFSET"));
    }

    @Test
    public void testReadRows_sqlServerDatetimeOffset_legacyDriverFallback() throws SQLException {
        // 准备参数：旧驱动不支持 getObject(OffsetDateTime)：sqljdbc4 未实现 getObject(int, Class)（AbstractMethodError，真库核对）、
        // 明确不支持、mssql-jdbc 不支持的转换（12.x SQLState 22005、8.x 为 null，真库核对）；两行，退回按列名 getObject 取驱动对象
        Object driverObject = new Object(); // 代表 microsoft.sql.DateTimeOffset
        Throwable[] errors = {
                new AbstractMethodError("legacy"),
                new java.sql.SQLFeatureNotSupportedException("legacy"),
                new SQLException("The conversion from datetimeoffset to DATETIMEOFFSET is unsupported.", "22005"),
                new SQLException("不支持从 datetimeoffset 到 DATETIMEOFFSET 的转换。", (String) null),
        };
        for (Throwable error : errors) {
            ResultSet rs = mockTemporalColumn("QA_OFFSET", AjJdbcManager.SQL_SERVER_DATETIMEOFFSET, "datetimeoffset");
            when(rs.next()).thenReturn(true, true, false);
            when(rs.getObject(1, OffsetDateTime.class)).thenThrow(error);
            when(rs.getObject("QA_OFFSET")).thenReturn(driverObject, (Object) null);

            // 调用
            List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433");
            // 断言：查询不失败，同改动前输出驱动对象；同一次读取只尝试一次 getObject(OffsetDateTime)
            assertSame(driverObject, rows.get(0).get("QA_OFFSET"), error.toString());
            assertTrue(rows.get(1).containsKey("QA_OFFSET"));
            assertNull(rows.get(1).get("QA_OFFSET"));
            verify(rs, times(1)).getObject(1, OffsetDateTime.class);
        }
    }

    @Test
    public void testReadRows_sqlServerDatetimeOffset_ioErrorNotMasked() throws SQLException {
        // 准备参数：取 datetimeoffset 时连接中断、超时，不是不支持转换
        SQLException[] errors = {
                new SQLException("Connection reset", "08S01"),
                new SQLException("The query has timed out.", "HY008"),
                new java.sql.SQLRecoverableException("socket closed"),
        };
        for (SQLException error : errors) {
            ResultSet rs = mockTemporalColumn("QA_OFFSET", AjJdbcManager.SQL_SERVER_DATETIMEOFFSET, "datetimeoffset");
            when(rs.getObject(1, OffsetDateTime.class)).thenThrow(error);

            // 调用，并断言异常：原样抛出，不退回 getObject
            SQLException ex = assertThrows(SQLException.class,
                    () -> AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433"));
            assertSame(error, ex);
            // 断言
            verify(rs, never()).getObject("QA_OFFSET");
        }
    }

    @Test
    public void testReadRows_instantAndOtherDatabasesUnchanged() throws SQLException {
        // 准备参数：同一绝对时刻 2024-02-29 05:06:07 UTC
        Timestamp instant = Timestamp.from(Instant.parse("2024-02-29T05:06:07Z"));
        // MySQL 的 TIMESTAMP（绝对时刻，类型名同为 TIMESTAMP）、PostgreSQL 的 timestamptz、人大金仓的 timestamp（未核对的数据库）、
        // 不传连接串时
        String[][] cases = {
                {"jdbc:mysql://127.0.0.1:3306/qa", "TIMESTAMP"},
                {"jdbc:postgresql://127.0.0.1:5432/qa", "timestamptz"},
                {"jdbc:kingbase8://127.0.0.1:54321/qa", "timestamp"},
                {null, "datetime2"},
        };
        for (String[] item : cases) {
            ResultSet rs = mockTemporalColumn("T", Types.TIMESTAMP, item[1]);
            when(rs.getObject("T")).thenReturn(instant);

            // 调用
            List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, item[0]);
            // 断言：仍按 GMT+8 输出 Timestamp，不取 LocalDateTime
            assertEquals("2024-02-29 13:06:07", rows.get(0).get("T"), item[0] + " " + item[1]);
            verify(rs, never()).getObject(anyInt(), eq(LocalDateTime.class));
        }
    }

    @Test
    public void testReadRows_duplicateLabelFirstColumnNotLocalDateTime() throws SQLException {
        // 准备参数：两列同名 X，第一列是字符串，第二列是 SQL Server datetime2
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(2);
        when(metaData.getColumnLabel(1)).thenReturn("X");
        when(metaData.getColumnLabel(2)).thenReturn("X");
        when(metaData.getColumnType(1)).thenReturn(Types.NVARCHAR);
        when(metaData.getColumnType(2)).thenReturn(Types.TIMESTAMP);
        when(metaData.getColumnTypeName(2)).thenReturn("datetime2");
        when(rs.findColumn("X")).thenReturn(1);
        when(rs.next()).thenReturn(true, false);
        when(rs.getObject("X")).thenReturn("华东");

        // 调用
        List<JSONObject> rows = AjJdbcManager.readRows(rs, 0, "jdbc:sqlserver://127.0.0.1:1433");
        // 断言：同源按列名取第一列的值，第一列不是时间；不是 Types.TIMESTAMP 的列不查类型名
        assertEquals("华东", rows.get(0).get("X"));
        verify(rs, never()).getObject(anyInt(), eq(LocalDateTime.class));
        verify(metaData, never()).getColumnTypeName(1);
    }

}
