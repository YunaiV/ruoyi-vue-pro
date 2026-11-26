package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.*;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetParamDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetTransformDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetParamMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetTransformMapper;
import cn.iocoder.yudao.module.report.enums.PermissionConstants;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformStageEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpRequestConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjSqlTemplate;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.web.AjServletUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.IDialect;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.Oracle12cDialect;
import com.baomidou.mybatisplus.extension.plugins.pagination.dialects.PostgreDialect;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.databind.JsonNode;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.mapping.BoundSql;
import org.springframework.stereotype.Service;
import org.springframework.util.PropertyPlaceholderHelper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ 数据集 Service 实现类，移植自 AJ-Report 的 DataSetServiceImpl、DataSetParamServiceImpl、DataSetTransformServiceImpl
 *
 * 与 AJ 原版的差异：
 * 1. 新增、修改、复制、测试预览含 JS、Groovy 脚本的数据集需要脚本权限；没有脚本权限时，修改、测试预览只能沿用库里原有的脚本
 *    （源只要数据集管理权限，能编辑数据集就能写在服务端执行的脚本）
 *    为什么不对齐？脚本在服务端执行、不做沙箱隔离，写脚本等同在服务器上执行任意代码，需要单独授权
 * 2. 修改时版本号必填、编码不可改（源的乐观锁不带版本号时不生效，编码只在页面上禁用）；分页参数必须是正整数，配置了 sql.max-rows 时 pageSize 不超过它
 *    为什么不对齐？不带版本号时并发修改会互相覆盖；编码是报表、大屏引用数据集的键，只靠页面禁用挡不住接口修改
 * 3. 状态用宿主的 status（0 开启、1 关闭），不用源的 enable_flag（1 启用、0 禁用）；导入导出的定义也只用 status，不认 enableFlag
 *    为什么不对齐？同宿主约定，状态统一用 status
 * 4. 编码唯一由应用层校验、删除为逻辑删除、保存时参数和转换按编号比对（diffList）分别新增、修改、删除
 *    （源是 set_code 唯一索引、物理删除、先删后插）
 *    为什么不对齐？同宿主约定
 * 5. 新增、修改 SQL 数据集时校验引用的数据源存在（源保存时不校验，取数时才报错）；导入、复制同源不校验
 *    为什么不对齐？保存时就提示数据源不存在，不用等到取数才发现
 * 6. SQL 数据集的 ${参数} 改为 PreparedStatement 绑定值，参数值不再拼进语句（源是文本替换），规则见 {@link AjSqlTemplate}；
 *    旧模板的写法（引号里的参数、数字、in 列表）照常可用；校验脚本返回的条件片段需要把参数类型声明为 sql
 *    （沿用已有的开放类型字段，不改表）。带校验规则的参数改为或改离 sql 需要脚本权限，它决定脚本返回值会不会成为 SQL 结构，
 *    保存、测试预览同样校验，见 {@link #validateScriptUnchanged}。
 *    HTTP、Elasticsearch SQL 的请求仍按源文本替换
 *    为什么不对齐？后台预览和匿名分享取数都会把访问者传来的参数值带进 SQL，文本替换可以改变语句结构（上游跟进 UP-01）
 * 7. HTTP 请求头 Accept 允许文本（text/html、text/plain 等，q 大于 0）时按文本接收响应体，须是完整的 JSON（源只认 JSON 类型的响应），
 *    见 {@link AjHttpExecutor#acceptsText}、{@link #parseHttpText}
 *    为什么不对齐？部分接口以 text/html、text/plain 返回 JSON（上游 PR !118、!119）；只在配置了这样的 Accept 时生效，其余同源
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjDataSetServiceImpl implements AjDataSetService {

    /**
     * 分页参数名：页码
     */
    private static final String PAGE_NO = "pageNo";
    /**
     * 分页参数名：每页条数
     */
    private static final String PAGE_SIZE = "pageSize";

    /**
     * 分页参数的合法取值：整数，允许 .0 结尾（前端数字转字符串）
     */
    private static final Pattern PAGE_VALUE_PATTERN = Pattern.compile("[0-9]{1,12}(?:\\.0+)?");

    /**
     * 参数占位符，同 AJ-Report 的 ParamsResolverHelper
     */
    private static final String PLACEHOLDER_PREFIX = "${";
    /**
     * 参数占位符解析器：${参数名}
     */
    private static final PropertyPlaceholderHelper PLACEHOLDER_HELPER = new PropertyPlaceholderHelper(PLACEHOLDER_PREFIX, "}");

    /**
     * 脚本特征每一项的类别，见 {@link #buildScriptSignature(List, List)}：脚本转换、其它转换（只占位）、参数校验规则
     */
    private static final String SIGNATURE_SCRIPT_TRANSFORM = "T";
    /**
     * 其它转换（如 dict）：只记类型占位，不记配置，用来比对它与脚本转换的先后
     */
    private static final String SIGNATURE_OTHER_TRANSFORM = "N";
    /**
     * 参数的 JS 校验规则：记参数名和规则
     */
    private static final String SIGNATURE_PARAM_SCRIPT = "P";

    /**
     * 参数类型：SQL 片段。校验脚本的返回值作为语句结构拼入 SQL，见 {@link AjSqlTemplate}
     */
    private static final String PARAM_TYPE_SQL = "sql";

    /**
     * 登录用户变量：当前管理后台登录用户的编号（Long），SQL 里写 ${loginUserId}
     */
    public static final String LOGIN_USER_ID = "loginUserId";
    /**
     * 登录用户变量：用户账号（String），SQL 里写 '${loginUsername}'
     */
    public static final String LOGIN_USERNAME = "loginUsername";
    /**
     * 登录用户变量：用户昵称（String），SQL 里写 '${loginNickname}'
     */
    public static final String LOGIN_NICKNAME = "loginNickname";
    /**
     * 登录用户变量：已开启角色的角色标识（system_role.code）列表，SQL 里写 in (${loginRoleCodes})
     */
    public static final String LOGIN_ROLE_CODES = "loginRoleCodes";
    /**
     * 登录用户变量的参数名：关系型数据源取数时由服务端写入，请求参数、参数默认值、前置处理、校验脚本都不能改写
     */
    static final Set<String> LOGIN_PARAM_NAMES = Collections.unmodifiableSet(new LinkedHashSet<>(
            Arrays.asList(LOGIN_USER_ID, LOGIN_USERNAME, LOGIN_NICKNAME, LOGIN_ROLE_CODES)));

    /**
     * 分页方言：MySQL 同源把 limit 写成文本，不在这里；PostgreSQL、Oracle（12c 起的 OFFSET FETCH）用宿主 MyBatis Plus 的方言
     */
    private static final Map<AjDataSourceTypeEnum, IDialect> PAGE_DIALECTS;

    static {
        Map<AjDataSourceTypeEnum, IDialect> dialects = new EnumMap<>(AjDataSourceTypeEnum.class);
        dialects.put(AjDataSourceTypeEnum.POSTGRESQL, new PostgreDialect());
        dialects.put(AjDataSourceTypeEnum.ORACLE, new Oracle12cDialect());
        PAGE_DIALECTS = Collections.unmodifiableMap(dialects);
    }

    @Resource
    private AjDataSetMapper dataSetMapper;
    @Resource
    private AjDataSetParamMapper dataSetParamMapper;
    @Resource
    private AjDataSetTransformMapper dataSetTransformMapper;

    @Resource
    private AjDataSourceService dataSourceService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Resource
    private AjReportProperties properties;

    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjHttpExecutor httpExecutor;
    @Resource
    private AjScriptExecutor scriptExecutor;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DATA_SET_TYPE, subType = AJ_DATA_SET_CREATE_SUB_TYPE, bizNo = "{{#dataSet.id}}",
            success = AJ_DATA_SET_CREATE_SUCCESS)
    public Long createDataSet(AjDataSetSaveReqVO createReqVO) {
        // 1. 校验引用的数据源存在
        validateDataSourceReference(createReqVO.getType(), createReqVO.getSourceCode());

        // 2. 插入数据集及其参数、转换
        AjDataSetDO dataSet = createDataSet0(createReqVO, true);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSet", dataSet);
        return dataSet.getId();
    }

    /**
     * 新增数据集及其参数、转换：页面新增和导入共用
     *
     * @param checkScriptPermission 含脚本时是否校验脚本权限；导入时由调用方负责，传 false
     */
    private AjDataSetDO createDataSet0(AjDataSetSaveReqVO reqVO, boolean checkScriptPermission) {
        // 1.1 校验内容
        validateContent(reqVO.getType(), reqVO.getQuery());
        // 1.2 校验转换阶段
        validateTransformStages(reqVO.getTransforms());
        // 1.3 含脚本时校验脚本权限
        if (checkScriptPermission && containsScript(reqVO.getParams(), reqVO.getTransforms())) {
            requireScriptPermission();
        }
        // 1.4 校验编码唯一
        validateCodeUnique(reqVO.getCode());

        // 2.1 插入数据集：编号由数据库生成，忽略请求里的编号；版本号由数据库默认值置为 0
        AjDataSetDO dataSet = BeanUtils.toBean(reqVO, AjDataSetDO.class).setId(null)
                .setSampleResult(buildSampleResult(reqVO.getSampleResult())).setVersion(null);
        dataSetMapper.insert(dataSet);
        // 2.2 插入参数、转换
        createDataSetParamList(dataSet.getCode(), reqVO.getParams());
        createDataSetTransformList(dataSet.getCode(), reqVO.getTransforms());
        return dataSet;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DATA_SET_TYPE, subType = AJ_DATA_SET_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = AJ_DATA_SET_UPDATE_SUCCESS)
    public void updateDataSet(AjDataSetSaveReqVO updateReqVO) {
        // 1.1 校验存在、版本号必填；编码不可修改
        AjDataSetDO oldDataSet = validateDataSetExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_DATA_SET_VERSION_REQUIRED);
        }
        if (ObjUtil.notEqual(oldDataSet.getCode(), updateReqVO.getCode())) {
            throw exception(AJ_DATA_SET_IMMUTABLE);
        }
        // 1.2 校验内容、引用的数据源存在
        validateContent(updateReqVO.getType(), updateReqVO.getQuery());
        validateTransformStages(updateReqVO.getTransforms());
        validateDataSourceReference(updateReqVO.getType(), updateReqVO.getSourceCode());
        // 1.3 校验参数、转换的编号在提交里不重复：重复的编号按编号比对时会互相覆盖或误删明细
        validateChildIdsUnique(updateReqVO.getParams(), AjDataSetSaveReqVO.Param::getId, "参数");
        validateChildIdsUnique(updateReqVO.getTransforms(), AjDataSetSaveReqVO.Transform::getId, "转换");
        // 1.4 校验脚本授权：有脚本权限放行；没有则提交的脚本必须和库里逐条一致
        if (!hasScriptPermission()) {
            validateScriptUnchanged(oldDataSet.getCode(), updateReqVO.getParams(), updateReqVO.getTransforms());
        }

        // 2.1 更新数据集：先更新主表，带乐观锁，版本冲突时抛出，不会动到参数、转换
        // 可清空的字段（描述、数据源编码、查询内容、结果样例）由 updateForSave 在为 null 时写入 null
        AjDataSetDO updateObj = BeanUtils.toBean(updateReqVO, AjDataSetDO.class)
                .setSampleResult(buildSampleResult(updateReqVO.getSampleResult()));
        if (dataSetMapper.updateForSave(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        // 2.2 更新参数、转换：按编号比对，新增、修改、删除
        updateDataSetParamList(oldDataSet.getCode(), updateReqVO.getParams());
        updateDataSetTransformList(oldDataSet.getCode(), updateReqVO.getTransforms());

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSet", oldDataSet.setName(updateReqVO.getName()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DATA_SET_TYPE, subType = AJ_DATA_SET_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = AJ_DATA_SET_DELETE_SUCCESS)
    public void deleteDataSet(Long id) {
        // 1. 校验存在
        AjDataSetDO dataSet = validateDataSetExists(id);

        // 2.1 删除数据集（逻辑删除）
        dataSetMapper.deleteById(id);
        // 2.2 删除参数、转换：一并逻辑删除，同编码重新创建时不会带出旧明细
        deleteDataSetParamBySetCode(dataSet.getCode());
        deleteDataSetTransformBySetCode(dataSet.getCode());

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSet", dataSet);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDataSetList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(id -> getSelf().deleteDataSet(id));
    }

    private AjDataSetServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DATA_SET_TYPE, subType = AJ_DATA_SET_COPY_SUB_TYPE, bizNo = "{{#dataSet.id}}",
            success = AJ_DATA_SET_COPY_SUCCESS)
    public Long copyDataSet(AjDataSetCopyReqVO copyReqVO) {
        // 1.1 校验源数据集存在、新编码唯一
        AjDataSetDO source = validateDataSetExists(copyReqVO.getId());
        validateCodeUnique(copyReqVO.getCode());
        // 1.2 校验脚本权限：被复制的数据集含脚本时，复制等于新增一份脚本，需要脚本权限
        List<AjDataSetSaveReqVO.Param> params = BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(source.getCode()),
                AjDataSetSaveReqVO.Param.class);
        List<AjDataSetSaveReqVO.Transform> transforms = BeanUtils.toBean(dataSetTransformMapper.selectListBySetCode(source.getCode()),
                AjDataSetSaveReqVO.Transform.class);
        if (containsScript(params, transforms)) {
            requireScriptPermission();
        }
        // 1.3 校验转换的执行阶段：库里的数据可能绕过了保存时的校验，同保存时报错，不带着坏值写入
        validateTransformStages(transforms);

        // 2.1 复制数据集：版本号由数据库默认值重置为 0，审计字段由宿主按当前用户填充
        AjDataSetDO copy = BeanUtils.toBean(source, AjDataSetDO.class, o -> o.setId(null).setVersion(null)
                .setCode(copyReqVO.getCode()).setName(copyReqVO.getName()));
        copy.clean();
        dataSetMapper.insert(copy);
        // 2.2 复制参数、转换：已按排序查出，按同样顺序插入（编号不沿用源数据集的）
        createDataSetParamList(copy.getCode(), params);
        createDataSetTransformList(copy.getCode(), transforms);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("sourceDataSet", source);
        LogRecordContext.putVariable("dataSet", copy);
        return copy.getId();
    }

    private AjDataSetDO validateDataSetExists(Long id) {
        AjDataSetDO dataSet = id == null ? null : dataSetMapper.selectById(id);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }
        return dataSet;
    }

    private void validateCodeUnique(String setCode) {
        if (dataSetMapper.selectByCode(setCode) != null) {
            throw exception(AJ_DATA_SET_CODE_DUPLICATE);
        }
    }

    /**
     * SQL 数据集引用的数据源必须存在（未删除；关闭的数据源同取数一样允许）；HTTP 数据集不需要数据源
     */
    private void validateDataSourceReference(String setType, String sourceCode) {
        if (AjDataSetTypeEnum.SQL.getType().equals(setType)) {
            dataSourceService.getRequiredDataSourceByCode(sourceCode);
        }
    }

    /**
     * 参数、转换的编号在同一次提交里不能重复（新增项编号为空，不参与）
     */
    private static <T> void validateChildIdsUnique(List<T> items, Function<T, Long> idFunc, String childName) {
        Set<Long> ids = new HashSet<>();
        for (Long id : convertList(items, idFunc, Objects::nonNull)) {
            if (!ids.add(id)) {
                throw exception(AJ_DATA_SET_CHILD_ID_DUPLICATE, childName, id);
            }
        }
    }

    // ==================== 子表（数据集参数） ====================

    /**
     * 新增数据集参数：编号不采用提交的值（复制、导入时来自其它数据集）
     */
    private void createDataSetParamList(String setCode, List<AjDataSetSaveReqVO.Param> params) {
        List<AjDataSetParamDO> list = buildDataSetParamList(setCode, params);
        if (CollUtil.isEmpty(list)) {
            return;
        }
        list.forEach(param -> param.setId(null));
        dataSetParamMapper.insertBatch(list);
    }

    /**
     * 更新数据集参数：按编号和库里的比对，匹配的修改，其余新增；库里有、提交里没有的逻辑删除
     */
    private void updateDataSetParamList(String setCode, List<AjDataSetSaveReqVO.Param> params) {
        // 第一步，对比新老数据，获得添加、修改、删除的列表
        List<AjDataSetParamDO> newList = buildDataSetParamList(setCode, params);
        List<AjDataSetParamDO> oldList = dataSetParamMapper.selectListBySetCode(setCode);
        List<List<AjDataSetParamDO>> diffList = diffList(oldList, newList,
                (oldVal, newVal) -> ObjUtil.equal(oldVal.getId(), newVal.getId()));

        // 第二步，批量添加、修改、删除
        // 新增项带的编号不属于本数据集（库里没有匹配上），置空后插入
        if (CollUtil.isNotEmpty(diffList.get(0))) {
            diffList.get(0).forEach(param -> param.setId(null));
            dataSetParamMapper.insertBatch(diffList.get(0));
        }
        // 可清空的字段（含校验规则）在 DO 上声明为 FieldStrategy.ALWAYS，清空时不会留在库里
        if (CollUtil.isNotEmpty(diffList.get(1))) {
            dataSetParamMapper.updateBatch(diffList.get(1));
        }
        if (CollUtil.isNotEmpty(diffList.get(2))) {
            dataSetParamMapper.deleteByIds(convertList(diffList.get(2), AjDataSetParamDO::getId));
        }
    }

    /**
     * 删除数据集参数（逻辑删除）
     */
    private void deleteDataSetParamBySetCode(String setCode) {
        dataSetParamMapper.deleteBySetCode(setCode);
    }

    /**
     * 构建数据集参数：排序按提交顺序从 1 起；是否必填为空时按必填处理（同 AJ-Report 的 requiredFlag 默认 1）
     */
    private static List<AjDataSetParamDO> buildDataSetParamList(String setCode, List<AjDataSetSaveReqVO.Param> params) {
        List<AjDataSetParamDO> list = new ArrayList<>();
        if (params == null) {
            return list;
        }
        for (int i = 0; i < params.size(); i++) {
            AjDataSetSaveReqVO.Param param = params.get(i);
            AjDataSetParamDO paramDO = new AjDataSetParamDO().setSetCode(setCode)
                    .setName(param.getName()).setDescription(param.getDescription())
                    .setType(param.getType()).setSampleValue(param.getSampleValue())
                    .setRequired(!Boolean.FALSE.equals(param.getRequired()))
                    .setValidationScript(param.getValidationScript())
                    .setSort(i + 1);
            paramDO.setId(param.getId());
            list.add(paramDO);
        }
        return list;
    }

    // ==================== 子表（数据集转换） ====================

    /**
     * 新增数据集转换：编号不采用提交的值（复制、导入时来自其它数据集）
     */
    private void createDataSetTransformList(String setCode, List<AjDataSetSaveReqVO.Transform> transforms) {
        List<AjDataSetTransformDO> list = buildDataSetTransformList(setCode, transforms);
        if (CollUtil.isEmpty(list)) {
            return;
        }
        list.forEach(transform -> transform.setId(null));
        dataSetTransformMapper.insertBatch(list);
    }

    /**
     * 更新数据集转换：按编号和库里的比对，匹配的修改（含顺序号），其余新增；库里有、提交里没有的逻辑删除
     */
    private void updateDataSetTransformList(String setCode, List<AjDataSetSaveReqVO.Transform> transforms) {
        // 第一步，对比新老数据，获得添加、修改、删除的列表
        List<AjDataSetTransformDO> newList = buildDataSetTransformList(setCode, transforms);
        List<AjDataSetTransformDO> oldList = dataSetTransformMapper.selectListBySetCode(setCode);
        List<List<AjDataSetTransformDO>> diffList = diffList(oldList, newList,
                (oldVal, newVal) -> ObjUtil.equal(oldVal.getId(), newVal.getId()));

        // 第二步，批量添加、修改、删除
        // 新增项带的编号不属于本数据集（库里没有匹配上），置空后插入
        if (CollUtil.isNotEmpty(diffList.get(0))) {
            diffList.get(0).forEach(transform -> transform.setId(null));
            dataSetTransformMapper.insertBatch(diffList.get(0));
        }
        // 转换脚本在 DO 上声明为 FieldStrategy.ALWAYS，清空时不会留在库里
        if (CollUtil.isNotEmpty(diffList.get(1))) {
            dataSetTransformMapper.updateBatch(diffList.get(1));
        }
        if (CollUtil.isNotEmpty(diffList.get(2))) {
            dataSetTransformMapper.deleteByIds(convertList(diffList.get(2), AjDataSetTransformDO::getId));
        }
    }

    /**
     * 删除数据集转换（逻辑删除）
     */
    private void deleteDataSetTransformBySetCode(String setCode) {
        dataSetTransformMapper.deleteBySetCode(setCode);
    }

    /**
     * 构建数据集转换：排序按提交顺序从 1 起，即执行顺序；阶段已由 {@link #validateTransformStages(List)} 校验
     */
    private static List<AjDataSetTransformDO> buildDataSetTransformList(String setCode,
                                                                        List<AjDataSetSaveReqVO.Transform> transforms) {
        List<AjDataSetTransformDO> list = new ArrayList<>();
        if (transforms == null) {
            return list;
        }
        for (int i = 0; i < transforms.size(); i++) {
            AjDataSetSaveReqVO.Transform transform = transforms.get(i);
            AjDataSetTransformDO transformDO = new AjDataSetTransformDO().setSetCode(setCode)
                    .setType(transform.getType()).setTransformScript(transform.getTransformScript())
                    .setStage(AjDataSetTransformStageEnum.of(transform.getStage()).getStage()) // 空白按后置写入
                    .setSort(i + 1);
            transformDO.setId(transform.getId());
            list.add(transformDO);
        }
        return list;
    }

    /**
     * 构建结果样例：只留第一行，同源；不是 JSON 数组时保持原样
     */
    private static String buildSampleResult(String sampleResult) {
        if (StrUtil.isBlank(sampleResult)) {
            return sampleResult;
        }
        JsonNode rows = JsonUtils.parseTreeQuietly(sampleResult);
        if (rows == null || !rows.isArray() || rows.size() <= 1) {
            return sampleResult;
        }
        return "[" + rows.get(0) + "]";
    }

    /**
     * 校验 HTTP 请求信息必须是带 apiUrl 的 JSON 对象；数据集类型、转换类型由 VO 的 @InEnum 校验。
     * 同源：请求方式、字典转换配置不在保存时校验，执行时再报错
     */
    private void validateContent(String setType, String query) {
        if (AjDataSetTypeEnum.HTTP.getType().equals(setType)) {
            AjHttpRequestConfig config = parseHttpDataSetConfig(query);
            if (StrUtil.isBlank(config.getApiUrl())) {
                throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "apiUrl 不能为空");
            }
        }
    }

    /**
     * 校验数据转换的执行阶段：取值合法；前置处理只支持 js、javaBean 脚本（输入、输出是查询参数），dict 只用于结果转换
     */
    private static void validateTransformStages(List<AjDataSetSaveReqVO.Transform> transforms) {
        if (CollUtil.isEmpty(transforms)) {
            return;
        }
        for (AjDataSetSaveReqVO.Transform transform : transforms) {
            AjDataSetTransformStageEnum stage = AjDataSetTransformStageEnum.of(transform.getStage());
            if (stage == null) {
                throw exception(AJ_DATA_SET_TRANSFORM_STAGE_INVALID, transform.getStage());
            }
            AjDataSetTransformTypeEnum type = AjDataSetTransformTypeEnum.of(transform.getType());
            if (stage == AjDataSetTransformStageEnum.BEFORE && (type == null || !type.isScript())) {
                throw exception(AJ_DATA_SET_TRANSFORM_STAGE_INVALID, "前置处理只支持 js、javaBean 脚本");
            }
        }
    }

    private static void validateSetType(String setType) {
        if (AjDataSetTypeEnum.of(setType) == null) {
            throw exception(AJ_DATA_SET_TYPE_NOT_SUPPORTED, setType);
        }
    }

    /**
     * 解析 HTTP 数据集的请求信息：query 必须是 JSON 对象，含 apiUrl、method、header、body。
     * 同源用 fastjson 解析，接受 AJ 接受的宽松写法；再转成 {@link AjHttpRequestConfig}，
     * 请求头、请求体写成 JSON 对象时得到其 JSON 文本，同源
     *
     * @param query 请求信息 JSON
     * @return 请求信息
     */
    private static AjHttpRequestConfig parseHttpDataSetConfig(String query) {
        if (StrUtil.isBlank(query)) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求信息不能为空");
        }
        JSONObject config;
        try {
            config = JSON.parseObject(query);
        } catch (RuntimeException ex) { // 不是 JSON，或是数组等非对象
            config = null;
        }
        if (config == null) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求信息不是合法的 JSON 对象");
        }
        return AjHttpRequestConfig.of(config);
    }

    /**
     * 当前用户是否有脚本权限（report:aj:data-set:script）
     */
    private boolean hasScriptPermission() {
        return securityFrameworkService.hasPermission(PermissionConstants.AJ_DATA_SET_SCRIPT);
    }

    /**
     * 校验当前用户有脚本权限，没有则抛出
     */
    private void requireScriptPermission() {
        if (!hasScriptPermission()) {
            throw exception(AJ_DATA_SET_SCRIPT_FORBIDDEN);
        }
    }

    /**
     * 是否脚本转换：js、javaBean（Groovy）类型，且脚本非空；dict 不算脚本
     */
    private static boolean isScriptTransform(String type, String transformScript) {
        AjDataSetTransformTypeEnum typeEnum = AjDataSetTransformTypeEnum.of(type);
        return typeEnum != null && typeEnum.isScript() && StrUtil.isNotBlank(transformScript);
    }

    /**
     * 是否含脚本：任一参数的 JS 校验规则非空，或任一转换是脚本转换。空元素跳过（请求会先经 VO 的 @NotNull 拦下）
     */
    private static boolean containsScript(List<AjDataSetSaveReqVO.Param> params, List<AjDataSetSaveReqVO.Transform> transforms) {
        if (CollUtil.isNotEmpty(params) && anyMatch(params,
                param -> param != null && StrUtil.isNotBlank(param.getValidationScript()))) {
            return true;
        }
        return CollUtil.isNotEmpty(transforms) && anyMatch(transforms,
                transform -> transform != null && isScriptTransform(transform.getType(), transform.getTransformScript()));
    }

    /**
     * 脚本特征里的执行阶段：空白按后置，不认识的取值原样保留（不会与合法取值相等）
     */
    private static String normalizeStage(String stage) {
        AjDataSetTransformStageEnum stageEnum = AjDataSetTransformStageEnum.of(stage);
        return stageEnum != null ? stageEnum.getStage() : stage;
    }

    /**
     * 参数类型是否声明为 SQL 片段：去掉首尾空白后忽略大小写等于 sql（类型是开放字符串，页面可手工输入）
     */
    private static boolean isSqlFragmentType(String type) {
        return PARAM_TYPE_SQL.equalsIgnoreCase(StrUtil.trim(type));
    }

    /**
     * 没有脚本权限的人修改、测试预览已有数据集：提交的脚本内容必须和库里一致，见 {@link #buildScriptSignature(List, List)}。
     * 多一条、少一条、改一个字、调整脚本转换之间或与 dict 之间的顺序都算变化；带校验规则的参数改为或改离 sql 类型、
     * 脚本在前置处理与后置转换之间搬移也算
     */
    private void validateScriptUnchanged(String setCode, List<AjDataSetSaveReqVO.Param> params,
                                         List<AjDataSetSaveReqVO.Transform> transforms) {
        // 1. 库里的脚本特征
        List<String> oldSignature = buildScriptSignature(
                convertList(dataSetParamMapper.selectListBySetCode(setCode),
                        item -> new String[]{item.getName(), item.getValidationScript(), item.getType()}),
                convertList(dataSetTransformMapper.selectListBySetCode(setCode),
                        item -> new String[]{item.getType(), item.getTransformScript(), item.getStage()}));
        // 2. 提交的脚本特征
        List<String> newSignature = buildScriptSignature(
                convertList(params, item -> new String[]{item.getName(), item.getValidationScript(), item.getType()}),
                convertList(transforms, item -> new String[]{item.getType(), item.getTransformScript(), item.getStage()}));
        // 3. 不一致即视为修改了脚本
        if (ObjUtil.notEqual(oldSignature, newSignature)) {
            throw exception(AJ_DATA_SET_SCRIPT_FORBIDDEN);
        }
    }

    /**
     * 构建脚本特征。比对脚本本身，以及脚本在转换链里的位置：
     * 1. 转换链里有脚本转换（js、javaBean 且脚本非空）时，按执行顺序记录每一个转换：脚本转换记类型、脚本；
     *    其它转换（dict 等）只记类型占位，不记配置（字典配置不是脚本，可以改）。每个转换都记执行阶段（空白按后置），
     *    前置、后置之间搬移会改变脚本的输入输出，算修改。
     *    所以 dict 与脚本转换之间的先后调整、在链里增删 dict 都算修改（会改变脚本的输入或输出）；
     *    链里没有脚本转换时 dict 不影响任何脚本，不参与
     * 2. 参数的 JS 校验规则按「参数名 + 规则 + 是否 SQL 片段」排序后比对，参数的先后顺序不影响。
     *    是否 SQL 片段决定脚本返回值会不会成为 SQL 结构，见 {@link #isSqlFragmentType(String)}；
     *    只记规范化后的是否，int 与空等普通类型之间的修改不算；没有校验规则的参数不参与
     * 每一项按「长度:内容」拼接（见 {@link #buildSignatureEntry(String...)}），参数名、脚本里带换行也不会和相邻字段混淆
     *
     * @param params     [参数名, 校验规则, 参数类型]
     * @param transforms [转换类型, 转换脚本, 执行阶段]，已按执行顺序排列
     * @return 脚本特征
     */
    private static List<String> buildScriptSignature(List<String[]> params, List<String[]> transforms) {
        // 1. 转换链：有脚本转换时保持执行顺序，记录每个转换的位置
        List<String> signature = new ArrayList<>();
        if (anyMatch(transforms, transform -> isScriptTransform(transform[0], transform[1]))) {
            for (String[] transform : transforms) {
                String stage = normalizeStage(transform[2]);
                signature.add(isScriptTransform(transform[0], transform[1])
                        ? buildSignatureEntry(SIGNATURE_SCRIPT_TRANSFORM, transform[0], transform[1], stage)
                        : buildSignatureEntry(SIGNATURE_OTHER_TRANSFORM, transform[0], stage));
            }
        }
        // 2. 参数校验规则：排序后追加，与参数顺序无关
        List<String> paramEntries = new ArrayList<>();
        for (String[] param : params) {
            if (StrUtil.isNotBlank(param[1])) {
                paramEntries.add(buildSignatureEntry(SIGNATURE_PARAM_SCRIPT, param[0], param[1],
                        String.valueOf(isSqlFragmentType(param[2]))));
            }
        }
        Collections.sort(paramEntries);
        signature.addAll(paramEntries);
        return signature;
    }

    /**
     * 脚本特征的一项：各部分按「长度:内容」拼接，null 按空串。
     * 不能用分隔符直接拼接：参数名 "p\nA"、规则 "B" 和参数名 "p"、规则 "A\nB" 拼出来一样，会把改过的规则当成没改
     */
    private static String buildSignatureEntry(String... parts) {
        StringBuilder entry = new StringBuilder();
        for (String part : parts) {
            String value = StrUtil.nullToEmpty(part);
            entry.append(value.length()).append(':').append(value);
        }
        return entry.toString();
    }

    @Override
    public AjDataSetRespVO getDataSetDetail(Long id) {
        AjDataSetDO dataSet = id == null ? null : dataSetMapper.selectById(id);
        if (dataSet == null) {
            return null;
        }
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode(dataSet.getCode());
        List<AjDataSetTransformDO> transforms = dataSetTransformMapper.selectListBySetCode(dataSet.getCode());
        return BeanUtils.toBean(dataSet, AjDataSetRespVO.class)
                .setParams(BeanUtils.toBean(params, AjDataSetSaveReqVO.Param.class))
                .setTransforms(BeanUtils.toBean(transforms, AjDataSetSaveReqVO.Transform.class));
    }

    @Override
    public PageResult<AjDataSetDO> getDataSetPage(AjDataSetPageReqVO pageReqVO) {
        return dataSetMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AjDataSetDO> getDataSetListByStatus(Integer status) {
        return dataSetMapper.selectListByStatus(status);
    }

    @Override
    public AjDataSetCodeRespVO getDataSetByCode(String setCode) {
        AjDataSetDO dataSet = StrUtil.isBlank(setCode) ? null : dataSetMapper.selectByCode(setCode);
        if (dataSet == null) {
            return null;
        }
        List<AjDataSetParamDO> params = dataSetParamMapper.selectListBySetCode(dataSet.getCode());
        return new AjDataSetCodeRespVO().setCode(dataSet.getCode()).setName(dataSet.getName())
                .setDescription(dataSet.getDescription()).setType(dataSet.getType())
                .setSampleFields(parseSampleResultFields(dataSet.getSampleResult()))
                .setDataSetParams(BeanUtils.toBean(params, AjDataSetCodeRespVO.Param.class));
    }

    /**
     * 结果样例第一行的字段名集合，同源
     */
    private static Set<String> parseSampleResultFields(String sampleResult) {
        if (StrUtil.isBlank(sampleResult)) {
            return null;
        }
        try {
            JSONArray rows = JSON.parseArray(sampleResult);
            if (rows != null && !rows.isEmpty()) {
                return rows.getJSONObject(0).keySet();
            }
        } catch (RuntimeException ex) {
            log.warn("[parseSampleResultFields][结果样例无法解析：{}]", ex.getMessage());
        }
        return null;
    }

    @Override
    public PageResult<JSONObject> testDataSet(AjDataSetTestReqVO testReqVO) {
        // 1.1 校验脚本权限：请求里出现 JS/Groovy 转换或 JS 校验规则时，测试预览会执行脚本，需要脚本权限；
        // 例外：有修改权限、没有脚本权限的人修改已有数据集的非脚本字段后测试预览，提交的脚本和库里一致时放行
        // （执行的是有脚本权限的人保存过的脚本；保存时 updateDataSet 同样要求脚本不变）
        if (containsScript(testReqVO.getParams(), testReqVO.getTransforms()) && !hasScriptPermission()) {
            if (testReqVO.getId() == null
                    || !securityFrameworkService.hasPermission(PermissionConstants.AJ_DATA_SET_UPDATE)) {
                throw exception(AJ_DATA_SET_SCRIPT_FORBIDDEN);
            }
            AjDataSetDO dataSet = validateDataSetExists(testReqVO.getId());
            validateScriptUnchanged(dataSet.getCode(), testReqVO.getParams(), testReqVO.getTransforms());
        }
        // 1.2 校验内容、转换阶段
        validateContent(testReqVO.getType(), testReqVO.getQuery());
        validateTransformStages(testReqVO.getTransforms());

        // 2. 测试取数
        return execute(null, testReqVO.getType(), testReqVO.getSourceCode(), testReqVO.getQuery(),
                testReqVO.getParams(), testReqVO.getTransforms(), null, true);
    }

    @Override
    public Object verifyDataSetParam(AjDataSetParamVerifyReqVO verifyReqVO) {
        AjDataSetSaveReqVO.Param param = BeanUtils.toBean(verifyReqVO, AjDataSetSaveReqVO.Param.class);
        AjScriptExecutor.VerificationParam verificationParam = buildVerificationParam(verifyReqVO.getSetCode(), param);
        return scriptExecutor.validateParam(param.getValidationScript(), verificationParam);
    }

    @Override
    public PageResult<JSONObject> getDataSetDataPage(String setCode, Map<String, Object> contextData) {
        if (StrUtil.isBlank(setCode)) {
            return PageResult.empty();
        }
        // 1. 校验数据集存在：同源，按编码取，不检查数据集的状态
        AjDataSetDO dataSet = dataSetMapper.selectByCode(setCode);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }

        // 2. 取数
        List<AjDataSetSaveReqVO.Param> params = BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(setCode), AjDataSetSaveReqVO.Param.class);
        List<AjDataSetSaveReqVO.Transform> transforms = BeanUtils.toBean(dataSetTransformMapper.selectListBySetCode(setCode), AjDataSetSaveReqVO.Transform.class);
        // 复制一份：参数校验会改写参数值（JS 返回替换值），不改动调用方传入的 Map；
        // 调用方没传参数时按空参数处理（同源 contextData.getOrDefault(参数名, "")），JS 校验返回的替换值才能用于参数替换
        Map<String, Object> context = contextData == null ? new LinkedHashMap<>() : new LinkedHashMap<>(contextData);
        return execute(setCode, dataSet.getType(), dataSet.getSourceCode(), dataSet.getQuery(), params, transforms, context, false);
    }

    /**
     * 取数流程，同源：参数校验 → 参数替换 → 按数据源类型执行 → 数据转换；正式取数、测试预览共用。
     * 在源的基础上增加（参考 AJ-Report Pro）：参数校验前执行前置处理；关系型数据源写入登录用户变量
     *
     * @param setCode     数据集编码，传给 JS 参数校验；测试预览时为 null
     * @param transforms  数据转换，已按执行顺序排列；按执行阶段分为前置处理、后置转换
     * @param preview     是否测试预览：参数值取示例值（同源 testTransform），不使用调用方传入的参数
     * @param contextData 查询参数；preview 为 true 时忽略
     */
    private PageResult<JSONObject> execute(String setCode, String setType, String sourceCode, String query,
                                        List<AjDataSetSaveReqVO.Param> params, List<AjDataSetSaveReqVO.Transform> transforms,
                                        Map<String, Object> contextData, boolean preview) {
        validateSetType(StrUtil.blankToDefault(setType, AjDataSetTypeEnum.SQL.getType()));
        // 1.1 数据源：HTTP 数据集不需要数据源，其余按数据源类型执行
        boolean http = AjDataSetTypeEnum.HTTP.getType().equals(setType);
        AjDataSourceDO dataSource = http ? null : dataSourceService.getRequiredDataSourceByCode(sourceCode);
        AjDataSourceTypeEnum type = http ? null : AjDataSourceTypeEnum.of(dataSource.getType());
        if (!http && type == null) {
            throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, dataSource.getType());
        }
        // 1.2 查询参数：预览时没有调用方参数，取示例值。登录用户变量只用于关系型数据源的 SQL 绑定，以服务端为准，
        // 覆盖请求里同名的参数；HTTP、Elasticsearch SQL 的请求发往配置的外部服务，不写入登录身份，同名参数照旧按请求参数替换
        Map<String, Object> loginParams = type != null && type.isJdbc() ? buildLoginParams() : Collections.emptyMap();
        Map<String, Object> context = new LinkedHashMap<>(preview ? buildSampleContext(params) : contextData);
        context.putAll(loginParams);
        // 1.3 前置处理：按排序执行，改写查询参数
        context = transformBefore(filterList(transforms, transform -> AjDataSetTransformStageEnum.isBefore(transform.getStage())),
                context, loginParams);
        // 1.4 校验参数（JS 校验规则）。另记下校验前的原始值，SQL 片段里的占位符使用；
        // 登录用户变量不会成为 SQL 片段，也不采用校验脚本的替换值
        Map<String, Object> rawContext = new HashMap<>(context);
        Set<String> fragmentNames = verifyParams(setCode, params, context, preview);
        fragmentNames.removeAll(LOGIN_PARAM_NAMES);
        context.putAll(loginParams);

        // 2. 参数替换并执行
        PageResult<JSONObject> result;
        if (http) {
            // HTTP 数据集不需要数据源：请求信息在 query 的 JSON 里（同源：把请求信息塞进数据源配置，请求体取其中的 body）
            AjHttpRequestConfig config = parseHttpDataSetConfig(query);
            String body = StrUtil.blankToDefault(config.getBody(), "{}");
            result = executeHttp(AjDataSourceTypeEnum.HTTP.getType(), config.getApiUrl(),
                    config.getMethod(), config.getHeader(), body, context, false);
        } else if (type.isJdbc()) {
            result = executeRelationalDb(dataSource, type, query, context, rawContext, fragmentNames);
        } else {
            AjHttpRequestConfig config = dataSourceService.resolveHttpConfig(dataSource);
            result = executeHttp(type.getType(), config.getApiUrl(), config.getMethod(),
                    config.getHeader(), query, context, type == AjDataSourceTypeEnum.ELASTIC_SEARCH_SQL);
        }

        // 3. 数据转换（后置）
        result.setList(transform(filterList(transforms, transform -> !AjDataSetTransformStageEnum.isBefore(transform.getStage())),
                result.getList()));
        return result;
    }

    /**
     * 前置处理：按顺序执行 js、javaBean 脚本，每一步的输入是上一步改写后的查询参数，见 {@link AjScriptExecutor#transformParams}。
     * 每一步之后重新写入登录用户变量，脚本不能改写；脚本为空的跳过（同后置转换）。
     * 改写后的参数照常经过参数校验和 SQL 绑定：参数值仍只是绑定值，SQL 片段仍只来自声明为 sql 的参数的校验脚本
     *
     * @param transforms  前置处理，已按执行顺序排列
     * @param context     查询参数，已写入登录用户变量
     * @param loginParams 登录用户变量
     * @return 改写后的查询参数
     */
    private Map<String, Object> transformBefore(List<AjDataSetSaveReqVO.Transform> transforms, Map<String, Object> context,
                                                Map<String, Object> loginParams) {
        Map<String, Object> result = context;
        for (AjDataSetSaveReqVO.Transform transform : transforms) {
            // 库里的数据可能绕过了保存时的校验：类型不是脚本的，同保存时一样报错
            AjDataSetTransformTypeEnum type = AjDataSetTransformTypeEnum.of(transform.getType());
            if (type == null || !type.isScript()) {
                throw exception(AJ_DATA_SET_TRANSFORM_STAGE_INVALID, "前置处理只支持 js、javaBean 脚本");
            }
            if (StrUtil.isBlank(transform.getTransformScript())) {
                continue;
            }
            result = new LinkedHashMap<>(scriptExecutor.transformParams(type == AjDataSetTransformTypeEnum.GROOVY,
                    transform.getTransformScript(), result));
            result.putAll(loginParams);
        }
        return result;
    }

    /**
     * 登录用户变量：当前管理后台登录用户的编号、账号、昵称、已开启角色的角色标识，复用宿主的用户、角色服务（角色走缓存）。
     * 参考 AJ-Report Pro 的 ajReportUserId、ajReportUsername、ajReportNickName、ajReportRoles，按芋道的命名改为 login 前缀；
     * 角色取稳定、可查询的 system_role.code 列表，不带角色对象。登录用户变量是 {@link AjSqlTemplate} 的服务端参数，
     * 引号外原样绑定：角色标识 001、1 都是字符串，不按数字串转换。只写入关系型数据源的取数：HTTP 数据集、HTTP、
     * Elasticsearch SQL 数据源的请求发往配置的外部服务，不带登录身份，见 {@link #execute}
     *
     * 匿名分享（见 {@link AjServletUtils#executeAsShare}）、没有登录用户、登录用户不是管理后台用户时：
     * 编号、账号、昵称为 null，角色为空列表。按 {@link AjSqlTemplate} 的规则，引号外的 ${loginUserId} 为 NULL、
     * in (${loginRoleCodes}) 为 in (NULL)；只由登录用户变量组成的 '${loginUsername}' 也写成 NULL，
     * 比较都不成立，查不到数据；与其他文字写在同一个引号里时（如 '%${loginUsername}%'）同其他参数，拼入文本 "null"
     *
     * @return 参数名 → 值，各个值不可修改
     */
    private Map<String, Object> buildLoginParams() {
        // 1. 默认按匿名：没有登录用户
        Map<String, Object> params = new LinkedHashMap<>();
        params.put(LOGIN_USER_ID, null);
        params.put(LOGIN_USERNAME, null);
        params.put(LOGIN_NICKNAME, null);
        params.put(LOGIN_ROLE_CODES, Collections.emptyList());
        // 2. 匿名分享不采用请求里碰巧带着的宿主登录身份；只认管理后台用户
        if (AjServletUtils.isShareExecution()) {
            return params;
        }
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser == null || ObjUtil.notEqual(loginUser.getUserType(), UserTypeEnum.ADMIN.getValue())) {
            return params;
        }
        // 3. 用户信息、角色标识：角色只取开启的，按标识排序，结果稳定
        params.put(LOGIN_USER_ID, loginUser.getId());
        AdminUserRespDTO user = adminUserApi.getUser(loginUser.getId());
        if (user != null) {
            params.put(LOGIN_USERNAME, user.getUsername());
            params.put(LOGIN_NICKNAME, user.getNickname());
        }
        Set<String> roleCodeSet = permissionApi.getEnabledUserRoleCodeList(loginUser.getId());
        if (CollUtil.isNotEmpty(roleCodeSet)) {
            List<String> roleCodes = filterList(roleCodeSet, StrUtil::isNotBlank);
            Collections.sort(roleCodes);
            params.put(LOGIN_ROLE_CODES, Collections.unmodifiableList(roleCodes));
        }
        return params;
    }

    /**
     * 预览用的参数：参数名 → 示例值
     */
    private static Map<String, Object> buildSampleContext(List<AjDataSetSaveReqVO.Param> params) {
        Map<String, Object> context = new HashMap<>();
        if (params != null) {
            params.forEach(param -> context.put(param.getName(), param.getSampleValue()));
        }
        return context;
    }

    /**
     * 参数校验，同源 DataSetParamServiceImpl#verification：
     * 1. contextData 不为 null：参数值取 contextData（缺省为空串）写入示例值。测试预览缺省时保持 null：
     *    同源 testTransform 直接校验示例项，区分 null 与空串；参数值取 contextData，前置处理改写后的值同样校验
     * 2. 只有校验规则非空的参数会调用 JS 校验，脚本的入参是完整的参数对象（同源 DataSetParamDto）；
     *    返回 false 校验不通过；返回字符串则替换参数值（写回 contextData 和示例值）
     * 3. 源对返回 null 会抛空指针，这里按校验不通过处理
     *
     * @param preview 是否测试预览
     * @return SQL 片段参数的参数名：类型声明为 sql、且参数值被校验脚本的返回值替换，见 {@link AjSqlTemplate}
     */
    private Set<String> verifyParams(String setCode, List<AjDataSetSaveReqVO.Param> params, Map<String, Object> contextData,
                                     boolean preview) {
        Set<String> fragmentNames = new HashSet<>();
        if (CollUtil.isEmpty(params)) {
            return fragmentNames;
        }
        for (AjDataSetSaveReqVO.Param param : params) {
            // 1. 参数值取查询参数（已经过前置处理）：正式取数缺省为空串；预览缺省保持 null
            if (contextData != null) {
                Object value = contextData.get(param.getName());
                param.setSampleValue(value != null ? value.toString() : preview ? null : "");
            }
            // 2. 没有校验规则的参数不校验
            if (StrUtil.isBlank(param.getValidationScript())) {
                continue;
            }
            // 3. 执行 JS 校验：false、null 不通过；其他返回值作为替换后的参数值
            Object verification = scriptExecutor.validateParam(param.getValidationScript(), buildVerificationParam(setCode, param));
            if (verification instanceof Boolean) {
                if (!(Boolean) verification) {
                    throw exception(AJ_DATA_SET_PARAM_VERIFY_FAILED);
                }
            } else if (verification == null) {
                throw exception(AJ_DATA_SET_PARAM_VERIFY_FAILED);
            } else {
                if (contextData != null) {
                    contextData.put(param.getName(), verification);
                }
                param.setSampleValue(verification.toString());
                if (isSqlFragmentType(param.getType())) {
                    fragmentNames.add(param.getName());
                }
            }
        }
        return fragmentNames;
    }

    /**
     * 执行关系型数据库查询，同源 executeRelationalDb；带分页参数时先查总数，再拼分页
     * 与源的差异：
     * 1. 参数改为 PreparedStatement 绑定值，见 {@link AjSqlTemplate}
     * 2. 分页在 MySQL 之外增加 PostgreSQL、Oracle（参考 AJ-Report Pro 的数据库适配），用宿主 MyBatis Plus 的分页方言，
     *    偏移量、条数是绑定值；Oracle 用 12c 起的 OFFSET FETCH（ROWNUM 写法会多出一列行号）。其余类型同源不支持分页
     *
     * @param dataSource    数据源
     * @param type          数据源类型，MySQL、PostgreSQL、Oracle 支持分页
     * @param query         查询 SQL，含 ${参数}
     * @param context       查询参数，校验脚本的替换值已写入
     * @param rawContext    校验前的查询参数
     * @param fragmentNames SQL 片段参数的参数名
     * @return 数据：带分页参数时 total 为总数
     */
    private PageResult<JSONObject> executeRelationalDb(AjDataSourceDO dataSource, AjDataSourceTypeEnum type, String query,
                                                       Map<String, Object> context, Map<String, Object> rawContext,
                                                       Set<String> fragmentNames) {
        // 1. 解析连接配置；参数解析成绑定值，不校验语句类型（同源）
        AjJdbcConnectionConfig config = dataSourceService.resolveJdbcConfig(dataSource);
        BoundSql sql = AjSqlTemplate.parse(query, config.getJdbcUrl(), context, rawContext, fragmentNames, LOGIN_PARAM_NAMES);

        // 2. 带分页参数时：先查总数，再拼分页
        PageResult<JSONObject> result = PageResult.empty();
        if (containsPage(context)) {
            // 同源 DataSourceServiceImpl#total：只有 MySQL 类型支持分页；这里另外支持 PostgreSQL、Oracle，其他关系型数据源抛错
            if (type != AjDataSourceTypeEnum.MYSQL && !PAGE_DIALECTS.containsKey(type)) {
                throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, type.getType());
            }
            int pageNo = parsePageValue(context.get(PAGE_NO), PAGE_NO);
            int pageSize = parsePageValue(context.get(PAGE_SIZE), PAGE_SIZE);
            if (properties.getSql().getMaxRows() > 0 && pageSize > properties.getSql().getMaxRows()) {
                throw exception(AJ_DATA_SET_PAGE_INVALID, PAGE_SIZE + " 不能超过 " + properties.getSql().getMaxRows());
            }
            // 换行隔开：语句末尾若是行注释，不会吞掉后面的 limit 或右括号；Oracle 的表别名前不能写 as
            List<JSONObject> count = jdbcManager.query(dataSource.getId(), config, AjSqlTemplate.wrap(sql,
                    "select count(1) as count from (", type == AjDataSourceTypeEnum.ORACLE ? "\n) gaeaExecute" : "\n) as gaeaExecute"));
            result.setTotal(readCount(count));
            long offset = (pageNo - 1L) * pageSize;
            sql = type == AjDataSourceTypeEnum.MYSQL ? AjSqlTemplate.wrap(sql, "", "\n limit " + offset + "," + pageSize)
                    : AjSqlTemplate.paginate(sql, PAGE_DIALECTS.get(type), offset, pageSize);
        }
        // 3. 查询数据行
        result.setList(jdbcManager.query(dataSource.getId(), config, sql));
        return result;
    }

    /**
     * 是否带分页参数：pageNo、pageSize 同时存在
     */
    private static boolean containsPage(Map<String, Object> context) {
        return context != null && context.containsKey(PAGE_NO) && context.containsKey(PAGE_SIZE);
    }

    /**
     * 分页参数必须是正整数
     */
    private static int parsePageValue(Object value, String name) {
        String text = value == null ? "" : value.toString().trim();
        // 只认十进制整数（允许 5.0 这样值为整数的写法，JSON 数字可能被解析成 Double）；不认指数、符号、十六进制
        if (PAGE_VALUE_PATTERN.matcher(text).matches()) {
            BigDecimal number = new BigDecimal(text);
            if (number.signum() > 0 && number.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0) {
                return number.intValueExact();
            }
        }
        throw exception(AJ_DATA_SET_PAGE_INVALID, name + " 必须是正整数");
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
     * 参数替换（HTTP、Elasticsearch SQL 的请求使用；SQL 数据集改为绑定值，见 {@link AjSqlTemplate}），
     * 同 AJ-Report 的 DataSetParamServiceImpl#transform、ParamsResolverHelper#resolveParams：
     * 1. 空白文本原样返回；含 ${ 时用 Spring 的 PropertyPlaceholderHelper 替换，参数值按 {@code param.get(key) + ""} 取，
     *    不存在的参数替换成字符串 "null"；参数值里的占位符会继续解析
     * 2. 替换后仍含 ${（例如占位符没有闭合），报参数替换不完整
     *
     * 注意：与源一致，参数值不做任何转义、边界校验。匿名分享（{@code AjShareAccessController}，PermitAll）取数时
     * 访问者传入的查询参数会进入请求地址、请求头和请求体，Elasticsearch SQL 的语句同样可以被参数改变结构
     *
     * @param context     参数；可为 null（源为 null 时含占位符会空指针，这里按参数不存在处理）
     * @param query       待替换的文本
     * @return 替换后的文本
     */
    static String resolveParams(Map<String, Object> context, String query) {
        if (StrUtil.isBlank(query)) {
            return query;
        }
        if (query.contains(PLACEHOLDER_PREFIX)) {
            try {
                query = PLACEHOLDER_HELPER.replacePlaceholders(query,
                        key -> String.valueOf(context == null ? null : context.get(key)));
            } catch (IllegalArgumentException ex) { // 占位符循环引用
                throw exception(AJ_DATA_SET_PARAM_INCOMPLETE);
            }
        }
        if (query.contains(PLACEHOLDER_PREFIX)) {
            throw exception(AJ_DATA_SET_PARAM_INCOMPLETE);
        }
        return query;
    }

    /**
     * 同源 executeHttp、executeElasticsearchSql（analysisHttpConfig）：
     * 请求地址、请求头文本里的 ${参数} 先用查询参数替换，再把请求头解析成 JSON；请求体是替换后的 query，
     * 由 {@link AjHttpExecutor} 发出
     *
     * @param sourceType 数据源类型：http、elasticsearch_sql，用于分页判断
     * @param elastic    是否按 Elasticsearch SQL 解析结果
     */
    private PageResult<JSONObject> executeHttp(String sourceType, String apiUrl, String method, String header, String body,
                                               Map<String, Object> context, boolean elastic) {
        // 1. 分页：同源 total，Elasticsearch SQL 的 total 为 0；HTTP 类型不支持（源在 default 分支抛错）
        PageResult<JSONObject> result = PageResult.empty();
        if (containsPage(context)) {
            if (!elastic) {
                throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, sourceType);
            }
            result.setTotal(0L);
        }
        // 2. 参数替换：请求体、请求地址、请求头；同源，请求头先替换文本，再解析 JSON
        String requestBody = resolveParams(context, body);
        String url = resolveParams(context, StrUtil.trim(apiUrl));
        Map<String, String> headers = parseHeaders(resolveParams(context, header));
        // 3. 发出请求，解析结果：同源 Elasticsearch SQL 按 JSONObject 接收；HTTP 按 Object 接收，再转成 JSON 文本解析。
        //    请求头 Accept 允许文本时（如接口按 text/html、text/plain 返回 JSON），按文本接收响应体，须是完整的 JSON
        if (elastic) {
            result.setList(parseElasticsearchResult(httpExecutor.execute(url, method, headers, requestBody, JSONObject.class)));
        } else if (AjHttpExecutor.acceptsText(headers)) {
            result.setList(parseHttpText(httpExecutor.execute(url, method, headers, requestBody, String.class)));
        } else {
            result.setList(parseHttpResult(JSON.toJSONString(httpExecutor.execute(url, method, headers, requestBody))));
        }
        return result;
    }

    /**
     * 按文本接收的响应体（请求头 Accept 允许文本时，见 {@link AjHttpExecutor#acceptsText}）的解析：须是完整的 JSON，
     * 之后同 {@link #parseHttpResult}：对象一行、对象数组每个元素一行，字符串、数字、布尔、null 与空响应体是一个空对象。
     * 不是 JSON（如 text/html 的登录页）、被截断、后面还有多余内容的，按解析失败，不当作一个空对象
     *
     * @param text 响应体，可为 null
     * @return 数据行
     */
    static List<JSONObject> parseHttpText(String text) {
        String json = StrUtil.trim(text);
        if (StrUtil.isNotEmpty(json)) {
            try {
                JSON.parse(json);
            } catch (RuntimeException ex) {
                throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(ex.getMessage(), 200));
            }
        }
        return parseHttpResult(json);
    }

    /**
     * 解析请求头：JSON 对象，值转成字符串（null 为空串）；空白表示没有请求头
     */
    private static Map<String, String> parseHeaders(String header) {
        Map<String, String> headers = new HashMap<>();
        if (StrUtil.isBlank(header)) {
            return headers;
        }
        // 同源用 fastjson 解析：请求头里的 JSON 写法（如单引号）与源一致
        try {
            JSONObject json = JSON.parseObject(header);
            if (json != null) {
                json.forEach((key, value) -> headers.put(key, value == null ? "" : String.valueOf(value)));
            }
        } catch (com.alibaba.fastjson.JSONException | ClassCastException ex) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求头不是合法的 JSON 对象");
        }
        return headers;
    }

    /**
     * 同源 executeHttp 的结果解析：响应体（Object）先转成 JSON 文本，{} 开头结尾是单个对象；[] 开头结尾是对象数组；
     * 其他（空响应体为 null、字符串、数字、布尔）是一个空对象。数组元素不是对象时源抛出未处理的异常，这里按解析失败
     *
     * @param text 响应体转成的 JSON 文本，可为 null
     * @return 数据行
     */
    static List<JSONObject> parseHttpResult(String text) {
        String json = StrUtil.trimToEmpty(text);
        try {
            // 1.1 单个对象：作为一行
            if (json.startsWith("{") && json.endsWith("}")) {
                List<JSONObject> result = new ArrayList<>();
                result.add(JSON.parseObject(json));
                return result;
            }
            // 1.2 对象数组：每个元素一行
            if (json.startsWith("[") && json.endsWith("]")) {
                return JSON.parseArray(json, JSONObject.class);
            }
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(ex.getMessage(), 200));
        }
        // 2. 其他：一个空对象，同源
        List<JSONObject> result = new ArrayList<>();
        result.add(new JSONObject());
        return result;
    }

    /**
     * 同源 executeElasticsearchSql 的结果解析：columns 的 name 作键，rows 的每个值取字符串
     *
     * @param body 响应体，null（空响应体）时没有数据（源返回 null，这里统一为空列表）
     * @return 数据行
     */
    static List<JSONObject> parseElasticsearchResult(JSONObject body) {
        List<JSONObject> result = new ArrayList<>();
        if (body == null) {
            return result;
        }
        try {
            // 按列名把每行的值拼成对象，列顺序即字段顺序
            JSONArray columns = body.getJSONArray("columns");
            JSONArray rows = body.getJSONArray("rows");
            for (int i = 0; i < rows.size(); i++) {
                JSONArray row = rows.getJSONArray(i);
                JSONObject jsonObject = new JSONObject(true);
                for (int j = 0; j < row.size(); j++) {
                    // 同源 fastjson 1 的 getString：非 null 取 toString（宿主 fastjson 2 兼容包会把嵌套对象转成 JSON 文本）
                    Object value = row.get(j);
                    jsonObject.put(columns.getJSONObject(j).getString("name"), value == null ? null : value.toString());
                }
                result.add(jsonObject);
            }
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(String.valueOf(ex.getMessage()), 200));
        }
        return result;
    }

    /**
     * 数据转换，同源 DataSetTransformServiceImpl#transform：按顺序依次执行；js、javaBean 交给 {@link AjScriptExecutor}，dict 本地映射
     *
     * @param transforms 转换，已按执行顺序排列
     * @param data       数据行，可为 null（按空数据处理）
     * @return 转换后的数据行
     */
    private List<JSONObject> transform(List<AjDataSetSaveReqVO.Transform> transforms, List<JSONObject> data) {
        List<JSONObject> rows = data == null ? new ArrayList<>() : data;
        if (CollUtil.isEmpty(transforms)) {
            return rows;
        }
        for (AjDataSetSaveReqVO.Transform transform : transforms) {
            // 1. 校验转换类型：库里已存的类型可能不在枚举内
            AjDataSetTransformTypeEnum type = AjDataSetTransformTypeEnum.of(transform.getType());
            if (type == null) {
                throw exception(AJ_DATA_SET_TRANSFORM_TYPE_NOT_SUPPORTED, transform.getType());
            }
            // 2. 按类型执行；脚本为空的 js、javaBean 跳过，同源
            String transformScript = transform.getTransformScript();
            switch (type) {
                case DICT:
                    rows = transformDict(transformScript, rows);
                    break;
                case JS:
                    if (StrUtil.isNotBlank(transformScript)) {
                        rows = scriptExecutor.transformJs(transformScript, rows);
                    }
                    break;
                case GROOVY:
                    if (StrUtil.isNotBlank(transformScript)) {
                        rows = scriptExecutor.transformGroovy(transformScript, rows);
                        // AjGroovyHandler 可以显式返回 null：同入参为 null，按空数据处理，避免后续转换（如 dict）空指针（源会空指针）
                        if (rows == null) {
                            rows = new ArrayList<>();
                        }
                    }
                    break;
            }
        }
        return rows;
    }

    /**
     * 字典转换，同源 DictTransformServiceImpl：转换脚本是 {字段: {键: 显示值}} 的 JSON，
     * 行里该字段的值（toString）命中键就替换为显示值；未命中、显示值为空白、字段值为 null 的保持原样。
     * 映射直接来自转换配置，不依赖宿主字典表。
     * 同源：保存时不校验配置格式；执行时整体不是 JSON 对象、或行里出现的字段对应的映射不是对象，按配置错误抛出
     * （源抛未处理的异常）；字段值为 null、数据行为 null（JS、Groovy 转换可能返回）时跳过（源会空指针）
     */
    static List<JSONObject> transformDict(String dictConfig, List<JSONObject> data) {
        if (StrUtil.isBlank(dictConfig) || data == null) {
            return data;
        }
        // 1. 解析字典映射
        JSONObject mapping = parseDictConfig(dictConfig);
        // 2. 逐行逐字段翻译：只处理映射里有的字段
        for (JSONObject row : data) {
            if (row == null) {
                continue;
            }
            for (String key : new ArrayList<>(row.keySet())) {
                if (!mapping.containsKey(key)) {
                    continue;
                }
                JSONObject dict = getDictMapping(mapping, key);
                Object value = row.get(key);
                if (dict == null || value == null) {
                    continue;
                }
                String display = dict.getString(value.toString());
                if (StrUtil.isNotBlank(display)) {
                    row.put(key, display);
                }
            }
        }
        return data;
    }

    /**
     * 解析字典转换配置：JSON 对象；空白表示不转换。字段的映射在用到时才解析，同源
     *
     * @param dictConfig 字典转换配置 {字段: {键: 显示值}}
     * @return 字段 → 映射
     */
    static JSONObject parseDictConfig(String dictConfig) {
        if (StrUtil.isBlank(dictConfig)) {
            return new JSONObject();
        }
        // 同源用 fastjson 解析：值可以是对象，也可以是对象的 JSON 文本，见 getDictMapping
        JSONObject mapping;
        try {
            mapping = JSON.parseObject(dictConfig);
        } catch (com.alibaba.fastjson.JSONException | ClassCastException ex) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "不是合法的 JSON 对象");
        }
        if (mapping == null) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "不是合法的 JSON 对象");
        }
        return mapping;
    }

    /**
     * 取字段的字典映射，同源 jsonObject.getJSONObject(key)：值是对象或对象的 JSON 文本时可用，否则按配置错误抛出
     */
    private static JSONObject getDictMapping(JSONObject mapping, String key) {
        try {
            return mapping.getJSONObject(key);
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "字段 " + key + " 的映射必须是 {键: 显示值} 对象");
        }
    }

    /**
     * 构建 JS 参数校验的入参：字段名同源 DataSetParamDto（sampleItem、paramName 等），原版校验脚本可以直接用
     */
    private static AjScriptExecutor.VerificationParam buildVerificationParam(String setCode, AjDataSetSaveReqVO.Param param) {
        return new AjScriptExecutor.VerificationParam().setSetCode(setCode)
                .setParamName(param.getName()).setParamDesc(param.getDescription()).setParamType(param.getType())
                .setSampleItem(param.getSampleValue())
                .setRequiredFlag(param.getRequired() == null ? null : (param.getRequired() ? 1 : 0))
                .setValidationRules(param.getValidationScript()).setOrderNum(param.getSort());
    }

    @Override
    public List<AjDataSetDefinitionBO> exportDataSetDefinitionList(Collection<String> setCodes) {
        List<AjDataSetDefinitionBO> definitions = new ArrayList<>();
        if (CollUtil.isEmpty(setCodes)) {
            return definitions;
        }
        for (String setCode : new LinkedHashSet<>(setCodes)) {
            AjDataSetDO dataSet = StrUtil.isBlank(setCode) ? null : dataSetMapper.selectByCode(setCode);
            if (dataSet == null) { // 不存在的编码跳过
                continue;
            }
            definitions.add(BeanUtils.toBean(dataSet, AjDataSetDefinitionBO.class)
                    .setDataSetParams(BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(dataSet.getCode()),
                            AjDataSetDefinitionBO.Param.class))
                    .setDataSetTransforms(BeanUtils.toBean(dataSetTransformMapper.selectListBySetCode(dataSet.getCode()),
                            AjDataSetDefinitionBO.Transform.class)));
        }
        return definitions;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void importDataSetDefinitionList(List<AjDataSetDefinitionBO> definitions) {
        if (CollUtil.isEmpty(definitions)) {
            return;
        }
        // 1. 解析定义并校验：任一定义不合法时整体失败，不会导入一半
        List<AjDataSetSaveReqVO> reqVOs = buildDataSetSaveReqVOList(definitions);

        // 2. 批量查出已存在的编码；同 AJ-Report：已存在同编码的数据集跳过，同一批里重复的编码只导入第一个
        Set<String> existsCodes = convertSet(dataSetMapper.selectListByCodes(
                convertSet(reqVOs, AjDataSetSaveReqVO::getCode)), AjDataSetDO::getCode);
        List<AjDataSetSaveReqVO> createReqVOs = convertList(reqVOs, Function.identity(),
                reqVO -> existsCodes.add(reqVO.getCode())); // 按原顺序，add 成功（不存在、批内首次出现）的才新建

        // 3. 校验要新建的 SQL 数据集引用的数据源存在：同页面新增，只查当前租户的数据源；跳过的数据集不校验
        createReqVOs.forEach(reqVO -> validateDataSourceReference(reqVO.getType(), reqVO.getSourceCode()));

        // 4. 新增数据集
        createReqVOs.forEach(reqVO -> createDataSet0(reqVO, false)); // 权限由调用方负责
    }

    @Override
    public boolean containsDataSetDefinitionScript(List<AjDataSetDefinitionBO> definitions) {
        // 与导入走同一套转换、校验：定义不合法时抛出，不当成「不含脚本」放行；调用方据此在任何写入之前拦下
        List<AjDataSetSaveReqVO> reqVOs = buildDataSetSaveReqVOList(definitions);
        return anyMatch(reqVOs, reqVO -> containsScript(reqVO.getParams(), reqVO.getTransforms()));
    }

    /**
     * 构建数据集保存请求列表：逐个转换、校验数据集定义，再校验内容（HTTP 数据集的请求信息）；任一不合法时抛出
     */
    private List<AjDataSetSaveReqVO> buildDataSetSaveReqVOList(List<AjDataSetDefinitionBO> definitions) {
        List<AjDataSetSaveReqVO> reqVOs = convertList(definitions, AjDataSetServiceImpl::buildDataSetSaveReqVO);
        reqVOs.forEach(reqVO -> {
            validateContent(reqVO.getType(), reqVO.getQuery());
            validateTransformStages(reqVO.getTransforms());
        });
        return reqVOs;
    }

    /**
     * 构建数据集保存请求：由导入的定义转换；导入的内容与页面保存一样，经过同一套长度、类型校验。
     * 编号、版本号、审计字段不在定义里，不会被采用。
     * 参数、转换先按 sort 升序排列（空值排最后，同值保持原顺序），保存时再按此顺序从 1 重新编号
     */
    private static AjDataSetSaveReqVO buildDataSetSaveReqVO(AjDataSetDefinitionBO definition) {
        // 1. 字段同名直接拷贝：定义、参数、转换不能是 null 元素；参数、转换缺省（null）时 convertList 得到空列表
        AjDataSetSaveReqVO reqVO = BeanUtils.toBean(validateDefinitionElement(definition), AjDataSetSaveReqVO.class)
                .setParams(convertList(definition.getDataSetParams(),
                        param -> BeanUtils.toBean(validateDefinitionElement(param), AjDataSetSaveReqVO.Param.class)))
                .setTransforms(convertList(definition.getDataSetTransforms(),
                        transform -> BeanUtils.toBean(validateDefinitionElement(transform), AjDataSetSaveReqVO.Transform.class)));
        if (reqVO.getStatus() == null) {
            reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        }

        // 2. 参数、转换排序
        reqVO.getParams().sort(Comparator.comparing(AjDataSetSaveReqVO.Param::getSort, Comparator.nullsLast(Comparator.naturalOrder())));
        reqVO.getTransforms().sort(Comparator.comparing(AjDataSetSaveReqVO.Transform::getSort, Comparator.nullsLast(Comparator.naturalOrder())));

        // 3. 校验：同页面保存的长度、类型校验
        try {
            ValidationUtils.validate(reqVO);
        } catch (ConstraintViolationException ex) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID,
                    StrUtil.maxLength(ex.getConstraintViolations().iterator().next().getMessage(), 100));
        }
        return reqVO;
    }

    /**
     * 校验数据集定义里的元素（定义、参数、转换）不是 null：dataset.json 里写了 null 元素时，整批不导入
     */
    private static <T> T validateDefinitionElement(T element) {
        if (element == null) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID, "格式不正确");
        }
        return element;
    }

}
