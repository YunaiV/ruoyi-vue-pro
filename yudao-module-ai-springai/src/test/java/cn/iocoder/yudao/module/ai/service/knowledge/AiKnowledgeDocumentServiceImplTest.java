package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.ai.dal.redis.knowledge.AiKnowledgeDocumentLockRedisDAO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentProcessRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDocumentDuplicateTypeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDocumentImportResultEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.KNOWLEDGE_DOCUMENT_IMPORT_LOCK;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeDocumentServiceImpl} 的单元测试：去重四种策略与三种动作、导入预览与提交复查、处理状态与重试、批量删除、预览
 *
 * @author 芋道源码
 */
@Import({AiKnowledgeDocumentServiceImpl.class, AiKnowledgeChunkSplitter.class, YudaoAiProperties.class,
        AiKnowledgeDocumentLockRedisDAO.class})
public class AiKnowledgeDocumentServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long KNOWLEDGE_ID = 1L;
    private static final Long USER_ID = 1L;
    private static final String TEXT_A = "文档 A 的正文";
    private static final String TEXT_B = "文档 B 的正文";

    @Resource
    private AiKnowledgeDocumentServiceImpl documentService;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;
    @Resource
    private RedissonClient redissonClient;

    @MockitoBean
    private AiKnowledgeService knowledgeService;
    @MockitoBean
    private AiKnowledgeChunkService chunkService;
    @MockitoBean
    private AiKnowledgeIndexService processService;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private AiModelService modelService;

    private AiKnowledgeDO knowledge;
    private final List<String> events = new CopyOnWriteArrayList<>();

    @BeforeEach
    public void setUp() {
        knowledge = new AiKnowledgeDO().setId(KNOWLEDGE_ID).setName("库");
        // importDocuments 在事务内重新读取知识库：登记提交回调，记录提交时是否仍持有真实的知识库导入锁
        when(knowledgeService.validateKnowledgeExists(KNOWLEDGE_ID)).thenAnswer(invocation -> {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {
                        events.add(getKnowledgeLock().isHeldByCurrentThread() ? "commit" : "commit-without-lock");
                    }

                });
            }
            return knowledge;
        });
        login();
        // 异步处理触发时，文档必须已经写入并提交
        doAnswer(invocation -> {
            events.add(events.contains("commit") && documentMapper.selectById(invocation.<Long>getArgument(0)) != null
                    ? "async" : "async-before-commit");
            return null;
        }).when(processService).processKnowledgeDocumentAsync(any(), anyBoolean());
        // 默认：按 URL 返回固定内容
        mockParse("https://x/a.txt", TEXT_A);
        mockParse("https://x/b.txt", TEXT_B);
        mockParse("https://x/a-copy.txt", TEXT_A);
    }

    private void mockParse(String url, String content) {
        when(processService.parseKnowledgeDocument(eq(knowledge), argThatUrl(url), anyBoolean()))
                .thenReturn(new AiKnowledgeDocumentParseRespBO().setContent(content));
    }

    private static AiKnowledgeDocumentDO argThatUrl(String url) {
        return org.mockito.ArgumentMatchers.argThat(document -> document != null && url.equals(document.getUrl()));
    }

    private void dedup(AiKnowledgeDedupStrategyEnum strategy, AiKnowledgeDedupActionEnum action) {
        knowledge.setDedupConfig(new AiKnowledgeDO.DedupConfig().setStrategy(strategy.getValue()).setAction(action.getValue()));
    }

    private AiKnowledgeDocumentDO insertDocument(String name, String content, Integer processStatus) {
        AiKnowledgeDocumentDO document = new AiKnowledgeDocumentDO().setKnowledgeId(KNOWLEDGE_ID).setName(name)
                .setUrl("https://x/" + name).setContent(content)
                .setContentHash(content != null ? DigestUtil.sha256Hex(content) : null)
                .setContentLength(0).setTokens(0).setRetrievalCount(0).setChunkCount(0).setImageCount(0)
                .setProcessStatus(processStatus).setChunkStrategy(1).setChunkMaxTokens(800).setSource(10);
        documentMapper.insert(document);
        return document;
    }

    @AfterEach
    public void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void login() {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(USER_ID), new MockHttpServletRequest());
    }

    /**
     * 获得知识库的文档导入锁，与被测 DAO 使用同一个 key
     */
    private RLock getKnowledgeLock() {
        return redissonClient.getLock(String.format(KNOWLEDGE_DOCUMENT_IMPORT_LOCK,
                TenantContextHolder.getTenantId(), KNOWLEDGE_ID));
    }

    private static AiKnowledgeDocumentImportPreviewReqVO previewReq(String... namesAndUrls) {
        AiKnowledgeDocumentImportPreviewReqVO reqVO = new AiKnowledgeDocumentImportPreviewReqVO().setKnowledgeId(KNOWLEDGE_ID);
        reqVO.setList(new ArrayList<>());
        for (int i = 0; i < namesAndUrls.length; i += 2) {
            AiKnowledgeDocumentImportPreviewReqVO.Document doc = new AiKnowledgeDocumentImportPreviewReqVO.Document();
            doc.setName(namesAndUrls[i]);
            doc.setUrl(namesAndUrls[i + 1]);
            reqVO.getList().add(doc);
        }
        return reqVO;
    }

    private static AiKnowledgeDocumentCreateListReqVO createListReq(String... namesAndUrls) {
        AiKnowledgeDocumentCreateListReqVO reqVO = new AiKnowledgeDocumentCreateListReqVO();
        reqVO.setKnowledgeId(KNOWLEDGE_ID);
        reqVO.setChunkMaxTokens(800);
        reqVO.setList(new ArrayList<>());
        for (int i = 0; i < namesAndUrls.length; i += 2) {
            AiKnowledgeDocumentCreateListReqVO.Document doc = new AiKnowledgeDocumentCreateListReqVO.Document();
            doc.setName(namesAndUrls[i]);
            doc.setUrl(namesAndUrls[i + 1]);
            reqVO.getList().add(doc);
        }
        return reqVO;
    }

    @Test
    public void testPreview_byContent_reject() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.REJECT);
        AiKnowledgeDocumentDO exist = insertDocument("old.txt", TEXT_A, 3);

        // 文件名不同、内容相同：按内容命中
        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("new.txt", "https://x/a.txt", "b.txt", "https://x/b.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.REJECT.getValue(), result.get(0).getResult());
        assertTrue(result.get(0).getDuplicated());
        assertEquals(AiKnowledgeDocumentDuplicateTypeEnum.CONTENT.getValue(), result.get(0).getDuplicateType());
        assertEquals(exist.getId(), result.get(0).getMatchedDocumentId());
        assertEquals(DigestUtil.sha256Hex(TEXT_A), result.get(0).getContentHash()); // 解析文本的 SHA-256
        // 另一个文件无重复
        assertEquals(AiKnowledgeDocumentImportResultEnum.IMPORT.getValue(), result.get(1).getResult());
        assertFalse(result.get(1).getDuplicated());
    }

    @Test
    public void testPreview_byName_doesNotParse() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME, AiKnowledgeDedupActionEnum.SKIP);
        insertDocument("same.txt", TEXT_B, 3);

        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("same.txt", "https://x/a.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.SKIP.getValue(), result.get(0).getResult());
        assertEquals(AiKnowledgeDocumentDuplicateTypeEnum.NAME.getValue(), result.get(0).getDuplicateType());
        verify(processService, never()).parseKnowledgeDocument(any(), any(), anyBoolean()); // 只按文件名，不需要解析
    }

    @Test
    public void testPreview_none_importsWithoutParsing() {
        dedup(AiKnowledgeDedupStrategyEnum.NONE, AiKnowledgeDedupActionEnum.REJECT);
        insertDocument("same.txt", TEXT_A, 3);

        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("same.txt", "https://x/a.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.IMPORT.getValue(), result.get(0).getResult());
        assertFalse(result.get(0).getDuplicated());
        verify(processService, never()).parseKnowledgeDocument(any(), any(), anyBoolean());
    }

    @Test
    public void testPreview_nullConfigDefaultsToContentReject() {
        knowledge.setDedupConfig(null); // 整列为空按默认：按内容 + 拒绝
        insertDocument("old.txt", TEXT_A, 3);

        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("new.txt", "https://x/a.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.REJECT.getValue(), result.get(0).getResult());
    }

    @Test
    public void testPreview_nameOrContent_bothTypes() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT, AiKnowledgeDedupActionEnum.SKIP);
        insertDocument("a.txt", TEXT_A, 3);
        insertDocument("other.txt", TEXT_B, 3);

        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("a.txt", "https://x/a.txt", // 文件名 + 内容都命中同一份
                        "a.txt", "https://x/b.txt", // 文件名命中 a.txt，内容命中 other.txt（但本批已有 a.txt，所以是批内重复）
                        "c.txt", "https://x/b.txt")); // 内容命中 other.txt

        assertEquals(AiKnowledgeDocumentDuplicateTypeEnum.NAME_AND_CONTENT.getValue(), result.get(0).getDuplicateType());
        assertEquals(AiKnowledgeDocumentDuplicateTypeEnum.BATCH.getValue(), result.get(1).getDuplicateType());
        assertEquals(AiKnowledgeDocumentDuplicateTypeEnum.CONTENT.getValue(), result.get(2).getDuplicateType());
    }

    @Test
    public void testPreview_batchDuplicates_importFirstOnly() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.REJECT);

        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("1.txt", "https://x/a.txt", "2.txt", "https://x/a-copy.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.IMPORT.getValue(), result.get(0).getResult());
        // 批内重复：无论动作是什么，只导入第一份，后面的跳过（不会整批拒绝）
        assertEquals(AiKnowledgeDocumentImportResultEnum.SKIP.getValue(), result.get(1).getResult());
        assertEquals(AiKnowledgeDocumentDuplicateTypeEnum.BATCH.getValue(), result.get(1).getDuplicateType());
    }

    @Test
    public void testPreview_parseFailureDoesNotBlock() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.REJECT);
        when(processService.parseKnowledgeDocument(eq(knowledge), argThatUrl("https://x/bad.txt"), anyBoolean())).thenThrow(new IllegalStateException("解析炸了"));

        List<AiKnowledgeDocumentImportPreviewRespVO> result = documentService.previewKnowledgeDocumentImport(
                previewReq("bad.txt", "https://x/bad.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.IMPORT.getValue(), result.get(0).getResult());
        assertEquals("解析炸了", result.get(0).getParseError());
        assertNull(result.get(0).getContentHash());
    }

    @Test
    public void testPreview_overwrite_uniqueMatch() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        AiKnowledgeDocumentDO exist = insertDocument("old.txt", TEXT_A, 3);

        AiKnowledgeDocumentImportPreviewRespVO resp = documentService.previewKnowledgeDocumentImport(
                previewReq("new.txt", "https://x/a.txt")).get(0);

        assertEquals(AiKnowledgeDocumentImportResultEnum.OVERWRITE.getValue(), resp.getResult());
        assertEquals(exist.getId(), resp.getMatchedDocumentId());
        assertTrue(resp.getMessage().contains("old.txt")); // 预览里写明旧文档
    }

    @Test
    public void testPreview_overwrite_multipleMatchesNotImported() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        insertDocument("a.txt", TEXT_B, 3); // 文件名命中
        insertDocument("other.txt", TEXT_A, 3); // 内容命中另一份

        AiKnowledgeDocumentImportPreviewRespVO resp = documentService.previewKnowledgeDocumentImport(
                previewReq("a.txt", "https://x/a.txt")).get(0);

        assertEquals(AiKnowledgeDocumentImportResultEnum.CONFLICT.getValue(), resp.getResult());
        assertNull(resp.getMatchedDocumentId());
    }

    @Test
    public void testPreview_overwrite_oldDocumentProcessingNotImported() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        insertDocument("old.txt", TEXT_A, AiKnowledgeProcessStatusEnum.PROCESSING.getValue());

        AiKnowledgeDocumentImportPreviewRespVO resp = documentService.previewKnowledgeDocumentImport(
                previewReq("new.txt", "https://x/a.txt")).get(0);

        assertEquals(AiKnowledgeDocumentImportResultEnum.CONFLICT.getValue(), resp.getResult());
        assertTrue(resp.getMessage().contains("处理中"));
    }

    @Test
    public void testCreateList_reject_wholeBatchNotSubmitted() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.REJECT);
        insertDocument("old.txt", TEXT_A, 3);

        assertServiceException(() -> documentService.createKnowledgeDocumentList(
                createListReq("dup.txt", "https://x/a.txt", "ok.txt", "https://x/b.txt")),
                KNOWLEDGE_DOCUMENT_DUPLICATE, "dup.txt");

        assertEquals(1L, documentMapper.selectCount()); // 一份都没提交
        verify(processService, never()).processKnowledgeDocumentAsync(any(), anyBoolean()); // 预解析走 parseKnowledgeDocument，但不触发处理
    }

    @Test
    public void testCreateList_skip_importsTheRest() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.SKIP);
        insertDocument("old.txt", TEXT_A, 3);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(
                createListReq("dup.txt", "https://x/a.txt", "ok.txt", "https://x/b.txt"));

        assertEquals(1, resp.getIds().size());
        assertEquals(AiKnowledgeDocumentImportResultEnum.SKIP.getValue(), resp.getItems().get(0).getResult());
        assertNull(resp.getItems().get(0).getDocumentId());
        assertEquals(AiKnowledgeDocumentImportResultEnum.IMPORT.getValue(), resp.getItems().get(1).getResult());
        // 新文档：待处理，写入分段规则、内容哈希、导入方式、文件类型；并触发异步处理
        AiKnowledgeDocumentDO created = documentMapper.selectById(resp.getIds().get(0));
        assertEquals("ok.txt", created.getName());
        assertEquals(AiKnowledgeProcessStatusEnum.PENDING.getValue(), created.getProcessStatus());
        assertEquals(AiKnowledgeChunkStrategyEnum.AUTO.getValue(), created.getChunkStrategy());
        assertEquals(800, created.getChunkMaxTokens());
        assertEquals(10, created.getSource());
        assertEquals("txt", created.getFileType());
        assertEquals(DigestUtil.sha256Hex(TEXT_B), created.getContentHash());
        assertEquals(0, created.getChunkCount());
        verify(processService).processKnowledgeDocumentAsync(eq(created.getId()), eq(true));
    }

    @Test
    public void testCreateList_overwrite_recordsReplaceDocument() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        AiKnowledgeDocumentDO old = insertDocument("old.txt", TEXT_A, 3);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(
                createListReq("new.txt", "https://x/a.txt"));

        assertEquals(AiKnowledgeDocumentImportResultEnum.OVERWRITE.getValue(), resp.getItems().get(0).getResult());
        AiKnowledgeDocumentDO created = documentMapper.selectById(resp.getIds().get(0));
        assertEquals(old.getId(), created.getReplaceDocumentId());
        // 新文档处理成功前，旧文档保留
        assertNotNull(documentMapper.selectById(old.getId()));
    }

    @Test
    public void testCreateList_chunkRuleValidated() {
        dedup(AiKnowledgeDedupStrategyEnum.NONE, AiKnowledgeDedupActionEnum.REJECT);
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReq("a.txt", "https://x/a.txt");
        reqVO.setChunkStrategy(AiKnowledgeChunkStrategyEnum.DELIMITER.getValue()); // 缺分隔符
        assertServiceException(() -> documentService.createKnowledgeDocumentList(reqVO),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "按分隔符分段时，分隔符不能为空");

        // 与当前方式无关的字段保存为空
        AiKnowledgeDocumentCreateListReqVO regexReq = createListReq("a.txt", "https://x/a.txt");
        regexReq.setChunkStrategy(AiKnowledgeChunkStrategyEnum.REGEX.getValue());
        regexReq.setChunkRegex("(?m)^# ");
        regexReq.setDelimiter("---");
        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(regexReq);
        AiKnowledgeDocumentDO created = documentMapper.selectById(resp.getIds().get(0));
        assertEquals("(?m)^# ", created.getChunkRegex());
        assertNull(created.getDelimiter());
    }

    @Test
    public void testCreateKnowledgeDocument_single() {
        dedup(AiKnowledgeDedupStrategyEnum.NONE, AiKnowledgeDedupActionEnum.REJECT);
        AiKnowledgeDocumentCreateReqVO reqVO = new AiKnowledgeDocumentCreateReqVO();
        reqVO.setKnowledgeId(KNOWLEDGE_ID);
        reqVO.setName("a.pdf");
        reqVO.setUrl("https://x/a.txt");
        reqVO.setChunkMaxTokens(500);
        reqVO.setFileSize(1024L);

        Long id = documentService.createKnowledgeDocument(reqVO);

        AiKnowledgeDocumentDO created = documentMapper.selectById(id);
        assertEquals("pdf", created.getFileType());
        assertEquals(1024L, created.getFileSize());
        assertEquals(500, created.getChunkMaxTokens());
    }

    /**
     * 按导入预览的结果构造提交请求：带上预览时的去重设置、每个文件的结论与命中文档
     */
    private AiKnowledgeDocumentCreateListReqVO createListReqByPreview(String... namesAndUrls) {
        List<AiKnowledgeDocumentImportPreviewRespVO> preview = documentService.previewKnowledgeDocumentImport(previewReq(namesAndUrls));
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReq(namesAndUrls);
        reqVO.setExpectedDedupStrategy(preview.get(0).getDedupStrategy());
        reqVO.setExpectedDedupAction(preview.get(0).getDedupAction());
        for (int i = 0; i < preview.size(); i++) {
            reqVO.getList().get(i).setExpectedResult(preview.get(i).getResult());
            reqVO.getList().get(i).setExpectedMatchedDocumentId(preview.get(i).getMatchedDocumentId());
        }
        return reqVO;
    }

    @Test
    public void testCreateList_expected_unchanged_importsAndOverwrites() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        AiKnowledgeDocumentDO old = insertDocument("old.txt", TEXT_A, 3);
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReqByPreview("new.txt", "https://x/a.txt", "ok.txt", "https://x/b.txt");

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(reqVO);

        assertEquals(2, resp.getIds().size());
        assertFalse(resp.getItems().get(0).getChanged());
        assertFalse(resp.getItems().get(1).getChanged());
        assertEquals(old.getId(), documentMapper.selectById(resp.getIds().get(0)).getReplaceDocumentId());
    }

    @Test
    public void testCreateList_expected_newDuplicateAppears_onlyThatFileNotImported() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        // 预览时两个文件都没有重复
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReqByPreview("a.txt", "https://x/a.txt", "b.txt", "https://x/b.txt");
        // 预览之后，库里新增了一份与 a.txt 内容相同的文档
        AiKnowledgeDocumentDO appeared = insertDocument("appeared.txt", TEXT_A, 3);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(reqVO);

        // a.txt：结论由导入变为覆盖，不入库、不记录待替换、不触发处理
        AiKnowledgeDocumentCreateListRespVO.Item changed = resp.getItems().get(0);
        assertTrue(changed.getChanged());
        assertNull(changed.getDocumentId());
        assertEquals(AiKnowledgeDocumentImportResultEnum.OVERWRITE.getValue(), changed.getResult());
        // b.txt：没有变化，正常导入
        assertFalse(resp.getItems().get(1).getChanged());
        assertEquals(ImmutableList.of(resp.getItems().get(1).getDocumentId()), resp.getIds());
        assertEquals(2L, documentMapper.selectCount());
        assertNotNull(documentMapper.selectById(appeared.getId()));
        verify(processService, times(1)).processKnowledgeDocumentAsync(any(), anyBoolean());

        // 重新预览确认后，只提交变化的文件：按新的结论覆盖
        AiKnowledgeDocumentCreateListRespVO retry = documentService.createKnowledgeDocumentList(
                createListReqByPreview("a.txt", "https://x/a.txt"));
        assertFalse(retry.getItems().get(0).getChanged());
        assertEquals(appeared.getId(), documentMapper.selectById(retry.getIds().get(0)).getReplaceDocumentId());
    }

    @Test
    public void testCreateList_expected_overwriteTargetChanged_notImported() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.OVERWRITE);
        AiKnowledgeDocumentDO targetA = insertDocument("target-a.txt", TEXT_A, 3);
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReqByPreview("new.txt", "https://x/a.txt");
        assertEquals(targetA.getId(), reqVO.getList().get(0).getExpectedMatchedDocumentId());
        // 预览之后，覆盖对象由 A 换成 B：结论仍是覆盖，但命中的文档变了
        documentMapper.deleteById(targetA.getId());
        AiKnowledgeDocumentDO targetB = insertDocument("target-b.txt", TEXT_A, 3);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(reqVO);

        assertTrue(resp.getItems().get(0).getChanged());
        assertTrue(resp.getIds().isEmpty());
        assertEquals(1L, documentMapper.selectCount());
        assertNotNull(documentMapper.selectById(targetB.getId()));
        verify(processService, never()).processKnowledgeDocumentAsync(any(), anyBoolean());
    }

    @Test
    public void testCreateList_expected_dedupConfigChanged_wholeBatchNotImported() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME, AiKnowledgeDedupActionEnum.SKIP);
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReqByPreview("a.txt", "https://x/a.txt", "b.txt", "https://x/b.txt");
        // 预览之后，知识库的冲突动作被修改：每个文件的结论没变，也要重新确认
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME, AiKnowledgeDedupActionEnum.OVERWRITE);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(reqVO);

        assertTrue(resp.getIds().isEmpty());
        assertTrue(resp.getItems().stream().allMatch(AiKnowledgeDocumentCreateListRespVO.Item::getChanged));
        assertEquals(0L, documentMapper.selectCount());
        verify(processService, never()).processKnowledgeDocumentAsync(any(), anyBoolean());
    }

    @Test
    public void testCreateList_expected_rejectAppears_returnsChangedInsteadOfError() {
        dedup(AiKnowledgeDedupStrategyEnum.BY_CONTENT, AiKnowledgeDedupActionEnum.REJECT);
        AiKnowledgeDocumentCreateListReqVO reqVO = createListReqByPreview("a.txt", "https://x/a.txt", "b.txt", "https://x/b.txt");
        insertDocument("appeared.txt", TEXT_A, 3);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(reqVO);

        // 拒绝动作：整批不提交，全部交回重新确认
        assertTrue(resp.getIds().isEmpty());
        assertTrue(resp.getItems().stream().allMatch(AiKnowledgeDocumentCreateListRespVO.Item::getChanged));
        assertEquals(AiKnowledgeDocumentImportResultEnum.REJECT.getValue(), resp.getItems().get(0).getResult());
        assertEquals(1L, documentMapper.selectCount());
    }

    @Test
    public void testCreateList_asyncTriggeredAfterCommit_underKnowledgeLock() {
        dedup(AiKnowledgeDedupStrategyEnum.NONE, AiKnowledgeDedupActionEnum.REJECT);

        AiKnowledgeDocumentCreateListRespVO resp = documentService.createKnowledgeDocumentList(
                createListReq("a.txt", "https://x/a.txt", "b.txt", "https://x/b.txt"));

        assertEquals(ImmutableList.of("commit", "async", "async"), events); // 持有该知识库的锁提交，再逐个触发异步
        assertEquals(2, resp.getIds().size());
        assertFalse(getKnowledgeLock().isLocked(), "导入完成后释放锁");
    }

    @Test
    public void testCreateList_insertFail_rollbackAndUnlock() {
        dedup(AiKnowledgeDedupStrategyEnum.NONE, AiKnowledgeDedupActionEnum.REJECT);
        // 第二个文件名超过字段长度，入库失败
        String longName = StrUtil.repeat("a", 300) + ".txt";

        assertThrows(Exception.class, () -> documentService.createKnowledgeDocumentList(
                createListReq("a.txt", "https://x/a.txt", longName, "https://x/b.txt")));

        assertEquals(0L, documentMapper.selectCount(), "同一事务：第一个文件也要回滚");
        assertTrue(events.isEmpty(), "未提交，不触发异步处理");
        verify(processService, never()).processKnowledgeDocumentAsync(any(), anyBoolean());
        assertFalse(getKnowledgeLock().isLocked(), "异常时也要释放锁");
    }

    @Test
    public void testCreateList_concurrentSubmitsOfSameName_skipOnlyImportsOnce() throws Exception {
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME, AiKnowledgeDedupActionEnum.SKIP);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<AiKnowledgeDocumentCreateListRespVO>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    login();
                    return documentService.createKnowledgeDocumentList(createListReq("same.txt", "https://x/a.txt"));
                }));
            }
            start.countDown();
            int imported = 0;
            int skipped = 0;
            for (Future<AiKnowledgeDocumentCreateListRespVO> future : futures) {
                int result = future.get(30, TimeUnit.SECONDS).getItems().get(0).getResult();
                imported += result == AiKnowledgeDocumentImportResultEnum.IMPORT.getValue() ? 1 : 0;
                skipped += result == AiKnowledgeDocumentImportResultEnum.SKIP.getValue() ? 1 : 0;
            }
            assertEquals(1, imported);
            assertEquals(3, skipped);
            assertEquals(1L, documentMapper.selectCount()); // 并发提交也只有一份
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testCreateList_concurrentSubmitsOfSameName_rejectOnlyOneSucceeds() throws Exception {
        dedup(AiKnowledgeDedupStrategyEnum.BY_NAME, AiKnowledgeDedupActionEnum.REJECT);
        ExecutorService executor = Executors.newFixedThreadPool(3);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    login();
                    try {
                        documentService.createKnowledgeDocumentList(createListReq("same.txt", "https://x/a.txt"));
                        return true;
                    } catch (ServiceException ex) {
                        assertEquals(KNOWLEDGE_DOCUMENT_DUPLICATE.getCode(), ex.getCode());
                        return false;
                    }
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> future : futures) {
                succeeded += future.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }
            assertEquals(1, succeeded);
            assertEquals(1L, documentMapper.selectCount());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testMapper_updateByIdAndProcessStatusInOrUpdateTimeLt_isCas() {
        AiKnowledgeDocumentDO failed = insertDocument("a.txt", TEXT_A, AiKnowledgeProcessStatusEnum.FAILED.getValue());
        List<Integer> statuses = Arrays.asList(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(),
                AiKnowledgeProcessStatusEnum.FAILED.getValue()); // 允许抢占的状态：不在处理中
        LocalDateTime minUpdateTime = LocalDateTime.now().minusMinutes(30);
        AiKnowledgeDocumentDO pending = new AiKnowledgeDocumentDO().setId(failed.getId())
                .setProcessStatus(AiKnowledgeProcessStatusEnum.PENDING.getValue());

        assertEquals(1, documentMapper.updateByIdAndProcessStatusInOrUpdateTimeLt(pending, statuses, minUpdateTime)); // 第一个抢占成功
        assertEquals(0, documentMapper.updateByIdAndProcessStatusInOrUpdateTimeLt(pending, statuses, minUpdateTime)); // 第二个（待处理）失败

        // 处理中但长时间无心跳：视为任务丢失，允许重新抢占
        documentMapper.update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getId, failed.getId())
                .set(AiKnowledgeDocumentDO::getUpdateTime, LocalDateTime.now().minusHours(2)));
        assertEquals(1, documentMapper.updateByIdAndProcessStatusInOrUpdateTimeLt(pending, statuses, minUpdateTime));

        // 心跳刷新更新时间后，不再被视为丢失
        documentMapper.update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getId, failed.getId())
                .set(AiKnowledgeDocumentDO::getUpdateTime, LocalDateTime.now().minusHours(2)));
        documentMapper.updateTouchById(failed.getId());
        assertEquals(0, documentMapper.updateByIdAndProcessStatusInOrUpdateTimeLt(pending, statuses, minUpdateTime));
    }

    @Test
    public void testRechunk_concurrentRequests_onlyOneTriggersProcessing() throws Exception {
        AiKnowledgeDocumentDO document = insertDocument("a.txt", TEXT_A, AiKnowledgeProcessStatusEnum.FAILED.getValue());
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        documentService.rechunkKnowledgeDocument(document.getId());
                        return true;
                    } catch (ServiceException ex) {
                        assertEquals(KNOWLEDGE_DOCUMENT_PROCESSING.getCode(), ex.getCode());
                        return false;
                    }
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> future : futures) {
                succeeded += future.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }
            assertEquals(1, succeeded); // CAS：只有一个请求能把文档置为待处理并触发处理
            verify(processService, times(1)).processKnowledgeDocumentAsync(eq(document.getId()), eq(false));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testReprocess_concurrentRequests_onlyOneTriggersProcessing() throws Exception {
        AiKnowledgeDocumentDO document = insertDocument("a.txt", TEXT_A, AiKnowledgeProcessStatusEnum.FAILED.getValue());
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        documentService.reprocessKnowledgeDocumentList(ImmutableList.of(document.getId()));
                        return true;
                    } catch (ServiceException ex) {
                        assertEquals(KNOWLEDGE_DOCUMENT_PROCESSING.getCode(), ex.getCode());
                        return false;
                    }
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> future : futures) {
                succeeded += future.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }
            assertEquals(1, succeeded);
            verify(processService, times(1)).processKnowledgeDocumentAsync(eq(document.getId()), eq(true));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testUpdateKnowledgeDocument_mergesRuleAndClearsIrrelevant() {
        AiKnowledgeDocumentDO document = insertDocument("a.txt", TEXT_A, 3);
        documentMapper.updateNameAndChunkRuleById(document.getId(), "a.txt",
                new AiKnowledgeDocumentDO().setChunkStrategy(2).setChunkMaxTokens(800).setDelimiter("\n\n"));

        // 改为按正则：delimiter 被清空；未传的 chunkMaxTokens 沿用
        AiKnowledgeDocumentUpdateReqVO reqVO = new AiKnowledgeDocumentUpdateReqVO();
        reqVO.setId(document.getId());
        reqVO.setName("renamed.txt");
        reqVO.setChunkStrategy(AiKnowledgeChunkStrategyEnum.REGEX.getValue());
        reqVO.setChunkRegex("第\\d+章");
        documentService.updateKnowledgeDocument(reqVO);

        AiKnowledgeDocumentDO updated = documentMapper.selectById(document.getId());
        assertEquals("renamed.txt", updated.getName());
        assertEquals(3, updated.getChunkStrategy());
        assertEquals("第\\d+章", updated.getChunkRegex());
        assertNull(updated.getDelimiter());
        assertEquals(800, updated.getChunkMaxTokens());
        // 修改规则不会自动重切
        verifyNoInteractions(processService);
    }

    @Test
    public void testUpdateKnowledgeDocument_processingRejected() {
        AiKnowledgeDocumentDO document = insertDocument("a.txt", TEXT_A, AiKnowledgeProcessStatusEnum.PROCESSING.getValue());
        AiKnowledgeDocumentUpdateReqVO reqVO = new AiKnowledgeDocumentUpdateReqVO();
        reqVO.setId(document.getId());
        reqVO.setName("x");
        assertServiceException(() -> documentService.updateKnowledgeDocument(reqVO), KNOWLEDGE_DOCUMENT_PROCESSING);
    }

    @Test
    public void testRechunk_marksPendingAndTriggers() {
        AiKnowledgeDocumentDO document = insertDocument("a.txt", TEXT_A, AiKnowledgeProcessStatusEnum.FAILED.getValue());
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId()).setProcessErrorMessage("上次失败"));

        documentService.rechunkKnowledgeDocument(document.getId());

        AiKnowledgeDocumentDO updated = documentMapper.selectById(document.getId());
        assertEquals(AiKnowledgeProcessStatusEnum.PENDING.getValue(), updated.getProcessStatus()); // 重试回到待处理
        assertEquals("", updated.getProcessErrorMessage()); // 清空失败消息
        verify(processService).processKnowledgeDocumentAsync(eq(document.getId()), eq(false)); // 仅重切：不重新解析
    }

    @Test
    public void testRechunk_requiresParsedContentAndNotProcessing() {
        AiKnowledgeDocumentDO noContent = insertDocument("a.txt", null, AiKnowledgeProcessStatusEnum.FAILED.getValue());
        assertServiceException(() -> documentService.rechunkKnowledgeDocument(noContent.getId()), KNOWLEDGE_DOCUMENT_NOT_COMPLETED);

        AiKnowledgeDocumentDO pending = insertDocument("b.txt", TEXT_A, AiKnowledgeProcessStatusEnum.PENDING.getValue());
        assertServiceException(() -> documentService.rechunkKnowledgeDocument(pending.getId()), KNOWLEDGE_DOCUMENT_PROCESSING);
        verifyNoInteractions(processService);
    }

    @Test
    public void testReprocess_batchSkipsProcessing() {
        AiKnowledgeDocumentDO failed = insertDocument("a.txt", TEXT_A, AiKnowledgeProcessStatusEnum.FAILED.getValue());
        AiKnowledgeDocumentDO parsing = insertDocument("b.txt", TEXT_B, AiKnowledgeProcessStatusEnum.PARSING.getValue());

        // 全部在处理中：提示
        assertServiceException(() -> documentService.reprocessKnowledgeDocumentList(ImmutableList.of(parsing.getId())),
                KNOWLEDGE_DOCUMENT_PROCESSING);
        verifyNoInteractions(processService);

        // 批量：处理中的文档自动跳过，其余重新处理
        documentService.reprocessKnowledgeDocumentList(ImmutableList.of(failed.getId(), parsing.getId()));
        assertEquals(AiKnowledgeProcessStatusEnum.PENDING.getValue(), documentMapper.selectById(failed.getId()).getProcessStatus());
        assertEquals(AiKnowledgeProcessStatusEnum.PARSING.getValue(), documentMapper.selectById(parsing.getId()).getProcessStatus());
        verify(processService).processKnowledgeDocumentAsync(eq(failed.getId()), eq(true)); // 重新解析 + 重切
        verify(processService, never()).processKnowledgeDocumentAsync(eq(parsing.getId()), anyBoolean());
    }

    @Test
    public void testDelete_cascadesAndRejectsProcessing() {
        AiKnowledgeDocumentDO completed = insertDocument("a.txt", TEXT_A, 3);
        AiKnowledgeDocumentDO parsing = insertDocument("b.txt", TEXT_B, AiKnowledgeProcessStatusEnum.PARSING.getValue());

        assertServiceException(() -> documentService.deleteKnowledgeDocument(parsing.getId()), KNOWLEDGE_DOCUMENT_PROCESSING);

        documentService.deleteKnowledgeDocument(completed.getId());
        assertNull(documentMapper.selectById(completed.getId()));
        verify(chunkService).deleteKnowledgeChunkListByDocumentId(completed.getId());
        verify(documentImageService).deleteKnowledgeDocumentImageListByDocumentId(completed.getId());
    }

    @Test
    public void testDeleteList_batch() {
        AiKnowledgeDocumentDO a = insertDocument("a.txt", TEXT_A, 3);
        AiKnowledgeDocumentDO b = insertDocument("b.txt", TEXT_B, 4);
        AiKnowledgeDocumentDO processing = insertDocument("c.txt", TEXT_B, AiKnowledgeProcessStatusEnum.PROCESSING.getValue());

        // 有处理中的：整体不删
        assertServiceException(() -> documentService.deleteKnowledgeDocumentList(ImmutableList.of(a.getId(), processing.getId())),
                KNOWLEDGE_DOCUMENT_PROCESSING);
        assertNotNull(documentMapper.selectById(a.getId()));

        documentService.deleteKnowledgeDocumentList(ImmutableList.of(a.getId(), b.getId()));
        assertNull(documentMapper.selectById(a.getId()));
        assertNull(documentMapper.selectById(b.getId()));
    }

    @Test
    public void testDeleteKnowledgeDocumentListByKnowledgeId_includesProcessing() {
        insertDocument("a.txt", TEXT_A, 3);
        insertDocument("b.txt", TEXT_B, AiKnowledgeProcessStatusEnum.PROCESSING.getValue());

        documentService.deleteKnowledgeDocumentListByKnowledgeId(KNOWLEDGE_ID);

        assertEquals(0L, documentMapper.selectCount());
    }

    @Test
    public void testPreviewKnowledgeDocument() {
        AiKnowledgeDocumentDO document = insertDocument("a.txt", TEXT_A, 3);
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId()).setMdContent("# MD").setPageCount(3)
                .setImageCount(2).setChunkCount(5).setProcessMetadata(new AiKnowledgeDocumentDO.ProcessMetadata()
                        .setParseSnapshot(ImmutableMap.of("engine", 2)).setEngineMetadata(ImmutableMap.of("version", "1.0"))));

        assertEquals(TEXT_A, documentService.previewKnowledgeDocument(document.getId(), null).getContent()); // 缺省原文
        assertEquals("https://x/a.txt", documentService.previewKnowledgeDocument(document.getId(), null).getUrl());
        assertEquals("# MD", documentService.previewKnowledgeDocument(document.getId(), "markdown").getMdContent());
        AiKnowledgeDocumentPreviewRespVO.Summary summary = documentService.previewKnowledgeDocument(document.getId(), "SUMMARY").getSummary();
        assertEquals(3, summary.getPageCount());
        assertEquals(5, summary.getChunkCount());
        assertEquals(ImmutableMap.of("engine", 2), summary.getParseSnapshot());
        assertEquals(ImmutableMap.of("version", "1.0"), summary.getEngineMetadata());
        assertServiceException(() -> documentService.previewKnowledgeDocument(document.getId(), "PDF"),
                KNOWLEDGE_DOCUMENT_PREVIEW_UNSUPPORTED, "PDF");
    }

    @Test
    public void testProcessListAndStats_onlyCompletedCounted() {
        AiKnowledgeDocumentDO completed = insertDocument("a.txt", TEXT_A, 3);
        AiKnowledgeDocumentDO failed = insertDocument("b.txt", TEXT_B, 4);
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(completed.getId()).setChunkCount(7));
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(failed.getId()).setChunkCount(2).setProcessErrorMessage("失败原因"));

        List<AiKnowledgeDocumentProcessRespVO> process = documentService.getKnowledgeDocumentProcessList(ImmutableList.of(completed.getId(), failed.getId()));
        assertEquals(2, process.size());
        assertEquals("失败原因", process.stream().filter(p -> p.getId().equals(failed.getId())).findFirst().get().getProcessErrorMessage());

        long[] stats = documentService.getKnowledgeStatsMap(ImmutableList.of(KNOWLEDGE_ID)).get(KNOWLEDGE_ID);
        assertEquals(1, stats[0]); // 只统计处理完成的文档
        assertEquals(7, stats[1]);
        assertEquals(1L, documentService.getKnowledgeDocumentCountByCompleted(KNOWLEDGE_ID));
    }

    @Test
    public void testBuildMarkdownPreview_sourceAndEmptyReason() {
        AiKnowledgeDocumentDO.ProcessMetadata builtin = new AiKnowledgeDocumentDO.ProcessMetadata()
                .setParseSnapshot(ImmutableMap.of("engine", 1));
        AiKnowledgeDocumentDO.ProcessMetadata docling = new AiKnowledgeDocumentDO.ProcessMetadata()
                .setParseSnapshot(ImmutableMap.of("engine", 2));

        // 内置解析的 Markdown 源文件：原文
        AiKnowledgeDocumentPreviewRespVO md = AiKnowledgeDocumentServiceImpl.buildMarkdownPreview(new AiKnowledgeDocumentPreviewRespVO(),
                new AiKnowledgeDocumentDO().setName("a.md").setFileType("md").setMdContent("# 标题").setProcessMetadata(builtin));
        assertEquals("# 标题", md.getMdContent());
        assertEquals(AiKnowledgeDocumentPreviewRespVO.MD_SOURCE_ORIGINAL, md.getMdSource());
        // Docling 产出
        AiKnowledgeDocumentPreviewRespVO pdf = AiKnowledgeDocumentServiceImpl.buildMarkdownPreview(new AiKnowledgeDocumentPreviewRespVO(),
                new AiKnowledgeDocumentDO().setName("a.pdf").setFileType("pdf").setMdContent("# 标题").setProcessMetadata(docling));
        assertEquals(AiKnowledgeDocumentPreviewRespVO.MD_SOURCE_DOCLING, pdf.getMdSource());
        // 内置解析的其他格式：不把纯文本当作 Markdown，给出原因
        AiKnowledgeDocumentPreviewRespVO txt = AiKnowledgeDocumentServiceImpl.buildMarkdownPreview(new AiKnowledgeDocumentPreviewRespVO(),
                new AiKnowledgeDocumentDO().setName("a.txt").setFileType("txt").setContent("纯文本").setProcessMetadata(builtin));
        assertNull(txt.getMdContent());
        assertNull(txt.getMdSource());
        assertTrue(txt.getMdEmptyReason().contains("内置解析不产出 Markdown"));
        // 未解析
        assertEquals("文档尚未完成解析", AiKnowledgeDocumentServiceImpl.buildMarkdownPreview(
                new AiKnowledgeDocumentPreviewRespVO(), new AiKnowledgeDocumentDO().setName("a.md")).getMdEmptyReason());
    }

}
