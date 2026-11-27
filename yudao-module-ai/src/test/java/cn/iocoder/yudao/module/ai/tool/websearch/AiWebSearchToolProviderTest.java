package cn.iocoder.yudao.module.ai.tool.websearch;

import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWebSearchToolProvider} 的单元测试：返回给模型的结果结构、引用登记、参数为空与无结果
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
        return AiToolContext.builder().refCollector(new AiToolContext.RefCollector() {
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

}
