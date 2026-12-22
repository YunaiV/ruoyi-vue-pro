package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.net.URLDecoder;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcManager;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCredential;
import com.mongodb.MongoException;
import com.mongodb.MongoExecutionTimeoutException;
import com.mongodb.MongoSecurityException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.model.CountOptions;
import lombok.extern.slf4j.Slf4j;
import org.bson.BsonTimestamp;
import org.bson.BsonUndefined;
import org.bson.Document;
import org.bson.json.JsonParseException;
import org.bson.types.Binary;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_CONNECT_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DATABASE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor.requireKey;

/**
 * AJ-Report MongoDB 数据源的连接与查询，参考 AJ-Report 上游 PR !63 的思路重新实现
 *
 * 1. 只读：只执行 find（可带 filter、projection、sort、limit）、countDocuments，以及测试连接的 ping；
 *    不支持 runCommand、聚合、脚本和任何写操作（上游 !63 直接执行 runCommand，可以写库）
 * 2. 查询配置是 JSON 对象，见 {@link #parseQuery}；filter 等里禁止 $where、$function、$accumulator 这类服务端脚本
 * 3. 参数：字符串值整体是 ${参数} 时按参数值的类型绑定（数字、文本、布尔、null 及其数组），不改变查询结构；
 *    与其他文字混写时按文本替换进这个字符串。参数值不能是对象，避免传入 {"$ne": null} 这类操作符
 * 4. 每次请求创建一个 MongoClient，用完关闭：不缓存连接，不同租户、数据源之间不共用会话和凭据
 * 5. 结果每个文档一行，值转换见 {@link #convertValue}
 * 6. MongoDB 驱动（mongodb-driver-sync）是可选依赖：没有驱动时不创建本 Bean，选择 MongoDB 数据源时报 {@link #DRIVER_MISSING_MESSAGE}；
 *    其他类只经 {@link AjDataSourceExecutor} 调用本类，方法签名里不出现驱动的类型，没有驱动时也能正常加载
 *
 * @author 芋道源码
 */
@Slf4j
@Component
@ConditionalOnClass(name = "com.mongodb.client.MongoClient") // 目的：按需启用 MongoDB 数据源，没有驱动时其他功能正常启动
public class AjMongoExecutor implements AjDataSourceExecutor {

    /**
     * 没有安装 MongoDB 驱动时的提示
     */
    public static final String DRIVER_MISSING_MESSAGE = "未安装 MongoDB 驱动 mongodb-driver-sync，请联系管理员把驱动加入类路径";

    /**
     * 建立连接、选择服务器的超时时间，单位：毫秒
     */
    static final int CONNECT_TIMEOUT_MS = 10_000;

