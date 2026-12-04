package cn.iocoder.yudao.module.ai1.framework.ai.core.model;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Singleton;
import cn.hutool.core.lang.func.Func0;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.RuntimeUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.util.spring.SpringUtils;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.AiAutoConfiguration;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.baichuan.BaiChuanChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.doubao.DouBaoChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.gemini.GeminiChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.grok.GrokChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.hunyuan.HunYuanChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.mimo.MiMoChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.minimax.MiniMaxChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.moonshot.MoonshotChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiResponsesDelegateChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowImageApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowImageModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.stepfun.StepFunChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.xinghuo.XingHuoChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.yiyan.YiYanChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.zhipu.ZhiPuChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.reasoning.AiRequestBodyPatcher;
import cn.iocoder.yudao.module.ai1.util.AiReasoningUtils;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeChatAutoConfiguration;
import com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeEmbeddingAutoConfiguration;
import com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeImageAutoConfiguration;
import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.api.DashScopeImageApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;
import com.alibaba.cloud.ai.dashscope.image.DashScopeImageModel;
import com.alibaba.cloud.ai.model.RerankModel;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.micrometer.observation.ObservationRegistry;
import io.milvus.client.MilvusServiceClient;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import lombok.SneakyThrows;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import com.volcengine.ark.runtime.service.ArkService;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.baidu.BaiduSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.doubao.DouBaoSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.deepseek.DeepSeekSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.asr.baidu.BaiduTranscriptionModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.asr.deepseek.DeepSeekTranscriptionModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.asr.tencent.TencentTranscriptionModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.asr.tongyi.TongYiTranscriptionModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.minimax.MiniMaxSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.speech.AiSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.tencent.TencentSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.tongyi.TongYiSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.baidu.BaiduOcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.deepseek.DeepSeekOcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.siliconflow.SiliconFlowOcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.tencent.TencentOcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.tongyi.TongYiOcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.volcengine.VolcEngineOcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.CompatibleRerankModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.tongyi.TongYiRerankModel;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.model.anthropic.autoconfigure.AnthropicChatAutoConfiguration;
import org.springframework.ai.model.deepseek.autoconfigure.DeepSeekChatAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiImageAutoConfiguration;
import org.springframework.ai.model.stabilityai.autoconfigure.StabilityAiImageAutoConfiguration;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.OpenAiImageModel;
import org.springframework.ai.openai.OpenAiImageOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.stabilityai.StabilityAiImageModel;
import org.springframework.ai.stabilityai.api.StabilityAiApi;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.milvus.MilvusVectorStore;
import org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusServiceClientConnectionDetails;
import org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusServiceClientProperties;
import org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusVectorStoreAutoConfiguration;
import org.springframework.ai.vectorstore.milvus.autoconfigure.MilvusVectorStoreProperties;
import org.springframework.ai.vectorstore.observation.DefaultVectorStoreObservationConvention;
import org.springframework.ai.vectorstore.observation.VectorStoreObservationConvention;
import org.springframework.ai.vectorstore.qdrant.QdrantVectorStore;
import org.springframework.ai.vectorstore.qdrant.autoconfigure.QdrantVectorStoreAutoConfiguration;
import org.springframework.ai.vectorstore.qdrant.autoconfigure.QdrantVectorStoreProperties;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.ai.vectorstore.redis.autoconfigure.RedisVectorStoreAutoConfiguration;
import org.springframework.ai.vectorstore.redis.autoconfigure.RedisVectorStoreProperties;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;
import redis.clients.jedis.JedisPooled;

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MODEL_PROVIDER_HEADERS_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.OCR_MODEL_PLATFORM_NOT_SUPPORTED;

/**
 * AI Model 模型工厂的实现类
 *
 * @author 芋道源码
 */
public class AiModelFactoryImpl implements AiModelFactory {

    /**
     * OpenAI 官方地址，不含 /v1
     */
    private static final String OPENAI_DEFAULT_BASE_URL = "https://api.openai.com";

    /**
     * 支持供应商自定义请求 Header 的对话平台
     */
    private static final Set<AiPlatformEnum> HEADERS_CHAT_PLATFORMS = EnumSet.of(AiPlatformEnum.OPENAI,
            AiPlatformEnum.AZURE, AiPlatformEnum.DEEPSEEK, AiPlatformEnum.ANTHROPIC, AiPlatformEnum.OLLAMA);
    /**
     * 支持供应商自定义请求 Header 的向量平台
     */
    private static final Set<AiPlatformEnum> HEADERS_EMBEDDING_PLATFORMS = EnumSet.of(AiPlatformEnum.OPENAI,
            AiPlatformEnum.AZURE, AiPlatformEnum.OLLAMA);

    /**
     * 按会话隔离的 ChatModel 缓存：请求 Header 使用 {session} 占位符时，每个会话一个客户端实例
     *
     * 有上限、按访问过期，避免会话越来越多时客户端实例无限增长
     */
    private final Cache<String, ChatModel> sessionChatModelCache = CacheBuilder.newBuilder()
            .maximumSize(500).expireAfterAccess(Duration.ofMinutes(30)).build();

