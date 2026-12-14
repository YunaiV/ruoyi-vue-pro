package cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 硅基流动的绘图模型：{@code POST {baseUrl}/v1/images/generations}
 *
 * @see <a href="https://docs.siliconflow.cn/cn/api-reference/images/images-generations">硅基流动 图片生成</a>
 * @author 芋道源码
 */
public class SiliconFlowImageModel extends AbstractAiImageModel {

    /**
     * 默认的推理步数
     */
    private static final int DEFAULT_NUM_INFERENCE_STEPS = 25;
    /**
     * 默认的引导系数
     */
    private static final float DEFAULT_GUIDANCE_SCALE = 0.75F;
    /**
     * 随机种子的上限（不含）
     */
    private static final long SEED_LIMIT = 1_000_000_000L;

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 不带版本的地址，例如说 https://api.siliconflow.cn
     */
    public SiliconFlowImageModel(String apiKey, String baseUrl) {
        super(apiKey, baseUrl);
    }

    @Override
    protected String buildEndpoint() {
        return baseUrl + "/v1/images/generations";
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
        // 未传递的参数使用默认值；随机种子未指定时随机生成
        body.put("seed", ObjUtil.defaultIfNull(request.getSeed(), RandomUtil.randomLong(SEED_LIMIT)));
        body.put("num_inference_steps", ObjUtil.defaultIfNull(request.getSteps(), DEFAULT_NUM_INFERENCE_STEPS));
        body.put("guidance_scale", ObjUtil.defaultIfNull(request.getCfgScale(), DEFAULT_GUIDANCE_SCALE));
        if (StrUtil.isNotBlank(request.getImage())) {
            body.put("image", request.getImage());
        }
        return body;
    }

}
