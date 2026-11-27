package cn.iocoder.yudao.module.ai.service.knowledge.index;

import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSplitReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDoclingFailureTypeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentImageService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeChunkSplitRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDoclingStatusRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeImageChunkRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.parse.AiKnowledgeParseCache;
import cn.iocoder.yudao.module.ai.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai.service.knowledge.index.splitter.AiKnowledgeSmartChunkSplitter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.tokenizer.TokenCountEstimator;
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
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeDocumentIndexServiceImpl} 的单元测试：状态流转、耗时、失败消息、重试、仅重切、覆盖导入、分段预览与智能分段次数估算；
 * 解析（下载、内置解析、Docling）与 Docling 状态见 {@link ParseTest}
 *
 * @author 芋道源码
 */
@Import({AiKnowledgeDocumentIndexServiceImpl.class, YudaoAiProperties.class})
public class AiKnowledgeDocumentIndexServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AiKnowledgeDocumentIndexServiceImpl processService;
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

    private AiKnowledgeDO knowledge;
    private final AtomicLong chunkIdSeq = new AtomicLong(100);

    @BeforeEach
    public void setUp() {
        knowledge = new AiKnowledgeDO().setName("库").setUserId(1L).setPublicStatus(false).setStatus(0)
                .setEmbeddingModelId(1L).setRetrievalMode("VECTOR").setSearchIndexStatus(0);
        knowledgeMapper.insert(knowledge);
        when(tokenCountEstimator.estimate(anyString0())).thenReturn(10);
        // 创建分段：按内容生成带编号的分段
        when(chunkService.createKnowledgeChunkList(any(), anyList(), any())).thenAnswer(invocation -> {
            List<String> contents = invocation.getArgument(1);
            Integer source = invocation.getArgument(2);
            List<AiKnowledgeChunkDO> chunks = new ArrayList<>();
            for (String content : contents) {
                chunks.add(new AiKnowledgeChunkDO().setId(chunkIdSeq.incrementAndGet()).setContent(content).setSource(source).setStatus(0));
            }
            return chunks;
        });
        when(chunkSplitter.split(any(), any())).thenAnswer(invocation -> {
            String content = invocation.getArgument(1);
            return new AiKnowledgeChunkSplitRespBO().setChunks(List.of(content.split("\n"))).setOverlapTokens(50)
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
                .setElementCount(5).setTableCount(1).setParseSnapshot(Map.of("engine", 1))
                .setEngineMetadata(Map.of("k", "v"));
    }

    // ========== 成功 ==========

    @Test
    public void testProcess_fullSuccess() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(parseResult("第一段\n第二段"));
        AiKnowledgeDocumentImageDO image = new AiKnowledgeDocumentImageDO().setId(7L);
        when(documentImageService.saveKnowledgeDocumentImageList(any(), any(), any())).thenReturn(new ArrayList<>(List.of(image)));
        when(documentImageService.buildKnowledgeDocumentImageChunkList(any(), any())).thenReturn(List.of(
                new AiKnowledgeImageChunkRespBO().setImageId(7L).setContent("图 1 流程图")));

        processService.process(document.getId(), true);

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
        assertEquals(Map.of("engine", 1), done.getProcessMetadata().getParseSnapshot());
        assertEquals(Map.of("k", "v"), done.getProcessMetadata().getEngineMetadata());
        assertEquals("semantic", done.getProcessMetadata().getSplitter());
        assertEquals(50, done.getChunkOverlapTokens());
        // 先清理旧分段 → 文本分段 → 图片分段（绑定）→ 向量化 + 索引
        verify(chunkService).deleteKnowledgeChunkByDocumentId(document.getId());
        verify(chunkService).createKnowledgeChunkList(any(), eq(List.of("第一段", "第二段")), eq(AiKnowledgeChunkSourceEnum.TEXT.getValue()));
        verify(chunkService).createKnowledgeChunkList(any(), eq(List.of("图 1 流程图")), eq(AiKnowledgeChunkSourceEnum.IMAGE.getValue()));
        verify(documentImageService).updateKnowledgeDocumentImageChunkId(eq(7L), any());
        ArgumentCaptor<List<AiKnowledgeChunkDO>> indexed = ArgumentCaptor.forClass(List.class);
        verify(chunkService).indexKnowledgeChunkList(any(), indexed.capture());
        assertEquals(3, indexed.getValue().size());
    }

    @Test
    public void testProcess_statusFlowParsingThenProcessing() {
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

        processService.process(document.getId(), true);

        assertEquals(List.of(AiKnowledgeProcessStatusEnum.PARSING.getValue(), AiKnowledgeProcessStatusEnum.PROCESSING.getValue()), seen);
    }

    // ========== 仅重切 ==========

    @Test
    public void testProcess_rechunkOnly_doesNotParse() {
        AiKnowledgeDocumentDO document = insertDocument("已有正文", AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(documentImageService.getKnowledgeDocumentImageListByDocumentId(document.getId())).thenReturn(new ArrayList<>());

        processService.process(document.getId(), false);

        verify(parseCache, never()).parse(any(), any(), anyBoolean(), any());
        verify(documentImageService, never()).saveKnowledgeDocumentImageList(any(), any(), any());
        verify(chunkSplitter).split(any(), eq("已有正文"));
        AiKnowledgeDocumentDO done = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), done.getProcessStatus());
        assertEquals("已有正文", done.getContent());
    }

    @Test
    public void testProcess_rechunkWithoutContentFallsBackToParse() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(parseResult("补解析"));

        processService.process(document.getId(), false);

        verify(parseCache).parse(any(), any(), eq(true), any()); // 重切不要求重新解析 → 使用缓存
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), documentMapper.selectById(document.getId()).getProcessStatus());
    }

    @Test
    public void testProcess_reparseBypassesCache() {
        AiKnowledgeDocumentDO document = insertDocument("旧正文", AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(parseResult("新正文"));

        processService.process(document.getId(), true);

        verify(parseCache).parse(any(), any(), eq(false), any()); // 重新解析不用缓存
        assertEquals("新正文", documentMapper.selectById(document.getId()).getContent());
    }

    // ========== 失败 ==========

    @Test
    public void testProcess_parseFailure_marksFailedWithMessage() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenThrow(exception(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL));

        processService.process(document.getId(), true);

        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertEquals("文件下载失败!", failed.getProcessErrorMessage()); // 业务异常的可展示消息
        assertNotNull(failed.getProcessDuration());
        verify(chunkService, atLeastOnce()).deleteKnowledgeChunkByDocumentId(document.getId()); // 清理半成品
        verify(chunkService, never()).indexKnowledgeChunkList(any(), any());
    }

    @Test
    public void testProcess_unexpectedExceptionMessageAndRetryClearsError() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenThrow(new IllegalStateException("连接被重置"));

        processService.process(document.getId(), true);
        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertEquals("处理失败：连接被重置", failed.getProcessErrorMessage());

        // 重试：开始处理时清空失败消息，成功后依然为空
        doReturn(parseResult("正文")).when(parseCache).parse(any(), any(), anyBoolean(), any());
        processService.process(document.getId(), true);
        AiKnowledgeDocumentDO done = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), done.getProcessStatus());
        assertEquals("", done.getProcessErrorMessage());
    }

    @Test
    public void testProcess_emptyContentFails() {
        AiKnowledgeDocumentDO document = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenReturn(new AiKnowledgeDocumentParseRespBO().setContent("  "));

        processService.process(document.getId(), true);

        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertEquals("文档内容为空!", failed.getProcessErrorMessage());
    }

    @Test
    public void testProcess_smartChunkFailureMarksFailedWithoutFallback() {
        AiKnowledgeDocumentDO document = insertDocument("正文", AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        doThrow(new ServiceException(1_040_009_204, "智能分段失败：模型返回的序号 9 超出范围，可改用自动分段后重试"))
                .when(chunkSplitter).split(any(), any());

        processService.process(document.getId(), false);

        AiKnowledgeDocumentDO failed = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.FAILED.getValue(), failed.getProcessStatus());
        assertTrue(failed.getProcessErrorMessage().contains("智能分段失败"));
        verify(chunkService, never()).createKnowledgeChunkList(any(), anyList(), any()); // 不静默回退
    }

    @Test
    public void testProcess_documentGone_ignored() {
        processService.process(9999L, true);
        verifyNoInteractions(parseCache, chunkService);
    }

    // ========== 覆盖导入 ==========

    @Test
    public void testProcess_overwrite_deletesOldDocumentOnlyAfterSuccess() {
        AiKnowledgeDocumentDO old = insertDocument("旧", AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), null);
        AiKnowledgeDocumentDO newer = insertDocument(null, AiKnowledgeProcessStatusEnum.PENDING.getValue(), null);
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(newer.getId()).setReplaceDocumentId(old.getId()));

        // 失败：旧文档保留，待替换标记保留以便重试
        when(parseCache.parse(any(), any(), anyBoolean(), any())).thenThrow(new IllegalStateException("x"));
        processService.process(newer.getId(), true);
        verify(documentService, never()).deleteKnowledgeDocument(any());
        assertEquals(old.getId(), documentMapper.selectById(newer.getId()).getReplaceDocumentId());

        // 新文档成功、删除旧文档失败：新文档仍为处理完成，标记保留
        doReturn(parseResult("新")).when(parseCache).parse(any(), any(), anyBoolean(), any());
        doThrow(new IllegalStateException("删除失败")).when(documentService).deleteKnowledgeDocument(old.getId());
        processService.process(newer.getId(), true);
        AiKnowledgeDocumentDO afterDeleteFail = documentMapper.selectById(newer.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), afterDeleteFail.getProcessStatus());
        assertEquals(old.getId(), afterDeleteFail.getReplaceDocumentId());

        // 再次处理、删除成功：清空标记
        doNothing().when(documentService).deleteKnowledgeDocument(old.getId());
        processService.process(newer.getId(), true);
        verify(documentService, times(2)).deleteKnowledgeDocument(old.getId());
        assertNull(documentMapper.selectById(newer.getId()).getReplaceDocumentId());
    }

    // ========== 预览 ==========

    @Test
    public void testSplitContent_preview() {
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        when(parseCache.parse(eq(knowledge), any(), eq(true), any())).thenReturn(new AiKnowledgeDocumentParseRespBO().setContent("甲乙丙"));
        // setUp 已给 split 打了按行分段的桩，这里用 doReturn 覆盖，避免打桩时触发它
        doReturn(new AiKnowledgeChunkSplitRespBO().setChunks(List.of("甲", "乙丙")))
                .when(chunkSplitter).split(any(), eq("甲乙丙"));
        AiKnowledgeChunkSplitReqVO reqVO = new AiKnowledgeChunkSplitReqVO();
        reqVO.setKnowledgeId(knowledge.getId());
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setChunkStrategy(2);
        reqVO.setDelimiter("|");

        List<AiKnowledgeChunkDO> chunks = processService.splitContent(reqVO);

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
    public void testEstimateSplitModelCalls_smartUsesSplitterEstimateWithoutCallingModel() {
        String content = "这是一句话。".repeat(3000);
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        when(parseCache.parse(eq(knowledge), any(), eq(true), any())).thenReturn(new AiKnowledgeDocumentParseRespBO().setContent(content));
        AiKnowledgeChunkSplitReqVO reqVO = new AiKnowledgeChunkSplitReqVO();
        reqVO.setKnowledgeId(knowledge.getId());
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setChunkStrategy(4);
        reqVO.setChunkModelId(7L);

        int calls = processService.estimateSplitModelCalls(reqVO);

        assertEquals(AiKnowledgeSmartChunkSplitter.estimateCalls(content), calls);
        assertTrue(calls >= 1);
        verify(chunkSplitter, never()).split(any(), anyString()); // 只估算，不分段、不调用模型
    }

    @Test
    public void testEstimateSplitModelCalls_nonSmartIsZero() {
        when(knowledgeService.validateKnowledgeExists(knowledge.getId())).thenReturn(knowledge);
        AiKnowledgeChunkSplitReqVO reqVO = new AiKnowledgeChunkSplitReqVO();
        reqVO.setKnowledgeId(knowledge.getId());
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setChunkStrategy(1);

        assertEquals(0, processService.estimateSplitModelCalls(reqVO));
        verify(parseCache, never()).parse(any(), any(), anyBoolean(), any()); // 非智能不需要解析
    }

    // ========== 解析 ==========

    /**
     * 解析（下载、内置解析、Docling）与 Docling 状态的单元测试
     *
     * 与外层用例的差异：被测对象是每个用例新建的 {@link AiKnowledgeDocumentIndexServiceImpl}（不是容器里的单例），
     * 因为它持有 Docling 客户端与状态缓存，而每个用例的 Docling 地址、开关、图片上限都不同；解析也不经过外层 mock 的解析缓存。
     * 文件下载通过 Mock {@link HttpUtil#downloadBytes(String)} 模拟，docling-serve 由本地 HttpServer 模拟；不是真实 Docling 验收。
     */
    @Nested
    class ParseTest {

        private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};

        private MockedStatic<HttpUtil> httpUtilMock;
        private HttpServer doclingServer;
        private volatile byte[] fileBytes = "第一段正文\n第二段正文".getBytes(StandardCharsets.UTF_8);
        private volatile int doclingSubmitStatus = 200;
        private final List<String> doclingSubmits = new CopyOnWriteArrayList<>();
        private final AtomicInteger doclingHealthRequests = new AtomicInteger();
        private volatile long doclingHealthDelayMillis = 0;

        private AiKnowledgeDocumentIndexServiceImpl service;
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

            service = new AiKnowledgeDocumentIndexServiceImpl();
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
            byte[] body = exchange.getRequestBody().readAllBytes();
            int status = 200;
            String response = "{}";
            switch (path) {
                case "/health", "/ready" -> {
                    if ("/health".equals(path)) {
                        doclingHealthRequests.incrementAndGet();
                        sleepQuietly(doclingHealthDelayMillis);
                    }
                    response = "{\"status\":\"ok\"}";
                }
                case "/version" -> response = "{\"docling-serve\":\"1.5.0\"}";
                case "/v1/convert/file/async" -> {
                    doclingSubmits.add(new String(body, StandardCharsets.ISO_8859_1));
                    status = doclingSubmitStatus;
                    response = "{\"task_id\":\"t1\",\"task_status\":\"pending\"}";
                }
                case "/v1/status/poll/t1" -> response = "{\"task_status\":\"success\"}";
                case "/v1/result/t1" -> response = doclingResult();
                default -> status = 404;
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }

        private static void sleepQuietly(long millis) {
            if (millis <= 0) {
                return;
            }
            try {
                Thread.sleep(millis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        private static String doclingResult() {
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
            var snapshot = result.getParseSnapshot();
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
            assertEquals(List.of(), result.getParseSnapshot().get("ocrLang"), "扫描页 OCR 关闭时不发送语言");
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
