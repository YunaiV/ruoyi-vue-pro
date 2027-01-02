package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.AjDataSetController;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetParamVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetParamDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetTransformDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetParamMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetTransformMapper;
import cn.iocoder.yudao.module.report.enums.PermissionConstants;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.cache.AjDataSetResultCache;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb.AjMongoConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb.AjMongoExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis.AjRedisConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.redis.AjRedisExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjSqlTemplate;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceQueryTestUtils;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.druid.wall.spi.SQLServerWallProvider;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableSet;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.apache.ibatis.mapping.BoundSql;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtensionConfig;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import javax.sql.DataSource;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDataSetServiceImpl} 的单元测试：增删改查、复制、脚本授权、导出导入、取数
 *
 * H2 + 真实 Mapper、真实的参数替换；数据源服务、JDBC 执行、HTTP 执行、权限、脚本执行用 Mock。
 * 需要真实 SQL 的取数用例显式准备另一个 H2 内存库（MySQL 模式）的业务表：{@code AjJdbcManager#query} 的 Mock 把收到的 SQL 交给它执行，
 * 走通 参数校验 → 参数替换 → 执行 → 数据转换 的完整链路，并记录实际执行的 SQL；其它用例只用宿主 H2 和真实 Mapper。
 * 「真实脚本执行器」一节把脚本执行器的 Mock 委托给真实实例，走通 JS 参数校验和 JS → 字典 → Groovy 转换链。
 * 另有两个 @Nested 分组，各自按 OVERRIDE 独立装配 Spring 上下文：{@link ProTest}（Pro 能力，真实脚本执行器）、
 * {@link MysqlIntegrationTest}（真实 AjJdbcManager + 真实 MySQL，没有 AJ_IT_MYSQL_URL 环境变量时只跳过这一组）
 *
 * @author 芋道源码
 */
@SpringExtensionConfig(useTestClassScopedExtensionContext = true)
@Import({AjDataSetServiceImpl.class, AjDataSetResultCache.class, AjDataSetServiceImplTest.TestConfig.class, AjDataSetServiceImplTest.ExecutorConfig.class})
public class AjDataSetServiceImplTest extends BaseDbUnitTest {

    @TestConfiguration
    static class TestConfig {

        @Bean
        public AjReportProperties ajReportProperties() {
            return new AjReportProperties();
        }

    }

    /**
     * 数据源执行器的 Mock：取数、分页按真实方法执行，建立连接、发请求的低层方法是 Mock，见 {@link AjDataSourceQueryTestUtils}
     */
    @TestConfiguration
    static class ExecutorConfig {

        @Bean
        public AjJdbcManager jdbcManager(AjReportProperties properties) {
            return AjDataSourceQueryTestUtils.mockExecutor(AjJdbcManager.class, properties);
        }

        @Bean
        public AjHttpExecutor httpExecutor(AjReportProperties properties) {
            return AjDataSourceQueryTestUtils.mockExecutor(AjHttpExecutor.class, properties);
        }

        @Bean
        public AjMongoExecutor mongoExecutor(AjReportProperties properties) {
            return AjDataSourceQueryTestUtils.mockExecutor(AjMongoExecutor.class, properties);
        }

        @Bean
        public AjRedisExecutor redisExecutor(AjReportProperties properties) {
            return AjDataSourceQueryTestUtils.mockExecutor(AjRedisExecutor.class, properties);
        }

    }

    /**
     * {@link MysqlIntegrationTest} 每个用例一个数据源编号：连接池按编号缓存，且创建时读取 read-only 配置
     */
    private static final AtomicLong MYSQL_IT_SOURCE_ID = new AtomicLong(9000);

    @Resource
    private AjDataSetServiceImpl dataSetService;
    @Resource
    private AjDataSetMapper dataSetMapper;
    @Resource
    private AjDataSetParamMapper dataSetParamMapper;
    @Resource
    private AjDataSetTransformMapper dataSetTransformMapper;
    @Resource
    private AjReportProperties properties;

    @MockitoBean
    private AjDataSourceService dataSourceService;
    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjHttpExecutor httpExecutor;
    @Resource
    private AjMongoExecutor mongoExecutor;
    @Resource
    private AjRedisExecutor redisExecutor;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private AjScriptExecutor scriptExecutor;

    @BeforeEach
    public void resetProperties() {
        AjReportProperties defaults = new AjReportProperties();
        properties.getSql().setMaxRows(defaults.getSql().getMaxRows());
        properties.getSql().setQueryTimeoutSeconds(defaults.getSql().getQueryTimeoutSeconds());
        properties.getSql().setReadOnly(defaults.getSql().isReadOnly());
    }

    @BeforeEach
    public void resetExecutors() {
        // 执行器的 Mock 不是 @MockitoBean，需要手动重置；Mock 的数据源 Service 按真实规则把取数路由到执行器
        reset(jdbcManager, httpExecutor, mongoExecutor, redisExecutor);
        for (AjDataSourceExecutor executor : Arrays.asList(jdbcManager, httpExecutor, mongoExecutor, redisExecutor)) {
            AjDataSourceQueryTestUtils.stubExecutor(executor);
        }
        AjDataSourceQueryTestUtils.routeQuery(dataSourceService, jdbcManager, httpExecutor, mongoExecutor, redisExecutor);
        // mock 方法：引用的数据源默认存在且开启
        when(dataSourceService.getRequiredDataSourceByCode(any())).thenReturn(
                new AjDataSourceDO().setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    private void grantScriptPermission(boolean granted) {
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_SCRIPT.equals(invocation.getArgument(0)) && granted);
    }

    /**
     * 匹配 JS 参数校验入参的示例项（参数值）
     */
    private static AjScriptExecutor.VerificationParam sampleItem(String value) {
        return argThat(param -> param != null && Objects.equals(value, param.getSampleItem()));
    }

    private static AjDataSetSaveReqVO.Param param(String name, String sampleValue, String validationScript) {
        AjDataSetSaveReqVO.Param param = new AjDataSetSaveReqVO.Param();
        param.setName(name).setDescription(name + " 描述").setType("string").setSampleValue(sampleValue)
                .setRequired(true).setValidationScript(validationScript);
        return param;
    }

    private static AjDataSetSaveReqVO.Transform transform(String type, String transformScript) {
        AjDataSetSaveReqVO.Transform transform = new AjDataSetSaveReqVO.Transform();
        transform.setType(type).setTransformScript(transformScript);
        return transform;
    }

    private static AjDataSetSaveReqVO sqlReq(String code, String sql) {
        AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
        reqVO.setCode(code).setName(code + " 名称").setDescription(code + " 描述").setType("sql")
                .setSourceCode("ds1").setQuery(sql).setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static AjDataSetSaveReqVO httpReq(String code, String query) {
        AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
        reqVO.setCode(code).setName(code + " 名称").setType("http").setQuery(query).setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static List<AjDataSetSaveReqVO.Param> params(AjDataSetSaveReqVO.Param... params) {
        return new ArrayList<>(Arrays.asList(params));
    }

    /**
     * 模拟 AjHttpExecutor 的返回值：同 RestTemplate 用 Jackson 把 application/json 响应体转成指定类型
     * （Object 时为 Map、List、字符串、数字等）
     */
    private static <T> T jsonBody(String json, Class<T> type) {
        try {
            return new ObjectMapper().readValue(json, type);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException(ex);
        }
    }

    private static Object jsonBody(String json) {
        return jsonBody(json, Object.class);
    }

    private static List<AjDataSetSaveReqVO.Transform> transforms(AjDataSetSaveReqVO.Transform... transforms) {
        return new ArrayList<>(Arrays.asList(transforms));
    }

    @Resource
    private DataSource dataSource;

    /**
     * 直接查库：含已逻辑删除的行
     */
    private int countRows(String table, String setCode, boolean deleted) {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from \"" + table
                + "\" where \"" + ("report_aj_data_set".equals(table) ? "code" : "set_code")
                + "\" = ? and \"deleted\" = ?", Integer.class, setCode, deleted);
    }

    private Long create(AjDataSetSaveReqVO reqVO) {
        grantScriptPermission(true);
        return dataSetService.createDataSet(reqVO);
    }

    @Test
    public void testCreateDataSet_success() {
        // 准备参数：SQL 数据集带 2 个参数、1 个字典转换
        AjDataSetSaveReqVO reqVO = sqlReq("order_list", "select * from t where status = '${status}'");
        reqVO.setParams(params(param("status", "A", null), param("size", "10", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"status\":{\"A\":\"正常\"}}")));

        // 调用
        Long id = dataSetService.createDataSet(reqVO);
        // 断言：主表字段、版本号、状态
        AjDataSetDO dataSet = dataSetMapper.selectById(id);
        assertEquals("order_list", dataSet.getCode());
        assertEquals("order_list 名称", dataSet.getName());
        assertEquals("sql", dataSet.getType());
        assertEquals("ds1", dataSet.getSourceCode());
        assertEquals("select * from t where status = '${status}'", dataSet.getQuery());
        assertEquals(0, dataSet.getVersion());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSet.getStatus());
        assertFalse(dataSet.getDeleted());
        assertNotNull(dataSet.getCreateTime());
        assertNotNull(dataSet.getUpdateTime());
        // 断言：参数、转换按提交内容落库
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("order_list");
        assertEquals(2, params.size());
        assertEquals("status", params.get(0).getName());
        assertEquals("size", params.get(1).getName());
        assertEquals(1, dataSetTransformMapper.selectListBySetCode("order_list").size());
        verify(dataSourceService).getRequiredDataSourceByCode("ds1"); // 校验引用的数据源
    }

    @Test
    public void testCreateDataSet_ignoresClientId() {
        // 准备参数：已有数据集 a
        Long existingId = dataSetService.createDataSet(sqlReq("cid_a", "select 1"));

        // 调用：新增时带上已有数据集的编号、一个不存在的编号
        AjDataSetSaveReqVO sameIdReq = sqlReq("cid_b", "select 2");
        sameIdReq.setId(existingId).setVersion(5);
        Long idB = dataSetService.createDataSet(sameIdReq);
        AjDataSetSaveReqVO otherIdReq = sqlReq("cid_c", "select 3");
        otherIdReq.setId(existingId + 1000);
        Long idC = dataSetService.createDataSet(otherIdReq);
        // 断言：编号由数据库生成，不采用请求里的编号；已有数据集没被覆盖
        assertNotEquals(existingId, idB);
        assertNotEquals(existingId + 1000, idC);
        assertNull(dataSetMapper.selectById(existingId + 1000));
        assertEquals("cid_a", dataSetMapper.selectById(existingId).getCode());
        assertEquals("select 1", dataSetMapper.selectById(existingId).getQuery());
        assertEquals("cid_b", dataSetMapper.selectById(idB).getCode());
        assertEquals(0, dataSetMapper.selectById(idB).getVersion()); // 版本号同样不采用请求里的
        assertEquals("cid_c", dataSetMapper.selectById(idC).getCode());
        assertEquals(3, dataSetMapper.selectCount());
    }

    @Test
    public void testCreateDataSet_codeDuplicate() {
        // mock 数据：已有 dup、dup2（关闭状态）两个数据集
        dataSetService.createDataSet(sqlReq("dup", "select 1"));
        AjDataSetSaveReqVO disabled = sqlReq("dup2", "select 1");
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        dataSetService.createDataSet(disabled);

        // 调用，并断言异常：应用层校验编码唯一；关闭的数据集同样占用编码
        AjDataSetSaveReqVO dup = sqlReq("dup", "select 2");
        dup.setParams(params(param("status", "A", null)));
        dup.setTransforms(transforms(transform("dict", "{\"status\":{\"A\":\"正常\"}}")));
        assertServiceException(() -> dataSetService.createDataSet(dup), AJ_DATA_SET_CODE_DUPLICATE);
        assertServiceException(() -> dataSetService.createDataSet(sqlReq("dup2", "select 2")), AJ_DATA_SET_CODE_DUPLICATE);
        // 断言：没有新增数据集
        assertEquals(2, dataSetMapper.selectCount());
        // 查重在写主表、参数、转换之前：重复时什么都不写
        assertEquals(0, countRows("report_aj_data_set_param", "dup", false));
        assertEquals(0, countRows("report_aj_data_set_transform", "dup", false));
    }

    @Test
    public void testCreateDataSet_sampleResultKeepsOneRow() {
        // 准备参数：示例结果有 3 行
        AjDataSetSaveReqVO reqVO = sqlReq("case1", "select 1");
        reqVO.setSampleResult("[{\"a\":1,\"b\":null},{\"a\":2,\"b\":\"x\"},{\"a\":3}]");

        // 调用
        Long id = dataSetService.createDataSet(reqVO);
        // 断言：只保留第一行，空值保留
        AjDataSetDO dataSet = dataSetMapper.selectById(id);
        assertEquals(1, JSON.parseArray(dataSet.getSampleResult()).size());
        assertEquals(1, JSON.parseArray(dataSet.getSampleResult()).getJSONObject(0).getIntValue("a"));
        assertTrue(dataSet.getSampleResult().contains("\"b\":null"), "保留空值：" + dataSet.getSampleResult());
    }

    @Test
    public void testCreateDataSet_sampleResultOneRowOrInvalidKeptAsIs() {
        // 准备参数
        AjDataSetSaveReqVO one = sqlReq("case2", "select 1");
        one.setSampleResult("[{\"a\":1}]");

        // 调用：只有一行的示例结果原样保存
        String sampleResult = dataSetMapper.selectById(dataSetService.createDataSet(one)).getSampleResult();
        // 断言
        assertEquals("[{\"a\":1}]", sampleResult);

        // 准备参数
        AjDataSetSaveReqVO invalid = sqlReq("case3", "select 1");
        invalid.setSampleResult("not json");

        // 调用：不是 JSON 的示例结果原样保存
        String sampleResult2 = dataSetMapper.selectById(dataSetService.createDataSet(invalid)).getSampleResult();
        // 断言
        assertEquals("not json", sampleResult2);
    }

    @Test
    public void testSaveDataSet_sampleResultLongerThanText() {
        // 准备参数：第一行带长中文文本，超过原 21845 个字符、text 的 65535 字节；第二行保存时丢弃
        String firstRow = "[{\"a\":\"" + StrUtil.repeat('中', 30000) + "\"}]";
        assertTrue(firstRow.length() > 21845 && firstRow.getBytes(StandardCharsets.UTF_8).length > 65535);
        AjDataSetSaveReqVO createReq = sqlReq("long_case", "select 1");
        createReq.setSampleResult(firstRow.substring(0, firstRow.length() - 1) + ",{\"a\":\"x\"}]");

        // 准备参数
        ValidationUtils.validate(createReq);

        // 调用：新增通过长度校验，只保留第一行，原样读回
        Long id = dataSetService.createDataSet(createReq);
        // 断言
        assertEquals(firstRow, dataSetService.getDataSetDetail(id).getSampleResult());

        // 准备参数：修改为新上限的结果样例
        String maxSample = "[{\"a\":\"" + StrUtil.repeat('文', AjDataSetSaveReqVO.SAMPLE_RESULT_MAX_LENGTH - 10) + "\"}]";
        assertEquals(AjDataSetSaveReqVO.SAMPLE_RESULT_MAX_LENGTH, maxSample.length());
        AjDataSetSaveReqVO updateReq = sqlReq("long_case", "select 1");
        updateReq.setId(id).setVersion(dataSetMapper.selectById(id).getVersion()).setSampleResult(maxSample);

        // 调用
        ValidationUtils.validate(updateReq);
        dataSetService.updateDataSet(updateReq);
        // 断言：原样读回
        assertEquals(maxSample, dataSetService.getDataSetDetail(id).getSampleResult());

        // 调用
        dataSetService.importDataSetDefinitionList(Arrays.asList(sqlDefinition("long_import").setSampleResult(firstRow)));
        // 断言：导入定义同样放行，导出与导入一致
        assertEquals(firstRow, dataSetMapper.selectByCode("long_import").getSampleResult());
        assertEquals(firstRow, dataSetService.exportDataSetDefinitionList(Arrays.asList("long_import")).get(0).getSampleResult());

        // 准备参数：超过新上限
        updateReq.setSampleResult(maxSample + " ");
        AjDataSetDefinitionBO tooLong = sqlDefinition("too_long_case").setSampleResult(maxSample + " ");

        // 调用，并断言异常：按长度校验拦下
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(updateReq));
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(tooLong)), AJ_DATA_SET_DEFINITION_INVALID);
        // 断言：导入时整批不导入
        assertNull(dataSetMapper.selectByCode("too_long_case"));
    }

    @Test
    public void testCreateDataSet_transformOrderFollowsSubmission() {
        // 准备参数：三个转换，前两个带乱序的排序号，第三个不带
        AjDataSetSaveReqVO reqVO = sqlReq("order1", "select 1");
        AjDataSetSaveReqVO.Transform t1 = transform("dict", "{\"a\":{\"1\":\"x\"}}");
        t1.setSort(9);
        AjDataSetSaveReqVO.Transform t2 = transform("dict", "{\"b\":{\"1\":\"y\"}}");
        t2.setSort(3);
        AjDataSetSaveReqVO.Transform t3 = transform("dict", "{\"c\":{\"1\":\"z\"}}");
        reqVO.setTransforms(transforms(t1, t2, t3));

        // 调用
        dataSetService.createDataSet(reqVO);
        // 断言：排序号按提交顺序重排为 1、2、3
        List<AjDataSetTransformDO> list = dataSetTransformMapper.selectListBySetCode("order1");
        assertEquals(3, list.size());
        for (int i = 0; i < 3; i++) {
            assertEquals(i + 1, list.get(i).getSort());
        }
        assertTrue(list.get(0).getTransformScript().contains("\"a\""));
        assertTrue(list.get(2).getTransformScript().contains("\"c\""));
    }

    @Test
    public void testCreateDataSet_paramSortFollowsSubmissionAndRequiredDefaultsTrue() {
        // 准备参数：p1 排序 9；p2 不传排序和必填；p3 排序 1、非必填
        AjDataSetSaveReqVO reqVO = sqlReq("psort1", "select 1");
        AjDataSetSaveReqVO.Param p1 = param("p1", "1", null).setSort(9);
        AjDataSetSaveReqVO.Param p2 = param("p2", "2", null).setSort(null).setRequired(null); // 前端不传排序、必填
        AjDataSetSaveReqVO.Param p3 = param("p3", "3", null).setSort(1).setRequired(false);
        reqVO.setParams(params(p1, p2, p3));

        // 调用
        dataSetService.createDataSet(reqVO);
        // 断言：参数顺序和排序号按提交顺序，必填为空按必填
        List<AjDataSetParamDO> list = dataSetParamMapper.selectListBySetCode("psort1");
        assertEquals(Arrays.asList("p1", "p2", "p3"), list.stream().map(AjDataSetParamDO::getName).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1, 2, 3), list.stream().map(AjDataSetParamDO::getSort).collect(Collectors.toList()));
        assertEquals(Arrays.asList(true, true, false),
                list.stream().map(AjDataSetParamDO::getRequired).collect(Collectors.toList())); // 为空按必填
    }

    @Test
    public void testCreateDataSet_status() {
        // 准备参数：状态为关闭
        AjDataSetSaveReqVO disabled = sqlReq("flag0", "select 1");
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用：状态按提交值保存
        int status = dataSetMapper.selectById(dataSetService.createDataSet(disabled)).getStatus();
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), status);
    }

    @Test
    public void testCreateAndUpdateDataSet_dataSourceReference() {
        // mock 方法：数据源服务对 missing 抛出数据源不存在
        when(dataSourceService.getRequiredDataSourceByCode("missing")).thenThrow(exception(AJ_DATA_SOURCE_NOT_EXISTS));
        // 准备参数：引用不存在的数据源
        AjDataSetSaveReqVO missing = sqlReq("ref1", "select 1");
        missing.setSourceCode("missing");

        // 调用，并断言异常：SQL 数据集引用不存在（或已删除）的数据源，新增、修改都拒绝
        assertServiceException(() -> dataSetService.createDataSet(missing), AJ_DATA_SOURCE_NOT_EXISTS);
        // 断言
        assertEquals(0, dataSetMapper.selectCount());

        // 调用，并断言异常
        Long id = dataSetService.createDataSet(sqlReq("ref1", "select 1"));
        missing.setId(id).setVersion(0);
        assertServiceException(() -> dataSetService.updateDataSet(missing), AJ_DATA_SOURCE_NOT_EXISTS);
        // 断言
        assertEquals("ds1", dataSetMapper.selectById(id).getSourceCode());
        assertEquals(0, dataSetMapper.selectById(id).getVersion());

        // 准备参数：HTTP 数据集不需要数据源，不做校验
        clearInvocations(dataSourceService);

        // 调用
        dataSetService.createDataSet(httpReq("ref2", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\"}"));
        // 断言
        verifyNoInteractions(dataSourceService);
    }

    @Test
    public void testCreateAndUpdateDataSet_dataSourceDisabled() {
        // mock 数据：数据源 ds1 开启时创建的数据集
        Long id = dataSetService.createDataSet(sqlReq("ref_dis1", "select 1"));
        // 准备参数：新增、修改都引用 ds1，修改时没有更换数据源
        AjDataSetSaveReqVO createReqVO = sqlReq("ref_dis2", "select 1");
        AjDataSetSaveReqVO updateReqVO = sqlReq("ref_dis1", "select 2");
        updateReqVO.setId(id).setVersion(0);
        // mock 方法：数据源 ds1 已关闭
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(new AjDataSourceDO().setCode("ds1")
                .setName("业务库").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：新增、修改都拒绝，原值没换也不豁免
        assertServiceException(() -> dataSetService.createDataSet(createReqVO), AJ_DATA_SOURCE_DISABLED, "业务库");
        assertServiceException(() -> dataSetService.updateDataSet(updateReqVO), AJ_DATA_SOURCE_DISABLED, "业务库");
        // 断言：没有新增，已有数据集没被改动
        assertEquals(1, dataSetMapper.selectCount());
        assertEquals("select 1", dataSetMapper.selectById(id).getQuery());
        assertEquals(0, dataSetMapper.selectById(id).getVersion());
    }

    @Test
    public void testImportDataSetDefinitions_dataSourceDisabled() {
        // mock 数据：已有 im_dis1
        dataSetService.createDataSet(sqlReq("im_dis1", "select old"));
        // mock 方法：数据源 ds_disabled 已关闭
        when(dataSourceService.getRequiredDataSourceByCode("ds_disabled")).thenReturn(new AjDataSourceDO().setCode("ds_disabled")
                .setName("停用库").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用：已存在同编码的跳过，不校验它的数据源
        dataSetService.importDataSetDefinitionList(Collections.singletonList(
                sqlDefinition("im_dis1").setSourceCode("ds_disabled").setQuery("select new")));
        // 断言
        assertEquals("select old", dataSetMapper.selectByCode("im_dis1").getQuery());

        // 调用，并断言异常：新建的 im_dis3 引用已关闭的数据源，整批拒绝
        assertServiceException(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("im_dis2").setSourceCode("ds1").setQuery("select 2"),
                sqlDefinition("im_dis3").setSourceCode("ds_disabled").setQuery("select 3"))), AJ_DATA_SOURCE_DISABLED, "停用库");
        // 断言：同批合法的 im_dis2 也不导入
        assertEquals(1, dataSetMapper.selectCount());
    }

    @Test
    public void testCreateDataSet_sourceCodeMaxLength() {
        // 准备参数：数据源编码最长 100，数据集要能引用
        String sourceCode = StrUtil.repeat('s', 100);
        AjDataSetSaveReqVO reqVO = sqlReq("long_source", "select 1").setSourceCode(sourceCode);

        // 调用：保存、测试预览的校验都通过
        ValidationUtils.validate(reqVO);
        ValidationUtils.validate(testReq("select 1").setSourceCode(sourceCode));
        Long id = dataSetService.createDataSet(reqVO);
        // 断言：完整落库
        assertEquals(sourceCode, dataSetMapper.selectById(id).getSourceCode());

        // 准备参数：超过数据源编码的最大长度
        AjDataSetSaveReqVO tooLongSaveReqVO = sqlReq("too_long_source", "select 1").setSourceCode(sourceCode + "s");
        AjDataSetTestReqVO tooLongTestReqVO = testReq("select 1").setSourceCode(sourceCode + "s");

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(tooLongSaveReqVO));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(tooLongTestReqVO));
    }

    @Test
    public void testCreateDataSet_invalidContent() {
        // 调用，并断言异常：HTTP 请求信息不合法；数据集类型、转换类型由 VO 的 @InEnum 校验，见 testSaveReqVO_validation
        assertServiceExceptionCode(() -> dataSetService.createDataSet(httpReq("bad4", "not json")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertServiceExceptionCode(() -> dataSetService.createDataSet(httpReq("bad5", "{\"method\":\"GET\"}")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        // 断言
        assertEquals(0, dataSetMapper.selectCount());
    }

    @Test
    public void testCreateDataSet_contentCheckedAtRuntimeLikeAj() {
        // 调用：这些内容保存时都不校验
        // 同源：字典转换配置、请求方式保存时不校验，执行时再报错
        AjDataSetSaveReqVO badDict = sqlReq("bad3", "select 1");
        badDict.setTransforms(transforms(transform("dict", "not json")));
        dataSetService.createDataSet(badDict);
        AjDataSetSaveReqVO badDict2 = sqlReq("bad3b", "select 1");
        badDict2.setTransforms(transforms(transform("dict", "{\"a\":\"x\"}")));
        dataSetService.createDataSet(badDict2);
        dataSetService.createDataSet(httpReq("bad6", "{\"apiUrl\":\"http://h/x\",\"method\":\"TRACE\"}"));
        // 断言：三个数据集都保存成功
        assertEquals(3, dataSetMapper.selectCount());
    }

    @Test
    public void testSaveReqVO_validation() {
        // 校验器和一个合法的 SQL 数据集请求
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        AjDataSetSaveReqVO reqVO = sqlReq("v1", "select 1");
        // 合法请求校验通过，再逐项改成非法值后校验不通过
        assertTrue(validator.validate(reqVO).isEmpty());
        // 数据集类型
        reqVO.setType("excel");
        assertFalse(validator.validateProperty(reqVO, "type").isEmpty());
        // 状态：必填，且必须是 CommonStatusEnum 的值
        reqVO.setType("sql").setStatus(null);
        assertFalse(validator.validateProperty(reqVO, "status").isEmpty());
        reqVO.setStatus(9);
        assertFalse(validator.validateProperty(reqVO, "status").isEmpty());
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        assertTrue(validator.validate(reqVO).isEmpty());
        // 转换类型：级联校验
        reqVO.setTransforms(transforms(transform("python", "x")));
        assertFalse(validator.validate(reqVO).isEmpty());
        // 参数、转换里的空元素：校验不通过（不会进到 Service 里空指针）
        reqVO.setTransforms(transforms(transform("dict", "{}"), null));
        assertFalse(validator.validate(reqVO).isEmpty());
        reqVO.setTransforms(null).setParams(params(param("p1", "1", null), null));
        assertFalse(validator.validate(reqVO).isEmpty());
        reqVO.setParams(params(param("p1", "1", null)));
        assertTrue(validator.validate(reqVO).isEmpty());

        // 测试请求 AjDataSetTestReqVO 的校验
        // 测试请求的数据集类型
        AjDataSetTestReqVO testReqVO = new AjDataSetTestReqVO().setType("excel");
        assertFalse(validator.validateProperty(testReqVO, "type").isEmpty());
        testReqVO.setType("http");
        assertTrue(validator.validateProperty(testReqVO, "type").isEmpty());
        // 测试请求里的空元素
        testReqVO.setParams(params((AjDataSetSaveReqVO.Param) null));
        assertFalse(validator.validate(testReqVO).isEmpty());
        testReqVO.setParams(null).setTransforms(transforms((AjDataSetSaveReqVO.Transform) null));
        assertFalse(validator.validate(testReqVO).isEmpty());
    }

    @Test
    public void testCreateDataSet_httpType() {
        // 调用
        Long id = dataSetService.createDataSet(httpReq("http1", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\",\"header\":\"{}\",\"body\":\"\"}"));
        // 断言：HTTP 类型数据集保存成功
        assertEquals("http", dataSetMapper.selectById(id).getType());
    }

    @Test
    public void testUpdateDataSet_success_replacesParamsAndTransforms() {
        // mock 数据：先创建带 3 个参数、2 个转换的数据集
        AjDataSetSaveReqVO createReq = sqlReq("upd1", "select 1");
        createReq.setParams(params(param("a", "1", null), param("b", "2", null), param("c", "3", null)));
        createReq.setTransforms(transforms(transform("dict", "{\"x\":{\"1\":\"y\"}}"),
                transform("dict", "{\"z\":{\"1\":\"w\"}}")));
        Long id = dataSetService.createDataSet(createReq);
        AjDataSetDO old = dataSetMapper.selectById(id);

        // 准备参数：换成 1 个参数、1 个转换，描述置空、状态关闭
        AjDataSetSaveReqVO updateReq = sqlReq("upd1", "select 2");
        updateReq.setId(id).setVersion(old.getVersion()).setName("新名称").setDescription(null)
                .setStatus(CommonStatusEnum.DISABLE.getStatus());
        updateReq.setParams(params(param("d", "4", null)));
        updateReq.setTransforms(transforms(transform("dict", "{\"q\":{\"1\":\"r\"}}")));

        // 调用
        dataSetService.updateDataSet(updateReq);
        // 断言：主表字段更新、版本号加 1
        AjDataSetDO updated = dataSetMapper.selectById(id);
        assertEquals("新名称", updated.getName());
        assertEquals("select 2", updated.getQuery());
        assertNull(updated.getDescription()); // 清空的描述写入库里（updateForSave 显式写 null）
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), updated.getStatus());
        assertEquals(old.getVersion() + 1, updated.getVersion());
        // 提交的参数、转换都没有编号：库里旧的逻辑删除，提交的按新增插入；查询只返回新提交的
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("upd1");
        assertEquals(1, params.size());
        assertEquals("d", params.get(0).getName());
        assertEquals(1, dataSetParamMapper.selectCount());
        List<AjDataSetTransformDO> transforms = dataSetTransformMapper.selectListBySetCode("upd1");
        assertEquals(1, transforms.size());
        assertEquals(1, transforms.get(0).getSort());
        assertEquals(1, dataSetTransformMapper.selectCount());
        // 旧明细仍在库里，标记为已删除；不依赖唯一索引，同名参数可以再次插入
        assertEquals(3, countRows("report_aj_data_set_param", "upd1", true));
        assertEquals(1, countRows("report_aj_data_set_param", "upd1", false));
        assertEquals(2, countRows("report_aj_data_set_transform", "upd1", true));
        // 再次调用，并断言：同名参数可以再次插入
        AjDataSetSaveReqVO again = sqlReq("upd1", "select 2");
        again.setId(id).setVersion(updated.getVersion()).setStatus(CommonStatusEnum.ENABLE.getStatus());
        again.setParams(params(param("d", "5", null)));
        dataSetService.updateDataSet(again);
        assertEquals("5", dataSetParamMapper.selectListBySetCode("upd1").get(0).getSampleValue());
        assertEquals(4, countRows("report_aj_data_set_param", "upd1", true));
        // 状态按提交的值保存
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateDataSet_diffById() {
        // 准备参数：三个参数、两个转换；另一个数据集的一个参数
        AjDataSetSaveReqVO createReq = sqlReq("diff1", "select 1");
        createReq.setParams(params(param("a", "1", RULE), param("b", "2", null), param("c", "3", null)));
        createReq.setTransforms(transforms(transform("dict", "{\"x\":{}}"), transform("js", JS_SCRIPT)));
        Long id = create(createReq);
        AjDataSetSaveReqVO otherReq = sqlReq("diff2", "select 1");
        otherReq.setParams(params(param("o", "1", null)));
        dataSetService.createDataSet(otherReq);
        Long otherParamId = dataSetParamMapper.selectListBySetCode("diff2").get(0).getId();
        // 详情返回参数、转换的编号，前端保存时带回
        AjDataSetRespVO detail = dataSetService.getDataSetDetail(id);
        Long idA = detail.getParams().get(0).getId();
        Long idC = detail.getParams().get(2).getId();
        Long dictId = detail.getTransforms().get(0).getId();
        Long jsId = detail.getTransforms().get(1).getId();
        assertNotNull(idA);
        assertNotNull(dictId);

        // 调用：c 排到最前；a 改示例值并清空校验规则；b 删除；新增 d；e 带的是别的数据集的编号。转换调换顺序、改 dict 内容
        AjDataSetSaveReqVO updateReq = sqlReq("diff1", "select 1");
        updateReq.setId(id).setVersion(0);
        updateReq.setParams(params(param("c", "3", null).setId(idC), param("a", "9", null).setId(idA),
                param("d", "4", null), param("e", "5", null).setId(otherParamId)));
        updateReq.setTransforms(transforms(transform("js", JS_SCRIPT).setId(jsId),
                transform("dict", "{\"y\":{}}").setId(dictId)));
        dataSetService.updateDataSet(updateReq);
        // 断言：参数按编号修改，编号不变；排序按提交顺序
        List<AjDataSetParamDO> paramList = dataSetParamMapper.selectListBySetCode("diff1");
        assertEquals(Arrays.asList("c", "a", "d", "e"), paramList.stream().map(AjDataSetParamDO::getName).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1, 2, 3, 4), paramList.stream().map(AjDataSetParamDO::getSort).collect(Collectors.toList()));
        assertEquals(idC, paramList.get(0).getId());
        assertEquals(idA, paramList.get(1).getId());
        assertEquals("9", paramList.get(1).getSampleValue());
        assertNull(paramList.get(1).getValidationScript()); // 清空的校验规则不能留在库里（DO 字段 FieldStrategy.ALWAYS）
        assertNotEquals(otherParamId, paramList.get(3).getId()); // 别的数据集的编号不采用，按新增插入
        assertEquals("o", dataSetParamMapper.selectById(otherParamId).getName()); // 别的数据集的参数没被改动
        assertEquals("diff2", dataSetParamMapper.selectById(otherParamId).getSetCode());
        assertEquals(1, countRows("report_aj_data_set_param", "diff1", true)); // 只有 b 逻辑删除
        // 断言：转换按编号修改，顺序号跟随提交顺序
        List<AjDataSetTransformDO> transformList = dataSetTransformMapper.selectListBySetCode("diff1");
        assertEquals(jsId, transformList.get(0).getId());
        assertEquals(1, transformList.get(0).getSort());
        assertEquals(dictId, transformList.get(1).getId());
        assertEquals("{\"y\":{}}", transformList.get(1).getTransformScript());
        assertEquals(0, countRows("report_aj_data_set_transform", "diff1", true));
    }

    @Test
    public void testUpdateDataSet_duplicateChildIdRejected() {
        // 准备参数：参数 p1（带校验规则）、p2；转换 js、dict、javaBean
        Long id = create(scriptReq("dup1"));
        AjDataSetRespVO detail = dataSetService.getDataSetDetail(id);
        Long p1Id = detail.getParams().get(0).getId();
        Long jsId = detail.getTransforms().get(0).getId();
        Long dictId = detail.getTransforms().get(1).getId();
        Long groovyId = detail.getTransforms().get(2).getId();

        // 调用：无脚本权限，参数编号重复。脚本特征和库里一致（p1 的规则还在），但第二条会按 p1 的编号覆盖、清掉规则
        grantScriptPermission(false);
        AjDataSetSaveReqVO paramReq = scriptReq("dup1");
        paramReq.setId(id).setVersion(0);
        paramReq.setParams(params(param("p1", "1", RULE).setId(p1Id), param("p2", "2", null).setId(p1Id)));
        assertServiceExceptionCode(() -> dataSetService.updateDataSet(paramReq), AJ_DATA_SET_CHILD_ID_DUPLICATE);
        // 调用：有脚本权限也拒绝，转换编号重复
        grantScriptPermission(true);
        AjDataSetSaveReqVO transformReq = scriptReq("dup1");
        transformReq.setId(id).setVersion(0);
        transformReq.setTransforms(transforms(transform("js", JS_SCRIPT).setId(jsId),
                transform("dict", "{}").setId(jsId), transform("javaBean", GROOVY_SCRIPT).setId(groovyId)));
        assertServiceExceptionCode(() -> dataSetService.updateDataSet(transformReq), AJ_DATA_SET_CHILD_ID_DUPLICATE);
        // 断言：主表、参数、转换都没动
        assertEquals(0, dataSetMapper.selectById(id).getVersion());
        List<AjDataSetParamDO> paramList = dataSetParamMapper.selectListBySetCode("dup1");
        assertEquals(Arrays.asList("p1", "p2"), paramList.stream().map(AjDataSetParamDO::getName).collect(Collectors.toList()));
        assertEquals(RULE, paramList.get(0).getValidationScript());
        List<AjDataSetTransformDO> transformList = dataSetTransformMapper.selectListBySetCode("dup1");
        assertEquals(Arrays.asList(jsId, dictId, groovyId), transformList.stream().map(AjDataSetTransformDO::getId).collect(Collectors.toList()));
        assertEquals(JS_SCRIPT, transformList.get(0).getTransformScript());
        assertEquals(0, countRows("report_aj_data_set_param", "dup1", true));
        assertEquals(0, countRows("report_aj_data_set_transform", "dup1", true));

        // 新增项编号为空，多条为空不算重复
        AjDataSetSaveReqVO okReq = scriptReq("dup1");
        okReq.setId(id).setVersion(0);
        okReq.setParams(params(param("p1", "1", RULE).setId(p1Id), param("n1", "1", null), param("n2", "2", null)));
        dataSetService.updateDataSet(okReq);
        assertEquals(3, dataSetParamMapper.selectListBySetCode("dup1").size());
    }

    @Test
    public void testUpdateDataSet_clearsOptionalFields() {
        // 准备参数：主表、参数、转换的可选字段都有值，含校验规则、JS 转换脚本
        AjDataSetSaveReqVO createReq = sqlReq("clr1", "select 1").setSampleResult("[{\"a\":1}]");
        createReq.setParams(params(param("p", "1", RULE)));
        createReq.setTransforms(transforms(transform("js", JS_SCRIPT)));
        Long id = create(createReq);
        AjDataSetRespVO detail = dataSetService.getDataSetDetail(id);
        Long paramId = detail.getParams().get(0).getId();
        Long transformId = detail.getTransforms().get(0).getId();

        // 调用：有脚本权限，可选字段都清空（null），参数、转换按编号修改
        AjDataSetSaveReqVO clearReq = sqlReq("clr1", "select 1").setDescription(null).setSampleResult(null);
        clearReq.setId(id).setVersion(0);
        clearReq.setParams(params(new AjDataSetSaveReqVO.Param().setId(paramId).setName("p")));
        clearReq.setTransforms(transforms(transform("js", null).setId(transformId)));
        dataSetService.updateDataSet(clearReq);
        // 断言：清空的值都写入库里，旧值、旧脚本不会留下（主表靠 updateForSave 显式写 null，参数、转换靠 DO 字段的 FieldStrategy.ALWAYS）
        AjDataSetDO dataSet = dataSetMapper.selectById(id);
        assertNull(dataSet.getDescription());
        assertNull(dataSet.getSampleResult());
        AjDataSetParamDO param = dataSetParamMapper.selectListBySetCode("clr1").get(0);
        assertEquals(paramId, param.getId());
        assertNull(param.getDescription());
        assertNull(param.getType());
        assertNull(param.getSampleValue());
        assertNull(param.getValidationScript());
        AjDataSetTransformDO transform = dataSetTransformMapper.selectListBySetCode("clr1").get(0);
        assertEquals(transformId, transform.getId());
        assertNull(transform.getTransformScript());

        // 无脚本权限时的修改
        // 无脚本权限：库里为 null、提交空串，算没有改脚本，可以修改其它字段
        grantScriptPermission(false);
        AjDataSetSaveReqVO emptyReq = sqlReq("clr1", "select 2");
        emptyReq.setId(id).setVersion(1);
        emptyReq.setParams(params(param("p", "1", "").setId(paramId)));
        emptyReq.setTransforms(transforms(transform("js", "").setId(transformId)));
        dataSetService.updateDataSet(emptyReq);
        assertEquals("select 2", dataSetMapper.selectById(id).getQuery());
        // 但不能借修改把脚本写回去
        AjDataSetSaveReqVO scriptBack = sqlReq("clr1", "select 3");
        scriptBack.setId(id).setVersion(2);
        scriptBack.setParams(params(param("p", "1", RULE).setId(paramId)));
        assertServiceException(() -> dataSetService.updateDataSet(scriptBack), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO transformBack = sqlReq("clr1", "select 3");
        transformBack.setId(id).setVersion(2);
        transformBack.setTransforms(transforms(transform("js", JS_SCRIPT).setId(transformId)));
        assertServiceException(() -> dataSetService.updateDataSet(transformBack), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        assertEquals("", dataSetTransformMapper.selectById(transformId).getTransformScript()); // 仍是上一次提交的空串，脚本没写回
    }

    @Test
    public void testUpdateDataSet_clearsParamsWhenListEmpty() {
        // mock 数据：带 1 个参数、1 个转换的数据集
        AjDataSetSaveReqVO createReq = sqlReq("upd2", "select 1");
        createReq.setParams(params(param("a", "1", null)));
        createReq.setTransforms(transforms(transform("dict", "{}")));
        Long id = dataSetService.createDataSet(createReq);

        // 准备参数：修改请求不带参数、转换
        AjDataSetSaveReqVO updateReq = sqlReq("upd2", "select 1");
        updateReq.setId(id).setVersion(0);

        // 调用
        dataSetService.updateDataSet(updateReq);
        // 断言：参数、转换都被清空
        assertEquals(0, dataSetParamMapper.selectCount());
        assertEquals(0, dataSetTransformMapper.selectCount());
    }

    @Test
    public void testUpdateDataSet_optimisticLock() {
        // mock 数据：创建后修改一次，版本号 0 -> 1
        Long id = dataSetService.createDataSet(sqlReq("lock1", "select 1"));
        AjDataSetSaveReqVO first = sqlReq("lock1", "select 2");
        first.setId(id).setVersion(0);
        dataSetService.updateDataSet(first); // version 0 -> 1

        // 调用，并断言异常：仍拿着旧版本号的提交，冲突，且不动参数、转换
        AjDataSetSaveReqVO stale = sqlReq("lock1", "select 3");
        stale.setId(id).setVersion(0);
        stale.setParams(params(param("a", "1", null)));
        assertServiceException(() -> dataSetService.updateDataSet(stale), AJ_DATA_VERSION_CONFLICT);
        // 断言：主表、参数都没被改动
        assertEquals("select 2", dataSetMapper.selectById(id).getQuery());
        assertEquals(1, dataSetMapper.selectById(id).getVersion());
        assertEquals(0, dataSetParamMapper.selectCount());
        assertEquals(0, countRows("report_aj_data_set_param", "lock1", false));
    }

    @Test
    public void testUpdateDataSet_versionRequired() {
        // mock 数据：创建数据集
        Long id = dataSetService.createDataSet(sqlReq("ver1", "select 1"));
        // 准备参数：版本号为空
        AjDataSetSaveReqVO reqVO = sqlReq("ver1", "select 2");
        reqVO.setId(id).setVersion(null);

        // 调用，并断言异常
        assertServiceException(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_VERSION_REQUIRED);
    }

    @Test
    public void testUpdateDataSet_codeImmutable() {
        // mock 数据：创建数据集 imm1
        Long id = dataSetService.createDataSet(sqlReq("imm1", "select 1"));
        // 准备参数：编码改成 imm2
        AjDataSetSaveReqVO reqVO = sqlReq("imm2", "select 1");
        reqVO.setId(id).setVersion(0);

        // 调用，并断言异常：编码不可修改，库里编码不变
        assertServiceException(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_IMMUTABLE);
        // 断言
        assertEquals("imm1", dataSetMapper.selectById(id).getCode());
    }

    @Test
    public void testUpdateDataSet_notExists() {
        // 准备参数：编号不存在的修改请求
        AjDataSetSaveReqVO reqVO = sqlReq("none", "select 1");
        reqVO.setId(9999L).setVersion(1);

        // 调用，并断言异常：编号不存在、编号为空都报数据集不存在
        assertServiceException(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_NOT_EXISTS);
        // 断言
        reqVO.setId(null);
        assertServiceException(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_NOT_EXISTS);
    }


    @Test
    public void testDeleteDataSet_cascade() {
        // mock 数据：另一个数据集 keep（1 个参数）和待删除的 del1（2 个参数、1 个转换）
        AjDataSetSaveReqVO keep = sqlReq("keep", "select 1");
        keep.setParams(params(param("k", "1", null)));
        dataSetService.createDataSet(keep);
        AjDataSetSaveReqVO reqVO = sqlReq("del1", "select 1");
        reqVO.setParams(params(param("a", "1", null), param("b", "2", null)));
        reqVO.setTransforms(transforms(transform("dict", "{}")));
        Long id = dataSetService.createDataSet(reqVO);

        // 调用
        dataSetService.deleteDataSet(id);
        // 断言：逻辑删除，主表、参数、转换都查不到，行仍在库里
        assertNull(dataSetMapper.selectById(id));
        assertNull(dataSetService.getDataSetDetail(id));
        assertNull(dataSetService.getDataSetByCode("del1"));
        assertServiceException(() -> dataSetService.getDataSetDataPage("del1", null), AJ_DATA_SET_NOT_EXISTS);
        assertTrue(dataSetParamMapper.selectListBySetCode("del1").isEmpty());
        assertTrue(dataSetTransformMapper.selectListBySetCode("del1").isEmpty());
        assertEquals(1, countRows("report_aj_data_set", "del1", true));
        assertEquals(2, countRows("report_aj_data_set_param", "del1", true));
        assertEquals(1, countRows("report_aj_data_set_transform", "del1", true));
        // 别的数据集不受影响
        assertEquals(1, dataSetMapper.selectCount());
        assertEquals(1, dataSetParamMapper.selectCount());

        // 调用，并断言异常：已删除的不能再删除、修改
        assertServiceException(() -> dataSetService.deleteDataSet(id), AJ_DATA_SET_NOT_EXISTS);
        AjDataSetSaveReqVO updateReq = sqlReq("del1", "select 1");
        updateReq.setId(id).setVersion(0);
        assertServiceException(() -> dataSetService.updateDataSet(updateReq), AJ_DATA_SET_NOT_EXISTS);

        // 准备参数：同编码可以重新创建，且不会带出旧的参数、转换
        AjDataSetSaveReqVO recreate = sqlReq("del1", "select 2");
        recreate.setParams(params(param("n", "1", null)));

        // 调用：同编码重新创建
        Long newId = dataSetService.createDataSet(recreate);
        // 断言
        assertNotEquals(id, newId);
        assertEquals(newId, dataSetMapper.selectByCode("del1").getId());
        assertEquals(1, dataSetParamMapper.selectListBySetCode("del1").size());
        assertEquals("n", dataSetParamMapper.selectListBySetCode("del1").get(0).getName());
        assertTrue(dataSetTransformMapper.selectListBySetCode("del1").isEmpty());
    }

    @Test
    public void testDeleteDataSet_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> dataSetService.deleteDataSet(9999L), AJ_DATA_SET_NOT_EXISTS);
    }

    @Test
    public void testDeleteDataSetList() {
        // mock 数据：三个数据集，第一个带参数
        AjDataSetSaveReqVO a = sqlReq("la", "select 1");
        a.setParams(params(param("a", "1", null)));
        Long id1 = dataSetService.createDataSet(a);
        Long id2 = dataSetService.createDataSet(sqlReq("lb", "select 1"));
        Long id3 = dataSetService.createDataSet(sqlReq("lc", "select 1"));

        // 调用：删除前两个
        dataSetService.deleteDataSetList(Arrays.asList(id1, id2));
        // 断言：前两个及其参数被删除，第三个保留
        assertNull(dataSetMapper.selectById(id1));
        assertNull(dataSetMapper.selectById(id2));
        assertNotNull(dataSetMapper.selectById(id3));
        assertEquals(0, dataSetParamMapper.selectCount());

        // 调用：空列表不报错
        dataSetService.deleteDataSetList(null);
        dataSetService.deleteDataSetList(new ArrayList<>());
        // 断言：不影响剩下的数据集
        assertNotNull(dataSetMapper.selectById(id3));
    }

    @Test
    public void testCopyDataSet_copiesParamsAndTransformsAndResetsVersion() {
        // mock 数据：源数据集 src（2 个参数、2 个转换、示例结果）
        AjDataSetSaveReqVO reqVO = sqlReq("src", "select * from t where a = ${a}");
        reqVO.setParams(params(param("a", "1", null), param("b", "2", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"x\":{\"1\":\"y\"}}"),
                transform("dict", "{\"z\":{\"1\":\"w\"}}")));
        reqVO.setSampleResult("[{\"x\":1}]");
        Long id = dataSetService.createDataSet(reqVO);
        // 把源数据集的版本号推到 2
        for (int i = 0; i < 2; i++) {
            AjDataSetSaveReqVO update = sqlReq("src", "select * from t where a = ${a}");
            update.setId(id).setVersion(i).setParams(reqVO.getParams())
                    .setTransforms(reqVO.getTransforms()).setSampleResult("[{\"x\":1}]");
            dataSetService.updateDataSet(update);
        }
        assertEquals(2, dataSetMapper.selectById(id).getVersion());

        // 准备参数：复制请求只给新编码和新名称
        AjDataSetCopyReqVO copyReq = new AjDataSetCopyReqVO();
        copyReq.setId(id).setCode("src_copy").setName("副本");

        // 调用
        Long copyId = dataSetService.copyDataSet(copyReq);
        // 断言：主表字段复制，版本号从 0 开始，源数据集不变
        AjDataSetDO copy = dataSetMapper.selectById(copyId);
        assertEquals("src_copy", copy.getCode());
        assertEquals("副本", copy.getName());
        assertEquals("select * from t where a = ${a}", copy.getQuery());
        assertEquals("ds1", copy.getSourceCode());
        assertEquals("[{\"x\":1}]", copy.getSampleResult());
        assertEquals(0, copy.getVersion());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), copy.getStatus());
        assertEquals(2, dataSetMapper.selectById(id).getVersion()); // 源不变
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("src_copy");
        assertEquals(2, params.size());
        assertEquals("a", params.get(0).getName());
        assertEquals("1", params.get(0).getSampleValue());
        List<AjDataSetTransformDO> transforms = dataSetTransformMapper.selectListBySetCode("src_copy");
        assertEquals(2, transforms.size());
        assertEquals(1, transforms.get(0).getSort());
        assertEquals(2, transforms.get(1).getSort());
        // 源的参数、转换仍在
        assertEquals(2, dataSetParamMapper.selectListBySetCode("src").size());
        assertEquals(2, dataSetTransformMapper.selectListBySetCode("src").size());
    }

    @Test
    public void testCopyDataSet_codeDuplicateAndNotExists() {
        // mock 数据：c1、c2 两个数据集
        Long id = dataSetService.createDataSet(sqlReq("c1", "select 1"));
        dataSetService.createDataSet(sqlReq("c2", "select 1"));

        // 调用，并断言异常：编码重复，以及源数据集不存在
        AjDataSetCopyReqVO dup = new AjDataSetCopyReqVO();
        dup.setId(id).setCode("c2").setName("x");
        assertServiceException(() -> dataSetService.copyDataSet(dup), AJ_DATA_SET_CODE_DUPLICATE);
        // 断言
        AjDataSetCopyReqVO missing = new AjDataSetCopyReqVO();
        missing.setId(9999L).setCode("c3").setName("x");
        assertServiceException(() -> dataSetService.copyDataSet(missing), AJ_DATA_SET_NOT_EXISTS);

        // 调用
        // 复制成已删除数据集的编码：允许
        dataSetService.deleteDataSet(dataSetMapper.selectByCode("c2").getId());
        dup.setCode("c2");
        // 断言
        assertNotNull(dataSetService.copyDataSet(dup));
        assertEquals(2, dataSetMapper.selectCount());
    }

    @Test
    public void testGetDataSetDetail() {
        // mock 数据：带示例结果、参数（含校验规则）、转换的数据集，并授予脚本权限
        AjDataSetSaveReqVO reqVO = sqlReq("detail1", "select 1");
        reqVO.setSampleResult("[{\"id\":1,\"name\":\"a\"}]");
        reqVO.setParams(params(param("p1", "x", "function verification(v){return true}")));
        reqVO.setTransforms(transforms(transform("dict", "{\"id\":{\"1\":\"一\"}}")));
        grantScriptPermission(true);
        Long id = dataSetService.createDataSet(reqVO);

        // 调用
        AjDataSetRespVO respVO = dataSetService.getDataSetDetail(id);
        // 断言：详情字段、参数、转换；编号不存在或为空返回 null
        assertEquals("detail1", respVO.getCode());
        assertEquals(0, respVO.getVersion());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), respVO.getStatus());
        assertEquals(1, respVO.getParams().size());
        assertEquals("p1", respVO.getParams().get(0).getName());
        assertEquals("function verification(v){return true}", respVO.getParams().get(0).getValidationScript());
        assertEquals(1, respVO.getTransforms().size());
        assertEquals("dict", respVO.getTransforms().get(0).getType());
        assertNull(dataSetService.getDataSetDetail(9999L));
        assertNull(dataSetService.getDataSetDetail(null));
    }

    @Test
    public void testGetDataSetPage() {
        // mock 数据：两个 SQL 数据集 order_*、一个 HTTP 数据集 user_c
        dataSetService.createDataSet(sqlReq("order_a", "select 1"));
        dataSetService.createDataSet(sqlReq("order_b", "select 1"));
        AjDataSetSaveReqVO http = httpReq("user_c", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\"}");
        dataSetService.createDataSet(http);

        // 准备参数
        AjDataSetPageReqVO reqVO = new AjDataSetPageReqVO();
        reqVO.setCode("order");

        // 调用：按编码模糊查询
        PageResult<AjDataSetDO> page = dataSetService.getDataSetPage(reqVO);
        // 断言
        assertEquals(2, page.getTotal());
        assertEquals(2, page.getList().size());
        assertEquals(new HashSet<>(Arrays.asList("order_a", "order_b")),
                CollectionUtils.convertSet(page.getList(), AjDataSetDO::getCode));

        // 准备参数
        reqVO = new AjDataSetPageReqVO();
        reqVO.setName("user_c");
        reqVO.setType("http");

        // 调用：按名称、类型查询
        Long total = dataSetService.getDataSetPage(reqVO).getTotal();
        // 断言
        assertEquals(1, total);

        // 准备参数
        reqVO = new AjDataSetPageReqVO();
        reqVO.setSourceCode("ds1");

        // 调用：按数据源查询，再叠加类型过滤
        Long total2 = dataSetService.getDataSetPage(reqVO).getTotal();
        // 断言
        assertEquals(2, total2);

        // 准备参数
        reqVO.setType("http");

        // 调用
        Long total3 = dataSetService.getDataSetPage(reqVO).getTotal();
        // 断言
        assertEquals(0, total3);
    }

    @Test
    public void testGetDataSetListByStatus() {
        // mock 数据：一个启用、一个关闭的数据集
        dataSetService.createDataSet(sqlReq("en1", "select 1"));
        AjDataSetSaveReqVO disabled = sqlReq("en2", "select 1");
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        dataSetService.createDataSet(disabled);

        // 调用
        List<AjDataSetDO> list = dataSetService.getDataSetListByStatus(CommonStatusEnum.ENABLE.getStatus());
        // 断言：只返回启用的
        assertEquals(1, list.size());
        assertEquals("en1", list.get(0).getCode());
    }

    @Test
    public void testGetDataSetByCode_minimalDisclosure() {
        // mock 数据：带查询语句、示例结果、参数校验规则、JS 转换的数据集
        AjDataSetSaveReqVO reqVO = sqlReq("min1", "select secret from t");
        reqVO.setSampleResult("[{\"a\":1,\"b\":2}]");
        reqVO.setParams(params(param("p1", "x", "function verification(v){return true}")));
        reqVO.setTransforms(transforms(transform("js", "function dataTransform(d){return d}")));
        grantScriptPermission(true);
        dataSetService.createDataSet(reqVO);

        // 调用
        AjDataSetCodeRespVO respVO = dataSetService.getDataSetByCode("min1");
        // 断言：只披露编码、名称、描述、类型、示例字段和查询参数
        assertEquals("min1", respVO.getCode());
        assertEquals("min1 名称", respVO.getName());
        assertEquals("min1 描述", respVO.getDescription());
        assertEquals("sql", respVO.getType());
        assertEquals(new HashSet<>(Arrays.asList("a", "b")), respVO.getSampleFields());
        assertEquals(1, respVO.getDataSetParams().size());
        AjDataSetCodeRespVO.Param param = respVO.getDataSetParams().get(0);
        assertEquals("p1", param.getName());
        assertEquals("p1 描述", param.getDescription());
        assertEquals("string", param.getType());
        assertEquals("x", param.getSampleValue());
        assertTrue(param.getRequired());
        // 序列化后不含 query、sourceCode、脚本、sampleResult
        String json = JSON.toJSONString(respVO);
        for (String forbidden : new String[]{"query", "sourceCode", "select secret", "validationScript", "function",
                "sampleResult", "transform", "ds1"}) {
            assertFalse(json.contains(forbidden), "不应披露 " + forbidden + "：" + json);
        }
        // 键名：样例字段 sampleFields、查询参数 dataSetParams，不再用 setParamList、dataSetParamDtoList
        JSONObject jsonObject = JSON.parseObject(json);
        assertTrue(jsonObject.containsKey("sampleFields"), json);
        assertTrue(jsonObject.containsKey("dataSetParams"), json);
        assertFalse(json.contains("setParamList") || json.contains("dataSetParamDtoList"), json);
        // 断言：编码不存在或为空返回 null
        assertNull(dataSetService.getDataSetByCode("none"));
        assertNull(dataSetService.getDataSetByCode(null));
    }

    @Test
    public void testGetDataSetByCode_lenientSampleResult() {
        // mock 数据：示例结果是键不带引号、单引号的宽松 JSON（AJ-Report 导入、此前保存的写法），按原文保存
        AjDataSetSaveReqVO reqVO = sqlReq("lenient1", "select 1");
        reqVO.setSampleResult("[{a:1,b:'x'}]");
        dataSetService.createDataSet(reqVO);

        // 调用
        AjDataSetCodeRespVO respVO = dataSetService.getDataSetByCode("lenient1");
        // 断言：同迁移前 fastjson 1.x API 的宽松解析，示例字段照常取得
        assertEquals(new HashSet<>(Arrays.asList("a", "b")), respVO.getSampleFields());
    }

    /**
     * JavaScript 转换脚本
     */
    private static final String JS_SCRIPT = "function dataTransform(data){return data}";
    /**
     * Groovy 转换脚本
     */
    private static final String GROOVY_SCRIPT = "class A implements cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler"
            + " { List transform(List d){d} }";
    /**
     * 恒通过的校验规则
     */
    private static final String RULE = "function verification(v){return true}";
    /**
     * 返回字符串的校验规则
     */
    private static final String RULE_2 = "function verification(v){return 'id'}";

    private AjDataSetSaveReqVO scriptReq(String code) {
        AjDataSetSaveReqVO reqVO = sqlReq(code, "select 1");
        reqVO.setParams(params(param("p1", "1", RULE), param("p2", "2", null)));
        reqVO.setTransforms(transforms(transform("js", JS_SCRIPT), transform("dict", "{}"),
                transform("javaBean", GROOVY_SCRIPT)));
        return reqVO;
    }

    @Test
    public void testScriptAuth_create() {
        // 调用，并断言异常：无脚本权限，含 JS 转换、Groovy 转换、参数校验规则的任一种都拒绝
        grantScriptPermission(false);
        assertServiceException(() -> dataSetService.createDataSet(scriptReq("s1")), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO onlyJs = sqlReq("s2", "select 1");
        onlyJs.setTransforms(transforms(transform("js", JS_SCRIPT)));
        assertServiceException(() -> dataSetService.createDataSet(onlyJs), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO onlyGroovy = sqlReq("s3", "select 1");
        onlyGroovy.setTransforms(transforms(transform("javaBean", GROOVY_SCRIPT)));
        assertServiceException(() -> dataSetService.createDataSet(onlyGroovy), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO onlyRule = sqlReq("s4", "select 1");
        onlyRule.setParams(params(param("p1", "1", RULE)));
        assertServiceException(() -> dataSetService.createDataSet(onlyRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        assertEquals(0, dataSetMapper.selectCount());

        // 无脚本权限：不含脚本的（空脚本的 js 转换、dict、空白校验规则）放行
        AjDataSetSaveReqVO noScript = sqlReq("s5", "select 1");
        noScript.setParams(params(param("p1", "1", "  "), param("p2", "2", "")));
        noScript.setTransforms(transforms(transform("js", ""), transform("javaBean", null),
                transform("dict", "{\"a\":{\"1\":\"x\"}}")));
        assertNotNull(dataSetService.createDataSet(noScript));

        // 有脚本权限：放行
        grantScriptPermission(true);
        assertNotNull(dataSetService.createDataSet(scriptReq("s6")));
        assertEquals(2, dataSetMapper.selectCount());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_unchangedScriptsAllowed() {
        // mock 数据：创建带脚本的数据集 u1
        Long id = create(scriptReq("u1"));
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 调用
        // 脚本一字不改，只改别的字段：放行（参数顺序不同也算没变）
        AjDataSetSaveReqVO reqVO = scriptReq("u1");
        reqVO.setId(id).setVersion(0).setName("改名").setQuery("select 2");
        reqVO.setParams(params(param("p2", "changed", null), param("p1", "changed", RULE)));
        dataSetService.updateDataSet(reqVO);
        // 断言
        assertEquals("改名", dataSetMapper.selectById(id).getName());
        assertEquals(2, dataSetParamMapper.selectListBySetCode("u1").size());
        assertEquals(3, dataSetTransformMapper.selectListBySetCode("u1").size());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_changedScriptsRejected() {
        // mock 数据：创建带脚本的数据集 u2
        Long id = create(scriptReq("u2"));
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 调用，并断言异常：以下每种脚本变化都被拒绝
        // 改了转换脚本
        AjDataSetSaveReqVO changedJs = scriptReq("u2");
        changedJs.setId(id).setVersion(0);
        changedJs.getTransforms().get(0).setTransformScript(JS_SCRIPT + " ");
        assertServiceException(() -> dataSetService.updateDataSet(changedJs), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 改了校验规则
        AjDataSetSaveReqVO changedRule = scriptReq("u2");
        changedRule.setId(id).setVersion(0);
        changedRule.getParams().get(0).setValidationScript("function verification(v){return false}");
        assertServiceException(() -> dataSetService.updateDataSet(changedRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 新增脚本（原来是 dict 的转换改成 js）
        AjDataSetSaveReqVO addedScript = scriptReq("u2");
        addedScript.setId(id).setVersion(0);
        addedScript.getTransforms().set(1, transform("js", JS_SCRIPT));
        assertServiceException(() -> dataSetService.updateDataSet(addedScript), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 新增一个带规则的参数
        AjDataSetSaveReqVO addedRule = scriptReq("u2");
        addedRule.setId(id).setVersion(0);
        addedRule.getParams().get(1).setValidationScript("function verification(v){return true}");
        assertServiceException(() -> dataSetService.updateDataSet(addedRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 删掉一条脚本：不一致，同样拒绝
        AjDataSetSaveReqVO removed = scriptReq("u2");
        removed.setId(id).setVersion(0);
        removed.getTransforms().remove(2);
        assertServiceException(() -> dataSetService.updateDataSet(removed), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO removedRule = scriptReq("u2");
        removedRule.setId(id).setVersion(0);
        removedRule.getParams().get(0).setValidationScript(null);
        assertServiceException(() -> dataSetService.updateDataSet(removedRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 调换两个脚本的执行顺序：也是变化
        AjDataSetSaveReqVO reordered = scriptReq("u2");
        reordered.setId(id).setVersion(0);
        reordered.setTransforms(transforms(transform("javaBean", GROOVY_SCRIPT), transform("dict", "{}"),
                transform("js", JS_SCRIPT)));
        assertServiceException(() -> dataSetService.updateDataSet(reordered), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 类型变了、脚本内容没变
        AjDataSetSaveReqVO retyped = scriptReq("u2");
        retyped.setId(id).setVersion(0);
        retyped.getTransforms().get(0).setType("javaBean");
        assertServiceException(() -> dataSetService.updateDataSet(retyped), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        // 全部被拒绝：库里没有任何变化
        assertEquals(0, dataSetMapper.selectById(id).getVersion());
        assertEquals(JS_SCRIPT, dataSetTransformMapper.selectListBySetCode("u2").get(0).getTransformScript());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_dictPositionInScriptChain() {
        // mock 数据
        // 库里：js → dict → javaBean
        Long id = create(scriptReq("u5"));
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 调用，并断言异常：脚本链里 dict 的位置、数量变化都被拒绝
        // 1. dict 挪到 js 前面：js 的输入变了，拒绝（直接调接口重排，脚本内容未改）
        AjDataSetSaveReqVO dictFirst = scriptReq("u5");
        dictFirst.setId(id).setVersion(0);
        dictFirst.setTransforms(transforms(transform("dict", "{}"), transform("js", JS_SCRIPT),
                transform("javaBean", GROOVY_SCRIPT)));
        assertServiceException(() -> dataSetService.updateDataSet(dictFirst), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 2. dict 挪到最后：javaBean 的输入变了，拒绝
        AjDataSetSaveReqVO dictLast = scriptReq("u5");
        dictLast.setId(id).setVersion(0);
        dictLast.setTransforms(transforms(transform("js", JS_SCRIPT), transform("javaBean", GROOVY_SCRIPT),
                transform("dict", "{}")));
        assertServiceException(() -> dataSetService.updateDataSet(dictLast), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 3. 删掉 dict、再加一个 dict：都改变了脚本链，拒绝
        AjDataSetSaveReqVO dictRemoved = scriptReq("u5");
        dictRemoved.setId(id).setVersion(0);
        dictRemoved.getTransforms().remove(1);
        assertServiceException(() -> dataSetService.updateDataSet(dictRemoved), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO dictAdded = scriptReq("u5");
        dictAdded.setId(id).setVersion(0);
        dictAdded.getTransforms().add(0, transform("dict", "{}"));
        assertServiceException(() -> dataSetService.updateDataSet(dictAdded), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // mock 方法：只有修改权限、没有脚本权限
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));
        AjDataSetTestReqVO previewReordered = testReqFrom(dictFirst).setId(id);

        // 调用，并断言异常：4. 测试预览同样拦截重排
        assertServiceException(() -> dataSetService.testDataSet(previewReordered), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        assertEquals(0, dataSetMapper.selectById(id).getVersion());

        // 准备参数
        // 5. 位置不变、只改 dict 的字典配置：放行（字典配置不是脚本）
        AjDataSetSaveReqVO dictEdited = scriptReq("u5");
        dictEdited.setId(id).setVersion(0);
        dictEdited.getTransforms().get(1).setTransformScript("{\"region\":{\"1\":\"华东\"}}");

        // 调用
        dataSetService.updateDataSet(dictEdited);
        List<AjDataSetTransformDO> saved = dataSetTransformMapper.selectListBySetCode("u5");
        // 断言
        assertEquals(Arrays.asList("js", "dict", "javaBean"),
                saved.stream().map(AjDataSetTransformDO::getType).collect(Collectors.toList()));
        assertEquals("{\"region\":{\"1\":\"华东\"}}", saved.get(1).getTransformScript());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_dictFreeWithoutScriptTransform() {
        // 只有参数校验规则、没有脚本转换：dict 不影响任何脚本，增删、调整 dict 都放行
        // mock 数据：只有参数校验规则和一个 dict 转换
        AjDataSetSaveReqVO createReq = sqlReq("u6", "select 1");
        createReq.setParams(params(param("p1", "1", RULE)));
        createReq.setTransforms(transforms(transform("dict", "{}")));
        Long id = create(createReq);
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 准备参数：dict 内容、数量调整，另加一个空脚本的 js 转换
        AjDataSetSaveReqVO reqVO = sqlReq("u6", "select 1");
        reqVO.setId(id).setVersion(0);
        reqVO.setParams(params(param("p1", "1", RULE)));
        reqVO.setTransforms(transforms(transform("dict", "{\"a\":{}}"), transform("dict", "{}"), transform("js", "")));

        // 调用
        dataSetService.updateDataSet(reqVO);
        // 断言：dict 增删调整都放行
        assertEquals(3, dataSetTransformMapper.selectListBySetCode("u6").size());
    }

    @Test
    public void testScriptAuth_withoutPermission_newlineInParamNameNotCollide() {
        // 准备参数：参数 p 的规则是两行 "A\nB"
        String ruleA = "function verification(v){return true}";
        String ruleB = "// second line";
        AjDataSetSaveReqVO createReq = sqlReq("nl1", "select 1");
        createReq.setParams(params(param("p", "1", ruleA + "\n" + ruleB)));
        Long id = create(createReq);
        Long paramId = dataSetParamMapper.selectListBySetCode("nl1").get(0).getId();
        // mock 方法：只有修改权限、没有脚本权限
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));

        // 调用：把规则的第一行挪进参数名，规则只剩第二行。用换行直接拼接时两者的脚本特征相同，会被当成没改
        AjDataSetSaveReqVO updateReq = sqlReq("nl1", "select 1");
        updateReq.setId(id).setVersion(0);
        updateReq.setParams(params(param("p\n" + ruleA, "1", ruleB).setId(paramId)));
        // 调用，并断言异常
        assertServiceException(() -> dataSetService.updateDataSet(updateReq), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 测试预览同样按脚本特征拦截
        AjDataSetTestReqVO testReqVO = testReqFrom(updateReq).setId(id);
        assertServiceException(() -> dataSetService.testDataSet(testReqVO), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言：规则没被改
        AjDataSetParamDO param = dataSetParamMapper.selectById(paramId);
        assertEquals("p", param.getName());
        assertEquals(ruleA + "\n" + ruleB, param.getValidationScript());

        // 准备参数：参数名、规则都原样提交（规则带换行）
        AjDataSetSaveReqVO sameReq = sqlReq("nl1", "select 1");
        sameReq.setId(id).setVersion(0).setName("改名");
        sameReq.setParams(params(param("p", "2", ruleA + "\n" + ruleB).setId(paramId)));

        // 调用
        dataSetService.updateDataSet(sameReq);
        // 断言：放行且改名生效
        assertEquals("改名", dataSetMapper.selectById(id).getName());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_noScriptDataSetEditable() {
        // mock 数据：创建不含脚本的数据集 u3
        Long id = dataSetService.createDataSet(sqlReq("u3", "select 1"));
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 准备参数：改查询并新增一个不带脚本的参数
        AjDataSetSaveReqVO reqVO = sqlReq("u3", "select 2");
        reqVO.setId(id).setVersion(0);
        reqVO.setParams(params(param("a", "1", null)));

        // 调用
        dataSetService.updateDataSet(reqVO);
        // 断言
        assertEquals("select 2", dataSetMapper.selectById(id).getQuery());

        // 调用，并断言异常：不能借修改塞进脚本
        AjDataSetSaveReqVO withScript = sqlReq("u3", "select 3");
        withScript.setId(id).setVersion(1);
        withScript.setTransforms(transforms(transform("js", JS_SCRIPT)));
        assertServiceException(() -> dataSetService.updateDataSet(withScript), AJ_DATA_SET_SCRIPT_FORBIDDEN);
    }

    @Test
    public void testScriptAuth_update_withPermission_anyChangeAllowed() {
        // mock 数据：创建带脚本的数据集 u4
        Long id = create(scriptReq("u4"));
        // mock 方法：授予脚本权限
        grantScriptPermission(true);

        // 准备参数：修改 JS 转换脚本和参数校验规则
        AjDataSetSaveReqVO reqVO = scriptReq("u4");
        reqVO.setId(id).setVersion(0);
        reqVO.getTransforms().get(0).setTransformScript("function dataTransform(d){return []}");
        reqVO.getParams().get(0).setValidationScript("function verification(v){return v}");

        // 调用
        dataSetService.updateDataSet(reqVO);
        // 断言：新脚本已保存
        assertEquals("function dataTransform(d){return []}",
                dataSetTransformMapper.selectListBySetCode("u4").get(0).getTransformScript());
    }

    @Test
    public void testScriptAuth_copy() {
        // mock 数据：含脚本的数据集 cs1、不含脚本的数据集 cs2
        Long scriptId = create(scriptReq("cs1"));
        Long plainId = dataSetService.createDataSet(sqlReq("cs2", "select 1"));

        // 被复制的数据集含脚本：无权限拒绝
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 调用，并断言异常
        AjDataSetCopyReqVO copyScript = new AjDataSetCopyReqVO();
        copyScript.setId(scriptId).setCode("cs1_copy").setName("x");
        assertServiceException(() -> dataSetService.copyDataSet(copyScript), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        assertNull(dataSetMapper.selectByCode("cs1_copy"));

        // 准备参数
        // 不含脚本：无权限也能复制
        AjDataSetCopyReqVO copyPlain = new AjDataSetCopyReqVO();
        copyPlain.setId(plainId).setCode("cs2_copy").setName("x");

        // 调用
        Long result = dataSetService.copyDataSet(copyPlain);
        // 断言
        assertNotNull(result);

        // mock 方法：授予脚本权限
        grantScriptPermission(true);

        // 调用
        Long copyId = dataSetService.copyDataSet(copyScript);
        // 断言：有权限时含脚本的也能复制，脚本连同复制
        assertNotNull(copyId);
        assertEquals(3, dataSetTransformMapper.selectListBySetCode("cs1_copy").size());
        assertEquals(JS_SCRIPT, dataSetTransformMapper.selectListBySetCode("cs1_copy").get(0).getTransformScript());
        assertEquals(RULE, dataSetParamMapper.selectListBySetCode("cs1_copy").get(0).getValidationScript());
    }

    @Test
    public void testScriptAuth_testPreview() {
        // mock 方法：数据源服务抛异常，用来识别已越过授权进入取数；脚本校验返回通过
        when(dataSourceService.getRequiredDataSourceByCode(anyString())).thenThrow(new IllegalStateException("预览不应走到取数"));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);

        // 无脚本权限：请求里带 JS 转换、Groovy 转换、校验规则都拒绝，且不会执行脚本
        // mock 方法：取消脚本权限
        grantScriptPermission(false);

        // 调用，并断言异常
        AjDataSetTestReqVO js = testReq();
        js.setTransforms(transforms(transform("js", JS_SCRIPT)));
        assertServiceException(() -> dataSetService.testDataSet(js), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        AjDataSetTestReqVO groovy = testReq();
        groovy.setTransforms(transforms(transform("javaBean", GROOVY_SCRIPT)));
        assertServiceException(() -> dataSetService.testDataSet(groovy), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetTestReqVO rule = testReq();
        rule.setParams(params(param("p1", "1", RULE)));
        assertServiceException(() -> dataSetService.testDataSet(rule), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言：没有执行脚本，也没有取数
        verifyNoInteractions(scriptExecutor);
        verifyNoInteractions(jdbcManager);

        // mock 方法：授予脚本权限
        grantScriptPermission(true);

        // 调用，并断言异常：有脚本权限时放行（这里数据源服务按上面的设定抛异常，说明已经越过授权进入取数）
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(js));
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(rule));

        // mock 方法：取消脚本权限
        grantScriptPermission(false);
        // 准备参数：请求里不含脚本
        AjDataSetTestReqVO plain = testReq();
        plain.setParams(params(param("p1", "1", "  ")));
        plain.setTransforms(transforms(transform("dict", "{}"), transform("js", "")));

        // 调用，并断言异常：无脚本权限、请求里没有脚本时不检查脚本权限，直接进入取数（异常来自数据源服务的 Mock）
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(plain));
    }

    @Test
    public void testScriptAuth_testPreview_existingDataSetWithUnchangedScripts() {
        // mock 数据：创建带脚本的数据集 tp1
        Long id = create(scriptReq("tp1"));
        // mock 方法：数据源服务抛异常，用来识别已越过授权进入取数；脚本校验返回通过
        when(dataSourceService.getRequiredDataSourceByCode(anyString())).thenThrow(new IllegalStateException("已越过授权进入取数"));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);
        // mock 方法：有修改权限、没有脚本权限
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));

        // 调用，并断言异常：1. 修改已有数据集，带编号、脚本未改动（改了 SQL、参数顺序），放行，进入取数
        AjDataSetTestReqVO unchanged = testReqFrom(scriptReq("tp1")).setId(id).setQuery("select 2");
        Collections.reverse(unchanged.getParams());
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(unchanged));

        // 2. 带编号、脚本改了：拒绝
        AjDataSetTestReqVO changed = testReqFrom(scriptReq("tp1")).setId(id);
        changed.getTransforms().get(0).setTransformScript(JS_SCRIPT + " ");
        assertServiceException(() -> dataSetService.testDataSet(changed), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 3. 不带编号（新增时的测试）：拒绝
        AjDataSetTestReqVO noId = testReqFrom(scriptReq("tp1"));
        assertServiceException(() -> dataSetService.testDataSet(noId), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 4. 编号不存在
        AjDataSetTestReqVO notExists = testReqFrom(scriptReq("tp1")).setId(9999L);
        assertServiceException(() -> dataSetService.testDataSet(notExists), AJ_DATA_SET_NOT_EXISTS);
        // 5. 只有新增权限（没有修改、脚本权限）：即使脚本未改动也拒绝
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_CREATE.equals(invocation.getArgument(0)));
        assertServiceException(() -> dataSetService.testDataSet(unchanged), AJ_DATA_SET_SCRIPT_FORBIDDEN);
    }

    @Test
    public void testScriptAuth_withoutPermission_sqlFragmentUnchanged_allowed() {
        // mock 数据：带脚本的参数 p1 已声明为 sql 片段
        AjDataSetSaveReqVO createReq = scriptReq("sf1");
        createReq.getParams().get(0).setType("sql");
        Long id = create(createReq);
        // mock 方法：有修改权限、没有脚本权限
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));

        // 调用：脚本原文不变，sql 只是大小写、空白不同；无脚本的 p2 改类型、改名称
        AjDataSetSaveReqVO updateReq = scriptReq("sf1");
        updateReq.setId(id).setVersion(0).setName("改名");
        updateReq.getParams().get(0).setType(" SQL ");
        updateReq.getParams().get(1).setType("int");
        dataSetService.updateDataSet(updateReq);
        // 断言：保存放行
        assertEquals("改名", dataSetMapper.selectById(id).getName());

        // 调用，并断言异常：测试预览同样放行，进入取数（异常来自数据源服务的 Mock）
        when(dataSourceService.getRequiredDataSourceByCode(anyString())).thenThrow(new IllegalStateException("已越过授权进入取数"));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(testReqFrom(updateReq).setId(id)));
    }

    @Test
    public void testScriptAuth_withoutPermission_scriptParamToSqlFragment_rejected() {
        // mock 数据：带脚本的参数 p1 是普通类型（string）
        Long id = create(scriptReq("sf2"));
        // mock 方法：有修改权限、没有脚本权限
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));

        // 调用，并断言异常：脚本原文不变、只把 p1 改为 sql 片段，保存与测试预览都拒绝（脚本返回值会变成 SQL 结构）
        AjDataSetSaveReqVO toSql = scriptReq("sf2");
        toSql.setId(id).setVersion(0);
        toSql.getParams().get(0).setType(" Sql ");
        assertServiceException(() -> dataSetService.updateDataSet(toSql), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        assertServiceException(() -> dataSetService.testDataSet(testReqFrom(toSql).setId(id)), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        assertEquals("string", dataSetParamMapper.selectListBySetCode("sf2").stream()
                .filter(param -> "p1".equals(param.getName())).findFirst().get().getType());

        // 准备参数
        AjDataSetSaveReqVO toInt = scriptReq("sf2");
        toInt.setId(id).setVersion(0);
        toInt.getParams().get(0).setType("int");

        // 调用：普通类型之间的修改不影响脚本语义，放行
        dataSetService.updateDataSet(toInt);
        // 断言
        assertEquals(1, dataSetMapper.selectById(id).getVersion());
    }

    private static AjDataSetTestReqVO testReqFrom(AjDataSetSaveReqVO saveReqVO) {
        return testReq().setParams(saveReqVO.getParams()).setTransforms(saveReqVO.getTransforms());
    }

    private static AjDataSetTestReqVO testReq() {
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("sql").setSourceCode("ds1").setQuery("select 1");
        return reqVO;
    }

    @Test
    public void testScriptAuth_getDataDoesNotCheckPermission() {
        // mock 数据：创建带脚本的数据集 run1
        create(scriptReq("run1"));
        // mock 方法：取数的人没有脚本权限，数据源、脚本执行器放行
        grantScriptPermission(false); // 取数的人没有脚本权限
        JSONObject row = new JSONObject();
        row.put("a", 1);
        prepareSqlSource(Arrays.asList(row));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);
        when(scriptExecutor.transformJs(anyString(), any())).thenAnswer(inv -> inv.getArgument(1));
        when(scriptExecutor.transformGroovy(anyString(), any())).thenAnswer(inv -> inv.getArgument(1));
        clearInvocations(securityFrameworkService);

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("run1", Collections.singletonMap("p1", "1"));
        // 断言：取数成功，脚本校验、转换都执行，且没有检查任何权限
        assertEquals(1, result.getList().size());
        verify(scriptExecutor).validateParam(eq(RULE), argThat(param -> "run1".equals(param.getSetCode())
                && "p1".equals(param.getParamName()) && "1".equals(param.getSampleItem())));
        verify(scriptExecutor).transformJs(eq(JS_SCRIPT), any());
        verify(scriptExecutor).transformGroovy(eq(GROOVY_SCRIPT), any());
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    @Test
    public void testVerifyParam_fullParamPassedToScript() {
        // 准备参数：完整的参数校验请求
        AjDataSetParamVerifyReqVO reqVO = new AjDataSetParamVerifyReqVO();
        reqVO.setSetCode("v1").setName("orderNo").setDescription("订单号").setType("string").setSampleValue("abc")
                .setRequired(true).setValidationScript(RULE).setSort(2);
        // mock 方法：脚本校验返回 ABC，并捕获传给脚本的参数
        ArgumentCaptor<AjScriptExecutor.VerificationParam> captor = ArgumentCaptor.forClass(AjScriptExecutor.VerificationParam.class);
        when(scriptExecutor.validateParam(eq(RULE), captor.capture())).thenReturn("ABC");

        // 调用：返回脚本的校验结果
        Object result = dataSetService.verifyDataSetParam(reqVO);
        // 断言
        assertEquals("ABC", result);
        // 断言：请求字段完整传给了脚本
        // 同源 DataSetParamDto 的字段
        AjScriptExecutor.VerificationParam param = captor.getValue();
        assertEquals("v1", param.getSetCode());
        assertEquals("orderNo", param.getParamName());
        assertEquals("订单号", param.getParamDesc());
        assertEquals("string", param.getParamType());
        assertEquals("abc", param.getSampleItem());
        assertEquals(1, param.getRequiredFlag());
        assertEquals(RULE, param.getValidationRules());
        assertEquals(2, param.getOrderNum());

        // mock 方法：脚本校验返回 false
        when(scriptExecutor.validateParam(eq(RULE), any())).thenReturn(false);

        // 调用
        Object result2 = dataSetService.verifyDataSetParam(reqVO);
        // 断言
        assertEquals(false, result2);

        // 准备参数：只有示例项和校验规则也可以
        AjDataSetParamVerifyReqVO minimal = new AjDataSetParamVerifyReqVO();
        minimal.setSampleValue("x").setValidationScript(RULE);

        // 调用
        Object result3 = dataSetService.verifyDataSetParam(minimal);
        // 断言
        assertEquals(false, result3);
    }

    @Test
    public void testParamVerifyReqVO_validation() {
        // 校验器
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        // 下面各项校验
        // name 等字段可选：只有校验脚本即可通过
        AjDataSetParamVerifyReqVO minimal = new AjDataSetParamVerifyReqVO().setValidationScript(RULE);
        assertTrue(validator.validate(minimal).isEmpty());
        // 新增字段在上限内通过
        AjDataSetParamVerifyReqVO full = new AjDataSetParamVerifyReqVO().setSetCode(repeat('c', 50)).setName(repeat('n', 50))
                .setDescription(repeat('d', 100)).setType(repeat('t', 255)).setSampleValue(repeat('s', 1080))
                .setRequired(true).setValidationScript(repeat('r', 2048)).setSort(1);
        assertTrue(validator.validate(full).isEmpty());
        // 校验脚本必填
        for (String script : new String[]{null, "", "  "}) {
            assertEquals(Arrays.asList("validationScript"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(script)));
        }
        // 各字段长度上限，同 AjDataSetSaveReqVO.Param 与数据集编码
        assertEquals(Arrays.asList("setCode"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(RULE).setSetCode(repeat('c', 51))));
        assertEquals(Arrays.asList("name"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(RULE).setName(repeat('n', 51))));
        assertEquals(Arrays.asList("description"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(RULE).setDescription(repeat('d', 101))));
        assertEquals(Arrays.asList("type"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(RULE).setType(repeat('t', 256))));
        assertEquals(Arrays.asList("sampleValue"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(RULE).setSampleValue(repeat('s', 1081))));
        assertEquals(Arrays.asList("validationScript"), violationPaths(validator, new AjDataSetParamVerifyReqVO().setValidationScript(repeat('r', 2049))));
    }

    private static List<String> violationPaths(Validator validator, Object bean) {
        List<String> paths = new ArrayList<>();
        validator.validate(bean).forEach(violation -> paths.add(violation.getPropertyPath().toString()));
        Collections.sort(paths);
        return paths;
    }

    private static String repeat(char ch, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, ch);
        return new String(chars);
    }

    /**
     * 按 dataset.json 的方式把 JSON 文本绑定成数据集定义：用于验证多余字段、旧键名
     */
    private static AjDataSetDefinitionBO definition(String json) {
        return JsonUtils.parseObject(json, AjDataSetDefinitionBO.class);
    }

    private static AjDataSetDefinitionBO sqlDefinition(String code) {
        return new AjDataSetDefinitionBO().setCode(code).setName("x").setType("sql");
    }

    @Test
    public void testExportDataSetDefinitions() {
        // mock 数据：exp1（带脚本、示例结果）、exp2
        AjDataSetSaveReqVO reqVO = scriptReq("exp1");
        reqVO.setSampleResult("[{\"a\":1}]");
        create(reqVO);
        dataSetService.createDataSet(sqlReq("exp2", "select 2"));

        // 调用：导出时夹带不存在、重复、空白的编码
        List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Arrays.asList("exp1", "none", "exp2", "exp1", ""));
        // 断言：导出内容
        assertEquals(2, definitions.size()); // 不存在的编码、重复的编码、空白编码跳过
        AjDataSetDefinitionBO definition = definitions.get(0);
        assertEquals("exp1", definition.getCode());
        assertEquals("exp1 名称", definition.getName());
        assertEquals("exp1 描述", definition.getDescription());
        assertEquals("sql", definition.getType());
        assertEquals("ds1", definition.getSourceCode());
        assertEquals("select 1", definition.getQuery());
        assertEquals("[{\"a\":1}]", definition.getSampleResult());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), definition.getStatus());
        assertEquals(2, definition.getDataSetParams().size());
        AjDataSetDefinitionBO.Param param = definition.getDataSetParams().get(0);
        assertEquals("p1", param.getName());
        assertEquals(RULE, param.getValidationScript());
        assertTrue(param.getRequired());
        assertEquals(1, param.getSort());
        assertEquals(2, definition.getDataSetParams().get(1).getSort());
        assertEquals(3, definition.getDataSetTransforms().size());
        assertEquals("js", definition.getDataSetTransforms().get(0).getType());
        assertEquals(JS_SCRIPT, definition.getDataSetTransforms().get(0).getTransformScript());
        assertEquals("after", definition.getDataSetTransforms().get(0).getStage()); // 未指定阶段按后置导出
        assertEquals(3, definition.getDataSetTransforms().get(2).getSort());
        // 写进 dataset.json 的键：同新表字段；空值不写；不含编号、版本号、审计字段、数据源连接配置、AJ 的键名
        // cacheTime：结果缓存时长（AF.07），未设置时按 0 保存、导出，随定义一起迁移
        assertEquals(0, definition.getCacheTime());
        assertEquals(ImmutableSet.of("code", "name", "description", "type", "sourceCode", "query", "sampleResult", "status",
                "cacheTime", "dataSetParams", "dataSetTransforms"), jsonKeys(definition));
        assertEquals(ImmutableSet.of("name", "description", "type", "sampleValue", "required", "validationScript", "sort"),
                jsonKeys(param));
        assertEquals(ImmutableSet.of("name", "description", "type", "sampleValue", "required", "sort"), // validationScript 为空
                jsonKeys(definition.getDataSetParams().get(1)));
        assertEquals(ImmutableSet.of("type", "transformScript", "stage", "sort"), jsonKeys(definition.getDataSetTransforms().get(0)));
        String json = JsonUtils.toJsonString(definitions);
        for (String key : new String[]{"\"id\"", "\"version\"", "\"creator\"", "\"updater\"", "\"deleted\"", "\"setCode\"",
                "\"config\"", "\"password\"", "\"enableFlag\"", "\"dataSetParamDtoList\"", "\"params\"", "\"transforms\""}) {
            assertFalse(json.contains(key), key);
        }

        // 调用
        boolean result = dataSetService.exportDataSetDefinitionList(null).isEmpty();
        // 断言：编码列表为 null 或空时返回空列表
        assertTrue(result);
        assertTrue(dataSetService.exportDataSetDefinitionList(Collections.emptyList()).isEmpty());
    }

    private static Set<String> jsonKeys(Object bean) {
        return new HashSet<>(JsonUtils.getObjectMapper().valueToTree(bean).propertyNames());
    }

    @Test
    public void testImportDataSetDefinitions_roundTrip() {
        // mock 数据：创建带脚本的关闭状态数据集，导出定义后删除
        AjDataSetSaveReqVO reqVO = scriptReq("rt1");
        reqVO.setSampleResult("[{\"a\":1}]");
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reqVO.getParams().get(1).setRequired(false);
        Long id = create(reqVO);
        List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Arrays.asList("rt1"));
        dataSetService.deleteDataSet(id);

        // 调用
        // 经 dataset.json 的序列化、绑定往返（同大屏 ZIP），再导入
        List<AjDataSetDefinitionBO> fromFile = JsonUtils.parseArray(JsonUtils.toJsonString(definitions), AjDataSetDefinitionBO.class);
        assertEquals(definitions, fromFile);
        grantScriptPermission(false); // 导入本身不检查权限，由调用方负责
        dataSetService.importDataSetDefinitionList(fromFile);
        // 断言：导入为新行，版本号重置，状态、示例结果、参数、转换都保留
        AjDataSetDO imported = dataSetMapper.selectByCode("rt1");
        assertNotNull(imported);
        assertNotEquals(id, imported.getId()); // 原数据集已逻辑删除，同编码重新导入为新行
        assertEquals(0, imported.getVersion());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), imported.getStatus()); // 状态随定义往返
        assertEquals("select 1", imported.getQuery());
        assertEquals("[{\"a\":1}]", imported.getSampleResult());
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("rt1");
        assertEquals(2, params.size());
        assertEquals(RULE, params.get(0).getValidationScript());
        assertTrue(params.get(0).getRequired());
        assertFalse(params.get(1).getRequired());
        List<AjDataSetTransformDO> transforms = dataSetTransformMapper.selectListBySetCode("rt1");
        assertEquals(3, transforms.size());
        assertEquals(JS_SCRIPT, transforms.get(0).getTransformScript());
        assertEquals(GROOVY_SCRIPT, transforms.get(2).getTransformScript());
        assertEquals(2, transforms.get(1).getSort());
        // 再导出一次，与第一次导出的定义一致
        assertEquals(definitions, dataSetService.exportDataSetDefinitionList(Arrays.asList("rt1")));
    }

    @Test
    public void testImportDataSetDefinitions_skipsExistingCode() {
        // mock 数据：已有 ex1
        Long id = dataSetService.createDataSet(sqlReq("ex1", "select old"));
        // 准备参数：定义 ex1（编码已存在）和 ex2
        AjDataSetDefinitionBO definition = sqlDefinition("ex1").setName("导入").setSourceCode("ds1").setQuery("select new");
        AjDataSetDefinitionBO other = sqlDefinition("ex2").setName("另一个").setQuery("select 2");

        // 调用
        dataSetService.importDataSetDefinitionList(Arrays.asList(definition, other));
        // 断言
        assertEquals("select old", dataSetMapper.selectById(id).getQuery()); // 同编码跳过，不覆盖
        assertNotNull(dataSetMapper.selectByCode("ex2"));
        assertEquals(2, dataSetMapper.selectCount());

        // 调用：null 或空列表不报错
        dataSetService.importDataSetDefinitionList(null);
        dataSetService.importDataSetDefinitionList(Collections.emptyList());
        // 断言：不新增数据集
        assertEquals(2, dataSetMapper.selectCount());
    }

    @Test
    public void testExportImportDataSetList_roundTrip() {
        // mock 数据：fx1（带脚本）、fx2
        Long id1 = create(scriptReq("fx1"));
        Long id2 = dataSetService.createDataSet(sqlReq("fx2", "select 2"));

        // 调用：按编号导出，夹带不存在的编号
        List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetList(Arrays.asList(id1, id2, 99999L));
        // 断言：与按编码导出（大屏 ZIP 的 dataset.json）同一格式
        assertEquals(dataSetService.exportDataSetDefinitionList(Arrays.asList("fx1", "fx2")), definitions);
        assertTrue(dataSetService.exportDataSetList(null).isEmpty());
        assertTrue(dataSetService.exportDataSetList(Collections.emptyList()).isEmpty());

        // 调用：删除 fx1 后导入导出的文件；fx2 编码已存在
        byte[] content = JsonUtils.toJsonByte(definitions);
        dataSetService.deleteDataSet(id1);
        grantScriptPermission(true);
        AjDataSetImportRespVO respVO = dataSetService.importDataSetList(content);
        // 断言：fx1 重新新建，fx2 跳过不覆盖
        assertEquals(Collections.singletonList("fx1"), respVO.getCreateCodes());
        assertEquals(Collections.singletonList("fx2"), respVO.getExistCodes());
        assertEquals(id2, dataSetMapper.selectByCode("fx2").getId());
        assertEquals(definitions, dataSetService.exportDataSetDefinitionList(Arrays.asList("fx1", "fx2")));
    }

    @Test
    public void testImportDataSetList_codeCollision() {
        // mock 数据：已有 cc1
        Long id = dataSetService.createDataSet(sqlReq("cc1", "select old"));
        // 准备参数：cc1 已存在；cc2 在同一个文件里出现两次
        byte[] content = JsonUtils.toJsonByte(Arrays.asList(
                sqlDefinition("cc1").setQuery("select new"),
                sqlDefinition("cc2").setName("第一个").setQuery("select 2"),
                sqlDefinition("cc2").setName("第二个").setQuery("select 3")));

        // 调用
        AjDataSetImportRespVO respVO = dataSetService.importDataSetList(content);
        // 断言：已存在的跳过，同批重复的只导入第一个
        assertEquals(Collections.singletonList("cc2"), respVO.getCreateCodes());
        assertEquals(Collections.singletonList("cc1"), respVO.getExistCodes());
        assertEquals("select old", dataSetMapper.selectById(id).getQuery());
        assertEquals("第一个", dataSetMapper.selectByCode("cc2").getName());
        assertEquals(2, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetList_failedBatchNotImported() {
        // mock 方法：当前租户没有 ds_missing
        when(dataSourceService.getRequiredDataSourceByCode("ds_missing")).thenThrow(exception(AJ_DATA_SOURCE_NOT_EXISTS));

        // 调用，并断言异常：引用的数据源不存在、定义不合法，整批不导入
        assertServiceException(() -> dataSetService.importDataSetList(JsonUtils.toJsonByte(Arrays.asList(
                sqlDefinition("fb1").setSourceCode("ds1").setQuery("select 1"),
                sqlDefinition("fb2").setSourceCode("ds_missing").setQuery("select 2")))), AJ_DATA_SOURCE_NOT_EXISTS);
        assertServiceExceptionCode(() -> dataSetService.importDataSetList(JsonUtils.toJsonByte(Arrays.asList(
                sqlDefinition("fb3").setQuery("select 3"), sqlDefinition("fb4").setStatus(2)))), AJ_DATA_SET_DEFINITION_INVALID);
        // 断言
        assertEquals(0, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetList_scriptPermission() {
        // 准备参数：带脚本的定义
        Long id = create(scriptReq("sp1"));
        byte[] content = JsonUtils.toJsonByte(dataSetService.exportDataSetList(Collections.singletonList(id)));
        dataSetService.deleteDataSet(id);

        // 调用，并断言异常：没有脚本权限时拒绝，不写入
        grantScriptPermission(false);
        assertServiceException(() -> dataSetService.importDataSetList(content), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言
        assertNull(dataSetMapper.selectByCode("sp1"));

        // 调用
        dataSetService.importDataSetList(JsonUtils.toJsonByte(Collections.singletonList(sqlDefinition("sp2"))));
        // 断言：不含脚本的定义不需要脚本权限
        assertNotNull(dataSetMapper.selectByCode("sp2"));

        // 准备参数
        grantScriptPermission(true);

        // 调用：有脚本权限时导入
        dataSetService.importDataSetList(content);
        // 断言
        assertNotNull(dataSetMapper.selectByCode("sp1"));
    }

    @Test
    public void testImportDataSetList_invalidFile() {
        // 调用，并断言异常：空文件、空数组、不是 JSON、不是数组、类型不符（编码写成数字），都按定义不合法拒绝
        for (String text : new String[]{"", "  ", "[]", "{", "{\"code\":\"x\"}", "[{\"code\":1,\"name\":\"x\",\"type\":\"sql\"}]",
                "[{\"code\":\"x\",\"name\":\"x\",\"type\":\"sql\"}] 1"}) {
            assertServiceExceptionCode(() -> dataSetService.importDataSetList(text.getBytes(StandardCharsets.UTF_8)),
                    AJ_DATA_SET_DEFINITION_INVALID);
        }
        assertServiceExceptionCode(() -> dataSetService.importDataSetList(null), AJ_DATA_SET_DEFINITION_INVALID);
        // 断言
        assertEquals(0, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetDefinitions_validateDataSourceOfCreated() {
        // mock 数据：已有 ex1；当前租户有数据源 ds1，没有 ds_missing
        dataSetService.createDataSet(sqlReq("ex1", "select old"));
        when(dataSourceService.getRequiredDataSourceByCode("ds_missing")).thenThrow(exception(AJ_DATA_SOURCE_NOT_EXISTS));
        clearInvocations(dataSourceService);

        // 调用：已存在同编码的 ex1 跳过，不校验它的数据源；新建的 in1 引用当前租户的同编码数据源 ds1，允许
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("ex1").setSourceCode("ds_missing").setQuery("select new"),
                sqlDefinition("in1").setSourceCode("ds1").setQuery("select 1")));
        // 断言
        assertNotNull(dataSetMapper.selectByCode("in1"));
        verify(dataSourceService).getRequiredDataSourceByCode("ds1");
        verify(dataSourceService, never()).getRequiredDataSourceByCode("ds_missing");

        // 调用，并断言异常：新建的 in3 引用当前租户不存在的数据源，整批拒绝，同批合法的 in2 也不导入
        assertServiceException(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("in2").setSourceCode("ds1").setQuery("select 2"),
                sqlDefinition("in3").setSourceCode("ds_missing").setQuery("select 3"))), AJ_DATA_SOURCE_NOT_EXISTS);
        // 断言
        assertNull(dataSetMapper.selectByCode("in2"));
        assertNull(dataSetMapper.selectByCode("in3"));
    }

    @Test
    public void testImportDataSetDefinitions_ignoresExtraFields() {
        // 准备参数
        // 新键名的定义带上编号、版本号、审计字段等多余字段：绑定时忽略，不采用
        AjDataSetDefinitionBO definition = definition("{\"id\":-88,\"code\":\"nk1\",\"name\":\"新数据集\",\"description\":\"d\","
                + "\"type\":\"sql\",\"sourceCode\":\"mysql_biz\",\"query\":\"select * from t\","
                + "\"sampleResult\":\"[{\\\"a\\\":1},{\\\"a\\\":2}]\",\"deleted\":true,\"version\":7,"
                + "\"creator\":\"admin\",\"contextData\":{\"x\":1},"
                + "\"dataSetParams\":[{\"id\":1,\"setCode\":\"other\",\"name\":\"p\",\"sampleValue\":\"1\",\"required\":false,\"sort\":1}],"
                + "\"dataSetTransforms\":[{\"id\":2,\"type\":\"dict\",\"transformScript\":\"{\\\"a\\\":{\\\"1\\\":\\\"x\\\"}}\",\"sort\":5}]}");

        // 调用
        dataSetService.importDataSetDefinitionList(Arrays.asList(definition));
        // 断言
        AjDataSetDO imported = dataSetMapper.selectByCode("nk1");
        assertNotEquals(-88L, imported.getId());
        assertEquals(0, imported.getVersion()); // 版本号不沿用
        assertNotEquals("admin", imported.getCreator()); // 审计字段不沿用
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), imported.getStatus()); // 没有 status 默认开启
        assertEquals(1, JSON.parseArray(imported.getSampleResult()).size());
        assertEquals("新数据集", imported.getName());
        assertEquals("d", imported.getDescription());
        assertEquals("sql", imported.getType());
        assertEquals("mysql_biz", imported.getSourceCode());
        assertEquals("select * from t", imported.getQuery());
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("nk1"); // 参数里的 setCode 不采用
        assertEquals(1, params.size());
        assertEquals("p", params.get(0).getName());
        assertEquals("1", params.get(0).getSampleValue());
        assertFalse(params.get(0).getRequired());
        assertEquals(1, params.get(0).getSort());
        assertEquals(1, dataSetTransformMapper.selectListBySetCode("nk1").get(0).getSort());
        assertTrue(dataSetParamMapper.selectListBySetCode("other").isEmpty());
    }

    @Test
    public void testImportDataSetDefinitions_ajKeysNotRead() {
        // 1. AJ 原版 DataSetDto 的键名不再识别：没有 code、name、type，定义不合法，整批不导入
        AjDataSetDefinitionBO ajShape = definition("{\"setCode\":\"aj1\",\"setName\":\"源数据集\",\"setType\":\"sql\","
                + "\"sourceCode\":\"ds1\",\"dynSentence\":\"select 1\",\"caseResult\":\"[]\"}");
        assertNull(ajShape.getCode());
        assertNull(ajShape.getQuery());
        assertServiceExceptionCode(() -> dataSetService.hasDataSetDefinitionScript(Arrays.asList(ajShape)), AJ_DATA_SET_DEFINITION_INVALID);
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ajShape)), AJ_DATA_SET_DEFINITION_INVALID);
        // 2. 参数里用 AJ 的 paramName：参数名为空，不合法
        AjDataSetDefinitionBO ajParam = definition("{\"code\":\"aj2\",\"name\":\"x\",\"type\":\"sql\","
                + "\"dataSetParams\":[{\"paramName\":\"p\",\"validationRules\":\"x\"}]}");
        assertServiceExceptionCode(() -> dataSetService.hasDataSetDefinitionScript(Arrays.asList(ajParam)), AJ_DATA_SET_DEFINITION_INVALID);
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ajParam)), AJ_DATA_SET_DEFINITION_INVALID);
        assertEquals(0, dataSetMapper.selectCount());

        // 3. AJ 的参数、转换数组键（含两类脚本）不读：判断含脚本和导入看到的是同一份对象，都当成没有参数、转换，
        // 脚本既不会被导入，也不会绕过脚本权限
        AjDataSetDefinitionBO ajArrays = definition("{\"code\":\"aj3\",\"name\":\"x\",\"type\":\"sql\","
                + "\"dataSetParamDtoList\":[{\"paramName\":\"p\",\"validationRules\":\"x\"}],"
                + "\"dataSetTransformDtoList\":[{\"transformType\":\"javaBean\",\"transformScript\":\"x\"}]}");
        assertNull(ajArrays.getDataSetParams());
        assertNull(ajArrays.getDataSetTransforms());
        assertFalse(dataSetService.hasDataSetDefinitionScript(Arrays.asList(ajArrays)));
        dataSetService.importDataSetDefinitionList(Arrays.asList(ajArrays));
        assertTrue(dataSetParamMapper.selectListBySetCode("aj3").isEmpty());
        assertTrue(dataSetTransformMapper.selectListBySetCode("aj3").isEmpty());
        // 4. 新键名里的两类脚本：判断为含脚本
        AjDataSetDefinitionBO validation = sqlDefinition("nk2").setDataSetParams(Collections.singletonList(
                new AjDataSetDefinitionBO.Param().setName("p").setValidationScript("x")));
        AjDataSetDefinitionBO groovy = sqlDefinition("nk3").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("javaBean").setTransformScript("x")));
        assertTrue(dataSetService.hasDataSetDefinitionScript(Arrays.asList(validation)));
        assertTrue(dataSetService.hasDataSetDefinitionScript(Arrays.asList(groovy)));
    }

    @Test
    public void testImportDataSetDefinitions_status() {
        // 调用：只认 status（0 开启、1 关闭）；没有 status 时默认开启；enableFlag 不参与
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("st0").setStatus(0),
                sqlDefinition("st1").setStatus(1),
                sqlDefinition("stn"),
                definition("{\"code\":\"ef0\",\"name\":\"x\",\"type\":\"sql\",\"enableFlag\":0}"),
                definition("{\"code\":\"ef1\",\"name\":\"x\",\"type\":\"sql\",\"enableFlag\":1,\"status\":1}"),
                definition("{\"code\":\"ef2\",\"name\":\"x\",\"type\":\"sql\",\"enableFlag\":2,\"status\":0}")));
        // 断言：只认 status，enableFlag 不参与
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("st0").getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), dataSetMapper.selectByCode("st1").getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("stn").getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("ef0").getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), dataSetMapper.selectByCode("ef1").getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("ef2").getStatus());

        // 调用，并断言异常：status 不是 0、1，定义不合法，整批不导入
        AjDataSetDefinitionBO badStatus = sqlDefinition("st2").setStatus(2);
        AjDataSetDefinitionBO ok = sqlDefinition("st3");
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ok, badStatus)), AJ_DATA_SET_DEFINITION_INVALID);
        // 断言
        assertNull(dataSetMapper.selectByCode("st3"));
        assertEquals(6, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetDefinitions_missingParamAndTransformArrays() {
        // 调用
        // 定义缺 dataSetParams、dataSetTransforms（null）或为空列表：按没有参数、转换导入
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("na1").setSourceCode("ds1").setQuery("select 1"),
                sqlDefinition("na2").setDataSetParams(Collections.emptyList()).setDataSetTransforms(Collections.singletonList(
                        new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{}"))),
                sqlDefinition("na3").setDataSetTransforms(Collections.emptyList()).setDataSetParams(Collections.singletonList(
                        new AjDataSetDefinitionBO.Param().setName("p").setSort(1)))));
        // 断言
        assertNotNull(dataSetMapper.selectByCode("na1"));
        assertTrue(dataSetParamMapper.selectListBySetCode("na1").isEmpty());
        assertTrue(dataSetTransformMapper.selectListBySetCode("na1").isEmpty());
        assertTrue(dataSetParamMapper.selectListBySetCode("na2").isEmpty());
        assertEquals(1, dataSetTransformMapper.selectListBySetCode("na2").size());
        assertEquals(1, dataSetParamMapper.selectListBySetCode("na3").size());
        assertTrue(dataSetTransformMapper.selectListBySetCode("na3").isEmpty());
        // 含脚本判断同样把缺数组当成空
        assertFalse(dataSetService.hasDataSetDefinitionScript(Arrays.asList(sqlDefinition("na4"))));
    }

    @Test
    public void testImportDataSetDefinitions_nullElements() {
        // 准备参数：定义、参数、转换里有 null 元素
        List<AjDataSetDefinitionBO.Param> nullParam = new ArrayList<>();
        nullParam.add(null);
        List<AjDataSetDefinitionBO.Transform> nullTransform = new ArrayList<>();
        nullTransform.add(null);
        AjDataSetDefinitionBO ok = sqlDefinition("ne0");

        // 调用，并断言异常：格式不正确，整批不导入（与缺省、空列表不同）
        for (AjDataSetDefinitionBO bad : Arrays.asList(null, sqlDefinition("ne1").setDataSetParams(nullParam),
                sqlDefinition("ne2").setDataSetTransforms(nullTransform))) {
            assertServiceExceptionCode(() -> dataSetService.hasDataSetDefinitionScript(Arrays.asList(ok, bad)), AJ_DATA_SET_DEFINITION_INVALID);
            assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ok, bad)), AJ_DATA_SET_DEFINITION_INVALID);
        }
        // 断言：没有导入任何数据集
        assertEquals(0, dataSetMapper.selectCount());

        // 准备参数：不可变列表（List.of 不允许查询 null）
        AjDataSetDefinitionBO immutable = sqlDefinition("ne3")
                .setDataSetParams(immutableList(new AjDataSetDefinitionBO.Param().setName("p")))
                .setDataSetTransforms(immutableList());

        // 调用，并断言：也能判断是否含脚本
        assertFalse(dataSetService.hasDataSetDefinitionScript(immutableList(immutable)));

        // 调用：导入
        dataSetService.importDataSetDefinitionList(immutableList(immutable));
        // 断言：也能正常转换
        assertTrue(dataSetParamMapper.selectListBySetCode("ne3").get(0).getRequired()); // required 缺省按必填
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("ne3").getStatus()); // status 缺省开启
    }

    @Test
    public void testImportDataSetDefinitions_duplicateCodeInSameBatch() {
        // 同一批里编码重复：只导入第一个；已存在的编码按批量查询的结果跳过
        // mock 数据：已有 dup0
        dataSetService.createDataSet(sqlReq("dup0", "select old"));

        // 调用：同批 dup1 出现两次，另含已存在的 dup0
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("dup1").setName("第一个").setQuery("select 1"),
                sqlDefinition("dup1").setName("第二个").setQuery("select 2"),
                sqlDefinition("dup0").setName("已存在").setQuery("select new")));
        // 断言：只导入第一个 dup1，已存在的 dup0 不覆盖
        assertEquals("第一个", dataSetMapper.selectByCode("dup1").getName());
        assertEquals("select old", dataSetMapper.selectByCode("dup0").getQuery());
        assertEquals(2, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetDefinitions_sortsAndRequired() {
        // 准备参数
        // 参数、转换的 sort 乱序、缺失，required 缺失
        AjDataSetDefinitionBO definition = sqlDefinition("ord1").setSourceCode("ds1").setQuery("select 1")
                .setDataSetParams(Arrays.asList(new AjDataSetDefinitionBO.Param().setName("b").setSort(2).setRequired(false),
                        new AjDataSetDefinitionBO.Param().setName("c"), new AjDataSetDefinitionBO.Param().setName("a").setSort(1)))
                .setDataSetTransforms(Arrays.asList(
                        new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{\"y\":{}}").setSort(3),
                        new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{\"x\":{}}").setSort(1)));

        // 调用
        dataSetService.importDataSetDefinitionList(Arrays.asList(definition));
        // 断言
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("ord1");
        assertEquals(Arrays.asList("a", "b", "c"), params.stream().map(AjDataSetParamDO::getName).collect(Collectors.toList())); // 空值排最后
        assertEquals(Arrays.asList(1, 2, 3), params.stream().map(AjDataSetParamDO::getSort).collect(Collectors.toList()));
        assertTrue(params.get(0).getRequired()); // required 缺失按必填
        assertFalse(params.get(1).getRequired());
        List<AjDataSetTransformDO> transforms = dataSetTransformMapper.selectListBySetCode("ord1");
        assertEquals(2, transforms.size());
        assertEquals("dict", transforms.get(0).getType());
        assertEquals("{\"x\":{}}", transforms.get(0).getTransformScript());
        assertEquals(1, transforms.get(0).getSort()); // 按 sort 排序后从 1 重新编号
        assertEquals("{\"y\":{}}", transforms.get(1).getTransformScript());
        assertEquals(2, transforms.get(1).getSort());
        // 导出的是重新编号后的 sort
        AjDataSetDefinitionBO exported = dataSetService.exportDataSetDefinitionList(Arrays.asList("ord1")).get(0);
        assertEquals(Arrays.asList(1, 2), exported.getDataSetTransforms().stream()
                .map(AjDataSetDefinitionBO.Transform::getSort).collect(Collectors.toList()));
        // 原定义对象不被修改（排序作用在转换后的请求上）
        assertEquals("b", definition.getDataSetParams().get(0).getName());
    }

    @Test
    public void testImportDataSetDefinitions_invalidDefinition() {
        // 调用，并断言异常：各种不合法的定义都被拒绝
        AjDataSetDefinitionBO noCode = sqlDefinition(null);
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(noCode)), AJ_DATA_SET_DEFINITION_INVALID);
        // 断言
        AjDataSetDefinitionBO longCode = sqlDefinition(StrUtil.repeat('c', 51));
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(longCode)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badType = sqlDefinition("bt").setType("excel");
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(badType)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badTransform = sqlDefinition("bt2").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("python").setTransformScript("x")));
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(badTransform)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO noParamName = sqlDefinition("bt3").setDataSetParams(Collections.singletonList(
                new AjDataSetDefinitionBO.Param().setSampleValue("1")));
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(noParamName)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badStatus = sqlDefinition("bt4").setStatus(9);
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(badStatus)), AJ_DATA_SET_DEFINITION_INVALID);
        // 断言：不合法的定义都没有导入
        assertEquals(0, dataSetMapper.selectCount());
    }

    @Test
    public void testHasDataSetDefinitionScript() {
        // 准备参数：不含脚本和含各类脚本的定义
        AjDataSetDefinitionBO plain = sqlDefinition("a")
                .setDataSetParams(Collections.singletonList(new AjDataSetDefinitionBO.Param().setName("p").setValidationScript(" ")))
                .setDataSetTransforms(Arrays.asList(new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{}"),
                        new AjDataSetDefinitionBO.Transform().setType("js").setTransformScript("")));
        AjDataSetDefinitionBO empty = sqlDefinition("b");
        AjDataSetDefinitionBO js = sqlDefinition("c").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("js").setTransformScript("x")));
        AjDataSetDefinitionBO groovy = sqlDefinition("d").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("javaBean").setTransformScript("x")));
        AjDataSetDefinitionBO rule = sqlDefinition("e").setDataSetParams(Collections.singletonList(
                new AjDataSetDefinitionBO.Param().setName("p").setValidationScript("x")));
        // 类型是 dict 时脚本内容不是脚本
        AjDataSetDefinitionBO dictWithText = sqlDefinition("f").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("x")));

        // 调用
        boolean result = dataSetService.hasDataSetDefinitionScript(Arrays.asList(plain, empty, dictWithText));
        // 断言：是否含脚本的判断
        assertFalse(result);
        assertTrue(dataSetService.hasDataSetDefinitionScript(Arrays.asList(plain, js)));
        assertTrue(dataSetService.hasDataSetDefinitionScript(Arrays.asList(groovy)));
        assertTrue(dataSetService.hasDataSetDefinitionScript(Arrays.asList(empty, rule)));
        assertFalse(dataSetService.hasDataSetDefinitionScript(null));
        assertFalse(dataSetService.hasDataSetDefinitionScript(Collections.emptyList()));

        // 调用，并断言异常：与导入同一套校验，定义不合法、HTTP 数据集的请求信息不合法时抛出，不当成「不含脚本」放行
        assertServiceExceptionCode(() -> dataSetService.hasDataSetDefinitionScript(Arrays.asList(plain, null)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badHttp = sqlDefinition("i").setType("http").setQuery("{}");
        assertServiceExceptionCode(() -> dataSetService.hasDataSetDefinitionScript(Arrays.asList(plain, badHttp)), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertServiceExceptionCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(plain, badHttp)), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        // 断言
        assertEquals(0, dataSetMapper.selectCount());
    }

    /**
     * 同 List.of 的列表：不可变；contains、indexOf 查询 null 时抛 NullPointerException
     */
    @SafeVarargs
    private static <T> List<T> immutableList(T... elements) {
        List<T> list = Arrays.asList(elements);
        return new AbstractList<T>() {

            @Override
            public T get(int index) {
                return list.get(index);
            }

            @Override
            public int size() {
                return list.size();
            }

            @Override
            public int indexOf(Object o) {
                return list.indexOf(Objects.requireNonNull(o));
            }

            @Override
            public int lastIndexOf(Object o) {
                return list.lastIndexOf(Objects.requireNonNull(o));
            }

            @Override
            public boolean contains(Object o) {
                return indexOf(o) >= 0;
            }

        };
    }

    // 取数：getDataSetDataPage、testDataSet
    // 需要真实 SQL 的用例先调用 prepareBizOrderSource()：关系型数据源 ds1 指向另一个 H2 内存库（MySQL 模式），
    // AjJdbcManager#query 的 Mock 把收到的 SQL 和绑定值交给它执行，并记录实际执行的 SQL、绑定值

    /**
     * H2 数据源地址
     */
    private static final String H2_URL = "jdbc:h2:mem:ajext;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1";

    private final List<String> executedSql = new ArrayList<>();
    private final List<List<Object>> executedArgs = new ArrayList<>();

    private AjDataSourceDO source;

    /**
     * 准备外部 H2 的业务表 biz_order：id 1..12，id 是 3 的倍数时 status 为 B，其余为 A；数据源 ds1 指向它
     */
    private void prepareBizOrderSource() {
        try (Connection connection = DriverManager.getConnection(H2_URL, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS biz_order");
            statement.execute("CREATE TABLE biz_order (id int primary key, status varchar(10), name varchar(50))");
            for (int i = 1; i <= 12; i++) {
                statement.execute("INSERT INTO biz_order VALUES (" + i + ", '" + (i % 3 == 0 ? "B" : "A") + "', 'n" + i + "')");
            }
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
        useSource("mysql", H2_URL);
        when(jdbcManager.query(any(), any(), any(BoundSql.class), any())).thenAnswer(invocation -> {
            BoundSql boundSql = invocation.getArgument(2);
            executedSql.add(boundSql.getSql());
            executedArgs.add(AjSqlTemplate.getArgs(boundSql));
            return queryH2(boundSql, invocation.getArgument(3));
        });
    }

    /**
     * 不需要真实执行 SQL 时：数据源 ds1 是 MySQL，查询直接返回给定的行
     */
    private void prepareSqlSource(List<JSONObject> rows) {
        useSource("mysql", "jdbc:mysql://h:3306/d");
        when(jdbcManager.query(any(), any(), any(BoundSql.class), any())).thenAnswer(invocation -> {
            BoundSql boundSql = invocation.getArgument(2);
            executedSql.add(boundSql.getSql());
            executedArgs.add(AjSqlTemplate.getArgs(boundSql));
            return rows;
        });
    }

    private void useSource(String type, String jdbcUrl) {
        source = new AjDataSourceDO().setCode("ds1").setName("业务库").setType(type).setConfig(jdbcConfig(jdbcUrl));
        source.setId(1L);
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(source);
    }

    /**
     * 关系型数据源的连接配置 JSON
     */
    static String jdbcConfig(String jdbcUrl) {
        JSONObject config = new JSONObject();
        config.put("driverName", "x.Driver");
        config.put("jdbcUrl", jdbcUrl);
        config.put("username", "u");
        config.put("password", "p");
        return config.toJSONString();
    }

    /**
     * 在外部 H2 执行语句，同 AjJdbcManager：columns 不为 null 时写入结果集的列名
     */
    private static List<JSONObject> queryH2(BoundSql boundSql, List<String> columns) throws SQLException {
        try (Connection connection = DriverManager.getConnection(H2_URL, "sa", "");
             PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
            AjSqlTemplate.bind(statement, boundSql);
            return readH2Rows(statement, columns);
        }
    }

    private static List<JSONObject> readH2Rows(PreparedStatement statement, List<String> columns) throws SQLException {
        try (ResultSet rs = statement.executeQuery()) {
            ResultSetMetaData metaData = rs.getMetaData();
            for (int i = 1; columns != null && i <= metaData.getColumnCount(); i++) {
                columns.add(metaData.getColumnLabel(i));
            }
            List<JSONObject> rows = new ArrayList<>();
            while (rs.next()) {
                JSONObject row = new JSONObject();
                for (int i = 1; i <= metaData.getColumnCount(); i++) {
                    row.put(metaData.getColumnLabel(i), rs.getObject(i));
                }
                rows.add(row);
            }
            return rows;
        }
    }

    private void createDataSet(AjDataSetSaveReqVO reqVO) {
        grantScriptPermission(true);
        dataSetService.createDataSet(reqVO);
        grantScriptPermission(false);
    }

    private static Map<String, Object> ctx(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    @Test
    public void testGetData_mysqlSource_fullChain() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建带参数、dict 转换的数据集 q1
        AjDataSetSaveReqVO reqVO = sqlReq("q1", "select id, status, name from biz_order where status = '${status}' and id < ${maxId} order by id");
        reqVO.setParams(params(param("status", "A", null), param("maxId", "100", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"status\":{\"A\":\"正常\",\"B\":\"异常\"}}")));
        createDataSet(reqVO);

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q1", ctx("status", "A", "maxId", 9));
        // 断言：只取到 id < 9 且 status 为 A 的 6 行，status 经字典转成中文
        assertEquals(0, result.getTotal());
        assertEquals(6, result.getList().size()); // id 1..8 中 status = A：1 2 4 5 7 8
        assertEquals("正常", result.getList().get(0).getString("status"));
        assertEquals(1, result.getList().get(0).getIntValue("id"));
        assertEquals(8, result.getList().get(5).getIntValue("id"));
        // 实际执行的是绑定参数的 SQL：引号里的参数按字符串、数字按数字绑定
        assertEquals(Collections.singletonList("select id, status, name from biz_order where status = ? and id < ? order by id"), executedSql);
        assertEquals(Collections.singletonList(Arrays.asList("A", 9)), executedArgs);
        verify(jdbcManager).query(eq(1L), any(), any(BoundSql.class), any());
    }

    @Test
    public void testGetData_paramValuesBound_structureUnchanged() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 与源的差异：参数值作为绑定值，含引号、注释符、分号也不改变语句结构（匿名分享同样如此）
        // mock 数据：创建数据集 q2
        createDataSet(sqlReq("q2", "select * from biz_order where status = '${status}'"));

        // 调用
        int size = dataSetService.getDataSetDataPage("q2", ctx("status", "A' or '1'='1")).getList().size();
        int size2 = dataSetService.getDataSetDataPage("q2", ctx("status", "A'; drop table biz_order; -- ")).getList().size();
        int size3 = dataSetService.getDataSetDataPage("q2", ctx("status", "A")).getList().size();
        // 不限制参数值长度
        int size4 = dataSetService.getDataSetDataPage("q2", ctx("status", StrUtil.repeat('a', 600))).getList().size();
        // 断言
        assertEquals(0, size);
        assertEquals(0, size2);
        assertEquals(8, size3);
        assertEquals("select * from biz_order where status = ?", executedSql.get(0));
        assertEquals(Collections.singletonList("A' or '1'='1"), executedArgs.get(0));
        assertEquals(0, size4);
    }

    @Test
    public void testGetData_outsideQuoteParamsBound() {
        // mock 方法：数据源查询返回空结果
        prepareSqlSource(new ArrayList<>());
        // mock 数据：创建数据集 q3
        createDataSet(sqlReq("q3", "select * from biz_order where id = ${id}"));

        // 调用
        dataSetService.getDataSetDataPage("q3", ctx("id", "1 or 1=1"));
        dataSetService.getDataSetDataPage("q3", ctx("id", "5"));
        // 断言：引号外的参数也是绑定值，数字串按数字绑定
        assertEquals(Arrays.asList("select * from biz_order where id = ?", "select * from biz_order where id = ?"), executedSql);
        assertEquals(Arrays.asList(Collections.singletonList("1 or 1=1"), Collections.singletonList(5L)), executedArgs);
    }

    @Test
    public void testGetData_outsideQuoteParams_onH2() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 q3：数字、in 列表
        createDataSet(sqlReq("q3", "select id from biz_order where id <= ${max} and id in (${ids}) order by id"));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q3", ctx("max", 5, "ids", "1,3,7"));
        // 断言：in (${ids}) 的逗号字符串（同源文本替换的列表写法）拆成多个绑定值
        assertEquals(Arrays.asList(1, 3), CollectionUtils.convertList(result.getList(), row -> row.getIntValue("id")));
        assertEquals("select id from biz_order where id <= ? and id in (?, ?, ?) order by id", executedSql.get(0));
        // 集合（如前端多选传数组）同样展开
        result = dataSetService.getDataSetDataPage("q3", ctx("max", "12", "ids", Arrays.asList(2, "6")));
        assertEquals(Arrays.asList(2, 6), CollectionUtils.convertList(result.getList(), row -> row.getIntValue("id")));
    }

    @Test
    public void testGetData_missingParamFollowsSource_null() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 q4
        createDataSet(sqlReq("q4", "select * from biz_order where id = ${id} or name = '${id}'"));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q4", null);
        // 断言：同源结果不变，缺失的参数引号外为 NULL 关键字，引号里绑定文本 null
        assertEquals(0, result.getList().size());
        assertEquals("select * from biz_order where id = NULL or name = ?", executedSql.get(0));
        assertEquals(Collections.singletonList(Collections.singletonList("null")), executedArgs);
    }

    @Test
    public void testGetData_dynamicTableAndColumn_onlyBoundValues() {
        // mock 方法：数据源查询返回空结果
        prepareSqlSource(new ArrayList<>());
        // mock 数据：创建数据集 q5
        createDataSet(sqlReq("q5", "select id from ${tbl} order by ${col} desc limit 1"));

        // 调用
        dataSetService.getDataSetDataPage("q5", ctx("tbl", "biz_order where 1=1", "col", "id"));
        // 断言：与源的差异，访问者传来的参数值不能决定表名、列名，只是绑定值（数据库报语法错误）
        assertEquals("select id from ? order by ? desc limit 1", executedSql.get(0));
        assertEquals(Arrays.asList("biz_order where 1=1", "id"), executedArgs.get(0));
    }

    @Test
    public void testGetData_scriptFragment_likeAjDoc() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：同原版文档「不传参则查询全部」：校验脚本按参数返回 where 条件或空串；另一个参数用脚本限定排序列。
        // 两个参数的类型都声明为 sql
        AjDataSetSaveReqVO reqVO = sqlReq("q13", "select id from biz_order ${cond} order by ${col} desc");
        reqVO.setParams(params(param("cond", "", RULE).setType("sql"), param("col", "id", RULE_2).setType("SQL")));
        createDataSet(reqVO);
        // mock 方法：有值时返回带参数的条件片段，没有值时返回空串；排序列只允许 id
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("B"))).thenReturn("where status = '${cond}'");
        when(scriptExecutor.validateParam(eq(RULE), sampleItem(""))).thenReturn("");
        when(scriptExecutor.validateParam(eq(RULE_2), any())).thenReturn("id");

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q13", ctx("cond", "B", "col", "name"));
        // 断言：片段是脚本给出的语句结构，片段里的参数取访问者的原始值绑定
        assertEquals(4, result.getList().size());
        assertEquals(12, result.getList().get(0).getIntValue("id"));
        assertEquals("select id from biz_order where status = ? order by id desc", executedSql.get(0));
        assertEquals(Collections.singletonList("B"), executedArgs.get(0));
        assertEquals(12, dataSetService.getDataSetDataPage("q13", ctx("col", "x")).getList().size());
        assertEquals("select id from biz_order  order by id desc", executedSql.get(1));
    }

    @Test
    public void testGetData_scriptValueWithoutSqlType_bound() {
        // mock 方法：数据源查询返回空结果
        prepareSqlSource(new ArrayList<>());
        // mock 数据：同样的写法，参数类型没有声明为 sql
        AjDataSetSaveReqVO reqVO = sqlReq("q15", "select id from biz_order ${cond}");
        reqVO.setParams(params(param("cond", "", RULE)));
        createDataSet(reqVO);
        // mock 方法：校验脚本原样返回访问者传来的值（常见的「校验后返回」写法）
        when(scriptExecutor.validateParam(eq(RULE), any())).thenAnswer(invocation ->
                ((AjScriptExecutor.VerificationParam) invocation.getArgument(1)).getSampleItem());

        // 调用
        dataSetService.getDataSetDataPage("q15", ctx("cond", "where 1=1 or 1=1"));
        // 断言：脚本返回值只是绑定值，不会成为语句结构
        assertEquals("select id from biz_order ?", executedSql.get(0));
        assertEquals(Collections.singletonList("where 1=1 or 1=1"), executedArgs.get(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"delete from biz_order", "select * from biz_order; drop table biz_order",
            "select * from biz_order for update", "select * from"})
    public void testGetData_sqlNotValidated_passedToDataSourceLikeAj(String sql) {
        // 同源：不校验语句类型、条数，原样交给数据源执行（能否写入取决于数据源账号的权限、sql.read-only 配置）
        // mock 数据：以参数 sql 为查询语句创建数据集 q6
        createDataSet(sqlReq("q6", sql));
        // mock 方法：数据源查询返回空结果
        prepareSqlSource(new ArrayList<>());

        // 调用
        boolean result = dataSetService.getDataSetDataPage("q6", null).getList().isEmpty();
        // 断言：SQL 原样交给数据源执行
        assertTrue(result);
        assertEquals(Collections.singletonList(sql), executedSql);
    }

    @Test
    public void testGetData_placeholderTemplate_boundWithoutValidation() {
        // mock 数据：创建数据集 q7
        createDataSet(sqlReq("q7", "select ${fn}(1)"));
        // mock 方法：数据源查询返回空结果
        prepareSqlSource(new ArrayList<>());

        // 调用
        dataSetService.getDataSetDataPage("q7", ctx("fn", "sleep"));
        // 断言：函数名的位置也只是绑定值，交给数据源判断
        assertEquals(Collections.singletonList("select ?(1)"), executedSql);
        assertEquals(Collections.singletonList(Collections.singletonList("sleep")), executedArgs);
    }

    @Test
    public void testGetData_genericJdbcType_executedWithoutDialectCheck() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 方法：数据源类型改成通用 jdbc
        useSource("jdbc", "jdbc:h2:mem:x");
        // mock 数据：创建数据集 q8
        createDataSet(sqlReq("q8", "select 1"));

        // 调用：通用 JDBC 类型不检查方言，SQL 原样执行
        int size = dataSetService.getDataSetDataPage("q8", null).getList().size();
        // 断言
        assertEquals(1, size);
        assertEquals(Collections.singletonList("select 1"), executedSql);
    }

    @Test
    public void testGetData_placeholderSemantics() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 q12
        createDataSet(sqlReq("q12", "select * from biz_order where id = ${id} or name = '${name}'"));

        // 调用：与源的差异，参数值里的 ${} 不再解析，只是普通文本
        int size = dataSetService.getDataSetDataPage("q12", ctx("id", "3", "name", "${other}", "other", "n5")).getList().size();
        int size2 = dataSetService.getDataSetDataPage("q12", ctx("id", null, "name", "${x")).getList().size();
        // 断言
        assertEquals(1, size);
        assertEquals(Arrays.asList(3L, "${other}"), executedArgs.get(0));
        assertEquals(0, size2);

        // 调用，并断言异常：SQL 里的占位符没有闭合时参数替换不完整
        createDataSet(sqlReq("q14", "select * from biz_order where id = ${id"));
        assertServiceException(() -> dataSetService.getDataSetDataPage("q14", ctx("id", "1")), AJ_DATA_SET_PARAM_INCOMPLETE);
        // 断言
        assertEquals(2, executedSql.size());
    }

    @Test
    public void testGetData_notExistsAndBlankCode() {
        // 调用，并断言异常：编码不存在抛异常，空白、空编码返回空结果
        assertServiceException(() -> dataSetService.getDataSetDataPage("none", null), AJ_DATA_SET_NOT_EXISTS);
        // 断言
        PageResult<JSONObject> empty = dataSetService.getDataSetDataPage("  ", null);
        assertEquals(0, empty.getTotal());
        assertTrue(empty.getList().isEmpty());
        assertTrue(dataSetService.getDataSetDataPage(null, null).getList().isEmpty());
    }

    @Test
    public void testGetData_disabledDataSetAndDataSource_stillReturnData() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 源 getData 用 selectOne 按编码取，不检查 enable_flag / status：禁用的数据集、关闭的数据源仍可取数
        // mock 数据：创建关闭状态的数据集 q9，并把数据源也置为关闭
        AjDataSetSaveReqVO reqVO = sqlReq("q9", "select id from biz_order where id = 1");
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        createDataSet(reqVO);
        source.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言：数据集确为关闭状态，取数仍返回数据
        assertEquals(CommonStatusEnum.DISABLE.getStatus(),
                dataSetMapper.selectByCode("q9").getStatus());
        assertEquals(1, dataSetService.getDataSetDataPage("q9", null).getList().size());
    }

    @Test
    public void testGetData_dataSourceMissing() {
        // mock 数据：创建数据集 q10
        createDataSet(sqlReq("q10", "select 1"));
        // mock 方法
        // 数据集创建之后，引用的数据源被删除
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenThrow(
                ServiceExceptionUtil.exception(AJ_DATA_SOURCE_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> dataSetService.getDataSetDataPage("q10", null), AJ_DATA_SOURCE_NOT_EXISTS);
    }

    @Test
    public void testGetData_doesNotMutateCallerContext() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建带参数校验规则的数据集 q11
        AjDataSetSaveReqVO reqVO = sqlReq("q11", "select * from biz_order where id = ${id}");
        reqVO.setParams(params(param("id", "1", RULE)));
        createDataSet(reqVO);
        // mock 方法：参数校验脚本把 3 转成 4
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("3"))).thenReturn("4");
        // 准备参数：调用方的上下文
        Map<String, Object> context = ctx("id", "3");

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q11", context);
        // 断言：取数用了 JS 返回的替换值，调用方的上下文没被修改
        assertEquals(4, result.getList().get(0).getIntValue("id")); // 用了 JS 返回的替换值
        assertEquals("3", context.get("id"));
    }

    @Test
    public void testGetData_mysqlPaging_countAndLimit() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 p1
        createDataSet(sqlReq("p1", "select id from biz_order order by id"));

        // 调用：第 2 页、每页 5 条（pageNo、pageSize 可以是数字或字符串）
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("p1", ctx("pageNo", 2, "pageSize", "5"));
        // 断言：总数、当页数据，以及先 count 再 limit 的两条 SQL
        assertEquals(12, result.getTotal());
        assertEquals(5, result.getList().size());
        assertEquals(6, result.getList().get(0).getIntValue("id"));
        assertEquals(10, result.getList().get(4).getIntValue("id"));
        assertEquals(2, executedSql.size());
        assertTrue(executedSql.get(0).startsWith("select count(1) as count from ("), executedSql.get(0));
        assertTrue(executedSql.get(0).endsWith(") as gaeaExecute"), executedSql.get(0));
        assertTrue(executedSql.get(1).endsWith("limit 5,5"), executedSql.get(1));
    }

    @Test
    public void testGetData_mysqlPaging_lastPage() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 p2
        createDataSet(sqlReq("p2", "select id from biz_order order by id"));

        // 调用：第 3 页、每页 5 条
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("p2", ctx("pageNo", "3", "pageSize", 5));
        // 断言：总数 12，最后一页只有 2 条
        assertEquals(12, result.getTotal());
        assertEquals(2, result.getList().size());
        assertTrue(executedSql.get(1).endsWith("limit 10,5"), executedSql.get(1));
    }

    @Test
    public void testGetData_noPagingWhenOnlyOneKey() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 p3
        createDataSet(sqlReq("p3", "select id from biz_order order by id"));

        // 调用：pageNo、pageSize 缺一个（或 pageSize 不是数字）时不分页，返回全部 12 行
        int size = dataSetService.getDataSetDataPage("p3", ctx("pageNo", 1)).getList().size();
        int size2 = dataSetService.getDataSetDataPage("p3", ctx("pageSize", 5)).getList().size();
        int size3 = dataSetService.getDataSetDataPage("p3", ctx("pageSize", "abc")).getList().size();
        // 只认 pageNo：旧的 pageNumber 不是分页参数
        int size4 = dataSetService.getDataSetDataPage("p3", ctx("pageNumber", 2, "pageSize", 5)).getList().size();
        // 断言
        assertEquals(12, size);
        assertEquals(12, size2);
        assertEquals(12, size3);
        assertEquals(12, size4);
        // 断言：共执行 4 次查询，SQL 都没有分页包装
        assertEquals(4, executedSql.size());
        assertTrue(executedSql.stream().noneMatch(sql -> sql.contains("gaeaExecute") || sql.contains("limit")));
        assertEquals(0, dataSetService.getDataSetDataPage("p3", null).getTotal());
    }

    @Test
    public void testGetData_pagingParamsMustBePositiveIntegers() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 p4
        createDataSet(sqlReq("p4", "select id from biz_order order by id"));
        // 准备参数：sql.max-rows 设为 100
        properties.getSql().setMaxRows(100);

        // 调用，并断言异常：各种非法的 pageNo、pageSize 都报分页参数不合法
        for (Object[] bad : new Object[][]{{0, 5}, {-1, 5}, {1, 0}, {1, -5}, {"abc", 5}, {1, "x"}, {"1.5", 5}, {1, 2.5},
                {"", 5}, {1, 101}, {1, "1000000"}, {null, 5}, {"99999999999", 5}, {" ", " "}, {"1e2", 5}}) {
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("p4", ctx("pageNo", bad[0], "pageSize", bad[1])), AJ_DATA_SET_PAGE_INVALID);
        }
        // 断言：没有执行任何查询
        assertTrue(executedSql.isEmpty(), "参数不合法时不能执行任何查询：" + executedSql);

        // 调用
        // pageSize 恰好等于 max-rows：允许；整数值的 Double、带空格的数字也认
        Long total = dataSetService.getDataSetDataPage("p4", ctx("pageNo", 1, "pageSize", 100)).getTotal();
        int size = dataSetService.getDataSetDataPage("p4", ctx("pageNo", " 1 ", "pageSize", 5.0)).getList().size();
        // 断言
        assertEquals(12, total);
        assertEquals(5, size);

        // 准备参数
        // 默认不限制 max-rows（同源）：pageSize 不设上限
        properties.getSql().setMaxRows(0);

        // 调用
        int size2 = dataSetService.getDataSetDataPage("p4", ctx("pageNo", 1, "pageSize", 1000000)).getList().size();
        // 断言
        assertEquals(12, size2);
    }

    @Test
    public void testGetData_pagingNotSupportedForOtherRelationalTypes() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 p5
        createDataSet(sqlReq("p5", "select id from biz_order order by id"));
        // 准备参数：MySQL、PostgreSQL、Oracle、SAP HANA、SQL Server、人大金仓、openGauss、达梦之外的关系型数据源（其余分页见本类的 ProTest）
        String[] types = {"kudu_impala", "jdbc", "tdengine"};

        // 调用，并断言异常：带分页参数抛错，且不执行任何查询
        for (String type : types) {
            useSource(type, "jdbc:" + type + "://h/db");
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("p5", ctx("pageNo", 1, "pageSize", 5)), AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        }
        verify(jdbcManager, never()).query(any(), any(), any(BoundSql.class), any());

        // 调用：不带分页参数时正常；SQL Server、人大金仓、openGauss、达梦支持分页，不分页时同样按原 SQL 取数
        for (String type : ArrayUtil.append(types, "mssqlserver", "Kingbase", "openGauss", "dameng")) {
            useSource(type, "jdbc:" + type + "://h/db");
            List<JSONObject> list = dataSetService.getDataSetDataPage("p5", null).getList();
            // 断言
            assertEquals(12, list.size(), type);
        }
    }

    @Test
    public void testGetData_pagingSqlWithTrailingLineComment() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建 SQL 以行注释结尾的数据集 p6
        // 末尾的行注释不能吞掉后面的 limit 与右括号
        createDataSet(sqlReq("p6", "select id from biz_order order by id -- 末尾注释"));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("p6", ctx("pageNo", 1, "pageSize", 3));
        // 断言：总数和当页行数正确
        assertEquals(12, result.getTotal());
        assertEquals(3, result.getList().size());
    }

    // 分页且要求真实总数：getDataSetDataPageWithTotal（上游跟进 UP-F23）

    @Test
    public void testGetDataPageWithTotal_pagesMatchFullData() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建按 status 动态过滤的数据集 pt1
        AjDataSetSaveReqVO reqVO = sqlReq("pt1", "select id, status from biz_order where status = '${status}' order by id");
        reqVO.setParams(params(param("status", "A", null)));
        createDataSet(reqVO);
        // 准备参数：不分页取到的全部行
        List<Integer> fullIds = CollectionUtils.convertList(dataSetService.getDataSetDataPage("pt1", ctx("status", "A")).getList(),
                row -> row.getIntValue("id"));
        assertEquals(8, fullIds.size());

        // 调用：每页 3 条，逐页取到第 3 页
        List<Integer> pagedIds = new ArrayList<>();
        for (int pageNo = 1; pageNo <= 3; pageNo++) {
            PageResult<JSONObject> page = dataSetService.getDataSetDataPageWithTotal("pt1",
                    ctx("status", "A", "pageNo", pageNo, "pageSize", 3));
            // 断言：每页的总数都等于不分页的行数，当页 3、3、2 条
            assertEquals(fullIds.size(), page.getTotal());
            assertEquals(pageNo < 3 ? 3 : 2, page.getList().size());
            pagedIds.addAll(CollectionUtils.convertList(page.getList(), row -> row.getIntValue("id")));
        }
        // 断言：逐页拼起来与不分页的行完全一致（同顺序、不重复、不遗漏）
        assertEquals(fullIds, pagedIds);
        // 断言：数据库分页，先 count 再 limit
        assertTrue(executedSql.get(executedSql.size() - 2).startsWith("select count(1) as count from ("));
        assertTrue(executedSql.get(executedSql.size() - 1).endsWith("limit 6,3"), executedSql.get(executedSql.size() - 1));

        // 调用
        PageResult<JSONObject> beyond = dataSetService.getDataSetDataPageWithTotal("pt1", ctx("status", "A", "pageNo", 4, "pageSize", 3));
        // 断言：页码超出时空页，总数不变
        assertEquals(8, beyond.getTotal());
        assertTrue(beyond.getList().isEmpty());

        // 调用：动态过滤换条件，总数随条件变化；没有匹配时空页、总数 0
        PageResult<JSONObject> statusB = dataSetService.getDataSetDataPageWithTotal("pt1", ctx("status", "B", "pageNo", 1, "pageSize", 3));
        PageResult<JSONObject> none = dataSetService.getDataSetDataPageWithTotal("pt1", ctx("status", "C", "pageNo", 1, "pageSize", 3));
        // 断言
        assertEquals(4, statusB.getTotal());
        assertEquals(0, none.getTotal());
        assertTrue(none.getList().isEmpty());

        // 调用：数据集编码为空时返回空数据
        Long total = dataSetService.getDataSetDataPageWithTotal(" ", ctx("pageNo", 1, "pageSize", 3)).getTotal();
        // 断言
        assertEquals(0, total);
    }

    @Test
    public void testGetDataPageWithTotal_pageParamsRequired() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 pt2
        createDataSet(sqlReq("pt2", "select id from biz_order order by id"));
        // 准备参数：sql.max-rows 设为 5
        properties.getSql().setMaxRows(5);

        // 调用，并断言异常：缺 pageNo、pageSize（或只带一个）时报分页参数不合法，不按全部数据返回
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt2", null), AJ_DATA_SET_PAGE_INVALID);
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt2", ctx("pageNo", 1)), AJ_DATA_SET_PAGE_INVALID);
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt2", ctx("pageSize", 3)), AJ_DATA_SET_PAGE_INVALID);
        // 取值规则同普通分页：非正整数、超过 max-rows
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt2", ctx("pageNo", 0, "pageSize", 3)), AJ_DATA_SET_PAGE_INVALID);
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt2", ctx("pageNo", 1, "pageSize", 6)), AJ_DATA_SET_PAGE_INVALID);
        // 断言：没有执行任何查询
        assertTrue(executedSql.isEmpty(), "参数不合法时不能执行任何查询：" + executedSql);

        // 调用：pageSize 恰好等于 max-rows 时允许
        Long total = dataSetService.getDataSetDataPageWithTotal("pt2", ctx("pageNo", "1", "pageSize", "5")).getTotal();
        // 断言
        assertEquals(12, total);
    }

    @Test
    public void testGetDataPageWithTotal_pageParamsRemovedByBeforeTransform() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建带前置处理的数据集 pt3，前置处理去掉了分页参数
        AjDataSetSaveReqVO reqVO = sqlReq("pt3", "select id from biz_order order by id");
        reqVO.setTransforms(transforms(transform("js", "function dataTransform(p){return {};}")
                .setStage("before")));
        createDataSet(reqVO);
        when(scriptExecutor.transformParams(eq(false), anyString(), any())).thenReturn(new HashMap<>());

        // 调用，并断言异常：前置处理之后没有分页参数，不按全部数据返回
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt3", ctx("pageNo", 1, "pageSize", 3)),
                AJ_DATA_SET_PAGE_INVALID);
        // 断言
        assertTrue(executedSql.isEmpty(), executedSql.toString());
    }

    @Test
    public void testGetDataPageWithTotal_httpAndElasticsearchSqlNotSupported() {
        // mock 数据：HTTP 数据源、Elasticsearch SQL 数据源上的数据集，以及 HTTP 数据集
        useHttpSource("http", JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/x\",\"method\":\"GET\",\"header\":\"\",\"body\":\"\"}"));
        createDataSet(sqlReq("pt4", "{\"query\":\"select 1\"}"));
        createDataSet(httpReq("pt5", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\"}"));

        // 调用，并断言异常：都报不支持分页，不对上游发请求
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt4", ctx("pageNo", 1, "pageSize", 5)),
                AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        // 断言
        useHttpSource("elasticsearch_sql", JSON.parseObject("{\"apiUrl\":\"http://es.example.com:9200/_sql\",\"method\":\"POST\","
                + "\"header\":\"\",\"body\":\"\"}"));
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt4", ctx("pageNo", 1, "pageSize", 5)),
                AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPageWithTotal("pt5", ctx("pageNo", 1, "pageSize", 5)),
                AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        verify(httpExecutor, never()).execute(anyString(), anyString(), any(), any());
        verify(httpExecutor, never()).execute(anyString(), anyString(), any(), any(), any());
    }

    @Test
    public void testGetDataPageWithTotal_executorPageNotTruncatedAgain() {
        // mock 数据：MongoDB 数据源，执行器已按分页返回当页 2 行、总数 25
        AjDataSourceDO mongo = new AjDataSourceDO().setCode("ds2").setName("文档库").setType("mongodb")
                .setConfig("{\"connectUrl\":\"mongodb://h:27017\",\"database\":\"report\",\"username\":\"\",\"password\":\"\"}");
        mongo.setId(2L);
        when(dataSourceService.getRequiredDataSourceByCode("ds2")).thenReturn(mongo);
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            JSONObject row = new JSONObject();
            row.put("name", "n" + i);
            rows.add(row);
        }
        when(mongoExecutor.query(any(AjMongoConnectionConfig.class), anyString(), any(), any()))
                .thenReturn(new PageResult<>(rows, 25L));
        AjDataSetSaveReqVO reqVO = sqlReq("pt6", "{\"collection\":\"orders\"}");
        reqVO.setSourceCode("ds2");
        createDataSet(reqVO);

        // 调用：第 13 页、每页 2 条
        PageResult<JSONObject> result = dataSetService.getDataSetDataPageWithTotal("pt6", ctx("pageNo", 13, "pageSize", 2));
        // 断言：执行器收到解析后的分页参数；当页行、总数原样返回，不再按页码截取
        ArgumentCaptor<PageParam> page = ArgumentCaptor.forClass(PageParam.class);
        verify(mongoExecutor).query(any(AjMongoConnectionConfig.class), anyString(), any(), page.capture());
        assertEquals(13, page.getValue().getPageNo());
        assertEquals(2, page.getValue().getPageSize());
        assertEquals(25L, result.getTotal());
        assertEquals(2, result.getList().size());
        assertEquals("n0", result.getList().get(0).getString("name"));
    }

    @Test
    public void testGetData_paramVerification() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 v1，status 参数带校验规则，other 参数不带
        AjDataSetSaveReqVO reqVO = sqlReq("v1", "select * from biz_order where status = '${status}'");
        reqVO.setParams(params(param("status", "A", RULE), param("other", "x", null)));
        createDataSet(reqVO);

        // mock 方法：校验通过
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("A"))).thenReturn(true);

        // 调用：校验脚本返回不同值的处理
        List<JSONObject> passed = dataSetService.getDataSetDataPage("v1", ctx("status", "A")).getList();
        // 断言：通过；只有校验规则非空的参数才会调用脚本
        assertEquals(8, passed.size());
        verify(scriptExecutor, times(1)).validateParam(anyString(), any());

        // mock 方法：校验不通过
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("B"))).thenReturn(false);

        // 调用，并断言异常
        assertServiceException(() -> dataSetService.getDataSetDataPage("v1", ctx("status", "B")), AJ_DATA_SET_PARAM_VERIFY_FAILED);

        // mock 方法：返回字符串
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("x"))).thenReturn("B");

        // 调用
        List<JSONObject> replaced = dataSetService.getDataSetDataPage("v1", ctx("status", "x")).getList();
        // 断言：替换参数值（引号里的参数绑定替换值）
        assertEquals(4, replaced.size());
        assertEquals(Collections.singletonList("B"), executedArgs.get(executedArgs.size() - 1));

        // mock 方法：返回 null
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("n"))).thenReturn(null);

        // 调用，并断言异常：按不通过处理
        assertServiceException(() -> dataSetService.getDataSetDataPage("v1", ctx("status", "n")), AJ_DATA_SET_PARAM_VERIFY_FAILED);

        // mock 方法：未提供的参数，校验通过
        when(scriptExecutor.validateParam(eq(RULE), sampleItem(""))).thenReturn(true);

        // 调用
        List<JSONObject> missing = dataSetService.getDataSetDataPage("v1", ctx()).getList();
        // 断言：校验收到空串；参数替换为 'null'，查不到数据
        assertEquals(0, missing.size());
        verify(scriptExecutor).validateParam(eq(RULE), sampleItem(""));
    }

    @Test
    public void testGetData_nullContext_replacedValueKept() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 调用方没传参数（Excel 等传 null）：按空参数处理，JS 校验返回的替换值仍用于参数替换
        // mock 数据：创建数据集 v3
        AjDataSetSaveReqVO reqVO = sqlReq("v3", "select * from biz_order where status = '${status}'");
        reqVO.setParams(params(param("status", "A", RULE)));
        createDataSet(reqVO);
        // mock 方法：校验脚本对空串返回 B
        when(scriptExecutor.validateParam(eq(RULE), sampleItem(""))).thenReturn("B");

        // 调用
        List<JSONObject> list = dataSetService.getDataSetDataPage("v3", null).getList();
        // 断言
        assertEquals(4, list.size());
        assertEquals("select * from biz_order where status = ?", executedSql.get(0));
        assertEquals(Collections.singletonList("B"), executedArgs.get(0));
        verify(scriptExecutor).validateParam(eq(RULE), sampleItem(""));
    }

    @Test
    public void testGetData_replacedValueInQuotesBound() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建数据集 v2
        AjDataSetSaveReqVO reqVO = sqlReq("v2", "select * from biz_order where status = '${status}'");
        reqVO.setParams(params(param("status", "A", RULE)));
        createDataSet(reqVO);
        // mock 方法：校验脚本返回带引号的字符串
        when(scriptExecutor.validateParam(eq(RULE), any())).thenReturn("A' or '1'='1");

        // 调用：引号里的参数即使来自脚本，也只是绑定值
        int size = dataSetService.getDataSetDataPage("v2", ctx("status", "A")).getList().size();
        // 断言
        assertEquals(0, size);
        assertEquals("select * from biz_order where status = ?", executedSql.get(0));
        assertEquals(Collections.singletonList("A' or '1'='1"), executedArgs.get(0));
    }

    @Test
    public void testTransform_dict() {
        // mock 数据：创建带 dict 转换的数据集 t1
        AjDataSetSaveReqVO reqVO = sqlReq("t1", "select 1");
        reqVO.setTransforms(transforms(
                transform("dict", "{\"status\":{\"A\":\"正常\",\"B\":\"\"},\"code\":{\"1\":\"一\",\"2\":\"二\"},\"gone\":{\"x\":\"y\"}}")));
        createDataSet(reqVO);
        // mock 方法：数据源返回三行，覆盖命中、显示值空白、未命中、null 值
        JSONObject row1 = JSON.parseObject("{\"status\":\"A\",\"code\":1,\"name\":\"n\"}");
        JSONObject row2 = JSON.parseObject("{\"status\":\"B\",\"code\":3,\"name\":\"m\"}");
        JSONObject row3 = new JSONObject();
        row3.put("status", null);
        row3.put("code", 2);
        prepareSqlSource(new ArrayList<>(Arrays.asList(row1, row2, row3)));

        // 调用
        List<JSONObject> data = dataSetService.getDataSetDataPage("t1", null).getList();
        // 断言：dict 转换逐字段的结果
        assertEquals("正常", data.get(0).getString("status")); // 命中
        assertEquals("一", data.get(0).getString("code")); // 数字值按 toString 匹配键
        assertEquals("n", data.get(0).getString("name")); // 未配置字段不变
        assertEquals("B", data.get(1).getString("status")); // 显示值空白：保持原值
        assertEquals(3, data.get(1).getIntValue("code")); // 未命中：保持原值
        assertNull(data.get(2).get("status")); // null 值：保持
        assertEquals("二", data.get(2).getString("code"));
        assertFalse(data.get(0).containsKey("gone"));
    }

    @Test
    public void testTransform_dictMappingResolvedLazilyLikeAj() {
        // 同源 getJSONObject：映射是对象的 JSON 文本也可用；数据里没有的字段，映射格式不对也不报错
        JSONObject row = JSON.parseObject("{\"s\":\"A\"}");
        List<JSONObject> data = AjDataSetServiceImpl.transformDict(
                "{\"s\":\"{\\\"A\\\":\\\"正常\\\"}\",\"gone\":\"x\"}", new ArrayList<>(Collections.singletonList(row)));
        assertEquals("正常", data.get(0).getString("s"));
        // 同迁移前 fastjson 1.x API：整体、映射的 JSON 文本都可以是键不带引号、单引号的宽松写法
        row = JSON.parseObject("{\"s\":\"active\",\"t\":\"on\"}");
        data = AjDataSetServiceImpl.transformDict("{s:\"{active:'启用'}\",t:{on:'开'}}",
                new ArrayList<>(Collections.singletonList(row)));
        assertEquals("启用", data.get(0).getString("s"));
        assertEquals("开", data.get(0).getString("t"));
        // 同 fastjson 1.x API 的 getJSONObject：映射是空串、不分大小写的 "null" 文本时视为没有映射，值不变
        row = JSON.parseObject("{\"s\":\"A\",\"t\":\"B\",\"u\":\"C\",\"v\":\"D\"}");
        data = AjDataSetServiceImpl.transformDict("{\"s\":\"NULL\",\"t\":\"null\",\"u\":\"Null\",\"v\":\"\"}",
                new ArrayList<>(Collections.singletonList(row)));
        assertEquals("{\"s\":\"A\",\"t\":\"B\",\"u\":\"C\",\"v\":\"D\"}", JSON.toJSONString(data.get(0)));

        // 调用，并断言异常：数据里出现的字段，映射不是对象，执行时报配置错误
        assertServiceExceptionCode(() -> AjDataSetServiceImpl.transformDict("{\"s\":\"x\"}",
                new ArrayList<>(Collections.singletonList(JSON.parseObject("{\"s\":\"A\"}")))), AJ_DATA_SET_DICT_INVALID);
        assertServiceExceptionCode(() -> AjDataSetServiceImpl.transformDict("{\"s\":\"{active:\"}",
                new ArrayList<>(Collections.singletonList(JSON.parseObject("{\"s\":\"A\"}")))), AJ_DATA_SET_DICT_INVALID);
        // 整体不是 JSON 对象：即使没有数据也报错
        assertServiceExceptionCode(() -> AjDataSetServiceImpl.transformDict("not json", new ArrayList<>()), AJ_DATA_SET_DICT_INVALID);
    }

    @Test
    public void testTransform_dictBlankScriptKeepsData() {
        // 准备参数：一行数据
        JSONObject row = JSON.parseObject("{\"a\":1}");

        // 调用
        JSONObject result = AjDataSetServiceImpl.transformDict("  ", new ArrayList<>(Arrays.asList(row))).get(0);
        // 断言：空白或 null 的字典配置原样返回数据
        assertSame(row, result);
        assertSame(row, AjDataSetServiceImpl.transformDict(null, new ArrayList<>(Arrays.asList(row))).get(0));
    }

    @Test
    public void testTransform_dictSkipsNullRowsAndNullData() {
        // JS、Groovy 转换可能返回含 null 的行：跳过，不空指针
        // 准备参数：一个 null 行和一个正常行
        JSONObject row = JSON.parseObject("{\"s\":\"A\"}");

        // 调用
        List<JSONObject> data = AjDataSetServiceImpl.transformDict("{\"s\":{\"A\":\"正常\"}}",
                new ArrayList<>(Arrays.asList(null, row)));
        // 断言：null 行保留、其余行正常转换，数据为 null 时返回 null
        assertNull(data.get(0));
        assertEquals("正常", data.get(1).getString("s"));
        assertNull(AjDataSetServiceImpl.transformDict("{\"s\":{}}", null));
    }

    @Test
    public void testTransform_chainInOrder_jsDictGroovy() {
        // mock 数据：创建 js → dict → groovy 三步转换的数据集 t2
        AjDataSetSaveReqVO reqVO = sqlReq("t2", "select 1");
        reqVO.setTransforms(transforms(transform("js", "JS1"), transform("dict", "{\"v\":{\"js\":\"字典\"}}"),
                transform("javaBean", "GROOVY1")));
        createDataSet(reqVO);
        // mock 方法：数据源返回一行；两个脚本转换的 Mock 校验各自拿到的输入
        JSONObject original = JSON.parseObject("{\"v\":\"orig\"}");
        prepareSqlSource(new ArrayList<>(Arrays.asList(original)));
        when(scriptExecutor.transformJs(eq("JS1"), any())).thenAnswer(invocation -> {
            List<JSONObject> data = invocation.getArgument(1);
            assertEquals("orig", data.get(0).getString("v")); // 第一个转换拿到的是原始数据
            return new ArrayList<>(Arrays.asList(JSON.parseObject("{\"v\":\"js\"}")));
        });
        when(scriptExecutor.transformGroovy(eq("GROOVY1"), any())).thenAnswer(invocation -> {
            List<JSONObject> data = invocation.getArgument(1);
            assertEquals("字典", data.get(0).getString("v")); // 经过了前面 js、dict 两步
            JSONObject row = JSON.parseObject("{\"v\":\"字典\",\"g\":true}");
            return new ArrayList<>(Arrays.asList(row));
        });

        // 调用
        List<JSONObject> data = dataSetService.getDataSetDataPage("t2", null).getList();
        // 断言：最终结果来自 groovy，且 js 先于 groovy 执行
        assertEquals(1, data.size());
        assertTrue(data.get(0).getBooleanValue("g"));
        InOrderCheck.verifyOrder(scriptExecutor);
    }

    /**
     * 校验 js 先于 groovy 调用
     */
    private static final class InOrderCheck {

        static void verifyOrder(AjScriptExecutor executor) {
            org.mockito.InOrder inOrder = inOrder(executor);
            inOrder.verify(executor).transformJs(eq("JS1"), any());
            inOrder.verify(executor).transformGroovy(eq("GROOVY1"), any());
        }

    }

    @Test
    public void testTransform_blankScriptsSkipped() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：创建 js、javaBean 转换脚本都为空的数据集 t3
        AjDataSetSaveReqVO reqVO = sqlReq("t3", "select id from biz_order where id = 1");
        reqVO.setTransforms(transforms(transform("js", ""), transform("javaBean", null)));
        createDataSet(reqVO);

        // 调用：空脚本的转换被跳过，没有调用脚本执行器
        int size = dataSetService.getDataSetDataPage("t3", null).getList().size();
        // 断言
        assertEquals(1, size);
        verifyNoInteractions(scriptExecutor);
    }

    private static String httpConfig(String url, String method, String header, String body) {
        JSONObject config = new JSONObject();
        config.put("apiUrl", url);
        config.put("method", method);
        config.put("header", header);
        config.put("body", body);
        return config.toJSONString();
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet() {
        // mock 数据：创建 HTTP 数据集 h1，URL、请求头、请求体里带占位符
        createDataSet(httpReq("h1", httpConfig("http://api.example.com/data?id=${id}", "POST",
                "{\"X-Token\":\"${token}\",\"Accept\":\"application/json\"}", "{\"q\":\"${q}\"}")));
        // mock 方法：HTTP 执行器返回两行
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[{\"a\":1},{\"a\":2}]"));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("h1", ctx("id", "7", "token", "t-1", "q", "hello"));
        // 断言：返回两行，请求的 URL、请求头、请求体都已替换参数
        assertEquals(2, result.getList().size());
        assertEquals(2, result.getList().get(1).getIntValue("a"));
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/data?id=7"), eq("POST"), headers.capture(), eq("{\"q\":\"hello\"}"));
        assertEquals("t-1", headers.getValue().get("X-Token"));
        assertEquals("application/json", headers.getValue().get("Accept"));
        // HTTP 数据集不需要数据源：不查已保存的数据源，按数据集的请求信息交给 HTTP 执行器（不校验字典）
        verify(dataSourceService, never()).getRequiredDataSourceByCode(any());
        verify(dataSourceService, never()).query(any(AjDataSourceDO.class), any());
        verify(dataSourceService).query(eq(AjDataSourceTypeEnum.HTTP), any(JSONObject.class), any(AjDataSourceQuery.class));
        verify(jdbcManager, never()).query(any(), any(), any(BoundSql.class), any());
    }

    @Test
    public void testGetData_httpDataSet_acceptText_readsBodyAsText() {
        // mock 数据：请求头 accept（小写）为 text/html 的 HTTP 数据集，接口按 text/html 返回 JSON 文本
        createDataSet(httpReq("ht", httpConfig("http://api.example.com/text", "GET", "{\"accept\":\"TEXT/HTML\"}", "")));
        // mock 方法：按 String 接收时返回 JSON 数组文本
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(String.class))).thenReturn(" [{\"a\":1},{\"a\":2}] ");

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("ht", null);
        // 断言：按文本接收，文本按 JSON 解析成两行；不走按 Object 接收的请求
        assertEquals(2, result.getList().size());
        assertEquals(2, result.getList().get(1).getIntValue("a"));
        verify(httpExecutor).execute(eq("http://api.example.com/text"), eq("GET"), any(), eq("{}"), eq(String.class));
        verify(httpExecutor, never()).execute(anyString(), anyString(), any(), any());

        // mock 方法，调用，并断言：不是完整 JSON 的响应体（登录页、截断的对象与数组、多余内容）按解析失败，不成为空行
        for (String body : new String[]{"<html><body>login</body></html>", "{\"a\":1", "[{\"a\":1},{\"a\":2}",
                "[{\"a\":1}]<html>", "abc"}) {
            when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(String.class))).thenReturn(body);
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("ht", null), AJ_DATA_SET_RESULT_PARSE_FAILED);
        }
    }

    @Test
    public void testGetData_httpDataSet_acceptNotText_keepsObjectResponse() {
        // 请求头 Accept 为非 text 类型、*/*、名称里含 text、q=0 的 text：都同源按 Object 接收
        String[] accepts = {"application/json", "*/*", "application/x-text", "text/html;q=0, application/json"};
        for (int i = 0; i < accepts.length; i++) {
            // mock 数据：HTTP 数据集
            String code = "hj" + i;
            createDataSet(httpReq(code, httpConfig("http://api.example.com/json", "GET",
                    "{\"Accept\":\"" + accepts[i] + "\"}", "")));
            // mock 方法：按 Object 接收时返回一个对象
            when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"k\":\"v\"}"));

            // 调用
            PageResult<JSONObject> result = dataSetService.getDataSetDataPage(code, null);
            // 断言：按 Object 接收，不按文本接收
            assertEquals("v", result.getList().get(0).getString("k"), accepts[i]);
        }
        verify(httpExecutor, never()).execute(anyString(), anyString(), any(), any(), eq(String.class));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_emptyBodyDefaultsToBraces() {
        // mock 数据：创建请求头、请求体为空串的 HTTP 数据集 h2
        createDataSet(httpReq("h2", httpConfig("http://api.example.com/x", "GET", "", "")));
        // mock 方法：HTTP 执行器返回一个对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"k\":\"v\"}"));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("h2", null);
        // 断言：对象响应只有一行，请求头为空，请求体默认为 {}
        assertEquals(1, result.getList().size()); // 对象响应：单行
        assertEquals("v", result.getList().get(0).getString("k"));
        verify(httpExecutor).execute(eq("http://api.example.com/x"), eq("GET"), eq(new LinkedHashMap<String, String>()), eq("{}"));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_paramsReplacedAsTextLikeAj() {
        // mock 数据：创建 HTTP 数据集 h3，URL、请求头、请求体里带占位符
        createDataSet(httpReq("h3", httpConfig("http://api.example.com/x?a=${a}", "GET", "{\"X-A\":\"${b}\"}", "${c}")));
        // mock 方法：HTTP 执行器返回空对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        // 调用
        dataSetService.getDataSetDataPage("h3", ctx("a", "1&b=2", "b", "x y", "c", "a\r\nb"));
        // 断言：参数值直接文本替换进 URL、请求头、请求体
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/x?a=1&b=2"), eq("GET"), headers.capture(), eq("a\r\nb"));
        assertEquals("x y", headers.getValue().get("X-A"));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_headerTextReplacedBeforeParse() {
        // mock 数据：创建请求头带占位符的 HTTP 数据集 h4
        createDataSet(httpReq("h4", httpConfig("http://api.example.com/x", "GET", "{\"X-Token\":\"${t}\"}", "")));
        // mock 方法：HTTP 执行器返回空对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        // 调用：同源 analysisHttpConfig，先替换请求头文本再解析 JSON，参数值里的引号会改变 JSON 结构
        dataSetService.getDataSetDataPage("h4", ctx("t", "a\",\"Authorization\":\"Bearer x"));
        // 断言：参数值里的引号改变了请求头的 JSON 结构，多出 Authorization
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(anyString(), anyString(), headers.capture(), any());
        assertEquals(2, headers.getValue().size());
        assertEquals("a", headers.getValue().get("X-Token"));
        assertEquals("Bearer x", headers.getValue().get("Authorization"));

        // 调用，并断言异常：替换后不是合法 JSON
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("h4", ctx("t", "\"")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_headerAndBodyWrittenAsObject() {
        // mock 数据
        // 请求信息里请求头、请求体直接写成 JSON 对象（不是字符串）：取其 JSON 文本，同源 fastjson getString
        createDataSet(httpReq("h4o", "{\"apiUrl\":\"http://api.example.com/x\",\"method\":\"POST\","
                + "\"header\":{\"X-Token\":\"${t}\"},\"body\":{\"q\":\"${t}\"}}"));
        // mock 方法：HTTP 执行器返回空对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        // 调用
        dataSetService.getDataSetDataPage("h4o", ctx("t", "v"));
        // 断言：请求头、请求体的 JSON 文本里参数已替换
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/x"), eq("POST"), headers.capture(), eq("{\"q\":\"v\"}"));
        assertEquals("v", headers.getValue().get("X-Token"));
    }

    @Test
    public void testGetData_httpDataSet_responseParsing() {
        // mock 数据：创建 HTTP 数据集 h5
        createDataSet(httpReq("h5", httpConfig("http://api.example.com/x", "GET", "", "")));

        // 下面逐种响应体验证解析结果，每次重新 mock HTTP 执行器的返回值
        // mock 方法：对象数组；同源 executeHttp：响应体（RestTemplate 按 Object 转换的结果）先转成 JSON 文本，对象一行，对象数组每个元素一行
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("  [ {\"a\":1}, {\"a\":2} ]  "));

        // 调用
        List<JSONObject> array = dataSetService.getDataSetDataPage("h5", null).getList();
        // 断言
        assertEquals(2, array.size());

        // mock 方法：空数组
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[]"));

        // 调用
        List<JSONObject> empty = dataSetService.getDataSetDataPage("h5", null).getList();
        // 断言
        assertTrue(empty.isEmpty());

        for (Object body : new Object[]{null, jsonBody("\"plain text\""), jsonBody("\"{\\\"a\\\":1}\""), jsonBody("123"), jsonBody("true")}) {
            when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(body);
            // 调用：空响应体（null）、JSON 字符串（即使内容像对象）、数字、布尔
            List<JSONObject> data = dataSetService.getDataSetDataPage("h5", null).getList();
            // 断言：返回一个空对象
            assertEquals(1, data.size(), String.valueOf(body));
            assertTrue(data.get(0).isEmpty(), String.valueOf(body));
        }

        // mock 方法：数字
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(
                jsonBody("{\"f\":0.1,\"big\":12345678901234567890.123,\"bi\":123456789012345678901234567890}"));

        // 调用
        JSONObject numbers = dataSetService.getDataSetDataPage("h5", null).getList().get(0);
        // 断言：数字经 Jackson 转换，小数为 Double（同源，超出 double 精度的小数会丢精度），大整数保持精确
        assertEquals(0, new java.math.BigDecimal("0.1").compareTo(numbers.getBigDecimal("f")));
        assertEquals(0, new java.math.BigDecimal("1.2345678901234567E19").compareTo(numbers.getBigDecimal("big")));
        assertEquals(new java.math.BigInteger("123456789012345678901234567890"), numbers.getBigInteger("bi"));

        // mock 方法：数组元素不是对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[1,2]"));

        // 调用，并断言异常：源抛出未处理的异常，这里按解析失败
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("h5", null), AJ_DATA_SET_RESULT_PARSE_FAILED);
    }

    @Test
    public void testGetData_httpDataSet_pagingNotSupported() {
        // mock 数据：创建 HTTP 数据集 h6
        createDataSet(httpReq("h6", httpConfig("http://api.example.com/x", "GET", "", "")));

        // 调用，并断言异常：同源，total 对 HTTP 类型抛错
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("h6", ctx("pageNo", 1, "pageSize", 5)), AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        // 断言：没有发出 HTTP 请求
        verify(httpExecutor, never()).execute(any(), any(), any(), any());
        verify(httpExecutor, never()).execute(any(), any(), any(), any(), any());
    }

    @Test
    public void testGetData_httpDataSet_executorFailurePropagates() {
        // mock 数据：创建 HTTP 数据集 h7
        createDataSet(httpReq("h7", httpConfig("http://api.example.com/down", "GET", "", "")));
        // mock 方法：HTTP 执行器抛出连接失败异常
        ServiceException denied = ServiceExceptionUtil.exception(
                AJ_DATA_SOURCE_CONNECTION_FAILED, "refused");
        when(httpExecutor.execute(eq("http://api.example.com/down"), anyString(), any(), any())).thenThrow(denied);

        // 调用，并断言异常：执行器的异常原样抛出
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("h7", null), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    // HTTP、Elasticsearch SQL 数据源

    private void useHttpSource(String type, JSONObject config) {
        source = new AjDataSourceDO().setCode("ds1").setName("接口").setType(type).setConfig(config.toJSONString());
        source.setId(2L);
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(source);
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpTypeDataSource_queryIsBody() {
        // mock 数据：HTTP 类型数据源 ds1 的配置，以及 SQL 数据集 hs1（query 作为请求体）
        JSONObject config = JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/api/${path}\",\"method\":\"POST\","
                + "\"header\":\"{\\\"Content-Type\\\":\\\"application/json\\\",\\\"X-Id\\\":\\\"${id}\\\"}\",\"body\":\"ignored\"}");
        useHttpSource("http", config);
        createDataSet(sqlReq("hs1", "{\"user\":\"${user}\"}"));
        // mock 方法：HTTP 执行器返回一个对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"data\":1}"));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("hs1", ctx("path", "list", "id", "9", "user", "bob"));
        // 断言
        assertEquals(1, result.getList().size());
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        // 请求体是数据集的 query（已替换），不是数据源配置里的 body
        verify(httpExecutor).execute(eq("https://gw.example.com/api/list"), eq("POST"), headers.capture(), eq("{\"user\":\"bob\"}"));
        assertEquals("9", headers.getValue().get("X-Id"));
        verify(jdbcManager, never()).query(any(), any(), any(BoundSql.class), any());
    }

    @Test
    public void testGetData_httpTypeDataSource_urlParamReplacedAsText() {
        // mock 数据：HTTP 类型数据源，URL 里带占位符
        useHttpSource("http", JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/${p}\",\"method\":\"GET\",\"header\":\"\",\"body\":\"\"}"));
        // mock 数据：创建数据集 hs2
        createDataSet(sqlReq("hs2", "{}"));
        // mock 方法：HTTP 执行器返回空对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        // 调用
        dataSetService.getDataSetDataPage("hs2", ctx("p", "a/../b?x=1"));
        // 断言：URL 里的参数值直接文本替换
        verify(httpExecutor).execute(eq("https://gw.example.com/a/../b?x=1"), eq("GET"), any(), eq("{}"));
    }

    @Test
    public void testGetData_httpTypeDataSource_pagingNotSupported() {
        // mock 数据：HTTP 类型数据源
        useHttpSource("http", JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/x\",\"method\":\"GET\",\"header\":\"\",\"body\":\"\"}"));
        // mock 数据：创建数据集 hs3
        createDataSet(sqlReq("hs3", "{}"));

        // 调用，并断言异常：HTTP 类型数据源不支持分页
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("hs3", ctx("pageNo", 1, "pageSize", 5)), AJ_DATA_SET_PAGE_NOT_SUPPORTED);
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_elasticsearchSql() {
        // mock 数据：Elasticsearch SQL 类型数据源，以及 SQL 数据集 es1
        useHttpSource("elasticsearch_sql", JSON.parseObject("{\"apiUrl\":\"http://es.example.com:9200/_sql?format=json\","
                + "\"method\":\"POST\",\"header\":\"{\\\"Content-Type\\\":\\\"application/json\\\"}\",\"body\":\"{}\"}"));
        createDataSet(sqlReq("es1", "{\"query\":\"select a, b from t where a > ${a}\"}"));
        // mock 方法
        // 同源 Elasticsearch SQL 按 JSONObject 接收响应体
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class))).thenReturn(jsonBody(
                "{\"columns\":[{\"name\":\"a\",\"type\":\"long\"},{\"name\":\"b\",\"type\":\"keyword\"},{\"name\":\"c\"}],"
                        + "\"rows\":[[1,\"x\",1.5],[2,null,{\"k\":1}]]}", JSONObject.class));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("es1", ctx("a", "0"));
        // 断言：不分页时 total 为 0，字段值按字符串取，嵌套对象取 toString
        assertEquals(0, result.getTotal());
        assertEquals(2, result.getList().size());
        assertEquals("1", result.getList().get(0).get("a")); // 同源：值取字符串
        assertEquals("x", result.getList().get(0).get("b"));
        assertEquals("2", result.getList().get(1).get("a"));
        assertNull(result.getList().get(1).get("b"));
        assertEquals("1.5", result.getList().get(0).get("c"));
        assertEquals("{k=1}", result.getList().get(1).get("c")); // 同源 fastjson 1 的 getString：嵌套对象取 toString
        verify(httpExecutor).execute(eq("http://es.example.com:9200/_sql?format=json"), eq("POST"), any(),
                eq("{\"query\":\"select a, b from t where a > 0\"}"), eq(JSONObject.class));
    }

    @Test
    public void testGetData_elasticsearchSql_pagingTotalIsZero_andBadResponse() {
        // mock 数据：Elasticsearch SQL 类型数据源
        useHttpSource("elasticsearch_sql", JSON.parseObject("{\"apiUrl\":\"http://es.example.com:9200/_sql\",\"method\":\"POST\","
                + "\"header\":\"\",\"body\":\"\"}"));
        // mock 数据：创建数据集 es2
        createDataSet(sqlReq("es2", "{\"query\":\"select 1\"}"));
        // mock 方法：ES 返回空的 columns、rows
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class)))
                .thenReturn(jsonBody("{\"columns\":[],\"rows\":[]}", JSONObject.class));

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("es2", ctx("pageNo", 1, "pageSize", 5));
        // 断言：带分页参数时 total 仍为 0
        assertEquals(0, result.getTotal());
        assertTrue(result.getList().isEmpty());

        // mock 方法：ES 返回没有 columns、rows 的响应
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class)))
                .thenReturn(jsonBody("{\"error\":\"x\"}", JSONObject.class));

        // 调用，并断言异常：没有 columns、rows，源空指针（ANALYSIS_DATA_ERROR），这里按解析失败
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("es2", null), AJ_DATA_SET_RESULT_PARSE_FAILED);

        // mock 方法：ES 返回空响应体
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class))).thenReturn(null);

        // 调用
        boolean empty = dataSetService.getDataSetDataPage("es2", null).getList().isEmpty();
        // 断言：空响应体，源返回 null，这里统一为空列表
        assertTrue(empty);
        // 断言：没有走普通 HTTP 的执行方法
        verify(httpExecutor, never()).execute(anyString(), anyString(), any(), any());
    }

    private AjDataSetTestReqVO testReq(String sql) {
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("sql").setSourceCode("ds1").setQuery(sql);
        return reqVO;
    }

    @Test
    public void testCreateDataSet_queryLongerThan2048() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 准备参数：超过原 2048 上限的 SQL（多表关联、CTE 的报表 SQL 常见），in 列表只有 1..3 命中
        StringBuilder ids = new StringBuilder("1, 2, 3");
        for (int i = 0; i < 1000; i++) {
            ids.append(", ").append(100 + i);
        }
        String sql = "select id from biz_order where id in (" + ids + ") order by id";
        assertTrue(sql.length() > 2048 && sql.length() <= AjDataSetSaveReqVO.QUERY_MAX_LENGTH);
        AjDataSetSaveReqVO reqVO = sqlReq("long_sql", sql);

        // 调用：保存、测试预览的校验都通过，保存后取数
        ValidationUtils.validate(reqVO);
        ValidationUtils.validate(testReq(sql));
        Long id = create(reqVO);
        // 断言：原样读回，测试预览照常执行
        assertEquals(sql, dataSetService.getDataSetDetail(id).getQuery());
        assertEquals(3, dataSetService.testDataSet(testReq(sql)).getList().size());
        assertEquals(3, dataSetService.getDataSetDataPage("long_sql", null).getList().size());

        // 准备参数：超过 text 列容量的 SQL
        AjDataSetSaveReqVO tooLong = sqlReq("too_long", StrUtil.repeat('x', AjDataSetSaveReqVO.QUERY_MAX_LENGTH + 1));

        // 调用，并断言异常：仍按长度校验拦下
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(tooLong));
    }

    @Test
    public void testTestDataSet_usesSampleValues() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 准备参数：预览请求带参数示例值和 dict 转换
        AjDataSetTestReqVO reqVO = testReq("select id, status from biz_order where status = '${status}' and id <= ${maxId} order by id");
        reqVO.setParams(params(param("status", "B", null), param("maxId", "6", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"status\":{\"B\":\"异常\"}}")));

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(reqVO);
        // 断言：按示例值取数并转换，不落库
        assertEquals(2, result.getList().size()); // id 3、6
        assertEquals("异常", result.getList().get(0).getString("status"));
        assertEquals(0, result.getTotal());
        assertEquals(0, dataSetMapper.selectCount()); // 预览不落库
    }

    @Test
    public void testTestDataSet_responseIsPageResult() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 准备参数
        AjDataSetTestReqVO reqVO = testReq("select id, name from biz_order where id <= 2 order by id");

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(reqVO);
        // 断言
        // 按 Spring MVC 的 Jackson 序列化：同 PageResult 的 {total, list}（源 OriginalDataDto 的 data 改名为 list），无分页时 total 为 0；
        // 另带结果集的列名 columns，顺序同第一行的字段
        Map<?, ?> json = JsonUtils.parseObject(JsonUtils.toJsonString(result), Map.class);
        assertEquals(new HashSet<>(Arrays.asList("total", "list", "columns")), json.keySet());
        assertEquals(0, ((Number) json.get("total")).intValue());
        assertEquals(2, ((List<?>) json.get("list")).size());
        assertEquals(1, ((Number) ((Map<?, ?>) ((List<?>) json.get("list")).get(0)).get("id")).intValue());
        assertEquals(Arrays.asList("id", "name"), json.get("columns"));

        // 调用
        // 空结果（上游跟进 UP-35）：list 是 []、total 是 0，都不为 null，不补虚拟行；列名照样来自结果集元数据
        Map<?, ?> empty = JsonUtils.parseObject(JsonUtils.toJsonString(
                dataSetService.testDataSet(testReq("select id, name from biz_order where id < 0"))), Map.class);
        // 断言
        assertEquals(0, ((Number) empty.get("total")).intValue());
        assertEquals(Collections.emptyList(), empty.get("list"));
        assertEquals(Arrays.asList("id", "name"), empty.get("columns"));
    }

    @Test
    public void testTestDataSet_samePolicyAsGetData() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 准备参数：预览与取数一样绑定参数值、不校验语句
        AjDataSetTestReqVO injection = testReq("select * from biz_order where status = '${status}'");
        injection.setParams(params(param("status", "A' or '1'='1", null)));

        // 调用
        int size = dataSetService.testDataSet(injection).getList().size();
        // 断言
        assertEquals(0, size);

        // 准备参数
        // 参数没有提供示例项：NULL；示例项为空串：绑定空串
        AjDataSetTestReqVO noSample = testReq("select * from biz_order where id = ${id}");
        noSample.setParams(params(param("id", null, null)));

        // 调用
        int size2 = dataSetService.testDataSet(noSample).getList().size();
        // 断言
        assertEquals(0, size2);
        assertEquals("select * from biz_order where id = NULL", executedSql.get(1));

        // 准备参数
        AjDataSetTestReqVO blankSample = testReq("select * from biz_order where status = '${status}'");
        blankSample.setParams(params(param("status", "", null)));

        // 调用
        int size3 = dataSetService.testDataSet(blankSample).getList().size();
        // 断言
        assertEquals(0, size3);
        assertEquals(Collections.singletonList(""), executedArgs.get(2));
    }

    @Test
    public void testTestDataSet_paging() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 准备参数：示例值里 pageNo 为 2、pageSize 为 4
        AjDataSetTestReqVO reqVO = testReq("select id from biz_order order by id");
        reqVO.setParams(params(param("pageNo", "2", null), param("pageSize", "4", null)));

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(reqVO);
        // 断言：总数、当页行数、起始行
        assertEquals(12, result.getTotal());
        assertEquals(4, result.getList().size());
        assertEquals(5, result.getList().get(0).getIntValue("id"));

        // 调用，并断言异常：pageNo 为 0 报分页参数不合法
        reqVO.setParams(params(param("pageNo", "0", null), param("pageSize", "4", null)));
        assertServiceExceptionCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_PAGE_INVALID);
    }

    // 动态 SQL（UP-F15）

    /**
     * 动态 SQL：状态有值时按状态过滤，否则走 --#else；编号列表有值时按编号逐个 or
     */
    private static final String DYNAMIC_SQL = "--#dynamic\n"
            + "select id, status from biz_order where 1 = 1\n"
            + "--#if status\n"
            + "  and status = '${status}'\n"
            + "--#else\n"
            + "  and status <> 'X'\n"
            + "--#end\n"
            + "--#if ids\n"
            + "  and (\n"
            + "  --#for id in ids join or\n"
            + "    id = ${id}\n"
            + "  --#end\n"
            + "  )\n"
            + "--#end\n"
            + "order by id";

    @Test
    public void testTestDataSet_dynamicSqlPreviewPaging() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它；没有脚本权限
        prepareBizOrderSource();
        grantScriptPermission(false);
        // 准备参数：示例值 status 为空串（走 --#else）、ids 为逗号分隔的编号，第 1 页每页 2 条
        AjDataSetTestReqVO reqVO = testReq(DYNAMIC_SQL);
        reqVO.setParams(params(param("status", "", null), param("ids", "9, 3, 6, 1", null),
                param("pageNo", "1", null), param("pageSize", "2", null)));

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(reqVO);
        // 断言：总数、当页按 SQL 的排序；count 与当页是同一段 SQL、同一组绑定值，编号按示例值的顺序绑定
        assertEquals(4, result.getTotal());
        assertEquals(Arrays.asList(1, 3), Arrays.asList(result.getList().get(0).getIntValue("id"),
                result.getList().get(1).getIntValue("id")));
        String body = "select id, status from biz_order where 1 = 1\n  and status <> 'X'\n"
                + "  and (\n    id = ?\n or id = ?\n or id = ?\n or id = ?\n  )\norder by id";
        assertEquals("select count(1) as count from (" + body + "\n) as gaeaExecute", executedSql.get(0));
        assertEquals(body + "\n limit 0,2", executedSql.get(1));
        assertEquals(Arrays.asList(9L, 3L, 6L, 1L), executedArgs.get(0));
        assertEquals(executedArgs.get(0), executedArgs.get(1));
    }

    @Test
    public void testGetData_dynamicSqlPaging() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：没有脚本权限也能保存动态 SQL 数据集，声明参数 status、ids
        grantScriptPermission(false);
        AjDataSetSaveReqVO reqVO = sqlReq("dyn1", DYNAMIC_SQL);
        reqVO.setParams(params(param("status", "A", null), param("ids", "1", null)));
        dataSetService.createDataSet(reqVO);

        // 调用：status 为 A、编号列表 [6, 5, 4, 2, 1]（6 的 status 为 B），第 2 页每页 2 条
        PageResult<JSONObject> page = dataSetService.getDataSetDataPage("dyn1",
                ctx("status", "A", "ids", Arrays.asList(6, 5, 4, 2, 1), "pageNo", 2, "pageSize", 2));
        // 断言：保留 --#if 分支，循环项按列表顺序绑定；count、当页同一段 SQL、同一组绑定值
        assertEquals(4, page.getTotal()); // 1、2、4、5
        assertEquals(Arrays.asList(4, 5), Arrays.asList(page.getList().get(0).getIntValue("id"),
                page.getList().get(1).getIntValue("id")));
        String body = "select id, status from biz_order where 1 = 1\n  and status = ?\n"
                + "  and (\n    id = ?\n or id = ?\n or id = ?\n or id = ?\n or id = ?\n  )\norder by id";
        assertEquals("select count(1) as count from (" + body + "\n) as gaeaExecute", executedSql.get(0));
        assertEquals(body + "\n limit 2,2", executedSql.get(1));
        assertEquals(Arrays.asList("A", 6, 5, 4, 2, 1), executedArgs.get(0));
        assertEquals(executedArgs.get(0), executedArgs.get(1));

        // 调用：参数都没传（null）时走 --#else、去掉编号条件，返回全部 12 行，没有绑定值
        int size = dataSetService.getDataSetDataPage("dyn1", ctx()).getList().size();
        // 断言
        assertEquals(12, size);
        assertEquals("select id, status from biz_order where 1 = 1\n  and status <> 'X'\norder by id", executedSql.get(2));
        assertTrue(executedArgs.get(2).isEmpty());

        // 调用：空列表同样去掉编号条件；0 有值，保留条件（没有 status 为 0 的行；引号里的参数按字符串绑定）
        int size2 = dataSetService.getDataSetDataPage("dyn1", ctx("ids", Collections.emptyList())).getList().size();
        int size3 = dataSetService.getDataSetDataPage("dyn1", ctx("status", 0)).getList().size();
        // 断言
        assertEquals(12, size2);
        assertEquals(0, size3);
        assertEquals(Collections.singletonList("0"), executedArgs.get(4));
    }

    @Test
    public void testGetData_notDynamicSqlUnchanged() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 数据：旧 SQL 没有 --#dynamic，碰巧写了 --# 注释
        createDataSet(sqlReq("old1", "select id from biz_order where id in (${ids})\n--#if ids\nor 1 = 1\n--#end\norder by id"));

        // 调用：空列表，带分页
        PageResult<JSONObject> page = dataSetService.getDataSetDataPage("old1",
                ctx("ids", Collections.emptyList(), "pageNo", 1, "pageSize", 5));
        // 断言：--# 仍是注释，SQL 与原来相同；空列表照旧为 in (NULL)，or 1 = 1 不是注释，照常生效
        String body = "select id from biz_order where id in (NULL)\n--#if ids\nor 1 = 1\n--#end\norder by id";
        assertEquals("select count(1) as count from (" + body + "\n) as gaeaExecute", executedSql.get(0));
        assertEquals(body + "\n limit 0,5", executedSql.get(1));
        assertEquals(12, page.getTotal());
        assertEquals(5, page.getList().size());
    }

    @Test
    public void testTestDataSet_scriptsWithPermission() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // mock 方法：授予脚本权限
        grantScriptPermission(true);
        // 准备参数：带校验规则的参数和 JS 转换
        AjDataSetTestReqVO reqVO = testReq("select id from biz_order where id = ${id}");
        reqVO.setParams(params(param("id", "1", RULE)));
        reqVO.setTransforms(transforms(transform("js", "JS1")));
        // mock 方法：校验脚本把 1 替换成 2，JS 转换原样返回数据
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("1"))).thenReturn("2");
        when(scriptExecutor.transformJs(eq("JS1"), any())).thenAnswer(invocation -> invocation.getArgument(1));

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(reqVO);
        // 断言
        assertEquals(2, result.getList().get(0).getIntValue("id")); // 示例项被校验脚本替换为 2
        verify(scriptExecutor).transformJs(eq("JS1"), any());
        // 预览请求里的参数对象不应被调用方感知到副作用以外的改动：示例项被替换是源行为（verification 写回 dto）
    }

    @Test
    public void testTestDataSet_controllerPermission() throws NoSuchMethodException {
        // 测试预览只在新增、修改表单里请求，有新增或修改权限任一即可；只有查询、脚本权限时拒绝
        assertTrue(hasControllerPermission("testDataSet", AjDataSetTestReqVO.class, PermissionConstants.AJ_DATA_SET_CREATE));
        assertTrue(hasControllerPermission("testDataSet", AjDataSetTestReqVO.class, PermissionConstants.AJ_DATA_SET_UPDATE));
        assertFalse(hasControllerPermission("testDataSet", AjDataSetTestReqVO.class, PermissionConstants.AJ_DATA_SET_QUERY));
        assertFalse(hasControllerPermission("testDataSet", AjDataSetTestReqVO.class, PermissionConstants.AJ_DATA_SET_SCRIPT));
        assertFalse(hasControllerPermission("testDataSet", AjDataSetTestReqVO.class));
        // 列表预览读取已保存的结果样例（详情接口），仍只需要查询权限
        assertTrue(hasControllerPermission("getDataSet", Long.class, PermissionConstants.AJ_DATA_SET_QUERY));
        assertFalse(hasControllerPermission("getDataSet", Long.class,
                PermissionConstants.AJ_DATA_SET_CREATE, PermissionConstants.AJ_DATA_SET_UPDATE));
    }

    @Test
    public void testGetDataSetByCodePermission() throws Exception {
        // 数据集查询、大屏设计、数据报表设计、打印模板设计任一即可（返回的是最少披露的字段）
        assertTrue(hasControllerPermission("getDataSetByCode", String.class, PermissionConstants.AJ_DATA_SET_QUERY));
        assertTrue(hasControllerPermission("getDataSetByCode", String.class, PermissionConstants.AJ_DASHBOARD_DESIGN));
        assertTrue(hasControllerPermission("getDataSetByCode", String.class, PermissionConstants.AJ_DOCUMENT_DESIGN));
        assertTrue(hasControllerPermission("getDataSetByCode", String.class, "report:aj:print:design"));
        // 迁移前按格式拆分的设计权限已并入数据报表设计，不再单独认；只有查看权限的不行
        for (String legacy : Arrays.asList("report:aj:excel:design", "report:aj:word:design", "report:aj:pdf:design")) {
            assertFalse(hasControllerPermission("getDataSetByCode", String.class, legacy), legacy);
        }
        assertFalse(hasControllerPermission("getDataSetByCode", String.class, PermissionConstants.AJ_DOCUMENT_QUERY));
        assertFalse(hasControllerPermission("getDataSetByCode", String.class));
    }

    /**
     * 按 Spring Security 的方式求值 {@link AjDataSetController} 接口上 @PreAuthorize 的表达式：@ss 只授予指定权限
     */
    private boolean hasControllerPermission(String methodName, Class<?> parameterType, String... permissions)
            throws NoSuchMethodException {
        Set<String> granted = new HashSet<>(Arrays.asList(permissions));
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                granted.contains(invocation.<String>getArgument(0)));
        when(securityFrameworkService.hasAnyPermissions(any(String[].class))).thenAnswer(invocation ->
                Arrays.stream(invocation.getArguments()).anyMatch(granted::contains));
        String expression = AjDataSetController.class.getMethod(methodName, parameterType)
                .getAnnotation(PreAuthorize.class).value();
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setBeanResolver((evaluationContext, beanName) -> securityFrameworkService);
        return Boolean.TRUE.equals(new SpelExpressionParser().parseExpression(expression).getValue(context, Boolean.class));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testTestDataSet_httpType() {
        // 准备参数：HTTP 类型的预览请求
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("http").setQuery(httpConfig("http://api.example.com/x?k=${k}", "GET", "", ""));
        reqVO.setParams(params(param("k", "v1", null)));
        // mock 方法：HTTP 执行器返回一个对象
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"ok\":true}"));

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(reqVO);
        // 断言：请求地址里参数已替换，响应正常解析
        assertTrue(result.getList().get(0).getBooleanValue("ok"));
        verify(httpExecutor).execute(eq("http://api.example.com/x?k=v1"), eq("GET"), any(), eq("{}"));

        // 调用，并断言异常：请求信息不是 JSON
        reqVO.setQuery("not json");
        assertServiceExceptionCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testHttpDataSet_lenientJsonAcceptedLikeAj() {
        // 同源 fastjson 宽松解析：键不带引号、单引号、请求体写成对象。保存、测试预览、取数、导入都接受
        // 准备参数：宽松写法的 HTTP 请求信息
        String lenient = "{apiUrl:'http://api.example.com/x?k=${k}', method:'POST', header:{'X-A':'1'}, body:{'a':1}}";
        // mock 方法：HTTP 执行器返回一行
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[{\"ok\":1}]"));

        // 调用，并断言：1. 测试预览
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("http").setQuery(lenient);
        reqVO.setParams(params(param("k", "v1", null)));
        assertEquals(1, dataSetService.testDataSet(reqVO).getList().size());
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/x?k=v1"), eq("POST"), headers.capture(), eq("{\"a\":1}"));
        assertEquals("1", headers.getValue().get("X-A"));

        // 调用：2. 保存后按编码取数
        AjDataSetSaveReqVO saveReqVO = httpReq("hl1", lenient);
        saveReqVO.setParams(params(param("k", "v2", null)));
        createDataSet(saveReqVO);
        dataSetService.getDataSetDataPage("hl1", ctx("k", "v3"));
        // 断言：按保存的宽松写法取数
        verify(httpExecutor).execute(eq("http://api.example.com/x?k=v3"), eq("POST"), any(), eq("{\"a\":1}"));

        // 调用：3. 导入数据集定义，HTTP 请求信息写成宽松 JSON
        dataSetService.importDataSetDefinitionList(Collections.singletonList(
                new AjDataSetDefinitionBO().setCode("hl2").setName("x").setType("http").setQuery(lenient)));
        // 断言：原样导入
        assertEquals(lenient, dataSetMapper.selectByCode("hl2").getQuery()); // 原样保存，不改写

        // 调用，并断言异常：4. 不是 JSON 对象（数组、纯文本）仍然拒绝；缺 apiUrl 拒绝
        reqVO.setQuery("['http://api.example.com/x']");
        assertServiceExceptionCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertServiceExceptionCode(() -> dataSetService.createDataSet(httpReq("hl3", "{method:'GET'}")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testHttpDataSet_lenientHeaderAndInvalidConfig() {
        // mock 方法：HTTP 执行器返回一行
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[{\"ok\":1}]"));

        // 准备参数：1. 外层是标准 JSON，请求头字符串是 AJ 宽松写法（单引号、键不带引号）、含未加引号的参数占位符
        String query = httpConfig("http://api.example.com/x", "GET", "{'X-A':'1', XB:'2', \"X-Num\":${num}}", "");
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("http").setQuery(query);
        reqVO.setParams(params(param("num", "123", null)));

        // 调用：同源先替换参数再用 fastjson 解析，测试预览、保存后取数都接受
        List<JSONObject> preview = dataSetService.testDataSet(reqVO).getList();
        createDataSet(httpReq("hh1", query));
        dataSetService.getDataSetDataPage("hh1", ctx("num", "456"));
        // 断言
        assertEquals(1, preview.size());
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor, times(2)).execute(eq("http://api.example.com/x"), eq("GET"), headers.capture(), any());
        assertEquals("1", headers.getAllValues().get(0).get("X-A"));
        assertEquals("2", headers.getAllValues().get(0).get("XB"));
        assertEquals("123", headers.getAllValues().get(0).get("X-Num"));
        assertEquals("456", headers.getAllValues().get(1).get("X-Num"));

        // 调用：2. 请求信息带注释、键不带引号，请求头是单引号字符串
        createDataSet(httpReq("hh2", "{apiUrl:'http://api.example.com/y', /* AJ 注释 */ method:'GET', header:\"{'X-C':'3'}\", body:''}"));
        dataSetService.getDataSetDataPage("hh2", null);
        // 断言：保存时校验通过，取数可用
        verify(httpExecutor).execute(eq("http://api.example.com/y"), eq("GET"), headers.capture(), any());
        assertEquals("3", headers.getValue().get("X-C"));

        // 调用，并断言异常：3. 非法配置：请求信息截断、带多余内容时保存拒绝；请求头不是 JSON 对象、参数为空后不是 JSON 时测试预览拒绝
        assertServiceExceptionCode(() -> dataSetService.createDataSet(httpReq("hh3", "{apiUrl:'http://api.example.com/x'")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertServiceExceptionCode(() -> dataSetService.createDataSet(httpReq("hh4", "{apiUrl:'http://api.example.com/x'} trailing")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        // 断言
        for (String header : new String[]{"x", "['X-A']"}) {
            reqVO.setQuery(httpConfig("http://api.example.com/x", "GET", header, ""));
            assertServiceExceptionCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        }
        reqVO.setQuery(query).setParams(params(param("num", "", null)));
        assertServiceExceptionCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @Test
    public void testTestDataSet_dictInvalid() {
        // mock 方法：准备外部 H2 业务表，数据源 ds1 指向它
        prepareBizOrderSource();
        // 准备参数：dict 配置不是 JSON 对象
        AjDataSetTestReqVO reqVO = testReq("select 1");
        reqVO.setTransforms(transforms(transform("dict", "[1,2]")));

        // 调用，并断言异常
        assertServiceExceptionCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_DICT_INVALID);
    }

    // 真实脚本执行器：JS 参数校验、JS → 字典 → Groovy 转换链
    // 本类的脚本执行器是 Mock；这一组用例把它的三个方法委托给真实实例，真实执行 JS、Groovy（执行器本身见 AjScriptExecutorTest）

    /**
     * 真实的脚本执行器
     */
    private static final AjScriptExecutor REAL_SCRIPT_EXECUTOR = new AjScriptExecutor();

    /**
     * Groovy 转换处理器的接口全名
     */
    private static final String GROOVY_HANDLER = "cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler";

    /**
     * JS 校验：示例项转大写后替换参数值；值为 bad 时校验不通过
     */
    private static final String UPPER_RULE = "function verification(p){ if (p.sampleItem == 'bad') { return false; }"
            + " return p.sampleItem.toUpperCase(); }";
    /**
     * 计算合计的 JavaScript 转换脚本
     */
    private static final String JS_TOTAL = "function dataTransform(data){ for (var i = 0; i < data.size(); i++) {"
            + " var r = data.get(i); r.put('total', r.get('price') * r.get('qty')); } return data; }";
    /**
     * 状态字段的字典配置
     */
    private static final String DICT_STATUS = "{\"status\":{\"1\":\"启用\",\"0\":\"停用\"}}";
    /**
     * Groovy：新接口、Fastjson2 的 JSONObject；
     * label 依赖 JS 算出的 total 和字典翻译后的 status，验证执行顺序
     */
    private static final String GROOVY_LABEL = "import com.alibaba.fastjson2.JSONObject\n"
            + "import " + GROOVY_HANDLER + "\n"
            + "class LabelHandler implements AjGroovyHandler {\n"
            + "  List<JSONObject> transform(List<JSONObject> data) {\n"
            + "    for (JSONObject r : data) { r.put('label', r.getString('status') + '-' + r.getIntValue('total')) }\n"
            + "    return data\n  }\n}";

    /**
     * Groovy：新接口，显式返回 null
     */
    private static final String GROOVY_RETURN_NULL = "import com.alibaba.fastjson2.JSONObject\n"
            + "import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler\n"
            + "class NullHandler implements AjGroovyHandler {\n"
            + "  List<JSONObject> transform(List<JSONObject> data) {\n"
            + "    return null\n  }\n}";

    /**
     * 脚本交给真实执行器；有脚本权限；HTTP 响应两行订单
     */
    private void useRealScriptChain() {
        doAnswer(delegatesTo(REAL_SCRIPT_EXECUTOR)).when(scriptExecutor).validateParam(any(), any());
        doAnswer(delegatesTo(REAL_SCRIPT_EXECUTOR)).when(scriptExecutor).transformJs(any(), any());
        doAnswer(delegatesTo(REAL_SCRIPT_EXECUTOR)).when(scriptExecutor).transformGroovy(any(), any());
        grantScriptPermission(true);
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(
                jsonBody("[{\"id\":1,\"price\":5,\"qty\":4,\"status\":\"1\"},{\"id\":2,\"price\":3,\"qty\":2,\"status\":\"0\"}]"));
    }

    private static AjDataSetSaveReqVO scriptChainReq(String code) {
        AjDataSetSaveReqVO reqVO = httpReq(code,
                "{\"apiUrl\":\"http://api.example.com/q?kw=${kw}\",\"method\":\"GET\",\"header\":\"{}\",\"body\":\"\"}");
        reqVO.setParams(params(param("kw", "sample", UPPER_RULE)));
        reqVO.setTransforms(transforms(transform("js", JS_TOTAL), transform("dict", DICT_STATUS),
                transform("javaBean", GROOVY_LABEL)));
        return reqVO;
    }

    @Test
    public void testGetData_realJsParamThenJsDictGroovyChain() {
        // mock 方法：脚本交给真实执行器，HTTP 返回两行订单
        useRealScriptChain();
        // mock 数据：创建带 JS 参数校验和 js → dict → Groovy 转换的数据集 chain1
        create(scriptChainReq("chain1"));

        // 准备参数：调用方的上下文 kw=abc
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "abc");

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("chain1", context);
        // 断言
        // JS 参数校验返回的替换值进入请求地址
        verify(httpExecutor).execute(eq("http://api.example.com/q?kw=ABC"), eq("GET"), any(), any());
        assertEquals("abc", context.get("kw"), "不改动调用方传入的参数");
        // JS → dict → Groovy 依次执行
        List<JSONObject> rows = result.getList();
        assertEquals(2, rows.size());
        assertEquals(20, rows.get(0).getIntValue("total"));
        assertEquals("启用", rows.get(0).getString("status"));
        assertEquals("启用-20", rows.get(0).getString("label"));
        assertEquals("停用-6", rows.get(1).getString("label"));
    }

    @Test
    public void testGetData_realJsParamRejected() {
        // mock 方法：脚本交给真实执行器，HTTP 返回两行订单
        useRealScriptChain();
        // mock 数据：创建带 JS 参数校验和转换链的数据集 chain2
        create(scriptChainReq("chain2"));
        // 准备参数：调用方的上下文 kw=bad
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "bad");

        // 调用，并断言异常：JS 校验不通过，且没有发出 HTTP 请求
        assertServiceException(() -> dataSetService.getDataSetDataPage("chain2", context), AJ_DATA_SET_PARAM_VERIFY_FAILED);
        // 断言
        verifyNoInteractions(httpExecutor);
    }

    @Test
    public void testTestDataSet_previewUsesSampleValue() {
        // mock 方法：脚本交给真实执行器，HTTP 返回两行订单
        useRealScriptChain();
        // 准备参数：用保存请求的参数、转换构造预览请求
        AjDataSetSaveReqVO saveReqVO = scriptChainReq("chain3");
        AjDataSetTestReqVO testReqVO = new AjDataSetTestReqVO();
        testReqVO.setType(saveReqVO.getType()).setQuery(saveReqVO.getQuery())
                .setParams(saveReqVO.getParams()).setTransforms(saveReqVO.getTransforms());

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(testReqVO);
        // 断言：示例值经 JS 校验转大写后进入请求地址，转换链正常执行
        verify(httpExecutor).execute(eq("http://api.example.com/q?kw=SAMPLE"), eq("GET"), any(), any());
        assertEquals("启用-20", result.getList().get(0).getString("label"));
    }

    @Test
    public void testGetData_realGroovyErrorReported() {
        // mock 方法：脚本交给真实执行器，HTTP 返回两行订单
        useRealScriptChain();
        // mock 数据：Groovy 脚本有语法错误的数据集 chain4
        AjDataSetSaveReqVO reqVO = scriptChainReq("chain4");
        reqVO.getTransforms().set(2, transform("javaBean", "class Broken implements " + GROOVY_HANDLER + " {"));
        create(reqVO);
        // 准备参数：调用方的上下文 kw=x
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "x");

        // 调用，并断言异常：Groovy 执行出错报脚本执行错误
        assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("chain4", context), AJ_SCRIPT_EXECUTE_ERROR);
    }

    @Test
    public void testGetData_realGroovyReturnsNullThenDict() {
        // mock 方法：脚本交给真实执行器，HTTP 返回两行订单
        useRealScriptChain();
        // Groovy 显式返回 null 后再走 dict：按空数据处理，不空指针；结果是空列表而不是 null
        // mock 数据：先 Groovy（返回 null）再 dict 的数据集 chain5
        AjDataSetSaveReqVO reqVO = scriptChainReq("chain5");
        reqVO.setTransforms(new ArrayList<>(Arrays.asList(transform("javaBean", GROOVY_RETURN_NULL),
                transform("dict", DICT_STATUS))));
        create(reqVO);
        // 准备参数：调用方的上下文 kw=abc
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "abc");

        // 调用
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("chain5", context);
        // 断言：结果是空列表而不是 null
        assertNotNull(result.getList());
        assertTrue(result.getList().isEmpty());
    }

    @Test
    public void testTestDataSet_realGroovyReturnsNullThenDict() {
        // mock 方法：脚本交给真实执行器，HTTP 返回两行订单
        useRealScriptChain();
        // 准备参数：Groovy 返回 null 后接 dict、js 的预览请求
        AjDataSetTestReqVO testReqVO = new AjDataSetTestReqVO();
        testReqVO.setType("http").setQuery(scriptChainReq("chain6").getQuery())
                .setParams(scriptChainReq("chain6").getParams())
                .setTransforms(Arrays.asList(transform("javaBean", GROOVY_RETURN_NULL), transform("dict", DICT_STATUS),
                        transform("js", JS_TOTAL)));

        // 调用
        AjDataSetTestRespVO result = dataSetService.testDataSet(testReqVO);
        // 断言
        // 后面的 dict、JS 都拿到空列表；预览响应的 list 是 []，不是 null
        assertNotNull(result.getList());
        assertTrue(result.getList().isEmpty());
        assertEquals(0, result.getTotal());
    }

    @Test
    public void testVerifyParam_realJs() {
        // mock 方法：脚本交给真实执行器
        useRealScriptChain();
        // 准备参数：示例值 abc 和大写校验规则
        AjDataSetParamVerifyReqVO reqVO = new AjDataSetParamVerifyReqVO();
        reqVO.setName("kw").setSampleValue("abc").setValidationScript(UPPER_RULE);

        // 调用
        Object result = dataSetService.verifyDataSetParam(reqVO);
        // 断言：JS 返回的替换值
        assertEquals("ABC", result);

        // 准备参数：示例值为 bad
        reqVO.setSampleValue("bad");

        // 调用
        Object badResult = dataSetService.verifyDataSetParam(reqVO);
        // 断言：校验不通过
        assertEquals(false, badResult);

        // 准备参数：校验脚本返回参数对象的字段
        reqVO.setSetCode("s1").setValidationScript("function verification(p){ return p.setCode + '/' + p.paramName + '/' + p.requiredFlag; }")
                .setRequired(true);

        // 调用
        Object paramResult = dataSetService.verifyDataSetParam(reqVO);
        // 断言：校验脚本收到完整参数对象
        assertEquals("s1/kw/1", paramResult);
    }

    // Pro 能力：前置处理（PRO.02）、登录用户变量（PRO.03）、PostgreSQL / Oracle 分页（PRO.04）

    /**
     * 参考 AJ-Report Pro 增加的能力：前置处理（PRO.02）、登录用户变量（PRO.03）、PostgreSQL / Oracle 分页（PRO.04）
     *
     * 脚本用真实的 {@link AjScriptExecutor}（Nashorn、Groovy）；JDBC 执行用 Mock，记录实际的 SQL 和绑定值，不连接数据库。
     * 外层用例的脚本执行器是 Mock，这一组按 OVERRIDE 独立装配 Spring 上下文，外层的 Mock 与校验边界不变。
     * 真实 MySQL 见 {@link MysqlIntegrationTest}；Oracle 分页只校验方言生成的 SQL 和绑定顺序，未在真实 Oracle 上执行
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjDataSetServiceImpl.class, AjDataSetResultCache.class, AjScriptExecutor.class, AjDataSetServiceImplTest.TestConfig.class,
            AjDataSetServiceImplTest.ExecutorConfig.class})
    class ProTest extends BaseDbUnitTest {

        /**
         * 追加字段的 Groovy 转换脚本
         */
        private static final String GROOVY_APPEND_B = "import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler\n"
                + "import com.alibaba.fastjson2.JSONObject\n"
                + "class P implements AjGroovyHandler {\n"
                + "  List<JSONObject> transform(List<JSONObject> data) { data[0].put('status', data[0].getString('status') + 'B'); data }\n"
                + "}";

        @Resource
        private AjDataSetServiceImpl dataSetService;
        @Resource
        private AjDataSetTransformMapper dataSetTransformMapper;

        @MockitoBean
        private AjDataSourceService dataSourceService;
        @Resource
        private AjJdbcManager jdbcManager;
        @Resource
        private AjHttpExecutor httpExecutor;
        @Resource
        private AjMongoExecutor mongoExecutor;
        @Resource
        private AjRedisExecutor redisExecutor;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private PermissionApi permissionApi;

        /**
         * 执行过的 SQL
         */
        private final List<String> executedSql = new ArrayList<>();
        /**
         * 执行过的 SQL 参数
         */
        private final List<List<Object>> executedArgs = new ArrayList<>();

        @BeforeEach
        public void resetExecutors() {
            // 同外层：执行器的 Mock 手动重置，Mock 的数据源 Service 按真实规则把取数路由到执行器
            reset(jdbcManager, httpExecutor, mongoExecutor, redisExecutor);
            for (AjDataSourceExecutor executor : Arrays.asList(jdbcManager, httpExecutor, mongoExecutor, redisExecutor)) {
                AjDataSourceQueryTestUtils.stubExecutor(executor);
            }
            AjDataSourceQueryTestUtils.routeQuery(dataSourceService, jdbcManager, httpExecutor, mongoExecutor, redisExecutor);
            // mock 方法：引用的数据源默认存在且开启
            when(dataSourceService.getRequiredDataSourceByCode(any())).thenReturn(
                    new AjDataSourceDO().setStatus(CommonStatusEnum.ENABLE.getStatus()));
        }

        @AfterEach
        public void tearDown() {
            SecurityContextHolder.clearContext();
        }

        /**
         * 数据源 ds1：指定类型、URL；查询记录 SQL 和绑定值，count 查询（SQL Server 为 count_big，CTE 时在 WITH 子句之后）返回 12，其余返回一行
         */
        private void useSource(String type, String jdbcUrl) {
            AjDataSourceDO source = new AjDataSourceDO().setCode("ds1").setName("业务库").setType(type).setConfig(jdbcConfig(jdbcUrl));
            source.setId(1L);
            when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(source);
            when(jdbcManager.query(any(), any(), any(BoundSql.class), any())).thenAnswer(invocation -> {
                BoundSql boundSql = invocation.getArgument(2);
                executedSql.add(boundSql.getSql());
                executedArgs.add(AjSqlTemplate.getArgs(boundSql));
                JSONObject row = new JSONObject();
                if (boundSql.getSql().startsWith("select count(1)") || boundSql.getSql().contains("select count_big(1) as count from (")) {
                    row.put("count", 12);
                } else {
                    row.put("id", 1);
                }
                return new ArrayList<>(Collections.singletonList(row));
            });
        }

        /**
         * 登录管理后台用户：用户信息、开启的角色标识由宿主 API 返回（关闭的角色由 PermissionApi 过滤），按传入顺序返回
         */
        private void login(Long userId, String username, String nickname, String... roleCodes) {
            SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue()),
                    new MockHttpServletRequest());
            when(adminUserApi.getUser(userId)).thenReturn(new AdminUserRespDTO().setId(userId).setUsername(username).setNickname(nickname));
            when(permissionApi.getEnabledUserRoleCodeList(userId))
                    .thenReturn(new LinkedHashSet<>(Arrays.asList(roleCodes)));
        }

        private void grantPermissions(String... permissions) {
            Set<String> granted = new HashSet<>(Arrays.asList(permissions));
            when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation -> granted.contains(invocation.<String>getArgument(0)));
        }

        private AjDataSetSaveReqVO sqlReq(String code, String sql, AjDataSetSaveReqVO.Transform... transforms) {
            AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode(code).setName(code).setType("sql").setSourceCode("ds1").setQuery(sql)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus())
                    .setParams(new ArrayList<>()).setTransforms(new ArrayList<>(Arrays.asList(transforms)));
            return reqVO;
        }

        private AjDataSetSaveReqVO.Transform transform(String stage, String type, String script) {
            AjDataSetSaveReqVO.Transform transform = new AjDataSetSaveReqVO.Transform();
            transform.setStage(stage).setType(type).setTransformScript(script);
            return transform;
        }

        private Map<String, Object> context(Object... kv) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (int i = 0; i < kv.length; i += 2) {
                map.put((String) kv[i], kv[i + 1]);
            }
            return map;
        }

        private Long create(AjDataSetSaveReqVO reqVO) {
            grantPermissions(PermissionConstants.AJ_DATA_SET_SCRIPT);
            return dataSetService.createDataSet(reqVO);
        }

        // PRO.02 前置处理

        @Test
        public void testBeforeTransform_orderAndBinding() {
            // mock 数据：前置 JS → 后置 JS → 前置 Groovy；前置按排序依次改写参数，后置转换结果行
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("pre1", "select id from biz_order where status = '${status}' and id in (${ids})",
                    transform("before", "js", "function dataTransform(data) { data[0].status = 'A'; data[0].ids = [1, 2]; return data; }"),
                    transform("after", "js", "function dataTransform(data) { data[0].flag = 'after'; return data; }"),
                    transform("before", "javaBean", GROOVY_APPEND_B)));

            // 调用：请求里的 status 被前置处理改写
            List<JSONObject> rows = dataSetService.getDataSetDataPage("pre1", context("status", "Z")).getList();
            // 断言：前置的结果进入绑定（参数值仍是绑定值）；后置照常执行；阶段已存库
            assertEquals("select id from biz_order where status = ? and id in (?, ?)", executedSql.get(0));
            assertEquals(Arrays.asList("AB", 1, 2), executedArgs.get(0));
            assertEquals("after", rows.get(0).getString("flag"));
            assertEquals(Arrays.asList("before", "after", "before"),
                    convertStages(dataSetTransformMapper.selectListBySetCode("pre1")));
        }

        @Test
        public void testBeforeTransform_resultIsNotSqlFragment() {
            // mock 数据：前置处理返回一段 SQL 结构；参数没有声明为 sql、没有校验脚本
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("pre2", "select id from biz_order ${cond}",
                    transform("before", "js", "function dataTransform(data) { data[0].cond = 'where 1=1'; return data; }")));

            // 调用
            dataSetService.getDataSetDataPage("pre2", context());
            // 断言：只是一个绑定值，不改变语句结构
            assertEquals("select id from biz_order ?", executedSql.get(0));
            assertEquals(Collections.singletonList("where 1=1"), executedArgs.get(0));
        }

        @Test
        public void testAfterTransform_jsNestedArraysInResponseJson() {
            // mock 数据：SQL 返回一行 {id: 1}；后置 JS 原样带上这一行，再加一行带混合嵌套数组、对象的数据（上游跟进 UP-23）
            useSource("mysql", "jdbc:mysql://h:3306/d");
            grantPermissions(PermissionConstants.AJ_DATA_SET_SCRIPT);
            AjDataSetTestReqVO reqVO = previewReq("select id from biz_order");
            reqVO.setTransforms(new ArrayList<>(Collections.singletonList(transform("after", "js",
                    "function dataTransform(data) { return [data[0], {id: 2, tags: ['a', 'b'],"
                            + " items: [{sku: 'p1', qty: 2}, [3, [4]]], meta: {path: [1, {z: true}]}, empty: [], note: null}]; }"))));

            // 调用：测试预览，按接口返回的 CommonResult 序列化
            String json = JsonUtils.toJsonString(CommonResult.success(dataSetService.testDataSet(reqVO)));
            // 断言：行内的数组、对象是 JSON 数组、对象，不是 {"0":..} 这样的对象；原样带上的行、普通字段不变，null 字段不输出
            assertEquals(JSON.parseObject("{\"code\":0,\"msg\":\"\",\"data\":{\"list\":[{\"id\":1},{\"id\":2,\"tags\":[\"a\",\"b\"],"
                    + "\"items\":[{\"sku\":\"p1\",\"qty\":2},[3,[4]]],\"meta\":{\"path\":[1,{\"z\":true}]},\"empty\":[]}],"
                    + "\"total\":0}}"), JSON.parseObject(json));
        }

        @Test
        public void testPreview_paramVerification_nullSampleAndBeforeTransform() {
            // mock 数据：cond 声明为 sql，校验脚本区分示例值 null 与空串，返回不同的 SQL 片段
            useSource("mysql", "jdbc:mysql://h:3306/d");
            grantPermissions(PermissionConstants.AJ_DATA_SET_SCRIPT);
            String condScript = "function verification(data){ return data.sampleItem === null ? \"and status = '${status}'\""
                    + " : data.sampleItem === '' ? \"and status <> '${status}'\" : false; }";

            // 调用
            dataSetService.testDataSet(previewReq("select id from biz_order where 1 = 1 ${cond}",
                    previewParam("cond", "sql", null, condScript), previewParam("status", "string", "A", null)));
            // 断言：没有前置处理时，示例值 null 交给校验脚本仍是 null，替换值作为 SQL 片段
            assertEquals("select id from biz_order where 1 = 1 and status = ?", executedSql.get(0));
            assertEquals(Collections.singletonList("A"), executedArgs.get(0));

            // 调用
            dataSetService.testDataSet(previewReq("select id from biz_order where 1 = 1 ${cond}",
                    previewParam("cond", "sql", "", condScript), previewParam("status", "string", "A", null)));
            // 断言：示例值空串仍是空串
            assertEquals("select id from biz_order where 1 = 1 and status <> ?", executedSql.get(1));

            // 调用：前置处理把 cond 改为空串、status 改为 B、ids 改为数组
            AjDataSetTestReqVO reqVO = previewReq("select id from biz_order where id in (${ids}) ${cond}",
                    previewParam("cond", "sql", null, condScript), previewParam("status", "string", "A", null),
                    previewParam("ids", "string", "9", "function verification(data){ return data.sampleItem !== '9'; }"));
            reqVO.setTransforms(new ArrayList<>(Collections.singletonList(transform("before", "js",
                    "function dataTransform(data) { data[0].cond = ''; data[0].status = 'B'; data[0].ids = [1, 2]; return data; }"))));
            dataSetService.testDataSet(reqVO);
            // 断言：校验前置处理后的值；查询参数保持前置处理的类型（数组仍按 in 列表绑定），片段里的占位符取前置处理后的值
            assertEquals("select id from biz_order where id in (?, ?) and status <> ?", executedSql.get(2));
            assertEquals(Arrays.asList(1, 2, "B"), executedArgs.get(2));
        }

        private AjDataSetTestReqVO previewReq(String sql, AjDataSetSaveReqVO.Param... params) {
            AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
            reqVO.setType("sql").setSourceCode("ds1").setQuery(sql).setParams(new ArrayList<>(Arrays.asList(params)));
            return reqVO;
        }

        private AjDataSetSaveReqVO.Param previewParam(String name, String type, String sampleValue, String validationScript) {
            return new AjDataSetSaveReqVO.Param().setName(name).setType(type).setSampleValue(sampleValue)
                    .setValidationScript(validationScript);
        }

        @Test
        public void testBeforeTransform_stageValidation() {
            // 调用，并断言异常：字典只用于结果转换，不能前置
            assertServiceExceptionCode(() -> create(sqlReq("pre3", "select 1", transform("before", "dict", "{}"))),
                    AJ_DATA_SET_TRANSFORM_STAGE_INVALID);

            // 调用
            create(sqlReq("pre4", "select 1", transform(null, "dict", "{}")));
            // 断言：未指定阶段按后置存储
            assertEquals(Collections.singletonList("after"), convertStages(dataSetTransformMapper.selectListBySetCode("pre4")));
        }

        @Test
        public void testTransformStage_blankIsNullAndInvalidRejected() {
            // 准备参数
            Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

            // 调用：空白阶段在 VO 里统一为 null（setter 经过它）
            for (String blank : new String[]{null, "", "  "}) {
                AjDataSetSaveReqVO.Transform transform = transform(blank, "dict", "{}");
                // 断言：@InEnum 校验通过
                assertNull(transform.getStage());
                assertTrue(validator.validate(transform).isEmpty());
            }

            // 调用：JSON 反序列化同样经过 setter
            AjDataSetSaveReqVO.Transform parsed = JsonUtils.parseObject("{\"type\":\"dict\",\"stage\":\" \"}", AjDataSetSaveReqVO.Transform.class);
            // 断言
            assertNull(parsed.getStage());

            // 调用：非空白的非法值
            boolean valid = validator.validate(transform("middle", "dict", "{}")).isEmpty();
            // 断言：仍由 @InEnum 拒绝
            assertFalse(valid);

            // 调用，并断言异常：service 同样报错
            assertServiceExceptionCode(() -> create(sqlReq("stage1", "select 1", transform("middle", "dict", "{}"))),
                    AJ_DATA_SET_TRANSFORM_STAGE_INVALID);

            // 调用
            create(sqlReq("stage2", "select 1", transform("", "dict", "{}"), transform(" ", "dict", "{}")));
            // 断言：空白阶段按后置存储
            assertEquals(Arrays.asList("after", "after"), convertStages(dataSetTransformMapper.selectListBySetCode("stage2")));
        }

        @Test
        public void testCopyDataSet_transformStageValidated() {
            // mock 数据：数据集 stage3 的转换在库里被改成非法阶段（绕过保存时的校验）
            Long id = create(sqlReq("stage3", "select 1", transform("after", "dict", "{}")));
            for (AjDataSetTransformDO transform : dataSetTransformMapper.selectListBySetCode("stage3")) {
                dataSetTransformMapper.updateById(new AjDataSetTransformDO().setId(transform.getId()).setStage("middle"));
            }
            AjDataSetCopyReqVO copyReq = new AjDataSetCopyReqVO();
            copyReq.setId(id).setCode("stage3_copy").setName("副本");

            // 调用，并断言异常：同保存时报执行阶段不合法，不写入副本
            assertServiceExceptionCode(() -> dataSetService.copyDataSet(copyReq), AJ_DATA_SET_TRANSFORM_STAGE_INVALID);
            // 断言
            assertTrue(dataSetTransformMapper.selectListBySetCode("stage3_copy").isEmpty());

            // mock 数据：库里的阶段为空串（旧数据）
            for (AjDataSetTransformDO transform : dataSetTransformMapper.selectListBySetCode("stage3")) {
                dataSetTransformMapper.updateById(new AjDataSetTransformDO().setId(transform.getId()).setStage(""));
            }

            // 调用
            dataSetService.copyDataSet(copyReq);
            // 断言：按后置复制
            assertEquals(Collections.singletonList("after"), convertStages(dataSetTransformMapper.selectListBySetCode("stage3_copy")));
        }

        @Test
        public void testBeforeTransform_exportImport() {
            // mock 数据：带前置处理的数据集
            create(sqlReq("pre5", "select 1", transform("before", "js", "function dataTransform(d) { return d; }"),
                    transform("after", "dict", "{}")));

            // 调用：导出后改编码导入；另导入一份没有阶段键的原版定义
            List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Collections.singletonList("pre5"));
            definitions.get(0).setCode("pre5_copy");
            AjDataSetDefinitionBO legacy = new AjDataSetDefinitionBO().setCode("pre5_legacy").setName("原版").setType("sql")
                    .setSourceCode("ds1").setQuery("select 1")
                    .setDataSetTransforms(Collections.singletonList(new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{}")));
            dataSetService.importDataSetDefinitionList(Arrays.asList(definitions.get(0), legacy));
            // 断言：阶段随定义往返；原版定义按后置
            assertEquals("before", definitions.get(0).getDataSetTransforms().get(0).getStage());
            assertEquals(Arrays.asList("before", "after"), convertStages(dataSetTransformMapper.selectListBySetCode("pre5_copy")));
            assertEquals(Collections.singletonList("after"), convertStages(dataSetTransformMapper.selectListBySetCode("pre5_legacy")));
        }

        @Test
        public void testBeforeTransform_withoutScriptPermission() {
            // mock 数据：已有后置 JS 的数据集
            useSource("mysql", "jdbc:mysql://h:3306/d");
            String js = "function dataTransform(d) { return d; }";
            Long id = create(sqlReq("pre6", "select 1", transform("after", "js", js)));
            // mock 方法：只有修改权限，没有脚本权限
            grantPermissions(PermissionConstants.AJ_DATA_SET_UPDATE);

            // 调用，并断言异常：新增带前置脚本的数据集
            assertServiceExceptionCode(() -> dataSetService.createDataSet(sqlReq("pre7", "select 1", transform("before", "js", js))),
                    AJ_DATA_SET_SCRIPT_FORBIDDEN);
            // 调用，并断言异常：脚本原文不变，只把它搬到前置；保存、测试预览都拒绝
            AjDataSetSaveReqVO moved = sqlReq("pre6", "select 1", transform("before", "js", js));
            moved.setId(id).setVersion(0);
            moved.getTransforms().get(0).setId(dataSetTransformMapper.selectListBySetCode("pre6").get(0).getId());
            assertServiceExceptionCode(() -> dataSetService.updateDataSet(moved), AJ_DATA_SET_SCRIPT_FORBIDDEN);
            // 断言
            AjDataSetTestReqVO preview = new AjDataSetTestReqVO();
            preview.setId(id).setType("sql").setSourceCode("ds1").setQuery("select 1").setTransforms(moved.getTransforms());
            assertServiceExceptionCode(() -> dataSetService.testDataSet(preview), AJ_DATA_SET_SCRIPT_FORBIDDEN);
            // 断言：库里仍是后置
            assertEquals(Collections.singletonList("after"), convertStages(dataSetTransformMapper.selectListBySetCode("pre6")));

            // 准备参数：阶段写成空白（同为后置）、只改名称
            AjDataSetSaveReqVO unchanged = sqlReq("pre6", "select 1", transform(null, "js", js));
            unchanged.setId(id).setVersion(0).setName("改名");

            // 调用
            dataSetService.updateDataSet(unchanged);
            // 断言：放行
            assertEquals("改名", dataSetMapper.selectById(id).getName());
        }

        private List<String> convertStages(List<AjDataSetTransformDO> list) {
            List<String> stages = new ArrayList<>();
            list.forEach(item -> stages.add(item.getStage()));
            return stages;
        }

        // PRO.03 登录用户变量

        /**
         * 引用登录用户变量的 SQL
         */
        private static final String LOGIN_SQL = "select id from biz_order where owner_id = ${loginUserId} and owner = '${loginUsername}'"
                + " and owner_name = '${loginNickname}' and role_code in (${loginRoleCodes})";

        @Test
        public void testLoginParams_twoAdminUsers() {
            // mock 数据
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("login1", LOGIN_SQL));
            // 请求伪造的同名参数
            Map<String, Object> forged = context("loginUserId", 1, "loginUsername", "admin", "loginRoleCodes", "super_admin");

            // 调用：用户 A（一个角色，另有一个空白标识）
            login(101L, "alice", "爱丽丝", "report_viewer", " ");
            dataSetService.getDataSetDataPage("login1", forged);
            // 调用：用户 B（两个角色，返回顺序与标识顺序相反）
            login(102L, "bob", "鲍勃", "sales", "finance");
            dataSetService.getDataSetDataPage("login1", forged);
            // 断言：取服务端的登录用户，不采用请求参数；角色标识去掉空白的，按标识排序
            assertEquals("select id from biz_order where owner_id = ? and owner = ? and owner_name = ? and role_code in (?)",
                    executedSql.get(0));
            assertEquals(Arrays.asList(101L, "alice", "爱丽丝", "report_viewer"), executedArgs.get(0));
            assertEquals(Arrays.asList(102L, "bob", "鲍勃", "finance", "sales"), executedArgs.get(1));
        }

        @SuppressWarnings("unchecked")
        @Test
        public void testLoginParams_notSentToHttpDataSet() {
            // mock 数据：HTTP 数据集的地址、请求头、请求体都引用与登录用户变量同名的参数；当前是登录的管理后台用户
            create(httpReq("login9", httpConfig("http://api.example.com/x?uid=${loginUserId}", "POST",
                    "{\"X-User\":\"${loginUsername}\"}", "{\"roles\":\"${loginRoleCodes}\",\"nick\":\"${loginNickname}\"}")));
            login(101L, "alice", "爱丽丝", "admin");
            when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[]"));

            // 调用：同名参数由请求传入
            dataSetService.getDataSetDataPage("login9", context("loginUserId", "7", "loginUsername", "bob",
                    "loginRoleCodes", "r1", "loginNickname", "n"));
            // 断言：同名参数照旧按请求参数替换，请求里没有登录用户的身份，也不查询登录用户
            ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
            verify(httpExecutor).execute(eq("http://api.example.com/x?uid=7"), eq("POST"), headers.capture(),
                    eq("{\"roles\":\"r1\",\"nick\":\"n\"}"));
            assertEquals(Collections.singletonMap("X-User", "bob"), headers.getValue());

            // 调用
            dataSetService.getDataSetDataPage("login9", context());
            // 断言：没有传同名参数时同源替换成文本 null（同其他缺省参数），不用登录身份补上
            verify(httpExecutor).execute(eq("http://api.example.com/x?uid=null"), eq("POST"), headers.capture(),
                    eq("{\"roles\":\"null\",\"nick\":\"null\"}"));
            assertEquals(Collections.singletonMap("X-User", "null"), headers.getValue());
            verifyNoInteractions(adminUserApi, permissionApi);
        }

        @SuppressWarnings("unchecked")
        @Test
        public void testLoginParams_notSentToElasticsearchSql() {
            // mock 数据：Elasticsearch SQL 数据源，请求头、查询都引用与登录用户变量同名的参数；当前是登录的管理后台用户
            JSONObject config = new JSONObject();
            config.put("apiUrl", "http://es.example.com:9200/_sql");
            config.put("method", "POST");
            config.put("header", "{\"X-User\":\"${loginUsername}\"}");
            config.put("body", "{}");
            AjDataSourceDO source = new AjDataSourceDO().setCode("ds1").setName("ES").setType("elasticsearch_sql")
                    .setConfig(config.toJSONString());
            source.setId(1L);
            when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(source);
            when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class)))
                    .thenReturn(jsonBody("{\"columns\":[],\"rows\":[]}", JSONObject.class));
            create(sqlReq("login10", "{\"query\":\"select a from t where owner = '${loginUsername}' and uid = ${loginUserId}\"}"));
            login(101L, "alice", "爱丽丝", "admin");

            // 调用
            dataSetService.getDataSetDataPage("login10", context("loginUsername", "bob", "loginUserId", "7"));
            // 断言：查询、请求头按请求参数文本替换（同源），没有登录用户的身份
            ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
            verify(httpExecutor).execute(eq("http://es.example.com:9200/_sql"), eq("POST"), headers.capture(),
                    eq("{\"query\":\"select a from t where owner = 'bob' and uid = 7\"}"), eq(JSONObject.class));
            assertEquals(Collections.singletonMap("X-User", "bob"), headers.getValue());
            verifyNoInteractions(adminUserApi, permissionApi);
        }

        @Test
        public void testLoginParams_roleCodesBoundAsStrings() {
            // mock 数据：角色标识是数字形式的字符串
            useSource("postgresql", "jdbc:postgresql://h:5432/d");
            create(sqlReq("login8", "select id from biz_order where role_code in (${loginRoleCodes})"));
            login(101L, "alice", "爱丽丝", "1", "001");

            // 调用
            dataSetService.getDataSetDataPage("login8", context());
            // 断言：按字符串原样绑定，001 与 1 是两个不同的标识
            assertEquals("select id from biz_order where role_code in (?, ?)", executedSql.get(0));
            assertEquals(Arrays.asList("001", "1"), executedArgs.get(0));
        }

        @Test
        public void testLoginParams_notOverriddenByBeforeTransform() {
            // mock 数据：前置处理想改写登录用户变量
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("login2", "select id from biz_order where owner_id = ${loginUserId} and status = '${status}'",
                    transform("before", "js", "function dataTransform(data) { data[0].loginUserId = 1; data[0].status = 'B'; return data; }")));
            login(101L, "alice", "爱丽丝");

            // 调用
            dataSetService.getDataSetDataPage("login2", context());
            // 断言：前置处理改写的普通参数生效，登录用户变量不变
            assertEquals(Arrays.asList(101L, "B"), executedArgs.get(0));
        }

        @Test
        public void testLoginParams_anonymousShare() {
            // mock 数据：线程带着宿主的登录身份，按匿名分享执行取数；请求里伪造了登录用户变量
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("login3", LOGIN_SQL));
            login(101L, "alice", "爱丽丝", "report_viewer");

            // 调用
            AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("login3",
                    context("loginUserId", 101, "loginUsername", "alice", "loginRoleCodes", "report_viewer")));
            // 断言：约定为匿名：编号为 NULL、角色为 in (NULL)；只由登录变量组成的引号也是 NULL，不是文本 "null"；比较都不成立；不查宿主用户
            assertEquals("select id from biz_order where owner_id = NULL and owner = NULL and owner_name = NULL and role_code in (NULL)",
                    executedSql.get(0));
            assertEquals(Collections.emptyList(), executedArgs.get(0));
            verify(adminUserApi, never()).getUser(anyLong());
            verify(permissionApi, never()).getEnabledUserRoleCodeList(anyLong());

            // 调用：同一线程随后的后台取数
            boolean result = AjShareSecurityUtils.isShareExecution();
            dataSetService.getDataSetDataPage("login3", context());
            // 断言：恢复按登录用户取数
            assertFalse(result);
            assertEquals(Arrays.asList(101L, "alice", "爱丽丝", "report_viewer"), executedArgs.get(1));
        }

        @Test
        public void testLoginParams_anonymousShareWithoutToken() {
            // mock 数据：匿名分享取数，线程不带宿主的登录身份
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("login5", LOGIN_SQL));

            // 调用
            AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("login5", context()));
            // 断言：同带登录身份的匿名分享
            assertEquals("select id from biz_order where owner_id = NULL and owner = NULL and owner_name = NULL and role_code in (NULL)",
                    executedSql.get(0));
            assertEquals(Collections.emptyList(), executedArgs.get(0));
        }

        /**
         * MyBatis 标签的写法：#{} 绑定、foreach 角色列表（原 AF.36 的 Pro 别名用例，别名去掉后改用 login 前缀的变量）
         */
        private static final String LOGIN_MYBATIS_SQL = "select id from biz_order where owner_id = #{loginUserId}"
                + " and owner = #{loginUsername} and owner_name = #{loginNickname}"
                + " <if test=\"loginRoleCodes != null and loginRoleCodes.size() > 0\">and role_code in"
                + " <foreach collection=\"loginRoleCodes\" item=\"r\" open=\"(\" separator=\",\" close=\")\">#{r}</foreach></if>";

        @Test
        public void testLoginParams_mybatisFromServer() {
            // mock 数据：请求伪造同名的登录用户变量
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("mblogin1", LOGIN_MYBATIS_SQL));
            login(101L, "alice", "爱丽丝", "sales", "001");

            // 调用
            dataSetService.getDataSetDataPage("mblogin1", context("loginUserId", "1", "loginUsername", "admin",
                    "loginNickname", "管理员", "loginRoleCodes", Arrays.asList("super_admin")));
            // 断言：取服务端的登录用户；角色按标识排序、原样绑定
            assertEquals("select id from biz_order where owner_id = ? and owner = ? and owner_name = ? and role_code in ( ? , ? )",
                    executedSql.get(0).replaceAll("\\s+", " "));
            assertEquals(Arrays.asList(101L, "alice", "爱丽丝", "001", "sales"), executedArgs.get(0));
        }

        @Test
        public void testLoginParams_mybatisNotOverriddenByBeforeTransform() {
            // mock 数据：MyBatis 标签引用登录用户变量；前置处理想改写编号和角色
            useSource("postgresql", "jdbc:postgresql://h:5432/d");
            create(sqlReq("mblogin2", "select id from biz_order where owner_id = #{loginUserId} and role_code in"
                            + " <foreach collection=\"loginRoleCodes\" item=\"r\" open=\"(\" separator=\",\" close=\")\">#{r}</foreach>",
                    transform("before", "js", "function dataTransform(data) { data[0].loginUserId = 1; data[0].loginRoleCodes = ['x']; return data; }")));
            login(101L, "alice", "爱丽丝", "1");

            // 调用
            dataSetService.getDataSetDataPage("mblogin2", context());
            // 断言：服务端参数原样绑定（角色标识 1 是字符串），前置处理改不了
            assertEquals("select id from biz_order where owner_id = ? and role_code in ( ? )",
                    executedSql.get(0).replaceAll("\\s+", " ").trim());
            assertEquals(Arrays.asList(101L, "1"), executedArgs.get(0));
        }

        @Test
        public void testLoginParams_mybatisAnonymousShare() {
            // mock 数据：线程带着宿主的登录身份，按匿名分享执行；请求伪造登录用户变量
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("mblogin3", LOGIN_MYBATIS_SQL));
            login(101L, "alice", "爱丽丝", "sales");

            // 调用
            AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("mblogin3",
                    context("loginUserId", "101", "loginUsername", "alice", "loginRoleCodes", Arrays.asList("sales"))));
            // 断言：匿名值：编号、账号、昵称为 NULL，角色为空列表（if 不成立，整段不出现）；不查宿主用户
            assertEquals("select id from biz_order where owner_id = NULL and owner = NULL and owner_name = NULL",
                    executedSql.get(0).replaceAll("\\s+", " ").trim());
            assertEquals(Collections.emptyList(), executedArgs.get(0));
            verify(adminUserApi, never()).getUser(anyLong());
        }

        // AF.07 数据集结果缓存

        @Resource
        private AjDataSetResultCache dataSetResultCache;
        @Resource
        private AjReportProperties ajReportProperties;

        private AjDataSetSaveReqVO cachedReq(String code, int cacheTime, AjDataSetSaveReqVO.Transform... transforms) {
            AjDataSetSaveReqVO reqVO = sqlReq(code, "select id from biz_order where status = '${status}' and owner_id = ${loginUserId}",
                    transforms);
            reqVO.setCacheTime(cacheTime);
            return reqVO;
        }

        @Test
        public void testResultCache_hitAndIsolation() {
            // mock 数据
            dataSetResultCache.invalidateAll();
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(cachedReq("cache1", 60));
            login(101L, "alice", "爱丽丝", "sales");

            // 调用：同一用户、同样的参数两次
            PageResult<JSONObject> first = dataSetService.getDataSetDataPage("cache1", context("status", "A"));
            first.getList().get(0).put("id", 999); // 调用方改动返回的行
            PageResult<JSONObject> second = dataSetService.getDataSetDataPage("cache1", context("status", "A"));
            // 断言：第二次命中，不执行 SQL；返回副本，调用方的改动不影响缓存
            assertEquals(1, executedSql.size());
            assertEquals(1, second.getList().get(0).getIntValue("id"));

            // 调用：参数不同、分页不同、用户不同、同一用户角色变化
            dataSetService.getDataSetDataPage("cache1", context("status", "B"));
            dataSetService.getDataSetDataPage("cache1", context("status", "A", "pageNo", 1, "pageSize", 10));
            dataSetService.getDataSetDataPage("cache1", context("status", "A", "pageNo", 2, "pageSize", 10));
            login(102L, "bob", "鲍勃", "sales");
            dataSetService.getDataSetDataPage("cache1", context("status", "A"));
            login(101L, "alice", "爱丽丝", "sales", "finance");
            dataSetService.getDataSetDataPage("cache1", context("status", "A"));
            // 断言：每次都执行（分页各有 count 与数据两条），各自的身份绑定进 SQL
            assertEquals(1 + 1 + 2 + 2 + 1 + 1, executedSql.size());
            assertEquals(Arrays.asList("A", 102L), executedArgs.get(6));

            // 调用：再取一次 bob 的、分页第 2 页：都命中
            login(102L, "bob", "鲍勃", "sales");
            dataSetService.getDataSetDataPage("cache1", context("status", "A"));
            login(101L, "alice", "爱丽丝", "sales");
            PageResult<JSONObject> page2 = dataSetService.getDataSetDataPage("cache1", context("status", "A", "pageNo", 2, "pageSize", 10));
            assertEquals(8, executedSql.size());
            assertEquals(12L, page2.getTotal());
        }

        @Test
        public void testResultCache_invalidatedByDataSetAndDataSourceChange() {
            // mock 数据
            dataSetResultCache.invalidateAll();
            useSource("mysql", "jdbc:mysql://h:3306/d");
            Long id = create(cachedReq("cache2", 60));
            login(101L, "alice", "爱丽丝");
            dataSetService.getDataSetDataPage("cache2", context("status", "A"));

            // 调用：修改数据集（只改名称，版本号递增）
            AjDataSetSaveReqVO update = BeanUtils.toBean(
                    dataSetService.getDataSetDetail(id), AjDataSetSaveReqVO.class).setName("改名");
            dataSetService.updateDataSet(update);
            dataSetService.getDataSetDataPage("cache2", context("status", "A"));
            // 断言：重新执行
            assertEquals(2, executedSql.size());

            // 调用：数据源版本变化（其它节点改了数据源，本节点没有收到释放）
            AjDataSourceDO source = dataSourceService.getRequiredDataSourceByCode("ds1");
            source.setVersion(5);
            dataSetService.getDataSetDataPage("cache2", context("status", "A"));
            dataSetService.getDataSetDataPage("cache2", context("status", "A"));
            // 断言：版本变化后执行一次，之后命中
            assertEquals(3, executedSql.size());
        }

        @Test
        public void testResultCache_bypass() {
            // mock 数据：缓存 0、含脚本的、未登录、匿名分享
            dataSetResultCache.invalidateAll();
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(cachedReq("cache3", 0));
            create(cachedReq("cache4", 60, transform("after", "js", "function dataTransform(data) { return data; }")));
            create(cachedReq("cache5", 60));

            // 调用：每种各两次
            login(101L, "alice", "爱丽丝");
            for (int i = 0; i < 2; i++) {
                dataSetService.getDataSetDataPage("cache3", context("status", "A"));
                dataSetService.getDataSetDataPage("cache4", context("status", "A"));
                AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("cache5", context("status", "A")));
            }
            SecurityContextHolder.clearContext();
            dataSetService.getDataSetDataPage("cache5", context("status", "A"));
            dataSetService.getDataSetDataPage("cache5", context("status", "A"));
            // 断言：都不走缓存；匿名分享的结果也没有被登录用户的取数复用
            assertEquals(8, executedSql.size());
            assertEquals(0, dataSetResultCache.size());
            login(101L, "alice", "爱丽丝");
            dataSetService.getDataSetDataPage("cache5", context("status", "A"));
            assertEquals(Arrays.asList("A", 101L), executedArgs.get(8));
        }

        @Test
        public void testResultCache_ttlAndGlobalSwitch() throws InterruptedException {
            // mock 数据
            dataSetResultCache.invalidateAll();
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(cachedReq("cache6", 1));
            login(101L, "alice", "爱丽丝");

            // 调用：1 秒内命中，过期后重新执行
            dataSetService.getDataSetDataPage("cache6", context("status", "A"));
            dataSetService.getDataSetDataPage("cache6", context("status", "A"));
            assertEquals(1, executedSql.size());
            Thread.sleep(1100);
            dataSetService.getDataSetDataPage("cache6", context("status", "A"));
            assertEquals(2, executedSql.size());

            // 调用：全局上限为 0 时关闭
            int old = ajReportProperties.getCache().getMaxTtlSeconds();
            ajReportProperties.getCache().setMaxTtlSeconds(0);
            try {
                dataSetService.getDataSetDataPage("cache6", context("status", "A"));
                dataSetService.getDataSetDataPage("cache6", context("status", "A"));
            } finally {
                ajReportProperties.getCache().setMaxTtlSeconds(old);
            }
            assertEquals(4, executedSql.size());
        }

        @Test
        public void testResultCache_dataSourceTypeDisabledInDict() {
            // mock 数据：同一数据集、同一用户、同样的参数，即同一个缓存键
            dataSetResultCache.invalidateAll();
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(cachedReq("cache10", 60));
            login(101L, "alice", "爱丽丝");
            dataSetService.getDataSetDataPage("cache10", context("status", "A"));
            assertEquals(1, executedSql.size());

            // 调用：数据源自身关闭（status）：按已有规则继续为已绑定的数据集取数，命中缓存
            dataSourceService.getRequiredDataSourceByCode("ds1").setStatus(CommonStatusEnum.DISABLE.getStatus());
            dataSetService.getDataSetDataPage("cache10", context("status", "A"));
            assertEquals(1, executedSql.size());

            // 调用：宿主字典停用 mysql 类型：命中前同样校验，已缓存的结果不返回，与不缓存时的错误码相同
            doThrow(exception(AJ_DATA_SOURCE_TYPE_DISABLED, "mysql")).when(dataSourceService).validateDataSourceQueryable(any());
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("cache10", context("status", "A")),
                    AJ_DATA_SOURCE_TYPE_DISABLED);
            assertEquals(1, executedSql.size());
            verify(dataSourceService, times(3)).validateDataSourceQueryable(any());

            // 调用：重新启用：TTL 内同一个键仍命中，不放宽也不延长缓存
            doReturn(AjDataSourceTypeEnum.MYSQL).when(dataSourceService).validateDataSourceQueryable(any());
            dataSetService.getDataSetDataPage("cache10", context("status", "A"));
            assertEquals(1, executedSql.size());
        }

        @Test
        public void testResultCache_savedAndValidated() {
            // 调用：保存的缓存时长，空按 0；超过上限校验不通过
            useSource("mysql", "jdbc:mysql://h:3306/d");
            Long id = create(cachedReq("cache7", 30));
            AjDataSetSaveReqVO reqVO = sqlReq("cache8", "select 1");
            Long id2 = create(reqVO);
            assertEquals(30, dataSetService.getDataSetDetail(id).getCacheTime());
            assertEquals(0, dataSetService.getDataSetDetail(id2).getCacheTime());
            AjDataSetSaveReqVO invalid = cachedReq("cache9", AjDataSetSaveReqVO.CACHE_TIME_MAX + 1);
            assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(invalid));
        }

        @Test
        public void testShareParams_onlyDeclaredAndPage() {
            // mock 数据：数据集只声明了 status；SQL 里另写了未声明的 ${region}
            useSource("mysql", "jdbc:mysql://h:3306/d");
            AjDataSetSaveReqVO reqVO = sqlReq("share1", "select id from biz_order where status = '${status}'"
                    + " and region = '${region}' order by id");
            AjDataSetSaveReqVO.Param status = new AjDataSetSaveReqVO.Param();
            status.setName("status").setRequired(false);
            reqVO.getParams().add(status);
            create(reqVO);

            // 调用：按匿名分享取数，请求带声明的参数、未声明的参数和分页参数
            AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("share1",
                    context("status", "A", "region", "east", "pageNo", "2", "pageSize", "5")));
            // 断言：只绑定声明的参数，未声明的按缺省（文本 "null"，同参数缺失）；分页照常生效（count + limit 5,5）
            assertEquals(2, executedSql.size());
            assertEquals(Arrays.asList("A", "null"), executedArgs.get(0));
            assertTrue(executedSql.get(1).endsWith("limit 5,5"), executedSql.get(1));
            assertEquals(Arrays.asList("A", "null"), executedArgs.get(1));

            // 调用
            dataSetService.getDataSetDataPage("share1", context("status", "A", "region", "east"));
            // 断言：管理后台（非分享）取数不受影响，仍接受请求里的参数
            assertEquals(Arrays.asList("A", "east"), executedArgs.get(2));
        }

        @Test
        public void testLoginParams_anonymousQuotedNullOnlyForSoleLoginPlaceholder() {
            // mock 数据：登录变量与其他文字同在一个引号里；普通参数缺失（null）
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("login6", "select id from biz_order where owner = '${loginUsername}'"
                    + " and remark like '%${loginNickname}%' and status = '${status}'"));

            // 调用
            AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("login6", context()));
            // 断言：只有完全由登录变量组成的引号写成 NULL；混写的登录变量、普通参数仍按原约定拼入文本 "null"
            assertEquals("select id from biz_order where owner = NULL and remark like ? and status = ?", executedSql.get(0));
            assertEquals(Arrays.asList("%null%", "null"), executedArgs.get(0));
        }

        @Test
        public void testLoginParams_adminUserQuotedValues() {
            // mock 数据：普通登录用户，引号里的登录变量、普通参数
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("login7", "select id from biz_order where owner = '${loginUsername}'"
                    + " and remark like '%${loginNickname}%' and status = '${status}'"));
            login(101L, "alice", "爱丽丝");

            // 调用
            dataSetService.getDataSetDataPage("login7", context("status", "A"));
            // 断言：有值时按字符串绑定，同普通参数
            assertEquals("select id from biz_order where owner = ? and remark like ? and status = ?", executedSql.get(0));
            assertEquals(Arrays.asList("alice", "%爱丽丝%", "A"), executedArgs.get(0));
        }

        @Test
        public void testLoginParams_previewUsesCurrentUser() {
            // mock 数据
            useSource("mysql", "jdbc:mysql://h:3306/d");
            login(101L, "alice", "爱丽丝", "report_viewer");
            grantPermissions(PermissionConstants.AJ_DATA_SET_UPDATE);
            AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
            reqVO.setType("sql").setSourceCode("ds1").setQuery("select id from biz_order where owner_id = ${loginUserId}");

            // 调用
            dataSetService.testDataSet(reqVO);
            // 断言：测试预览与正式取数同一条路径
            assertEquals(Collections.singletonList(101L), executedArgs.get(0));
        }

        // PRO.04 分页

        @Test
        public void testPage_postgresql() {
            // mock 数据
            useSource("postgresql", "jdbc:postgresql://h:5432/d");
            create(sqlReq("page1", "select id from biz_order where status = '${status}' -- 注释"));

            // 调用：第 3 页、第 1 页
            assertEquals(12L, dataSetService.getDataSetDataPage("page1", context("status", "A", "pageNo", "3", "pageSize", "5")).getTotal());
            dataSetService.getDataSetDataPage("page1", context("status", "A", "pageNo", "1", "pageSize", "5"));
            // 断言：count 子查询；LIMIT ? OFFSET ? 先条数后偏移量，追加在模板的绑定值之后；行注释不吞掉分页
            assertEquals("select count(1) as count from (select id from biz_order where status = ? -- 注释\n) as gaeaExecute",
                    executedSql.get(0));
            assertEquals("select id from biz_order where status = ? -- 注释\n LIMIT ? OFFSET ?", executedSql.get(1));
            assertEquals(Arrays.asList("A", 5L, 10L), executedArgs.get(1));
            // 断言：第 1 页偏移量为 0，PostgreDialect 只追加 LIMIT ?，不带 OFFSET 及其绑定值
            assertEquals("select id from biz_order where status = ? -- 注释\n LIMIT ?", executedSql.get(3));
            assertEquals(Arrays.asList("A", 5L), executedArgs.get(3));
        }

        @Test
        public void testPage_oracle() {
            // mock 数据：只校验 SQL 和绑定顺序，未在真实 Oracle 上执行
            useSource("oracle", "jdbc:oracle:thin:@//h:1521/orcl");
            create(sqlReq("page2", "select id from biz_order where status = '${status}' order by id"));

            // 调用
            dataSetService.getDataSetDataPage("page2", context("status", "A", "pageNo", "3", "pageSize", "4"));
            // 断言：表别名前不写 as；OFFSET ? ROWS FETCH NEXT ? ROWS ONLY 先偏移量后条数
            assertEquals("select count(1) as count from (select id from biz_order where status = ? order by id\n) gaeaExecute",
                    executedSql.get(0));
            assertEquals("select id from biz_order where status = ? order by id\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", executedSql.get(1));
            assertEquals(Arrays.asList("A", 8L, 4L), executedArgs.get(1));
        }

        @Test
        public void testPage_kingbaseAndOpenGauss() {
            for (String[] source : new String[][]{{"Kingbase", "jdbc:kingbase8://h:54321/test"},
                    {"openGauss", "jdbc:opengauss://h:5432/postgres"}}) {
                // mock 数据：只校验 SQL 和绑定顺序，未在真实人大金仓、openGauss 上执行
                executedSql.clear();
                executedArgs.clear();
                useSource(source[0], source[1]);
                String code = "page_" + source[0];
                create(sqlReq(code, "select id from biz_order where status = '${status}' order by id"));

                // 调用：最后一页（共 12 行，每页 5 行，第 3 页）、第 1 页
                assertEquals(12L, dataSetService.getDataSetDataPage(code,
                        context("status", "A", "pageNo", "3", "pageSize", "5")).getTotal(), source[0]);
                dataSetService.getDataSetDataPage(code, context("status", "A", "pageNo", "1", "pageSize", "5"));
                // 断言：同 PostgreSQL：count 子查询带 as；LIMIT ? OFFSET ? 先条数后偏移量，排在模板的绑定值之后
                assertEquals("select count(1) as count from (select id from biz_order where status = ? order by id\n) as gaeaExecute",
                        executedSql.get(0), source[0]);
                assertEquals(Collections.singletonList("A"), executedArgs.get(0), source[0]);
                assertEquals("select id from biz_order where status = ? order by id\n LIMIT ? OFFSET ?", executedSql.get(1), source[0]);
                assertEquals(Arrays.asList("A", 5L, 10L), executedArgs.get(1), source[0]);
                // 断言：第 1 页偏移量为 0，只追加 LIMIT ?
                assertEquals("select id from biz_order where status = ? order by id\n LIMIT ?", executedSql.get(3), source[0]);
                assertEquals(Arrays.asList("A", 5L), executedArgs.get(3), source[0]);
            }
        }

        @Test
        public void testPage_dameng() {
            // mock 数据：只校验 SQL 和绑定顺序，未在真实达梦上执行
            useSource("dameng", "jdbc:dm://h:5236");
            create(sqlReq("page_dm", "select id from biz_order where status = '${status}' order by id"));

            // 调用：最后一页、第 1 页
            assertEquals(12L, dataSetService.getDataSetDataPage("page_dm",
                    context("status", "A", "pageNo", "3", "pageSize", "5")).getTotal());
            dataSetService.getDataSetDataPage("page_dm", context("status", "A", "pageNo", "1", "pageSize", "5"));
            // 断言：同 Oracle 12c：表别名前不写 as；count 列不起别名（按第一列读取总数）；
            // OFFSET ? ROWS FETCH NEXT ? ROWS ONLY 先偏移量后条数，不多出行号列
            assertEquals("select count(1) from (select id from biz_order where status = ? order by id\n) gaeaExecute",
                    executedSql.get(0));
            assertEquals("select id from biz_order where status = ? order by id\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                    executedSql.get(1));
            assertEquals(Arrays.asList("A", 10L, 5L), executedArgs.get(1));
            assertEquals(Arrays.asList("A", 0L, 5L), executedArgs.get(3));
        }

        @Test
        public void testPage_otherTypesStillNotSupported() {
            // mock 数据：SQL Server、人大金仓、openGauss、达梦已支持，这里用 Impala
            useSource("kudu_impala", "jdbc:impala://h:21050/ods");
            create(sqlReq("page3", "select id from biz_order"));

            // 调用，并断言异常：其余类型同源不支持分页
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("page3", context("pageNo", "1", "pageSize", "5")),
                    AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        }

        @Test
        public void testPage_sapHana() {
            // mock 数据：只校验 SQL 和绑定顺序，未在真实 SAP HANA 上执行
            useSource("sap_hana", "jdbc:sap://h:30013/?databaseName=HXE");
            create(sqlReq("page4", "select id from biz_order where status = '${status}' order by id"));

            // 调用
            assertEquals(12L, dataSetService.getDataSetDataPage("page4", context("status", "A", "pageNo", "3", "pageSize", "4")).getTotal());
            // 断言：count 列不起别名、表别名前不写 as；LIMIT ? OFFSET ? 追加在 ORDER BY 之后，先条数后偏移量
            assertEquals("select count(1) from (select id from biz_order where status = ? order by id\n) gaeaExecute",
                    executedSql.get(0));
            assertEquals("select id from biz_order where status = ? order by id\n LIMIT ? OFFSET ?", executedSql.get(1));
            assertEquals(Arrays.asList("A", 4L, 8L), executedArgs.get(1));
        }

        @Test
        public void testPage_genericJdbcWithSapUrl() {
            // mock 数据：通用 jdbc 类型填 SAP HANA 的连接串
            useSource("jdbc", " JDBC:SAP://h:30015");
            create(sqlReq("page5", "select id from biz_order order by id"));

            // 调用
            dataSetService.getDataSetDataPage("page5", context("pageNo", "1", "pageSize", "5"));
            // 断言：按 SAP HANA 分页；第 1 页只追加 LIMIT ?
            assertEquals("select count(1) from (select id from biz_order order by id\n) gaeaExecute", executedSql.get(0));
            assertEquals("select id from biz_order order by id\n LIMIT ?", executedSql.get(1));
            assertEquals(Collections.singletonList(5L), executedArgs.get(1));
        }

        @Test
        public void testPage_genericJdbcDomesticUrls() {
            // 准备参数：通用 jdbc 类型填芋道国产信创数据库文档给出的连接串（UP-F16）；只校验 SQL 和绑定顺序，真库由 QA 容器另验
            String sql = "select id from biz_order where status = ? order by id";
            String aliasCount = "select count(1) as count from (" + sql + "\n) as gaeaExecute";
            String portableCount = "select count(1) from (" + sql + "\n) gaeaExecute";
            String[][] cases = {
                    // OceanBase、TiDB、PolarDB MySQL 版、PolarDB-X：MySQL 驱动，同 MySQL 的 limit 偏移量,条数
                    {"jdbc:mysql://h:2881/test", aliasCount, sql + "\n limit 10,5", "[A]"},
                    {"JDBC:MARIADB://h:3306/test", aliasCount, sql + "\n limit 10,5", "[A]"},
                    // 瀚高、openGauss、Vastbase（p 版驱动）、PolarDB PostgreSQL 版：PostgreSQL 驱动，同 PostgreSQL
                    {" jdbc:postgresql://h:5866/highgo", aliasCount, sql + "\n LIMIT ? OFFSET ?", "[A, 5, 10]"},
                    // 瀚高、GaussDB、MogDB 的原生驱动：同 PostgreSQL
                    {"jdbc:highgo://h:5866/highgo", aliasCount, sql + "\n LIMIT ? OFFSET ?", "[A, 5, 10]"},
                    {"jdbc:gaussdb://h:8000/postgres", aliasCount, sql + "\n LIMIT ? OFFSET ?", "[A, 5, 10]"},
                    {"jdbc:opengauss://h:15432/postgres", aliasCount, sql + "\n LIMIT ? OFFSET ?", "[A, 5, 10]"},
                    // 人大金仓、达梦：同各自的专用类型
                    {"jdbc:kingbase8://h:54321/test", aliasCount, sql + "\n LIMIT ? OFFSET ?", "[A, 5, 10]"},
                    {"jdbc:dm://h:5236", portableCount, sql + "\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", "[A, 10, 5]"},
                    // 神通：limit 偏移量,条数（同 MyBatis Plus 的 DbType.OSCAR）；count 列不起别名、表别名前不写 as
                    {"jdbc:oscar://h:2003/OSRDB", portableCount, sql + "\n limit 10,5", "[A]"},
            };
            for (int i = 0; i < cases.length; i++) {
                String[] item = cases[i];
                executedSql.clear();
                executedArgs.clear();
                useSource("jdbc", item[0]);
                String code = "page_generic_" + i;
                create(sqlReq(code, "select id from biz_order where status = '${status}' order by id"));

                // 调用：第 3 页，每页 5 条
                assertEquals(12L, dataSetService.getDataSetDataPage(code,
                        context("status", "A", "pageNo", "3", "pageSize", "5")).getTotal(), item[0]);
                // 断言：count 与分页 SQL；分页的绑定值排在模板的绑定值之后
                assertEquals(item[1], executedSql.get(0), item[0]);
                assertEquals(Collections.singletonList("A"), executedArgs.get(0), item[0]);
                assertEquals(item[2], executedSql.get(1), item[0]);
                assertEquals(item[3], String.valueOf(executedArgs.get(1)), item[0]);
            }
        }

        @Test
        public void testPage_genericJdbcHive() {
            // mock 数据：通用 jdbc 类型填 Apache Hive（HiveServer2）的连接串；SQL 同 QA 容器实测（apache/hive:4.0.1）的派生表 + 顶层 ORDER BY，
            // 末尾带行注释
            useSource("jdbc", " JDBC:HIVE2://h:10000/default");
            create(sqlReq("page_hive", "select x.qa_id as qa_id from (select 1 as qa_id union all select 2 as qa_id) x"
                    + " where x.qa_id >= ${minimum} and x.name = '${name}' order by x.qa_id -- 末尾注释"));
            String bound = "select x.qa_id as qa_id from (select 1 as qa_id union all select 2 as qa_id) x"
                    + " where x.qa_id >= ? and x.name = ? order by x.qa_id -- 末尾注释";

            // 调用：第 1 页、第 3 页，每页 3 条
            assertEquals(12L, dataSetService.getDataSetDataPage("page_hive",
                    context("minimum", "2", "name", "a", "pageNo", "1", "pageSize", "3")).getTotal());
            dataSetService.getDataSetDataPage("page_hive", context("minimum", "2", "name", "a", "pageNo", "3", "pageSize", "3"));
            // 断言：count 同 MySQL，包原查询（含派生表里的 ORDER BY），绑定值同原 SQL：数字按数字、字符串按字符串
            assertEquals("select count(1) as count from (" + bound + "\n) as gaeaExecute", executedSql.get(0));
            assertEquals(Arrays.asList(2L, "a"), executedArgs.get(0));
            // 断言：LIMIT 偏移量,行数 写成非负整数常量（Hive 2.0 起支持），换行隔开不被行注释吞掉；第 1 页偏移量为 0；不增加绑定值
            assertEquals(bound + "\n limit 0,3", executedSql.get(1));
            assertEquals(Arrays.asList(2L, "a"), executedArgs.get(1));
            assertEquals(bound + "\n limit 6,3", executedSql.get(3));
            assertEquals(Arrays.asList(2L, "a"), executedArgs.get(3));
        }

        @Test
        public void testPage_genericJdbcOtherUrlsNotSupported() {
            // 准备参数：文档标明暂不支持的 PolarDB 兼容 Oracle、未适配的 Vastbase v 版与 OceanBase 原生驱动、通用类型的 SQL Server、
            // HiveServer1 的 jdbc:hive:（只认 HiveServer2 的 jdbc:hive2:）、未知连接串
            String[] urls = {"jdbc:polardb://h:1521/polardb", "jdbc:vastbase://h:5432/vastbase", "jdbc:oceanbase://h:2881/test",
                    "jdbc:sqlserver://h:1433;databaseName=d", "jdbc:impala://h:21050/ods", "jdbc:hive://h:10000/default",
                    "jdbc:unknown://h/d"};
            for (int i = 0; i < urls.length; i++) {
                executedSql.clear();
                useSource("jdbc", urls[i]);
                String code = "page_generic_other_" + i;
                create(sqlReq(code, "select id from biz_order"));

                // 调用，并断言异常：仍不支持分页，也不执行 count
                assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage(code, context("pageNo", "1", "pageSize", "5")),
                        AJ_DATA_SET_PAGE_NOT_SUPPORTED);
                // 断言
                assertTrue(executedSql.isEmpty(), urls[i]);

                // 调用
                dataSetService.getDataSetDataPage(code, context());
                // 断言：不分页时照常取数，SQL 原样执行
                assertEquals(Collections.singletonList("select id from biz_order"), executedSql, urls[i]);
            }
        }

        @Test
        public void testPage_sqlServer() {
            // mock 数据：只校验 SQL 和绑定顺序；派生表、开窗函数里也有 ORDER BY，顶层 ORDER BY 后面跟行注释
            useSource("mssqlserver", "jdbc:sqlserver://h:1433;databaseName=d");
            String sql = "select o.id, sum(o.amount) over (order by o.id) as total"
                    + " from (select top 50 id, amount, status from biz_order order by id desc) o"
                    + " where o.status = '${status}' and o.id in (${ids}) order by o.id -- 末尾注释";
            create(sqlReq("page6", sql));

            // 调用：第 3 页，每页 4 条；in 列表两个元素
            assertEquals(12L, dataSetService.getDataSetDataPage("page6",
                    context("status", "A", "ids", Arrays.asList(2, "6"), "pageNo", "3", "pageSize", "4")).getTotal());
            // 断言：count 用 COUNT_BIG，子查询末尾加 OFFSET 0 ROWS（派生表里只有 ORDER BY 不合法），绑定值同原 SQL
            String bound = "select o.id, sum(o.amount) over (order by o.id) as total"
                    + " from (select top 50 id, amount, status from biz_order order by id desc) o"
                    + " where o.status = ? and o.id in (?, ?) order by o.id -- 末尾注释";
            assertEquals("select count_big(1) as count from (" + bound + "\nOFFSET 0 ROWS\n) as gaeaExecute", executedSql.get(0));
            assertEquals(Arrays.asList("A", 2, 6L), executedArgs.get(0));
            // 断言：保留顶层 ORDER BY；OFFSET ? ROWS FETCH NEXT ? ROWS ONLY 先偏移量后条数，追加在原绑定值之后
            assertEquals(bound + "\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", executedSql.get(1));
            assertEquals(Arrays.asList("A", 2, 6L, 8L, 4L), executedArgs.get(1));

            // 调用：第 1 页，空列表
            dataSetService.getDataSetDataPage("page6",
                    context("status", "A", "ids", Collections.emptyList(), "pageNo", "1", "pageSize", "5"));
            // 断言：空列表为 in (NULL)，不占绑定值；第 1 页同样带 OFFSET ?（偏移量 0）
            String emptyBound = bound.replace("in (?, ?)", "in (NULL)");
            assertEquals("select count_big(1) as count from (" + emptyBound + "\nOFFSET 0 ROWS\n) as gaeaExecute", executedSql.get(2));
            assertEquals(Collections.singletonList("A"), executedArgs.get(2));
            assertEquals(emptyBound + "\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", executedSql.get(3));
            assertEquals(Arrays.asList("A", 0L, 5L), executedArgs.get(3));
            assertSqlServerWallAllows();
        }

        @Test
        public void testPage_sqlServerSemicolonCteAndCrComment() {
            // mock 数据：末尾分号 + 行注释；CTE 两处参数；单独 CR 结尾的行注释后的 ORDER BY；Druid 解析不了的 SQL
            useSource("mssqlserver", "jdbc:sqlserver://h:1433;databaseName=d");
            create(sqlReq("page8", "select id from biz_order where status = '${status}' order by id; -- 末尾注释"));
            create(sqlReq("page9", "with t as (select id, status from biz_order where id > ${min})\n"
                    + "select id from t where status = '${status}' order by id;"));
            create(sqlReq("page10", "select id from biz_order -- 注释\rorder by id"));
            create(sqlReq("page11", "select [x]] y] from biz_order order by 1"));

            // 调用
            Map<String, Object> page = context("status", "A", "min", 3, "pageNo", "2", "pageSize", "5");
            for (String code : Arrays.asList("page8", "page9", "page10", "page11")) {
                dataSetService.getDataSetDataPage(code, page);
            }
            // 断言：去掉末尾分号、保留之后的注释；绑定值不变
            String bound = "select id from biz_order where status = ? order by id -- 末尾注释";
            assertEquals("select count_big(1) as count from (" + bound + "\nOFFSET 0 ROWS\n) as gaeaExecute", executedSql.get(0));
            assertEquals(bound + "\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", executedSql.get(1));
            assertEquals(Arrays.asList("A", 5L, 5L), executedArgs.get(1));
            // 断言：CTE 的 WITH 子句放在 count 最前，只包主查询；分页 SQL 为原文去掉分号；绑定值先后不变
            String with = "with t as (select id, status from biz_order where id > ?)\n";
            String body = "select id from t where status = ? order by id";
            assertEquals(with + "select count_big(1) as count from (" + body + "\nOFFSET 0 ROWS\n) as gaeaExecute", executedSql.get(2));
            assertEquals(Arrays.asList(3, "A"), executedArgs.get(2));
            assertEquals(with + body + "\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", executedSql.get(3));
            assertEquals(Arrays.asList(3, "A", 5L, 5L), executedArgs.get(3));
            // 断言：CR 结尾的行注释不吞掉 ORDER BY，照常分页
            assertEquals("select id from biz_order -- 注释\rorder by id\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", executedSql.get(5));
            // 断言：Druid 解析不了时按原 SQL 分页，交给 WallFilter、数据库报错
            assertEquals("select count_big(1) as count from (select [x]] y] from biz_order order by 1\nOFFSET 0 ROWS\n) as gaeaExecute",
                    executedSql.get(6));
            assertSqlServerWallAllows(0, 1, 2, 3, 4, 5);
        }

        /**
         * 断言：执行的 SQL 都能通过 SQL Server 方言默认配置的 WallFilter（同 AjJdbcManager 的 wall 过滤器）；
         * 每条新建：它按参数化后的 SQL 缓存结论
         *
         * @param indexes 要检查的 SQL 下标；不传时检查全部
         */
        private void assertSqlServerWallAllows(int... indexes) {
            List<String> sqls = new ArrayList<>();
            if (indexes.length == 0) {
                sqls.addAll(executedSql);
            }
            for (int index : indexes) {
                sqls.add(executedSql.get(index));
            }
            for (String sql : sqls) {
                assertEquals(Collections.emptyList(), new SQLServerWallProvider().check(sql).getViolations(), sql);
            }
        }

        @Test
        public void testPage_sqlServerRequiresTopLevelOrderBy() {
            // mock 数据：没有顶层 ORDER BY 的写法——ORDER BY 只在派生表、开窗函数、字符串、注释、标识符里
            useSource("mssqlserver", "jdbc:sqlserver://h:1433;databaseName=d");
            List<String> sqls = Arrays.asList(
                    "select id from biz_order where status = '${status}'",
                    "select o.id from (select top 5 id from biz_order order by id) o",
                    "select id, sum(amount) over (partition by status order by id) as total from biz_order",
                    "select id from biz_order where remark <> 'order by id' -- order by id",
                    "select id as [order by] from biz_order /* order by id */",
                    "select id from biz_order where 'ORDER BY' = 'ORDER BY'");
            for (int i = 0; i < sqls.size(); i++) {
                create(sqlReq("page7_" + i, sqls.get(i)));
            }

            // 调用，并断言异常：分页前报错，不执行 count、不补伪排序
            for (int i = 0; i < sqls.size(); i++) {
                String code = "page7_" + i;
                assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage(code,
                        context("status", "A", "pageNo", "1", "pageSize", "5")), AJ_DATA_SET_PAGE_ORDER_REQUIRED);
            }
            assertEquals(Collections.emptyList(), executedSql);

            // 调用
            dataSetService.getDataSetDataPage("page7_0", context("status", "A"));
            // 断言：不分页时照常执行原 SQL
            assertEquals(Collections.singletonList("select id from biz_order where status = ?"), executedSql);
        }

        @Test
        public void testPage_sqlServerTopAndOffset() {
            // mock 数据：顶层 TOP 带参数、已自带 OFFSET FETCH、CTE 主查询 TOP 且末尾分号（SQL Server 不允许 TOP 与 OFFSET 同层，错误 10741）
            useSource("mssqlserver", "jdbc:sqlserver://h:1433;databaseName=d");
            create(sqlReq("page12", "select top (${n}) id, amount from biz_order where status = '${status}' order by id desc"));
            create(sqlReq("page13", "select id from biz_order order by id offset 10 rows fetch next 20 rows only"));
            create(sqlReq("page14", "with t as (select id from biz_order where id > ${min})\nselect top 10 id from t order by 1;"));

            // 调用：第 2 页，每页 5 条
            Map<String, Object> page = context("n", 20, "status", "A", "min", 3, "pageNo", "2", "pageSize", "5");
            for (String code : Arrays.asList("page12", "page13", "page14")) {
                assertEquals(12L, dataSetService.getDataSetDataPage(code, page).getTotal());
            }
            // 断言：count 直接包原查询，不追加 OFFSET 0 ROWS；总数即 TOP 限定后的行数
            String bound = "select top (?) id, amount from biz_order where status = ? order by id desc";
            assertEquals("select count_big(1) as count from (" + bound + "\n) as gaeaExecute", executedSql.get(0));
            assertEquals(Arrays.asList(20, "A"), executedArgs.get(0));
            // 断言：包一层派生表，TOP、ORDER BY 原样保留在里面，外层按同一顺序分页；绑定值原查询在前、分页在后
            assertEquals("select * from (" + bound + "\n) as gaeaPage order by [id] DESC\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                    executedSql.get(1));
            assertEquals(Arrays.asList(20, "A", 5L, 5L), executedArgs.get(1));
            // 断言：已自带 OFFSET FETCH 时同样包一层，在原窗口里分页
            String offsetSql = "select id from biz_order order by id offset 10 rows fetch next 20 rows only";
            assertEquals("select count_big(1) as count from (" + offsetSql + "\n) as gaeaExecute", executedSql.get(2));
            assertEquals("select * from (" + offsetSql + "\n) as gaeaPage order by [id]\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                    executedSql.get(3));
            // 断言：CTE 的 WITH 子句在最前，只包主查询；去掉末尾分号；序号排序原样
            String with = "with t as (select id from biz_order where id > ?)\n";
            String body = "select top 10 id from t order by 1";
            assertEquals(with + "select count_big(1) as count from (" + body + "\n) as gaeaExecute", executedSql.get(4));
            assertEquals(with + "select * from (" + body + "\n) as gaeaPage order by 1\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                    executedSql.get(5));
            assertEquals(Arrays.asList(3, 5L, 5L), executedArgs.get(5));
            assertSqlServerWallAllows();
        }

        @Test
        public void testPage_sqlServerTopOrderNotColumn() {
            // mock 数据：顶层 TOP，排序项不在结果里，外层无法按同一顺序分页
            useSource("mssqlserver", "jdbc:sqlserver://h:1433;databaseName=d");
            create(sqlReq("page15", "select top 50 id from biz_order order by amount desc"));

            // 调用，并断言异常：分页前报错，不执行 count、不猜排序
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("page15",
                    context("pageNo", "1", "pageSize", "5")), AJ_DATA_SET_PAGE_ORDER_NOT_COLUMN);
            // 断言
            assertEquals(Collections.emptyList(), executedSql);

            // 调用
            dataSetService.getDataSetDataPage("page15", context());
            // 断言：不分页时照常执行原 SQL
            assertEquals(Collections.singletonList("select top 50 id from biz_order order by amount desc"), executedSql);

            // 调用，并断言异常：排序与结果列的表达式写法相同，但各自绑定参数（值可能不同），不当作同一列
            executedSql.clear();
            create(sqlReq("page16", "select top (3) id * ${displayScale} as item_id from biz_order order by id * ${sortScale} desc"));
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("page16",
                    context("displayScale", 1, "sortScale", -1, "pageNo", "1", "pageSize", "1")), AJ_DATA_SET_PAGE_ORDER_NOT_COLUMN);
            // 断言
            assertEquals(Collections.emptyList(), executedSql);
        }

        @Test
        public void testPage_sqlServerTopOrderCaseByCollation() {
            // mock 数据：顶层 TOP，投影别名 QA_ID、排序写成 qa_id（仅大小写不同）
            useSource("mssqlserver", "jdbc:sqlserver://h:1433;databaseName=d");
            String bound = "select top (7) id as QA_ID from biz_order where id >= ? order by qa_id";
            create(sqlReq("page17", "select top (7) id as QA_ID from biz_order where id >= ${minimum} order by qa_id"));
            Map<String, Object> page = context("minimum", 2, "pageNo", "2", "pageSize", "3");

            // 调用：库不区分大小写（如 Chinese_PRC_CI_AS，ComparisonStyle 为 196609，第 1 位为 1）
            mockCollationQuery(196609);
            assertEquals(12L, dataSetService.getDataSetDataPage("page17", page).getTotal());
            // 断言：先查一次库的排序规则，再按投影里的写法 [QA_ID] 在外层分页；绑定值不变
            assertEquals(AjJdbcManager.SQL_SERVER_CASE_INSENSITIVE_SQL, executedSql.get(0));
            assertEquals(Collections.emptyList(), executedArgs.get(0));
            assertEquals("select count_big(1) as count from (" + bound + "\n) as gaeaExecute", executedSql.get(1));
            assertEquals("select * from (" + bound + "\n) as gaeaPage order by [QA_ID]\n OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                    executedSql.get(2));
            assertEquals(Arrays.asList(2, 3L, 3L), executedArgs.get(2));
            assertSqlServerWallAllows();

            // 调用，并断言异常：库区分大小写（如 Chinese_PRC_CS_AS，196608）或查不到（null）时 qa_id 可能是另一列，
            // 照旧报错，只查了排序规则、不执行 count
            for (Integer style : Arrays.asList(196608, null)) {
                executedSql.clear();
                executedArgs.clear();
                mockCollationQuery(style);
                assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("page17", page), AJ_DATA_SET_PAGE_ORDER_NOT_COLUMN);
                assertEquals(Collections.singletonList(AjJdbcManager.SQL_SERVER_CASE_INSENSITIVE_SQL), executedSql);
            }

            // 准备参数
            executedSql.clear();
            create(sqlReq("page18", "select top (7) id as QA_ID from biz_order order by QA_ID"));

            // 调用：写法完全相同时直接对应，不查排序规则
            dataSetService.getDataSetDataPage("page18", context("pageNo", "1", "pageSize", "3"));
            // 断言
            assertFalse(executedSql.contains(AjJdbcManager.SQL_SERVER_CASE_INSENSITIVE_SQL));
        }

        /**
         * 在 {@link #useSource} 的基础上，查 SQL Server 排序规则的固定查询返回 style（ComparisonStyle）
         */
        private void mockCollationQuery(Integer style) {
            when(jdbcManager.query(any(), any(), any(BoundSql.class), any())).thenAnswer(invocation -> {
                BoundSql boundSql = invocation.getArgument(2);
                executedSql.add(boundSql.getSql());
                executedArgs.add(AjSqlTemplate.getArgs(boundSql));
                JSONObject row = new JSONObject();
                if (AjJdbcManager.SQL_SERVER_CASE_INSENSITIVE_SQL.equals(boundSql.getSql())) {
                    row.put("style", style);
                } else if (boundSql.getSql().contains("select count_big(1) as count from (")) {
                    row.put("count", 12);
                } else {
                    row.put("id", 1);
                }
                return new ArrayList<>(Collections.singletonList(row));
            });
        }

        @Test
        public void testExecute_mongodb_dispatchWithTypedParamsAndPage() {
            // mock 数据：MongoDB 数据源 ds2，执行器返回一行、总数 7
            AjDataSourceDO source = new AjDataSourceDO().setCode("ds2").setName("文档库").setType("mongodb")
                    .setConfig("{\"connectUrl\":\" mongodb://h:27017 \",\"database\":\"report\",\"username\":\"\",\"password\":\"\"}");
            source.setId(2L);
            when(dataSourceService.getRequiredDataSourceByCode("ds2")).thenReturn(source);
            JSONObject row = new JSONObject();
            row.put("name", "a");
            when(mongoExecutor.query(any(AjMongoConnectionConfig.class), anyString(), any(), any()))
                    .thenReturn(new PageResult<>(new ArrayList<>(Collections.singletonList(row)), 7L));
            login(101L, "alice", "爱丽丝");
            String query = "{\"collection\":\"orders\",\"filter\":{\"status\":\"${status}\"}}";
            AjDataSetSaveReqVO reqVO = sqlReq("mongo1", query);
            reqVO.setSourceCode("ds2");
            create(reqVO);

            // 调用
            PageResult<JSONObject> result = dataSetService.getDataSetDataPage("mongo1", context("status", 2, "pageNo", "2", "pageSize", "5"));
            // 断言：已保存的连接配置（去首尾空白）、查询配置原样交给执行器，参数保持类型、不写入登录用户变量；分页参数解析后传入；不经过 JDBC
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
            ArgumentCaptor<PageParam> page = ArgumentCaptor.forClass(PageParam.class);
            ArgumentCaptor<AjMongoConnectionConfig> config = ArgumentCaptor.forClass(AjMongoConnectionConfig.class);
            verify(mongoExecutor).query(config.capture(), eq(query), params.capture(), page.capture());
            assertEquals("mongodb://h:27017", config.getValue().getConnectUrl());
            assertEquals("report", config.getValue().getDatabase());
            assertEquals(2, params.getValue().get("status"));
            assertFalse(params.getValue().containsKey("loginUserId"));
            assertEquals(2, page.getValue().getPageNo());
            assertEquals(5, page.getValue().getPageSize());
            assertEquals(7L, result.getTotal());
            assertEquals("a", result.getList().get(0).getString("name"));
            verifyNoInteractions(jdbcManager, redisExecutor);
        }

        @Test
        public void testExecute_redis_dispatchWithoutPage() {
            // mock 数据：Redis 数据源 ds3
            AjDataSourceDO source = new AjDataSourceDO().setCode("ds3").setName("缓存").setType("redis")
                    .setConfig("{\"host\":\"h\",\"port\":\"6379\",\"database\":\"\",\"username\":\"\",\"password\":\"\",\"ssl\":\"\"}");
            source.setId(3L);
            when(dataSourceService.getRequiredDataSourceByCode("ds3")).thenReturn(source);
            when(redisExecutor.query(any(AjRedisConnectionConfig.class), anyString(), any(), any())).thenReturn(new PageResult<>(new ArrayList<>(), 0L));
            String query = "{\"dataType\":\"hash\",\"key\":\"report:${month}\"}";
            AjDataSetSaveReqVO reqVO = sqlReq("redis1", query);
            reqVO.setSourceCode("ds3");
            create(reqVO);

            // 调用
            dataSetService.getDataSetDataPage("redis1", context("month", "2026-11"));
            // 断言：已保存的连接配置按 Redis 的规则解析（库编号为空时为 0）；不带分页参数时 page 为 null
            verify(redisExecutor).query(argThat((AjRedisConnectionConfig config) -> "h".equals(config.getHost())
                            && config.getPort() == 6379 && config.getDatabase() == 0 && !config.getSsl()),
                    eq(query), argThat(map -> "2026-11".equals(map.get("month"))), isNull());
            verifyNoInteractions(jdbcManager, mongoExecutor);
        }

        // UP-F15 动态 SQL

        @Test
        public void testDynamicSql_beforeTransformLoginRolesAndPostgresqlPage() {
            // mock 数据：前置处理把查询词拆成列表；循环关键字、登录用户的角色标识
            useSource("postgresql", "jdbc:postgresql://h:5432/d");
            login(101L, "alice", "爱丽丝", "r2", "r1");
            create(sqlReq("dyn2", "--#dynamic\n"
                            + "select id from biz_order where 1 = 1\n"
                            + "--#if kws\n"
                            + "and (\n"
                            + "  --#for kw in kws join or\n"
                            + "  name like '%${kw}%'\n"
                            + "  --#end\n"
                            + ")\n"
                            + "--#end\n"
                            + "--#if loginRoleCodes\n"
                            + "and role in (${loginRoleCodes})\n"
                            + "--#end\n"
                            + "order by id",
                    transform("before", "js", "function dataTransform(data) { data[0].kws = String(data[0].q).split(' '); return data; }")));

            // 调用：第 2 页、每页 5 条
            PageResult<JSONObject> result = dataSetService.getDataSetDataPage("dyn2", context("q", "b a", "pageNo", "2", "pageSize", "5"));
            // 断言：前置处理生成的列表按顺序重复；角色按服务端参数绑定；count 与当页同一段 SQL，分页的绑定值追加在后
            assertEquals(12L, result.getTotal());
            String body = "select id from biz_order where 1 = 1\nand (\n  name like ?\n or name like ?\n)\n"
                    + "and role in (?, ?)\norder by id";
            assertEquals("select count(1) as count from (" + body + "\n) as gaeaExecute", executedSql.get(0));
            assertEquals(Arrays.asList("%b%", "%a%", "r1", "r2"), executedArgs.get(0));
            assertEquals(body + "\n LIMIT ? OFFSET ?", executedSql.get(1));
            assertEquals(Arrays.asList("%b%", "%a%", "r1", "r2", 5L, 5L), executedArgs.get(1));
        }

        @Test
        public void testDynamicSql_shareOnlyDeclaredParams() {
            // mock 数据：数据集只声明了 status；SQL 里另按未声明的 region 判断
            useSource("mysql", "jdbc:mysql://h:3306/d");
            AjDataSetSaveReqVO reqVO = sqlReq("dyn3", "--#dynamic\n"
                    + "select id from biz_order where 1 = 1\n"
                    + "--#if status\n"
                    + "and status = '${status}'\n"
                    + "--#end\n"
                    + "--#if region\n"
                    + "and region = '${region}'\n"
                    + "--#end");
            AjDataSetSaveReqVO.Param status = new AjDataSetSaveReqVO.Param();
            status.setName("status").setRequired(false);
            reqVO.getParams().add(status);
            create(reqVO);

            // 调用：匿名分享、管理后台各取一次，请求都带 region
            AjShareSecurityUtils.executeAsShare(() -> dataSetService.getDataSetDataPage("dyn3", context("status", "A", "region", "east")));
            dataSetService.getDataSetDataPage("dyn3", context("status", "A", "region", "east"));
            // 断言：匿名分享丢弃未声明的参数，region 的分支不保留；管理后台照常
            assertEquals("select id from biz_order where 1 = 1\nand status = ?\n", executedSql.get(0));
            assertEquals(Collections.singletonList("A"), executedArgs.get(0));
            assertEquals("select id from biz_order where 1 = 1\nand status = ?\nand region = ?\n", executedSql.get(1));
            assertEquals(Arrays.asList("A", "east"), executedArgs.get(1));
        }

        @Test
        public void testDynamicSql_invalidDirective() {
            // mock 数据
            useSource("mysql", "jdbc:mysql://h:3306/d");
            create(sqlReq("dyn4", "--#dynamic\nselect id from biz_order\n--#if status\nwhere status = '${status}'"));

            // 调用，并断言异常：没有 --#end，不执行查询
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("dyn4", context("status", "A")),
                    AJ_DATA_SET_SQL_DYNAMIC_INVALID);
            // 断言
            assertTrue(executedSql.isEmpty());
        }

    }

    /**
     * 真实 {@link AjJdbcManager} 连接真实 MySQL：
     * sql.read-only 拒绝写入、连接 autoCommit/readOnly 复原、max-rows 的 MySQL 分支（SQL_SELECT_LIMIT 复原）、MySQL 分页、
     * 数据集定义导出导入往返后在 MySQL 上分页、参数绑定、SQL 片段
     *
     * 需要显式提供一个可随意读写的 MySQL 库，否则只跳过这一组（不使用 H2 冒充）：
     * AJ_IT_MYSQL_URL（如 jdbc:mysql://127.0.0.1:13416/aj_it?useSSL=false&amp;allowPublicKeyRetrieval=true）、AJ_IT_MYSQL_USER、AJ_IT_MYSQL_PASSWORD。
     * 这里断言真实 AjJdbcManager 的 Druid 连接池（按数据源编号缓存、建池时读取 read-only、物理连接的 autoCommit/readOnly
     * 与 SQL_SELECT_LIMIT 复原、建连次数），每个用例在外部库建表、建存储过程并在结束后移除连接池；
     * 外层用例的 JDBC 执行是转给内存 H2 的 Mock，这一组按 OVERRIDE 独立装配 Spring 上下文，互不影响
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @EnabledIfEnvironmentVariable(named = "AJ_IT_MYSQL_URL", matches = "jdbc:mysql:.+")
    @Import({AjDataSetServiceImpl.class, AjDataSetResultCache.class, AjJdbcManager.class, AjScriptExecutor.class, AjDataSetServiceImplTest.TestConfig.class})
    class MysqlIntegrationTest extends BaseDbUnitTest {

        /**
         * MySQL 地址，从环境变量读取
         */
        private final String url = System.getenv("AJ_IT_MYSQL_URL");
        /**
         * MySQL 用户名，从环境变量读取
         */
        private final String user = System.getenv("AJ_IT_MYSQL_USER");
        /**
         * MySQL 密码，从环境变量读取
         */
        private final String password = System.getenv("AJ_IT_MYSQL_PASSWORD");
        /**
         * 数据源编码
         */
        private static final String SOURCE_CODE = "mysql_it";
        /**
         * MySQL SQL_SELECT_LIMIT 的默认值（不限制）
         */
        private static final String SELECT_LIMIT_DEFAULT = "18446744073709551615";

        @Resource
        private AjDataSetServiceImpl dataSetService;
        @Resource
        private AjJdbcManager jdbcManager;
        @Resource
        private AjReportProperties properties;

        @MockitoBean
        private AjDataSourceService dataSourceService;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private PermissionApi permissionApi;

        /**
         * 数据源编号
         */
        private Long sourceId;

        @BeforeEach
        public void setUp() throws SQLException {
            AjReportProperties defaults = new AjReportProperties();
            properties.getSql().setReadOnly(defaults.getSql().isReadOnly());
            properties.getSql().setMaxRows(defaults.getSql().getMaxRows());
            properties.getSql().setQueryTimeoutSeconds(defaults.getSql().getQueryTimeoutSeconds());
            try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
                statement.execute("DROP PROCEDURE IF EXISTS aj_it_write");
                statement.execute("DROP TABLE IF EXISTS aj_it_order");
                statement.execute("CREATE TABLE aj_it_order (id int primary key auto_increment, status varchar(10), name varchar(50))");
                for (int i = 1; i <= 12; i++) {
                    statement.execute("INSERT INTO aj_it_order (id, status, name) VALUES (" + i + ", '" + (i % 3 == 0 ? "B" : "A") + "', 'n" + i + "')");
                }
                // 存储过程里写入再查询：经 executeQuery 执行（驱动对 INSERT 直接 executeQuery 会在客户端拒绝）
                statement.execute("CREATE PROCEDURE aj_it_write() BEGIN INSERT INTO aj_it_order (status, name) VALUES ('W', 'written');"
                        + " SELECT COUNT(*) AS cnt FROM aj_it_order; END");
            }
            sourceId = MYSQL_IT_SOURCE_ID.incrementAndGet();
            JSONObject config = new JSONObject();
            config.put("driverName", "com.mysql.cj.jdbc.Driver");
            config.put("jdbcUrl", url);
            config.put("username", user);
            config.put("password", password);
            AjDataSourceDO source = new AjDataSourceDO().setCode(SOURCE_CODE).setName("MySQL 集成测试").setType("mysql")
                    .setConfig(config.toJSONString());
            source.setId(sourceId);
            when(dataSourceService.getRequiredDataSourceByCode(SOURCE_CODE)).thenReturn(source);
            // 取数交给真实的 AjJdbcManager
            AjDataSourceQueryTestUtils.routeQuery(dataSourceService, jdbcManager);
        }

        @AfterEach
        public void tearDown() throws SQLException {
            jdbcManager.removePool(sourceId);
            try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
                statement.execute("DROP PROCEDURE IF EXISTS aj_it_write");
                statement.execute("DROP TABLE IF EXISTS aj_it_order");
            }
        }

        @Test
        public void testWrite_defaultConfigCommitsLikeAj() throws SQLException {
            // 同源：默认不设只读，写入会提交
            // mock 数据：创建执行存储过程的数据集（写入后查询）
            createDataSet("w_default", "CALL aj_it_write()");

            // 调用
            PageResult<JSONObject> result = dataSetService.getDataSetDataPage("w_default", new HashMap<>());
            // 断言：写入已提交（13 行），连接归还后 autoCommit 复原、不是只读
            assertEquals(13, result.getList().get(0).getIntValue("cnt"));
            assertEquals(13, countRows());
            assertPooledConnectionState(false);
        }

        @Test
        public void testReadOnly_writeRejectedAndConnectionRestored() throws SQLException {
            // 准备参数：开启 sql.read-only
            properties.getSql().setReadOnly(true);
            // mock 数据：存储过程写入、直接 INSERT、只读查询三个数据集
            createDataSet("w_ro", "CALL aj_it_write()");
            createDataSet("w_ro_insert", "INSERT INTO aj_it_order (status, name) VALUES ('W', 'direct')");
            createDataSet("r_ro", "select count(*) as cnt from aj_it_order");

            // 调用，并断言异常
            // 只读事务内写入：MySQL 1792 Cannot execute statement in a READ ONLY transaction
            ServiceException ex = assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("w_ro", new HashMap<>()), AJ_DATA_SOURCE_EXECUTE_FAILED);
            assertTrue(ex.getMessage().toUpperCase(Locale.ROOT).contains("READ ONLY"), ex.getMessage());
            assertEquals(12, countRows(), "写入被拒绝，没有数据变化");
            // 直接的写语句同样不会生效
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("w_ro_insert", new HashMap<>()), AJ_DATA_SOURCE_EXECUTE_FAILED);
            assertEquals(12, countRows());
            // 失败后连接归还：autoCommit 复原为 true，只读保持连接池默认值；同一连接池继续可查询
            assertPooledConnectionState(true);
            assertEquals(12, dataSetService.getDataSetDataPage("r_ro", new HashMap<>()).getList().get(0).getIntValue("cnt"));
            assertPooledConnectionState(true);
            // 连接池初始化时建立 50 个连接（同 AJ-Report 的 initial-size），之后没有新建；Druid 后进先出，顺序查询复用同一个物理连接
            assertEquals(50, pool().getCreateCount(), "全程没有新建物理连接");
        }

        @Test
        public void testMaxRows_mysqlSelectLimitRestored() throws SQLException {
            // 准备参数：sql.max-rows 设为 3
            properties.getSql().setMaxRows(3);
            // mock 数据：查全表（12 行）和只查 3 行的两个数据集
            createDataSet("all_rows", "select id from aj_it_order order by id");
            createDataSet("three_rows", "select id from aj_it_order where id <= 3 order by id");

            // 调用，并断言异常：超过上限抛异常，刚好 3 行正常返回
            assertServiceExceptionCode(() -> dataSetService.getDataSetDataPage("all_rows", new HashMap<>()), AJ_DATA_SOURCE_ROWS_EXCEED);
            // 断言
            assertEquals(3, dataSetService.getDataSetDataPage("three_rows", new HashMap<>()).getList().size());
            // 驱动的 setMaxRows 通过 SQL_SELECT_LIMIT 实现：归还前已复原
            assertEquals(SELECT_LIMIT_DEFAULT, pooledSelectLimit());

            // 准备参数：关闭限制后，同一个物理连接查询返回全部数据（未复原时只会返回 4 行）
            properties.getSql().setMaxRows(0);

            // 调用
            int size2 = dataSetService.getDataSetDataPage("all_rows", new HashMap<>()).getList().size();
            // 断言
            assertEquals(12, size2);
            // 连接池初始化时建立 50 个连接（同 AJ-Report 的 initial-size），之后没有新建；Druid 后进先出，顺序查询复用同一个物理连接
            assertEquals(50, pool().getCreateCount(), "全程没有新建物理连接");
        }

        @Test
        public void testPaging_mysql() {
            // mock 数据：创建带 status 占位符的数据集
            createDataSet("paged", "select id, status from aj_it_order where status = '${status}' order by id");
            // 准备参数：status=A，第 2 页，每页 3 条
            Map<String, Object> context = new HashMap<>();
            context.put("status", "A");
            context.put("pageNo", 2);
            context.put("pageSize", 3);

            // 调用
            PageResult<JSONObject> result = dataSetService.getDataSetDataPage("paged", context);
            // 断言：满足条件共 8 行，当页 3 行
            assertEquals(8L, result.getTotal());
            List<JSONObject> rows = result.getList();
            assertEquals(3, rows.size());
            assertEquals(5, rows.get(0).getIntValue("id")); // A：1、2、4、5、7、8、10、11
            assertEquals(8, rows.get(2).getIntValue("id"));
        }

        @Test
        public void testDefinitionRoundTrip_pagingOnMysql() {
            // 新键名的定义导出、删除、再导入后，按 pageNo、pageSize 在真实 MySQL 上分页取数
            // mock 数据：创建带 status、pageNo、pageSize 三个参数的关闭状态数据集
            AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode("rt_paged").setName("往返").setType("sql").setSourceCode(SOURCE_CODE)
                    .setQuery("select id from aj_it_order where status = '${status}' order by id")
                    .setStatus(CommonStatusEnum.DISABLE.getStatus())
                    .setParams(Arrays.asList(
                            new AjDataSetSaveReqVO.Param().setName("status").setSampleValue("A").setRequired(false),
                            new AjDataSetSaveReqVO.Param().setName("pageNo").setSampleValue("2"),
                            new AjDataSetSaveReqVO.Param().setName("pageSize").setSampleValue("3")));
            Long id = dataSetService.createDataSet(reqVO);

            // 调用：导出数据集定义
            List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Collections.singletonList("rt_paged"));
            AjDataSetDefinitionBO definition = definitions.get(0);
            // 断言：导出的定义保留参数名、顺序、必填和排序
            assertEquals("rt_paged", definition.getCode());
            assertEquals(Arrays.asList("status", "pageNo", "pageSize"), definition.getDataSetParams().stream()
                    .map(AjDataSetDefinitionBO.Param::getName).collect(Collectors.toList()));
            assertFalse(definition.getDataSetParams().get(0).getRequired());
            assertEquals(3, definition.getDataSetParams().get(2).getSort());

            // 调用：删除原数据集，再导入导出的定义
            dataSetService.deleteDataSet(id);

            dataSetService.importDataSetDefinitionList(definitions);

            // 断言：再次导出的定义与原定义一致
            assertEquals(definitions, dataSetService.exportDataSetDefinitionList(Collections.singletonList("rt_paged")));
            // 准备参数：status=A，第 2 页，每页 3 条
            Map<String, Object> context = new HashMap<>();
            context.put("status", "A");
            context.put("pageNo", 2);
            context.put("pageSize", 3);

            // 调用
            PageResult<JSONObject> result = dataSetService.getDataSetDataPage("rt_paged", context);
            // 断言：total 为 8，当页 id 为 5、7、8
            assertEquals(8L, result.getTotal());
            assertEquals(Arrays.asList(5, 7, 8), result.getList().stream().map(row -> row.getIntValue("id"))
                    .collect(Collectors.toList()));
        }

        // 参数绑定（UP-01）

        @Test
        public void testBoundParams_mysql() throws SQLException {
            // mock 数据：同原版示例 aj_report_city 的城市表，含日期时间、带单引号的名称
            try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS aj_it_city");
                statement.execute("CREATE TABLE aj_it_city (id int primary key, city_name varchar(20), nums int, create_time datetime)");
                statement.execute("INSERT INTO aj_it_city VALUES (1, '北京', 10, '2023-05-12 08:00:00'), (2, '上海', 20, '2023-05-12 23:59:59'),"
                        + " (3, '北京', 30, '2023-05-13 00:00:00'), (4, 'O''Brien', 40, '2023-05-11 10:00:00')");
            }
            try {
                // mock 数据：原版示例的日期区间、单城市；LIKE、in 列表、数字 limit
                createDataSet("city_total", "SELECT city_name,sum(nums) sum_nums FROM aj_it_city where create_time>='${startTime}'"
                        + " and create_time < '${endTime}' group by city_name");
                createDataSet("city_single", "SELECT DATE_FORMAT(create_time,'%Y-%m-%d') create_time,sum(nums) sum_nums FROM aj_it_city"
                        + " where city_name ='${city_name}' group by create_time ;");
                createDataSet("city_mix", "select id from aj_it_city where city_name like '%${k}%' or id in (${ids}) order by id limit ${n}");

                // 调用
                Map<String, Integer> sums = dataSetService.getDataSetDataPage("city_total", ctx("startTime", "2023-05-12", "endTime", "2023-05-13"))
                        .getList().stream().collect(Collectors.toMap(row -> row.getString("city_name"), row -> row.getIntValue("sum_nums")));
                // 断言：日期字符串绑定后，与原版文本替换的比较结果一致（12 日 0 点到 13 日 0 点之前）
                assertEquals(2, sums.size());
                assertEquals(10, sums.get("北京"));
                assertEquals(20, sums.get("上海"));
                // 不含参数的字符串（日期格式）原样保留；参数值含单引号、注入写法时只是一个值
                List<JSONObject> rows = dataSetService.getDataSetDataPage("city_single", ctx("city_name", "北京")).getList();
                assertEquals(Arrays.asList("2023-05-12", "2023-05-13"), rows.stream().map(row -> row.getString("create_time")).sorted()
                        .collect(Collectors.toList()));
                assertEquals(1, dataSetService.getDataSetDataPage("city_single", ctx("city_name", "O'Brien")).getList().size());
                assertTrue(dataSetService.getDataSetDataPage("city_single", ctx("city_name", "北京' or '1'='1")).getList().isEmpty());
                // LIKE、in 列表的逗号字符串、limit 的数字串
                assertEquals(Arrays.asList(1, 2), dataSetService.getDataSetDataPage("city_mix", ctx("k", "Bri", "ids", "1,2", "n", "2"))
                        .getList().stream().map(row -> row.getIntValue("id")).collect(Collectors.toList()));
                assertEquals(Arrays.asList(1, 2, 4), dataSetService.getDataSetDataPage("city_mix", ctx("k", "Bri", "ids", "1,2", "n", "9"))
                        .getList().stream().map(row -> row.getIntValue("id")).collect(Collectors.toList()));
            } finally {
                try (Connection connection = rootConnection(); Statement statement = connection.createStatement()) {
                    statement.execute("DROP TABLE IF EXISTS aj_it_city");
                }
            }
        }

        @Test
        public void testSqlFragment_mysql() {
            // mock 方法：授予脚本权限（保存带校验脚本的数据集需要）
            when(securityFrameworkService.hasPermission(PermissionConstants.AJ_DATA_SET_SCRIPT)).thenReturn(true);
            // mock 数据：同原版文档「不传参则查询全部」，参数类型声明为 sql，真实 JS 脚本按参数返回 where 条件或空串，条件里的参数再绑定；
            // 另一个数据集写法相同、类型不声明，脚本原样返回访问者的值
            String conditionScript = "function verification(data){ return data.sampleItem ? \"where status = '${status}'\" : ''; }";
            createDataSet("frag_doc", "select id from aj_it_order ${status} order by id",
                    new AjDataSetSaveReqVO.Param().setName("status").setType("sql").setSampleValue("").setValidationScript(conditionScript));
            createDataSet("frag_plain", "select id from aj_it_order where status = ${status} order by id",
                    new AjDataSetSaveReqVO.Param().setName("status").setSampleValue("")
                            .setValidationScript("function verification(data){ return data.sampleItem; }"));

            // 调用：有值时按条件查询，值含引号也只是绑定值；没有值时查询全部
            int size = dataSetService.getDataSetDataPage("frag_doc", ctx("status", "B")).getList().size();
            boolean empty = dataSetService.getDataSetDataPage("frag_doc", ctx("status", "B' or '1'='1")).getList().isEmpty();
            int size2 = dataSetService.getDataSetDataPage("frag_doc", ctx("status", "")).getList().size();
            // 断言
            assertEquals(4, size);
            assertTrue(empty);
            assertEquals(12, size2);

            // 调用：未声明 sql 类型时，脚本返回的值只是绑定值
            int size3 = dataSetService.getDataSetDataPage("frag_plain", ctx("status", "B")).getList().size();
            boolean empty2 = dataSetService.getDataSetDataPage("frag_plain", ctx("status", "'B' or 1=1")).getList().isEmpty();
            // 断言
            assertEquals(4, size3);
            assertTrue(empty2);
        }

        private Map<String, Object> ctx(Object... keyValues) {
            Map<String, Object> map = new HashMap<>();
            for (int i = 0; i < keyValues.length; i += 2) {
                map.put((String) keyValues[i], keyValues[i + 1]);
            }
            return map;
        }

        private void createDataSet(String code, String sql, AjDataSetSaveReqVO.Param... params) {
            AjDataSetSaveReqVO reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode(code).setName(code).setType("sql").setSourceCode(SOURCE_CODE).setQuery(sql)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()).setParams(Arrays.asList(params));
            dataSetService.createDataSet(reqVO);
        }

        private Connection rootConnection() throws SQLException {
            return DriverManager.getConnection(url, user, password);
        }

        private int countRows() throws SQLException {
            try (Connection connection = rootConnection(); Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("select count(*) from aj_it_order")) {
                rs.next();
                return rs.getInt(1);
            }
        }

        @SuppressWarnings("unchecked")
        private DruidDataSource pool() {
            Map<Long, Object> pools = (Map<Long, Object>) ReflectionTestUtils.getField(jdbcManager, "pools");
            assertNotNull(pools);
            Object holder = pools.get(sourceId);
            assertNotNull(holder, "连接池已创建");
            return (DruidDataSource) ReflectionTestUtils.getField(holder, "dataSource");
        }

        private void assertPooledConnectionState(boolean expectedReadOnly) throws SQLException {
            try (Connection connection = pool().getConnection()) {
                assertTrue(connection.getAutoCommit(), "autoCommit 已复原");
                assertEquals(expectedReadOnly, connection.isReadOnly());
                try (Statement statement = connection.createStatement();
                     ResultSet rs = statement.executeQuery("select @@session.transaction_read_only, @@autocommit")) {
                    rs.next();
                    assertEquals(expectedReadOnly ? 1 : 0, rs.getInt(1), "会话只读状态");
                    assertEquals(1, rs.getInt(2), "会话 autocommit");
                }
            }
        }

        private String pooledSelectLimit() throws SQLException {
            try (Connection connection = pool().getConnection(); Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("select @@SQL_SELECT_LIMIT")) {
                rs.next();
                return rs.getString(1);
            }
        }

    }

}
