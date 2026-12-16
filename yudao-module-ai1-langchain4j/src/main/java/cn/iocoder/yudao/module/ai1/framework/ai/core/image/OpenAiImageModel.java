package cn.iocoder.yudao.module.ai1.framework.ai.core.image;

import cn.hutool.core.util.StrUtil;

import java.util.LinkedHashMap;
import java.util.Map;

// TODO @AI：是不是要新建一个 openai 包噢？其它也检查下；
/**
 * OpenAI 协议的绘图模型：{@code POST {baseUrl}/images/generations}
 *
 * @see <a href="https://platform.openai.com/docs/api-reference/images/create">OpenAI 图片生成</a>
 * @author 芋道源码
 */
public class OpenAiImageModel extends AbstractAiImageModel {

    /**
     * gpt-image 系列的模型前缀：固定返回 b64_json，不支持 response_format 参数
     */
    private static final String GPT_IMAGE_MODEL_PREFIX = "gpt-image";

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 带版本的地址，例如说 https://api.openai.com/v1
     */
    public OpenAiImageModel(String apiKey, String baseUrl) {
        super(apiKey, baseUrl);
    }

    @Override
    protected String buildEndpoint() {
        return baseUrl + "/images/generations";
    }

    @Override
    protected Map<String, Object> buildBody(AiImageRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("prompt", request.getPrompt());
        body.put("n", 1);
        if (request.getWidth() != null && request.getHeight() != null) {
            body.put("size", request.getWidth() + "x" + request.getHeight());
        }
        if (StrUtil.isNotBlank(request.getQuality())) {
            body.put("quality", request.getQuality());
        }
        if (!StrUtil.startWithIgnoreCase(request.getModel(), GPT_IMAGE_MODEL_PREFIX)) {
            body.put("response_format", "b64_json");
        }
        return body;
    }

}
