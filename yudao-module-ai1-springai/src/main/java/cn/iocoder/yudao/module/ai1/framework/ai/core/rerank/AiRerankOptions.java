package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

import com.alibaba.cloud.ai.model.RerankOptions;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 重排的请求级参数
 *
 * @author 芋道源码
 */
@Data
@Accessors(chain = true)
public class AiRerankOptions implements RerankOptions {

    /**
     * 模型标识；为空时使用创建重排模型时指定的模型
     */
    private String model;
    /**
     * 返回的最大条数；为空时返回全部候选
     */
    private Integer topN;

}
