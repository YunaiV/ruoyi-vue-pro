package cn.iocoder.yudao.module.ai1.framework.ai.core.image.stability;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.Method;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageOptions;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.image.Image;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stability AI 的绘图模型：{@code POST {baseUrl}/generation/{model}/text-to-image}，响应为 {@code artifacts[].base64}
 *
 * 与 Spring AI 的 StabilityAiImageModel 对齐：
 * 1. 模型拼接在请求路径中；未指定时使用 {@link #DEFAULT_MODEL}
 * 2. 提示词作为 text_prompts 的唯一一条，不带权重；反向提示词不提交
 * 3. 随机种子、引导系数、步数、采样方法、CLIP 引导预设未传递时，使用与前端一致的默认值；风格预设只在传递时提交
 *
 * @see <a href="https://platform.stability.ai/docs/api-reference#tag/SDXL-and-SD1.6/operation/textToImage">Stability AI 文生图</a>
 * @author 芋道源码
 */
// TODO @AI：LangChain4j 没有 Stability AI 的生图模块；官方或社区提供、且支持采样方法、风格预设、CLIP 引导预设等参数后替换
public class StabilityAiImageModel extends AbstractAiImageModel {

    /**
     * 默认地址：与 Spring AI 的 StabilityAiApi#DEFAULT_BASE_URL 一致
     */
    public static final String DEFAULT_BASE_URL = "https://api.stability.ai/v1";
    /**
     * 默认模型：与 Spring AI 的 StabilityAiApi#DEFAULT_IMAGE_MODEL 一致
     */
    public static final String DEFAULT_MODEL = "stable-diffusion-v1-6";

    private static final Long DEFAULT_SEED = 0L;
    private static final Float DEFAULT_CFG_SCALE = 7F;
    private static final Integer DEFAULT_STEPS = 30;
    private static final String DEFAULT_SAMPLER = "K_DPMPP_2M";
    private static final String DEFAULT_CLIP_GUIDANCE_PRESET = "NONE";

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 带版本的地址，允许空（使用 {@link #DEFAULT_BASE_URL}）
     * @param options 绘图参数；模型标识允许空（使用 {@link #DEFAULT_MODEL}）
     */
    public StabilityAiImageModel(String apiKey, String baseUrl, AiImageOptions options) {
        super(apiKey, StrUtil.blankToDefault(baseUrl, DEFAULT_BASE_URL), options);
    }

    @Override
    protected HttpRequest createRequest(Method method, String endpoint) {
        // 以 JSON 返回 Base64 图片
        return super.createRequest(method, endpoint).header("Accept", "application/json");
    }

    @Override
    protected String buildEndpoint() {
        String model = StrUtil.blankToDefault(options.getModel(), DEFAULT_MODEL);
        return baseUrl + "/generation/" + UriUtils.encodePathSegment(model, StandardCharsets.UTF_8) + "/text-to-image";
    }

    @Override
    protected Map<String, Object> buildBody(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text_prompts", Collections.singletonList(Collections.singletonMap("text", prompt)));
        if (options.getHeight() != null) {
            body.put("height", options.getHeight());
        }
        if (options.getWidth() != null) {
            body.put("width", options.getWidth());
        }
        body.put("cfg_scale", ObjUtil.defaultIfNull(options.getCfgScale(), DEFAULT_CFG_SCALE));
        body.put("clip_guidance_preset", StrUtil.blankToDefault(options.getClipGuidancePreset(), DEFAULT_CLIP_GUIDANCE_PRESET));
        body.put("sampler", StrUtil.blankToDefault(options.getSampler(), DEFAULT_SAMPLER));
        body.put("seed", ObjUtil.defaultIfNull(options.getSeed(), DEFAULT_SEED));
        body.put("steps", ObjUtil.defaultIfNull(options.getSteps(), DEFAULT_STEPS));
        if (StrUtil.isNotBlank(options.getStylePreset())) {
            body.put("style_preset", options.getStylePreset());
        }
        return body;
    }

    /**
     * 解析第一张图片：{@code artifacts[0].base64}
     */
    @Override
    protected Image parseImage(JsonNode root) {
        String b64Json = root.path("artifacts").path(0).path("base64").asText(null);
        if (StrUtil.isBlank(b64Json)) {
            throw new IllegalStateException("绘图服务没有返回图片");
        }
        return buildImage(null, b64Json);
    }

}
