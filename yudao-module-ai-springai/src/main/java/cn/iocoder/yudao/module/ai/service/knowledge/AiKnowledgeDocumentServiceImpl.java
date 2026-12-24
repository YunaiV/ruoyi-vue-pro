package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentProcessRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDocumentDuplicateTypeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDocumentImportResultEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDocumentSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.dal.redis.knowledge.AiKnowledgeDocumentLockRedisDAO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai.util.AiDocumentUtils;
import cn.iocoder.yudao.module.ai.util.AiKnowledgeUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 知识库文档 Service 实现类
 *
 * @author xiaoxin
 */
@Service
@Validated
@Slf4j
public class AiKnowledgeDocumentServiceImpl implements AiKnowledgeDocumentService {

    /**
     * 预览类型：原文，解析后的纯文本
     */
    public static final String PREVIEW_TYPE_ORIGINAL = "ORIGINAL";
    /**
     * 预览类型：Markdown
     */
    public static final String PREVIEW_TYPE_MARKDOWN = "MARKDOWN";
    /**
     * 预览类型：摘要，页数、分段数等统计与解析快照
     */
    public static final String PREVIEW_TYPE_SUMMARY = "SUMMARY";

    @Resource
    private AiKnowledgeDocumentMapper documentMapper;

    @Resource
    private AiKnowledgeDocumentLockRedisDAO documentLockRedisDAO;

    @Resource
    private AiKnowledgeChunkService knowledgeChunkService;
    @Resource
    private AiKnowledgeIndexService knowledgeIndexService;
    @Resource
    private AiKnowledgeDocumentImageService knowledgeDocumentImageService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;

    @Resource
    private AiKnowledgeChunkSplitter knowledgeChunkSplitter;
    @Resource
    private YudaoAiProperties aiProperties;

    // ========== 导入、去重 ==========

    // TODO DONE @AI：方法内注释；
    @Override
    public List<AiKnowledgeDocumentImportPreviewRespVO> previewKnowledgeDocumentImport(
            AiKnowledgeDocumentImportPreviewReqVO reqVO) {
        // 1. 构建导入项，按内容判重时预解析内容哈希
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqVO.getKnowledgeId());
        List<ImportItem> items = convertList(reqVO.getList(),
                item -> new ImportItem(item.getName(), StrUtil.trim(item.getUrl())));
        parseContentHashes(knowledge, items);

