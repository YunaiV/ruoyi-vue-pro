package cn.iocoder.yudao.module.report.service.ajreport.datasource;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTestReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.datasource.AjDataSourceMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.cache.AjDataSetResultCache;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http.AjHttpRequestConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb.AjMongoConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb.AjMongoExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis.AjRedisConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis.AjRedisExecutor;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.fasterxml.jackson.core.JacksonException;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.DictTypeConstants.AJ_DATA_SOURCE_TYPE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * {@link AjDataSourceServiceImpl} 的单元测试类：H2 + Mock 的 4 个数据源执行器、DictDataApi。
 * 执行器的配置校验、测试连接按真实方法执行，只 mock 建立连接、发请求的低层方法。
 * 字典是数据源类型的唯一来源：每个用例默认 mock 字典启用全部 15 种类型（同初始化 SQL），需要时再覆盖
 *
 * @author 芋道源码
 */
@Import({AjDataSourceServiceImpl.class, AjDataSetResultCache.class,
        AjDataSourceServiceImplTest.PropertiesConfig.class, AjDataSourceServiceImplTest.ExecutorConfig.class})
public class AjDataSourceServiceImplTest extends BaseDbUnitTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AjReportProperties.class)
    static class PropertiesConfig {
    }

    /**
     * 数据源执行器的 Mock：Service 初始化时按 getFamily 建立路由，@MockitoBean 创建时还没有打桩，所以这里手工创建并预先打桩
     */
    @Configuration(proxyBeanMethods = false)
    static class ExecutorConfig {

        @Bean
        public AjJdbcManager jdbcManager() {
            return mockExecutor(AjJdbcManager.class, AjDataSourceTypeEnum.Family.JDBC);
        }

        @Bean
        public AjHttpExecutor httpExecutor() {
            return mockExecutor(AjHttpExecutor.class, AjDataSourceTypeEnum.Family.HTTP);
        }

        @Bean
        public AjMongoExecutor mongoExecutor() {
            return mockExecutor(AjMongoExecutor.class, AjDataSourceTypeEnum.Family.MONGODB);
        }

        @Bean
        public AjRedisExecutor redisExecutor() {
            return mockExecutor(AjRedisExecutor.class, AjDataSourceTypeEnum.Family.REDIS);
        }

    }

    /**
     * 创建执行器的 Mock：getFamily 返回指定值，配置校验、测试连接按真实方法执行（最终调用被 mock 的低层方法）
     */
    private static <T extends AjDataSourceExecutor> T mockExecutor(Class<T> clazz, AjDataSourceTypeEnum.Family family) {
        T executor = mock(clazz);
        stubExecutor(executor, family);
        return executor;
    }

    private static void stubExecutor(AjDataSourceExecutor executor, AjDataSourceTypeEnum.Family family) {
        when(executor.getFamily()).thenReturn(family);
        doCallRealMethod().when(executor).validateConfig(any(), any());
        doCallRealMethod().when(executor).testConnection(any(), any());
    }

    private static final String MYSQL_DRIVER = "com.mysql.cj.jdbc.Driver";
    private static final String MYSQL_URL = "jdbc:mysql://127.0.0.1:3306/db";

    @Resource
    private AjDataSourceServiceImpl service;
    @Resource
    private AjDataSourceMapper mapper;
    @Resource
    private AjReportProperties properties;
    @Resource
    private DataSource dataSource;

    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjHttpExecutor httpExecutor;
    @Resource
    private AjMongoExecutor mongoExecutor;
    @Resource
    private AjRedisExecutor redisExecutor;
    @MockitoBean
    private DictDataApi dictDataApi;

    @BeforeEach
    public void setUp() {
        Mockito.reset(jdbcManager, httpExecutor, mongoExecutor, redisExecutor, dictDataApi);
        stubExecutor(jdbcManager, AjDataSourceTypeEnum.Family.JDBC);
        stubExecutor(httpExecutor, AjDataSourceTypeEnum.Family.HTTP);
        stubExecutor(mongoExecutor, AjDataSourceTypeEnum.Family.MONGODB);
        stubExecutor(redisExecutor, AjDataSourceTypeEnum.Family.REDIS);
        mockAllTypesEnabled();
    }

    /**
     * 断言没有建立连接、发出请求：配置校验会经过执行器，但不调用它们建立连接、发请求的方法
     */
    private void verifyNoConnection() {
        verify(jdbcManager, never()).testConnection(any());
        verify(jdbcManager, never()).query(any(), any(AjJdbcConnectionConfig.class), any(), any());
        verify(httpExecutor, never()).execute(any(), any(), any(), any());
        verify(httpExecutor, never()).execute(any(), any(), any(), any(), any());
        verify(mongoExecutor, never()).testConnection(any());
        verify(redisExecutor, never()).testConnection(any());
    }

    // ========== 构造参数 ==========

    private static String jdbcConfig(String url, String username, String password) {
        JSONObject config = new JSONObject();
        config.put("driverName", MYSQL_DRIVER);
        config.put("jdbcUrl", url);
        config.put("username", username);
        if (password != null) {
            config.put("password", password);
        }
        return config.toJSONString();
    }

    private static String httpConfig(String apiUrl, String method, String header, String body) {
        JSONObject config = new JSONObject();
        config.put("apiUrl", apiUrl);
        config.put("method", method);
        config.put("header", header);
        config.put("body", body);
        return config.toJSONString();
    }

    private static AjDataSourceSaveReqVO saveReq(String code, String type, String config) {
        AjDataSourceSaveReqVO reqVO = new AjDataSourceSaveReqVO();
        reqVO.setCode(code);
        reqVO.setName("名称-" + code);
        reqVO.setDescription("描述");
        reqVO.setType(type);
        reqVO.setConfig(config);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private Long createMysql(String code, String password) {
        return service.createDataSource(saveReq(code, "mysql", jdbcConfig(MYSQL_URL, "root", password)));
    }

    private Long createHttp(String code, String header) {
        return service.createDataSource(saveReq(code, "http",
                httpConfig("http://api.example.com/data", "POST", header, "{\"k\":\"v\"}")));
    }

    private JSONObject storedConfig(Long id) {
        return JSONObject.parseObject(mapper.selectById(id).getConfig());
    }

    private AjDataSourceSaveReqVO updateReq(Long id, String config) {
        AjDataSourceDO db = mapper.selectById(id);
        AjDataSourceSaveReqVO reqVO = saveReq(db.getCode(), db.getType(), config);
        reqVO.setId(id);
        reqVO.setVersion(db.getVersion());
        reqVO.setStatus(db.getStatus()); // 同前端：修改时带上详情里的状态
        return reqVO;
    }

    // ========== 新增 ==========

    @Test
    public void testCreate_mysql_configStoredAsIs() {
        // 准备参数：连接串首尾带空白、口令为明文
        AjDataSourceSaveReqVO reqVO = saveReq("ds1", "mysql", jdbcConfig("  " + MYSQL_URL + " ", "root", "s3cr3t"));

        // 调用
        Long id = service.createDataSource(reqVO);
        // 断言
        AjDataSourceDO db = mapper.selectById(id);
        assertEquals("ds1", db.getCode());
        assertEquals("名称-ds1", db.getName());
        assertEquals("描述", db.getDescription());
        assertEquals("mysql", db.getType());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), db.getStatus());
        assertEquals(0, db.getVersion());
        assertFalse(db.getDeleted());
        assertNotNull(db.getCreateTime());
        assertNotNull(db.getUpdateTime());
        // 连接配置直接以 JSON 原文存储，口令不加密
        JSONObject stored = JSONObject.parseObject(db.getConfig());
        assertEquals("s3cr3t", stored.getString("password"));
        // 其他键原样保存（连接串使用时才去首尾空白，不追加安全参数），不要求键顺序
        assertEquals("  " + MYSQL_URL + " ", stored.getString("jdbcUrl"));
        assertEquals("root", stored.getString("username"));
        assertEquals(MYSQL_DRIVER, stored.getString("driverName"));
        assertEquals(new HashSet<>(Arrays.asList("driverName", "jdbcUrl", "username", "password")), stored.keySet());
        assertEquals(MYSQL_URL, queryJdbcConfig(db).getJdbcUrl());
    }

    @Test
    public void testCreate_requestIdIgnored() {
        // 准备参数：已有一个数据源；新增请求带着它的编号
        Long existsId = service.createDataSource(saveReq("ds1", "mysql", jdbcConfig(MYSQL_URL, "root", "p1")));
        AjDataSourceSaveReqVO reqVO = saveReq("ds2", "mysql", jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setId(existsId);

        // 调用
        Long id = service.createDataSource(reqVO);
        // 断言：编号由数据库生成，已有数据源不受影响（连接池按数据源编号复用）
        assertNotEquals(existsId, id);
        assertEquals("ds1", mapper.selectById(existsId).getCode());
        assertEquals("ds2", mapper.selectById(id).getCode());
    }

    @Test
    public void testCreate_status() {
        // 准备参数：一个关闭、一个开启的数据源
        AjDataSourceSaveReqVO disabled = saveReq("d1", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        AjDataSourceSaveReqVO enabled = saveReq("d0", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        enabled.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用：状态按请求保存
        int status = mapper.selectById(service.createDataSource(disabled)).getStatus();
        int status2 = mapper.selectById(service.createDataSource(enabled)).getStatus();
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), status);
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), status2);
    }

    @Test
    public void testCreate_emptyOrAbsentPassword() {
        // 调用：口令分别为空串、不传
        Long emptyId = createMysql("e1", "");
        Long absentId = createMysql("e2", null);
        // 断言：空串原样保存，不传则不写入 password 键
        assertEquals("", storedConfig(emptyId).getString("password"));
        assertFalse(storedConfig(absentId).containsKey("password"));
    }

    @Test
    public void testCreate_encLikeValue_storedAsIs() {
        // 调用
        // 不再加密：形如 ENC(...) 的口令、请求体也只是普通文本，原样保存
        Long jdbcId = createMysql("enc1", "ENC(abc)");
        Long httpId = service.createDataSource(saveReq("enc2", "http",
                httpConfig("http://api.example.com/data", "POST", "", "ENC(abc)")));
        // 断言
        assertEquals("ENC(abc)", storedConfig(jdbcId).getString("password"));
        assertEquals("ENC(abc)", storedConfig(httpId).getString("body"));
    }

    @Test
    public void testCreate_http_headerBodyStoredAsIs() {
        // 准备参数
        String header = "{\"Authorization\":\"Bearer t0ken\"}";

        // 调用
        Long id = createHttp("h1", header);
        // 断言：请求头、请求体等原样保存
        JSONObject stored = storedConfig(id);
        assertEquals(header, stored.getString("header"));
        assertEquals("{\"k\":\"v\"}", stored.getString("body"));
        assertEquals("http://api.example.com/data", stored.getString("apiUrl"));
        assertEquals("POST", stored.getString("method"));
    }

    @Test
    public void testCreate_http_headerAsJsonObject_storedAsString() {
        // 准备参数：请求头传 JSON 对象而非字符串
        JSONObject config = new JSONObject();
        config.put("apiUrl", "http://api.example.com/data");
        config.put("method", "GET");
        config.put("header", JSONObject.parseObject("{\"X-Token\":\"abc123\"}"));
        config.put("body", "");

        // 调用
        Long id = service.createDataSource(saveReq("h2", "http", config.toJSONString()));

        // 请求头对象按 JSON 字符串保存
        assertEquals("{\"X-Token\":\"abc123\"}", storedConfig(id).getString("header"));
    }

    @Test
    public void testCreate_http_emptyHeaderKeptEmpty() {
        // 调用：请求头为空串
        Long id = createHttp("h3", "");
        // 断言：空串保持为空
        assertEquals("", storedConfig(id).getString("header"));
    }

    @Test
    public void testCreate_elasticsearch_http() {
        // 调用：Elasticsearch SQL 类型使用 HTTP 配置
        Long id = service.createDataSource(saveReq("es1", "elasticsearch_sql",
                httpConfig("http://api.example.com/_xpack/sql?format=json", "POST", "{\"Content-Type\":\"application/json\"}", "{\"query\":\"select 1\"}")));
        // 断言
        assertEquals("elasticsearch_sql", mapper.selectById(id).getType());
    }

    @Test
    public void testCreate_codeDuplicate() {
        // mock 数据：通过 Service 先创建一个开启、一个关闭的数据源
        createMysql("dup", "p");
        AjDataSourceSaveReqVO disabled = saveReq("dup2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        service.createDataSource(disabled);

        // 调用，并断言异常
        // 应用层校验编码唯一；关闭的数据源同样占用编码
        assertServiceException(() -> createMysql("dup", "p"), AJ_DATA_SOURCE_CODE_DUPLICATE);
        assertServiceException(() -> createMysql("dup2", "p"), AJ_DATA_SOURCE_CODE_DUPLICATE);
        assertEquals(2, mapper.selectCount());
    }

    @Test
    public void testCreate_typeNotSupported() {
        // 调用，并断言异常：不支持的类型
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("t1", "sqlite", "{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("t1", "MySQL", "{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED); // 区分大小写
        // 断言：均未落库
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testCreate_configNotJson() {
        // 调用，并断言异常
        // 非法 JSON、非对象直接抛解析异常，不翻译
        for (String bad : Arrays.asList("not json", "[1,2]", "\"str\"", "{\"a\":", "123")) {
            assertThrows(JSONException.class, () -> service.createDataSource(saveReq("j1", "mysql", bad)), bad);
        }

        // 调用，并断言异常
        // 文本 null 解析出空对象，按空配置拒绝，不能静默通过
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("j1", "mysql", "null")), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 断言：均未落库
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testCreate_jdbc_missingRequiredKeys() {
        // 准备参数：分别缺少 driverName、jdbcUrl 为空白
        JSONObject noDriver = JSONObject.parseObject(jdbcConfig(MYSQL_URL, "root", "p"));
        noDriver.remove("driverName");
        JSONObject noUrl = JSONObject.parseObject(jdbcConfig(MYSQL_URL, "root", "p"));
        noUrl.put("jdbcUrl", "   ");

        // 调用，并断言异常：缺必填键报参数必填，提示信息指出具体的键
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r1", "mysql", noDriver.toJSONString())), AJ_PARAM_REQUIRED);
        // 断言
        ServiceExceptionHolder.assertMessageContains(() -> service.createDataSource(saveReq("r1", "mysql", noDriver.toJSONString())), "driverName");
        ServiceExceptionHolder.assertMessageContains(() -> service.createDataSource(saveReq("r1", "mysql", noUrl.toJSONString())), "jdbcUrl");
        // 断言：未落库
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testCreate_http_missingRequiredKeys() {
        // 准备参数：完整的 HTTP 配置
        String full = httpConfig("http://api.example.com/x", "GET", "", "");

        // 调用，并断言异常：逐个去掉必填键，提示信息指出缺失的键
        for (String key : Arrays.asList("apiUrl", "method", "header", "body")) {
            JSONObject config = JSONObject.parseObject(full);
            config.remove(key);
            ServiceExceptionHolder.assertMessageContains(() -> service.createDataSource(saveReq("m_" + key, "http", config.toJSONString())), key);
        }

        // 调用：header、body 只要键存在，空串也可以
        Long id = service.createDataSource(saveReq("m_ok", "http", full));
        // 断言：仅成功创建 1 条
        assertEquals(1, mapper.selectCount());
        assertNotNull(mapper.selectById(id));
    }

    @Test
    public void testCreate_http_methodNotAllowed() {
        // 调用，并断言异常
        // 同 AJ：后端按 HttpMethod 枚举接受 GET、HEAD、POST、PUT、PATCH、DELETE、OPTIONS、TRACE，其他方式拒绝
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("m1", "http",
                httpConfig("http://api.example.com/x", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
    }

    @Test
    public void testReqVO_configTooLong() {
        // 超长配置与恰好等于上限的配置
        // 连接配置的长度由请求 VO 校验（不超过 config 列长度 2048），保存、测试连接都覆盖；Service 不再判断长度
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        String tooLong = jdbcConfig(MYSQL_URL, "root", StrUtil.repeat('p', AjDataSourceDO.CONFIG_MAX_LENGTH));
        assertTrue(tooLong.length() > AjDataSourceDO.CONFIG_MAX_LENGTH);
        String maxLength = StrUtil.repeat('x', AjDataSourceDO.CONFIG_MAX_LENGTH);

        // 保存请求 VO 超长被拒，恰好等于上限通过
        Set<ConstraintViolation<AjDataSourceSaveReqVO>> saveViolations = validator.validateProperty(
                saveReq("long1", "mysql", tooLong), "config");
        assertEquals(1, saveViolations.size());
        assertEquals("连接配置长度不能超过 2048", saveViolations.iterator().next().getMessage());
        assertTrue(validator.validateProperty(saveReq("long1", "mysql", maxLength), "config").isEmpty());

        // 测试连接请求 VO 同样校验长度
        AjDataSourceTestReqVO testReqVO = new AjDataSourceTestReqVO();
        testReqVO.setType("mysql");
        testReqVO.setConfig(tooLong);
        Set<ConstraintViolation<AjDataSourceTestReqVO>> testViolations = validator.validateProperty(testReqVO, "config");
        assertEquals(1, testViolations.size());
        assertEquals("连接配置长度不能超过 2048", testViolations.iterator().next().getMessage());
        testReqVO.setConfig(maxLength);
        assertTrue(validator.validateProperty(testReqVO, "config").isEmpty());
    }

    @Test
    public void testCreate_basicConfigRejected() {
        // 调用，并断言异常
        // JDBC：driverName、jdbcUrl 必填
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("o1", "mysql",
                "{\"driverName\":\"" + MYSQL_DRIVER + "\",\"jdbcUrl\":\" \"}")), AJ_PARAM_REQUIRED);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("o2", "mysql",
                "{\"jdbcUrl\":\"" + MYSQL_URL + "\"}")), AJ_PARAM_REQUIRED);
        // HTTP：四个键都要有，请求方式受限，请求头必须是 JSON
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("o3", "http",
                "{\"apiUrl\":\"http://api.example.com/x\",\"method\":\"GET\",\"body\":\"\"}")), AJ_PARAM_REQUIRED);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("o4", "http",
                httpConfig("http://api.example.com/x", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertHeaderParseError(() -> service.createDataSource(saveReq("o7", "http",
                httpConfig("http://api.example.com/x", "GET", "not json", ""))));
        assertHeaderParseError(() -> service.createDataSource(saveReq("o8", "http",
                httpConfig("http://api.example.com/x", "GET", "[1]", ""))));
        // 断言：未落库，也没有建立连接、发出 HTTP 请求
        assertEquals(0, mapper.selectCount());
        verifyNoConnection();
    }

    @Test
    public void testCreate_noOutboundCheck() {
        // 不再校验主机、端口、驱动、协议和请求头内容：同 AJ-Report，由用户自行填写
        assertNotNull(service.createDataSource(saveReq("n1", "mysql", jdbcConfig("jdbc:mysql://8.8.8.8:3306/db", "root", "p"))));
        JSONObject otherDriver = JSONObject.parseObject(jdbcConfig(MYSQL_URL, "root", "p"));
        otherDriver.put("driverName", "org.postgresql.Driver");
        assertNotNull(service.createDataSource(saveReq("n2", "mysql", otherDriver.toJSONString())));
        assertNotNull(service.createDataSource(saveReq("n3", "http", httpConfig("http://other.example.org/x", "GET",
                "{\"Host\":\"other.example.org\"}", ""))));
        // 断言：三条均创建成功，且没有触发外部连接
        assertEquals(3, mapper.selectCount());
        verifyNoConnection();
    }

    @Test
    public void testCreate_http_placeholdersAllowedInUrlAndHeader() {
        // 调用
        // 保存时还没有参数值：地址、请求头里的 ${参数} 占位符原样保存，请求头先替换再校验 JSON
        Long id = service.createDataSource(saveReq("ph1", "http", httpConfig("http://api.example.com/x/${id}?q=${q}", "GET",
                "{\"X-Token\":\"${token}\"}", "${body}")));
        // 断言
        assertEquals("http://api.example.com/x/${id}?q=${q}", storedConfig(id).getString("apiUrl"));
        assertEquals("{\"X-Token\":\"${token}\"}", storedConfig(id).getString("header"));
    }

    @Test
    public void testCreate_genericJdbcType_anyDriver() {
        // 通用 JDBC：驱动类由用户填写，不限制
        assertNotNull(service.createDataSource(saveReq("g1", "jdbc", jdbcConfigFor("org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:3306/x"))));
        assertNotNull(service.createDataSource(saveReq("g2", "jdbc", jdbcConfigFor("com.example.Custom", "jdbc:postgresql://127.0.0.1:3306/x"))));
    }

    @Test
    public void testCreate_http_passwordKeyStored() {
        // 准备参数
        // HTTP 类型的配置里带了 password 键：原样保存（返回前端时由 Controller 清空）
        JSONObject config = JSONObject.parseObject(httpConfig("http://api.example.com/x", "GET", "", ""));
        config.put("password", "http-pass");

        // 调用
        Long id = service.createDataSource(saveReq("hp1", "http", config.toJSONString()));
        // 断言
        assertEquals("http-pass", storedConfig(id).getString("password"));
    }

    // ========== 修改 ==========

    @Test
    public void testUpdate_success() {
        // mock 数据：先创建数据源
        Long id = createMysql("up1", "old-pass");
        // 准备参数：修改名称、描述、状态和连接配置
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig("jdbc:mysql://10.1.2.3:3306/db2", "admin", "new-pass"));
        reqVO.setName("新名称");
        reqVO.setDescription(null);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        service.updateDataSource(reqVO);
        // 断言
        AjDataSourceDO db = mapper.selectById(id);
        assertEquals("新名称", db.getName());
        assertEquals("", db.getDescription());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), db.getStatus());
        assertEquals(1, db.getVersion());
        assertEquals("up1", db.getCode());
        assertEquals("mysql", db.getType());
        JSONObject stored = JSONObject.parseObject(db.getConfig());
        assertEquals("jdbc:mysql://10.1.2.3:3306/db2", stored.getString("jdbcUrl"));
        assertEquals("admin", stored.getString("username"));
        assertEquals("new-pass", stored.getString("password"));
        // 断言：修改后清理该数据源的连接池
        verify(jdbcManager).removePool(id);
    }

    @Test
    public void testUpdate_versionConflict() {
        // mock 数据：创建数据源并先成功修改一次（版本 0 -> 1）
        Long id = createMysql("up2", "p");
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setName("第一次");
        service.updateDataSource(reqVO); // 版本 0 -> 1
        Mockito.reset(jdbcManager);

        // 调用，并断言异常
        // 再用旧版本号提交：乐观锁不更新，内容保持第一次修改的结果
        reqVO.setVersion(0);
        reqVO.setName("第二次");
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_VERSION_CONFLICT);

        // 断言：内容保持第一次修改的结果，且未清理连接池
        AjDataSourceDO db = mapper.selectById(id);
        assertEquals(1, db.getVersion());
        assertEquals("第一次", db.getName());
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testUpdate_versionRequired() {
        // mock 数据
        Long id = createMysql("up3", "p");
        // 准备参数：版本号为空
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setVersion(null);

        // 调用，并断言异常：版本号必填，且不清理连接池
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_VERSION_REQUIRED);
        // 断言
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testUpdate_status() {
        // 状态必填，修改时按提交的值更新
        // mock 数据：先创建一个关闭状态的数据源
        AjDataSourceSaveReqVO createReqVO = saveReq("up4", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        createReqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        Long id = service.createDataSource(createReqVO);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), mapper.selectById(id).getStatus());
        // 准备参数：修改时把状态改为开启
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        service.updateDataSource(reqVO);
        // 断言
        AjDataSourceDO db = mapper.selectById(id);
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), db.getStatus());
        assertEquals(1, db.getVersion());
    }

    @Test
    public void testReqVO_statusRequiredAndTypeInEnum() {
        // 状态必填、类型必须是枚举取值（区分大小写），由请求 VO 校验
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        AjDataSourceSaveReqVO reqVO = saveReq("v1", "mysql", "{}");
        assertTrue(validator.validate(reqVO).isEmpty());
        reqVO.setStatus(null);
        Set<ConstraintViolation<AjDataSourceSaveReqVO>> statusViolations = validator.validateProperty(reqVO, "status");
        assertEquals(1, statusViolations.size());
        assertEquals("状态不能为空", statusViolations.iterator().next().getMessage());
        for (String type : Arrays.asList("sqlite", "MySQL")) {
            reqVO.setType(type);
            assertEquals(1, validator.validateProperty(reqVO, "type").size(), type);
        }

        // 测试连接请求的类型同样限定为枚举取值
        AjDataSourceTestReqVO testReqVO = new AjDataSourceTestReqVO();
        testReqVO.setType("nope");
        assertEquals(1, validator.validateProperty(testReqVO, "type").size());
        testReqVO.setType("http");
        assertTrue(validator.validateProperty(testReqVO, "type").isEmpty());
    }

    @Test
    public void testUpdate_notExists() {
        // 准备参数：不存在的编号
        AjDataSourceSaveReqVO reqVO = saveReq("none", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        reqVO.setId(404L);
        reqVO.setVersion(1);

        // 调用，并断言异常：编号不存在
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_NOT_EXISTS);

        // 调用，并断言异常：编号为空同样视为不存在
        reqVO.setId(null);
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_NOT_EXISTS);
    }

    @Test
    public void testUpdate_codeAndTypeImmutable() {
        // mock 数据
        Long id = createMysql("up5", "p");
        // 准备参数：分别修改编码、修改类型
        AjDataSourceSaveReqVO changeCode = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p"));
        changeCode.setCode("up5-new");
        AjDataSourceSaveReqVO changeType = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p"));
        changeType.setType("postgresql");

        // 调用，并断言异常：编码、类型不可修改
        assertServiceException(() -> service.updateDataSource(changeCode), AJ_DATA_SOURCE_IMMUTABLE);
        assertServiceException(() -> service.updateDataSource(changeType), AJ_DATA_SOURCE_IMMUTABLE);

        // 断言：库内编码、类型、版本均未变，也未清理连接池
        AjDataSourceDO db = mapper.selectById(id);
        assertEquals("up5", db.getCode());
        assertEquals("mysql", db.getType());
        assertEquals(0, db.getVersion());
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testUpdate_blankPassword_savedAsEmpty_notReused() {
        // 同 infra 数据源：修改时按提交的值保存，留空即空口令，不沿用已保存的口令
        // mock 数据
        Long id = createMysql("up6", "old-pass");

        // 调用
        service.updateDataSource(updateReq(id, jdbcConfig(MYSQL_URL, "root", "")));
        // 断言：提交空串口令即保存为空串，不沿用旧口令
        assertEquals("", storedConfig(id).getString("password"));

        // 准备参数
        updateMysqlPassword(id, "old-pass");

        // 调用：重置回旧口令后提交不带口令，则不写入 password 键
        service.updateDataSource(updateReq(id, jdbcConfig(MYSQL_URL, "root", null)));
        // 断言
        assertFalse(storedConfig(id).containsKey("password"));
        // 断言：共三次成功修改，版本为 3
        assertEquals(3, mapper.selectById(id).getVersion());
    }

    private void updateMysqlPassword(Long id, String password) {
        service.updateDataSource(updateReq(id, jdbcConfig(MYSQL_URL, "root", password)));
        assertEquals(password, storedConfig(id).getString("password"));
    }

    @Test
    public void testUpdate_changedTarget_oldHadNoPassword_ok() {
        // mock 数据：旧口令为空的数据源
        Long id = createMysql("up8", "");

        // 调用：修改连接地址和用户名
        service.updateDataSource(updateReq(id, jdbcConfig("jdbc:mysql://10.9.9.9:3306/db", "other", "")));
        // 断言
        assertEquals("jdbc:mysql://10.9.9.9:3306/db", storedConfig(id).getString("jdbcUrl"));
    }

    @Test
    public void testUpdate_http_headerReplaced_andMethodValidated() {
        // mock 数据：创建带旧请求头的 HTTP 数据源
        Long id = createHttp("up9", "{\"Authorization\":\"Bearer old\"}");
        String newHeader = "{\"Authorization\":\"Bearer new\"}";

        // 调用：修改地址与请求头
        service.updateDataSource(updateReq(id, httpConfig("http://api.example.com/v2", "GET", newHeader, "")));
        // 断言：地址、请求头已替换，并清理连接池
        JSONObject stored = storedConfig(id);
        assertEquals("http://api.example.com/v2", stored.getString("apiUrl"));
        assertEquals(newHeader, stored.getString("header"));
        verify(jdbcManager).removePool(id);

        // 调用，并断言异常：修改时请求方式仍受校验
        assertServiceExceptionCode(() -> service.updateDataSource(updateReq(id,
                httpConfig("http://api.example.com/v2", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
    }

    @Test
    public void testUpdate_validationFailure_leavesRowUntouched() {
        // mock 数据：创建数据源并记下原配置
        Long id = createMysql("up10", "p");
        String before = mapper.selectById(id).getConfig();

        // 调用，并断言异常：缺必填键、配置非 JSON 均失败
        assertServiceExceptionCode(() -> service.updateDataSource(updateReq(id, "{\"driverName\":\"" + MYSQL_DRIVER + "\"}")), AJ_PARAM_REQUIRED);
        assertThrows(JSONException.class, () -> service.updateDataSource(updateReq(id, "oops")));

        // 断言：库中记录未变，版本仍为 0，未清理连接池
        assertEquals(before, mapper.selectById(id).getConfig());
        assertEquals(0, mapper.selectById(id).getVersion());
        verify(jdbcManager, never()).removePool(anyLong());
    }

    // ========== 删除 ==========

    @Test
    public void testDelete_success() {
        // mock 数据
        Long id = createMysql("del1", "p");

        // 调用
        service.deleteDataSource(id);
        // 断言
        // 逻辑删除：查不到，但行仍在，deleted = 1
        assertNull(mapper.selectById(id));
        assertNull(service.getDataSource(id));
        assertEquals(0, mapper.selectCount());
        assertTrue(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), ALL_TYPES).isEmpty());
        assertEquals(0, service.getDataSourcePage(new AjDataSourcePageReqVO()).getTotal());
        assertServiceException(() -> service.getRequiredDataSourceByCode("del1"), AJ_DATA_SOURCE_NOT_EXISTS);
        assertEquals(Boolean.TRUE, new JdbcTemplate(dataSource).queryForObject(
                "select \"deleted\" from \"report_aj_data_source\" where \"id\" = ?", Boolean.class, id));
        verify(jdbcManager).removePool(id);

        // 调用，并断言异常
        // 已删除的不能再删除、修改
        assertServiceException(() -> service.deleteDataSource(id), AJ_DATA_SOURCE_NOT_EXISTS);
        AjDataSourceSaveReqVO updateReqVO = saveReq("del1", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        updateReqVO.setId(id);
        updateReqVO.setVersion(0);
        assertServiceException(() -> service.updateDataSource(updateReqVO), AJ_DATA_SOURCE_NOT_EXISTS);

        // 同编码可以重新创建，并且只查到新的那条
        Long newId = createMysql("del1", "p");
        assertNotEquals(id, newId);
        assertEquals(newId, service.getRequiredDataSourceByCode("del1").getId());
    }

    @Test
    public void testDelete_notExists() {
        // 调用，并断言异常：不存在的编号、空编号均报不存在
        assertServiceException(() -> service.deleteDataSource(404L), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceException(() -> service.deleteDataSource(null), AJ_DATA_SOURCE_NOT_EXISTS);
        // 断言：未清理连接池
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testDeleteList_success() {
        // mock 数据：创建三个数据源，dl3 保留不删
        Long id1 = createMysql("dl1", "p");
        Long id2 = createMysql("dl2", "p");
        Long keep = createMysql("dl3", "p");

        // 调用：批量删除前两个
        service.deleteDataSourceList(Arrays.asList(id1, id2));
        // 断言：前两个被删除并清理连接池，保留的不受影响
        assertNull(mapper.selectById(id1));
        assertNull(mapper.selectById(id2));
        assertNotNull(mapper.selectById(keep));
        verify(jdbcManager).removePool(id1);
        verify(jdbcManager).removePool(id2);
        verify(jdbcManager, never()).removePool(keep);
    }

    @Test
    public void testDeleteList_emptyAndNotExists() {
        // 调用：空列表、null 直接返回，不触达连接池
        service.deleteDataSourceList(null);
        service.deleteDataSourceList(Collections.emptyList());
        // 断言
        verifyNoInteractions(jdbcManager);

        // 调用，并断言异常：列表中含不存在的编号
        assertServiceException(() -> service.deleteDataSourceList(Collections.singletonList(404L)), AJ_DATA_SOURCE_NOT_EXISTS);
    }

    // ========== 查询 ==========

    @Test
    public void testGetDataSource() {
        // mock 数据
        Long id = createMysql("get1", "p");

        // 调用
        String result = service.getDataSource(id).getCode();
        // 断言：存在则返回记录，不存在返回 null
        assertEquals("get1", result);
        assertNull(service.getDataSource(404L));
    }

    @Test
    public void testGetDataSourcePage_filtersAndOrder() {
        // mock 数据：创建三个数据源，并设置不同的更新时间
        Long a = createMysql("page_a", "p");
        Long b = createMysql("page_b", "p");
        Long c = service.createDataSource(saveReq("other_c", "postgresql",
                jdbcConfigFor("org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:3306/x")));
        // 更新时间：b 最新，a 最旧
        setUpdateTime(a, LocalDateTime.of(2024, 1, 1, 0, 0));
        setUpdateTime(c, LocalDateTime.of(2024, 6, 1, 0, 0));
        setUpdateTime(b, LocalDateTime.of(2024, 12, 1, 0, 0));

        // 调用
        PageResult<AjDataSourceDO> all = service.getDataSourcePage(new AjDataSourcePageReqVO());
        // 断言：无条件查询按更新时间倒序
        assertEquals(3, all.getTotal());
        assertEquals(Arrays.asList(b, c, a), idsOf(all));

        // 准备参数
        AjDataSourcePageReqVO byCode = new AjDataSourcePageReqVO();
        byCode.setCode("page_");

        // 调用：编码模糊匹配
        List<Long> result = idsOf(service.getDataSourcePage(byCode));
        // 断言
        assertEquals(Arrays.asList(b, a), result);

        // 准备参数
        AjDataSourcePageReqVO byName = new AjDataSourcePageReqVO();
        byName.setName("other");

        // 调用：名称模糊匹配
        List<Long> result2 = idsOf(service.getDataSourcePage(byName));
        // 断言
        assertEquals(Collections.singletonList(c), result2);

        // 准备参数：类型等值匹配；类型是等值，不模糊
        AjDataSourcePageReqVO byType = new AjDataSourcePageReqVO();
        byType.setType("postgresql");
        AjDataSourcePageReqVO byTypePrefix = new AjDataSourcePageReqVO();
        byTypePrefix.setType("post");

        // 调用
        PageResult<AjDataSourceDO> typePage = service.getDataSourcePage(byType);
        PageResult<AjDataSourceDO> typePrefixPage = service.getDataSourcePage(byTypePrefix);
        // 断言
        assertEquals(Collections.singletonList(c), idsOf(typePage));
        assertEquals(0, typePrefixPage.getTotal());

        // 准备参数
        AjDataSourcePageReqVO paged = new AjDataSourcePageReqVO();
        paged.setPageNo(2);
        paged.setPageSize(2);

        // 调用：每页 2 条取第 2 页，只剩更新时间最旧的一条
        PageResult<AjDataSourceDO> page2 = service.getDataSourcePage(paged);
        // 断言
        assertEquals(3, page2.getTotal());
        assertEquals(Collections.singletonList(a), idsOf(page2));
    }

    private static String jdbcConfigFor(String driver, String url) {
        JSONObject config = new JSONObject();
        config.put("driverName", driver);
        config.put("jdbcUrl", url);
        config.put("username", "u");
        config.put("password", "p");
        return config.toJSONString();
    }

    private void setUpdateTime(Long id, LocalDateTime time) {
        AjDataSourceDO update = new AjDataSourceDO();
        update.setId(id);
        update.setUpdateTime(time);
        mapper.updateById(update);
    }

    private static List<Long> idsOf(PageResult<AjDataSourceDO> page) {
        List<Long> ids = new ArrayList<>();
        page.getList().forEach(item -> ids.add(item.getId()));
        return ids;
    }

    @Test
    public void testGetEnabledDataSourceList() {
        // mock 数据：两个开启、一个关闭的数据源
        Long enabled1 = createMysql("en1", "p");
        AjDataSourceSaveReqVO disabledReq = saveReq("en2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        disabledReq.setStatus(CommonStatusEnum.DISABLE.getStatus());
        service.createDataSource(disabledReq);
        Long enabled3 = createHttp("en3", "");

        // 调用
        List<AjDataSourceDO> list = service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), ALL_TYPES);
        // 断言：只返回开启的两个
        assertEquals(2, list.size());
        List<Long> ids = new ArrayList<>();
        list.forEach(item -> ids.add(item.getId()));
        assertTrue(ids.containsAll(Arrays.asList(enabled1, enabled3)));
        for (AjDataSourceDO item : list) {
            // Service 返回完整 DO，精简列表只返回编码、名称、类型由 Controller 手动 set 决定
            assertNotNull(item.getCode());
            assertNotNull(item.getName());
            assertNotNull(item.getType());
            assertNotNull(item.getConfig());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), item.getStatus());
        }
    }

    @Test
    public void testGetRequiredDataSourceByCode() {
        // mock 数据
        Long id = createMysql("byc", "p");

        // 调用
        Long result = service.getRequiredDataSourceByCode("byc").getId();
        // 断言：按编码取到；不存在、空白、null 均报不存在
        assertEquals(id, result);
        assertServiceException(() -> service.getRequiredDataSourceByCode("nope"), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceException(() -> service.getRequiredDataSourceByCode(" "), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceException(() -> service.getRequiredDataSourceByCode(null), AJ_DATA_SOURCE_NOT_EXISTS);

        // 同源，关闭的数据源仍按编码取到、解析连接配置：只是不出现在新选列表里，已绑定的数据集照常取数
        AjDataSourceSaveReqVO offReq = saveReq("bycOff", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        offReq.setStatus(CommonStatusEnum.DISABLE.getStatus());
        Long offId = service.createDataSource(offReq);
        AjDataSourceDO off = service.getRequiredDataSourceByCode("bycOff");
        assertEquals(offId, off.getId());
        assertEquals("p", queryJdbcConfig(off).getPassword());
    }

    // ========== 测试连接 ==========

    private static AjDataSourceTestReqVO testReq(String type, String config) {
        AjDataSourceTestReqVO reqVO = new AjDataSourceTestReqVO();
        reqVO.setType(type);
        reqVO.setConfig(config);
        return reqVO;
    }

    @Test
    public void testTestDataSourceConnection_jdbc_passesTypedConfig() {
        // 调用：用请求中的配置测试连接
        service.testDataSourceConnection(testReq("mysql", jdbcConfig("  " + MYSQL_URL + " ", "root", "typed-pass")));
        // 断言：传给连接管理器的配置字段正确，且不触达 HTTP 执行器
        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        AjJdbcConnectionConfig config = captor.getValue();
        assertEquals("mysql", config.getSourceType());
        assertEquals(MYSQL_DRIVER, config.getDriverName());
        assertEquals(MYSQL_URL, config.getJdbcUrl());
        assertEquals("root", config.getUsername());
        assertEquals("typed-pass", config.getPassword());
        verifyNoInteractions(httpExecutor);
    }

    @Test
    public void testTestDataSourceConnection_jdbc_editing_blankPasswordNotReused() {
        // 编辑已有数据源时测试：请求只有类型、配置，按提交的空口令测试
        // mock 数据
        createMysql("tc1", "stored-pass");

        // 调用
        service.testDataSourceConnection(testReq("mysql", jdbcConfig(MYSQL_URL, "root", "")));
        // 断言
        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        assertEquals("", captor.getValue().getPassword()); // 按提交的空口令测试，不用库里的口令
    }

    @Test
    public void testTestDataSourceConnection_jdbc_editing_typedPasswordWins() {
        // mock 数据：库里已有口令为 stored-pass 的数据源
        createMysql("tc2", "stored-pass");

        // 调用：提交另一个地址、用户名和口令
        service.testDataSourceConnection(testReq("mysql", jdbcConfig("jdbc:mysql://10.0.0.1:3306/db", "other", "typed")));
        // 断言：使用提交的口令
        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        assertEquals("typed", captor.getValue().getPassword());
    }

    @Test
    public void testTestDataSourceConnection_otherTypeThanSaved_testsSubmittedConfig() {
        // 同源：测试连接只看提交的类型、配置，与已保存的数据源无关（原先带编号时要求类型一致）；修改时类型不可变仍由 updateDataSource 校验
        // mock 数据
        createMysql("tc4", "p");

        // 调用
        service.testDataSourceConnection(testReq("postgresql", jdbcConfigFor("org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:3306/x")));
        // 断言
        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        assertEquals("postgresql", captor.getValue().getSourceType());
        assertEquals("jdbc:postgresql://127.0.0.1:3306/x", captor.getValue().getJdbcUrl());
    }

    @Test
    public void testTestDataSourceConnection_invalidInputs() {
        // 调用，并断言异常：类型不支持、配置非 JSON、缺必填键
        assertServiceExceptionCode(() -> service.testDataSourceConnection(testReq("nope", "{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertThrows(JSONException.class, () -> service.testDataSourceConnection(testReq("mysql", "not json")));
        assertServiceExceptionCode(() -> service.testDataSourceConnection(testReq("mysql", "{}")), AJ_PARAM_REQUIRED);
        // 调用，并断言异常
        // 基础配置校验失败时不触发任何连接
        assertServiceExceptionCode(() -> service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertHeaderParseError(() -> service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/", "GET", "[1]", ""))));
        // 断言：没有触发任何连接
        verifyNoConnection();
    }

    @Test
    public void testTestDataSourceConnection_jdbcFailurePropagates() {
        // mock 方法：JDBC 测试连接抛出连接失败异常
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "refused"))
                .when(jdbcManager).testConnection(any());

        // 调用，并断言异常：异常原样向上抛出
        assertServiceExceptionCode(() -> service.testDataSourceConnection(testReq("mysql", jdbcConfig(MYSQL_URL, "root", "p"))), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    @Test
    public void testTestDataSourceConnection_http() {
        // 调用：请求方式为小写，请求头含数字值
        service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/ping", "post",
                "{\"X-A\":\"1\",\"X-B\":2}", "{\"q\":1}")));
        // 断言：HTTP 执行器收到的地址、方式、请求头、请求体，且不触达 JDBC 管理器
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/ping"), eq("post"), headers.capture(), eq("{\"q\":1}"));
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("X-A", "1");
        expected.put("X-B", "2");
        assertEquals(expected, headers.getValue()); // 不要求顺序；数字值转成字符串
        verifyNoInteractions(jdbcManager);
    }

    @Test
    public void testTestDataSourceConnection_http_acceptText_readsStringLikeDataSet() {
        // 调用：HTTP 数据源的请求头 Accept 允许文本（同 AjHttpExecutor#acceptsText，数据集取数用同一判断）
        service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/text", "GET",
                "{\"accept\":\"text/html\"}", "")));
        // 断言：按 String 接收响应体，不按 Object 接收
        verify(httpExecutor).execute(eq("http://api.example.com/text"), eq("GET"),
                eq(Collections.singletonMap("accept", "text/html")), eq(""), eq(String.class));
        verify(httpExecutor, never()).execute(any(), any(), any(), any());
    }

    @Test
    public void testTestDataSourceConnection_acceptNotTextOrElasticsearch_keepsObjectResponse() {
        // 调用：Accept 为 q=0 的 text、application/json 的 HTTP 数据源；Accept 为 text 的 Elasticsearch SQL 数据源
        service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/a", "GET",
                "{\"Accept\":\"text/html;q=0, application/json\"}", "")));
        service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/b", "GET",
                "{\"Accept\":\"application/json\"}", "")));
        service.testDataSourceConnection(testReq("elasticsearch_sql", httpConfig("http://api.example.com/_sql", "POST",
                "{\"Accept\":\"text/plain\"}", "{\"query\":\"select 1\"}")));
        // 断言：都同源按 Object 接收
        verify(httpExecutor).execute(eq("http://api.example.com/a"), eq("GET"), any(), eq(""));
        verify(httpExecutor).execute(eq("http://api.example.com/b"), eq("GET"), any(), eq(""));
        verify(httpExecutor).execute(eq("http://api.example.com/_sql"), eq("POST"), any(), eq("{\"query\":\"select 1\"}"));
        verify(httpExecutor, never()).execute(any(), any(), any(), any(), eq(String.class));
    }

    /**
     * 请求头由 JsonUtils 解析：失败时抛 RuntimeException，原因是 Jackson 的解析异常
     */
    private static void assertHeaderParseError(org.junit.jupiter.api.function.Executable executable) {
        RuntimeException ex = assertThrows(RuntimeException.class, executable);
        assertInstanceOf(JacksonException.class, ex.getCause(), String.valueOf(ex));
    }

    @Test
    public void testTestDataSourceConnection_http_emptyHeader_savedHeaderNotReused() {
        // mock 数据：已保存带请求头的 HTTP 数据源
        createHttp("tc5", "{\"Authorization\":\"x\"}");

        // 已保存的请求头不沿用：按提交的空请求头测试
        service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/ping", "GET", "", "")));

        // 断言
        verify(httpExecutor).execute(eq("http://api.example.com/ping"), eq("GET"), eq(new LinkedHashMap<>()), eq(""));
    }

    @Test
    public void testTestDataSourceConnection_http_failurePropagates() {
        // mock 方法：HTTP 执行器抛出连接失败异常
        when(httpExecutor.execute(any(), any(), any(), any())).thenThrow(
                cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "HTTP 500"));

        // 调用，并断言异常：异常原样向上抛出
        assertServiceExceptionCode(() -> service.testDataSourceConnection(testReq("http", httpConfig("http://api.example.com/p", "GET", "", ""))), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    // ========== 取数 ==========

    /**
     * 取数，并返回执行器收到的已保存连接配置
     */
    private JSONObject queryConfig(AjDataSourceExecutor executor, AjDataSourceDO dataSource) {
        AjDataSourceQuery query = new AjDataSourceQuery().setQuery("q");
        service.query(dataSource, query);
        ArgumentCaptor<JSONObject> captor = ArgumentCaptor.forClass(JSONObject.class);
        verify(executor).query(eq(dataSource.getId()), eq(AjDataSourceTypeEnum.of(dataSource.getType())), captor.capture(), same(query));
        return captor.getValue();
    }

    /**
     * 取数，并按 JDBC 执行器的规则转换它收到的已保存连接配置
     */
    private AjJdbcConnectionConfig queryJdbcConfig(AjDataSourceDO dataSource) {
        return AjJdbcConnectionConfig.of(AjDataSourceTypeEnum.of(dataSource.getType()), queryConfig(jdbcManager, dataSource));
    }

    private void query(AjDataSourceDO dataSource) {
        service.query(dataSource, new AjDataSourceQuery());
    }

    @Test
    public void testQuery_jdbc() {
        // mock 数据
        Long id = createMysql("res1", "plain-pass");

        // 调用
        AjJdbcConnectionConfig config = queryJdbcConfig(mapper.selectById(id));
        // 断言：已保存的配置交给 JDBC 执行器，不触达其他执行器
        assertEquals("mysql", config.getSourceType());
        assertEquals(MYSQL_DRIVER, config.getDriverName());
        assertEquals(MYSQL_URL, config.getJdbcUrl());
        assertEquals("root", config.getUsername());
        assertEquals("plain-pass", config.getPassword());
        verifyNoInteractions(httpExecutor, mongoExecutor, redisExecutor);
    }

    @Test
    public void testQuery_jdbc_storedPasswordAndMissingPassword() {
        // 准备参数：配置带口令，连接串首尾有空白
        AjDataSourceDO stored = new AjDataSourceDO().setType("mysql")
                .setConfig(jdbcConfig(" " + MYSQL_URL + " ", "root", "stored-pass"));

        // 调用
        String result = queryJdbcConfig(stored).getPassword();
        // 断言：口令取配置中的值，连接串去除首尾空白
        assertEquals("stored-pass", result);
        assertEquals(MYSQL_URL, queryJdbcConfig(stored).getJdbcUrl());

        // 准备参数：配置里没有 password 键
        AjDataSourceDO noPwd = new AjDataSourceDO().setType("mysql").setConfig(jdbcConfig(MYSQL_URL, "root", null));

        // 调用
        String noPwdResult = queryJdbcConfig(noPwd).getPassword();
        // 断言：口令为 null
        assertNull(noPwdResult);
    }

    @Test
    public void testQuery_storedConfigNotValidatedLikeSave() {
        // 已保存的配置按取数时的规则读取，不按保存时的规则校验：配置为空、缺必填项时照常交给执行器，由执行器在连接时报错
        // JDBC、HTTP 的空配置都交给执行器，且不经过保存时的校验
        assertTrue(queryConfig(jdbcManager, new AjDataSourceDO().setType("mysql").setConfig("")).isEmpty());
        assertTrue(queryConfig(httpExecutor, new AjDataSourceDO().setType("http").setConfig("{}")).isEmpty());
        verify(jdbcManager, never()).validateConfig(any(), any());
        verify(httpExecutor, never()).validateConfig(any(), any());
    }

    @Test
    public void testQuery_routesByFamily() {
        // mock 数据：HTTP、Elasticsearch SQL 两个数据源
        Long http = createHttp("res2", "");
        Long es = service.createDataSource(saveReq("res3", "elasticsearch_sql",
                httpConfig("http://es.example.com/_sql", "POST", "", "")));

        // 调用：都交给 HTTP 执行器，类型原样传入（执行器按类型区分 Elasticsearch SQL 的解析）
        assertEquals("http://api.example.com/data", queryConfig(httpExecutor, mapper.selectById(http)).getString("apiUrl"));
        assertEquals("http://es.example.com/_sql", queryConfig(httpExecutor, mapper.selectById(es)).getString("apiUrl"));
        // 断言：不触达 JDBC 执行器
        verify(jdbcManager, never()).query(any(), any(AjDataSourceTypeEnum.class), any(), any());

        // 调用，并断言异常：枚举以外的类型不支持
        assertServiceExceptionCode(() -> query(new AjDataSourceDO().setType("nope").setConfig("{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
    }

    @Test
    public void testQuery_http() {
        String header = "{\"Authorization\":\"Bearer t0ken\"}";
        // mock 数据：创建带请求头的 HTTP 数据源
        Long id = createHttp("res3", header);

        // 调用
        AjHttpRequestConfig config = AjHttpRequestConfig.of(queryConfig(httpExecutor, mapper.selectById(id)));
        // 断言
        assertEquals("http://api.example.com/data", config.getApiUrl());
        assertEquals("POST", config.getMethod());
        assertEquals(header, config.getHeader());
        assertEquals("{\"k\":\"v\"}", config.getBody());
        assertFalse(config.toString().contains("t0ken")); // toString 不输出请求头
    }

    @Test
    public void testQuery_withConfig_noDictCheck() {
        // HTTP 数据集没有已保存的数据源：按给定的配置交给 HTTP 执行器，同源不校验字典
        // mock 方法：字典没有任何类型
        mockTypeDict();
        // 准备参数
        JSONObject config = JSONObject.parseObject(httpConfig("http://api.example.com/x", "GET", "", ""));
        AjDataSourceQuery query = new AjDataSourceQuery().setQuery("{}");

        // 调用
        service.query(AjDataSourceTypeEnum.HTTP, config, query);
        // 断言：编号为 null，配置、请求原样传入；没有读取字典
        verify(httpExecutor).query(isNull(), eq(AjDataSourceTypeEnum.HTTP), same(config), same(query));
        verify(dictDataApi, never()).getDictDataList(any());
    }

    // ========== MongoDB、Redis ==========

    private static String mongoConfig(String connectUrl, String database, String username, String password) {
        JSONObject config = new JSONObject();
        config.put("connectUrl", connectUrl);
        config.put("database", database);
        config.put("username", username);
        config.put("password", password);
        return config.toJSONString();
    }

    private static String redisConfig(String host, String port, String database, String ssl) {
        JSONObject config = new JSONObject();
        config.put("host", host);
        config.put("port", port);
        config.put("database", database);
        config.put("username", "");
        config.put("password", "redis-pass");
        config.put("ssl", ssl);
        return config.toJSONString();
    }

    @Test
    public void testCreate_mongodb_credentialsInUrlRejected() {
        // 调用，并断言异常：连接地址带用户名、口令（含 +srv）时拒绝，错误信息不回显口令
        ServiceException ex = assertServiceExceptionCode(() -> service.createDataSource(saveReq("m1", "mongodb",
                mongoConfig("mongodb://u:s3cret@127.0.0.1:27017/?authSource=admin", "db", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertFalse(ex.getMessage().contains("s3cret"));
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("m2", "mongodb",
                mongoConfig("mongodb+srv://u@cluster0.example.com/", "db", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 调用，并断言异常：不是 MongoDB 连接串、缺数据库
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("m3", "mongodb",
                mongoConfig("http://127.0.0.1:27017", "db", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("m4", "mongodb",
                mongoConfig("mongodb://127.0.0.1:27017", "", "", ""))), AJ_PARAM_REQUIRED);
        // 断言：均未落库
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testTestDataSourceConnection_mongodb() {
        // 调用：连接地址不带账号，账号、口令单独填写
        service.testDataSourceConnection(testReq("mongodb", mongoConfig(" mongodb://127.0.0.1:27017/?authSource=admin ", "report", "reader", "p")));
        // 断言：传给 MongoDB 执行器的配置；toString 不输出连接地址、口令
        ArgumentCaptor<AjMongoConnectionConfig> captor = ArgumentCaptor.forClass(AjMongoConnectionConfig.class);
        verify(mongoExecutor).testConnection(captor.capture());
        AjMongoConnectionConfig config = captor.getValue();
        assertEquals("mongodb://127.0.0.1:27017/?authSource=admin", config.getConnectUrl());
        assertEquals("report", config.getDatabase());
        assertEquals("reader", config.getUsername());
        assertEquals("p", config.getPassword());
        assertFalse(config.toString().contains("127.0.0.1"));
        verifyNoInteractions(jdbcManager, httpExecutor, redisExecutor);
    }

    @Test
    public void testMongodb_driverMissing() {
        // 准备参数：模拟没有安装 MongoDB 驱动，AjMongoExecutor 未创建，路由里没有 MongoDB
        @SuppressWarnings("unchecked")
        Map<AjDataSourceTypeEnum.Family, AjDataSourceExecutor> executors =
                (Map<AjDataSourceTypeEnum.Family, AjDataSourceExecutor>) ReflectionTestUtils.getField(service, "executorMap");
        executors.remove(AjDataSourceTypeEnum.Family.MONGODB);
        try {
            // 调用，并断言异常：选择 MongoDB 时测试连接、保存都提示未安装驱动
            ServiceException ex = assertServiceExceptionCode(() -> service.testDataSourceConnection(testReq("mongodb",
                    mongoConfig("mongodb://127.0.0.1:27017", "report", "", ""))), AJ_DATA_SOURCE_CONNECTION_FAILED);
            assertTrue(ex.getMessage().contains("未安装 MongoDB 驱动"));
            assertServiceExceptionCode(() -> service.createDataSource(saveReq("m1", "mongodb",
                    mongoConfig("mongodb://127.0.0.1:27017", "report", "", ""))), AJ_DATA_SOURCE_CONNECTION_FAILED);
            // 断言
            assertEquals(0, mapper.selectCount());

            // 调用，并断言异常：取数时同样提示未安装驱动；类型停用时先报停用（同原先先校验字典，再判断驱动）
            AjDataSourceDO stored = new AjDataSourceDO().setType("mongodb")
                    .setConfig(mongoConfig("mongodb://127.0.0.1:27017", "report", "", ""));
            assertServiceExceptionCode(() -> query(stored), AJ_DATA_SOURCE_CONNECTION_FAILED);
            // 断言
            mockTypeDict(dictData("redis", "Redis", CommonStatusEnum.ENABLE));
            assertServiceExceptionCode(() -> query(stored), AJ_DATA_SOURCE_TYPE_DISABLED);

            // 调用
            service.testDataSourceConnection(testReq("redis", redisConfig("10.0.0.2", "6379", "", "")));
            // 断言：其他类型不受影响
            verify(redisExecutor).testConnection(any());
            verifyNoInteractions(mongoExecutor);
        } finally {
            executors.put(AjDataSourceTypeEnum.Family.MONGODB, mongoExecutor);
        }
    }

    @Test
    public void testTestDataSourceConnection_redis() {
        // 调用：库编号为空时为 0，ssl 为空时为 false
        service.testDataSourceConnection(testReq("redis", redisConfig(" 10.0.0.2 ", "6380", "", "")));
        // 断言：传给 Redis 执行器的配置；toString 不输出口令
        ArgumentCaptor<AjRedisConnectionConfig> captor = ArgumentCaptor.forClass(AjRedisConnectionConfig.class);
        verify(redisExecutor).testConnection(captor.capture());
        AjRedisConnectionConfig config = captor.getValue();
        assertEquals("10.0.0.2", config.getHost());
        assertEquals(6380, config.getPort());
        assertEquals(0, config.getDatabase());
        assertFalse(config.getSsl());
        assertEquals("redis-pass", config.getPassword());
        assertFalse(config.toString().contains("redis-pass"));
        verifyNoInteractions(jdbcManager, httpExecutor, mongoExecutor);
    }

    @Test
    public void testCreate_redis_invalidConfig() {
        // 调用，并断言异常：缺主机、端口不合法、库编号为负数、ssl 不是 true/false
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r1", "redis", redisConfig("", "6379", "0", "false"))), AJ_PARAM_REQUIRED);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r2", "redis", redisConfig("h", "70000", "0", "false"))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r3", "redis", redisConfig("h", "6379", "-1", "false"))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r4", "redis", redisConfig("h", "6379", "0", "yes"))), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 调用，并断言异常：主机不能带用户名、路径（主机会拼进 redis:// 地址）
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r6", "redis", redisConfig("u:p@h", "6379", "0", "false"))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r7", "redis", redisConfig("h/0", "6379", "0", "false"))), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 调用：合法配置保存成功，取数时交给 Redis 执行器，解析出同样的配置
        Long id = service.createDataSource(saveReq("r5", "redis", redisConfig("h", "6379", "2", "true")));
        AjRedisConnectionConfig config = AjRedisConnectionConfig.of(queryConfig(redisExecutor, mapper.selectById(id)));
        assertEquals(2, config.getDatabase());
        assertTrue(config.getSsl());
        // 断言：不触达 MongoDB、JDBC 执行器
        verifyNoInteractions(jdbcManager, mongoExecutor);
    }

    @Test
    public void testCreate_lenientConfigJson() {
        // 调用：同迁移前 fastjson 1.x API 的宽松解析，连接配置的键不带引号、单引号也可以保存，保存成标准 JSON
        Long id = service.createDataSource(saveReq("r8", "redis", "{host:'localhost',port:6379,database:1,ssl:false}"));
        // 断言：取数时解析出同样的配置
        AjRedisConnectionConfig config = AjRedisConnectionConfig.of(queryConfig(redisExecutor, mapper.selectById(id)));
        assertEquals("localhost", config.getHost());
        assertEquals(6379, config.getPort());
        assertEquals(1, config.getDatabase());
        assertTrue(mapper.selectById(id).getConfig().contains("\"host\":\"localhost\""));
        // 断言：已保存的宽松写法（如从 AJ-Report 迁移来的）取数时同样可以解析
        AjDataSourceDO stored = new AjDataSourceDO().setType("redis").setConfig("{host:'h2',port:6380}");
        assertEquals("h2", AjRedisConnectionConfig.of(queryConfig(redisExecutor, stored)).getHost());

        // 调用，并断言异常：宽松写法不放宽结构校验
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("r9", "redis", "{host:'h',port:70000}")),
                AJ_DATA_SOURCE_CONFIG_INVALID);
    }

    // ========== 类型与宿主字典 ==========

    private static DictDataRespDTO dictData(String value, String label, CommonStatusEnum status) {
        return new DictDataRespDTO().setDictType(AJ_DATA_SOURCE_TYPE).setValue(value).setLabel(label).setStatus(status.getStatus());
    }

    /**
     * 模拟字典 report_aj_data_source_type：列表顺序即字典 sort 顺序（宿主 DictDataApi 已排好序）
     */
    private void mockTypeDict(DictDataRespDTO... list) {
        when(dictDataApi.getDictDataList(AJ_DATA_SOURCE_TYPE)).thenReturn(Arrays.asList(list));
    }

    /**
     * 模拟初始化 SQL 的字典：15 种类型全部启用，名称、顺序与枚举一致（见 AjDataSourceTypeDictSeedTest）
     */
    /**
     * 全部枚举类型的编码，用于 {@link AjDataSourceService#getDataSourceList(Integer, java.util.Collection)}
     */
    private static final List<String> ALL_TYPES = Arrays.stream(AjDataSourceTypeEnum.values())
            .map(AjDataSourceTypeEnum::getType).collect(Collectors.toList());

    private void mockAllTypesEnabled() {
        mockTypeDict(Arrays.stream(AjDataSourceTypeEnum.values()).sorted(Comparator.comparing(AjDataSourceTypeEnum::getSort))
                .map(type -> dictData(type.getType(), type.getName(), CommonStatusEnum.ENABLE)).toArray(DictDataRespDTO[]::new));
    }

    private static List<String> types(List<KeyValue<AjDataSourceTypeEnum, String>> list) {
        return list.stream().map(item -> item.getKey().getType()).collect(Collectors.toList());
    }

    @Test
    public void testGetDataSourceTypeList_seedDict_allTypes() {
        // 初始化 SQL 的字典：15 种类型全部启用，名称、顺序取字典
        // 调用
        List<KeyValue<AjDataSourceTypeEnum, String>> list = service.getDataSourceTypeList();
        // 断言：类型编码、顺序、名称取字典，且读取了字典
        assertEquals(Arrays.asList("mysql", "oracle", "mssqlserver", "postgresql", "dameng", "openGauss", "Kingbase", "sap_hana",
                "elasticsearch_sql", "kudu_impala", "jdbc", "http", "tdengine", "mongodb", "redis"), types(list));
        assertEquals("达梦", list.get(4).getValue());
        assertEquals("人大金仓", list.get(6).getValue());
        assertEquals("SAP HANA", list.get(7).getValue());
        assertEquals("kudu impala", list.get(9).getValue());
        assertEquals("TDengine", list.get(12).getValue());
        assertEquals("MongoDB", list.get(13).getValue());
        assertEquals("Redis", list.get(14).getValue());
        verify(dictDataApi).getDictDataList(AJ_DATA_SOURCE_TYPE);
    }

    @Test
    public void testTdengineType_jdbcFamilyWithWebSocketDefaultForm() {
        // 调用
        AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of("tdengine");
        // 断言：走 JDBC 连接方式；连接表单默认 WebSocket 驱动、taosAdapter 的 6041 端口
        assertSame(AjDataSourceTypeEnum.TDENGINE, type);
        assertTrue(type.isJdbc());
        assertEquals(Arrays.asList("driverName", "jdbcUrl", "username", "password"),
                type.getFormItems().stream().map(AjDataSourceTypeEnum.FormItem::getLabel).collect(Collectors.toList()));
        assertEquals("com.taosdata.jdbc.ws.WebSocketDriver", type.getFormItems().get(0).getValue());
        assertEquals("jdbc:TAOS-WS://127.0.0.1:6041/数据库名", type.getFormItems().get(1).getValue());
    }

    @Test
    public void testGetDataSourceTypeList_dictEmpty_noTypes() {
        // 字典是唯一来源：字典没有数据时没有可用类型，不降级为枚举；新建、取数都按类型未启用拒绝
        // mock 数据：字典正常时先创建一个数据源
        Long id = createMysql("dictEmpty", "p");
        // mock 方法：字典改为没有数据
        mockTypeDict();

        // 调用
        boolean result = service.getDataSourceTypeList().isEmpty();
        // 断言：没有可用类型；新建、取数均按类型未启用拒绝
        assertTrue(result);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("dictEmpty2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"))), AJ_DATA_SOURCE_TYPE_DISABLED);
        assertServiceExceptionCode(() -> query(mapper.selectById(id)), AJ_DATA_SOURCE_TYPE_DISABLED);
    }

    @Test
    public void testGetDataSourceTypeList_dictError_throws() {
        // 读取字典失败：直接抛出，不按「没有可用类型」降级，也不降级为枚举；新增、测试连接、取数都失败，不会静默放行
        // mock 数据
        Long id = createMysql("dictErr", "p");
        // mock 方法：读取字典抛出异常
        when(dictDataApi.getDictDataList(AJ_DATA_SOURCE_TYPE)).thenThrow(new IllegalStateException("db down"));

        // 调用，并断言异常：读类型列表、新增、测试连接、取数都直接抛出
        assertThrows(IllegalStateException.class, () -> service.getDataSourceTypeList());
        assertThrows(IllegalStateException.class,
                () -> service.createDataSource(saveReq("dictErr2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"))));
        assertThrows(IllegalStateException.class, () -> service.testDataSourceConnection(testReq("mysql", jdbcConfig(MYSQL_URL, "root", "p"))));
        assertThrows(IllegalStateException.class, () -> query(mapper.selectById(id)));
        // 断言：没有新增数据源，也没有建立连接（准备数据时的新增只经过配置校验）
        assertEquals(1, mapper.selectCount());
        verifyNoConnection();
    }

    @Test
    public void testGetDataSourceTypeList_dictEnabled_dictOrderAndLabel() {
        // 字典是唯一来源：启用、名称、顺序都取字典；缺失的枚举值不可用；字典值对应不到枚举的没有连接表单，忽略
        // mock 方法：字典里混有启用、停用以及枚举以外的取值，且顺序与枚举不同
        mockTypeDict(dictData("http", "HTTP 接口", CommonStatusEnum.ENABLE),
                dictData("sqlite", "SQLite", CommonStatusEnum.ENABLE), // 枚举没有：忽略
                dictData("mysql", "MySQL", CommonStatusEnum.ENABLE),
                dictData("oracle", "Oracle", CommonStatusEnum.DISABLE), // 停用：不返回
                dictData("dameng", "达梦数据库", CommonStatusEnum.ENABLE));

        // 调用
        List<KeyValue<AjDataSourceTypeEnum, String>> list = service.getDataSourceTypeList();
        // 断言：只返回启用且在枚举内的类型，顺序、名称取字典
        assertEquals(Arrays.asList("http", "mysql", "dameng"), types(list));
        assertEquals(Arrays.asList("HTTP 接口", "MySQL", "达梦数据库"),
                list.stream().map(KeyValue::getValue).collect(Collectors.toList()));
    }

    @Test
    public void testGetDataSourceTypeList_allDisabled_empty() {
        // 字典有数据但全部停用：没有可用类型
        // mock 方法：字典全部停用
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("http", "HTTP", CommonStatusEnum.DISABLE));

        // 调用
        boolean result = service.getDataSourceTypeList().isEmpty();
        // 断言：没有可用类型，新建也被拒绝
        assertTrue(result);
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("allOff", "mysql", jdbcConfig(MYSQL_URL, "root", "p"))), AJ_DATA_SOURCE_TYPE_DISABLED);
    }

    @Test
    public void testCreate_typeEnabledInDict_ok() {
        // mock 方法：字典只启用 mysql
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));

        // 调用
        Long id = createMysql("dictOn", "p");
        // 断言
        assertEquals("mysql", mapper.selectById(id).getType());
    }

    @Test
    public void testCreate_typeDisabledOrMissingInDict_rejected() {
        // mock 方法：mysql 停用，oracle 启用
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("oracle", "Oracle", CommonStatusEnum.ENABLE));

        // 调用，并断言异常
        // 停用
        assertServiceExceptionCode(() -> createMysql("dictOff", "p"), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 字典里没有该取值
        assertServiceExceptionCode(() -> createHttp("dictMissing", "{}"), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 断言：两次均未落库
        assertNull(mapper.selectByCode("dictOff"));
        assertNull(mapper.selectByCode("dictMissing"));
    }

    @Test
    public void testCreate_unknownTypeEnabledInDict_rejectedByEnum() {
        // 字典启用了枚举以外的取值：仍按枚举拒绝，字典不能新增类型
        // mock 方法：字典启用了枚举以外的 sqlite
        mockTypeDict(dictData("sqlite", "SQLite", CommonStatusEnum.ENABLE), dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));

        // 调用，并断言异常：枚举没有的类型仍不被支持
        assertServiceExceptionCode(() -> service.createDataSource(saveReq("sqlite1", "sqlite",
                jdbcConfig("jdbc:sqlite:/tmp/a.db", "", ""))), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        // 断言：类型列表不含 sqlite，也未落库
        assertFalse(types(service.getDataSourceTypeList()).contains("sqlite"));
        assertNull(mapper.selectByCode("sqlite1"));
    }

    @Test
    public void testUpdate_typeDisabledInDict_rejected() {
        // mock 数据：先创建数据源并记下原值
        Long id = createMysql("upOff", "p");
        AjDataSourceDO before = mapper.selectById(id);
        // mock 方法：字典停用 mysql
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE));

        // 准备参数：修改名称
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", ""));
        reqVO.setName("改名");

        // 调用，并断言异常：类型停用时不能修改
        assertServiceExceptionCode(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_TYPE_DISABLED);

        // 未修改；详情、删除不校验字典，仍可查看
        AjDataSourceDO after = service.getDataSource(id);
        assertEquals(before.getName(), after.getName());
        assertEquals(before.getVersion(), after.getVersion());
    }

    @Test
    public void testTestDataSourceConnection_typeDisabledInDict_driverNotCalled() {
        // mock 方法：mysql 停用，http 启用
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("http", "HTTP", CommonStatusEnum.ENABLE));
        // 准备参数：JDBC 测试连接请求
        AjDataSourceTestReqVO jdbcReq = new AjDataSourceTestReqVO();
        jdbcReq.setType("mysql");
        jdbcReq.setConfig(jdbcConfig(MYSQL_URL, "root", "p"));

        // 调用，并断言异常：类型停用时不调用驱动
        assertServiceExceptionCode(() -> service.testDataSourceConnection(jdbcReq), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 断言
        verify(jdbcManager, never()).testConnection(any());

        // 启用的类型照常测试
        AjDataSourceTestReqVO httpReq = new AjDataSourceTestReqVO();
        httpReq.setType("http");
        httpReq.setConfig(httpConfig("http://api.example.com/data", "POST", "{}", "{}"));

        // 调用
        service.testDataSourceConnection(httpReq);
        // 断言
        verify(httpExecutor).execute(eq("http://api.example.com/data"), eq("POST"), any(), eq("{}"));
    }

    @Test
    public void testQuery_typeDisabledInDict_rejected() {
        // mock 数据：创建 JDBC、HTTP 两个数据源
        Long jdbc = createMysql("resOff1", "p");
        Long http = createHttp("resOff2", "{\"X-Key\":\"k\"}");
        // mock 方法：字典停用 mysql、http
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("http", "HTTP", CommonStatusEnum.DISABLE),
                dictData("oracle", "Oracle", CommonStatusEnum.ENABLE));

        // 取数时也拒绝：停用的类型不会交给 JDBC 连接池或 HTTP 客户端

        // 调用，并断言异常
        assertServiceExceptionCode(() -> query(mapper.selectById(jdbc)), AJ_DATA_SOURCE_TYPE_DISABLED);
        assertServiceExceptionCode(() -> query(mapper.selectById(http)), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 枚举以外的取值，仍报不支持
        assertServiceExceptionCode(() -> query(new AjDataSourceDO().setType("sqlite").setConfig("{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        // 断言：没有交给执行器
        verify(jdbcManager, never()).query(any(), any(AjDataSourceTypeEnum.class), any(), any());
        verify(httpExecutor, never()).query(any(), any(), any(), any());
    }

    @Test
    public void testGetDataSourceList_statusAndTypeFiltered() {
        // Service、Mapper 按 status + type in (types) 过滤；状态、可用类型由调用方（Controller 读字典）传入，Service 不读字典
        // mock 数据：开启的 mysql、http，关闭的数据源，以及枚举以外类型的记录
        Long mysql = createMysql("selMysql", "p");
        Long http = createHttp("selHttp", "");
        AjDataSourceSaveReqVO offReq = saveReq("selOff", "http", httpConfig("http://api.example.com/data", "POST", "", "{}"));
        offReq.setStatus(CommonStatusEnum.DISABLE.getStatus());
        service.createDataSource(offReq); // 数据源本身关闭：不返回
        mapper.insert(new AjDataSourceDO().setCode("selUnknown").setName("selUnknown").setType("sqlite")
                .setConfig("{}").setStatus(CommonStatusEnum.ENABLE.getStatus())); // 枚举以外的类型：不在 types 里，不返回
        reset(dictDataApi);

        // 调用：按状态与类型集合过滤
        Set<Long> result2 = ids(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), ALL_TYPES));
        Set<Long> result = ids(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), Collections.singletonList("http")));
        boolean empty = service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), Collections.singletonList("postgresql")).isEmpty();
        // 没有可用类型：直接返回空列表，不查库也不拼 in ()
        boolean empty2 = service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), Collections.emptyList()).isEmpty();
        boolean empty3 = service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), null).isEmpty();
        // 状态由调用方传入：查关闭的只返回关闭的
        int size = service.getDataSourceList(CommonStatusEnum.DISABLE.getStatus(), ALL_TYPES).size();
        String code = service.getDataSourceList(CommonStatusEnum.DISABLE.getStatus(), ALL_TYPES).get(0).getCode();
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(mysql, http)), result2);
        assertEquals(Collections.singleton(http), result);
        assertTrue(empty);
        assertTrue(empty2);
        assertTrue(empty3);
        assertEquals(1, size);
        assertEquals("selOff", code);
        verifyNoInteractions(dictDataApi);
    }

    private static Set<Long> ids(List<AjDataSourceDO> list) {
        return list.stream().map(AjDataSourceDO::getId).collect(Collectors.toSet());
    }

    @Test
    public void testValidateDataSourceQueryable_followsDictNotSourceStatus() {
        // mock 数据：数据源自身关闭（status），类型 mysql
        Long jdbc = createMysql("resQueryable", "p");
        AjDataSourceDO dataSource = mapper.selectById(jdbc).setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用：字典启用 mysql，可以取数；数据源自身的状态不影响（同 query）
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));
        assertEquals(AjDataSourceTypeEnum.MYSQL, service.validateDataSourceQueryable(dataSource));
        // 调用：同一数据源，字典停用 mysql，拒绝，与 query 的错误码相同
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE));
        assertServiceExceptionCode(() -> service.validateDataSourceQueryable(dataSource), AJ_DATA_SOURCE_TYPE_DISABLED);
        assertServiceExceptionCode(() -> query(dataSource), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 枚举以外的取值，仍报不支持
        assertServiceExceptionCode(() -> service.validateDataSourceQueryable(new AjDataSourceDO().setType("sqlite")),
                AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
    }

    @Test
    public void testQuery_dictReEnabled_ok() {
        // mock 数据
        Long jdbc = createMysql("resOn", "p");
        // mock 方法：字典重新启用 mysql
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));

        // 调用
        String result = queryJdbcConfig(mapper.selectById(jdbc)).getPassword();
        // 断言
        assertEquals("p", result);
    }

    /**
     * 断言提示里包含某段文字的小工具
     */
    private static class ServiceExceptionHolder {

        static void assertMessageContains(org.junit.jupiter.api.function.Executable executable, String text) {
            cn.iocoder.yudao.framework.common.exception.ServiceException ex = assertThrows(
                    cn.iocoder.yudao.framework.common.exception.ServiceException.class, executable);
            assertTrue(ex.getMessage().contains(text), ex.getMessage());
        }

    }

}
