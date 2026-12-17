package cn.iocoder.yudao.module.ai1.tool.websearch;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebFetchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWebSearchToolProvider} 的单元测试：工具注册，搜索与网页读取返回给模型的结果结构、引用登记、参数无效与无结果
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
public class AiWebSearchToolProviderTest {

    @InjectMocks
    private AiWebSearchToolProvider provider;

    @Mock
    private AiWebSearchClient webSearchClient;

    private final List<AiWebSearchResponse.WebPage> collected = new ArrayList<>();

    private AiToolContext context() {
        return context(true);
    }

    private AiToolContext context(boolean webSearch) {
        return AiToolContext.builder().agent(new AiAgentDO().setWebSearchEnabled(true)).webSearch(webSearch)
                .refCollector(new AiToolContext.RefCollector() {
            @Override
            public void addChunks(List<AiToolContext.ChunkRef> chunks) {
            }

            @Override
            public void addWebPages(List<AiWebSearchResponse.WebPage> pages) {
                collected.addAll(pages);
            }
        }).build();
    }

    private static AiWebSearchResponse.WebPage page(String title, String url, String summary, String snippet) {
        AiWebSearchResponse.WebPage page = new AiWebSearchResponse.WebPage();
        page.setTitle(title);
        page.setUrl(url);
        page.setSummary(summary);
        page.setSnippet(snippet);
        return page;
    }

    private void mockSearch(AiWebSearchResponse.WebPage... pages) {
        AiWebSearchResponse response = new AiWebSearchResponse();
        response.setLists(Arrays.asList(pages));
        when(webSearchClient.search(any())).thenReturn(response);
    }

    @Test
    public void testGetToolCallbacks() {
        // 本轮未打开联网：不提供工具
        assertTrue(provider.getToolCallbacks(context(false)).isEmpty());

        // 本轮打开联网：提供 web_search、web_fetch，并登记标题
        when(webSearchClient.isFetchSupported()).thenReturn(true);
        AiToolContext context = context();
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);
        assertEquals(Arrays.asList(AiWebSearchToolProvider.NAME, AiWebSearchToolProvider.FETCH_NAME),
                callbacks.stream().map(callback -> callback.getToolDefinition().name()).collect(Collectors.toList()));
        assertEquals(AiWebSearchToolProvider.TITLE, context.getToolTitles().get(AiWebSearchToolProvider.NAME));
        assertEquals(AiWebSearchToolProvider.FETCH_TITLE, context.getToolTitles().get(AiWebSearchToolProvider.FETCH_NAME));

