package cn.iocoder.yudao.module.ai1.service.knowledge.index;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSplitReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkStrategyEnum;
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
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.AiKnowledgeBuiltinParser;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.AiKnowledgeParseCache;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling.AiKnowledgeDoclingClient;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling.AiKnowledgeDoclingClient.DoclingException;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling.AiKnowledgeDoclingClient.DoclingOptions;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling.AiKnowledgeDoclingResultParser;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter.AiKnowledgeSmartChunkSplitter;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.util.AiDocumentUtils;
import cn.iocoder.yudao.module.ai1.util.AiKnowledgeUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI 知识库索引 Service 实现类
 *
 * 1. 文档处理：解析 → 分段 → 向量化 → 全文索引。
 *    状态流转：待处理 → 解析中 → 处理中 → 处理完成 / 处理失败；重试回到待处理。只有处理完成的文档参与召回
 * 2. 分段索引：分段新增、修改、启停、删除时，同步向量与全文索引
 * 3. 知识库索引：更换向量模型后的重新索引、全文索引的整库重建
 *
 * 整体约定：
 * 1. 解析：按 parseConfig.engine 分派到内置（Tika / PDFBox）或 Docling 独立服务；导入预览、分段预览、处理链路共用解析缓存。
 *    只解析不入库，正文、元数据与图片由文档处理落库。引擎为 Docling 但服务未启用或不可用时抛出业务异常，由调用方把文档置为处理失败，内置解析不受影响
 * 2. 向量：只有启用的分段有向量，写入后回写向量编号；写入失败直接抛异常
 * 3. 全文索引：新分段写入、更换向量模型后的重建，只在检索模式为全文、混合，且全文检索可用时执行，失败只记录（由索引状态与重建兜底）；
 *    分段修改内容、启停之后的同步不看探测结果，始终交给全文索引组件，由它按配置与检索模式决定是否写入、失败时如何记录状态
 * 4. 事务：本类不开启事务；在调用方的事务中删除分段的全文索引时，实际删除发生在事务提交之后
 * 5. 异步：名称以 Async 结尾的方法必须由其它 Bean 调用才会异步执行；租户由异步线程池随任务传递，不需要显式传入
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AiKnowledgeIndexServiceImpl implements AiKnowledgeIndexService {

    // TODO @AI：挪到 client 里
    /**
     * 失败消息的最大长度
     */
    private static final int ERROR_MESSAGE_MAX_LENGTH = 500;
    // TODO @AI：挪到 client 里？
    /**
     * Docling 可用状态缓存时长：略大于定时刷新间隔（60 秒），正常情况下由定时任务保持新鲜，不在请求中探测
     */
    private static final long STATUS_CACHE_MILLIS = 90_000L;
    // TODO @AI：挪到 client 里？
    /**
     * Docling 支持的文件扩展名 → from_formats
     */
    private static final Map<String, String> DOCLING_FORMATS = MapUtil.<String, String>builder()
            .put("pdf", "pdf").put("docx", "docx").put("pptx", "pptx").put("xlsx", "xlsx").put("html", "html")
            .put("htm", "html").put("md", "md").put("markdown", "md").put("csv", "csv").put("adoc", "asciidoc")
            .put("png", "image").put("jpg", "image").put("jpeg", "image").put("tif", "image")
            .put("tiff", "image").put("bmp", "image").build();

    // TODO @AI：注释
    public static final String VECTOR_STORE_METADATA_KNOWLEDGE_ID = "knowledgeId";
    // TODO @AI：注释
    public static final String VECTOR_STORE_METADATA_DOCUMENT_ID = "documentId";
    // TODO @AI：注释
    public static final String VECTOR_STORE_METADATA_CHUNK_ID = "chunkId";
    // TODO @AI：注释
    public static final Map<String, Class<?>> VECTOR_STORE_METADATA_TYPES = ImmutableMap.of(
            VECTOR_STORE_METADATA_KNOWLEDGE_ID, String.class,
            VECTOR_STORE_METADATA_DOCUMENT_ID, String.class,
            VECTOR_STORE_METADATA_CHUNK_ID, String.class);

    /**
     * 每批向量化的分段数：对所有嵌入模型用同一个批次，部分模型单次最多 10 条（例如通义 text-embedding-v3）
     */
    private static final int VECTOR_BATCH_SIZE = 10;

    // TODO @AI：调用他们的 service，不要调用 mapper 噢；其它类似也一样噢；
    @Resource
    private AiKnowledgeMapper knowledgeMapper;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;
    @Resource
    private AiKnowledgeChunkMapper chunkMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiKnowledgeParseCache knowledgeParseCache;
    @Resource
    private AiKnowledgeChunkSplitter knowledgeChunkSplitter;
    @Resource
    private AiKnowledgeChunkService knowledgeChunkService;
    @Resource
    private AiKnowledgeDocumentImageService knowledgeDocumentImageService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiKnowledgeKeywordIndexer knowledgeKeywordIndexer;

    @Resource
    private TokenCountEstimator tokenCountEstimator;

    @Resource
    private YudaoAiProperties aiProperties;

    // TODO @AI：注释
    private volatile AiKnowledgeDoclingClient doclingClient;
    // TODO @AI：doclingStatus、doclingStatusMillis、doclingCheckCount、doclingCheckLock 挪到 AiKnowledgeDoclingClient 里？其它 es 或者啥类似的，也这样搞下？
    // TODO @AI：注释
    private volatile AiKnowledgeDoclingStatusRespBO doclingStatus;
    // TODO @AI：注释
    private volatile long doclingStatusMillis;
    /**
     * 已完成的探测次数：用于合并并发的检查
     */
    private volatile long doclingCheckCount;
    // TODO @AI：注释
    private final Object doclingCheckLock = new Object();

    @PostConstruct
    public void init() {
        // 启动时异步检查一次，不阻塞启动；之后由定时任务刷新
        if (isDoclingEnabled()) {
            CompletableFuture.runAsync(this::checkDocling);
        }
    }

    /**
     * 定时刷新 Docling 状态：保证缓存新鲜，解析时一般无需实时探测；未启用时不探测
     */
    // TODO @AI：挪到 client 里？
    @Scheduled(initialDelay = 60, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
    public void refreshDoclingStatus() {
        if (!isDoclingEnabled()) {
            return;
        }
        try {
            checkDocling();
        } catch (Exception ex) {
            log.warn("[refreshDoclingStatus][刷新 Docling 状态失败: {}]", ex.getMessage());
        }
    }

    @Override
    public void processKnowledgeDocument(Long documentId, boolean reparse) {
        // 1. 校验：文档、知识库都还在
        AiKnowledgeDocumentDO document = documentMapper.selectById(documentId);
        if (document == null) {
            log.info("[processKnowledgeDocument][文档({}) 已不存在，忽略]", documentId);
            return;
        }
        AiKnowledgeDO knowledge = knowledgeMapper.selectById(document.getKnowledgeId());
        if (knowledge == null) {
            markFailed(document, "知识库不存在", System.currentTimeMillis());
            return;
        }

        // 2. 处理
        long startTime = System.currentTimeMillis();
        boolean needParse = reparse || StrUtil.isBlank(document.getContent());
        updateProcessStatus(documentId, needParse ? AiKnowledgeProcessStatusEnum.PARSING
                : AiKnowledgeProcessStatusEnum.PROCESSING, true);
        try {
            // 2.1 解析
            List<AiKnowledgeDocumentImageDO> images;
            if (needParse) {
                images = parse(knowledge, document, reparse);
                updateProcessStatus(documentId, AiKnowledgeProcessStatusEnum.PROCESSING, false);
            } else {
                images = knowledgeDocumentImageService.getKnowledgeDocumentImageListByDocumentId(documentId);
            }
            // 2.2 分段、向量化、全文索引
            AiKnowledgeChunkSplitRespBO splitResult = chunk(knowledge, document, images);
            // 2.3 完成：回写实际生效的重叠、分段快照
            AiKnowledgeDocumentDO.ProcessMetadata metadata = ObjUtil.defaultIfNull(document.getProcessMetadata(),
                    new AiKnowledgeDocumentDO.ProcessMetadata());
            metadata.setSplitter(splitResult.getSplitter());
            documentMapper.updateById(new AiKnowledgeDocumentDO().setId(documentId)
                    .setProcessStatus(AiKnowledgeProcessStatusEnum.COMPLETED.getValue())
                    .setProcessErrorMessage("") // 成功时清空失败消息
                    .setProcessDuration(System.currentTimeMillis() - startTime)
                    .setChunkOverlapTokens(splitResult.getOverlapTokens())
                    .setProcessMetadata(metadata));

            // 2.4 覆盖导入：新文档处理成功后，才删除旧文档及其分段、索引、图片；删除成功才清空编号，失败保留以便再次处理时重试
            if (document.getReplaceDocumentId() != null) {
                replaceOldDocument(documentId, document.getReplaceDocumentId());
            }
        } catch (Exception ex) {
            log.warn("[processKnowledgeDocument][文档({}) 处理失败]", documentId, ex);
            cleanChunksQuietly(documentId);
            markFailed(document, buildErrorMessage(ex), startTime);
        }
    }

    /**
     * 解析：落库正文、元数据、图片
     *
     * @return 入库的图片
     */
    private List<AiKnowledgeDocumentImageDO> parse(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document, boolean reparse) {
        // 1. 解析；重新解析不使用缓存
        AiKnowledgeDocumentParseRespBO result = parseKnowledgeDocument(knowledge, document, !reparse);
        if (result == null || StrUtil.isBlank(result.getContent())) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_EMPTY);
        }

        // 2. 图片：覆盖旧图并返回入库图片
        List<AiKnowledgeDocumentImageDO> images = knowledgeDocumentImageService.saveKnowledgeDocumentImageList(knowledge, document, result.getImages());

        // 3. 正文、元数据
        AiKnowledgeDocumentDO.ProcessMetadata metadata = ObjUtil.defaultIfNull(document.getProcessMetadata(),
                new AiKnowledgeDocumentDO.ProcessMetadata());
        metadata.setParseSnapshot(result.getParseSnapshot()).setEngineMetadata(result.getEngineMetadata());
        document.setContent(result.getContent()).setContentLength(result.getContent().length())
                .setTokens(tokenCountEstimator.estimate(result.getContent()))
                .setContentHash(DigestUtil.sha256Hex(result.getContent()))
                .setMdContent(result.getMdContent())
                .setPageCount(result.getPageCount()).setElementCount(result.getElementCount())
                .setTableCount(result.getTableCount())
                .setImageCount(CollUtil.size(images)).setProcessMetadata(metadata);
        if (result.getFileSize() != null) { // 以实际下载的字节数为准（远程链接导入时前端不知道大小）
            document.setFileSize(result.getFileSize());
        }
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId()).setFileSize(document.getFileSize())
                .setContent(document.getContent()).setContentLength(document.getContentLength())
                .setTokens(document.getTokens()).setContentHash(document.getContentHash())
                .setMdContent(document.getMdContent()).setPageCount(document.getPageCount())
                .setElementCount(document.getElementCount()).setTableCount(document.getTableCount())
                .setImageCount(document.getImageCount()).setProcessMetadata(metadata));
        return images;
    }

    /**
     * 分段、向量化、全文索引：先清理旧分段，再写入文本分段与图片分段
     */
    private AiKnowledgeChunkSplitRespBO chunk(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document,
                                                List<AiKnowledgeDocumentImageDO> images) {
        // 1. 清理旧分段（向量、全文索引、图片关联）
        knowledgeChunkService.deleteKnowledgeChunkListByDocumentId(document.getId());

        // 2. 文本分段；每个阶段开始前刷新心跳，长耗时（智能分段、向量化）不会被误判为任务丢失
        documentMapper.updateTouchById(document.getId());
        AiKnowledgeChunkSplitRespBO splitResult = knowledgeChunkSplitter.split(document, document.getContent());
        documentMapper.updateTouchById(document.getId());
        List<AiKnowledgeChunkDO> chunks = new ArrayList<>(knowledgeChunkService.createKnowledgeChunkList(document, splitResult.getChunks(),
                AiKnowledgeChunkSourceEnum.TEXT.getValue()));

        // 3. 图片分段：图注 + OCR 文本，追加在正文之后，并与图片绑定
        documentMapper.updateTouchById(document.getId());
        List<AiKnowledgeImageChunkRespBO> imageChunks = CollUtil.isEmpty(images) ? Collections.emptyList()
                : knowledgeDocumentImageService.buildKnowledgeDocumentImageChunkList(knowledge, images);
        if (CollUtil.isNotEmpty(imageChunks)) {
            List<AiKnowledgeChunkDO> created = knowledgeChunkService.createKnowledgeChunkList(document,
                    imageChunks.stream().map(AiKnowledgeImageChunkRespBO::getContent).collect(Collectors.toList()),
                    AiKnowledgeChunkSourceEnum.IMAGE.getValue());
            // createChunks 会跳过空白内容，按内容顺序对齐：空白的已被 buildImageChunks 过滤，这里按下标绑定
            for (int i = 0; i < created.size() && i < imageChunks.size(); i++) {
                knowledgeDocumentImageService.updateKnowledgeDocumentImageChunkId(imageChunks.get(i).getImageId(), created.get(i).getId());
            }
            chunks.addAll(created);
        }

        // 4. 向量化 + 全文索引
        documentMapper.updateTouchById(document.getId());
        indexKnowledgeChunkList(knowledge, chunks);
        return splitResult;
    }

    /**
     * 删除被覆盖的旧文档（已不存在视为成功），再清空新文档的待替换编号；任一步失败保留编号，不影响新文档
     */
    private void replaceOldDocument(Long documentId, Long oldDocumentId) {
        try {
            if (documentMapper.selectById(oldDocumentId) != null) {
                knowledgeDocumentService.deleteKnowledgeDocument(oldDocumentId);
            }
            documentMapper.updateReplaceDocumentIdToNullById(documentId);
        } catch (Exception ex) {
            log.warn("[replaceOldDocument][新文档({}) 替换旧文档({}) 失败，保留待替换编号，再次处理时重试]",
                    documentId, oldDocumentId, ex);
        }
    }

    // ========== 分段索引 ==========

    @Override
    public void indexKnowledgeChunkList(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks) {
        if (CollUtil.isEmpty(chunks)) {
            return;
        }
        // 1. 向量化：仅启用的分段
        writeVectors(getVectorStore(knowledge), knowledge, chunks);
        // 2. 全文索引：重新读取，保证版本（updateTime）与库一致；失败只记录
        if (isKeywordRequired(knowledge)) {
            List<AiKnowledgeChunkDO> latest = chunkMapper.selectByIds(convertList(chunks, AiKnowledgeChunkDO::getId));
            if (!knowledgeKeywordIndexer.indexChunks(knowledge, latest)) {
                log.warn("[indexKnowledgeChunkList][知识库({}) 全文索引写入失败，可在知识库中重建索引]", knowledge.getId());
            }
        }
    }

    @Override
    public void validateKnowledgeVectorStore(AiKnowledgeDO knowledge) {
        getVectorStore(knowledge);
    }

    @Override
    public void deleteKnowledgeChunkVectorList(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks) {
        deleteVectors(getVectorStore(knowledge), chunks);
    }

    @Override
    public void reindexKnowledgeChunk(AiKnowledgeDO knowledge, AiKnowledgeChunkDO chunk) {
        VectorStore vectorStore = getVectorStore(knowledge);
        // 1. 向量：按更新后的分段，启用则写入，停用则删除旧向量
        AiKnowledgeChunkDO latest = chunkMapper.selectById(chunk.getId());
        if (CommonStatusEnum.isEnable(latest.getStatus())) {
            writeVectors(vectorStore, knowledge, Collections.singletonList(latest));
        } else {
            deleteVectors(vectorStore, Collections.singletonList(chunk));
        }
        // 2. 全文索引：始终同步（停用的分段带 status 写入）；重新读取，保证版本（updateTime）与库一致。
        // 这里不判断检索模式与全文检索是否可用，由全文索引组件决定是否写入、失败时如何记录状态
        knowledgeKeywordIndexer.indexChunks(knowledge, Collections.singletonList(chunkMapper.selectById(chunk.getId())));
    }

    @Override
    public void deleteKnowledgeChunkIndexList(Long knowledgeId, List<AiKnowledgeChunkDO> chunks) {
        if (CollUtil.isEmpty(chunks)) {
            return;
        }
        // 1. 向量：知识库已不存在时无法定位向量库，跳过
        AiKnowledgeDO knowledge = knowledgeService.getKnowledge(knowledgeId);
        if (knowledge != null) {
            deleteVectors(getVectorStore(knowledge), chunks);
        }
        // 2. 全文索引：知识库不存在也要删除；在事务中调用时，由全文索引组件在事务提交后执行
        knowledgeKeywordIndexer.deleteChunks(knowledgeId, convertList(chunks, AiKnowledgeChunkDO::getId));
    }

    /**
     * 是否需要写全文索引：只有全文、混合模式才维护；向量模式不写（避免每次都误报“全文索引失败”），
     * 切换到全文 / 混合时由知识库更新触发全量重建
     */
    private boolean isKeywordRequired(AiKnowledgeDO knowledge) {
        return isKeywordMode(knowledge) && knowledgeKeywordIndexer.isAvailable();
    }

    /**
     * 知识库的检索模式是否用到全文索引：全文、混合
     */
    private static boolean isKeywordMode(AiKnowledgeDO knowledge) {
        return ObjectUtils.equalsAny(knowledge.getRetrievalMode(),
                AiKnowledgeRetrievalModeEnum.KEYWORD.getValue(), AiKnowledgeRetrievalModeEnum.HYBRID.getValue());
    }

    /**
     * 写入向量：只写启用的分段，分批向量化后回写向量编号
     *
     * @param vectorStore 向量库
     * @param knowledge   知识库
     * @param chunks      分段
     */
    private void writeVectors(VectorStore vectorStore, AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks) {
        List<AiKnowledgeChunkDO> enabled = convertList(chunks,
                chunk -> CommonStatusEnum.isEnable(chunk.getStatus()) ? chunk : null);
        for (List<AiKnowledgeChunkDO> batch : CollUtil.split(enabled, VECTOR_BATCH_SIZE)) {
            // 1. 向量存储
            // 为什么要 toString 呢？因为部分 VectorStore 实现，不支持 Long 类型，例如说 QdrantVectorStore
            List<Document> documents = new ArrayList<>(batch.size());
            for (AiKnowledgeChunkDO chunk : batch) {
                String vectorId = UUID.randomUUID().toString();
                documents.add(Document.builder().id(vectorId).text(chunk.getContent()).metadata(MapUtil.<String, Object>builder()
                        .put(VECTOR_STORE_METADATA_KNOWLEDGE_ID, chunk.getKnowledgeId().toString())
                        .put(VECTOR_STORE_METADATA_DOCUMENT_ID, chunk.getDocumentId().toString())
                        .put(VECTOR_STORE_METADATA_CHUNK_ID, chunk.getId().toString()).build()).build());
                chunk.setVectorId(vectorId);
            }
            vectorStore.add(documents);
            // 2. 回写向量编号
            chunkMapper.updateBatch(convertList(batch, chunk ->
                    new AiKnowledgeChunkDO().setId(chunk.getId()).setVectorId(chunk.getVectorId())));
        }
    }

    /**
     * 删除向量：只处理有向量编号的分段，先清空分段上的向量编号，再从向量库删除
     *
     * @param vectorStore 向量库
     * @param chunks      分段
     */
    private void deleteVectors(VectorStore vectorStore, List<AiKnowledgeChunkDO> chunks) {
        List<AiKnowledgeChunkDO> withVector = convertList(chunks,
                chunk -> StrUtil.isNotEmpty(chunk.getVectorId()) ? chunk : null);
        if (CollUtil.isEmpty(withVector)) {
            return;
        }
        // 1. 清空向量编号（分段记录已删除时，更新为空操作）
        chunkMapper.updateBatch(convertList(withVector, chunk -> new AiKnowledgeChunkDO().setId(chunk.getId())
                .setVectorId(AiKnowledgeChunkDO.VECTOR_ID_EMPTY)));
        // 2. 删除向量
        vectorStore.delete(convertList(withVector, AiKnowledgeChunkDO::getVectorId));
        withVector.forEach(chunk -> chunk.setVectorId(AiKnowledgeChunkDO.VECTOR_ID_EMPTY));
    }

    /**
     * 获得知识库嵌入模型对应的向量库
     */
    private VectorStore getVectorStore(AiKnowledgeDO knowledge) {
        return modelService.getOrCreateVectorStore(knowledge.getEmbeddingModelId(), VECTOR_STORE_METADATA_TYPES);
    }

    // ========== 知识库索引 ==========

    @Override
    public void reindexKnowledgeChunkByKnowledgeId(Long knowledgeId, Long oldEmbeddingModelId) {
        // 1.1 校验知识库存在
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(knowledgeId);
        // 1.2 更换了向量模型：先清理旧向量模型下的向量
        List<AiKnowledgeChunkDO> chunks = chunkMapper.selectListByKnowledgeId(knowledgeId);
        if (oldEmbeddingModelId != null && ObjUtil.notEqual(oldEmbeddingModelId, knowledge.getEmbeddingModelId())) {
            try {
                deleteVectors(modelService.getOrCreateVectorStore(oldEmbeddingModelId, VECTOR_STORE_METADATA_TYPES), chunks);
            } catch (Exception ex) {
                log.warn("[reindexKnowledgeChunkByKnowledgeId][知识库({}) 清理旧向量失败]", knowledgeId, ex);
            }
        }

        // 2. 当前向量库：启用的分段重写向量
        VectorStore vectorStore = getVectorStore(knowledge);
        List<AiKnowledgeChunkDO> enabled = new ArrayList<>();
        for (AiKnowledgeChunkDO chunk : chunks) {
            deleteVectors(vectorStore, Collections.singletonList(chunk));
            if (CommonStatusEnum.isEnable(chunk.getStatus())) {
                enabled.add(chunk);
            }
        }
        writeVectors(vectorStore, knowledge, enabled);

        // 3. 全文索引重建（同步，已在异步线程中）
        if (isKeywordRequired(knowledge)) {
            knowledgeKeywordIndexer.rebuild(knowledgeId);
        }
        log.info("[reindexKnowledgeChunkByKnowledgeId][知识库({}) 重新索引完成，共处理 {} 个分段]", knowledgeId, enabled.size());
    }

    @Override
    public void rebuildKnowledgeKeywordIndex(Long knowledgeId) {
        knowledgeKeywordIndexer.rebuild(knowledgeId); // 不可用时由 rebuild 置为失败，便于在列表上看到并重试
    }

    // ========== 预览 ==========

    @Override
    public List<AiKnowledgeChunkDO> previewKnowledgeChunkList(AiKnowledgeChunkSplitReqVO reqVO) {
        // 1. 校验规则
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqVO.getKnowledgeId());
        AiKnowledgeDocumentDO rule = new AiKnowledgeDocumentDO().setUrl(reqVO.getUrl()).setFileType(reqVO.getFileType())
                .setChunkStrategy(reqVO.getChunkStrategy()).setChunkMaxTokens(reqVO.getChunkMaxTokens())
                .setChunkOverlapTokens(reqVO.getChunkOverlapTokens()).setDelimiter(reqVO.getDelimiter())
                .setChunkRegex(reqVO.getChunkRegex()).setChunkModelId(reqVO.getChunkModelId());
        knowledgeChunkSplitter.validateAndNormalizeChunkRule(rule);

        // 2. 解析 + 分段
        AiKnowledgeDocumentParseRespBO parsed = parseKnowledgeDocument(knowledge, rule, true);
        if (parsed == null || StrUtil.isBlank(parsed.getContent())) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL);
        }
        AiKnowledgeChunkSplitRespBO result = knowledgeChunkSplitter.split(rule, parsed.getContent());

        // 3. 转换为分段预览对象
        List<AiKnowledgeChunkDO> chunks = new ArrayList<>(result.getChunks().size());
        for (String content : result.getChunks()) {
            chunks.add(new AiKnowledgeChunkDO().setContent(content).setContentLength(content.length())
                    .setTokens(tokenCountEstimator.estimate(content)).setSort(chunks.size() + 1)
                    .setSource(AiKnowledgeChunkSourceEnum.TEXT.getValue()));
        }
        return chunks;
    }

    @Override
    public int estimateKnowledgeChunkSplitModelCallCount(AiKnowledgeChunkSplitReqVO reqVO) {
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqVO.getKnowledgeId());
        AiKnowledgeDocumentDO rule = new AiKnowledgeDocumentDO().setUrl(reqVO.getUrl()).setFileType(reqVO.getFileType())
                .setChunkStrategy(reqVO.getChunkStrategy()).setChunkMaxTokens(reqVO.getChunkMaxTokens())
                .setChunkOverlapTokens(reqVO.getChunkOverlapTokens()).setDelimiter(reqVO.getDelimiter())
                .setChunkRegex(reqVO.getChunkRegex()).setChunkModelId(reqVO.getChunkModelId());
        knowledgeChunkSplitter.validateAndNormalizeChunkRule(rule);
        if (ObjUtil.notEqual(rule.getChunkStrategy(), AiKnowledgeChunkStrategyEnum.SMART.getValue())) {
            return 0;
        }
        AiKnowledgeDocumentParseRespBO parsed = parseKnowledgeDocument(knowledge, rule, true);
        if (parsed == null || StrUtil.isBlank(parsed.getContent())) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL);
        }
        return AiKnowledgeSmartChunkSplitter.estimateCalls(parsed.getContent());
    }

    // ========== 状态 ==========

    /**
     * 更新文档的处理状态；clearError 为 true 时同时清空失败原因
     */
    private void updateProcessStatus(Long documentId, AiKnowledgeProcessStatusEnum status, boolean clearError) {
        AiKnowledgeDocumentDO update = new AiKnowledgeDocumentDO().setId(documentId).setProcessStatus(status.getValue());
        if (clearError) {
            update.setProcessErrorMessage("");
        }
        documentMapper.updateById(update);
    }

    /**
     * 把文档标记为处理失败：记录失败原因（超长截断）与处理耗时
     */
    private void markFailed(AiKnowledgeDocumentDO document, String message, long startTime) {
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId())
                .setProcessStatus(AiKnowledgeProcessStatusEnum.FAILED.getValue())
                .setProcessErrorMessage(StrUtil.maxLength(message, ERROR_MESSAGE_MAX_LENGTH))
                .setProcessDuration(System.currentTimeMillis() - startTime));
    }

    /**
     * 清理文档的分段，并把分段数置 0；清理失败只记录日志
     */
    private void cleanChunksQuietly(Long documentId) {
        try {
            knowledgeChunkService.deleteKnowledgeChunkListByDocumentId(documentId);
            documentMapper.updateById(new AiKnowledgeDocumentDO().setId(documentId).setChunkCount(0));
        } catch (Exception ex) {
            log.warn("[cleanChunksQuietly][文档({}) 清理分段失败]", documentId, ex);
        }
    }

    /**
     * 构建可展示的失败消息：业务异常取其消息，其余为通用提示；堆栈细节留在日志
     */
    private static String buildErrorMessage(Exception ex) {
        if (ex instanceof ServiceException) {
            return StrUtil.blankToDefault(ex.getMessage(), "处理失败");
        }
        return "处理失败：" + StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName());
    }

    // ========== 解析：Docling 状态 ==========

    /**
     * 获得 Docling 配置
     */
    private YudaoAiProperties.Knowledge.Docling doclingConfig() {
        return aiProperties.getKnowledge().getDocling();
    }

    /**
     * 是否启用了 Docling
     */
    // TODO @AI：挪到 client 里？其它类似的，也这样搞下？
    private boolean isDoclingEnabled() {
        return Boolean.TRUE.equals(doclingConfig().getEnabled());
    }

    /**
     * 获得 Docling 客户端：首次使用时创建，之后复用
     */
    private AiKnowledgeDoclingClient getDoclingClient() {
        if (doclingClient == null) {
            synchronized (this) {
                if (doclingClient == null) {
                    doclingClient = new AiKnowledgeDoclingClient(doclingConfig());
                }
            }
        }
        return doclingClient;
    }

    /**
     * Docling 服务是否可用：已启用且最近一次健康检查通过（缓存，约 60 秒刷新），供解析前判断
     */
    public boolean isDoclingAvailable() {
        if (!isDoclingEnabled()) {
            return false;
        }
        AiKnowledgeDoclingStatusRespBO status = doclingStatus;
        if (status == null || System.currentTimeMillis() - doclingStatusMillis > STATUS_CACHE_MILLIS) {
            status = checkDocling();
        }
        return Boolean.TRUE.equals(status.getAvailable());
    }

    /**
     * 检查 Docling 连接：依次调 /health、/ready、/version，并刷新状态缓存；并发的检查合并为一次探测，未启用时不探测
     */
    public AiKnowledgeDoclingStatusRespBO checkDocling() {
        if (!isDoclingEnabled()) {
            return buildDisabledStatus();
        }
        long checkCount = doclingCheckCount;
        synchronized (doclingCheckLock) {
            // 等待期间其他请求（启动检查、定时刷新、解析前检查）已完成探测：直接复用，避免同一时刻重复请求 Docling
            if (doclingCheckCount != checkCount && doclingStatus != null) {
                return doclingStatus;
            }
            AiKnowledgeDoclingStatusRespBO status = getDoclingClient().checkStatus();
            doclingStatus = status;
            doclingStatusMillis = System.currentTimeMillis();
            doclingCheckCount++;
            return status;
        }
    }

    /**
     * 构建「Docling 未启用」的状态
     */
    private static AiKnowledgeDoclingStatusRespBO buildDisabledStatus() {
        return new AiKnowledgeDoclingStatusRespBO().setEnabled(false).setAvailable(false)
                .setFailureType(AiKnowledgeDoclingFailureTypeEnum.DISABLED.getValue()).setFailureMessage("Docling 服务未启用")
                .setApiKeyConfigured(false);
    }

    // ========== 解析 ==========

    @Override
    public AiKnowledgeDocumentParseRespBO parseKnowledgeDocument(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document, boolean useCache) {
        return knowledgeParseCache.parse(knowledge, document, useCache, () -> doParseDocument(knowledge, document));
    }

    /**
     * 实际解析，不经过缓存：下载原文件后，按 parseConfig.engine 分派到内置或 Docling
     */
    //  TODO @AI：方法内注释；
    AiKnowledgeDocumentParseRespBO doParseDocument(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document) {
        AiKnowledgeDO.ParseConfig parseConfig = knowledge.getParseConfig() != null
                ? knowledge.getParseConfig() : new AiKnowledgeDO.ParseConfig();
        String fileName = resolveFileName(document);
        byte[] bytes = download(document.getUrl());

        boolean useDocling = AiKnowledgeUtils.getParseEngine(parseConfig) == AiKnowledgeParseEngineEnum.DOCLING.getValue();
        String doclingFormat = DOCLING_FORMATS.get(extensionOf(fileName));
        if (useDocling && doclingFormat == null) {
            // Docling 不支持的类型：改走内置解析，快照里记录的是实际引擎
            log.info("[doParseDocument][documentId({}) 类型({}) Docling 不支持，改用内置解析]", document.getId(), extensionOf(fileName));
            useDocling = false;
        }
        AiKnowledgeDocumentParseRespBO result = useDocling ? parseByDocling(knowledge, parseConfig, fileName, bytes, doclingFormat)
                : parseByBuiltin(knowledge, parseConfig, fileName, bytes);
        return result.setFileSize((long) bytes.length);
    }

    /**
     * 使用内置解析器解析文档
     */
    //  TODO @AI：方法内注释；
    private AiKnowledgeDocumentParseRespBO parseByBuiltin(AiKnowledgeDO knowledge, AiKnowledgeDO.ParseConfig parseConfig,
                                                    String fileName, byte[] bytes) {
        String text;
        try {
            text = AiKnowledgeBuiltinParser.readText(bytes);
        } catch (Exception ex) {
            log.error("[parseByBuiltin][fileName({}) 读取失败: {}]", fileName, ex.getClass().getSimpleName());
            throw exception(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL);
        }
        if (StrUtil.isBlank(text)) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL);
        }
        boolean extractImage = isImageExtractEnabled(parseConfig);
        YudaoAiProperties.Knowledge.Image limit = aiProperties.getKnowledge().getImage();
        AiKnowledgeBuiltinParser.ExtractedImages extracted = extractImage
                ? AiKnowledgeBuiltinParser.extractImages(fileName, bytes, limit.getMaxCount(), limit.getMaxBytes()) : null;
        AiKnowledgeDocumentParseRespBO result = AiKnowledgeBuiltinParser.buildResult(text, extracted);
        result.setParseSnapshot(buildSnapshot(knowledge, parseConfig, AiKnowledgeParseEngineEnum.BUILTIN, false, false));
        // Markdown 源文件：Markdown 即原文，原样保留供预览；其他格式内置解析不产出 Markdown，不把纯文本当作 Markdown
        if (isMarkdownFile(fileName)) {
            result.setMdContent(StrUtil.removePrefix(StrUtil.utf8Str(bytes), "\uFEFF"));
        }
        if (extracted != null) {
            result.getParseSnapshot().put("imageSkippedCount", extracted.skipped);
        }
        return result;
    }

    /**
     * 使用 Docling 解析文档：服务不可用时抛出
     */
    //  TODO @AI：方法内注释；
    // TODO @AI：序号有点多？要不要 1.1 1.2 融合一些？
    private AiKnowledgeDocumentParseRespBO parseByDocling(AiKnowledgeDO knowledge, AiKnowledgeDO.ParseConfig parseConfig,
                                                    String fileName, byte[] bytes, String doclingFormat) {
        // 1. 可用性：缓存为不可用时先实时检查一次，避免服务刚恢复仍被拒绝
        if (!isDoclingAvailable()) {
            AiKnowledgeDoclingStatusRespBO status = checkDocling();
            if (!Boolean.TRUE.equals(status.getAvailable())) {
                throw exception(KNOWLEDGE_DOCLING_NOT_AVAILABLE,
                        StrUtil.blankToDefault(status.getFailureMessage(), "服务未启用"));
            }
        }

        // 2. 请求选项：协议参数由客户端固定或由解析配置推导
        YudaoAiProperties.Knowledge.Docling config = doclingConfig();
        boolean extractImage = isImageExtractEnabled(parseConfig);
        boolean doOcr = !Boolean.FALSE.equals(parseConfig.getOcrEnabled());
        boolean doTable = !Boolean.FALSE.equals(parseConfig.getTableStructureEnabled());
        DoclingOptions options = new DoclingOptions().setFromFormat(doclingFormat).setIncludeImages(extractImage)
                .setDoOcr(doOcr).setDoTableStructure(doTable).setOcrLang(config.getOcrLang()).setPdfBackend(config.getPdfBackend());

        // 3. 调用并解析
        JsonNode response;
        try {
            response = getDoclingClient().convertDocument(fileName, bytes, options);
        } catch (DoclingException ex) {
            if (ex.getType() == AiKnowledgeDoclingFailureTypeEnum.CONNECT) {
                throw exception(KNOWLEDGE_DOCLING_NOT_AVAILABLE, ex.getMessage());
            }
            throw exception(KNOWLEDGE_DOCLING_PARSE_FAIL, ex.getMessage());
        }
        AiKnowledgeDocumentParseRespBO result = AiKnowledgeDoclingResultParser.parse(response);
        if (StrUtil.isBlank(result.getContent())) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL);
        }

        // 4. 图片按部署上限裁剪，跳过张数记入快照
        YudaoAiProperties.Knowledge.Image limit = aiProperties.getKnowledge().getImage();
        int skipped = 0;
        List<AiKnowledgeDocumentParseRespBO.Image> kept = new ArrayList<>();
        if (extractImage) {
            for (AiKnowledgeDocumentParseRespBO.Image image : result.getImages()) {
                boolean tooBig = image.getBytes() != null && image.getBytes().length > limit.getMaxBytes();
                if (kept.size() >= limit.getMaxCount() || tooBig) {
                    skipped++;
                } else {
                    kept.add(image);
                }
            }
        }
        result.setImages(kept);

        // 5. 快照
        Map<String, Object> snapshot = buildSnapshot(knowledge, parseConfig, AiKnowledgeParseEngineEnum.DOCLING, doOcr, doTable);
        snapshot.put("imageExportMode", options.getImageExportMode());
        snapshot.put("pdfBackend", StrUtil.blankToDefault(config.getPdfBackend(), "服务默认"));
        snapshot.put("ocrLang", doOcr ? options.getOcrLang() : new ArrayList<>());
        snapshot.put("toFormats", options.getToFormats());
        snapshot.put("imageMaxCount", limit.getMaxCount());
        snapshot.put("imageMaxBytes", limit.getMaxBytes());
        snapshot.put("imageSkippedCount", skipped);
        AiKnowledgeDoclingStatusRespBO status = doclingStatus;
        snapshot.put("doclingVersion", status != null ? status.getVersion() : null);
        result.setParseSnapshot(snapshot);
        return result;
    }

    /**
     * 快照里的解析开关为实际生效值：BUILTIN 不支持 OCR 与表格结构，记为 false
     */
    private static Map<String, Object> buildSnapshot(AiKnowledgeDO knowledge, AiKnowledgeDO.ParseConfig parseConfig,
                                                     AiKnowledgeParseEngineEnum engine, boolean ocr, boolean table) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("engine", engine.getValue());
        snapshot.put("ocrEnabled", ocr);
        snapshot.put("tableStructureEnabled", table);
        snapshot.put("imageExtractEnabled", isImageExtractEnabled(parseConfig));
        snapshot.put("imageOcrEnabled", Boolean.TRUE.equals(parseConfig.getImageOcrEnabled()));
        snapshot.put("ocrModelId", knowledge.getOcrModelId());
        return snapshot;
    }

    /**
     * 是否提取图片：未配置时默认提取
     */
    private static boolean isImageExtractEnabled(AiKnowledgeDO.ParseConfig parseConfig) {
        return !Boolean.FALSE.equals(parseConfig.getImageExtractEnabled());
    }

    // ========== 解析：文件 ==========

    /**
     * 下载原文件
     */
    //  TODO @AI：抽到 aiknowutils 里？简化下？
    byte[] download(String url) {
        byte[] bytes;
        try {
            bytes = HttpUtil.downloadBytes(url);
        } catch (Exception ex) {
            log.error("[download][url({}) 文件下载失败]", url, ex);
            throw exception(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL);
        }
        if (ArrayUtil.isEmpty(bytes)) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_EMPTY);
        }
        return bytes;
    }

    /**
     * 文件名需要带扩展名（Docling 与内置提图都按扩展名判断类型）：优先文档名，其次 URL 路径，最后 fileType
     */
    //  TODO @AI：抽到 aiknowutils 里？简化下？
    private static String resolveFileName(AiKnowledgeDocumentDO document) {
        String name = StrUtil.blankToDefault(document.getName(), "document");
        if (StrUtil.isNotBlank(extensionOf(name))) {
            return name;
        }
        String urlName = StrUtil.isBlank(document.getUrl()) ? ""
                : FileUtil.getName(HttpUtils.decodeUrlPath(HttpUtils.removeUrlPathQueryAndFragment(document.getUrl())));
        if (StrUtil.isNotBlank(extensionOf(urlName))) {
            return name + "." + extensionOf(urlName);
        }
        return StrUtil.isNotBlank(document.getFileType()) ? name + "." + document.getFileType() : name;
    }

    /**
     * 是否 Markdown 源文件：按扩展名 md、markdown 判断
     */
    public static boolean isMarkdownFile(String fileName) {
        return AiDocumentUtils.isMarkdownExtension(extensionOf(fileName));
    }

    /**
     * 获得小写的文件扩展名；没有时返回空字符串
     */
    private static String extensionOf(String fileName) {
        return StrUtil.nullToEmpty(FileUtil.extName(fileName)).toLowerCase(Locale.ROOT);
    }

}
