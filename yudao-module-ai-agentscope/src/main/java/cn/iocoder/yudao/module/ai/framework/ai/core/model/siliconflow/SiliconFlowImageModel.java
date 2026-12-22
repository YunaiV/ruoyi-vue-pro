package cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.image.AiImageRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 硅基流动的绘图模型：{@code POST {baseUrl}/v1/images/generations}，平台地址已带 /v1 时不重复拼接
 *
 * @see <a href="https://docs.siliconflow.cn/cn/api-reference/images/images-generations">硅基流动 图片生成</a>
 *
 * @author 芋道源码
 */
public class SiliconFlowImageModel extends AbstractAiImageModel {

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 平台地址，例如说 https://api.siliconflow.cn；已带 /v1 时不再重复拼接
     */
    public SiliconFlowImageModel(String apiKey, String baseUrl) {
        super(apiKey, baseUrl);
    }

    @Override
    protected String buildEndpoint() {
        return (StrUtil.endWith(baseUrl, "/v1") ? baseUrl : baseUrl + "/v1") + "/images/generations";
    }

    @Override
    protected Map<String, Object> buildBody(AiImageRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prompt", request.getPrompt());
        body.put("model", request.getModel());
        if (request.getWidth() != null && request.getHeight() != null) {
            body.put("image_size", request.getWidth() + "x" + request.getHeight());
        }
        body.put("batch_size", 1);
        if (StrUtil.isNotBlank(request.getNegativePrompt())) {
            body.put("negative_prompt", request.getNegativePrompt());
        }
        // 可选参数只在显式传递时发送，未传递时由平台按模型取默认值（各模型的步数上限、是否支持引导系数不同）
        if (request.getSeed() != null) {
            body.put("seed", request.getSeed());
        }
        if (request.getSteps() != null) {
            body.put("num_inference_steps", request.getSteps());
        }
        if (request.getCfgScale() != null) {
            body.put("guidance_scale", request.getCfgScale());
        }
        if (StrUtil.isNotBlank(request.getImage())) {
            body.put("image", request.getImage());
        }
        return body;
    }

}
