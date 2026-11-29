package cn.iocoder.yudao.module.ai1.service.knowledge.search;

import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeRerankRespBO;

import java.util.Map;

// TODO DONE @AI：接口上不要写详细点累注释，应该写到实现类里，不然不就白搭了么！详细说明已挪到 AiKnowledgeSearchServiceImpl
/**
 * AI 知识库检索 Service 接口
 *
 * @author 芋道源码
 */
public interface AiKnowledgeSearchService {

    /**
     * 检索知识库
     *
     * 全文索引未启用或失败时，降级为纯向量检索，并在结果中标注；重排失败回退融合结果
     *
     * @param reqBO 检索请求
     * @return 检索结果
     */
    AiKnowledgeChunkSearchRespVO searchKnowledgeChunk(AiKnowledgeChunkSearchReqBO reqBO);

    /**
     * 计算本次检索生效的参数：库配置补全缺省值后，再用请求覆盖
     *
     * @param knowledge 知识库
     * @param override  本次请求的覆盖参数，可空
     * @return 生效的参数
     */
    AiKnowledgeDO.SearchConfig resolveSearchConfig(AiKnowledgeDO knowledge, AiKnowledgeDO.SearchConfig override);

    // ========== 重排 ==========

    /**
     * 重排
     *
     * rerankModelId 为空、模型或供应商未启用、调用失败时返回降级结果（保持输入顺序），不抛异常
     *
     * @param rerankModelId 重排模型编号（ai1_model.id，类型 RERANK）
     * @param query         查询语句
     * @param candidates    候选：分段编号 → 内容，按当前顺序（LinkedHashMap）
     * @param topN          返回条数
     * @return 重排结果
     */
    AiKnowledgeRerankRespBO rerank(Long rerankModelId, String query, Map<Long, String> candidates, int topN);

}
