package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.iocoder.yudao.module.ai.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageOptions;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.openai.OpenAiCompatibleImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.siliconflow.SiliconFlowImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.stability.StabilityAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.tongyi.TongYiImageModel;
import dev.langchain4j.model.image.ImageModel;
import dev.langchain4j.model.openai.OpenAiImageModel;
import java.io.File;
import cn.hutool.core.io.FileUtil;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties.Knowledge.VectorStoreType;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiLazyEmbeddingStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiMilvusEmbeddingStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiRedisEmbeddingStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiSimpleVectorIndex;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiVectorStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.LangChain4jVectorStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiSimpleEmbeddingStore;
import dev.langchain4j.store.embedding.qdrant.QdrantEmbeddingStore;
import io.milvus.client.MilvusServiceClient;
import io.milvus.param.ConnectParam;
import io.milvus.param.R;
import io.milvus.param.collection.HasCollectionParam;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.VectorParams;
import lombok.SneakyThrows;
import redis.clients.jedis.RedisClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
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
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi.TongYiStreamErrorListener;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi.TongYiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.TencentTextToSpeechModel;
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
import cn.iocoder.yudao.module.ai.framework.ai.core.model.anthropic.AnthropicReasoningStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.azure.AzureDeploymentStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baichuan.BaiChuanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.gemini.GeminiStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan.HunYuanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.mimo.MiMoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot.MoonshotStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.ollama.OllamaThinkStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.stepfun.StepFunStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.xinghuo.XingHuoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan.YiYanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.zhipu.ZhiPuStreamingChatModel;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiReasoningUtils;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.volcengine.ark.runtime.service.ArkService;
import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Future;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_PROVIDER_HEADERS_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.OCR_MODEL_PLATFORM_NOT_SUPPORTED;

/**
 * AI Model 模型工厂的实现类
 *
 * 对话模型统一创建为 LangChain4j 的 {@link StreamingChatModel}：
 * 1. 能走 OpenAI 兼容协议的平台使用 langchain4j-open-ai：百川、豆包、Gemini 等各供应商封装为独立的 XxxStreamingChatModel
 *    （如 {@link ZhiPuStreamingChatModel}），各自声明默认地址、默认型号、是否回传思考内容，本工厂只按平台路由
 * 2. Anthropic、Ollama 使用各自的 LangChain4j 模块
 *
 * 模型实例（含持有的原生客户端）按平台、密钥、地址、Header 缓存复用，不在每次请求时重建
 *
 * @author 芋道源码
 */
public class AiModelFactoryImpl implements AiModelFactory {

    /**
     * OpenAI 官方地址，不含 /v1
     */
    private static final String OPENAI_DEFAULT_BASE_URL = "https://api.openai.com";
    /**
     * 通义、DeepSeek 的 OpenAI 兼容协议默认地址：请求路径为该地址 + /chat/completions
     */
    private static final String ALIBABA_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1";
    private static final String DEEPSEEK_BASE_URL = "https://api.deepseek.com";
    /**
     * Ollama 的默认地址：供应商未填写地址时使用，与 Spring AI 制品、AgentScope 制品一致
     */
    private static final String OLLAMA_BASE_URL = "http://localhost:11434";

    /**
     * 各平台的默认型号：请求没有型号时（供应商连通测试）使用当前成本优先的小型号
     *
     * Azure（部署名）、Ollama（本机已拉取的型号）没有可用的默认型号，必须由请求指定
     */
    private static final String OPENAI_MODEL_DEFAULT = "gpt-6-luna";
    private static final String ALIBABA_MODEL_DEFAULT = "qwen3.8-flash";
    private static final String DEEPSEEK_MODEL_DEFAULT = "deepseek-flash";
    private static final String ANTHROPIC_MODEL_DEFAULT = "claude-haiku-5-5";
    /**
     * Azure v1 Responses 原生客户端构建时必填的默认型号：只为通过构建校验，请求时总是由部署名覆盖，不会发出
     */
    private static final String AZURE_RESPONSES_MODEL_PLACEHOLDER = "azure-deployment";

    /**
     * Azure OpenAI 的密钥 Header
     */
    private static final String AZURE_API_KEY_HEADER = "api-key";
    /**
     * Azure OpenAI 对话模型部署路径（/openai/deployments/{部署名}）的接口版本，v1 接口地址不带：
     * 2024-10-21 不支持 o1、o3-mini 等推理模型的参数，使用支持推理模型的预览版
     */
    private static final Map<String, String> AZURE_CHAT_QUERY_PARAMS = Collections.singletonMap("api-version",
            "2025-04-01-preview");
    /**
     * Azure OpenAI 向量模型部署路径的接口版本，v1 接口地址不带
     */
    private static final Map<String, String> AZURE_EMBEDDING_QUERY_PARAMS = Collections.singletonMap("api-version",
            "2024-10-21");

    /**
     * 模型请求的超时时间：与 OpenAI 兼容协议的客户端一致
     */
    private static final Duration CHAT_TIMEOUT = OpenAiCompatibleStreamingChatModel.CHAT_TIMEOUT;

