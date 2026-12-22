package cn.iocoder.yudao.module.ai.service.session.bo;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * AI 会话在子 Agent 链路中的位置 BO
 *
 * @author 芋道源码
 */
@Data
@Accessors(chain = true)
public class AiSessionSubAgentChainRespBO {

    /**
     * 嵌套深度：用户会话为 0
     */
    private Integer depth;
    /**
     * 根会话编号：用户会话为自身
     */
    private Long rootSessionId;

}
