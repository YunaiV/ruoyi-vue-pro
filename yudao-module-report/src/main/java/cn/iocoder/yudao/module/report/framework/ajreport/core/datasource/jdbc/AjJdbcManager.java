package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.thread.ExecutorBuilder;
import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import com.alibaba.druid.filter.Filter;
import com.alibaba.druid.filter.stat.StatFilter;
import com.alibaba.druid.pool.DataSourceClosedException;
import com.alibaba.druid.pool.DataSourceDisableException;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.druid.pool.GetConnectionTimeoutException;
import com.alibaba.druid.wall.WallFilter;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.IDialect;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.Oracle12cDialect;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.PostgreDialect;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.SQLServerDialect;
import jakarta.annotation.PreDestroy;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.mapping.BoundSql;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientException;
import java.sql.Statement;
import java.sql.Types;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.GregorianCalendar;
import java.util.HashMap;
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
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DRIVER_NAME;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_JDBC_URL;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor.requireKey;

/**
 * AJ-Report 关系型数据源的连接与查询，移植自 AJ-Report 的 JdbcServiceImpl、DataSourceServiceImpl#executeRelationalDb
 *
 * 1. 每个数据源一个 Druid 连接池，键为数据源编号；连接配置变化（按指纹判断）、数据源修改或删除后销毁旧池。
 *    池的容量、等待、空闲检测和 stat、wall 过滤器同 AJ-Report 的 spring.druid 默认配置（DruidProperties#dataSource）；
 *    另外借出连接时检测，断线恢复后池里失效的连接不会逐个报错，见 createPool
 * 2. 查询同源：默认不设只读、超时、最大行数；yudao.report.ajreport.sql 配置了 read-only（只读、关闭自动提交，结束后回滚）、
 *    query-timeout-seconds、max-rows 时才生效。参数按 {@link AjSqlTemplate} 解析出的绑定值交给 PreparedStatement（源是文本替换后执行）
 * 3. 测试连接使用非池化连接，带连接超时
 * 4. 数据集取数见 {@link #query(Long, AjDataSourceTypeEnum, JSONObject, AjDataSourceQuery)}：参数绑定、分页
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjJdbcManager implements AjDataSourceExecutor {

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
     * SAP HANA 的空闲检测语句：HANA 的 SELECT 必须带 FROM，用系统的单行表 DUMMY
     */
    static final String POOL_VALIDATION_QUERY_SAP_HANA = "SELECT 1 FROM DUMMY";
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
     * 无时区的日期时间列转字符串的格式，同 {@link #DATE_TIME_PATTERN}，不经时区换算，见 {@link #readValue}
     */
    private static final DateTimeFormatter LOCAL_DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);
    /**
     * 旧驱动按 getTimestamp 取无时区的日期时间列时用的固定时区，没有夏令时，见 {@link #formatLocalDateTime}
     */
    private static final TimeZone UTC_TIME_ZONE = TimeZone.getTimeZone("UTC");
    /**
     * 查 SQL Server 当前库默认排序规则的比较方式（COLLATIONPROPERTY 的 ComparisonStyle），第 1 位为 1 表示不区分大小写。
     * 不用 CASE … COLLATE 写法：Druid 1.2.24 的 WallFilter 解析不了，会拒绝执行
     */
    public static final String SQL_SERVER_CASE_INSENSITIVE_SQL = "select convert(int, collationproperty("
            + "convert(nvarchar(128), databasepropertyex(db_name(), 'Collation')), 'ComparisonStyle')) as style";
    /**
     * Druid WallFilter 拒绝 SQL 时异常消息的前缀；它抛的是普通 SQLException，只能按消息识别
     */
    private static final String WALL_VIOLATION_PREFIX = "sql injection violation";
    /**
     * WallFilter 拒绝时返回给调用方的错误信息：原始消息带完整 SQL 和替换进去的参数，只记日志、不返回
     */
    public static final String WALL_VIOLATION_MESSAGE = "SQL 未通过安全检查（如多条语句、恒真条件、语法无法解析等），请检查数据集 SQL 或参数";
    /**
     * 数据集写了增删改、DDL 等语句时的错误信息，见 {@link AjSqlServerPageSql#isModify}
     */
    public static final String QUERY_ONLY_MESSAGE = "数据集只支持返回结果的查询语句（如 SELECT），不支持 INSERT、UPDATE、DELETE、建表等修改数据或结构的语句";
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
    /**
     * SQL Server 官方驱动的列类型 datetimeoffset（microsoft.sql.Types#DATETIMEOFFSET）
     */
    static final int SQL_SERVER_DATETIMEOFFSET = -155;
    /**
     * 无时区日期时间列的类型名（getColumnTypeName，不区分大小写），按连接串前缀区分数据库；只对列类型是 Types.TIMESTAMP 的列查。
     * Oracle 连接设了 mapDateToTimestamp=false 时，DATE 列报 Types.DATE、getObject 返回 java.sql.Date，仍只输出日期
     *
     * 列里存的是不带时区的「墙上时间」，驱动按 JVM 默认时区解码成 Timestamp，再按 GMT+8 格式化，JVM 不是东八区时整体平移
     * （如 SQL Server datetime2 的 09:12:34 在 UTC JVM 输出 17:12:34、洛杉矶输出次日 01:12:34；上游跟进 UP-29、I8I9N3、IBWUCD）。
     * 这些列改按 LocalDateTime 取值、原样输出，见 {@link #readValue}。
     * 只列复现过平移的数据库：SQL Server（mssql-jdbc 12.10）、PostgreSQL（pgJDBC 42.7）真库核对过列类型名和 getObject(LocalDateTime)；
     * Oracle 的 DATE 在 UTC 后端预览同样差 8 小时（ojdbc11），列类型名 DATE、TIMESTAMP（带时区的类型名不同，且先按列类型识别）。
     * MySQL 的 DATETIME 驱动本身返回 LocalDateTime、TIMESTAMP 是绝对时刻，不在这里；
     * 其他数据库（含 PostgreSQL 系的人大金仓、openGauss）未复现，保持按 GMT+8 输出 Timestamp
     */
    private static final Map<String, List<String>> LOCAL_DATE_TIME_TYPE_NAMES;
    /**
     * 列值的读取方式，见 {@link #readValue}：按列名 getObject，再按 {@link #dealResult} 转换
     */
    private static final byte VALUE_OBJECT = 0;
    /**
     * 列值的读取方式：Oracle 带时区的列，getTimestamp 取绝对时刻
     */
    private static final byte VALUE_ORACLE_TIME_ZONE = 1;
    /**
     * 列值的读取方式：无时区的日期时间列，getObject(LocalDateTime) 取墙上时间，见 {@link #LOCAL_DATE_TIME_TYPE_NAMES}
     */
    private static final byte VALUE_LOCAL_DATE_TIME = 2;
    /**
     * 列值的读取方式：同 {@link #VALUE_LOCAL_DATE_TIME}，驱动不支持 getObject(LocalDateTime) 时退回按 UTC 日历 getTimestamp，
     * 见 {@link #formatLocalDateTime}
     */
    private static final byte VALUE_LOCAL_DATE_TIME_LEGACY = 3;
    /**
     * 列值的读取方式：SQL Server 的 datetimeoffset，getObject(OffsetDateTime) 保留原偏移；驱动不支持时退回 {@link #VALUE_OBJECT}
     */
    private static final byte VALUE_OFFSET_DATE_TIME = 4;
    /**
     * 神通的连接串前缀（com.oscar.Driver），通用 jdbc 类型按它分页，见 {@link #getPageType}
     */
    private static final String OSCAR_URL_PREFIX = "jdbc:oscar:";

    /**
     * 分页方言：MySQL 同源把 limit 写成文本，不在这里；PostgreSQL、Oracle（12c 起的 OFFSET FETCH）用宿主 MyBatis Plus 的方言；
     * SAP HANA 同 MyBatis Plus 的 DbType.SAP_HANA，用 PostgreDialect（LIMIT ? OFFSET ?，HANA 的 limit_clause）；
     * SQL Server 用 2012 起的 OFFSET ? ROWS FETCH NEXT ? ROWS ONLY（MyBatis Plus 的 SQLServerDialect，不补排序），
     * 2008 及更早没有 OFFSET FETCH，不支持（MyBatis Plus 的 SQLServer2005Dialect 改写成 ROW_NUMBER 的 CTE，结果多一列 __row_number__，
     * 无排序时补 ORDER BY CURRENT_TIMESTAMP 伪排序，不采用）；
     * 人大金仓、openGauss 同 MyBatis Plus 的 KINGBASE_ES、OPENGAUSS（PostgreSQL 系），用 PostgreDialect（LIMIT ? OFFSET ?）；
     * 达梦同 Oracle 用 12c 写法的 Oracle12cDialect（DM 支持 OFFSET ? ROWS FETCH NEXT ? ROWS ONLY；MyBatis Plus 对 DM 用的
     * OracleDialect 是 ROWNUM 写法，结果多一列 ROW_ID，不采用）（上游跟进 UP-F16，方言单测覆盖，真库待验）；
     * 通用 jdbc 类型按连接串对应到这些类型，见 {@link #getPageType}
     */
    private static final Map<AjDataSourceTypeEnum, IDialect> PAGE_DIALECTS;

    static {
        Map<AjDataSourceTypeEnum, IDialect> dialects = new EnumMap<>(AjDataSourceTypeEnum.class);
        dialects.put(AjDataSourceTypeEnum.POSTGRESQL, new PostgreDialect());
        dialects.put(AjDataSourceTypeEnum.ORACLE, new Oracle12cDialect());
        dialects.put(AjDataSourceTypeEnum.SAP_HANA, new PostgreDialect());
        dialects.put(AjDataSourceTypeEnum.SQL_SERVER, new SQLServerDialect());
        dialects.put(AjDataSourceTypeEnum.KINGBASE, new PostgreDialect());
        dialects.put(AjDataSourceTypeEnum.OPENGAUSS, new PostgreDialect());
        dialects.put(AjDataSourceTypeEnum.DAMENG, new Oracle12cDialect());
        PAGE_DIALECTS = Collections.unmodifiableMap(dialects);
        Map<String, List<String>> localDateTimeTypeNames = new HashMap<>();
        localDateTimeTypeNames.put("jdbc:sqlserver:", Arrays.asList("datetime", "datetime2", "smalldatetime"));
        localDateTimeTypeNames.put("jdbc:oracle:", Arrays.asList("DATE", "TIMESTAMP"));
        localDateTimeTypeNames.put("jdbc:postgresql:", Collections.singletonList("timestamp"));
        LOCAL_DATE_TIME_TYPE_NAMES = Collections.unmodifiableMap(localDateTimeTypeNames);
    }

    /**
     * AJ 报表配置，取查询超时、结果行数上限等
     */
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

    @Override
    public AjDataSourceTypeEnum.Family getFamily() {
        return AjDataSourceTypeEnum.Family.JDBC;
    }

    // ========== 测试连接 ==========

    /**
     * 校验连接配置：驱动类、连接串必填；不校验主机、驱动等内容，同 AJ-Report
     */
    @Override
    public void validateConfig(AjDataSourceTypeEnum type, JSONObject config) {
        requireKey(config, CONFIG_KEY_DRIVER_NAME);
        requireKey(config, CONFIG_KEY_JDBC_URL);
    }

    @Override
    public void testConnection(AjDataSourceTypeEnum type, JSONObject config) {
        testConnection(AjJdbcConnectionConfig.of(type, config));
    }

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
            log.warn("[testConnection][数据源类型({}) 测试连接失败，原因({})]", config.getSourceType(), brief(ex.getCause()));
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
     * 销毁指定的连接池：仍是该数据源当前的池时才移除并关闭；已被其他请求换成新池时不动新池
     */
    private void removePool(Long dataSourceId, PoolHolder holder) {
        if (pools.remove(dataSourceId, holder)) {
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
     * @return 连接池及其指纹
     */
    private PoolHolder getPool(Long dataSourceId, AjJdbcConnectionConfig config, String url) {
        // 1. 连接配置的指纹：类型、驱动、URL、账号、密码任一变化都换池；只存摘要，不在内存里多留一份明文密码
        String fingerprint = DigestUtil.sha256Hex(StrUtil.join("\n", config.getSourceType(), config.getDriverName(),
                url, config.getUsername(), config.getPassword()));
        // 2. 原子地复用或替换：同一数据源并发查询时只会创建一个池
        return pools.compute(dataSourceId, (id, old) -> {
            if (old != null && old.getFingerprint().equals(fingerprint) && !old.getDataSource().isClosed()) {
                return old;
            }
            if (old != null) { // 连接配置已变化（例如其他节点修改了数据源）
                closeQuietly(old.getDataSource());
            }
            return new PoolHolder(fingerprint, createPool(dataSourceId, config, url));
        });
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
        // 4. 连接检测：借出时检测，失效的物理连接（数据库重启、网络中断后池里留下的）在借出时丢弃、换下一个或新建，
        //    不会让后续请求逐个取到失效连接而失败；与 AJ-Report 不同（源只在空闲超过检测间隔时检测）。归还时不检测。
        //    检测语句同 AJ-Report（Druid 没有内置检测的达梦、金仓等也能检测）
        dataSource.setValidationQuery(buildValidationQuery(config.getDriverName()));
        dataSource.setTestWhileIdle(true);
        dataSource.setTestOnBorrow(true);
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
     * 空闲检测语句，同 AJ-Report 的 DruidProperties#dataSource：驱动类名含 oracle 时补 FROM DUAL；
     * SAP HANA 的驱动（com.sap.db.jdbc 包）用 FROM DUMMY，Druid 不认 jdbc:sap: 连接串，没有内置的检测
     */
    static String buildValidationQuery(String driverName) {
        if (driverName.startsWith("com.sap.db.")) {
            return POOL_VALIDATION_QUERY_SAP_HANA;
        }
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
            log.warn("[buildFilters][连接池({}) 的方言不支持 wall 过滤器，不挂载，原因({})]", dataSource.getName(), ex.getMessage());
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
     * 执行数据集的查询，同源 executeRelationalDb；带分页参数时先查总数，再拼分页
     * 与源的差异：
     * 1. 参数改为 PreparedStatement 绑定值，见 {@link AjSqlTemplate}
     * 2. 分页在 MySQL 之外增加 PostgreSQL、Oracle（参考 AJ-Report Pro 的数据库适配），用宿主 MyBatis Plus 的分页方言，
     *    偏移量、条数是绑定值；Oracle 用 12c 起的 OFFSET FETCH（ROWNUM 写法会多出一列行号）。
     *    人大金仓、openGauss 同 PostgreSQL，达梦同 Oracle，见 {@link #PAGE_DIALECTS}。其余类型同源不支持分页
     * 3. SAP HANA（上游 !65）：sap_hana 类型、或通用 jdbc 类型填 jdbc:sap: 连接串时，分页追加 LIMIT ? OFFSET ?。
     *    追加在原 SQL 末尾，不包子查询，SQL 里的 ORDER BY 保留；翻页结果稳定需要 SQL 自己按唯一键排序（HANA 不保证无排序时的顺序）
     * 4. SQL Server（上游 !97，2012 起）：OFFSET ? ROWS FETCH NEXT ? ROWS ONLY 追加在 SQL 末尾，语法上必须跟在顶层 ORDER BY 后面。
     *    不采用源先要求结果里有 row_number 列、拼 top N 的写法。SQL 结构由 Druid 解析判断，见 {@link AjSqlServerPageSql}：
     *    - 没有顶层 ORDER BY 时报错，不补 ORDER BY (SELECT NULL) 之类的伪排序（那样翻页的行可能重复、遗漏）；
     *      ORDER BY 需按唯一键（或带唯一键的组合）才稳定
     *    - 单条语句末尾的分号去掉（否则追加的分页、count 的右括号落在分号之后），之后的注释保留；WallFilter 原有的注释规则照旧
     *    - count 子查询用 COUNT_BIG（COUNT 是 INT），末尾加 OFFSET 0 ROWS：SQL Server 不允许派生表里只有 ORDER BY，加上后合法且不改变行数；
     *      CTE（WITH … SELECT）的 WITH 子句放在 count 语句最前，只包主查询（派生表里不能有 WITH）
     *    - 顶层 TOP（含 TOP (?)、PERCENT）、已自带 OFFSET FETCH：SQL Server 不允许 TOP 与 OFFSET 同层（错误 10741），
     *      改为包一层派生表 select * from (原查询) as gaeaPage order by 结果列 再分页。原查询的 TOP、OFFSET FETCH、ORDER BY
     *      原样保留在派生表里（有 TOP、OFFSET 时派生表允许 ORDER BY），外层按同一顺序：顶层 ORDER BY 的每一项换成结果里的列
     *      （列名、别名、序号，见 AjSqlServerPageSql#outerOrderBy），换不成时报错，不猜排序。名称先按大小写敏感对应；对不上时用
     *      {@link #SQL_SERVER_CASE_INSENSITIVE_SQL} 查库的默认排序规则，不区分大小写时再按忽略大小写对应（上游跟进 UP-F16）；count 直接包原查询，
     *      不再追加 OFFSET 0 ROWS，总数即 TOP、OFFSET FETCH 限定后的行数。绑定值先后不变：原查询的 ? 在前，分页的 ? 在后
     *    - 边界：派生表要求列都有名且不重名，计算表达式需起别名（如 qty * price AS amount）；UNION 分支里的 TOP 不按上一条处理；
     *      OPTION、FOR XML、主查询以括号开头的 CTE、Druid 解析不了的 SQL（如 TOP … WITH TIES）不改写，
     *      由 WallFilter 或数据库报错；不分页时照常执行
     * 5. 通用 jdbc 类型（上游跟进 UP-F16）：按芋道国产信创数据库文档给出的连接串对应上面已支持的类型分页，
     *    如 OceanBase、TiDB 的 jdbc:mysql:，瀚高、GaussDB、MogDB 的 jdbc:highgo:、jdbc:gaussdb:、jdbc:opengauss:，神通的 jdbc:oscar:；
     *    另外 Apache Hive 的 jdbc:hive2: 同 MySQL 的 limit 偏移量,条数。见 {@link #getPageType}。其余连接串不支持分页，普通取数照常
     * 6. SQL Server（上游 I93S4B）：Druid 能解析出的增删改、DDL、SELECT … INTO 语句执行前拒绝，见 {@link AjSqlServerPageSql#isModify}
     *
     * @param dataSourceId 数据源编号，连接池的键
     * @param type         数据源类型，MySQL、PostgreSQL、Oracle、SAP HANA、SQL Server、人大金仓、openGauss、达梦支持分页；
     *                     通用 jdbc 类型按连接串，见 {@link #getPageType}
     * @param config       已保存的连接配置，不校验必填项
     * @param query        取数请求：查询 SQL 含 ${参数}
     * @return 数据：带分页参数时 total 为总数
     */
    @Override
    public PageResult<JSONObject> query(Long dataSourceId, AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query) {
        // 1.1 解析连接配置；参数解析成绑定值，不校验语句类型（同源），SQL Server 除外，见 1.2
        AjJdbcConnectionConfig connectionConfig = AjJdbcConnectionConfig.of(type, config);
        BoundSql sql = AjSqlTemplate.parse(query.getQuery(), connectionConfig.getJdbcUrl(), query.getParams(),
                query.getRawParams(), query.getFragmentNames(), query.getServerParamNames());
        // 1.2 SQL Server：增删改、DDL 等语句执行前拒绝（上游 I93S4B）。其驱动的 executeQuery 先执行完语句再报没有结果集，
        //     默认自动提交时修改已生效；MySQL 驱动则在发送前拒绝，不受影响
        if (isSqlServer(type, connectionConfig.getJdbcUrl()) && AjSqlServerPageSql.isModify(sql.getSql())) {
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, QUERY_ONLY_MESSAGE);
        }

        // 2. 带分页参数时：先查总数，再拼分页
        PageResult<JSONObject> result = PageResult.empty();
        if (query.containsPage()) {
            // 同源 DataSourceServiceImpl#total：只有 MySQL 类型支持分页；这里另外支持 PAGE_DIALECTS 里的类型，其他关系型数据源抛错
            AjDataSourceTypeEnum pageType = getPageType(type, connectionConfig.getJdbcUrl());
            if (pageType != AjDataSourceTypeEnum.MYSQL && !PAGE_DIALECTS.containsKey(pageType)) {
                throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, type.getType());
            }
            PageParam page = query.buildPageParam(properties.getSql().getMaxRows());
            // 换行隔开：语句末尾若是行注释，不会吞掉后面的 limit 或右括号；Oracle、HANA、达梦、神通的表别名前不写 as，
            // HANA、达梦、神通的 count 列不起别名（按第一列读取总数）
            boolean oscar = isGenericOscar(type, connectionConfig.getJdbcUrl());
            boolean countAlias = !oscar && pageType != AjDataSourceTypeEnum.SAP_HANA && pageType != AjDataSourceTypeEnum.DAMENG;
            String countPrefix = countAlias ? "select count(1) as count from (" : "select count(1) from (";
            String countSuffix = oscar || pageType == AjDataSourceTypeEnum.ORACLE || pageType == AjDataSourceTypeEnum.SAP_HANA
                    || pageType == AjDataSourceTypeEnum.DAMENG ? "\n) gaeaExecute" : "\n) as gaeaExecute";
            BoundSql countSql;
            if (pageType == AjDataSourceTypeEnum.SQL_SERVER) { // 见方法注释的 4；Druid 解析不了时按原 SQL
                AjSqlServerPageSql pageSql = AjSqlServerPageSql.parse(sql.getSql());
                if (pageSql != null && !pageSql.isOrdered()) {
                    throw exception(AJ_DATA_SET_PAGE_ORDER_REQUIRED, type.getType());
                }
                String with = pageSql != null ? pageSql.getWith() : "";
                String body = pageSql != null ? pageSql.getQuery() : sql.getSql();
                if (pageSql != null && pageSql.isLimited()) {
                    // 已用 TOP、OFFSET FETCH 限定行数：包一层派生表，外层按同一顺序分页；count 直接包原查询。
                    // 排序项按大小写敏感对应不上、忽略大小写能对应上（如 QA_ID 与 ORDER BY qa_id）时，查库确认不区分大小写再采用
                    if (pageSql.getOuterOrderBy() == null) {
                        AjSqlServerPageSql ignoreCase = AjSqlServerPageSql.parse(sql.getSql(), true);
                        if (ignoreCase != null && ignoreCase.getOuterOrderBy() != null
                                && isSqlServerCaseInsensitive(dataSourceId, connectionConfig)) {
                            pageSql = ignoreCase;
                        }
                    }
                    if (pageSql.getOuterOrderBy() == null) {
                        throw exception(AJ_DATA_SET_PAGE_ORDER_NOT_COLUMN, type.getType());
                    }
                    countSql = AjSqlTemplate.replaceSql(sql, with + "select count_big(1) as count from (" + body + countSuffix);
                    sql = AjSqlTemplate.replaceSql(sql, with + "select * from (" + body + "\n) as gaeaPage order by "
                            + pageSql.getOuterOrderBy());
                } else {
                    sql = AjSqlTemplate.replaceSql(sql, with + body); // 去掉了末尾分号
                    countSql = AjSqlTemplate.replaceSql(sql, with + "select count_big(1) as count from (" + body
                            + "\nOFFSET 0 ROWS" + countSuffix);
                }
            } else {
                countSql = AjSqlTemplate.wrap(sql, countPrefix, countSuffix);
            }
            List<JSONObject> count = query(dataSourceId, connectionConfig, countSql, null);
            result.setTotal(readCount(count));
            long offset = (page.getPageNo() - 1L) * page.getPageSize();
            sql = pageType == AjDataSourceTypeEnum.MYSQL ? AjSqlTemplate.wrap(sql, "", "\n limit " + offset + "," + page.getPageSize())
                    : AjSqlTemplate.paginate(sql, PAGE_DIALECTS.get(pageType), offset, page.getPageSize());
        }
        // 3. 查询数据行；调用方要列名时（测试预览）一并写入结果集的列名，0 行时也有
        result.setList(query(dataSourceId, connectionConfig, sql, query.getColumns()));
        return result;
    }

    /**
     * SQL Server 库的默认排序规则是否不区分大小写：经同一连接池执行固定查询 {@link #SQL_SERVER_CASE_INSENSITIVE_SQL}，
     * 按数据库返回的排序规则属性判断，不按排序规则名称推断；查不到（null）按区分大小写处理。
     * SQL Server 按库的排序规则解析查询里的列名、别名
     */
    private boolean isSqlServerCaseInsensitive(Long dataSourceId, AjJdbcConnectionConfig config) {
        BoundSql sql = AjSqlTemplate.parse(SQL_SERVER_CASE_INSENSITIVE_SQL, config.getJdbcUrl(),
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptySet());
        List<JSONObject> rows = query(dataSourceId, config, sql, null);
        return CollUtil.isNotEmpty(rows) && (rows.get(0).getIntValue("style") & 1) == 1;
    }

    /**
     * 分页用的数据源类型：专用类型为类型本身；通用 jdbc 类型按连接串前缀（去首尾空白、不区分大小写）对应已支持的类型，
     * 只认下列芋道国产信创数据库文档（UP-F16）给出的连接串及 Apache Hive，其余仍为 jdbc（不支持分页）：
     * 1. jdbc:sap: → SAP HANA
     * 2. jdbc:mysql:、jdbc:mariadb: → MySQL：含文档里用 MySQL 驱动连接的 OceanBase、TiDB、PolarDB MySQL 版、PolarDB-X
     * 3. jdbc:postgresql:、jdbc:highgo:、jdbc:opengauss:、jdbc:gaussdb: → PostgreSQL：含瀚高、openGauss、MogDB、
     *    GaussDB（PG 兼容库）、Vastbase G100（p 版驱动、PG 兼容模式）、PolarDB PostgreSQL 版；同宿主 JdbcUtils#getDbType 把
     *    HIGH_GO、OPENGAUSS、GAUSS_DB 归为 POSTGRE_SQL
     * 4. jdbc:kingbase8: → 人大金仓，jdbc:dm: → 达梦，同各自的专用类型
     * 5. jdbc:oscar:（神通）→ MySQL 的 limit 偏移量,条数：同 MyBatis Plus 的 DbType.OSCAR（mysqlSameType，MySqlDialect）；
     *    count 写法另见 {@link #isGenericOscar}
     * 6. jdbc:hive2:（Apache Hive，HiveServer2 驱动 org.apache.hive.jdbc.HiveDriver）→ MySQL：Hive 2.0 起支持
     *    LIMIT 偏移量,行数（两者须是非负整数常量），MySQL 分支写入的正是文本常量；count 同 MySQL。
     *    不用 MyBatis Plus 的 Hive2Dialect：它包一层 ROW_NUMBER() OVER()（无排序），结果多一列 ROW_ID
     *
     * 不认：PolarDB PostgreSQL 版（兼容 Oracle）的 jdbc:polardb:，文档标明暂不支持；Vastbase v 版的 jdbc:vastbase:，文档未适配；
     * TongRDS、BES CacheDB 是 Redis 协议，不走 JDBC。不用 MyBatis Plus 的 JdbcUtils#getDbType 识别：认不出的连接串会把完整 URL
     * （可能带口令）打到 warn 日志，且会放开文档未验证的类型
     */
    private static AjDataSourceTypeEnum getPageType(AjDataSourceTypeEnum type, String jdbcUrl) {
        if (type != AjDataSourceTypeEnum.JDBC) {
            return type;
        }
        if (StrUtil.startWithIgnoreCase(jdbcUrl, "jdbc:sap:")) {
            return AjDataSourceTypeEnum.SAP_HANA;
        }
        if (StrUtil.startWithAnyIgnoreCase(jdbcUrl, "jdbc:mysql:", "jdbc:mariadb:", OSCAR_URL_PREFIX, "jdbc:hive2:")) {
            return AjDataSourceTypeEnum.MYSQL;
        }
        if (StrUtil.startWithAnyIgnoreCase(jdbcUrl, "jdbc:postgresql:", "jdbc:highgo:", "jdbc:opengauss:", "jdbc:gaussdb:")) {
            return AjDataSourceTypeEnum.POSTGRESQL;
        }
        if (StrUtil.startWithIgnoreCase(jdbcUrl, "jdbc:kingbase8:")) {
            return AjDataSourceTypeEnum.KINGBASE;
        }
        if (StrUtil.startWithIgnoreCase(jdbcUrl, "jdbc:dm:")) {
            return AjDataSourceTypeEnum.DAMENG;
        }
        return type;
    }

    /**
     * 是否通用 jdbc 类型连接神通（jdbc:oscar:）：分页按 MySQL（见 {@link #getPageType}），count 同 HANA、达梦，
     * 列不起别名、表别名前不写 as（MyBatis Plus 的 count 也不在表别名前写 as），按第一列读取总数
     */
    private static boolean isGenericOscar(AjDataSourceTypeEnum type, String jdbcUrl) {
        return type == AjDataSourceTypeEnum.JDBC && StrUtil.startWithIgnoreCase(jdbcUrl, OSCAR_URL_PREFIX);
    }

    /**
     * 是否 SQL Server：专用类型，或通用 jdbc 类型填微软驱动的 jdbc:sqlserver: 连接串
     */
    private static boolean isSqlServer(AjDataSourceTypeEnum type, String jdbcUrl) {
        return type == AjDataSourceTypeEnum.SQL_SERVER
                || (type == AjDataSourceTypeEnum.JDBC && StrUtil.startWithIgnoreCase(jdbcUrl, "jdbc:sqlserver:"));
    }

    /**
     * 读取 count 查询的结果：优先取 count 列，否则取第一列；没有结果为 0
     */
    private static long readCount(List<JSONObject> rows) {
        if (CollUtil.isEmpty(rows)) {
            return 0;
        }
        JSONObject row = rows.get(0);
        if (row.containsKey("count")) {
            return row.getLongValue("count");
        }
        return row.isEmpty() ? 0 : row.getLongValue(row.keySet().iterator().next());
    }

    /**
     * 执行一条查询语句，同 AJ-Report 的 executeRelationalDb：prepareStatement(sql).executeQuery()；参数改为绑定值
     *
     * 默认不设只读、超时、最大行数（同源）；配置了 yudao.report.ajreport.sql 的 read-only、query-timeout-seconds、max-rows 时才生效
     *
     * @param dataSourceId 数据源编号，连接池的键
     * @param config       连接配置
     * @param boundSql     语句及绑定值，见 {@link AjSqlTemplate#parse}
     * @param columns      不为 null 时，依次写入结果集元数据的列名（getColumnLabel），查询 0 行时也写入，见 {@link AjDataSourceQuery#getColumns()}
     * @return 结果，列名取 getColumnLabel
     */
    public List<JSONObject> query(Long dataSourceId, AjJdbcConnectionConfig config, BoundSql boundSql, List<String> columns) {
        // 1.1 读取查询限制：行数、超时、只读，未配置时为 0 或 false（同源）
        String url = buildJdbcUrl(config);
        int maxRows = properties.getSql().getMaxRows();
        int timeoutSeconds = properties.getSql().getQueryTimeoutSeconds();
        boolean readOnly = properties.getSql().isReadOnly();
        boolean mysqlFamily = StrUtil.startWithAnyIgnoreCase(url, "jdbc:mysql:", "jdbc:mariadb:");
        // 1.2 从连接池取连接：连接都被占用、等待超时时保留这个池；建不了连接时销毁这个池，下次重新创建
        PoolHolder holder = getPool(dataSourceId, config, url);
        DruidDataSource pool = holder.getDataSource();
        Connection connection;
        try {
            connection = pool.getConnection();
        } catch (SQLException ex) {
            // 1.3 取连接失败：等待超时保留池；池被关闭或建不了连接时记原因、移除池
            if (ex instanceof GetConnectionTimeoutException && ex.getCause() == null) {
                // 池本身可用，销毁会断开其他请求正在用的连接；Druid 的错误信息附带运行中的 SQL，不返回给调用方
                log.warn("[query][数据源({}) 等待连接超时，活跃连接数({}) 上限({})]", dataSourceId, pool.getActiveCount(), pool.getMaxActive());
                throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "连接池繁忙，等待 " + POOL_MAX_WAIT_MS + " 毫秒仍没有空闲连接");
            }
            // 池已被关闭：其他请求建不了连接、销毁了这个池（或数据源已修改、删除），Druid 只抛 DataSourceDisableException、
            // DataSourceClosedException。Druid 关闭时先置 enable=false 再置 closed=true，这时 isClosed() 可能还是 false，按异常类型识别。
            // 按记录的销毁原因报错，没有记录时报 Druid 的原异常；不覆盖已记录的原因
            boolean closedByOthers = ex instanceof DataSourceDisableException || ex instanceof DataSourceClosedException || pool.isClosed();
            String reason = closedByOthers ? StrUtil.blankToDefault(holder.getFailure(), brief(ex)) : brief(ex);
            if (!closedByOthers) {
                holder.recordFailure(reason); // 先记原因再关闭，等这个池的请求被唤醒时能读到；并发失败时保留先记的
            }
            removePool(dataSourceId, holder); // 连不上的池不保留，下次重新创建；只移除这个池，已换成新池时不动
            log.warn("[query][数据源({}) 获取连接失败，原因({})]", dataSourceId, reason);
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, reason);
        }
        // 2. 执行查询：按配置设只读、超时、行数上限；行数多取一行，用来判断是否超限
        try {
            // 2.1 只读：设只读并关闭自动提交，结束时回滚（见 4）
            if (readOnly) {
                setReadOnlyQuietly(connection);
                connection.setAutoCommit(false);
            }
            // 2.2 预编译并绑定参数，设超时、行数上限
            try (PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
                AjSqlTemplate.bind(statement, boundSql);
                if (timeoutSeconds > 0) {
                    statement.setQueryTimeout(timeoutSeconds);
                }
                if (maxRows > 0) {
                    statement.setMaxRows(maxRows + 1);
                }
                // 2.3 执行并读取列名、数据行
                try (ResultSet rs = statement.executeQuery()) {
                    if (columns != null) {
                        columns.addAll(readColumns(rs.getMetaData()));
                    }
                    return readRows(rs, maxRows, url);
                } finally {
                    // 2.4 复原会话的行数限制
                    if (mysqlFamily && maxRows > 0) { // MySQL 驱动的 setMaxRows 会改会话的 SQL_SELECT_LIMIT，连接归还前复原
                        resetMysqlSelectLimit(connection);
                    }
                }
            }
        } catch (SQLTimeoutException ex) {
            // 3.1 失败处理：配置的超时给出专门的错误码，其余按执行失败返回最内层异常的消息
            if (timeoutSeconds > 0) {
                throw exception(AJ_DATA_SOURCE_QUERY_TIMEOUT, timeoutSeconds);
            }
            log.warn("[query][数据源({}) 执行超时，原因({})]", dataSourceId, brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, brief(ex));
        } catch (SQLException ex) {
            // 3.2 执行失败：WallFilter 拒绝时返回固定文案，其余返回最内层异常的消息
            if (StrUtil.startWith(ex.getMessage(), WALL_VIOLATION_PREFIX)) {
                // WallFilter 拒绝：消息里有完整 SQL 和参数（分享页匿名可见），详情只记日志，返回固定文案；语法无法解析时原因在 cause 里
                log.warn("[query][数据源({}) SQL 被 WallFilter 拒绝，message({}) 原因({})]", dataSourceId, ex.getMessage(), brief(ex));
                throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, WALL_VIOLATION_MESSAGE);
            }
            log.warn("[query][数据源({}) 执行失败，原因({})]", dataSourceId, brief(ex));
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
        return readRows(rs, maxRows, null);
    }

    /**
     * 读取结果，同 {@link #readRows(ResultSet, int)}；按连接串区分数据库，无时区的日期时间列原样输出，见 {@link #LOCAL_DATE_TIME_TYPE_NAMES}
     *
     * @param jdbcUrl 连接串；为 null 时不区分数据库
     */
    static List<JSONObject> readRows(ResultSet rs, int maxRows, String jdbcUrl) throws SQLException {
        // 1. 列名、列值的读取方式
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        byte[] valueKinds = new byte[columnCount];
        boolean special = false;
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
            valueKinds[i - 1] = getValueKind(metaData, i, jdbcUrl);
            special |= valueKinds[i - 1] != VALUE_OBJECT;
        }
        // 有特殊读取方式的列时，按列名定位实际取值的列（列名重复时是第一列），按那一列的读取方式取值；只在读行之前定位一次
        int[] valueIndexes = special ? new int[columnCount] : null;
        if (special) {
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
            JSONObject row = new JSONObject();
            for (int i = 1; i <= columnCount; i++) {
                String label = columns.get(i - 1);
                row.put(label, dealResult(readValue(rs, i, label, valueKinds, valueIndexes)));
            }
            list.add(row);
        }
        return list;
    }

    /**
     * 结果集的列名，按列的顺序，同 {@link #readRows} 的列名（getColumnLabel）；不读取数据行
     */
    static List<String> readColumns(ResultSetMetaData metaData) throws SQLException {
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
        }
        return columns;
    }

    /**
     * 读取一列的值：按列名 getObject（同 AJ-Report），列名为空时按序号取
     *
     * Oracle 官方驱动的 TIMESTAMP WITH (LOCAL) TIME ZONE 列，getObject 返回的 oracle.sql.TIMESTAMPTZ、TIMESTAMPLTZ
     * 要带连接才能转换（源原样输出驱动对象），改用 getTimestamp 取同一时刻，再同其他时间格式化。
     * 无时区的日期时间列（见 {@link #LOCAL_DATE_TIME_TYPE_NAMES}）用 getObject(LocalDateTime) 取墙上时间，不经 JVM 时区，
     * 按 yyyy-MM-dd HH:mm:ss 输出（同 Timestamp 原来的格式，东八区 JVM 下输出不变）；驱动不支持时退回按 UTC 日历 getTimestamp
     * （见 {@link #formatLocalDateTime}），同一次读取的后续行不再尝试。SQL Server 的 datetimeoffset 用 getObject(OffsetDateTime)
     * 保留原偏移，按 ISO 8601 输出（驱动对象 microsoft.sql.DateTimeOffset 原样交给 Jackson 会序列化成带毫秒数的对象）；
     * 旧驱动不支持这种转换时（见 {@link #isUnsupportedConversion}）退回按列名 getObject，同改动前输出驱动对象，后续行不再尝试。
     * 读取方式看按列名实际取值的那一列（列名重复时是第一列），不是当前序号的列
     *
     * @param valueKinds   各列值的读取方式，见 {@link #getValueKind}；退回旧方式时会改写
     * @param valueIndexes 按列名实际取值的列序号；没有特殊读取方式的列时为 null，不需要定位
     */
    private static Object readValue(ResultSet rs, int index, String label, byte[] valueKinds, int[] valueIndexes)
            throws SQLException {
        if (valueIndexes != null) {
            int valueIndex = valueIndexes[index - 1];
            switch (valueKinds[valueIndex - 1]) {
                case VALUE_ORACLE_TIME_ZONE:
                    return rs.getTimestamp(valueIndex);
                case VALUE_LOCAL_DATE_TIME:
                    LocalDateTime localDateTime;
                    try {
                        localDateTime = rs.getObject(valueIndex, LocalDateTime.class);
                    } catch (SQLException | AbstractMethodError ex) { // 旧驱动未实现 JDBC 4.2 的 getObject(int, Class)
                        log.debug("[readValue][第({}) 列不支持 getObject(LocalDateTime)，改用 getTimestamp，原因({})]", valueIndex, brief(ex));
                        valueKinds[valueIndex - 1] = VALUE_LOCAL_DATE_TIME_LEGACY;
                        return formatLocalDateTime(rs, valueIndex);
                    }
                    return localDateTime != null ? LOCAL_DATE_TIME_FORMATTER.format(localDateTime) : null;
                case VALUE_LOCAL_DATE_TIME_LEGACY:
                    return formatLocalDateTime(rs, valueIndex);
                case VALUE_OFFSET_DATE_TIME:
                    try {
                        return rs.getObject(valueIndex, OffsetDateTime.class);
                    } catch (SQLException | AbstractMethodError ex) {
                        if (!isUnsupportedConversion(ex)) {
                            throw ex;
                        }
                        log.debug("[readValue][第({}) 列不支持 getObject(OffsetDateTime)，改用 getObject，原因({})]", valueIndex, brief(ex));
                        valueKinds[valueIndex - 1] = VALUE_OBJECT;
                    }
                    break;
                default:
                    break;
            }
        }
        return StrUtil.isEmpty(label) ? rs.getObject(index) : rs.getObject(label);
    }

    /**
     * 按 getTimestamp 取无时区的日期时间列（驱动不支持 getObject(LocalDateTime) 时）：驱动按固定的 UTC 日历解码，再按 UTC 取年月日时分秒。
     * 不经 JVM 默认时区：按默认时区解码时，落在它夏令时跳过时段的墙上时间（如洛杉矶的 2026-03-08 02:30）会被顺延 1 小时
     */
    private static String formatLocalDateTime(ResultSet rs, int index) throws SQLException {
        Calendar calendar = new GregorianCalendar(UTC_TIME_ZONE); // 驱动可能改写传入的日历，每次新建
        java.sql.Timestamp timestamp = rs.getTimestamp(index, calendar);
        if (timestamp == null) {
            return null;
        }
        calendar.setTimeInMillis(timestamp.getTime());
        return LOCAL_DATE_TIME_FORMATTER.format(LocalDateTime.of(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH), calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE), calendar.get(Calendar.SECOND)));
    }

    /**
     * 是否是驱动不支持这种取值方式的错误：未实现 JDBC 4.1 的 getObject(int, Class)（如 sqljdbc4 抛 AbstractMethodError）、
     * 明确不支持（SQLFeatureNotSupportedException），或不支持转成目标类型（mssql-jdbc 抛 SQLServerException，
     * 12.x 的 SQLState 是 22005，8.x 是 null）。
     * 连接中断（SQLState 08）、事务回滚（40）、超时、取消等不算，原样抛出，不掩盖真实的 IO 错误
     */
    private static boolean isUnsupportedConversion(Throwable ex) {
        if (ex instanceof AbstractMethodError || ex instanceof SQLFeatureNotSupportedException) {
            return true;
        }
        if (!(ex instanceof SQLException) || ex instanceof SQLTransientException
                || ex instanceof SQLRecoverableException || ex instanceof SQLNonTransientConnectionException) {
            return false;
        }
        String sqlState = ((SQLException) ex).getSQLState();
        return sqlState == null || !(sqlState.startsWith("08") || sqlState.startsWith("40") || sqlState.startsWith("HYT")
                || "HY008".equals(sqlState) || "57014".equals(sqlState));
    }

    /**
     * 列值的读取方式
     *
     * @param jdbcUrl 连接串；为 null 时只识别 Oracle 带时区的列（列类型是 Oracle 驱动专有的）
     */
    private static byte getValueKind(ResultSetMetaData metaData, int index, String jdbcUrl) throws SQLException {
        int columnType = metaData.getColumnType(index);
        if (columnType == ORACLE_TIMESTAMPTZ || columnType == ORACLE_TIMESTAMPLTZ) {
            return VALUE_ORACLE_TIME_ZONE;
        }
        if (jdbcUrl == null) {
            return VALUE_OBJECT;
        }
        if (columnType == SQL_SERVER_DATETIMEOFFSET && StrUtil.startWithIgnoreCase(jdbcUrl, "jdbc:sqlserver:")) {
            return VALUE_OFFSET_DATE_TIME;
        }
        // 只对 Types.TIMESTAMP 的列查类型名：Types.DATE 的列（如 Oracle mapDateToTimestamp=false 时的 DATE）保持只输出日期；
        // 也不对每一列都调 getColumnTypeName（PostgreSQL 驱动遇到非内置类型要查 pg_catalog）
        if (columnType != Types.TIMESTAMP) {
            return VALUE_OBJECT;
        }
        for (Map.Entry<String, List<String>> entry : LOCAL_DATE_TIME_TYPE_NAMES.entrySet()) {
            if (StrUtil.startWithIgnoreCase(jdbcUrl, entry.getKey())) {
                String typeName = metaData.getColumnTypeName(index);
                return CollUtil.contains(entry.getValue(), name -> name.equalsIgnoreCase(typeName))
                        ? VALUE_LOCAL_DATE_TIME : VALUE_OBJECT;
            }
        }
        return VALUE_OBJECT;
    }

    /**
     * 处理结果值的类型
     *
     * 1. 移植自 AJ-Report：oracle.sql.TIMESTAMP 无法直接序列化，先转成时间
     * 2. 日期时间统一转成字符串，与 AJ-Report 接口的输出一致（它的 Jackson 配置是 date-format: yyyy-MM-dd HH:mm:ss，
     *    且不把日期写成时间戳）。宿主的 Jackson 会把日期时间写成毫秒数，不转换的话图表、表格、Excel 里显示的都是数字：
     *    java.sql.Date → yyyy-MM-dd；java.sql.Time → HH:mm:ss；Timestamp、java.util.Date → yyyy-MM-dd HH:mm:ss，
     *    按 GMT+8 显示（同它的 time-zone: GMT+8，不随 JVM 时区变化）；
     *    LocalDateTime → yyyy-MM-ddTHH:mm:ss；LocalDate → yyyy-MM-dd；LocalTime → HH:mm:ss；带时区的 → ISO 8601。
     *    按 GMT+8 显示只对绝对时刻成立；SQL Server、Oracle、PostgreSQL 无时区的日期时间列在 {@link #readValue} 按墙上时间转好，不到这里
     */
    public static Object dealResult(Object result) {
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
            log.debug("[setReadOnlyQuietly][驱动不支持只读连接，原因({})]", ex.getMessage());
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
            log.warn("[resetMysqlSelectLimit][复原 SQL_SELECT_LIMIT 失败({})]", ex.getMessage());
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
            log.debug("[rollbackAndClose][回滚失败({})]", ex.getMessage());
        }
        // 2. 关闭即归还连接池
        try {
            connection.close();
        } catch (SQLException ex) {
            log.debug("[rollbackAndClose][关闭连接失败({})]", ex.getMessage());
        }
    }

    /**
     * 错误信息：只取最内层异常的消息，去掉换行并限长，不带堆栈
     */
    public static String brief(Throwable ex) {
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
     * 连接用的 JDBC URL：只校验非空；首尾空白已由 {@link AjJdbcConnectionConfig#of} 去掉
     */
    private static String buildJdbcUrl(AjJdbcConnectionConfig config) {
        if (StrUtil.isBlank(config.getJdbcUrl())) {
            throw exception(AJ_PARAM_REQUIRED, "jdbcUrl");
        }
        return config.getJdbcUrl();
    }

    /**
     * 连接池及其连接配置的指纹
     */
    @Getter
    @RequiredArgsConstructor
    private static final class PoolHolder {

        /**
         * 连接配置的 SHA-256 摘要，见 {@link AjJdbcManager#getPool}
         */
        private final String fingerprint;
        /**
         * 连接池
         */
        private final DruidDataSource dataSource;
        /**
         * 建立连接失败的原因：池因此销毁前设置，同时在等这个池的请求按它报错，见 {@link AjJdbcManager#query(Long, AjJdbcConnectionConfig, BoundSql, List)}
         */
        private final AtomicReference<String> failure = new AtomicReference<>();

        public String getFailure() {
            return failure.get();
        }

        /**
         * 记录建立连接失败的原因：只记第一次，并发失败时保留先记的
         */
        public void recordFailure(String reason) {
            failure.compareAndSet(null, reason);
        }

    }

}