    @Override
    public ChatModel getOrCreateChatModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                          Map<String, String> rawHeaders, Long sessionId,
                                          Map<String, Object> reasoningOptions) {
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
        // 1.3 思考参数：仅 HTTP 路由绑定在客户端实例的 HTTP 层；其它路由的思考参数在 ChatOptions 中，不影响客户端实例
        // 规范化后的思考参数：键顺序不同的同一参数共用一个客户端；HTTP 层补丁只读，共享不会串值
        final boolean httpReasoning = reasoningOptions != null && AiReasoningUtils.isReasoningHttpRoute(platform);
        final String patchJson = httpReasoning ? AiReasoningUtils.toCanonicalReasoningJson(reasoningOptions) : null;

        // 2. 缓存键：平台、API KEY、URL；有 Header 时追加 Header 指纹，HTTP 路由的思考参数再追加参数哈希
        String cacheKey;
        if (hasHeaders) {
            cacheKey = buildClientCacheKey(ChatModel.class, platform, apiKey, url, buildHeadersFingerprint(headers),
                    httpReasoning ? AiReasoningUtils.hashReasoningOptions(reasoningOptions) : "");
        } else if (httpReasoning) {
            cacheKey = buildClientCacheKey(ChatModel.class, platform, apiKey, url,
                    AiReasoningUtils.hashReasoningOptions(reasoningOptions));
        } else {
            cacheKey = buildClientCacheKey(ChatModel.class, platform, apiKey, url);
        }
        Func0<ChatModel> creator = () -> {
            AiRequestBodyPatcher patcher = httpReasoning ? new AiRequestBodyPatcher(patchJson) : null;
            if (hasHeaders) {
                return buildHeadersChatModel(platform, apiKey, url, headers, patcher);
            }
            return patcher != null ? buildReasoningChatModel(platform, apiKey, url, patcher)
                    : buildChatModel(platform, apiKey, url);
        };

        // 3. Header 使用 {session} 占位符时，放入按会话隔离的缓存（有上限、按访问过期）；否则跨会话共用
        if (hasHeaders && sessionId != null && AiCommonUtils.usesSessionHeader(rawHeaders)) {
            return sessionChatModelCache.asMap().computeIfAbsent(cacheKey, key -> creator.callWithRuntimeException());
        }
        return Singleton.get(cacheKey, creator);
    }

    /**
     * 按平台创建带请求 Header 的 ChatModel 对象
     *
     * @param platform 平台，须在 {@link #HEADERS_CHAT_PLATFORMS} 中
     * @param apiKey API KEY，已解析占位符
     * @param url API URL，已解析占位符
     * @param headers 实际发出的请求 Header，非空
     * @param patcher HTTP 路由的思考参数补丁，可为 null
     * @return ChatModel 对象
     */
    private ChatModel buildHeadersChatModel(AiPlatformEnum platform, String apiKey, String url,
                                            Map<String, String> headers, AiRequestBodyPatcher patcher) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case OPENAI:
                return buildOpenAiChatModel(apiKey, url, headers);
            case AZURE:
                return buildAzureOpenAiChatModel(apiKey, url, headers);
            case DEEPSEEK:
                return buildDeepSeekChatModel(apiKey, headers, patcher);
            case ANTHROPIC:
                return buildAnthropicChatModel(apiKey, url, headers);
            case OLLAMA:
                return buildOllamaChatModel(url, headers);
            default:
                throw exception(MODEL_PROVIDER_HEADERS_NOT_SUPPORTED, platform.getName());
        }
    }

    /**
     * 按平台创建 ChatModel 对象，HTTP 路由的思考参数绑定在客户端实例的 HTTP 层
     *
     * @param platform 平台，须为 HTTP 路由
     * @param apiKey API KEY，已解析占位符
     * @param url API URL，已解析占位符
     * @param patcher 思考参数补丁
     * @return ChatModel 对象
     */
    private ChatModel buildReasoningChatModel(AiPlatformEnum platform, String apiKey, String url,
                                              AiRequestBodyPatcher patcher) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case BAIDU:
                return new AiAutoConfiguration().buildYiYanChatClient(
                        new YudaoAiProperties.Chat().setApiKey(apiKey), patcher);
            case DEEPSEEK:
                return buildDeepSeekChatModel(apiKey, patcher);
            case BYTEDANCE:
                return new AiAutoConfiguration().buildDouBaoChatClient(
                        new YudaoAiProperties.Chat().setApiKey(apiKey), patcher);
            case TENCENT:
                return new AiAutoConfiguration().buildHunYuanChatClient(
                        new YudaoAiProperties.Chat().setBaseUrl(url).setApiKey(apiKey), patcher);
            case SILICONFLOW:
                return new AiAutoConfiguration().buildSiliconFlowChatClient(
                        new YudaoAiProperties.Chat().setApiKey(apiKey), patcher);
            case ZHIPU:
                return new AiAutoConfiguration().buildZhiPuChatClient(
                        new YudaoAiProperties.Chat().setBaseUrl(url).setApiKey(apiKey), patcher);
            case MINIMAX:
                return new AiAutoConfiguration().buildMiniMaxChatClient(
                        new YudaoAiProperties.Chat().setBaseUrl(url).setApiKey(apiKey), patcher);
            case MOONSHOT:
                return new AiAutoConfiguration().buildMoonshotChatClient(
                        new YudaoAiProperties.Chat().setBaseUrl(url).setApiKey(apiKey), patcher);
            case STEPFUN:
                return new AiAutoConfiguration().buildStepFunChatClient(
                        new YudaoAiProperties.Chat().setBaseUrl(url).setApiKey(apiKey), patcher);
            case XIAOMI:
                return new AiAutoConfiguration().buildMiMoChatClient(
                        new YudaoAiProperties.Chat().setBaseUrl(url).setApiKey(apiKey), patcher);
            case IFLYTEK:
                return new AiAutoConfiguration().buildXingHuoChatClient(
                        new YudaoAiProperties.Chat().setApiKey(apiKey).setModel(XingHuoChatModel.MODEL_DEFAULT),
                        patcher);
            case BAICHUAN:
                return new AiAutoConfiguration().buildBaiChuanChatClient(
                        new YudaoAiProperties.Chat().setApiKey(apiKey), patcher);
            default:
                throw new IllegalArgumentException(StrUtil.format("平台({})不走 HTTP 思考参数", platform));
        }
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
     * 按平台创建 ChatModel 对象，不带思考参数
     */
    private ChatModel buildChatModel(AiPlatformEnum platform, String apiKey, String url) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                return buildTongYiChatModel(apiKey);
            case BAIDU:
                return buildYiYanChatModel(apiKey);
            case DEEPSEEK:
                return buildDeepSeekChatModel(apiKey);
            case BYTEDANCE:
                return buildDouBaoChatModel(apiKey);
            case TENCENT:
                return buildHunYuanChatModel(apiKey, url);
            case SILICONFLOW:
                return buildSiliconFlowChatModel(apiKey);
            case ZHIPU:
                return buildZhiPuChatModel(apiKey, url);
            case MINIMAX:
                return buildMiniMaxChatModel(apiKey, url);
            case MOONSHOT:
                return buildMoonshotChatModel(apiKey, url);
            case STEPFUN:
                return buildStepFunChatModel(apiKey, url);
            case XIAOMI:
                return buildMiMoChatModel(apiKey, url);
            case IFLYTEK:
                return buildXingHuoChatModel(apiKey);
            case BAICHUAN:
                return buildBaiChuanChatModel(apiKey);
            case OPENAI:
                return buildOpenAiChatModel(apiKey, url);
            case AZURE:
                return buildAzureOpenAiChatModel(apiKey, url);
            case ANTHROPIC:
                return buildAnthropicChatModel(apiKey, url);
            case GEMINI:
                return buildGeminiChatModel(apiKey, url);
            case OLLAMA:
                return buildOllamaChatModel(url);
            case GROK:
                return buildGrokChatModel(apiKey, url);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    @Override
    public ChatModel getDefaultChatModel(AiPlatformEnum platform) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                return SpringUtil.getBean(DashScopeChatModel.class);
            case BAIDU:
                return SpringUtil.getBean(YiYanChatModel.class);
            case DEEPSEEK:
                return SpringUtil.getBean(DeepSeekChatModel.class);
            case BYTEDANCE:
                return SpringUtil.getBean(DouBaoChatModel.class);
            case TENCENT:
                return SpringUtil.getBean(HunYuanChatModel.class);
            case SILICONFLOW:
                return SpringUtil.getBean(SiliconFlowChatModel.class);
            case ZHIPU:
                return SpringUtil.getBean(ZhiPuChatModel.class);
            case MINIMAX:
                return SpringUtil.getBean(MiniMaxChatModel.class);
            case MOONSHOT:
                return SpringUtil.getBean(MoonshotChatModel.class);
            case STEPFUN:
                return SpringUtil.getBean(StepFunChatModel.class);
            case XIAOMI:
                return SpringUtil.getBean(MiMoChatModel.class);
            case IFLYTEK:
                return SpringUtil.getBean(XingHuoChatModel.class);
            case BAICHUAN:
                return SpringUtil.getBean(BaiChuanChatModel.class);
            case OPENAI:
                // 与按配置创建一致：官方端点走 Responses API，中转保持 Chat Completions。
                // 地址、密钥、请求 Header 取自 spring.ai.openai 配置；配置的默认模型、采样、最大输出作为业务默认选项保留
                OpenAiChatModel openAiChatModel = SpringUtil.getBean(OpenAiChatModel.class);
                OpenAiChatOptions openAiOptions = (OpenAiChatOptions) openAiChatModel.getOptions();
                if (OpenAiDelegateChatModel.isOfficialEndpoint(openAiOptions.getBaseUrl())) {
                    return buildOpenAiResponsesChatModel(openAiOptions.getApiKey(),
                            buildOpenAiBaseUrl(openAiOptions.getBaseUrl()), openAiOptions.getCustomHeaders(), openAiOptions);
                }
                return new OpenAiDelegateChatModel(openAiChatModel);
            case AZURE:
                // 微软 Azure OpenAI 没有独立的 Spring AI 模型，按 spring.ai.azure.openai 配置创建
                return buildAzureOpenAiChatModel(SpringUtil.getProperty("spring.ai.azure.openai.api-key"),
                        SpringUtil.getProperty("spring.ai.azure.openai.endpoint"));
            case ANTHROPIC:
                return SpringUtil.getBean(AnthropicChatModel.class);
            case GEMINI:
                return SpringUtil.getBean(GeminiChatModel.class);
            case OLLAMA:
                return SpringUtil.getBean(OllamaChatModel.class);
            case GROK:
                return SpringUtil.getBean(GrokChatModel.class);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    @Override
    public ImageModel getDefaultImageModel(AiPlatformEnum platform) {
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                return SpringUtil.getBean(DashScopeImageModel.class);
            case SILICONFLOW:
                return SpringUtil.getBean(SiliconFlowImageModel.class);
            case OPENAI:
                return SpringUtil.getBean(OpenAiImageModel.class);
            case STABILITYAI:
                return SpringUtil.getBean(StabilityAiImageModel.class);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
    }

    @Override
    public ImageModel getOrCreateImageModel(AiPlatformEnum platform, String rawApiKey, String rawUrl, String model) {
        String apiKey = resolveSpringPlaceholders(rawApiKey);
        String url = resolveSpringPlaceholders(rawUrl);
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case ALIBABA:
                return buildTongYiImagesModel(apiKey);
            case OPENAI:
                return buildOpenAiImageModel(apiKey, url);
            case SILICONFLOW:
                return buildSiliconFlowImageModel(apiKey, url);
            case STABILITYAI:
                return buildStabilityAiImageModel(apiKey, url, model);
            default:
                throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
        }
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
    public AiSpeechModel getOrCreateTextToSpeechModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                              String model) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(AiSpeechModel.class, platform, apiKey, url, model);
        return Singleton.get(cacheKey, (Func0<AiSpeechModel>) () -> {
            switch (platform) {
                case ALIBABA:
                    return new TongYiSpeechModel(url, apiKey, model);
                case MINIMAX:
                    return new MiniMaxSpeechModel(url, apiKey, model);
                case BYTEDANCE: // 豆包语音的 API Key，不是火山方舟的
                    return new DouBaoSpeechModel(url, apiKey, model);
                case BAIDU: // 百度智能云短文本语音合成，使用百度智能云的 API Key
                    return new BaiduSpeechModel(url, apiKey, model);
                case TENCENT: // 腾讯云长文本语音合成（原生为异步任务），密钥为 SecretId|SecretKey
                    return new TencentSpeechModel(new TencentTtsApi(apiKey, url));
                case DEEPSEEK: // DeepSeek 整段合成，模型只用于本地标识
                    return new DeepSeekSpeechModel(url, apiKey, model);
                default:
                    throw new IllegalArgumentException(StrUtil.format("平台({})不支持语音合成", platform));
            }
        });
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public TranscriptionModel getOrCreateTranscriptionModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                                            String model) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(TranscriptionModel.class, platform, apiKey, url, model);
        return Singleton.get(cacheKey, (Func0<TranscriptionModel>) () -> {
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
    public TencentTtsApi getOrCreateTencentTtsApi(String rawApiKey, String rawUrl) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        String cacheKey = buildClientCacheKey(TencentTtsApi.class, AiPlatformEnum.TENCENT.getPlatform(), apiKey, url);
        return Singleton.get(cacheKey, (Func0<TencentTtsApi>) () -> new TencentTtsApi(apiKey, url));
    }

    @Override
    @SuppressWarnings("EnhancedSwitchMigration")
    public OcrModel getOrCreateOcrModel(AiPlatformEnum platform, String rawApiKey, String rawUrl, String model) {
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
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
    public RerankModel getOrCreateRerankModel(AiPlatformEnum platform, String rawApiKey, String rawUrl,
                                              Map<String, String> rawHeaders, String model) {
        // 1. 解析密钥、地址、请求 Header 中的环境变量占位符
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
        final Map<String, String> headers = AiCommonUtils.resolveSpringPlaceholders(rawHeaders);

        // 2. 按平台、密钥、地址、模型（以及 Header 指纹）缓存，配置变化后创建新实例
        String cacheKey = CollUtil.isEmpty(headers) ? buildClientCacheKey(RerankModel.class, platform, apiKey, url, model)
                : buildClientCacheKey(RerankModel.class, platform, apiKey, url, model, buildHeadersFingerprint(headers));
        return Singleton.get(cacheKey, (Func0<RerankModel>) () -> {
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
        final String apiKey = resolveSpringPlaceholders(rawApiKey);
        final String url = resolveSpringPlaceholders(rawUrl);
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
                case ALIBABA:
                    return buildTongYiEmbeddingModel(apiKey, model);
                case OPENAI:
                    return buildOpenAiEmbeddingModel(apiKey, url, model, headers);
                case AZURE:
                    return buildAzureOpenAiEmbeddingModel(apiKey, url, model, headers);
                case OLLAMA:
                    return buildOllamaEmbeddingModel(url, model, headers);
                default:
                    throw new IllegalArgumentException(StrUtil.format("未知平台({})", platform));
            }
        });
    }

    @Override
    public VectorStore getOrCreateVectorStore(Class<? extends VectorStore> type,
                                              EmbeddingModel embeddingModel,
                                              Map<String, Class<?>> metadataFields) {
        String cacheKey = buildClientCacheKey(VectorStore.class, embeddingModel, type);
        return Singleton.get(cacheKey, (Func0<VectorStore>) () -> {
            if (type == SimpleVectorStore.class) {
                return buildSimpleVectorStore(embeddingModel);
            }
            if (type == QdrantVectorStore.class) {
                return buildQdrantVectorStore(embeddingModel);
            }
            if (type == RedisVectorStore.class) {
                return buildRedisVectorStore(embeddingModel, metadataFields);
            }
            if (type == MilvusVectorStore.class) {
                return buildMilvusVectorStore(embeddingModel);
            }
            throw new IllegalArgumentException(StrUtil.format("未知类型({})", type));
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
     * yml 配置的占位符由 Spring 自动解析；DB 里保存的 ${xxx} 需要在这里手动解析，
     * 统一走 {@link AiCommonUtils#resolveSpringPlaceholders(String)}：只读取操作系统环境变量，不读取配置文件中的其它配置
     *
     * @param value 待解析的配置值
     * @return 解析后的配置值
     */
    private static String resolveSpringPlaceholders(String value) {
        return AiCommonUtils.resolveSpringPlaceholders(value);
    }

    // ========== 各种创建 spring-ai 客户端的方法 ==========

    /**
     * 可参考 {@link DashScopeChatAutoConfiguration} 的 dashscopeChatModel 方法
     */
    private static DashScopeChatModel buildTongYiChatModel(String key) {
        DashScopeApi dashScopeApi = DashScopeApi.builder().apiKey(key).build();
        DashScopeChatOptions options = DashScopeChatOptions.builder().withModel(DashScopeApi.DEFAULT_CHAT_MODEL)
                .withTemperature(0.7).build();
        return DashScopeChatModel.builder()
                .dashScopeApi(dashScopeApi)
                .defaultOptions(options)
                .toolCallingManager(getToolCallingManager())
                .build();
    }

    /**
     * 可参考 {@link DashScopeImageAutoConfiguration} 的 dashScopeImageModel 方法
     */
    private static DashScopeImageModel buildTongYiImagesModel(String key) {
        DashScopeImageApi dashScopeImageApi = DashScopeImageApi.builder().apiKey(key).build();
        return DashScopeImageModel.builder()
                .dashScopeApi(dashScopeImageApi)
                .build();
    }

    private ChatModel buildYiYanChatModel(String apiKey) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setApiKey(apiKey);
        return new AiAutoConfiguration().buildYiYanChatClient(properties);
    }

    /**
     * 可参考 {@link DeepSeekChatAutoConfiguration} 的 deepSeekChatModel 方法
     */
    private static DeepSeekChatModel buildDeepSeekChatModel(String apiKey) {
        return buildDeepSeekChatModel(apiKey, null);
    }

    private static DeepSeekChatModel buildDeepSeekChatModel(String apiKey, AiRequestBodyPatcher patcher) {
        return buildDeepSeekChatModel(apiKey, Collections.emptyMap(), patcher);
    }

    private static DeepSeekChatModel buildDeepSeekChatModel(String apiKey, Map<String, String> customHeaders,
                                                            AiRequestBodyPatcher patcher) {
        DeepSeekApi deepSeekApi = AiRequestBodyPatcher.configure(buildDeepSeekApiBuilder(apiKey, customHeaders), patcher).build();
        DeepSeekChatOptions options = DeepSeekChatOptions.builder().model(DeepSeekApi.DEFAULT_CHAT_MODEL)
                .temperature(0.7).build();
        return DeepSeekChatModel.builder()
                .deepSeekApi(deepSeekApi)
                .options(options)
                .toolCallingManager(getToolCallingManager())
                .build();
    }

    /**
     * 创建 DeepSeekApi 的构建器：请求不压缩的响应（Accept-Encoding: identity）
     *
     * 原因：默认的 HttpComponents 客户端会请求 gzip，并在读取时自动解压。实测 DeepSeek 的非流式响应走这条路径时，
     * 只读到第一个字节（"{"），解析报 JsonEOFException；请求不压缩的响应则能完整读取
     */
    @VisibleForTesting
    static DeepSeekApi.Builder buildDeepSeekApiBuilder(String apiKey) {
        return buildDeepSeekApiBuilder(apiKey, Collections.emptyMap());
    }

    /**
     * 创建 DeepSeekApi 的构建器，并带上供应商的请求 Header；Accept-Encoding 固定为 identity，原因同上
     */
    @VisibleForTesting
    static DeepSeekApi.Builder buildDeepSeekApiBuilder(String apiKey, Map<String, String> customHeaders) {
        HttpHeaders headers = new HttpHeaders();
        customHeaders.forEach(headers::set);
        headers.set(HttpHeaders.ACCEPT_ENCODING, "identity");
        return DeepSeekApi.builder().apiKey(apiKey).headers(headers);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#douBaoChatClient(YudaoAiProperties)}
     */
    private ChatModel buildDouBaoChatModel(String apiKey) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setApiKey(apiKey);
        return new AiAutoConfiguration().buildDouBaoChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#hunYuanChatClient(YudaoAiProperties)}
     */
    private ChatModel buildHunYuanChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url).setApiKey(apiKey);
        return new AiAutoConfiguration().buildHunYuanChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#siliconFlowChatClient(YudaoAiProperties)}
     */
    private ChatModel buildSiliconFlowChatModel(String apiKey) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setApiKey(apiKey);
        return new AiAutoConfiguration().buildSiliconFlowChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#zhiPuChatClient(YudaoAiProperties)}
     */
    private ZhiPuChatModel buildZhiPuChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url).setApiKey(apiKey);
        return new AiAutoConfiguration().buildZhiPuChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#miniMaxChatClient(YudaoAiProperties)}
     */
    private MiniMaxChatModel buildMiniMaxChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url).setApiKey(apiKey);
        return new AiAutoConfiguration().buildMiniMaxChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#moonshotChatClient(YudaoAiProperties)}
     */
    private MoonshotChatModel buildMoonshotChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url).setApiKey(apiKey);
        return new AiAutoConfiguration().buildMoonshotChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#stepFunChatClient(YudaoAiProperties)}
     */
    private StepFunChatModel buildStepFunChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url).setApiKey(apiKey);
        return new AiAutoConfiguration().buildStepFunChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#miMoChatClient(YudaoAiProperties)}
     */
    private MiMoChatModel buildMiMoChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url).setApiKey(apiKey);
        return new AiAutoConfiguration().buildMiMoChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#xingHuoChatClient(YudaoAiProperties)}
     */
    private static XingHuoChatModel buildXingHuoChatModel(String apiKey) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setApiKey(apiKey).setModel(XingHuoChatModel.MODEL_DEFAULT);
        return new AiAutoConfiguration().buildXingHuoChatClient(properties);
    }

    /**
     * 可参考 {@link AiAutoConfiguration#baiChuanChatClient(YudaoAiProperties)}
     */
    private BaiChuanChatModel buildBaiChuanChatModel(String apiKey) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setApiKey(apiKey);
        return new AiAutoConfiguration().buildBaiChuanChatClient(properties);
    }

    /**
     * 可参考 {@link OpenAiChatAutoConfiguration} 的 openAiChatModel 方法
     */
    private static ChatModel buildOpenAiChatModel(String openAiToken, String url) {
        return buildOpenAiChatModel(openAiToken, url, Collections.emptyMap());
    }

    /**
     * 创建 OpenAI 对话模型，带上供应商的请求 Header
     *
     * 1. 官方端点（默认地址、api.openai.com 及其数据驻留子域名）：走 Responses API，见 {@link #buildOpenAiResponsesChatModel}
     * 2. 厂商中转等其它地址：保持 Chat Completions
     *
     * 密钥为空时传空串：OpenAI 官方 SDK 对空串不鉴权（移除 Authorization），为 null 时会回退 OPENAI_API_KEY 环境变量
     */
    private static ChatModel buildOpenAiChatModel(String openAiToken, String url, Map<String, String> headers) {
        String baseUrl = buildOpenAiBaseUrl(url);
        if (OpenAiDelegateChatModel.isOfficialEndpoint(baseUrl)) {
            return buildOpenAiResponsesChatModel(normalizeOpenAiApiKey(openAiToken), baseUrl, headers);
        }
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(baseUrl).apiKey(normalizeOpenAiApiKey(openAiToken))
                .customHeaders(headers).build();
        return new OpenAiDelegateChatModel(OpenAiChatModel.builder()
                .options(options)
                .toolCallingManager(getToolCallingManager())
                .build());
    }

    /**
     * 创建 OpenAI 官方端点的对话模型：Responses API，地址、密钥、请求 Header 与 Chat Completions 的创建方式一致
     *
     * @param openAiToken API 密钥，原样交给 SDK：空串不鉴权，null 时 SDK 回退 OPENAI_API_KEY 环境变量（与 spring.ai.openai 的默认模型一致）
     * @param baseUrl     OpenAI 官方 SDK 的 baseUrl，已补 /v1
     * @param headers     供应商的请求 Header，可为空
     * @return 对话模型
     */
    static OpenAiResponsesDelegateChatModel buildOpenAiResponsesChatModel(String openAiToken, String baseUrl,
                                                                         Map<String, String> headers) {
        return buildOpenAiResponsesChatModel(openAiToken, baseUrl, headers, null);
    }

    /**
     * 创建 OpenAI 官方端点的对话模型，带业务默认选项，见 {@link OpenAiResponsesDelegateChatModel}
     *
     * @param defaultOptions 业务默认选项（型号、采样、最大输出等），可为空
     */
    static OpenAiResponsesDelegateChatModel buildOpenAiResponsesChatModel(String openAiToken, String baseUrl,
                                                                         Map<String, String> headers,
                                                                         OpenAiChatOptions defaultOptions) {
        OpenAiResponsesChatOptions options = OpenAiResponsesChatOptions.builder()
                .baseUrl(baseUrl).apiKey(openAiToken)
                .customHeaders(headers != null ? headers : Collections.emptyMap()).build();
        return new OpenAiResponsesDelegateChatModel(OpenAiResponsesChatModel.builder()
                .options(options)
                .toolCallingManager(getToolCallingManager())
                .build(), defaultOptions);
    }

    /**
     * 规范化 OpenAI 官方 SDK 的密钥：为空时返回空串，表示不鉴权，避免回退 OPENAI_API_KEY 环境变量
     */
    private static String normalizeOpenAiApiKey(String apiKey) {
        return StrUtil.isBlank(apiKey) ? "" : apiKey;
    }

    /**
     * 可参考 {@link OpenAiChatAutoConfiguration} 的 openAiChatModel 方法
     *
     * 微软 Azure OpenAI 基于 OpenAI 官方 SDK 的 Azure 模式，url 为 Azure 的 endpoint：
     * 1. v1 接口地址（路径以 /openai/v1 结尾，可带末尾斜杠，见 {@link #isAzureOpenAiV1Endpoint(String)}）：走 Responses API，
     *    见 {@link #buildAzureOpenAiResponsesChatModel}
     * 2. 根地址等其它地址：保持 Chat Completions（/openai/deployments/{部署名}/chat/completions?api-version=...）
     */
    private static ChatModel buildAzureOpenAiChatModel(String apiKey, String url) {
        return buildAzureOpenAiChatModel(apiKey, url, Collections.emptyMap());
    }

    private static ChatModel buildAzureOpenAiChatModel(String apiKey, String url, Map<String, String> headers) {
        if (isAzureOpenAiV1Endpoint(url)) {
            return buildAzureOpenAiResponsesChatModel(apiKey, url, headers);
        }
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(url).apiKey(apiKey).azure(true).customHeaders(headers).build();
        return new OpenAiDelegateChatModel(OpenAiChatModel.builder()
                .options(options)
                .toolCallingManager(getToolCallingManager())
                .build());
    }

    /**
     * 创建 Azure OpenAI v1 接口地址的对话模型：Responses API，复用 {@link OpenAiResponsesDelegateChatModel}（Azure 模式）
     *
     * 请求发到 {endpoint}/openai/v1/responses，不带 api-version；密钥放在 api-key Header；请求体的 model 为部署名（即模型配置的型号），
     * 不额外推断部署名；供应商的请求 Header 原样带上
     *
     * @see <a href="https://learn.microsoft.com/en-us/azure/foundry/openai/how-to/responses">Azure OpenAI Responses API</a>
     * @param apiKey  Azure 的 API 密钥
     * @param url     v1 接口地址，例如 https://{资源名}.openai.azure.com/openai/v1
     * @param headers 供应商的请求 Header，可为空
     * @return 对话模型
     */
    static OpenAiResponsesDelegateChatModel buildAzureOpenAiResponsesChatModel(String apiKey, String url,
                                                                              Map<String, String> headers) {
        OpenAiResponsesChatOptions options = OpenAiResponsesChatOptions.builder()
                .baseUrl(StrUtil.removeSuffix(StrUtil.trim(url), "/")).apiKey(apiKey).microsoftFoundry(true)
                .customHeaders(headers != null ? headers : Collections.emptyMap()).build();
        return new OpenAiResponsesDelegateChatModel(OpenAiResponsesChatModel.builder()
                .options(options)
                .toolCallingManager(getToolCallingManager())
                .build(), null, true);
    }

    /**
     * 判断 Azure OpenAI 的地址是否为 v1 接口地址：路径以 /openai/v1 结尾（可带末尾斜杠，可经网关前缀），不带查询参数，
     * 与 OpenAI 官方 SDK 选择 Azure v1 路径（不带 api-version）的规则一致；
     * 根地址、旧版部署路径、带 api-version 的地址等都不是，保持 Chat Completions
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
                    && StrUtil.removeSuffix(uri.getPath(), "/").endsWith("/openai/v1");
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    /**
     * 可参考 {@link AnthropicChatAutoConfiguration} 的 anthropicChatModel 方法
     */
    private static AnthropicChatModel buildAnthropicChatModel(String apiKey, String url) {
        return buildAnthropicChatModel(apiKey, url, Collections.emptyMap());
    }

    private static AnthropicChatModel buildAnthropicChatModel(String apiKey, String url, Map<String, String> headers) {
        AnthropicChatOptions.Builder optionsBuilder = AnthropicChatOptions.builder().apiKey(apiKey)
                .customHeaders(headers);
        if (StrUtil.isNotEmpty(url)) {
            optionsBuilder.baseUrl(url);
        }
        return AnthropicChatModel.builder()
                .options(optionsBuilder.build())
                .toolCallingManager(getToolCallingManager())
                .build();
    }

    /**
     * 获得 OpenAI 官方 SDK 的 baseUrl
     *
     * 原 OpenAiApi 的请求路径为 url + /v1/chat/completions，而 OpenAI 官方 SDK 为 baseUrl + /chat/completions，
     * 所以补上 /v1，保持 API 秘钥已配置的 url 可用；已以 /v1 结尾的 url 不重复补
     *
     * @param url API 秘钥配置的 url，为空时使用 OpenAI 官方地址
     * @return baseUrl
     */
    private static String buildOpenAiBaseUrl(String url) {
        String baseUrl = StrUtil.removeSuffix(StrUtil.blankToDefault(url, OPENAI_DEFAULT_BASE_URL), "/");
        return StrUtil.endWith(baseUrl, "/v1") ? baseUrl : baseUrl + "/v1";
    }

    /**
     * 可参考 {@link AiAutoConfiguration#buildGeminiChatClient(YudaoAiProperties.Chat)}
     */
    private static GeminiChatModel buildGeminiChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url)
                .setApiKey(apiKey);
        return new AiAutoConfiguration().buildGeminiChatClient(properties);
    }

    /**
     * 可参考 {@link OpenAiImageAutoConfiguration} 的 openAiImageModel 方法
     */
    private OpenAiImageModel buildOpenAiImageModel(String openAiToken, String url) {
        OpenAiImageOptions options = OpenAiImageOptions.builder()
                .baseUrl(buildOpenAiBaseUrl(url)).apiKey(openAiToken).build();
        return new OpenAiImageModel(options);
    }

    /**
     * 创建 SiliconFlowImageModel 对象
     */
    private SiliconFlowImageModel buildSiliconFlowImageModel(String apiToken, String url) {
        url = StrUtil.blankToDefault(url, SiliconFlowApiConstants.DEFAULT_BASE_URL);
        SiliconFlowImageApi openAiApi = new SiliconFlowImageApi(url, apiToken);
        return new SiliconFlowImageModel(openAiApi);
    }

    /**
     * 可参考 {@link OllamaChatAutoConfiguration} 的 ollamaChatModel 方法
     */
    private static OllamaChatModel buildOllamaChatModel(String url) {
        return buildOllamaChatModel(url, Collections.emptyMap());
    }

    private static OllamaChatModel buildOllamaChatModel(String url, Map<String, String> headers) {
        OllamaApi ollamaApi = buildOllamaApi(url, headers);
        return OllamaChatModel.builder()
                .ollamaApi(ollamaApi)
                .toolCallingManager(getToolCallingManager())
                .build();
    }

    /**
     * 可参考 {@link StabilityAiImageAutoConfiguration} 的 stabilityAiImageModel 方法
     */
    private StabilityAiImageModel buildStabilityAiImageModel(String apiKey, String url, String model) {
        url = StrUtil.blankToDefault(url, StabilityAiApi.DEFAULT_BASE_URL);
        // 注意：Stability AI 的模型拼接在请求路径中（/generation/{model}/text-to-image），只能在创建 API 时指定
        model = StrUtil.blankToDefault(model, StabilityAiApi.DEFAULT_IMAGE_MODEL);
        StabilityAiApi stabilityAiApi = new StabilityAiApi(apiKey, model, url);
        return new StabilityAiImageModel(stabilityAiApi);
    }

    private GrokChatModel buildGrokChatModel(String apiKey, String url) {
        YudaoAiProperties.Chat properties = new YudaoAiProperties.Chat()
                .setBaseUrl(url)
                .setApiKey(apiKey);
        return new AiAutoConfiguration().buildGrokChatClient(properties);
    }

    // ========== 各种创建 EmbeddingModel 的方法 ==========

    /**
     * 可参考 {@link DashScopeEmbeddingAutoConfiguration} 的 dashscopeEmbeddingModel 方法
     */
    private DashScopeEmbeddingModel buildTongYiEmbeddingModel(String apiKey, String model) {
        DashScopeApi dashScopeApi = DashScopeApi.builder().apiKey(apiKey).build();
        DashScopeEmbeddingOptions dashScopeEmbeddingOptions = DashScopeEmbeddingOptions.builder().withModel(model).build();
        return new DashScopeEmbeddingModel(dashScopeApi, MetadataMode.EMBED, dashScopeEmbeddingOptions);
    }

    private OllamaEmbeddingModel buildOllamaEmbeddingModel(String url, String model, Map<String, String> headers) {
        OllamaApi ollamaApi = buildOllamaApi(url, headers);
        OllamaEmbeddingOptions ollamaOptions = OllamaEmbeddingOptions.builder().model(model).build();
        return OllamaEmbeddingModel.builder()
                .ollamaApi(ollamaApi)
                .options(ollamaOptions)
                .build();
    }

    /**
     * 创建 OllamaApi：请求 Header 为空时保持 SDK 默认的 RestClient / WebClient
     */
    private static OllamaApi buildOllamaApi(String url, Map<String, String> headers) {
        OllamaApi.Builder builder = OllamaApi.builder().baseUrl(url);
        if (CollUtil.isNotEmpty(headers)) {
            builder.restClientBuilder(RestClient.builder().defaultHeaders(httpHeaders -> headers.forEach(httpHeaders::set)))
                    .webClientBuilder(WebClient.builder().defaultHeaders(httpHeaders -> headers.forEach(httpHeaders::set)));
        }
        return builder.build();
    }

    /**
     * 可参考 {@link OpenAiEmbeddingAutoConfiguration} 的 openAiEmbeddingModel 方法
     *
     * 密钥为空时不鉴权，原因同 {@link #buildOpenAiChatModel(String, String, Map)}
     */
    private OpenAiEmbeddingModel buildOpenAiEmbeddingModel(String openAiToken, String url, String model,
                                                           Map<String, String> headers) {
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .baseUrl(buildOpenAiBaseUrl(url)).apiKey(normalizeOpenAiApiKey(openAiToken)).model(model)
                .customHeaders(headers).build();
        return new OpenAiEmbeddingModel(MetadataMode.EMBED, options);
    }

    /**
     * 可参考 {@link OpenAiEmbeddingAutoConfiguration} 的 openAiEmbeddingModel 方法
     *
     * 微软 Azure OpenAI 基于 OpenAI 官方 SDK 的 Azure 模式，url 为 Azure 的 endpoint，model 为部署名
     */
    private OpenAiEmbeddingModel buildAzureOpenAiEmbeddingModel(String apiKey, String url, String model,
                                                                Map<String, String> headers) {
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .baseUrl(url).apiKey(apiKey).azure(true).deploymentName(model).model(model)
                .customHeaders(headers).build();
        return new OpenAiEmbeddingModel(MetadataMode.EMBED, options);
    }

    // ========== 各种创建 VectorStore 的方法 ==========

    /**
     * 注意：仅适合本地测试使用，生产建议还是使用 Qdrant、Milvus 等
     */
    @SneakyThrows
    @SuppressWarnings("ResultOfMethodCallIgnored")
    private SimpleVectorStore buildSimpleVectorStore(EmbeddingModel embeddingModel) {
        SimpleVectorStore vectorStore = SimpleVectorStore.builder(embeddingModel).build();
        // 启动加载
        File file = new File(StrUtil.format("{}/vector_store/simple_{}.json",
                FileUtil.getUserHomePath(), embeddingModel.getClass().getSimpleName()));
        if (!file.exists()) {
            FileUtil.mkParentDirs(file);
            file.createNewFile();
        } else if (file.length() > 0) {
            vectorStore.load(file);
        }
        // 定时持久化，每分钟一次
        Timer timer = new Timer("SimpleVectorStoreTimer-" + file.getAbsolutePath());
        timer.scheduleAtFixedRate(new TimerTask() {

            @Override
            public void run() {
                vectorStore.save(file);
            }

        }, Duration.ofMinutes(1).toMillis(), Duration.ofMinutes(1).toMillis());
        // 关闭时，进行持久化
        RuntimeUtil.addShutdownHook(() -> vectorStore.save(file));
        return vectorStore;
    }

    /**
     * 参考 {@link QdrantVectorStoreAutoConfiguration} 的 vectorStore 方法
     */
    @SneakyThrows
    private QdrantVectorStore buildQdrantVectorStore(EmbeddingModel embeddingModel) {
        QdrantVectorStoreAutoConfiguration configuration = new QdrantVectorStoreAutoConfiguration();
        QdrantVectorStoreProperties properties = SpringUtil.getBean(QdrantVectorStoreProperties.class);
        // 参考 QdrantVectorStoreAutoConfiguration 实现，创建 QdrantClient 对象
        QdrantGrpcClient.Builder grpcClientBuilder = QdrantGrpcClient.newBuilder(
                properties.getHost(), properties.getPort(), properties.isUseTls());
        if (StrUtil.isNotEmpty(properties.getApiKey())) {
            grpcClientBuilder.withApiKey(properties.getApiKey());
        }
        QdrantClient qdrantClient = new QdrantClient(grpcClientBuilder.build());
        // 创建 QdrantVectorStore 对象
        QdrantVectorStore vectorStore = configuration.vectorStore(embeddingModel, properties, qdrantClient,
                getObservationRegistry(), getCustomObservationConvention(), getBatchingStrategy());
        // 初始化索引
        vectorStore.afterPropertiesSet();
        return vectorStore;
    }

    /**
     * 参考 {@link RedisVectorStoreAutoConfiguration} 的 vectorStore 方法
     */
    private RedisVectorStore buildRedisVectorStore(EmbeddingModel embeddingModel,
                                                   Map<String, Class<?>> metadataFields) {
        // 创建 JedisPooled 对象
        RedisProperties redisProperties = SpringUtils.getBean(RedisProperties.class);
        JedisPooled jedisPooled = new JedisPooled(redisProperties.getHost(), redisProperties.getPort(),
                redisProperties.getUsername(), redisProperties.getPassword());
        // 创建 RedisVectorStoreProperties 对象
        RedisVectorStoreProperties properties = SpringUtil.getBean(RedisVectorStoreProperties.class);
        RedisVectorStore redisVectorStore = RedisVectorStore.builder(jedisPooled, embeddingModel)
                .indexName(properties.getIndexName()).prefix(properties.getPrefix())
                .initializeSchema(properties.isInitializeSchema())
                .metadataFields(convertList(metadataFields.entrySet(), entry -> {
                    String fieldName = entry.getKey();
                    Class<?> fieldType = entry.getValue();
                    if (Number.class.isAssignableFrom(fieldType)) {
                        return RedisVectorStore.MetadataField.numeric(fieldName);
                    }
                    if (Boolean.class.isAssignableFrom(fieldType)) {
                        return RedisVectorStore.MetadataField.tag(fieldName);
                    }
                    return RedisVectorStore.MetadataField.text(fieldName);
                }))
                .observationRegistry(getObservationRegistry().getObject())
                .customObservationConvention(getCustomObservationConvention().getObject())
                .batchingStrategy(getBatchingStrategy())
                .build();
        // 初始化索引
        redisVectorStore.afterPropertiesSet();
        return redisVectorStore;
    }

    /**
     * 参考 {@link MilvusVectorStoreAutoConfiguration} 的 vectorStore 方法
     */
    @SneakyThrows
    private MilvusVectorStore buildMilvusVectorStore(EmbeddingModel embeddingModel) {
        MilvusVectorStoreAutoConfiguration configuration = new MilvusVectorStoreAutoConfiguration();
        // 获取配置属性
        MilvusVectorStoreProperties serverProperties = SpringUtil.getBean(MilvusVectorStoreProperties.class);
        MilvusServiceClientProperties clientProperties = SpringUtil.getBean(MilvusServiceClientProperties.class);

        // 创建 MilvusServiceClient 对象
        MilvusServiceClient milvusClient = configuration.milvusClient(serverProperties, clientProperties,
                new MilvusServiceClientConnectionDetails() {

                    @Override
                    public String getHost() {
                        return clientProperties.getHost();
                    }

                    @Override
                    public int getPort() {
                        return clientProperties.getPort();
                    }

                }
        );
        // 创建 MilvusVectorStore 对象
        MilvusVectorStore vectorStore = configuration.vectorStore(milvusClient, embeddingModel, serverProperties,
                getBatchingStrategy(), getObservationRegistry(), getCustomObservationConvention());

        // 初始化索引
        vectorStore.afterPropertiesSet();
        return vectorStore;
    }

    private static ObjectProvider<ObservationRegistry> getObservationRegistry() {
        return new ObjectProvider<ObservationRegistry>() {

            @Override
            public ObservationRegistry getObject() throws BeansException {
                return SpringUtil.getBean(ObservationRegistry.class);
            }

        };
    }

    private static ObjectProvider<VectorStoreObservationConvention> getCustomObservationConvention() {
        return new ObjectProvider<VectorStoreObservationConvention>() {

            @Override
            public VectorStoreObservationConvention getObject() throws BeansException {
                return new DefaultVectorStoreObservationConvention();
            }

        };
    }

    private static BatchingStrategy getBatchingStrategy() {
        return SpringUtil.getBean(BatchingStrategy.class);
    }

    private static ToolCallingManager getToolCallingManager() {
        return SpringUtil.getBean(ToolCallingManager.class);
    }

}
