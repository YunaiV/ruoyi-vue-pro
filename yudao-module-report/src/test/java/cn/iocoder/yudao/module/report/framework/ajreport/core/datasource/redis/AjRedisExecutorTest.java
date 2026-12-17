package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.alibaba.fastjson2.JSONObject;
import io.netty.resolver.DefaultAddressResolverGroup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.client.RedisClient;
import org.redisson.client.RedisClientConfig;
import org.redisson.client.RedisConnection;
import org.redisson.client.codec.StringCodec;
import org.redisson.client.protocol.RedisCommand;
import org.redisson.client.protocol.RedisCommands;
import org.redisson.config.SslVerificationMode;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * {@link AjRedisExecutor} 的单元测试：查询配置校验、参数绑定、行格式、连接配置。
 * 另有 {@link RedisIntegrationTest} 连接真实 Redis，没有 AJ_IT_REDIS_HOST 环境变量时只跳过这一组
 *
 * @author 芋道源码
 */
public class AjRedisExecutorTest {

    private static Map<String, Object> params(Object... kv) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private static PageParam page(int pageNo, int pageSize) {
        PageParam page = new PageParam();
        page.setPageNo(pageNo);
        page.setPageSize(pageSize);
        return page;
    }

    // ========== 查询配置 ==========

    @Test
    public void testParseQuery_valid() {
        // 五种类型；hash 可带 field，zset 可带 reverse
        for (String dataType : Arrays.asList("string", "list", "hash", "set", "zset")) {
            assertEquals(dataType, AjRedisExecutor.parseQuery("{\"dataType\":\"" + dataType + "\",\"key\":\"k\"}").getString("dataType"));
        }
        assertEquals("f", AjRedisExecutor.parseQuery("{\"dataType\":\"hash\",\"key\":\"k\",\"field\":\"f\"}").getString("field"));
        assertTrue(AjRedisExecutor.parseQuery("{\"dataType\":\"zset\",\"key\":\"k\",\"reverse\":true}").getBoolean("reverse"));
    }

