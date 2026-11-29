package cn.iocoder.yudao.module.ai1.service.model;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.suno.api.SunoApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelTestRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import jakarta.validation.Valid;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.speech.AiSpeechModel;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.chat.model.ChatModel;
import com.alibaba.cloud.ai.model.RerankModel;
import com.volcengine.ark.runtime.service.ArkService;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.vectorstore.VectorStore;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * AI 模型 Service 接口
 *
 * @author fansili
 * @since 2024/4/24 19:42
 */
public interface AiModelService {

    /**
     * 创建模型
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createModel(@Valid AiModelSaveReqVO createReqVO);

    /**
     * 更新模型
     *
     * @param updateReqVO 更新信息
     */
    void updateModel(@Valid AiModelSaveReqVO updateReqVO);

    /**
     * 删除模型
     *
     * @param id 编号
     */
    void deleteModel(Long id);

    /**
     * 获得模型
     *
     * @param id 编号
     * @return 模型
     */
    AiModelDO getModel(Long id);

    /**
     * 获得默认的模型
     *
     * 如果获取不到，则抛出 {@link cn.iocoder.yudao.framework.common.exception.ServiceException} 业务异常
     *
     * @return 模型
     */
    AiModelDO getRequiredDefaultModel(Integer type);

    /**
     * 获得模型分页
     *
     * @param pageReqVO 分页查询
     * @return 模型分页
     */
    PageResult<AiModelDO> getModelPage(AiModelPageReqVO pageReqVO);

    /**
     * 校验模型是否可使用
     *
     * @param id 编号
     * @return 模型
     */
    AiModelDO validateModel(Long id);

    /**
     * 获得模型列表
     *
     * @param status 状态
     * @param type 类型，允许空
     * @param platform 平台，允许空
     * @return 模型列表
     */
    List<AiModelDO> getModelListByStatusAndType(Integer status, @Nullable Integer type,
                                                @Nullable String platform);

    /**
     * 获得模型列表
     *
     * @param ids 编号集合
     * @return 模型列表
     */
    List<AiModelDO> getModelList(Collection<Long> ids);

    /**
     * 获得模型 Map
     *
     * @param ids 编号集合
     * @return 模型 Map
     */
    default Map<Long, AiModelDO> getModelMap(Collection<Long> ids) {
        return CollectionUtils.convertMap(getModelList(ids), AiModelDO::getId);
    }

    /**
     * 校验对话模型：模型存在且开启、为对话模型；传入供应商时，模型需归属该供应商
     *
     * @param providerId 供应商编号，允许空
     * @param modelId    模型编号
     * @return 模型
     */
    AiModelDO validateChatModel(@Nullable Long providerId, Long modelId);

    // ========== 与 Spring AI 集成 ==========

    /**
     * 获得 ChatModel 对象
     *
     * @param id 编号
     * @return ChatModel 对象
     */
    ChatModel getChatModel(Long id);

    /**
     * 获得 ChatModel 对象，并带上思考参数
     *
     * @param id 编号
     * @param reasoningOptions 思考参数，可为 null
     * @return ChatModel 对象
     */
    ChatModel getChatModel(Long id, @Nullable Map<String, Object> reasoningOptions);

    /**
     * 获得 ChatModel 对象，并带上思考参数、供应商的请求 Header
     *
     * 请求 Header 的 {session} 占位符替换为会话编号；会话编号为空时跳过带占位符的 Header
     *
     * @param id 编号
     * @param reasoningOptions 思考参数，可为 null
     * @param sessionId 会话编号，可为 null
     * @return ChatModel 对象
     */
    ChatModel getChatModel(Long id, @Nullable Map<String, Object> reasoningOptions, @Nullable Long sessionId);

    /**
     * 校验思考配置使用的平台
     *
     * @param model 模型
     * @return 平台
     */
    AiPlatformEnum validateReasoningPlatform(AiModelDO model);

    /**
     * 获得 ImageModel 对象
     *
     * @param id 编号
     * @return ImageModel 对象
     */
    ImageModel getImageModel(Long id);

    /**
     * 获得 MidjourneyApi 对象
     *
     * @param id 编号
     * @return MidjourneyApi 对象
     */
    MidjourneyApi getMidjourneyApi(Long id);

    /**
     * 获得 MidjourneyApi 对象
     *
     * @param provider 模型供应商
     * @return MidjourneyApi 对象
     */
    MidjourneyApi getMidjourneyApi(AiModelProviderDO provider);

    /**
     * 获得 ArkService 对象
     *
     * @param id 编号
     * @return ArkService 对象
     */
    ArkService getArkService(Long id);

    /**
     * 获得 SunoApi 对象
     *
     * @param provider 模型供应商
     * @return SunoApi 对象
     */
    SunoApi getSunoApi(AiModelProviderDO provider);

    /**
     * 获得 AiSpeechModel 对象
     *
     * @param provider 模型供应商
     * @param model 模型标识
     * @return AiSpeechModel 对象
     */
    AiSpeechModel getTextToSpeechModel(AiModelProviderDO provider, String model);

    /**
     * 获得语音识别的 TranscriptionModel 对象
     *
     * @param provider 模型供应商
     * @param model 模型标识
     * @return TranscriptionModel 对象
     */
    TranscriptionModel getTranscriptionModel(AiModelProviderDO provider, String model);

    /**
     * 获得 TencentTtsApi 对象
     *
     * @param provider 模型供应商
     * @return TencentTtsApi 对象
     */
    TencentTtsApi getTencentTtsApi(AiModelProviderDO provider);

    /**
     * 获得 OcrModel 对象
     *
     * @param id 编号
     * @return OcrModel 对象
     */
    OcrModel getOcrModel(Long id);

    /**
     * 获得 RerankModel 对象
     *
     * @param id 编号
     * @return RerankModel 对象
     */
    RerankModel getRerankModel(Long id);

    /**
     * 获得可用的文字识别模型列表
     *
     * @return 模型列表
     */
    List<AiModelDO> getOcrModelList();

    /**
     * 获得 VectorStore 对象
     *
     * @param id 编号
     * @param metadataFields 元数据的定义
     * @return VectorStore 对象
     */
    VectorStore getOrCreateVectorStore(Long id, Map<String, Class<?>> metadataFields);

    /**
     * 模型级验证：按模型类型实际调用一次（对话、嵌入、重排），文字识别只校验配置；失败时返回脱敏后的根因，不抛异常
     *
     * 禁用的模型也可验证，便于启用前自检；所属供应商须存在且启用
     *
     * @param id 模型编号
     * @return 验证结果
     */
    AiModelTestRespVO testModel(Long id);

}