    /**
     * 查询配置的键：集合
     */
    static final String QUERY_KEY_COLLECTION = "collection";
    /**
     * 查询配置的键：过滤条件
     */
    static final String QUERY_KEY_FILTER = "filter";
    /**
     * 查询配置的键：返回字段
     */
    static final String QUERY_KEY_PROJECTION = "projection";
    /**
     * 查询配置的键：排序
     */
    static final String QUERY_KEY_SORT = "sort";
    /**
     * 查询配置的键：最多返回的条数
     */
    static final String QUERY_KEY_LIMIT = "limit";
    /**
     * 查询配置允许的键：出现其他键（如 pipeline、command）直接报错，不静默忽略
     */
    private static final Set<String> QUERY_KEYS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            QUERY_KEY_COLLECTION, QUERY_KEY_FILTER, QUERY_KEY_PROJECTION, QUERY_KEY_SORT, QUERY_KEY_LIMIT)));
    /**
     * 禁止的操作符：在服务端执行 JavaScript
     */
    private static final Set<String> FORBIDDEN_OPERATORS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "$where", "$function", "$accumulator")));

    /**
     * 整体是一个参数占位符的字符串：${参数名}
     */
    private static final Pattern WHOLE_PLACEHOLDER = Pattern.compile("^\\$\\{([^}]+)}$");
    /**
     * 参数占位符：${参数名}
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");
    /**
     * 连接地址里的 authSource 参数
     */
    private static final Pattern AUTH_SOURCE = Pattern.compile("[?&]authSource=([^&]*)", Pattern.CASE_INSENSITIVE);
    /**
     * 认证库的默认值，同 MongoDB 驱动
     */
    private static final String DEFAULT_AUTH_SOURCE = "admin";

    /**
     * 报表配置
     */
    private final AjReportProperties properties;

    public AjMongoExecutor(AjReportProperties properties) {
        this.properties = properties;
    }

    @Override
    public AjDataSourceTypeEnum.Family getFamily() {
        return AjDataSourceTypeEnum.Family.MONGODB;
    }

    /**
     * 校验连接配置：连接地址、数据库必填，连接地址的规则见 {@link #parseConnectUrl}（不能带用户名、口令）
     */
    @Override
    public void validateConfig(AjDataSourceTypeEnum type, JSONObject config) {
        requireKey(config, CONFIG_KEY_CONNECT_URL);
        requireKey(config, CONFIG_KEY_DATABASE);
        parseConnectUrl(config.getString(CONFIG_KEY_CONNECT_URL));
    }

    @Override
    public void testConnection(AjDataSourceTypeEnum type, JSONObject config) {
        testConnection(AjMongoConnectionConfig.of(config));
    }

    /**
     * 测试连接：连上后对配置的数据库执行 ping
     *
     * @param config 连接配置
     */
    public void testConnection(AjMongoConnectionConfig config) {
        try (MongoClient client = MongoClients.create(buildSettings(config))) {
            client.getDatabase(config.getDatabase()).runCommand(new Document("ping", 1));
        } catch (MongoException | IllegalArgumentException ex) {
            log.warn("[testConnection][MongoDB({}) 测试连接失败，原因({})]", config, AjJdbcManager.brief(ex));
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, AjJdbcManager.brief(ex));
        }
    }

    /**
     * 执行数据集的查询：连接配置原样转换，不校验；分页参数按 {@link AjDataSourceQuery#buildPageParam} 解析
     */
    @Override
    public PageResult<JSONObject> query(Long dataSourceId, AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query) {
        AjMongoConnectionConfig connectionConfig = AjMongoConnectionConfig.of(config);
        return query(connectionConfig, query.getQuery(), query.getParams(), query.buildPageParam(properties.getSql().getMaxRows()));
    }

    /**
     * 执行查询
     *
     * @param config 连接配置
     * @param query  查询配置 JSON，见 {@link #parseQuery}
     * @param params 查询参数
     * @param page   分页；为 null 时不分页，按 yudao.report.ajreport.sql.max-rows 限制行数
     * @return 数据：分页时 total 为总数（countDocuments，受 limit 限制）
     */
    public PageResult<JSONObject> query(AjMongoConnectionConfig config, String query, Map<String, Object> params, PageParam page) {
        // 1. 解析查询配置、绑定参数
        Document document = parseQuery(query);
        String collectionName = document.getString(QUERY_KEY_COLLECTION);
        Document filter = (Document) bindParams(getDocument(document, QUERY_KEY_FILTER), params);
        Document projection = (Document) bindParams(getDocument(document, QUERY_KEY_PROJECTION), params);
        Document sort = (Document) bindParams(getDocument(document, QUERY_KEY_SORT), params);
        Integer limit = getLimit(document);
        // 分页时没有排序则按 _id 升序，翻页结果稳定
        if (page != null && sort == null) {
            sort = new Document("_id", 1);
        }

        // 2. 查询：每次请求一个 MongoClient，用完关闭
        int maxRows = properties.getSql().getMaxRows();
        int timeoutSeconds = properties.getSql().getQueryTimeoutSeconds();
        try (MongoClient client = MongoClients.create(buildSettings(config))) {
            MongoCollection<Document> collection = client.getDatabase(config.getDatabase()).getCollection(collectionName);
            FindIterable<Document> find = collection.find(filter != null ? filter : new Document());
            if (projection != null) {
                find.projection(projection);
            }
            if (sort != null) {
                find.sort(sort);
            }
            if (timeoutSeconds > 0) {
                find.maxTime(timeoutSeconds, TimeUnit.SECONDS);
            }
            PageResult<JSONObject> result = PageResult.empty();
            if (page != null) {
                // 2.1 分页：先查总数，再 skip + limit；配置了 limit 时总数、取数都不超过 limit
                CountOptions countOptions = new CountOptions();
                if (limit != null) {
                    countOptions.limit(limit);
                }
                if (timeoutSeconds > 0) {
                    countOptions.maxTime(timeoutSeconds, TimeUnit.SECONDS);
                }
                result.setTotal(collection.countDocuments(filter != null ? filter : new Document(), countOptions));
                long skip = (page.getPageNo() - 1L) * page.getPageSize();
                long size = limit != null ? Math.min(page.getPageSize(), limit - skip) : page.getPageSize();
                if (skip > Integer.MAX_VALUE || size <= 0) {
                    result.setList(new ArrayList<>());
                    return result;
                }
                find.skip((int) skip).limit((int) size);
            } else if (maxRows > 0) {
                // 2.2 不分页：多取一行，用来判断是否超过行数上限
                find.limit(limit != null ? Math.min(limit, maxRows + 1) : maxRows + 1);
            } else if (limit != null) {
                find.limit(limit);
            }
            result.setList(readRows(find, page == null ? maxRows : 0));
            return result;
        } catch (MongoExecutionTimeoutException ex) {
            throw exception(AJ_DATA_SOURCE_QUERY_TIMEOUT, timeoutSeconds);
        } catch (MongoTimeoutException | MongoSecurityException ex) {
            log.warn("[query][MongoDB({}) 连接失败，原因({})]", config, AjJdbcManager.brief(ex));
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, AjJdbcManager.brief(ex));
        } catch (MongoException | IllegalArgumentException ex) {
            log.warn("[query][MongoDB({}) 查询失败，原因({})]", config, AjJdbcManager.brief(ex));
            throw exception(AJ_DATA_SOURCE_EXECUTE_FAILED, AjJdbcManager.brief(ex));
        }
    }

    private static List<JSONObject> readRows(FindIterable<Document> find, int maxRows) {
        List<JSONObject> rows = new ArrayList<>();
        try (MongoCursor<Document> cursor = find.iterator()) {
            while (cursor.hasNext()) {
                if (maxRows > 0 && rows.size() >= maxRows) {
                    throw exception(AJ_DATA_SOURCE_ROWS_EXCEED, maxRows);
                }
                rows.add((JSONObject) convertValue(cursor.next()));
            }
        }
        return rows;
    }

    // ========== 连接 ==========

    /**
     * 构建客户端配置：连接地址、超时，账号口令单独设置
     */
    static MongoClientSettings buildSettings(AjMongoConnectionConfig config) {
        ConnectionString connectionString = parseConnectUrl(config.getConnectUrl());
        if (StrUtil.isBlank(config.getDatabase())) {
            throw exception(AJ_PARAM_REQUIRED, "database");
        }
        MongoClientSettings.Builder builder = MongoClientSettings.builder()
                .applyConnectionString(connectionString)
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS))
                .applyToSocketSettings(socket -> socket.connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS));
        if (StrUtil.isNotEmpty(config.getUsername())) {
            builder.credential(MongoCredential.createCredential(config.getUsername(),
                    getAuthSource(config.getConnectUrl(), connectionString),
                    StrUtil.nullToEmpty(config.getPassword()).toCharArray()));
        }
        return builder.build();
    }

    /**
     * 校验并解析连接地址：mongodb:// 或 mongodb+srv:// 开头，不能带用户名、口令。
     * 解析失败时不返回驱动的原始消息，避免把连接地址的内容带进错误信息
     *
     * @param connectUrl 连接地址
     * @return 连接地址
     */
    static ConnectionString parseConnectUrl(String connectUrl) {
        String url = StrUtil.trim(connectUrl);
        if (StrUtil.isBlank(url)) {
            throw exception(AJ_PARAM_REQUIRED, "connectUrl");
        }
        if (!StrUtil.startWithAny(url, "mongodb://", "mongodb+srv://")) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "连接地址须以 mongodb:// 或 mongodb+srv:// 开头");
        }
        // 主机部分（scheme 之后、第一个 / 或 ? 之前）有 @ 即带了用户信息
        String hosts = StrUtil.subBefore(StrUtil.subBefore(StrUtil.subAfter(url, "://", false), "/", false), "?", false);
        if (hosts.contains("@")) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "连接地址不能带用户名、密码，请填写在用户名、密码中");
        }
        ConnectionString connectionString;
        try {
            connectionString = new ConnectionString(url);
        } catch (IllegalArgumentException ex) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "连接地址不是合法的 MongoDB 连接串");
        }
        if (connectionString.getUsername() != null || connectionString.getPassword() != null) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "连接地址不能带用户名、密码，请填写在用户名、密码中");
        }
        return connectionString;
    }

    /**
     * 认证库：连接地址的 authSource，其次是连接地址里的库名，都没有时为 admin（同驱动）
     */
    private static String getAuthSource(String connectUrl, ConnectionString connectionString) {
        Matcher matcher = AUTH_SOURCE.matcher(connectUrl);
        if (matcher.find() && StrUtil.isNotBlank(matcher.group(1))) {
            return URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8);
        }
        return StrUtil.blankToDefault(connectionString.getDatabase(), DEFAULT_AUTH_SOURCE);
    }

    // ========== 查询配置 ==========

    /**
     * 解析查询配置：JSON 对象（MongoDB Extended JSON，可写 {"$date": ...}、{"$oid": ...}），例如
     * {"collection": "orders", "filter": {"status": "${status}"}, "projection": {"_id": 0}, "sort": {"createTime": -1}, "limit": 100}
     *
     * 1. collection 必填，不能是 system. 开头的系统集合
     * 2. filter、projection、sort 可选，须是对象；limit 可选，须是正整数
     * 3. 只允许以上键；任意层级里出现 $where、$function、$accumulator 报错
     *
     * @param query 查询配置
     * @return 查询配置，参数尚未绑定
     */
    static Document parseQuery(String query) {
        // 1. 解析 JSON 对象
        if (StrUtil.isBlank(query)) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "查询配置不能为空");
        }
        Document document;
        try {
            document = Document.parse(query);
        } catch (JsonParseException | IllegalArgumentException ex) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "不是合法的 JSON 对象，参数占位符需写在引号里，如 \"${status}\"");
        }
        // 2. 只允许约定的键
        for (String key : document.keySet()) {
            if (!QUERY_KEYS.contains(key)) {
                throw exception(AJ_DATA_SET_QUERY_INVALID, "不支持 " + key + "，只支持 " + String.join("、", QUERY_KEYS));
            }
        }
        // 3. 集合、各部分的类型
        Object collection = document.get(QUERY_KEY_COLLECTION);
        if (!(collection instanceof String) || StrUtil.isBlank((String) collection)) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "collection 必须是非空的集合名");
        }
        if (((String) collection).startsWith("system.")) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "不能查询 system. 开头的系统集合");
        }
        for (String key : Arrays.asList(QUERY_KEY_FILTER, QUERY_KEY_PROJECTION, QUERY_KEY_SORT)) {
            Object value = document.get(key);
            if (value != null && !(value instanceof Document)) {
                throw exception(AJ_DATA_SET_QUERY_INVALID, key + " 必须是 JSON 对象");
            }
            validateOperators(value);
        }
        getLimit(document);
        return document;
    }

    /**
     * 校验各层级的键：不能有执行 JavaScript 的操作符
     */
    private static void validateOperators(Object value) {
        if (value instanceof Document) {
            for (Map.Entry<String, Object> entry : ((Document) value).entrySet()) {
                if (FORBIDDEN_OPERATORS.contains(entry.getKey())) {
                    throw exception(AJ_DATA_SET_QUERY_INVALID, "不支持 " + entry.getKey());
                }
                validateOperators(entry.getValue());
            }
        } else if (value instanceof List) {
            ((List<?>) value).forEach(AjMongoExecutor::validateOperators);
        }
    }

    private static Document getDocument(Document document, String key) {
        return (Document) document.get(key);
    }

    private static Integer getLimit(Document document) {
        Object limit = document.get(QUERY_KEY_LIMIT);
        if (limit == null) {
            return null;
        }
        if (!(limit instanceof Integer) || (Integer) limit <= 0) {
            throw exception(AJ_DATA_SET_QUERY_INVALID, "limit 必须是正整数");
        }
        return (Integer) limit;
    }

    /**
     * 绑定参数：只替换字符串值，不替换键
     *
     * 1. 字符串整体是 ${参数}：替换为参数值本身，参数不存在时为 null；参数值只能是数字、文本、布尔或它们的数组
     * 2. 字符串里混有 ${参数}：按文本替换（参数值转字符串，不存在时为 "null"，同 HTTP 数据集），结果仍是一个字符串
     *
     * @param value  待绑定的值：Document、List 或单个值
     * @param params 查询参数
     * @return 绑定后的值，原值不变
     */
    static Object bindParams(Object value, Map<String, Object> params) {
        if (value instanceof Document) {
            Document result = new Document();
            ((Document) value).forEach((key, item) -> result.put(key, bindParams(item, params)));
            return result;
        }
        if (value instanceof List) {
            List<Object> result = new ArrayList<>();
            ((List<?>) value).forEach(item -> result.add(bindParams(item, params)));
            return result;
        }
        if (!(value instanceof String) || !((String) value).contains("${")) {
            return value;
        }
        // 整体是一个参数：按参数值的类型绑定
        String text = (String) value;
        Matcher whole = WHOLE_PLACEHOLDER.matcher(text);
        if (whole.matches()) {
            return toBsonValue(whole.group(1), params != null ? params.get(whole.group(1)) : null);
        }
        // 与其他文字混写：按文本替换，参数值里的 ${ 不再解析
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            Object param = toBsonValue(matcher.group(1), params != null ? params.get(matcher.group(1)) : null);
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(String.valueOf(param)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    /**
     * 参数值转 BSON 值：数字、文本、布尔、null 原样；集合转数组，元素同样只能是这几种
     */
    private static Object toBsonValue(String name, Object value) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Collection) {
            List<Object> list = new ArrayList<>();
            for (Object item : (Collection<?>) value) {
                if (item != null && !(item instanceof String) && !(item instanceof Number) && !(item instanceof Boolean)) {
                    throw exception(AJ_DATA_SET_QUERY_INVALID, "参数 " + name + " 的数组元素只能是数字、文本或布尔");
                }
                list.add(item);
            }
            return list;
        }
        throw exception(AJ_DATA_SET_QUERY_INVALID, "参数 " + name + " 只能是数字、文本、布尔或它们的数组");
    }

    // ========== 结果 ==========

    /**
     * BSON 值转 JSON 行的值
     *
     * 1. 文档 → JSON 对象，数组 → JSON 数组，逐层转换，字段顺序同文档
     * 2. ObjectId → 24 位十六进制字符串；日期 → yyyy-MM-dd HH:mm:ss（GMT+8，同关系型数据源）；Timestamp 按其秒数同日期
     * 3. Decimal128 → BigDecimal（NaN、Infinity 为字符串）；二进制 → Base64 字符串；undefined → null
     * 4. 字符串、数字、布尔原样；其余类型（如正则、JavaScript 代码、MinKey）转字符串
     */
    static Object convertValue(Object value) {
        if (value == null || value instanceof BsonUndefined) {
            return null;
        }
        if (value instanceof Document) {
            JSONObject object = new JSONObject();
            ((Document) value).forEach((key, item) -> object.put(key, convertValue(item)));
            return object;
        }
        if (value instanceof List) {
            JSONArray array = new JSONArray();
            ((List<?>) value).forEach(item -> array.add(convertValue(item)));
            return array;
        }
        if (value instanceof Decimal128) { // Decimal128 也是 Number，先于数字判断
            Decimal128 decimal = (Decimal128) value;
            return decimal.isNaN() || decimal.isInfinite() ? decimal.toString() : decimal.bigDecimalValue();
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof ObjectId) {
            return ((ObjectId) value).toHexString();
        }
        if (value instanceof Date) {
            return AjJdbcManager.dealResult(value);
        }
        if (value instanceof BsonTimestamp) {
            return AjJdbcManager.dealResult(new Date(((BsonTimestamp) value).getTime() * 1000L));
        }
        if (value instanceof Binary) {
            return Base64.encode(((Binary) value).getData());
        }
        return value.toString();
    }

}
