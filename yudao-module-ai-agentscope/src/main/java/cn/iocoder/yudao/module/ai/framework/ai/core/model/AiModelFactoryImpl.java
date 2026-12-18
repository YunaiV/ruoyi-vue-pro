package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.iocoder.yudao.module.ai.framework.ai.core.model.ModelRoutingChatModel.ClientKey;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.azure.AzureDeploymentChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.azure.AzureOpenAiUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baichuan.BaiChuanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.gemini.GeminiChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan.HunYuanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.mimo.MiMoChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot.MoonshotChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiCompatibleChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.stepfun.StepFunChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.xinghuo.XingHuoChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan.YiYanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.zhipu.ZhiPuChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.OpenAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.StabilityAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.TongYiImageModel;
import com.google.common.collect.ImmutableMap;
import com.volcengine.ark.runtime.service.ArkService;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageModel;
import java.io.File;
import cn.hutool.core.io.FileUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiSimpleVectorIndex;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiVectorStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiSimpleVectorStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.AzureOpenAiEmbeddingModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.OllamaEmbeddingModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.OpenAiCompatibleEmbeddingModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.AiEmbeddingModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.tongyi.TongYiRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.CompatibleRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.volcengine.VolcEngineOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.tongyi.TongYiOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.tencent.TencentOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.siliconflow.SiliconFlowOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.deepseek.DeepSeekOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.baidu.BaiduOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.tongyi.TongYiTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.tencent.TencentTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.deepseek.DeepSeekTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.baidu.BaiduTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.AiRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.AiTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.deepseek.DeepSeekTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baidu.BaiduTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi.TongYiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.TencentTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechModel;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Singleton;
import cn.hutool.core.lang.func.Func0;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiReasoningUtils;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolChoice;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.model.transport.HttpRequest;
import io.agentscope.core.model.transport.HttpResponse;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.HttpTransportException;
import io.agentscope.core.model.transport.HttpTransportFactory;
import io.agentscope.extensions.model.anthropic.AnthropicChatModel;
import io.agentscope.extensions.model.dashscope.DashScopeChatModel;
import io.agentscope.extensions.model.ollama.OllamaChatModel;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.compat.deepseek.DeepSeekFormatter;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_PROVIDER_HEADERS_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.OCR_MODEL_PLATFORM_NOT_SUPPORTED;

/**
 * AI Model 模型工厂的实现类
 *
 * 1. OpenAI 及其兼容协议的平台统一使用 AgentScope 的 {@link OpenAIChatModel}：百川、豆包、Gemini 等各供应商封装为独立的
 *    XxxChatModel（如 {@link ZhiPuChatModel}），各自声明默认地址、接口路径、默认型号、消息格式化器，本工厂只按平台路由
 * 2. 通义千问、Anthropic、Ollama 使用各自的 AgentScope 模型扩展
 * 3. OpenAI 兼容协议的客户端实例不带业务型号：型号、采样与思考参数由每次请求的 GenerateOptions 携带，同一供应商的多个型号共用一个实例；
 *    各供应商封装的客户端及 OpenAI、DeepSeek、通义、Anthropic 以默认型号兜底，请求没有型号时（供应商连通测试）使用；
 *    Azure（部署名）、Ollama（本机已拉取的型号）没有可用的默认型号，必须由请求指定
 * 4. 通义、Anthropic、Ollama 的扩展只认构建客户端时的型号，按每次请求的型号路由到各自的客户端实例，见 {@link ModelRoutingChatModel}
 *
 * 模型实例（含持有的原生客户端）按平台、密钥、地址、Header 缓存复用，不在每次请求时重建
 *
 * @author 芋道源码
 */
public class AiModelFactoryImpl implements AiModelFactory {

    /**
     * 客户端实例上的占位型号：AgentScope 的模型构建器要求型号非空，实际型号以每次请求的 GenerateOptions 为准
     *
     * 只用于型号必须由用户指定的 Azure（部署名）、Ollama（本机已拉取的型号）：没有可用的默认型号，不假造
     */
    private static final String MODEL_PLACEHOLDER = "default";

