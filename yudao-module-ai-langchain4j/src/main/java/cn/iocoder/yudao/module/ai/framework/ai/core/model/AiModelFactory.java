package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.iocoder.yudao.module.ai.framework.ai.core.asr.AiTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageOptions;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.AiRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiVectorStore;
import com.volcengine.ark.runtime.service.ArkService;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.image.ImageModel;

import java.util.Map;

/**
 * AI Model 模型工厂的接口类
 *
 * @author fansili
 */
public interface AiModelFactory {

    /**
     * 基于指定配置，获得对话模型
     *
     * 如果不存在，则进行创建。按平台、API KEY、URL 缓存；型号、采样、思考参数在每次请求的参数中，不影响客户端实例
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL
     * @return 对话模型
     */
    default StreamingChatModel getOrCreateChatModel(AiPlatformEnum platform, String apiKey, String url) {
        return getOrCreateChatModel(platform, apiKey, url, null, null);
    }

    /**
     * 基于指定配置和请求 Header，获得对话模型
     *
     * 请求 Header 的 {session} 占位符替换为会话编号；会话编号为空时跳过带占位符的 Header。
     * 没有实际发出的 Header 时，与 {@link #getOrCreateChatModel(AiPlatformEnum, String, String)} 一致；
     * 否则缓存键追加 Header 指纹，使用 {session} 占位符的模型按会话隔离，并在一段时间未使用后回收
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL
     * @param headers 供应商的请求 Header，可为 null；值可以包含 Spring 占位符、{session} 占位符
     * @param sessionId 会话编号，可为 null
     * @return 对话模型
     */
    StreamingChatModel getOrCreateChatModel(AiPlatformEnum platform, String apiKey, String url,
                                            Map<String, String> headers, Long sessionId);

    /**
     * 基于指定配置与本次绘图参数，获得绘图模型：通义万相、OpenAI、硅基流动、Stability AI
     *
     * 绘图参数在创建时绑定到模型，调用时只传提示词：OpenAI 的 gpt-image 型号使用原生 OpenAiImageModel，
     * 按参数有限缓存以复用底层客户端；其它平台为自有协议的轻量实例，每次创建
     *
     * @param platform 平台
     * @param apiKey API KEY
     * @param url API URL，允许空（使用平台默认地址）
     * @param options 绘图参数
     * @return 绘图模型
     */
    ImageModel getOrCreateImageModel(AiPlatformEnum platform, String apiKey, String url, AiImageOptions options);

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
     * 基于指定配置，获得腾讯云语音合成的 TencentTtsApi 对象：按任务编号查询未在时限内完成的任务
     *
     * 如果不存在，则进行创建
     *
     * @param apiKey 凭证，格式为 SecretId|SecretKey
     * @param url API URL，允许空
     * @return TencentTtsApi 对象
     */
    TencentTtsApi getOrCreateTencentTtsApi(String apiKey, String url);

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
    EmbeddingModel getOrCreateEmbeddingModel(AiPlatformEnum platform, String apiKey, String url,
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
