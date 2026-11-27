package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.*;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDocumentSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.dal.redis.knowledge.AiKnowledgeDocumentLockRedisDAO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeDocumentIndexService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeParseResultBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai.util.AiKnowledgeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewRespVO.*;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 知识库文档 Service 实现类
 *
 * @author xiaoxin
 */
@Service
@Slf4j
public class AiKnowledgeDocumentServiceImpl implements AiKnowledgeDocumentService {

    // TODO @AI：变量注释；
    public static final String PREVIEW_TYPE_ORIGINAL = "ORIGINAL";
    // TODO @AI：变量注释；
    public static final String PREVIEW_TYPE_MARKDOWN = "MARKDOWN";
    // TODO @AI：变量注释；
    public static final String PREVIEW_TYPE_SUMMARY = "SUMMARY";

    // TODO @AI：properties 里？！
    /**
     * 处理中状态的过期时间：超过后（例如服务重启导致任务丢失）允许重试、删除
     *
     * 处理流程在解析、分段、图片 OCR、向量化各阶段开始前都会刷新更新时间（心跳），所以长耗时的 Docling 解析不会被误判为丢失
     */
    private static final Duration PROCESSING_STALE_DURATION = Duration.ofMinutes(30);

    @Resource
    private AiKnowledgeDocumentMapper documentMapper;

    // TODO @AI：完整拼写，不缩写呢？
    @Resource
    private AiKnowledgeChunkService chunkService;
    @Resource
    private AiKnowledgeChunkSplitter chunkSplitter;
    @Resource
    private AiKnowledgeDocumentIndexService processService;
    @Resource
    private AiKnowledgeDocumentImageService documentImageService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiKnowledgeDocumentLockRedisDAO documentLockRedisDAO;

    // TODO @AI：可以有办法，不引入 TransactionTemplate 哇？
    @Resource
    private TransactionTemplate transactionTemplate;

    // ========== 导入、去重 ==========

