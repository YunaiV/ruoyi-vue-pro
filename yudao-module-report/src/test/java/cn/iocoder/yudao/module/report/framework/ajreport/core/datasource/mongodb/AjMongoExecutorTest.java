package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.bson.types.Binary;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjMongoExecutor} 的单元测试：查询配置校验、参数绑定、BSON 值转换、连接地址校验。
 * 另有 {@link MongoIntegrationTest} 连接真实 MongoDB，没有 AJ_IT_MONGODB_URL 环境变量时只跳过这一组
 *
 * @author 芋道源码
 */
public class AjMongoExecutorTest {

    private static Map<String, Object> params(Object... kv) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    // ========== 查询配置 ==========

    @Test
    public void testParseQuery_valid() {
        // 调用
        Document query = AjMongoExecutor.parseQuery("{\"collection\":\"orders\",\"filter\":{\"createTime\":{\"$gte\":{\"$date\":\"2026-01-01T00:00:00Z\"}}},"
                + "\"projection\":{\"_id\":0},\"sort\":{\"createTime\":-1},\"limit\":100}");

        // 断言：Extended JSON 的日期解析为 Date
        assertEquals("orders", query.getString("collection"));
        assertTrue(((Document) ((Document) query.get("filter")).get("createTime")).get("$gte") instanceof Date);
        assertEquals(100, query.get("limit"));
    }

