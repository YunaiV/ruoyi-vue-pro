package cn.iocoder.yudao.module.ai.framework.ai.core.model.azure;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AzureOpenAiUtils} 的单元测试类：v1 接口地址与根地址只按 URI 路径匹配
 *
 * @author 芋道源码
 */
public class AzureOpenAiUtilsTest {

    @Test
    public void testIsV1Endpoint() {
        // 调用，并断言：路径以 /openai/v1 结尾（忽略大小写，可经网关前缀）才是 v1 接口地址
        assertTrue(AzureOpenAiUtils.isV1Endpoint(AzureOpenAiUtils.buildEndpoint("https://demo.openai.azure.com/openai/v1/")));
        assertTrue(AzureOpenAiUtils.isV1Endpoint(AzureOpenAiUtils.buildEndpoint("http://openai/gw/OpenAI/V1")));

        // 调用，并断言：主机名为 openai 的 http://openai/v1 不算
        assertFalse(AzureOpenAiUtils.isV1Endpoint(AzureOpenAiUtils.buildEndpoint("http://openai/v1")));
        assertFalse(AzureOpenAiUtils.isV1Endpoint(AzureOpenAiUtils.buildEndpoint("https://demo.openai.azure.com")));
    }

    @Test
    public void testBuildRootUrl() {
        // 调用，并断言：路径以 /openai 结尾时去掉，可经网关前缀
        assertEquals("https://demo.openai.azure.com",
                AzureOpenAiUtils.buildRootUrl(AzureOpenAiUtils.buildEndpoint("https://demo.openai.azure.com/openai/")));
        assertEquals("https://gw.example.com/azure",
                AzureOpenAiUtils.buildRootUrl(AzureOpenAiUtils.buildEndpoint("https://gw.example.com/azure/OpenAI")));
        assertEquals("http://openai", AzureOpenAiUtils.buildRootUrl(AzureOpenAiUtils.buildEndpoint("http://openai/openai")));

        // 调用，并断言：主机名为 openai 时不裁主机名
        assertEquals("http://openai", AzureOpenAiUtils.buildRootUrl(AzureOpenAiUtils.buildEndpoint("http://openai/")));
        assertEquals("http://openai:8080", AzureOpenAiUtils.buildRootUrl(AzureOpenAiUtils.buildEndpoint("http://openai:8080")));
        assertEquals("http://openai/v1", AzureOpenAiUtils.buildRootUrl(AzureOpenAiUtils.buildEndpoint("http://openai/v1")));
    }

}
