package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.*;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetParamDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetTransformDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetParamMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetTransformMapper;
import cn.iocoder.yudao.module.report.enums.PermissionConstants;
import cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpRequestConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.stream.Collectors;
import javax.sql.DataSource;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport.assertCode;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDataSetServiceImpl} 的单元测试：增删改查、复制、脚本授权、导出导入、取数
 *
 * H2 + 真实 Mapper、真实的参数替换；数据源服务、JDBC 执行、HTTP 执行、权限、脚本执行用 Mock。
 * 取数用例的关系型数据源是另一个 H2 内存库（MySQL 模式）：{@code AjJdbcManager#query} 的 Mock 把收到的 SQL 交给它执行，
 * 走通 参数校验 → 参数替换 → 执行 → 数据转换 的完整链路，并记录实际执行的 SQL。
 * 「真实脚本执行器」一节把脚本执行器的 Mock 委托给真实实例，走通 JS 参数校验和 JS → 字典 → Groovy 转换链；
 * 真实 MySQL 见 AjDataSetServiceImplMysqlIntegrationTest
 *
 * @author 芋道源码
 */
@Import({AjDataSetServiceImpl.class, AjDataSetServiceImplTest.TestConfig.class})
public class AjDataSetServiceImplTest extends BaseDbUnitTest {

    @TestConfiguration
    static class TestConfig {

        @Bean
        public AjReportProperties ajReportProperties() {
            return new AjReportProperties();
        }

    }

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
    @MockitoBean
    private AjJdbcManager jdbcManager;
    @MockitoBean
    private AjHttpExecutor httpExecutor;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AjScriptExecutor scriptExecutor;

    @BeforeEach
    public void resetProperties() {
        AjReportProperties defaults = new AjReportProperties();
        properties.getSql().setMaxRows(defaults.getSql().getMaxRows());
        properties.getSql().setQueryTimeoutSeconds(defaults.getSql().getQueryTimeoutSeconds());
        properties.getSql().setReadOnly(defaults.getSql().isReadOnly());
    }

    @AfterEach
    public void logout() {
        AjTestSupport.logout();
    }

    private void grantScriptPermission(boolean granted) {
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_SCRIPT.equals(invocation.getArgument(0)) && granted);
    }

    /**
     * 匹配 JS 参数校验入参的示例项（参数值）
     */
    private static AjScriptExecutor.VerificationParam sampleItem(String value) {
        return argThat(param -> param != null && java.util.Objects.equals(value, param.getSampleItem()));
    }

    // ========== 构造请求 ==========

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
        } catch (JsonProcessingException ex) {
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

    // ========== 创建 ==========

    @Test
    public void testCreateDataSet_success() {
        AjTestSupport.login(1L, "alice", 1L);
        AjDataSetSaveReqVO reqVO = sqlReq("order_list", "select * from t where status = '${status}'");
        reqVO.setParams(params(param("status", "A", null), param("size", "10", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"status\":{\"A\":\"正常\"}}")));

        Long id = dataSetService.createDataSet(reqVO);

        AjDataSetDO dataSet = dataSetMapper.selectById(id);
        assertEquals("order_list", dataSet.getCode());
        assertEquals("order_list 名称", dataSet.getName());
        assertEquals("sql", dataSet.getType());
        assertEquals("ds1", dataSet.getSourceCode());
        assertEquals("select * from t where status = '${status}'", dataSet.getQuery());
        assertEquals(0, dataSet.getVersion());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSet.getStatus());
        assertFalse(dataSet.getDeleted());
        // 审计字段由宿主自动填充：用户编号
        assertEquals("1", dataSet.getCreator());
        assertEquals("1", dataSet.getUpdater());
        assertNotNull(dataSet.getCreateTime());
        assertNotNull(dataSet.getUpdateTime());
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode("order_list");
        assertEquals(2, params.size());
        assertEquals("status", params.get(0).getName());
        assertEquals("size", params.get(1).getName());
        assertEquals(1, dataSetTransformMapper.selectListBySetCode("order_list").size());
        assertEquals("1", params.get(0).getCreator());
        verify(dataSourceService).getRequiredDataSourceByCode("ds1"); // 校验引用的数据源
    }

    @Test
    public void testCreateDataSet_ignoresClientId() {
        // 准备：已有数据集 a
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
        dataSetService.createDataSet(sqlReq("dup", "select 1"));
        AjDataSetSaveReqVO disabled = sqlReq("dup2", "select 1");
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        dataSetService.createDataSet(disabled);

        // 应用层校验编码唯一；关闭的数据集同样占用编码
        AjDataSetSaveReqVO dup = sqlReq("dup", "select 2");
        dup.setParams(params(param("status", "A", null)));
        dup.setTransforms(transforms(transform("dict", "{\"status\":{\"A\":\"正常\"}}")));
        assertCode(() -> dataSetService.createDataSet(dup), AJ_DATA_SET_CODE_DUPLICATE);
        assertCode(() -> dataSetService.createDataSet(sqlReq("dup2", "select 2")), AJ_DATA_SET_CODE_DUPLICATE);
        assertEquals(2, dataSetMapper.selectCount());
        // 查重在写主表、参数、转换之前：重复时什么都不写
        assertEquals(0, countRows("report_aj_data_set_param", "dup", false));
        assertEquals(0, countRows("report_aj_data_set_transform", "dup", false));
    }

    @Test
    public void testCreateDataSet_sampleResultKeepsOneRow() {
        AjDataSetSaveReqVO reqVO = sqlReq("case1", "select 1");
        reqVO.setSampleResult("[{\"a\":1,\"b\":null},{\"a\":2,\"b\":\"x\"},{\"a\":3}]");

        Long id = dataSetService.createDataSet(reqVO);

        AjDataSetDO dataSet = dataSetMapper.selectById(id);
        assertEquals(1, JSON.parseArray(dataSet.getSampleResult()).size());
        assertEquals(1, JSON.parseArray(dataSet.getSampleResult()).getJSONObject(0).getIntValue("a"));
        assertTrue(dataSet.getSampleResult().contains("\"b\":null"), "保留空值：" + dataSet.getSampleResult());
    }

    @Test
    public void testCreateDataSet_sampleResultOneRowOrInvalidKeptAsIs() {
        AjDataSetSaveReqVO one = sqlReq("case2", "select 1");
        one.setSampleResult("[{\"a\":1}]");
        assertEquals("[{\"a\":1}]", dataSetMapper.selectById(dataSetService.createDataSet(one)).getSampleResult());

        AjDataSetSaveReqVO invalid = sqlReq("case3", "select 1");
        invalid.setSampleResult("not json");
        assertEquals("not json", dataSetMapper.selectById(dataSetService.createDataSet(invalid)).getSampleResult());
    }

    @Test
    public void testCreateDataSet_transformOrderFollowsSubmission() {
        AjDataSetSaveReqVO reqVO = sqlReq("order1", "select 1");
        AjDataSetSaveReqVO.Transform t1 = transform("dict", "{\"a\":{\"1\":\"x\"}}");
        t1.setSort(9);
        AjDataSetSaveReqVO.Transform t2 = transform("dict", "{\"b\":{\"1\":\"y\"}}");
        t2.setSort(3);
        AjDataSetSaveReqVO.Transform t3 = transform("dict", "{\"c\":{\"1\":\"z\"}}");
        reqVO.setTransforms(transforms(t1, t2, t3));

        dataSetService.createDataSet(reqVO);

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
        AjDataSetSaveReqVO reqVO = sqlReq("psort1", "select 1");
        AjDataSetSaveReqVO.Param p1 = param("p1", "1", null).setSort(9);
        AjDataSetSaveReqVO.Param p2 = param("p2", "2", null).setSort(null).setRequired(null); // 前端不传排序、必填
        AjDataSetSaveReqVO.Param p3 = param("p3", "3", null).setSort(1).setRequired(false);
        reqVO.setParams(params(p1, p2, p3));

        dataSetService.createDataSet(reqVO);

        List<AjDataSetParamDO> list = dataSetParamMapper.selectListBySetCode("psort1");
        assertEquals(Arrays.asList("p1", "p2", "p3"), list.stream().map(AjDataSetParamDO::getName).collect(Collectors.toList()));
        assertEquals(Arrays.asList(1, 2, 3), list.stream().map(AjDataSetParamDO::getSort).collect(Collectors.toList()));
        assertEquals(java.util.Arrays.asList(true, true, false),
                list.stream().map(AjDataSetParamDO::getRequired).collect(Collectors.toList())); // 为空按必填
    }

    @Test
    public void testCreateDataSet_status() {
        AjDataSetSaveReqVO disabled = sqlReq("flag0", "select 1");
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(),
                dataSetMapper.selectById(dataSetService.createDataSet(disabled)).getStatus());
    }

    @Test
    public void testCreateAndUpdateDataSet_dataSourceReference() {
        when(dataSourceService.getRequiredDataSourceByCode("missing")).thenThrow(exception(AJ_DATA_SOURCE_NOT_EXISTS));
        AjDataSetSaveReqVO missing = sqlReq("ref1", "select 1");
        missing.setSourceCode("missing");

        // SQL 数据集引用不存在（或已删除）的数据源：新增、修改都拒绝
        assertCode(() -> dataSetService.createDataSet(missing), AJ_DATA_SOURCE_NOT_EXISTS);
        assertEquals(0, dataSetMapper.selectCount());
        Long id = dataSetService.createDataSet(sqlReq("ref1", "select 1"));
        missing.setId(id).setVersion(0);
        assertCode(() -> dataSetService.updateDataSet(missing), AJ_DATA_SOURCE_NOT_EXISTS);
        assertEquals("ds1", dataSetMapper.selectById(id).getSourceCode());
        assertEquals(0, dataSetMapper.selectById(id).getVersion());

        // HTTP 数据集不需要数据源，不做校验
        clearInvocations(dataSourceService);
        dataSetService.createDataSet(httpReq("ref2", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\"}"));
        verifyNoInteractions(dataSourceService);
    }

    @Test
    public void testCreateDataSet_invalidContent() {
        // 数据集类型、转换类型由 VO 的 @InEnum 校验，见 testSaveReqVO_validation
        assertCode(() -> dataSetService.createDataSet(httpReq("bad4", "not json")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertCode(() -> dataSetService.createDataSet(httpReq("bad5", "{\"method\":\"GET\"}")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertEquals(0, dataSetMapper.selectCount());
    }

    @Test
    public void testCreateDataSet_contentCheckedAtRuntimeLikeAj() {
        // 同源：字典转换配置、请求方式保存时不校验，执行时再报错
        AjDataSetSaveReqVO badDict = sqlReq("bad3", "select 1");
        badDict.setTransforms(transforms(transform("dict", "not json")));
        dataSetService.createDataSet(badDict);
        AjDataSetSaveReqVO badDict2 = sqlReq("bad3b", "select 1");
        badDict2.setTransforms(transforms(transform("dict", "{\"a\":\"x\"}")));
        dataSetService.createDataSet(badDict2);
        dataSetService.createDataSet(httpReq("bad6", "{\"apiUrl\":\"http://h/x\",\"method\":\"TRACE\"}"));
        assertEquals(3, dataSetMapper.selectCount());
    }

    @Test
    public void testSaveReqVO_validation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        AjDataSetSaveReqVO reqVO = sqlReq("v1", "select 1");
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
        Long id = dataSetService.createDataSet(httpReq("http1", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\",\"header\":\"{}\",\"body\":\"\"}"));
        assertEquals("http", dataSetMapper.selectById(id).getType());
    }

    // ========== 修改 ==========

    @Test
    public void testUpdateDataSet_success_replacesParamsAndTransforms() {
        AjDataSetSaveReqVO createReq = sqlReq("upd1", "select 1");
        createReq.setParams(params(param("a", "1", null), param("b", "2", null), param("c", "3", null)));
        createReq.setTransforms(transforms(transform("dict", "{\"x\":{\"1\":\"y\"}}"),
                transform("dict", "{\"z\":{\"1\":\"w\"}}")));
        Long id = dataSetService.createDataSet(createReq);
        AjDataSetDO old = dataSetMapper.selectById(id);

        AjDataSetSaveReqVO updateReq = sqlReq("upd1", "select 2");
        updateReq.setId(id).setVersion(old.getVersion()).setName("新名称").setDescription(null)
                .setStatus(CommonStatusEnum.DISABLE.getStatus());
        AjTestSupport.login(2L, "bob", 1L);
        updateReq.setParams(params(param("d", "4", null)));
        updateReq.setTransforms(transforms(transform("dict", "{\"q\":{\"1\":\"r\"}}")));
        dataSetService.updateDataSet(updateReq);

        AjDataSetDO updated = dataSetMapper.selectById(id);
        assertEquals("新名称", updated.getName());
        assertEquals("select 2", updated.getQuery());
        assertNull(updated.getDescription()); // 清空的描述写入库里（updateForSave 显式写 null）
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), updated.getStatus());
        assertEquals(old.getVersion() + 1, updated.getVersion());
        assertEquals(old.getCreator(), updated.getCreator());
        assertEquals("2", updated.getUpdater());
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
        // 准备：三个参数、两个转换；另一个数据集的一个参数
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
        // 准备：参数 p1（带校验规则）、p2；转换 js、dict、javaBean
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
        assertCode(() -> dataSetService.updateDataSet(paramReq), AJ_DATA_SET_CHILD_ID_DUPLICATE);
        // 调用：有脚本权限也拒绝，转换编号重复
        grantScriptPermission(true);
        AjDataSetSaveReqVO transformReq = scriptReq("dup1");
        transformReq.setId(id).setVersion(0);
        transformReq.setTransforms(transforms(transform("js", JS_SCRIPT).setId(jsId),
                transform("dict", "{}").setId(jsId), transform("javaBean", GROOVY_SCRIPT).setId(groovyId)));
        assertCode(() -> dataSetService.updateDataSet(transformReq), AJ_DATA_SET_CHILD_ID_DUPLICATE);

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
        // 准备：主表、参数、转换的可选字段都有值，含校验规则、JS 转换脚本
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
        assertCode(() -> dataSetService.updateDataSet(scriptBack), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO transformBack = sqlReq("clr1", "select 3");
        transformBack.setId(id).setVersion(2);
        transformBack.setTransforms(transforms(transform("js", JS_SCRIPT).setId(transformId)));
        assertCode(() -> dataSetService.updateDataSet(transformBack), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        assertEquals("", dataSetTransformMapper.selectById(transformId).getTransformScript()); // 仍是上一次提交的空串，脚本没写回
    }

    @Test
    public void testUpdateDataSet_clearsParamsWhenListEmpty() {
        AjDataSetSaveReqVO createReq = sqlReq("upd2", "select 1");
        createReq.setParams(params(param("a", "1", null)));
        createReq.setTransforms(transforms(transform("dict", "{}")));
        Long id = dataSetService.createDataSet(createReq);

        AjDataSetSaveReqVO updateReq = sqlReq("upd2", "select 1");
        updateReq.setId(id).setVersion(0);
        dataSetService.updateDataSet(updateReq);

        assertEquals(0, dataSetParamMapper.selectCount());
        assertEquals(0, dataSetTransformMapper.selectCount());
    }

    @Test
    public void testUpdateDataSet_optimisticLock() {
        Long id = dataSetService.createDataSet(sqlReq("lock1", "select 1"));
        AjDataSetSaveReqVO first = sqlReq("lock1", "select 2");
        first.setId(id).setVersion(0);
        dataSetService.updateDataSet(first); // version 0 -> 1

        // 仍拿着旧版本号的提交：冲突，且不动参数、转换
        AjDataSetSaveReqVO stale = sqlReq("lock1", "select 3");
        stale.setId(id).setVersion(0);
        stale.setParams(params(param("a", "1", null)));
        assertCode(() -> dataSetService.updateDataSet(stale), AJ_DATA_VERSION_CONFLICT);

        assertEquals("select 2", dataSetMapper.selectById(id).getQuery());
        assertEquals(1, dataSetMapper.selectById(id).getVersion());
        assertEquals(0, dataSetParamMapper.selectCount());
        assertEquals(0, countRows("report_aj_data_set_param", "lock1", false));
    }

    @Test
    public void testUpdateDataSet_versionRequired() {
        Long id = dataSetService.createDataSet(sqlReq("ver1", "select 1"));
        AjDataSetSaveReqVO reqVO = sqlReq("ver1", "select 2");
        reqVO.setId(id).setVersion(null);

        assertCode(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_VERSION_REQUIRED);
    }

    @Test
    public void testUpdateDataSet_codeImmutable() {
        Long id = dataSetService.createDataSet(sqlReq("imm1", "select 1"));
        AjDataSetSaveReqVO reqVO = sqlReq("imm2", "select 1");
        reqVO.setId(id).setVersion(0);

        assertCode(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_IMMUTABLE);
        assertEquals("imm1", dataSetMapper.selectById(id).getCode());
    }

    @Test
    public void testUpdateDataSet_notExists() {
        AjDataSetSaveReqVO reqVO = sqlReq("none", "select 1");
        reqVO.setId(9999L).setVersion(1);
        assertCode(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_NOT_EXISTS);
        reqVO.setId(null);
        assertCode(() -> dataSetService.updateDataSet(reqVO), AJ_DATA_SET_NOT_EXISTS);
    }


    // ========== 删除 ==========

    @Test
    public void testDeleteDataSet_cascade() {
        AjDataSetSaveReqVO keep = sqlReq("keep", "select 1");
        keep.setParams(params(param("k", "1", null)));
        dataSetService.createDataSet(keep);
        AjDataSetSaveReqVO reqVO = sqlReq("del1", "select 1");
        reqVO.setParams(params(param("a", "1", null), param("b", "2", null)));
        reqVO.setTransforms(transforms(transform("dict", "{}")));
        Long id = dataSetService.createDataSet(reqVO);

        dataSetService.deleteDataSet(id);

        // 逻辑删除：主表、参数、转换都查不到，行仍在库里
        assertNull(dataSetMapper.selectById(id));
        assertNull(dataSetService.getDataSetDetail(id));
        assertNull(dataSetService.getDataSetByCode("del1"));
        assertCode(() -> dataSetService.getDataSetDataPage("del1", null), AJ_DATA_SET_NOT_EXISTS);
        assertTrue(dataSetParamMapper.selectListBySetCode("del1").isEmpty());
        assertTrue(dataSetTransformMapper.selectListBySetCode("del1").isEmpty());
        assertEquals(1, countRows("report_aj_data_set", "del1", true));
        assertEquals(2, countRows("report_aj_data_set_param", "del1", true));
        assertEquals(1, countRows("report_aj_data_set_transform", "del1", true));
        // 别的数据集不受影响
        assertEquals(1, dataSetMapper.selectCount());
        assertEquals(1, dataSetParamMapper.selectCount());
        // 已删除的不能再删除、修改
        assertCode(() -> dataSetService.deleteDataSet(id), AJ_DATA_SET_NOT_EXISTS);
        AjDataSetSaveReqVO updateReq = sqlReq("del1", "select 1");
        updateReq.setId(id).setVersion(0);
        assertCode(() -> dataSetService.updateDataSet(updateReq), AJ_DATA_SET_NOT_EXISTS);

        // 同编码可以重新创建，且不会带出旧的参数、转换
        AjDataSetSaveReqVO recreate = sqlReq("del1", "select 2");
        recreate.setParams(params(param("n", "1", null)));
        Long newId = dataSetService.createDataSet(recreate);
        assertNotEquals(id, newId);
        assertEquals(newId, dataSetMapper.selectByCode("del1").getId());
        assertEquals(1, dataSetParamMapper.selectListBySetCode("del1").size());
        assertEquals("n", dataSetParamMapper.selectListBySetCode("del1").get(0).getName());
        assertTrue(dataSetTransformMapper.selectListBySetCode("del1").isEmpty());
    }

    @Test
    public void testDeleteDataSet_notExists() {
        assertCode(() -> dataSetService.deleteDataSet(9999L), AJ_DATA_SET_NOT_EXISTS);
    }

    @Test
    public void testDeleteDataSetList() {
        AjDataSetSaveReqVO a = sqlReq("la", "select 1");
        a.setParams(params(param("a", "1", null)));
        Long id1 = dataSetService.createDataSet(a);
        Long id2 = dataSetService.createDataSet(sqlReq("lb", "select 1"));
        Long id3 = dataSetService.createDataSet(sqlReq("lc", "select 1"));

        dataSetService.deleteDataSetList(Arrays.asList(id1, id2));

        assertNull(dataSetMapper.selectById(id1));
        assertNull(dataSetMapper.selectById(id2));
        assertNotNull(dataSetMapper.selectById(id3));
        assertEquals(0, dataSetParamMapper.selectCount());
        dataSetService.deleteDataSetList(null); // 空列表不报错
        dataSetService.deleteDataSetList(new ArrayList<>());
    }

    // ========== 复制 ==========

    @Test
    public void testCopyDataSet_copiesParamsAndTransformsAndResetsVersion() {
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

        AjDataSetCopyReqVO copyReq = new AjDataSetCopyReqVO();
        copyReq.setId(id).setCode("src_copy").setName("副本");
        Long copyId = dataSetService.copyDataSet(copyReq);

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
        Long id = dataSetService.createDataSet(sqlReq("c1", "select 1"));
        dataSetService.createDataSet(sqlReq("c2", "select 1"));
        AjDataSetCopyReqVO dup = new AjDataSetCopyReqVO();
        dup.setId(id).setCode("c2").setName("x");
        assertCode(() -> dataSetService.copyDataSet(dup), AJ_DATA_SET_CODE_DUPLICATE);
        AjDataSetCopyReqVO missing = new AjDataSetCopyReqVO();
        missing.setId(9999L).setCode("c3").setName("x");
        assertCode(() -> dataSetService.copyDataSet(missing), AJ_DATA_SET_NOT_EXISTS);
        // 复制成已删除数据集的编码：允许
        dataSetService.deleteDataSet(dataSetMapper.selectByCode("c2").getId());
        dup.setCode("c2");
        assertNotNull(dataSetService.copyDataSet(dup));
        assertEquals(2, dataSetMapper.selectCount());
    }

    // ========== 查询 ==========

    @Test
    public void testGetDataSetDetail() {
        AjDataSetSaveReqVO reqVO = sqlReq("detail1", "select 1");
        reqVO.setSampleResult("[{\"id\":1,\"name\":\"a\"}]");
        reqVO.setParams(params(param("p1", "x", "function verification(v){return true}")));
        reqVO.setTransforms(transforms(transform("dict", "{\"id\":{\"1\":\"一\"}}")));
        grantScriptPermission(true);
        Long id = dataSetService.createDataSet(reqVO);

        AjDataSetRespVO respVO = dataSetService.getDataSetDetail(id);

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
        dataSetService.createDataSet(sqlReq("order_a", "select 1"));
        dataSetService.createDataSet(sqlReq("order_b", "select 1"));
        AjDataSetSaveReqVO http = httpReq("user_c", "{\"apiUrl\":\"http://h/x\",\"method\":\"GET\"}");
        dataSetService.createDataSet(http);

        AjDataSetPageReqVO reqVO = new AjDataSetPageReqVO();
        reqVO.setCode("order");
        PageResult<AjDataSetDO> page = dataSetService.getDataSetPage(reqVO);
        assertEquals(2, page.getTotal());

        reqVO = new AjDataSetPageReqVO();
        reqVO.setName("user_c");
        reqVO.setType("http");
        assertEquals(1, dataSetService.getDataSetPage(reqVO).getTotal());

        reqVO = new AjDataSetPageReqVO();
        reqVO.setSourceCode("ds1");
        assertEquals(2, dataSetService.getDataSetPage(reqVO).getTotal());
        reqVO.setType("http");
        assertEquals(0, dataSetService.getDataSetPage(reqVO).getTotal());
    }

    @Test
    public void testGetDataSetListByStatus() {
        dataSetService.createDataSet(sqlReq("en1", "select 1"));
        AjDataSetSaveReqVO disabled = sqlReq("en2", "select 1");
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());
        dataSetService.createDataSet(disabled);

        List<AjDataSetDO> list = dataSetService.getDataSetListByStatus(CommonStatusEnum.ENABLE.getStatus());

        assertEquals(1, list.size());
        assertEquals("en1", list.get(0).getCode());
    }

    @Test
    public void testGetDataSetByCode_minimalDisclosure() {
        AjDataSetSaveReqVO reqVO = sqlReq("min1", "select secret from t");
        reqVO.setSampleResult("[{\"a\":1,\"b\":2}]");
        reqVO.setParams(params(param("p1", "x", "function verification(v){return true}")));
        reqVO.setTransforms(transforms(transform("js", "function dataTransform(d){return d}")));
        grantScriptPermission(true);
        dataSetService.createDataSet(reqVO);

        AjDataSetCodeRespVO respVO = dataSetService.getDataSetByCode("min1");

        assertEquals("min1", respVO.getCode());
        assertEquals("min1 名称", respVO.getName());
        assertEquals("min1 描述", respVO.getDescription());
        assertEquals("sql", respVO.getType());
        assertEquals(new java.util.HashSet<>(Arrays.asList("a", "b")), respVO.getSampleFields());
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
        assertNull(dataSetService.getDataSetByCode("none"));
        assertNull(dataSetService.getDataSetByCode(null));
    }

    // ========== 脚本授权 ==========

    private static final String JS_SCRIPT = "function dataTransform(data){return data}";
    private static final String GROOVY_SCRIPT = "class A implements IGroovyHandler { List transform(List d){d} }";
    private static final String RULE = "function verification(v){return true}";

    private AjDataSetSaveReqVO scriptReq(String code) {
        AjDataSetSaveReqVO reqVO = sqlReq(code, "select 1");
        reqVO.setParams(params(param("p1", "1", RULE), param("p2", "2", null)));
        reqVO.setTransforms(transforms(transform("js", JS_SCRIPT), transform("dict", "{}"),
                transform("javaBean", GROOVY_SCRIPT)));
        return reqVO;
    }

    @Test
    public void testScriptAuth_create() {
        // 无脚本权限：含 JS 转换、Groovy 转换、参数校验规则的任一种都拒绝
        grantScriptPermission(false);
        assertCode(() -> dataSetService.createDataSet(scriptReq("s1")), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO onlyJs = sqlReq("s2", "select 1");
        onlyJs.setTransforms(transforms(transform("js", JS_SCRIPT)));
        assertCode(() -> dataSetService.createDataSet(onlyJs), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO onlyGroovy = sqlReq("s3", "select 1");
        onlyGroovy.setTransforms(transforms(transform("javaBean", GROOVY_SCRIPT)));
        assertCode(() -> dataSetService.createDataSet(onlyGroovy), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO onlyRule = sqlReq("s4", "select 1");
        onlyRule.setParams(params(param("p1", "1", RULE)));
        assertCode(() -> dataSetService.createDataSet(onlyRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);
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
        Long id = create(scriptReq("u1"));
        grantScriptPermission(false);

        // 脚本一字不改，只改别的字段：放行（参数顺序不同也算没变）
        AjDataSetSaveReqVO reqVO = scriptReq("u1");
        reqVO.setId(id).setVersion(0).setName("改名").setQuery("select 2");
        reqVO.setParams(params(param("p2", "changed", null), param("p1", "changed", RULE)));
        dataSetService.updateDataSet(reqVO);

        assertEquals("改名", dataSetMapper.selectById(id).getName());
        assertEquals(2, dataSetParamMapper.selectListBySetCode("u1").size());
        assertEquals(3, dataSetTransformMapper.selectListBySetCode("u1").size());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_changedScriptsRejected() {
        Long id = create(scriptReq("u2"));
        grantScriptPermission(false);

        // 改了转换脚本
        AjDataSetSaveReqVO changedJs = scriptReq("u2");
        changedJs.setId(id).setVersion(0);
        changedJs.getTransforms().get(0).setTransformScript(JS_SCRIPT + " ");
        assertCode(() -> dataSetService.updateDataSet(changedJs), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 改了校验规则
        AjDataSetSaveReqVO changedRule = scriptReq("u2");
        changedRule.setId(id).setVersion(0);
        changedRule.getParams().get(0).setValidationScript("function verification(v){return false}");
        assertCode(() -> dataSetService.updateDataSet(changedRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 新增脚本（原来是 dict 的转换改成 js）
        AjDataSetSaveReqVO addedScript = scriptReq("u2");
        addedScript.setId(id).setVersion(0);
        addedScript.getTransforms().set(1, transform("js", JS_SCRIPT));
        assertCode(() -> dataSetService.updateDataSet(addedScript), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 新增一个带规则的参数
        AjDataSetSaveReqVO addedRule = scriptReq("u2");
        addedRule.setId(id).setVersion(0);
        addedRule.getParams().get(1).setValidationScript("function verification(v){return true}");
        assertCode(() -> dataSetService.updateDataSet(addedRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 删掉一条脚本：不一致，同样拒绝
        AjDataSetSaveReqVO removed = scriptReq("u2");
        removed.setId(id).setVersion(0);
        removed.getTransforms().remove(2);
        assertCode(() -> dataSetService.updateDataSet(removed), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO removedRule = scriptReq("u2");
        removedRule.setId(id).setVersion(0);
        removedRule.getParams().get(0).setValidationScript(null);
        assertCode(() -> dataSetService.updateDataSet(removedRule), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 调换两个脚本的执行顺序：也是变化
        AjDataSetSaveReqVO reordered = scriptReq("u2");
        reordered.setId(id).setVersion(0);
        reordered.setTransforms(transforms(transform("javaBean", GROOVY_SCRIPT), transform("dict", "{}"),
                transform("js", JS_SCRIPT)));
        assertCode(() -> dataSetService.updateDataSet(reordered), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 类型变了、脚本内容没变
        AjDataSetSaveReqVO retyped = scriptReq("u2");
        retyped.setId(id).setVersion(0);
        retyped.getTransforms().get(0).setType("javaBean");
        assertCode(() -> dataSetService.updateDataSet(retyped), AJ_DATA_SET_SCRIPT_FORBIDDEN);

        // 全部被拒绝：库里没有任何变化
        assertEquals(0, dataSetMapper.selectById(id).getVersion());
        assertEquals(JS_SCRIPT, dataSetTransformMapper.selectListBySetCode("u2").get(0).getTransformScript());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_dictPositionInScriptChain() {
        // 库里：js → dict → javaBean
        Long id = create(scriptReq("u5"));
        grantScriptPermission(false);

        // 1. dict 挪到 js 前面：js 的输入变了，拒绝（直接调接口重排，脚本内容未改）
        AjDataSetSaveReqVO dictFirst = scriptReq("u5");
        dictFirst.setId(id).setVersion(0);
        dictFirst.setTransforms(transforms(transform("dict", "{}"), transform("js", JS_SCRIPT),
                transform("javaBean", GROOVY_SCRIPT)));
        assertCode(() -> dataSetService.updateDataSet(dictFirst), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 2. dict 挪到最后：javaBean 的输入变了，拒绝
        AjDataSetSaveReqVO dictLast = scriptReq("u5");
        dictLast.setId(id).setVersion(0);
        dictLast.setTransforms(transforms(transform("js", JS_SCRIPT), transform("javaBean", GROOVY_SCRIPT),
                transform("dict", "{}")));
        assertCode(() -> dataSetService.updateDataSet(dictLast), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 3. 删掉 dict、再加一个 dict：都改变了脚本链，拒绝
        AjDataSetSaveReqVO dictRemoved = scriptReq("u5");
        dictRemoved.setId(id).setVersion(0);
        dictRemoved.getTransforms().remove(1);
        assertCode(() -> dataSetService.updateDataSet(dictRemoved), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetSaveReqVO dictAdded = scriptReq("u5");
        dictAdded.setId(id).setVersion(0);
        dictAdded.getTransforms().add(0, transform("dict", "{}"));
        assertCode(() -> dataSetService.updateDataSet(dictAdded), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 4. 测试预览同样拦截重排
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));
        AjDataSetTestReqVO previewReordered = testReqFrom(dictFirst).setId(id);
        assertCode(() -> dataSetService.testDataSet(previewReordered), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        assertEquals(0, dataSetMapper.selectById(id).getVersion());

        // 5. 位置不变、只改 dict 的字典配置：放行（字典配置不是脚本）
        AjDataSetSaveReqVO dictEdited = scriptReq("u5");
        dictEdited.setId(id).setVersion(0);
        dictEdited.getTransforms().get(1).setTransformScript("{\"region\":{\"1\":\"华东\"}}");
        dataSetService.updateDataSet(dictEdited);
        List<AjDataSetTransformDO> saved = dataSetTransformMapper.selectListBySetCode("u5");
        assertEquals(Arrays.asList("js", "dict", "javaBean"),
                saved.stream().map(AjDataSetTransformDO::getType).collect(Collectors.toList()));
        assertEquals("{\"region\":{\"1\":\"华东\"}}", saved.get(1).getTransformScript());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_dictFreeWithoutScriptTransform() {
        // 只有参数校验规则、没有脚本转换：dict 不影响任何脚本，增删、调整 dict 都放行
        AjDataSetSaveReqVO createReq = sqlReq("u6", "select 1");
        createReq.setParams(params(param("p1", "1", RULE)));
        createReq.setTransforms(transforms(transform("dict", "{}")));
        Long id = create(createReq);
        grantScriptPermission(false);

        AjDataSetSaveReqVO reqVO = sqlReq("u6", "select 1");
        reqVO.setId(id).setVersion(0);
        reqVO.setParams(params(param("p1", "1", RULE)));
        reqVO.setTransforms(transforms(transform("dict", "{\"a\":{}}"), transform("dict", "{}"), transform("js", "")));
        dataSetService.updateDataSet(reqVO);
        assertEquals(3, dataSetTransformMapper.selectListBySetCode("u6").size());
    }

    @Test
    public void testScriptAuth_withoutPermission_newlineInParamNameNotCollide() {
        // 准备：参数 p 的规则是两行 "A\nB"
        String ruleA = "function verification(v){return true}";
        String ruleB = "// second line";
        AjDataSetSaveReqVO createReq = sqlReq("nl1", "select 1");
        createReq.setParams(params(param("p", "1", ruleA + "\n" + ruleB)));
        Long id = create(createReq);
        Long paramId = dataSetParamMapper.selectListBySetCode("nl1").get(0).getId();
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));

        // 调用：把规则的第一行挪进参数名，规则只剩第二行。用换行直接拼接时两者的脚本特征相同，会被当成没改
        AjDataSetSaveReqVO updateReq = sqlReq("nl1", "select 1");
        updateReq.setId(id).setVersion(0);
        updateReq.setParams(params(param("p\n" + ruleA, "1", ruleB).setId(paramId)));
        assertCode(() -> dataSetService.updateDataSet(updateReq), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 测试预览同样按脚本特征拦截
        AjDataSetTestReqVO testReqVO = testReqFrom(updateReq).setId(id);
        assertCode(() -> dataSetService.testDataSet(testReqVO), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 断言：规则没被改
        AjDataSetParamDO param = dataSetParamMapper.selectById(paramId);
        assertEquals("p", param.getName());
        assertEquals(ruleA + "\n" + ruleB, param.getValidationScript());

        // 参数名、规则都原样提交（规则带换行）：放行
        AjDataSetSaveReqVO sameReq = sqlReq("nl1", "select 1");
        sameReq.setId(id).setVersion(0).setName("改名");
        sameReq.setParams(params(param("p", "2", ruleA + "\n" + ruleB).setId(paramId)));
        dataSetService.updateDataSet(sameReq);
        assertEquals("改名", dataSetMapper.selectById(id).getName());
    }

    @Test
    public void testScriptAuth_update_withoutPermission_noScriptDataSetEditable() {
        Long id = dataSetService.createDataSet(sqlReq("u3", "select 1"));
        grantScriptPermission(false);

        AjDataSetSaveReqVO reqVO = sqlReq("u3", "select 2");
        reqVO.setId(id).setVersion(0);
        reqVO.setParams(params(param("a", "1", null)));
        dataSetService.updateDataSet(reqVO);
        assertEquals("select 2", dataSetMapper.selectById(id).getQuery());

        // 但不能借修改塞进脚本
        AjDataSetSaveReqVO withScript = sqlReq("u3", "select 3");
        withScript.setId(id).setVersion(1);
        withScript.setTransforms(transforms(transform("js", JS_SCRIPT)));
        assertCode(() -> dataSetService.updateDataSet(withScript), AJ_DATA_SET_SCRIPT_FORBIDDEN);
    }

    @Test
    public void testScriptAuth_update_withPermission_anyChangeAllowed() {
        Long id = create(scriptReq("u4"));
        grantScriptPermission(true);

        AjDataSetSaveReqVO reqVO = scriptReq("u4");
        reqVO.setId(id).setVersion(0);
        reqVO.getTransforms().get(0).setTransformScript("function dataTransform(d){return []}");
        reqVO.getParams().get(0).setValidationScript("function verification(v){return v}");
        dataSetService.updateDataSet(reqVO);

        assertEquals("function dataTransform(d){return []}",
                dataSetTransformMapper.selectListBySetCode("u4").get(0).getTransformScript());
    }

    @Test
    public void testScriptAuth_copy() {
        Long scriptId = create(scriptReq("cs1"));
        Long plainId = dataSetService.createDataSet(sqlReq("cs2", "select 1"));

        // 被复制的数据集含脚本：无权限拒绝
        grantScriptPermission(false);
        AjDataSetCopyReqVO copyScript = new AjDataSetCopyReqVO();
        copyScript.setId(scriptId).setCode("cs1_copy").setName("x");
        assertCode(() -> dataSetService.copyDataSet(copyScript), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        assertNull(dataSetMapper.selectByCode("cs1_copy"));
        // 不含脚本：无权限也能复制
        AjDataSetCopyReqVO copyPlain = new AjDataSetCopyReqVO();
        copyPlain.setId(plainId).setCode("cs2_copy").setName("x");
        assertNotNull(dataSetService.copyDataSet(copyPlain));

        // 有权限：含脚本的也能复制，脚本连同复制
        grantScriptPermission(true);
        Long copyId = dataSetService.copyDataSet(copyScript);
        assertNotNull(copyId);
        assertEquals(3, dataSetTransformMapper.selectListBySetCode("cs1_copy").size());
        assertEquals(JS_SCRIPT, dataSetTransformMapper.selectListBySetCode("cs1_copy").get(0).getTransformScript());
        assertEquals(RULE, dataSetParamMapper.selectListBySetCode("cs1_copy").get(0).getValidationScript());
    }

    @Test
    public void testScriptAuth_testPreview() {
        when(dataSourceService.getRequiredDataSourceByCode(anyString())).thenThrow(new IllegalStateException("预览不应走到取数"));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);

        // 无脚本权限：请求里带 JS 转换、Groovy 转换、校验规则都拒绝，且不会执行脚本
        grantScriptPermission(false);
        AjDataSetTestReqVO js = testReq();
        js.setTransforms(transforms(transform("js", JS_SCRIPT)));
        assertCode(() -> dataSetService.testDataSet(js), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetTestReqVO groovy = testReq();
        groovy.setTransforms(transforms(transform("javaBean", GROOVY_SCRIPT)));
        assertCode(() -> dataSetService.testDataSet(groovy), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        AjDataSetTestReqVO rule = testReq();
        rule.setParams(params(param("p1", "1", RULE)));
        assertCode(() -> dataSetService.testDataSet(rule), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        verifyNoInteractions(scriptExecutor);
        verifyNoInteractions(jdbcManager);

        // 有脚本权限：放行（这里数据源服务按上面的设定抛异常，说明已经越过授权进入取数）
        grantScriptPermission(true);
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(js));
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(rule));

        // 无脚本权限、请求里没有脚本：不检查脚本权限，直接进入取数
        grantScriptPermission(false);
        AjDataSetTestReqVO plain = testReq();
        plain.setParams(params(param("p1", "1", "  ")));
        plain.setTransforms(transforms(transform("dict", "{}"), transform("js", "")));
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(plain));
    }

    @Test
    public void testScriptAuth_testPreview_existingDataSetWithUnchangedScripts() {
        Long id = create(scriptReq("tp1"));
        when(dataSourceService.getRequiredDataSourceByCode(anyString())).thenThrow(new IllegalStateException("已越过授权进入取数"));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);
        // 有修改权限、没有脚本权限
        when(securityFrameworkService.hasPermission(anyString())).thenAnswer(invocation ->
                PermissionConstants.AJ_DATA_SET_UPDATE.equals(invocation.getArgument(0)));

        // 1. 修改已有数据集：带编号、脚本未改动（改了 SQL、参数顺序）：放行，进入取数
        AjDataSetTestReqVO unchanged = testReqFrom(scriptReq("tp1")).setId(id).setQuery("select 2");
        java.util.Collections.reverse(unchanged.getParams());
        assertThrows(IllegalStateException.class, () -> dataSetService.testDataSet(unchanged));

        // 2. 带编号、脚本改了：拒绝
        AjDataSetTestReqVO changed = testReqFrom(scriptReq("tp1")).setId(id);
        changed.getTransforms().get(0).setTransformScript(JS_SCRIPT + " ");
        assertCode(() -> dataSetService.testDataSet(changed), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 3. 不带编号（新增时的测试）：拒绝
        AjDataSetTestReqVO noId = testReqFrom(scriptReq("tp1"));
        assertCode(() -> dataSetService.testDataSet(noId), AJ_DATA_SET_SCRIPT_FORBIDDEN);
        // 4. 编号不存在
        AjDataSetTestReqVO notExists = testReqFrom(scriptReq("tp1")).setId(9999L);
        assertCode(() -> dataSetService.testDataSet(notExists), AJ_DATA_SET_NOT_EXISTS);
        // 5. 只有查询权限（没有修改权限）：即使脚本未改动也拒绝
        grantScriptPermission(false);
        assertCode(() -> dataSetService.testDataSet(unchanged), AJ_DATA_SET_SCRIPT_FORBIDDEN);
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
        create(scriptReq("run1"));
        grantScriptPermission(false); // 取数的人没有脚本权限
        com.alibaba.fastjson.JSONObject row = new com.alibaba.fastjson.JSONObject();
        row.put("a", 1);
        prepareSqlSource(Arrays.asList(row));
        when(scriptExecutor.validateParam(anyString(), any())).thenReturn(true);
        when(scriptExecutor.transformJs(anyString(), any())).thenAnswer(inv -> inv.getArgument(1));
        when(scriptExecutor.transformGroovy(anyString(), any())).thenAnswer(inv -> inv.getArgument(1));
        clearInvocations(securityFrameworkService);

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("run1", Collections.singletonMap("p1", "1"));

        assertEquals(1, result.getList().size());
        verify(scriptExecutor).validateParam(eq(RULE), argThat(param -> "run1".equals(param.getSetCode())
                && "p1".equals(param.getParamName()) && "1".equals(param.getSampleItem())));
        verify(scriptExecutor).transformJs(eq(JS_SCRIPT), any());
        verify(scriptExecutor).transformGroovy(eq(GROOVY_SCRIPT), any());
        verify(securityFrameworkService, never()).hasPermission(anyString());
    }

    private void prepareSqlSource(List<JSONObject> rows) {
        useSource("mysql", "jdbc:mysql://h:3306/d");
        doReturn(rows).when(jdbcManager).query(any(), any(), anyString()); // 覆盖 setUpExternalDb 的 H2 查询，doReturn 不触发原 Answer
    }

    // ========== 参数校验 ==========

    @Test
    public void testVerifyParam_fullParamPassedToScript() {
        AjDataSetParamVerifyReqVO reqVO = new AjDataSetParamVerifyReqVO();
        reqVO.setSetCode("v1").setName("orderNo").setDescription("订单号").setType("string").setSampleValue("abc")
                .setRequired(true).setValidationScript(RULE).setSort(2);
        ArgumentCaptor<AjScriptExecutor.VerificationParam> captor = ArgumentCaptor.forClass(AjScriptExecutor.VerificationParam.class);
        when(scriptExecutor.validateParam(eq(RULE), captor.capture())).thenReturn("ABC");

        assertEquals("ABC", dataSetService.verifyDataSetParam(reqVO));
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

        when(scriptExecutor.validateParam(eq(RULE), any())).thenReturn(false);
        assertEquals(false, dataSetService.verifyDataSetParam(reqVO));
        // 只有示例项和校验规则也可以
        AjDataSetParamVerifyReqVO minimal = new AjDataSetParamVerifyReqVO();
        minimal.setSampleValue("x").setValidationScript(RULE);
        assertEquals(false, dataSetService.verifyDataSetParam(minimal));
    }

    @Test
    public void testParamVerifyReqVO_validation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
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

    // ========== 导出、导入 ==========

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
        AjDataSetSaveReqVO reqVO = scriptReq("exp1");
        reqVO.setSampleResult("[{\"a\":1}]");
        create(reqVO);
        dataSetService.createDataSet(sqlReq("exp2", "select 2"));

        List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Arrays.asList("exp1", "none", "exp2", "exp1", ""));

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
        assertEquals(3, definition.getDataSetTransforms().get(2).getSort());
        // 写进 dataset.json 的键：同新表字段，按声明顺序；空值不写；不含编号、版本号、审计字段、数据源连接配置、AJ 的键名
        assertEquals(Arrays.asList("code", "name", "description", "type", "sourceCode", "query", "sampleResult", "status",
                "dataSetParams", "dataSetTransforms"), jsonKeys(definition));
        assertEquals(Arrays.asList("name", "description", "type", "sampleValue", "required", "validationScript", "sort"),
                jsonKeys(param));
        assertEquals(Arrays.asList("name", "description", "type", "sampleValue", "required", "sort"), // validationScript 为空
                jsonKeys(definition.getDataSetParams().get(1)));
        assertEquals(Arrays.asList("type", "transformScript", "sort"), jsonKeys(definition.getDataSetTransforms().get(0)));
        String json = JsonUtils.toJsonString(definitions);
        for (String key : new String[]{"\"id\"", "\"version\"", "\"creator\"", "\"updater\"", "\"deleted\"", "\"setCode\"",
                "\"config\"", "\"password\"", "\"enableFlag\"", "\"dataSetParamDtoList\"", "\"params\"", "\"transforms\""}) {
            assertFalse(json.contains(key), key);
        }
        assertTrue(dataSetService.exportDataSetDefinitionList(null).isEmpty());
        assertTrue(dataSetService.exportDataSetDefinitionList(Collections.emptyList()).isEmpty());
    }

    private static List<String> jsonKeys(Object bean) {
        return CollUtil.newArrayList(JsonUtils.getObjectMapper().valueToTree(bean).fieldNames());
    }

    @Test
    public void testImportDataSetDefinitions_roundTrip() {
        AjDataSetSaveReqVO reqVO = scriptReq("rt1");
        reqVO.setSampleResult("[{\"a\":1}]");
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        reqVO.getParams().get(1).setRequired(false);
        Long id = create(reqVO);
        List<AjDataSetDefinitionBO> definitions = dataSetService.exportDataSetDefinitionList(Arrays.asList("rt1"));
        dataSetService.deleteDataSet(id);

        // 经 dataset.json 的序列化、绑定往返（同大屏 ZIP），再导入
        List<AjDataSetDefinitionBO> fromFile = JsonUtils.parseArray(JsonUtils.toJsonString(definitions), AjDataSetDefinitionBO.class);
        assertEquals(definitions, fromFile);
        grantScriptPermission(false); // 导入本身不检查权限，由调用方负责
        dataSetService.importDataSetDefinitionList(fromFile);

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
        Long id = dataSetService.createDataSet(sqlReq("ex1", "select old"));
        AjDataSetDefinitionBO definition = sqlDefinition("ex1").setName("导入").setSourceCode("ds1").setQuery("select new");
        AjDataSetDefinitionBO other = sqlDefinition("ex2").setName("另一个").setQuery("select 2");

        dataSetService.importDataSetDefinitionList(Arrays.asList(definition, other));

        assertEquals("select old", dataSetMapper.selectById(id).getQuery()); // 同编码跳过，不覆盖
        assertNotNull(dataSetMapper.selectByCode("ex2"));
        assertEquals(2, dataSetMapper.selectCount());
        dataSetService.importDataSetDefinitionList(null);
        dataSetService.importDataSetDefinitionList(Collections.emptyList());
    }

    @Test
    public void testImportDataSetDefinitions_ignoresExtraFields() {
        // 新键名的定义带上编号、版本号、审计字段等多余字段：绑定时忽略，不采用
        AjDataSetDefinitionBO definition = definition("{\"id\":88,\"code\":\"nk1\",\"name\":\"新数据集\",\"description\":\"d\","
                + "\"type\":\"sql\",\"sourceCode\":\"mysql_biz\",\"query\":\"select * from t\","
                + "\"sampleResult\":\"[{\\\"a\\\":1},{\\\"a\\\":2}]\",\"deleted\":true,\"version\":7,"
                + "\"creator\":\"admin\",\"contextData\":{\"x\":1},"
                + "\"dataSetParams\":[{\"id\":1,\"setCode\":\"other\",\"name\":\"p\",\"sampleValue\":\"1\",\"required\":false,\"sort\":1}],"
                + "\"dataSetTransforms\":[{\"id\":2,\"type\":\"dict\",\"transformScript\":\"{\\\"a\\\":{\\\"1\\\":\\\"x\\\"}}\",\"sort\":5}]}");

        dataSetService.importDataSetDefinitionList(Arrays.asList(definition));

        AjDataSetDO imported = dataSetMapper.selectByCode("nk1");
        assertNotEquals(88L, imported.getId());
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
        assertCode(() -> dataSetService.containsDataSetDefinitionScript(Arrays.asList(ajShape)), AJ_DATA_SET_DEFINITION_INVALID);
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ajShape)), AJ_DATA_SET_DEFINITION_INVALID);
        // 2. 参数里用 AJ 的 paramName：参数名为空，不合法
        AjDataSetDefinitionBO ajParam = definition("{\"code\":\"aj2\",\"name\":\"x\",\"type\":\"sql\","
                + "\"dataSetParams\":[{\"paramName\":\"p\",\"validationRules\":\"x\"}]}");
        assertCode(() -> dataSetService.containsDataSetDefinitionScript(Arrays.asList(ajParam)), AJ_DATA_SET_DEFINITION_INVALID);
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ajParam)), AJ_DATA_SET_DEFINITION_INVALID);
        assertEquals(0, dataSetMapper.selectCount());

        // 3. AJ 的参数、转换数组键（含两类脚本）不读：判断含脚本和导入看到的是同一份对象，都当成没有参数、转换，
        // 脚本既不会被导入，也不会绕过脚本权限
        AjDataSetDefinitionBO ajArrays = definition("{\"code\":\"aj3\",\"name\":\"x\",\"type\":\"sql\","
                + "\"dataSetParamDtoList\":[{\"paramName\":\"p\",\"validationRules\":\"x\"}],"
                + "\"dataSetTransformDtoList\":[{\"transformType\":\"javaBean\",\"transformScript\":\"x\"}]}");
        assertNull(ajArrays.getDataSetParams());
        assertNull(ajArrays.getDataSetTransforms());
        assertFalse(dataSetService.containsDataSetDefinitionScript(Arrays.asList(ajArrays)));
        dataSetService.importDataSetDefinitionList(Arrays.asList(ajArrays));
        assertTrue(dataSetParamMapper.selectListBySetCode("aj3").isEmpty());
        assertTrue(dataSetTransformMapper.selectListBySetCode("aj3").isEmpty());
        // 4. 新键名里的两类脚本：判断为含脚本
        AjDataSetDefinitionBO validation = sqlDefinition("nk2").setDataSetParams(Collections.singletonList(
                new AjDataSetDefinitionBO.Param().setName("p").setValidationScript("x")));
        AjDataSetDefinitionBO groovy = sqlDefinition("nk3").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("javaBean").setTransformScript("x")));
        assertTrue(dataSetService.containsDataSetDefinitionScript(Arrays.asList(validation)));
        assertTrue(dataSetService.containsDataSetDefinitionScript(Arrays.asList(groovy)));
    }

    @Test
    public void testImportDataSetDefinitions_status() {
        // 只认 status（0 开启、1 关闭）；没有 status 时默认开启；enableFlag 不参与
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("st0").setStatus(0),
                sqlDefinition("st1").setStatus(1),
                sqlDefinition("stn"),
                definition("{\"code\":\"ef0\",\"name\":\"x\",\"type\":\"sql\",\"enableFlag\":0}"),
                definition("{\"code\":\"ef1\",\"name\":\"x\",\"type\":\"sql\",\"enableFlag\":1,\"status\":1}"),
                definition("{\"code\":\"ef2\",\"name\":\"x\",\"type\":\"sql\",\"enableFlag\":2,\"status\":0}")));

        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("st0").getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), dataSetMapper.selectByCode("st1").getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("stn").getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("ef0").getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), dataSetMapper.selectByCode("ef1").getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("ef2").getStatus());

        // status 不是 0、1：定义不合法，整批不导入
        AjDataSetDefinitionBO badStatus = sqlDefinition("st2").setStatus(2);
        AjDataSetDefinitionBO ok = sqlDefinition("st3");
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ok, badStatus)), AJ_DATA_SET_DEFINITION_INVALID);
        assertNull(dataSetMapper.selectByCode("st3"));
        assertEquals(6, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetDefinitions_missingParamAndTransformArrays() {
        // 定义缺 dataSetParams、dataSetTransforms（null）或为空列表：按没有参数、转换导入
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("na1").setSourceCode("ds1").setQuery("select 1"),
                sqlDefinition("na2").setDataSetParams(Collections.emptyList()).setDataSetTransforms(Collections.singletonList(
                        new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{}"))),
                sqlDefinition("na3").setDataSetTransforms(Collections.emptyList()).setDataSetParams(Collections.singletonList(
                        new AjDataSetDefinitionBO.Param().setName("p").setSort(1)))));

        assertNotNull(dataSetMapper.selectByCode("na1"));
        assertTrue(dataSetParamMapper.selectListBySetCode("na1").isEmpty());
        assertTrue(dataSetTransformMapper.selectListBySetCode("na1").isEmpty());
        assertTrue(dataSetParamMapper.selectListBySetCode("na2").isEmpty());
        assertEquals(1, dataSetTransformMapper.selectListBySetCode("na2").size());
        assertEquals(1, dataSetParamMapper.selectListBySetCode("na3").size());
        assertTrue(dataSetTransformMapper.selectListBySetCode("na3").isEmpty());
        // 含脚本判断同样把缺数组当成空
        assertFalse(dataSetService.containsDataSetDefinitionScript(Arrays.asList(sqlDefinition("na4"))));
    }

    @Test
    public void testImportDataSetDefinitions_nullElements() {
        // 定义、参数、转换里有 null 元素：格式不正确，整批不导入（与缺省、空列表不同）
        List<AjDataSetDefinitionBO.Param> nullParam = new ArrayList<>();
        nullParam.add(null);
        List<AjDataSetDefinitionBO.Transform> nullTransform = new ArrayList<>();
        nullTransform.add(null);
        AjDataSetDefinitionBO ok = sqlDefinition("ne0");
        for (AjDataSetDefinitionBO bad : Arrays.asList(null, sqlDefinition("ne1").setDataSetParams(nullParam),
                sqlDefinition("ne2").setDataSetTransforms(nullTransform))) {
            assertCode(() -> dataSetService.containsDataSetDefinitionScript(Arrays.asList(ok, bad)), AJ_DATA_SET_DEFINITION_INVALID);
            assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(ok, bad)), AJ_DATA_SET_DEFINITION_INVALID);
        }
        assertEquals(0, dataSetMapper.selectCount());

        // 不可变列表（List.of 不允许查询 null）也能正常转换
        AjDataSetDefinitionBO immutable = sqlDefinition("ne3")
                .setDataSetParams(immutableList(new AjDataSetDefinitionBO.Param().setName("p")))
                .setDataSetTransforms(immutableList());
        assertFalse(dataSetService.containsDataSetDefinitionScript(immutableList(immutable)));
        dataSetService.importDataSetDefinitionList(immutableList(immutable));
        assertTrue(dataSetParamMapper.selectListBySetCode("ne3").get(0).getRequired()); // required 缺省按必填
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dataSetMapper.selectByCode("ne3").getStatus()); // status 缺省开启
    }

    @Test
    public void testImportDataSetDefinitions_duplicateCodeInSameBatch() {
        // 同一批里编码重复：只导入第一个；已存在的编码按批量查询的结果跳过
        dataSetService.createDataSet(sqlReq("dup0", "select old"));
        dataSetService.importDataSetDefinitionList(Arrays.asList(
                sqlDefinition("dup1").setName("第一个").setQuery("select 1"),
                sqlDefinition("dup1").setName("第二个").setQuery("select 2"),
                sqlDefinition("dup0").setName("已存在").setQuery("select new")));

        assertEquals("第一个", dataSetMapper.selectByCode("dup1").getName());
        assertEquals("select old", dataSetMapper.selectByCode("dup0").getQuery());
        assertEquals(2, dataSetMapper.selectCount());
    }

    @Test
    public void testImportDataSetDefinitions_sortsAndRequired() {
        // 参数、转换的 sort 乱序、缺失，required 缺失
        AjDataSetDefinitionBO definition = sqlDefinition("ord1").setSourceCode("ds1").setQuery("select 1")
                .setDataSetParams(Arrays.asList(new AjDataSetDefinitionBO.Param().setName("b").setSort(2).setRequired(false),
                        new AjDataSetDefinitionBO.Param().setName("c"), new AjDataSetDefinitionBO.Param().setName("a").setSort(1)))
                .setDataSetTransforms(Arrays.asList(
                        new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{\"y\":{}}").setSort(3),
                        new AjDataSetDefinitionBO.Transform().setType("dict").setTransformScript("{\"x\":{}}").setSort(1)));

        dataSetService.importDataSetDefinitionList(Arrays.asList(definition));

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
        AjDataSetDefinitionBO noCode = sqlDefinition(null);
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(noCode)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO longCode = sqlDefinition(StrUtil.repeat('c', 51));
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(longCode)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badType = sqlDefinition("bt").setType("excel");
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(badType)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badTransform = sqlDefinition("bt2").setDataSetTransforms(Collections.singletonList(
                new AjDataSetDefinitionBO.Transform().setType("python").setTransformScript("x")));
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(badTransform)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO noParamName = sqlDefinition("bt3").setDataSetParams(Collections.singletonList(
                new AjDataSetDefinitionBO.Param().setSampleValue("1")));
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(noParamName)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badStatus = sqlDefinition("bt4").setStatus(9);
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(badStatus)), AJ_DATA_SET_DEFINITION_INVALID);
        assertEquals(0, dataSetMapper.selectCount());
    }

    @Test
    public void testContainsScript() {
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

        assertFalse(dataSetService.containsDataSetDefinitionScript(Arrays.asList(plain, empty, dictWithText)));
        assertTrue(dataSetService.containsDataSetDefinitionScript(Arrays.asList(plain, js)));
        assertTrue(dataSetService.containsDataSetDefinitionScript(Arrays.asList(groovy)));
        assertTrue(dataSetService.containsDataSetDefinitionScript(Arrays.asList(empty, rule)));
        assertFalse(dataSetService.containsDataSetDefinitionScript(null));
        assertFalse(dataSetService.containsDataSetDefinitionScript(Collections.emptyList()));

        // 与导入同一套校验：定义不合法、HTTP 数据集的请求信息不合法时抛出，不当成「不含脚本」放行
        assertCode(() -> dataSetService.containsDataSetDefinitionScript(Arrays.asList(plain, null)), AJ_DATA_SET_DEFINITION_INVALID);
        AjDataSetDefinitionBO badHttp = sqlDefinition("i").setType("http").setQuery("{}");
        assertCode(() -> dataSetService.containsDataSetDefinitionScript(Arrays.asList(plain, badHttp)), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertCode(() -> dataSetService.importDataSetDefinitionList(Arrays.asList(plain, badHttp)), AJ_DATA_SET_HTTP_CONFIG_INVALID);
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

    // ========== 取数：getDataSetDataPage、testDataSet ==========

    private static final String H2_URL = "jdbc:h2:mem:ajext;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1";

    private final List<String> executedSql = new ArrayList<>();

    private AjDataSourceDO source;

    @BeforeEach
    public void setUpExternalDb() throws SQLException {
        try (Connection connection = DriverManager.getConnection(H2_URL, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS biz_order");
            statement.execute("CREATE TABLE biz_order (id int primary key, status varchar(10), name varchar(50))");
            for (int i = 1; i <= 12; i++) {
                statement.execute("INSERT INTO biz_order VALUES (" + i + ", '" + (i % 3 == 0 ? "B" : "A") + "', 'n" + i + "')");
            }
        }
        executedSql.clear();
        useSource("mysql", H2_URL);
        // 查询交给 H2 执行
        when(jdbcManager.query(any(), any(), anyString())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(2);
            executedSql.add(sql);
            return queryH2(sql);
        });
    }

    @AfterEach
    public void tearDownExternalDb() throws SQLException {
        try (Connection connection = DriverManager.getConnection(H2_URL, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS biz_order");
        }
    }

    private void useSource(String type, String jdbcUrl) {
        source = new AjDataSourceDO().setCode("ds1").setName("业务库").setType(type);
        source.setId(1L);
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(source);
        when(dataSourceService.resolveJdbcConfig(source)).thenReturn(
                new AjJdbcConnectionConfig(type, "x.Driver", jdbcUrl, "u", "p"));
    }

    private static List<JSONObject> queryH2(String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(H2_URL, "sa", "");
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            ResultSetMetaData metaData = rs.getMetaData();
            List<JSONObject> rows = new ArrayList<>();
            while (rs.next()) {
                JSONObject row = new JSONObject(true);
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

    // ========== 完整链路：关系型数据源 ==========

    @Test
    public void testGetData_mysqlSource_fullChain() {
        AjDataSetSaveReqVO reqVO = sqlReq("q1", "select id, status, name from biz_order where status = '${status}' and id < ${maxId} order by id");
        reqVO.setParams(params(param("status", "A", null), param("maxId", "100", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"status\":{\"A\":\"正常\",\"B\":\"异常\"}}")));
        createDataSet(reqVO);

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q1", ctx("status", "A", "maxId", 9));

        assertEquals(0, result.getTotal());
        assertEquals(6, result.getList().size()); // id 1..8 中 status = A：1 2 4 5 7 8
        assertEquals("正常", result.getList().get(0).getString("status"));
        assertEquals(1, result.getList().get(0).getIntValue("id"));
        assertEquals(8, result.getList().get(5).getIntValue("id"));
        // 实际执行的是替换后的 SQL
        assertEquals(1, executedSql.size());
        assertTrue(executedSql.get(0).toLowerCase().contains("'a'"), executedSql.get(0));
        assertTrue(executedSql.get(0).contains("9"), executedSql.get(0));
        assertFalse(executedSql.get(0).contains("${"));
        verify(jdbcManager).query(eq(1L), any(), anyString());
    }

    @Test
    public void testGetData_paramsReplacedAsTextLikeAj() {
        // 同源：参数值直接文本替换，不做边界校验，可以改变语句结构（匿名分享同样如此，见 resolveParams 的注释）
        createDataSet(sqlReq("q2", "select * from biz_order where status = '${status}'"));

        assertEquals(12, dataSetService.getDataSetDataPage("q2", ctx("status", "A' or '1'='1")).getList().size());
        assertEquals("select * from biz_order where status = 'A' or '1'='1'", executedSql.get(0));
        // 不限制参数值长度
        assertEquals(0, dataSetService.getDataSetDataPage("q2", ctx("status", cn.hutool.core.util.StrUtil.repeat('a', 600))).getList().size());
    }

    @Test
    public void testGetData_outsideQuoteParamsReplacedAsText() {
        createDataSet(sqlReq("q3", "select * from biz_order where id = ${id}"));

        assertEquals(12, dataSetService.getDataSetDataPage("q3", ctx("id", "1 or 1=1")).getList().size());
        assertEquals(1, dataSetService.getDataSetDataPage("q3", ctx("id", "5")).getList().size());
        assertEquals(Arrays.asList("select * from biz_order where id = 1 or 1=1", "select * from biz_order where id = 5"), executedSql);
    }

    @Test
    public void testGetData_missingParamFollowsSource_nullText() {
        createDataSet(sqlReq("q4", "select * from biz_order where id = ${id}"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q4", null);

        assertEquals(0, result.getList().size()); // id = null
        assertTrue(executedSql.get(0).toLowerCase().contains("null"), executedSql.get(0));
    }

    @Test
    public void testGetData_dynamicTableAndColumn() {
        createDataSet(sqlReq("q5", "select id from ${tbl} order by ${col} desc limit 1"));

        assertEquals(12, dataSetService.getDataSetDataPage("q5", ctx("tbl", "biz_order", "col", "id")).getList().get(0).getIntValue("id"));
        assertEquals(1, dataSetService.getDataSetDataPage("q5", ctx("tbl", "biz_order where 1=1", "col", "id")).getList().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"delete from biz_order", "select * from biz_order; drop table biz_order",
            "select * from biz_order for update", "select * from"})
    public void testGetData_sqlNotValidated_passedToDataSourceLikeAj(String sql) {
        // 同源：不校验语句类型、条数，原样交给数据源执行（能否写入取决于数据源账号的权限、sql.read-only 配置）
        createDataSet(sqlReq("q6", sql));
        doReturn(new ArrayList<>()).when(jdbcManager).query(any(), any(), anyString());

        assertTrue(dataSetService.getDataSetDataPage("q6", null).getList().isEmpty());
        verify(jdbcManager).query(eq(1L), any(), eq(sql));
    }

    @Test
    public void testGetData_placeholderTemplate_resolvedWithoutValidation() {
        createDataSet(sqlReq("q7", "select ${fn}(1)"));
        doReturn(new ArrayList<>()).when(jdbcManager).query(any(), any(), anyString());

        dataSetService.getDataSetDataPage("q7", ctx("fn", "sleep"));

        verify(jdbcManager).query(eq(1L), any(), eq("select sleep(1)"));
    }

    @Test
    public void testGetData_genericJdbcType_executedWithoutDialectCheck() {
        useSource("jdbc", "jdbc:h2:mem:x");
        createDataSet(sqlReq("q8", "select 1"));

        assertEquals(1, dataSetService.getDataSetDataPage("q8", null).getList().size());
        assertEquals(Collections.singletonList("select 1"), executedSql);
    }

    @Test
    public void testGetData_placeholderSemanticsLikeAj() {
        createDataSet(sqlReq("q12", "select * from biz_order where id = ${id} or name = '${name}'"));

        // 同源 PropertyPlaceholderHelper：参数值里的占位符继续解析
        assertEquals(2, dataSetService.getDataSetDataPage("q12", ctx("id", "${other}", "other", "3", "name", "n5")).getList().size());
        assertEquals("select * from biz_order where id = 3 or name = 'n5'", executedSql.get(0));
        // 替换后仍含 ${（占位符没有闭合）、循环引用：参数替换不完整
        assertCode(() -> dataSetService.getDataSetDataPage("q12", ctx("id", "${x", "name", "a")), AJ_DATA_SET_PARAM_INCOMPLETE);
        assertCode(() -> dataSetService.getDataSetDataPage("q12", ctx("id", "${id}", "name", "a")), AJ_DATA_SET_PARAM_INCOMPLETE);
        assertEquals(1, executedSql.size());
    }

    @Test
    public void testResolveParams_likeAj() {
        assertNull(AjDataSetServiceImpl.resolveParams(ctx(), null));
        assertEquals(" ", AjDataSetServiceImpl.resolveParams(ctx(), " "));
        assertEquals("select 1", AjDataSetServiceImpl.resolveParams(null, "select 1"));
        // 参数不存在、参数为 null、contextData 为 null：都替换成 "null"
        assertEquals("a=null,b=null", AjDataSetServiceImpl.resolveParams(ctx("b", null), "a=${a},b=${b}"));
        assertEquals("a=null", AjDataSetServiceImpl.resolveParams(null, "a=${a}"));
        // 非字符串的值按 toString
        assertEquals("a=5,b=true", AjDataSetServiceImpl.resolveParams(ctx("a", 5, "b", true), "a=${a},b=${b}"));
    }

    @Test
    public void testGetData_notExistsAndBlankCode() {
        assertCode(() -> dataSetService.getDataSetDataPage("none", null), AJ_DATA_SET_NOT_EXISTS);
        PageResult<JSONObject> empty = dataSetService.getDataSetDataPage("  ", null);
        assertEquals(0, empty.getTotal());
        assertTrue(empty.getList().isEmpty());
        assertTrue(dataSetService.getDataSetDataPage(null, null).getList().isEmpty());
    }

    @Test
    public void testGetData_disabledDataSetAndDataSource_stillReturnData() {
        // 源 getData 用 selectOne 按编码取，不检查 enable_flag / status：禁用的数据集、关闭的数据源仍可取数
        AjDataSetSaveReqVO reqVO = sqlReq("q9", "select id from biz_order where id = 1");
        reqVO.setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.DISABLE.getStatus());
        createDataSet(reqVO);
        source.setStatus(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.DISABLE.getStatus());

        assertEquals(cn.iocoder.yudao.framework.common.enums.CommonStatusEnum.DISABLE.getStatus(),
                dataSetMapper.selectByCode("q9").getStatus());
        assertEquals(1, dataSetService.getDataSetDataPage("q9", null).getList().size());
    }

    @Test
    public void testGetData_dataSourceMissing() {
        createDataSet(sqlReq("q10", "select 1"));
        // 数据集创建之后，引用的数据源被删除
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenThrow(
                cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(AJ_DATA_SOURCE_NOT_EXISTS));

        assertCode(() -> dataSetService.getDataSetDataPage("q10", null), AJ_DATA_SOURCE_NOT_EXISTS);
    }

    @Test
    public void testGetData_doesNotMutateCallerContext() {
        AjDataSetSaveReqVO reqVO = sqlReq("q11", "select * from biz_order where id = ${id}");
        reqVO.setParams(params(param("id", "1", RULE)));
        createDataSet(reqVO);
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("3"))).thenReturn("4");
        Map<String, Object> context = ctx("id", "3");

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("q11", context);

        assertEquals(4, result.getList().get(0).getIntValue("id")); // 用了 JS 返回的替换值
        assertEquals("3", context.get("id"));
    }

    // ========== 分页 ==========

    @Test
    public void testGetData_mysqlPaging_countAndLimit() {
        createDataSet(sqlReq("p1", "select id from biz_order order by id"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("p1", ctx("pageNo", 2, "pageSize", "5"));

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
        createDataSet(sqlReq("p2", "select id from biz_order order by id"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("p2", ctx("pageNo", "3", "pageSize", 5));

        assertEquals(12, result.getTotal());
        assertEquals(2, result.getList().size());
        assertTrue(executedSql.get(1).endsWith("limit 10,5"), executedSql.get(1));
    }

    @Test
    public void testGetData_noPagingWhenOnlyOneKey() {
        createDataSet(sqlReq("p3", "select id from biz_order order by id"));

        assertEquals(12, dataSetService.getDataSetDataPage("p3", ctx("pageNo", 1)).getList().size());
        assertEquals(12, dataSetService.getDataSetDataPage("p3", ctx("pageSize", 5)).getList().size());
        assertEquals(12, dataSetService.getDataSetDataPage("p3", ctx("pageSize", "abc")).getList().size());
        // 只认 pageNo：旧的 pageNumber 不是分页参数
        assertEquals(12, dataSetService.getDataSetDataPage("p3", ctx("pageNumber", 2, "pageSize", 5)).getList().size());
        assertEquals(4, executedSql.size());
        assertTrue(executedSql.stream().noneMatch(sql -> sql.contains("gaeaExecute") || sql.contains("limit")));
        assertEquals(0, dataSetService.getDataSetDataPage("p3", null).getTotal());
    }

    @Test
    public void testGetData_pagingParamsMustBePositiveIntegers() {
        createDataSet(sqlReq("p4", "select id from biz_order order by id"));
        properties.getSql().setMaxRows(100);

        for (Object[] bad : new Object[][]{{0, 5}, {-1, 5}, {1, 0}, {1, -5}, {"abc", 5}, {1, "x"}, {"1.5", 5}, {1, 2.5},
                {"", 5}, {1, 101}, {1, "1000000"}, {null, 5}, {"99999999999", 5}, {" ", " "}, {"1e2", 5}}) {
            assertCode(() -> dataSetService.getDataSetDataPage("p4", ctx("pageNo", bad[0], "pageSize", bad[1])), AJ_DATA_SET_PAGE_INVALID);
        }
        assertTrue(executedSql.isEmpty(), "参数不合法时不能执行任何查询：" + executedSql);
        // pageSize 恰好等于 max-rows：允许；整数值的 Double、带空格的数字也认
        assertEquals(12, dataSetService.getDataSetDataPage("p4", ctx("pageNo", 1, "pageSize", 100)).getTotal());
        assertEquals(5, dataSetService.getDataSetDataPage("p4", ctx("pageNo", " 1 ", "pageSize", 5.0)).getList().size());
        // 默认不限制 max-rows（同源）：pageSize 不设上限
        properties.getSql().setMaxRows(0);
        assertEquals(12, dataSetService.getDataSetDataPage("p4", ctx("pageNo", 1, "pageSize", 1000000)).getList().size());
    }

    @Test
    public void testGetData_pagingNotSupportedForOtherRelationalTypes() {
        useSource("postgresql", "jdbc:postgresql://h/db");
        createDataSet(sqlReq("p5", "select id from biz_order order by id"));

        // 同源：total 只支持 MySQL，其他关系型数据源带分页参数抛错
        assertCode(() -> dataSetService.getDataSetDataPage("p5", ctx("pageNo", 1, "pageSize", 5)), AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        verify(jdbcManager, never()).query(any(), any(), anyString());
        // 不带分页参数时正常
        assertEquals(12, dataSetService.getDataSetDataPage("p5", null).getList().size());
    }

    @Test
    public void testGetData_pagingSqlWithTrailingLineComment() {
        // 末尾的行注释不能吞掉后面的 limit 与右括号
        createDataSet(sqlReq("p6", "select id from biz_order order by id -- 末尾注释"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("p6", ctx("pageNo", 1, "pageSize", 3));

        assertEquals(12, result.getTotal());
        assertEquals(3, result.getList().size());
    }

    // ========== 参数校验（JS） ==========

    @Test
    public void testGetData_paramVerification() {
        AjDataSetSaveReqVO reqVO = sqlReq("v1", "select * from biz_order where status = '${status}'");
        reqVO.setParams(params(param("status", "A", RULE), param("other", "x", null)));
        createDataSet(reqVO);

        // 通过：只有校验规则非空的参数才会调用脚本
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("A"))).thenReturn(true);
        assertEquals(8, dataSetService.getDataSetDataPage("v1", ctx("status", "A")).getList().size());
        verify(scriptExecutor, times(1)).validateParam(anyString(), any());

        // 不通过
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("B"))).thenReturn(false);
        assertCode(() -> dataSetService.getDataSetDataPage("v1", ctx("status", "B")), AJ_DATA_SET_PARAM_VERIFY_FAILED);

        // 返回字符串：替换参数值
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("x"))).thenReturn("B");
        assertEquals(4, dataSetService.getDataSetDataPage("v1", ctx("status", "x")).getList().size());

        // 返回 null：按不通过处理
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("n"))).thenReturn(null);
        assertCode(() -> dataSetService.getDataSetDataPage("v1", ctx("status", "n")), AJ_DATA_SET_PARAM_VERIFY_FAILED);

        // 未提供的参数：校验收到空串
        when(scriptExecutor.validateParam(eq(RULE), sampleItem(""))).thenReturn(true);
        assertEquals(0, dataSetService.getDataSetDataPage("v1", ctx()).getList().size()); // 替换为 'null'
        verify(scriptExecutor).validateParam(eq(RULE), sampleItem(""));
    }

    @Test
    public void testGetData_nullContext_replacedValueKept() {
        // 调用方没传参数（Excel 等传 null）：按空参数处理，JS 校验返回的替换值仍用于参数替换
        AjDataSetSaveReqVO reqVO = sqlReq("v3", "select * from biz_order where status = '${status}'");
        reqVO.setParams(params(param("status", "A", RULE)));
        createDataSet(reqVO);
        when(scriptExecutor.validateParam(eq(RULE), sampleItem(""))).thenReturn("B");

        assertEquals(4, dataSetService.getDataSetDataPage("v3", null).getList().size());
        assertEquals("select * from biz_order where status = 'B'", executedSql.get(0));
        verify(scriptExecutor).validateParam(eq(RULE), sampleItem(""));
    }

    @Test
    public void testGetData_replacedValueUsedAsTextLikeAj() {
        AjDataSetSaveReqVO reqVO = sqlReq("v2", "select * from biz_order where status = '${status}'");
        reqVO.setParams(params(param("status", "A", RULE)));
        createDataSet(reqVO);
        when(scriptExecutor.validateParam(eq(RULE), any())).thenReturn("A' or '1'='1");

        assertEquals(12, dataSetService.getDataSetDataPage("v2", ctx("status", "A")).getList().size());
        assertEquals("select * from biz_order where status = 'A' or '1'='1'", executedSql.get(0));
    }

    // ========== 数据转换 ==========

    @Test
    public void testTransform_dict() {
        AjDataSetSaveReqVO reqVO = sqlReq("t1", "select 1");
        reqVO.setTransforms(transforms(
                transform("dict", "{\"status\":{\"A\":\"正常\",\"B\":\"\"},\"code\":{\"1\":\"一\",\"2\":\"二\"},\"gone\":{\"x\":\"y\"}}")));
        createDataSet(reqVO);
        JSONObject row1 = JSON.parseObject("{\"status\":\"A\",\"code\":1,\"name\":\"n\"}");
        JSONObject row2 = JSON.parseObject("{\"status\":\"B\",\"code\":3,\"name\":\"m\"}");
        JSONObject row3 = new JSONObject();
        row3.put("status", null);
        row3.put("code", 2);
        doReturn(new ArrayList<>(Arrays.asList(row1, row2, row3))).when(jdbcManager).query(any(), any(), anyString());

        List<JSONObject> data = dataSetService.getDataSetDataPage("t1", null).getList();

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

        // 数据里出现的字段，映射不是对象：执行时报配置错误
        assertCode(() -> AjDataSetServiceImpl.transformDict("{\"s\":\"x\"}",
                new ArrayList<>(Collections.singletonList(JSON.parseObject("{\"s\":\"A\"}")))), AJ_DATA_SET_DICT_INVALID);
        // 整体不是 JSON 对象：即使没有数据也报错
        assertCode(() -> AjDataSetServiceImpl.transformDict("not json", new ArrayList<>()), AJ_DATA_SET_DICT_INVALID);
    }

    @Test
    public void testTransform_dictBlankScriptKeepsData() {
        JSONObject row = JSON.parseObject("{\"a\":1}");
        assertSame(row, AjDataSetServiceImpl.transformDict("  ", new ArrayList<>(Arrays.asList(row))).get(0));
        assertSame(row, AjDataSetServiceImpl.transformDict(null, new ArrayList<>(Arrays.asList(row))).get(0));
    }

    @Test
    public void testTransform_dictSkipsNullRowsAndNullData() {
        // JS、Groovy 转换可能返回含 null 的行：跳过，不空指针
        JSONObject row = JSON.parseObject("{\"s\":\"A\"}");
        List<JSONObject> data = AjDataSetServiceImpl.transformDict("{\"s\":{\"A\":\"正常\"}}",
                new ArrayList<>(Arrays.asList(null, row)));
        assertNull(data.get(0));
        assertEquals("正常", data.get(1).getString("s"));
        assertNull(AjDataSetServiceImpl.transformDict("{\"s\":{}}", null));
    }

    @Test
    public void testParseHttpResult_nullAndBlank() {
        // 空响应（响应体为 null 时转成的 "null"，以及 null、空白）：同非 JSON，返回一个空对象
        for (String text : new String[]{"null", null, "", "   "}) {
            List<JSONObject> data = AjDataSetServiceImpl.parseHttpResult(text);
            assertEquals(1, data.size());
            assertTrue(data.get(0).isEmpty());
        }
    }

    @Test
    public void testTransform_chainInOrder_jsDictGroovy() {
        AjDataSetSaveReqVO reqVO = sqlReq("t2", "select 1");
        reqVO.setTransforms(transforms(transform("js", "JS1"), transform("dict", "{\"v\":{\"js\":\"字典\"}}"),
                transform("javaBean", "GROOVY1")));
        createDataSet(reqVO);
        JSONObject original = JSON.parseObject("{\"v\":\"orig\"}");
        doReturn(new ArrayList<>(Arrays.asList(original))).when(jdbcManager).query(any(), any(), anyString());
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

        List<JSONObject> data = dataSetService.getDataSetDataPage("t2", null).getList();

        assertEquals(1, data.size());
        assertTrue(data.get(0).getBooleanValue("g"));
        InOrderCheck.verifyOrder(scriptExecutor);
    }

    /**
     * 校验 js 先于 groovy 调用
     */
    private static final class InOrderCheck {

        static void verifyOrder(cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor executor) {
            org.mockito.InOrder inOrder = inOrder(executor);
            inOrder.verify(executor).transformJs(eq("JS1"), any());
            inOrder.verify(executor).transformGroovy(eq("GROOVY1"), any());
        }

    }

    @Test
    public void testTransform_blankScriptsSkipped() {
        AjDataSetSaveReqVO reqVO = sqlReq("t3", "select id from biz_order where id = 1");
        reqVO.setTransforms(transforms(transform("js", ""), transform("javaBean", null)));
        createDataSet(reqVO);

        assertEquals(1, dataSetService.getDataSetDataPage("t3", null).getList().size());
        verifyNoInteractions(scriptExecutor);
    }

    // ========== HTTP 数据集 ==========

    private static String httpConfig(String url, String method, String header, String body) {
        JSONObject config = new JSONObject(true);
        config.put("apiUrl", url);
        config.put("method", method);
        config.put("header", header);
        config.put("body", body);
        return config.toJSONString();
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet() {
        createDataSet(httpReq("h1", httpConfig("http://api.example.com/data?id=${id}", "POST",
                "{\"X-Token\":\"${token}\",\"Accept\":\"application/json\"}", "{\"q\":\"${q}\"}")));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[{\"a\":1},{\"a\":2}]"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("h1", ctx("id", "7", "token", "t-1", "q", "hello"));

        assertEquals(2, result.getList().size());
        assertEquals(2, result.getList().get(1).getIntValue("a"));
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/data?id=7"), eq("POST"), headers.capture(), eq("{\"q\":\"hello\"}"));
        assertEquals("t-1", headers.getValue().get("X-Token"));
        assertEquals("application/json", headers.getValue().get("Accept"));
        // HTTP 数据集不需要数据源
        verifyNoInteractions(dataSourceService);
        verify(jdbcManager, never()).query(any(), any(), anyString());
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_emptyBodyDefaultsToBraces() {
        createDataSet(httpReq("h2", httpConfig("http://api.example.com/x", "GET", "", "")));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"k\":\"v\"}"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("h2", null);

        assertEquals(1, result.getList().size()); // 对象响应：单行
        assertEquals("v", result.getList().get(0).getString("k"));
        verify(httpExecutor).execute(eq("http://api.example.com/x"), eq("GET"), eq(new LinkedHashMap<String, String>()), eq("{}"));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_paramsReplacedAsTextLikeAj() {
        createDataSet(httpReq("h3", httpConfig("http://api.example.com/x?a=${a}", "GET", "{\"X-A\":\"${b}\"}", "${c}")));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        dataSetService.getDataSetDataPage("h3", ctx("a", "1&b=2", "b", "x y", "c", "a\r\nb"));

        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/x?a=1&b=2"), eq("GET"), headers.capture(), eq("a\r\nb"));
        assertEquals("x y", headers.getValue().get("X-A"));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_headerTextReplacedBeforeParse() {
        createDataSet(httpReq("h4", httpConfig("http://api.example.com/x", "GET", "{\"X-Token\":\"${t}\"}", "")));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        // 同源 analysisHttpConfig：先替换请求头文本再解析 JSON，参数值里的引号会改变 JSON 结构
        dataSetService.getDataSetDataPage("h4", ctx("t", "a\",\"Authorization\":\"Bearer x"));

        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(anyString(), anyString(), headers.capture(), any());
        assertEquals(2, headers.getValue().size());
        assertEquals("a", headers.getValue().get("X-Token"));
        assertEquals("Bearer x", headers.getValue().get("Authorization"));
        // 替换后不是合法 JSON
        assertCode(() -> dataSetService.getDataSetDataPage("h4", ctx("t", "\"")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpDataSet_headerAndBodyWrittenAsObject() {
        // 请求信息里请求头、请求体直接写成 JSON 对象（不是字符串）：取其 JSON 文本，同源 fastjson getString
        createDataSet(httpReq("h4o", "{\"apiUrl\":\"http://api.example.com/x\",\"method\":\"POST\","
                + "\"header\":{\"X-Token\":\"${t}\"},\"body\":{\"q\":\"${t}\"}}"));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        dataSetService.getDataSetDataPage("h4o", ctx("t", "v"));

        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/x"), eq("POST"), headers.capture(), eq("{\"q\":\"v\"}"));
        assertEquals("v", headers.getValue().get("X-Token"));
    }

    @Test
    public void testGetData_httpDataSet_responseParsing() {
        createDataSet(httpReq("h5", httpConfig("http://api.example.com/x", "GET", "", "")));

        // 同源 executeHttp：响应体（RestTemplate 按 Object 转换的结果）先转成 JSON 文本，对象一行，对象数组每个元素一行
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("  [ {\"a\":1}, {\"a\":2} ]  "));
        assertEquals(2, dataSetService.getDataSetDataPage("h5", null).getList().size());
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[]"));
        assertTrue(dataSetService.getDataSetDataPage("h5", null).getList().isEmpty());
        // 空响应体（null）、JSON 字符串（即使内容像对象）、数字、布尔：返回一个空对象
        for (Object body : new Object[]{null, jsonBody("\"plain text\""), jsonBody("\"{\\\"a\\\":1}\""), jsonBody("123"), jsonBody("true")}) {
            when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(body);
            List<JSONObject> data = dataSetService.getDataSetDataPage("h5", null).getList();
            assertEquals(1, data.size(), String.valueOf(body));
            assertTrue(data.get(0).isEmpty(), String.valueOf(body));
        }
        // 数字经 Jackson 转换：小数为 Double（同源，超出 double 精度的小数会丢精度），大整数保持精确
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(
                jsonBody("{\"f\":0.1,\"big\":12345678901234567890.123,\"bi\":123456789012345678901234567890}"));
        JSONObject numbers = dataSetService.getDataSetDataPage("h5", null).getList().get(0);
        assertEquals(0, new java.math.BigDecimal("0.1").compareTo(numbers.getBigDecimal("f")));
        assertEquals(0, new java.math.BigDecimal("1.2345678901234567E19").compareTo(numbers.getBigDecimal("big")));
        assertEquals(new java.math.BigInteger("123456789012345678901234567890"), numbers.getBigInteger("bi"));
        // 数组元素不是对象：源抛出未处理的异常，这里按解析失败
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[1,2]"));
        assertCode(() -> dataSetService.getDataSetDataPage("h5", null), AJ_DATA_SET_RESULT_PARSE_FAILED);
    }

    @Test
    public void testGetData_httpDataSet_pagingNotSupported() {
        createDataSet(httpReq("h6", httpConfig("http://api.example.com/x", "GET", "", "")));

        // 同源：total 对 HTTP 类型抛错
        assertCode(() -> dataSetService.getDataSetDataPage("h6", ctx("pageNo", 1, "pageSize", 5)), AJ_DATA_SET_PAGE_NOT_SUPPORTED);
        verifyNoInteractions(httpExecutor);
    }

    @Test
    public void testGetData_httpDataSet_executorFailurePropagates() {
        createDataSet(httpReq("h7", httpConfig("http://api.example.com/down", "GET", "", "")));
        ServiceException denied = cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                AJ_DATA_SOURCE_CONNECTION_FAILED, "refused");
        when(httpExecutor.execute(eq("http://api.example.com/down"), anyString(), any(), any())).thenThrow(denied);

        assertCode(() -> dataSetService.getDataSetDataPage("h7", null), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    // ========== HTTP、Elasticsearch SQL 数据源 ==========

    private void useHttpSource(String type, JSONObject config) {
        source = new AjDataSourceDO().setCode("ds1").setName("接口").setType(type);
        source.setId(2L);
        when(dataSourceService.getRequiredDataSourceByCode("ds1")).thenReturn(source);
        when(dataSourceService.resolveHttpConfig(source)).thenReturn(AjHttpRequestConfig.of(config));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_httpTypeDataSource_queryIsBody() {
        JSONObject config = JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/api/${path}\",\"method\":\"POST\","
                + "\"header\":\"{\\\"Content-Type\\\":\\\"application/json\\\",\\\"X-Id\\\":\\\"${id}\\\"}\",\"body\":\"ignored\"}");
        useHttpSource("http", config);
        createDataSet(sqlReq("hs1", "{\"user\":\"${user}\"}"));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"data\":1}"));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("hs1", ctx("path", "list", "id", "9", "user", "bob"));

        assertEquals(1, result.getList().size());
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        // 请求体是数据集的 query（已替换），不是数据源配置里的 body
        verify(httpExecutor).execute(eq("https://gw.example.com/api/list"), eq("POST"), headers.capture(), eq("{\"user\":\"bob\"}"));
        assertEquals("9", headers.getValue().get("X-Id"));
        verify(jdbcManager, never()).query(any(), any(), anyString());
    }

    @Test
    public void testGetData_httpTypeDataSource_urlParamReplacedAsText() {
        useHttpSource("http", JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/${p}\",\"method\":\"GET\",\"header\":\"\",\"body\":\"\"}"));
        createDataSet(sqlReq("hs2", "{}"));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{}"));

        dataSetService.getDataSetDataPage("hs2", ctx("p", "a/../b?x=1"));

        verify(httpExecutor).execute(eq("https://gw.example.com/a/../b?x=1"), eq("GET"), any(), eq("{}"));
    }

    @Test
    public void testGetData_httpTypeDataSource_pagingNotSupported() {
        useHttpSource("http", JSON.parseObject("{\"apiUrl\":\"https://gw.example.com/x\",\"method\":\"GET\",\"header\":\"\",\"body\":\"\"}"));
        createDataSet(sqlReq("hs3", "{}"));

        assertCode(() -> dataSetService.getDataSetDataPage("hs3", ctx("pageNo", 1, "pageSize", 5)), AJ_DATA_SET_PAGE_NOT_SUPPORTED);
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testGetData_elasticsearchSql() {
        useHttpSource("elasticsearch_sql", JSON.parseObject("{\"apiUrl\":\"http://es.example.com:9200/_sql?format=json\","
                + "\"method\":\"POST\",\"header\":\"{\\\"Content-Type\\\":\\\"application/json\\\"}\",\"body\":\"{}\"}"));
        createDataSet(sqlReq("es1", "{\"query\":\"select a, b from t where a > ${a}\"}"));
        // 同源 Elasticsearch SQL 按 JSONObject 接收响应体
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class))).thenReturn(jsonBody(
                "{\"columns\":[{\"name\":\"a\",\"type\":\"long\"},{\"name\":\"b\",\"type\":\"keyword\"},{\"name\":\"c\"}],"
                        + "\"rows\":[[1,\"x\",1.5],[2,null,{\"k\":1}]]}", JSONObject.class));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("es1", ctx("a", "0"));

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
        useHttpSource("elasticsearch_sql", JSON.parseObject("{\"apiUrl\":\"http://es.example.com:9200/_sql\",\"method\":\"POST\","
                + "\"header\":\"\",\"body\":\"\"}"));
        createDataSet(sqlReq("es2", "{\"query\":\"select 1\"}"));
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class)))
                .thenReturn(jsonBody("{\"columns\":[],\"rows\":[]}", JSONObject.class));

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("es2", ctx("pageNo", 1, "pageSize", 5));
        assertEquals(0, result.getTotal());
        assertTrue(result.getList().isEmpty());

        // 没有 columns、rows：源空指针（ANALYSIS_DATA_ERROR），这里按解析失败
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class)))
                .thenReturn(jsonBody("{\"error\":\"x\"}", JSONObject.class));
        assertCode(() -> dataSetService.getDataSetDataPage("es2", null), AJ_DATA_SET_RESULT_PARSE_FAILED);
        // 空响应体：源返回 null，这里统一为空列表
        when(httpExecutor.execute(anyString(), anyString(), any(), any(), eq(JSONObject.class))).thenReturn(null);
        assertTrue(dataSetService.getDataSetDataPage("es2", null).getList().isEmpty());
        verify(httpExecutor, never()).execute(anyString(), anyString(), any(), any());
    }

    // ========== 测试预览 ==========

    private AjDataSetTestReqVO testReq(String sql) {
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("sql").setSourceCode("ds1").setQuery(sql);
        return reqVO;
    }

    @Test
    public void testTestDataSet_usesSampleValues() {
        AjDataSetTestReqVO reqVO = testReq("select id, status from biz_order where status = '${status}' and id <= ${maxId} order by id");
        reqVO.setParams(params(param("status", "B", null), param("maxId", "6", null)));
        reqVO.setTransforms(transforms(transform("dict", "{\"status\":{\"B\":\"异常\"}}")));

        PageResult<JSONObject> result = dataSetService.testDataSet(reqVO);

        assertEquals(2, result.getList().size()); // id 3、6
        assertEquals("异常", result.getList().get(0).getString("status"));
        assertEquals(0, result.getTotal());
        assertEquals(0, dataSetMapper.selectCount()); // 预览不落库
    }

    @Test
    public void testTestDataSet_responseIsPageResult() {
        AjDataSetTestReqVO reqVO = testReq("select id from biz_order where id <= 2 order by id");

        PageResult<JSONObject> result = dataSetService.testDataSet(reqVO);

        // 按 Spring MVC 的 Jackson 序列化：统一为 PageResult 的 {total, list}（源 OriginalDataDto 的 data 改名为 list），无分页时 total 为 0
        Map<?, ?> json = JsonUtils.parseObject(JsonUtils.toJsonString(result), Map.class);
        assertEquals(new HashSet<>(Arrays.asList("total", "list")), json.keySet());
        assertEquals(0, ((Number) json.get("total")).intValue());
        assertEquals(2, ((List<?>) json.get("list")).size());
        assertEquals(1, ((Number) ((Map<?, ?>) ((List<?>) json.get("list")).get(0)).get("id")).intValue());

        // 空结果：list 是 []、total 是 0，都不为 null
        Map<?, ?> empty = JsonUtils.parseObject(JsonUtils.toJsonString(
                dataSetService.testDataSet(testReq("select id from biz_order where id < 0"))), Map.class);
        assertEquals(0, ((Number) empty.get("total")).intValue());
        assertEquals(Collections.emptyList(), empty.get("list"));
    }

    @Test
    public void testTestDataSet_samePolicyAsGetData() {
        // 同源：预览与取数一样直接文本替换、不校验语句
        AjDataSetTestReqVO injection = testReq("select * from biz_order where status = '${status}'");
        injection.setParams(params(param("status", "A' or '1'='1", null)));
        assertEquals(12, dataSetService.testDataSet(injection).getList().size());
        // 参数没有提供示例项：按 "null" 替换；示例项为空串：替换成空串
        AjDataSetTestReqVO noSample = testReq("select * from biz_order where id = ${id}");
        noSample.setParams(params(param("id", null, null)));
        assertEquals(0, dataSetService.testDataSet(noSample).getList().size());
        assertEquals("select * from biz_order where id = null", executedSql.get(1));
        AjDataSetTestReqVO blankSample = testReq("select * from biz_order where status = '${status}'");
        blankSample.setParams(params(param("status", "", null)));
        assertEquals(0, dataSetService.testDataSet(blankSample).getList().size());
        assertEquals("select * from biz_order where status = ''", executedSql.get(2));
    }

    @Test
    public void testTestDataSet_paging() {
        AjDataSetTestReqVO reqVO = testReq("select id from biz_order order by id");
        reqVO.setParams(params(param("pageNo", "2", null), param("pageSize", "4", null)));

        PageResult<JSONObject> result = dataSetService.testDataSet(reqVO);

        assertEquals(12, result.getTotal());
        assertEquals(4, result.getList().size());
        assertEquals(5, result.getList().get(0).getIntValue("id"));

        reqVO.setParams(params(param("pageNo", "0", null), param("pageSize", "4", null)));
        assertCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_PAGE_INVALID);
    }

    @Test
    public void testTestDataSet_scriptsWithPermission() {
        grantScriptPermission(true);
        AjDataSetTestReqVO reqVO = testReq("select id from biz_order where id = ${id}");
        reqVO.setParams(params(param("id", "1", RULE)));
        reqVO.setTransforms(transforms(transform("js", "JS1")));
        when(scriptExecutor.validateParam(eq(RULE), sampleItem("1"))).thenReturn("2");
        when(scriptExecutor.transformJs(eq("JS1"), any())).thenAnswer(invocation -> invocation.getArgument(1));

        PageResult<JSONObject> result = dataSetService.testDataSet(reqVO);

        assertEquals(2, result.getList().get(0).getIntValue("id")); // 示例项被校验脚本替换为 2
        verify(scriptExecutor).transformJs(eq("JS1"), any());
        // 预览请求里的参数对象不应被调用方感知到副作用以外的改动：示例项被替换是源行为（verification 写回 dto）
    }

    @SuppressWarnings("unchecked")
    @Test
    public void testTestDataSet_httpType() {
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("http").setQuery(httpConfig("http://api.example.com/x?k=${k}", "GET", "", ""));
        reqVO.setParams(params(param("k", "v1", null)));
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("{\"ok\":true}"));

        PageResult<JSONObject> result = dataSetService.testDataSet(reqVO);

        assertTrue(result.getList().get(0).getBooleanValue("ok"));
        verify(httpExecutor).execute(eq("http://api.example.com/x?k=v1"), eq("GET"), any(), eq("{}"));

        reqVO.setQuery("not json");
        assertCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testHttpDataSet_lenientJsonAcceptedLikeAj() {
        // 同源 fastjson 宽松解析：键不带引号、单引号、请求体写成对象。保存、测试预览、取数、导入都接受
        String lenient = "{apiUrl:'http://api.example.com/x?k=${k}', method:'POST', header:{'X-A':'1'}, body:{'a':1}}";
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[{\"ok\":1}]"));

        // 1. 测试预览
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("http").setQuery(lenient);
        reqVO.setParams(params(param("k", "v1", null)));
        assertEquals(1, dataSetService.testDataSet(reqVO).getList().size());
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor).execute(eq("http://api.example.com/x?k=v1"), eq("POST"), headers.capture(), eq("{\"a\":1}"));
        assertEquals("1", headers.getValue().get("X-A"));

        // 2. 保存后按编码取数
        AjDataSetSaveReqVO saveReqVO = httpReq("hl1", lenient);
        saveReqVO.setParams(params(param("k", "v2", null)));
        createDataSet(saveReqVO);
        dataSetService.getDataSetDataPage("hl1", ctx("k", "v3"));
        verify(httpExecutor).execute(eq("http://api.example.com/x?k=v3"), eq("POST"), any(), eq("{\"a\":1}"));

        // 3. 导入数据集定义：HTTP 请求信息写成宽松 JSON 时原样导入
        dataSetService.importDataSetDefinitionList(Collections.singletonList(
                new AjDataSetDefinitionBO().setCode("hl2").setName("x").setType("http").setQuery(lenient)));
        assertEquals(lenient, dataSetMapper.selectByCode("hl2").getQuery()); // 原样保存，不改写

        // 4. 不是 JSON 对象（数组、纯文本）仍然拒绝；缺 apiUrl 拒绝
        reqVO.setQuery("['http://api.example.com/x']");
        assertCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertCode(() -> dataSetService.createDataSet(httpReq("hl3", "{method:'GET'}")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testHttpDataSet_lenientHeaderAndInvalidConfig() {
        when(httpExecutor.execute(anyString(), anyString(), any(), any())).thenReturn(jsonBody("[{\"ok\":1}]"));

        // 1. 外层是标准 JSON，请求头字符串是 AJ 宽松写法（单引号、键不带引号）、含未加引号的参数占位符：
        // 同源先替换参数再用 fastjson 解析，测试预览、保存后取数都接受
        String query = httpConfig("http://api.example.com/x", "GET", "{'X-A':'1', XB:'2', \"X-Num\":${num}}", "");
        AjDataSetTestReqVO reqVO = new AjDataSetTestReqVO();
        reqVO.setType("http").setQuery(query);
        reqVO.setParams(params(param("num", "123", null)));
        assertEquals(1, dataSetService.testDataSet(reqVO).getList().size());
        createDataSet(httpReq("hh1", query));
        dataSetService.getDataSetDataPage("hh1", ctx("num", "456"));
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(httpExecutor, times(2)).execute(eq("http://api.example.com/x"), eq("GET"), headers.capture(), any());
        assertEquals("1", headers.getAllValues().get(0).get("X-A"));
        assertEquals("2", headers.getAllValues().get(0).get("XB"));
        assertEquals("123", headers.getAllValues().get(0).get("X-Num"));
        assertEquals("456", headers.getAllValues().get(1).get("X-Num"));

        // 2. 请求信息带注释、键不带引号，请求头是单引号字符串：保存时校验通过，取数可用
        createDataSet(httpReq("hh2", "{apiUrl:'http://api.example.com/y', /* AJ 注释 */ method:'GET', header:\"{'X-C':'3'}\", body:''}"));
        dataSetService.getDataSetDataPage("hh2", null);
        verify(httpExecutor).execute(eq("http://api.example.com/y"), eq("GET"), headers.capture(), any());
        assertEquals("3", headers.getValue().get("X-C"));

        // 3. 非法配置：请求信息截断、带多余内容时保存拒绝；请求头不是 JSON 对象、参数为空后不是 JSON 时测试预览拒绝
        assertCode(() -> dataSetService.createDataSet(httpReq("hh3", "{apiUrl:'http://api.example.com/x'")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        assertCode(() -> dataSetService.createDataSet(httpReq("hh4", "{apiUrl:'http://api.example.com/x'} trailing")), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        for (String header : new String[]{"x", "['X-A']"}) {
            reqVO.setQuery(httpConfig("http://api.example.com/x", "GET", header, ""));
            assertCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
        }
        reqVO.setQuery(query).setParams(params(param("num", "", null)));
        assertCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_HTTP_CONFIG_INVALID);
    }

    @Test
    public void testTestDataSet_dictInvalid() {
        AjDataSetTestReqVO reqVO = testReq("select 1");
        reqVO.setTransforms(transforms(transform("dict", "[1,2]")));
        assertCode(() -> dataSetService.testDataSet(reqVO), AJ_DATA_SET_DICT_INVALID);
    }

    // ========== 真实脚本执行器：JS 参数校验、JS → 字典 → Groovy 转换链 ==========
    // 本类的脚本执行器是 Mock；这一组用例把它的三个方法委托给真实实例，真实执行 JS、Groovy（执行器本身见 AjScriptExecutorTest）

    private static final AjScriptExecutor REAL_SCRIPT_EXECUTOR = new AjScriptExecutor();

    private static final String OLD_GROOVY_HANDLER = "com.anjiplus.template.gaea.business.modules.datasettransform.service.IGroovyHandler";

    /**
     * JS 校验：示例项转大写后替换参数值；值为 bad 时校验不通过
     */
    private static final String UPPER_RULE = "function verification(p){ if (p.sampleItem == 'bad') { return false; }"
            + " return p.sampleItem.toUpperCase(); }";
    private static final String JS_TOTAL = "function dataTransform(data){ for (var i = 0; i < data.size(); i++) {"
            + " var r = data.get(i); r.put('total', r.get('price') * r.get('qty')); } return data; }";
    private static final String DICT_STATUS = "{\"status\":{\"1\":\"启用\",\"0\":\"停用\"}}";
    /**
     * Groovy：旧接口别名导入；label 依赖 JS 算出的 total 和字典翻译后的 status，验证执行顺序
     */
    private static final String GROOVY_LABEL = "import com.alibaba.fastjson.JSONObject\n"
            + "import " + OLD_GROOVY_HANDLER + " as LegacyHandler\n"
            + "class LabelHandler implements LegacyHandler {\n"
            + "  List<JSONObject> transform(List<JSONObject> data) {\n"
            + "    for (JSONObject r : data) { r.put('label', r.getString('status') + '-' + r.getIntValue('total')) }\n"
            + "    return data\n  }\n}";

    /**
     * Groovy：新接口，显式返回 null
     */
    private static final String GROOVY_RETURN_NULL = "import com.alibaba.fastjson.JSONObject\n"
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
        useRealScriptChain();
        create(scriptChainReq("chain1"));

        Map<String, Object> context = new HashMap<>();
        context.put("kw", "abc");
        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("chain1", context);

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
        useRealScriptChain();
        create(scriptChainReq("chain2"));
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "bad");

        assertCode(() -> dataSetService.getDataSetDataPage("chain2", context), AJ_DATA_SET_PARAM_VERIFY_FAILED);
        verifyNoInteractions(httpExecutor);
    }

    @Test
    public void testTestDataSet_previewUsesSampleValue() {
        useRealScriptChain();
        AjDataSetSaveReqVO saveReqVO = scriptChainReq("chain3");
        AjDataSetTestReqVO testReqVO = new AjDataSetTestReqVO();
        testReqVO.setType(saveReqVO.getType()).setQuery(saveReqVO.getQuery())
                .setParams(saveReqVO.getParams()).setTransforms(saveReqVO.getTransforms());

        PageResult<JSONObject> result = dataSetService.testDataSet(testReqVO);

        verify(httpExecutor).execute(eq("http://api.example.com/q?kw=SAMPLE"), eq("GET"), any(), any());
        assertEquals("启用-20", result.getList().get(0).getString("label"));
    }

    @Test
    public void testGetData_realGroovyErrorReported() {
        useRealScriptChain();
        AjDataSetSaveReqVO reqVO = scriptChainReq("chain4");
        reqVO.getTransforms().set(2, transform("javaBean", "class Broken implements " + OLD_GROOVY_HANDLER + " {"));
        create(reqVO);
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "x");

        assertCode(() -> dataSetService.getDataSetDataPage("chain4", context), AJ_SCRIPT_EXECUTE_ERROR);
    }

    @Test
    public void testGetData_realGroovyReturnsNullThenDict() {
        useRealScriptChain();
        // Groovy 显式返回 null 后再走 dict：按空数据处理，不空指针；结果是空列表而不是 null
        AjDataSetSaveReqVO reqVO = scriptChainReq("chain5");
        reqVO.setTransforms(new ArrayList<>(Arrays.asList(transform("javaBean", GROOVY_RETURN_NULL),
                transform("dict", DICT_STATUS))));
        create(reqVO);
        Map<String, Object> context = new HashMap<>();
        context.put("kw", "abc");

        PageResult<JSONObject> result = dataSetService.getDataSetDataPage("chain5", context);

        assertNotNull(result.getList());
        assertTrue(result.getList().isEmpty());
    }

    @Test
    public void testTestDataSet_realGroovyReturnsNullThenDict() {
        useRealScriptChain();
        AjDataSetTestReqVO testReqVO = new AjDataSetTestReqVO();
        testReqVO.setType("http").setQuery(scriptChainReq("chain6").getQuery())
                .setParams(scriptChainReq("chain6").getParams())
                .setTransforms(Arrays.asList(transform("javaBean", GROOVY_RETURN_NULL), transform("dict", DICT_STATUS),
                        transform("js", JS_TOTAL)));

        PageResult<JSONObject> result = dataSetService.testDataSet(testReqVO);

        // 后面的 dict、JS 都拿到空列表；预览响应的 list 是 []，不是 null
        assertNotNull(result.getList());
        assertTrue(result.getList().isEmpty());
        assertEquals(0, result.getTotal());
    }

    @Test
    public void testVerifyParam_realJs() {
        useRealScriptChain();
        AjDataSetParamVerifyReqVO reqVO = new AjDataSetParamVerifyReqVO();
        reqVO.setName("kw").setSampleValue("abc").setValidationScript(UPPER_RULE);
        assertEquals("ABC", dataSetService.verifyDataSetParam(reqVO));

        reqVO.setSampleValue("bad");
        assertEquals(false, dataSetService.verifyDataSetParam(reqVO));
        // 校验脚本收到完整参数对象
        reqVO.setSetCode("s1").setValidationScript("function verification(p){ return p.setCode + '/' + p.paramName + '/' + p.requiredFlag; }")
                .setRequired(true);
        assertEquals("s1/kw/1", dataSetService.verifyDataSetParam(reqVO));
    }

}
