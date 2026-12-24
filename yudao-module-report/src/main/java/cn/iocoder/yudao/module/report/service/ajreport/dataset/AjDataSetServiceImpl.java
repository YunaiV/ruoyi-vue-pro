package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.crypto.digest.DigestUtil;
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
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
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
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformStageEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.cache.AjDataSetResultCache;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http.AjHttpRequestConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjSqlTemplate;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetDefinitionUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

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
 * 5. 新增、修改、导入 SQL 数据集时校验引用的数据源存在且开启（源保存时不校验，取数时才报错）；复制同源不校验
 *    为什么不对齐？保存时就提示数据源不存在，不用等到取数才发现；关闭的数据源不能再被选用，已保存的数据集照常取数
 * 6. SQL 数据集的 ${参数} 改为 PreparedStatement 绑定值，参数值不再拼进语句（源是文本替换），规则见 {@link AjSqlTemplate}；
 *    旧模板的写法（引号里的参数、数字、in 列表）照常可用；校验脚本返回的条件片段需要把参数类型声明为 sql
 *    （沿用已有的开放类型字段，不改表）。带校验规则的参数改为或改离 sql 需要脚本权限，它决定脚本返回值会不会成为 SQL 结构，
 *    保存、测试预览同样校验，见 {@link #validateScriptUnchanged}。匿名分享取数只接受数据集声明的参数和分页参数，见 {@link #filterShareContext}。
 *    HTTP、Elasticsearch SQL 的请求仍按源文本替换。
 *    SQL 第一行写 --#dynamic 时可用 --#if、--#else、--#for 等注释指令按参数值保留条件、重复表达式（上游跟进 UP-F15），
 *    只操作普通数据集参数、不需要脚本权限，参数值和循环项仍是绑定值；预览、正式取数、分享、分页的总数与当页共用同一次解析
 *    为什么不对齐？后台预览和匿名分享取数都会把访问者传来的参数值带进 SQL，文本替换可以改变语句结构（上游跟进 UP-01）
 * 7. HTTP 请求头 Accept 允许文本（text/html、text/plain 等，q 大于 0）时按文本接收响应体，须是完整的 JSON（源只认 JSON 类型的响应），
 *    见 {@link AjHttpExecutor#acceptsText}、AjHttpExecutor#parseHttpText
 *    为什么不对齐？部分接口以 text/html、text/plain 返回 JSON（上游 PR !118、!119）；只在配置了这样的 Accept 时生效，其余同源
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjDataSetServiceImpl implements AjDataSetService {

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
     * 结果缓存键的序列化：Map 按键排序，同样的参数得到同样的文本，见 {@link #buildResultCacheKey}
     */
    private static final ObjectMapper CACHE_KEY_MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();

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
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;

    @Resource
    private AjScriptExecutor scriptExecutor;
    @Resource
    private AjDataSetResultCache dataSetResultCache;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DATA_SET_TYPE, subType = AJ_DATA_SET_CREATE_SUB_TYPE, bizNo = "{{#dataSet.id}}",
            success = AJ_DATA_SET_CREATE_SUCCESS)
    public Long createDataSet(AjDataSetSaveReqVO createReqVO) {
        // 1. 校验引用的数据源存在且开启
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
                .setSampleResult(buildSampleResult(reqVO.getSampleResult())).setVersion(null)
                .setCacheTime(ObjUtil.defaultIfNull(reqVO.getCacheTime(), 0));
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
        // 1.2 校验内容、引用的数据源存在且开启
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
                .setSampleResult(buildSampleResult(updateReqVO.getSampleResult()))
                .setCacheTime(ObjUtil.defaultIfNull(updateReqVO.getCacheTime(), 0));
        if (dataSetMapper.updateForSave(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        // 2.2 更新参数、转换：按编号比对，新增、修改、删除
        updateDataSetParamList(oldDataSet.getCode(), updateReqVO.getParams());
        updateDataSetTransformList(oldDataSet.getCode(), updateReqVO.getTransforms());
        // 2.3 释放结果缓存：版本号已变，旧结果本就取不到，这里只是提前释放内存
        dataSetResultCache.invalidateDataSet(oldDataSet.getId());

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
        deleteDataSetParamListBySetCode(dataSet.getCode());
        deleteDataSetTransformListBySetCode(dataSet.getCode());
        // 2.3 释放结果缓存：删除后按编码取不到数据集，旧结果本就取不到，这里只是提前释放内存
        dataSetResultCache.invalidateDataSet(id);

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

    /**
     * 获得自身的代理对象，解决类内调用时 AOP 不生效的问题
     *
     * @return 自己
     */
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
        List<AjDataSetParamDO> sourceParams = dataSetParamMapper.selectListBySetCode(source.getCode());
        List<AjDataSetSaveReqVO.Param> params = BeanUtils.toBean(sourceParams, AjDataSetSaveReqVO.Param.class);
        List<AjDataSetTransformDO> sourceTransforms = dataSetTransformMapper.selectListBySetCode(source.getCode());
        List<AjDataSetSaveReqVO.Transform> transforms = BeanUtils.toBean(sourceTransforms, AjDataSetSaveReqVO.Transform.class);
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

    /**
     * 校验数据集存在
     *
     * @param id 数据集编号，为空时按不存在处理
     * @return 数据集
     */
    @VisibleForTesting
    AjDataSetDO validateDataSetExists(Long id) {
        AjDataSetDO dataSet = id == null ? null : dataSetMapper.selectById(id);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }
        return dataSet;
    }

    /**
     * 校验数据集编码在当前租户未删除的数据集里唯一
     *
     * @param setCode 数据集编码
     */
    @VisibleForTesting
    void validateCodeUnique(String setCode) {
        if (dataSetMapper.selectByCode(setCode) != null) {
            throw exception(AJ_DATA_SET_CODE_DUPLICATE);
        }
    }

    /**
     * SQL 数据集引用的数据源必须存在且开启，修改时没有更换数据源也校验；HTTP 数据集不需要数据源。
     * 只限制保存，已保存的数据集取数时仍允许数据源关闭
     */
    @VisibleForTesting
    void validateDataSourceReference(String setType, String sourceCode) {
        if (AjDataSetTypeEnum.SQL.getType().equals(setType)) {
            AjDataSourceDO dataSource = dataSourceService.getRequiredDataSourceByCode(sourceCode);
            if (CommonStatusEnum.isDisable(dataSource.getStatus())) {
                throw exception(AJ_DATA_SOURCE_DISABLED, dataSource.getName());
            }
        }
    }

    /**
     * 参数、转换的编号在同一次提交里不能重复（新增项编号为空，不参与）
     */
    @VisibleForTesting
    static <T> void validateChildIdsUnique(List<T> items, Function<T, Long> idFunc, String childName) {
        Set<Long> ids = new HashSet<>();
        for (Long id : convertList(items, idFunc, Objects::nonNull)) {
            if (!ids.add(id)) {
                throw exception(AJ_DATA_SET_CHILD_ID_DUPLICATE, childName, id);
            }
        }
    }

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
                (oldVal, newVal) -> ObjUtil.equals(oldVal.getId(), newVal.getId()));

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
    private void deleteDataSetParamListBySetCode(String setCode) {
        dataSetParamMapper.deleteListBySetCode(setCode);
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
                (oldVal, newVal) -> ObjUtil.equals(oldVal.getId(), newVal.getId()));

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
    private void deleteDataSetTransformListBySetCode(String setCode) {
        dataSetTransformMapper.deleteListBySetCode(setCode);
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
    @VisibleForTesting
    void validateContent(String setType, String query) {
        if (AjDataSetTypeEnum.HTTP.getType().equals(setType)) {
            AjHttpRequestConfig config = AjHttpRequestConfig.of(parseHttpDataSetConfig(query));
            if (StrUtil.isBlank(config.getApiUrl())) {
                throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "apiUrl 不能为空");
            }
        }
    }

    /**
     * 校验数据转换的执行阶段：取值合法；前置处理只支持 js、javaBean 脚本（输入、输出是查询参数），dict 只用于结果转换
     */
    @VisibleForTesting
    static void validateTransformStages(List<AjDataSetSaveReqVO.Transform> transforms) {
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

    /**
     * 校验数据集类型是支持的类型（SQL、HTTP）
     *
     * @param setType 数据集类型
     */
    @VisibleForTesting
    static void validateSetType(String setType) {
        if (AjDataSetTypeEnum.of(setType) == null) {
            throw exception(AJ_DATA_SET_TYPE_NOT_SUPPORTED, setType);
        }
    }

    /**
     * 解析 HTTP 数据集的请求信息：query 必须是 JSON 对象，含 apiUrl、method、header、body。
     * 同源用 fastjson 解析，接受 AJ 接受的宽松写法；由 {@link AjHttpRequestConfig#of} 转换时，
     * 请求头、请求体写成 JSON 对象时得到其 JSON 文本，同源
     *
     * @param query 请求信息 JSON
     * @return 请求信息 JSON 对象
     */
    private static JSONObject parseHttpDataSetConfig(String query) {
        if (StrUtil.isBlank(query)) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求信息不能为空");
        }
        JSONObject config;
        try {
            config = JSON.parseObject(query, JSONReader.Feature.AllowUnQuotedFieldNames);
        } catch (RuntimeException ex) { // 不是 JSON，或是数组等非对象
            config = null;
        }
        if (config == null) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求信息不是合法的 JSON 对象");
        }
        return config;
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
    @VisibleForTesting
    void validateScriptUnchanged(String setCode, List<AjDataSetSaveReqVO.Param> params,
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
     * 结果样例第一行的字段名集合，同源；同 fastjson 1.x API 的宽松解析，键可以不带引号、可以用单引号
     */
    private static Set<String> parseSampleResultFields(String sampleResult) {
        if (StrUtil.isBlank(sampleResult)) {
            return null;
        }
        try {
            JSONArray rows = JSON.parseArray(sampleResult, JSONReader.Feature.AllowUnQuotedFieldNames);
            if (rows != null && !rows.isEmpty()) {
                return rows.getJSONObject(0).keySet();
            }
        } catch (RuntimeException ex) {
            log.warn("[parseSampleResultFields][结果样例无法解析，原因({})]", ex.getMessage());
        }
        return null;
    }

    @Override
    public AjDataSetTestRespVO testDataSet(AjDataSetTestReqVO testReqVO) {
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

        // 2. 测试取数：关系型数据源另带回结果集的列名（后置转换之前的列），查询 0 行时前端据此保存只含字段名的结果样例，
        // 设计器仍能列出字段（上游跟进 UP-35）；数据行不补任何内容
        List<String> columns = new ArrayList<>();
        PageResult<JSONObject> result = execute(null, null, testReqVO.getType(), testReqVO.getSourceCode(), testReqVO.getQuery(),
                testReqVO.getParams(), testReqVO.getTransforms(), null, true, false, columns);
        return new AjDataSetTestRespVO().setList(result.getList()).setTotal(result.getTotal())
                .setColumns(columns.isEmpty() ? null : columns);
    }

    @Override
    public Object verifyDataSetParam(AjDataSetParamVerifyReqVO verifyReqVO) {
        AjDataSetSaveReqVO.Param param = BeanUtils.toBean(verifyReqVO, AjDataSetSaveReqVO.Param.class);
        AjScriptExecutor.VerificationParam verificationParam = buildVerificationParam(verifyReqVO.getSetCode(), param);
        return scriptExecutor.validateParam(param.getValidationScript(), verificationParam);
    }

    @Override
    public PageResult<JSONObject> getDataSetDataPage(String setCode, Map<String, Object> contextData) {
        return getDataSetDataPage(setCode, contextData, false);
    }

    @Override
    public PageResult<JSONObject> getDataSetDataPageWithTotal(String setCode, Map<String, Object> contextData) {
        return getDataSetDataPage(setCode, contextData, true);
    }

    /**
     * 按数据集编码取数
     *
     * @param totalRequired 是否要求分页且有真实总数，见 {@link #getDataSetDataPageWithTotal(String, Map)}
     */
    private PageResult<JSONObject> getDataSetDataPage(String setCode, Map<String, Object> contextData, boolean totalRequired) {
        if (StrUtil.isBlank(setCode)) {
            return PageResult.empty();
        }
        // 1. 校验数据集存在：同源，按编码取，不检查数据集的状态
        AjDataSetDO dataSet = dataSetMapper.selectByCode(setCode);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }

        // 2. 取数
        List<AjDataSetParamDO> dataSetParams = dataSetParamMapper.selectListBySetCode(setCode);
        List<AjDataSetSaveReqVO.Param> params = BeanUtils.toBean(dataSetParams, AjDataSetSaveReqVO.Param.class);
        List<AjDataSetTransformDO> dataSetTransforms = dataSetTransformMapper.selectListBySetCode(setCode);
        List<AjDataSetSaveReqVO.Transform> transforms = BeanUtils.toBean(dataSetTransforms, AjDataSetSaveReqVO.Transform.class);
        // 复制一份：参数校验会改写参数值（JS 返回替换值），不改动调用方传入的 Map；
        // 调用方没传参数时按空参数处理（同源 contextData.getOrDefault(参数名, "")），JS 校验返回的替换值才能用于参数替换
        Map<String, Object> context = contextData == null ? new LinkedHashMap<>() : new LinkedHashMap<>(contextData);
        // 匿名分享、登录但没有设计权限的看表取数，只接受数据集声明的参数和分页参数，见 filterShareContext
        if (AjShareSecurityUtils.isDeclaredParamsOnly()) {
            filterShareContext(context, params);
        }
        return execute(setCode, dataSet, dataSet.getType(), dataSet.getSourceCode(), dataSet.getQuery(), params, transforms,
                context, false, totalRequired, null);
    }

    /**
     * 匿名分享取数的参数范围（上游跟进 UP-01）：只保留数据集已保存的参数（参数名完全相同）和分页参数 pageNo、pageSize，
     * 其余请求参数丢弃，不进入前置处理、参数校验和 SQL 绑定；SQL 里写了、但没有声明为数据集参数的 ${变量} 按缺省（null）绑定。
     * 联动、查询条件、表格翻页传的都是目标数据集声明的参数或分页参数，不受影响。
     * 这里只限定「哪些参数可以由匿名访问者传入」，参数值仍按 {@link AjSqlTemplate} 只作为绑定值；登录用户变量照旧由服务端写入
     *
     * @param context 请求参数（已复制），原地移除其余参数
     * @param params  数据集已保存的参数
     */
    private static void filterShareContext(Map<String, Object> context, List<AjDataSetSaveReqVO.Param> params) {
        Set<String> allowNames = convertSet(params, AjDataSetSaveReqVO.Param::getName);
        allowNames.add(AjDataSourceQuery.PAGE_NO);
        allowNames.add(AjDataSourceQuery.PAGE_SIZE);
        context.keySet().retainAll(allowNames);
    }

    /**
     * 取数流程，同源：参数校验 → 参数替换 → 按数据源类型执行 → 数据转换；正式取数、测试预览共用。
     * 在源的基础上增加（参考 AJ-Report Pro）：参数校验前执行前置处理；关系型数据源写入登录用户变量
     *
     * @param setCode     数据集编码，传给 JS 参数校验；测试预览时为 null
     * @param dataSet     已保存的数据集，结果缓存用（版本号、缓存时长）；测试预览时为 null，不走缓存
     * @param transforms  数据转换，已按执行顺序排列；按执行阶段分为前置处理、后置转换
     * @param preview     是否测试预览：参数值取示例值（同源 testTransform），不使用调用方传入的参数
     * @param contextData 查询参数；preview 为 true 时忽略
     * @param totalRequired 是否要求分页且有真实总数，见 {@link #getDataSetDataPageWithTotal(String, Map)}
     * @param columns     不为 null 时，关系型数据源写入结果集的列名，见 {@link AjDataSourceQuery#getColumns()}
     */
    private PageResult<JSONObject> execute(String setCode, AjDataSetDO dataSet, String setType, String sourceCode, String query,
                                           List<AjDataSetSaveReqVO.Param> params, List<AjDataSetSaveReqVO.Transform> transforms,
                                           Map<String, Object> contextData, boolean preview, boolean totalRequired,
                                           List<String> columns) {
        validateSetType(StrUtil.blankToDefault(setType, AjDataSetTypeEnum.SQL.getType()));
        // 1.1 数据源：HTTP 数据集不需要数据源，其余按数据源类型执行
        boolean http = AjDataSetTypeEnum.HTTP.getType().equals(setType);
        AjDataSourceDO dataSource = http ? null : dataSourceService.getRequiredDataSourceByCode(sourceCode);
        AjDataSourceTypeEnum type = http ? null : AjDataSourceTypeEnum.of(dataSource.getType());
        if (!http && type == null) {
            throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, dataSource.getType());
        }
        // 1.1.1 要求真实总数时：HTTP 数据集、HTTP 数据源不支持分页；Elasticsearch SQL 分页时 total 恒为 0，同样不支持
        if (totalRequired && (http || type.isHttp())) {
            throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, http ? AjDataSetTypeEnum.HTTP.getType() : type.getType());
        }
        // 1.2 查询参数：预览时没有调用方参数，取示例值。登录用户变量只用于关系型数据源的 SQL 绑定，以服务端为准，
        // 覆盖请求里同名的参数；HTTP、Elasticsearch SQL 的请求发往配置的外部服务，不写入登录身份，同名参数照旧按请求参数替换
        Map<String, Object> loginParams = type != null && type.isJdbc() ? buildLoginParams() : Collections.emptyMap();
        Map<String, Object> context = new LinkedHashMap<>(preview ? buildSampleContext(params) : contextData);
        context.putAll(loginParams);
        // 1.3 结果缓存（AF.07）：命中时直接返回；数据集、数据源已按当前租户查到，授权已由调用方完成，
        // 键里带登录身份，生效范围见 buildResultCacheKey。不满足时 cacheKey 为 null，照常取数
        int cacheTtl = preview || dataSet == null ? 0 : dataSetResultCache.getTtlSeconds(dataSet.getCacheTime());
        String cacheKey = cacheTtl > 0 ? buildResultCacheKey(dataSet, dataSource, type, params, transforms,
                loginParams, context, totalRequired) : null;
        if (cacheKey != null) {
            // 查缓存前先做取数同样的可用性校验：宿主字典停用了数据源类型时，已缓存的结果同样不返回（同 dataSourceService.query）
            dataSourceService.validateDataSourceQueryable(dataSource);
            PageResult<JSONObject> cached = dataSetResultCache.get(cacheKey);
            if (cached != null) {
                log.debug("[execute][数据集({}) 结果缓存命中]", setCode);
                return cached;
            }
        }
        // 1.4 前置处理：按排序执行，改写查询参数
        context = transformBefore(filterList(transforms, transform -> AjDataSetTransformStageEnum.isBefore(transform.getStage())), context, loginParams);
        // 1.5 校验参数（JS 校验规则）。另记下校验前的原始值，SQL 片段里的占位符使用；
        // 登录用户变量不会成为 SQL 片段，也不采用校验脚本的替换值
        Map<String, Object> rawContext = new HashMap<>(context);
        Set<String> fragmentNames = verifyParams(setCode, params, context, preview);
        fragmentNames.removeAll(LOGIN_PARAM_NAMES);
        context.putAll(loginParams);

        // 2. 参数替换并执行：按数据源类型交给对应的执行器，参数绑定、分页、结果解析见各执行器
        AjDataSourceQuery dataSourceQuery = new AjDataSourceQuery().setQuery(query).setParams(context)
                .setRawParams(rawContext).setFragmentNames(fragmentNames).setServerParamNames(LOGIN_PARAM_NAMES)
                .setColumns(columns);
        // 要求真实总数时必须分页：前置处理之后 pageNo、pageSize 仍须同时存在，否则执行器按全部数据返回、total 为 0
        if (totalRequired && !dataSourceQuery.containsPage()) {
            throw exception(AJ_DATA_SET_PAGE_INVALID, AjDataSourceQuery.PAGE_NO + "、" + AjDataSourceQuery.PAGE_SIZE + " 必填");
        }
        PageResult<JSONObject> result;
        if (http) {
            // HTTP 数据集不需要数据源：请求信息在 query 的 JSON 里（同源：把请求信息塞进数据源配置，请求体取其中的 body）
            JSONObject config = parseHttpDataSetConfig(query);
            dataSourceQuery.setQuery(StrUtil.blankToDefault(AjHttpRequestConfig.of(config).getBody(), "{}"));
            result = dataSourceService.query(AjDataSourceTypeEnum.HTTP, config, dataSourceQuery);
        } else {
            result = dataSourceService.query(dataSource, dataSourceQuery);
        }

        // 3. 数据转换（后置）
        List<AjDataSetSaveReqVO.Transform> afterTransforms = filterList(transforms,
                transform -> !AjDataSetTransformStageEnum.isBefore(transform.getStage()));
        result.setList(transform(afterTransforms, result.getList()));
        // 4. 写入结果缓存
        if (cacheKey != null) {
            dataSetResultCache.put(cacheKey, dataSet.getId(), dataSource.getId(), cacheTtl, result);
        }
        return result;
    }

    /**
     * 结果缓存的键（AF.07）：不满足生效范围时为 null，不走缓存。
     *
     * 生效范围：已保存的 SQL 数据集，经关系型数据源取数，由管理后台的真实登录用户发起（大屏设计与预览、Excel 预览与导出等后台取数）。
     * 以下一律绕过（照常取数、不写入）：
     * 1. 测试预览：配置未保存，没有版本基线
     * 2. 匿名分享（大屏、Excel、Word 分享取数）：分享按令牌授权、没有登录身份，暂不缓存，不把分享访问当成某个登录用户；
     *    没有登录用户、登录用户不是管理后台用户时同样绕过
     * 3. 含 JS、Groovy 的数据集（前置处理、后置转换、参数校验规则任一含脚本）：脚本的输出可能取决于脚本外部的状态，
     *    缓存后无法判断是否仍然成立；dict 转换只依赖保存的配置，可以缓存
     * 4. HTTP 数据集、HTTP 类、MongoDB、Redis 数据源：先只覆盖关系型数据源
     *
     * 键是以下内容的 SHA-256，任一不同即不同的键：
     * 1. 当前租户（及是否忽略租户）
     * 2. 数据集编号、编码、版本号、缓存时长，以及查询、数据源编码、参数、转换的内容（修改数据集会递增版本号，内容摘要再兜底）
     * 3. 数据源编号、版本号、类型、连接配置（修改数据源会递增版本号）
     * 4. 登录身份：用户类型、编号、所属租户，以及服务端写入的全部登录用户变量（账号、昵称、角色标识）；角色变化即不同的键
     * 5. 本次请求参数（已按匿名分享规则过滤、含分页参数 pageNo、pageSize），以及是否要求总数
     *
     * @return 键；不走缓存时为 null
     */
    private String buildResultCacheKey(AjDataSetDO dataSet, AjDataSourceDO dataSource, AjDataSourceTypeEnum type,
                                       List<AjDataSetSaveReqVO.Param> params, List<AjDataSetSaveReqVO.Transform> transforms,
                                       Map<String, Object> loginParams, Map<String, Object> context, boolean totalRequired) {
        // 1. 生效范围
        if (dataSource == null || type == null || !type.isJdbc() || AjShareSecurityUtils.isShareExecution()
                || containsScript(params, transforms)) {
            return null;
        }
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser == null || ObjUtil.notEqual(loginUser.getUserType(), UserTypeEnum.ADMIN.getValue())) {
            return null;
        }
        // 2. 计算键：各部分按「长度:内容」拼接，见 buildSignatureEntry
        try {
            String text = buildSignatureEntry("ajds-v1",
                    String.valueOf(TenantContextHolder.getTenantId()), String.valueOf(TenantContextHolder.isIgnore()),
                    String.valueOf(dataSet.getId()), dataSet.getCode(), String.valueOf(dataSet.getVersion()),
                    String.valueOf(dataSet.getCacheTime()),
                    dataSet.getType(), dataSet.getSourceCode(), dataSet.getQuery(),
                    CACHE_KEY_MAPPER.writeValueAsString(convertList(params, param -> Arrays.asList(param.getName(),
                            param.getType(), param.getRequired(), param.getSampleValue(), param.getValidationScript()))),
                    CACHE_KEY_MAPPER.writeValueAsString(convertList(transforms, transform -> Arrays.asList(transform.getType(),
                            transform.getTransformScript(), normalizeStage(transform.getStage())))),
                    String.valueOf(dataSource.getId()), String.valueOf(dataSource.getVersion()), dataSource.getType(),
                    dataSource.getConfig(),
                    String.valueOf(loginUser.getUserType()), String.valueOf(loginUser.getId()),
                    String.valueOf(loginUser.getTenantId()), CACHE_KEY_MAPPER.writeValueAsString(loginParams),
                    CACHE_KEY_MAPPER.writeValueAsString(context), String.valueOf(totalRequired));
            return DigestUtil.sha256Hex(text);
        } catch (JsonProcessingException | RuntimeException ex) { // 参数里有无法序列化的值：不走缓存
            log.warn("[buildResultCacheKey][数据集({}) 无法计算结果缓存的键，不走缓存，原因({})]", dataSet.getCode(), ex.getMessage());
            return null;
        }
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
     * 匿名分享（见 {@link AjShareSecurityUtils#executeAsShare}）、没有登录用户、登录用户不是管理后台用户时：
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
        LoginUser loginUser = AjShareSecurityUtils.isShareExecution() ? null : SecurityFrameworkUtils.getLoginUser();
        if (loginUser != null && ObjUtil.equals(loginUser.getUserType(), UserTypeEnum.ADMIN.getValue())) {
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
            mapping = JSON.parseObject(dictConfig, JSONReader.Feature.AllowUnQuotedFieldNames);
        } catch (JSONException | ClassCastException ex) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "不是合法的 JSON 对象");
        }
        if (mapping == null) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "不是合法的 JSON 对象");
        }
        return mapping;
    }

    /**
     * 取字段的字典映射，同源 jsonObject.getJSONObject(key)：值是对象或对象的 JSON 文本时可用，否则按配置错误抛出。
     * 值是 JSON 文本时同 fastjson 1.x API 的宽松解析，如 "{active:'启用'}"；Fastjson2 的 getJSONObject 不允许不带引号的键。
     * 同 1.x API：空串、不分大小写的 "null" 视为没有映射
     */
    private static JSONObject getDictMapping(JSONObject mapping, String key) {
        try {
            Object value = mapping.get(key);
            if (value instanceof String) {
                String text = (String) value;
                if (text.isEmpty() || StrUtil.equalsIgnoreCase("null", text)) {
                    return null;
                }
                return JSON.parseObject(text, JSONReader.Feature.AllowUnQuotedFieldNames);
            }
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
            AjDataSetDefinitionBO definition = BeanUtils.toBean(dataSet, AjDataSetDefinitionBO.class);
            List<AjDataSetParamDO> dataSetParams = dataSetParamMapper.selectListBySetCode(dataSet.getCode());
            definition.setDataSetParams(BeanUtils.toBean(dataSetParams, AjDataSetDefinitionBO.Param.class));
            List<AjDataSetTransformDO> dataSetTransforms = dataSetTransformMapper.selectListBySetCode(dataSet.getCode());
            definition.setDataSetTransforms(BeanUtils.toBean(dataSetTransforms, AjDataSetDefinitionBO.Transform.class));
            definitions.add(definition);
        }
        return definitions;
    }

    @Override
    public List<AjDataSetDefinitionBO> exportDataSetList(Collection<Long> ids) {
        // 按编号查出当前租户的数据集（租户插件过滤），按编码导出完整定义；不存在的编号跳过
        List<AjDataSetDO> dataSets = CollUtil.isEmpty(ids) ? Collections.emptyList() : dataSetMapper.selectByIds(ids);
        return exportDataSetDefinitionList(convertList(dataSets, AjDataSetDO::getCode));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AjDataSetImportRespVO importDataSetList(byte[] content) {
        // 1.1 解析：同大屏 ZIP 里的 dataset.json，严格按数据集定义绑定
        List<AjDataSetDefinitionBO> definitions = parseDataSetDefinitions(content);
        if (CollUtil.isEmpty(definitions)) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID, "文件里没有数据集");
        }
        // 1.2 含脚本时校验脚本权限：同大屏导入，在任何写入之前；定义不合法时在这里抛出
        if (hasDataSetDefinitionScript(definitions)) {
            requireScriptPermission();
        }

        // 2. 导入：已存在同编码的跳过（同 AJ-Report）；任一定义不合法、引用的数据源不存在或已关闭时整批回滚
        List<String> createCodes = importDataSetDefinitionList0(definitions);
        List<String> existCodes = new ArrayList<>(new LinkedHashSet<>(convertList(definitions, AjDataSetDefinitionBO::getCode)));
        existCodes.removeAll(createCodes);
        return new AjDataSetImportRespVO().setCreateCodes(createCodes).setExistCodes(existCodes);
    }

    /**
     * 解析数据集定义文件：同大屏导入的 dataset.json 读取器，文本逐字保留、类型严格；不是 JSON 数组等格式错误整体拒绝
     */
    private static List<AjDataSetDefinitionBO> parseDataSetDefinitions(byte[] content) {
        try {
            return AjDataSetDefinitionUtils.parseDataSetDefinitions(content);
        } catch (IOException ex) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID, "文件不是合法的数据集定义 JSON");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void importDataSetDefinitionList(List<AjDataSetDefinitionBO> definitions) {
        importDataSetDefinitionList0(definitions);
    }

    /**
     * 导入数据集定义：大屏导入、数据集管理的独立导入共用；权限由调用方负责
     *
     * @return 新建的数据集编码，按定义的顺序
     */
    private List<String> importDataSetDefinitionList0(List<AjDataSetDefinitionBO> definitions) {
        if (CollUtil.isEmpty(definitions)) {
            return Collections.emptyList();
        }
        // 1. 解析定义并校验：任一定义不合法时整体失败，不会导入一半
        List<AjDataSetSaveReqVO> reqVOs = buildDataSetSaveReqVOList(definitions);

        // 2. 批量查出已存在的编码；同 AJ-Report：已存在同编码的数据集跳过，同一批里重复的编码只导入第一个
        Set<String> existsCodes = convertSet(dataSetMapper.selectListByCodes(
                convertSet(reqVOs, AjDataSetSaveReqVO::getCode)), AjDataSetDO::getCode);
        List<AjDataSetSaveReqVO> createReqVOs = convertList(reqVOs, Function.identity(),
                reqVO -> existsCodes.add(reqVO.getCode())); // 按原顺序，add 成功（不存在、批内首次出现）的才新建

        // 3. 校验要新建的 SQL 数据集引用的数据源存在且开启：同页面新增，只查当前租户的数据源；跳过的数据集不校验
        createReqVOs.forEach(reqVO -> validateDataSourceReference(reqVO.getType(), reqVO.getSourceCode()));

        // 4. 新增数据集
        createReqVOs.forEach(reqVO -> createDataSet0(reqVO, false)); // 权限由调用方负责
        return convertList(createReqVOs, AjDataSetSaveReqVO::getCode);
    }

    @Override
    public boolean hasDataSetDefinitionScript(List<AjDataSetDefinitionBO> definitions) {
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
    @VisibleForTesting
    static <T> T validateDefinitionElement(T element) {
        if (element == null) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID, "格式不正确");
        }
        return element;
    }

}
