package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeUpdateSearchConfigReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeSearchIndexStatusEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.elasticsearch.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeServiceImpl} 的单元测试：配置归一化与校验、归属权限、公开前提、可用范围、删除级联、保存检索配置
 *
 * @author 芋道源码
 */
@Import(AiKnowledgeServiceImpl.class)
public class AiKnowledgeServiceImplTest extends BaseDbUnitTest {

    private static final Long OWNER_ID = 100L;
    private static final Long OTHER_ID = 200L;
    private static final Long EMBEDDING_MODEL_ID = 1L;
    private static final Long EMBEDDING_MODEL_ID_2 = 11L;
    private static final Long RERANK_MODEL_ID = 2L;
    private static final Long OCR_MODEL_ID = 3L;
    private static final Long CHAT_MODEL_ID = 4L;

    @Resource
    private AiKnowledgeServiceImpl knowledgeService;
    @MockitoSpyBean // 真实读写 H2，同时模拟第二次更新失败
    private AiKnowledgeMapper knowledgeMapper;

    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiKnowledgeIndexService indexService;
    @MockitoBean
    private AiKnowledgeDocumentService documentService;
    @MockitoBean
    private AiKnowledgeKeywordIndexer keywordIndexer;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private AiAgentService agentService;

    @BeforeEach
    public void setUp() {
        mockModel(EMBEDDING_MODEL_ID, AiModelTypeEnum.EMBEDDING, "embedding-1");
        mockModel(EMBEDDING_MODEL_ID_2, AiModelTypeEnum.EMBEDDING, "embedding-2");
        mockModel(RERANK_MODEL_ID, AiModelTypeEnum.RERANK, "gte-rerank");
        mockModel(OCR_MODEL_ID, AiModelTypeEnum.OCR, "qwen-ocr");
        mockModel(CHAT_MODEL_ID, AiModelTypeEnum.CHAT, "gpt");
    }

    private void mockModel(Long id, AiModelTypeEnum type, String model) {
        when(modelService.validateModel(id)).thenReturn(AiModelDO.builder().id(id).type(type.getType()).model(model).build());
    }

