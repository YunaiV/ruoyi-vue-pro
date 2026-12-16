package cn.iocoder.yudao.module.ai1.framework.ai.core.image;

import lombok.Data;

/**
 * 绘图请求：各平台只使用其中自己支持的参数
 *
 * @author 芋道源码
 */
@Data
public class AiImageRequest {

    /**
     * 模型标识
     */
    private String model;
    /**
     * 提示词
     */
    private String prompt;
    /**
     * 反向提示词
     */
    private String negativePrompt;
    /**
     * 宽度
     */
    private Integer width;
    /**
     * 高度
     */
    private Integer height;
    /**
     * 质量（OpenAI）
     */
    private String quality;
    /**
     * 随机种子
     */
    private Long seed;
    /**
     * 推理步数
     */
    private Integer steps;
    /**
     * 引导系数
     */
    private Float cfgScale;
    /**
     * 参考图地址
     */
    private String image;

    /**
     * 采样方法（Stability AI）
     */
    private String sampler;
    /**
     * 风格预设（Stability AI）
     */
    private String stylePreset;
    /**
     * CLIP 引导预设（Stability AI）
     */
    private String clipGuidancePreset;

}