    /**
     * 向量模型支持自定义请求 Header 的平台
     */
    private static final Set<AiPlatformEnum> HEADERS_EMBEDDING_PLATFORMS = EnumSet.of(AiPlatformEnum.OPENAI,
            AiPlatformEnum.AZURE, AiPlatformEnum.OLLAMA);
    /**
     * 向量模型单次请求的最大文本数：阿里云百炼的 text-embedding-v3 / v4 最多 10 条
     */
    private static final int EMBEDDING_BATCH_SIZE = 10;
    /**
     * 支持供应商自定义请求 Header 的对话平台
     */
    private static final Set<AiPlatformEnum> HEADERS_CHAT_PLATFORMS = EnumSet.of(AiPlatformEnum.OPENAI,
            AiPlatformEnum.AZURE, AiPlatformEnum.DEEPSEEK, AiPlatformEnum.ANTHROPIC, AiPlatformEnum.OLLAMA);

    /**
     * gpt-image 系列的模型前缀：使用原生 {@link OpenAiImageModel}，固定返回 b64_json，不支持 response_format 参数
     */
    private static final String GPT_IMAGE_MODEL_PREFIX = "gpt-image";

    /**
     * 按会话隔离的对话模型缓存：请求 Header 使用 {session} 占位符时，每个会话一个客户端实例
     *
     * 有上限、按访问过期，避免会话越来越多时客户端实例无限增长
     */
    private final Cache<String, StreamingChatModel> sessionChatModelCache = CacheBuilder.newBuilder()
            .maximumSize(500).expireAfterAccess(Duration.ofMinutes(30)).build();

    /**
     * 原生 {@link OpenAiImageModel} 的缓存：尺寸、画质在创建时绑定，按密钥、地址、型号、尺寸、画质缓存以复用其 HTTP 客户端
     *
     * 实例不可变，可跨请求共用；有上限、按访问过期，避免参数组合越来越多时无限增长
     */
    private final Cache<String, OpenAiImageModel> openAiImageModelCache = CacheBuilder.newBuilder()
            .maximumSize(100).expireAfterAccess(Duration.ofMinutes(30)).build();

    /**
     * 知识库的向量存储配置
     */
    private final YudaoAiProperties.Knowledge.VectorStore vectorStoreProperties;

    public AiModelFactoryImpl() {
        this(new YudaoAiProperties.Knowledge.VectorStore());
    }

    public AiModelFactoryImpl(YudaoAiProperties.Knowledge.VectorStore vectorStoreProperties) {
        this.vectorStoreProperties = vectorStoreProperties;
    }