    @Test
    public void testParseQuery_lenientJson() {
        // 调用
        JSONObject query = AjRedisExecutor.parseQuery("{dataType:'hash',key:'sku',field:'f'}");
        // 断言：同迁移前 fastjson 1.x API 的宽松解析，键不带引号、单引号也可以
        assertEquals("{\"dataType\":\"hash\",\"key\":\"sku\",\"field\":\"f\"}", query.toJSONString());

        // 调用，并断言异常：宽松写法不放宽结构校验，未约定的键照样报错
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{dataType:'string',key:'k',command:'FLUSHALL'}"),
                AJ_DATA_SET_QUERY_INVALID);
    }

    @Test
    public void testParseQuery_invalid() {
        // 调用，并断言异常：非 JSON、传命令、未知类型、缺 key、key 不是字符串
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("GET k"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{\"dataType\":\"string\",\"key\":\"k\",\"command\":\"FLUSHALL\"}"),
                AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{\"dataType\":\"eval\",\"key\":\"k\"}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{\"dataType\":\"string\"}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{\"dataType\":\"string\",\"key\":1}"), AJ_DATA_SET_QUERY_INVALID);
        // 调用，并断言异常：field 只用于 hash、reverse 只用于 zset 且是布尔
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{\"dataType\":\"list\",\"key\":\"k\",\"field\":\"f\"}"),
                AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjRedisExecutor.parseQuery("{\"dataType\":\"zset\",\"key\":\"k\",\"reverse\":\"true\"}"),
                AJ_DATA_SET_QUERY_INVALID);
    }

    @Test
    public void testBindParams() {
        // 按文本替换为一个完整的参数；不存在的参数为 "null"；空格、换行原样保留在 key 里，不会变成第二条命令
        assertEquals("report:2026-11:7", AjRedisExecutor.bindParams("report:${month}:${id}", params("month", "2026-11", "id", 7)));
        assertEquals("k:null", AjRedisExecutor.bindParams("k:${none}", params()));
        assertEquals("k:a\r\nFLUSHALL", AjRedisExecutor.bindParams("k:${v}", params("v", "a\r\nFLUSHALL")));

        // 调用，并断言异常：参数值不能是对象、数组
        assertServiceExceptionCode(() -> AjRedisExecutor.bindParams("k:${v}", params("v", Collections.singletonList(1))),
                AJ_DATA_SET_QUERY_INVALID);
    }

    // ========== 行格式 ==========

    @Test
    public void testBuildRow() {
        // 普通文本为 {"value": 值}；JSON 对象取其字段；哈希、有序集合先写 field、score，JSON 对象的同名字段优先
        assertEquals("{\"value\":\"abc\"}", AjRedisExecutor.buildRow(null, null, "abc").toJSONString());
        assertEquals("{\"name\":\"a\",\"n\":1}", AjRedisExecutor.buildRow(null, null, " {\"name\":\"a\",\"n\":1} ").toJSONString());
        assertEquals("{\"field\":\"f1\",\"value\":\"{bad\"}", AjRedisExecutor.buildRow("f1", null, "{bad").toJSONString());
        assertEquals("{\"score\":2.5,\"value\":\"m\"}", AjRedisExecutor.buildRow(null, 2.5, "m").toJSONString());
        assertEquals("{\"field\":\"own\"}", AjRedisExecutor.buildRow("f1", null, "{\"field\":\"own\"}").toJSONString());
    }

    @Test
    public void testParseStringValue() {
        // key 不存在没有数据行；JSON 数组每个元素一行，非对象元素为 {"value": 元素}；其余一行
        assertTrue(AjRedisExecutor.parseStringValue(null).isEmpty());
        List<JSONObject> rows = AjRedisExecutor.parseStringValue("[{\"a\":1},2,\"x\"]");
        assertEquals(Arrays.asList("{\"a\":1}", "{\"value\":2}", "{\"value\":\"x\"}"),
                rows.stream().map(row -> row.toJSONString()).collect(Collectors.toList()));
        assertEquals("{\"value\":\"\"}", AjRedisExecutor.parseStringValue("").get(0).toJSONString());
        assertEquals("{\"value\":\"[not json\"}", AjRedisExecutor.parseStringValue("[not json").get(0).toJSONString());
    }

    @Test
    public void testParseValue_lenientJson() {
        // 值是键不带引号的对象、数组时，同迁移前 fastjson 1.x API 展开字段，不落入整段 value
        assertEquals("{\"sku\":\"A\"}", AjRedisExecutor.buildRow(null, null, "{sku:'A'}").toJSONString());
        assertEquals("{\"field\":\"f1\",\"sku\":\"A\"}", AjRedisExecutor.buildRow("f1", null, "{sku:'A'}").toJSONString());
        List<JSONObject> rows = AjRedisExecutor.parseStringValue("[{sku:'A'},{sku:'B',n:2},3]");
        assertEquals(Arrays.asList("{\"sku\":\"A\"}", "{\"sku\":\"B\",\"n\":2}", "{\"value\":3}"),
                rows.stream().map(row -> row.toJSONString()).collect(Collectors.toList()));

        // 调用
        JSONObject row = AjRedisExecutor.buildRow(null, null, "{amount:12345678901234567890.123456789,remark:null}");
        // 断言：高精度小数、值为 null 的字段原样保留
        assertEquals(new BigDecimal("12345678901234567890.123456789"), row.get("amount"));
        assertTrue(row.containsKey("remark") && row.get("remark") == null);
    }

    // ========== 连接配置 ==========

    @Test
    public void testBuildRedisClientConfig() {
        // 调用：有用户名时按 ACL 认证
        RedisClientConfig config = AjRedisExecutor.buildRedisClientConfig(new AjRedisConnectionConfig("h", 6380, 3, "reader", "p", true), 0);
        // 断言：主机、端口、SSL（默认校验证书和主机名）、库、超时、认证
        assertEquals("h", config.getAddress().getHost());
        assertEquals(6380, config.getAddress().getPort());
        assertTrue(config.getAddress().isSsl());
        assertEquals(SslVerificationMode.STRICT, config.getSslVerificationMode());
        assertEquals(3, config.getDatabase());
        assertEquals(10_000, config.getConnectTimeout());
        assertEquals(10_000, config.getCommandTimeout());
        assertEquals("reader", config.getUsername());
        assertEquals("p", config.getPassword());
        // 断言：握手只有 AUTH、SELECT，不发 HELLO、CLIENT SETNAME、READONLY、定时 PING，避免只读账号需要额外的 ACL
        assertNull(config.getClientName());
        assertFalse(config.isReadOnly());
        assertEquals(0, config.getPingConnectionInterval());
        assertTrue(config.getCapabilities().isEmpty());

        // 调用
        RedisClientConfig passwordOnly = AjRedisExecutor.buildRedisClientConfig(new AjRedisConnectionConfig("h", 6379, 0, "", "p", false), 5);
        // 断言：只有口令、配置了查询超时；都没有时不认证
        assertFalse(passwordOnly.getAddress().isSsl());
        assertNull(passwordOnly.getUsername());
        assertEquals("p", passwordOnly.getPassword());
        assertEquals(5_000, passwordOnly.getCommandTimeout());
        assertNull(AjRedisExecutor.buildRedisClientConfig(new AjRedisConnectionConfig("h", 6379, 0, null, null, false), 0).getPassword());
    }

    // ========== 真实 Redis ==========

    /**
     * 真实 Redis：五种类型的读取、分页、空值、类型不符、行数上限、错误口令。
     *
     * 需要显式提供一个可随意读写的 Redis 单实例，否则只跳过这一组：AJ_IT_REDIS_HOST、AJ_IT_REDIS_PORT（默认 6379），
     * 可选 AJ_IT_REDIS_PASSWORD；用例在 15 号库里写入随机前缀的 key，结束后删除。
     * 另可提供只读账号 AJ_IT_REDIS_READER_USERNAME、AJ_IT_REDIS_READER_PASSWORD，验证最小 ACL
     */
    @Nested
    @EnabledIfEnvironmentVariable(named = "AJ_IT_REDIS_HOST", matches = ".+")
    class RedisIntegrationTest {

        private final AjReportProperties properties = new AjReportProperties();
        private final AjRedisExecutor executor = new AjRedisExecutor(properties);
        private final AjRedisConnectionConfig config = new AjRedisConnectionConfig(System.getenv("AJ_IT_REDIS_HOST"),
                Integer.valueOf(StrUtil.blankToDefault(System.getenv("AJ_IT_REDIS_PORT"), "6379")), 15, null,
                System.getenv("AJ_IT_REDIS_PASSWORD"), false);
        private final String prefix = "aj_it:" + UUID.randomUUID() + ":";

        private RedisClient client;
        private RedisConnection connection;

        @BeforeEach
        public void setUp() {
            // 测试数据只经由测试自己的连接写入；执行器本身只读
            client = RedisClient.create(AjRedisExecutor.buildRedisClientConfig(config, 0)
                    .setResolverGroup(DefaultAddressResolverGroup.INSTANCE));
            connection = client.connect();
            write(RedisCommands.SET, prefix + "s", "[{\"name\":\"a\",\"n\":1},{\"name\":\"b\",\"n\":2}]");
            write(RedisCommands.RPUSH, prefix + "l", "x0", "{\"k\":\"x1\"}", "x2", "x3", "x4");
            write(RedisCommands.HSET, prefix + "h", "b", "2");
            write(RedisCommands.HSET, prefix + "h", "a", "{\"name\":\"甲\"}");
            write(RedisCommands.SADD, prefix + "set", "m3", "m1", "m2");
            write(RedisCommands.ZADD, prefix + "z", 3, "c", 1, "a", 2, "b");
        }

        @AfterEach
        public void tearDown() {
            write(RedisCommands.DEL, prefix + "s", prefix + "l", prefix + "h", prefix + "set", prefix + "z");
            client.shutdown();
            executor.destroy();
        }

        private void write(RedisCommand<?> command, Object... params) {
            connection.sync(StringCodec.INSTANCE, command, params);
        }

        private PageResult<JSONObject> query(String dataType, String key, String extra, PageParam page) {
            return query(config, dataType, key, extra, page);
        }

        private PageResult<JSONObject> query(AjRedisConnectionConfig config, String dataType, String key, String extra, PageParam page) {
            return executor.query(config, "{\"dataType\":\"" + dataType + "\",\"key\":\"" + key + "\"" + extra + "}", params("p", prefix), page);
        }

        private static List<String> json(PageResult<JSONObject> result) {
            return result.getList().stream().map(row -> row.toJSONString()).collect(Collectors.toList());
        }

        @Test
        public void testConnection() {
            executor.testConnection(config);
        }

        @Test
        public void testQuery_allTypes() {
            // 字符串的 JSON 数组每个元素一行；key 用参数拼接
            assertEquals(Arrays.asList("{\"name\":\"a\",\"n\":1}", "{\"name\":\"b\",\"n\":2}"), json(query("string", "${p}s", "", null)));
            // 列表按下标，第 2 页
            PageResult<JSONObject> list = query("list", "${p}l", "", page(2, 2));
            assertEquals(5L, list.getTotal());
            assertEquals(Arrays.asList("{\"value\":\"x2\"}", "{\"value\":\"x3\"}"), json(list));
            assertEquals("{\"k\":\"x1\"}", json(query("list", "${p}l", "", null)).get(1));
            // 哈希按字段名排序；指定字段
            assertEquals(Arrays.asList("{\"field\":\"a\",\"name\":\"甲\"}", "{\"field\":\"b\",\"value\":\"2\"}"), json(query("hash", "${p}h", "", null)));
            assertEquals(Collections.singletonList("{\"field\":\"b\",\"value\":\"2\"}"), json(query("hash", "${p}h", ",\"field\":\"b\"", null)));
            // 集合按成员排序
            assertEquals(Arrays.asList("{\"value\":\"m1\"}", "{\"value\":\"m2\"}", "{\"value\":\"m3\"}"), json(query("set", "${p}set", "", null)));
            // 有序集合按分数，reverse 从高到低，分页
            assertEquals(Arrays.asList("{\"score\":1.0,\"value\":\"a\"}", "{\"score\":2.0,\"value\":\"b\"}", "{\"score\":3.0,\"value\":\"c\"}"),
                    json(query("zset", "${p}z", "", null)));
            PageResult<JSONObject> zset = query("zset", "${p}z", ",\"reverse\":true", page(1, 2));
            assertEquals(3L, zset.getTotal());
            assertEquals(Arrays.asList("{\"score\":3.0,\"value\":\"c\"}", "{\"score\":2.0,\"value\":\"b\"}"), json(zset));
        }

        @Test
        public void testQuery_emptyWrongTypeAndMaxRows() {
            // key 不存在、哈希没有该字段时没有数据行，total 为 0
            for (String dataType : Arrays.asList("string", "list", "hash", "set", "zset")) {
                PageResult<JSONObject> result = query(dataType, "${p}none", "", null);
                assertTrue(result.getList().isEmpty(), dataType);
                assertEquals(0L, result.getTotal(), dataType);
            }
            assertTrue(query("hash", "${p}h", ",\"field\":\"zz\"", null).getList().isEmpty());

            // 调用，并断言异常：类型不符报执行失败；不分页时超过 max-rows 报错，分页取列表不受影响
            assertServiceExceptionCode(() -> query("list", "${p}s", "", null), AJ_DATA_SOURCE_EXECUTE_FAILED);
            // 断言
            properties.getSql().setMaxRows(4);
            assertServiceExceptionCode(() -> query("list", "${p}l", "", null), AJ_DATA_SOURCE_ROWS_EXCEED);
            assertEquals(1, query("list", "${p}l", "", page(3, 2)).getList().size());
        }

        @Test
        public void testQuery_readOnlyAcl() {
            // 准备参数：只读账号，ACL 只开 AjRedisExecutor 类注释里列出的命令；没有 AJ_IT_REDIS_READER_USERNAME 时跳过
            assumeTrue(StrUtil.isNotEmpty(System.getenv("AJ_IT_REDIS_READER_USERNAME")));
            AjRedisConnectionConfig reader = new AjRedisConnectionConfig(config.getHost(), config.getPort(), 15,
                    System.getenv("AJ_IT_REDIS_READER_USERNAME"), System.getenv("AJ_IT_REDIS_READER_PASSWORD"), false);

            // 调用
            executor.testConnection(reader);
            // 断言：认证、选库、PING 及五种类型的读命令都不会因 ACL 被拒
            assertEquals(2, query(reader, "string", "${p}s", "", null).getList().size());
            assertEquals(2, query(reader, "list", "${p}l", "", page(2, 2)).getList().size());
            assertEquals(2, query(reader, "hash", "${p}h", "", null).getList().size());
            assertEquals(1, query(reader, "hash", "${p}h", ",\"field\":\"b\"", null).getList().size());
            assertEquals(3, query(reader, "set", "${p}set", "", null).getList().size());
            assertEquals(3, query(reader, "zset", "${p}z", "", null).getList().size());
            assertEquals(2, query(reader, "zset", "${p}z", ",\"reverse\":true", page(1, 2)).getList().size());
        }

        @Test
        public void testConnection_wrongPassword() {
            // 调用，并断言异常：错误口令时连接失败（未设口令的实例同样拒绝 AUTH）
            AjRedisConnectionConfig wrong = new AjRedisConnectionConfig(config.getHost(), config.getPort(), 15, null, "wrong-" + UUID.randomUUID(), false);
            assertServiceExceptionCode(() -> executor.testConnection(wrong), AJ_DATA_SOURCE_CONNECTION_FAILED);
        }

    }

}
