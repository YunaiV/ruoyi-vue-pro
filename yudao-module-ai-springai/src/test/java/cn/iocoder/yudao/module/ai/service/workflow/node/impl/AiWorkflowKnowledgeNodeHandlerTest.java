package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai.service.knowledge.search.AiKnowledgeSearchService;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowKnowledgeNodeHandler} 的单元测试：输入渲染、检索参数传递与回落、命中分段的输出、没有命中、降级、超时与重试的默认值
 *
 * @author 芋道源码
 */
public class AiWorkflowKnowledgeNodeHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiWorkflowKnowledgeNodeHandler handler;

    @Mock
    private AiKnowledgeSearchService knowledgeSearchService;

    @Test
    public void testBuildInputs() {
        // 准备参数
        AiWorkflowNodeContext context = context("{\"knowledgeId\":7,\"query\":\"{{start.question}} 规则\",\"topK\":3,"
                + "\"similarityThreshold\":0.6,\"retrievalMode\":\"HYBRID\"}");

        // 调用
        Map<String, Object> inputs = handler.buildInputs(context);
        // 断言
        assertEquals(7L, inputs.get("knowledgeId"));
        assertEquals("退货 规则", inputs.get("query"));
        assertEquals(3, inputs.get("topK"));
        assertEquals(0.6, inputs.get("similarityThreshold"));
        assertEquals("HYBRID", inputs.get("retrievalMode"));
    }

    @Test
    public void testExecute_success() {
        // 准备参数：只配置知识库与检索内容，其它检索参数为空
        AiWorkflowNodeContext context = context("{\"knowledgeId\":7,\"query\":\"{{start.question}}\",\"retrievalMode\":\"\"}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // mock 方法：命中两个分段，其中一个内容为空；混合检索降级
        AiKnowledgeChunkSearchRespVO resp = new AiKnowledgeChunkSearchRespVO();
        resp.setDegraded(true);
        resp.setList(Arrays.asList(item(1L, 11L, "退货政策", "七天无理由", 0.9), item(2L, 12L, "运费", null, 0.7)));
        when(knowledgeSearchService.searchKnowledgeChunk(any())).thenReturn(resp);

        // 调用
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();
        // 断言：检索参数为空的字段留空，由检索回落到知识库配置
        ArgumentCaptor<AiKnowledgeChunkSearchReqBO> captor = ArgumentCaptor.forClass(AiKnowledgeChunkSearchReqBO.class);
        verify(knowledgeSearchService).searchKnowledgeChunk(captor.capture());
        AiKnowledgeChunkSearchReqBO reqBO = captor.getValue();
        assertEquals(7L, reqBO.getKnowledgeId());
        assertEquals("退货", reqBO.getContent());
        assertNull(reqBO.getSearchConfig().getTopK());
        assertNull(reqBO.getSearchConfig().getSimilarityThreshold());
        assertNull(reqBO.getRetrievalMode());
        // 断言：输出的分段、拼接文本（空内容按空串）、降级
        List<?> chunks = (List<?>) outputs.get("chunks");
        assertEquals(2, chunks.size());
        Map<?, ?> chunk = (Map<?, ?>) chunks.get(0);
        assertEquals(1L, chunk.get("chunkId"));
        assertEquals(11L, chunk.get("documentId"));
        assertEquals("退货政策", chunk.get("documentName"));
        assertEquals("七天无理由", chunk.get("content"));
        assertEquals(0.9, chunk.get("score"));
        assertEquals("七天无理由\n\n", outputs.get("text"));
        assertEquals(true, outputs.get("degraded"));
    }

    @Test
    public void testExecute_noHit() {
        // 准备参数
        AiWorkflowNodeContext context = context("{\"knowledgeId\":7,\"query\":\"q\",\"topK\":3,\"similarityThreshold\":0.6}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // mock 方法：没有命中，降级标记为空
        when(knowledgeSearchService.searchKnowledgeChunk(any())).thenReturn(new AiKnowledgeChunkSearchRespVO());

        // 调用
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();
        // 断言：节点成功，text 为空串、chunks 为空数组，未降级；本次检索参数传给检索
        assertEquals("", outputs.get("text"));
        assertEquals(Collections.emptyList(), outputs.get("chunks"));
        assertEquals(false, outputs.get("degraded"));
        ArgumentCaptor<AiKnowledgeChunkSearchReqBO> captor = ArgumentCaptor.forClass(AiKnowledgeChunkSearchReqBO.class);
        verify(knowledgeSearchService).searchKnowledgeChunk(captor.capture());
        assertEquals(3, captor.getValue().getSearchConfig().getTopK());
        assertEquals(0.6, captor.getValue().getSearchConfig().getSimilarityThreshold());
    }

    @Test
    public void testExecute_queryBlank() {
        // 准备参数：引用不存在的变量，渲染后为空
        AiWorkflowNodeContext context = context("{\"knowledgeId\":7,\"query\":\"{{start.none}}\"}");
        Map<String, Object> inputs = handler.buildInputs(context);

        // 调用，并断言异常
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, inputs));
        // 断言
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), ex.getCode());
        assertEquals("检索内容渲染后为空", ex.getMessage());
        // 断言
        verifyNoInteractions(knowledgeSearchService);
    }

    @Test
    public void testTimeoutAndRetries() {
        assertEquals(30, handler.getTimeoutSeconds(context("{}").getNode()));
        assertEquals(60, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":60}").getNode()));
        assertEquals(0, handler.getMaxRetries(context("{}").getNode()));
        assertEquals(2, handler.getMaxRetries(context("{\"maxRetries\":2}").getNode()));
        // 绕过校验的配置：按校验器的上下界归一
        assertEquals(60, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":9999}").getNode()));
        assertEquals(1, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":0}").getNode()));
        assertEquals(2, handler.getMaxRetries(context("{\"maxRetries\":9}").getNode()));
        assertEquals(0, handler.getMaxRetries(context("{\"maxRetries\":-1}").getNode()));
    }

    private static AiKnowledgeChunkSearchRespVO.Item item(Long chunkId, Long documentId, String documentName,
                                                         String content, Double score) {
        AiKnowledgeChunkSearchRespVO.Item item = new AiKnowledgeChunkSearchRespVO.Item();
        item.setChunkId(chunkId);
        item.setDocumentId(documentId);
        item.setDocumentName(documentName);
        item.setContent(content);
        item.setScore(score);
        return item;
    }

    private static AiWorkflowNodeContext context(String config) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("knowledge_1", "knowledge", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, 1L, node,
                Collections.<String, Object>singletonMap("start", Collections.singletonMap("question", "退货")));
    }

}
