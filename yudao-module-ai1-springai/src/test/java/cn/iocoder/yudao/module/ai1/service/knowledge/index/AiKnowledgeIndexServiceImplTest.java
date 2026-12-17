package cn.iocoder.yudao.module.ai1.service.knowledge.index;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSplitReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDoclingFailureTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentImageService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeChunkSplitRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDoclingStatusRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeImageChunkRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.elasticsearch.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.AiKnowledgeParseCache;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter.AiKnowledgeSmartChunkSplitter;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.document.Document;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeIndexServiceImpl} 的单元测试：
 * 1. 文档处理：状态流转、耗时、失败消息、重试、仅重切、覆盖导入、分段预览与智能分段次数估算
 * 2. 分段索引：向量与全文索引的写入、删除，全文检索不可用时新建与更新的不同处理
 * 3. 知识库索引：更换向量模型后的重新索引、全文索引重建
 * 解析（下载、内置解析、Docling）与 Docling 状态见 {@link ParseTest}
 *
 * @author 芋道源码
 */
@Import({AiKnowledgeIndexServiceImpl.class, YudaoAiProperties.class})
public class AiKnowledgeIndexServiceImplTest extends BaseDbUnitTest {

    /**
     * 解析用例（ParseTest）使用的图片字节：JDK 8 的内部类不能声明非常量的静态字段
     */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};

    @Resource
    private AiKnowledgeIndexServiceImpl indexService;
    @Resource
    private AiKnowledgeMapper knowledgeMapper;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;
    @Resource
    private AiKnowledgeChunkMapper chunkMapper;

    @MockitoBean
    private AiKnowledgeService knowledgeService;
    @MockitoBean
    private AiKnowledgeParseCache parseCache;
    @MockitoBean
    private AiKnowledgeChunkSplitter chunkSplitter;
    @MockitoBean
    private AiKnowledgeChunkService chunkService;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private AiKnowledgeDocumentService documentService;
    @MockitoBean
    private TokenCountEstimator tokenCountEstimator;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiKnowledgeKeywordIndexer keywordIndexer;

    private final VectorStore vectorStore = mock(VectorStore.class);
    private AiKnowledgeDO knowledge;
    private final AtomicLong chunkIdSeq = new AtomicLong(100);

    @BeforeEach
    public void setUp() {
        knowledge = new AiKnowledgeDO().setName("库").setUserId(1L).setPublicStatus(false).setStatus(0)
                .setEmbeddingModelId(1L).setRetrievalMode("VECTOR").setSearchIndexStatus(0);
        knowledgeMapper.insert(knowledge);
        when(tokenCountEstimator.estimate(anyString0())).thenReturn(10);
        when(modelService.getOrCreateVectorStore(eq(1L), any())).thenReturn(vectorStore);
        // 创建分段：按内容生成带编号的分段
        when(chunkService.createKnowledgeChunkList(any(), anyList(), any())).thenAnswer(invocation -> {
            AiKnowledgeDocumentDO document = invocation.getArgument(0);
            List<String> contents = invocation.getArgument(1);
            Integer source = invocation.getArgument(2);
            List<AiKnowledgeChunkDO> chunks = new ArrayList<>();
            for (String content : contents) {
                chunks.add(new AiKnowledgeChunkDO().setId(chunkIdSeq.incrementAndGet()).setKnowledgeId(document.getKnowledgeId())
                        .setDocumentId(document.getId()).setContent(content).setSource(source).setStatus(0));
            }
            return chunks;
        });
        when(chunkSplitter.split(any(), any())).thenAnswer(invocation -> {
            String content = invocation.getArgument(1);
            return new AiKnowledgeChunkSplitRespBO().setChunks(ImmutableList.copyOf(content.split("\n"))).setOverlapTokens(50)
                    .setSplitter("semantic");
        });
        when(documentImageService.saveKnowledgeDocumentImageList(any(), any(), any())).thenReturn(new ArrayList<>());
    }

    private static String anyString0() {
        return org.mockito.ArgumentMatchers.anyString();
    }

    private AiKnowledgeDocumentDO insertDocument(String content, Integer processStatus, AiKnowledgeDocumentDO.ProcessMetadata metadata) {
        AiKnowledgeDocumentDO document = new AiKnowledgeDocumentDO().setKnowledgeId(knowledge.getId()).setName("a.pdf")
                .setUrl("https://x/a.pdf").setContent(content).setContentLength(0).setTokens(0).setRetrievalCount(0)
                .setChunkCount(0).setImageCount(0).setProcessStatus(processStatus).setChunkStrategy(1).setChunkMaxTokens(800)
                .setSource(10).setProcessMetadata(metadata);
        documentMapper.insert(document);
        return document;
    }

    private static AiKnowledgeDocumentParseRespBO parseResult(String content) {
        return new AiKnowledgeDocumentParseRespBO().setContent(content).setMdContent("# " + content).setPageCount(2)
                .setElementCount(5).setTableCount(1).setParseSnapshot(ImmutableMap.of("engine", 1))
                .setEngineMetadata(ImmutableMap.of("k", "v"));
    }

    // ========== 成功 ==========

    @Test
    public void testProcessKnowledgeDocument_fullSuccess() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(parseResult("第一段\n第二段"));
        AiKnowledgeDocumentImageDO image = new AiKnowledgeDocumentImageDO().setId(7L);
        when(documentImageService.saveKnowledgeDocumentImageList(any(), any(), any())).thenReturn(new ArrayList<>(ImmutableList.of(image)));
        when(documentImageService.buildKnowledgeDocumentImageChunkList(any(), any())).thenReturn(ImmutableList.of(
                new AiKnowledgeImageChunkRespBO().setImageId(7L).setContent("图 1 流程图")));

        indexService.processKnowledgeDocument(document.getId(), true);

        AiKnowledgeDocumentDO done = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), done.getProcessStatus());
        assertEquals("", done.getProcessErrorMessage());
        assertNotNull(done.getProcessDuration());
        // 解析结果落库
        assertEquals("第一段\n第二段", done.getContent());
        assertEquals(7, done.getContentLength());
        assertEquals(10, done.getTokens());
        assertEquals(64, done.getContentHash().length());
        assertEquals("# 第一段\n第二段", done.getMdContent());
        assertEquals(2, done.getPageCount());
        assertEquals(5, done.getElementCount());
        assertEquals(1, done.getTableCount());
        assertEquals(1, done.getImageCount());
        // metadata：parseSnapshot + engineMetadata + 分段快照；实际生效的重叠回写
        assertEquals(ImmutableMap.of("engine", 1), done.getProcessMetadata().getParseSnapshot());
        assertEquals(ImmutableMap.of("k", "v"), done.getProcessMetadata().getEngineMetadata());
        assertEquals("semantic", done.getProcessMetadata().getSplitter());
        assertEquals(50, done.getChunkOverlapTokens());
        // 先清理旧分段 → 文本分段 → 图片分段（绑定）→ 向量化 + 索引
        verify(chunkService).deleteKnowledgeChunkListByDocumentId(document.getId());
        verify(chunkService).createKnowledgeChunkList(any(), eq(ImmutableList.of("第一段", "第二段")), eq(AiKnowledgeChunkSourceEnum.TEXT.getValue()));
        verify(chunkService).createKnowledgeChunkList(any(), eq(ImmutableList.of("图 1 流程图")), eq(AiKnowledgeChunkSourceEnum.IMAGE.getValue()));
        verify(documentImageService).updateKnowledgeDocumentImageChunkId(eq(7L), any());
        ArgumentCaptor<List<Document>> indexed = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(indexed.capture());
        assertEquals(3, indexed.getValue().size());
    }

    @Test
    public void testProcessKnowledgeDocument_statusFlowParsingThenProcessing() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        List<Integer> seen = new ArrayList<>();
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenAnswer(invocation -> {
            seen.add(documentMapper.selectById(document.getId()).getProcessStatus()); // 解析中
            return parseResult("内容");
        });
        when(chunkService.createKnowledgeChunkList(any(), anyList(), any())).thenAnswer(invocation -> {
            seen.add(documentMapper.selectById(document.getId()).getProcessStatus()); // 处理中
            return new ArrayList<>();
        });

        indexService.processKnowledgeDocument(document.getId(), true);

        assertEquals(ImmutableList.of(AiKnowledgeProcessStatusEnum.PARSING.getValue(), AiKnowledgeProcessStatusEnum.PROCESSING.getValue()), seen);
    }

    // ========== 仅重切 ==========

    @Test
    public void testProcessKnowledgeDocument_rechunkOnly_doesNotParse() {
        AiKnowledgeDocumentDO document = insertDocument("已有正文", AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(documentImageService.getKnowledgeDocumentImageListByDocumentId(document.getId())).thenReturn(new ArrayList<>());

        indexService.processKnowledgeDocument(document.getId(), false);

        verify(parseCache, never()).parse(any(), any(), anyBoolean(), any());
        verify(documentImageService, never()).saveKnowledgeDocumentImageList(any(), any(), any());
        verify(chunkSplitter).split(any(), eq("已有正文"));
        AiKnowledgeDocumentDO done = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), done.getProcessStatus());
        assertEquals("已有正文", done.getContent());
    }

    @Test
    public void testProcessKnowledgeDocument_rechunkWithoutContentFallsBackToParse() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(parseResult("补解析"));

        indexService.processKnowledgeDocument(document.getId(), false);

        verify(parseCache).parse(any(), any(), eq(true), any()); // 重切不要求重新解析 → 使用缓存
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), documentMapper.selectById(document.getId()).getProcessStatus());
    }

    @Test
    public void testProcessKnowledgeDocument_reparseBypassesCache() {
        AiKnowledgeDocumentDO document = insertDocument("旧正文", AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(parseResult("新正文"));

        indexService.processKnowledgeDocument(document.getId(), true);

        verify(parseCache).parse(any(), any(), eq(false), any()); // 重新解析不用缓存
        assertEquals("新正文", documentMapper.selectById(document.getId()).getContent());
    }

    // ========== 失败 ==========

    @Test
    public void testProcessKnowledgeDocument_parseFailure_marksFailedWithMessage() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenThrow(exception(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL));

        indexService.processKnowledgeDocument(document.getId(), true);

        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertEquals("文件下载失败!", failed.getProcessErrorMessage()); // 业务异常的可展示消息
        assertNotNull(failed.getProcessDuration());
        verify(chunkService, atLeastOnce()).deleteKnowledgeChunkListByDocumentId(document.getId()); // 清理半成品
        verify(vectorStore, never()).add(anyList()); // 没有走到向量化
    }

    @Test
    public void testProcessKnowledgeDocument_unexpectedExceptionMessageAndRetryClearsError() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenThrow(new IllegalStateException("连接被重置"));

        indexService.processKnowledgeDocument(document.getId(), true);
        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertEquals("处理失败：连接被重置", failed.getProcessErrorMessage());

        // 重试：开始处理时清空失败消息，成功后依然为空
        doReturn(parseResult("正文")).when(parseCache).parse(any(), any(), anyBoolean(), any());
        indexService.processKnowledgeDocument(document.getId(), true);
        AiKnowledgeDocumentDO done = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), done.getProcessStatus());
        assertEquals("", done.getProcessErrorMessage());
    }

    @Test
    public void testProcessKnowledgeDocument_emptyContentFails() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(new AiKnowledgeDocumentParseRespBO().setContent("  "));

        indexService.processKnowledgeDocument(document.getId(), true);

        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertEquals("文档内容为空!", failed.getProcessErrorMessage());
    }

    @Test
    public void testProcessKnowledgeDocument_smartChunkFailureMarksFailedWithoutFallback() {
        AiKnowledgeDocumentDO document = insertDocument("正文", AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        doThrow(new ServiceException(1_040_009_204, "智能分段失败：模型返回的序号 9 超出范围，可改用自动分段后重试"))
                .when(chunkSplitter).split(any(), any());

        indexService.processKnowledgeDocument(document.getId(), false);

        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertTrue(failed.getProcessErrorMessage().contains("智能分段失败"));
        verify(chunkService, never()).createKnowledgeChunkList(any(), anyList(), any()); // 不静默回退
    }

    @Test
    public void testProcessKnowledgeDocument_documentGone_ignored() {
        indexService.processKnowledgeDocument(9999L, true);
        verifyNoInteractions(parseCache, chunkService);
    }

    // ========== 覆盖导入 ==========

    @Test
    public void testProcessKnowledgeDocument_overwrite_deletesOldDocumentOnlyAfterSuccess() {
        AiKnowledgeDocumentDO old = insertDocument("旧", AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), null);
        AiKnowledgeDocumentDO newer = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(newer.getId()).setReplaceDocumentId(old.getId()));

        // 失败：旧文档保留，待替换标记保留以便重试
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenThrow(new IllegalStateException("x"));
        indexService.processKnowledgeDocument(newer.getId(), true);
        verify(documentService, never()).deleteKnowledgeDocument(any());
        assertEquals(old.getId(), documentMapper.selectById(newer.getId()).getReplaceDocumentId());

        // 新文档成功、删除旧文档失败：新文档仍为处理完成，标记保留
        doReturn(parseResult("新")).when(parseCache).parse(any(), any(), anyBoolean(), any());
        doThrow(new IllegalStateException("删除失败")).when(documentService).deleteKnowledgeDocument(old.getId());
        indexService.processKnowledgeDocument(newer.getId(), true);
        AiKnowledgeDocumentDO afterDeleteFail = documentMapper.selectById(newer.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), afterDeleteFail.getProcessStatus());
        assertEquals(old.getId(), afterDeleteFail.getReplaceDocumentId());

        // 再次处理、删除成功：清空标记
        doNothing().when(documentService).deleteKnowledgeDocument(old.getId());
        indexService.processKnowledgeDocument(newer.getId(), true);
        verify(documentService, times(2)).deleteKnowledgeDocument(old.getId());
        assertNull(documentMapper.selectById(newer.getId()).getReplaceDocumentId());
    }

    // ========== 预览 ==========

    @Test
    public void testPreviewKnowledgeChunkList() {
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        when(parseCache.parse(eq(knowledge), any(), eq(true), any())).thenReturn(new AiKnowledgeDocumentParseRespBO().setContent("甲乙丙"));
        // setUp 已给 split 打了按行分段的桩，这里用 doReturn 覆盖，避免打桩时触发它
        doReturn(new AiKnowledgeChunkSplitRespBO().setChunks(ImmutableList.of("甲", "乙丙")))
                .when(chunkSplitter).split(any(), eq("甲乙丙"));
        AiKnowledgeChunkSplitReqVO reqVO = new AiKnowledgeChunkSplitReqVO();
        reqVO.setKnowledgeId(knowledge.getId());
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setChunkStrategy(2);
        reqVO.setDelimiter("|");

        List<AiKnowledgeChunkDO> chunks = indexService.previewKnowledgeChunkList(reqVO);

        assertEquals(2, chunks.size());
        assertEquals("乙丙", chunks.get(1).getContent());
        assertEquals(2, chunks.get(1).getContentLength());
        assertEquals(2, chunks.get(1).getSort());
        // 分段规则先校验、归一化
        verify(chunkSplitter).validateAndNormalizeChunkRule(any());
        // 不落库：不写分段、向量与全文索引
        assertEquals(0L, chunkMapper.selectCount());
        verifyNoInteractions(chunkService);
    }

    @Test
    public void testEstimateKnowledgeChunkSplitModelCallCount_smartUsesSplitterEstimateWithoutCallingModel() {
        String content = StrUtil.repeat("这是一句话。", 3000);
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        when(parseCache.parse(eq(knowledge), any(), eq(true), any())).thenReturn(new AiKnowledgeDocumentParseRespBO().setContent(content));
        AiKnowledgeChunkSplitReqVO reqVO = new AiKnowledgeChunkSplitReqVO();
        reqVO.setKnowledgeId(knowledge.getId());
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setChunkStrategy(4);
        reqVO.setChunkModelId(7L);

        int calls = indexService.estimateKnowledgeChunkSplitModelCallCount(reqVO);

        assertEquals(AiKnowledgeSmartChunkSplitter.estimateCalls(content), calls);
        assertTrue(calls >= 1);
        verify(chunkSplitter, never()).split(any(), anyString()); // 只估算，不分段、不调用模型
    }

    @Test
    public void testEstimateKnowledgeChunkSplitModelCallCount_nonSmartIsZero() {
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        AiKnowledgeChunkSplitReqVO reqVO = new AiKnowledgeChunkSplitReqVO();
        reqVO.setKnowledgeId(knowledge.getId());
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setChunkStrategy(1);

        assertEquals(0, indexService.estimateKnowledgeChunkSplitModelCallCount(reqVO));
        verify(parseCache, never()).parse(any(), any(), anyBoolean(), any()); // 非智能不需要解析
    }

    // ========== 分段索引 ==========

    private AiKnowledgeChunkDO insertChunk(Long documentId, String content, int sort, int status, String vectorId) {
        AiKnowledgeChunkDO chunk = new AiKnowledgeChunkDO().setKnowledgeId(knowledge.getId()).setDocumentId(documentId)
                .setContent(content).setContentLength(content.length()).setTokens(content.length()).setVectorId(vectorId)
                .setRetrievalCount(0).setStatus(status).setSort(sort).setContentHash(DigestUtil.sha256Hex(content))
                .setSource(AiKnowledgeChunkSourceEnum.TEXT.getValue());
        chunkMapper.insert(chunk);
        return chunk;
    }

    /**
     * 把知识库切到混合检索，并设定全文检索是否可用
     */
    private void mockHybrid(boolean keywordAvailable) {
        knowledge.setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue());
        when(keywordIndexer.isAvailable()).thenReturn(keywordAvailable);
        when(keywordIndexer.indexChunks(any(), anyList())).thenReturn(true);
    }

    @Test
    public void testIndexKnowledgeChunkList_onlyEnabledBatchedAndWriteBack() {
        mockHybrid(true);
        List<AiKnowledgeChunkDO> chunks = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            chunks.add(insertChunk(9L, "内容" + i, i, 0, ""));
        }
        AiKnowledgeChunkDO disabled = insertChunk(9L, "停用", 26, 1, "");
        chunks.add(disabled);

        indexService.indexKnowledgeChunkList(knowledge, chunks);

        // 向量：25 条启用的，每批 10 条；停用的不向量化；向量编号回写
        ArgumentCaptor<List<Document>> added = ArgumentCaptor.forClass(List.class);
        verify(vectorStore, times(3)).add(added.capture());
        assertEquals("", chunkMapper.selectById(disabled.getId()).getVectorId());
        AiKnowledgeChunkDO first = chunkMapper.selectById(chunks.get(0).getId());
        assertFalse(first.getVectorId().isEmpty());
        assertFalse(chunkMapper.selectById(chunks.get(24).getId()).getVectorId().isEmpty());
        // 向量元数据：knowledgeId、documentId、chunkId
        Document vector = added.getAllValues().get(0).get(0);
        assertEquals(first.getVectorId(), vector.getId());
        assertEquals(String.valueOf(first.getId()), vector.getMetadata().get("chunkId"));
        assertEquals("9", vector.getMetadata().get("documentId"));
        assertEquals(String.valueOf(knowledge.getId()), vector.getMetadata().get("knowledgeId"));
        // 全文索引：含停用的，写入的是回写向量编号之后重新读取的分段
        ArgumentCaptor<List<AiKnowledgeChunkDO>> indexed = ArgumentCaptor.forClass(List.class);
        verify(keywordIndexer).indexChunks(eq(knowledge), indexed.capture());
        assertEquals(26, indexed.getValue().size());
    }

    @Test
    public void testIndexKnowledgeChunkList_vectorModeDoesNotWriteKeywordIndex() {
        AiKnowledgeChunkDO chunk = insertChunk(9L, "内容", 1, 0, "");

        indexService.indexKnowledgeChunkList(knowledge, ImmutableList.of(chunk));
        indexService.indexKnowledgeChunkList(knowledge, ImmutableList.of()); // 空列表：空操作

        verify(vectorStore, times(1)).add(anyList());
        verify(keywordIndexer, never()).indexChunks(any(), anyList()); // 向量模式不写，也就不会误报写入失败
    }

    @Test
    public void testKeywordUnavailable_newChunkSkippedButReindexStillAttempts() {
        mockHybrid(false); // 混合检索，但全文检索探测为不可用
        AiKnowledgeChunkDO chunk = insertChunk(9L, "内容", 1, 0, "");

        // 新分段（手动新增、文档处理）：只写向量，跳过全文索引
        indexService.indexKnowledgeChunkList(knowledge, ImmutableList.of(chunk));
        verify(vectorStore, times(1)).add(anyList());
        verify(keywordIndexer, never()).indexChunks(any(), anyList());

        // 修改内容、启停之后的重新索引：不看探测结果，仍交给全文索引组件尝试写入
        indexService.reindexKnowledgeChunk(knowledge, chunk);
        verify(keywordIndexer, times(1)).indexChunks(eq(knowledge), anyList());
    }

    @Test
    public void testReindexKnowledgeChunk_enabledWritesVector() {
        AiKnowledgeChunkDO chunk = insertChunk(9L, "内容", 1, 0, "");

        indexService.reindexKnowledgeChunk(knowledge, chunk);

        verify(vectorStore).add(anyList());
        verify(vectorStore, never()).delete(anyList());
        String vectorId = chunkMapper.selectById(chunk.getId()).getVectorId();
        assertFalse(vectorId.isEmpty());
        // 全文索引：向量模式也交给全文索引组件判断；拿到的是回写向量编号之后的分段
        ArgumentCaptor<List<AiKnowledgeChunkDO>> indexed = ArgumentCaptor.forClass(List.class);
        verify(keywordIndexer).indexChunks(eq(knowledge), indexed.capture());
        assertEquals(vectorId, indexed.getValue().get(0).getVectorId());
    }

    @Test
    public void testReindexKnowledgeChunk_disabledDeletesVector() {
        AiKnowledgeChunkDO chunk = insertChunk(9L, "内容", 1, 0, "v1");
        chunkMapper.updateById(new AiKnowledgeChunkDO().setId(chunk.getId()).setStatus(1)); // 已停用，传入的是修改前的分段

        indexService.reindexKnowledgeChunk(knowledge, chunk);

        verify(vectorStore).delete(ImmutableList.of("v1"));
        verify(vectorStore, never()).add(anyList());
        assertEquals("", chunkMapper.selectById(chunk.getId()).getVectorId()); // 停用即从向量库移除
        ArgumentCaptor<List<AiKnowledgeChunkDO>> indexed = ArgumentCaptor.forClass(List.class);
        verify(keywordIndexer).indexChunks(eq(knowledge), indexed.capture());
        assertEquals(1, indexed.getValue().get(0).getStatus()); // 停用的分段带 status 写入全文索引
    }

    @Test
    public void testDeleteKnowledgeChunkVectorList() {
        AiKnowledgeChunkDO withVector = insertChunk(9L, "甲", 1, 0, "v1");
        AiKnowledgeChunkDO withoutVector = insertChunk(9L, "乙", 2, 1, "");

        indexService.deleteKnowledgeChunkVectorList(knowledge, ImmutableList.of(withVector, withoutVector));

        verify(vectorStore).delete(ImmutableList.of("v1")); // 只处理有向量编号的
        assertEquals("", chunkMapper.selectById(withVector.getId()).getVectorId());
        assertEquals("", withVector.getVectorId()); // 入参上的向量编号同步清空
        verifyNoInteractions(keywordIndexer); // 不处理全文索引
    }

    @Test
    public void testValidateKnowledgeVectorStore() {
        indexService.validateKnowledgeVectorStore(knowledge); // 可用：不抛异常

        when(modelService.getOrCreateVectorStore(eq(99L), any())).thenThrow(new ServiceException(MODEL_NOT_EXISTS));
        assertEquals(MODEL_NOT_EXISTS.getCode(), assertThrows(ServiceException.class,
                () -> indexService.validateKnowledgeVectorStore(new AiKnowledgeDO().setEmbeddingModelId(99L))).getCode());
    }

    @Test
    public void testDeleteKnowledgeChunkIndexList() {
        when(knowledgeService.getKnowledge(knowledge.getId())).thenReturn(knowledge);
        AiKnowledgeChunkDO a = insertChunk(9L, "甲", 1, 0, "va");
        AiKnowledgeChunkDO b = insertChunk(9L, "乙", 2, 1, ""); // 停用的没有向量

        indexService.deleteKnowledgeChunkIndexList(knowledge.getId(), ImmutableList.of(a, b));
        indexService.deleteKnowledgeChunkIndexList(knowledge.getId(), ImmutableList.of()); // 空列表：空操作

        verify(vectorStore).delete(ImmutableList.of("va"));
        verify(keywordIndexer, times(1)).deleteChunks(knowledge.getId(), ImmutableList.of(a.getId(), b.getId()));
    }

    @Test
    public void testDeleteKnowledgeChunkIndexList_knowledgeNotExistsStillDeletesKeywordIndex() {
        when(knowledgeService.getKnowledge(knowledge.getId())).thenReturn(null);
        AiKnowledgeChunkDO a = insertChunk(9L, "甲", 1, 0, "va");

        indexService.deleteKnowledgeChunkIndexList(knowledge.getId(), ImmutableList.of(a));

        verify(modelService, never()).getOrCreateVectorStore(any(), any()); // 无法定位向量库，跳过向量
        verify(vectorStore, never()).delete(anyList());
        verify(keywordIndexer).deleteChunks(knowledge.getId(), ImmutableList.of(a.getId())); // 全文索引仍然删除
    }

    // ========== 知识库索引 ==========

    @Test
    public void testReindexKnowledgeChunkByKnowledgeId_cleansOldModelVectorsAndRebuildsKeyword() {
        mockHybrid(true);
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        VectorStore oldStore = mock(VectorStore.class);
        when(modelService.getOrCreateVectorStore(eq(5L), any())).thenReturn(oldStore);
        AiKnowledgeChunkDO enabled = insertChunk(9L, "甲", 1, 0, "old-a");
        insertChunk(9L, "乙", 2, 1, "");

        indexService.reindexKnowledgeChunkByKnowledgeId(knowledge.getId(), 5L);

        verify(oldStore).delete(ImmutableList.of("old-a")); // 旧向量模型下的向量被清理
        verify(vectorStore, times(1)).add(anyList()); // 只重写启用的
        assertFalse(chunkMapper.selectById(enabled.getId()).getVectorId().isEmpty());
        verify(keywordIndexer).rebuild(knowledge.getId());
    }

    @Test
    public void testReindexKnowledgeChunkByKnowledgeId_sameModelNoOldStoreCleanup() {
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        insertChunk(9L, "甲", 1, 0, "va");

        indexService.reindexKnowledgeChunkByKnowledgeId(knowledge.getId(), null);

        verify(modelService, never()).getOrCreateVectorStore(eq(5L), any());
        verify(vectorStore).delete(ImmutableList.of("va"));
        verify(vectorStore).add(anyList());
        verify(keywordIndexer, never()).rebuild(any()); // 向量模式不重建全文索引
    }

    @Test
    public void testReindexKnowledgeChunkByKnowledgeId_keywordUnavailableSkipsRebuild() {
        mockHybrid(false);
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        insertChunk(9L, "甲", 1, 0, "va");

        indexService.reindexKnowledgeChunkByKnowledgeId(knowledge.getId(), null);

        verify(vectorStore).add(anyList());
        verify(keywordIndexer, never()).rebuild(any()); // 全文检索不可用：只重写向量
    }

    @Test
    public void testRebuildKnowledgeKeywordIndex() {
        indexService.rebuildKnowledgeKeywordIndex(knowledge.getId());

        verify(keywordIndexer).rebuild(knowledge.getId()); // 是否可用、失败状态由全文索引组件处理
    }

    // ========== 解析 ==========

    /**
     * 解析（下载、内置解析、Docling）与 Docling 状态的单元测试
     *
     * 与外层用例的差异：被测对象是每个用例新建的 {@link AiKnowledgeIndexServiceImpl}（不是容器里的单例），
     * 因为它持有 Docling 客户端与状态缓存，而每个用例的 Docling 地址、开关、图片上限都不同；解析也不经过外层 mock 的解析缓存。
     * 文件下载通过 Mock {@link HttpUtil#downloadBytes(String)} 模拟，docling-serve 由本地 HttpServer 模拟；不是真实 Docling 验收。
     */
    @Nested
    class ParseTest {

        private MockedStatic<HttpUtil> httpUtilMock;
        private HttpServer doclingServer;
        private volatile byte[] fileBytes = "第一段正文\n第二段正文".getBytes(StandardCharsets.UTF_8);
        private volatile int doclingSubmitStatus = 200;
        private final List<String> doclingSubmits = new CopyOnWriteArrayList<>();
        private final AtomicInteger doclingHealthRequests = new AtomicInteger();
        private volatile long doclingHealthDelayMillis = 0;

        private AiKnowledgeIndexServiceImpl service;
        private YudaoAiProperties properties;

        @BeforeEach
        public void setUp() throws Exception {
            doclingServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            doclingServer.createContext("/", this::handleDocling);
            doclingServer.start();

            properties = new YudaoAiProperties();
            YudaoAiProperties.Knowledge.Docling docling = properties.getKnowledge().getDocling();
            docling.setEnabled(true);
            docling.setUrl("http://127.0.0.1:" + doclingServer.getAddress().getPort());
            docling.setTimeout(Duration.ofSeconds(10));

            httpUtilMock = mockStatic(HttpUtil.class);
            httpUtilMock.when(() -> HttpUtil.downloadBytes(anyString())).thenAnswer(invocation -> fileBytes);

            service = new AiKnowledgeIndexServiceImpl();
            ReflectionTestUtils.setField(service, "aiProperties", properties);
        }

        @AfterEach
        public void tearDown() {
            httpUtilMock.close();
            doclingServer.stop(0);
        }

        @Test
        public void testDownload_successAndErrors() {
            assertArrayEquals(fileBytes, service.download("https://files/a.txt"));

            // 空文件
            fileBytes = new byte[0];
            assertEquals(KNOWLEDGE_DOCUMENT_FILE_EMPTY.getCode(),
                    assertThrows(ServiceException.class, () -> service.download("https://files/a.txt")).getCode());

            // 下载失败
            httpUtilMock.when(() -> HttpUtil.downloadBytes("https://files/fail.txt"))
                    .thenThrow(new RuntimeException("下载失败"));
            assertEquals(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL.getCode(),
                    assertThrows(ServiceException.class, () -> service.download("https://files/fail.txt")).getCode());
        }

        private void handleDocling(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
            int status = 200;
            String response = "{}";
            switch (path) {
                case "/health":
                case "/ready":
                    if ("/health".equals(path)) {
                        doclingHealthRequests.incrementAndGet();
                        sleepQuietly(doclingHealthDelayMillis);
                    }
                    response = "{\"status\":\"ok\"}";
                    break;
                case "/version":
                    response = "{\"docling-serve\":\"1.5.0\"}";
                    break;
                case "/v1/convert/file/async":
                    doclingSubmits.add(new String(body, StandardCharsets.ISO_8859_1));
                    status = doclingSubmitStatus;
                    response = "{\"task_id\":\"t1\",\"task_status\":\"pending\"}";
                    break;
                case "/v1/status/poll/t1":
                    response = "{\"task_status\":\"success\"}";
                    break;
                case "/v1/result/t1":
                    response = doclingResult();
                    break;
                default:
                    status = 404;
                    break;
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }

        private void sleepQuietly(long millis) {
            if (millis <= 0) {
                return;
            }
            try {
                Thread.sleep(millis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        private String doclingResult() {
            String uri = "data:image/png;base64," + Base64.getEncoder().encodeToString(PNG);
            String json = "{\"body\":{\"children\":[{\"$ref\":\"#/pictures/0\"},{\"$ref\":\"#/pictures/1\"}]},"
                    + "\"texts\":[{\"label\":\"text\",\"text\":\"x\"}],\"tables\":[{}],"
                    + "\"pictures\":[{\"image\":{\"uri\":\"" + uri + "\"},\"prov\":[{\"page_no\":1}]},"
                    + "{\"image\":{\"uri\":\"" + uri + "\"},\"prov\":[{\"page_no\":2}]}],\"pages\":{\"1\":{},\"2\":{}}}";
            return "{\"status\":\"success\",\"document\":{\"md_content\":\"# 标题\\n\\n正文\",\"json_content\":" + json + "}}";
        }

        private AiKnowledgeDO knowledge(Integer engine, AiKnowledgeDO.ParseConfig parseConfig) {
            if (engine != null) {
                parseConfig = (parseConfig != null ? parseConfig : new AiKnowledgeDO.ParseConfig()).setEngine(engine);
            }
            return new AiKnowledgeDO().setId(1L).setParseConfig(parseConfig).setOcrModelId(77L);
        }

        private AiKnowledgeDocumentDO document(String name) {
            return new AiKnowledgeDocumentDO().setId(10L).setKnowledgeId(1L).setName(name).setUrl("http://files/" + name);
        }

        // ========== 内置解析 ==========

        @Test
        public void testParse_builtin_defaultConfig() {
            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(null, null), document("a.txt"));

            assertTrue(result.getContent().contains("第一段正文"));
            assertNull(result.getMdContent());
            assertTrue(result.getImages().isEmpty());
            assertEquals(AiKnowledgeParseEngineEnum.BUILTIN.getValue(), result.getParseSnapshot().get("engine"));
            assertEquals(false, result.getParseSnapshot().get("ocrEnabled"));
            assertEquals(false, result.getParseSnapshot().get("tableStructureEnabled"));
            assertEquals(true, result.getParseSnapshot().get("imageExtractEnabled"));
            assertEquals(false, result.getParseSnapshot().get("imageOcrEnabled"));
            assertEquals(77L, result.getParseSnapshot().get("ocrModelId"));
            assertEquals(0, result.getParseSnapshot().get("imageSkippedCount"));
            assertFalse(result.getParseSnapshot().containsKey("pdfBackend"), "内置解析没有 Docling 专属项");
            assertTrue(doclingSubmits.isEmpty());
        }

        @Test
        public void testParse_builtin_markdownSource_keepsOriginalMarkdown() {
            fileBytes = "\uFEFF# 标题\n\n- 列表项 **加粗**\n".getBytes(StandardCharsets.UTF_8);

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(null, null), document("a.md"));

            // Markdown 源文件：Markdown 页签用原文（去掉 BOM），不是 Tika 抽取的纯文本
            assertEquals("# 标题\n\n- 列表项 **加粗**\n", result.getMdContent());
            assertEquals(AiKnowledgeParseEngineEnum.BUILTIN.getValue(), result.getParseSnapshot().get("engine"));
        }

        @Test
        public void testParse_builtin_ocrFlagsNotSupported_recordedAsFalse() {
            AiKnowledgeDO.ParseConfig config = new AiKnowledgeDO.ParseConfig().setOcrEnabled(true)
                    .setTableStructureEnabled(true).setImageOcrEnabled(true);

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(1, config), document("a.txt"));

            assertEquals(false, result.getParseSnapshot().get("ocrEnabled"), "快照记录实际生效值：内置解析不支持扫描页 OCR");
            assertEquals(false, result.getParseSnapshot().get("tableStructureEnabled"));
            assertEquals(true, result.getParseSnapshot().get("imageOcrEnabled"));
        }

        @Test
        public void testParse_builtin_emptyFile() {
            fileBytes = new byte[0];

            ServiceException ex = assertThrows(ServiceException.class, () -> service.doParseDocument(knowledge(null, null), document("a.txt")));

            assertEquals(KNOWLEDGE_DOCUMENT_FILE_EMPTY.getCode(), ex.getCode());
        }

        @Test
        public void testParse_builtin_blankText() {
            fileBytes = "   \n  ".getBytes(StandardCharsets.UTF_8);

            ServiceException ex = assertThrows(ServiceException.class, () -> service.doParseDocument(knowledge(null, null), document("a.txt")));

            assertEquals(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL.getCode(), ex.getCode());
        }

        // ========== Docling ==========

        @Test
        public void testParse_docling_resultAndSnapshot() {
            AiKnowledgeDO.ParseConfig config = new AiKnowledgeDO.ParseConfig().setImageOcrEnabled(true);
            properties.getKnowledge().getDocling().setPdfBackend(null);

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(2, config), document("a.pdf"));

            assertEquals("# 标题\n\n正文", result.getMdContent());
            assertEquals(2, result.getPageCount());
            assertEquals(1, result.getTableCount());
            assertEquals(2, result.getImages().size());
            assertArrayEquals(PNG, result.getImages().get(0).getBytes());
            Map<String, Object> snapshot = result.getParseSnapshot();
            assertEquals(2, snapshot.get("engine"));
            assertEquals(true, snapshot.get("ocrEnabled"));
            assertEquals(true, snapshot.get("tableStructureEnabled"));
            assertEquals(true, snapshot.get("imageExtractEnabled"));
            assertEquals(true, snapshot.get("imageOcrEnabled"));
            assertEquals(77L, snapshot.get("ocrModelId"));
            assertEquals("embedded", snapshot.get("imageExportMode"));
            assertEquals("服务默认", snapshot.get("pdfBackend"));
            assertEquals(Arrays.asList("ch_sim", "en"), snapshot.get("ocrLang"));
            assertEquals(Arrays.asList("md", "json"), snapshot.get("toFormats"));
            assertEquals(100, snapshot.get("imageMaxCount"));
            assertEquals(10L * 1024 * 1024, snapshot.get("imageMaxBytes"));
            assertEquals(0, snapshot.get("imageSkippedCount"));
            assertEquals("1.5.0", snapshot.get("doclingVersion"));
            // 请求
            String submit = doclingSubmits.get(0);
            assertTrue(submit.contains("name=\"from_formats\"\r\n\r\npdf\r\n"));
            assertTrue(submit.contains("name=\"image_export_mode\"\r\n\r\nembedded\r\n"));
            assertFalse(submit.contains("pdf_backend"));
        }

        @Test
        public void testParse_docling_pdfBackendFromDeployConfig() {
            properties.getKnowledge().getDocling().setPdfBackend("dlparse_v4");

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(2, null), document("a.pdf"));

            assertEquals("dlparse_v4", result.getParseSnapshot().get("pdfBackend"));
            assertTrue(doclingSubmits.get(0).contains("name=\"pdf_backend\"\r\n\r\ndlparse_v4\r\n"));
        }

        @Test
        public void testParse_docling_imageLimitsTrimAndCountSkipped() {
            properties.getKnowledge().getImage().setMaxCount(1);

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(2, null), document("a.pdf"));

            assertEquals(1, result.getImages().size());
            assertEquals(1, result.getParseSnapshot().get("imageSkippedCount"));
            assertEquals(1, result.getParseSnapshot().get("imageMaxCount"));
        }

        @Test
        public void testParse_docling_imageBytesLimit() {
            properties.getKnowledge().getImage().setMaxBytes(3L);

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(2, null), document("a.pdf"));

            assertTrue(result.getImages().isEmpty());
            assertEquals(2, result.getParseSnapshot().get("imageSkippedCount"));
        }

        @Test
        public void testParse_docling_imageExtractDisabled_placeholderAndNoImages() {
            AiKnowledgeDO.ParseConfig config = new AiKnowledgeDO.ParseConfig().setImageExtractEnabled(false)
                    .setOcrEnabled(false).setTableStructureEnabled(false);

            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(2, config), document("a.pdf"));

            assertTrue(result.getImages().isEmpty());
            assertEquals("placeholder", result.getParseSnapshot().get("imageExportMode"));
            assertEquals(false, result.getParseSnapshot().get("imageExtractEnabled"));
            assertEquals(false, result.getParseSnapshot().get("ocrEnabled"));
            assertEquals(ImmutableList.of(), result.getParseSnapshot().get("ocrLang"), "扫描页 OCR 关闭时不发送语言");
            String submit = doclingSubmits.get(0);
            assertTrue(submit.contains("name=\"image_export_mode\"\r\n\r\nplaceholder\r\n"));
            assertTrue(submit.contains("name=\"do_ocr\"\r\n\r\nfalse\r\n"));
            assertFalse(submit.contains("ocr_lang"));
        }

        @Test
        public void testParse_docling_unsupportedType_fallsBackToBuiltin() {
            AiKnowledgeDocumentParseRespBO result = service.doParseDocument(knowledge(2, null), document("notes.txt"));

            assertEquals(AiKnowledgeParseEngineEnum.BUILTIN.getValue(), result.getParseSnapshot().get("engine"), "快照记录实际使用的引擎");
            assertTrue(doclingSubmits.isEmpty());
        }

        @Test
        public void testParse_docling_disabled_fails() {
            properties.getKnowledge().getDocling().setEnabled(false);

            ServiceException ex = assertThrows(ServiceException.class, () -> service.doParseDocument(knowledge(2, null), document("a.pdf")));

            assertEquals(KNOWLEDGE_DOCLING_NOT_AVAILABLE.getCode(), ex.getCode());
            assertTrue(doclingSubmits.isEmpty());
        }

        @Test
        public void testParse_docling_serverDown_failsAsNotAvailable() {
            doclingServer.stop(0);

            ServiceException ex = assertThrows(ServiceException.class, () -> service.doParseDocument(knowledge(2, null), document("a.pdf")));

            assertEquals(KNOWLEDGE_DOCLING_NOT_AVAILABLE.getCode(), ex.getCode());
        }

        @Test
        public void testParse_docling_taskRejected_failsAsParseFail() {
            doclingSubmitStatus = 401;

            ServiceException ex = assertThrows(ServiceException.class, () -> service.doParseDocument(knowledge(2, null), document("a.pdf")));

            assertEquals(KNOWLEDGE_DOCLING_PARSE_FAIL.getCode(), ex.getCode());
        }

        // ========== 状态 ==========

        @Test
        public void testCheckDocling_andAvailabilityCache() {
            AiKnowledgeDoclingStatusRespBO status = service.checkDocling();

            assertTrue(status.getAvailable());
            assertEquals("1.5.0", status.getVersion());
            assertTrue(service.isDoclingAvailable());
            // 缓存期内服务下线不立即改变 isDoclingAvailable
            doclingServer.stop(0);
            assertTrue(service.isDoclingAvailable());
            // 手动检查刷新缓存
            assertFalse(service.checkDocling().getAvailable());
            assertFalse(service.isDoclingAvailable());
        }

        @Test
        public void testCheckDocling_disabled() {
            properties.getKnowledge().getDocling().setEnabled(false);

            AiKnowledgeDoclingStatusRespBO status = service.checkDocling();

            assertFalse(status.getEnabled());
            assertFalse(status.getAvailable());
            assertEquals(AiKnowledgeDoclingFailureTypeEnum.DISABLED.getValue(), status.getFailureType());
            assertFalse(service.isDoclingAvailable());
        }

        @Test
        public void testRefreshDoclingStatus_updatesCache() {
            // 尚未检查：不主动探测
            assertEquals(0, doclingHealthRequests.get());

            // 定时刷新后：缓存期内判断可用不再探测
            service.refreshDoclingStatus();
            assertEquals(1, doclingHealthRequests.get());
            assertTrue(service.isDoclingAvailable());
            assertTrue(service.isDoclingAvailable());
            assertEquals(1, doclingHealthRequests.get());

            // 服务下线：定时刷新把缓存置为不可用
            doclingServer.stop(0);
            service.refreshDoclingStatus();
            assertFalse(service.isDoclingAvailable());
        }

        @Test
        public void testDoclingDisabled_neverProbe() {
            properties.getKnowledge().getDocling().setEnabled(false);

            service.refreshDoclingStatus();

            assertFalse(service.isDoclingAvailable());
            assertEquals(0, doclingHealthRequests.get());
        }

        @Test
        public void testCheckDocling_concurrentChecksMerged() {
            doclingHealthDelayMillis = 300;
            ExecutorService executor = Executors.newFixedThreadPool(3);
            CountDownLatch start = new CountDownLatch(1);
            List<CompletableFuture<AiKnowledgeDoclingStatusRespBO>> futures = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                futures.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    return service.checkDocling();
                }, executor));
            }
            start.countDown();

            // 同时发起的检查合并为一次探测，结果一致
            futures.forEach(future -> assertTrue(future.join().getAvailable()));
            executor.shutdown();
            assertEquals(1, doclingHealthRequests.get());
            // 之后的手动检查重新探测
            service.checkDocling();
            assertEquals(2, doclingHealthRequests.get());
        }

    }

}
