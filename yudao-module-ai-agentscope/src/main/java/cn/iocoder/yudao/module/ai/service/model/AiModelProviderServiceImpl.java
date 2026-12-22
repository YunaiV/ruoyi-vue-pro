package cn.iocoder.yudao.module.ai.service.model;

import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.google.common.annotations.VisibleForTesting;
import io.agentscope.core.model.transport.HttpTransportException;
import io.agentscope.core.model.ModelHttpException;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.GenerateOptions;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.anthropic.errors.AnthropicServiceException;
import cn.hutool.http.ContentType;
import cn.hutool.http.Header;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpStatus;
import cn.hutool.http.Method;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderImportModelsReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderRemoteModelRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelProviderMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactory;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactoryImpl;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiReasoningUtils;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 模型供应商 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiModelProviderServiceImpl implements AiModelProviderService {

    /**
     * 导入模型的默认排序
     */
    private static final int IMPORT_MODEL_SORT = 100;
    /**
     * 远程模型没有返回上下文窗口时的默认值：1m，按十进制
     */
    static final int DEFAULT_CONTEXT_TOKENS = 1_000_000;
    /**
     * 远程模型没有返回输出上限时的默认值：128k，按十进制
     */
    static final int DEFAULT_MAX_OUTPUT_TOKENS = 128_000;

    /**
     * 拉取模型请求的连接超时，单位：毫秒
     */
    private static final int CONNECT_TIMEOUT = 5000;
    /**
     * 拉取模型请求的读取超时，单位：毫秒
     */
    private static final int READ_TIMEOUT = 8000;
    /**
     * 连通测试：发送的最小对话文本
     */
    private static final String CONNECT_TEST_TEXT = "hi";

    @Resource
    private AiModelProviderMapper modelProviderMapper;
    @Resource
    private AiModelMapper modelMapper;

    @Resource
    private AiModelFactory modelFactory;
    @Resource
    private TransactionTemplate transactionTemplate;

    @Override
    public Long createModelProvider(AiModelProviderSaveReqVO createReqVO) {
        // 插入
        AiModelProviderDO provider = BeanUtils.toBean(createReqVO, AiModelProviderDO.class)
                .setHeaders(AiCommonUtils.normalizeHeaders(createReqVO.getHeaders()));
        modelProviderMapper.insert(provider);
        return provider.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateModelProvider(AiModelProviderSaveReqVO updateReqVO) {
        // 1.1 校验存在
        AiModelProviderDO provider = validateModelProviderExists(updateReqVO.getId());
        AiModelProviderDO updateObj = BeanUtils.toBean(updateReqVO, AiModelProviderDO.class)
                .setHeaders(AiCommonUtils.normalizeHeaders(updateReqVO.getHeaders()));
        // 1.2 平台、或连接配置变化使思考参数的发送路由变化时，校验其下模型的配置适用于新配置
        boolean platformChanged = ObjUtil.notEqual(provider.getPlatform(), updateReqVO.getPlatform());
        validateModelListMatchPlatform(provider, updateObj, platformChanged);

        // 2. 更新：可空字段（地址、请求头、备注、头像）传 null 表示清空
        modelProviderMapper.updateForSave(updateObj);

        // 3. 平台变化时，同步到其下的模型：模型的平台随供应商
        if (platformChanged) {
            modelMapper.updateListByProviderId(provider.getId(), new AiModelDO().setPlatform(updateReqVO.getPlatform()));
        }
    }

    /**
     * 校验供应商下的模型适用于变更后的配置：模型的平台随供应商变更，思考参数按平台的路由发送，
     * 按保存模型时的同一规则复核已配置的思考档位，不适用时拒绝变更，由管理员先调整或清空该模型的思考配置
     *
     * 1. 平台变化：复核
     * 2. 平台不变，地址、密钥、请求 Header 变化：OpenAI Responses 路由变化时复核（见 AiModelFactoryImpl#isProviderResponsesRoute），
     *    例如中转地址改为官方端点；路由不变时不复核
     * 3. 其它字段变化：不复核
     *
     * @param provider        变更前的供应商
     * @param updateObj       变更后的供应商，请求 Header 已规范化
     * @param platformChanged 平台是否变化
     */
    @VisibleForTesting
    void validateModelListMatchPlatform(AiModelProviderDO provider, AiModelProviderDO updateObj,
                                                boolean platformChanged) {
        // 1. 平台、连接配置都没有变化，或没有配置思考的模型：不复核
        if (!platformChanged && ObjUtil.equals(provider.getUrl(), updateObj.getUrl())
                && ObjUtil.equals(provider.getApiKey(), updateObj.getApiKey())
                && ObjUtil.equals(provider.getHeaders(), updateObj.getHeaders())) {
            return;
        }
        List<AiModelDO> models = filterList(modelMapper.selectListByProviderId(provider.getId()),
                model -> AiReasoningUtils.isReasoningConfigured(model));
        if (CollUtil.isEmpty(models)) {
            return;
        }
        // 2. 平台不变时，只在 Responses 路由变化时复核
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(updateObj.getPlatform());
        boolean responsesRoute = AiModelFactoryImpl.isProviderResponsesRoute(platform, updateObj.getApiKey(),
                updateObj.getUrl(), updateObj.getHeaders());
        if (!platformChanged && responsesRoute == AiModelFactoryImpl.isProviderResponsesRoute(platform,
                provider.getApiKey(), provider.getUrl(), provider.getHeaders())) {
            return;
        }
        // 3. 按变更后的平台与路由复核
        for (AiModelDO model : models) {
            try {
                AiReasoningUtils.validateReasoningConfig(platform, platform, model.getType(), model.getReasoningConfig(),
                        responsesRoute);
            } catch (ServiceException ex) {
                throw exception(MODEL_PROVIDER_PLATFORM_REASONING_INCOMPATIBLE, model.getName(), updateObj.getPlatform(),
                        ex.getMessage());
            }
        }
    }

    @Override
    public void deleteModelProvider(Long id) {
        // 1.1 校验存在
        validateModelProviderExists(id);
        // 1.2 校验没有模型
        if (modelMapper.selectCountByProviderId(id) > 0) {
            throw exception(MODEL_PROVIDER_HAS_MODEL);
        }
        // 2. 删除
        modelProviderMapper.deleteById(id);
    }

    /**
     * 校验模型供应商存在
     */
    @VisibleForTesting
    AiModelProviderDO validateModelProviderExists(Long id) {
        AiModelProviderDO provider = modelProviderMapper.selectById(id);
        if (provider == null) {
            throw exception(MODEL_PROVIDER_NOT_EXISTS);
        }
        return provider;
    }

    @Override
    public AiModelProviderDO getModelProvider(Long id) {
        return modelProviderMapper.selectById(id);
    }

    @Override
    public AiModelProviderDO validateModelProvider(Long id) {
        AiModelProviderDO provider = validateModelProviderExists(id);
        if (CommonStatusEnum.isDisable(provider.getStatus())) {
            throw exception(MODEL_PROVIDER_DISABLE);
        }
        return provider;
    }

    @Override
    public PageResult<AiModelProviderDO> getModelProviderPage(AiModelProviderPageReqVO pageReqVO) {
        return modelProviderMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiModelProviderDO> getModelProviderList() {
        return modelProviderMapper.selectList();
    }

    @Override
    public List<AiModelProviderDO> getModelProviderList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return modelProviderMapper.selectByIds(ids);
    }

    @Override
    public AiModelProviderDO getRequiredDefaultModelProvider(String platform, Integer status) {
        AiModelProviderDO provider = modelProviderMapper.selectFirstByPlatformAndStatus(platform, status);
        if (provider == null) {
            throw exception(MODEL_PROVIDER_NOT_EXISTS);
        }
        return provider;
    }

    // ========== 连通测试、远程模型 ==========
    // 连通测试、拉取模型会发起远程请求：不开启事务，避免远程请求期间占用数据库连接

    @Override
    public AiModelProviderConnectRespVO testModelProvider(Long id) {
        // 1. 校验供应商、平台；填写了地址时校验协议，未填写时由 SDK 使用默认地址
        AiModelProviderDO provider = validateModelProviderExists(id);
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        if (StrUtil.isNotBlank(provider.getUrl())) {
            resolveProviderUrl(provider);
        }

        // 2. 选择模型：优先该供应商下启用的对话模型，没有时为 null，使用平台默认模型
        AiModelDO model = modelMapper.selectFirstByProviderIdAndTypeAndStatus(id,
                AiModelTypeEnum.CHAT.getType(), CommonStatusEnum.ENABLE.getStatus());
        String modelName = model != null ? model.getModel() : null;
        String modelLabel = modelName != null ? "模型(" + modelName + ")" : "平台默认模型";

        // 3. 用供应商自己的配置创建对话客户端，真实调用一次
        long startTime = System.currentTimeMillis();
        try {
            Model chatModel = modelFactory.getOrCreateChatModel(platform, provider.getApiKey(), provider.getUrl(),
                    provider.getHeaders(), null);
            // 选定模型时，按平台构建 GenerateOptions 带上型号；未选定时不带 GenerateOptions，与原有行为一致
            GenerateOptions options = modelName != null
                    ? AiChatUtils.buildGenerateOptions(platform, modelName, null, null) : null;
            AiChatUtils.call(chatModel, Collections.singletonList(AiChatUtils.buildUserMsg(CONNECT_TEST_TEXT)), options);
            return buildConnectResult(true, HttpStatus.HTTP_OK, "连通正常：对话调用成功（" + modelLabel + "）", startTime);
        } catch (RuntimeException ex) {
            // 4. 失败：不回传异常原文，避免带出密钥、Header、上游响应
            Integer httpCode = getHttpCode(ex);
            log.warn("[testModelProvider][供应商({}) 平台({}) 模型({}) 连通测试失败，httpCode({}) 异常({})]",
                    id, platform.getPlatform(), modelName, httpCode, ex.getClass().getName());
            return buildConnectResult(false, httpCode, buildConnectFailMessage(ex, httpCode, modelLabel), startTime);
        }
    }

    @Override
    public List<AiModelProviderRemoteModelRespVO> getRemoteModelList(Long id) {
        AiModelProviderDO provider = validateModelProviderWithUrl(id);
        String url = resolveProviderUrl(provider);
        return getRemoteModelList(url, AiCommonUtils.resolveSpringPlaceholders(provider.getApiKey()),
                AiCommonUtils.resolveSpringPlaceholders(provider.getHeaders()));
    }

    @Override
    public List<String> getImportedModelList(Long id) {
        validateModelProviderExists(id);
        return convertList(modelMapper.selectListByProviderId(id), model -> StrUtil.trim(model.getModel()));
    }

    @Override
    public int importRemoteModelList(AiModelProviderImportModelsReqVO reqVO) {
        // 1.1 校验供应商
        AiModelProviderDO provider = validateModelProviderExists(reqVO.getProviderId());
        // 1.2 过滤已存在的模型标识：含已停用的；两边都去掉首尾空白再比较，与导入弹窗的判重一致
        Map<String, AiModelProviderImportModelsReqVO.Model> models = new LinkedHashMap<>();
        for (AiModelProviderImportModelsReqVO.Model model : reqVO.getModels()) {
            if (model != null && StrUtil.isNotBlank(model.getModel())) {
                models.putIfAbsent(model.getModel().trim(), model);
            }
        }
        models.keySet().removeAll(getImportedModelList(provider.getId()));
        if (CollUtil.isEmpty(models)) {
            throw exception(MODEL_IMPORT_ALL_EXISTS);
        }
        // 2. 构建模型：名称取模型标识，默认为对话模型、开启。
        // 上下文窗口、输出 Token 上限必须填写且有效，与保存模型时是同一个校验，不补默认值
        List<AiModelDO> list = convertList(models.entrySet(), entry -> new AiModelDO().setProviderId(provider.getId())
                .setPlatform(provider.getPlatform()).setName(entry.getKey()).setModel(entry.getKey())
                .setType(AiModelTypeEnum.CHAT.getType())
                .setContextTokens(entry.getValue().getContextTokens()).setMaxOutputTokens(entry.getValue().getMaxOutputTokens())
                .setSort(IMPORT_MODEL_SORT).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        list.forEach(AiModelServiceImpl::validateChatTokenLimit);
        // 短事务包住批量插入：部分数据库的批量插入是逐行执行的，中途失败时整批回滚
        transactionTemplate.executeWithoutResult(status -> modelMapper.insertBatch(list));
        return list.size();
    }

    /**
     * 解析供应商地址的环境变量占位符，并校验协议
     */
    private static String resolveProviderUrl(AiModelProviderDO provider) {
        String url = AiCommonUtils.resolveSpringPlaceholders(provider.getUrl());
        AiCommonUtils.validateProviderUrl(url);
        return url;
    }

    /**
     * 校验模型供应商存在，且配置了 API 地址
     */
    @VisibleForTesting
    AiModelProviderDO validateModelProviderWithUrl(Long id) {
        AiModelProviderDO provider = validateModelProviderExists(id);
        if (StrUtil.isBlank(provider.getUrl())) {
            throw exception(MODEL_PROVIDER_URL_EMPTY);
        }
        return provider;
    }

    /**
     * 获得连通测试失败的 HTTP 状态码：只取 AgentScope 模型异常、HTTP 传输异常、Anthropic SDK 异常与 RestClient 异常中结构化的状态码
     *
     * @param ex 异常
     * @return HTTP 状态码；未获得时返回 null
     */
    static Integer getHttpCode(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause() != cause ? cause.getCause() : null) {
            if (cause instanceof ModelHttpException && ((ModelHttpException) cause).getStatusCode() != null) {
                ModelHttpException httpEx = (ModelHttpException) cause;
                return httpEx.getStatusCode();
            }
            if (cause instanceof HttpTransportException && ((HttpTransportException) cause).getStatusCode() != null) {
                HttpTransportException transportEx = (HttpTransportException) cause;
                return transportEx.getStatusCode();
            }
            if (cause instanceof AnthropicServiceException) {
                AnthropicServiceException anthropicEx = (AnthropicServiceException) cause;
                return anthropicEx.statusCode();
            }
            if (cause instanceof RestClientResponseException) {
                RestClientResponseException responseEx = (RestClientResponseException) cause;
                return responseEx.getStatusCode().value();
            }
        }
        return null;
    }

    /**
     * 连通测试失败的说明：业务异常是本系统的提示，可直接返回；其它只给出状态码或异常类型，不回传原文
     *
     * @param modelLabel 本次使用的模型说明：「模型(xxx)」或「平台默认模型」
     */
    private static String buildConnectFailMessage(RuntimeException ex, Integer httpCode, String modelLabel) {
        if (ex instanceof ServiceException) {
            return "连通失败：" + ex.getMessage();
        }
        if (ObjectUtils.equalsAny(httpCode, HttpStatus.HTTP_UNAUTHORIZED, HttpStatus.HTTP_FORBIDDEN)) {
            return "认证失败：HTTP " + httpCode + "，请检查 API 密钥";
        }
        if (httpCode != null) {
            return "调用失败：HTTP " + httpCode + "，请检查服务地址、Header，以及" + modelLabel + "是否可用";
        }
        return "调用失败（" + ex.getClass().getSimpleName() + "），请检查服务地址、密钥、Header，以及" + modelLabel + "是否可用";
    }

    /**
     * 拉取远程模型列表：GET {baseUrl}/models，解析 data[] 的模型标识与 Token 上限
     *
     * @param baseUrl 接口地址，已解析占位符
     * @param apiKey  API 密钥，已解析占位符
     * @param headers 请求 Header，已解析占位符
     * @return 模型列表
     */
    private static List<AiModelProviderRemoteModelRespVO> getRemoteModelList(String baseUrl, String apiKey, Map<String, String> headers) {
        // 1. 请求 GET /models：非 HTTP 200 时，提示检查配置
        String url = AiCommonUtils.normalizeOpenAiModelListBaseUrl(baseUrl) + "/models";
        HttpOutcome outcome = executeGet(url, apiKey, headers);
        if (outcome.getHttpCode() != HttpStatus.HTTP_OK) {
            log.warn("[getRemoteModelList][地址({}) 模型拉取失败，httpCode({}) message({})]", url, outcome.getHttpCode(), outcome.getMessage());
            throw exception(MODEL_PROVIDER_REMOTE_MODEL_LOAD_FAIL);
        }

        // 2. 解析 data[]：解析失败时，提示检查配置；解析结果为空时，提示无可用模型
        List<AiModelProviderRemoteModelRespVO> models = parseRemoteModelList(outcome.getBody());
        if (models == null) {
            log.warn("[getRemoteModelList][地址({}) 模型数据解析失败，body({})]", url, StrUtil.maxLength(outcome.getBody(), 200));
            throw exception(MODEL_PROVIDER_REMOTE_MODEL_LOAD_FAIL);
        }
        if (CollUtil.isEmpty(models)) {
            throw exception(MODEL_PROVIDER_REMOTE_MODEL_EMPTY);
        }
        return models;
    }

    /**
     * 解析 GET /models 响应的 data[]：取每个对象的 id 与 Token 上限；只有 id 的模型同样返回，上限按默认值预填
     *
     * 响应不是 JSON 对象、或 data 存在但不是数组时，视为解析失败（与源码一致）
     *
     * @param body 响应体
     * @return 模型列表；解析失败返回 null
     */
    static List<AiModelProviderRemoteModelRespVO> parseRemoteModelList(String body) {
        Map<String, Object> root = JsonUtils.parseMap(body);
        if (root == null) {
            return null;
        }
        Object data = root.get("data");
        if (data != null && !(data instanceof List)) {
            return null;
        }
        List<AiModelProviderRemoteModelRespVO> models = new ArrayList<>();
        if (data != null) {
            for (Object item : (List<?>) data) {
                AiModelProviderRemoteModelRespVO model = parseRemoteModel(item);
                if (model != null) {
                    models.add(model);
                }
            }
        }
        return models;
    }

    /**
     * 解析单个远程模型的标识、上下文窗口与输出上限，用于导入时预填，管理员可以更正
     *
     * 1. 各项按别名顺序取第一个有效的正数；顶层没有时，上下文窗口、输出上限再看 top_provider（OpenRouter 的常见结构）
     * 2. 供应商没有返回时用默认值：上下文窗口 {@link #DEFAULT_CONTEXT_TOKENS}、输出上限 {@link #DEFAULT_MAX_OUTPUT_TOKENS}
     * 3. 例外：供应商返回了上下文窗口、没有返回输出上限，而默认的输出上限不小于这个窗口（小窗口模型）时，
     *    输出上限留空，由管理员填写
     * 输入上限不解析、不保存：每轮的输入预算由「上下文窗口 - 本轮的输出预留」算出
     *
     * @return 远程模型；不是对象、或没有模型标识时返回 null
     */
    @SuppressWarnings("unchecked")
    private static AiModelProviderRemoteModelRespVO parseRemoteModel(Object item) {
        if (!(item instanceof Map)) {
            return null;
        }
        Map<String, Object> map = (Map<String, Object>) item;
        String id = MapUtil.getStr(map, "id");
        if (StrUtil.isBlank(id)) {
            return null;
        }
        Map<String, Object> topProvider = map.get("top_provider") instanceof Map
                ? (Map<String, Object>) map.get("top_provider") : Collections.emptyMap();
        // 1. 供应商返回的值
        Integer contextTokens = ObjUtil.defaultIfNull(getTokens(map, "context_window", "context_length", "max_model_len"),
                getTokens(topProvider, "context_length"));
        Integer maxOutputTokens = ObjUtil.defaultIfNull(getTokens(map, "max_output_tokens", "max_completion_tokens", "max_tokens"),
                getTokens(topProvider, "max_completion_tokens"));
        // 2. 默认值：默认的输出上限装不进供应商返回的窗口时不使用
        if (maxOutputTokens == null && (contextTokens == null || DEFAULT_MAX_OUTPUT_TOKENS < contextTokens)) {
            maxOutputTokens = DEFAULT_MAX_OUTPUT_TOKENS;
        }
        if (contextTokens == null) {
            contextTokens = DEFAULT_CONTEXT_TOKENS;
        }
        return new AiModelProviderRemoteModelRespVO().setModel(id).setContextTokens(contextTokens)
                .setMaxOutputTokens(maxOutputTokens);
    }

    /**
     * 按别名顺序取第一个有效的 Token 数
     */
    private static Integer getTokens(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Integer tokens = parseTokens(map.get(key));
            if (tokens != null) {
                return tokens;
            }
        }
        return null;
    }

    /**
     * 解析 Token 数：正整数，或带 k、m 后缀的写法（十进制，128k = 128000，1m = 1000000）；其它情况返回 null
     */
    static Integer parseTokens(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim().toLowerCase();
        long unit = 1;
        if (text.endsWith("k")) {
            unit = 1_000;
        } else if (text.endsWith("m")) {
            unit = 1_000_000;
        }
        if (unit > 1) {
            text = text.substring(0, text.length() - 1).trim();
        }
        try {
            BigDecimal tokens = new BigDecimal(text).multiply(BigDecimal.valueOf(unit));
            // 只接受正整数，且在 int 范围内
            if (tokens.signum() <= 0 || tokens.stripTrailingZeros().scale() > 0
                    || tokens.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
                return null;
            }
            return tokens.intValueExact();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 执行 OpenAI 兼容接口的 GET 请求，地址非法、网络异常时记录原因
     *
     * @param url     请求地址
     * @param apiKey  API 密钥
     * @param headers 请求 Header
     * @return 请求结果
     */
    private static HttpOutcome executeGet(String url, String apiKey, Map<String, String> headers) {
        try {
            HttpRequest request = buildOpenAiRequest(url, apiKey, headers);
            try (HttpResponse response = request.execute()) {
                return new HttpOutcome(response.getStatus(), null, response.body());
            }
        } catch (Exception e) {
            // HTTP 客户端异常可能包含密钥或 Header 原文，不能直接回传
            return new HttpOutcome(0, "请求发送失败，请检查服务地址、密钥及 Header（"
                    + e.getClass().getSimpleName() + "）", null);
        }
    }

    /**
     * 构建 OpenAI 兼容接口的 GET 请求：携带 API 密钥与静态 Header
     *
     * @param url     请求地址
     * @param apiKey  API 密钥
     * @param headers 请求 Header
     * @return HTTP 请求
     */
    private static HttpRequest buildOpenAiRequest(String url, String apiKey, Map<String, String> headers) {
        HttpRequest request = HttpRequest.of(url).method(Method.GET)
                .setConnectionTimeout(CONNECT_TIMEOUT).setReadTimeout(READ_TIMEOUT)
                .header(Header.ACCEPT, ContentType.JSON.getValue());
        if (StrUtil.isNotBlank(apiKey)) {
            request.bearerAuth(apiKey);
        }
        if (MapUtil.isNotEmpty(headers)) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                String key = header.getKey();
                String value = header.getValue();
                // 拉取模型不属于会话：带 {session} 占位符的 Header 不发出
                if (StrUtil.isBlank(key) || StrUtil.contains(value, AiCommonUtils.SESSION_HEADER_PLACEHOLDER)) {
                    continue;
                }
                request.header(key.trim(), StrUtil.nullToEmpty(value));
            }
        }
        return request;
    }

    /**
     * 构建连通测试结果，并计算耗时
     */
    private static AiModelProviderConnectRespVO buildConnectResult(boolean connectable, Integer httpCode, String message, long startTime) {
        return new AiModelProviderConnectRespVO().setConnectable(connectable).setHttpCode(httpCode).setMessage(message)
                .setElapsedMs(System.currentTimeMillis() - startTime);
    }

    /**
     * HTTP 请求结果
     */
    @Data
    @AllArgsConstructor
    private static class HttpOutcome {

        /**
         * HTTP 状态码，0 表示网络异常未收到响应
         */
        private int httpCode;
        /**
         * 异常信息
         */
        private String message;
        /**
         * 响应体
         */
        private String body;

    }

}
