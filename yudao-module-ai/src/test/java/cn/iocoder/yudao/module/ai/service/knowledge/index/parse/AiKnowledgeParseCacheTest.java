package cn.iocoder.yudao.module.ai.service.knowledge.index.parse;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeParseResultBO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link AiKnowledgeParseCache} 的单元测试
 *
 * @author 芋道源码
 */
public class AiKnowledgeParseCacheTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiKnowledgeParseCache parseCache;

    /**
     * 实际解析的调用次数（模拟文档索引 Service 传入的 loader）
     */
    private final AtomicInteger parseCount = new AtomicInteger();

    private static AiKnowledgeDocumentDO document(String name, String fileType) {
        return new AiKnowledgeDocumentDO().setUrl("https://x/file").setName(name).setFileType(fileType);
    }

    private AiKnowledgeParseResultBO parse(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document,
                                           AiKnowledgeParseResultBO result) {
        return parseCache.parse(knowledge, document, true, () -> {
            parseCount.incrementAndGet();
            return result;
        });
    }

    @Test
    public void testParse_sameUrlSameNameAndType_hitsCache() {
        AiKnowledgeDO knowledge = new AiKnowledgeDO().setId(1L);
        AiKnowledgeParseResultBO result = new AiKnowledgeParseResultBO().setContent("a");

        AiKnowledgeParseResultBO first = parse(knowledge, document("a.pdf", "pdf"), result);
        AiKnowledgeParseResultBO second = parse(knowledge, document("a.pdf", "pdf"), result);

        assertSame(first, second);
        assertEquals(1, parseCount.get());
    }

    @Test
    public void testParse_sameUrlDifferentNameOrType_doesNotShareCache() {
        AiKnowledgeDO knowledge = new AiKnowledgeDO().setId(1L);
        AiKnowledgeDocumentDO pdfDocument = document("a.pdf", "pdf");
        AiKnowledgeDocumentDO renamedDocument = document("b.pdf", "pdf");
        AiKnowledgeDocumentDO otherTypeDocument = document("a.pdf", "docx");

        AiKnowledgeParseResultBO pdf = parse(knowledge, pdfDocument,
                new AiKnowledgeParseResultBO().setContent(pdfDocument.getName()));
        AiKnowledgeParseResultBO renamed = parse(knowledge, renamedDocument,
                new AiKnowledgeParseResultBO().setContent(renamedDocument.getName()));
        AiKnowledgeParseResultBO otherType = parse(knowledge, otherTypeDocument,
                new AiKnowledgeParseResultBO().setContent(otherTypeDocument.getName()));

        assertEquals("a.pdf", pdf.getContent());
        assertEquals("b.pdf", renamed.getContent());
        assertEquals("a.pdf", otherType.getContent());
        assertEquals(3, parseCount.get());
    }

}
