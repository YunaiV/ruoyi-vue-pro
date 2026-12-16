package cn.iocoder.yudao.module.ai1.framework.ai.core.image.openai;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageOptions;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OpenAI 协议、非 gpt-image 型号的绘图模型：{@code POST {baseUrl}/images/generations}，固定 {@code response_format=b64_json}
 *
 * gpt-image 型号使用 LangChain4j 原生的 {@link dev.langchain4j.model.openai.OpenAiImageModel}；
 * 它没有 response_format 参数，而非 gpt-image 型号需要指定以 Base64 返回，所以保留该适配
 *
 * @see <a href="https://platform.openai.com/docs/api-reference/images/create">OpenAI 图片生成</a>
 * @author 芋道源码
 */
// TODO @AI：LangChain4j 的 OpenAiImageModel.Builder 没有 responseFormat，无法要求非 gpt-image 型号返回 b64_json；Builder 支持后改用原生实现并删除本类
public class OpenAiCompatibleImageModel extends AbstractAiImageModel {

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 带版本的地址，例如说 https://api.openai.com/v1
     * @param options 绘图参数
     */
    public OpenAiCompatibleImageModel(String apiKey, String baseUrl, AiImageOptions options) {
        super(apiKey, baseUrl, options);
    }

    @Override
    protected String buildEndpoint() {
        return baseUrl + "/images/generations";
    }

    @Override
    protected Map<String, Object> buildBody(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", options.getModel());
        body.put("prompt", prompt);
        body.put("n", 1);
        if (options.getWidth() != null && options.getHeight() != null) {
            body.put("size", options.getWidth() + "x" + options.getHeight());
        }
        if (StrUtil.isNotBlank(options.getQuality())) {
            body.put("quality", options.getQuality());
        }
        body.put("response_format", "b64_json");
        return body;
    }

}
