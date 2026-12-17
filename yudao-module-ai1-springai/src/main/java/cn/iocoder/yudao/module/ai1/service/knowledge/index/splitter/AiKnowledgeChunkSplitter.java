package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiDocumentSplitStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeChunkSplitRespBO;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_CHUNK_SMART_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID;

/**
 * AI 知识库分段器：自动、分隔符、正则、智能四种分段方式
 *
 * 同一实现负责分段规则校验、分段预览与文档处理时的正式分段
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiKnowledgeChunkSplitter {

    /**
     * 语义分段的默认重叠 Token 数
     */
    private static final int SEMANTIC_DEFAULT_OVERLAP = 50;

    @Resource
    private AiModelService modelService;

    /**
     * 校验并归一化文档的分段规则：缺省方式为自动；按方式做联动必填校验，并把与当前方式无关的字段置空
     *
     * 2 按分隔符必须有 delimiter；3 正则必须有合法的 chunkRegex；4 智能必须有 chunkModelId 且为启用的对话模型；
     * chunkMaxTokens 必填；0 ≤ chunkOverlapTokens &lt; chunkMaxTokens
     *
     * @param rule 携带分段规则的文档，原地修改
     */
    public void validateAndNormalizeChunkRule(AiKnowledgeDocumentDO rule) {
        // 1. 公共字段
        if (rule.getChunkStrategy() == null) {
            rule.setChunkStrategy(AiKnowledgeChunkStrategyEnum.AUTO.getValue());
        }
        AiKnowledgeChunkStrategyEnum strategy = AiKnowledgeChunkStrategyEnum.ofValue(rule.getChunkStrategy());
        if (strategy == null) {
            throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "不支持的分段方式");
        }
        if (rule.getChunkMaxTokens() == null || rule.getChunkMaxTokens() < 1) {
            throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "分段的最大 Token 数不能为空");
        }
        if (rule.getChunkOverlapTokens() != null
                && (rule.getChunkOverlapTokens() < 0 || rule.getChunkOverlapTokens() >= rule.getChunkMaxTokens())) {
            throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "分段重叠必须大于等于 0 且小于分段的最大 Token 数");
        }

        // 2. 联动校验，并清空与当前方式无关的字段
        switch (strategy) {
            case DELIMITER:
                if (StrUtil.isEmpty(rule.getDelimiter())) { // 不 trim：分隔符允许是真实换行
                    throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "按分隔符分段时，分隔符不能为空");
                }
                rule.setChunkRegex(null).setChunkModelId(null);
                break;
            case REGEX:
                String error = AiKnowledgeRegexChunkSplitter.validate(rule.getChunkRegex());
                if (error != null) {
                    throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, error);
                }
                rule.setDelimiter(null).setChunkModelId(null);
                break;
            case SMART:
                if (rule.getChunkModelId() == null) {
                    throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "智能分段时，必须选择分段模型");
                }
                modelService.validateChatModel(null, rule.getChunkModelId());
                rule.setDelimiter(null).setChunkRegex(null);
                break;
            default:
                rule.setDelimiter(null).setChunkRegex(null).setChunkModelId(null);
                break;
        }
    }

    /**
     * 按文档的分段规则切分正文
     *
     * @param document 携带分段规则的文档
     * @param content  解析后的纯文本
     * @return 分段结果；智能分段失败抛出 ServiceException，不静默回退
     */
    public AiKnowledgeChunkSplitRespBO split(AiKnowledgeDocumentDO document, String content) {
        if (StrUtil.isBlank(content)) {
            return new AiKnowledgeChunkSplitRespBO().setChunks(Collections.emptyList())
                    .setOverlapTokens(document.getChunkOverlapTokens());
        }
        AiKnowledgeChunkStrategyEnum strategy = ObjUtil.defaultIfNull(
                AiKnowledgeChunkStrategyEnum.ofValue(document.getChunkStrategy()), AiKnowledgeChunkStrategyEnum.AUTO);
        switch (strategy) {
            case DELIMITER:
                return splitByDelimiter(document, content);
            case REGEX:
                return splitByRegex(document, content);
            case SMART:
                return splitBySmart(document, content);
            default:
                return splitByAuto(document, content);
        }
    }

    // ========== 自动 ==========

    /**
     * 自动分段：按内容检测文档类型，选择对应的切片器
     *
     * @param document 携带分段规则的文档
     * @param content  解析后的纯文本
     * @return 分段结果，splitter 为实际使用的切片策略
     */
    private AiKnowledgeChunkSplitRespBO splitByAuto(AiKnowledgeDocumentDO document, String content) {
        int maxTokens = document.getChunkMaxTokens();
        AiDocumentSplitStrategyEnum strategy = detectDocumentStrategy(content, document.getUrl());
        log.info("[splitByAuto][自动检测到文档策略: {}]", strategy.getName());
        TextSplitter splitter;
        int overlap = 0;
        switch (strategy) {
            case MARKDOWN_QA:
                splitter = new AiKnowledgeMarkdownQaSplitter(maxTokens); // 不支持重叠
                break;
            case SEMANTIC:
                overlap = ObjUtil.defaultIfNull(document.getChunkOverlapTokens(), SEMANTIC_DEFAULT_OVERLAP);
                splitter = new AiKnowledgeSemanticTextSplitter(maxTokens, overlap);
                break;
            case PARAGRAPH:
                splitter = new AiKnowledgeSemanticTextSplitter(maxTokens, 0);
                break;
            case TOKEN:
            default:
                splitter = buildTokenTextSplitter(maxTokens);
                break;
        }
        return new AiKnowledgeChunkSplitRespBO().setChunks(apply(splitter, content))
                .setOverlapTokens(overlap).setSplitter(strategy.getCode());
    }

    /**
     * 自动检测文档类型并选择切片策略
     */
    AiDocumentSplitStrategyEnum detectDocumentStrategy(String content, String url) {
        if (StrUtil.isEmpty(content)) {
            return AiDocumentSplitStrategyEnum.TOKEN;
        }
        if (isMarkdownQaFormat(content, url)) {
            return AiDocumentSplitStrategyEnum.MARKDOWN_QA;
        }
        return AiDocumentSplitStrategyEnum.SEMANTIC;
    }

    /**
     * 检测是否为 Markdown QA 格式：包含多个二级标题（## ），且二级标题占比超过 10%
     */
    private boolean isMarkdownQaFormat(String content, String url) {
        if (StrUtil.isNotEmpty(url) && !url.toLowerCase().endsWith(".md")) {
            return false;
        }
        long h2Count = new BufferedReader(new StringReader(content)).lines()
                .filter(line -> line.trim().startsWith("## ")).count();
        if (h2Count < 2) {
            return false;
        }
        long totalLines = new BufferedReader(new StringReader(content)).lines().count();
        return (double) h2Count / totalLines > 0.1;
    }

    /**
     * 构建按 Token 数切分的分段器
     */
    private static TextSplitter buildTokenTextSplitter(Integer chunkMaxTokens) {
        return TokenTextSplitter.builder()
                .withChunkSize(chunkMaxTokens)
                .withMinChunkSizeChars(Integer.MAX_VALUE) // 忽略字符的截断
                .withMinChunkLengthToEmbed(1) // 允许的最小有效分段长度
                .withMaxNumChunks(Integer.MAX_VALUE)
                .withKeepSeparator(true) // 保留分隔符
                .build();
    }

    // ========== 分隔符、正则 ==========

    /**
     * 按分隔符分段：先按分隔符一级切分，每段再按最大 Token 数继续切分
     *
     * @param document 携带分段规则的文档
     * @param content  解析后的纯文本
     * @return 分段结果
     */
    private AiKnowledgeChunkSplitRespBO splitByDelimiter(AiKnowledgeDocumentDO document, String content) {
        List<String> pieces = AiKnowledgeDelimiterChunkSplitter.split(content, document.getDelimiter());
        int overlap = ObjUtil.defaultIfNull(document.getChunkOverlapTokens(), 0);
        return new AiKnowledgeChunkSplitRespBO()
                .setChunks(subSplit(pieces, document.getChunkMaxTokens(), overlap)).setOverlapTokens(overlap);
    }

    /**
     * 按正则分段：先按正则一级切分，每段再按最大 Token 数继续切分；正则不合法或切出的段数超限时抛出业务异常
     *
     * @param document 携带分段规则的文档
     * @param content  解析后的纯文本
     * @return 分段结果
     */
    private AiKnowledgeChunkSplitRespBO splitByRegex(AiKnowledgeDocumentDO document, String content) {
        List<String> pieces;
        try {
            pieces = AiKnowledgeRegexChunkSplitter.split(content, document.getChunkRegex());
        } catch (IllegalArgumentException ex) {
            throw exception(KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, ex.getMessage());
        }
        int overlap = ObjUtil.defaultIfNull(document.getChunkOverlapTokens(), 0);
        return new AiKnowledgeChunkSplitRespBO()
                .setChunks(subSplit(pieces, document.getChunkMaxTokens(), overlap)).setOverlapTokens(overlap);
    }

    /**
     * 一级切出的每段仍按最大 Token 数继续切分，重叠按 overlap
     */
    private List<String> subSplit(List<String> pieces, int maxTokens, int overlap) {
        TextSplitter splitter = new AiKnowledgeSemanticTextSplitter(maxTokens, overlap);
        List<String> result = new ArrayList<>();
        for (String piece : pieces) {
            result.addAll(apply(splitter, piece));
        }
        return result;
    }

    /**
     * 用切片器切分一段文本，丢弃空白分段
     *
     * @param splitter 切片器
     * @param text     文本
     * @return 分段内容
     */
    private static List<String> apply(TextSplitter splitter, String text) {
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        for (Document document : splitter.apply(Collections.singletonList(new Document(text)))) {
            if (StrUtil.isNotBlank(document.getText())) {
                result.add(document.getText());
            }
        }
        return result;
    }

    // ========== 智能 ==========

    /**
     * 智能分段：由模型给出段落边界，从原文截取并校验可还原全文；模型调用失败、返回不合法时抛出业务异常，不静默回退
     *
     * @param document 携带分段规则的文档
     * @param content  解析后的纯文本
     * @return 分段结果
     */
    private AiKnowledgeChunkSplitRespBO splitBySmart(AiKnowledgeDocumentDO document, String content) {
        // 1. 校验模型
        AiModelDO model = modelService.validateChatModel(null, document.getChunkModelId());

        // 2. 边界：每次都调用模型
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(content);
        List<Integer> boundaries;
        try {
            // 模型实例与调用参数只获取一次，分批调用复用，避免每批重复查询模型
            ChatModel chatModel = modelService.getChatModel(model.getId());
            ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.validatePlatform(model.getPlatform()),
                    model.getModel(), 0D, null); // 温度 0，结果尽量稳定
            boundaries = AiKnowledgeSmartChunkSplitter.requestBoundaryList(content, units,
                    (systemPrompt, userPrompt) -> callModel(chatModel, options, systemPrompt, userPrompt));
        } catch (IllegalStateException ex) {
            throw exception(KNOWLEDGE_CHUNK_SMART_FAIL, ex.getMessage());
        } catch (RuntimeException ex) {
            if (ex instanceof ServiceException) {
                throw ex;
            }
            log.warn("[splitBySmart][文档({}) 模型({}) 调用失败]", document.getId(), model.getId(), ex);
            throw exception(KNOWLEDGE_CHUNK_SMART_FAIL, "模型调用失败：" + AiCommonUtils.getErrorMessage(ex));
        }

        // 3. 从原文截取并校验可还原全文；每段仍按最大 Token 数继续切分
        List<String> pieces;
        try {
            pieces = AiKnowledgeSmartChunkSplitter.buildPieceList(content, units, boundaries);
        } catch (IllegalStateException ex) {
            throw exception(KNOWLEDGE_CHUNK_SMART_FAIL, ex.getMessage());
        }
        int overlap = ObjUtil.defaultIfNull(document.getChunkOverlapTokens(), 0);
        return new AiKnowledgeChunkSplitRespBO()
                .setChunks(subSplit(pieces, document.getChunkMaxTokens(), overlap))
                .setOverlapTokens(overlap);
    }

    /**
     * 调用对话模型，返回模型的文本回复
     *
     * @param chatModel    对话模型
     * @param options      调用参数
     * @param systemPrompt 系统提示词
     * @param userPrompt   用户提示词
     * @return 文本回复；没有结果时返回 null
     */
    private static String callModel(ChatModel chatModel, ChatOptions options, String systemPrompt, String userPrompt) {
        ChatResponse response = chatModel.call(new Prompt(Arrays.asList(new SystemMessage(systemPrompt),
                new UserMessage(userPrompt)), options));
        return response != null && response.getResult() != null ? response.getResult().getOutput().getText() : null;
    }

}