    // TODO @AI：方法内注释；
    @Override
    public List<AiKnowledgeDocumentImportPreviewRespVO> previewKnowledgeDocumentImport(
            AiKnowledgeDocumentImportPreviewReqVO reqVO) {
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqVO.getKnowledgeId());
        List<ImportItem> items = convertList(reqVO.getList(),
                item -> new ImportItem(item.getName(), StrUtil.trim(item.getUrl())));
        parseContentHashes(knowledge, items);
        List<Decision> decisions = decide(knowledge, items);
        List<AiKnowledgeDocumentImportPreviewRespVO> result = new ArrayList<>(decisions.size());
        for (Decision decision : decisions) {
            // TODO @AI：beanutils 拷贝；
            result.add(new AiKnowledgeDocumentImportPreviewRespVO().setName(decision.item.name).setUrl(decision.item.url)
                    .setResult(decision.result).setDuplicated(decision.duplicated)
                    .setDuplicateType(decision.duplicateType).setMatchedDocumentId(decision.matchedDocumentId)
                    .setMatchedDocumentName(decision.matchedDocumentName).setContentHash(decision.contentHash)
                    .setParseError(decision.parseError).setMessage(decision.message));
        }
        return result;
    }

    // TODO @AI：方法内注释；
    @Override
    public Long createKnowledgeDocument(AiKnowledgeDocumentCreateReqVO createReqVO) {
        AiKnowledgeDocumentCreateListReqVO listReqVO = BeanUtils.toBean(createReqVO, AiKnowledgeDocumentCreateListReqVO.class);
        listReqVO.setList(Collections.singletonList(BeanUtils.toBean(createReqVO, AiKnowledgeDocumentCreateListReqVO.Document.class)));
        AiKnowledgeDocumentCreateListRespVO respVO = createKnowledgeDocumentList(listReqVO);
        return CollUtil.getFirst(respVO.getIds());
    }

    @Override
    public AiKnowledgeDocumentCreateListRespVO createKnowledgeDocumentList(AiKnowledgeDocumentCreateListReqVO reqVO) {
        // 1.1 校验知识库、分段规则
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqVO.getKnowledgeId());
        AiKnowledgeDocumentDO rule = new AiKnowledgeDocumentDO().setChunkStrategy(reqVO.getChunkStrategy())
                .setChunkMaxTokens(reqVO.getChunkMaxTokens()).setChunkOverlapTokens(reqVO.getChunkOverlapTokens())
                .setDelimiter(reqVO.getDelimiter()).setChunkRegex(reqVO.getChunkRegex())
                .setChunkModelId(reqVO.getChunkModelId());
        chunkSplitter.validateAndNormalizeChunkRule(rule);
        // 1.2 构建导入项，并在锁外预解析内容哈希
        List<ImportItem> items = convertList(reqVO.getList(), item -> new ImportItem(item.getName(), StrUtil.trim(item.getUrl()))
                .setSource(item.getSource()).setFileType(item.getFileType()).setFileSize(item.getFileSize()));
        parseContentHashes(knowledge, items);

        // 2. 同一知识库串行：锁内同一事务完成「判重 + 入库」，REJECT / SKIP / OVERWRITE 不会被并发提交绕过；
        // 提交后才释放锁，后一个提交一定能看到前一个提交写入的文档
        ImportResult imported = documentLockRedisDAO.lockKnowledge(knowledge.getId(),
                () -> transactionTemplate.execute(status -> importDocuments(knowledge, rule, items)));

        // 3. 写入已提交，再逐个文件汇总结果、触发异步处理（避免异步任务读到未提交的文档）
        AiKnowledgeDocumentCreateListRespVO respVO = new AiKnowledgeDocumentCreateListRespVO()
                .setIds(new ArrayList<>()).setItems(new ArrayList<>());
        Iterator<AiKnowledgeDocumentDO> iterator = imported.documents.iterator();
        Long tenantId = TenantContextHolder.getTenantId();
        for (Decision decision : imported.decisions) {
            AiKnowledgeDocumentCreateListRespVO.Item item = new AiKnowledgeDocumentCreateListRespVO.Item()
                    .setName(decision.item.name).setResult(decision.result).setMessage(decision.message);
            if (decision.result == RESULT_IMPORT || decision.result == RESULT_OVERWRITE) {
                AiKnowledgeDocumentDO document = iterator.next();
                item.setDocumentId(document.getId());
                respVO.getIds().add(document.getId());
                processService.processAsync(tenantId, document.getId(), true);
            }
            respVO.getItems().add(item);
        }
        return respVO;
    }

    /**
     * 判重并写入文档记录：需在知识库导入锁内、同一事务中调用
     */
    private ImportResult importDocuments(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO rule, List<ImportItem> items) {
        // 1. 提交时复查去重：拒绝动作下有重复，整批不提交
        List<Decision> decisions = decide(knowledge, items);
        List<String> rejected = convertList(decisions, d -> d.result == RESULT_REJECT ? d.item.name : null);
        if (CollUtil.isNotEmpty(rejected)) {
            throw exception(KNOWLEDGE_DOCUMENT_DUPLICATE, CollUtil.join(rejected, "、"));
        }

        // 2. 文档记录入库
        List<AiKnowledgeDocumentDO> documents = new ArrayList<>();
        for (Decision decision : decisions) {
            if (decision.result == RESULT_IMPORT || decision.result == RESULT_OVERWRITE) {
                documents.add(buildDocument(knowledge.getId(), rule, decision));
            }
        }
        if (CollUtil.isNotEmpty(documents)) {
            documentMapper.insertBatch(documents);
        }
        return new ImportResult(decisions, documents);
    }

    /**
     * 预解析内容哈希（SHA-256）：只在内容判重策略下执行；解析失败不阻塞，只提示
     */
    // TODO @AI：方法内注释；
    private void parseContentHashes(AiKnowledgeDO knowledge, List<ImportItem> items) {
        int strategy = AiKnowledgeUtils.getDedupStrategy(knowledge.getDedupConfig());
        if (strategy != AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue()
                && strategy != AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT.getValue()) {
            return;
        }
        for (ImportItem item : items) {
            try {
                AiKnowledgeParseResultBO parsed = processService.parseDocument(knowledge,
                        new AiKnowledgeDocumentDO().setName(item.name).setUrl(item.url).setFileType(item.fileType), true);
                if (parsed != null && StrUtil.isNotBlank(parsed.getContent())) {
                    item.contentHash = DigestUtil.sha256Hex(parsed.getContent());
                } else {
                    item.parseError = "文档内容为空";
                }
            } catch (Exception ex) {
                log.warn("[parseContentHashes][知识库({}) 文件({}) 预解析失败]", knowledge.getId(), item.name, ex);
                item.parseError = StrUtil.blankToDefault(ex.getMessage(), "预解析失败");
            }
        }
    }

    // TODO @AI：beanutils 可以简化下这个方法么？
    private AiKnowledgeDocumentDO buildDocument(Long knowledgeId, AiKnowledgeDocumentDO rule, Decision decision) {
        ImportItem item = decision.item;
        AiKnowledgeDocumentDO document = new AiKnowledgeDocumentDO().setKnowledgeId(knowledgeId)
                .setName(item.name).setUrl(item.url)
                .setSource(ObjUtil.defaultIfNull(item.source, AiKnowledgeDocumentSourceEnum.UPLOAD.getValue()))
                .setFileType(StrUtil.blankToDefault(item.fileType, resolveFileType(item.name, item.url)))
                .setFileSize(item.fileSize)
                .setContentLength(0).setTokens(0).setRetrievalCount(0).setChunkCount(0).setImageCount(0)
                .setProcessStatus(AiKnowledgeProcessStatusEnum.PENDING.getValue())
                .setChunkStrategy(rule.getChunkStrategy()).setChunkMaxTokens(rule.getChunkMaxTokens())
                .setChunkOverlapTokens(rule.getChunkOverlapTokens()).setDelimiter(rule.getDelimiter())
                .setChunkRegex(rule.getChunkRegex()).setChunkModelId(rule.getChunkModelId())
                .setContentHash(decision.contentHash);
        if (decision.result == RESULT_OVERWRITE) {
            document.setReplaceDocumentId(decision.matchedDocumentId);
        }
        return document;
    }

    // TODO @AI：fileutils 是不是可以替代掉么？
    // TODO @AI：aidocumentutils 吸收下这个方法？
    private static String resolveFileType(String name, String url) {
        String ext = FileUtil.extName(name);
        if (StrUtil.isBlank(ext) && StrUtil.isNotBlank(url)) {
            ext = FileUtil.extName(StrUtil.subBefore(StrUtil.subBefore(url, "?", false), "#", false));
        }
        return StrUtil.isBlank(ext) ? null : ext.toLowerCase();
    }

    /**
     * 判重：同库未删除的文档加本批其他文件；批内互相重复只导入第一份
     */
    // TODO @AI：方法内注释？目前看着整个方法太空的感觉；
    private List<Decision> decide(AiKnowledgeDO knowledge, List<ImportItem> items) {
        int strategy = AiKnowledgeUtils.getDedupStrategy(knowledge.getDedupConfig());
        int action = AiKnowledgeUtils.getDedupAction(knowledge.getDedupConfig());
        boolean byName = strategy == AiKnowledgeDedupStrategyEnum.BY_NAME.getValue()
                || strategy == AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT.getValue();
        boolean byContent = strategy == AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue()
                || strategy == AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT.getValue();

        List<Decision> decisions = new ArrayList<>(items.size());
        Map<String, Integer> batchNames = new HashMap<>();
        Map<String, Integer> batchHashes = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            ImportItem item = items.get(i);
            Decision decision = new Decision(item);
            decisions.add(decision);
            if (strategy == AiKnowledgeDedupStrategyEnum.NONE.getValue()) {
                decision.message = "未开启判重";
                continue;
            }

            // 1. 内容哈希：解析后文本的 SHA-256，已由 parseContentHashes 在锁外预解析；解析失败不阻塞，只提示
            if (byContent) {
                decision.contentHash = item.contentHash;
                decision.parseError = item.parseError;
            }

            // 2. 本批重复：只导入第一份
            Integer firstByName = byName ? batchNames.get(item.name) : null;
            Integer firstByHash = decision.contentHash != null ? batchHashes.get(decision.contentHash) : null;
            Integer first = firstByName != null ? firstByName : firstByHash;
            if (first != null) {
                decision.result = RESULT_SKIP;
                decision.duplicated = true;
                decision.duplicateType = DUPLICATE_TYPE_BATCH;
                decision.message = "与本批第 " + (first + 1) + " 个文件重复，只导入第一份";
                continue;
            }
            if (byName) { // 只登记第一份；批内重复的文件不导入，不参与后面文件的比较
                batchNames.put(item.name, i);
            }
            if (decision.contentHash != null) {
                batchHashes.put(decision.contentHash, i);
            }

            // 3. 同库已有文档
            Map<Long, AiKnowledgeDocumentDO> matched = new LinkedHashMap<>();
            boolean nameMatched = false;
            boolean contentMatched = false;
            if (byName) {
                for (AiKnowledgeDocumentDO document : documentMapper.selectListByKnowledgeIdAndName(knowledge.getId(), item.name)) {
                    matched.put(document.getId(), document);
                    nameMatched = true;
                }
            }
            if (decision.contentHash != null) {
                for (AiKnowledgeDocumentDO document : documentMapper.selectListByKnowledgeIdAndContentHash(
                        knowledge.getId(), decision.contentHash)) {
                    matched.put(document.getId(), document);
                    contentMatched = true;
                }
            }
            if (matched.isEmpty()) {
                decision.message = "无重复，将正常导入";
                continue;
            }
            decision.duplicated = true;
            decision.duplicateType = nameMatched && contentMatched ? DUPLICATE_TYPE_NAME_AND_CONTENT
                    : nameMatched ? DUPLICATE_TYPE_NAME : DUPLICATE_TYPE_CONTENT;
            AiKnowledgeDocumentDO first0 = matched.values().iterator().next();
            decision.matchedDocumentId = first0.getId();
            decision.matchedDocumentName = first0.getName();
            String reason = (nameMatched && contentMatched ? "文件名和内容" : nameMatched ? "文件名" : "内容")
                    + "与已有文档「" + first0.getName() + "」重复";

            // 4. 按冲突动作
            if (action == AiKnowledgeDedupActionEnum.SKIP.getValue()) {
                decision.result = RESULT_SKIP;
                decision.message = reason + "，将跳过";
            } else if (action == AiKnowledgeDedupActionEnum.OVERWRITE.getValue()) {
                if (matched.size() > 1) {
                    decision.result = RESULT_CONFLICT;
                    decision.matchedDocumentId = null;
                    decision.message = "命中多份已有文档，无法确定覆盖对象，该文件不会导入";
                } else if (isProcessing(first0, true)) {
                    decision.result = RESULT_CONFLICT;
                    decision.message = reason + "，但旧文档正在处理中，该文件不会导入";
                } else {
                    decision.result = RESULT_OVERWRITE;
                    decision.message = reason + "，新文档处理成功后将替换旧文档";
                }
            } else {
                decision.result = RESULT_REJECT;
                decision.message = reason + "，请移除后再提交";
            }
        }
        return decisions;
    }

    // ========== 查询 ==========

    @Override
    public PageResult<AiKnowledgeDocumentDO> getKnowledgeDocumentPage(AiKnowledgeDocumentPageReqVO pageReqVO) {
        return documentMapper.selectPage(pageReqVO);
    }

    @Override
    public AiKnowledgeDocumentDO getKnowledgeDocument(Long id) {
        return documentMapper.selectById(id);
    }

    @Override
    public AiKnowledgeDocumentDO validateKnowledgeDocumentExists(Long id) {
        AiKnowledgeDocumentDO document = documentMapper.selectById(id);
        if (document == null) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        }
        return document;
    }

    @Override
    public List<AiKnowledgeDocumentDO> getKnowledgeDocumentList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return documentMapper.selectByIds(ids);
    }

    @Override
    public List<AiKnowledgeDocumentDO> getKnowledgeDocumentListByKnowledgeId(Long knowledgeId) {
        return documentMapper.selectListByKnowledgeId(knowledgeId);
    }

    @Override
    public AiKnowledgeDocumentPreviewRespVO previewKnowledgeDocument(Long id, String type) {
        AiKnowledgeDocumentDO document = validateKnowledgeDocumentExists(id);
        String previewType = StrUtil.blankToDefault(type, PREVIEW_TYPE_ORIGINAL).toUpperCase();
        AiKnowledgeDocumentPreviewRespVO respVO = new AiKnowledgeDocumentPreviewRespVO().setId(id)
                .setName(document.getName()).setFileType(document.getFileType())
                .setUrl(document.getUrl())
                .setType(previewType);
        switch (previewType) {
            case PREVIEW_TYPE_ORIGINAL:
                return respVO.setContent(document.getContent());
            case PREVIEW_TYPE_MARKDOWN:
                return buildMarkdownPreview(respVO, document);
            case PREVIEW_TYPE_SUMMARY:
                AiKnowledgeDocumentDO.ProcessMetadata metadata = document.getProcessMetadata();
                // TODO @AI：beanutils 简化下？
                return respVO.setSummary(new AiKnowledgeDocumentPreviewRespVO.Summary()
                        .setPageCount(document.getPageCount()).setElementCount(document.getElementCount())
                        .setTableCount(document.getTableCount()).setImageCount(document.getImageCount())
                        .setChunkCount(document.getChunkCount()).setContentLength(document.getContentLength())
                        .setTokens(document.getTokens())
                        .setParseSnapshot(metadata != null ? metadata.getParseSnapshot() : null)
                        .setEngineMetadata(metadata != null ? metadata.getEngineMetadata() : null)
                        .setSplitter(metadata != null ? metadata.getSplitter() : null));
            default:
                throw exception(KNOWLEDGE_DOCUMENT_PREVIEW_UNSUPPORTED, type);
        }
    }

    /**
     * Markdown 预览：标明来源（Docling 产出 / Markdown 源文件原文）；为空时给出原因，不把解析后的纯文本当作 Markdown
     */
    // TODO @AI：方法内注释？
    static AiKnowledgeDocumentPreviewRespVO buildMarkdownPreview(AiKnowledgeDocumentPreviewRespVO respVO,
                                                                AiKnowledgeDocumentDO document) {
        AiKnowledgeDocumentDO.ProcessMetadata metadata = document.getProcessMetadata();
        Object engine = metadata != null && metadata.getParseSnapshot() != null
                ? metadata.getParseSnapshot().get("engine") : null;
        boolean builtin = engine != null && String.valueOf(AiKnowledgeParseEngineEnum.BUILTIN.getValue()).equals(engine.toString());
        if (StrUtil.isNotBlank(document.getMdContent())) {
            return respVO.setMdContent(document.getMdContent()).setMdSource(builtin && isMarkdownDocument(document)
                    ? AiKnowledgeDocumentPreviewRespVO.MD_SOURCE_ORIGINAL : AiKnowledgeDocumentPreviewRespVO.MD_SOURCE_DOCLING);
        }
        if (engine == null) {
            return respVO.setMdEmptyReason("文档尚未完成解析");
        }
        if (!builtin) {
            return respVO.setMdEmptyReason("Docling 未产出 Markdown");
        }
        return respVO.setMdEmptyReason("内置解析不产出 Markdown（仅 Markdown 源文件展示原文），解析文本请查看「原文」页签");
    }

    // TODO @AI：md、markdown 看看哪里美剧侠？然后最好 equalsany 简化下判断；
    private static boolean isMarkdownDocument(AiKnowledgeDocumentDO document) {
        String extension = StrUtil.blankToDefault(document.getFileType(), FileNameUtil.extName(document.getName()));
        extension = StrUtil.removePrefix(StrUtil.nullToEmpty(extension).toLowerCase(Locale.ROOT), ".");
        return "md".equals(extension) || "markdown".equals(extension);
    }

    @Override
    public List<AiKnowledgeDocumentProcessRespVO> getKnowledgeDocumentProcessList(Collection<Long> ids) {
        return BeanUtils.toBean(getKnowledgeDocumentList(ids), AiKnowledgeDocumentProcessRespVO.class);
    }

    @Override
    public Map<Long, long[]> getKnowledgeStatsMap(Collection<Long> knowledgeIds) {
        Map<Long, long[]> result = new HashMap<>();
        for (Map<String, Object> row : documentMapper.selectStatsList(knowledgeIds, AiKnowledgeProcessStatusEnum.COMPLETED.getValue())) {
            // 不同数据库返回的列名大小写不同，这里统一按忽略大小写读取
            Map<String, Object> ignoreCase = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            ignoreCase.putAll(row);
            result.put(((Number) ignoreCase.get("knowledgeId")).longValue(), new long[]{
                    ((Number) ignoreCase.get("documentCount")).longValue(),
                    ((Number) ignoreCase.get("chunkCount")).longValue()});
        }
        return result;
    }

    @Override
    public long getCompletedDocumentCount(Long knowledgeId) {
        return documentMapper.selectCountByKnowledgeIdAndProcessStatus(knowledgeId,
                AiKnowledgeProcessStatusEnum.COMPLETED.getValue());
    }

    // ========== 更新、重新处理 ==========

    @Override
    public void updateKnowledgeDocument(AiKnowledgeDocumentUpdateReqVO reqVO) {
        // 1. 校验：存在、不在处理中
        AiKnowledgeDocumentDO document = validateKnowledgeDocumentExists(reqVO.getId());
        validateNotProcessing(document, false);

        // 2. 合并分段规则：未传的字段沿用文档当前值；整体校验后，与当前方式无关的字段置空
        // TODO @AI：beanutils to简化下？
        // TODO @AI：一些 ObjUtil.defaultIfNull( 会不会过度；这里只是问下哈？
        AiKnowledgeDocumentDO rule = new AiKnowledgeDocumentDO()
                .setChunkStrategy(ObjUtil.defaultIfNull(reqVO.getChunkStrategy(), document.getChunkStrategy()))
                .setChunkMaxTokens(ObjUtil.defaultIfNull(reqVO.getChunkMaxTokens(), document.getChunkMaxTokens()))
                .setChunkOverlapTokens(ObjUtil.defaultIfNull(reqVO.getChunkOverlapTokens(), document.getChunkOverlapTokens()))
                .setDelimiter(ObjUtil.defaultIfNull(reqVO.getDelimiter(), document.getDelimiter()))
                .setChunkRegex(ObjUtil.defaultIfNull(reqVO.getChunkRegex(), document.getChunkRegex()))
                .setChunkModelId(ObjUtil.defaultIfNull(reqVO.getChunkModelId(), document.getChunkModelId()));
        chunkSplitter.validateAndNormalizeChunkRule(rule);

        // 3. 更新：置空的字段需要显式写 null
        documentMapper.updateNameAndChunkRule(document.getId(), StrUtil.blankToDefault(reqVO.getName(), document.getName()), rule);
    }

    // TODO @AI：方法 内注释：
    @Override
    public void rechunkKnowledgeDocument(Long id) {
        AiKnowledgeDocumentDO document = validateKnowledgeDocumentExists(id);
        validateNotProcessing(document, true);
        if (StrUtil.isBlank(document.getContent())) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_COMPLETED); // 还没有解析出正文，请使用重新处理
        }
        if (!markPending(document)) { // CAS：并发提交时只有一个能进入待处理
            throw exception(KNOWLEDGE_DOCUMENT_PROCESSING);
        }
        // TODO @AI：需要设置 TenantContextHolder.getTenantId() 么？我记得 ttl 已经处理 了这个情况了；不用手段传入 tenantid；
        processService.processAsync(TenantContextHolder.getTenantId(), id, false);
    }

    // TODO @AI：方法 内注释：
    @Override
    public void reprocessKnowledgeDocumentList(Collection<Long> ids) {
        // 处理中（含待处理）的文档自动跳过；全部都在处理中时提示
        List<AiKnowledgeDocumentDO> documents = CollectionUtils.filterList(getKnowledgeDocumentList(ids),
                document -> !isProcessing(document, true));
        // CAS 抢占：并发提交时已被其他请求置为待处理的文档同样跳过
        documents = CollectionUtils.filterList(documents, this::markPending);
        if (CollUtil.isEmpty(documents)) {
            throw exception(KNOWLEDGE_DOCUMENT_PROCESSING);
        }
        // TODO @AI：需要设置 TenantContextHolder.getTenantId() 么？我记得 ttl 已经处理 了这个情况了；不用手段传入 tenantid；
        for (AiKnowledgeDocumentDO document : documents) {
            processService.processAsync(TenantContextHolder.getTenantId(), document.getId(), true);
        }
    }

    /**
     * 条件置为待处理：仅当文档不在处理中（或处理中已超时丢失）时成功，避免并发删除、重建分段
     *
     * @return 是否抢占成功
     */
    private boolean markPending(AiKnowledgeDocumentDO document) {
        return documentMapper.updateByIdIfNotProcessing(new AiKnowledgeDocumentDO().setId(document.getId())
                        .setProcessStatus(AiKnowledgeProcessStatusEnum.PENDING.getValue()).setProcessErrorMessage(""),
                LocalDateTime.now().minus(PROCESSING_STALE_DURATION)) > 0;
    }

    // ========== 删除 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeDocument(Long id) {
        // 1. 校验存在、不在处理中
        AiKnowledgeDocumentDO document = validateKnowledgeDocumentExists(id);
        validateNotProcessing(document, false);

        // 2. 删除
        deleteDocument(document);
    }

    // TODO @AI：方法内注释；
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeDocumentList(Collection<Long> ids) {
        List<AiKnowledgeDocumentDO> documents = getKnowledgeDocumentList(ids);
        documents.forEach(document -> validateNotProcessing(document, false));
        documents.forEach(this::deleteDocument);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeDocumentByKnowledgeId(Long knowledgeId) {
        // 知识库整体删除：不再要求文档不在处理中
        documentMapper.selectListByKnowledgeId(knowledgeId).forEach(this::deleteDocument);
    }

    // TODO @AI：方法注释；
    private void deleteDocument(AiKnowledgeDocumentDO document) {
        // 1. 分段（含向量、全文索引、图片关联）
        chunkService.deleteKnowledgeChunkByDocumentId(document.getId());
        // 2. 图片及其文件
        documentImageService.deleteByDocumentId(document.getId());
        // 3. 文档
        documentMapper.deleteById(document.getId());
    }

    // ========== 状态校验 ==========

    /**
     * 校验文档不在处理中
     *
     * @param includePending 待处理是否也视为处理中
     */
    private void validateNotProcessing(AiKnowledgeDocumentDO document, boolean includePending) {
        if (isProcessing(document, includePending)) {
            throw exception(KNOWLEDGE_DOCUMENT_PROCESSING);
        }
    }

    // TODO @AI：方法注释；
    private static boolean isProcessing(AiKnowledgeDocumentDO document, boolean includePending) {
        Integer status = document.getProcessStatus();
        boolean processing = ObjUtil.equal(status, AiKnowledgeProcessStatusEnum.PARSING.getValue())
                || ObjUtil.equal(status, AiKnowledgeProcessStatusEnum.PROCESSING.getValue())
                || (includePending && ObjUtil.equal(status, AiKnowledgeProcessStatusEnum.PENDING.getValue()));
        if (!processing) {
            return false;
        }
        // 长时间没有更新：任务已丢失（例如服务重启），允许重试、删除
        LocalDateTime updateTime = document.getUpdateTime();
        return updateTime == null || updateTime.isAfter(LocalDateTime.now().minus(PROCESSING_STALE_DURATION));
    }

    // ========== 内部类 ==========

    // TODO @AI：jdk8 兼容性；lombok 简化下；
    private static class ImportItem {

        private final String name;
        private final String url;
        private Integer source;
        private String fileType;
        private Long fileSize;
        private String contentHash;
        private String parseError;

        ImportItem(String name, String url) {
            this.name = name;
            this.url = url;
        }

        ImportItem setSource(Integer source) {
            this.source = source;
            return this;
        }

        ImportItem setFileType(String fileType) {
            this.fileType = fileType;
            return this;
        }

        ImportItem setFileSize(Long fileSize) {
            this.fileSize = fileSize;
            return this;
        }

    }

    // TODO @AI：jdk8 兼容性；
    private record ImportResult(List<Decision> decisions, List<AiKnowledgeDocumentDO> documents) {
    }

    // TODO @AI：注释补全；
    private static class Decision {

        private final ImportItem item;
        private int result = RESULT_IMPORT;
        private boolean duplicated;
        private String duplicateType;
        private Long matchedDocumentId;
        private String matchedDocumentName;
        private String contentHash;
        private String parseError;
        private String message;

        Decision(ImportItem item) {
            this.item = item;
        }

    }

}
