package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

import cn.hutool.core.util.StrUtil;

import java.time.Duration;
import java.util.List;
import java.util.Map;

// TODO @AI：是不是新建一个 rerank/compatible？spring ai 也这么搞。类似 tongyi 是个独立包；其它模块也都检查下；
/**
 * 通用协议的重排模型：硅基流动、Jina、Cohere 兼容的 /rerank 接口
 *
 * 请求地址为 {供应商地址}/rerank，请求 model / query / documents / top_n，响应 results
 *
 * @author 芋道源码
 */
public class CompatibleRerankModel extends AbstractAiRerankModel {

    public CompatibleRerankModel(String apiKey, String url, Map<String, String> headers, String model) {
        super(apiKey, url, headers, model);
    }

    /**
     * 指定超时创建，仅供单元测试缩短超时
     */
    CompatibleRerankModel(String apiKey, String url, Map<String, String> headers, String model,
                          Duration connectTimeout, Duration readTimeout) {
        super(apiKey, url, headers, model, connectTimeout, readTimeout);
    }

    @Override
    protected String buildEndpoint() {
        if (StrUtil.isBlank(url)) {
            throw new IllegalArgumentException("供应商未配置 API 地址");
        }
        return StrUtil.removeSuffix(url, "/") + "/rerank";
    }

    @Override
    protected Map<String, Object> buildBody(String model, String query, List<String> texts, int topN) {
        return buildCompatibleBody(model, query, texts, topN);
    }

}
