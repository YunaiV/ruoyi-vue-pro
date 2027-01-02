package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcManager;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.resolver.DefaultAddressResolverGroup;
import io.netty.util.HashedWheelTimer;
import io.netty.util.concurrent.DefaultThreadFactory;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.redisson.client.RedisClient;
import org.redisson.client.RedisClientConfig;
import org.redisson.client.RedisConnection;
import org.redisson.client.RedisException;
import org.redisson.client.RedisTimeoutException;
import org.redisson.client.codec.StringCodec;
import org.redisson.client.protocol.RedisCommand;
import org.redisson.client.protocol.RedisCommands;
import org.redisson.client.protocol.ScoredEntry;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ-Report Redis 数据源的连接与查询，参考 AJ-Report 上游 PR !107、!125 的思路重新实现
 * （上游用 Jedis，这里复用宿主 yudao-spring-boot-starter-redis 已带的 Redisson，只用它的低层 {@link RedisClient}）
 *
 * 1. 只读：按查询配置的 dataType 执行固定的读命令，不接受命令名，不能执行任意命令；不支持集群、哨兵和 WebSocket 推送
 * 2. 每次请求按该数据源的配置创建一个 RedisClient、一个连接，用完关闭：不用宿主的 RedissonClient 和缓存连接，
 *    不建连接池，不同租户、数据源之间不共用会话和凭据；只共用 2 个 Netty 线程、定时器等（不含任何连接信息），应用关闭时释放
 * 3. 查询配置见 {@link #parseQuery}，返回行格式见 {@link #query}
 * 4. 用到的命令（便于给只读账号配置 ACL）：建立连接时，配置了口令发 AUTH（无需授权），库编号不为 0 时发 SELECT；
 *    测试连接发 PING；查询按类型发 GET，LLEN、LRANGE，HGET 或 HLEN、HGETALL，SCARD、SMEMBERS，ZCARD、ZRANGE 或 ZREVRANGE。
 *    不发 HELLO、CLIENT、INFO 等其他命令，例如：ACL SETUSER reader on >口令 ~report:* -@all +ping +select +get +llen +lrange
 *    +hget +hlen +hgetall +scard +smembers +zcard +zrange +zrevrange
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjRedisExecutor implements AjDataSourceExecutor {

    /**
     * 建立连接、执行命令的默认超时时间，单位：毫秒；配置了 query-timeout-seconds 时命令超时取配置
     */
    static final int TIMEOUT_MS = 10_000;

    /**
     * 查询配置的键：数据类型
     */
    static final String QUERY_KEY_DATA_TYPE = "dataType";
    /**
     * 查询配置的键：key
     */
    static final String QUERY_KEY_KEY = "key";
    /**
     * 查询配置的键：哈希的字段，可选
     */
    static final String QUERY_KEY_FIELD = "field";
    /**
     * 查询配置的键：有序集合是否按分数从高到低，可选
     */
    static final String QUERY_KEY_REVERSE = "reverse";
    /**
     * 查询配置允许的全部键
     */
    private static final Set<String> QUERY_KEYS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            QUERY_KEY_DATA_TYPE, QUERY_KEY_KEY, QUERY_KEY_FIELD, QUERY_KEY_REVERSE)));

    /**
     * 数据类型：string
     */
    static final String DATA_TYPE_STRING = "string";
    /**
     * 数据类型：list
     */
    static final String DATA_TYPE_LIST = "list";
    /**
     * 数据类型：hash
     */
    static final String DATA_TYPE_HASH = "hash";
    /**
     * 数据类型：set
     */
    static final String DATA_TYPE_SET = "set";
    /**
     * 数据类型：zset
     */
    static final String DATA_TYPE_ZSET = "zset";
    /**
     * 支持的全部数据类型
     */
    private static final Set<String> DATA_TYPES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            DATA_TYPE_STRING, DATA_TYPE_LIST, DATA_TYPE_HASH, DATA_TYPE_SET, DATA_TYPE_ZSET)));

    /**
     * 返回行的字段：值（不是 JSON 对象时）
     */
    static final String ROW_VALUE = "value";
    /**
     * 返回行的字段：哈希的字段名
     */
    static final String ROW_FIELD = "field";
    /**
     * 返回行的字段：有序集合的分数
     */
    static final String ROW_SCORE = "score";

    /**
     * 参数占位符：${参数名}
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    /**
     * 报表配置
     */
    private final AjReportProperties properties;

    // 共用的 Netty 线程、回调线程、超时定时器：每次请求的 RedisClient 关闭时不会释放它们（不传时 Redisson 每个客户端各建一套）
    private final EventLoopGroup eventLoopGroup = new MultiThreadIoEventLoopGroup(2,
            new DefaultThreadFactory("aj-redis-io", true), NioIoHandler.newFactory());
    /**
     * 共用的回调线程池
     */
    private final ExecutorService executor = Executors.newFixedThreadPool(2, new DefaultThreadFactory("aj-redis-executor", true));
    /**
     * 共用的超时定时器
     */
    private final HashedWheelTimer timer = new HashedWheelTimer(new DefaultThreadFactory("aj-redis-timer", true));

    public AjRedisExecutor(AjReportProperties properties) {
        this.properties = properties;
    }

    @PreDestroy
    public void destroy() {
        eventLoopGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS);
        executor.shutdown();
        timer.stop();
    }

    @Override
    public AjDataSourceTypeEnum.Family getFamily() {
        return AjDataSourceTypeEnum.Family.REDIS;
    }

    /**
     * 校验连接配置：规则见 {@link AjRedisConnectionConfig#of}
     */
    @Override
    public void validateConfig(AjDataSourceTypeEnum type, JSONObject config) {
        AjRedisConnectionConfig.of(config);
    }

    @Override
    public void testConnection(AjDataSourceTypeEnum type, JSONObject config) {
        testConnection(AjRedisConnectionConfig.of(config));
    }

    /**
     * 测试连接：连接（含认证、选库）后执行 PING
     *
     * @param config 连接配置
     */
    public void testConnection(AjRedisConnectionConfig config) {
        execute(config, connection -> sync(connection, RedisCommands.PING));
    }

    /**
     * 执行数据集的查询：连接配置按 {@link AjRedisConnectionConfig#of} 转换并校验；分页参数按 {@link AjDataSourceQuery#buildPageParam} 解析
     */
    @Override
    public PageResult<JSONObject> query(Long dataSourceId, AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query) {
        AjRedisConnectionConfig connectionConfig = AjRedisConnectionConfig.of(config);
        return query(connectionConfig, query.getQuery(), query.getParams(), query.buildPageParam(properties.getSql().getMaxRows()));
    }

    /**
     * 执行查询，返回行格式：
     *
     * 1. 每个值（字符串的值、列表元素、哈希的字段值、集合成员、有序集合成员）一行：值是 JSON 对象时取它的字段（同上游），
     *    否则为 {"value": 值}。字符串的值是 JSON 数组时每个元素一行（同上游），元素不是对象时为 {"value": 元素}
     * 2. 哈希的行加 field（字段名），有序集合的行加 score（分数）；JSON 对象里有同名字段时以 JSON 对象为准
     * 3. 顺序：列表按下标，有序集合按分数（reverse 为 true 时从高到低），哈希按字段名、集合按成员的字典序
     * 4. key 不存在、哈希没有该字段时没有数据行（空列表，total 为 0），不返回 null 行；类型与 dataType 不符时报执行失败
     * 5. 分页：列表、有序集合按下标取（LRANGE、ZRANGE），total 为长度；哈希、集合、字符串在内存里排序后截取，total 为行数。
     *    不分页时按 yudao.report.ajreport.sql.max-rows 限制行数；哈希、集合分页时元素数同样不能超过 max-rows
     *
     * @param config 连接配置
     * @param query  查询配置 JSON，见 {@link #parseQuery}
     * @param params 查询参数
     * @param page   分页；为 null 时不分页
     * @return 数据
     */
    public PageResult<JSONObject> query(AjRedisConnectionConfig config, String query, Map<String, Object> params, PageParam page) {
        // 1. 解析查询配置，绑定参数
        JSONObject queryObject = parseQuery(query);
        String dataType = queryObject.getString(QUERY_KEY_DATA_TYPE);
        String key = bindParams(queryObject.getString(QUERY_KEY_KEY), params);
        String field = queryObject.containsKey(QUERY_KEY_FIELD) ? bindParams(queryObject.getString(QUERY_KEY_FIELD), params) : null;
        boolean reverse = Boolean.TRUE.equals(queryObject.getBoolean(QUERY_KEY_REVERSE));

        // 2. 按数据类型执行固定的读命令
        int maxRows = properties.getSql().getMaxRows();
        return execute(config, connection -> {
            switch (dataType) {
                case DATA_TYPE_STRING:
                    return slice(parseStringValue(sync(connection, RedisCommands.GET, key)), page, maxRows);
                case DATA_TYPE_LIST:
                    return queryList(connection, key, page, maxRows);
                case DATA_TYPE_HASH:
                    return queryHash(connection, key, field, page, maxRows);
                case DATA_TYPE_SET:
                    return querySet(connection, key, page, maxRows);
                default:
                    return queryZset(connection, key, reverse, page, maxRows);
            }
        });
    }

    private static PageResult<JSONObject> queryList(RedisConnection connection, String key, PageParam page, int maxRows) {
        Integer size = sync(connection, RedisCommands.LLEN_INT, key);
        long[] range = buildRange(size, page, maxRows);
        PageResult<JSONObject> result = new PageResult<>(new ArrayList<>(), range[0]);
        if (range[1] <= range[2]) {
            List<Object> values = sync(connection, RedisCommands.LRANGE, key, range[1], range[2]);
            values.forEach(value -> result.getList().add(buildRow(null, null, (String) value)));
        }
        return result;
    }

    private static PageResult<JSONObject> queryZset(RedisConnection connection, String key, boolean reverse,
                                                    PageParam page, int maxRows) {
        Long size = sync(connection, RedisCommands.ZCARD, key);
        long[] range = buildRange(size, page, maxRows);
        PageResult<JSONObject> result = new PageResult<>(new ArrayList<>(), range[0]);
        if (range[1] <= range[2]) {
            List<ScoredEntry<Object>> values = sync(connection, reverse ? RedisCommands.ZREVRANGE_ENTRY : RedisCommands.ZRANGE_ENTRY,
                    key, range[1], range[2], "WITHSCORES");
            values.forEach(value -> result.getList().add(buildRow(null, value.getScore(), (String) value.getValue())));
        }
        return result;
    }

    private static PageResult<JSONObject> queryHash(RedisConnection connection, String key, String field,
                                                    PageParam page, int maxRows) {
        // 指定字段：HGET
        List<JSONObject> rows = new ArrayList<>();
        if (field != null) {
            String value = sync(connection, RedisCommands.HGET, key, field);
            if (value != null) {
                rows.add(buildRow(field, null, value));
            }
            return slice(rows, page, maxRows);
        }
        // 全部字段：HGETALL，按字段名排序
        Long size = sync(connection, RedisCommands.HLEN_LONG, key);
        validateSize(size, maxRows);
        Map<Object, Object> values = sync(connection, RedisCommands.HGETALL, key);
        Map<String, String> sorted = new TreeMap<>();
        values.forEach((name, value) -> sorted.put((String) name, (String) value));
        sorted.forEach((name, value) -> rows.add(buildRow(name, null, value)));
        return slice(rows, page, maxRows);
    }

    private static PageResult<JSONObject> querySet(RedisConnection connection, String key, PageParam page, int maxRows) {
        Long size = sync(connection, RedisCommands.SCARD, key);
        validateSize(size, maxRows);
        Set<Object> values = sync(connection, RedisCommands.SMEMBERS, key);
        Set<String> sorted = new TreeSet<>();
        values.forEach(value -> sorted.add((String) value));
        List<JSONObject> rows = new ArrayList<>();
        sorted.forEach(value -> rows.add(buildRow(null, null, value)));
        return slice(rows, page, maxRows);
    }

    /**
     * 列表、有序集合的取数范围
     *
     * @param size 长度
     * @return [总数, 起始下标, 结束下标]；结束下标小于起始下标时不取
     */
    private static long[] buildRange(long size, PageParam page, int maxRows) {
        if (page == null) {
            validateSize(size, maxRows);
            return new long[]{size, 0, size - 1};
        }
        long start = (page.getPageNo() - 1L) * page.getPageSize();
        return new long[]{size, start, Math.min(start + page.getPageSize(), size) - 1};
    }

    private static void validateSize(long size, int maxRows) {
        if (maxRows > 0 && size > maxRows) {
            throw exception(AJ_DATA_SOURCE_ROWS_EXCEED, maxRows);
        }
    }

    /**
     * 在内存里分页：total 为全部行数；不分页时校验行数上限
     */
    private static PageResult<JSONObject> slice(List<JSONObject> rows, PageParam page, int maxRows) {
        if (page == null) {
            validateSize(rows.size(), maxRows);
            return new PageResult<>(rows, (long) rows.size());
        }
        long start = (page.getPageNo() - 1L) * page.getPageSize();
        if (start >= rows.size()) {
            return new PageResult<>(new ArrayList<>(), (long) rows.size());
        }
        int end = (int) Math.min(start + page.getPageSize(), rows.size());
        return new PageResult<>(new ArrayList<>(rows.subList((int) start, end)), (long) rows.size());
    }

    /**
     * 字符串的值：JSON 数组每个元素一行，其余同 {@link #buildRow}；key 不存在时没有数据行
     */
    static List<JSONObject> parseStringValue(String value) {
        List<JSONObject> rows = new ArrayList<>();
        if (value == null) {
            return rows;
        }
        String text = value.trim();
        if (text.startsWith("[") && text.endsWith("]")) {
            JSONArray array = parseJsonArray(text);
            if (array != null) {
                for (Object item : array) {
                    if (item instanceof JSONObject) {
                        rows.add((JSONObject) item);
                    } else {
                        JSONObject row = new JSONObject();
                        row.put(ROW_VALUE, item);
                        rows.add(row);
                    }
                }
                return rows;
            }
        }
        rows.add(buildRow(null, null, value));
        return rows;
    }

    /**
     * 一个值的数据行：先写 field、score（有时），再写值——JSON 对象取它的字段（同名字段以 JSON 对象为准），否则写入 value
     */
    static JSONObject buildRow(String field, Double score, String value) {
        JSONObject row = new JSONObject();
        if (field != null) {
            row.put(ROW_FIELD, field);
        }
        if (score != null) {
            row.put(ROW_SCORE, score);
        }
        JSONObject object = parseJsonObject(value);
        if (object != null) {
            row.putAll(object);
        } else {
            row.put(ROW_VALUE, value);
        }
        return row;
    }

    private static JSONObject parseJsonObject(String value) {
        String text = StrUtil.trim(value);
        if (text == null || !text.startsWith("{") || !text.endsWith("}")) {
            return null;
        }
        try {
            // 同 fastjson 1.x API 的宽松解析：键可以不带引号，见 parseQuery
            return JSON.parseObject(text, JSONReader.Feature.AllowUnQuotedFieldNames);
        } catch (RuntimeException ex) { // 不是合法的 JSON，按普通文本
            return null;
        }
    }

    private static JSONArray parseJsonArray(String text) {
        try {
            return JSON.parseArray(text, JSONReader.Feature.AllowUnQuotedFieldNames);
        } catch (RuntimeException ex) { // 不是合法的 JSON，按普通文本
            return null;
        }
    }

    // ========== 查询配置 ==========

    /**
     * 解析查询配置：JSON 对象，例如 {"dataType": "hash", "key": "report:sales:${month}", "field": "total"}
     *
     * 1. dataType 必填：string、list、hash、set、zset
     * 2. key 必填，可以含 ${参数}；field 只用于 hash，可选，可以含 ${参数}；reverse 只用于 zset，可选的布尔
     * 3. 只允许以上键，出现其他键（如 command）直接报错
     *
     * @param query 查询配置
     * @return 查询配置，参数尚未绑定
     */
    static JSONObject parseQuery(String query) {
        // 1. 解析 JSON 对象
        if (StrUtil.isBlank(query)) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "查询配置不能为空");
        }
        JSONObject object;
        try {
            // 同迁移前 fastjson 1.x API 的宽松解析：键可以不带引号、可以用单引号，如 {dataType:'string',key:'sku'}；
            // Fastjson2 默认不允许不带引号的键，这里显式开启，只作用于本次解析
            object = JSON.parseObject(query, JSONReader.Feature.AllowUnQuotedFieldNames);
        } catch (RuntimeException ex) {
            object = null;
        }
        if (object == null) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "不是合法的 JSON 对象");
        }
        // 2. 只允许约定的键
        for (String key : object.keySet()) {
            if (!QUERY_KEYS.contains(key)) {
                throw exception(AJ_DATA_SET_QUERY_INVALID, "不支持 " + key + "，只支持 " + String.join("、", QUERY_KEYS));
            }
        }
        // 3. 各键的取值
        String dataType = object.getString(QUERY_KEY_DATA_TYPE);
        if (!DATA_TYPES.contains(dataType)) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "dataType 只支持 " + String.join("、", DATA_TYPES));
        }
        if (!(object.get(QUERY_KEY_KEY) instanceof String) || StrUtil.isEmpty(object.getString(QUERY_KEY_KEY))) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "key 必须是非空字符串");
        }
        if (object.containsKey(QUERY_KEY_FIELD)
                && (!DATA_TYPE_HASH.equals(dataType) || !(object.get(QUERY_KEY_FIELD) instanceof String))) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "field 只用于 hash，且必须是字符串");
        }
        if (object.containsKey(QUERY_KEY_REVERSE)
                && (!DATA_TYPE_ZSET.equals(dataType) || !(object.get(QUERY_KEY_REVERSE) instanceof Boolean))) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "reverse 只用于 zset，且必须是 true 或 false");
        }
        return object;
    }

    /**
     * 绑定参数：key、field 里的 ${参数} 按文本替换（参数不存在时为 "null"，同 HTTP 数据集），
     * 结果只作为命令的一个参数发送，不改变命令；参数值只能是数字、文本或布尔
     */
    static String bindParams(String text, Map<String, Object> params) {
        if (text == null || !text.contains("${")) {
            return text;
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            Object value = params != null ? params.get(matcher.group(1)) : null;
            if (value != null && !(value instanceof String) && !(value instanceof Number) && !(value instanceof Boolean)) {
                throw exception(AJ_DATA_SET_QUERY_INVALID, "参数 " + matcher.group(1) + " 只能是数字、文本或布尔");
            }
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(String.valueOf(value)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    // ========== 连接 ==========

    /**
     * 建立连接执行命令，结束后关闭连接和客户端
     */
    private <T> T execute(AjRedisConnectionConfig config, Function<RedisConnection, T> function) {
        RedisClient client = RedisClient.create(buildRedisClientConfig(config, properties.getSql().getQueryTimeoutSeconds())
                .setGroup(eventLoopGroup).setExecutor(executor).setTimer(timer)
                // 用 JDK 解析主机名：不传时 Redisson 自建 DNS 解析器，并会引用宿主未带的 netty kqueue 类而报 NoClassDefFoundError
                .setResolverGroup(DefaultAddressResolverGroup.INSTANCE));
        try {
            // 1. 建立连接：连接、认证、选库失败都算连接失败
            RedisConnection connection;
            try {
                connection = client.connect();
            } catch (RedisException ex) {
                log.warn("[execute][Redis({}) 连接失败，原因({})]", config, AjJdbcManager.brief(ex));
                throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, AjJdbcManager.brief(ex));
            }
            // 2. 执行命令
            try {
                return function.apply(connection);
            } catch (RedisTimeoutException ex) {
                int timeoutSeconds = properties.getSql().getQueryTimeoutSeconds();
                if (timeoutSeconds > 0) {
                    throw exception(AJ_DATA_SOURCE_QUERY_TIMEOUT, timeoutSeconds);
                }
                throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, AjJdbcManager.brief(ex));
            } catch (RedisException ex) {
                log.warn("[execute][Redis({}) 执行失败，原因({})]", config, AjJdbcManager.brief(ex));
                throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, AjJdbcManager.brief(ex));
            }
        } finally {
            // 关闭本次的连接；共用的线程、定时器不会随之释放
            client.shutdown();
        }
    }

    /**
     * 执行一条固定的读命令，按字符串编解码
     */
    private static <R> R sync(RedisConnection connection, RedisCommand<?> command, Object... params) {
        return connection.sync(StringCodec.INSTANCE, command, params);
    }

    /**
     * 连接配置：主机、端口、库编号、SSL（校验证书和主机名）、超时；有用户名时按 ACL 认证（AUTH 用户名 口令），
     * 否则只有口令时按口令认证。其余握手项保持 Redisson 默认关闭：不发 HELLO、CLIENT SETNAME、READONLY、定时 PING
     */
    static RedisClientConfig buildRedisClientConfig(AjRedisConnectionConfig config, int queryTimeoutSeconds) {
        RedisClientConfig clientConfig = new RedisClientConfig()
                .setAddress((Boolean.TRUE.equals(config.getSsl()) ? "rediss://" : "redis://") + config.getHost() + ":" + config.getPort())
                .setDatabase(config.getDatabase())
                .setConnectTimeout(TIMEOUT_MS)
                .setCommandTimeout(queryTimeoutSeconds > 0 ? queryTimeoutSeconds * 1000 : TIMEOUT_MS);
        if (StrUtil.isNotEmpty(config.getUsername())) {
            clientConfig.setUsername(config.getUsername()).setPassword(StrUtil.nullToEmpty(config.getPassword()));
        } else if (StrUtil.isNotEmpty(config.getPassword())) {
            clientConfig.setPassword(config.getPassword());
        }
        return clientConfig;
    }

}
