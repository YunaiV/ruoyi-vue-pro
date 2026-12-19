package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import com.volcengine.ark.runtime.service.ArkService;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiVectorStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.AiEmbeddingModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.AiRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.AiTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.midjourney.api.MidjourneyApi;
import io.agentscope.core.model.Model;

import java.util.Map;

/**
 * AI Model 模型工厂的接口类
 *
 * 对话模型返回 AgentScope 的 {@link Model}；型号、采样与思考参数不在客户端实例上，由每次请求的 GenerateOptions 携带
 *
 * @author fansili
 */
public interface AiModelFactory {

    /**
     * 基于指定配置，获得 Model 对象
     *
     * 如果不存在，则进行创建
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL
     * @return Model 对象
     */
    default Model getOrCreateChatModel(AiPlatformEnum platform, String apiKey, String url) {
        return getOrCreateChatModel(platform, apiKey, url, null, null);
    }

    /**
     * 基于指定配置，获得 Model 对象
     *
     * 如果不存在，则进行创建
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL
     * @param headers 供应商自定义请求 Header，可为空；值里的环境变量占位符在这里解析，{session} 替换为会话编号
     * @param sessionId 会话编号，可为空；为空时跳过使用 {session} 的 Header
     * @return Model 对象
     */
    Model getOrCreateChatModel(AiPlatformEnum platform, String apiKey, String url, Map<String, String> headers,
                               Long sessionId);

    /**
     * 基于指定配置，获得绘图的 AiImageModel 对象：通义万相、OpenAI、硅基流动、Stability AI
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL，允许空（使用平台默认地址）
     * @param model 模型标识
     * @return AiImageModel 对象
     */
    AiImageModel getOrCreateImageModel(AiPlatformEnum platform, String apiKey, String url, String model);

    /**
     * 基于指定配置，获得火山方舟 ArkService 对象（豆包 Seedream 绘图）
     *
     * @param apiKey API Key
     * @param url API URL，允许空
     * @return ArkService 对象
     */
    ArkService getOrCreateArkService(String apiKey, String url);

    /**
     * 基于指定配置，获得 SunoApi 对象
     *
     * 如果不存在，则进行创建
     *
     * @param apiKey API KEY
     * @param url API URL
     * @return SunoApi 对象
     */
    SunoApi getOrCreateSunoApi(String apiKey, String url);

    /**
     * 基于指定配置，获得 MidjourneyApi 对象
     *
     * 如果不存在，则进行创建
     *
     * @param apiKey API KEY
     * @param url API URL
     * @return MidjourneyApi 对象
     */
    MidjourneyApi getOrCreateMidjourneyApi(String apiKey, String url);

    /**
     * 基于指定配置，获得语音合成模型
     *
     * 如果不存在，则进行创建
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL
     * @param model 模型标识
     * @return 语音合成模型
     */
    AiTextToSpeechModel getOrCreateTextToSpeechModel(AiPlatformEnum platform, String apiKey, String url, String model);

    /**
     * 基于指定配置，获得腾讯云语音合成 API：用于长文本异步任务的查询
     *
     * 如果不存在，则进行创建
     *
     * @param apiKey 密钥，格式为 SecretId|SecretKey
     * @param url API URL
     * @return TencentTtsApi 对象
     */
    TencentTtsApi getOrCreateTencentTtsApi(String apiKey, String url);

    /**
     * 基于指定配置，获得语音识别的 AiTranscriptionModel 对象：DeepSeek、阿里云、腾讯云、百度
     *
     * 如果不存在，则进行创建
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL，允许空（使用平台默认地址）
     * @param model 模型标识（DeepSeek 没有模型参数，只用于本地区分；腾讯云为引擎类型，百度为 dev_pid）
     * @return AiTranscriptionModel 对象
     */
    AiTranscriptionModel getOrCreateTranscriptionModel(AiPlatformEnum platform, String apiKey, String url, String model);

    /**
     * 基于指定配置，获得 OcrModel 对象：通义、硅基流动、腾讯云、百度、火山引擎、DeepSeek
     *
     * 如果不存在，则进行创建。按平台、API KEY、URL、模型标识缓存，配置变更后不会复用旧凭证
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL，允许空（使用平台默认地址）
     * @param model 模型标识或服务代码
     * @return OcrModel 对象
     */
    OcrModel getOrCreateOcrModel(AiPlatformEnum platform, String apiKey, String url, String model);

    /**
     * 基于指定配置，获得 AiRerankModel 对象：阿里云为 TongYiRerankModel，其它平台为通用协议的 CompatibleRerankModel
     *
     * 如果不存在，则进行创建。按平台、API KEY、URL、模型标识（以及请求 Header 指纹）缓存，配置变更后不会复用旧实例
     *
     * @param platform 平台
     * @param apiKey   API KEY，可以包含 Spring 占位符
     * @param url      API URL；阿里允许空（使用 DashScope 默认地址）
     * @param headers  供应商的请求 Header，可为 null；值可以包含 Spring 占位符
     * @param model    模型标识
     * @return AiRerankModel 对象
     */
    AiRerankModel getOrCreateRerankModel(AiPlatformEnum platform, String apiKey, String url,
                                         Map<String, String> headers, String model);

    /**
     * 基于指定配置，获得向量模型：OpenAI、阿里云、Ollama
     *
     * 如果不存在，则进行创建。按平台、API KEY、URL、模型标识（以及请求 Header 指纹）缓存，配置变更后不会复用旧实例
     *
     * @param platform 平台
     * @param apiKey   API KEY，可以包含 Spring 占位符
     * @param url      API URL
     * @param headers  供应商的请求 Header，可为 null；值可以包含 Spring 占位符
     * @param model    模型标识
     * @return 向量模型
     */
    AiEmbeddingModel getOrCreateEmbeddingModel(AiPlatformEnum platform, String apiKey, String url,
            Map<String, String> headers, String model);

    /**
     * 基于指定配置，获得向量库：使用对应的向量模型做向量化
     *
     * 如果不存在，则进行创建。每个向量模型一个向量库，不同模型的向量维度不同，不能混在一起
     * 存储由 yudao.ai.knowledge.vector-store 配置：默认本地文件，可选 Redis Stack、Qdrant、Milvus
     *
     * @param modelId        模型编号：持久化按它隔离，密钥等配置变化后仍使用同一份数据
     * @param platform       平台
     * @param apiKey         API KEY，可以包含 Spring 占位符
     * @param url            API URL
     * @param headers        供应商的请求 Header，可为 null；值可以包含 Spring 占位符
     * @param model          模型标识
     * @param metadataFields 需要过滤的元数据字段，可为 null；Redis 创建索引时声明为 TAG 字段
     * @return 向量库
     */
    AiVectorStore getOrCreateVectorStore(Long modelId, AiPlatformEnum platform, String apiKey, String url,
                                         Map<String, String> headers, String model,
                                         Map<String, Class<?>> metadataFields);

}
