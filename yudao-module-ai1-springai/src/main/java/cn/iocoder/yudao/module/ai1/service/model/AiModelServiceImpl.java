package cn.iocoder.yudao.module.ai1.service.model;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelCapabilityEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.AiModelFactory;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrException;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.AiRerankOptions;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelCapabilityHintRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.model.AiModelMapper;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import cn.iocoder.yudao.module.ai1.util.AiReasoningUtils;
import cn.iocoder.yudao.module.ai1.util.AiSanitizerUtils;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.speech.AiSpeechModel;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import com.alibaba.cloud.ai.model.RerankModel;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.alibaba.cloud.ai.model.RerankResponse;
import com.volcengine.ark.runtime.service.ArkService;
import org.springframework.ai.document.Document;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.ai1.util.AiCommonUtils.resolveSpringPlaceholders;

/**
 * AI 模型 Service 实现类
 *
 * @author fansili
 */
@Service
@Validated
public class AiModelServiceImpl implements AiModelService {

    /**
     * 模型验证：发送的测试文本
     */
    private static final String TEST_TEXT = "ping";
    /**
     * 模型验证：对话的最大输出 Token 数
     *
     * 思考模型的思考过程也计入输出 Token，预算过小时会被思考耗尽而没有正文，所以留足余量
     */
    private static final int TEST_MAX_TOKENS = 1024;
    /**
     * 模型验证：失败根因的最大长度
     */
    private static final int TEST_MESSAGE_MAX_LENGTH = 300;

    @Resource
    private AiModelProviderService modelProviderService;

    @Resource
    private AiModelMapper modelMapper;

    @Resource
    private AiModelFactory modelFactory;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;

    @Override
    public Long createModel(AiModelSaveReqVO createReqVO) {
        // 1.1 校验平台与供应商一致
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(createReqVO.getPlatform());
        AiModelProviderDO provider = modelProviderService.validateModelProvider(createReqVO.getProviderId());
        validatePlatformMatchProvider(platform, provider);
        // 1.2 校验思考配置
        AiModelDO model = BeanUtils.toBean(createReqVO, AiModelDO.class);
        validateReasoningConfig(platform, provider, model.getType(), model.getReasoningConfig());
        // 1.3 校验对话模型的 Token 上限
        validateChatTokenLimit(model);

        // 2. 插入
        normalizeModel(model);
        modelMapper.insert(model);
        return model.getId();
    }

    @Override
    public void updateModel(AiModelSaveReqVO updateReqVO) {
        // 1.1 校验存在
        AiModelDO dbModel = validateModelExists(updateReqVO.getId());
        // 1.2 校验供应商、类型不能变更：Agent 以「供应商 + 模型」成对引用，模型不能改挂到其他供应商
        if (dbModel.getProviderId() != null && ObjUtil.notEqual(dbModel.getProviderId(), updateReqVO.getProviderId())) {
            throw exception(MODEL_NOT_BELONG_PROVIDER);
        }
        if (ObjUtil.notEqual(dbModel.getType(), updateReqVO.getType())) {
            throw exception(MODEL_TYPE_UPDATE_NOT_ALLOWED);
        }
        // 1.3 校验平台与供应商一致
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(updateReqVO.getPlatform());
        AiModelProviderDO provider = modelProviderService.validateModelProvider(updateReqVO.getProviderId());
        validatePlatformMatchProvider(platform, provider);
        // 1.4 校验思考配置
        AiModelDO updateObj = BeanUtils.toBean(updateReqVO, AiModelDO.class);
        validateReasoningConfig(platform, provider, updateObj.getType(), updateObj.getReasoningConfig());
        // 1.5 校验对话模型的 Token 上限
        validateChatTokenLimit(updateObj);

        // 2. 更新：归一为 null 的字段，由 updateForSave 与普通字段同一条 UPDATE 置空
        normalizeModel(updateObj);
        modelMapper.updateForSave(updateObj);
    }

