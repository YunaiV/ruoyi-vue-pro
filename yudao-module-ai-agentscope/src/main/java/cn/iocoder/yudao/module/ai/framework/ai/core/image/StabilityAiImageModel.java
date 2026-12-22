package cn.iocoder.yudao.module.ai.framework.ai.core.image;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.Method;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stability AI 的绘图模型：{@code POST {baseUrl}/generation/{model}/text-to-image}，响应为 {@code artifacts[].base64}
 *
 * 与 Spring AI 的 StabilityAiImageModel 对齐：
 * 1. 模型拼接在请求路径中，只能在创建时指定；未指定时使用 {@link #DEFAULT_MODEL}
 * 2. 提示词作为 text_prompts 的唯一一条，不带权重；反向提示词不提交
 * 3. 随机种子、引导系数、步数、采样方法、CLIP 引导预设未传递时，使用与前端一致的默认值；风格预设只在传递时提交
 *
 * @see <a href="https://platform.stability.ai/docs/api-reference#tag/SDXL-and-SD1.6/operation/textToImage">Stability AI 文生图</a>
 *
 * @author 芋道源码
 */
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
     * 模型标识
     */
    private final String model;

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 带版本的地址，允许空（使用 {@link #DEFAULT_BASE_URL}）
     * @param model   模型标识，允许空（使用 {@link #DEFAULT_MODEL}）
     */
    public StabilityAiImageModel(String apiKey, String baseUrl, String model) {
        super(apiKey, StrUtil.blankToDefault(baseUrl, DEFAULT_BASE_URL));
        this.model = StrUtil.blankToDefault(model, DEFAULT_MODEL);
    }

    @Override
    protected HttpRequest createRequest(Method method, String endpoint) {
        // 以 JSON 返回 Base64 图片
        return super.createRequest(method, endpoint).header("Accept", "application/json");
    }

    @Override
    protected String buildEndpoint() {
        return baseUrl + "/generation/" + UriUtils.encodePathSegment(model, StandardCharsets.UTF_8) + "/text-to-image";
    }

    @Override
    protected Map<String, Object> buildBody(AiImageRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text_prompts", Collections.singletonList(Collections.singletonMap("text", request.getPrompt())));
        if (request.getHeight() != null) {
            body.put("height", request.getHeight());
        }
        if (request.getWidth() != null) {
            body.put("width", request.getWidth());
        }
        body.put("cfg_scale", ObjUtil.defaultIfNull(request.getCfgScale(), DEFAULT_CFG_SCALE));
        body.put("clip_guidance_preset", StrUtil.blankToDefault(request.getClipGuidancePreset(), DEFAULT_CLIP_GUIDANCE_PRESET));
        body.put("sampler", StrUtil.blankToDefault(request.getSampler(), DEFAULT_SAMPLER));
        body.put("seed", ObjUtil.defaultIfNull(request.getSeed(), DEFAULT_SEED));
        body.put("steps", ObjUtil.defaultIfNull(request.getSteps(), DEFAULT_STEPS));
        if (StrUtil.isNotBlank(request.getStylePreset())) {
            body.put("style_preset", request.getStylePreset());
        }
        return body;
    }

    /**
     * 解析第一张图片：{@code artifacts[0].base64}
     */
    @Override
    protected AiImageResponse parseImage(JsonNode root) {
        String b64Json = root.path("artifacts").path(0).path("base64").asText(null);
        if (StrUtil.isBlank(b64Json)) {
            throw new IllegalStateException("绘图服务没有返回图片");
        }
        return new AiImageResponse(null, b64Json);
    }

}
