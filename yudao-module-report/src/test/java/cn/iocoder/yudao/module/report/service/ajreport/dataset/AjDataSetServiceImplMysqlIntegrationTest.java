package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.PermissionConstants;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SOURCE_EXECUTE_FAILED;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SOURCE_ROWS_EXCEED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * {@link AjDataSetServiceImpl} + 真实 {@link AjJdbcManager} 连接真实 MySQL 的集成测试：
 * sql.read-only 拒绝写入、连接 autoCommit/readOnly 复原、max-rows 的 MySQL 分支（SQL_SELECT_LIMIT 复原）、MySQL 分页、
 * 数据集定义导出导入往返后在 MySQL 上分页
 *
 * 需要显式提供一个可随意读写的 MySQL 库，否则跳过（不使用 H2 冒充）：
 * AJ_IT_MYSQL_URL（如 jdbc:mysql://127.0.0.1:13416/aj_it?useSSL=false&amp;allowPublicKeyRetrieval=true）、AJ_IT_MYSQL_USER、AJ_IT_MYSQL_PASSWORD。
 * 不并入 AjDataSetServiceImplTest：这里断言的是真实 AjJdbcManager 的 Druid 连接池（按数据源编号缓存、建池时读取 read-only、
 * 物理连接的 autoCommit/readOnly 与 SQL_SELECT_LIMIT 复原、建连次数），每个用例还要在外部库建表、建存储过程并在结束后移除连接池；
 * 那边 100 多个用例依赖 JDBC 执行的 Mock 转给内存 H2，并进来要按用例切换真实/Mock 执行器和外部库的准备、清理，且没有环境变量时整类跳过
 *
 * @author 芋道源码
 */
@EnabledIfEnvironmentVariable(named = "AJ_IT_MYSQL_URL", matches = "jdbc:mysql:.+")
@Import({AjDataSetServiceImpl.class, AjJdbcManager.class, AjScriptExecutor.class,
        AjDataSetServiceImplMysqlIntegrationTest.TestConfig.class})
public class AjDataSetServiceImplMysqlIntegrationTest extends BaseDbUnitTest {

    @TestConfiguration
    static class TestConfig {

        @Bean
        public AjReportProperties ajReportProperties() {
            return new AjReportProperties();
        }

    }

    private static final String URL = System.getenv("AJ_IT_MYSQL_URL");
    private static final String USER = System.getenv("AJ_IT_MYSQL_USER");
    private static final String PASSWORD = System.getenv("AJ_IT_MYSQL_PASSWORD");
    private static final String SOURCE_CODE = "mysql_it";
    /**
     * MySQL SQL_SELECT_LIMIT 的默认值（不限制）
     */
    private static final String SELECT_LIMIT_DEFAULT = "18446744073709551615";
    /**
     * 每个用例一个数据源编号：连接池按编号缓存，且创建时读取 read-only 配置
     */
    private static final AtomicLong SOURCE_ID = new AtomicLong(9000);

    @Resource
    private AjDataSetServiceImpl dataSetService;
    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjReportProperties properties;

    @MockitoBean
    private AjDataSourceService dataSourceService;
    @MockitoBean
    private AjHttpExecutor httpExecutor;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;

    private Long sourceId;

