package cn.iocoder.yudao.module.ai1.service.knowledge.search.bo;

import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * AI 知识库分段检索 Request BO
 *
 * @author 芋道源码
 */
@Data
@Accessors(chain = true)
public class AiKnowledgeChunkSearchReqBO {

    /**
     * 知识库编号
     */
    @NotNull(message = "知识库编号不能为空")
    private Long knowledgeId;
    /**
     * 查询内容
     */
    @NotEmpty(message = "内容不能为空")
    private String content;
    /**
     * 本次检索参数：字段全部可空，逐字段回落到库配置
     */
    private AiKnowledgeDO.SearchConfig searchConfig;
    /**
     * 本次重排模型编号：空值使用库配置
     */
    private Long rerankModelId;
    /**
     * 本次检索模式：只作用于本次请求，不保存；空值使用库配置
     *
     * 枚举 {@link cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeRetrievalModeEnum}
     */
    private String retrievalMode;

}