    /**
     * 各平台的默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品各客户端的默认型号一致
     */
    private static final String OPENAI_MODEL_DEFAULT = "gpt-5-mini";
    private static final String DEEPSEEK_MODEL_DEFAULT = "deepseek-v4-flash";
    private static final String DASHSCOPE_MODEL_DEFAULT = "qwen-plus";
    private static final String ANTHROPIC_MODEL_DEFAULT = "claude-haiku-4-5";

    /**
     * Anthropic 扩展默认的 API 版本：该版本不接受 temperature、top_p、top_k
     *
     * 与 AgentScope Anthropic 扩展的 AnthropicToolsHelper#DEFAULT_API_VERSION 一致（库里是私有常量）
     */
    private static final String ANTHROPIC_DEFAULT_API_VERSION = "2026-10-21";
    /**
     * Anthropic 的 API 版本请求 Header
     */
    private static final String ANTHROPIC_API_VERSION_HEADER = "anthropic-version";

    private static final String OPENAI_BASE_URL = "https://api.openai.com/v1";
    private static final String DEEPSEEK_BASE_URL = "https://api.deepseek.com";
    /**
     * Ollama 的默认地址：供应商未填写地址时使用，与 Spring AI 制品、LangChain4j 制品一致
     */
    private static final String OLLAMA_BASE_URL = "http://localhost:11434";

    /**
     * 向量模型支持自定义请求 Header 的平台
     */
    private static final Set<AiPlatformEnum> HEADERS_EMBEDDING_PLATFORMS = EnumSet.of(AiPlatformEnum.OPENAI,
            AiPlatformEnum.AZURE, AiPlatformEnum.OLLAMA);
    /**
     * 阿里云百炼 OpenAI 兼容模式的地址：向量模型使用
     */
    private static final String DASHSCOPE_COMPATIBLE_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1";
    /**
     * 支持供应商自定义请求 Header 的对话平台
     */
    private static final Set<AiPlatformEnum> HEADERS_CHAT_PLATFORMS = EnumSet.of(AiPlatformEnum.OPENAI,
            AiPlatformEnum.AZURE, AiPlatformEnum.DEEPSEEK, AiPlatformEnum.ANTHROPIC, AiPlatformEnum.OLLAMA);

    /**
     * 按会话隔离的 Model 缓存：请求 Header 使用 {session} 占位符时，每个会话一个客户端实例
     *
     * 有上限、按访问过期，避免会话越来越多时客户端实例无限增长
     */
    private final Cache<String, Model> sessionChatModelCache = CacheBuilder.newBuilder()
            .maximumSize(500).expireAfterAccess(Duration.ofMinutes(30)).build();