        // 2. 判重，并转换为预览结果；带上本次实际使用的去重设置，提交时原样带回用于核对
        int strategy = AiKnowledgeUtils.getDedupStrategy(knowledge.getDedupConfig());
        int action = AiKnowledgeUtils.getDedupAction(knowledge.getDedupConfig());
        return convertList(decide(knowledge, items), decision -> BeanUtils.toBean(decision, AiKnowledgeDocumentImportPreviewRespVO.class)
                .setName(decision.getItem().getName()).setUrl(decision.getItem().getUrl())
                .setDedupStrategy(strategy).setDedupAction(action));
    }

    @Override
    public Long createKnowledgeDocument(AiKnowledgeDocumentCreateReqVO createReqVO) {
        // 1. 转换为只有一个文件的批量请求：分段规则在请求上，文件信息在列表项上
        AiKnowledgeDocumentCreateListReqVO listReqVO = BeanUtils.toBean(createReqVO, AiKnowledgeDocumentCreateListReqVO.class);
        listReqVO.setList(Collections.singletonList(BeanUtils.toBean(createReqVO, AiKnowledgeDocumentCreateListReqVO.Document.class)));
        // 2. 复用批量导入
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
        knowledgeChunkSplitter.validateAndNormalizeChunkRule(rule);
        // 1.2 构建导入项，并在锁外预解析内容哈希
        List<ImportItem> items = convertList(reqVO.getList(), item -> new ImportItem(item.getName(), StrUtil.trim(item.getUrl()))
                .setSource(item.getSource()).setFileType(item.getFileType()).setFileSize(item.getFileSize())
                .setExpectedResult(item.getExpectedResult()).setExpectedMatchedDocumentId(item.getExpectedMatchedDocumentId()));
        parseContentHashes(knowledge, items);

        // 2. 同一知识库串行：锁内同一事务完成「判重 + 核对预期 + 入库」，REJECT / SKIP / OVERWRITE 不会被并发提交绕过；
        // 提交后才释放锁，后一个提交一定能看到前一个提交写入的文档
        ImportResult imported = documentLockRedisDAO.lockKnowledge(knowledge.getId(),
                () -> getSelf().importDocuments(knowledge.getId(), rule, items,
                        reqVO.getExpectedDedupStrategy(), reqVO.getExpectedDedupAction())); // 通过代理调用，使 @Transactional 生效

        // 3. 写入已提交，再逐个文件汇总结果、触发异步处理（避免异步任务读到未提交的文档）
        AiKnowledgeDocumentCreateListRespVO respVO = new AiKnowledgeDocumentCreateListRespVO()
                .setIds(new ArrayList<>()).setItems(new ArrayList<>());
        Iterator<AiKnowledgeDocumentDO> iterator = imported.getDocuments().iterator();
        for (Decision decision : imported.getDecisions()) {
            AiKnowledgeDocumentCreateListRespVO.Item item = new AiKnowledgeDocumentCreateListRespVO.Item()
                    .setName(decision.item.name).setResult(decision.result).setMessage(decision.message)
                    .setChanged(decision.changed);
            if (isImportDecision(decision)) {
                AiKnowledgeDocumentDO document = iterator.next();
                item.setDocumentId(document.getId());
                respVO.getIds().add(document.getId());
                knowledgeIndexService.processKnowledgeDocumentAsync(document.getId(), true);
            }
            respVO.getItems().add(item);
        }
        return respVO;
    }

    /**
     * 判重、核对预期并写入文档记录：需在知识库导入锁内、通过代理调用，判重与入库在同一事务里，方法返回即提交
     *
     * 提交方带了导入预览时的预期（去重设置、每个文件的结论与命中文档）时，与锁内复查的结果核对：
     * 不一致的文件标记为已变化，不入库、不替换旧文档，由提交方重新预览确认；没带预期时不核对
     *
     * @param knowledgeId           知识库编号
     * @param rule                  分段规则
     * @param items                 导入项
     * @param expectedDedupStrategy 预览时的去重策略，可空
     * @param expectedDedupAction   预览时的冲突动作，可空
     * @return 判重结论与已入库的文档
     */
    @Transactional(rollbackFor = Exception.class)
    public ImportResult importDocuments(Long knowledgeId, AiKnowledgeDocumentDO rule, List<ImportItem> items,
                                        Integer expectedDedupStrategy, Integer expectedDedupAction) {
        // 1. 锁内重新读取知识库，按最新的去重设置复查
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(knowledgeId);
        List<Decision> decisions = decide(knowledge, items);

        // 2.1 核对去重设置：策略或动作与预览时不同，整批需要重新确认
        boolean expected = expectedDedupStrategy != null || expectedDedupAction != null
                || CollUtil.contains(items, item -> item.getExpectedResult() != null);
        if ((expectedDedupStrategy != null
                && expectedDedupStrategy != AiKnowledgeUtils.getDedupStrategy(knowledge.getDedupConfig()))
                || (expectedDedupAction != null
                && expectedDedupAction != AiKnowledgeUtils.getDedupAction(knowledge.getDedupConfig()))) {
            decisions.forEach(decision -> decision.setChanged(true)
                    .setMessage("知识库的去重设置已变化，该文件未导入，请重新确认"));
            return new ImportResult(decisions, Collections.emptyList());
        }
        // 2.2 拒绝动作下有重复，整批不提交：带了预期时交回重新确认，没带时保持原有的报错
        List<String> rejected = convertList(decisions,
                d -> ObjUtil.equal(d.result, AiKnowledgeDocumentImportResultEnum.REJECT.getValue()) ? d.item.name : null);
        if (CollUtil.isNotEmpty(rejected)) {
            if (!expected) {
                throw exception(KNOWLEDGE_DOCUMENT_DUPLICATE, CollUtil.join(rejected, "、"));
            }
            for (Decision decision : decisions) {
                decision.setChanged(true);
                if (ObjUtil.notEqual(decision.result, AiKnowledgeDocumentImportResultEnum.REJECT.getValue())) {
                    decision.setMessage("同批有重复文件被拒绝，整批未提交，请重新确认");
                }
            }
            return new ImportResult(decisions, Collections.emptyList());
        }
        // 2.3 逐个文件核对结论与命中的文档：新出现重复、覆盖对象换了、重复已消失等，都需要重新确认
        for (Decision decision : decisions) {
            ImportItem item = decision.getItem();
            if (item.getExpectedResult() != null && (ObjUtil.notEqual(item.getExpectedResult(), decision.result)
                    || ObjUtil.notEqual(item.getExpectedMatchedDocumentId(), decision.matchedDocumentId))) {
                decision.setChanged(true).setMessage("判重结果已变化，该文件未导入，请重新确认：" + decision.message);
            }
        }

        // 3. 文档记录入库
        List<AiKnowledgeDocumentDO> documents = new ArrayList<>();
        for (Decision decision : decisions) {
            if (isImportDecision(decision)) {
                documents.add(buildDocument(knowledgeId, rule, decision));
            }
        }
        if (CollUtil.isNotEmpty(documents)) {
            documentMapper.insertBatch(documents);
        }
        return new ImportResult(decisions, documents);
    }

    /**
     * 判重结论是否需要入库：正常导入、覆盖旧文档，且没有被标记为已变化
     */
    private static boolean isImportDecision(Decision decision) {
        return !decision.isChanged() && ObjectUtils.equalsAny(decision.getResult(),
                AiKnowledgeDocumentImportResultEnum.IMPORT.getValue(), AiKnowledgeDocumentImportResultEnum.OVERWRITE.getValue());
    }

    /**
     * 预解析内容哈希（SHA-256）：只在内容判重策略下执行；解析失败不阻塞，只提示
     */
    // TODO DONE @AI：方法内注释；
    private void parseContentHashes(AiKnowledgeDO knowledge, List<ImportItem> items) {
        // 1. 不按内容判重时不解析
        int strategy = AiKnowledgeUtils.getDedupStrategy(knowledge.getDedupConfig());
        if (strategy != AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue()
                && strategy != AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT.getValue()) {
            return;
        }
        // 2. 逐个解析（走解析缓存），取正文的哈希；失败记录原因，由判重结果带给前端
        for (ImportItem item : items) {
            try {
                AiKnowledgeDocumentParseRespBO parsed = knowledgeIndexService.parseKnowledgeDocument(knowledge,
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

    /**
     * 构建待入库的文档：待处理状态，计数为 0；覆盖导入时记录待替换的旧文档
     */
    private AiKnowledgeDocumentDO buildDocument(Long knowledgeId, AiKnowledgeDocumentDO rule, Decision decision) {
        ImportItem item = decision.getItem();
        AiKnowledgeDocumentDO document = BeanUtils.toBean(rule, AiKnowledgeDocumentDO.class).setKnowledgeId(knowledgeId)
                .setName(item.getName()).setUrl(item.getUrl())
                .setSource(ObjUtil.defaultIfNull(item.getSource(), AiKnowledgeDocumentSourceEnum.UPLOAD.getValue()))
                .setFileType(StrUtil.blankToDefault(item.getFileType(), AiDocumentUtils.getFileType(item.getName(), item.getUrl())))
                .setFileSize(item.getFileSize())
                .setContentLength(0).setTokens(0).setRetrievalCount(0).setChunkCount(0).setImageCount(0)
                .setProcessStatus(AiKnowledgeProcessStatusEnum.PENDING.getValue())
                .setContentHash(decision.getContentHash());
        if (ObjUtil.equal(decision.getResult(), AiKnowledgeDocumentImportResultEnum.OVERWRITE.getValue())) {
            document.setReplaceDocumentId(decision.getMatchedDocumentId());
        }
        return document;
    }

    /**
     * 判重：同库未删除的文档加本批其他文件；批内互相重复只导入第一份
     */
    private List<Decision> decide(AiKnowledgeDO knowledge, List<ImportItem> items) {
        // 0.1 判重策略、冲突动作
        int strategy = AiKnowledgeUtils.getDedupStrategy(knowledge.getDedupConfig());
        int action = AiKnowledgeUtils.getDedupAction(knowledge.getDedupConfig());
        boolean byName = strategy == AiKnowledgeDedupStrategyEnum.BY_NAME.getValue()
                || strategy == AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT.getValue();
        boolean byContent = strategy == AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue()
                || strategy == AiKnowledgeDedupStrategyEnum.BY_NAME_OR_CONTENT.getValue();

        // 0.2 本批已登记的文件名、内容哈希 → 文件在本批的下标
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
                decision.result = AiKnowledgeDocumentImportResultEnum.SKIP.getValue();
                decision.duplicated = true;
                decision.duplicateType = AiKnowledgeDocumentDuplicateTypeEnum.BATCH.getValue();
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
            decision.duplicateType = nameMatched && contentMatched ? AiKnowledgeDocumentDuplicateTypeEnum.NAME_AND_CONTENT.getValue()
                    : nameMatched ? AiKnowledgeDocumentDuplicateTypeEnum.NAME.getValue() : AiKnowledgeDocumentDuplicateTypeEnum.CONTENT.getValue();
            AiKnowledgeDocumentDO first0 = matched.values().iterator().next();
            decision.matchedDocumentId = first0.getId();
            decision.matchedDocumentName = first0.getName();
            String reason = (nameMatched && contentMatched ? "文件名和内容" : nameMatched ? "文件名" : "内容")
                    + "与已有文档「" + first0.getName() + "」重复";

            // 4. 按冲突动作
            if (action == AiKnowledgeDedupActionEnum.SKIP.getValue()) {
                decision.result = AiKnowledgeDocumentImportResultEnum.SKIP.getValue();
                decision.message = reason + "，将跳过";
            } else if (action == AiKnowledgeDedupActionEnum.OVERWRITE.getValue()) {
                if (matched.size() > 1) {
                    decision.result = AiKnowledgeDocumentImportResultEnum.CONFLICT.getValue();
                    decision.matchedDocumentId = null;
                    decision.message = "命中多份已有文档，无法确定覆盖对象，该文件不会导入";
                } else if (isProcessing(first0, true)) {
                    decision.result = AiKnowledgeDocumentImportResultEnum.CONFLICT.getValue();
                    decision.message = reason + "，但旧文档正在处理中，该文件不会导入";
                } else {
                    decision.result = AiKnowledgeDocumentImportResultEnum.OVERWRITE.getValue();
                    decision.message = reason + "，新文档处理成功后将替换旧文档";
                }
            } else {
                decision.result = AiKnowledgeDocumentImportResultEnum.REJECT.getValue();
                decision.message = reason + "，请移除后再提交";
            }
        }
        return decisions;
    }

    // ========== 更新、重新处理 ==========

    @Override
    public void updateKnowledgeDocument(AiKnowledgeDocumentUpdateReqVO reqVO) {
        // 1. 校验：存在、不在处理中
        AiKnowledgeDocumentDO document = validateKnowledgeDocumentExists(reqVO.getId());
        validateNotProcessing(document, false);

        // 2. 合并分段规则：未传的字段沿用文档当前值；整体校验后，与当前方式无关的字段置空
        AiKnowledgeDocumentDO rule = new AiKnowledgeDocumentDO()
                .setChunkStrategy(ObjUtil.defaultIfNull(reqVO.getChunkStrategy(), document.getChunkStrategy()))
                .setChunkMaxTokens(ObjUtil.defaultIfNull(reqVO.getChunkMaxTokens(), document.getChunkMaxTokens()))
                .setChunkOverlapTokens(ObjUtil.defaultIfNull(reqVO.getChunkOverlapTokens(), document.getChunkOverlapTokens()))
                .setDelimiter(ObjUtil.defaultIfNull(reqVO.getDelimiter(), document.getDelimiter()))
                .setChunkRegex(ObjUtil.defaultIfNull(reqVO.getChunkRegex(), document.getChunkRegex()))
                .setChunkModelId(ObjUtil.defaultIfNull(reqVO.getChunkModelId(), document.getChunkModelId()));
        knowledgeChunkSplitter.validateAndNormalizeChunkRule(rule);

        // 3. 更新：置空的字段需要显式写 null
        documentMapper.updateNameAndChunkRuleById(document.getId(), StrUtil.blankToDefault(reqVO.getName(), document.getName()), rule);
    }

    @Override
    public void rechunkKnowledgeDocument(Long id) {
        // 1.1 校验存在、不在处理中（含待处理）
        AiKnowledgeDocumentDO document = validateKnowledgeDocumentExists(id);
        validateNotProcessing(document, true);
        // 1.2 校验已有解析出的正文：没有时请使用重新处理
        if (StrUtil.isBlank(document.getContent())) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_COMPLETED);
        }

        // 2. 置为待处理：CAS，并发提交时只有一个能成功
        if (!markPending(document)) {
            throw exception(KNOWLEDGE_DOCUMENT_PROCESSING);
        }

        // 3. 异步处理：仅重切，不重新解析
        knowledgeIndexService.processKnowledgeDocumentAsync(id, false);
    }

    @Override
    public void reprocessKnowledgeDocumentList(Collection<Long> ids) {
        // 1. 过滤：处理中（含待处理）的文档自动跳过
        List<AiKnowledgeDocumentDO> documents = CollectionUtils.filterList(getKnowledgeDocumentList(ids),
                document -> !isProcessing(document, true));

        // 2. 置为待处理：CAS，并发提交时已被其他请求抢到的文档同样跳过；全部都在处理中时提示
        documents = CollectionUtils.filterList(documents, this::markPending);
        if (CollUtil.isEmpty(documents)) {
            throw exception(KNOWLEDGE_DOCUMENT_PROCESSING);
        }

        // 3. 逐个异步处理：重新解析 + 重切
        for (AiKnowledgeDocumentDO document : documents) {
            knowledgeIndexService.processKnowledgeDocumentAsync(document.getId(), true);
        }
    }

    /**
     * 条件置为待处理：仅当文档不在处理中（或处理中已超时丢失）时成功，避免并发删除、重建分段
     *
     * @return 是否抢占成功
     */
    private boolean markPending(AiKnowledgeDocumentDO document) {
        return documentMapper.updateByIdAndProcessStatusInOrUpdateTimeLt(new AiKnowledgeDocumentDO().setId(document.getId())
                        .setProcessStatus(AiKnowledgeProcessStatusEnum.PENDING.getValue()).setProcessErrorMessage(""),
                Arrays.asList(AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), AiKnowledgeProcessStatusEnum.FAILED.getValue()),
                LocalDateTime.now().minus(aiProperties.getKnowledge().getDocumentProcessTimeout())) > 0;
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeDocumentList(Collection<Long> ids) {
        // 1. 校验都不在处理中：有一个在处理中就整批不删
        List<AiKnowledgeDocumentDO> documents = getKnowledgeDocumentList(ids);
        documents.forEach(document -> validateNotProcessing(document, false));

        // 2. 逐个删除
        documents.forEach(this::deleteDocument);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeDocumentListByKnowledgeId(Long knowledgeId) {
        // 知识库整体删除：不再要求文档不在处理中
        documentMapper.selectListByKnowledgeId(knowledgeId).forEach(this::deleteDocument);
    }

    /**
     * 删除文档及其分段、图片：需在事务中调用
     *
     * @param document 文档
     */
    private void deleteDocument(AiKnowledgeDocumentDO document) {
        // 1. 分段（含向量、全文索引、图片关联）
        knowledgeChunkService.deleteKnowledgeChunkListByDocumentId(document.getId());
        // 2. 图片记录
        knowledgeDocumentImageService.deleteKnowledgeDocumentImageListByDocumentId(document.getId());
        // 3. 文档
        documentMapper.deleteById(document.getId());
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
    public void updateKnowledgeDocumentListRetrievalCountIncr(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        documentMapper.updateRetrievalCountIncrByIds(ids);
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
                AiKnowledgeDocumentPreviewRespVO.Summary summary = BeanUtils.toBean(document, AiKnowledgeDocumentPreviewRespVO.Summary.class);
                AiKnowledgeDocumentDO.ProcessMetadata metadata = document.getProcessMetadata();
                if (metadata != null) {
                    summary.setParseSnapshot(metadata.getParseSnapshot()).setEngineMetadata(metadata.getEngineMetadata())
                            .setSplitter(metadata.getSplitter());
                }
                return respVO.setSummary(summary);
            default:
                throw exception(KNOWLEDGE_DOCUMENT_PREVIEW_UNSUPPORTED, type);
        }
    }

    /**
     * Markdown 预览：标明来源（Docling 产出 / Markdown 源文件原文）；为空时给出原因，不把解析后的纯文本当作 Markdown
     */
    static AiKnowledgeDocumentPreviewRespVO buildMarkdownPreview(AiKnowledgeDocumentPreviewRespVO respVO,
                                                                AiKnowledgeDocumentDO document) {
        // 1. 实际使用的解析引擎：取自解析快照
        AiKnowledgeDocumentDO.ProcessMetadata metadata = document.getProcessMetadata();
        Object engine = metadata != null && metadata.getParseSnapshot() != null
                ? metadata.getParseSnapshot().get("engine") : null;
        boolean builtin = engine != null && String.valueOf(AiKnowledgeParseEngineEnum.BUILTIN.getValue()).equals(engine.toString());
        // 2. 有 Markdown：标明来源
        if (StrUtil.isNotBlank(document.getMdContent())) {
            return respVO.setMdContent(document.getMdContent()).setMdSource(builtin && isMarkdownDocument(document)
                    ? AiKnowledgeDocumentPreviewRespVO.MD_SOURCE_ORIGINAL : AiKnowledgeDocumentPreviewRespVO.MD_SOURCE_DOCLING);
        }
        // 3. 没有 Markdown：给出原因
        if (engine == null) {
            return respVO.setMdEmptyReason("文档尚未完成解析");
        }
        if (!builtin) {
            return respVO.setMdEmptyReason("Docling 未产出 Markdown");
        }
        return respVO.setMdEmptyReason("内置解析不产出 Markdown（仅 Markdown 源文件展示原文），解析文本请查看「原文」页签");
    }

    /**
     * 是否 Markdown 文档：优先按文件类型，其次按文件名的扩展名
     */
    private static boolean isMarkdownDocument(AiKnowledgeDocumentDO document) {
        return AiDocumentUtils.isMarkdownExtension(
                StrUtil.blankToDefault(document.getFileType(), FileNameUtil.extName(document.getName())));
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
    public long getKnowledgeDocumentCountByCompleted(Long knowledgeId) {
        return documentMapper.selectCountByKnowledgeIdAndProcessStatus(knowledgeId,
                AiKnowledgeProcessStatusEnum.COMPLETED.getValue());
    }

    // ========== 状态校验 ==========

    /**
     * 校验文档不在处理中
     *
     * @param includePending 待处理是否也视为处理中
     */
    @VisibleForTesting
    void validateNotProcessing(AiKnowledgeDocumentDO document, boolean includePending) {
        if (isProcessing(document, includePending)) {
            throw exception(KNOWLEDGE_DOCUMENT_PROCESSING);
        }
    }

    /**
     * 文档是否在处理中：解析中、处理中（以及按需包含待处理），且最近有更新
     *
     * 处理流程在解析、分段、图片 OCR、向量化各阶段开始前都会刷新更新时间（心跳）；超过 document-process-timeout 没有更新，
     * 视为任务已丢失（例如服务重启），不再算处理中，允许重试、删除
     *
     * @param document       文档
     * @param includePending 待处理是否也视为处理中
     * @return 是否在处理中
     */
    private boolean isProcessing(AiKnowledgeDocumentDO document, boolean includePending) {
        Integer status = document.getProcessStatus();
        boolean processing = ObjectUtils.equalsAny(status, AiKnowledgeProcessStatusEnum.PARSING.getValue(),
                AiKnowledgeProcessStatusEnum.PROCESSING.getValue())
                || (includePending && ObjUtil.equal(status, AiKnowledgeProcessStatusEnum.PENDING.getValue()));
        if (!processing) {
            return false;
        }
        LocalDateTime updateTime = document.getUpdateTime();
        return updateTime == null || updateTime.isAfter(
                LocalDateTime.now().minus(aiProperties.getKnowledge().getDocumentProcessTimeout()));
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题（例如 @Transactional）
     *
     * @return 自己
     */
    private AiKnowledgeDocumentServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

    // ========== 内部类 ==========

    /**
     * 导入项：一个待导入的文件
     */
    @Data
    @Accessors(chain = true)
    static class ImportItem {

        /**
         * 文件名
         */
        private final String name;
        /**
         * 文件地址
         */
        private final String url;
        /**
         * 来源
         *
         * 枚举 {@link AiKnowledgeDocumentSourceEnum}
         */
        private Integer source;
        /**
         * 文件类型
         */
        private String fileType;
        /**
         * 文件大小，字节
         */
        private Long fileSize;
        /**
         * 内容哈希：解析后正文的 SHA-256，只在按内容判重时预解析
         */
        private String contentHash;
        /**
         * 预解析失败的原因
         */
        private String parseError;
        /**
         * 导入预览时的结论，可空；为空时提交不核对该文件
         *
         * 枚举 {@link AiKnowledgeDocumentImportResultEnum}
         */
        private Integer expectedResult;
        /**
         * 导入预览时命中的已有文档编号，可空
         */
        private Long expectedMatchedDocumentId;

    }

    /**
     * 导入结果
     */
    @Data
    static class ImportResult {

        /**
         * 每个文件的判重结论，与导入项一一对应
         */
        private final List<Decision> decisions;
        /**
         * 已入库的文档：只有结论为导入、覆盖的文件，按导入顺序
         */
        private final List<AiKnowledgeDocumentDO> documents;

    }

    /**
     * 判重结论：一个文件导入、跳过、覆盖还是拒绝
     */
    @Data
    @Accessors(chain = true)
    static class Decision {

        /**
         * 导入项
         */
        private final ImportItem item;
        /**
         * 结论，默认导入
         *
         * 枚举 {@link AiKnowledgeDocumentImportResultEnum}
         */
        private Integer result = AiKnowledgeDocumentImportResultEnum.IMPORT.getValue();
        /**
         * 是否重复
         */
        private boolean duplicated;
        /**
         * 重复类型
         *
         * 枚举 {@link AiKnowledgeDocumentDuplicateTypeEnum}
         */
        private Integer duplicateType;
        /**
         * 命中的已有文档编号；命中多份、无法确定覆盖对象时为空
         */
        private Long matchedDocumentId;
        /**
         * 命中的已有文档名称
         */
        private String matchedDocumentName;
        /**
         * 内容哈希
         */
        private String contentHash;
        /**
         * 预解析失败的原因
         */
        private String parseError;
        /**
         * 给用户的说明
         */
        private String message;
        /**
         * 是否与导入预览时的预期不一致：true 时不入库，由提交方重新预览确认
         */
        private boolean changed;

    }

}
