package cn.iocoder.yudao.module.ai1.tool.websearch;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.ai.chat.model.ToolContext;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWebFetchToolCallback} 的单元测试：工具定义、入参 url 的解析（含无法解析）、带工具上下文的调用
 *
 * 正常 url 交给 {@link AiWebSearchToolProvider} 读取网页的完整路径见 AiWebSearchToolProviderTest#testGetToolCallbacks
 *
 * @author 芋道源码
 */
public class AiWebFetchToolCallbackTest extends BaseMockitoUnitTest {

    @Mock
    private AiWebSearchToolProvider provider;

    private final AiToolContext context = AiToolContext.builder().webSearch(true).build();

    private AiWebFetchToolCallback callback;

    @BeforeEach
    public void setUp() {
        callback = new AiWebFetchToolCallback(provider, context);
    }

    @Test
    public void testGetToolDefinition() {
        assertEquals(AiWebSearchToolProvider.FETCH_NAME, callback.getToolDefinition().name());
        assertTrue(callback.getToolDefinition().inputSchema().contains("\"required\": [\"url\"]"));
    }

    @Test
    public void testCall_withToolContext() {
        // mock 方法
        when(provider.fetch(context, "https://doc.iocoder.cn")).thenReturn("正文");

        // 调用
        String result = callback.call("{\"url\":\"https://doc.iocoder.cn\"}", new ToolContext(Collections.emptyMap()));
        // 断言：工具上下文不参与，按入参 url 读取
        assertEquals("正文", result);
    }

    @Test
    public void testCall_inputInvalid() {
        // mock 方法
        when(provider.fetch(eq(context), isNull())).thenReturn("请提供网址");

        // 调用：入参不是 JSON、为空、缺少 url
        String result = callback.call("not json");
        callback.call("");
        callback.call("{}");
        // 断言：都按 url 为空交给提供者校验
        assertEquals("请提供网址", result);
        verify(provider, times(3)).fetch(context, null);
    }

}