    @Override
    public Model getOrCreateChatModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                      Map<String, String> rawHeaders, Long sessionId) {
        // 1.1 解析密钥、地址、请求 Header 中的环境变量占位符；Header 的 {session} 替换为会话编号，没有会话时跳过该 Header
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        final Map<String, String> headers = AiCommonUtils.buildRequestHeaders(
                AiCommonUtils.resolveSpringPlaceholders(rawHeaders), sessionId);
        final boolean hasHeaders = CollUtil.isNotEmpty(headers);
        // 1.2 有实际发出的 Header 时，校验平台支持自定义 Header，不支持则直接拒绝，不静默丢弃
        if (hasHeaders && !HEADERS_CHAT_PLATFORMS.contains(platform)) {
            throw exception(MODEL_PROVIDER_HEADERS_NOT_SUPPORTED, platform.getName());
        }
        // 2. 缓存键：平台、API KEY、URL；有 Header 时追加 Header 指纹。型号与思考参数在每次请求的 GenerateOptions 中，不影响缓存键
        //    按型号路由的平台（通义、Anthropic、Ollama）在模型包装内部再按型号分客户端
        String cacheKey = hasHeaders
                ? buildClientCacheKey(Model.class, platform, apiKey, url, buildHeadersFingerprint(headers))
                : buildClientCacheKey(Model.class, platform, apiKey, url);
        Func0<Model> creator = () -> buildChatModel(platform, apiKey, url,
                hasHeaders ? headers : Collections.emptyMap());

        // 3. Header 使用 {session} 占位符时，放入按会话隔离的缓存（有上限、按访问过期）；否则跨会话共用
        if (hasHeaders && sessionId != null && AiCommonUtils.usesSessionHeader(rawHeaders)) {
            return sessionChatModelCache.asMap().computeIfAbsent(cacheKey, key -> creator.callWithRuntimeException());
        }
        return Singleton.get(cacheKey, creator);
    }

    @Override
    public AiImageModel getOrCreateImageModel(AiPlatformEnum platform, String rawApiKey, String rawUrl, String model) {
        String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                // 与 Spring AI 制品一致：固定使用通义官方地址，不使用供应商配置的地址
                return new TongYiImageModel(apiKey, TongYiImageModel.DEFAULT_BASE_URL);
            case OPENAI:
                return new OpenAiImageModel(apiKey, buildOpenAiBaseUrl(url));
            case SILICONFLOW:
                return new SiliconFlowImageModel(apiKey, StrUtil.blankToDefault(url, SiliconFlowApiConstants.DEFAULT_BASE_URL));
            case STABILITYAI:
                // 注意：Stability AI 的模型拼接在请求路径中（/generation/{model}/text-to-image），只能在创建时指定
                return new StabilityAiImageModel(apiKey, url, model);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    @Override
    public ArkService getOrCreateArkService(String rawApiKey, String rawUrl) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(ArkService.class, AiPlatformEnum.BYTEDANCE.getPlatform(), apiKey, url);
        return Singleton.get(cacheKey, (Func0<ArkService>) () -> {
            ArkService.Builder builder = ArkService.builder().apiKey(apiKey).timeout(Duration.ofMinutes(3));
            if (StrUtil.isNotEmpty(url)) {
                builder.baseUrl(url);
            }
            return builder.build();
        });
    }

    @Override
    public SunoApi getOrCreateSunoApi(String rawApiKey, String rawUrl) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(SunoApi.class, AiPlatformEnum.SUNO.getPlatform(), apiKey, url);
        return Singleton.get(cacheKey, (Func0<SunoApi>) () -> new SunoApi(url, apiKey));
    }

    @Override
    public MidjourneyApi getOrCreateMidjourneyApi(String rawApiKey, String rawUrl) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(MidjourneyApi.class, AiPlatformEnum.MIDJOURNEY.getPlatform(),
                apiKey, url);
        return Singleton.get(cacheKey, (Func0<MidjourneyApi>) () -> {
            YudaoAiProperties.MidjourneyImage properties = SpringUtil.getBean(YudaoAiProperties.class)
                    .getMidjourney().getImage();
            return new MidjourneyApi(url, apiKey, properties.getNotifyUrl());
        });
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public AiTextToSpeechModel getOrCreateTextToSpeechModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                      String model) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(AiTextToSpeechModel.class, platform, apiKey, url, model);
        return Singleton.get(cacheKey, (Func0<AiTextToSpeechModel>) () -> {
            switch (platform) {
                case ALIBABA:
                    return new TongYiTextToSpeechModel(url, apiKey, model);
                case MINIMAX:
                    return new MiniMaxTextToSpeechModel(url, apiKey, model);
                case BYTEDANCE: // 豆包语音的 API Key，不是火山方舟的
                    return new DouBaoTextToSpeechModel(url, apiKey, model);
                case BAIDU: // 百度智能云短文本语音合成，使用百度智能云的 API Key
                    return new BaiduTextToSpeechModel(url, apiKey, model);
                case TENCENT: // 腾讯云长文本语音合成（原生为异步任务），密钥为 SecretId|SecretKey
                    return new TencentTextToSpeechModel(new TencentTtsApi(apiKey, url));
                case DEEPSEEK: // DeepSeek 整段合成，模型只用于本地标识
                    return new DeepSeekTextToSpeechModel(url, apiKey, model);
                default:
                    throw new IllegalArgumentException(StrUtil.format("平台({})不支持语音合成", platform));
            }
        });
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public AiTranscriptionModel getOrCreateTranscriptionModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                              String model) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(AiTranscriptionModel.class, platform, apiKey, url, model);
        return Singleton.get(cacheKey, (Func0<AiTranscriptionModel>) () -> {
            switch (platform) {
                case DEEPSEEK: // DeepSeek 没有模型参数
                    return new DeepSeekTranscriptionModel(url, apiKey);
                case ALIBABA: // 阿里云百炼的录音文件识别，模型如 qwen3-asr-flash
                    return new TongYiTranscriptionModel(url, apiKey, model);
                case TENCENT: // 腾讯云一句话识别，模型为引擎类型（如 16k_zh），密钥为 SecretId|SecretKey
                    return new TencentTranscriptionModel(url, apiKey, model);
                case BAIDU: // 百度短语音识别标准版，模型为 dev_pid（如 1537），使用百度智能云的 API Key
                    return new BaiduTranscriptionModel(url, apiKey, model);
                default:
                    throw new IllegalArgumentException(StrUtil.format("平台({})不支持语音识别", platform));
            }
        });
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public OcrModel getOrCreateOcrModel(AiPlatformEnum platform, String rawApiKey, String rawUrl, String model) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(OcrModel.class, platform, apiKey, url, model);
        return Singleton.get(cacheKey, (Func0<OcrModel>) () -> {
            switch (platform) {
                case ALIBABA:
                    return new TongYiOcrModel(apiKey, url, model);
                case SILICONFLOW:
                    return new SiliconFlowOcrModel(apiKey, url, model);
                case TENCENT:
                    return new TencentOcrModel(apiKey, url, model);
                case BAIDU:
                    return new BaiduOcrModel(apiKey, url, model);
                case BYTEDANCE:
                    return new VolcEngineOcrModel(apiKey, url, model);
                case DEEPSEEK:
                    return new DeepSeekOcrModel(apiKey, url, model);
                default:
                    throw exception(OCR_MODEL_PLATFORM_NOT_SUPPORTED, platform.getPlatform());
            }
        });
    }

    @Override
    public AiRerankModel getOrCreateRerankModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                Map<String, String> rawHeaders, String model) {
        // 1. 解析密钥、地址、请求 Header 中的环境变量占位符
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        final Map<String, String> headers = AiCommonUtils.resolveSpringPlaceholders(rawHeaders);

        // 2. 按平台、密钥、地址、模型（以及 Header 指纹）缓存，配置变化后创建新实例
        String cacheKey = CollUtil.isEmpty(headers) ? buildClientCacheKey(AiRerankModel.class, platform, apiKey, url, model)
                : buildClientCacheKey(AiRerankModel.class, platform, apiKey, url, model, buildHeadersFingerprint(headers));
        return Singleton.get(cacheKey, (Func0<AiRerankModel>) () -> {
            // 阿里云：原生协议，或显式配置的 OpenAI 兼容地址；其它平台：通用的 /rerank 协议
            if (platform == AiPlatformEnum.ALIBABA) {
                return new TongYiRerankModel(apiKey, url, headers, model);
            }
            return new CompatibleRerankModel(apiKey, url, headers, model);
        });
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public AiEmbeddingModel getOrCreateEmbeddingModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
            Map<String, String> rawHeaders, String model) {
        // 1.1 解析密钥、地址中的环境变量占位符
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        // 1.2 解析请求 Header：向量化不属于会话，带 {session} 占位符的 Header 不发出
        final Map<String, String> headers = AiCommonUtils.buildRequestHeaders(
                AiCommonUtils.resolveSpringPlaceholders(rawHeaders), null);
        // 1.3 有 Header 时，校验平台支持自定义 Header，不支持则直接拒绝，不静默丢弃
        if (CollUtil.isNotEmpty(headers) && !HEADERS_EMBEDDING_PLATFORMS.contains(platform)) {
            throw exception(MODEL_PROVIDER_HEADERS_NOT_SUPPORTED, platform.getName());
        }

        // 2. 按平台、密钥、地址、模型（以及 Header 指纹）缓存，配置变化后创建新实例
        String cacheKey = CollUtil.isEmpty(headers) ? buildClientCacheKey(AiEmbeddingModel.class, platform, apiKey, url, model)
                : buildClientCacheKey(AiEmbeddingModel.class, platform, apiKey, url, model, buildHeadersFingerprint(headers));
        return Singleton.get(cacheKey, (Func0<AiEmbeddingModel>) () -> {
            switch (platform) {
                case ALIBABA: // 阿里云百炼的 OpenAI 兼容模式
                    return new OpenAiCompatibleEmbeddingModel(apiKey, DASHSCOPE_COMPATIBLE_BASE_URL, headers, model);
                case OPENAI:
                    return new OpenAiCompatibleEmbeddingModel(apiKey, buildOpenAiBaseUrl(url), headers, model);
                case OLLAMA:
                    return new OllamaEmbeddingModel(StrUtil.blankToDefault(url, OLLAMA_BASE_URL), headers, model);
                case AZURE:
                    return new AzureOpenAiEmbeddingModel(apiKey, url, headers, model);
                default:
                    throw new IllegalArgumentException(StrUtil.format("平台({})不支持向量模型", platform));
            }
        });
    }

    @Override
    public AiVectorStore getOrCreateVectorStore(Long modelId, AiPlatformEnum platform, String apiKey, String url,
                                                Map<String, String> headers, String model) {
        AiEmbeddingModel embeddingModel = getOrCreateEmbeddingModel(platform, apiKey, url, headers, model);
        // 注意：内存向量索引仅适合本地测试使用，生产建议换成 Qdrant、Milvus 等向量库
        // 1. 本地文件按模型编号、平台、型号命名，不含密钥等配置：不同模型互不覆盖，更换密钥、地址后仍读写同一份数据
        String directory = FileUtil.getUserHomePath() + "/vector_store";
        String modelName = StrUtil.nullToEmpty(model).replaceAll("[^A-Za-z0-9._-]", "_");
        File file = new File(StrUtil.format("{}/agentscope_{}_{}_{}.json", directory, modelId, platform.getPlatform(), modelName));
        // 2. 每个文件只有一个索引实例：索引定时整表写文件，多个实例会互相覆盖；配置变化后新建的向量模型共用它
        AiSimpleVectorIndex index = Singleton.get(buildClientCacheKey(AiSimpleVectorIndex.class, file.getAbsolutePath()),
                (Func0<AiSimpleVectorIndex>) () -> new AiSimpleVectorIndex(file));
        return new AiSimpleVectorStore(embeddingModel, index);
    }

    @Override
    public TencentTtsApi getOrCreateTencentTtsApi(String rawApiKey, String rawUrl) {
        final String apiKey = AiCommonUtils.resolveSpringPlaceholders(rawApiKey);
        final String url = AiCommonUtils.resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(TencentTtsApi.class, AiPlatformEnum.TENCENT.getPlatform(), apiKey, url);
        return Singleton.get(cacheKey, (Func0<TencentTtsApi>) () -> new TencentTtsApi(apiKey, url));
    }

    // ========== 对话模型 ==========

    /**
     * 按平台创建 Model 对象
     *
     * 与 Spring AI 制品一致：通义、文心、DeepSeek、豆包、硅基流动、星火、百川使用平台固定地址，不采用供应商填写的地址
     *
     * 不支持自定义 Header 的平台（见 {@link #HEADERS_CHAT_PLATFORMS}）在调用前已拒绝 Header，这里不再传递
     *
     * @param headers 实际发出的请求 Header，可为空集合
     */
    private static Model buildChatModel(AiPlatformEnum platform, String apiKey, String url, Map<String, String> headers) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                return buildDashScopeChatModel(apiKey);
            case BAIDU:
                return new YiYanChatModel(apiKey);
            case DEEPSEEK:
                return OpenAiCompatibleChatModel.buildChatModel(apiKey, DEEPSEEK_BASE_URL, null, new DeepSeekFormatter(),
                        DEEPSEEK_MODEL_DEFAULT, headers);
            case BYTEDANCE:
                return new DouBaoChatModel(apiKey);
            case TENCENT:
                return new HunYuanChatModel(apiKey, url);
            case SILICONFLOW:
                return new SiliconFlowChatModel(apiKey);
            case ZHIPU:
                return new ZhiPuChatModel(apiKey, url);
            case MINIMAX:
                return new MiniMaxChatModel(apiKey, url);
            case MOONSHOT:
                return new MoonshotChatModel(apiKey, url);
            case STEPFUN:
                return new StepFunChatModel(apiKey, url);
            case XIAOMI:
                return new MiMoChatModel(apiKey, url);
            case IFLYTEK:
                return new XingHuoChatModel(apiKey);
            case BAICHUAN:
                return new BaiChuanChatModel(apiKey);
            case OPENAI:
                return buildOpenAiChatModel(apiKey, url, headers);
            case AZURE:
                return buildAzureOpenAiChatModel(apiKey, url, headers);
            case ANTHROPIC:
                return buildAnthropicChatModel(apiKey, url, headers);
            case GEMINI:
                return new GeminiChatModel(apiKey, url);
            case OLLAMA:
                return buildOllamaChatModel(url, headers);
            case GROK:
                return new GrokChatModel(apiKey, url);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    /**
     * 获得 OpenAI 兼容协议的地址：补上 /v1，保持供应商已配置的 url 可用；已以 /v1 结尾的 url 不重复补
     *
     * @param url 供应商配置的 url，为空时使用 OpenAI 官方地址
     * @return 地址
     */
    private static String buildOpenAiBaseUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return OPENAI_BASE_URL;
        }
        String baseUrl = StrUtil.removeSuffix(StrUtil.trim(url), "/");
        return StrUtil.endWith(baseUrl, "/v1") ? baseUrl : baseUrl + "/v1";
    }

    /**
     * 创建 OpenAI 的对话模型：请求没有型号时使用默认型号
     *
     * 官方端点（默认地址、api.openai.com 及其数据驻留子域名）按官方型号的规则调整参数，见 {@link OpenAiDelegateChatModel}；
     * 厂商中转等其它地址原样发送
     */
    private static Model buildOpenAiChatModel(String apiKey, String url, Map<String, String> headers) {
        String baseUrl = buildOpenAiBaseUrl(url);
        // 密钥为空时不发送 Authorization：本地部署的兼容服务通常不鉴权
        Model chatModel = OpenAiCompatibleChatModel.buildChatModel(StrUtil.blankToDefault(apiKey, null), baseUrl,
                null, null, OPENAI_MODEL_DEFAULT, headers);
        return OpenAiDelegateChatModel.isOfficialEndpoint(baseUrl) ? new OpenAiDelegateChatModel(chatModel) : chatModel;
    }

    /**
     * 创建微软 Azure OpenAI 的对话模型，url 为 Azure 的 endpoint
     *
     * 1. v1 接口地址（路径以 /openai/v1 结尾）：按 OpenAI 兼容协议调用 /openai/v1/chat/completions
     * 2. 根地址等其它地址：/openai/deployments/{部署名}/chat/completions?api-version=...，部署名取每次请求的型号
     *
     * 两种地址都用 api-key 请求 Header 鉴权（AgentScope 的 OpenAI 扩展没有 Azure 模式，用 api-key Header 加自定义接口路径适配）。
     * endpoint、部署名的校验与 api-key 的规则与向量模型共用，见 {@link AzureOpenAiUtils}
     */
    private static Model buildAzureOpenAiChatModel(String apiKey, String url, Map<String, String> headers) {
        String endpoint = AzureOpenAiUtils.buildEndpoint(url);
        GenerateOptions.Builder options = GenerateOptions.builder()
                .additionalHeaders(AzureOpenAiUtils.buildHeaders(apiKey, headers));
        if (AzureOpenAiUtils.isV1Endpoint(endpoint)) {
            return OpenAIChatModel.builder().baseUrl(endpoint).endpointPath(OpenAiCompatibleChatModel.CHAT_COMPLETIONS_PATH)
                    .modelName(MODEL_PLACEHOLDER).stream(true).generateOptions(options.build()).build();
        }
        Model delegate = OpenAIChatModel.builder().baseUrl(AzureOpenAiUtils.buildRootUrl(endpoint))
                .modelName(MODEL_PLACEHOLDER).stream(true)
                .generateOptions(options.additionalQueryParam("api-version", AzureOpenAiUtils.CHAT_API_VERSION).build()).build();
        return new AzureDeploymentChatModel(delegate);
    }

    /**
     * 创建通义千问的对话模型：按型号、是否开启思考路由到各自的 DashScope 客户端
     *
     * DashScope 扩展的 enableThinking 是客户端构建参数，请求级的 thinkingBudget 只有在客户端开启思考时才能使用（否则在本地抛异常），
     * 所以开启思考的请求（带 thinkingBudget，或请求体 enable_thinking 为 true）使用 enableThinking(true) 的客户端，其余使用不设置该参数的客户端
     */
    private static Model buildDashScopeChatModel(String apiKey) {
        // TODO @yunai：【AgentScope / 通义】未用真实的通义请求验证；原因：与 Spring AI 一致固定使用通义官方地址，无法接本地桩，
        //  按型号、思考路由后的请求体只用单测和库级复现核对过；后续验证方向：真实请求确认 model、parameters.enable_thinking、thinking_budget
        return new ModelRoutingChatModel(options -> new ClientKey(getRequestModelName(options, DASHSCOPE_MODEL_DEFAULT),
                isDashScopeThinking(options)),
                key -> DashScopeChatModel.builder().apiKey(apiKey).modelName(key.modelName()).stream(true)
                        .enableThinking(key.thinking() ? Boolean.TRUE : null).build(),
                UnaryOperator.identity());
    }

    /**
     * 通义的请求是否开启思考：带 thinkingBudget，或请求体 enable_thinking 为 true
     *
     * @param options 请求参数，可为空
     * @return 是否开启思考
     */
    private static boolean isDashScopeThinking(GenerateOptions options) {
        if (options == null) {
            return false;
        }
        Map<String, Object> bodyParams = options.getAdditionalBodyParams();
        return options.getThinkingBudget() != null
                || (bodyParams != null && Boolean.TRUE.equals(bodyParams.get(AiReasoningUtils.ALIBABA_ENABLE_THINKING)));
    }

    /**
     * 创建 Anthropic 的对话模型：按型号路由到各自的客户端，url 为空时使用 AgentScope 扩展的默认地址
     *
     * Anthropic 扩展默认的 API 版本不接受 temperature、top_p、top_k（发送时在本地抛异常）：供应商没有通过请求 Header
     * 指定其它 anthropic-version 时，按该版本的约束不发送这三个参数
     */
    private static Model buildAnthropicChatModel(String apiKey, String url, Map<String, String> headers) {
        UnaryOperator<GenerateOptions> optionsResolver = isAnthropicDefaultApiVersion(headers)
                ? AiModelFactoryImpl::removeSamplingOptions : UnaryOperator.identity();
        return new ModelRoutingChatModel(options -> new ClientKey(getRequestModelName(options, ANTHROPIC_MODEL_DEFAULT),
                false), key -> {
            AnthropicChatModel.Builder builder = AnthropicChatModel.builder().apiKey(apiKey)
                    .modelName(key.modelName()).stream(true);
            if (StrUtil.isNotEmpty(url)) {
                builder.baseUrl(url);
            }
            if (CollUtil.isNotEmpty(headers)) {
                builder.defaultOptions(GenerateOptions.builder().additionalHeaders(headers).build());
            }
            return builder.build();
        }, optionsResolver);
    }

    /**
     * Anthropic 供应商实际使用的是否为扩展默认的 API 版本：没有配置 anthropic-version 请求 Header，或配置的就是默认版本
     *
     * @param headers 实际发出的请求 Header，可为空集合
     * @return 是否为默认 API 版本
     */
    private static boolean isAnthropicDefaultApiVersion(Map<String, String> headers) {
        String version = CollUtil.isEmpty(headers) ? null : headers.entrySet().stream()
                .filter(entry -> ANTHROPIC_API_VERSION_HEADER.equalsIgnoreCase(entry.getKey()))
                .map(entry -> StrUtil.trim(entry.getValue())).findFirst().orElse(null);
        return StrUtil.isEmpty(version) || ANTHROPIC_DEFAULT_API_VERSION.equals(version);
    }

    /**
     * 去掉请求参数里的 temperature、top_p、top_k，其余参数原样保留
     *
     * @param options 请求参数，可为空
     * @return 去掉采样参数后的请求参数；没有采样参数时返回原对象
     */
    private static GenerateOptions removeSamplingOptions(GenerateOptions options) {
        if (options == null || (options.getTemperature() == null && options.getTopP() == null && options.getTopK() == null)) {
            return options;
        }
        return DelegatingChatModel.copyOptions(options).temperature(null).topP(null).topK(null).build();
    }

    /**
     * 创建 Ollama 的对话模型：按型号路由到各自的客户端；地址为空时使用默认地址
     *
     * 1. Ollama 扩展的请求不读取 GenerateOptions 的请求 Header：有 Header 时经 {@link HeadersHttpTransport} 加到每个 HTTP 请求上
     * 2. Ollama 的 /api/chat 没有 tool_choice，扩展照发的 tool_choice 不生效：不使用时不下发工具，指定工具时只下发该工具，
     *    两种情况都不再发送 tool_choice；自动、必须使用原样发送
     */
    private static Model buildOllamaChatModel(String url, Map<String, String> headers) {
        String baseUrl = StrUtil.blankToDefault(url, OLLAMA_BASE_URL);
        return new ModelRoutingChatModel(options -> new ClientKey(getRequestModelName(options, MODEL_PLACEHOLDER), false), key -> {
            OllamaChatModel.Builder builder = OllamaChatModel.builder().baseUrl(baseUrl).modelName(key.modelName()).stream(true);
            if (CollUtil.isNotEmpty(headers)) {
                builder.httpTransport(new HeadersHttpTransport(HttpTransportFactory.getDefault(), headers));
            }
            return builder.build();
        }, UnaryOperator.identity()) {

            @Override
            public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
                if (CollUtil.isEmpty(tools) || options == null) {
                    return super.stream(messages, tools, options);
                }
                // 不使用（含达到最大迭代轮数）：不下发工具
                if (options.getToolChoice() instanceof ToolChoice.None) {
                    return super.stream(messages, Collections.<ToolSchema>emptyList(), copyOptions(options).toolChoice(null).build());
                }
                if (!(options.getToolChoice() instanceof ToolChoice.Specific)) {
                    return super.stream(messages, tools, options);
                }
                String toolName = ((ToolChoice.Specific) options.getToolChoice()).toolName();
                List<ToolSchema> specific = tools.stream().filter(tool -> tool.getName().equals(toolName)).collect(Collectors.toList());
                return super.stream(messages, specific.isEmpty() ? tools : specific, copyOptions(options).toolChoice(null).build());
            }

        };
    }

    /**
     * 获得请求的型号：请求没有型号时（供应商连通测试）返回平台的默认型号
     *
     * @param options      请求参数，可为空
     * @param defaultModel 默认型号；型号必须由用户指定的平台（Ollama）传占位型号
     * @return 型号
     */
    private static String getRequestModelName(GenerateOptions options, String defaultModel) {
        return options != null && StrUtil.isNotBlank(options.getModelName()) ? options.getModelName() : defaultModel;
    }

    // ========== 缓存键 ==========

    private static String buildClientCacheKey(Class<?> clazz, Object... params) {
        if (ArrayUtil.isEmpty(params)) {
            return clazz.getName();
        }
        return StrUtil.format("{}#{}", clazz.getName(), ArrayUtil.join(params, "_"));
    }

    /**
     * 请求 Header 的缓存指纹：按名称（忽略大小写）排序后取 SHA-256，缓存键里不出现 Header 原文
     */
    private static String buildHeadersFingerprint(Map<String, String> headers) {
        StringBuilder canonical = new StringBuilder();
        headers.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
                .forEach(entry -> canonical.append(entry.getKey().toLowerCase(Locale.ROOT)).append(':')
                        .append(entry.getValue()).append('\n'));
        return "headers-" + DigestUtil.sha256Hex(canonical.toString());
    }

    // ========== 传输层包装 ==========

    /**
     * 给每个 HTTP 请求加上固定请求 Header 的传输层包装：Ollama 扩展只发送自己的 Content-Type 等 Header，
     * 经 OllamaChatModel.Builder#httpTransport 传入后，供应商的自定义 Header（含 {session} 替换后的值）随每个请求发出
     *
     * 扩展自己设置的同名 Header 优先；共享的默认传输层由 AgentScope 管理，这里不关闭
     */
    private static class HeadersHttpTransport implements HttpTransport {

        private final HttpTransport delegate;
        private final Map<String, String> headers;

        HeadersHttpTransport(HttpTransport delegate, Map<String, String> headers) {
            this.delegate = delegate;
            this.headers = ImmutableMap.copyOf(headers);
        }

        @Override
        public HttpResponse execute(HttpRequest request) throws HttpTransportException {
            return delegate.execute(withHeaders(request));
        }

        @Override
        public Flux<String> stream(HttpRequest request) {
            return delegate.stream(withHeaders(request));
        }

        @Override
        public void close() {
            // 共享的默认传输层由 AgentScope 管理，不随客户端关闭
        }

        /**
         * 复制请求并加上固定请求 Header：先放固定 Header，再放请求自己的 Header，同名时以请求自己的为准
         *
         * @param request 原请求
         * @return 加上 Header 后的请求
         */
        private HttpRequest withHeaders(HttpRequest request) {
            return HttpRequest.builder().url(request.getUrl()).method(request.getMethod()).headers(headers)
                    .headers(request.getHeaders()).body(request.getBody())
                    .includeSseDoneMarker(request.includesSseDoneMarker()).build();
        }

    }

}
