package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.tongyi;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.AbstractAiRerankModel;
import com.alibaba.cloud.ai.dashscope.common.DashScopeApiConstants;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// TODO @芋艿：后续更新到 alibaba ai 最新版本的时候，需要看看能不能替换回去！
/**
 * 阿里云（DashScope）的重排模型，按供应商地址决定走哪种协议：
 *
 * 1. 原生协议（默认）：请求 model / input.query / input.documents / parameters.top_n，响应 output.results。
 *    地址为空，或不是重排接口的地址（例如对话用的兼容模式地址）时，使用 {@link #DEFAULT_URL}；地址包含 text-rerank 时按配置的完整地址使用
 * 2. OpenAI 兼容协议：地址以 /reranks 结尾时（例如 https://{域名}/compatible-api/v1/reranks），按配置的完整地址使用，
 *    请求、响应与通用协议相同；兼容接口只支持部分模型（如 qwen3-rerank）
 *
 * @author 芋道源码
 */
public class TongYiRerankModel extends AbstractAiRerankModel {

    /**
     * 原生重排接口的默认地址（北京地域）：https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank
     */
    static final String DEFAULT_URL = DashScopeApiConstants.DEFAULT_BASE_URL + DashScopeApiConstants.TEXT_RERANK_RESTFUL_URL;
    /**
     * OpenAI 兼容重排接口的路径结尾
     */
    private static final String COMPATIBLE_PATH_SUFFIX = "/reranks";

    public TongYiRerankModel(String apiKey, String url, Map<String, String> headers, String model) {
        super(apiKey, url, headers, model);
    }

    @Override
    protected String buildEndpoint() {
        // 兼容接口、原生接口的完整地址：按配置使用；其余使用原生接口的默认地址
        if (isCompatible() || StrUtil.containsIgnoreCase(url, "text-rerank")) {
            return url;
        }
        return DEFAULT_URL;
    }

    @Override
    protected Map<String, Object> buildBody(String model, String query, List<String> texts, int topN) {
        if (isCompatible()) {
            return buildCompatibleBody(model, query, texts, topN);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", MapUtil.<String, Object>builder().put("query", query).put("documents", texts).build());
        body.put("parameters", MapUtil.<String, Object>builder().put("top_n", topN).put("return_documents", false).build());
        return body;
    }

    /**
     * 供应商地址是否为 OpenAI 兼容重排接口
     */
    private boolean isCompatible() {
        return StrUtil.endWithIgnoreCase(StrUtil.removeSuffix(url, "/"), COMPATIBLE_PATH_SUFFIX);
    }

}