    /**
     * 保存前归一化模型字段
     *
     * 1. 文字识别不使用温度、最大 Token、输入模态，归一为 null
     * 2. 上下文窗口、Top-P、Top-K 只有对话模型使用，其它类型归一为 null
     * 3. 未配置（null 或档位为空）的思考配置，归一为 null；已配置时只有对话模型能通过 validateReasoningConfig
     */
    private static void normalizeModel(AiModelDO model) {
        if (AiModelTypeEnum.OCR.getType().equals(model.getType())) {
            model.setTemperature(null).setMaxOutputTokens(null).setInputModalities(null);
        }
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.CHAT.getType())) {
            model.setContextTokens(null).setTopP(null).setTopK(null);
        }
        if (!AiReasoningUtils.isReasoningConfigured(model)) {
            model.setReasoningConfig(null);
        }
    }

    /**
     * 校验对话模型的 Token 上限：上下文窗口、输出上限都必填，且为正数；
     * 输出上限必须小于上下文窗口（窗口是输入、输出共用的，输出占满窗口时没有输入预算）。
     * 其它类型不校验，保持原有的取值范围
     *
     * 会话按「上下文窗口 - 本轮的输出预留」计算每轮的输入预算，按输出上限约束单条回复；导入远程模型时共用
     */
    static void validateChatTokenLimit(AiModelDO model) {
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.CHAT.getType())) {
            return;
        }
        if (model.getContextTokens() == null || model.getContextTokens() <= 0
                || model.getMaxOutputTokens() == null || model.getMaxOutputTokens() <= 0) {
            throw exception(MODEL_CHAT_TOKEN_LIMIT_REQUIRED);
        }
        if (model.getMaxOutputTokens() >= model.getContextTokens()) {
            throw exception(MODEL_CHAT_TOKEN_LIMIT_EXCEED_CONTEXT);
        }
    }

    /**
     * 校验模型的平台与所属供应商的平台一致：运行时客户端按供应商平台创建，参数按模型平台构建，不一致会请求错误的平台
     */
    private static void validatePlatformMatchProvider(AiPlatformEnum platform, AiModelProviderDO provider) {
        if (ObjUtil.notEqual(platform.getPlatform(), provider.getPlatform())) {
            throw exception(MODEL_PLATFORM_NOT_MATCH_PROVIDER, platform.getPlatform(), provider.getPlatform());
        }
    }

    /**
     * 校验思考配置的业务规则；档位格式、判重、默认档位、思考参数 null 已由 {@link AiModelSaveReqVO} 校验
     *
     * 未配置或清空时，不做平台相关的校验
     */
    private static void validateReasoningConfig(AiPlatformEnum platform, AiModelProviderDO provider, Integer type,
                                                AiModelDO.ReasoningConfig config) {
        if (!AiReasoningUtils.isReasoningConfigured(config)) {
            return;
        }
        AiReasoningUtils.validateReasoningConfig(platform, AiPlatformEnum.validatePlatform(provider.getPlatform()), type, config);
    }

    @Override
    public void deleteModel(Long id) {
        // 1.1 校验存在
        validateModelExists(id);
        // 1.2 校验没有被 Agent 使用
        if (agentService.getAgentCountByModelIds(Collections.singleton(id)) > 0) {
            throw exception(MODEL_USED_BY_AGENT);
        }
        // 1.3 校验没有被知识库使用
        if (knowledgeService.getKnowledgeCountByModelId(id) > 0) {
            throw exception(MODEL_USED_BY_KNOWLEDGE);
        }
        // 2. 删除
        modelMapper.deleteById(id);
    }

    @Override
    public List<AiModelDO> getModelList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return modelMapper.selectByIds(ids);
    }

    @Override
    public AiModelDO validateChatModel(Long providerId, Long modelId) {
        AiModelDO model = validateModel(modelId);
        if (providerId != null && ObjUtil.notEqual(model.getProviderId(), providerId)) {
            throw exception(MODEL_NOT_BELONG_PROVIDER);
        }
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.CHAT.getType())) {
            throw exception(MODEL_TYPE_NOT_CHAT);
        }
        return model;
    }

    /**
     * 校验模型存在
     */
    private AiModelDO validateModelExists(Long id) {
        AiModelDO model = modelMapper.selectById(id);
        if (model == null) {
            throw exception(MODEL_NOT_EXISTS);
        }
        return model;
    }

    @Override
    public AiModelDO getModel(Long id) {
        return modelMapper.selectById(id);
    }

    @Override
    public AiModelDO getRequiredDefaultModel(Integer type) {
        // 供应商已禁用、不存在的模型不能作为默认模型
        List<AiModelDO> models = filterEnabledProvider(modelMapper.selectListByStatusAndType(
                CommonStatusEnum.ENABLE.getStatus(), type, null));
        if (CollUtil.isEmpty(models)) {
            throw exception(MODEL_DEFAULT_NOT_EXISTS);
        }
        return models.get(0);
    }

    /**
     * 过滤出供应商存在且已启用的模型，保持原有顺序
     */
    private List<AiModelDO> filterEnabledProvider(List<AiModelDO> models) {
        if (CollUtil.isEmpty(models)) {
            return Collections.emptyList();
        }
        Map<Long, AiModelProviderDO> providers = convertMap(modelProviderService.getModelProviderList(), AiModelProviderDO::getId);
        return filterList(models, model -> {
            AiModelProviderDO provider = providers.get(model.getProviderId());
            return provider != null && CommonStatusEnum.isEnable(provider.getStatus());
        });
    }

    @Override
    public PageResult<AiModelDO> getModelPage(AiModelPageReqVO pageReqVO) {
        return modelMapper.selectPage(pageReqVO);
    }

    @Override
    public AiModelDO validateModel(Long id) {
        return validateModelWithProvider(id).model();
    }

    /**
     * 校验模型可用，并一并返回其供应商：同一调用链只查询一次模型、一次供应商
     */
    private ModelWithProvider validateModelWithProvider(Long id) {
        AiModelDO model = validateModelExists(id);
        if (CommonStatusEnum.isDisable(model.getStatus())) {
            throw exception(MODEL_DISABLE);
        }
        // 供应商不存在或已禁用时，其下模型同样不可用：给出明确错误，而不是在后续取密钥、地址时空指针
        return new ModelWithProvider(model, modelProviderService.validateModelProvider(model.getProviderId()));
    }

    /**
     * 模型及其供应商
     */
    private record ModelWithProvider(AiModelDO model, AiModelProviderDO provider) {
    }

    @Override
    public List<AiModelDO> getModelListByStatusAndType(Integer status, Integer type, String platform) {
        // 供应商已禁用的模型不出现在可选列表
        return filterEnabledProvider(modelMapper.selectListByStatusAndType(status, type, platform));
    }

    @Override
    public AiModelTestRespVO testModel(Long id) {
        AiModelDO model = validateModelExists(id);
        AiModelProviderDO provider = modelProviderService.validateModelProvider(model.getProviderId());
        // 文字识别需要图片，只校验配置：创建 OcrModel 时校验平台、密钥与模型标识的格式，不发起识别调用
        if (AiModelTypeEnum.OCR.getType().equals(model.getType())) {
            long beginTime = System.currentTimeMillis();
            AiModelTestRespVO respVO = new AiModelTestRespVO().setType(model.getType());
            try {
                buildOcrModel(model, provider);
                respVO.setSuccess(true).setMessage("文字识别配置校验通过（未发起识别调用）");
            } catch (RuntimeException ex) {
                respVO.setSuccess(false).setMessage(ex.getMessage());
            }
            return respVO.setElapsedMs(System.currentTimeMillis() - beginTime);
        }
        // 对话、嵌入、重排：按模型类型实际调用一次；不抛异常，失败时 success 为 false，message 为脱敏后的根因
        AiModelTestRespVO respVO = new AiModelTestRespVO().setType(model.getType());
        long beginTime = System.currentTimeMillis();
        try {
            if (AiModelTypeEnum.CHAT.getType().equals(model.getType())) {
                testChatModel(model, provider, respVO);
            } else if (AiModelTypeEnum.EMBEDDING.getType().equals(model.getType())) {
                testEmbeddingModel(model, provider, respVO);
            } else if (AiModelTypeEnum.RERANK.getType().equals(model.getType())) {
                testRerankModel(model, provider, respVO);
            } else {
                respVO.setSuccess(false).setMessage("暂不支持验证该类型的模型");
            }
        } catch (RuntimeException ex) {
            respVO.setSuccess(false).setMessage(buildTestFailMessage(ex, provider));
        }
        return respVO.setElapsedMs(System.currentTimeMillis() - beginTime);
    }

    @Override
    public List<AiModelCapabilityHintRespVO> getModelCapabilityHintList() {
        // Ollama 图片输入：见 AiSessionStreamRuntime#buildUserMessage 的 TODO
        return List.of(new AiModelCapabilityHintRespVO().setPlatform(AiPlatformEnum.OLLAMA.getPlatform())
                .setLevel(AiModelCapabilityEnum.IMAGE_INPUT.getLevel())
                .setFeature(AiModelCapabilityEnum.IMAGE_INPUT.getFeature())
                .setMessage("图片输入暂不可用：Ollama 只接受 Base64 编码的图片，当前按 URL 原样发送，Ollama 服务会拒绝"));
    }

    /**
     * 验证对话模型：发一条最小请求
     */
    private void testChatModel(AiModelDO model, AiModelProviderDO provider, AiModelTestRespVO respVO) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        ChatModel chatModel = modelFactory.getOrCreateChatModel(platform, provider.getApiKey(), provider.getUrl(),
                provider.getHeaders(), null);
        Prompt prompt = new Prompt(List.of(new UserMessage(TEST_TEXT)),
                AiChatUtils.buildChatOptions(platform, model.getModel(), null, TEST_MAX_TOKENS));
        ChatResponse response = ChatClient.create(chatModel).prompt(prompt).call().chatResponse();
        String content = AiChatUtils.getChatResponseContent(response);
        respVO.setSuccess(true).setMessage(StrUtil.isBlank(content) ? "对话调用成功，模型未返回文本"
                : "对话正常，模型已返回 " + content.length() + " 个字符");
    }

    /**
     * 验证嵌入模型：嵌入一段文本，回显实际输出的向量维度
     */
    private void testEmbeddingModel(AiModelDO model, AiModelProviderDO provider, AiModelTestRespVO respVO) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        EmbeddingModel embeddingModel = modelFactory.getOrCreateEmbeddingModel(platform, provider.getApiKey(),
                provider.getUrl(), provider.getHeaders(), model.getModel());
        float[] vector = embeddingModel.embed(TEST_TEXT);
        if (vector == null || vector.length == 0) {
            respVO.setSuccess(false).setMessage("嵌入调用成功，但未返回向量");
            return;
        }
        respVO.setSuccess(true).setDimension(vector.length).setMessage("嵌入正常，向量维度 " + vector.length);
    }

    /**
     * 验证重排模型：对两段候选文本重排一次；调用失败时由模型抛出脱敏后的异常，没有结果按失败返回
     */
    private void testRerankModel(AiModelDO model, AiModelProviderDO provider, AiModelTestRespVO respVO) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        RerankModel rerankModel = modelFactory.getOrCreateRerankModel(platform, provider.getApiKey(), provider.getUrl(),
                provider.getHeaders(), model.getModel());
        List<Document> documents = Arrays.asList(new Document("今天天气很好"), new Document("Spring AI 是一个 AI 应用开发框架"));
        RerankResponse response = rerankModel.call(new RerankRequest("什么是 Spring AI", documents,
                new AiRerankOptions().setTopN(documents.size())));
        if (CollUtil.isEmpty(response.getResults())) {
            respVO.setSuccess(false).setMessage("重排服务没有返回结果");
            return;
        }
        respVO.setSuccess(true).setMessage("重排正常，返回 " + response.getResults().size() + " 条");
    }

    /**
     * 模型验证失败的根因：取最内层异常消息，去掉密钥并限制长度
     */
    private static String buildTestFailMessage(RuntimeException ex, AiModelProviderDO provider) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = StrUtil.blankToDefault(root.getMessage(), root.getClass().getSimpleName());
        String apiKey;
        try {
            apiKey = resolveSpringPlaceholders(provider.getApiKey());
        } catch (RuntimeException ignore) {
            // 占位符不允许或未定义：没有可替换的明文
            apiKey = null;
        }
        return AiSanitizerUtils.sanitizeMessage(message, TEST_MESSAGE_MAX_LENGTH, apiKey);
    }

    // ========== 与 Spring AI 集成 ==========

    @Override
    public ChatModel getChatModel(Long id) {
        return getChatModel(id, null);
    }

    @Override
    public ChatModel getChatModel(Long id, Long sessionId) {
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        return modelFactory.getOrCreateChatModel(platform, provider.getApiKey(), provider.getUrl(),
                provider.getHeaders(), sessionId);
    }

    @Override
    public AiPlatformEnum validateReasoningPlatform(AiModelDO model) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        // 未配置思考：不查 API 密钥、不校验，与现状一致
        if (!AiReasoningUtils.isReasoningConfigured(model)) {
            return platform;
        }
        // 已配置思考：选客户端用 API 密钥的平台，路由用模型的平台，两者必须一致（库里已有的不一致数据也在这里拒绝）
        AiModelProviderDO provider = modelProviderService.validateModelProvider(model.getProviderId());
        if (!platform.getPlatform().equals(provider.getPlatform())) {
            throw exception(MODEL_REASONING_PLATFORM_MISMATCH, platform.getPlatform(), provider.getPlatform());
        }
        return platform;
    }

    @Override
    public ImageModel getImageModel(Long id) {
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        AiPlatformEnum platform = validateImagePlatform(model, provider);
        return modelFactory.getOrCreateImageModel(platform, provider.getApiKey(), provider.getUrl(), model.getModel());
    }

    @Override
    public MidjourneyApi getMidjourneyApi(Long id) {
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        validateImagePlatform(model, provider);
        return modelFactory.getOrCreateMidjourneyApi(provider.getApiKey(), provider.getUrl());
    }

    @Override
    public MidjourneyApi getMidjourneyApi(AiModelProviderDO provider) {
        // 绘图记录绑定的 API 密钥，平台可能在之后被修改，所以仍需校验
        if (ObjUtil.notEqual(provider.getPlatform(), AiPlatformEnum.MIDJOURNEY.getPlatform())) {
            throw exception(IMAGE_MODEL_PLATFORM_MISMATCH, AiPlatformEnum.MIDJOURNEY.getPlatform(), provider.getPlatform());
        }
        return modelFactory.getOrCreateMidjourneyApi(provider.getApiKey(), provider.getUrl());
    }

    @Override
    public ArkService getArkService(Long id) {
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        validateImagePlatform(model, provider);
        return modelFactory.getOrCreateArkService(provider.getApiKey(), provider.getUrl());
    }

    /**
     * 校验绘图模型的平台，与 API 密钥的平台一致
     *
     * 客户端按 API 密钥的平台创建，而绘图参数按模型的平台构建，两者不一致时会请求错误的平台
     */
    private static AiPlatformEnum validateImagePlatform(AiModelDO model, AiModelProviderDO provider) {
        if (ObjUtil.notEqual(model.getPlatform(), provider.getPlatform())) {
            throw exception(IMAGE_MODEL_PLATFORM_MISMATCH, model.getPlatform(), provider.getPlatform());
        }
        return AiPlatformEnum.validatePlatform(provider.getPlatform());
    }

    @Override
    public SunoApi getSunoApi(AiModelProviderDO provider) {
        return modelFactory.getOrCreateSunoApi(provider.getApiKey(), provider.getUrl());
    }

    @Override
    public AiSpeechModel getTextToSpeechModel(AiModelProviderDO provider, String model) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        return modelFactory.getOrCreateTextToSpeechModel(platform, provider.getApiKey(), provider.getUrl(), model);
    }

    @Override
    public TranscriptionModel getTranscriptionModel(AiModelProviderDO provider, String model) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        return modelFactory.getOrCreateTranscriptionModel(platform, provider.getApiKey(), provider.getUrl(), model);
    }

    @Override
    public TencentTtsApi getTencentTtsApi(AiModelProviderDO provider) {
        return modelFactory.getOrCreateTencentTtsApi(provider.getApiKey(), provider.getUrl());
    }

    @Override
    public OcrModel getOcrModel(Long id) {
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        return buildOcrModel(model, provider);
    }

    @Override
    public RerankModel getRerankModel(Long id) {
        // 1. 校验模型、供应商可用，且是重排模型
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.RERANK.getType())) {
            throw exception(MODEL_USE_TYPE_ERROR);
        }

        // 2. 创建或获取 RerankModel 对象
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        return modelFactory.getOrCreateRerankModel(platform, provider.getApiKey(), provider.getUrl(),
                provider.getHeaders(), model.getModel());
    }

    @Override
    public List<AiModelDO> getOcrModelList() {
        List<AiModelDO> models = modelMapper.selectListByStatusAndType(
                CommonStatusEnum.ENABLE.getStatus(), AiModelTypeEnum.OCR.getType(), null);
        Map<Long, AiModelProviderDO> apiKeys = convertMap(modelProviderService.getModelProviderList(), AiModelProviderDO::getId);
        return filterList(models, model -> {
            AiModelProviderDO provider = apiKeys.get(model.getProviderId());
            return provider != null && CommonStatusEnum.isEnable(provider.getStatus())
                    && ObjUtil.equals(model.getPlatform(), provider.getPlatform());
        });
    }

    /**
     * 校验文字识别模型，并创建（或从缓存获得）OcrModel；创建时只校验密钥、模型标识的格式，不发起调用
     *
     * 只用于运行时获取、显式验证；管理保存时不调用，允许先维护尚不可用的配置
     */
    private OcrModel buildOcrModel(AiModelDO model, AiModelProviderDO provider) {
        // 1.1 校验模型类型
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.OCR.getType())) {
            throw exception(MODEL_USE_TYPE_ERROR);
        }
        // 1.2 校验模型与供应商的平台一致
        if (ObjUtil.notEqual(model.getPlatform(), provider.getPlatform())) {
            throw exception(OCR_MODEL_PLATFORM_MISMATCH, model.getPlatform(), provider.getPlatform());
        }

        // 2. 创建 OcrModel：工厂校验平台支持文字识别，以及密钥、模型标识的格式
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());
        try {
            return modelFactory.getOrCreateOcrModel(platform, provider.getApiKey(), provider.getUrl(), model.getModel());
        } catch (OcrException ex) { // 异常消息已脱敏，不含密钥
            throw exception(OCR_CONFIG_INVALID, ex.getMessage());
        }
    }

    @Override
    public VectorStore getOrCreateVectorStore(Long id, Map<String, Class<?>> metadataFields) {
        // 获取模型 + 密钥
        ModelWithProvider modelWithProvider = validateModelWithProvider(id);
        AiModelDO model = modelWithProvider.model();
        AiModelProviderDO provider = modelWithProvider.provider();
        // 只有向量模型才能用于创建向量库：对话等其他类型的模型不能当 embedding 使用
        if (ObjUtil.notEqual(model.getType(), AiModelTypeEnum.EMBEDDING.getType())) {
            throw exception(MODEL_USE_TYPE_ERROR);
        }
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(provider.getPlatform());

        // 创建或获取 EmbeddingModel 对象
        EmbeddingModel embeddingModel = modelFactory.getOrCreateEmbeddingModel(
                platform, provider.getApiKey(), provider.getUrl(), provider.getHeaders(), model.getModel());

        // 创建或获取 VectorStore 对象
         return modelFactory.getOrCreateVectorStore(SimpleVectorStore.class, embeddingModel, metadataFields);
//         return modelFactory.getOrCreateVectorStore(QdrantVectorStore.class, embeddingModel, metadataFields);
//         return modelFactory.getOrCreateVectorStore(RedisVectorStore.class, embeddingModel, metadataFields);
//         return modelFactory.getOrCreateVectorStore(MilvusVectorStore.class, embeddingModel, metadataFields);
    }

}