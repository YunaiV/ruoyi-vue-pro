package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeSemanticTextSplitter} 的单元测试：极小的分段上限不能死循环
 *
 * @author 芋道源码
 */
public class AiKnowledgeSemanticTextSplitterTest {

    @Test
    public void testSplit_chunkSizeOne_noInfiniteLoop() {
        // 没有段落与句子分隔符的长中文：会走到按字符强制切分，chunkSize=1 时原步长为 0
        String text = StrUtil.repeat("知识库分段上限为一时不能卡死", 20);
        AiKnowledgeSemanticTextSplitter splitter = new AiKnowledgeSemanticTextSplitter(1, 0);

        List<Document> documents = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> splitter.apply(Collections.singletonList(new Document(text))));

        assertEquals(text.length(), documents.size()); // 每段 1 个字符
        assertEquals(text, String.join("", documents.stream().map(Document::getText).collect(Collectors.toList())));
    }

    @Test
    public void testSplit_chunkSizeOne_withSentencesAndOverlap() {
        String text = "第一句话。第二句话！第三句话？\n\n第二段内容。";
        AiKnowledgeSemanticTextSplitter splitter = new AiKnowledgeSemanticTextSplitter(1, 1);

        List<Document> documents = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> splitter.apply(Collections.singletonList(new Document(text))));

        assertFalse(documents.isEmpty());
        documents.forEach(document -> assertFalse(StrUtil.isBlank(document.getText())));
    }

}
