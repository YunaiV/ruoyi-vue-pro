package cn.iocoder.yudao.module.report.service.ajreport.datasource;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.interceptor.ForUpdateInnerInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTestReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.datasource.AjDataSourceMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpRequestConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.core.JacksonException;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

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
import static cn.iocoder.yudao.module.report.enums.DictTypeConstants.AJ_DATA_SOURCE_TYPE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport.assertCode;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * {@link AjDataSourceServiceImpl} 的单元测试类：H2 + Mock 的 AjJdbcManager、AjHttpExecutor、DictDataApi。
 * 字典是数据源类型的唯一来源：每个用例默认 mock 字典启用全部 11 种类型（同初始化 SQL），需要时再覆盖
 *
 * @author 芋道源码
 */
@Import({AjDataSourceServiceImpl.class,
        AjDataSourceServiceImplTest.PropertiesConfig.class})
public class AjDataSourceServiceImplTest extends BaseDbUnitTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AjReportProperties.class)
    static class PropertiesConfig {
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
    private MybatisPlusInterceptor mybatisPlusInterceptor;

    @MockitoBean
    private AjJdbcManager jdbcManager;
    @MockitoBean
    private AjHttpExecutor httpExecutor;
    @MockitoBean
    private DictDataApi dictDataApi;

    @BeforeEach
    public void setUp() {
        Mockito.reset(jdbcManager, httpExecutor, dictDataApi);
        mockAllTypesEnabled();
        AjTestSupport.login(1L, "alice", 1L);
    }

    @AfterEach
    public void tearDown() {
        AjTestSupport.logout();
    }

    @Test
    public void testOptimisticLockerRegistered() {
        // 乐观锁插件由宿主 YudaoMybatisAutoConfiguration 统一注册：只有一个，在 ForUpdateInnerInterceptor 之前，ForUpdate 仍是最后一个
        List<InnerInterceptor> inners = mybatisPlusInterceptor.getInterceptors();
        assertEquals(1, inners.stream().filter(inner -> inner instanceof OptimisticLockerInnerInterceptor).count());
        assertInstanceOf(OptimisticLockerInnerInterceptor.class, inners.get(inners.size() - 2));
        assertInstanceOf(ForUpdateInnerInterceptor.class, inners.get(inners.size() - 1));
    }

    // ========== 构造参数 ==========

    private static String jdbcConfig(String url, String username, String password) {
        JSONObject config = new JSONObject(true);
        config.put("driverName", MYSQL_DRIVER);
        config.put("jdbcUrl", url);
        config.put("username", username);
        if (password != null) {
            config.put("password", password);
        }
        return config.toJSONString();
    }

    private static String httpConfig(String apiUrl, String method, String header, String body) {
        JSONObject config = new JSONObject(true);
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
    public void testCreate_mysql_passwordEncrypted() {
        AjDataSourceSaveReqVO reqVO = saveReq("ds1", "mysql", jdbcConfig("  " + MYSQL_URL + " ", "root", "s3cr3t"));

        Long id = service.createDataSource(reqVO);

        AjDataSourceDO db = mapper.selectById(id);
        assertEquals("ds1", db.getCode());
        assertEquals("名称-ds1", db.getName());
        assertEquals("描述", db.getDescription());
        assertEquals("mysql", db.getType());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), db.getStatus());
        assertEquals(0, db.getVersion());
        assertFalse(db.getDeleted());
        // 审计字段由宿主自动填充：创建人、更新人为当前登录用户编号
        assertEquals("1", db.getCreator());
        assertEquals("1", db.getUpdater());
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
        assertEquals(MYSQL_URL, service.resolveJdbcConfig(db).getJdbcUrl());
    }

    @Test
    public void testColumnMapping() {
        // 表列与 DO 字段同名：code、name、description、type、config，没有 source_ 前缀的旧列
        Long id = service.createDataSource(saveReq("col1", "http",
                httpConfig("http://api.example.com/data", "POST", "{\"X-Key\":\"k\"}", "{\"k\":\"v\"}")));
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        Map<String, Object> row = jdbcTemplate.queryForMap("select \"code\", \"name\", \"description\", \"type\", \"config\", "
                + "\"status\", \"version\", \"deleted\" from \"report_aj_data_source\" where \"id\" = ?", id);
        assertEquals("col1", row.get("code"));
        assertEquals("名称-col1", row.get("name"));
        assertEquals("描述", row.get("description"));
        assertEquals("http", row.get("type"));
        assertEquals(mapper.selectById(id).getConfig(), row.get("config"));
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), ((Number) row.get("status")).intValue());
        assertEquals(0, ((Number) row.get("version")).intValue());
        assertEquals(Boolean.FALSE, row.get("deleted"));
        List<String> columns = jdbcTemplate.queryForList("select COLUMN_NAME from INFORMATION_SCHEMA.COLUMNS"
                + " where TABLE_NAME = 'report_aj_data_source'", String.class);
        assertTrue(columns.containsAll(Arrays.asList("code", "name", "description", "type", "config")), columns.toString());
        assertTrue(columns.stream().noneMatch(column -> column.startsWith("source_")), columns.toString());
    }

    @Test
    public void testCreate_status() {
        AjDataSourceSaveReqVO disabled = saveReq("d1", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        AjDataSourceSaveReqVO enabled = saveReq("d0", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        enabled.setStatus(CommonStatusEnum.ENABLE.getStatus());

        assertEquals(CommonStatusEnum.DISABLE.getStatus(), mapper.selectById(service.createDataSource(disabled)).getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), mapper.selectById(service.createDataSource(enabled)).getStatus());
    }

    @Test
    public void testCreate_emptyOrAbsentPassword() {
        Long emptyId = createMysql("e1", "");
        Long absentId = createMysql("e2", null);

        assertEquals("", storedConfig(emptyId).getString("password"));
        assertFalse(storedConfig(absentId).containsKey("password"));
    }

    @Test
    public void testCreate_encLikeValue_storedAsIs() {
        // 不再加密：形如 ENC(...) 的口令、请求体也只是普通文本，原样保存
        Long jdbcId = createMysql("enc1", "ENC(abc)");
        Long httpId = service.createDataSource(saveReq("enc2", "http",
                httpConfig("http://api.example.com/data", "POST", "", "ENC(abc)")));

        assertEquals("ENC(abc)", storedConfig(jdbcId).getString("password"));
        assertEquals("ENC(abc)", storedConfig(httpId).getString("body"));
    }

    @Test
    public void testCreate_http_headerBodyStoredAsIs() {
        String header = "{\"Authorization\":\"Bearer t0ken\"}";

        Long id = createHttp("h1", header);

        JSONObject stored = storedConfig(id);
        assertEquals(header, stored.getString("header"));
        assertEquals("{\"k\":\"v\"}", stored.getString("body"));
        assertEquals("http://api.example.com/data", stored.getString("apiUrl"));
        assertEquals("POST", stored.getString("method"));
    }

    @Test
    public void testCreate_http_headerAsJsonObject_storedAsString() {
        JSONObject config = new JSONObject(true);
        config.put("apiUrl", "http://api.example.com/data");
        config.put("method", "GET");
        config.put("header", JSONObject.parseObject("{\"X-Token\":\"abc123\"}"));
        config.put("body", "");

        Long id = service.createDataSource(saveReq("h2", "http", config.toJSONString()));

        // 请求头对象按 JSON 字符串保存
        assertEquals("{\"X-Token\":\"abc123\"}", storedConfig(id).getString("header"));
    }

    @Test
    public void testCreate_http_emptyHeaderKeptEmpty() {
        Long id = createHttp("h3", "");

        assertEquals("", storedConfig(id).getString("header"));
    }

    @Test
    public void testCreate_elasticsearch_http() {
        Long id = service.createDataSource(saveReq("es1", "elasticsearch_sql",
                httpConfig("http://api.example.com/_xpack/sql?format=json", "POST", "{\"Content-Type\":\"application/json\"}", "{\"query\":\"select 1\"}")));

        assertEquals("elasticsearch_sql", mapper.selectById(id).getType());
    }

    @Test
    public void testCreate_codeDuplicate() {
        createMysql("dup", "p");
        AjDataSourceSaveReqVO disabled = saveReq("dup2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        service.createDataSource(disabled);

        // 应用层校验编码唯一；关闭的数据源同样占用编码
        assertServiceException(() -> createMysql("dup", "p"), AJ_DATA_SOURCE_CODE_DUPLICATE);
        assertServiceException(() -> createMysql("dup2", "p"), AJ_DATA_SOURCE_CODE_DUPLICATE);
        assertEquals(2, mapper.selectCount());
    }

    @Test
    public void testCreate_typeNotSupported() {
        assertCode(() -> service.createDataSource(saveReq("t1", "mongodb", "{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertCode(() -> service.createDataSource(saveReq("t1", "MySQL", "{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED); // 区分大小写
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testCreate_configNotJson() {
        // 非法 JSON、非对象直接抛解析异常，不翻译
        for (String bad : Arrays.asList("not json", "[1,2]", "\"str\"", "{\"a\":", "123")) {
            assertThrows(JSONException.class, () -> service.createDataSource(saveReq("j1", "mysql", bad)), bad);
        }
        // 文本 null 解析出空对象，按空配置拒绝，不能静默通过
        assertCode(() -> service.createDataSource(saveReq("j1", "mysql", "null")), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testCreate_jdbc_missingRequiredKeys() {
        JSONObject noDriver = JSONObject.parseObject(jdbcConfig(MYSQL_URL, "root", "p"));
        noDriver.remove("driverName");
        JSONObject noUrl = JSONObject.parseObject(jdbcConfig(MYSQL_URL, "root", "p"));
        noUrl.put("jdbcUrl", "   ");

        assertCode(() -> service.createDataSource(saveReq("r1", "mysql", noDriver.toJSONString())), AJ_PARAM_REQUIRED);
        ServiceExceptionHolder.assertMessageContains(() -> service.createDataSource(saveReq("r1", "mysql", noDriver.toJSONString())), "driverName");
        ServiceExceptionHolder.assertMessageContains(() -> service.createDataSource(saveReq("r1", "mysql", noUrl.toJSONString())), "jdbcUrl");
        assertEquals(0, mapper.selectCount());
    }

    @Test
    public void testCreate_http_missingRequiredKeys() {
        String full = httpConfig("http://api.example.com/x", "GET", "", "");
        for (String key : Arrays.asList("apiUrl", "method", "header", "body")) {
            JSONObject config = JSONObject.parseObject(full);
            config.remove(key);
            ServiceExceptionHolder.assertMessageContains(() -> service.createDataSource(saveReq("m_" + key, "http", config.toJSONString())), key);
        }
        // header、body 只要键存在，空串也可以
        assertDoesNotThrow(() -> service.createDataSource(saveReq("m_ok", "http", full)));
        assertEquals(1, mapper.selectCount());
    }

    @Test
    public void testCreate_http_methodNotAllowed() {
        // 同 AJ：后端按 HttpMethod 枚举接受 GET、HEAD、POST、PUT、PATCH、DELETE、OPTIONS、TRACE，其他方式拒绝
        assertCode(() -> service.createDataSource(saveReq("m1", "http",
                httpConfig("http://api.example.com/x", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
    }

    @Test
    public void testReqVO_configTooLong() {
        // 连接配置的长度由请求 VO 校验（不超过 config 列长度 2048），保存、测试连接都覆盖；Service 不再判断长度
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        String tooLong = jdbcConfig(MYSQL_URL, "root", StrUtil.repeat('p', AjDataSourceDO.CONFIG_MAX_LENGTH));
        assertTrue(tooLong.length() > AjDataSourceDO.CONFIG_MAX_LENGTH);
        String maxLength = StrUtil.repeat('x', AjDataSourceDO.CONFIG_MAX_LENGTH);

        Set<ConstraintViolation<AjDataSourceSaveReqVO>> saveViolations = validator.validateProperty(
                saveReq("long1", "mysql", tooLong), "config");
        assertEquals(1, saveViolations.size());
        assertEquals("连接配置长度不能超过 2048", saveViolations.iterator().next().getMessage());
        assertTrue(validator.validateProperty(saveReq("long1", "mysql", maxLength), "config").isEmpty());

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
        // JDBC：driverName、jdbcUrl 必填
        assertCode(() -> service.createDataSource(saveReq("o1", "mysql",
                "{\"driverName\":\"" + MYSQL_DRIVER + "\",\"jdbcUrl\":\" \"}")), AJ_PARAM_REQUIRED);
        assertCode(() -> service.createDataSource(saveReq("o2", "mysql",
                "{\"jdbcUrl\":\"" + MYSQL_URL + "\"}")), AJ_PARAM_REQUIRED);
        // HTTP：四个键都要有，请求方式受限，请求头必须是 JSON
        assertCode(() -> service.createDataSource(saveReq("o3", "http",
                "{\"apiUrl\":\"http://api.example.com/x\",\"method\":\"GET\",\"body\":\"\"}")), AJ_PARAM_REQUIRED);
        assertCode(() -> service.createDataSource(saveReq("o4", "http",
                httpConfig("http://api.example.com/x", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertHeaderParseError(() -> service.createDataSource(saveReq("o7", "http",
                httpConfig("http://api.example.com/x", "GET", "not json", ""))));
        assertHeaderParseError(() -> service.createDataSource(saveReq("o8", "http",
                httpConfig("http://api.example.com/x", "GET", "[1]", ""))));
        assertEquals(0, mapper.selectCount());
        verifyNoInteractions(jdbcManager, httpExecutor);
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
        assertEquals(3, mapper.selectCount());
        verifyNoInteractions(jdbcManager, httpExecutor);
    }

    @Test
    public void testCreate_http_placeholdersAllowedInUrlAndHeader() {
        // 保存时还没有参数值：地址、请求头里的 ${参数} 占位符原样保存，请求头先替换再校验 JSON
        Long id = service.createDataSource(saveReq("ph1", "http", httpConfig("http://api.example.com/x/${id}?q=${q}", "GET",
                "{\"X-Token\":\"${token}\"}", "${body}")));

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
        // HTTP 类型的配置里带了 password 键：原样保存（返回前端时由 Controller 清空）
        JSONObject config = JSONObject.parseObject(httpConfig("http://api.example.com/x", "GET", "", ""));
        config.put("password", "http-pass");
        Long id = service.createDataSource(saveReq("hp1", "http", config.toJSONString()));

        assertEquals("http-pass", storedConfig(id).getString("password"));
    }

    // ========== 修改 ==========

    @Test
    public void testUpdate_success() {
        Long id = createMysql("up1", "old-pass");
        AjTestSupport.login(2L, "bob", 1L);
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig("jdbc:mysql://10.1.2.3:3306/db2", "admin", "new-pass"));
        reqVO.setName("新名称");
        reqVO.setDescription(null);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        service.updateDataSource(reqVO);

        AjDataSourceDO db = mapper.selectById(id);
        assertEquals("新名称", db.getName());
        assertEquals("", db.getDescription());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), db.getStatus());
        assertEquals(1, db.getVersion());
        // 更新人为修改时的登录用户，创建人不变
        assertEquals("2", db.getUpdater());
        assertEquals("1", db.getCreator());
        assertEquals("up1", db.getCode());
        assertEquals("mysql", db.getType());
        JSONObject stored = JSONObject.parseObject(db.getConfig());
        assertEquals("jdbc:mysql://10.1.2.3:3306/db2", stored.getString("jdbcUrl"));
        assertEquals("admin", stored.getString("username"));
        assertEquals("new-pass", stored.getString("password"));
        verify(jdbcManager).removePool(id);
    }

    @Test
    public void testUpdate_versionConflict() {
        Long id = createMysql("up2", "p");
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setName("第一次");
        service.updateDataSource(reqVO); // 版本 0 -> 1
        Mockito.reset(jdbcManager);

        // 再用旧版本号提交：乐观锁不更新，内容保持第一次修改的结果
        reqVO.setVersion(0);
        reqVO.setName("第二次");
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_VERSION_CONFLICT);

        AjDataSourceDO db = mapper.selectById(id);
        assertEquals(1, db.getVersion());
        assertEquals("第一次", db.getName());
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testUpdate_versionRequired() {
        Long id = createMysql("up3", "p");
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setVersion(null);

        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_VERSION_REQUIRED);
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testUpdate_status() {
        // 状态必填，修改时按提交的值更新
        AjDataSourceSaveReqVO createReqVO = saveReq("up4", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        createReqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        Long id = service.createDataSource(createReqVO);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), mapper.selectById(id).getStatus());
        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p2"));
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        service.updateDataSource(reqVO);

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
        for (String type : Arrays.asList("mongodb", "MySQL")) {
            reqVO.setType(type);
            assertEquals(1, validator.validateProperty(reqVO, "type").size(), type);
        }

        AjDataSourceTestReqVO testReqVO = new AjDataSourceTestReqVO();
        testReqVO.setType("nope");
        assertEquals(1, validator.validateProperty(testReqVO, "type").size());
        testReqVO.setType("http");
        assertTrue(validator.validateProperty(testReqVO, "type").isEmpty());
    }

    @Test
    public void testUpdate_notExists() {
        AjDataSourceSaveReqVO reqVO = saveReq("none", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        reqVO.setId(404L);
        reqVO.setVersion(1);
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_NOT_EXISTS);

        reqVO.setId(null);
        assertServiceException(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_NOT_EXISTS);
    }

    @Test
    public void testUpdate_codeAndTypeImmutable() {
        Long id = createMysql("up5", "p");
        AjDataSourceSaveReqVO changeCode = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p"));
        changeCode.setCode("up5-new");
        AjDataSourceSaveReqVO changeType = updateReq(id, jdbcConfig(MYSQL_URL, "root", "p"));
        changeType.setType("postgresql");

        assertServiceException(() -> service.updateDataSource(changeCode), AJ_DATA_SOURCE_IMMUTABLE);
        assertServiceException(() -> service.updateDataSource(changeType), AJ_DATA_SOURCE_IMMUTABLE);

        AjDataSourceDO db = mapper.selectById(id);
        assertEquals("up5", db.getCode());
        assertEquals("mysql", db.getType());
        assertEquals(0, db.getVersion());
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testUpdate_blankPassword_savedAsEmpty_notReused() {
        // 同 infra 数据源：修改时按提交的值保存，留空即空口令，不沿用已保存的口令
        Long id = createMysql("up6", "old-pass");

        service.updateDataSource(updateReq(id, jdbcConfig(MYSQL_URL, "root", "")));
        assertEquals("", storedConfig(id).getString("password"));

        updateMysqlPassword(id, "old-pass");
        service.updateDataSource(updateReq(id, jdbcConfig(MYSQL_URL, "root", null)));
        assertFalse(storedConfig(id).containsKey("password"));
        assertEquals(3, mapper.selectById(id).getVersion());
    }

    private void updateMysqlPassword(Long id, String password) {
        service.updateDataSource(updateReq(id, jdbcConfig(MYSQL_URL, "root", password)));
        assertEquals(password, storedConfig(id).getString("password"));
    }

    @Test
    public void testUpdate_changedTarget_oldHadNoPassword_ok() {
        Long id = createMysql("up8", "");

        service.updateDataSource(updateReq(id, jdbcConfig("jdbc:mysql://10.9.9.9:3306/db", "other", "")));

        assertEquals("jdbc:mysql://10.9.9.9:3306/db", storedConfig(id).getString("jdbcUrl"));
    }

    @Test
    public void testUpdate_http_headerReplaced_andMethodValidated() {
        Long id = createHttp("up9", "{\"Authorization\":\"Bearer old\"}");
        String newHeader = "{\"Authorization\":\"Bearer new\"}";

        service.updateDataSource(updateReq(id, httpConfig("http://api.example.com/v2", "GET", newHeader, "")));

        JSONObject stored = storedConfig(id);
        assertEquals("http://api.example.com/v2", stored.getString("apiUrl"));
        assertEquals(newHeader, stored.getString("header"));
        verify(jdbcManager).removePool(id);
        assertCode(() -> service.updateDataSource(updateReq(id,
                httpConfig("http://api.example.com/v2", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
    }

    @Test
    public void testUpdate_validationFailure_leavesRowUntouched() {
        Long id = createMysql("up10", "p");
        String before = mapper.selectById(id).getConfig();

        assertCode(() -> service.updateDataSource(updateReq(id, "{\"driverName\":\"" + MYSQL_DRIVER + "\"}")), AJ_PARAM_REQUIRED);
        assertThrows(JSONException.class, () -> service.updateDataSource(updateReq(id, "oops")));

        assertEquals(before, mapper.selectById(id).getConfig());
        assertEquals(0, mapper.selectById(id).getVersion());
        verify(jdbcManager, never()).removePool(anyLong());
    }

    // ========== 删除 ==========

    @Test
    public void testDelete_success() {
        Long id = createMysql("del1", "p");

        service.deleteDataSource(id);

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
        assertServiceException(() -> service.deleteDataSource(404L), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceException(() -> service.deleteDataSource(null), AJ_DATA_SOURCE_NOT_EXISTS);
        verify(jdbcManager, never()).removePool(anyLong());
    }

    @Test
    public void testDeleteList_success() {
        Long id1 = createMysql("dl1", "p");
        Long id2 = createMysql("dl2", "p");
        Long keep = createMysql("dl3", "p");

        service.deleteDataSourceList(Arrays.asList(id1, id2));

        assertNull(mapper.selectById(id1));
        assertNull(mapper.selectById(id2));
        assertNotNull(mapper.selectById(keep));
        verify(jdbcManager).removePool(id1);
        verify(jdbcManager).removePool(id2);
        verify(jdbcManager, never()).removePool(keep);
    }

    @Test
    public void testDeleteList_emptyAndNotExists() {
        service.deleteDataSourceList(null);
        service.deleteDataSourceList(Collections.emptyList());
        verifyNoInteractions(jdbcManager);

        assertServiceException(() -> service.deleteDataSourceList(Collections.singletonList(404L)), AJ_DATA_SOURCE_NOT_EXISTS);
    }

    // ========== 查询 ==========

    @Test
    public void testGetDataSource() {
        Long id = createMysql("get1", "p");

        assertEquals("get1", service.getDataSource(id).getCode());
        assertNull(service.getDataSource(404L));
    }

    @Test
    public void testGetDataSourcePage_filtersAndOrder() {
        Long a = createMysql("page_a", "p");
        Long b = createMysql("page_b", "p");
        Long c = service.createDataSource(saveReq("other_c", "postgresql",
                jdbcConfigFor("org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:3306/x")));
        // 更新时间：b 最新，a 最旧
        setUpdateTime(a, LocalDateTime.of(2024, 1, 1, 0, 0));
        setUpdateTime(c, LocalDateTime.of(2024, 6, 1, 0, 0));
        setUpdateTime(b, LocalDateTime.of(2024, 12, 1, 0, 0));

        PageResult<AjDataSourceDO> all = service.getDataSourcePage(new AjDataSourcePageReqVO());
        assertEquals(3, all.getTotal());
        assertEquals(Arrays.asList(b, c, a), idsOf(all));

        AjDataSourcePageReqVO byCode = new AjDataSourcePageReqVO();
        byCode.setCode("page_");
        assertEquals(Arrays.asList(b, a), idsOf(service.getDataSourcePage(byCode)));

        AjDataSourcePageReqVO byName = new AjDataSourcePageReqVO();
        byName.setName("other");
        assertEquals(Collections.singletonList(c), idsOf(service.getDataSourcePage(byName)));

        AjDataSourcePageReqVO byType = new AjDataSourcePageReqVO();
        byType.setType("postgresql");
        assertEquals(Collections.singletonList(c), idsOf(service.getDataSourcePage(byType)));
        byType.setType("post"); // 类型是等值，不模糊
        assertEquals(0, service.getDataSourcePage(byType).getTotal());

        AjDataSourcePageReqVO paged = new AjDataSourcePageReqVO();
        paged.setPageNo(2);
        paged.setPageSize(2);
        PageResult<AjDataSourceDO> page2 = service.getDataSourcePage(paged);
        assertEquals(3, page2.getTotal());
        assertEquals(Collections.singletonList(a), idsOf(page2));
    }

    private static String jdbcConfigFor(String driver, String url) {
        JSONObject config = new JSONObject(true);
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
        Long enabled1 = createMysql("en1", "p");
        AjDataSourceSaveReqVO disabledReq = saveReq("en2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        disabledReq.setStatus(CommonStatusEnum.DISABLE.getStatus());
        service.createDataSource(disabledReq);
        Long enabled3 = createHttp("en3", "");

        List<AjDataSourceDO> list = service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), ALL_TYPES);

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
        Long id = createMysql("byc", "p");

        assertEquals(id, service.getRequiredDataSourceByCode("byc").getId());
        assertServiceException(() -> service.getRequiredDataSourceByCode("nope"), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceException(() -> service.getRequiredDataSourceByCode(" "), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceException(() -> service.getRequiredDataSourceByCode(null), AJ_DATA_SOURCE_NOT_EXISTS);

        // 同源，关闭的数据源仍按编码取到、解析连接配置：只是不出现在新选列表里，已绑定的数据集照常取数
        AjDataSourceSaveReqVO offReq = saveReq("bycOff", "mysql", jdbcConfig(MYSQL_URL, "root", "p"));
        offReq.setStatus(CommonStatusEnum.DISABLE.getStatus());
        Long offId = service.createDataSource(offReq);
        AjDataSourceDO off = service.getRequiredDataSourceByCode("bycOff");
        assertEquals(offId, off.getId());
        assertEquals("p", service.resolveJdbcConfig(off).getPassword());
    }

    // ========== 测试连接 ==========

    private static AjDataSourceTestReqVO testReq(String type, String config) {
        AjDataSourceTestReqVO reqVO = new AjDataSourceTestReqVO();
        reqVO.setType(type);
        reqVO.setConfig(config);
        return reqVO;
    }

    @Test
    public void testTestConnection_jdbc_passesDecryptedConfig() {
        service.testConnection(testReq("mysql", jdbcConfig("  " + MYSQL_URL + " ", "root", "typed-pass")));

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
    public void testTestConnection_jdbc_editing_blankPasswordNotReused() {
        // 编辑已有数据源时测试：请求只有类型、配置，按提交的空口令测试
        createMysql("tc1", "stored-pass");

        service.testConnection(testReq("mysql", jdbcConfig(MYSQL_URL, "root", "")));

        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        assertEquals("", captor.getValue().getPassword()); // 按提交的空口令测试，不用库里的口令
    }

    @Test
    public void testTestConnection_jdbc_editing_typedPasswordWins() {
        createMysql("tc2", "stored-pass");

        service.testConnection(testReq("mysql", jdbcConfig("jdbc:mysql://10.0.0.1:3306/db", "other", "typed")));

        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        assertEquals("typed", captor.getValue().getPassword());
    }

    @Test
    public void testTestConnection_otherTypeThanSaved_testsSubmittedConfig() {
        // 同源：测试连接只看提交的类型、配置，与已保存的数据源无关（原先带编号时要求类型一致）；修改时类型不可变仍由 updateDataSource 校验
        createMysql("tc4", "p");

        service.testConnection(testReq("postgresql", jdbcConfigFor("org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:3306/x")));

        ArgumentCaptor<AjJdbcConnectionConfig> captor = ArgumentCaptor.forClass(AjJdbcConnectionConfig.class);
        verify(jdbcManager).testConnection(captor.capture());
        assertEquals("postgresql", captor.getValue().getSourceType());
        assertEquals("jdbc:postgresql://127.0.0.1:3306/x", captor.getValue().getJdbcUrl());
    }

    @Test
    public void testTestConnection_invalidInputs() {
        assertCode(() -> service.testConnection(testReq("nope", "{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertThrows(JSONException.class, () -> service.testConnection(testReq("mysql", "not json")));
        assertCode(() -> service.testConnection(testReq("mysql", "{}")), AJ_PARAM_REQUIRED);
        // 基础配置校验失败时不触发任何连接
        assertCode(() -> service.testConnection(testReq("http", httpConfig("http://api.example.com/", "CONNECT", "", ""))), AJ_DATA_SOURCE_CONFIG_INVALID);
        assertHeaderParseError(() -> service.testConnection(testReq("http", httpConfig("http://api.example.com/", "GET", "[1]", ""))));
        verifyNoInteractions(jdbcManager, httpExecutor);
    }

    @Test
    public void testTestConnection_jdbcFailurePropagates() {
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "refused"))
                .when(jdbcManager).testConnection(any());

        assertCode(() -> service.testConnection(testReq("mysql", jdbcConfig(MYSQL_URL, "root", "p"))), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    @Test
    public void testTestConnection_http() {
        service.testConnection(testReq("http", httpConfig("http://api.example.com/ping", "post",
                "{\"X-A\":\"1\",\"X-B\":2}", "{\"q\":1}")));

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
    public void testParseHeaders() {
        // 空串、null 文本：没有请求头
        assertTrue(AjDataSourceServiceImpl.parseHeaders("").isEmpty());
        assertTrue(AjDataSourceServiceImpl.parseHeaders(" ").isEmpty());
        assertTrue(AjDataSourceServiceImpl.parseHeaders("null").isEmpty());
        // 宿主 JsonUtils 解析：数字、布尔转成字符串，null 保留（由 AjHttpExecutor 按空串发送）
        Map<String, String> headers = AjDataSourceServiceImpl.parseHeaders(
                "{\"a\":1,\"b\":true,\"e\":null,\"f\":\"x\",\"g\":1.5}");
        assertEquals("1", headers.get("a"));
        assertEquals("true", headers.get("b"));
        assertTrue(headers.containsKey("e"));
        assertNull(headers.get("e"));
        assertEquals("x", headers.get("f"));
        assertEquals("1.5", headers.get("g"));
        // 嵌套对象、数组：按 JsonUtils（Jackson）规则不能转成字符串，报解析异常
        assertHeaderParseError(() -> AjDataSourceServiceImpl.parseHeaders("{\"c\":{\"d\":2}}"));
        assertHeaderParseError(() -> AjDataSourceServiceImpl.parseHeaders("{\"c\":[1]}"));
        // 不是 JSON 对象：直接抛解析异常
        assertHeaderParseError(() -> AjDataSourceServiceImpl.parseHeaders("[1]"));
        assertHeaderParseError(() -> AjDataSourceServiceImpl.parseHeaders("x"));
        assertHeaderParseError(() -> AjDataSourceServiceImpl.parseHeaders("{\"a\":"));
    }

    /**
     * 请求头由 JsonUtils 解析：失败时抛 RuntimeException，原因是 Jackson 的解析异常
     */
    private static void assertHeaderParseError(org.junit.jupiter.api.function.Executable executable) {
        RuntimeException ex = assertThrows(RuntimeException.class, executable);
        assertInstanceOf(JacksonException.class, ex.getCause(), String.valueOf(ex));
    }

    @Test
    public void testTestConnection_http_emptyHeader_savedHeaderNotReused() {
        createHttp("tc5", "{\"Authorization\":\"x\"}");

        // 已保存的请求头不沿用：按提交的空请求头测试
        service.testConnection(testReq("http", httpConfig("http://api.example.com/ping", "GET", "", "")));

        verify(httpExecutor).execute(eq("http://api.example.com/ping"), eq("GET"), eq(new LinkedHashMap<>()), eq(""));
    }

    @Test
    public void testTestConnection_http_failurePropagates() {
        when(httpExecutor.execute(any(), any(), any(), any())).thenThrow(
                cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(AJ_DATA_SOURCE_CONNECTION_FAILED, "HTTP 500"));

        assertCode(() -> service.testConnection(testReq("http", httpConfig("http://api.example.com/p", "GET", "", ""))), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    // ========== 内部解析 ==========

    @Test
    public void testResolveJdbcConfig() {
        Long id = createMysql("res1", "plain-pass");

        AjJdbcConnectionConfig config = service.resolveJdbcConfig(mapper.selectById(id));

        assertEquals("mysql", config.getSourceType());
        assertEquals(MYSQL_DRIVER, config.getDriverName());
        assertEquals(MYSQL_URL, config.getJdbcUrl());
        assertEquals("root", config.getUsername());
        assertEquals("plain-pass", config.getPassword());
    }

    @Test
    public void testResolveJdbcConfig_legacyPlainAndMissingPassword() {
        AjDataSourceDO legacy = new AjDataSourceDO().setType("mysql")
                .setConfig(jdbcConfig(" " + MYSQL_URL + " ", "root", "legacy-plain"));
        assertEquals("legacy-plain", service.resolveJdbcConfig(legacy).getPassword());
        assertEquals(MYSQL_URL, service.resolveJdbcConfig(legacy).getJdbcUrl());

        AjDataSourceDO noPwd = new AjDataSourceDO().setType("mysql").setConfig(jdbcConfig(MYSQL_URL, "root", null));
        assertNull(service.resolveJdbcConfig(noPwd).getPassword());
    }

    @Test
    public void testResolveJdbcConfig_wrongType() {
        Long http = createHttp("res2", "");

        assertCode(() -> service.resolveJdbcConfig(mapper.selectById(http)), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertCode(() -> service.resolveJdbcConfig(new AjDataSourceDO().setType("nope").setConfig("{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
    }

    @Test
    public void testResolveHttpConfig() {
        String header = "{\"Authorization\":\"Bearer t0ken\"}";
        Long id = createHttp("res3", header);

        AjHttpRequestConfig config = service.resolveHttpConfig(mapper.selectById(id));

        assertEquals("http://api.example.com/data", config.getApiUrl());
        assertEquals("POST", config.getMethod());
        assertEquals(header, config.getHeader());
        assertEquals("{\"k\":\"v\"}", config.getBody());
        assertFalse(config.toString().contains("t0ken")); // toString 不输出请求头
    }

    @Test
    public void testResolveHttpConfig_wrongType() {
        Long jdbc = createMysql("res4", "p");

        assertCode(() -> service.resolveHttpConfig(mapper.selectById(jdbc)), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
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
     * 模拟初始化 SQL 的字典：11 种类型全部启用，名称、顺序与枚举一致（见 AjDataSourceTypeDictSeedTest）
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
        // 初始化 SQL 的字典：11 种类型全部启用，名称、顺序取字典
        List<KeyValue<AjDataSourceTypeEnum, String>> list = service.getDataSourceTypeList();

        assertEquals(Arrays.asList("mysql", "oracle", "mssqlserver", "postgresql", "dameng", "openGauss", "Kingbase",
                "elasticsearch_sql", "kudu_impala", "jdbc", "http"), types(list));
        assertEquals("达梦", list.get(4).getValue());
        assertEquals("人大金仓", list.get(6).getValue());
        assertEquals("kudu impala", list.get(8).getValue());
        verify(dictDataApi).getDictDataList(AJ_DATA_SOURCE_TYPE);
    }

    @Test
    public void testGetDataSourceTypeList_dictEmpty_noTypes() {
        // 字典是唯一来源：字典没有数据时没有可用类型，不降级为枚举；新建、取数都按类型未启用拒绝
        Long id = createMysql("dictEmpty", "p");
        mockTypeDict();

        assertTrue(service.getDataSourceTypeList().isEmpty());
        assertCode(() -> service.createDataSource(saveReq("dictEmpty2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"))), AJ_DATA_SOURCE_TYPE_DISABLED);
        assertCode(() -> service.resolveJdbcConfig(mapper.selectById(id)), AJ_DATA_SOURCE_TYPE_DISABLED);
    }

    @Test
    public void testGetDataSourceTypeList_dictError_throws() {
        // 读取字典失败：直接抛出，不按「没有可用类型」降级，也不降级为枚举；新增、测试连接、取数都失败，不会静默放行
        Long id = createMysql("dictErr", "p");
        when(dictDataApi.getDictDataList(AJ_DATA_SOURCE_TYPE)).thenThrow(new IllegalStateException("db down"));

        assertThrows(IllegalStateException.class, () -> service.getDataSourceTypeList());
        assertThrows(IllegalStateException.class,
                () -> service.createDataSource(saveReq("dictErr2", "mysql", jdbcConfig(MYSQL_URL, "root", "p"))));
        assertThrows(IllegalStateException.class, () -> service.testConnection(testReq("mysql", jdbcConfig(MYSQL_URL, "root", "p"))));
        assertThrows(IllegalStateException.class, () -> service.resolveJdbcConfig(mapper.selectById(id)));
        assertEquals(1, mapper.selectCount());
        verifyNoInteractions(jdbcManager);
    }

    @Test
    public void testGetDataSourceTypeList_dictEnabled_dictOrderAndLabel() {
        // 字典是唯一来源：启用、名称、顺序都取字典；缺失的枚举值不可用；字典值对应不到枚举的没有连接表单，忽略
        mockTypeDict(dictData("http", "HTTP 接口", CommonStatusEnum.ENABLE),
                dictData("sqlite", "SQLite", CommonStatusEnum.ENABLE), // 枚举没有：忽略
                dictData("mysql", "MySQL", CommonStatusEnum.ENABLE),
                dictData("oracle", "Oracle", CommonStatusEnum.DISABLE), // 停用：不返回
                dictData("dameng", "达梦数据库", CommonStatusEnum.ENABLE));

        List<KeyValue<AjDataSourceTypeEnum, String>> list = service.getDataSourceTypeList();

        assertEquals(Arrays.asList("http", "mysql", "dameng"), types(list));
        assertEquals(Arrays.asList("HTTP 接口", "MySQL", "达梦数据库"),
                list.stream().map(KeyValue::getValue).collect(Collectors.toList()));
    }

    @Test
    public void testGetDataSourceTypeList_allDisabled_empty() {
        // 字典有数据但全部停用：没有可用类型
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("http", "HTTP", CommonStatusEnum.DISABLE));

        assertTrue(service.getDataSourceTypeList().isEmpty());
        assertCode(() -> service.createDataSource(saveReq("allOff", "mysql", jdbcConfig(MYSQL_URL, "root", "p"))), AJ_DATA_SOURCE_TYPE_DISABLED);
    }

    @Test
    public void testCreate_typeEnabledInDict_ok() {
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));

        Long id = createMysql("dictOn", "p");

        assertEquals("mysql", mapper.selectById(id).getType());
    }

    @Test
    public void testCreate_typeDisabledOrMissingInDict_rejected() {
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("oracle", "Oracle", CommonStatusEnum.ENABLE));

        // 停用
        assertCode(() -> createMysql("dictOff", "p"), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 字典里没有该取值
        assertCode(() -> createHttp("dictMissing", "{}"), AJ_DATA_SOURCE_TYPE_DISABLED);
        assertNull(mapper.selectByCode("dictOff"));
        assertNull(mapper.selectByCode("dictMissing"));
    }

    @Test
    public void testCreate_unknownTypeEnabledInDict_rejectedByEnum() {
        // 字典启用了枚举以外的取值：仍按枚举拒绝，字典不能新增类型
        mockTypeDict(dictData("sqlite", "SQLite", CommonStatusEnum.ENABLE), dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));

        assertCode(() -> service.createDataSource(saveReq("sqlite1", "sqlite",
                jdbcConfig("jdbc:sqlite:/tmp/a.db", "", ""))), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertFalse(types(service.getDataSourceTypeList()).contains("sqlite"));
        assertNull(mapper.selectByCode("sqlite1"));
    }

    @Test
    public void testUpdate_typeDisabledInDict_rejected() {
        Long id = createMysql("upOff", "p");
        AjDataSourceDO before = mapper.selectById(id);
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE));

        AjDataSourceSaveReqVO reqVO = updateReq(id, jdbcConfig(MYSQL_URL, "root", ""));
        reqVO.setName("改名");
        assertCode(() -> service.updateDataSource(reqVO), AJ_DATA_SOURCE_TYPE_DISABLED);

        // 未修改；详情、删除不校验字典，仍可查看
        AjDataSourceDO after = service.getDataSource(id);
        assertEquals(before.getName(), after.getName());
        assertEquals(before.getVersion(), after.getVersion());
    }

    @Test
    public void testTestConnection_typeDisabledInDict_driverNotCalled() {
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("http", "HTTP", CommonStatusEnum.ENABLE));
        AjDataSourceTestReqVO jdbcReq = new AjDataSourceTestReqVO();
        jdbcReq.setType("mysql");
        jdbcReq.setConfig(jdbcConfig(MYSQL_URL, "root", "p"));

        assertCode(() -> service.testConnection(jdbcReq), AJ_DATA_SOURCE_TYPE_DISABLED);
        verify(jdbcManager, never()).testConnection(any());

        // 启用的类型照常测试
        AjDataSourceTestReqVO httpReq = new AjDataSourceTestReqVO();
        httpReq.setType("http");
        httpReq.setConfig(httpConfig("http://api.example.com/data", "POST", "{}", "{}"));
        service.testConnection(httpReq);
        verify(httpExecutor).execute(eq("http://api.example.com/data"), eq("POST"), any(), eq("{}"));
    }

    @Test
    public void testResolveConfig_typeDisabledInDict_rejected() {
        Long jdbc = createMysql("resOff1", "p");
        Long http = createHttp("resOff2", "{\"X-Key\":\"k\"}");
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.DISABLE), dictData("http", "HTTP", CommonStatusEnum.DISABLE),
                dictData("oracle", "Oracle", CommonStatusEnum.ENABLE));

        // 取数时也拒绝：停用的类型不会交给 JDBC 连接池或 HTTP 客户端
        assertCode(() -> service.resolveJdbcConfig(mapper.selectById(jdbc)), AJ_DATA_SOURCE_TYPE_DISABLED);
        assertCode(() -> service.resolveHttpConfig(mapper.selectById(http)), AJ_DATA_SOURCE_TYPE_DISABLED);
        // 类型与方法不匹配、枚举以外的取值，仍报不支持
        assertCode(() -> service.resolveJdbcConfig(mapper.selectById(http)), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
        assertCode(() -> service.resolveJdbcConfig(new AjDataSourceDO().setType("sqlite").setConfig("{}")), AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED);
    }

    @Test
    public void testGetDataSourceList_statusAndTypeFiltered() {
        // Service、Mapper 按 status + type in (types) 过滤；状态、可用类型由调用方（Controller 读字典）传入，Service 不读字典
        Long mysql = createMysql("selMysql", "p");
        Long http = createHttp("selHttp", "");
        AjDataSourceSaveReqVO offReq = saveReq("selOff", "http", httpConfig("http://api.example.com/data", "POST", "", "{}"));
        offReq.setStatus(CommonStatusEnum.DISABLE.getStatus());
        service.createDataSource(offReq); // 数据源本身关闭：不返回
        mapper.insert(new AjDataSourceDO().setCode("selUnknown").setName("selUnknown").setType("sqlite")
                .setConfig("{}").setStatus(CommonStatusEnum.ENABLE.getStatus())); // 枚举以外的类型：不在 types 里，不返回
        reset(dictDataApi);

        assertEquals(new HashSet<>(Arrays.asList(mysql, http)), ids(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), ALL_TYPES)));
        assertEquals(Collections.singleton(http), ids(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), Collections.singletonList("http"))));
        assertTrue(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), Collections.singletonList("postgresql")).isEmpty());
        // 没有可用类型：直接返回空列表，不查库也不拼 in ()
        assertTrue(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), Collections.emptyList()).isEmpty());
        assertTrue(service.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), null).isEmpty());
        // 状态由调用方传入：查关闭的只返回关闭的
        assertEquals(1, service.getDataSourceList(CommonStatusEnum.DISABLE.getStatus(), ALL_TYPES).size());
        assertEquals("selOff", service.getDataSourceList(CommonStatusEnum.DISABLE.getStatus(), ALL_TYPES).get(0).getCode());
        verifyNoInteractions(dictDataApi);
    }

    private static Set<Long> ids(List<AjDataSourceDO> list) {
        return list.stream().map(AjDataSourceDO::getId).collect(Collectors.toSet());
    }

    @Test
    public void testResolveConfig_dictReEnabled_ok() {
        Long jdbc = createMysql("resOn", "p");
        mockTypeDict(dictData("mysql", "MySQL", CommonStatusEnum.ENABLE));

        assertEquals("p", service.resolveJdbcConfig(mapper.selectById(jdbc)).getPassword());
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