    @Test
    public void testParseQuery_invalid() {
        // 调用，并断言异常：空、非 JSON、未加引号的占位符、不支持的键（如 runCommand 风格）
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery(" "), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("select 1"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"filter\":{\"n\":${n}}}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"command\":{\"drop\":\"a\"}}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"pipeline\":[]}"), AJ_DATA_SET_QUERY_INVALID);
        // 调用，并断言异常：集合缺失、系统集合；filter 不是对象；limit 不是正整数
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"filter\":{}}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"system.users\"}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"filter\":[]}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"limit\":0}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"limit\":\"10\"}"), AJ_DATA_SET_QUERY_INVALID);
    }

    @Test
    public void testParseQuery_serverScriptRejected() {
        // 调用，并断言异常：任意层级的 $where、$function、$accumulator 都拒绝
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"filter\":{\"$where\":\"sleep(1000)\"}}"),
                AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"filter\":{\"$expr\":{\"$function\":"
                + "{\"body\":\"function(){return true}\",\"args\":[],\"lang\":\"js\"}}}}"), AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.parseQuery("{\"collection\":\"a\",\"filter\":{\"$or\":[{\"$where\":\"1\"}]}}"),
                AJ_DATA_SET_QUERY_INVALID);
    }

    // ========== 参数绑定 ==========

    @Test
    public void testBindParams_typedWholeValueAndText() {
        // 准备参数：整体占位按类型绑定，混写按文本替换，键不替换
        Document filter = Document.parse("{\"age\":{\"$gte\":\"${minAge}\"},\"status\":{\"$in\":\"${statuses}\"},"
                + "\"name\":\"${name}\",\"code\":\"P-${code}\",\"${key}\":1,\"missing\":\"${none}\"}");

        // 调用
        Document result = (Document) AjMongoExecutor.bindParams(filter, params("minAge", 18, "statuses", Arrays.asList(1, 2),
                "name", "{\"$ne\":null}", "code", 7, "key", "x"));

        // 断言：数字、数组保持类型；文本里的操作符写法只是字符串；参数不存在时整体占位为 null
        assertEquals(18, ((Document) result.get("age")).get("$gte"));
        assertEquals(Arrays.asList(1, 2), ((Document) result.get("status")).get("$in"));
        assertEquals("{\"$ne\":null}", result.get("name"));
        assertEquals("P-7", result.get("code"));
        assertEquals(1, result.get("${key}"));
        assertTrue(result.containsKey("missing"));
        assertNull(result.get("missing"));
        // 断言：原查询配置不变
        assertEquals("${minAge}", ((Document) filter.get("age")).get("$gte"));
    }

    @Test
    public void testBindParams_objectValueRejected() {
        // 调用，并断言异常：参数值是对象（可注入 {"$ne": null}）、数组元素是对象
        Map<String, Object> operator = Collections.singletonMap("$ne", null);
        assertServiceExceptionCode(() -> AjMongoExecutor.bindParams(Document.parse("{\"name\":\"${name}\"}"), params("name", operator)),
                AJ_DATA_SET_QUERY_INVALID);
        assertServiceExceptionCode(() -> AjMongoExecutor.bindParams(Document.parse("{\"name\":{\"$in\":\"${names}\"}}"),
                params("names", Collections.singletonList(operator))), AJ_DATA_SET_QUERY_INVALID);
    }

    // ========== 结果 ==========

    @Test
    public void testConvertValue_bsonTypes() {
        // 准备参数：ObjectId、日期、Decimal128、二进制、嵌套文档、数组
        ObjectId id = new ObjectId("65f0a1b2c3d4e5f6a7b8c9d0");
        Document document = new Document("_id", id)
                .append("createTime", new Date(1767225600000L)) // 2026-01-01 00:00:00 UTC
                .append("amount", new Decimal128(new BigDecimal("12.30")))
                .append("nan", Decimal128.NaN)
                .append("data", new Binary(new byte[]{1, 2, 3}))
                .append("buyer", new Document("name", "张三").append("tags", Arrays.asList("a", new ObjectId(id.toHexString()))))
                .append("count", 3L)
                .append("empty", null);

        // 调用
        JSONObject row = (JSONObject) AjMongoExecutor.convertValue(document);

        // 断言：字段顺序同文档；ObjectId 转十六进制，日期按 GMT+8 格式化，Decimal128 转 BigDecimal，二进制转 Base64
        assertEquals(Arrays.asList("_id", "createTime", "amount", "nan", "data", "buyer", "count", "empty"), Arrays.asList(row.keySet().toArray()));
        assertEquals("65f0a1b2c3d4e5f6a7b8c9d0", row.get("_id"));
        assertEquals("2026-01-01 08:00:00", row.get("createTime"));
        assertEquals(new BigDecimal("12.30"), row.get("amount"));
        assertEquals("NaN", row.get("nan"));
        assertEquals("AQID", row.get("data"));
        JSONObject buyer = row.getJSONObject("buyer");
        assertEquals("张三", buyer.get("name"));
        assertEquals(Arrays.asList("a", "65f0a1b2c3d4e5f6a7b8c9d0"), buyer.get("tags"));
        assertTrue(buyer.get("tags") instanceof JSONArray);
        assertEquals(3L, row.get("count"));
        assertNull(row.get("empty"));
    }

    // ========== 连接地址 ==========

    @Test
    public void testParseConnectUrl() {
        // 调用，并断言：不带账号的地址可以解析
        assertEquals(Collections.singletonList("127.0.0.1:27017"),
                AjMongoExecutor.parseConnectUrl(" mongodb://127.0.0.1:27017/?authSource=admin ").getHosts());
        // 调用，并断言异常：带账号口令、非 MongoDB 连接串、格式错误；错误信息不回显口令
        ServiceException ex = assertServiceExceptionCode(() -> AjMongoExecutor.parseConnectUrl("mongodb://u:s3cret@h:27017"),
                AJ_DATA_SOURCE_CONFIG_INVALID);
        assertFalse(ex.getMessage().contains("s3cret"));
        assertServiceExceptionCode(() -> AjMongoExecutor.parseConnectUrl("jdbc:mongodb://h"), AJ_DATA_SOURCE_CONFIG_INVALID);
        ex = assertServiceExceptionCode(() -> AjMongoExecutor.parseConnectUrl("mongodb://h:notport/?x=s3cret"), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertFalse(ex.getMessage().contains("s3cret"));
    }

    @Test
    public void testBuildSettings_credentialSeparated() {
        // 调用：认证库取连接地址的 authSource
        MongoClientSettings settings = AjMongoExecutor.buildSettings(new AjMongoConnectionConfig(
                "mongodb://h:27017/biz?authSource=auth%5Fdb", "report", "reader", "p"));

        // 断言：账号、口令、认证库
        assertEquals("reader", settings.getCredential().getUserName());
        assertEquals("auth_db", settings.getCredential().getSource());
        assertArrayEquals("p".toCharArray(), settings.getCredential().getPassword());
        // 调用，并断言：没有 authSource 时取连接地址里的库，没有用户名时不认证
        assertEquals("biz", AjMongoExecutor.buildSettings(new AjMongoConnectionConfig("mongodb://h:27017/biz", "report", "u", ""))
                .getCredential().getSource());
        assertNull(AjMongoExecutor.buildSettings(new AjMongoConnectionConfig("mongodb://h:27017", "report", "", "p")).getCredential());
    }

    // ========== 真实 MongoDB ==========

    /**
     * 真实 MongoDB：find、分页（总数、默认按 _id 稳定排序）、类型绑定、行数上限、测试连接。
     *
     * 需要显式提供一个可随意读写的 MongoDB，否则只跳过这一组：AJ_IT_MONGODB_URL（如 mongodb://127.0.0.1:27117，不带账号），
     * 可选 AJ_IT_MONGODB_USERNAME、AJ_IT_MONGODB_PASSWORD；用例在 aj_it 库里建一个随机名的集合，结束后删除
     */
    @Nested
    @EnabledIfEnvironmentVariable(named = "AJ_IT_MONGODB_URL", matches = "mongodb(\\+srv)?://.+")
    class MongoIntegrationTest {

        private final AjReportProperties properties = new AjReportProperties();
        private final AjMongoExecutor executor = new AjMongoExecutor(properties);
        private final AjMongoConnectionConfig config = new AjMongoConnectionConfig(System.getenv("AJ_IT_MONGODB_URL"), "aj_it",
                System.getenv("AJ_IT_MONGODB_USERNAME"), System.getenv("AJ_IT_MONGODB_PASSWORD"));
        private final String collectionName = "orders_" + UUID.randomUUID().toString().replace("-", "");

        private MongoClient client;

        @BeforeEach
        public void setUp() {
            // 测试数据只经由测试自己的客户端写入；执行器本身只读
            client = MongoClients.create(AjMongoExecutor.buildSettings(config));
            MongoCollection<Document> collection = client.getDatabase("aj_it").getCollection(collectionName);
            for (int i = 1; i <= 12; i++) {
                collection.insertOne(new Document("no", i).append("status", i % 2).append("name", "订单" + i)
                        .append("createTime", new Date(1767225600000L + i * 1000L))
                        .append("buyer", new Document("level", i % 3)));
            }
        }

        @AfterEach
        public void tearDown() {
            client.getDatabase("aj_it").getCollection(collectionName).drop();
            client.close();
        }

        @Test
        public void testConnection() {
            executor.testConnection(config);
        }

        @Test
        public void testQuery_filterProjectionSortAndPage() {
            // 准备参数
            String query = "{\"collection\":\"" + collectionName + "\",\"filter\":{\"status\":\"${status}\"},"
                    + "\"projection\":{\"_id\":0,\"no\":1,\"buyer\":1,\"createTime\":1},\"sort\":{\"no\":-1}}";
            PageParam page = new PageParam();
            page.setPageNo(2);
            page.setPageSize(2);

            // 调用：status 按数字绑定
            PageResult<JSONObject> result = executor.query(config, query, params("status", 1), page);

            // 断言：status = 1 的 6 条（no 为奇数），倒序第 2 页为 no 7、5；字符串 "1" 不会匹配数字
            assertEquals(6L, result.getTotal());
            assertEquals(Arrays.asList(7, 5), Arrays.asList(result.getList().get(0).get("no"), result.getList().get(1).get("no")));
            assertEquals(Arrays.asList("no", "createTime", "buyer"), Arrays.asList(result.getList().get(0).keySet().toArray()));
            assertEquals("2026-01-01 08:00:05", result.getList().get(1).get("createTime"));
            assertEquals(2, result.getList().get(1).getJSONObject("buyer").get("level"));
            assertEquals(0L, executor.query(config, query, params("status", "1"), page).getTotal());
        }

        @Test
        public void testQuery_defaultIdOrderLimitAndMaxRows() {
            // 调用：不写 sort 时分页按 _id 升序，即插入顺序；limit 限制总数和取数
            PageParam page = new PageParam();
            page.setPageNo(3);
            page.setPageSize(4);
            PageResult<JSONObject> result = executor.query(config, "{\"collection\":\"" + collectionName + "\",\"limit\":10}", null, page);

            // 断言：总数受 limit 限制为 10，第 3 页只剩 2 条：no 9、10
            assertEquals(10L, result.getTotal());
            assertEquals(2, result.getList().size());
            assertEquals(9, result.getList().get(0).get("no"));
            assertTrue(result.getList().get(0).get("_id") instanceof String);

            // 调用，并断言异常：不分页时超过 max-rows 报错
            properties.getSql().setMaxRows(5);
            assertServiceExceptionCode(() -> executor.query(config, "{\"collection\":\"" + collectionName + "\"}", null, null),
                    AJ_DATA_SOURCE_ROWS_EXCEED);
            assertEquals(5, executor.query(config, "{\"collection\":\"" + collectionName + "\",\"limit\":5}", null, null).getList().size());
        }

    }

}
