package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

/**
 * 重排模型：按与查询的相关性，对候选文档重新排序；不依赖 AI 框架
 *
 * @author 芋道源码
 */
@FunctionalInterface
public interface AiRerankModel {

    /**
     * 重排
     *
     * @param request 请求
     * @return 响应，结果按分数降序
     * @throws AiRerankException 调用失败；消息已脱敏
     */
    AiRerankResponse call(AiRerankRequest request);

}
