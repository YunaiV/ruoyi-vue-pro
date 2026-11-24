package cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc;

import cn.hutool.core.thread.ExecutorBuilder;
import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.PreDestroy;
import lombok.AllArgsConstructor;
import lombok.Getter;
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
    // TODO @AI：hutool 简化？DONE：改用 hutool 的 ExecutorBuilder、ThreadFactoryBuilder，参数不变（4 个线程、16 的有界队列、满了拒绝、空闲回收、守护线程）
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
    // TODO @AI：方法内注释；DONE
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

    // TODO @AI：方法注释；DONE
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

    // TODO @AI：方法注释；DONE
    // TODO @AI：方法内注释；DONE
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

    // TODO @AI：方法注释；方法内注释；DONE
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

    // TODO @AI：方法注释；方法内注释；DONE
    /**
     * 创建 Druid 连接池：按需建连，最多 {@link #POOL_MAX_ACTIVE} 个连接，连接失败直接报给本次请求
     *
     * @param dataSourceId 数据源编号，用于池名
     * @param config       连接配置
     * @param url          JDBC URL
     * @return 连接池
     */
    private DruidDataSource createPool(Long dataSourceId, AjJdbcConnectionConfig config, String url) {
        // 1. 提前给出「未安装驱动」的明确错误
        loadDriver(config.getDriverName());
        // 2. 连接与池大小：初始不建连接，空闲连接可以全部回收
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
        // 3. 同 AJ-Report：默认不设读超时、不设只读；配置了查询超时、只读时才设置
        if (properties.getSql().getQueryTimeoutSeconds() > 0) {
            dataSource.setSocketTimeout((properties.getSql().getQueryTimeoutSeconds() + 30) * 1000);
        }
        if (properties.getSql().isReadOnly()) {
            dataSource.setDefaultReadOnly(true);
        }
        // 4. 空闲检测：只在空闲时检测，借出、归还时不检测
        dataSource.setTestWhileIdle(true);
        dataSource.setTestOnBorrow(false);
        dataSource.setTestOnReturn(false);
        dataSource.setTimeBetweenEvictionRunsMillis(60_000);
        dataSource.setMinEvictableIdleTimeMillis(300_000);
        // 5. 连接失败不在后台无限重试：直接把错误抛给本次请求
        dataSource.setBreakAfterAcquireFailure(true);
        dataSource.setConnectionErrorRetryAttempts(0);
        dataSource.setFailFast(true);
        return dataSource;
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
     * 执行一条查询语句，同 AJ-Report 的 executeRelationalDb：prepareStatement(sql).executeQuery()
     *
     * 默认不设只读、超时、最大行数（同源）；配置了 yudao.report.ajreport.sql 的 read-only、query-timeout-seconds、max-rows 时才生效
     *
     * @param dataSourceId 数据源编号，连接池的键
     * @param config       连接配置
     * @param sql          已替换参数的语句
     * @return 结果，列名取 getColumnLabel
     */
    // TODO @AI：方法注释；方法内注释；DONE：方法注释原有，补步骤注释
    public List<JSONObject> query(Long dataSourceId, AjJdbcConnectionConfig config, String sql) {
        // 1.1 读取查询限制：行数、超时、只读，未配置时为 0 或 false（同源）
        String url = buildJdbcUrl(config);
        int maxRows = properties.getSql().getMaxRows();
        int timeoutSeconds = properties.getSql().getQueryTimeoutSeconds();
        boolean readOnly = properties.getSql().isReadOnly();
        boolean mysqlFamily = StrUtil.startWithAnyIgnoreCase(url, "jdbc:mysql:", "jdbc:mariadb:");
        // 1.2 从连接池取连接：取不到时销毁这个池，下次重新创建
        DruidDataSource pool = getPool(dataSourceId, config, url);
        Connection connection;
        try {
            connection = pool.getConnection();
        } catch (SQLException ex) {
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
            // 3. 失败处理：配置的超时给出专门的错误码，其余按执行失败返回最内层异常的消息
            if (timeoutSeconds > 0) {
                throw exception(AJ_DATA_SOURCE_QUERY_TIMEOUT, timeoutSeconds);
            }
            log.warn("[query][数据源({}) 执行超时：{}]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, brief(ex));
        } catch (SQLException ex) {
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
     * @return 数据行，列名取 getColumnLabel（SQL 里的别名优先）
     */
    // TODO @AI：方法注释；方法内注释；DONE
    private static List<JSONObject> readRows(ResultSet rs, int maxRows) throws SQLException {
        // 1. 列名
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
        }
        // 2. 逐行读取：读到第 maxRows + 1 行时报超限，不截断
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
    // TODO @AI：方法注释；方法内注释；DONE：方法注释原有，补步骤注释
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
        // 2. 旧的日期时间类型：java.sql.Date、Time 用自身格式，其余 Date（含 Timestamp）按 yyyy-MM-dd HH:mm:ss
        if (result instanceof java.sql.Date || result instanceof java.sql.Time) {
            return result.toString();
        }
        if (result instanceof Date) { // 含 java.sql.Timestamp
            return new SimpleDateFormat(DATE_TIME_PATTERN).format((Date) result);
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

    // TODO @AI：方法注释；方法内注释；DONE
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

    // TODO @AI：方法注释；方法内注释；DONE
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

    // TODO @AI：方法注释；方法内注释；DONE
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

    // TODO @AI：方法注释；方法内注释；lombok 简化；DONE：补字段注释，构造方法、取值改用 lombok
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
