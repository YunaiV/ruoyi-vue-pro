package cn.iocoder.yudao.module.report.service.ajreport.datasource;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTestReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.datasource.AjDataSourceMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.cache.AjDataSetResultCache;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.mongodb.AjMongoExecutor;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.report.enums.DictTypeConstants.AJ_DATA_SOURCE_TYPE;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ 数据源 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjDataSourceServiceImpl implements AjDataSourceService {

    @Resource
    private AjDataSourceMapper dataSourceMapper;

    /**
     * 数据源执行器：没有安装 MongoDB 驱动 mongodb-driver-sync 时，不含 AjMongoExecutor
     */
    @Resource
    private List<AjDataSourceExecutor> executors;
    /**
     * 数据源执行器，按 family 索引；由 {@link #init()} 构建
     */
    private final Map<AjDataSourceTypeEnum.Family, AjDataSourceExecutor> executorMap = new EnumMap<>(AjDataSourceTypeEnum.Family.class);
    @Resource
    private DictDataApi dictDataApi;

    /**
     * 关系型连接池：修改、删除数据源后销毁
     */
    @Resource
    private AjJdbcManager jdbcManager;
    /**
     * 数据集结果缓存：修改、删除数据源后释放引用它的结果
     */
    @Resource
    private AjDataSetResultCache dataSetResultCache;

    /**
     * 按数据源族登记执行器；同一族出现两个执行器时启动失败
     */
    @PostConstruct
    private void init() {
        executors.forEach(executor -> {
            AjDataSourceExecutor oldExecutor = executorMap.put(executor.getFamily(), executor);
            Assert.isNull(oldExecutor, "数据源执行器({}) 重复", executor.getFamily());
        });
    }

    @Override
    @LogRecord(type = AJ_DATA_SOURCE_TYPE, subType = AJ_DATA_SOURCE_CREATE_SUB_TYPE, bizNo = "{{#dataSource.id}}",
            success = AJ_DATA_SOURCE_CREATE_SUCCESS)
    public Long createDataSource(AjDataSourceSaveReqVO createReqVO) {
        // 1.1 校验类型可用、编码唯一
        AjDataSourceTypeEnum type = validateTypeEnabled(validateType(createReqVO.getType()));
        validateCodeUnique(createReqVO.getCode());
        // 1.2 校验连接配置
        JSONObject config = parseConfig(createReqVO.getConfig());
        validateConfig(type, config);

        // 2. 插入数据源：忽略请求里的编号，由数据库生成（连接池按数据源编号复用，见 AjJdbcManager）
        AjDataSourceDO dataSource = BeanUtils.toBean(createReqVO, AjDataSourceDO.class)
                .setId(null).setConfig(config.toJSONString()).setVersion(null);
        dataSourceMapper.insert(dataSource);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSource", dataSource);
        return dataSource.getId();
    }

    @Override
    @LogRecord(type = AJ_DATA_SOURCE_TYPE, subType = AJ_DATA_SOURCE_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = AJ_DATA_SOURCE_UPDATE_SUCCESS)
    public void updateDataSource(AjDataSourceSaveReqVO updateReqVO) {
        // 1.1 校验存在、版本号必填；编码、类型不可修改
        AjDataSourceDO oldDataSource = validateDataSourceExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_DATA_SOURCE_VERSION_REQUIRED);
        }
        if (ObjUtil.notEqual(oldDataSource.getCode(), updateReqVO.getCode())
                || ObjUtil.notEqual(oldDataSource.getType(), updateReqVO.getType())) {
            throw exception(AJ_DATA_SOURCE_IMMUTABLE);
        }
        AjDataSourceTypeEnum type = validateTypeEnabled(validateType(oldDataSource.getType()));
        // 1.2 校验连接配置：口令按提交的值保存，不沿用已保存的口令
        JSONObject config = parseConfig(updateReqVO.getConfig());
        validateConfig(type, config);

        // 2.1 更新数据源：带乐观锁，版本号不一致时不更新
        AjDataSourceDO updateObj = BeanUtils.toBean(updateReqVO, AjDataSourceDO.class)
                .setDescription(StrUtil.nullToEmpty(updateReqVO.getDescription())).setConfig(config.toJSONString());
        if (dataSourceMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        // 2.2 销毁旧连接池；释放结果缓存（版本号已变，旧结果本就取不到，这里只是提前释放内存）
        jdbcManager.removePool(oldDataSource.getId());
        dataSetResultCache.invalidateDataSource(oldDataSource.getId());

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSource", oldDataSource.setName(updateReqVO.getName()));
    }

    @Override
    @LogRecord(type = AJ_DATA_SOURCE_TYPE, subType = AJ_DATA_SOURCE_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = AJ_DATA_SOURCE_DELETE_SUCCESS)
    public void deleteDataSource(Long id) {
        // 1. 校验存在
        AjDataSourceDO dataSource = validateDataSourceExists(id);

        // 2.1 删除数据源（逻辑删除）
        dataSourceMapper.deleteById(id);
        // 2.2 销毁连接池、释放结果缓存
        jdbcManager.removePool(id);
        dataSetResultCache.invalidateDataSource(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("dataSource", dataSource);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDataSourceList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(id -> getSelf().deleteDataSource(id));
    }

    /**
     * 校验数据源存在
     *
     * @param id 数据源编号
     * @return 数据源
     */
    @VisibleForTesting
    AjDataSourceDO validateDataSourceExists(Long id) {
        AjDataSourceDO dataSource = dataSourceMapper.selectById(id);
        if (dataSource == null) {
            throw exception(AJ_DATA_SOURCE_NOT_EXISTS);
        }
        return dataSource;
    }

    /**
     * 校验数据源编码在当前租户未删除的数据源里唯一
     *
     * @param code 数据源编码
     */
    @VisibleForTesting
    void validateCodeUnique(String code) {
        if (dataSourceMapper.selectByCode(code) != null) {
            throw exception(AJ_DATA_SOURCE_CODE_DUPLICATE);
        }
    }

    /**
     * 校验数据源类型是支持的类型
     *
     * @param value 数据源类型
     * @return 数据源类型枚举
     */
    @VisibleForTesting
    static AjDataSourceTypeEnum validateType(String value) {
        AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of(value);
        if (type == null) {
            throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, value);
        }
        return type;
    }

    /**
     * 校验类型在宿主字典里是否启用：字典为空或缺少该值，都按未启用处理
     */
    @VisibleForTesting
    AjDataSourceTypeEnum validateTypeEnabled(AjDataSourceTypeEnum type) {
        List<DictDataRespDTO> dictDataList = dictDataApi.getDictDataList(AJ_DATA_SOURCE_TYPE);
        Map<AjDataSourceTypeEnum, String> enabledTypes = buildEnabledTypes(dictDataList);
        if (!enabledTypes.containsKey(type)) {
            throw exception(AJ_DATA_SOURCE_TYPE_DISABLED, type.getType());
        }
        return type;
    }

    @Override
    public List<KeyValue<AjDataSourceTypeEnum, String>> getDataSourceTypeList() {
        List<DictDataRespDTO> dictDataList = dictDataApi.getDictDataList(AJ_DATA_SOURCE_TYPE);
        Map<AjDataSourceTypeEnum, String> enabledTypes = buildEnabledTypes(dictDataList);
        return convertList(enabledTypes.entrySet(), entry -> new KeyValue<>(entry.getKey(), entry.getValue()));
    }

    /**
     * 计算可用的类型及显示名称：取字典启用项，名称、顺序取字典；字典值对应不到枚举的没有连接表单，忽略
     */
    private static Map<AjDataSourceTypeEnum, String> buildEnabledTypes(List<DictDataRespDTO> dictDataList) {
        Map<AjDataSourceTypeEnum, String> types = new LinkedHashMap<>();
        for (DictDataRespDTO dictData : dictDataList) {
            AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of(dictData.getValue());
            if (type != null && CommonStatusEnum.isEnable(dictData.getStatus())) {
                types.put(type, dictData.getLabel());
            }
        }
        return types;
    }

    @Override
    public AjDataSourceDO getDataSource(Long id) {
        return dataSourceMapper.selectById(id);
    }

    @Override
    public PageResult<AjDataSourceDO> getDataSourcePage(AjDataSourcePageReqVO pageReqVO) {
        return dataSourceMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AjDataSourceDO> getDataSourceList(Integer status, Collection<String> types) {
        if (CollUtil.isEmpty(types)) {
            return Collections.emptyList();
        }
        return dataSourceMapper.selectListByStatusAndTypes(status, types);
    }

    @Override
    public AjDataSourceDO getRequiredDataSourceByCode(String code) {
        AjDataSourceDO dataSource = dataSourceMapper.selectByCode(code);
        if (dataSource == null) {
            throw exception(AJ_DATA_SOURCE_NOT_EXISTS);
        }
        return dataSource;
    }

    @Override
    public void testDataSourceConnection(AjDataSourceTestReqVO reqVO) {
        // 1.1 校验类型可用，解析连接配置；同源，只按提交的类型、配置测试，不读已保存的数据源
        AjDataSourceTypeEnum type = validateTypeEnabled(validateType(reqVO.getType()));
        JSONObject config = parseConfig(reqVO.getConfig());
        // 1.2 校验连接配置：口令按提交的值测试，不读已保存的口令
        AjDataSourceExecutor executor = getExecutor(type);
        executor.validateConfig(type, config);

        // 2. 测试连接：关系型建立连接；MongoDB、Redis 连接后 ping；HTTP、Elasticsearch SQL 按配置发一次请求
        executor.testConnection(type, config);
    }

    @Override
    public PageResult<JSONObject> query(AjDataSourceDO dataSource, AjDataSourceQuery query) {
        // 1. 校验类型：在字典中启用
        AjDataSourceTypeEnum type = validateDataSourceQueryable(dataSource);

        // 2. 按已保存的连接配置取数
        JSONObject config = parseStoredConfig(dataSource);
        return getExecutor(type).query(dataSource.getId(), type, config, query);
    }

    @Override
    public AjDataSourceTypeEnum validateDataSourceQueryable(AjDataSourceDO dataSource) {
        return validateTypeEnabled(validateType(dataSource.getType()));
    }

    @Override
    public PageResult<JSONObject> query(AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query) {
        return getExecutor(type).query(null, type, config, query);
    }

    /**
     * 获得数据源类型对应的执行器：只有 MongoDB 可能因为没有安装驱动而没有执行器
     */
    private AjDataSourceExecutor getExecutor(AjDataSourceTypeEnum type) {
        AjDataSourceExecutor executor = executorMap.get(type.getFamily());
        if (executor == null) {
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, AjMongoExecutor.DRIVER_MISSING_MESSAGE);
        }
        return executor;
    }

    /**
     * 解析前端提交的连接配置：必须是 JSON 对象；同 fastjson 1.x API 的宽松解析，键可以不带引号、可以用单引号
     */
    private static JSONObject parseConfig(String text) {
        JSONObject config = JSON.parseObject(text, JSONReader.Feature.AllowUnQuotedFieldNames);
        if (config == null) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "不能为空");
        }
        return config;
    }

    /**
     * 解析已保存的连接配置：为空按空对象处理，取数时由必填项报错
     */
    private static JSONObject parseStoredConfig(AjDataSourceDO dataSource) {
        if (StrUtil.isBlank(dataSource.getConfig())) {
            return new JSONObject();
        }
        JSONObject config = JSON.parseObject(dataSource.getConfig(), JSONReader.Feature.AllowUnQuotedFieldNames);
        return config != null ? config : new JSONObject();
    }

    /**
     * 校验连接配置：必填项、请求方式、请求头 JSON；MongoDB 的连接地址、Redis 的端口等格式，规则见各执行器
     */
    @VisibleForTesting
    void validateConfig(AjDataSourceTypeEnum type, JSONObject config) {
        getExecutor(type).validateConfig(type, config);
    }

    /**
     * 获得自身的代理对象，解决类内调用时 AOP 不生效的问题
     *
     * @return 自己
     */
    private AjDataSourceServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