    @BeforeEach
    public void setUp() throws SQLException {
        AjReportProperties defaults = new AjReportProperties();
        properties.getSql().setReadOnly(defaults.getSql().isReadOnly());
        properties.getSql().setMaxRows(defaults.getSql().getMaxRows());
        properties.getSql().setQueryTimeoutSeconds(defaults.getSql().getQueryTimeoutSeconds());
        try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP PROCEDURE IF EXISTS aj_it_write");
            statement.execute("DROP TABLE IF EXISTS aj_it_order");
            statement.execute("CREATE TABLE aj_it_order (id int primary key auto_increment, status varchar(10), name varchar(50))");
            for (int i = 1; i <= 12; i++) {
                statement.execute("INSERT INTO aj_it_order (id, status, name) VALUES (" + i + ", '" + (i % 3 == 0 ? "B" : "A") + "', 'n" + i + "')");
            }
            // 存储过程里写入再查询：经 executeQuery 执行（驱动对 INSERT 直接 executeQuery 会在客户端拒绝）
            statement.execute("CREATE PROCEDURE aj_it_write() BEGIN INSERT INTO aj_it_order (status, name) VALUES ('W', 'written');"
                    + " SELECT COUNT(*) AS cnt FROM aj_it_order; END");
        }
        sourceId = SOURCE_ID.incrementAndGet();
        AjDataSourceDO source = new AjDataSourceDO().setCode(SOURCE_CODE).setName("MySQL 集成测试").setType("mysql");
        source.setId(sourceId);
        when(dataSourceService.getRequiredDataSourceByCode(SOURCE_CODE)).thenReturn(source);
        when(dataSourceService.resolveJdbcConfig(source)).thenReturn(
                new AjJdbcConnectionConfig("mysql", "com.mysql.cj.jdbc.Driver", URL, USER, PASSWORD));
    }

    @AfterEach
    public void tearDown() throws SQLException {
        jdbcManager.removePool(sourceId);
        try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP PROCEDURE IF EXISTS aj_it_write");
            statement.execute("DROP TABLE IF EXISTS aj_it_order");
        }
    }

    // ========== 只读 ==========

    @Test
    public void testWrite_defaultConfigCommitsLikeAj() throws SQLException {
        // 同源：默认不设只读，写入会提交
        // mock 数据：创建执行存储过程的数据集（写入后查询）
        createDataSet("w_default", "CALL aj_it_write()");

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("w_default", new HashMap<>());

        // 断言：写入已提交（13 行），连接归还后 autoCommit 复原、不是只读
        assertEquals(13, result.getList().get(0).getIntValue("cnt"));
        assertEquals(13, countRows());
        assertPooledConnectionState(false);
    }

    @Test
    public void testReadOnly_writeRejectedAndConnectionRestored() throws SQLException {
        // 准备参数：开启 sql.read-only
        properties.getSql().setReadOnly(true);
        // mock 数据：存储过程写入、直接 INSERT、只读查询三个数据集
        createDataSet("w_ro", "CALL aj_it_write()");
        createDataSet("w_ro_insert", "INSERT INTO aj_it_order (status, name) VALUES ('W', 'direct')");
        createDataSet("r_ro", "select count(*) as cnt from aj_it_order");

        // 调用，并断言异常
        // 只读事务内写入：MySQL 1792 Cannot execute statement in a READ ONLY transaction
        ServiceException ex = assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("w_ro", new HashMap<>()), AJ_DATA_SOURCE_EXECUTE_FAILED);
        assertTrue(ex.getMessage().toUpperCase(Locale.ROOT).contains("READ ONLY"), ex.getMessage());
        assertEquals(12, countRows(), "写入被拒绝，没有数据变化");
        // 直接的写语句同样不会生效
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("w_ro_insert", new HashMap<>()), AJ_DATA_SOURCE_EXECUTE_FAILED);
        assertEquals(12, countRows());
        // 失败后连接归还：autoCommit 复原为 true，只读保持连接池默认值；同一连接池继续可查询
        assertPooledConnectionState(true);
        assertEquals(12, dataSetService.getDataSetDataPage("r_ro", new HashMap<>()).getList().get(0).getIntValue("cnt"));
        assertPooledConnectionState(true);
        // 连接池初始化时建立 50 个连接（同 AJ-Report 的 initial-size），之后没有新建；Druid 后进先出，顺序查询复用同一个物理连接
        assertEquals(50, pool().getCreateCount(), "全程没有新建物理连接");
    }

    // ========== 最大行数 ==========

    @Test
    public void testMaxRows_mysqlSelectLimitRestored() throws SQLException {
        // 准备参数：sql.max-rows 设为 3
        properties.getSql().setMaxRows(3);
        // mock 数据：查全表（12 行）和只查 3 行的两个数据集
        createDataSet("all_rows", "select id from aj_it_order order by id");
        createDataSet("three_rows", "select id from aj_it_order where id <= 3 order by id");

        // 调用，并断言：超过上限抛异常，刚好 3 行正常返回
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("all_rows", new HashMap<>()), AJ_DATA_SOURCE_ROWS_EXCEED);
        assertEquals(3, dataSetService.getDataSetDataPage("three_rows", new HashMap<>()).getList().size());
        // 驱动的 setMaxRows 通过 SQL_SELECT_LIMIT 实现：归还前已复原
        assertEquals(SELECT_LIMIT_DEFAULT, pooledSelectLimit());

        // 调用，并断言
        // 关闭限制后，同一个物理连接查询返回全部数据（未复原时只会返回 4 行）
        properties.getSql().setMaxRows(0);
        assertEquals(12, dataSetService.getDataSetDataPage("all_rows", new HashMap<>()).getList().size());
        // 连接池初始化时建立 50 个连接（同 AJ-Report 的 initial-size），之后没有新建；Druid 后进先出，顺序查询复用同一个物理连接
        assertEquals(50, pool().getCreateCount(), "全程没有新建物理连接");
    }

    // ========== 分页 ==========

    @Test
    public void testPaging_mysql() {
        // mock 数据：创建带 status 占位符的数据集
        createDataSet("paged", "select id, status from aj_it_order where status = '${status}' order by id");
        // 准备参数：status=A，第 2 页，每页 3 条
        Map<String, Object> context = new HashMap<>();
        context.put("status", "A");
        context.put("pageNo", 2);
        context.put("pageSize", 3);

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("paged", context);

        // 断言：满足条件共 8 行，当页 3 行
        assertEquals(8L, result.getTotal());
        List<JSONObject> rows = result.getList();
        assertEquals(3, rows.size());
        assertEquals(5, rows.get(0).getIntValue("id")); // A：1、2、4、5、7、8、10、11
        assertEquals(8, rows.get(2).getIntValue("id"));
    }

    @Test
    public void testDefinitionRoundTrip_pagingOnMysql() {
        // 新键名的定义导出、删除、再导入后，按 pageNo、pageSize 在真实 MySQL 上分页取数
        // mock 数据：创建带 status、pageNo、pageSize 三个参数的关闭状态数据集
        AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
        reqVO.setCode("rt_paged").setName("往返").setType("sql").setSourceCode(SOURCE_CODE)
                .setQuery("select id from aj_it_order where status = '${status}' order by id")
                .setStatus(CommonStatusEnum.DISABLE.getStatus())
                .setParams(Arrays.asList(
                        new AjDataSetSaveReqVO.Param().setName("status").setSampleValue("A").setRequired(false),
                        new AjDataSetSaveReqVO.Param().setName("pageNo").setSampleValue("2"),
                        new AjDataSetSaveReqVO.Param().setName("pageSize").setSampleValue("3")));
        Long id = dataSetService.createDataSet(reqVO);
        // 调用：导出数据集定义
        List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Collections.singletonList("rt_paged"));
        AjDataSetDefinitionBO definition = definitions.get(0);
        // 断言：导出的定义保留参数名、顺序、必填和排序
        assertEquals("rt_paged", definition.getCode());
        assertEquals(Arrays.asList("status", "pageNo", "pageSize"), definition.getDataSetParams().stream()
                .map(AjDataSetDefinitionBO.Param::getName).collect(Collectors.toList()));
        assertFalse(definition.getDataSetParams().get(0).getRequired());
        assertEquals(3, definition.getDataSetParams().get(2).getSort());
        // 调用：删除原数据集，再导入导出的定义
        dataSetService.deleteDataSet(id);

        dataSetService.importDataSetDefinitionList(definitions);

        // 断言：再次导出的定义与原定义一致
        assertEquals(definitions, dataSetService.exportDataSetDefinitionList(Collections.singletonList("rt_paged")));
        // 准备参数：status=A，第 2 页，每页 3 条
        Map<String, Object> context = new HashMap<>();
        context.put("status", "A");
        context.put("pageNo", 2);
        context.put("pageSize", 3);
        // 调用，并断言：total 为 8，当页 id 为 5、7、8
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("rt_paged", context);
        assertEquals(8L, result.getTotal());
        assertEquals(Arrays.asList(5, 7, 8), result.getList().stream().map(row -> row.getIntValue("id"))
                .collect(Collectors.toList()));
    }

    // ========== 参数绑定（UP-01） ==========

    @Test
    public void testBoundParams_mysql() throws SQLException {
        // mock 数据：同原版示例 aj_report_city 的城市表，含日期时间、带单引号的名称
        try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS aj_it_city");
            statement.execute("CREATE TABLE aj_it_city (id int primary key, city_name varchar(20), nums int, create_time datetime)");
            statement.execute("INSERT INTO aj_it_city VALUES (1, '北京', 10, '2023-05-12 08:00:00'), (2, '上海', 20, '2023-05-12 23:59:59'),"
                    + " (3, '北京', 30, '2023-05-13 00:00:00'), (4, 'O''Brien', 40, '2023-05-11 10:00:00')");
        }
        try {
            // mock 数据：原版示例的日期区间、单城市；LIKE、in 列表、数字 limit
            createDataSet("city_total", "SELECT city_name,sum(nums) sum_nums FROM aj_it_city where create_time>='${startTime}'"
                    + " and create_time < '${endTime}' group by city_name");
            createDataSet("city_single", "SELECT DATE_FORMAT(create_time,'%Y-%m-%d') create_time,sum(nums) sum_nums FROM aj_it_city"
                    + " where city_name ='${city_name}' group by create_time ;");
            createDataSet("city_mix", "select id from aj_it_city where city_name like '%${k}%' or id in (${ids}) order by id limit ${n}");

            // 调用，并断言：日期字符串绑定后，与原版文本替换的比较结果一致（12 日 0 点到 13 日 0 点之前）
            Map<String, Integer> sums = dataSetService.getDataSetDataPage("city_total", ctx("startTime", "2023-05-12", "endTime", "2023-05-13"))
                    .getList().stream().collect(Collectors.toMap(row -> row.getString("city_name"), row -> row.getIntValue("sum_nums")));
            assertEquals(2, sums.size());
            assertEquals(10, sums.get("北京"));
            assertEquals(20, sums.get("上海"));
            // 不含参数的字符串（日期格式）原样保留；参数值含单引号、注入写法时只是一个值
            List<JSONObject> rows = dataSetService.getDataSetDataPage("city_single", ctx("city_name", "北京")).getList();
            assertEquals(Arrays.asList("2023-05-12", "2023-05-13"), rows.stream().map(row -> row.getString("create_time")).sorted()
                    .collect(Collectors.toList()));
            assertEquals(1, dataSetService.getDataSetDataPage("city_single", ctx("city_name", "O'Brien")).getList().size());
            assertTrue(dataSetService.getDataSetDataPage("city_single", ctx("city_name", "北京' or '1'='1")).getList().isEmpty());
            // LIKE、in 列表的逗号字符串、limit 的数字串
            assertEquals(Arrays.asList(1, 2), dataSetService.getDataSetDataPage("city_mix", ctx("k", "Bri", "ids", "1,2", "n", "2"))
                    .getList().stream().map(row -> row.getIntValue("id")).collect(Collectors.toList()));
            assertEquals(Arrays.asList(1, 2, 4), dataSetService.getDataSetDataPage("city_mix", ctx("k", "Bri", "ids", "1,2", "n", "9"))
                    .getList().stream().map(row -> row.getIntValue("id")).collect(Collectors.toList()));
        } finally {
            try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS aj_it_city");
            }
        }
    }

    @Test
    public void testSqlFragment_mysql() {
        // mock 方法：授予脚本权限（保存带校验脚本的数据集需要）
        when(securityFrameworkService.hasPermission(PermissionConstants.AJ_DATA_SET_SCRIPT)).thenReturn(true);
        // mock 数据：同原版文档「不传参则查询全部」，参数类型声明为 sql，真实 JS 脚本按参数返回 where 条件或空串，条件里的参数再绑定；
        // 另一个数据集写法相同、类型不声明，脚本原样返回访问者的值
        String conditionScript = "function verification(data){ return data.sampleItem ? \"where status = '${status}'\" : ''; }";
        createDataSet("frag_doc", "select id from aj_it_order ${status} order by id",
                new AjDataSetSaveReqVO.Param().setName("status").setType("sql").setSampleValue("").setValidationScript(conditionScript));
        createDataSet("frag_plain", "select id from aj_it_order where status = ${status} order by id",
                new AjDataSetSaveReqVO.Param().setName("status").setSampleValue("")
                        .setValidationScript("function verification(data){ return data.sampleItem; }"));

        // 调用，并断言：有值时按条件查询，值含引号也只是绑定值；没有值时查询全部
        assertEquals(4, dataSetService.getDataSetDataPage("frag_doc", ctx("status", "B")).getList().size());
        assertTrue(dataSetService.getDataSetDataPage("frag_doc", ctx("status", "B' or '1'='1")).getList().isEmpty());
        assertEquals(12, dataSetService.getDataSetDataPage("frag_doc", ctx("status", "")).getList().size());
        // 调用，并断言：未声明 sql 类型时，脚本返回的值只是绑定值
        assertEquals(4, dataSetService.getDataSetDataPage("frag_plain", ctx("status", "B")).getList().size());
        assertTrue(dataSetService.getDataSetDataPage("frag_plain", ctx("status", "'B' or 1=1")).getList().isEmpty());
    }

    // ========== 工具方法 ==========

    private static Map<String, Object> ctx(Object... keyValues) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private void createDataSet(String code, String sql, AjDataSetSaveReqVO.Param... params) {
        AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
        reqVO.setCode(code).setName(code).setType("sql").setSourceCode(SOURCE_CODE).setQuery(sql)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setParams(Arrays.asList(params));
        dataSetService.createDataSet(reqVO);
    }

    private static Connection rootConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    private static int countRows() throws SQLException {
        try (Connection connection = rootConnection(); Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("select count(*) from aj_it_order")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @SuppressWarnings("unchecked")
    private DruidDataSource pool() {
        Map<Long, Object> pools = (Map<Long, Object>) ReflectionTestUtils.getField(jdbcManager, "pools");
        assertNotNull(pools);
        Object holder = pools.get(sourceId);
        assertNotNull(holder, "连接池已创建");
        return (DruidDataSource) ReflectionTestUtils.getField(holder, "dataSource");
    }

    private void assertPooledConnectionState(boolean expectedReadOnly) throws SQLException {
        try (Connection connection = pool().getConnection()) {
            assertTrue(connection.getAutoCommit(), "autoCommit 已复原");
            assertEquals(expectedReadOnly, connection.isReadOnly());
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("select @@session.transaction_read_only, @@autocommit")) {
                rs.next();
                assertEquals(expectedReadOnly ? 1 : 0, rs.getInt(1), "会话只读状态");
                assertEquals(1, rs.getInt(2), "会话 autocommit");
            }
        }
    }

    private String pooledSelectLimit() throws SQLException {
        try (Connection connection = pool().getConnection(); Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("select @@SQL_SELECT_LIMIT")) {
            rs.next();
            return rs.getString(1);
        }
    }

}
