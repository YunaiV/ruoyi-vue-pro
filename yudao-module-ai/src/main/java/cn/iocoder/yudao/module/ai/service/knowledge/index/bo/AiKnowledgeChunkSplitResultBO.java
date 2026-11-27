package cn.iocoder.yudao.module.ai.service.knowledge.index.bo;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

// TODO @AI：响应还是 RespBO 这种格式，看看要不要调整下；
/**
 * AI 知识库分段结果 BO
 *
 * @author 芋道源码
 */
@Data
@Accessors(chain = true)
public class AiKnowledgeChunkSplitResultBO {

    /**
     * 分段正文，按文档顺序
     */
    private List<String> chunks;
    /**
     * 实际生效的分段重叠 Token 数，处理完成后回写文档
     */
    private Integer overlapTokens;
    /**
     * 自动分段实际选用的切分器；其它分段方式为空
     */
    private String splitter;

}
