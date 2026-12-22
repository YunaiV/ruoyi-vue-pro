package cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AbstractAiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通义千问（阿里云百炼）的语音合成模型：Qwen-TTS 非流式 HTTP
 *
 * 1. 按接口文档直接调用 HTTP 接口；传输层沿用 {@link AiTextToSpeechUtils#buildWebClient}：不自动重发、不跟随重定向，单次请求有超时
 * 2. 响应 output.audio.url 为 24 小时有效的临时地址，这里有界下载为字节，不保存临时地址
 * 3. 只放行接口文档中的 qwen3-tts-flash；CosyVoice、Qwen-Audio 等其它系列协议不同，不隐式放行
 * 4. 输出固定为 wav；接口没有语速参数，语速只能为 1
 *
 * @see <a href="https://help.aliyun.com/zh/model-studio/qwen-tts-api">Qwen-TTS API</a>
 *
 * @author 芋道源码
 */
@Slf4j
public class TongYiTextToSpeechModel extends AbstractAiTextToSpeechModel {

    public static final String DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com";

    /**
     * 支持的模型
     */
    public static final Set<String> MODELS = SetUtils.asSet("qwen3-tts-flash");
    /**
     * 朗读文本的最大字符数
     */
    private static final int MAX_TEXT_LENGTH = 600;
    private static final List<String> FORMATS = ListUtil.of(AiTextToSpeechUtils.FORMAT_WAV);

    public static final String METADATA_REQUEST_ID = "requestId";

    private static final String PATH = "/api/v1/services/aigc/multimodal-generation/generation";

    private final String apiKey;
    private final WebClient webClient;
    private final Duration timeout;
    private final int maxAudioSize;

    public TongYiTextToSpeechModel(String baseUrl, String apiKey, String model) {
        this(baseUrl, apiKey, model, AiTextToSpeechUtils.REQUEST_TIMEOUT, AiTextToSpeechUtils.MAX_AUDIO_SIZE);
    }

    public TongYiTextToSpeechModel(String baseUrl, String apiKey, String model, Duration timeout, int maxAudioSize) {
        super(model);
        if (!MODELS.contains(model)) {
            throw new IllegalArgumentException(StrUtil.format("通义语音合成不支持模型({})，可选：{}", model, MODELS));
        }
        if (StrUtil.isBlank(apiKey)) {
            throw new IllegalArgumentException("通义语音合成的 API Key 不能为空");
        }
        this.apiKey = apiKey;
        this.timeout = timeout;
        this.maxAudioSize = maxAudioSize;
        this.webClient = AiTextToSpeechUtils.buildWebClient(
                StrUtil.removeSuffix(StrUtil.blankToDefault(baseUrl, DEFAULT_BASE_URL), "/"),
                AiTextToSpeechUtils.MAX_JSON_SIZE, headers -> {
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.setBearerAuth(apiKey);
                });
    }

    @Override
    protected SpeechResult doCall(String text, String voice, String format, BigDecimal speed) {
        // 1. 合成：language_type 不传，使用服务端默认的 Auto；网络异常、超时由 exchange 转为“结果未知”的异常，不自动重试
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("text", text);
        input.put("voice", voice);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", input);
        AiTextToSpeechUtils.HttpResult result = AiTextToSpeechUtils.exchange(webClient.post().uri(PATH)
                .bodyValue(JsonUtils.toJsonByte(body)), timeout, "通义语音合成");
        JsonNode root = AiTextToSpeechUtils.parseJson(result.getBody());
        String requestId = root != null ? StrUtil.emptyToNull(root.path("request_id").asText(null)) : null;

        // 2. 解析错误：非 2xx（含未跟随的重定向）都是失败；只取 code、message、request_id，脱敏后抛出，不输出原始响应
        if (!result.is2xx()) {
            String code = root != null ? StrUtil.emptyToNull(root.path("code").asText(null)) : null;
            // 非 JSON 的错误响应（如网关页面）不放进异常信息
            String message = root != null ? root.path("message").asText("") : "响应不是 JSON";
            log.warn("[doCall][通义语音合成失败，HTTP({})，code({})，requestId({})]", result.getStatus(), code, requestId);
            throw new IllegalStateException(StrUtil.format("通义语音合成失败（HTTP {}，{}）：{}，request_id={}",
                    result.getStatus(), StrUtil.blankToDefault(code, "-"), AiTextToSpeechUtils.sanitize(message, apiKey),
                    StrUtil.blankToDefault(requestId, "-")));
        }

        // 3. 校验：必须返回音频地址
        String url = root != null ? root.path("output").path("audio").path("url").asText(null) : null;
        if (StrUtil.isBlank(url)) {
            throw new IllegalStateException(StrUtil.format("通义语音合成未返回音频地址，request_id={}",
                    StrUtil.blankToDefault(requestId, "-")));
        }

        // 4. 下载临时地址：不携带 API Key
        byte[] audio = AiTextToSpeechUtils.download(url, format, timeout, maxAudioSize);
        return new SpeechResult(audio, Collections.singletonMap(METADATA_REQUEST_ID, requestId));
    }

    @Override
    protected int getMaxTextLength() {
        return MAX_TEXT_LENGTH;
    }

    @Override
    public Collection<String> getSupportedFormats() {
        return FORMATS;
    }

    @Override
    public String getDefaultFormat() {
        return AiTextToSpeechUtils.FORMAT_WAV;
    }

    @Override
    public BigDecimal getMinSpeed() {
        return BigDecimal.ONE;
    }

    @Override
    public BigDecimal getMaxSpeed() {
        return BigDecimal.ONE;
    }

}
