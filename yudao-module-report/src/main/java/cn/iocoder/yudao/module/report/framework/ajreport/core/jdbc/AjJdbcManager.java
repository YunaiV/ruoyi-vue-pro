package cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc;

import cn.hutool.core.thread.ExecutorBuilder;
import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.alibaba.druid.filter.Filter;
import com.alibaba.druid.filter.stat.StatFilter;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.druid.pool.GetConnectionTimeoutException;
import com.alibaba.druid.wall.WallFilter;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.PreDestroy;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.mapping.BoundSql;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ-Report 关系型数据源的连接与查询，移植自 AJ-Report 的 JdbcServiceImpl、DataSourceServiceImpl#executeRelationalDb
 *
 * 1. 每个数据源一个 Druid 连接池，键为数据源编号；连接配置变化（按指纹判断）、数据源修改或删除后销毁旧池。
 *    池的容量、等待、空闲检测和 stat、wall 过滤器同 AJ-Report 的 spring.druid 默认配置（DruidProperties#dataSource）
 * 2. 查询同源：默认不设只读、超时、最大行数；yudao.report.ajreport.sql 配置了 read-only（只读、关闭自动提交，结束后回滚）、
 *    query-timeout-seconds、max-rows 时才生效。参数按 {@link AjSqlTemplate} 解析出的绑定值交给 PreparedStatement（源是文本替换后执行）
 * 3. 测试连接使用非池化连接，带连接超时
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjJdbcManager {

    /**
     * 建立连接的超时时间，单位：毫秒
     */
    static final int CONNECT_TIMEOUT_MS = 10_000;
    /**
     * 连接池初始连接数，同 AJ-Report 的 spring.druid.initial-size：首次取连接时建立
     */
    static final int POOL_INITIAL_SIZE = 50;
    /**
     * 连接池最小空闲连接数，同 AJ-Report 的 spring.druid.min-idle
     */
    static final int POOL_MIN_IDLE = 50;
    /**
     * 连接池最大连接数，同 AJ-Report 的 spring.druid.max-active
     */
    static final int POOL_MAX_ACTIVE = 100;
    /**
     * 从连接池获取连接的最长等待时间，单位：毫秒；同 AJ-Report 的 spring.druid.max-wait
     *
     * 只管连接都被占用时的排队等待；建立物理连接（驱动握手）的超时是 {@link #CONNECT_TIMEOUT_MS}
     */
    static final int POOL_MAX_WAIT_MS = 5_000;
    /**
     * 空闲检测语句，同 AJ-Report 的 spring.druid.validation-query；Oracle 驱动补 FROM DUAL
     */
    static final String POOL_VALIDATION_QUERY = "select 1";
    /**
     * stat 过滤器的慢 SQL 阈值，单位：毫秒；同 AJ-Report 的 druid.stat.slowSqlMillis（Druid 默认 3000）
     */
    static final long STAT_SLOW_SQL_MILLIS = 500;
    /**
     * 错误信息的最大长度
     */
    private static final int MAX_ERROR_LENGTH = 300;
    /**
     * 时间戳转字符串的格式，同 AJ-Report 的 spring.jackson.date-format
     */
    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    /**
     * 时间戳转字符串的时区，同 AJ-Report 的 spring.jackson.time-zone；不随 JVM 默认时区变化
     */
    private static final String DATE_TIME_ZONE = "GMT+8";
    /**
     * Druid WallFilter 拒绝 SQL 时异常消息的前缀；它抛的是普通 SQLException，只能按消息识别
     */
    private static final String WALL_VIOLATION_PREFIX = "sql injection violation";
    /**
     * WallFilter 拒绝时返回给调用方的错误信息：原始消息带完整 SQL 和替换进去的参数，只记日志、不返回
     */
    public static final String WALL_VIOLATION_MESSAGE = "SQL 未通过安全检查（如多条语句、恒真条件、语法无法解析等），请检查数据集 SQL 或参数";
    /**
     * MySQL 驱动的 setMaxRows 通过会话变量 SQL_SELECT_LIMIT 实现，查询后复原，避免影响连接池中该连接的后续查询
     */
    private static final String MYSQL_RESET_SELECT_LIMIT_SQL = "SET SQL_SELECT_LIMIT = DEFAULT";
    /**
     * Oracle 官方驱动的列类型 TIMESTAMP WITH TIME ZONE（oracle.jdbc.OracleTypes#TIMESTAMPTZ）
     */
    static final int ORACLE_TIMESTAMPTZ = -101;
    /**
     * Oracle 官方驱动的列类型 TIMESTAMP WITH LOCAL TIME ZONE（oracle.jdbc.OracleTypes#TIMESTAMPLTZ）
     */
    static final int ORACLE_TIMESTAMPLTZ = -102;

    private final AjReportProperties properties;

    /**
     * 连接池：key 为数据源编号
     */
    private final Map<Long, PoolHolder> pools = new ConcurrentHashMap<>();
    /**
     * 测试连接的执行线程：驱动不支持连接超时属性时，由 Future 超时兜底
     */
    private final ThreadPoolExecutor connectExecutor = ExecutorBuilder.create()
            .setCorePoolSize(4).setMaxPoolSize(4) // 核心线程数必须是 4：队列未满时不会增加线程
            .setKeepAliveTime(60, TimeUnit.SECONDS).setAllowCoreThreadTimeOut(true) // 空闲时回收线程
            .setWorkQueue(new LinkedBlockingQueue<>(16)).setHandler(new ThreadPoolExecutor.AbortPolicy())
            .setThreadFactory(ThreadFactoryBuilder.create().setNamePrefix("aj-report-jdbc-connect-").setDaemon(true).build())
            .build();

    public AjJdbcManager(AjReportProperties properties) {
        this.properties = properties;
    }

    // ========== 测试连接 ==========

    /**
     * 测试连接：建立一个非池化连接后立即关闭
     *
     * 在独立线程里连接，最多等 {@link #CONNECT_TIMEOUT_MS} 再加 2 秒；驱动不认连接超时属性时，由这里的超时兜底
     *
     * @param config 连接配置
     */
    public void testConnection(AjJdbcConnectionConfig config) {
        // 1. 准备连接串、驱动、连接属性：驱动未安装时这里直接报错
        String url = buildJdbcUrl(config);
        Driver driver = loadDriver(config.getDriverName());
        Properties info = buildConnectProperties(config);

        // 2. 提交到测试连接线程：建立连接、校验可用后关闭
        Callable<Void> task = () -> {
            try (Connection connection = driver.connect(url, info)) {
                if (connection == null) {
                    throw new SQLException("驱动不接受该连接串");
                }
                connection.isValid(CONNECT_TIMEOUT_MS / 1000);
            }
            return null;
        };
        Future<Void> future;
        try {
            future = connectExecutor.submit(task);
        } catch (RuntimeException ex) { // 线程池已满
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "当前测试连接的请求过多，请稍后重试");
        }

        // 3. 等待结果：超时、中断时取消任务；连接失败时只返回最内层异常的消息
        try {
            future.get(CONNECT_TIMEOUT_MS + 2000L, TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "连接超时");
        } catch (InterruptedException ex) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "连接被中断");
        } catch (ExecutionException ex) {
            log.warn("[testConnection][数据源类型({}) 测试连接失败：{}]", config.getSourceType(), brief(ex.getCause()));
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, brief(ex.getCause()));
        }
    }

    /**
     * 按类名加载 JDBC 驱动并创建实例，不经过 DriverManager 的全局注册
     *
     * @param driverName 驱动类名
     * @return 驱动；未安装或无法实例化时抛出 AJ_DATA_SOURCE_CONNECTION_FAILED
     */
    private static Driver loadDriver(String driverName) {
        try {
            Class<?> clazz = Class.forName(driverName, true, Thread.currentThread().getContextClassLoader());
            return (Driver) clazz.getDeclaredConstructor().newInstance();
        } catch (ClassNotFoundException ex) {
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "未安装驱动 " + driverName + "，请联系管理员把驱动加入类路径");
        } catch (ReflectiveOperationException | ClassCastException ex) {
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "驱动 " + driverName + " 无法加载");
        }
    }

    /**
     * 构建测试连接用的连接属性：账号、密码，以及各驱动的连接超时
     *
     * @param config 连接配置
     * @return 连接属性
     */
    private static Properties buildConnectProperties(AjJdbcConnectionConfig config) {
        // 1. 账号、密码：用户名为空时不设，密码允许空串
        Properties info = new Properties();
        if (StrUtil.isNotEmpty(config.getUsername())) {
            info.setProperty("user", config.getUsername());
        }
        if (config.getPassword() != null) {
            info.setProperty("password", config.getPassword());
        }
        // 2. 各驱动的连接超时属性名不同，一并设置；不认识的属性会被驱动忽略
        info.setProperty("connectTimeout", String.valueOf(CONNECT_TIMEOUT_MS)); // MySQL、MariaDB、达梦：毫秒
        info.setProperty("loginTimeout", String.valueOf(CONNECT_TIMEOUT_MS / 1000)); // PostgreSQL、SQL Server、openGauss、金仓：秒
        info.setProperty("oracle.net.CONNECT_TIMEOUT", String.valueOf(CONNECT_TIMEOUT_MS)); // Oracle：毫秒
        return info;
    }

    // ========== 连接池 ==========

    /**
     * 销毁数据源的连接池；数据源修改、删除后调用
     */
    public void removePool(Long dataSourceId) {
        if (dataSourceId == null) {
            return;
        }
        PoolHolder holder = pools.remove(dataSourceId);
        if (holder != null) {
            closeQuietly(holder.getDataSource());
        }
    }

    /**
     * @return 当前是否存在该数据源的连接池；用于测试
     */
    boolean hasPool(Long dataSourceId) {
        return pools.containsKey(dataSourceId);
    }

    /**
     * 获得数据源的连接池：连接配置没变时复用；变了（或旧池已关闭）时关闭旧池、新建一个
     *
     * @param dataSourceId 数据源编号，连接池的键
     * @param config       连接配置
     * @param url          JDBC URL
     * @return 连接池
     */
    private DruidDataSource getPool(Long dataSourceId, AjJdbcConnectionConfig config, String url) {
        // 1. 连接配置的指纹：类型、驱动、URL、账号、密码任一变化都换池；只存摘要，不在内存里多留一份明文密码
        String fingerprint = DigestUtil.sha256Hex(StrUtil.join("\n", config.getSourceType(), config.getDriverName(),
                url, config.getUsername(), config.getPassword()));
        // 2. 原子地复用或替换：同一数据源并发查询时只会创建一个池
        PoolHolder holder = pools.compute(dataSourceId, (id, old) -> {
            if (old != null && old.getFingerprint().equals(fingerprint) && !old.getDataSource().isClosed()) {
                return old;
            }
            if (old != null) { // 连接配置已变化（例如其他节点修改了数据源）
                closeQuietly(old.getDataSource());
            }
            return new PoolHolder(fingerprint, createPool(dataSourceId, config, url));
        });
        return holder.getDataSource();
    }

    /**
     * 创建 Druid 连接池，同 AJ-Report 的 DruidProperties#dataSource：首次取连接时建立 {@link #POOL_INITIAL_SIZE} 个连接，
     * 最多 {@link #POOL_MAX_ACTIVE} 个；挂载 stat、wall 过滤器；连接失败直接报给本次请求
     *
     * @param dataSourceId 数据源编号，用于池名
     * @param config       连接配置
     * @param url          JDBC URL
     * @return 连接池
     */
    private DruidDataSource createPool(Long dataSourceId, AjJdbcConnectionConfig config, String url) {
        // 1. 提前给出「未安装驱动」的明确错误
        loadDriver(config.getDriverName());
        // 2. 连接与池大小，同 AJ-Report：初始、最小空闲 50 个，最多 100 个，取连接最多等 5 秒；建立物理连接的超时另设
        DruidDataSource dataSource = new DruidDataSource();
        dataSource.setName("aj-report-" + dataSourceId);
        dataSource.setDriverClassName(config.getDriverName());
        dataSource.setUrl(url);
        dataSource.setUsername(config.getUsername());
        dataSource.setPassword(config.getPassword());
        dataSource.setInitialSize(POOL_INITIAL_SIZE);
        dataSource.setMinIdle(POOL_MIN_IDLE);
        dataSource.setMaxActive(POOL_MAX_ACTIVE);
        dataSource.setMaxWait(POOL_MAX_WAIT_MS);
        dataSource.setConnectTimeout(CONNECT_TIMEOUT_MS);
        // 3. 同 AJ-Report：默认不设读超时、不设只读；配置了查询超时、只读时才设置
        if (properties.getSql().getQueryTimeoutSeconds() > 0) {
            dataSource.setSocketTimeout((properties.getSql().getQueryTimeoutSeconds() + 30) * 1000);
        }
        if (properties.getSql().isReadOnly()) {
            dataSource.setDefaultReadOnly(true);
        }
        // 4. 空闲检测：只在空闲时检测，借出、归还时不检测；检测语句同 AJ-Report（Druid 没有内置检测的达梦、金仓等也能检测）
        dataSource.setValidationQuery(buildValidationQuery(config.getDriverName()));
        dataSource.setTestWhileIdle(true);
        dataSource.setTestOnBorrow(false);
        dataSource.setTestOnReturn(false);
        dataSource.setTimeBetweenEvictionRunsMillis(60_000);
        dataSource.setMinEvictableIdleTimeMillis(300_000);
        // 5. 连接失败不在后台无限重试：直接把错误抛给本次请求
        dataSource.setBreakAfterAcquireFailure(true);
        dataSource.setConnectionErrorRetryAttempts(0);
        dataSource.setFailFast(true);
        // 6. 过滤器：stat、wall，同 AJ-Report 的 spring.druid.filters
        dataSource.setProxyFilters(buildFilters(dataSource));
        return dataSource;
    }

    /**
     * 空闲检测语句，同 AJ-Report 的 DruidProperties#dataSource：驱动类名含 oracle 时补 FROM DUAL
     */
    static String buildValidationQuery(String driverName) {
        return driverName.contains("oracle") ? POOL_VALIDATION_QUERY + " FROM DUAL" : POOL_VALIDATION_QUERY;
    }

    /**
     * 创建连接池的过滤器，同 AJ-Report 的 spring.druid.filters=stat,wall
     *
     * 1. stat：SQL 统计，合并参数化后的 SQL、慢 SQL 阈值 500 毫秒，同源 connection-properties 的
     *    druid.stat.mergeSql=true、druid.stat.slowSqlMillis=500；这里直接设到过滤器上，不把 druid.* 属性传给驱动
     * 2. wall：SQL 防火墙，默认配置，方言按 Druid 从 JDBC URL 推断；Druid 不支持的方言（如达梦、人大金仓、Impala）不挂载。
     *    源会在取连接时报 dbType not support，这些类型无法取数
     *
     * @param dataSource 连接池，尚未初始化
     * @return 过滤器
     */
    static List<Filter> buildFilters(DruidDataSource dataSource) {
        List<Filter> filters = new ArrayList<>(2);
        // 1. stat
        StatFilter statFilter = new StatFilter();
        statFilter.setMergeSql(true);
        statFilter.setSlowSqlMillis(STAT_SLOW_SQL_MILLIS);
        filters.add(statFilter);
        // 2. wall：先按连接池的 URL 初始化一次，方言不支持时跳过（连接池初始化时会再次初始化）
        WallFilter wallFilter = new WallFilter();
        try {
            wallFilter.init(dataSource);
            filters.add(wallFilter);
        } catch (IllegalStateException ex) {
            log.warn("[buildFilters][连接池({}) 的方言不支持 wall 过滤器，不挂载：{}]", dataSource.getName(), ex.getMessage());
        }
        return filters;
    }

    @PreDestroy
    public void destroy() {
        pools.values().forEach(holder -> closeQuietly(holder.getDataSource()));
        pools.clear();
        connectExecutor.shutdownNow();
    }

    private static void closeQuietly(DruidDataSource dataSource) {
        try {
            dataSource.close();
        } catch (RuntimeException ex) {
            log.warn("[closeQuietly][连接池({}) 关闭失败]", dataSource.getName(), ex);
        }
    }

    // ========== 查询 ==========

    /**
     * 执行一条查询语句，同 AJ-Report 的 executeRelationalDb：prepareStatement(sql).executeQuery()；参数改为绑定值
     *
     * 默认不设只读、超时、最大行数（同源）；配置了 yudao.report.ajreport.sql 的 read-only、query-timeout-seconds、max-rows 时才生效
     *
     * @param dataSourceId 数据源编号，连接池的键
     * @param config       连接配置
     * @param boundSql     语句及绑定值，见 {@link AjSqlTemplate#parse}
     * @return 结果，列名取 getColumnLabel
     */
    public List<JSONObject> query(Long dataSourceId, AjJdbcConnectionConfig config, BoundSql boundSql) {
        // 1.1 读取查询限制：行数、超时、只读，未配置时为 0 或 false（同源）
        String url = buildJdbcUrl(config);
        int maxRows = properties.getSql().getMaxRows();
        int timeoutSeconds = properties.getSql().getQueryTimeoutSeconds();
        boolean readOnly = properties.getSql().isReadOnly();
        boolean mysqlFamily = StrUtil.startWithAnyIgnoreCase(url, "jdbc:mysql:", "jdbc:mariadb:");
        // 1.2 从连接池取连接：连接都被占用、等待超时时保留这个池；建不了连接时销毁这个池，下次重新创建
        DruidDataSource pool = getPool(dataSourceId, config, url);
        Connection connection;
        try {
            connection = pool.getConnection();
        } catch (SQLException ex) {
            if (ex instanceof GetConnectionTimeoutException && ex.getCause() == null) {
                // 池本身可用，销毁会断开其他请求正在用的连接；Druid 的错误信息附带运行中的 SQL，不返回给调用方
                log.warn("[query][数据源({}) 等待连接超时：活跃连接 {}，上限 {}]", dataSourceId, pool.getActiveCount(), pool.getMaxActive());
                throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "连接池繁忙，等待 " + POOL_MAX_WAIT_MS + " 毫秒仍没有空闲连接");
            }
            removePool(dataSourceId); // 连不上的池不保留，下次重新创建
            log.warn("[query][数据源({}) 获取连接失败：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, brief(ex));
        }
        // 2. 执行查询：按配置设只读、超时、行数上限；行数多取一行，用来判断是否超限
        try {
            if (readOnly) {
                setReadOnlyQuietly(connection);
                connection.setAutoCommit(false);
            }
            try (PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
                AjSqlTemplate.bind(statement, boundSql);
                if (timeoutSeconds > 0) {
                    statement.setQueryTimeout(timeoutSeconds);
                }
                if (maxRows > 0) {
                    statement.setMaxRows(maxRows + 1);
                }
                try (ResultSet rs = statement.executeQuery()) {
                    return readRows(rs, maxRows);
                } finally {
                    if (mysqlFamily && maxRows > 0) { // MySQL 驱动的 setMaxRows 会改会话的 SQL_SELECT_LIMIT，连接归还前复原
                        resetMysqlSelectLimit(connection);
                    }
                }
            }
        } catch (SQLTimeoutException ex) {
            // 3. 失败处理：配置的超时给出专门的错误码，其余按执行失败返回最内层异常的消息
            if (timeoutSeconds > 0) {
                throw exception(AJ_DATA_SOURCE_QUERY_TIMEOUT, timeoutSeconds);
            }
            log.warn("[query][数据源({}) 执行超时：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, brief(ex));
        } catch (SQLException ex) {
            if (StrUtil.startWith(ex.getMessage(), WALL_VIOLATION_PREFIX)) {
                // WallFilter 拒绝：消息里有完整 SQL 和参数（分享页匿名可见），详情只记日志，返回固定文案；语法无法解析时原因在 cause 里
                log.warn("[query][数据源({}) SQL 被 WallFilter 拒绝：{}，原因：{}]", dataSourceId, ex.getMessage(), brief(ex));
                throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, WALL_VIOLATION_MESSAGE);
            }
            log.warn("[query][数据源({}) 执行失败：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, brief(ex));
        } finally {
            // 4. 回滚（只读模式下关闭了自动提交）并把连接还给连接池
            rollbackAndClose(connection);
        }
    }

    /**
     * 读取结果，每行按列的顺序转成 JSONObject
     *
     * @param rs      结果集
     * @param maxRows 最多行数，超过时报错；0 表示不限制
     * @return 数据行，列名取 getColumnLabel（SQL 里的别名优先）；值按列名 rs.getObject(label) 取（同 AJ-Report），
     *         列名重复（含只差大小写，取决于驱动）时都取第一列的值；列名为空时按序号取
     */
    static List<JSONObject> readRows(ResultSet rs, int maxRows) throws SQLException {
        // 1. 列名、列类型
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        int[] columnTypes = new int[columnCount];
        boolean timeZone = false;
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
            columnTypes[i - 1] = metaData.getColumnType(i);
            timeZone |= isOracleTimeZone(columnTypes[i - 1]);
        }
        // 有 Oracle 带时区的列时，按列名定位实际取值的列（列名重复时是第一列），按那一列的类型取值；只在读行之前定位一次
        int[] valueIndexes = timeZone ? new int[columnCount] : null;
        if (timeZone) {
            for (int i = 1; i <= columnCount; i++) {
                String label = columns.get(i - 1);
                valueIndexes[i - 1] = StrUtil.isEmpty(label) ? i : rs.findColumn(label);
            }
        }
        // 2. 逐行读取：读到第 maxRows + 1 行时报超限，不截断
        List<JSONObject> list = new ArrayList<>();
        while (rs.next()) {
            if (maxRows > 0 && list.size() >= maxRows) {
                throw exception(AJ_DATA_SOURCE_ROWS_EXCEED, maxRows);
            }
            JSONObject row = new JSONObject(true);
            for (int i = 1; i <= columnCount; i++) {
                String label = columns.get(i - 1);
                row.put(label, dealResult(readValue(rs, i, label, columnTypes, valueIndexes)));
            }
            list.add(row);
        }
        return list;
    }

    /**
     * 读取一列的值：按列名 getObject（同 AJ-Report），列名为空时按序号取
     *
     * Oracle 官方驱动的 TIMESTAMP WITH (LOCAL) TIME ZONE 列，getObject 返回的 oracle.sql.TIMESTAMPTZ、TIMESTAMPLTZ
     * 要带连接才能转换（源原样输出驱动对象），改用 getTimestamp 取同一时刻，再同其他时间格式化。
     * 是否带时区看按列名实际取值的那一列（列名重复时是第一列），不是当前序号的列
     *
     * @param columnTypes  各列的类型
     * @param valueIndexes 按列名实际取值的列序号；没有带时区的列时为 null，不需要定位
     */
    private static Object readValue(ResultSet rs, int index, String label, int[] columnTypes, int[] valueIndexes)
            throws SQLException {
        if (valueIndexes != null) {
            int valueIndex = valueIndexes[index - 1];
            if (isOracleTimeZone(columnTypes[valueIndex - 1])) {
                return rs.getTimestamp(valueIndex);
            }
        }
        return StrUtil.isEmpty(label) ? rs.getObject(index) : rs.getObject(label);
    }

    private static boolean isOracleTimeZone(int columnType) {
        return columnType == ORACLE_TIMESTAMPTZ || columnType == ORACLE_TIMESTAMPLTZ;
    }

    /**
     * 处理结果值的类型
     *
     * 1. 移植自 AJ-Report：oracle.sql.TIMESTAMP 无法直接序列化，先转成时间
     * 2. 日期时间统一转成字符串，与 AJ-Report 接口的输出一致（它的 Jackson 配置是 date-format: yyyy-MM-dd HH:mm:ss，
     *    且不把日期写成时间戳）。宿主的 Jackson 会把日期时间写成毫秒数，不转换的话图表、表格、Excel 里显示的都是数字：
     *    java.sql.Date → yyyy-MM-dd；java.sql.Time → HH:mm:ss；Timestamp、java.util.Date → yyyy-MM-dd HH:mm:ss，
     *    按 GMT+8 显示（同它的 time-zone: GMT+8，不随 JVM 时区变化）；
     *    LocalDateTime → yyyy-MM-ddTHH:mm:ss；LocalDate → yyyy-MM-dd；LocalTime → HH:mm:ss；带时区的 → ISO 8601
     */
    static Object dealResult(Object result) {
        if (result == null) {
            return null;
        }
        // 1. Oracle 的 TIMESTAMP 先转成 java.sql.Timestamp；按反射调用，不依赖 Oracle 驱动
        if ("oracle.sql.TIMESTAMP".equals(result.getClass().getName())) {
            try {
                result = result.getClass().getMethod("timestampValue").invoke(result);
            } catch (ReflectiveOperationException | ClassCastException ex) {
                return String.valueOf(result);
            }
        }
        // 2. 旧的日期时间类型：java.sql.Date、Time 用自身格式，其余 Date（含 Timestamp）按 GMT+8 的 yyyy-MM-dd HH:mm:ss
        if (result instanceof java.sql.Date || result instanceof java.sql.Time) {
            return result.toString();
        }
        if (result instanceof Date) { // 含 java.sql.Timestamp
            SimpleDateFormat format = new SimpleDateFormat(DATE_TIME_PATTERN);
            format.setTimeZone(TimeZone.getTimeZone(DATE_TIME_ZONE));
            return format.format((Date) result);
        }
        // 3. java.time 类型：ISO 格式
        if (result instanceof LocalDateTime) {
            return DateTimeFormatter.ISO_LOCAL_DATE_TIME.format((LocalDateTime) result);
        }
        if (result instanceof LocalDate) {
            return result.toString();
        }
        if (result instanceof LocalTime) {
            return DateTimeFormatter.ISO_LOCAL_TIME.format((LocalTime) result);
        }
        if (result instanceof OffsetDateTime) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format((OffsetDateTime) result);
        }
        if (result instanceof ZonedDateTime) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format((ZonedDateTime) result);
        }
        // 4. 其他类型原样返回
        return result;
    }

    /**
     * 把连接设为只读；驱动不支持只读提示时忽略，不落库仍由关闭自动提交、结束后回滚保证
     *
     * @param connection 连接
     */
    private static void setReadOnlyQuietly(Connection connection) {
        try {
            connection.setReadOnly(true);
        } catch (SQLException ex) { // 个别驱动不支持只读提示，不影响查询
            log.debug("[setReadOnlyQuietly][驱动不支持只读连接：{}]", ex.getMessage());
        }
    }

    /**
     * 复原 MySQL 会话的 SQL_SELECT_LIMIT：setMaxRows 改的是会话变量，不复原的话池里这个连接后续的查询也会被截断
     *
     * @param connection 连接
     */
    private static void resetMysqlSelectLimit(Connection connection) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(MYSQL_RESET_SELECT_LIMIT_SQL);
        } catch (SQLException ex) {
            log.warn("[resetMysqlSelectLimit][复原 SQL_SELECT_LIMIT 失败：{}]", ex.getMessage());
        }
    }

    /**
     * 结束查询：未自动提交时回滚并恢复自动提交，再关闭（归还连接池）；失败只记日志，不覆盖查询本身的结果或异常
     *
     * @param connection 连接
     */
    private static void rollbackAndClose(Connection connection) {
        // 1. 只读模式关闭了自动提交：回滚后恢复，归还给池的连接状态与借出前一致
        try {
            if (!connection.getAutoCommit()) {
                connection.rollback();
                connection.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            log.debug("[rollbackAndClose][回滚失败：{}]", ex.getMessage());
        }
        // 2. 关闭即归还连接池
        try {
            connection.close();
        } catch (SQLException ex) {
            log.debug("[rollbackAndClose][关闭连接失败：{}]", ex.getMessage());
        }
    }

    /**
     * 错误信息：只取最内层异常的消息，去掉换行并限长，不带堆栈
     */
    static String brief(Throwable ex) {
        Throwable root = ex;
        while (root != null && root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root == null ? null : root.getMessage();
        if (StrUtil.isBlank(message)) {
            message = root == null ? "未知错误" : root.getClass().getSimpleName();
        }
        return StrUtil.maxLength(message.replaceAll("\\s+", " ").trim(), MAX_ERROR_LENGTH);
    }

    /**
     * 连接用的 JDBC URL：只校验非空并去掉首尾空白
     */
    private static String buildJdbcUrl(AjJdbcConnectionConfig config) {
        if (StrUtil.isBlank(config.getJdbcUrl())) {
            throw exception(AJ_PARAM_REQUIRED, "jdbcUrl");
        }
        return config.getJdbcUrl().trim();
    }

    /**
     * 连接池及其连接配置的指纹
     */
    @Getter
    @AllArgsConstructor
    private static final class PoolHolder {

        /**
         * 连接配置的 SHA-256 摘要，见 {@link AjJdbcManager#getPool}
         */
        private final String fingerprint;
        /**
         * 连接池
         */
        private final DruidDataSource dataSource;

    }

}