        // web_fetch 取入参 url
        when(webSearchClient.fetch("https://doc.iocoder.cn")).thenReturn(new AiWebFetchResponse().setContent("正文"));
        assertTrue(callbacks.get(1).call("{\"url\":\"https://doc.iocoder.cn\"}").contains("正文"));
    }

    @Test
    public void testGetToolCallbacks_fetchNotSupported() {
        // 客户端不支持读取网页（百度、Brave）：只提供 web_search，不登记 web_fetch 的标题
        when(webSearchClient.isFetchSupported()).thenReturn(false);
        AiToolContext context = context();

        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        assertEquals(Collections.singletonList(AiWebSearchToolProvider.NAME),
                callbacks.stream().map(callback -> callback.getToolDefinition().name()).collect(Collectors.toList()));
        assertEquals(AiWebSearchToolProvider.TITLE, context.getToolTitles().get(AiWebSearchToolProvider.NAME));
        assertTrue(!context.getToolTitles().containsKey(AiWebSearchToolProvider.FETCH_NAME));
    }

    @Test
    public void testGetSystemPrompt() {
        // 未挂载联网：不注入
        AiToolContext offContext = context(false);
        assertNull(provider.getSystemPrompt(offContext, provider.getToolCallbacks(offContext)));

        // 支持读取网页：联网规则 + web_fetch
        when(webSearchClient.isFetchSupported()).thenReturn(true);
        AiToolContext context = context();
        assertEquals(AiWebSearchToolProvider.SYSTEM_PROMPT + AiWebSearchToolProvider.SYSTEM_PROMPT_FETCH,
                provider.getSystemPrompt(context, provider.getToolCallbacks(context)));

        // 只支持搜索：不提 web_fetch
        when(webSearchClient.isFetchSupported()).thenReturn(false);
        String prompt = provider.getSystemPrompt(context, provider.getToolCallbacks(context));
        assertEquals(AiWebSearchToolProvider.SYSTEM_PROMPT, prompt);
        assertFalse(prompt.contains(AiWebSearchToolProvider.FETCH_NAME));
    }

    @Test
    public void testSearch_resultStructure() {
        mockSearch(page("芋道文档", "https://doc.iocoder.cn", "项目介绍", "片段"),
                page(null, "https://example.com/a", null, "只有片段"),
                page("无摘要", "https://example.com/b", null, null));

        String result = provider.search(context(), "芋道");

        // 提示语 + “来源：”列表（每条 - [标题](地址) — 摘要）+ 引用提示
        assertEquals(AiWebSearchToolProvider.RESULT_NOTICE + "\n\n来源：\n"
                + "- [芋道文档](https://doc.iocoder.cn) — 项目介绍\n" // 摘要优先
                + "- [https://example.com/a](https://example.com/a) — 只有片段\n" // 没有标题时用地址，没有摘要时用片段
                + "- [无摘要](https://example.com/b)\n" // 没有内容时不带破折号
                + "\n" + AiWebSearchToolProvider.RESULT_CITE_TIP, result);
        assertEquals(3, collected.size()); // 引用登记全部网页
    }

    @Test
    public void testSearch_blankQueryOrNoResult() {
        assertEquals("参数 query 不能为空", provider.search(context(), " "));
        verifyNoInteractions(webSearchClient);

        AiWebSearchResponse response = new AiWebSearchResponse();
        response.setLists(Collections.emptyList());
        when(webSearchClient.search(any())).thenReturn(response);
        assertEquals("没有搜索到相关网页", provider.search(context(), "芋道"));
        assertEquals(0, collected.size());
    }

    @Test
    public void testFetch_resultStructure() {
        when(webSearchClient.fetch("https://doc.iocoder.cn/a?b=1")).thenReturn(new AiWebFetchResponse()
                .setTitle("芋道文档").setUrl("https://doc.iocoder.cn/a?b=1").setContent("项目介绍"));

        String result = provider.fetch(context(), " https://doc.iocoder.cn/a?b=1 ");

        // 提示语 + “来源：” + 正文 + 引用提示
        assertEquals(AiWebSearchToolProvider.FETCH_RESULT_NOTICE + "\n\n来源：\n"
                + "- [芋道文档](https://doc.iocoder.cn/a?b=1)\n\n正文：\n项目介绍\n\n"
                + AiWebSearchToolProvider.FETCH_RESULT_TIP, result);
        // 引用登记已读取的网页
        assertEquals(1, collected.size());
        assertEquals("芋道文档", collected.get(0).getTitle());
        assertEquals("https://doc.iocoder.cn/a?b=1", collected.get(0).getUrl());
    }

    @Test
    public void testFetch_contentTruncated() {
        String content = StrUtil.repeat("正", AiWebSearchToolProvider.FETCH_CONTENT_MAX_LENGTH * 2);
        when(webSearchClient.fetch("http://example.com")).thenReturn(new AiWebFetchResponse().setContent(content));

        String result = provider.fetch(context(), "http://example.com");

        // 没有标题时用地址；正文超长时截断
        assertTrue(result.contains("- [http://example.com](http://example.com)"));
        assertTrue(result.contains("已截断"));
        assertTrue(result.length() < content.length());
    }

    @Test
    public void testFetch_invalidUrl() {
        // 为空、相对地址、非 http(s)、没有主机名、带用户名密码
        for (String url : Arrays.asList(null, " ", "/a/b", "doc.iocoder.cn", "ftp://example.com/a", "file:///etc/passwd",
                "https:///a", "https://user:password@example.com/a", "https://example.com/a b")) {
            assertEquals("参数 url 必须是 http 或 https 开头的完整网页地址，且不能带用户名、密码", provider.fetch(context(), url));
        }
        verifyNoInteractions(webSearchClient);
        assertEquals(0, collected.size());
    }

    @Test
    public void testFetch_noContentOrUnsupported() {
        // 没有正文
        when(webSearchClient.fetch("https://example.com/a")).thenReturn(new AiWebFetchResponse().setTitle("标题"));
        assertEquals("没有读取到网页正文", provider.fetch(context(), "https://example.com/a"));

        // 客户端不支持读取网页，例如说百度
        when(webSearchClient.fetch("https://example.com/b")).thenThrow(new UnsupportedOperationException("不支持"));
        assertEquals("当前联网搜索服务不支持读取网页，请基于已有的搜索结果回答", provider.fetch(context(), "https://example.com/b"));

        verify(webSearchClient).fetch("https://example.com/a");
        assertEquals(0, collected.size());
    }

}
