package cn.iocoder.yudao.module.ai1.framework.ai.core.image.siliconflow;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageOptions;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 硅基流动的绘图模型：{@code POST {baseUrl}/v1/images/generations}，平台地址已带 /v1 时不重复拼接
 *
 * @see <a href="https://docs.siliconflow.cn/cn/api-reference/images/images-generations">硅基流动 图片生成</a>
 * @author 芋道源码
 */
// TODO @AI：LangChain4j 没有硅基流动的生图实现，OpenAiImageModel 也发不出 image_size、negative_prompt、seed 等私有参数；LangChain4j 提供对应实现、或可透传自定义请求参数后替换
public class SiliconFlowImageModel extends AbstractAiImageModel {

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 平台地址，例如说 https://api.siliconflow.cn；已带 /v1 时不再重复拼接
     * @param options 绘图参数
     */
    public SiliconFlowImageModel(String apiKey, String baseUrl, AiImageOptions options) {
        super(apiKey, baseUrl, options);
    }

    @Override
    protected String buildEndpoint() {
        return (StrUtil.endWith(baseUrl, "/v1") ? baseUrl : baseUrl + "/v1") + "/images/generations";
    }

    @Override
    protected Map<String, Object> buildBody(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prompt", prompt);
        body.put("model", options.getModel());
        if (options.getWidth() != null && options.getHeight() != null) {
            body.put("image_size", options.getWidth() + "x" + options.getHeight());
        }
        body.put("batch_size", 1);
        if (StrUtil.isNotBlank(options.getNegativePrompt())) {
            body.put("negative_prompt", options.getNegativePrompt());
        }
        // 可选参数只在显式传递时发送，未传递时由平台按模型取默认值（各模型的步数上限、是否支持引导系数不同）
        if (options.getSeed() != null) {
            body.put("seed", options.getSeed());
        }
        if (options.getSteps() != null) {
            body.put("num_inference_steps", options.getSteps());
        }
        if (options.getCfgScale() != null) {
            body.put("guidance_scale", options.getCfgScale());
        }
        if (StrUtil.isNotBlank(options.getImage())) {
            body.put("image", options.getImage());
        }
        return body;
    }

}
