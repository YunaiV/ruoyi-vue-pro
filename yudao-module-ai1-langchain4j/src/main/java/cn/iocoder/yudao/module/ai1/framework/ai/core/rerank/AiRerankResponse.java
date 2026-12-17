package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

import java.util.List;

/**
 * 重排的响应
 *
 * @author 芋道源码
 */
public class AiRerankResponse {

    private final List<AiRerankResult> results;

    public AiRerankResponse(List<AiRerankResult> results) {
        this.results = results;
    }

    /**
     * 重排结果，按分数降序
     */
    public List<AiRerankResult> getResults() {
        return results;
    }

}
