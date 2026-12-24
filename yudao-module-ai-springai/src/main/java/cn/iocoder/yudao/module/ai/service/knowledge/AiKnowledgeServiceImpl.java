package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeUpdateSearchConfigReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeSearchIndexStatusEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.elasticsearch.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiKnowledgeUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 知识库-基础信息 Service 实现类
 *
 * @author xiaoxin
 */
@Service
@Validated
@Slf4j
public class AiKnowledgeServiceImpl implements AiKnowledgeService {

    @Resource
    private AiKnowledgeMapper knowledgeMapper;

    @Resource
    private AiModelService modelService;
    @Resource
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiKnowledgeIndexService knowledgeIndexService;
    @Resource
    private AiKnowledgeDocumentImageService knowledgeDocumentImageService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;

    @Resource
    private AiKnowledgeKeywordIndexer knowledgeKeywordIndexer;

    // ========== 我的 ==========

    @Override
    public Long createKnowledgeMy(AiKnowledgeSaveReqVO createReqVO, Long userId) {
        AiKnowledgeDO knowledge = buildKnowledge(createReqVO).setId(null).setUserId(userId).setPublicStatus(false)
                .setSearchIndexStatus(AiKnowledgeSearchIndexStatusEnum.NOT_BUILT.getValue());
        knowledgeMapper.insert(knowledge);
        return knowledge.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateKnowledgeMy(AiKnowledgeSaveReqVO updateReqVO, Long userId) {
        // 1. 校验：本人的库；配置合法
        AiKnowledgeDO oldKnowledge = validateKnowledgeOwned(updateReqVO.getId(), userId);
        AiKnowledgeDO updateObj = buildKnowledge(updateReqVO);

        // 2. 更新：先更新非空字段，再显式更新允许置空的字段
        knowledgeMapper.updateById(updateObj.setUserId(null).setPublicStatus(null));
        knowledgeMapper.updateNullableFields(updateObj);

        // 3. 更换向量模型：重建所有向量（含全文索引）；检索模式切换到含全文：重建全文索引
        // 特殊：事务提交后再触发，避免异步线程读到旧配置，或回滚后仍然重建
        boolean embeddingChanged = ObjUtil.notEqual(oldKnowledge.getEmbeddingModelId(), updateObj.getEmbeddingModelId());
        if (embeddingChanged) {
            JdbcUtils.executeAfterCommit(() -> knowledgeIndexService.reindexKnowledgeChunkByKnowledgeIdAsync(
                    updateObj.getId(), oldKnowledge.getEmbeddingModelId()));
        } else if (ObjUtil.notEqual(oldKnowledge.getRetrievalMode(), updateObj.getRetrievalMode())
                && !AiKnowledgeRetrievalModeEnum.VECTOR.getValue().equals(updateObj.getRetrievalMode())) {
            JdbcUtils.executeAfterCommit(() -> knowledgeIndexService.rebuildKnowledgeKeywordIndexAsync(updateObj.getId()));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateKnowledgeSearchConfigMy(AiKnowledgeUpdateSearchConfigReqVO reqVO, Long userId) {
        // 1.1 校验是本人的库
        AiKnowledgeDO knowledge = validateKnowledgeOwned(reqVO.getId(), userId);
        // 1.2 校验检索配置：与库配置逐字段合并后校验
        AiKnowledgeDO.SearchConfig merged = AiKnowledgeUtils.mergeSearchConfig(knowledge.getSearchConfig(),
                BeanUtils.toBean(reqVO.getSearchConfig(), AiKnowledgeDO.SearchConfig.class));
        validateSearchConfig(merged);
        AiKnowledgeDO updateObj = new AiKnowledgeDO().setId(knowledge.getId()).setSearchConfig(AiKnowledgeUtils.fillSearchConfig(merged));
        // 1.3 校验重排模型，并写入标识快照
        applyRerankModel(updateObj, reqVO.getRerankModelId());

        // 2. 更新：重排模型为空时需要显式清空
        knowledgeMapper.updateById(updateObj);
        knowledgeMapper.updateNullableFields(updateObj.setDescription(knowledge.getDescription())
                .setAvatar(knowledge.getAvatar()).setOcrModelId(knowledge.getOcrModelId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeMy(Long id, Long userId) {
        // 1.1 校验是本人的库
        validateKnowledgeOwned(id, userId);
        // 1.2 校验没有被 Agent 使用
        if (CollUtil.isNotEmpty(agentService.getAgentListByKnowledgeIds(Collections.singleton(id)))) {
            throw exception(KNOWLEDGE_USED_BY_AGENT);
        }

        // 2. 删除知识库下的所有文档及分段、向量、图片，全文索引
        knowledgeDocumentService.deleteKnowledgeDocumentListByKnowledgeId(id);
        knowledgeKeywordIndexer.deleteKnowledge(id);
        knowledgeDocumentImageService.deleteKnowledgeDocumentImageListByKnowledgeId(id);

        // 3. 删除知识库
        // 特殊：知识库需要最后删除，不然相关的配置会找不到
        knowledgeMapper.deleteById(id);
    }

    @Override
    public void rebuildKnowledgeIndexMy(Long id, Long userId) {
        // 1.1 校验是本人的库
        AiKnowledgeDO knowledge = validateKnowledgeOwned(id, userId);
        // 1.2 校验检索模式使用全文索引
        if (AiKnowledgeRetrievalModeEnum.VECTOR.getValue().equals(knowledge.getRetrievalMode())) {
            throw exception(KNOWLEDGE_SEARCH_CONFIG_INVALID, "向量检索模式不使用全文索引");
        }
        // 1.3 校验全文检索服务可用：不可用时明确报错，不进入“构建中”
        if (!knowledgeKeywordIndexer.isAvailable()) {
            throw exception(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        }
        // 1.4 校验没有正在重建
        if (knowledgeKeywordIndexer.isRebuilding(id)) {
            throw exception(KNOWLEDGE_KEYWORD_INDEX_REBUILDING);
        }

        // 2.1 先置为构建中
        knowledgeMapper.updateById(new AiKnowledgeDO().setId(id)
                .setSearchIndexStatus(AiKnowledgeSearchIndexStatusEnum.BUILDING.getValue()));
        // 2.2 再后台重建：失败置为失败，可重试
        knowledgeIndexService.rebuildKnowledgeKeywordIndexAsync(id);
    }

    @Override
    public Long getKnowledgeCountByModelId(Long modelId) {
        return knowledgeMapper.selectCountByModelId(modelId);
    }

    // ========== 配置的校验与归一化 ==========

    /**
     * 构建待保存的知识库：校验模型引用、检索配置、解析配置，补全缺省值
     *
     * 解析引擎只校验枚举（见 VO），不读取 Docling 运行状态：未启用、连接失败由解析时明确报错
     *
     * @param reqVO 保存请求
     */
    private AiKnowledgeDO buildKnowledge(AiKnowledgeSaveReqVO reqVO) {
        // 1.1 校验向量模型
        AiModelDO embeddingModel = modelService.validateModel(reqVO.getEmbeddingModelId());
        if (ObjUtil.notEqual(embeddingModel.getType(), AiModelTypeEnum.EMBEDDING.getType())) {
            throw exception(KNOWLEDGE_EMBEDDING_MODEL_INVALID);
        }
        // 1.2 校验检索配置：topK 必填
        AiKnowledgeDO.SearchConfig searchConfig = BeanUtils.toBean(reqVO.getSearchConfig(), AiKnowledgeDO.SearchConfig.class);
        if (searchConfig.getTopK() == null) {
            throw exception(KNOWLEDGE_SEARCH_CONFIG_INVALID, "topK 不能为空");
        }
        validateSearchConfig(searchConfig);
        // 1.3 校验解析配置，补全缺省值
        AiKnowledgeDO.ParseConfig parseConfig = AiKnowledgeUtils.fillParseConfig(
                BeanUtils.toBean(reqVO.getParseConfig(), AiKnowledgeDO.ParseConfig.class));
        validateOcrModel(parseConfig, reqVO.getOcrModelId());
        // 1.4 去重配置，补全缺省值
        AiKnowledgeDO.DedupConfig dedupConfig = AiKnowledgeUtils.fillDedupConfig(
                BeanUtils.toBean(reqVO.getDedupConfig(), AiKnowledgeDO.DedupConfig.class));

        // 2.1 构建知识库：同名字段直接拷贝，三组配置使用校验、补全后的值
        AiKnowledgeDO knowledge = BeanUtils.toBean(reqVO, AiKnowledgeDO.class)
                .setSearchConfig(AiKnowledgeUtils.fillSearchConfig(searchConfig))
                .setParseConfig(parseConfig).setDedupConfig(dedupConfig);
        // 2.2 重排模型：校验并写入标识快照
        applyRerankModel(knowledge, reqVO.getRerankModelId());
        return knowledge;
    }

    /**
     * 重排模型：校验为启用的重排序模型，并写入标识快照；为空时两列同时清空
     */
    private void applyRerankModel(AiKnowledgeDO knowledge, Long rerankModelId) {
        if (rerankModelId == null) {
            knowledge.setRerankModelId(null).setRerankModel(null);
            return;
        }
        AiModelDO rerankModel = modelService.validateModel(rerankModelId);
        if (ObjUtil.notEqual(rerankModel.getType(), AiModelTypeEnum.RERANK.getType())) {
            throw exception(KNOWLEDGE_RERANK_MODEL_INVALID);
        }
        knowledge.setRerankModelId(rerankModelId).setRerankModel(rerankModel.getModel());
    }

    /**
     * 开启图片文字识别（且提取图片）时，必须选择启用的 OCR 模型
     */
    @VisibleForTesting
    void validateOcrModel(AiKnowledgeDO.ParseConfig parseConfig, Long ocrModelId) {
        if (!Boolean.TRUE.equals(parseConfig.getImageOcrEnabled()) || Boolean.FALSE.equals(parseConfig.getImageExtractEnabled())) {
            return;
        }
        if (ocrModelId == null) {
            throw exception(KNOWLEDGE_OCR_MODEL_INVALID);
        }
        AiModelDO ocrModel = modelService.validateModel(ocrModelId);
        if (ObjUtil.notEqual(ocrModel.getType(), AiModelTypeEnum.OCR.getType())) {
            throw exception(KNOWLEDGE_OCR_MODEL_INVALID);
        }
    }

    /**
     * 检索配置校验：候选数不得小于 Top K
     */
    @VisibleForTesting
    static void validateSearchConfig(AiKnowledgeDO.SearchConfig config) {
        if (config.getTopK() != null && config.getRecallCandidateCount() != null
                && config.getRecallCandidateCount() < config.getTopK()) {
            throw exception(KNOWLEDGE_SEARCH_CONFIG_INVALID, "召回候选数不能小于 topK");
        }
        if (config.getTopK() != null && config.getRerankCandidateCount() != null
                && config.getRerankCandidateCount() < config.getTopK()) {
            throw exception(KNOWLEDGE_SEARCH_CONFIG_INVALID, "重排候选数不能小于 topK");
        }
    }

    // ========== 查询、权限 ==========

    @Override
    public AiKnowledgeDO getKnowledge(Long id) {
        return knowledgeMapper.selectById(id);
    }

    @Override
    public AiKnowledgeDO validateKnowledgeExists(Long id) {
        AiKnowledgeDO knowledge = knowledgeMapper.selectById(id);
        if (knowledge == null) {
            throw exception(KNOWLEDGE_NOT_EXISTS);
        }
        return knowledge;
    }

    @Override
    public PageResult<AiKnowledgeDO> getKnowledgePage(AiKnowledgePageReqVO pageReqVO) {
        return knowledgeMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiKnowledgeDO> getKnowledgeList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return knowledgeMapper.selectByIds(ids);
    }

    @Override
    public AiKnowledgeDO validateKnowledgeReadable(Long id, Long userId, boolean console) {
        AiKnowledgeDO knowledge = validateKnowledgeExists(id);
        // 他人的知识库：必须已公开且启用；停用后即使仍处于公开状态，也只有本人和管理员可读
        if (console || (userId != null && ObjUtil.equals(knowledge.getUserId(), userId))
                || AiCommonUtils.isResourcePublic(knowledge.getStatus(), knowledge.getPublicStatus())) {
            return knowledge;
        }
        throw exception(KNOWLEDGE_NOT_OWNER);
    }

    @Override
    public AiKnowledgeDO validateKnowledgeOwned(Long id, Long userId) {
        AiKnowledgeDO knowledge = validateKnowledgeExists(id);
        if (userId == null || ObjUtil.notEqual(knowledge.getUserId(), userId)) {
            throw exception(KNOWLEDGE_NOT_OWNER);
        }
        return knowledge;
    }

    @Override
    public void updateKnowledgePublicStatus(Long id, Boolean publicStatus) {
        AiKnowledgeDO knowledge = validateKnowledgeExists(id);
        // 上架前提：知识库启用，且至少有一份处理完成的文档；下架不受限
        if (Boolean.TRUE.equals(publicStatus)
                && (CommonStatusEnum.isDisable(knowledge.getStatus()) || knowledgeDocumentService.getKnowledgeDocumentCountByCompleted(id) <= 0)) {
            throw exception(KNOWLEDGE_PUBLIC_NEED_COMPLETED_DOCUMENT);
        }
        knowledgeMapper.updateById(new AiKnowledgeDO().setId(id).setPublicStatus(publicStatus));
    }

    @Override
    public List<AiKnowledgeDO> getUsableKnowledgeList(Long userId) {
        return knowledgeMapper.selectListByStatusAndOwnerOrPublic(CommonStatusEnum.ENABLE.getStatus(), userId);
    }

    @Override
    public void validateKnowledgeListUsable(Collection<Long> ids, Long userId) {
        validateKnowledgeList(ids, knowledge -> isKnowledgeUsable(knowledge, userId));
    }

    @Override
    public void validateKnowledgeListPublic(Collection<Long> ids) {
        validateKnowledgeList(ids, knowledge -> AiCommonUtils.isResourcePublic(knowledge.getStatus(), knowledge.getPublicStatus()));
    }

    /**
     * 逐个校验知识库存在且满足条件；不满足时抛出资源不可用
     */
    @VisibleForTesting
    void validateKnowledgeList(Collection<Long> ids, Predicate<AiKnowledgeDO> predicate) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        List<AiKnowledgeDO> list = knowledgeMapper.selectByIds(ids);
        for (Long id : ids) {
            AiKnowledgeDO knowledge = CollUtil.findOne(list, item -> ObjUtil.equals(item.getId(), id));
            if (knowledge == null || !predicate.test(knowledge)) {
                throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", knowledge != null ? knowledge.getName() : id);
            }
        }
    }

    @Override
    public List<AiKnowledgeDO> getUsableKnowledgeList(AiAgentDO agent) {
        if (agent == null || CollUtil.isEmpty(agent.getKnowledgeBaseIds())) {
            return Collections.emptyList();
        }
        return CollectionUtils.filterList(getKnowledgeList(agent.getKnowledgeBaseIds()),
                knowledge -> isKnowledgeUsable(knowledge, agent.getUserId()));
    }

    @Override
    public List<AiKnowledgeDO> getUsableKnowledgeList(Collection<Long> ids, Long userId) {
        return CollectionUtils.filterList(getKnowledgeList(ids), knowledge -> isKnowledgeUsable(knowledge, userId));
    }

    /**
     * 知识库对用户是否可用：启用，且是本人的或已公开的
     *
     * @param knowledge 知识库
     * @param userId    用户编号
     * @return 是否可用
     */
    private static boolean isKnowledgeUsable(AiKnowledgeDO knowledge, Long userId) {
        return AiCommonUtils.isResourceUsable(knowledge.getStatus(), knowledge.getPublicStatus(), knowledge.getUserId(), userId);
    }

}
