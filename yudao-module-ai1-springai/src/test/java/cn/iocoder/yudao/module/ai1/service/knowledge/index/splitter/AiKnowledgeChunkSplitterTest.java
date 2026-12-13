package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeChunkSplitRespBO;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_CHUNK_SMART_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeChunkSplitter} 的单元测试：分段规则的联动校验，及自动、分隔符、正则、智能四种分段
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class AiKnowledgeChunkSplitterTest {

    private static final Long MODEL_ID = 9L;
    private static final String CONTENT = "第一行\n第二行\n第三行\n第四行\n第五行";

    @InjectMocks
    private AiKnowledgeChunkSplitter chunkSplitter;

    @Mock
    private AiModelService modelService;
    @Mock
    private ChatModel chatModel;

    @BeforeEach
    public void setUp() {
        AiModelDO model = AiModelDO.builder().id(MODEL_ID).platform(AiPlatformEnum.OPENAI.getPlatform())
                .type(AiModelTypeEnum.CHAT.getType()).model("gpt-test").build();
        when(modelService.validateChatModel(any(), eq(MODEL_ID))).thenReturn(model);
        when(modelService.getChatModel(MODEL_ID)).thenReturn(chatModel);
    }

    private static AiKnowledgeDocumentDO rule(Integer strategy) {
        return new AiKnowledgeDocumentDO().setChunkStrategy(strategy).setChunkMaxTokens(800).setUrl("https://x/a.txt");
    }

    // ========== 联动校验 ==========

    @Test
    public void testValidate_defaultAuto_clearsIrrelevantFields() {
        AiKnowledgeDocumentDO rule = rule(null).setDelimiter("\n").setChunkRegex("a").setChunkModelId(MODEL_ID);
        chunkSplitter.validateAndNormalizeChunkRule(rule);
        assertEquals(AiKnowledgeChunkStrategyEnum.AUTO.getValue(), rule.getChunkStrategy());
        assertNull(rule.getDelimiter());
        assertNull(rule.getChunkRegex());
        assertNull(rule.getChunkModelId());
    }

    @Test
    public void testValidate_maxTokensRequired() {
        assertServiceException(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(1).setChunkMaxTokens(null)),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "分段的最大 Token 数不能为空");
    }

    @Test
    public void testValidate_overlapRange() {
        assertServiceException(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(1).setChunkOverlapTokens(800)),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "分段重叠必须大于等于 0 且小于分段的最大 Token 数");
        assertServiceException(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(1).setChunkOverlapTokens(-1)),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "分段重叠必须大于等于 0 且小于分段的最大 Token 数");
        chunkSplitter.validateAndNormalizeChunkRule(rule(1).setChunkOverlapTokens(799)); // 不抛
    }

    @Test
    public void testValidate_delimiter() {
        assertServiceException(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(2)),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "按分隔符分段时，分隔符不能为空");
        // 真实换行是合法的分隔符，不 trim
        AiKnowledgeDocumentDO rule = rule(2).setDelimiter("\n").setChunkRegex("x").setChunkModelId(MODEL_ID);
        chunkSplitter.validateAndNormalizeChunkRule(rule);
        assertEquals("\n", rule.getDelimiter());
        assertNull(rule.getChunkRegex());
        assertNull(rule.getChunkModelId());
    }

    @Test
    public void testValidate_regex() {
        assertServiceException(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(3)),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "正则不能为空");
        assertCode(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(3).setChunkRegex("(abc")),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID);
        AiKnowledgeDocumentDO rule = rule(3).setChunkRegex("(?m)^# ").setDelimiter("x");
        chunkSplitter.validateAndNormalizeChunkRule(rule);
        assertNull(rule.getDelimiter());
    }

    @Test
    public void testValidate_smartRequiresModel() {
        assertServiceException(() -> chunkSplitter.validateAndNormalizeChunkRule(rule(4)),
                KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID, "智能分段时，必须选择分段模型");
        AiKnowledgeDocumentDO rule = rule(4).setChunkModelId(MODEL_ID).setDelimiter("x").setChunkRegex("y");
        chunkSplitter.validateAndNormalizeChunkRule(rule);
        verify(modelService).validateChatModel(null, MODEL_ID); // 须为启用的对话模型
        assertNull(rule.getDelimiter());
        assertNull(rule.getChunkRegex());
    }

    // ========== 分段 ==========

    @Test
    public void testSplit_auto_recordsSplitter() {
        AiKnowledgeChunkSplitRespBO result = chunkSplitter.split(rule(1), "一段普通的文本。\n\n另一段文本。");
        assertFalse(result.getChunks().isEmpty());
        assertEquals("semantic", result.getSplitter());
        // 语义分段的默认重叠 50
        assertEquals(50, result.getOverlapTokens());
    }

    @Test
    public void testSplit_auto_markdownQa() {
        String md = "## 问题一\n答案一\n## 问题二\n答案二\n## 问题三\n答案三";
        AiKnowledgeDocumentDO document = rule(1).setUrl("https://x/qa.md");
        AiKnowledgeChunkSplitRespBO result = chunkSplitter.split(document, md);
        assertEquals("markdown_qa", result.getSplitter());
        assertEquals(0, result.getOverlapTokens()); // 不支持重叠
        assertTrue(result.getChunks().size() >= 3);
    }

    @Test
    public void testSplit_delimiter_thenMaxTokens() {
        AiKnowledgeDocumentDO document = rule(2).setDelimiter("---").setChunkMaxTokens(20);
        String longPiece = StrUtil.repeat("这是一个很长很长的句子。", 10); // 超过 20 Token，需继续切
        AiKnowledgeChunkSplitRespBO result = chunkSplitter.split(document, "短段---" + longPiece + "---尾段");
        assertEquals(0, result.getOverlapTokens()); // 分隔符默认不重叠
        assertEquals("短段", result.getChunks().get(0));
        assertEquals("尾段", result.getChunks().get(result.getChunks().size() - 1));
        assertTrue(result.getChunks().size() > 3, "超长段应继续按最大 Token 切分");
    }

    @Test
    public void testSplit_regex_keepHeadings() {
        AiKnowledgeDocumentDO document = rule(3).setChunkRegex("(?m)^# ");
        AiKnowledgeChunkSplitRespBO result = chunkSplitter.split(document, "# 一\n甲\n# 二\n乙");
        assertEquals(ImmutableList.of("# 一\n甲", "# 二\n乙"), result.getChunks());
    }

    @Test
    public void testSplit_regex_invalidAtRuntime() {
        AiKnowledgeDocumentDO document = rule(3).setChunkRegex("(abc");
        assertCode(() -> chunkSplitter.split(document, "abc"), KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID);
    }

    @Test
    public void testSplit_blankContent() {
        assertTrue(chunkSplitter.split(rule(1), "  ").getChunks().isEmpty());
    }

    // ========== 智能 ==========

    @Test
    public void testSplit_smart_callsModelWithoutSnapshot() {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("[0, 2, 4]"));
        AiKnowledgeDocumentDO document = rule(4).setChunkModelId(MODEL_ID);

        AiKnowledgeChunkSplitRespBO result = chunkSplitter.split(document, CONTENT);

        assertEquals(ImmutableList.of("第一行\n第二行", "第三行\n第四行", "第五行"), result.getChunks());
        verify(chatModel, times(1)).call(any(Prompt.class));
        assertNull(result.getSplitter()); // 智能分段不记录切分器
    }

    @Test
    public void testSplit_smart_rechunkCallsModelEveryTime() {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("[0, 3]"));
        AiKnowledgeDocumentDO document = rule(4).setChunkModelId(MODEL_ID);

        // 同一文档、同一正文连续两次分段，都直接调用模型
        assertEquals(ImmutableList.of("第一行\n第二行\n第三行", "第四行\n第五行"), chunkSplitter.split(document, CONTENT).getChunks());
        assertEquals(ImmutableList.of("第一行\n第二行\n第三行", "第四行\n第五行"), chunkSplitter.split(document, CONTENT).getChunks());
        verify(chatModel, times(2)).call(any(Prompt.class));
    }

    @Test
    public void testSplit_smart_invalidBoundariesFailInsteadOfFallback() {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("[0, 99]"));
        AiKnowledgeDocumentDO document = rule(4).setChunkModelId(MODEL_ID);
        assertCode(() -> chunkSplitter.split(document, CONTENT), KNOWLEDGE_CHUNK_SMART_FAIL);
    }

    @Test
    public void testSplit_smart_modelCallFails() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalArgumentException("timeout"));
        AiKnowledgeDocumentDO document = rule(4).setChunkModelId(MODEL_ID);
        assertCode(() -> chunkSplitter.split(document, CONTENT), KNOWLEDGE_CHUNK_SMART_FAIL);
    }

    private static void assertCode(Executable executable, ErrorCode errorCode) {
        ServiceException ex = assertThrows(ServiceException.class, executable);
        assertEquals(errorCode.getCode(), ex.getCode());
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage(text))));
    }

}
