package cn.iocoder.yudao.module.ai1.framework.ai.core.websearch;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebFetchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.bocha.AiBoChaWebSearchClient;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * {@link AiBoChaWebSearchClient} 集成测试类
 *
 * @author 芋道源码
 */
public class AiBoChaWebSearchClientTest {

    private final AiBoChaWebSearchClient webSearchClient = new AiBoChaWebSearchClient(
            System.getenv("YUDAO_BOCHA_API_KEY"));

    @Test
    @Disabled
    public void testSearch() {
        AiWebSearchRequest request = new AiWebSearchRequest()
                .setQuery("阿里巴巴")
                .setCount(3);
        AiWebSearchResponse response = webSearchClient.search(request);
        System.out.println(JsonUtils.toJsonPrettyString(response));
    }

    @Test
    @Disabled
    public void testFetch() {
        AiWebFetchResponse response = webSearchClient.fetch("https://www.iocoder.cn");
        System.out.println(JsonUtils.toJsonPrettyString(response));
    }

}