    @Override
    public StreamingChatModel getOrCreateChatModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                   Map<String, String> rawHeaders, Long sessionId) {
        // 1.1 解析密钥、地址、请求 Header 中的环境变量占位符；Header 的 {session} 替换为会话编号，没有会话时跳过该 Header
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        final Map<String, String> headers = AiCommonUtils.buildRequestHeaders(
                AiCommonUtils.resolveSpringPlaceholders(rawHeaders), sessionId);
        final boolean hasHeaders = CollUtil.isNotEmpty(headers);
        // 1.2 有实际发出的 Header 时，校验平台支持自定义 Header，不支持则直接拒绝，不静默丢弃
        if (hasHeaders && !HEADERS_CHAT_PLATFORMS.contains(platform)) {
            throw exception(MODEL_PROVIDER_HEADERS_NOT_SUPPORTED, platform.getName());
        }
        // 2. 缓存键：平台、API KEY、URL；有 Header 时追加 Header 指纹。型号、采样、思考参数在每次请求的参数中，不影响客户端实例
        String cacheKey = hasHeaders
                ? buildClientCacheKey(StreamingChatModel.class, platform, apiKey, url, buildHeadersFingerprint(headers))
                : buildClientCacheKey(StreamingChatModel.class, platform, apiKey, url);
        Func0<StreamingChatModel> creator = () -> buildChatModel(platform, apiKey, url,
                hasHeaders ? headers : Collections.emptyMap());

        // 3. Header 使用 {session} 占位符时，放入按会话隔离的缓存（有上限、按访问过期）；否则跨会话共用
        if (hasHeaders && sessionId != null && AiCommonUtils.usesSessionHeader(rawHeaders)) {
            return sessionChatModelCache.asMap().computeIfAbsent(cacheKey, key -> creator.callWithRuntimeException());
        }
        return Singleton.get(cacheKey, creator);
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

    /**
     * 凭据的缓存指纹：取 SHA-256，缓存键里不出现用户名、密码、密钥原文；凭据变化后重新创建客户端
     */
    private static String buildCredentialFingerprint(String... credentials) {
        StringBuilder canonical = new StringBuilder();
        for (String credential : credentials) {
            canonical.append(StrUtil.nullToEmpty(credential)).append('\n');
        }
        return "credential-" + DigestUtil.sha256Hex(canonical.toString());
    }

    /**
     * 按平台创建对话模型
     *
     * 不支持自定义 Header 的平台（见 {@link #HEADERS_CHAT_PLATFORMS}）在调用前已拒绝 Header，这里不再传递
     *
     * @param platform 平台
     * @param apiKey   API KEY，已解析占位符
     * @param url      API URL，已解析占位符
     * @param headers  实际发出的请求 Header，可为空 Map
     * @return 对话模型
     */
    private StreamingChatModel buildChatModel(AiPlatformEnum platform, String apiKey, String url,
                                              Map<String, String> headers) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                // TODO @芋艿：【LangChain4j】通义千问走百炼的 OpenAI 兼容地址，没有使用 DashScope 原生协议：
                //  1. 缺少的行为：原生协议独有的多模态通道（multiModel）等参数不发送
                //  2. 已知原因：芋道自编译的 LangChain4j 没有 DashScope 模块，官方 community 模块依赖官方 core
                //  3. 后续验证方向：用真实密钥核对思考（enable_thinking、thinking_budget）、图片输入、工具调用在兼容地址下的表现
                return buildTongYiChatModel(ALIBABA_BASE_URL, apiKey, headers);
            case DEEPSEEK:
                return buildOpenAiCompatibleChatModel(DEEPSEEK_BASE_URL, apiKey, headers, true, DEEPSEEK_MODEL_DEFAULT);
            case BYTEDANCE:
                return new DouBaoStreamingChatModel(apiKey);
            case TENCENT:
                return new HunYuanStreamingChatModel(apiKey, url);
            case SILICONFLOW:
                return new SiliconFlowStreamingChatModel(apiKey);
            case BAIDU:
                return new YiYanStreamingChatModel(apiKey);
            case ZHIPU:
                return new ZhiPuStreamingChatModel(apiKey, url);
            case MINIMAX:
                return new MiniMaxStreamingChatModel(apiKey, url);
            case MOONSHOT:
                return new MoonshotStreamingChatModel(apiKey, url);
            case STEPFUN:
                return new StepFunStreamingChatModel(apiKey, url);
            case XIAOMI:
                return new MiMoStreamingChatModel(apiKey, url);
            case BAICHUAN:
                return new BaiChuanStreamingChatModel(apiKey);
            case IFLYTEK:
                return new XingHuoStreamingChatModel(apiKey);
            case OPENAI:
                return buildOpenAiChatModel(apiKey, url, headers);
            case AZURE:
                return buildAzureOpenAiChatModel(apiKey, url, headers);
            case GEMINI:
                return new GeminiStreamingChatModel(apiKey, url);
            case GROK:
                return new GrokStreamingChatModel(apiKey, url);
            case ANTHROPIC:
                return buildAnthropicChatModel(apiKey, url, headers);
            case OLLAMA:
                return buildOllamaChatModel(url, headers);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    @Override
    public ImageModel getOrCreateImageModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                            AiImageOptions options) {
        String apiKey = resolveSpringPlaceholders(rawApiKey);
        String url = resolveSpringPlaceholders(rawUrl);
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                // 与 Spring AI 制品一致：固定使用通义官方地址，不使用供应商配置的地址
                return new TongYiImageModel(apiKey, TongYiImageModel.DEFAULT_BASE_URL, options);
            case OPENAI:
                return buildOpenAiImageModel(apiKey, buildVersionedBaseUrl(url, OPENAI_DEFAULT_BASE_URL), options);
            case SILICONFLOW:
                return new SiliconFlowImageModel(apiKey,
                        StrUtil.blankToDefault(url, SiliconFlowApiConstants.DEFAULT_BASE_URL), options);
            case STABILITYAI:
                return new StabilityAiImageModel(apiKey, url, options);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    /**
     * 创建 OpenAI 的绘图模型
     *
     * 1. gpt-image 型号：原生 {@link OpenAiImageModel}，按参数缓存；生图按张计费，不重试，避免重复收费；
     *    不记录请求、响应日志（含提示词与 Base64 图片）；超时取自有协议绘图模型的读取超时，原生模型的连接、读取共用该值
     * 2. 其它型号（含自定义兼容端点）：要求 response_format=b64_json，原生模型没有该参数，使用 {@link OpenAiCompatibleImageModel}
     *
     * @param apiKey  API KEY
     * @param baseUrl 带 /v1 的接口地址
     * @param options 绘图参数
     * @return 绘图模型
     */
    private ImageModel buildOpenAiImageModel(String apiKey, String baseUrl, AiImageOptions options) {
        if (!StrUtil.startWithIgnoreCase(options.getModel(), GPT_IMAGE_MODEL_PREFIX)) {
            return new OpenAiCompatibleImageModel(apiKey, baseUrl, options);
        }
        // 管理员配置的平台地址：只校验协议，与自有协议的绘图模型一致
        AiCommonUtils.validateProviderUrl(baseUrl);
        String size = options.getWidth() != null && options.getHeight() != null
                ? options.getWidth() + "x" + options.getHeight() : null;
        String quality = StrUtil.blankToDefault(options.getQuality(), null);
        String cacheKey = buildClientCacheKey(OpenAiImageModel.class, apiKey, baseUrl, options.getModel(), size, quality);
        return openAiImageModelCache.asMap().computeIfAbsent(cacheKey, key -> OpenAiImageModel.builder()
                .baseUrl(baseUrl).apiKey(apiKey).modelName(options.getModel()).size(size).quality(quality)
                .timeout(AbstractAiImageModel.READ_TIMEOUT).maxRetries(0)
                .logRequests(false).logResponses(false).build());
    }

    @Override
    public MidjourneyApi getOrCreateMidjourneyApi(String rawApiKey, String rawUrl) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(MidjourneyApi.class, AiPlatformEnum.MIDJOURNEY.getPlatform(),
                apiKey, url);
        return Singleton.get(cacheKey, (Func0<MidjourneyApi>) () -> {
            YudaoAiProperties.MidjourneyImage properties = SpringUtil.getBean(YudaoAiProperties.class)
                    .getMidjourney().getImage();
            return new MidjourneyApi(url, apiKey, properties.getNotifyUrl());
        });
    }

    @Override
    public ArkService getOrCreateArkService(String rawApiKey, String rawUrl) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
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
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(SunoApi.class, AiPlatformEnum.SUNO.getPlatform(), apiKey, url);
        return Singleton.get(cacheKey, (Func0<SunoApi>) () -> new SunoApi(url, apiKey));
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
    public EmbeddingModel getOrCreateEmbeddingModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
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
        String cacheKey = CollUtil.isEmpty(headers) ? buildClientCacheKey(EmbeddingModel.class, platform, apiKey, url, model)
                : buildClientCacheKey(EmbeddingModel.class, platform, apiKey, url, model, buildHeadersFingerprint(headers));
        return Singleton.get(cacheKey, (Func0<EmbeddingModel>) () -> {
            switch (platform) {
                case ALIBABA: // 阿里云百炼的 OpenAI 兼容模式；text-embedding-v3 / v4 单次最多 10 条
                    return OpenAiEmbeddingModel.builder().baseUrl(ALIBABA_BASE_URL).apiKey(apiKey).modelName(model)
                            .maxSegmentsPerBatch(EMBEDDING_BATCH_SIZE).maxRetries(0).customHeaders(headers).build();
                case OPENAI:
                    return OpenAiEmbeddingModel.builder().baseUrl(buildVersionedBaseUrl(url, OPENAI_DEFAULT_BASE_URL))
                            .apiKey(apiKey).modelName(model).maxRetries(0).customHeaders(headers).build();
                case OLLAMA:
                    return OllamaEmbeddingModel.builder().baseUrl(StrUtil.blankToDefault(url, OLLAMA_BASE_URL))
                            .modelName(model).maxRetries(0)
                            .customHeaders(headers).build();
                case AZURE:
                    return buildAzureOpenAiEmbeddingModel(apiKey, url, headers, model);
                default:
                    throw new IllegalArgumentException(StrUtil.format("平台({})不支持向量模型", platform));
            }
        });
    }

    @Override
    public AiVectorStore getOrCreateVectorStore(Long modelId, AiPlatformEnum platform, String apiKey, String url,
                                                Map<String, String> headers, String model,
                                                Map<String, Class<?>> metadataFields) {
        EmbeddingModel embeddingModel = getOrCreateEmbeddingModel(platform, apiKey, url, headers, model);
        // 情况一：外部向量库，每个向量模型一个集合，按模型编号、平台、型号命名，不含密钥等配置
        VectorStoreType type = vectorStoreProperties.getType();
        if (type != VectorStoreType.SIMPLE) {
            String name = buildVectorStoreName(vectorStoreProperties.getCollectionPrefix(), modelId, platform, model);
            Set<String> filterFields = metadataFields != null ? new LinkedHashSet<>(metadataFields.keySet())
                    : Collections.<String>emptySet();
            return new LangChain4jVectorStore(embeddingModel, getOrCreateExternalEmbeddingStore(type, name, filterFields));
        }

        // 情况二：本地文件。注意：内存向量索引仅适合本地测试使用，生产建议使用外部向量库
        // 1. 本地文件按模型编号、平台、型号命名，不含密钥等配置：不同模型互不覆盖，更换密钥、地址后仍读写同一份数据
        String directory = FileUtil.getUserHomePath() + "/vector_store";
        String modelName = StrUtil.nullToEmpty(model).replaceAll("[^A-Za-z0-9._-]", "_");
        File file = new File(StrUtil.format("{}/langchain4j_{}_{}_{}.json", directory, modelId, platform.getPlatform(), modelName));
        // 2. 每个文件只有一个索引实例：索引定时整表写文件，多个实例会互相覆盖；配置变化后新建的向量模型共用它
        AiSimpleVectorIndex index = Singleton.get(buildClientCacheKey(AiSimpleVectorIndex.class, file.getAbsolutePath()),
                (Func0<AiSimpleVectorIndex>) () -> new AiSimpleVectorIndex(file));
        return new LangChain4jVectorStore(embeddingModel, new AiSimpleEmbeddingStore(index));
    }

    /**
     * 构建外部向量库的集合名：{前缀}_{模型编号}_{平台}_{型号}，非字母数字替换为下划线并转小写，兼容 Qdrant、Milvus、Redis 的命名限制
     */
    static String buildVectorStoreName(String prefix, Long modelId, AiPlatformEnum platform, String model) {
        return StrUtil.format("{}_{}_{}_{}", prefix, modelId, platform.getPlatform(), StrUtil.nullToEmpty(model))
                .replaceAll("[^A-Za-z0-9_]", "_").toLowerCase(Locale.ROOT);
    }

    /**
     * 构建 Redis 客户端的缓存键：地址、端口与账号密码指纹，不含密码原文
     */
    static String buildRedisClientCacheKey(YudaoAiProperties.Knowledge.VectorStore.Redis config) {
        return buildClientCacheKey(RedisClient.class, config.getHost(), config.getPort(),
                buildCredentialFingerprint(config.getUsername(), config.getPassword()));
    }

    /**
     * 构建 Qdrant 客户端的缓存键：地址、端口、是否 TLS 与 API Key 指纹，不含密钥原文
     */
    static String buildQdrantClientCacheKey(YudaoAiProperties.Knowledge.VectorStore.Qdrant config) {
        return buildClientCacheKey(QdrantClient.class, config.getHost(), config.getPort(),
                config.getUseTls(), buildCredentialFingerprint(config.getApiKey()));
    }

    /**
     * 获得外部向量库的向量存储：集合在首次写入时按向量维度创建
     *
     * 先获得按连接配置复用的客户端，再获得按客户端、集合名、可过滤字段复用的向量存储；两次缓存调用不嵌套，
     * 避免 Hutool {@link Singleton} 在同一个 ConcurrentHashMap 里递归 computeIfAbsent（Recursive update）
     *
     * Qdrant 使用 LangChain4j 官方的 {@link QdrantEmbeddingStore}，Milvus 使用基于官方实现、写入改为 upsert 的
     * {@link AiMilvusEmbeddingStore}，Redis 使用 {@link AiRedisEmbeddingStore}
     */
    @SuppressWarnings("EnhancedSwitchMigration")
    private AiLazyEmbeddingStore getOrCreateExternalEmbeddingStore(VectorStoreType type, String name, Set<String> filterFields) {
        // 可过滤字段排序后参与缓存键：Redis 按它创建 TAG 字段
        String storeKeySuffix = name + "_" + StrUtil.join(",", new TreeSet<>(filterFields));
        switch (type) {
            case REDIS: {
                YudaoAiProperties.Knowledge.VectorStore.Redis config = vectorStoreProperties.getRedis();
                String clientKey = buildRedisClientCacheKey(config);
                RedisClient jedis = Singleton.get(clientKey, (Func0<RedisClient>) () -> RedisClient.create(
                        config.getHost(), config.getPort(), StrUtil.emptyToNull(config.getUsername()),
                        StrUtil.emptyToNull(config.getPassword())));
                return Singleton.get(buildClientCacheKey(AiLazyEmbeddingStore.class, clientKey, storeKeySuffix),
                        (Func0<AiLazyEmbeddingStore>) () -> new AiLazyEmbeddingStore(
                                () -> AiRedisEmbeddingStore.exists(jedis, name),
                                dimension -> new AiRedisEmbeddingStore(jedis, name, filterFields, dimension)));
            }
            case QDRANT: {
                YudaoAiProperties.Knowledge.VectorStore.Qdrant config = vectorStoreProperties.getQdrant();
                String clientKey = buildQdrantClientCacheKey(config);
                QdrantClient client = Singleton.get(clientKey, (Func0<QdrantClient>) () -> {
                    // 不做创建时的版本兼容检查：避免启动时访问网络，连接问题在首次读写时报错
                    QdrantGrpcClient.Builder builder = QdrantGrpcClient.newBuilder(config.getHost(), config.getPort(),
                            Boolean.TRUE.equals(config.getUseTls()), false);
                    if (StrUtil.isNotEmpty(config.getApiKey())) {
                        builder.withApiKey(config.getApiKey());
                    }
                    return new QdrantClient(builder.build());
                });
                return Singleton.get(buildClientCacheKey(AiLazyEmbeddingStore.class, clientKey, storeKeySuffix),
                        (Func0<AiLazyEmbeddingStore>) () -> new AiLazyEmbeddingStore(
                                () -> await(client.collectionExistsAsync(name)), dimension -> {
                            if (dimension != null) {
                                await(client.createCollectionAsync(name, VectorParams.newBuilder()
                                        .setDistance(Distance.Cosine).setSize(dimension).build()));
                            }
                            // 文本存在 payload 的 doc_content，与 Spring AI 的 QdrantVectorStore 一致
                            return QdrantEmbeddingStore.builder().client(client).collectionName(name)
                                    .payloadTextKey("doc_content").build();
                        }));
            }
            case MILVUS: {
                YudaoAiProperties.Knowledge.VectorStore.Milvus config = vectorStoreProperties.getMilvus();
                String clientKey = buildClientCacheKey(MilvusServiceClient.class, config.getHost(), config.getPort(),
                        config.getDatabaseName(), buildCredentialFingerprint(config.getUsername(), config.getPassword()));
                MilvusServiceClient client = Singleton.get(clientKey, (Func0<MilvusServiceClient>) () -> {
                    ConnectParam.Builder builder = ConnectParam.newBuilder().withHost(config.getHost())
                            .withPort(config.getPort()).withDatabaseName(config.getDatabaseName());
                    if (StrUtil.isNotEmpty(config.getUsername())) {
                        builder.withAuthorization(config.getUsername(), StrUtil.nullToEmpty(config.getPassword()));
                    }
                    return new MilvusServiceClient(builder.build());
                });
                return Singleton.get(buildClientCacheKey(AiLazyEmbeddingStore.class, clientKey, storeKeySuffix),
                        (Func0<AiLazyEmbeddingStore>) () -> new AiLazyEmbeddingStore(
                                () -> hasMilvusCollection(client, name),
                                dimension -> new AiMilvusEmbeddingStore(client, name, dimension)));
            }
            default:
                throw new IllegalArgumentException(StrUtil.format("未知向量存储类型({})", type));
        }
    }

    private static boolean hasMilvusCollection(MilvusServiceClient client, String name) {
        R<Boolean> response = client.hasCollection(HasCollectionParam.newBuilder().withCollectionName(name).build());
        if (response.getStatus() != R.Status.Success.getCode()) {
            throw new IllegalStateException(StrUtil.format("查询 Milvus 集合({}) 失败", name), response.getException());
        }
        return Boolean.TRUE.equals(response.getData());
    }

    @SneakyThrows
    private static <T> T await(Future<T> future) {
        return future.get();
    }

    @Override
    public TencentTtsApi getOrCreateTencentTtsApi(String rawApiKey, String rawUrl) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(TencentTtsApi.class, AiPlatformEnum.TENCENT.getPlatform(), apiKey, url);
        return Singleton.get(cacheKey, (Func0<TencentTtsApi>) () -> new TencentTtsApi(apiKey, url));
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public AiTextToSpeechModel getOrCreateTextToSpeechModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                      String model) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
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

    private static String buildClientCacheKey(Class<?> clazz, Object... params) {
        if (ArrayUtil.isEmpty(params)) {
            return clazz.getName();
        }
        return StrUtil.format("{}#{}", clazz.getName(), ArrayUtil.join(params, "_"));
    }

    /**
     * 解析 DB 等动态配置里的 Spring 占位符，例如 ${OPENAI_API_KEY}
     *
     * 统一走 {@link AiCommonUtils#resolveSpringPlaceholders(String)}：只读取操作系统环境变量，不读取配置文件中的其它配置
     *
     * @param value 待解析的配置值
     * @return 解析后的配置值
     */
    private static String resolveSpringPlaceholders(String value) {
        return AiCommonUtils.resolveSpringPlaceholders(value);
    }

    // ========== 各种创建对话模型的方法 ==========

    /**
     * 创建 OpenAI 兼容协议的对话模型：型号由每次请求的参数携带，请求没有型号时使用默认型号
     *
     * @param baseUrl      接口地址，请求路径为 baseUrl + /chat/completions
     * @param apiKey       API KEY
     * @param headers      供应商的请求 Header，可为空 Map
     * @param sendThinking 工具调用的续调用是否回传思考内容（reasoning_content）：DeepSeek 等平台开启思考时要求回传
     * @param defaultModel 默认型号；为空时不设置，型号必须由请求指定（如 Azure 的部署名）
     * @return 对话模型
     */
    private static StreamingChatModel buildOpenAiCompatibleChatModel(String baseUrl, String apiKey,
                                                                     Map<String, String> headers, boolean sendThinking,
                                                                     String defaultModel) {
        return OpenAiCompatibleStreamingChatModel.buildChatModel(baseUrl, apiKey, headers, sendThinking, defaultModel);
    }

    /**
     * 创建通义千问的对话模型：百炼的 OpenAI 兼容模式，HTTP 200 的流内超窗错误帧经 {@link TongYiStreamErrorListener} 保留错误码
     *
     * @param baseUrl 接口地址，固定为百炼的兼容地址
     */
    private static StreamingChatModel buildTongYiChatModel(String baseUrl, String apiKey, Map<String, String> headers) {
        return OpenAiCompatibleStreamingChatModel.buildChatModel(baseUrl, apiKey, headers, Collections.<String, String>emptyMap(),
                true, ALIBABA_MODEL_DEFAULT, TongYiStreamErrorListener::new);
    }

    /**
     * 创建 OpenAI 对话模型，带上供应商的请求 Header
     *
     * 1. 官方端点（默认地址、api.openai.com 及其数据驻留子域名）：走 Responses API，见 {@link OpenAiResponsesDelegateStreamingChatModel}
     * 2. 厂商中转等其它地址：保持 Chat Completions，原样发送
     */
    private static StreamingChatModel buildOpenAiChatModel(String apiKey, String url, Map<String, String> headers) {
        String baseUrl = buildVersionedBaseUrl(url, OPENAI_DEFAULT_BASE_URL);
        if (!OpenAiDelegateStreamingChatModel.isOfficialEndpoint(baseUrl)) {
            return buildOpenAiCompatibleChatModel(baseUrl, apiKey, headers, false, OPENAI_MODEL_DEFAULT);
        }
        return new OpenAiResponsesDelegateStreamingChatModel(extraBody -> OpenAiResponsesDelegateStreamingChatModel
                .buildClient(baseUrl, apiKey, headers, OPENAI_MODEL_DEFAULT, extraBody, CHAT_TIMEOUT), false);
    }

    /**
     * 创建微软 Azure OpenAI 的对话模型，url 为 Azure 的 endpoint
     *
     * 1. v1 接口地址（路径以 /openai/v1 结尾，可经网关前缀，见 {@link #isAzureOpenAiV1Endpoint(String)}）：走 Responses API，
     *    请求发到 {endpoint}/responses，不带 api-version，请求体的 model 为部署名（即模型配置的型号），见 {@link OpenAiResponsesDelegateStreamingChatModel}
     * 2. 根地址：请求发到 /openai/deployments/{部署名}/chat/completions?api-version=...，部署名取每次请求的型号，
     *    按部署名路由到各自的客户端，见 {@link AzureDeploymentStreamingChatModel}
     *
     * 两种地址都用 api-key 请求 Header 鉴权，不发送 Authorization；供应商的请求 Header 原样带上
     */
    private static StreamingChatModel buildAzureOpenAiChatModel(String apiKey, String url, Map<String, String> headers) {
        Map<String, String> azureHeaders = buildAzureHeaders(apiKey, headers);
        if (isAzureOpenAiV1Endpoint(url)) {
            // 部署名必须由请求指定，原生客户端构建时要求的默认型号不会发出，见 OpenAiResponsesDelegateStreamingChatModel#chat
            String baseUrl = StrUtil.removeSuffix(StrUtil.trim(url), "/");
            return new OpenAiResponsesDelegateStreamingChatModel(extraBody -> OpenAiResponsesDelegateStreamingChatModel
                    .buildClient(baseUrl, null, azureHeaders, AZURE_RESPONSES_MODEL_PLACEHOLDER, extraBody, CHAT_TIMEOUT), true);
        }
        String rootUrl = buildAzureRootUrl(url);
        return new AzureDeploymentStreamingChatModel(deployment -> OpenAiCompatibleStreamingChatModel.buildChatModel(
                buildAzureDeploymentBaseUrl(rootUrl, deployment), null, azureHeaders, AZURE_CHAT_QUERY_PARAMS,
                false, null));
    }

    /**
     * 创建微软 Azure OpenAI 的向量模型，url 为 Azure 的 endpoint，model 为部署名
     *
     * 1. v1 接口地址：请求发到 {endpoint}/embeddings，请求体的 model 为部署名
     * 2. 根地址：请求发到 /openai/deployments/{部署名}/embeddings?api-version=...
     *
     * 两种地址都用 api-key 请求 Header 鉴权；部署名在创建时确定，实例按部署名、Header 指纹分别缓存
     */
    private static EmbeddingModel buildAzureOpenAiEmbeddingModel(String apiKey, String url, Map<String, String> headers,
                                                                 String model) {
        String deployment = StrUtil.trim(model);
        if (StrUtil.isEmpty(deployment)) {
            throw new IllegalArgumentException("Azure OpenAI 向量模型的部署名不能为空");
        }
        OpenAiEmbeddingModel.OpenAiEmbeddingModelBuilder builder = OpenAiEmbeddingModel.builder().modelName(deployment)
                .maxRetries(0).customHeaders(buildAzureHeaders(apiKey, headers));
        if (isAzureOpenAiV1Endpoint(url)) {
            return builder.baseUrl(StrUtil.removeSuffix(StrUtil.trim(url), "/")).build();
        }
        return builder.baseUrl(buildAzureDeploymentBaseUrl(buildAzureRootUrl(url), deployment))
                .customQueryParams(AZURE_EMBEDDING_QUERY_PARAMS).build();
    }

    /**
     * 构建 Azure OpenAI 的请求 Header：供应商的 Header 加上 api-key；同名（忽略大小写）的 api-key 以密钥为准
     *
     * @param apiKey  API KEY，为空时不发送 api-key，由供应商的 Header 鉴权
     * @param headers 供应商的请求 Header，可为空 Map
     * @return 请求 Header
     */
    private static Map<String, String> buildAzureHeaders(String apiKey, Map<String, String> headers) {
        Map<String, String> azureHeaders = new LinkedHashMap<>(headers);
        if (StrUtil.isNotBlank(apiKey)) {
            azureHeaders.keySet().removeIf(AZURE_API_KEY_HEADER::equalsIgnoreCase);
            azureHeaders.put(AZURE_API_KEY_HEADER, apiKey);
        }
        return azureHeaders;
    }

    /**
     * 校验并获得 Azure OpenAI 的根地址：必须带主机，不带查询参数；去掉末尾的斜杠和 /openai
     *
     * endpoint 为空时直接拒绝：原生客户端会回落到 OpenAI 官方地址，api-key 会被发往 OpenAI
     *
     * @param url Azure 的 endpoint
     * @return 根地址，例如 https://{资源名}.openai.azure.com
     */
    static String buildAzureRootUrl(String url) {
        if (StrUtil.isBlank(url)) {
            throw new IllegalArgumentException("Azure OpenAI 的 endpoint 不能为空，例如 https://{资源名}.openai.azure.com");
        }
        String rootUrl = StrUtil.removeSuffix(url.trim(), "/");
        try {
            URI uri = new URI(rootUrl);
            if (StrUtil.isBlank(uri.getHost()) || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new IllegalArgumentException("Azure OpenAI 的 endpoint 必须是不带查询参数的地址，例如 https://{资源名}.openai.azure.com");
            }
            // 只对路径去掉末尾的 /openai，不裁主机名（如 http://openai）；地址不带查询参数、片段与末尾斜杠，以路径结尾
            if (StrUtil.endWithIgnoreCase(uri.getRawPath(), "/openai")) {
                return rootUrl.substring(0, rootUrl.length() - "/openai".length());
            }
            return rootUrl;
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Azure OpenAI 的 endpoint 格式不正确，例如 https://{资源名}.openai.azure.com");
        }
    }

    /**
     * 获得 Azure OpenAI 部署的接口地址：{根地址}/openai/deployments/{部署名}，部署名按路径段编码
     *
     * @param rootUrl    根地址，见 {@link #buildAzureRootUrl(String)}
     * @param deployment 部署名，已去掉首尾空白
     * @return 接口地址，请求路径为该地址 + /chat/completions 或 /embeddings
     */
    static String buildAzureDeploymentBaseUrl(String rootUrl, String deployment) {
        // 「.」「..」编码后不变，会被当成相对路径
        if (".".equals(deployment) || "..".equals(deployment)) {
            throw new IllegalArgumentException(StrUtil.format("Azure OpenAI 的部署名({})不正确", deployment));
        }
        String segment;
        try {
            segment = URLEncoder.encode(deployment, StandardCharsets.UTF_8.name()).replace("+", "%20");
        } catch (UnsupportedEncodingException ex) {
            throw new IllegalStateException(ex);
        }
        return rootUrl + "/openai/deployments/" + segment;
    }

    /**
     * 判断 Azure OpenAI 的地址是否为 v1 接口地址：路径以 /openai/v1 结尾（可带末尾斜杠，可经网关前缀），不带查询参数
     *
     * @param url Azure 的 endpoint
     * @return 是否为 v1 接口地址
     */
    static boolean isAzureOpenAiV1Endpoint(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        try {
            URI uri = new URI(url.trim());
            return StrUtil.isNotBlank(uri.getHost()) && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && StrUtil.removeSuffix(uri.getRawPath(), "/").endsWith("/openai/v1");
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    /**
     * 创建 Anthropic 的对话模型：请求没有型号时使用默认型号
     *
     * thinking.display、output_config.effort 只能在构建客户端时指定，按每次请求的值路由到各自的客户端，
     * 见 {@link AnthropicReasoningStreamingChatModel}
     */
    private static StreamingChatModel buildAnthropicChatModel(String apiKey, String url, Map<String, String> headers) {
        return new AnthropicReasoningStreamingChatModel(buildAnthropicClient(apiKey, url, headers, null, null),
                key -> buildAnthropicClient(apiKey, url, headers, key.thinkingDisplay(), key.effort()));
    }

    /**
     * 创建 Anthropic 的原生客户端
     *
     * @param thinkingDisplay thinking.display，可为空；只在请求带 thinking.type 时随 thinking 发出
     * @param effort          output_config.effort，可为空；经 customParameters 合并到请求体顶层，只配置 effort 时同样发出
     */
    private static StreamingChatModel buildAnthropicClient(String apiKey, String url, Map<String, String> headers,
                                                           String thinkingDisplay, String effort) {
        AnthropicStreamingChatModel.AnthropicStreamingChatModelBuilder builder = AnthropicStreamingChatModel.builder()
                .apiKey(apiKey).modelName(ANTHROPIC_MODEL_DEFAULT).timeout(CHAT_TIMEOUT)
                // 思考内容通过 onPartialThinking 回调；工具调用的续调用回传思考内容与签名
                .returnThinking(true).sendThinking(true);
        if (StrUtil.isNotEmpty(thinkingDisplay)) {
            builder.thinkingDisplay(thinkingDisplay);
        }
        if (StrUtil.isNotEmpty(effort)) {
            builder.customParameters(Collections.singletonMap(AiReasoningUtils.ANTHROPIC_OUTPUT_CONFIG,
                    Collections.singletonMap(AiReasoningUtils.ANTHROPIC_EFFORT, effort)));
        }
        if (StrUtil.isNotEmpty(url)) {
            // LangChain4j 的 Anthropic 接口地址需要带 /v1/，API 秘钥配置的 url 不带时补上
            String baseUrl = StrUtil.removeSuffix(url.trim(), "/");
            builder.baseUrl(StrUtil.endWith(baseUrl, "/v1") ? baseUrl + "/" : baseUrl + "/v1/");
        }
        if (CollUtil.isNotEmpty(headers)) {
            builder.customHeaders(headers);
        }
        return builder.build();
    }

    /**
     * 创建 Ollama 的对话模型：地址为空时使用默认地址；型号必须由请求指定（本机已拉取的型号），不设默认型号
     *
     * think 为 low / medium / high 档位时，按档位路由到改写请求体的客户端，见 {@link OllamaThinkStreamingChatModel}
     */
    private static StreamingChatModel buildOllamaChatModel(String url, Map<String, String> headers) {
        return new OllamaThinkStreamingChatModel(buildOllamaClient(url, headers, null),
                thinkLevel -> buildOllamaClient(url, headers, OllamaThinkStreamingChatModel.buildHttpClientBuilder(thinkLevel)));
    }

    /**
     * 创建 Ollama 的原生对话客户端
     *
     * @param httpClientBuilder HTTP 客户端 builder，为空时使用类路径上的默认实现
     */
    private static StreamingChatModel buildOllamaClient(String url, Map<String, String> headers,
                                                        HttpClientBuilder httpClientBuilder) {
        OllamaStreamingChatModel.OllamaStreamingChatModelBuilder builder = OllamaStreamingChatModel.builder()
                .baseUrl(StrUtil.blankToDefault(url, OLLAMA_BASE_URL)).timeout(CHAT_TIMEOUT).returnThinking(true);
        if (httpClientBuilder != null) {
            builder.httpClientBuilder(httpClientBuilder);
        }
        if (CollUtil.isNotEmpty(headers)) {
            builder.customHeaders(headers);
        }
        return builder.build();
    }

    /**
     * 获得带 /v1 的接口地址，见 {@link OpenAiCompatibleStreamingChatModel#buildVersionedBaseUrl(String, String)}
     *
     * @param url        API 秘钥配置的 url，为空时使用默认地址
     * @param defaultUrl 默认地址，不含 /v1
     * @return 接口地址
     */
    private static String buildVersionedBaseUrl(String url, String defaultUrl) {
        return OpenAiCompatibleStreamingChatModel.buildVersionedBaseUrl(url, defaultUrl);
    }

}
