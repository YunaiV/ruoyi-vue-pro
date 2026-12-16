package cn.iocoder.yudao.module.ai1.framework.ai.core.embedding;

import java.util.List;

/**
 * 向量模型：把文本转成向量
 *
 * AgentScope 2.x 没有向量模型的抽象，本制品按供应商协议自行实现
 *
 * @author 芋道源码
 */
public interface AiEmbeddingModel {

    /**
     * 向量化
     *
     * @param texts 文本
     * @return 向量，与文本一一对应
     * @throws IllegalStateException 调用失败；消息已脱敏
     */
    List<float[]> embed(List<String> texts);

}
