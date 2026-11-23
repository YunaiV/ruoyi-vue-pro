package cn.iocoder.yudao.module.report.service.ajreport.datasource;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTestReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.datasource.AjDataSourceMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.http.AjHttpRequestConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcConnectionConfig;
import cn.iocoder.yudao.module.report.framework.ajreport.core.jdbc.AjJdbcManager;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.core.type.TypeReference;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_API_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_BODY;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DRIVER_NAME;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HEADER;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_JDBC_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_METHOD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PASSWORD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_USERNAME;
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

    /**
     * 动态参数占位符 ${参数名}：保存时还没有参数值，校验请求头 JSON 前先替换成固定文本
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{[^}]*}");

    @Resource
    private AjDataSourceMapper dataSourceMapper;

    // TODO @AI：需要考虑下，集群情况下？（当然，可以后面点处理，不关键暂时）；CANCEL：本轮不做集群治理。连接池在各节点内存里，按数据源编号缓存并记录配置指纹：其它节点修改配置后，本节点下次取数发现指纹变化会重建连接池；删除后本节点不再取数，空闲连接 5 分钟回收（minIdle 0）。跨节点主动销毁留到后续
    @Resource
    private AjJdbcManager jdbcManager;
    @Resource
    private AjHttpExecutor httpExecutor;

    @Resource
    private DictDataApi dictDataApi;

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

        // 2. 插入数据源
        AjDataSourceDO dataSource = BeanUtils.toBean(createReqVO, AjDataSourceDO.class)
                .setConfig(config.toJSONString()).setVersion(null);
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
        // 2.2 销毁旧连接池
        jdbcManager.removePool(oldDataSource.getId());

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
        // 2.2 销毁连接池
        jdbcManager.removePool(id);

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

    private AjDataSourceDO validateDataSourceExists(Long id) {
        AjDataSourceDO dataSource = dataSourceMapper.selectById(id);
        if (dataSource == null) {
            throw exception(AJ_DATA_SOURCE_NOT_EXISTS);
        }
        return dataSource;
    }

    private void validateCodeUnique(String code) {
        if (dataSourceMapper.selectByCode(code) != null) {
            throw exception(AJ_DATA_SOURCE_CODE_DUPLICATE);
        }
    }

    private static AjDataSourceTypeEnum validateType(String value) {
        AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of(value);
        if (type == null) {
            throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, value);
        }
        return type;
    }

    /**
     * 校验类型在宿主字典里是否启用：字典为空或缺少该值，都按未启用处理
     */
    private AjDataSourceTypeEnum validateTypeEnabled(AjDataSourceTypeEnum type) {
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
        return dataSourceMapper.selectList(status, types);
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
    public void testConnection(AjDataSourceTestReqVO reqVO) {
        // 1.1 校验类型可用，解析连接配置
        AjDataSourceTypeEnum type = validateTypeEnabled(validateType(reqVO.getType()));
        JSONObject config = parseConfig(reqVO.getConfig());
        // 1.2 带编号时，校验数据源存在且类型未变
        if (reqVO.getId() != null) {
            AjDataSourceDO oldDataSource = validateDataSourceExists(reqVO.getId());
            if (ObjUtil.notEqual(oldDataSource.getType(), type.getType())) {
                throw exception(AJ_DATA_SOURCE_IMMUTABLE);
            }
        }
        // 1.3 校验连接配置：口令按提交的值测试，不读已保存的口令
        validateConfig(type, config);

        // 2.1 关系型：建立连接测试
        if (type.isJdbc()) {
            jdbcManager.testConnection(buildJdbcConfig(type, config));
            return;
        }
        // 2.2 HTTP、Elasticsearch SQL：按配置发一次请求
        httpExecutor.execute(config.getString(CONFIG_KEY_API_URL), config.getString(CONFIG_KEY_METHOD),
                parseHeaders(config.getString(CONFIG_KEY_HEADER)), config.getString(CONFIG_KEY_BODY));
    }

    @Override
    public AjJdbcConnectionConfig resolveJdbcConfig(AjDataSourceDO dataSource) {
        // 1. 校验类型：须是关系型，且在字典中启用
        AjDataSourceTypeEnum type = validateType(dataSource.getType());
        if (!type.isJdbc()) {
            throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, type.getType());
        }
        validateTypeEnabled(type);

        // 2. 解析已保存的连接配置
        return buildJdbcConfig(type, parseStoredConfig(dataSource));
    }

    @Override
    public AjHttpRequestConfig resolveHttpConfig(AjDataSourceDO dataSource) {
        // 1. 校验类型：须是 HTTP 类，且在字典中启用
        AjDataSourceTypeEnum type = validateType(dataSource.getType());
        if (!type.isHttp()) {
            throw exception(AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED, type.getType());
        }
        validateTypeEnabled(type);

        // 2. 解析已保存的连接配置
        return AjHttpRequestConfig.of(parseStoredConfig(dataSource));
    }

    private static AjJdbcConnectionConfig buildJdbcConfig(AjDataSourceTypeEnum type, JSONObject config) {
        return new AjJdbcConnectionConfig(type.getType(), StrUtil.trim(config.getString(CONFIG_KEY_DRIVER_NAME)),
                StrUtil.trim(config.getString(CONFIG_KEY_JDBC_URL)), config.getString(CONFIG_KEY_USERNAME), config.getString(CONFIG_KEY_PASSWORD));
    }

    /**
     * 解析前端提交的连接配置：必须是 JSON 对象
     */
    private static JSONObject parseConfig(String text) {
        JSONObject config = JSON.parseObject(text);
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
        JSONObject config = JSON.parseObject(dataSource.getConfig());
        return config != null ? config : new JSONObject();
    }

    /**
     * 校验连接配置：必填项、请求方式、请求头 JSON
     */
    private void validateConfig(AjDataSourceTypeEnum type, JSONObject config) {
        // 1. 关系型：驱动类、连接串必填
        if (type.isJdbc()) {
            requireKey(config, CONFIG_KEY_DRIVER_NAME);
            requireKey(config, CONFIG_KEY_JDBC_URL);
            return;
        }
        // 2.1 HTTP、Elasticsearch SQL：四个键都要有
        requireKey(config, CONFIG_KEY_API_URL);
        requireKey(config, CONFIG_KEY_METHOD);
        if (!config.containsKey(CONFIG_KEY_HEADER)) {
            throw exception(AJ_PARAM_REQUIRED, CONFIG_KEY_HEADER);
        }
        if (!config.containsKey(CONFIG_KEY_BODY)) {
            throw exception(AJ_PARAM_REQUIRED, CONFIG_KEY_BODY);
        }
        // 2.2 请求方式
        if (!AjHttpExecutor.isAllowedMethod(config.getString(CONFIG_KEY_METHOD))) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求方式只支持 " + String.join("、", AjHttpExecutor.allowedMethods()));
        }
        // 2.3 请求头必须是 JSON 对象：可以有 ${参数} 占位符，取数时才替换；保存时先替换成固定文本再解析
        parseHeaders(PLACEHOLDER.matcher(StrUtil.nullToEmpty(config.getString(CONFIG_KEY_HEADER))).replaceAll("0"));
    }

    private static void requireKey(JSONObject config, String key) {
        if (StrUtil.isBlank(config.getString(key))) {
            throw exception(AJ_PARAM_REQUIRED, key);
        }
    }

    /**
     * 解析请求头：JSON 对象，值转成字符串；空串表示没有请求头
     */
    static Map<String, String> parseHeaders(String header) {
        if (StrUtil.isBlank(header)) {
            return Collections.emptyMap();
        }
        Map<String, String> headers = JsonUtils.parseObject(header, new TypeReference<Map<String, String>>() {});
        return headers != null ? headers : Collections.emptyMap();
    }

    private AjDataSourceServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