    private static AiKnowledgeSaveReqVO buildSaveReqVO() {
        AiKnowledgeSaveReqVO.SearchConfig searchConfig = new AiKnowledgeSaveReqVO.SearchConfig();
        searchConfig.setTopK(5);
        return new AiKnowledgeSaveReqVO().setName("知识库").setDescription("描述").setEmbeddingModelId(EMBEDDING_MODEL_ID)
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.VECTOR.getValue())
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setSearchConfig(searchConfig);
    }

    private AiKnowledgeDO insertKnowledge(Long userId, boolean publicStatus, Integer status) {
        AiKnowledgeDO knowledge = new AiKnowledgeDO().setName("库-" + userId).setUserId(userId).setPublicStatus(publicStatus)
                .setStatus(status).setEmbeddingModelId(EMBEDDING_MODEL_ID).setRetrievalMode("VECTOR").setSearchIndexStatus(0)
                .setSearchConfig(new AiKnowledgeDO.SearchConfig().setTopK(3));
        knowledgeMapper.insert(knowledge);
        return knowledge;
    }

    /**
     * 在独立的新事务里查询知识库：只能读到已提交的数据
     */
    private AiKnowledgeDO getCommittedKnowledge(Long id) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transactionTemplate.execute(status -> knowledgeMapper.selectById(id));
    }

    @Test
    public void testCreateKnowledgeMy_fillsDefaults() {
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);

        AiKnowledgeDO knowledge = knowledgeMapper.selectById(id);
        assertEquals(OWNER_ID, knowledge.getUserId());
        assertFalse(knowledge.getPublicStatus()); // 新库默认私有
        assertEquals(0, knowledge.getSearchIndexStatus());
        assertNull(knowledge.getRerankModelId());
        assertNull(knowledge.getRerankModel());
        // 检索配置缺省值补全
        AiKnowledgeDO.SearchConfig search = knowledge.getSearchConfig();
        assertEquals(5, search.getTopK());
        assertEquals(0D, search.getSimilarityThreshold());
        assertEquals(0, search.getNeighborChunkCount());
        assertEquals(AiKnowledgeFusionStrategyEnum.RRF.getValue(), search.getFusionStrategy());
        assertEquals(60, search.getRrfK());
        assertEquals(0.5D, search.getDenseWeight());
        assertNull(search.getRecallCandidateCount());
        // 解析配置：默认内置，内置不支持扫描页 OCR 与表格结构识别；提取图片缺省开，图片 OCR 缺省关
        AiKnowledgeDO.ParseConfig parse = knowledge.getParseConfig();
        assertEquals(AiKnowledgeParseEngineEnum.BUILTIN.getValue(), parse.getEngine());
        assertFalse(parse.getOcrEnabled());
        assertFalse(parse.getTableStructureEnabled());
        assertTrue(parse.getImageExtractEnabled());
        assertFalse(parse.getImageOcrEnabled());
        // 去重配置：按内容 + 拒绝
        assertEquals(AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue(), knowledge.getDedupConfig().getStrategy());
        assertEquals(AiKnowledgeDedupActionEnum.REJECT.getValue(), knowledge.getDedupConfig().getAction());
    }

    @Test
    public void testCreateKnowledgeMy_doclingDefaultsAndRerankSnapshot() {
        AiKnowledgeSaveReqVO.ParseConfig parseConfig = new AiKnowledgeSaveReqVO.ParseConfig();
        parseConfig.setEngine(AiKnowledgeParseEngineEnum.DOCLING.getValue());
        AiKnowledgeSaveReqVO reqVO = buildSaveReqVO().setParseConfig(parseConfig).setRerankModelId(RERANK_MODEL_ID);

        AiKnowledgeDO knowledge = knowledgeMapper.selectById(knowledgeService.createKnowledgeMy(reqVO, OWNER_ID));

        assertTrue(knowledge.getParseConfig().getOcrEnabled()); // Docling 缺省 true
        assertTrue(knowledge.getParseConfig().getTableStructureEnabled());
        assertEquals(RERANK_MODEL_ID, knowledge.getRerankModelId());
        assertEquals("gte-rerank", knowledge.getRerankModel()); // 标识快照与 ID 同次写入
    }

    @Test
    public void testSaveKnowledgeMy_doclingWithoutStatusCheck() {
        AiKnowledgeSaveReqVO.ParseConfig docling = new AiKnowledgeSaveReqVO.ParseConfig();
        docling.setEngine(AiKnowledgeParseEngineEnum.DOCLING.getValue());

        // 保存不读取 Docling 运行状态：新建、从内置切到 Docling 都可以保存，未启用、不可用在解析时报错
        Long doclingId = knowledgeService.createKnowledgeMy(buildSaveReqVO().setParseConfig(docling), OWNER_ID);
        assertEquals(AiKnowledgeParseEngineEnum.DOCLING.getValue(), knowledgeMapper.selectById(doclingId).getParseConfig().getEngine());
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id).setParseConfig(docling), OWNER_ID);
        assertEquals(AiKnowledgeParseEngineEnum.DOCLING.getValue(), knowledgeMapper.selectById(id).getParseConfig().getEngine());

        // 也可切回内置
        AiKnowledgeSaveReqVO.ParseConfig builtin = new AiKnowledgeSaveReqVO.ParseConfig();
        builtin.setEngine(AiKnowledgeParseEngineEnum.BUILTIN.getValue());
        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id).setParseConfig(builtin), OWNER_ID);
        assertEquals(AiKnowledgeParseEngineEnum.BUILTIN.getValue(), knowledgeMapper.selectById(id).getParseConfig().getEngine());
    }

    @Test
    public void testCreateKnowledgeMy_modelTypeValidation() {
        // 向量模型必须是向量类型
        assertServiceException(() -> knowledgeService.createKnowledgeMy(buildSaveReqVO().setEmbeddingModelId(CHAT_MODEL_ID), OWNER_ID),
                KNOWLEDGE_EMBEDDING_MODEL_INVALID);
        // 重排模型必须是重排类型
        assertServiceException(() -> knowledgeService.createKnowledgeMy(buildSaveReqVO().setRerankModelId(CHAT_MODEL_ID), OWNER_ID),
                KNOWLEDGE_RERANK_MODEL_INVALID);
    }

    @Test
    public void testCreateKnowledgeMy_imageOcrRequiresOcrModel() {
        AiKnowledgeSaveReqVO.ParseConfig parseConfig = new AiKnowledgeSaveReqVO.ParseConfig();
        parseConfig.setImageOcrEnabled(true);
        // 没有选模型
        assertServiceException(() -> knowledgeService.createKnowledgeMy(buildSaveReqVO().setParseConfig(parseConfig), OWNER_ID),
                KNOWLEDGE_OCR_MODEL_INVALID);
        // 模型类型不对
        assertServiceException(() -> knowledgeService.createKnowledgeMy(
                buildSaveReqVO().setParseConfig(parseConfig).setOcrModelId(CHAT_MODEL_ID), OWNER_ID), KNOWLEDGE_OCR_MODEL_INVALID);
        // 正确
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO().setParseConfig(parseConfig).setOcrModelId(OCR_MODEL_ID), OWNER_ID);
        assertEquals(OCR_MODEL_ID, knowledgeMapper.selectById(id).getOcrModelId());
        // 关闭“提取图片”：不调用 OCR，模型选择保留、不校验
        AiKnowledgeSaveReqVO.ParseConfig noExtract = new AiKnowledgeSaveReqVO.ParseConfig();
        noExtract.setImageExtractEnabled(false);
        noExtract.setImageOcrEnabled(true);
        assertNotNull(knowledgeService.createKnowledgeMy(buildSaveReqVO().setParseConfig(noExtract), OWNER_ID));
    }

    @Test
    public void testCreateKnowledgeMy_searchConfigValidation() {
        AiKnowledgeSaveReqVO noTopK = buildSaveReqVO();
        noTopK.getSearchConfig().setTopK(null);
        assertServiceException(() -> knowledgeService.createKnowledgeMy(noTopK, OWNER_ID), KNOWLEDGE_SEARCH_CONFIG_INVALID, "topK 不能为空");

        AiKnowledgeSaveReqVO smallRecall = buildSaveReqVO();
        smallRecall.getSearchConfig().setRecallCandidateCount(3);
        assertServiceException(() -> knowledgeService.createKnowledgeMy(smallRecall, OWNER_ID),
                KNOWLEDGE_SEARCH_CONFIG_INVALID, "召回候选数不能小于 topK");

        AiKnowledgeSaveReqVO smallRerank = buildSaveReqVO();
        smallRerank.getSearchConfig().setRerankCandidateCount(2);
        assertServiceException(() -> knowledgeService.createKnowledgeMy(smallRerank, OWNER_ID),
                KNOWLEDGE_SEARCH_CONFIG_INVALID, "重排候选数不能小于 topK");
    }

    @Test
    public void testUpdateKnowledgeMy_onlyOwner_keepsUserAndPublic() {
        AiKnowledgeDO knowledge = insertKnowledge(OWNER_ID, true, 0);

        // 他人不能改
        assertServiceException(() -> knowledgeService.updateKnowledgeMy(
                buildSaveReqVO().setId(knowledge.getId()), OTHER_ID), KNOWLEDGE_NOT_OWNER);

        // 公开后本人仍可编辑；不会改变所有者与公开状态
        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(knowledge.getId()).setName("新名称").setDescription(null), OWNER_ID);
        AiKnowledgeDO updated = knowledgeMapper.selectById(knowledge.getId());
        assertEquals("新名称", updated.getName());
        assertNull(updated.getDescription()); // 允许置空的字段显式清空
        assertEquals(OWNER_ID, updated.getUserId());
        assertTrue(updated.getPublicStatus());
    }

    @Test
    public void testUpdateKnowledgeMy_cancelRerankClearsBothColumns() {
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO().setRerankModelId(RERANK_MODEL_ID), OWNER_ID);
        assertEquals("gte-rerank", knowledgeMapper.selectById(id).getRerankModel());

        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id).setRerankModelId(null), OWNER_ID);

        AiKnowledgeDO updated = knowledgeMapper.selectById(id);
        assertNull(updated.getRerankModelId());
        assertNull(updated.getRerankModel());
    }

    @Test
    public void testUpdateKnowledgeMy_embeddingModelChangedTriggersReindex() {
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);

        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id).setEmbeddingModelId(EMBEDDING_MODEL_ID_2), OWNER_ID);

        verify(indexService).reindexKnowledgeChunkByKnowledgeIdAsync(id, EMBEDDING_MODEL_ID);
    }

    @Test
    public void testUpdateKnowledgeMy_retrievalModeToKeywordRebuildsKeywordIndex() {
        when(keywordIndexer.isAvailable()).thenReturn(true);
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);

        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id)
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue()), OWNER_ID);

        verify(indexService).rebuildKnowledgeKeywordIndexAsync(id);
        verify(indexService, never()).reindexKnowledgeChunkByKnowledgeIdAsync(any(), any());
    }

    @Test
    public void testUpdateKnowledgeMy_reindexAfterCommit() {
        // mock 数据
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        // mock 方法（触发重建时，记录已提交的向量模型）
        List<Long> committedModelIds = new ArrayList<>();
        doAnswer(invocation -> committedModelIds.add(getCommittedKnowledge(id).getEmbeddingModelId()))
                .when(indexService).reindexKnowledgeChunkByKnowledgeIdAsync(id, EMBEDDING_MODEL_ID);

        // 调用
        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id).setEmbeddingModelId(EMBEDDING_MODEL_ID_2), OWNER_ID);
        // 断言：只触发一次，且触发时新的向量模型已提交
        assertEquals(Collections.singletonList(EMBEDDING_MODEL_ID_2), committedModelIds);
    }

    @Test
    public void testUpdateKnowledgeMy_rebuildKeywordIndexAfterCommit() {
        // mock 数据
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        // mock 方法（触发重建时，记录已提交的检索模式）
        List<String> committedModes = new ArrayList<>();
        doAnswer(invocation -> committedModes.add(getCommittedKnowledge(id).getRetrievalMode()))
                .when(indexService).rebuildKnowledgeKeywordIndexAsync(id);

        // 调用
        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id)
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue()), OWNER_ID);
        // 断言：只触发一次，且触发时新的检索模式已提交
        assertEquals(Collections.singletonList(AiKnowledgeRetrievalModeEnum.HYBRID.getValue()), committedModes);
    }

    @Test
    public void testUpdateKnowledgeMy_outerTransactionRollback() {
        // mock 数据：分别用于更换向量模型、切换检索模式
        Long embeddingId = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        Long keywordId = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);

        // 调用：两次更新都成功，之后调用方的事务回滚
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(embeddingId)
                    .setEmbeddingModelId(EMBEDDING_MODEL_ID_2), OWNER_ID);
            knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(keywordId)
                    .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue()), OWNER_ID);
            status.setRollbackOnly();
        });
        // 断言：配置恢复原状，两种重建都不触发
        assertEquals(EMBEDDING_MODEL_ID, knowledgeMapper.selectById(embeddingId).getEmbeddingModelId());
        assertEquals(AiKnowledgeRetrievalModeEnum.VECTOR.getValue(), knowledgeMapper.selectById(keywordId).getRetrievalMode());
        verifyNoInteractions(indexService);
    }

    @Test
    public void testUpdateKnowledgeMy_updateNullableFieldsFail() {
        // mock 数据
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        // mock 方法（第二次更新失败）
        doThrow(new IllegalStateException("更新可空字段失败")).when(knowledgeMapper).updateNullableFields(any());

        // 调用，并断言异常
        assertThrows(IllegalStateException.class, () -> knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id)
                .setName("新名称").setEmbeddingModelId(EMBEDDING_MODEL_ID_2), OWNER_ID));
        // 断言：第一次更新已执行并回滚，不触发重建
        verify(knowledgeMapper).updateById(any(AiKnowledgeDO.class));
        AiKnowledgeDO knowledge = knowledgeMapper.selectById(id);
        assertEquals("知识库", knowledge.getName());
        assertEquals(EMBEDDING_MODEL_ID, knowledge.getEmbeddingModelId());
        verifyNoInteractions(indexService);
    }

    @Test
    public void testRebuildKnowledgeIndexMy_keywordOnly_buildingThenRebuild() {
        when(keywordIndexer.isAvailable()).thenReturn(true);
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO()
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue()), OWNER_ID);

        knowledgeService.rebuildKnowledgeIndexMy(id, OWNER_ID);

        AiKnowledgeDO knowledge = knowledgeMapper.selectById(id);
        assertEquals(AiKnowledgeSearchIndexStatusEnum.BUILDING.getValue(), knowledge.getSearchIndexStatus());
        verify(indexService).rebuildKnowledgeKeywordIndexAsync(id);
        verify(indexService, never()).reindexKnowledgeChunkByKnowledgeIdAsync(any(), any()); // 只重建全文索引，不重写向量
    }

    @Test
    public void testRebuildKnowledgeIndexMy_alreadyRebuilding_rejectedWithoutTouchingStatus() {
        when(keywordIndexer.isAvailable()).thenReturn(true);
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO()
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue()), OWNER_ID);
        when(keywordIndexer.isRebuilding(id)).thenReturn(true);

        assertServiceException(() -> knowledgeService.rebuildKnowledgeIndexMy(id, OWNER_ID), KNOWLEDGE_KEYWORD_INDEX_REBUILDING);
        assertEquals(AiKnowledgeSearchIndexStatusEnum.NOT_BUILT.getValue(), knowledgeMapper.selectById(id).getSearchIndexStatus());
        verify(indexService, never()).rebuildKnowledgeKeywordIndexAsync(any());
    }

    @Test
    public void testRebuildKnowledgeIndexMy_unavailableOrVectorMode_rejected() {
        Long vectorId = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        assertServiceException(() -> knowledgeService.rebuildKnowledgeIndexMy(vectorId, OWNER_ID),
                KNOWLEDGE_SEARCH_CONFIG_INVALID, "向量检索模式不使用全文索引");

        when(keywordIndexer.isAvailable()).thenReturn(false);
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO()
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.KEYWORD.getValue()), OWNER_ID);
        assertServiceException(() -> knowledgeService.rebuildKnowledgeIndexMy(id, OWNER_ID), KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        // 不可用时不进入“构建中”，也不触发重建
        assertEquals(AiKnowledgeSearchIndexStatusEnum.NOT_BUILT.getValue(), knowledgeMapper.selectById(id).getSearchIndexStatus());
        verify(indexService, never()).rebuildKnowledgeKeywordIndexAsync(any());
    }

    @Test
    public void testUpdateKnowledgeMy_unchangedModelNoReindex() {
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        knowledgeService.updateKnowledgeMy(buildSaveReqVO().setId(id).setName("x"), OWNER_ID);
        verify(indexService, never()).reindexKnowledgeChunkByKnowledgeIdAsync(any(), any());
        verify(indexService, never()).rebuildKnowledgeKeywordIndexAsync(any());
    }

    @Test
    public void testUpdateKnowledgeSearchConfigMy_mergesFieldByField() {
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO().setRerankModelId(RERANK_MODEL_ID), OWNER_ID);
        AiKnowledgeSaveReqVO.SearchConfig override = new AiKnowledgeSaveReqVO.SearchConfig();
        override.setTopK(8);
        override.setNeighborChunkCount(2);

        // rerankModelId 为空：关闭重排
        knowledgeService.updateKnowledgeSearchConfigMy(new AiKnowledgeUpdateSearchConfigReqVO().setId(id)
                .setSearchConfig(override).setRerankModelId(null), OWNER_ID);

        AiKnowledgeDO knowledge = knowledgeMapper.selectById(id);
        assertEquals(8, knowledge.getSearchConfig().getTopK());
        assertEquals(2, knowledge.getSearchConfig().getNeighborChunkCount());
        assertEquals(60, knowledge.getSearchConfig().getRrfK()); // 未传的字段沿用库配置
        assertNull(knowledge.getRerankModelId());
        assertNull(knowledge.getRerankModel());
        // 其他字段不受影响
        assertEquals("知识库", knowledge.getName());
        assertEquals("描述", knowledge.getDescription());
    }

    @Test
    public void testUpdateKnowledgeSearchConfigMy_onlyOwnerAndValidated() {
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO(), OWNER_ID);
        AiKnowledgeSaveReqVO.SearchConfig override = new AiKnowledgeSaveReqVO.SearchConfig();
        override.setRerankCandidateCount(2); // 小于 topK 5
        assertServiceException(() -> knowledgeService.updateKnowledgeSearchConfigMy(
                new AiKnowledgeUpdateSearchConfigReqVO().setId(id).setSearchConfig(new AiKnowledgeSaveReqVO.SearchConfig()), OTHER_ID),
                KNOWLEDGE_NOT_OWNER);
        assertServiceException(() -> knowledgeService.updateKnowledgeSearchConfigMy(
                new AiKnowledgeUpdateSearchConfigReqVO().setId(id).setSearchConfig(override), OWNER_ID),
                KNOWLEDGE_SEARCH_CONFIG_INVALID, "重排候选数不能小于 topK");
    }

    @Test
    public void testUpdateKnowledgeSearchConfigMy_updateNullableFieldsFail() {
        // mock 数据
        Long id = knowledgeService.createKnowledgeMy(buildSaveReqVO().setRerankModelId(RERANK_MODEL_ID), OWNER_ID);
        // 准备参数
        AiKnowledgeSaveReqVO.SearchConfig override = new AiKnowledgeSaveReqVO.SearchConfig();
        override.setTopK(8);
        AiKnowledgeUpdateSearchConfigReqVO reqVO = new AiKnowledgeUpdateSearchConfigReqVO().setId(id)
                .setSearchConfig(override).setRerankModelId(null);
        // mock 方法（第二次更新失败）
        doThrow(new IllegalStateException("更新可空字段失败")).when(knowledgeMapper).updateNullableFields(any());

        // 调用，并断言异常
        assertThrows(IllegalStateException.class, () -> knowledgeService.updateKnowledgeSearchConfigMy(reqVO, OWNER_ID));
        // 断言：第一次更新已执行并回滚，检索配置与重排模型都是旧值
        verify(knowledgeMapper).updateById(any(AiKnowledgeDO.class));
        AiKnowledgeDO knowledge = knowledgeMapper.selectById(id);
        assertEquals(5, knowledge.getSearchConfig().getTopK());
        assertEquals(RERANK_MODEL_ID, knowledge.getRerankModelId());
        assertEquals("gte-rerank", knowledge.getRerankModel());
    }

    @Test
    public void testDeleteKnowledgeMy_cascades() {
        AiKnowledgeDO knowledge = insertKnowledge(OWNER_ID, false, 0);
        when(agentService.getAgentListByKnowledgeIds(ImmutableSet.of(knowledge.getId()))).thenReturn(Collections.emptyList());

        knowledgeService.deleteKnowledgeMy(knowledge.getId(), OWNER_ID);

        assertNull(knowledgeMapper.selectById(knowledge.getId()));
        verify(documentService).deleteKnowledgeDocumentListByKnowledgeId(knowledge.getId());
        verify(keywordIndexer).deleteKnowledge(knowledge.getId());
        verify(documentImageService).deleteKnowledgeDocumentImageListByKnowledgeId(knowledge.getId());
    }

    @Test
    public void testDeleteKnowledgeMy_usedByAgentOrNotOwner() {
        AiKnowledgeDO knowledge = insertKnowledge(OWNER_ID, false, 0);
        when(agentService.getAgentListByKnowledgeIds(ImmutableSet.of(knowledge.getId()))).thenReturn(Collections.singletonList(AiAgentDO.builder().id(1L).build()));

        assertServiceException(() -> knowledgeService.deleteKnowledgeMy(knowledge.getId(), OWNER_ID), KNOWLEDGE_USED_BY_AGENT);
        assertServiceException(() -> knowledgeService.deleteKnowledgeMy(knowledge.getId(), OTHER_ID), KNOWLEDGE_NOT_OWNER);
        assertNotNull(knowledgeMapper.selectById(knowledge.getId()));
    }

    @Test
    public void testValidateKnowledgeReadable() {
        AiKnowledgeDO privateOne = insertKnowledge(OWNER_ID, false, 0);
        AiKnowledgeDO publicOne = insertKnowledge(OWNER_ID, true, 0);

        assertNotNull(knowledgeService.validateKnowledgeReadable(privateOne.getId(), OWNER_ID, false)); // 本人
        assertNotNull(knowledgeService.validateKnowledgeReadable(publicOne.getId(), OTHER_ID, false)); // 公开
        assertNotNull(knowledgeService.validateKnowledgeReadable(privateOne.getId(), OTHER_ID, true)); // 管理员
        assertServiceException(() -> knowledgeService.validateKnowledgeReadable(privateOne.getId(), OTHER_ID, false), KNOWLEDGE_NOT_OWNER);
        // 空用户不拥有任何知识库，只能读公开的
        assertServiceException(() -> knowledgeService.validateKnowledgeReadable(privateOne.getId(), null, false), KNOWLEDGE_NOT_OWNER);
        assertNotNull(knowledgeService.validateKnowledgeReadable(publicOne.getId(), null, false));
    }

    @Test
    public void testValidateKnowledgeReadable_disabledPublicOnlyOwnerOrConsole() {
        AiKnowledgeDO disabledPublic = insertKnowledge(OWNER_ID, true, CommonStatusEnum.DISABLE.getStatus());

        // 停用后，即使仍处于公开状态，他人也不可读
        assertServiceException(() -> knowledgeService.validateKnowledgeReadable(disabledPublic.getId(), OTHER_ID, false),
                KNOWLEDGE_NOT_OWNER);
        // 本人、管理员仍可读
        assertNotNull(knowledgeService.validateKnowledgeReadable(disabledPublic.getId(), OWNER_ID, false));
        assertNotNull(knowledgeService.validateKnowledgeReadable(disabledPublic.getId(), OTHER_ID, true));
    }

    @Test
    public void testValidateKnowledgeOwned_publicKnowledgeNotEditableByOthers() {
        AiKnowledgeDO publicOne = insertKnowledge(OWNER_ID, true, 0);

        assertNotNull(knowledgeService.validateKnowledgeOwned(publicOne.getId(), OWNER_ID));
        // 公开库：他人只能用于检索，不能操作文档、分段、召回测试
        assertServiceException(() -> knowledgeService.validateKnowledgeOwned(publicOne.getId(), OTHER_ID), KNOWLEDGE_NOT_OWNER);
        assertServiceException(() -> knowledgeService.validateKnowledgeOwned(publicOne.getId(), null), KNOWLEDGE_NOT_OWNER);
        assertServiceException(() -> knowledgeService.validateKnowledgeOwned(9999L, OWNER_ID), KNOWLEDGE_NOT_EXISTS);
    }

    @Test
    public void testUpdateKnowledgePublicStatus_requiresEnabledAndCompletedDocument() {
        AiKnowledgeDO enabled = insertKnowledge(OWNER_ID, false, 0);
        AiKnowledgeDO disabled = insertKnowledge(OWNER_ID, false, 1);

        // 没有处理完成的文档
        when(documentService.getKnowledgeDocumentCountByCompleted(enabled.getId())).thenReturn(0L);
        assertServiceException(() -> knowledgeService.updateKnowledgePublicStatus(enabled.getId(), true),
                KNOWLEDGE_PUBLIC_NEED_COMPLETED_DOCUMENT);
        // 未启用
        when(documentService.getKnowledgeDocumentCountByCompleted(disabled.getId())).thenReturn(3L);
        assertServiceException(() -> knowledgeService.updateKnowledgePublicStatus(disabled.getId(), true),
                KNOWLEDGE_PUBLIC_NEED_COMPLETED_DOCUMENT);
        // 满足前提
        when(documentService.getKnowledgeDocumentCountByCompleted(enabled.getId())).thenReturn(2L);
        knowledgeService.updateKnowledgePublicStatus(enabled.getId(), true);
        assertTrue(knowledgeMapper.selectById(enabled.getId()).getPublicStatus());
        // 下架不受前提限制
        when(documentService.getKnowledgeDocumentCountByCompleted(enabled.getId())).thenReturn(0L);
        knowledgeService.updateKnowledgePublicStatus(enabled.getId(), false);
        assertFalse(knowledgeMapper.selectById(enabled.getId()).getPublicStatus());
    }

    @Test
    public void testGetUsableKnowledgeList() {
        AiKnowledgeDO mine = insertKnowledge(OWNER_ID, false, 0);
        AiKnowledgeDO minePrivateDisabled = insertKnowledge(OWNER_ID, false, 1);
        AiKnowledgeDO othersPublic = insertKnowledge(OTHER_ID, true, 0);
        AiKnowledgeDO othersPublicDisabled = insertKnowledge(OTHER_ID, true, 1);
        AiKnowledgeDO othersPrivate = insertKnowledge(OTHER_ID, false, 0);

        List<Long> ids = knowledgeService.getUsableKnowledgeList(OWNER_ID).stream().map(AiKnowledgeDO::getId).collect(Collectors.toList());
        assertEquals(ImmutableSet.of(mine.getId(), othersPublic.getId()), ImmutableSet.copyOf(ids));
        // 管理后台（userId 为空）：只返回已公开的
        assertEquals(ImmutableList.of(othersPublic.getId()), knowledgeService.getUsableKnowledgeList((Long) null).stream()
                .map(AiKnowledgeDO::getId).collect(Collectors.toList()));

        // 运行时按会话用户复查：Agent 绑定了他人私有库、停用库，都不可用
        List<AiKnowledgeDO> usable = knowledgeService.getUsableKnowledgeList(
                ImmutableList.of(mine.getId(), minePrivateDisabled.getId(), othersPublic.getId(), othersPublicDisabled.getId(), othersPrivate.getId()),
                OWNER_ID);
        assertEquals(ImmutableSet.of(mine.getId(), othersPublic.getId()), ImmutableSet.copyOf(usable.stream().map(AiKnowledgeDO::getId).collect(Collectors.toList())));
    }

    @Test
    public void testGetUsableKnowledgeList_agentBound() {
        AiKnowledgeDO mine = insertKnowledge(OWNER_ID, false, 0);
        AiKnowledgeDO othersPrivate = insertKnowledge(OTHER_ID, false, 0);
        AiAgentDO agent = AiAgentDO.builder().userId(OWNER_ID).knowledgeBaseIds(ImmutableList.of(mine.getId(), othersPrivate.getId())).build();

        List<AiKnowledgeDO> list = knowledgeService.getUsableKnowledgeList(agent);

        assertEquals(1, list.size());
        assertEquals(mine.getId(), list.get(0).getId());
    }

    @Test
    public void testValidateKnowledgeListUsable() {
        AiKnowledgeDO othersPrivate = insertKnowledge(OTHER_ID, false, 0);
        assertServiceException(() -> knowledgeService.validateKnowledgeListUsable(ImmutableList.of(othersPrivate.getId()), OWNER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", othersPrivate.getName());
        // 空用户不拥有私有知识库
        assertServiceException(() -> knowledgeService.validateKnowledgeListUsable(ImmutableList.of(othersPrivate.getId()), null),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", othersPrivate.getName());
    }

    @Test
    public void testValidateKnowledgeListPublic() {
        AiKnowledgeDO mine = insertKnowledge(OWNER_ID, false, 0);
        AiKnowledgeDO publicOne = insertKnowledge(OTHER_ID, true, 0);
        AiKnowledgeDO disabledPublic = insertKnowledge(OTHER_ID, true, CommonStatusEnum.DISABLE.getStatus());

        // 启用且公开：通过
        knowledgeService.validateKnowledgeListPublic(ImmutableList.of(publicOne.getId()));
        // 本人私有、公开但停用、不存在：拒绝
        assertServiceException(() -> knowledgeService.validateKnowledgeListPublic(ImmutableList.of(mine.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", mine.getName());
        assertServiceException(() -> knowledgeService.validateKnowledgeListPublic(ImmutableList.of(disabledPublic.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", disabledPublic.getName());
        assertServiceException(() -> knowledgeService.validateKnowledgeListPublic(ImmutableList.of(-1L)),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", -1L);
        // 本人私有知识库仍可被本人的私有 Agent 绑定
        knowledgeService.validateKnowledgeListUsable(ImmutableList.of(mine.getId()), OWNER_ID);
    }

    @Test
    public void testGetKnowledgePage_filters() {
        insertKnowledge(OWNER_ID, false, 0);
        AiKnowledgeDO ownerPublic = insertKnowledge(OWNER_ID, true, 0);
        AiKnowledgeDO otherPublic = insertKnowledge(OTHER_ID, true, 0);

        AiKnowledgePageReqVO my = new AiKnowledgePageReqVO();
        my.setUserId(OWNER_ID);
        assertEquals(2, knowledgeService.getKnowledgePage(my).getTotal());

        AiKnowledgePageReqVO market = new AiKnowledgePageReqVO();
        market.setPublicStatus(true);
        market.setStatus(0);
        PageResult<AiKnowledgeDO> marketPage = knowledgeService.getKnowledgePage(market);
        assertEquals(2, marketPage.getTotal());
        assertEquals(2, marketPage.getList().size());
        assertEquals(ImmutableSet.of(ownerPublic.getId(), otherPublic.getId()),
                ImmutableSet.copyOf(marketPage.getList().stream().map(AiKnowledgeDO::getId).collect(Collectors.toList())));
    }

}
