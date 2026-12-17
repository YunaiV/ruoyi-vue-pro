package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowSearchNodeHandler} 的单元测试：输入渲染与默认值、搜索结果的输出、未启用、超时与重试的范围
 *
 * @author 芋道源码
 */
public class AiWorkflowSearchNodeHandlerTest {

    @Test
    public void testExecute() {
        AiWebSearchClient client = mock(AiWebSearchClient.class);
        AiWebSearchResponse response = new AiWebSearchResponse();
        response.setTotal(100L);
        response.setLists(Arrays.asList(page("标题一", "https://a.com", "片段一", null), page("标题二", "https://b.com", "片段二", "摘要二")));
        when(client.search(any(AiWebSearchRequest.class))).thenReturn(response);
        AiWorkflowSearchNodeHandler handler = newHandler();
        ReflectionTestUtils.setField(handler, "webSearchClient", client);

        AiWorkflowNodeContext context = context("{\"query\":\"{{start.q}} 新闻\",\"summary\":true}");
        Map<String, Object> inputs = handler.buildInputs(context);
        assertEquals("芋道 新闻", inputs.get("query"));
        assertEquals(5, inputs.get("count"));
        assertEquals(Boolean.TRUE, inputs.get("summary"));
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();

        // 请求参数
        ArgumentCaptor<AiWebSearchRequest> captor = ArgumentCaptor.forClass(AiWebSearchRequest.class);
        verify(client).search(captor.capture());
        assertEquals("芋道 新闻", captor.getValue().getQuery());
        assertEquals(5, captor.getValue().getCount());
        // 输出：总数、带编号的结果、文本（优先摘要）
        assertEquals(100L, outputs.get("total"));
        List<?> results = (List<?>) outputs.get("results");
        assertEquals(2, results.size());
        assertEquals(1, ((Map<?, ?>) results.get(0)).get("index"));
        assertEquals("https://b.com", ((Map<?, ?>) results.get(1)).get("url"));
        assertEquals("[1] 标题一\nhttps://a.com\n片段一\n\n[2] 标题二\nhttps://b.com\n摘要二", outputs.get("text"));
    }

    @Test
    public void testExecute_disabledOrBlank() {
        AiWorkflowSearchNodeHandler handler = newHandler();
        AiWorkflowNodeContext context = context("{\"query\":\"q\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertTrue(ex.getMessage().contains("未启用"), ex.getMessage());

        ReflectionTestUtils.setField(handler, "webSearchClient", mock(AiWebSearchClient.class));
        AiWorkflowNodeContext blankContext = context("{\"query\":\"{{start.none}}\"}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(blankContext, handler.buildInputs(blankContext)));
        assertTrue(ex.getMessage().contains("搜索内容渲染后为空"), ex.getMessage());
    }

    @Test
    public void testTimeoutAndRetries() {
        AiWorkflowSearchNodeHandler handler = newHandler();
        assertEquals(15, handler.getTimeoutSeconds(context("{}").getNode()));
        assertEquals(30, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":100}").getNode()));
        assertEquals(0, handler.getMaxRetries(context("{}").getNode()));
        assertEquals(2, handler.getMaxRetries(context("{\"maxRetries\":5}").getNode()));
    }

    /**
     * 处理器：默认超时、结果条数取 yudao.ai1.workflow.search 的默认值
     */
    private static AiWorkflowSearchNodeHandler newHandler() {
        AiWorkflowSearchNodeHandler handler = new AiWorkflowSearchNodeHandler();
        ReflectionTestUtils.setField(handler, "aiProperties", new YudaoAiProperties());
        return handler;
    }

    private static AiWebSearchResponse.WebPage page(String title, String url, String snippet, String summary) {
        AiWebSearchResponse.WebPage page = new AiWebSearchResponse.WebPage();
        page.setTitle(title);
        page.setUrl(url);
        page.setSnippet(snippet);
        page.setSummary(summary);
        return page;
    }

    private static AiWorkflowNodeContext context(String config) {
        Map<String, Object> start = new LinkedHashMap<>();
        start.put("q", "芋道");
        Map<String, Object> state = new HashMap<>();
        state.put("start", start);
        return new AiWorkflowNodeContext(1L, 1L, 1L,
                new AiWorkflowRunGraph.Node("search_1", "search", "搜索", JSONObject.parseObject(config)), state);
    }

}
