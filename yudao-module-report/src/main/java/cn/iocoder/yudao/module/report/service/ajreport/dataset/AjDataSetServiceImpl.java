package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.*;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetParamDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetTransformDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetParamMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset.AjDataSetTransformMapper;
import cn.iocoder.yudao.module.report.enums.PermissionConstants;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjScriptExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.sql.AjSqlParamGuard;
import cn.iocoder.yudao.module.report.framework.ajreport.core.sql.AjSqlValidator;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import com.alibaba.druid.DbType;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_API_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_BODY;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HEADER;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_METHOD;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ 数据集 Service 实现类，移植自 AJ-Report 的 DataSetServiceImpl、DataSetParamServiceImpl、DataSetTransformServiceImpl
 *
 * 与源的差异：
 * 1. 取数前对参数值按占位符位置做边界校验，替换后的 SQL 经 Druid 校验为单条只读查询，见 {@link AjSqlParamGuard}、{@link AjSqlValidator}
 * 2. 执行层换成 {@link AjJdbcManager}（只读、超时、最大行数）和 {@link AjHttpExecutor}（不跟随重定向、超时、响应限长）
 * 3. JS、Groovy 脚本不在本进程执行，交给 {@link AjScriptExecutor}（独立子进程沙箱）；新增、修改、复制、测试预览含脚本的数据集需要脚本权限
 * 4. 修改带乐观锁、编码不可改；分页参数必须是正整数且 pageSize 不超过 sql.max-rows
 * 5. 与源一致：取数不检查数据集、数据源的状态（源的 getData 用 selectOne 按编码取，不看 enable_flag）
 * 6. 编码唯一由应用层校验（同宿主，不建唯一索引）；删除为逻辑删除，参数、转换整组替换时旧明细逻辑删除
 * 7. 新增、修改 SQL 数据集时校验引用的数据源存在（导入、复制沿用定义里的数据源编码，取数时再校验）
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjDataSetServiceImpl implements AjDataSetService {

    private static final String KEY_PAGE_NUMBER = "pageNumber";
    private static final String KEY_PAGE_SIZE = "pageSize";
    private static final Pattern PAGE_NUMBER_PATTERN = Pattern.compile("[0-9]{1,12}(?:\\.0+)?");

    /**
     * 定义 JSON 的键，对应 AJ-Report 的 DataSetDto
     */
    private static final String KEY_PARAMS = "dataSetParamDtoList";
    private static final String KEY_TRANSFORMS = "dataSetTransformDtoList";

    @Resource
    private AjDataSetMapper dataSetMapper;
    @Resource
    private AjDataSetParamMapper dataSetParamMapper;
    @Resource
    private AjDataSetTransformMapper dataSetTransformMapper;

    @Resource
    private AjDataSourceService dataSourceService;
    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjHttpExecutor httpExecutor;
    @Resource
    private AjSqlParamGuard sqlParamGuard;
    @Resource
    private AjSqlValidator sqlValidator;
    @Resource
    private AjReportProperties properties;
    @Resource
    private SecurityFrameworkService securityFrameworkService;
    @Autowired
    private ObjectProvider<AjScriptExecutor> scriptExecutorProvider;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_DATA_SET_TYPE, subType = AJ_DATA_SET_CREATE_SUB_TYPE, bizNo = "{{#dataSet.id}}",
            success = AJ_DATA_SET_CREATE_SUCCESS)
    public Long createDataSet(AjDataSetSaveReqVO createReqVO) {
        // 1. 校验引用的数据源存在
        validateDataSourceReference(createReqVO.getType(), createReqVO.getSourceCode());

        // 2. 插入数据集及其参数、转换
        AjDataSetDO dataSet = doCreate(createReqVO, true);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSet", dataSet);
        return dataSet.getId();
    }

    private AjDataSetDO doCreate(AjDataSetSaveReqVO reqVO, boolean checkScriptPermission) {
        // 1.1 校验内容；含脚本时校验脚本权限
        validateContent(reqVO.getType(), reqVO.getQuery(), reqVO.getTransforms());
        if (checkScriptPermission && containsScript(reqVO.getParams(), reqVO.getTransforms())) {
            requireScriptPermission();
        }
        // 1.2 校验编码唯一
        validateCodeUnique(reqVO.getCode());

        // 2.1 插入数据集
        AjDataSetDO dataSet = BeanUtils.toBean(reqVO, AjDataSetDO.class)
                .setSampleResult(keepOneRow(reqVO.getSampleResult())).setVersion(null);
        dataSetMapper.insert(dataSet);
        // 2.2 插入参数、转换
        replaceParams(dataSet.getCode(), reqVO.getParams());
        replaceTransforms(dataSet.getCode(), reqVO.getTransforms());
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
        validateContent(updateReqVO.getType(), updateReqVO.getQuery(), updateReqVO.getTransforms());
        validateDataSourceReference(updateReqVO.getType(), updateReqVO.getSourceCode());
        // 1.3 校验脚本授权：有脚本权限放行；没有则提交的脚本必须和库里逐条一致
        if (!hasScriptPermission()) {
            validateScriptUnchanged(oldDataSet.getCode(), updateReqVO);
        }

        // 2.1 更新数据集：先更新主表，带乐观锁，版本冲突时抛出，不会动到参数、转换
        // 可清空的字段按空串更新：updateById 会跳过为 null 的字段
        AjDataSetDO updateObj = BeanUtils.toBean(updateReqVO, AjDataSetDO.class)
                .setDescription(StrUtil.nullToEmpty(updateReqVO.getDescription()))
                .setSourceCode(StrUtil.nullToEmpty(updateReqVO.getSourceCode()))
                .setQuery(StrUtil.nullToEmpty(updateReqVO.getQuery()))
                .setSampleResult(StrUtil.nullToEmpty(keepOneRow(updateReqVO.getSampleResult())));
        if (dataSetMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        // 2.2 整组替换参数、转换
        replaceParams(oldDataSet.getCode(), updateReqVO.getParams());
        replaceTransforms(oldDataSet.getCode(), updateReqVO.getTransforms());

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
        dataSetParamMapper.deleteBySetCode(dataSet.getCode());
        dataSetTransformMapper.deleteBySetCode(dataSet.getCode());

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
        List<AjDataSetParamVO> params = BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(source.getCode()),
                AjDataSetParamVO.class);
        List<AjDataSetTransformVO> transforms = BeanUtils.toBean(dataSetTransformMapper.selectListBySetCode(source.getCode()),
                AjDataSetTransformVO.class);
        if (containsScript(params, transforms)) {
            requireScriptPermission();
        }

        // 2.1 复制数据集：版本号由数据库默认值重置为 0，审计字段由宿主按当前用户填充
        AjDataSetDO copy = new AjDataSetDO()
                .setCode(copyReqVO.getCode()).setName(copyReqVO.getName())
                .setDescription(source.getDescription()).setType(source.getType()).setSourceCode(source.getSourceCode())
                .setQuery(source.getQuery()).setSampleResult(source.getSampleResult())
                .setStatus(source.getStatus());
        dataSetMapper.insert(copy);
        // 2.2 复制参数、转换：已按排序查出，按同样顺序插入
        replaceParams(copy.getCode(), params);
        replaceTransforms(copy.getCode(), transforms);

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
     * 整组替换：旧参数逻辑删除，再按提交内容插入；参数没有编号，前端每次提交完整列表。
     * 排序按提交顺序从 1 起；是否必填为空时按必填处理（同 AJ-Report 的 requiredFlag 默认 1）
     */
    private void replaceParams(String setCode, List<AjDataSetParamVO> params) {
        dataSetParamMapper.deleteBySetCode(setCode);
        if (CollUtil.isEmpty(params)) {
            return;
        }
        List<AjDataSetParamDO> list = new ArrayList<>(params.size());
        for (int i = 0; i < params.size(); i++) {
            AjDataSetParamVO param = params.get(i);
            list.add(new AjDataSetParamDO().setSetCode(setCode)
                    .setName(param.getName()).setDescription(param.getDescription())
                    .setType(param.getType()).setSampleValue(param.getSampleValue())
                    .setRequired(ObjUtil.defaultIfNull(param.getRequired(), Boolean.TRUE))
                    .setValidationScript(param.getValidationScript())
                    .setSort(i + 1));
        }
        dataSetParamMapper.insertBatch(list);
    }

    /**
     * 整组替换：旧转换逻辑删除，再按提交内容插入；排序按提交顺序从 1 起
     */
    private void replaceTransforms(String setCode, List<AjDataSetTransformVO> transforms) {
        dataSetTransformMapper.deleteBySetCode(setCode);
        if (CollUtil.isEmpty(transforms)) {
            return;
        }
        List<AjDataSetTransformDO> list = new ArrayList<>(transforms.size());
        for (int i = 0; i < transforms.size(); i++) {
            AjDataSetTransformVO transform = transforms.get(i);
            list.add(new AjDataSetTransformDO().setSetCode(setCode)
                    .setType(transform.getType()).setTransformScript(transform.getTransformScript())
                    .setSort(i + 1));
        }
        dataSetTransformMapper.insertBatch(list);
    }

    /**
     * 结果样例只留一行，同源：解析失败时保持原样
     */
    private static String keepOneRow(String sampleResult) {
        if (StrUtil.isBlank(sampleResult)) {
            return sampleResult;
        }
        try {
            JSONArray rows = JSON.parseArray(sampleResult);
            if (rows != null && rows.size() > 1) {
                JSONArray one = new JSONArray();
                one.add(rows.get(0));
                return JSON.toJSONString(one, SerializerFeature.WriteMapNullValue);
            }
        } catch (RuntimeException ex) {
            log.info("[keepOneRow][结果集只保留一行数据失败：{}]", ex.getMessage());
        }
        return sampleResult;
    }

    /**
     * 校验 HTTP 请求信息、字典转换配置；数据集类型、转换类型由 VO 的 @InEnum 校验
     */
    private void validateContent(String setType, String query, List<AjDataSetTransformVO> transforms) {
        if (AjDataSetTypeEnum.HTTP.getType().equals(setType)) {
            JSONObject config = parseHttpDataSetConfig(query);
            if (StrUtil.isBlank(config.getString(CONFIG_KEY_API_URL))) {
                throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "apiUrl 不能为空");
            }
            if (!AjHttpExecutor.isAllowedMethod(config.getString(CONFIG_KEY_METHOD))) {
                throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "method 只支持 " + String.join("、", AjHttpExecutor.allowedMethods()));
            }
        }
        for (AjDataSetTransformVO transform : CollUtil.emptyIfNull(transforms)) {
            if (AjDataSetTransformTypeEnum.DICT.getType().equals(transform.getType())) {
                parseDictConfig(transform.getTransformScript());
            }
        }
    }

    private static void validateSetType(String setType) {
        if (AjDataSetTypeEnum.of(setType) == null) {
            throw exception(AJ_DATA_SET_TYPE_NOT_SUPPORTED, StrUtil.maxLength(setType, 10));
        }
    }

    private static JSONObject parseHttpDataSetConfig(String query) {
        try {
            JSONObject config = StrUtil.isBlank(query) ? null : JSON.parseObject(query);
            if (config == null) {
                throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求信息不能为空");
            }
            return config;
        } catch (com.alibaba.fastjson.JSONException | ClassCastException ex) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求信息不是合法的 JSON 对象");
        }
    }

    private boolean hasScriptPermission() {
        return securityFrameworkService.hasPermission(PermissionConstants.AJ_DATA_SET_SCRIPT);
    }

    private void requireScriptPermission() {
        if (!hasScriptPermission()) {
            throw exception(AJ_DATA_SET_SCRIPT_FORBIDDEN);
        }
    }

    private static boolean isScriptTransform(String type, String transformScript) {
        AjDataSetTransformTypeEnum typeEnum = AjDataSetTransformTypeEnum.of(type);
        return typeEnum != null && typeEnum.isScript() && StrUtil.isNotBlank(transformScript);
    }

    private static boolean containsScript(List<AjDataSetParamVO> params, List<AjDataSetTransformVO> transforms) {
        return CollUtil.emptyIfNull(params).stream().anyMatch(item -> StrUtil.isNotBlank(item.getValidationScript()))
                || CollUtil.emptyIfNull(transforms).stream()
                .anyMatch(item -> isScriptTransform(item.getType(), item.getTransformScript()));
    }

    /**
     * 没有脚本权限的人修改数据集：提交的脚本内容必须和库里逐条一致。
     * 转换按顺序逐条比对（类型、转换脚本），参数校验规则按参数名比对；多一条、少一条、改一个字都算变化
     */
    private void validateScriptUnchanged(String setCode, AjDataSetSaveReqVO reqVO) {
        List<String> oldSignature = buildScriptSignature(
                dataSetParamMapper.selectListBySetCode(setCode).stream()
                        .map(item -> new String[]{item.getName(), item.getValidationScript()}).collect(Collectors.toList()),
                dataSetTransformMapper.selectListBySetCode(setCode).stream()
                        .map(item -> new String[]{item.getType(), item.getTransformScript()}).collect(Collectors.toList()));
        List<String> newSignature = buildScriptSignature(
                CollUtil.emptyIfNull(reqVO.getParams()).stream()
                        .map(item -> new String[]{item.getName(), item.getValidationScript()}).collect(Collectors.toList()),
                CollUtil.emptyIfNull(reqVO.getTransforms()).stream()
                        .map(item -> new String[]{item.getType(), item.getTransformScript()}).collect(Collectors.toList()));
        if (!oldSignature.equals(newSignature)) {
            throw exception(AJ_DATA_SET_SCRIPT_FORBIDDEN);
        }
    }

    /**
     * @param params     [参数名, 校验规则]
     * @param transforms [转换类型, 转换脚本]，已按执行顺序排列
     * @return 脚本特征：转换脚本按顺序，参数校验规则按参数名排序
     */
    private static List<String> buildScriptSignature(List<String[]> params, List<String[]> transforms) {
        List<String> signature = new ArrayList<>();
        for (String[] transform : transforms) {
            if (isScriptTransform(transform[0], transform[1])) {
                signature.add("T\n" + transform[0] + "\n" + transform[1]);
            }
        }
        List<String> paramEntries = new ArrayList<>();
        for (String[] param : params) {
            if (StrUtil.isNotBlank(param[1])) {
                paramEntries.add("P\n" + StrUtil.nullToEmpty(param[0]) + "\n" + param[1]);
            }
        }
        Collections.sort(paramEntries);
        signature.addAll(paramEntries);
        return signature;
    }

    @Override
    public AjDataSetRespVO getDataSetDetail(Long id) {
        AjDataSetDO dataSet = id == null ? null : dataSetMapper.selectById(id);
        if (dataSet == null) {
            return null;
        }
        return BeanUtils.toBean(dataSet, AjDataSetRespVO.class)
                .setParams(BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(dataSet.getCode()), AjDataSetParamVO.class))
                .setTransforms(BeanUtils.toBean(dataSetTransformMapper.selectListBySetCode(dataSet.getCode()),
                        AjDataSetTransformVO.class));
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
        AjDataSetCodeRespVO respVO = new AjDataSetCodeRespVO();
        respVO.setCode(dataSet.getCode()).setName(dataSet.getName()).setDescription(dataSet.getDescription())
                .setType(dataSet.getType());
        respVO.setSetParamList(parseSampleResultFields(dataSet.getSampleResult()));
        respVO.setDataSetParamDtoList(BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(dataSet.getCode()),
                AjDataSetCodeRespVO.Param.class));
        return respVO;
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
    public AjDataSetDataRespVO testDataSet(AjDataSetTestReqVO testReqVO) {
        // 1.1 校验脚本权限：请求里出现 JS/Groovy 转换或 JS 校验规则时，测试预览会执行未保存的脚本，需要脚本权限
        if (containsScript(testReqVO.getParams(), testReqVO.getTransforms())) {
            requireScriptPermission();
        }
        // 1.2 校验内容
        validateContent(testReqVO.getType(), testReqVO.getQuery(), testReqVO.getTransforms());

        // 2. 测试取数
        return execute(testReqVO.getType(), testReqVO.getSourceCode(), testReqVO.getQuery(),
                CollUtil.emptyIfNull(testReqVO.getParams()), CollUtil.emptyIfNull(testReqVO.getTransforms()), null, true);
    }

    @Override
    public Object verifyParam(AjDataSetParamVerifyReqVO verifyReqVO) {
        return getScriptExecutor().validateParam(verifyReqVO.getValidationScript(), verifyReqVO.getSampleValue());
    }

    @Override
    public AjDataSetDataRespVO getData(String setCode, Map<String, Object> contextData) {
        if (StrUtil.isBlank(setCode)) {
            return new AjDataSetDataRespVO(0, new ArrayList<>());
        }
        // 1. 校验数据集存在：同源，按编码取，不检查数据集的状态
        AjDataSetDO dataSet = dataSetMapper.selectByCode(setCode);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }

        // 2. 取数
        List<AjDataSetParamVO> params = BeanUtils.toBean(dataSetParamMapper.selectListBySetCode(setCode), AjDataSetParamVO.class);
        List<AjDataSetTransformVO> transforms = BeanUtils.toBean(dataSetTransformMapper.selectListBySetCode(setCode),
                AjDataSetTransformVO.class);
        // 复制一份：参数校验会改写参数值（JS 返回替换值），不改动调用方传入的 Map
        Map<String, Object> context = contextData == null ? null : new LinkedHashMap<>(contextData);
        return execute(dataSet.getType(), dataSet.getSourceCode(), dataSet.getQuery(), params, transforms, context, false);
    }

    /**
     * 取数流程，同源：参数校验 → 参数替换 → 按数据源类型执行 → 数据转换
     *
     * @param preview     是否测试预览：参数值取示例值（同源 testTransform），不使用调用方传入的参数
     * @param contextData 查询参数；preview 为 true 时忽略
     */
    private AjDataSetDataRespVO execute(String setType, String sourceCode, String query,
                                        List<AjDataSetParamVO> params, List<AjDataSetTransformVO> transforms,
                                        Map<String, Object> contextData, boolean preview) {
        validateSetType(StrUtil.blankToDefault(setType, AjDataSetTypeEnum.SQL.getType()));
        // 1. 校验参数（JS 校验规则）；预览时没有调用方参数，参数值取示例值
        Map<String, Object> context;
        if (preview) {
            verifyParams(params, null);
            context = new HashMap<>();
            params.forEach(param -> context.put(param.getName(), param.getSampleValue()));
        } else {
            verifyParams(params, contextData);
            context = contextData;
        }

        // 2. 参数替换并执行
        AjDataSetDataRespVO result;
        if (AjDataSetTypeEnum.HTTP.getType().equals(setType)) {
            // HTTP 数据集不需要数据源：请求信息在 query 的 JSON 里（同源：把请求信息塞进数据源配置，请求体取其中的 body）
            JSONObject config = parseHttpDataSetConfig(query);
            String body = config.getString(CONFIG_KEY_BODY);
            result = executeHttp(AjDataSourceTypeEnum.HTTP.getType(), config.getString(CONFIG_KEY_API_URL), config.getString(CONFIG_KEY_METHOD),
                    config.getString(CONFIG_KEY_HEADER), StrUtil.isNotBlank(body) ? body : "{}", context, false);
        } else {
            AjDataSourceDO dataSource = dataSourceService.getRequiredDataSourceByCode(sourceCode);
            AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of(dataSource.getType());
            if (type == null) {
                throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, StrUtil.maxLength(dataSource.getType(), 50));
            }
            if (type.isJdbc()) {
                result = executeRelationalDb(dataSource, type, query, context);
            } else {
                JSONObject config = dataSourceService.resolveHttpConfig(dataSource);
                result = executeHttp(type.getType(), config.getString(CONFIG_KEY_API_URL), config.getString(CONFIG_KEY_METHOD),
                        config.getString(CONFIG_KEY_HEADER), query, context, type == AjDataSourceTypeEnum.ELASTIC_SEARCH_SQL);
            }
        }

        // 3. 数据转换
        result.setData(transform(transforms, result.getData()));
        return result;
    }

    /**
     * 参数校验，同源 DataSetParamServiceImpl#verification：
     * 1. contextData 不为 null：参数值取 contextData（缺省为空串）写入示例值
     * 2. 只有校验规则非空的参数会调用 JS 校验；返回 false 校验不通过；返回字符串则替换参数值（写回 contextData 和示例值）
     * 3. 源对返回 null 会抛空指针，这里按校验不通过处理
     */
    private void verifyParams(List<AjDataSetParamVO> params, Map<String, Object> contextData) {
        if (CollUtil.isEmpty(params)) {
            return;
        }
        for (AjDataSetParamVO param : params) {
            if (contextData != null) {
                Object value = contextData.get(param.getName());
                param.setSampleValue(value == null ? "" : value.toString());
            }
            if (StrUtil.isBlank(param.getValidationScript())) {
                continue;
            }
            Object verification = getScriptExecutor().validateParam(param.getValidationScript(), param.getSampleValue());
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
            }
        }
    }

    private AjDataSetDataRespVO executeRelationalDb(AjDataSourceDO dataSource, AjDataSourceTypeEnum type,
                                                    String query, Map<String, Object> context) {
        AjJdbcConnectionConfig config = dataSourceService.resolveJdbcConfig(dataSource);
        DbType dbType = sqlValidator.resolveDbType(dataSource.getType(), config.getJdbcUrl());
        // 参数边界 + 整句只读校验，预览与正式取数走同一套
        String sql = sqlParamGuard.resolve(query, context, AjSqlValidator.isBackslashEscape(dbType));
        sql = sqlValidator.validate(sql, dbType);

        AjDataSetDataRespVO result = new AjDataSetDataRespVO();
        if (containsPage(context)) {
            // 同源 DataSourceServiceImpl#total：只有 MySQL 类型支持分页，其他关系型数据源抛错
            if (type != AjDataSourceTypeEnum.MYSQL) {
                throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, type.getType());
            }
            int pageNumber = parsePageValue(context.get(KEY_PAGE_NUMBER), KEY_PAGE_NUMBER);
            int pageSize = parsePageValue(context.get(KEY_PAGE_SIZE), KEY_PAGE_SIZE);
            if (pageSize > properties.getSql().getMaxRows()) {
                throw exception(AJ_DATA_SET_PAGE_INVALID, KEY_PAGE_SIZE + " 不能超过 " + properties.getSql().getMaxRows());
            }
            // 换行隔开：语句末尾若是行注释，不会吞掉后面的 limit 或右括号
            List<JSONObject> count = jdbcManager.query(dataSource.getId(), config,
                    "select count(1) as count from (" + sql + "\n) as gaeaExecute");
            result.setTotal(readCount(count));
            sql = sql + "\n limit " + (pageNumber - 1L) * pageSize + "," + pageSize;
        }
        result.setData(jdbcManager.query(dataSource.getId(), config, sql));
        return result;
    }

    private static boolean containsPage(Map<String, Object> context) {
        return context != null && context.containsKey(KEY_PAGE_NUMBER) && context.containsKey(KEY_PAGE_SIZE);
    }

    /**
     * 分页参数必须是正整数
     */
    private static int parsePageValue(Object value, String name) {
        String text = value == null ? "" : value.toString().trim();
        // 只认十进制整数（允许 5.0 这样值为整数的写法，JSON 数字可能被解析成 Double）；不认指数、符号、十六进制
        if (PAGE_NUMBER_PATTERN.matcher(text).matches()) {
            BigDecimal number = new BigDecimal(text);
            if (number.signum() > 0 && number.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0) {
                return number.intValueExact();
            }
        }
        throw exception(AJ_DATA_SET_PAGE_INVALID, name + " 必须是正整数");
    }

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
     * 同源 executeHttp、executeElasticsearchSql：
     * 请求地址、请求头里的 ${参数} 用查询参数替换（值不得含 CR/LF），请求体是已替换的 query，
     * 由 {@link AjHttpExecutor} 发出
     *
     * @param sourceType 数据源类型：http、elasticsearch_sql，用于分页判断
     * @param elastic    是否按 Elasticsearch SQL 解析结果
     */
    private AjDataSetDataRespVO executeHttp(String sourceType, String apiUrl, String method, String header, String body,
                                            Map<String, Object> context, boolean elastic) {
        AjDataSetDataRespVO result = new AjDataSetDataRespVO();
        if (containsPage(context)) {
            // 同源 total：Elasticsearch SQL 的 total 为 0；HTTP 类型不支持（源在 default 分支抛错）
            if (!elastic) {
                throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, sourceType);
            }
            result.setTotal(0);
        }
        String requestBody = sqlParamGuard.resolveForHttp(body, context);
        String url = sqlParamGuard.resolveForHttp(StrUtil.trim(apiUrl), context);
        Map<String, String> headers = new HashMap<>();
        // 先解析请求头 JSON，再逐项替换：参数值里的引号不会改变 JSON 结构，也就不能注入额外的请求头
        parseHeaders(header).forEach((key, value) ->
                headers.put(sqlParamGuard.resolveForHttp(key, context), sqlParamGuard.resolveForHttp(value, context)));
        String text = httpExecutor.execute(url, method, headers, requestBody);
        result.setData(elastic ? parseElasticsearchResult(text) : parseHttpResult(text));
        return result;
    }

    private static Map<String, String> parseHeaders(String header) {
        Map<String, String> headers = new HashMap<>();
        if (StrUtil.isBlank(header)) {
            return headers;
        }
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
     * 同源 executeHttp 的结果解析：{} 开头结尾是单个对象；[] 开头结尾是对象数组；其他是一个空对象
     */
    static List<JSONObject> parseHttpResult(String text) {
        String json = StrUtil.trim(text);
        try {
            if (json.startsWith("{") && json.endsWith("}")) {
                List<JSONObject> result = new ArrayList<>();
                result.add(JSON.parseObject(json));
                return result;
            } else if (json.startsWith("[") && json.endsWith("]")) {
                return JSON.parseArray(json, JSONObject.class);
            }
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(ex.getMessage(), 200));
        }
        List<JSONObject> result = new ArrayList<>();
        result.add(new JSONObject());
        return result;
    }

    /**
     * 同源 executeElasticsearchSql 的结果解析：columns 的 name 作键，rows 的每个值取字符串
     */
    static List<JSONObject> parseElasticsearchResult(String text) {
        List<JSONObject> result = new ArrayList<>();
        if (StrUtil.isBlank(text)) {
            return result;
        }
        try {
            JSONObject body = JSON.parseObject(text);
            if (body == null) {
                return result;
            }
            JSONArray columns = body.getJSONArray("columns");
            JSONArray rows = body.getJSONArray("rows");
            for (int i = 0; i < rows.size(); i++) {
                JSONArray row = rows.getJSONArray(i);
                JSONObject jsonObject = new JSONObject(true);
                for (int j = 0; j < row.size(); j++) {
                    jsonObject.put(columns.getJSONObject(j).getString("name"), row.getString(j));
                }
                result.add(jsonObject);
            }
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(String.valueOf(ex.getMessage()), 200));
        }
        return result;
    }

    /**
     * 同源 DataSetTransformServiceImpl#transform：按顺序依次执行；js、javaBean 交给脚本沙箱，dict 本地映射
     */
    private List<JSONObject> transform(List<AjDataSetTransformVO> transforms, List<JSONObject> data) {
        List<JSONObject> rows = data == null ? new ArrayList<>() : data;
        if (CollUtil.isEmpty(transforms)) {
            return rows;
        }
        for (AjDataSetTransformVO transform : transforms) {
            AjDataSetTransformTypeEnum type = AjDataSetTransformTypeEnum.of(transform.getType());
            if (type == null) {
                throw exception(AJ_DATA_SET_TRANSFORM_TYPE_NOT_SUPPORTED, StrUtil.maxLength(transform.getType(), 50));
            }
            String transformScript = transform.getTransformScript();
            switch (type) {
                case DICT:
                    rows = transformDict(transformScript, rows);
                    break;
                case JS:
                    if (StrUtil.isNotBlank(transformScript)) {
                        rows = getScriptExecutor().transformJs(transformScript, rows);
                    }
                    break;
                case GROOVY:
                    if (StrUtil.isNotBlank(transformScript)) {
                        rows = getScriptExecutor().transformGroovy(transformScript, rows);
                    }
                    break;
            }
        }
        return rows;
    }

    /**
     * 字典转换，同源 DictTransformServiceImpl：转换脚本是 {字段: {键: 显示值}} 的 JSON，
     * 行里该字段的值（toString）命中键就替换为显示值；未命中、显示值为空白、字段值为 null 的保持原样。
     * 映射直接来自转换配置，不依赖宿主字典表
     */
    static List<JSONObject> transformDict(String dictConfig, List<JSONObject> data) {
        if (StrUtil.isBlank(dictConfig)) {
            return data;
        }
        JSONObject mapping = parseDictConfig(dictConfig);
        for (JSONObject row : data) {
            for (String key : new ArrayList<>(row.keySet())) {
                JSONObject dict = mapping.getJSONObject(key);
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
     * 解析字典转换配置：JSON 对象，每个字段的值也是 JSON 对象；空白表示不转换
     */
    static JSONObject parseDictConfig(String dictConfig) {
        if (StrUtil.isBlank(dictConfig)) {
            return new JSONObject();
        }
        JSONObject mapping;
        try {
            mapping = JSON.parseObject(dictConfig);
        } catch (com.alibaba.fastjson.JSONException | ClassCastException ex) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "不是合法的 JSON 对象");
        }
        if (mapping == null) {
            throw exception(AJ_DATA_SET_DICT_INVALID, "不是合法的 JSON 对象");
        }
        for (Map.Entry<String, Object> entry : mapping.entrySet()) {
            if (!(entry.getValue() instanceof JSONObject)) {
                throw exception(AJ_DATA_SET_DICT_INVALID, "字段 " + StrUtil.maxLength(entry.getKey(), 50) + " 的映射必须是 {键: 显示值} 对象");
            }
        }
        return mapping;
    }

    private AjScriptExecutor getScriptExecutor() {
        AjScriptExecutor executor = scriptExecutorProvider.getIfAvailable();
        if (executor == null) {
            throw exception(AJ_DATA_SET_SCRIPT_SANDBOX_DISABLED);
        }
        return executor;
    }

    @Override
    public List<JSONObject> exportDataSetDefinitions(Collection<String> setCodes) {
        List<JSONObject> definitions = new ArrayList<>();
        if (CollUtil.isEmpty(setCodes)) {
            return definitions;
        }
        for (String setCode : new LinkedHashSet<>(setCodes)) {
            AjDataSetDO dataSet = StrUtil.isBlank(setCode) ? null : dataSetMapper.selectByCode(setCode);
            if (dataSet == null) { // 不存在的编码跳过
                continue;
            }
            // 结构同 AJ-Report 的 DataSetDto（详情接口）：主体 + dataSetParamDtoList + dataSetTransformDtoList，不含数据源的连接配置。
            // 键名沿用 AJ-Report，与字段的映射：setCode=code、setName=name、setDesc=description、setType=type、
            // dynSentence=query、caseResult=sampleResult；参数 paramName=name、paramDesc=description、paramType=type、
            // sampleItem=sampleValue、requiredFlag=required（1/0）、validationRules=validationScript、orderNum=sort；
            // 转换 transformType=type、transformScript 同名、orderNum=sort
            JSONObject definition = new JSONObject(true);
            definition.put("setCode", dataSet.getCode());
            definition.put("setName", dataSet.getName());
            definition.put("setDesc", dataSet.getDescription());
            definition.put("setType", dataSet.getType());
            definition.put("sourceCode", dataSet.getSourceCode());
            definition.put("dynSentence", dataSet.getQuery());
            definition.put("caseResult", dataSet.getSampleResult());
            definition.put("status", dataSet.getStatus());
            JSONArray params = new JSONArray();
            for (AjDataSetParamDO param : dataSetParamMapper.selectListBySetCode(dataSet.getCode())) {
                JSONObject item = new JSONObject(true);
                item.put("paramName", param.getName());
                item.put("paramDesc", param.getDescription());
                item.put("paramType", param.getType());
                item.put("sampleItem", param.getSampleValue());
                item.put("requiredFlag", param.getRequired() == null ? null : (param.getRequired() ? 1 : 0));
                item.put("validationRules", param.getValidationScript());
                item.put("orderNum", param.getSort());
                params.add(item);
            }
            definition.put(KEY_PARAMS, params);
            JSONArray transforms = new JSONArray();
            for (AjDataSetTransformDO transform : dataSetTransformMapper.selectListBySetCode(dataSet.getCode())) {
                JSONObject item = new JSONObject(true);
                item.put("transformType", transform.getType());
                item.put("transformScript", transform.getTransformScript());
                item.put("orderNum", transform.getSort());
                transforms.add(item);
            }
            definition.put(KEY_TRANSFORMS, transforms);
            definitions.add(definition);
        }
        return definitions;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void importDataSetDefinitions(List<JSONObject> definitions) {
        if (CollUtil.isEmpty(definitions)) {
            return;
        }
        for (JSONObject definition : definitions) {
            AjDataSetSaveReqVO reqVO = toSaveReqVO(definition);
            if (dataSetMapper.selectByCode(reqVO.getCode()) != null) { // 同 AJ-Report：已存在同编码的数据集跳过
                continue;
            }
            doCreate(reqVO, false); // 权限由调用方负责
        }
    }

    @Override
    public boolean containsScript(List<JSONObject> definitions) {
        if (CollUtil.isEmpty(definitions)) {
            return false;
        }
        for (JSONObject definition : definitions) {
            JSONArray params = definition.getJSONArray(KEY_PARAMS);
            if (params != null) {
                for (int i = 0; i < params.size(); i++) {
                    JSONObject param = params.getJSONObject(i);
                    if (param != null && StrUtil.isNotBlank(param.getString("validationRules"))) {
                        return true;
                    }
                }
            }
            JSONArray transforms = definition.getJSONArray(KEY_TRANSFORMS);
            if (transforms != null) {
                for (int i = 0; i < transforms.size(); i++) {
                    JSONObject transform = transforms.getJSONObject(i);
                    if (transform != null && isScriptTransform(transform.getString("transformType"),
                            transform.getString("transformScript"))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * 定义 → 保存请求；导入的内容与页面保存一样，经过同一套长度、类型校验。
     * 定义沿用 AJ-Report 的键名（映射见 {@link #exportDataSetDefinitions}）；编号、版本号、审计字段不采用定义里的值。
     * 参数、转换先按 orderNum 升序排列（空值排最后，同值保持原顺序），保存时再按此顺序从 1 重新编号
     */
    private static AjDataSetSaveReqVO toSaveReqVO(JSONObject definition) {
        AjDataSetSaveReqVO reqVO;
        try {
            reqVO = new AjDataSetSaveReqVO();
            reqVO.setCode(definition.getString("setCode")).setName(definition.getString("setName"))
                    .setDescription(definition.getString("setDesc")).setType(definition.getString("setType"))
                    .setSourceCode(definition.getString("sourceCode")).setQuery(definition.getString("dynSentence"))
                    .setSampleResult(definition.getString("caseResult"))
                    .setStatus(ObjUtil.defaultIfNull(definition.getInteger("status"), CommonStatusEnum.ENABLE.getStatus())); // AJ 原版定义没有 status，默认开启
            List<AjDataSetParamVO> params = toList(definition.getJSONArray(KEY_PARAMS), item -> new AjDataSetParamVO()
                    .setName(item.getString("paramName")).setDescription(item.getString("paramDesc"))
                    .setType(item.getString("paramType")).setSampleValue(item.getString("sampleItem"))
                    .setRequired(item.getBoolean("requiredFlag")).setValidationScript(item.getString("validationRules"))
                    .setSort(item.getInteger("orderNum")));
            List<AjDataSetTransformVO> transforms = toList(definition.getJSONArray(KEY_TRANSFORMS),
                    item -> new AjDataSetTransformVO().setType(item.getString("transformType"))
                            .setTransformScript(item.getString("transformScript")).setSort(item.getInteger("orderNum")));
            if (params != null) {
                params.sort(Comparator.comparing(AjDataSetParamVO::getSort, Comparator.nullsLast(Comparator.naturalOrder())));
            }
            if (transforms != null) {
                transforms.sort(Comparator.comparing(AjDataSetTransformVO::getSort, Comparator.nullsLast(Comparator.naturalOrder())));
            }
            reqVO.setParams(params).setTransforms(transforms);
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID, "格式不正确");
        }
        reqVO.setId(null);
        reqVO.setVersion(null);
        try {
            ValidationUtils.validate(reqVO);
        } catch (ConstraintViolationException ex) {
            throw exception(AJ_DATA_SET_DEFINITION_INVALID,
                    StrUtil.maxLength(ex.getConstraintViolations().iterator().next().getMessage(), 100));
        }
        return reqVO;
    }

    private static <T> List<T> toList(JSONArray array, Function<JSONObject, T> converter) {
        if (array == null) {
            return null;
        }
        List<T> list = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            list.add(converter.apply(array.getJSONObject(i)));
        }
        return list;
    }

}
