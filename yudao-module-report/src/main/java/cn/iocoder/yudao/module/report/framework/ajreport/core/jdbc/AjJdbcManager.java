package cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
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
 * 1. 每个数据源一个 Druid 连接池，键为数据源编号；连接配置变化（按指纹判断）、数据源修改或删除后销毁旧池
 * 2. 查询同源：默认不设只读、超时、最大行数；yudao.report.ajreport.sql 配置了 read-only（只读、关闭自动提交，结束后回滚）、
 *    query-timeout-seconds、max-rows 时才生效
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
     * 连接池最大连接数
     */
    static final int POOL_MAX_ACTIVE = 8;
    /**
     * 错误信息的最大长度
     */
    private static final int MAX_ERROR_LENGTH = 300;
    /**
     * 时间戳转字符串的格式，同 AJ-Report 的 spring.jackson.date-format
     */
    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    /**
     * MySQL 驱动的 setMaxRows 通过会话变量 SQL_SELECT_LIMIT 实现，查询后复原，避免影响连接池中该连接的后续查询
     */
    private static final String MYSQL_RESET_SELECT_LIMIT_SQL = "SET SQL_SELECT_LIMIT = DEFAULT";

    private final AjReportProperties properties;

    /**
     * 连接池：key 为数据源编号
     */
    private final Map<Long, PoolHolder> pools = new ConcurrentHashMap<>();
    /**
     * 测试连接的执行线程：驱动不支持连接超时属性时，由 Future 超时兜底
     */
    // TODO @AI：hutool 简化？
    private final ThreadPoolExecutor connectExecutor = new ThreadPoolExecutor(4, 4, 60, TimeUnit.SECONDS, // 核心线程数必须是 4：队列未满时不会增加线程
            new LinkedBlockingQueue<>(16), runnable -> {
        Thread thread = new Thread(runnable, "aj-report-jdbc-connect");
        thread.setDaemon(true);
        return thread;
    }, new ThreadPoolExecutor.AbortPolicy());

    public AjJdbcManager(AjReportProperties properties) {
        this.properties = properties;
        this.connectExecutor.allowCoreThreadTimeOut(true); // 空闲时回收线程
    }

    // ========== 测试连接 ==========

    /**
     * 测试连接：建立一个非池化连接后立即关闭
     */
    // TODO @AI：方法内注释；
    public void testConnection(AjJdbcConnectionConfig config) {
        String url = buildJdbcUrl(config);
        Driver driver = loadDriver(config.getDriverName());
        Properties info = buildConnectProperties(config);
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

    // TODO @AI：方法注释；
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

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private static Properties buildConnectProperties(AjJdbcConnectionConfig config) {
        Properties info = new Properties();
        if (StrUtil.isNotEmpty(config.getUsername())) {
            info.setProperty("user", config.getUsername());
        }
        if (config.getPassword() != null) {
            info.setProperty("password", config.getPassword());
        }
        // 各驱动的连接超时属性名不同，一并设置；不认识的属性会被驱动忽略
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
            closeQuietly(holder.dataSource);
        }
    }

    /**
     * @return 当前是否存在该数据源的连接池；用于测试
     */
    boolean hasPool(Long dataSourceId) {
        return pools.containsKey(dataSourceId);
    }

    // TODO @AI：方法注释；方法内注释；
    private DruidDataSource getPool(Long dataSourceId, AjJdbcConnectionConfig config, String url) {
        String fingerprint = DigestUtil.sha256Hex(StrUtil.join("\n", config.getSourceType(), config.getDriverName(),
                url, config.getUsername(), config.getPassword()));
        PoolHolder holder = pools.compute(dataSourceId, (id, old) -> {
            if (old != null && old.fingerprint.equals(fingerprint) && !old.dataSource.isClosed()) {
                return old;
            }
            if (old != null) { // 连接配置已变化（例如其他节点修改了数据源）
                closeQuietly(old.dataSource);
            }
            return new PoolHolder(fingerprint, createPool(dataSourceId, config, url));
        });
        return holder.dataSource;
    }

    // TODO @AI：方法注释；方法内注释；
    private DruidDataSource createPool(Long dataSourceId, AjJdbcConnectionConfig config, String url) {
        loadDriver(config.getDriverName()); // 提前给出「未安装驱动」的明确错误
        DruidDataSource dataSource = new DruidDataSource();
        dataSource.setName("aj-report-" + dataSourceId);
        dataSource.setDriverClassName(config.getDriverName());
        dataSource.setUrl(url);
        dataSource.setUsername(config.getUsername());
        dataSource.setPassword(config.getPassword());
        dataSource.setInitialSize(0);
        dataSource.setMinIdle(0);
        dataSource.setMaxActive(POOL_MAX_ACTIVE);
        dataSource.setMaxWait(CONNECT_TIMEOUT_MS);
        dataSource.setConnectTimeout(CONNECT_TIMEOUT_MS);
        // 同 AJ-Report：默认不设读超时、不设只读；配置了查询超时、只读时才设置
        if (properties.getSql().getQueryTimeoutSeconds() > 0) {
            dataSource.setSocketTimeout((properties.getSql().getQueryTimeoutSeconds() + 30) * 1000);
        }
        if (properties.getSql().isReadOnly()) {
            dataSource.setDefaultReadOnly(true);
        }
        dataSource.setTestWhileIdle(true);
        dataSource.setTestOnBorrow(false);
        dataSource.setTestOnReturn(false);
        dataSource.setTimeBetweenEvictionRunsMillis(60_000);
        dataSource.setMinEvictableIdleTimeMillis(300_000);
        // 连接失败不在后台无限重试：直接把错误抛给本次请求
        dataSource.setBreakAfterAcquireFailure(true);
        dataSource.setConnectionErrorRetryAttempts(0);
        dataSource.setFailFast(true);
        return dataSource;
    }

    @PreDestroy
    public void destroy() {
        pools.values().forEach(holder -> closeQuietly(holder.dataSource));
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
     * 执行一条查询语句，同 AJ-Report 的 executeRelationalDb：prepareStatement(sql).executeQuery()
     *
     * 默认不设只读、超时、最大行数（同源）；配置了 yudao.report.ajreport.sql 的 read-only、query-timeout-seconds、max-rows 时才生效
     *
     * @param dataSourceId 数据源编号，连接池的键
     * @param config       连接配置
     * @param sql          已替换参数的语句
     * @return 结果，列名取 getColumnLabel
     */
    // TODO @AI：方法注释；方法内注释；
    public List<JSONObject> query(Long dataSourceId, AjJdbcConnectionConfig config, String sql) {
        String url = buildJdbcUrl(config);
        int maxRows = properties.getSql().getMaxRows();
        int timeoutSeconds = properties.getSql().getQueryTimeoutSeconds();
        boolean readOnly = properties.getSql().isReadOnly();
        boolean mysqlFamily = StrUtil.startWithAnyIgnoreCase(url, "jdbc:mysql:", "jdbc:mariadb:");
        DruidDataSource pool = getPool(dataSourceId, config, url);
        Connection connection;
        try {
            connection = pool.getConnection();
        } catch (SQLException ex) {
            removePool(dataSourceId); // 连不上的池不保留，下次重新创建
            log.warn("[query][数据源({}) 获取连接失败：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, brief(ex));
        }
        try {
            if (readOnly) {
                setReadOnlyQuietly(connection);
                connection.setAutoCommit(false);
            }
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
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
            if (timeoutSeconds > 0) {
                throw exception(AJ_DATA_SOURCE_QUERY_TIMEOUT, timeoutSeconds);
            }
            log.warn("[query][数据源({}) 执行超时：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, brief(ex));
        } catch (SQLException ex) {
            log.warn("[query][数据源({}) 执行失败：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, brief(ex));
        } finally {
            rollbackAndClose(connection);
        }
    }

    /**
     * 读取结果
     *
     * @param maxRows 最多行数，超过时报错；0 表示不限制
     */
    // TODO @AI：方法注释；方法内注释；
    private static List<JSONObject> readRows(ResultSet rs, int maxRows) throws SQLException {
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
        }
        List<JSONObject> list = new ArrayList<>();
        while (rs.next()) {
            if (maxRows > 0 && list.size() >= maxRows) {
                throw exception(AJ_DATA_SOURCE_ROWS_EXCEED, maxRows);
            }
            JSONObject row = new JSONObject(true);
            for (int i = 1; i <= columnCount; i++) {
                row.put(columns.get(i - 1), dealResult(rs.getObject(i)));
            }
            list.add(row);
        }
        return list;
    }

    /**
     * 处理结果值的类型
     *
     * 1. 移植自 AJ-Report：oracle.sql.TIMESTAMP 无法直接序列化，先转成时间
     * 2. 日期时间统一转成字符串，与 AJ-Report 接口的输出一致（它的 Jackson 配置是 date-format: yyyy-MM-dd HH:mm:ss，
     *    且不把日期写成时间戳）。宿主的 Jackson 会把日期时间写成毫秒数，不转换的话图表、表格、Excel 里显示的都是数字：
     *    java.sql.Date → yyyy-MM-dd；java.sql.Time → HH:mm:ss；Timestamp、java.util.Date → yyyy-MM-dd HH:mm:ss；
     *    LocalDateTime → yyyy-MM-ddTHH:mm:ss；LocalDate → yyyy-MM-dd；LocalTime → HH:mm:ss；带时区的 → ISO 8601
     */
    // TODO @AI：方法注释；方法内注释；
    static Object dealResult(Object result) {
        if (result == null) {
            return null;
        }
        if ("oracle.sql.TIMESTAMP".equals(result.getClass().getName())) {
            try {
                result = result.getClass().getMethod("timestampValue").invoke(result);
            } catch (ReflectiveOperationException | ClassCastException ex) {
                return String.valueOf(result);
            }
        }
        if (result instanceof java.sql.Date || result instanceof java.sql.Time) {
            return result.toString();
        }
        if (result instanceof Date) { // 含 java.sql.Timestamp
            return new SimpleDateFormat(DATE_TIME_PATTERN).format((Date) result);
        }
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
        return result;
    }

    // TODO @AI：方法注释；方法内注释；
    private static void setReadOnlyQuietly(Connection connection) {
        try {
            connection.setReadOnly(true);
        } catch (SQLException ex) { // 个别驱动不支持只读提示，不影响查询
            log.debug("[setReadOnlyQuietly][驱动不支持只读连接：{}]", ex.getMessage());
        }
    }

    // TODO @AI：方法注释；方法内注释；
    private static void resetMysqlSelectLimit(Connection connection) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(MYSQL_RESET_SELECT_LIMIT_SQL);
        } catch (SQLException ex) {
            log.warn("[resetMysqlSelectLimit][复原 SQL_SELECT_LIMIT 失败：{}]", ex.getMessage());
        }
    }

    // TODO @AI：方法注释；方法内注释；
    private static void rollbackAndClose(Connection connection) {
        try {
            if (!connection.getAutoCommit()) {
                connection.rollback();
                connection.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            log.debug("[rollbackAndClose][回滚失败：{}]", ex.getMessage());
        }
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

    // TODO @AI：方法注释；方法内注释；lombok 简化；
    private static final class PoolHolder {

        private final String fingerprint;
        private final DruidDataSource dataSource;

        private PoolHolder(String fingerprint, DruidDataSource dataSource) {
            this.fingerprint = fingerprint;
            this.dataSource = dataSource;
        }

    }

}
