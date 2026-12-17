package cn.iocoder.yudao.module.ai1.framework.ai.core.image;

import lombok.Builder;
import lombok.Value;

/**
 * 绘图参数：创建 {@link dev.langchain4j.model.image.ImageModel} 时绑定，提示词在调用时传入；各平台只使用其中自己支持的参数
 *
 * 不可变：同一个模型实例被多次调用、或被缓存复用时，参数不会被其它请求修改
 *
 * @author 芋道源码
 */
@Value
@Builder
public class AiImageOptions {

    /**
     * 模型标识
     */
    String model;
    /**
     * 反向提示词
     */
    String negativePrompt;
    /**
     * 宽度
     */
    Integer width;
    /**
     * 高度
     */
    Integer height;
    /**
     * 质量（OpenAI）
     */
    String quality;
    /**
     * 随机种子
     */
    Long seed;
    /**
     * 推理步数
     */
    Integer steps;
    /**
     * 引导系数
     */
    Float cfgScale;
    /**
     * 参考图地址
     */
    String image;

    /**
     * 采样方法（Stability AI）
     */
    String sampler;
    /**
     * 风格预设（Stability AI）
     */
    String stylePreset;
    /**
     * CLIP 引导预设（Stability AI）
     */
    String clipGuidancePreset;

}
