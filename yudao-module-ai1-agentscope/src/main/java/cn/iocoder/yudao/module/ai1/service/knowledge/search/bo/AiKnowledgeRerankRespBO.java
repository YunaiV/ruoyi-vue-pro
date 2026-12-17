package cn.iocoder.yudao.module.ai1.service.knowledge.search.bo;

import lombok.Data;

import java.util.List;

// TODO DONE @AI：响应还是 RespBO 这种格式，看看要不要调整下；已改名为 AiKnowledgeRerankRespBO：它是 rerank 的返回值
/**
 * AI 知识库重排 Response BO
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeRerankRespBO {

    /**
     * 重排后的命中；降级时保持输入顺序且分数为空
     */
    private List<Hit> hits;
    /**
     * 是否降级（模型不可用、调用失败等），降级时回退为融合结果
     */
    private boolean degraded;
    /**
     * 降级原因，已脱敏，用于召回诊断
     */
    private String degradeReason;

    @Data
    public static class Hit {

        /**
         * 分段编号
         */
        private Long chunkId;
        /**
         * 重排分数，降级时为空
         */
        private Double score;

    }

}
