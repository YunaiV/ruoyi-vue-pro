package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai.enums.creation.image.AiImageInputRoleEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.baidu.BaiduTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.deepseek.DeepSeekTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.tencent.TencentTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.asr.tongyi.TongYiTranscriptionModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baidu.BaiduTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.deepseek.DeepSeekTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan.HunYuanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot.MoonshotChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesSseFixture;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AbstractAiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.speech.AiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.TencentTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi.TongYiTextToSpeechModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrException;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.CompatibleRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.tongyi.TongYiRerankModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.baidu.BaiduOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.siliconflow.SiliconFlowOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.tencent.TencentOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.tongyi.TongYiOcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.volcengine.VolcEngineOcrModel;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiImageUtils;
import cn.iocoder.yudao.module.ai.util.AiUsageUtils;
import com.alibaba.cloud.ai.model.RerankModel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import com.volcengine.ark.runtime.model.images.generation.ImagesResponse;
import com.volcengine.ark.runtime.service.ArkService;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.audio.tts.TextToSpeechOptions;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.stabilityai.api.StabilityAiApi;
import org.springframework.ai.stabilityai.api.StabilityAiImageOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.util.MimeTypeUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_PROVIDER_HEADERS_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.OCR_MODEL_PLATFORM_NOT_SUPPORTED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：按平台创建、按配置缓存、供应商请求 Header、流式对话
 *
 * 语音识别、文字识别、语音合成只创建对象，不发起请求；
 * 绘图、对话、向量使用本机 {@link HttpServer} 模拟 Stability AI、火山方舟、DeepSeek、OpenAI 接口，不会请求真实的服务
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplTest {

    /**
     * 不会被请求的地址：只创建对象的用例使用
     */
    private static final String URL = "http://127.0.0.1:9";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String STABILITY_RESPONSE = "{\"artifacts\":[{\"seed\":1,\"base64\":\"aGVsbG8=\",\"finishReason\":\"SUCCESS\"}]}";
    private static final String ARK_RESPONSE = "{\"model\":\"doubao-seedream-4-5-251128\",\"created\":1,"
            + "\"data\":[{\"url\":\"https://files.example.invalid/output.png\",\"size\":\"2048x2048\"}]}";
    private static final String CHAT_RESPONSE = "{\"id\":\"r1\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"test-model\","
            + "\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":\"stop\"}],"
            + "\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1,\"total_tokens\":2}}";
    private static final String CHAT_STREAM_RESPONSE = "data: {\"id\":\"r1\",\"object\":\"chat.completion.chunk\",\"created\":1,"
            + "\"model\":\"test-model\",\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"ok\"},"
            + "\"finish_reason\":null}]}\n\n"
            + "data: {\"id\":\"r1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\","
            + "\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
            + "data: [DONE]\n\n";
    private static final String CHAT_TOOL_CALL_RESPONSE = "{\"id\":\"r0\",\"object\":\"chat.completion\",\"created\":1,\"model\":\"test-model\","
            + "\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"call-probe\","
            + "\"type\":\"function\",\"function\":{\"name\":\"probe_tool\",\"arguments\":\"\\\"probe\\\"\"}}]},\"finish_reason\":\"tool_calls\"}],"
            + "\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1,\"total_tokens\":2}}";
    private static final String EMBEDDING_RESPONSE = "{\"object\":\"list\",\"data\":[{\"object\":\"embedding\",\"index\":0,"
            + "\"embedding\":[0.1,0.2]}],\"model\":\"test-model\",\"usage\":{\"prompt_tokens\":1,\"total_tokens\":1}}";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

    private HttpServer server;
    private String baseUrl;
    private MockedStatic<SpringUtil> springUtil;
    /**
     * 收到的请求
     */
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    /**
     * 按请求顺序返回的对话响应（data: 开头为流式，否则为同步 JSON）；为空时按路径返回默认响应
     */
    private List<String> scriptedResponses;

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body;
            try (InputStream in = exchange.getRequestBody()) {
                body = new String(IoUtil.readBytes(in, false), StandardCharsets.UTF_8);
            }
            requests.add(new Request(path, exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("X-Provider"),
                    exchange.getRequestHeaders().getFirst("X-Session"),
                    exchange.getRequestHeaders().getFirst("Accept-Encoding"),
                    exchange.getRequestHeaders().getFirst("api-key"), exchange.getRequestURI().getQuery(), body));
            // 按路径返回：向量；对话（预设的流式、默认的流式、同步）；火山方舟出图；其它为 Stability AI 出图
            boolean stream = body.replace(" ", "").contains("\"stream\":true");
            String response;
            if (path.endsWith("/embeddings")) {
                response = EMBEDDING_RESPONSE;
            } else if (scriptedResponses != null) {
                response = scriptedResponses.get(requests.size() - 1);
                stream = response.startsWith("data:");
            } else if (path.endsWith("/chat/completions")) {
                response = stream ? CHAT_STREAM_RESPONSE : CHAT_RESPONSE;
            } else {
                response = path.endsWith("/images/generations") ? ARK_RESPONSE : STABILITY_RESPONSE;
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", stream ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        // 对话模型创建时需要 ToolCallingManager
        springUtil = mockStatic(SpringUtil.class);
        springUtil.when(() -> SpringUtil.getBean(ToolCallingManager.class))
                .thenReturn(DefaultToolCallingManager.builder().build());
    }

    @AfterEach
    public void tearDown() {
        springUtil.close();
        server.stop(0);
    }

    // ========== 语音识别 ==========

    @Test
    public void testGetOrCreateTranscriptionModel() {
        TranscriptionModel model = modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.DEEPSEEK, "asr-factory-key-1", URL, "deepseek-asr");
        assertInstanceOf(DeepSeekTranscriptionModel.class, model);
        assertSame(model, modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.DEEPSEEK, "asr-factory-key-1", URL, "deepseek-asr"));
        assertInstanceOf(TongYiTranscriptionModel.class, modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.ALIBABA, "asr-factory-key-1", URL, "qwen3-asr-flash"));
        assertInstanceOf(TencentTranscriptionModel.class, modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.TENCENT, "AKIDasr|asrKey", null, "16k_zh"));
        assertInstanceOf(BaiduTranscriptionModel.class, modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.BAIDU, "asr-factory-key-1", URL, "1537"));
        // 模型不正确：腾讯云不是 16k 引擎、百度不是 dev_pid
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.TENCENT, "AKIDasr|asrKey", null, "8k_zh"));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.BAIDU, "asr-factory-key-1", URL, "baidu-asr"));
        // 不支持的平台
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTranscriptionModel(
                AiPlatformEnum.OPENAI, "sk", URL, "whisper-1"));
    }

    // ========== 文字识别 ==========

    @Test
    public void testGetOrCreateOcrModel() {
        assertInstanceOf(TongYiOcrModel.class, modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.ALIBABA, "ocr-factory-key-1", null, "qwen-vl-ocr"));
        assertInstanceOf(SiliconFlowOcrModel.class, modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.SILICONFLOW, "ocr-factory-key-1", URL, "deepseek-ai/DeepSeek-OCR"));
        assertInstanceOf(TencentOcrModel.class, modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.TENCENT, "AKIDfactory|factoryKey", null, null));
        assertInstanceOf(BaiduOcrModel.class, modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.BAIDU, "bce-v3/ALTAK-factory/factoryKey", URL, "accurate_basic"));
        assertInstanceOf(VolcEngineOcrModel.class, modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.BYTEDANCE, "AKfactory|SKfactory", null, null));
    }

    @Test
    public void testGetOrCreateOcrModel_cache() {
        // 相同配置复用实例
        OcrModel model = modelFactory.getOrCreateOcrModel(AiPlatformEnum.BAIDU, "factory-id|factory-secret", URL, null);
        assertSame(model, modelFactory.getOrCreateOcrModel(AiPlatformEnum.BAIDU, "factory-id|factory-secret", URL, null));
        // 密钥、地址、模型任一变化，都是新实例，不复用旧凭证
        assertNotSame(model, modelFactory.getOrCreateOcrModel(AiPlatformEnum.BAIDU, "factory-id|factory-secret-2", URL, null));
        assertNotSame(model, modelFactory.getOrCreateOcrModel(AiPlatformEnum.BAIDU, "factory-id|factory-secret", "http://127.0.0.1:10", null));
        assertNotSame(model, modelFactory.getOrCreateOcrModel(AiPlatformEnum.BAIDU, "factory-id|factory-secret", URL, "accurate_basic"));
    }

    @Test
    public void testGetOrCreateOcrModel_unsupported() {
        assertServiceException(() -> modelFactory.getOrCreateOcrModel(AiPlatformEnum.OPENAI, "sk", URL, "gpt-4o"),
                OCR_MODEL_PLATFORM_NOT_SUPPORTED, AiPlatformEnum.OPENAI.getPlatform());
        assertServiceException(() -> modelFactory.getOrCreateOcrModel(AiPlatformEnum.MOONSHOT, "sk", URL, "kimi-latest"),
                OCR_MODEL_PLATFORM_NOT_SUPPORTED, AiPlatformEnum.MOONSHOT.getPlatform());
        // DeepSeek 支持文字识别，但模型标识只能是 purpose
        assertEquals(OcrException.Type.INVALID_CONFIG, assertThrows(OcrException.class,
                () -> modelFactory.getOrCreateOcrModel(AiPlatformEnum.DEEPSEEK, "sk", URL, "deepseek-chat")).getType());
    }

    @Test
    public void testGetOrCreateOcrModel_invalidConfig() {
        // 组合密钥不是两段：不发请求，直接拒绝，且消息不回显密钥
        OcrException ex = assertThrows(OcrException.class, () -> modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.TENCENT, "only-one-secret-part", null, null));
        assertEquals(OcrException.Type.INVALID_CREDENTIAL, ex.getType());
        assertFalse(ex.getMessage().contains("only-one-secret-part"));
        // 非 OCR 模型标识
        ex = assertThrows(OcrException.class, () -> modelFactory.getOrCreateOcrModel(
                AiPlatformEnum.ALIBABA, "ocr-factory-key-2", null, "qwen-plus"));
        assertEquals(OcrException.Type.INVALID_CONFIG, ex.getType());
    }

    // ========== 语音合成 ==========

    @Test
    public void testGetOrCreateTextToSpeechModel() {
        assertInstanceOf(TongYiTextToSpeechModel.class, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.ALIBABA, "speech-factory-key-1", URL, "qwen3-tts-flash"));
        assertInstanceOf(MiniMaxTextToSpeechModel.class, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.MINIMAX, "speech-factory-key-1", URL, "speech-2.8-hd"));
        assertInstanceOf(DouBaoTextToSpeechModel.class, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.BYTEDANCE, "speech-factory-key-1", URL, "seed-tts-2.0"));
        assertInstanceOf(BaiduTextToSpeechModel.class, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.BAIDU, "speech-factory-key-1", URL, "baidu-tts"));
        // 腾讯云：原生为异步任务，由 TencentTextToSpeechModel 统一为“提交并得到音频”
        assertInstanceOf(TencentTextToSpeechModel.class, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.TENCENT, "AKIDspeech|speechKey", null, "tencent-tts"));
        assertInstanceOf(DeepSeekTextToSpeechModel.class, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.DEEPSEEK, "speech-factory-key-1", URL, "deepseek-tts"));

        // 相同配置复用实例；不同模型是不同实例，模型绑定在实例上
        AbstractAiTextToSpeechModel hd = (AbstractAiTextToSpeechModel) modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.MINIMAX, "speech-factory-key-2", URL, "speech-2.8-hd");
        assertSame(hd, modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.MINIMAX, "speech-factory-key-2", URL, "speech-2.8-hd"));
        AiTextToSpeechModel turbo = modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.MINIMAX, "speech-factory-key-2", URL, "speech-2.8-turbo");
        assertNotSame(hd, turbo);
        assertEquals("speech-2.8-hd", hd.getModel());
        assertEquals("speech-2.8-hd", hd.getDefaultOptions().getModel());
        // 请求不能切换已绑定的模型（在发请求前拒绝）
        assertThrows(IllegalArgumentException.class, () -> hd.call(new TextToSpeechPrompt("你好",
                TextToSpeechOptions.builder().model("speech-2.8-turbo").voice("v").build())));
    }

    @Test
    public void testGetOrCreateTextToSpeechModel_unsupported() {
        // 腾讯云的密钥格式不正确：创建时拒绝
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.TENCENT, "bad-key", null, "tencent-tts"));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.OPENAI, "sk", URL, "tts-1"));
        // 不在支持列表的模型
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTextToSpeechModel(
                AiPlatformEnum.ALIBABA, "speech-factory-key-3", URL, "cosyvoice-v2"));
    }

    @Test
    public void testGetOrCreateTencentTtsApi() {
        TencentTtsApi api = modelFactory.getOrCreateTencentTtsApi("AKIDfactory|factoryKey", null);
        assertSame(api, modelFactory.getOrCreateTencentTtsApi("AKIDfactory|factoryKey", null));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateTencentTtsApi("bad-key", null));
    }

    // ========== 绘图 ==========
    // 1. Stability AI 的模型拼接在请求路径中，需要使用模型自身的标识创建客户端
    // 2. 豆包 Seedream 直接使用官方 ArkService：按 API 密钥、URL 复用，自定义 URL 生效

    @Test
    public void testGetOrCreateImageModel_stabilityModelInPath() {
        // 准备参数：同一个 API 密钥、URL，两个不同的模型
        String url = baseUrl + "/v1";
        ImageModel modelA = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url, "model-a");
        ImageModel modelB = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url, "model-b");

        // 调用
        modelA.call(new ImagePrompt("一只猫", StabilityAiImageOptions.builder().model("model-a").build()));
        modelB.call(new ImagePrompt("一只狗", StabilityAiImageOptions.builder().model("model-b").build()));
        // 断言：各自使用自己的模型拼接请求路径，不会串用
        assertEquals(ImmutableList.of("/v1/generation/model-a/text-to-image", "/v1/generation/model-b/text-to-image"),
                paths());
    }

    @Test
    public void testGetOrCreateImageModel_stabilityBlankModel() {
        // 准备参数：未配置模型
        String url = baseUrl + "/v1";
        ImageModel imageModel = modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, "sk-test", url, null);

        // 调用
        imageModel.call(new ImagePrompt("一只猫", StabilityAiImageOptions.builder().build()));
        // 断言：使用默认模型
        assertEquals(ImmutableList.of("/v1/generation/" + StabilityAiApi.DEFAULT_IMAGE_MODEL + "/text-to-image"), paths());
    }

    @Test
    public void testGetOrCreateArkService() {
        // 准备参数
        String url = baseUrl + "/api/v3";

        // 调用：相同的 API 密钥、URL，复用同一个客户端；不同的 API 密钥，不复用
        ArkService arkService = modelFactory.getOrCreateArkService("sk-ark-test", url);
        assertSame(arkService, modelFactory.getOrCreateArkService("sk-ark-test", url));
        assertNotSame(arkService, modelFactory.getOrCreateArkService("sk-ark-other", url));
        AiImageDO image = new AiImageDO().setModel("doubao-seedream-5-0-flash-260915").setPrompt("一只猫")
                .setInputImages(ImmutableList.of(new AiImageDO.InputImage(AiImageInputRoleEnum.REFERENCE.getRole(), "https://file/1.png")))
                .setSeedreamOptions(new AiImageDO.SeedreamOptions().setSize("2K").setWatermark(false));
        ImagesResponse response = arkService.generateImages(AiImageUtils.buildSeedreamRequest(image));
        // 断言：请求自定义 URL 的路径，并解析返回
        assertEquals(ImmutableList.of("/api/v3/images/generations"), paths());
        assertTrue(requests.get(0).body().contains("\"model\":\"doubao-seedream-5-0-flash-260915\""));
        assertTrue(requests.get(0).body().contains("\"size\":\"2K\""));
        assertTrue(requests.get(0).body().contains("\"image\":[\"https://file/1.png\"]"));
        assertTrue(requests.get(0).body().contains("\"response_format\":\"url\""));
        assertTrue(requests.get(0).body().contains("\"watermark\":false"));
        assertTrue(requests.get(0).body().contains("\"optimize_prompt_options\":{\"mode\":\"standard\"}"));
        // 断言：不传组图参数（Seedream 5.0 flash 不支持，传了会 400）
        assertFalse(requests.get(0).body().contains("sequential_image_generation"));
        assertEquals("https://files.example.invalid/output.png", response.getData().get(0).getUrl());
        assertEquals("2048x2048", response.getData().get(0).getSize());
    }

    // ========== DeepSeek 对话 ==========
    // Spring AI 真实的 DeepSeekApi / DeepSeekChatModel：校验请求不压缩的响应

    @Test
    public void testDeepSeekCall_identity() {
        // 准备参数
        DeepSeekChatModel model = buildDeepSeekModel(AiModelFactoryImpl.buildDeepSeekApiBuilder("test-key")
                .baseUrl(baseUrl).build());

        // 调用
        ChatResponse response = model.call(new Prompt(new UserMessage("你好")));
        // 断言：请求不压缩的响应，完整解析
        assertEquals("ok", response.getResult().getOutput().getText());
        assertEquals(ImmutableList.of("identity"), acceptEncodings());
    }

    @Test
    public void testDeepSeekCall_identityWithReasoning() {
        // 准备参数：思考参数在本次请求的 extraBody 中，供应商 Header、Accept-Encoding: identity 不受影响
        DeepSeekChatModel model = buildDeepSeekModel(AiModelFactoryImpl.buildDeepSeekApiBuilder("test-key",
                ImmutableMap.of("X-Provider", "provider")).baseUrl(baseUrl).build());
        Map<String, Object> enabled = ImmutableMap.of("thinking", ImmutableMap.of("type", "enabled"));

        // 调用
        ChatResponse response = model.call(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(
                AiPlatformEnum.DEEPSEEK, "deepseek-chat", 0.7, 1024, null, null, false, enabled)));
        // 断言
        assertEquals("ok", response.getResult().getOutput().getText());
        assertEquals(ImmutableList.of("identity"), acceptEncodings());
        assertEquals("Bearer test-key", requests.get(0).authorization());
        assertEquals("provider", requests.get(0).provider());
        assertEquals("enabled", requests.get(0).json().at("/thinking/type").asText());
    }

    @Test
    public void testDeepSeekApiBuilder_headers() {
        // 准备参数：自定义 Header 不能覆盖 Accept-Encoding: identity
        Map<String, String> customHeaders = new LinkedHashMap<>();
        customHeaders.put("X-Provider", "provider");
        customHeaders.put("Accept-Encoding", "gzip");
        DeepSeekChatModel model = DeepSeekChatModel.builder()
                .deepSeekApi(AiModelFactoryImpl.buildDeepSeekApiBuilder("test-key", customHeaders)
                        .baseUrl(baseUrl).build())
                .options(DeepSeekChatOptions.builder().model("deepseek-chat").build())
                .toolCallingManager(DefaultToolCallingManager.builder().build())
                .retryTemplate(new RetryTemplate(org.springframework.core.retry.RetryPolicy.builder().maxRetries(0).build()))
                .build();

        // 调用
        ChatResponse response = model.call(new Prompt(new UserMessage("你好")));
        // 断言
        assertEquals("ok", response.getResult().getOutput().getText());
        assertEquals(1, requests.size());
        assertEquals("Bearer test-key", requests.get(0).authorization());
        assertEquals("provider", requests.get(0).provider());
        assertEquals("identity", requests.get(0).acceptEncoding());
    }

    // ========== OpenAI 对话 ==========
    // OpenAI 官方 SDK 的请求路径为 baseUrl + /chat/completions：已配置的 url 不含 /v1 时补上，含 /v1 时不重复补

    @Test
    public void testOpenAiCall_baseUrl() {
        for (String url : new String[]{baseUrl, baseUrl + "/", baseUrl + "/v1", baseUrl + "/v1/"}) {
            // 准备参数
            requests.clear();
            ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-openai-key", url);

            // 调用
            ChatResponse response = model.call(new Prompt(new UserMessage("你好")));
            // 断言
            assertEquals("ok", response.getResult().getOutput().getText(), url);
            assertEquals(ImmutableList.of("/v1/chat/completions"), paths(), url);
        }
    }

    @Test
    public void testOpenAiChat_headersAndSession() {
        // 准备参数
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl,
                headers(), 42L);

        // 调用：同步、流式
        ChatResponse response = model.call(new Prompt(new UserMessage("你好")));
        String streamText = model.stream(new Prompt(new UserMessage("你好")))
                .map(chunk -> chunk.getResult() == null || chunk.getResult().getOutput().getText() == null
                        ? "" : chunk.getResult().getOutput().getText())
                .collectList().block().stream().reduce("", String::concat);
        // 断言：两种请求都带上供应商 Header，{session} 替换为会话编号
        assertEquals("ok", response.getResult().getOutput().getText());
        assertEquals("ok", streamText);
        assertEquals(2, requests.size());
        for (Request request : requests) {
            assertEquals("/v1/chat/completions", request.path());
            assertEquals("Bearer test-key", request.authorization());
            assertEquals("provider", request.provider());
            assertEquals("42", request.session());
        }
    }

    @Test
    public void testOpenAiChat_noSessionSkipsSessionHeader() {
        // 准备参数：没有会话编号（例如说写作、思维导图），带 {session} 的 Header 不发出
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl,
                headers(), null);

        // 调用
        model.call(new Prompt(new UserMessage("你好")));
        // 断言
        assertEquals(1, requests.size());
        assertEquals("provider", requests.get(0).provider());
        assertNull(requests.get(0).session());
    }

    @Test
    public void testOpenAiChat_blankApiKey_noAuthorization() {
        for (String apiKey : new String[]{null, "", "  "}) {
            // 准备参数：密钥为空时不鉴权，不回退 OPENAI_API_KEY 环境变量
            requests.clear();
            ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, apiKey, baseUrl,
                    headers(), 1L);

            // 调用
            model.call(new Prompt(new UserMessage("你好")));
            // 断言：不用 assertNull，避免失败信息输出密钥
            assertEquals(1, requests.size());
            assertTrue(requests.get(0).authorization() == null, "请求不应携带 Authorization");
            assertEquals("provider", requests.get(0).provider());
        }
        // 无 Header 时同样不鉴权
        requests.clear();
        modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "", baseUrl)
                .call(new Prompt(new UserMessage("你好")));
        assertTrue(requests.get(0).authorization() == null, "请求不应携带 Authorization");
    }

    // ========== OpenAI 温度 ==========
    // 官方端点按型号及推理强度去掉 temperature；本机服务模拟官方端点，断言实际出站 JSON

    @Test
    public void testOpenAiOfficialChat_temperatureByModelAndEffort() throws IOException {
        // 准备参数：与 buildOpenAiChatModel 一致，官方端点标记为 true，请求发到本机服务
        ChatModel model = new OpenAiDelegateChatModel(OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder().baseUrl(baseUrl + "/v1").apiKey("test-key").build())
                .toolCallingManager(DefaultToolCallingManager.builder().build())
                .build(), true);
        // 型号、推理强度（null 表示未配置思考）、是否发送 temperature
        Object[][] cases = {
                {"gpt-6.2-astra", null, false}, {"gpt-6.2-astra", "low", false}, {"gpt-6.2-astra", "xhigh", false},
                {"gpt-6.2-sol", null, false}, {"gpt-6.2-sol", "medium", false}, {"GPT-6.2-Sol-2026-11-20", null, false},
                {"gpt-6-astra", "low", false}, {"gpt-6.1-sol", null, false}, {"gpt-5-mini", null, false},
                {"gpt-6.1-terra", null, false}, {"gpt-6.1-terra", "medium", false}, {"gpt-6.1-terra", "none", true},
                {"gpt-5.4", null, true}, {"gpt-5.4", "none", true}, {"gpt-5.4", "high", false},
                {"gpt-4.1", null, true}, {"gpt-6.2-astra-proxy", null, true},
        };
        for (Object[] item : cases) {
            String modelName = (String) item[0];
            String effort = (String) item[1];
            boolean expectTemperature = (Boolean) item[2];
            String message = modelName + " / " + effort;
            Map<String, Object> reasoningOptions = effort == null ? null : ImmutableMap.of("reasoning_effort", effort);
            requests.clear();

            // 调用：同步、流式，温度均为模型配置的 0.7
            model.call(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                    modelName, 0.7, 100, null, null, false, reasoningOptions)));
            model.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                    modelName, 0.7, 100, null, null, false, reasoningOptions))).collectList().block();
            // 断言：两次请求的 temperature 一致；其它参数原样发送
            assertEquals(2, requests.size(), message);
            for (Request request : requests) {
                JsonNode body = MAPPER.readTree(request.body());
                assertEquals(modelName, body.path("model").asText(), message);
                assertEquals(expectTemperature, body.has("temperature"), message + " " + request.body());
                if (expectTemperature) {
                    assertEquals(0.7, body.get("temperature").asDouble(), message);
                }
                assertEquals(100, body.path("max_tokens").asInt(), message);
                if (effort == null) {
                    assertFalse(body.has("reasoning_effort"), message);
                } else {
                    assertEquals(effort, body.path("reasoning_effort").asText(), message);
                }
            }
        }
    }

    @Test
    public void testOpenAiProxyAndAzureChat_keepTemperature() throws IOException {
        // 准备参数：厂商代理地址（非官方端点）保持原有温度行为；Azure 部署名为已知推理模型 ID 时按 Azure 语义不发送温度
        ChatModel proxy = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl);
        ChatModel azure = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", baseUrl);

        // 调用：同步、流式
        proxy.call(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-6.2-astra", 0.7, 100)));
        proxy.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-6.2-astra", 0.7, 100))).collectList().block();
        azure.call(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                "gpt-6.2-astra", 0.7, 100)));
        azure.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                "gpt-6.2-astra", 0.7, 100))).collectList().block();
        // 断言：中转的两次请求发送 temperature；Azure 的两次请求不发送 temperature，最大输出为 max_completion_tokens
        assertEquals(4, requests.size());
        for (Request request : requests.subList(0, 2)) {
            assertEquals("/v1/chat/completions", request.path());
            assertEquals(0.7, MAPPER.readTree(request.body()).path("temperature").asDouble(), request.body());
        }
        for (Request request : requests.subList(2, 4)) {
            JsonNode body = MAPPER.readTree(request.body());
            assertFalse(body.has("temperature"), request.body());
            assertEquals(100, body.path("max_completion_tokens").asInt(), request.body());
        }
    }

    @Test
    public void testOpenAiOfficialEndpoint() {
        assertTrue(OpenAiDelegateChatModel.isOfficialEndpoint(null));
        assertTrue(OpenAiDelegateChatModel.isOfficialEndpoint("https://api.openai.com/v1"));
        assertTrue(OpenAiDelegateChatModel.isOfficialEndpoint("https://API.OpenAI.com"));
        assertTrue(OpenAiDelegateChatModel.isOfficialEndpoint("https://eu.api.openai.com/v1"));
        assertFalse(OpenAiDelegateChatModel.isOfficialEndpoint("https://api.openai.com.example.com/v1"));
        assertFalse(OpenAiDelegateChatModel.isOfficialEndpoint("https://proxyapi.openai.com.cn/v1"));
        assertFalse(OpenAiDelegateChatModel.isOfficialEndpoint("https://openrouter.ai/api/v1"));
        assertFalse(OpenAiDelegateChatModel.isOfficialEndpoint(baseUrl + "/v1"));
    }

    // ========== OpenAI Responses ==========
    // 官方端点走 Responses API；中转、Azure 根地址保持 Chat Completions。本机服务模拟 Responses SSE，经 SDK 真实编解码

    @Test
    public void testOpenAiChat_responsesRoute() {
        // 官方默认地址、api.openai.com、数据驻留子域名：Responses；有无 Header 一致
        for (String url : new String[]{null, "", "https://api.openai.com", "https://api.openai.com/v1",
                "https://eu.api.openai.com/v1"}) {
            assertInstanceOf(OpenAiResponsesDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", url), url);
            assertInstanceOf(OpenAiResponsesDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", url, headers(), 1L), url);
        }
        // 中转（本机、第三方）：Chat Completions
        for (String url : new String[]{baseUrl, "https://openrouter.ai/api/v1", "https://api.openai.com.example.com/v1"}) {
            assertInstanceOf(OpenAiDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", url), url);
            assertInstanceOf(OpenAiDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", url, headers(), 1L), url);
        }
        // Azure 根地址不受影响
        assertFalse(modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", baseUrl)
                instanceof OpenAiResponsesDelegateChatModel);
    }

    @Test
    public void testOpenAiResponses_streamReasoningSummaryAndUsage() throws IOException {
        // 准备参数：与官方端点同一构建方法，请求发到本机服务；推理模型 + 思考强度
        scriptedResponses = ImmutableList.of(OpenAiResponsesSseFixture.response("resp_1", "gpt-5.4")
                .reasoning("rs_1", "ENC_REASONING_1", "先想", "一想")
                .text("msg_1", "你", "好")
                .completed(20, 8, 30, 12));
        ChatModel model = AiModelFactoryImpl.buildOpenAiResponsesChatModel("test-key", baseUrl + "/v1",
                ImmutableMap.of("X-Provider", "provider"));

        // 调用：流式，温度为模型配置的 0.7
        List<ChatResponse> chunks = model.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(
                AiPlatformEnum.OPENAI, "gpt-5.4", 0.7, 100, null, null, false,
                ImmutableMap.of("reasoning_effort", "high")))).collectList().block();
        // 断言：请求路径、鉴权、Header
        assertEquals(ImmutableList.of("/v1/responses"), paths());
        assertEquals("Bearer test-key", requests.get(0).authorization());
        assertEquals("provider", requests.get(0).provider());
        // 断言：请求体。推理模型 + 思考时不发 temperature；最大输出、思考强度、可展示的摘要、不存储、回传加密 reasoning
        JsonNode body = MAPPER.readTree(requests.get(0).body());
        assertEquals("gpt-5.4", body.path("model").asText());
        assertFalse(body.has("temperature"), body.toString());
        assertEquals(100, body.path("max_output_tokens").asInt());
        assertEquals("high", body.path("reasoning").path("effort").asText());
        assertEquals("auto", body.path("reasoning").path("summary").asText());
        assertFalse(body.path("store").asBoolean(true));
        assertTrue(body.path("stream").asBoolean());
        assertTrue(body.path("include").toString().contains("reasoning.encrypted_content"), body.toString());
        // 断言：思考只展示摘要，按增量各一次，output_item.done 的完整项不重复；不含密文
        StringBuilder reasoning = new StringBuilder();
        StringBuilder text = new StringBuilder();
        ChatResponse last = null;
        for (ChatResponse chunk : chunks) {
            reasoning.append(StrUtil.nullToEmpty(AiChatUtils.getChatResponseReasoningContent(chunk)));
            if (chunk.getResult() != null) {
                text.append(StrUtil.nullToEmpty(chunk.getResult().getOutput().getText()));
            }
            if (AiUsageUtils.isUsagePresent(chunk.getMetadata().getUsage())) {
                last = chunk;
            }
        }
        assertEquals("先想一想", reasoning.toString());
        assertEquals("你好", text.toString());
        // 断言：用量，含 Responses 的缓存读取
        AiUsageUtils.UsageSnapshot usage = AiUsageUtils.extractUsage(last, AiPlatformEnum.OPENAI.getPlatform());
        assertEquals(20L, usage.getInputTokens());
        assertEquals(30L, usage.getOutputTokens());
        assertEquals(8L, usage.getCacheReadInputTokens());

        // 经 ChatClient 调用（会话、工具循环的路径）：以模型默认选项为底合并后，思考强度、摘要、最大输出与温度适配仍然生效
        requests.clear();
        scriptedResponses = ImmutableList.of(OpenAiResponsesSseFixture.response("resp_2", "gpt-5.4")
                .text("msg_2", "ok").completed(1, 0, 1, 0));
        ChatClient.create(model).prompt(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(
                AiPlatformEnum.OPENAI, "gpt-5.4", 0.7, 100, null, null, false,
                ImmutableMap.of("reasoning_effort", "high")))).stream().chatResponse().collectList().block();
        JsonNode clientBody = MAPPER.readTree(requests.get(0).body());
        assertEquals("/v1/responses", requests.get(0).path());
        assertEquals("gpt-5.4", clientBody.path("model").asText());
        assertFalse(clientBody.has("temperature"), clientBody.toString());
        assertEquals(100, clientBody.path("max_output_tokens").asInt());
        assertEquals("high", clientBody.path("reasoning").path("effort").asText());
        assertEquals("auto", clientBody.path("reasoning").path("summary").asText());
        assertEquals("provider", requests.get(0).provider());
    }

    @Test
    public void testOpenAiResponses_nonReasoningModelKeepsTemperature() throws IOException {
        // 准备参数：非推理模型、未配置思考
        scriptedResponses = ImmutableList.of(OpenAiResponsesSseFixture.response("resp_1", "gpt-4.1")
                .text("msg_1", "ok").completed(1, 0, 1, 0));
        ChatModel model = AiModelFactoryImpl.buildOpenAiResponsesChatModel("test-key", baseUrl + "/v1", null);

        // 调用
        model.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.OPENAI,
                "gpt-4.1", 0.7, 100))).collectList().block();
        // 断言：保留 temperature，不发 reasoning
        JsonNode body = MAPPER.readTree(requests.get(0).body());
        assertEquals("/v1/responses", requests.get(0).path());
        assertEquals(0.7, body.path("temperature").asDouble(), body.toString());
        assertEquals(100, body.path("max_output_tokens").asInt());
        assertFalse(body.has("reasoning"), body.toString());
    }

    @Test
    public void testOpenAiResponses_extraBodyKeepsStateless() throws IOException {
        // 准备参数：extraBody 带有状态调用的字段与普通字段
        scriptedResponses = ImmutableList.of(OpenAiResponsesSseFixture.response("resp_1", "gpt-4.1")
                .text("msg_1", "ok").completed(1, 0, 1, 0));
        ChatModel model = AiModelFactoryImpl.buildOpenAiResponsesChatModel("test-key", baseUrl + "/v1", null);
        Map<String, Object> extraBody = new LinkedHashMap<>();
        extraBody.put("store", true);
        extraBody.put("previous_response_id", "resp_old");
        extraBody.put("include", ImmutableList.of());
        extraBody.put("safety_identifier", "user-1");

        // 调用
        model.stream(new Prompt(new UserMessage("你好"), OpenAiChatOptions.builder().model("gpt-4.1")
                .extraBody(extraBody).build())).collectList().block();
        // 断言：仍不存储、回传加密 reasoning，不带上一次响应；普通字段原样带上
        JsonNode body = MAPPER.readTree(requests.get(0).body());
        assertFalse(body.path("store").asBoolean(true), body.toString());
        assertFalse(body.has("previous_response_id"), body.toString());
        assertTrue(body.path("include").toString().contains("reasoning.encrypted_content"), body.toString());
        assertEquals("user-1", body.path("safety_identifier").asText(), body.toString());
    }

    @Test
    public void testOpenAiResponses_defaultOptions() throws IOException {
        // 准备参数：业务默认选项（例如 spring.ai.openai 配置的默认模型、采样、最大输出）
        scriptedResponses = ImmutableList.of(OpenAiResponsesSseFixture.response("resp_1", "gpt-4.1-mini").text("msg_1", "ok").completed(1, 0, 1, 0),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-4.1").text("msg_2", "ok").completed(1, 0, 1, 0));
        ChatModel model = AiModelFactoryImpl.buildOpenAiResponsesChatModel("test-key", baseUrl + "/v1", null,
                OpenAiChatOptions.builder().model("gpt-4.1-mini").temperature(0.3).maxTokens(50).build());

        // 调用：不带选项；只指定型号
        model.stream(new Prompt(new UserMessage("你好"))).collectList().block();
        model.stream(new Prompt(new UserMessage("你好"), OpenAiChatOptions.builder().model("gpt-4.1").build()))
                .collectList().block();
        // 断言：不带选项时用默认模型；指定型号时只换型号，采样与最大输出保留
        JsonNode first = MAPPER.readTree(requests.get(0).body());
        assertEquals("gpt-4.1-mini", first.path("model").asText(), first.toString());
        assertEquals(0.3, first.path("temperature").asDouble(), first.toString());
        assertEquals(50, first.path("max_output_tokens").asInt(), first.toString());
        JsonNode second = MAPPER.readTree(requests.get(1).body());
        assertEquals("gpt-4.1", second.path("model").asText(), second.toString());
        assertEquals(0.3, second.path("temperature").asDouble(), second.toString());
        assertEquals(50, second.path("max_output_tokens").asInt(), second.toString());
    }

    @Test
    public void testGetDefaultChatModel_openAiRoute() {
        // 官方端点（未配置地址时 SDK 使用官方地址）：Responses；中转：Chat Completions
        springUtil.when(() -> SpringUtil.getBean(OpenAiChatModel.class)).thenReturn(OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder().apiKey("test-key").model("gpt-4.1-mini").temperature(0.3).build())
                .toolCallingManager(DefaultToolCallingManager.builder().build()).build());
        ChatModel official = modelFactory.getDefaultChatModel(AiPlatformEnum.OPENAI);
        assertInstanceOf(OpenAiResponsesDelegateChatModel.class, official);
        // 配置的默认模型、采样作为业务默认选项保留
        assertEquals("gpt-4.1-mini", official.getOptions().getModel());
        assertEquals(0.3, official.getOptions().getTemperature());
        springUtil.when(() -> SpringUtil.getBean(OpenAiChatModel.class)).thenReturn(OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder().baseUrl(baseUrl + "/v1").apiKey("test-key").build())
                .toolCallingManager(DefaultToolCallingManager.builder().build()).build());
        assertInstanceOf(OpenAiDelegateChatModel.class, modelFactory.getDefaultChatModel(AiPlatformEnum.OPENAI));
    }

    // ========== OpenAI 向量 ==========

    @Test
    public void testOpenAiEmbedding_headers() {
        // 准备参数
        EmbeddingModel model = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "test-key",
                baseUrl + "/proxy/v1", headers(), "test-model");

        // 调用
        float[] result = model.embed("文档内容");
        // 断言：向量化不属于会话，不发出带 {session} 的 Header
        assertArrayEquals(new float[]{0.1F, 0.2F}, result);
        assertEquals(1, requests.size());
        assertEquals("/proxy/v1/embeddings", requests.get(0).path());
        assertEquals("Bearer test-key", requests.get(0).authorization());
        assertEquals("provider", requests.get(0).provider());
        assertNull(requests.get(0).session());
    }

    @Test
    public void testOpenAiEmbedding_blankApiKey_noAuthorization() {
        // 调用
        modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, null, baseUrl, headers(), "test-model")
                .embed("文档内容");
        // 断言
        assertEquals(1, requests.size());
        assertTrue(requests.get(0).authorization() == null, "请求不应携带 Authorization");
    }

    // ========== 微软 Azure OpenAI ==========
    // 基于 OpenAI 官方 SDK 的 Azure 模式：url 为 endpoint，密钥放在 api-key Header，模型为部署名

    @Test
    public void testAzureChat_request() {
        // 准备参数
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", baseUrl);

        // 调用
        ChatResponse response = model.call(new Prompt(new UserMessage("你好"),
                OpenAiChatOptions.builder().model("gpt-4o-deploy").build()));
        // 断言：Azure 的部署路径、api-version、api-key 鉴权，不发 Authorization
        assertEquals("ok", response.getResult().getOutput().getText());
        assertEquals(1, requests.size());
        assertEquals("/openai/deployments/gpt-4o-deploy/chat/completions", requests.get(0).path());
        assertTrue(requests.get(0).query().startsWith("api-version="), requests.get(0).query());
        assertEquals("azure-key", requests.get(0).apiKey());
        assertNull(requests.get(0).authorization());
    }

    @Test
    public void testAzureEmbedding_request() {
        // 准备参数
        EmbeddingModel model = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, "azure-key", baseUrl,
                null, "embedding-deploy");

        // 调用
        float[] result = model.embed("文档内容");
        // 断言
        assertArrayEquals(new float[]{0.1F, 0.2F}, result);
        // 断言：模型作为部署名拼接在路径中
        assertEquals(1, requests.size());
        assertEquals("/openai/deployments/embedding-deploy/embeddings", requests.get(0).path());
        assertTrue(requests.get(0).query().startsWith("api-version="), requests.get(0).query());
        assertEquals("azure-key", requests.get(0).apiKey());
        assertNull(requests.get(0).authorization());
    }

    // ========== 微软 Azure OpenAI Responses ==========
    // 接口地址为 v1（/openai/v1，可带末尾斜杠）时走 Responses API；根地址等其它地址保持 Chat Completions

    @Test
    public void testAzureChat_responsesRoute() {
        // v1 接口地址：Responses；有无 Header 一致
        for (String url : new String[]{baseUrl + "/openai/v1", baseUrl + "/openai/v1/",
                "https://res.openai.azure.com/openai/v1", " https://res.cognitiveservices.azure.com/openai/v1/ ",
                "https://gateway.example.com/azure/openai/v1"}) {
            assertTrue(AiModelFactoryImpl.isAzureOpenAiV1Endpoint(url), url);
            assertInstanceOf(OpenAiResponsesDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", url), url);
            assertInstanceOf(OpenAiResponsesDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", url, headers(), 1L), url);
        }
        // 根地址、旧版部署路径、带 api-version 的地址、其它路径：Chat Completions
        for (String url : new String[]{baseUrl, baseUrl + "/", "https://res.openai.azure.com",
                "https://res.openai.azure.com/openai", "https://res.openai.azure.com/openai/deployments/gpt-4o",
                "https://res.openai.azure.com/openai/v1?api-version=preview", "https://res.openai.azure.com/openai/v1/responses",
                "https://res.openai.azure.com/openai/v10", null, ""}) {
            assertFalse(AiModelFactoryImpl.isAzureOpenAiV1Endpoint(url), url);
        }
        for (String url : new String[]{baseUrl, "https://res.openai.azure.com", "https://res.openai.azure.com/openai/v1?api-version=preview"}) {
            assertInstanceOf(OpenAiDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", url), url);
            assertInstanceOf(OpenAiDelegateChatModel.class,
                    modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", url, headers(), 1L), url);
        }
    }

    @Test
    public void testAzureResponses_streamRequest() throws IOException {
        // 准备参数：v1 接口地址（带末尾斜杠）+ 供应商 Header；部署名为已知推理模型 ID，配置了思考强度
        scriptedResponses = ImmutableList.of(OpenAiResponsesSseFixture.response("resp_1", "gpt-5.4")
                .reasoning("rs_1", "ENC_AZURE_1", "先想", "一想")
                .text("msg_1", "你", "好")
                .completed(20, 8, 30, 12));
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", baseUrl + "/openai/v1/",
                headers(), 7L);

        // 调用：流式，温度为模型配置的 0.7
        List<ChatResponse> chunks = model.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(
                AiPlatformEnum.AZURE, "gpt-5.4", 0.7, 100, null, null, false,
                ImmutableMap.of("reasoning_effort", "high")))).collectList().block();
        // 断言：请求路径为 v1 的 responses，不带 api-version；密钥放在 api-key Header，不发 Authorization；供应商 Header 原样带上
        assertEquals(ImmutableList.of("/openai/v1/responses"), paths());
        assertNull(requests.get(0).query(), requests.get(0).query());
        assertEquals("azure-key", requests.get(0).apiKey());
        assertNull(requests.get(0).authorization());
        assertEquals("provider", requests.get(0).provider());
        assertEquals("7", requests.get(0).session());
        // 断言：请求体。model 为部署名；推理模型不发 temperature，最大输出为 max_output_tokens；思考强度、可展示的摘要、不存储、回传加密 reasoning
        JsonNode body = MAPPER.readTree(requests.get(0).body());
        assertEquals("gpt-5.4", body.path("model").asText());
        assertFalse(body.has("temperature"), body.toString());
        assertFalse(body.has("max_completion_tokens"), body.toString());
        assertEquals(100, body.path("max_output_tokens").asInt());
        assertEquals("high", body.path("reasoning").path("effort").asText());
        assertEquals("auto", body.path("reasoning").path("summary").asText());
        assertFalse(body.path("store").asBoolean(true));
        assertTrue(body.path("include").toString().contains("reasoning.encrypted_content"), body.toString());
        // 断言：思考只展示摘要、正文、用量（含缓存读取）；不含密文
        StringBuilder reasoning = new StringBuilder();
        StringBuilder text = new StringBuilder();
        ChatResponse last = null;
        for (ChatResponse chunk : chunks) {
            reasoning.append(StrUtil.nullToEmpty(AiChatUtils.getChatResponseReasoningContent(chunk)));
            if (chunk.getResult() != null) {
                text.append(StrUtil.nullToEmpty(chunk.getResult().getOutput().getText()));
            }
            if (AiUsageUtils.isUsagePresent(chunk.getMetadata().getUsage())) {
                last = chunk;
            }
        }
        assertEquals("先想一想", reasoning.toString());
        assertFalse(reasoning.toString().contains("ENC_AZURE_1"));
        assertEquals("你好", text.toString());
        AiUsageUtils.UsageSnapshot usage = AiUsageUtils.extractUsage(last, AiPlatformEnum.AZURE.getPlatform());
        assertEquals(20L, usage.getInputTokens());
        assertEquals(30L, usage.getOutputTokens());
        assertEquals(8L, usage.getCacheReadInputTokens());
    }

    @Test
    public void testAzureResponses_temperatureMapping() throws IOException {
        // 准备参数：三个部署名，都未配置思考
        scriptedResponses = ImmutableList.of(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-6-astra").text("msg_1", "ok").completed(1, 0, 1, 0),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-5.4").text("msg_2", "ok").completed(1, 0, 1, 0),
                OpenAiResponsesSseFixture.response("resp_3", "my-chat").text("msg_3", "ok").completed(1, 0, 1, 0));
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", baseUrl + "/openai/v1");

        // 调用
        for (String deployment : new String[]{"gpt-6-astra", "gpt-5.4", "my-chat"}) {
            model.stream(new Prompt(new UserMessage("你好"), AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE,
                    deployment, 0.7, 100))).collectList().block();
        }
        // 断言：Azure 文档允许温度的推理模型（gpt-6-astra）发送温度，并请求推理摘要
        JsonNode astra = MAPPER.readTree(requests.get(0).body());
        assertEquals("gpt-6-astra", astra.path("model").asText());
        assertEquals(0.7, astra.path("temperature").asDouble(), astra.toString());
        assertEquals(100, astra.path("max_output_tokens").asInt(), astra.toString());
        assertEquals("auto", astra.path("reasoning").path("summary").asText(), astra.toString());
        // 断言：其它已知推理模型不发温度，请求推理摘要
        JsonNode reasoningModel = MAPPER.readTree(requests.get(1).body());
        assertFalse(reasoningModel.has("temperature"), reasoningModel.toString());
        assertEquals(100, reasoningModel.path("max_output_tokens").asInt(), reasoningModel.toString());
        assertEquals("auto", reasoningModel.path("reasoning").path("summary").asText(), reasoningModel.toString());
        // 断言：自定义部署名（无法判断真实型号）按普通对话：发送温度，不发 reasoning
        JsonNode alias = MAPPER.readTree(requests.get(2).body());
        assertEquals("my-chat", alias.path("model").asText());
        assertEquals(0.7, alias.path("temperature").asDouble(), alias.toString());
        assertEquals(100, alias.path("max_output_tokens").asInt(), alias.toString());
        assertFalse(alias.has("reasoning"), alias.toString());
        for (Request request : requests) {
            assertEquals("/openai/v1/responses", request.path());
            assertFalse(MAPPER.readTree(request.body()).path("store").asBoolean(true));
        }
    }

    @Test
    public void testAzureResponses_toolRoundReplay() throws IOException {
        // 准备参数：第一轮 reasoning + 工具调用，第二轮回答；经 ChatClient 的工具循环（会话运行时的路径）
        scriptedResponses = ImmutableList.of(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-5.4")
                        .reasoning("rs_1", "ENC_AZURE_TOOL", "查天气")
                        .functionCall("fc_1", "call_azure_1", "probe_tool", "\"上海\"")
                        .completed(10, 0, 5, 3),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-5.4")
                        .text("msg_2", "上海晴").completed(20, 0, 4, 0));
        AtomicInteger toolCalls = new AtomicInteger();
        ToolCallback tool = FunctionToolCallback.builder("probe_tool", (String value) -> {
            toolCalls.incrementAndGet();
            return "tool:" + value;
        }).inputType(String.class).description("探针工具").build();
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, "azure-key", baseUrl + "/openai/v1");

        // 调用
        List<ChatResponse> chunks = ChatClient.create(model).prompt(new Prompt(new UserMessage("上海天气"),
                AiChatUtils.buildChatOptions(AiPlatformEnum.AZURE, "gpt-5.4", null, 100, ImmutableList.of(tool), null, false,
                        ImmutableMap.of("reasoning_effort", "low")))).stream().chatResponse().collectList().block();
        // 断言：工具执行一次，两轮都发到 v1 的 responses
        assertEquals(1, toolCalls.get());
        assertEquals(ImmutableList.of("/openai/v1/responses", "/openai/v1/responses"), paths());
        JsonNode first = MAPPER.readTree(requests.get(0).body());
        assertEquals("probe_tool", first.path("tools").path(0).path("name").asText(), first.toString());
        assertEquals("low", first.path("reasoning").path("effort").asText());
        // 断言：第二轮无状态回放 reasoning 加密内容、同一 call_id 的调用与结果
        JsonNode second = MAPPER.readTree(requests.get(1).body());
        assertFalse(second.has("previous_response_id"), second.toString());
        String input = second.path("input").toString();
        assertTrue(input.contains("ENC_AZURE_TOOL"), input);
        assertTrue(input.contains("\"function_call\""), input);
        assertTrue(input.contains("\"function_call_output\""), input);
        assertEquals(2, input.split("call_azure_1", -1).length - 1, input);
        assertTrue(input.contains("tool:上海"), input);
        // 断言：最终回答
        StringBuilder text = new StringBuilder();
        chunks.forEach(chunk -> {
            if (chunk.getResult() != null) {
                text.append(StrUtil.nullToEmpty(chunk.getResult().getOutput().getText()));
            }
        });
        assertEquals("上海晴", text.toString());
    }

    @Test
    public void testGetDefaultChatModel_azureRoute() {
        // spring.ai.azure.openai.endpoint 为 v1 接口地址：Responses；根地址：Chat Completions
        springUtil.when(() -> SpringUtil.getProperty("spring.ai.azure.openai.api-key")).thenReturn("azure-key");
        springUtil.when(() -> SpringUtil.getProperty("spring.ai.azure.openai.endpoint")).thenReturn(baseUrl + "/openai/v1");
        assertInstanceOf(OpenAiResponsesDelegateChatModel.class, modelFactory.getDefaultChatModel(AiPlatformEnum.AZURE));
        springUtil.when(() -> SpringUtil.getProperty("spring.ai.azure.openai.endpoint")).thenReturn(baseUrl);
        assertInstanceOf(OpenAiDelegateChatModel.class, modelFactory.getDefaultChatModel(AiPlatformEnum.AZURE));
    }

    // ========== OpenAI 流式对话 ==========

    @ParameterizedTest
    @ValueSource(strings = {"", "/v1/", "/proxy/v1"})
    public void testStream_endpointAndReasoningDeltas(String prefix) {
        // 准备参数
        scriptedResponses = ImmutableList.of(reasoningStream());
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl + prefix);

        // 调用
        List<ChatResponse> chunks = model.stream(new Prompt(new UserMessage("当前消息"),
                OpenAiChatOptions.builder().model("test-model").build())).collectList().block(Duration.ofSeconds(30));
        // 断言：端点前缀规范化；思考取增量不重复，正文照常
        assertNotNull(chunks);
        assertEquals("想想想到", thinking(chunks));
        assertEquals("你好", content(chunks));
        assertEquals(1, requests.size());
        String normalizedPrefix = prefix.isEmpty() ? "/v1" : prefix.replaceAll("/$", "");
        assertEquals(normalizedPrefix + "/chat/completions", requests.get(0).path());
        assertEquals("test-model", requests.get(0).json().get("model").asText());
        assertTrue(requests.get(0).json().get("stream").asBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"想|完", "想", "想| |\n|完"})
    public void testStream_toolLoopReasoningPerCompletion(String secondRound) {
        // 准备参数：第一轮推理“想”后调用工具；第二轮是新的 completion，推理从头累计
        List<String> fragments = ImmutableList.copyOf(secondRound.split("\\|", -1));
        AtomicInteger toolCalls = new AtomicInteger();
        ToolCallback tool = FunctionToolCallback.builder("probe_tool", (String value) -> {
            toolCalls.incrementAndGet();
            return "tool:" + value;
        }).inputType(String.class).description("探针工具").build();
        StringBuilder round2 = new StringBuilder(sse("round-2", "{\"role\":\"assistant\",\"reasoning_content\":\"\"}"));
        for (String fragment : fragments) {
            round2.append(sse("round-2", JsonUtils.toJsonString(ImmutableMap.of("reasoning_content", fragment))));
        }
        // 同一 completion 内后续分片的累计推理不变，不应重复输出
        round2.append(sse("round-2", "{\"content\":\"你好\"}"))
                .append(sse("round-2", "{\"reasoning_content\":\"\"}"))
                .append("data: [DONE]\n\n");
        scriptedResponses = ImmutableList.of(sse("round-1", "{\"role\":\"assistant\",\"reasoning_content\":\"想\"}")
                + toolCallSse("round-1", "probe_tool", "\"probe\""), round2.toString());
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl);

        // 调用
        List<ChatResponse> chunks = ChatClient.create(model)
                .prompt(new Prompt(new UserMessage("当前消息"), OpenAiChatOptions.builder().model("test-model")
                        .toolCallbacks(tool).build()))
                .stream().chatResponse().collectList().block(Duration.ofSeconds(30));
        // 断言：两轮推理各自取增量，保留两轮；工具执行 1 次、请求 2 次
        assertNotNull(chunks);
        List<String> expected = new ArrayList<>(ImmutableList.of("想"));
        expected.addAll(fragments);
        assertEquals(String.join("", expected), thinking(chunks));
        assertEquals("你好", content(chunks));
        assertEquals(1, toolCalls.get());
        assertEquals(2, requests.size());
        assertTrue(requests.get(1).json().get("messages").toString().contains("tool:probe"));
    }

    // ========== DeepSeek 兼容平台 ==========

    @Test
    public void testHunYuanChat_customBaseUrl() {
        // 准备参数：混元复用 DeepSeek 客户端，使用自定义地址
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.TENCENT, "hunyuan-key", baseUrl);

        // 调用：同步、流式
        assertEquals("ok", model.call(new Prompt(new UserMessage("同步"))).getResult().getOutput().getText());
        assertEquals("ok", content(model.stream(new Prompt(new UserMessage("流式")))
                .collectList().block(Duration.ofSeconds(30))));
        // 断言：请求发往自定义地址的对话路径，带 API Key 和默认模型
        assertInstanceOf(HunYuanChatModel.class, model);
        assertEquals(2, requests.size());
        for (Request request : requests) {
            assertEquals(HunYuanChatModel.COMPLETE_PATH, request.path());
            assertEquals("Bearer hunyuan-key", request.authorization());
            assertEquals(HunYuanChatModel.MODEL_DEFAULT, request.json().get("model").asText());
        }
    }

    // ========== DeepSeek 族的思考参数 ==========
    // 思考参数随每次请求的 DeepSeekChatOptions.extraBody 发送，客户端实例不绑定思考参数：
    // 月之暗面复用 DeepSeek 客户端，且支持自定义地址，用于经工厂拿到真实客户端

    @Test
    public void testDeepSeekReasoning_sameClientLevelsIsolated() {
        // 准备参数：同一个客户端，依次使用开启（含覆盖 temperature）、关闭、未配置三种思考参数
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, "reasoning-key", baseUrl);
        assertSame(model, modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, "reasoning-key", baseUrl));
        Map<String, Object> enabled = ImmutableMap.of("thinking", ImmutableMap.of("type", "enabled"), "temperature", 1.0);
        Map<String, Object> disabled = ImmutableMap.of("thinking", ImmutableMap.of("type", "disabled"));

        // 调用：同步、流式交替
        assertEquals("ok", model.call(new Prompt(new UserMessage("一"), moonshotOptions(null, enabled)))
                .getResult().getOutput().getText());
        assertEquals("ok", content(model.stream(new Prompt(new UserMessage("二"), moonshotOptions(null, disabled)))
                .collectList().block(Duration.ofSeconds(30))));
        model.call(new Prompt(new UserMessage("三"), moonshotOptions(null, null)));
        model.stream(new Prompt(new UserMessage("四"), moonshotOptions(null, enabled)))
                .collectList().block(Duration.ofSeconds(30));
        // 断言：每个请求只带自己的思考参数，不残留上一次的；连接配置不变
        assertEquals(4, requests.size());
        for (Request request : requests) {
            assertEquals(MoonshotChatModel.COMPLETE_PATH, request.path());
            assertEquals("Bearer reasoning-key", request.authorization());
            assertEquals("kimi-test", request.json().get("model").asText());
            assertEquals(1024, request.json().get("max_tokens").asInt());
        }
        assertReasoningRequest(requests.get(0), "一", false, "enabled", 1.0);
        assertReasoningRequest(requests.get(1), "二", true, "disabled", 0.7);
        assertReasoningRequest(requests.get(2), "三", false, null, 0.7);
        assertReasoningRequest(requests.get(3), "四", true, "enabled", 1.0);
    }

    @Test
    public void testDeepSeekReasoning_concurrentLevelsIsolated() {
        // 准备参数：同一个客户端并发发出不同档位的请求，消息内容标记该请求的档位
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, "concurrent-key", baseUrl);
        List<CompletableFuture<ChatResponse>> futures = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String type = i % 2 == 0 ? "enabled" : "disabled";
            Prompt prompt = new Prompt(new UserMessage(type),
                    moonshotOptions(null, ImmutableMap.of("thinking", ImmutableMap.of("type", type))));
            futures.add(CompletableFuture.supplyAsync(() -> model.call(prompt)));
        }

        // 调用
        futures.forEach(CompletableFuture::join);
        // 断言：每个请求的思考参数与自己的消息一致
        assertEquals(8, requests.size());
        for (Request request : requests) {
            assertEquals(request.json().at("/messages/0/content").asText(), request.json().at("/thinking/type").asText());
        }
    }

    @Test
    public void testDeepSeekReasoning_toolContinuation() {
        // 准备参数：同步、流式各一轮工具调用
        AtomicInteger toolCalls = new AtomicInteger();
        ToolCallback tool = FunctionToolCallback.builder("probe_tool", (String value) -> {
            toolCalls.incrementAndGet();
            return "tool:" + value;
        }).inputType(String.class).description("探针工具").build();
        ChatOptions options = moonshotOptions(ImmutableList.of(tool), ImmutableMap.of("thinking", ImmutableMap.of("type", "enabled")));
        scriptedResponses = ImmutableList.of(CHAT_TOOL_CALL_RESPONSE, CHAT_RESPONSE,
                toolCallSse("round-1", "probe_tool", "\"probe\""), CHAT_STREAM_RESPONSE);
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, "tool-key", baseUrl);

        // 调用：与业务一致，经 ChatClient 执行工具续调用
        ChatResponse response = ChatClient.create(model).prompt(new Prompt(new UserMessage("同步"), options))
                .call().chatResponse();
        List<ChatResponse> chunks = ChatClient.create(model).prompt(new Prompt(new UserMessage("流式"), options))
                .stream().chatResponse().collectList().block(Duration.ofSeconds(30));
        // 断言：工具各执行一次；续调用与首次请求带同样的思考参数，工具定义不受影响
        assertEquals("ok", response.getResult().getOutput().getText());
        assertEquals("ok", content(chunks));
        assertEquals(2, toolCalls.get());
        assertEquals(4, requests.size());
        for (int i = 0; i < requests.size(); i++) {
            JsonNode body = requests.get(i).json();
            assertEquals("enabled", body.at("/thinking/type").asText(), "请求 " + i);
            assertEquals("probe_tool", body.at("/tools/0/function/name").asText(), "请求 " + i);
            assertEquals(i >= 2, body.get("stream").asBoolean(), "请求 " + i);
        }
        assertTrue(requests.get(1).json().get("messages").toString().contains("tool:probe"));
        assertTrue(requests.get(3).json().get("messages").toString().contains("tool:probe"));
    }

    @Test
    public void testDeepSeekReasoning_imageUrl() {
        // 准备参数：同一请求同时带图片 URL 和思考参数
        ChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, "image-key", baseUrl);
        UserMessage message = UserMessage.builder().text("描述图片")
                .media(new Media(MimeTypeUtils.IMAGE_PNG, URI.create("https://files.example.invalid/cat.png"))).build();
        ChatOptions options = moonshotOptions(null, ImmutableMap.of("thinking", ImmutableMap.of("type", "enabled")));

        // 调用：同步、流式
        model.call(new Prompt(message, options));
        model.stream(new Prompt(message, options)).collectList().block(Duration.ofSeconds(30));
        // 断言：图片 URL 原样发送，思考参数合并到同一请求体
        assertEquals(2, requests.size());
        for (Request request : requests) {
            JsonNode body = request.json();
            assertEquals("enabled", body.at("/thinking/type").asText());
            assertEquals("描述图片", body.at("/messages/0/content/0/text").asText());
            assertEquals("image_url", body.at("/messages/0/content/1/type").asText());
            assertEquals("https://files.example.invalid/cat.png", body.at("/messages/0/content/1/image_url/url").asText());
        }
    }

    private static ChatOptions moonshotOptions(List<ToolCallback> toolCallbacks, Map<String, Object> reasoningOptions) {
        return AiChatUtils.buildChatOptions(AiPlatformEnum.MOONSHOT, "kimi-test", 0.7, 1024,
                toolCallbacks, null, false, reasoningOptions);
    }

    private static void assertReasoningRequest(Request request, String content, boolean stream,
                                               String thinkingType, double temperature) {
        JsonNode body = request.json();
        assertEquals(content, body.at("/messages/0/content").asText());
        assertEquals(stream, body.get("stream").asBoolean(), content);
        if (thinkingType == null) {
            assertFalse(body.has("thinking"), content);
        } else {
            assertEquals(thinkingType, body.at("/thinking/type").asText(), content);
        }
        assertEquals(temperature, body.get("temperature").asDouble(), content);
    }

    // ========== 缓存 ==========

    @Test
    public void testChatModelCache() {
        // 无 Header：与原有缓存一致
        ChatModel plain = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl);
        assertSame(plain, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                null, 1L));
        // 只有 {session} Header、但没有会话编号：没有实际发出的 Header，等同于无 Header
        assertSame(plain, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("X-Session", "{session}"), null));

        // 使用 {session}：同一会话复用，不同会话隔离
        ChatModel session1 = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                headers(), 1L);
        assertNotSame(plain, session1);
        assertSame(session1, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                headers(), 1L));
        assertNotSame(session1, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                headers(), 2L));

        // 不使用 {session}：跨会话复用
        Map<String, String> staticHeaders = ImmutableMap.of("X-Provider", "provider");
        ChatModel shared = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                staticHeaders, 1L);
        assertNotSame(plain, shared);
        assertSame(shared, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                staticHeaders, 2L));
        // Header 名称大小写、顺序不同视为同一配置；值变化、密钥变化都是新实例
        assertSame(shared, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("x-provider", "provider"), 3L));
        assertNotSame(shared, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "changed"), 1L));
        assertNotSame(shared, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "cache-key-2", baseUrl,
                staticHeaders, 1L));
    }

    @Test
    public void testChatModelCache_headerChangeSendsNewHeader() {
        // 准备参数
        modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), 1L).call(new Prompt(new UserMessage("你好")));

        // 调用：Header 变化后重新获取
        modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl,
                ImmutableMap.of("X-Provider", "changed"), 1L).call(new Prompt(new UserMessage("你好")));
        // 断言：新配置立即生效
        assertEquals(ImmutableList.of("provider", "changed"), requests.stream().map(Request::provider).collect(Collectors.toList()));
    }

    @Test
    public void testEmbeddingModelCache() {
        // 准备参数
        EmbeddingModel plain = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl, "m");

        // 断言：只有 {session} Header 时等同于无 Header；Header 相同复用，变化后是新实例
        assertSame(plain, modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("X-Session", "{session}"), "m"));
        EmbeddingModel withHeader = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), "m");
        assertNotSame(plain, withHeader);
        assertSame(withHeader, modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), "m"));
        assertNotSame(withHeader, modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "changed"), "m"));
    }

    @Test
    public void testRerankModel_byPlatform() {
        // 阿里云：TongYiRerankModel，地址允许为空；其它平台：通用协议的 CompatibleRerankModel
        assertInstanceOf(TongYiRerankModel.class,
                modelFactory.getOrCreateRerankModel(AiPlatformEnum.ALIBABA, "platform-key", null, null, "m"));
        assertInstanceOf(CompatibleRerankModel.class,
                modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "platform-key", baseUrl, null, "m"));
        assertInstanceOf(CompatibleRerankModel.class,
                modelFactory.getOrCreateRerankModel(AiPlatformEnum.OPENAI, "platform-key", baseUrl, null, "m"));
        // 平台也是缓存键：同样的密钥、地址、模型，不同平台不会互相复用
        assertInstanceOf(TongYiRerankModel.class,
                modelFactory.getOrCreateRerankModel(AiPlatformEnum.ALIBABA, "platform-key", baseUrl, null, "m"));
    }

    @Test
    public void testRerankModelCache() {
        // 准备参数
        RerankModel plain = modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl, null, "m");

        // 断言：配置相同复用（空 Header 等同于没有）；密钥、地址、模型、Header 任一变化后是新实例
        assertSame(plain, modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl, ImmutableMap.of(), "m"));
        assertNotSame(plain, modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "other-key", baseUrl, null, "m"));
        assertNotSame(plain, modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl + "/v1", null, "m"));
        assertNotSame(plain, modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl, null, "m2"));
        RerankModel withHeader = modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), "m");
        assertNotSame(plain, withHeader);
        assertSame(withHeader, modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), "m"));
        assertNotSame(withHeader, modelFactory.getOrCreateRerankModel(AiPlatformEnum.SILICONFLOW, "cache-key", baseUrl,
                ImmutableMap.of("X-Provider", "changed"), "m"));
    }

    @Test
    public void testChatModelCache_baseUrlAndHeaderChange() {
        // 准备参数
        Map<String, String> headers = ImmutableMap.of("X-Provider", "provider");
        ChatModel chat = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl, headers, 42L);
        assertSame(chat, modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key", baseUrl, headers, 42L));

        // 调用：接口地址变化
        ChatModel changedUrl = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key",
                baseUrl + "/proxy/v1", headers, 42L);
        changedUrl.stream(new Prompt(new UserMessage("当前消息"))).collectList().block(Duration.ofSeconds(30));
        // 断言
        assertNotSame(chat, changedUrl);
        assertEquals("/proxy/v1/chat/completions", requests.get(0).path());

        // 调用：请求 Header 变化
        ChatModel changedHeader = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, "test-key",
                baseUrl + "/proxy/v1", ImmutableMap.of("X-Provider", "changed"), 42L);
        changedHeader.stream(new Prompt(new UserMessage("当前消息"))).collectList().block(Duration.ofSeconds(30));
        // 断言
        assertNotSame(changedUrl, changedHeader);
        assertEquals(2, requests.size());
        assertEquals("/proxy/v1/chat/completions", requests.get(1).path());
        assertEquals("changed", requests.get(1).provider());
    }

    @Test
    public void testEmbeddingModelCache_baseUrlAndHeaderChange() {
        // 准备参数
        EmbeddingModel embedding = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "test-key", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), "test-model");
        embedding.embed("旧配置");

        // 调用：接口地址、请求 Header 变化
        EmbeddingModel changed = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "test-key",
                baseUrl + "/proxy/v1", ImmutableMap.of("X-Provider", "changed"), "test-model");
        changed.embed("新配置");
        // 断言
        assertNotSame(embedding, changed);
        assertSame(changed, modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OPENAI, "test-key",
                baseUrl + "/proxy/v1", ImmutableMap.of("X-Provider", "changed"), "test-model"));
        assertEquals(2, requests.size());
        assertEquals("/v1/embeddings", requests.get(0).path());
        assertEquals("provider", requests.get(0).provider());
        assertEquals("/proxy/v1/embeddings", requests.get(1).path());
        assertEquals("changed", requests.get(1).provider());
        assertEquals("新配置", requests.get(1).json().get("input").get(0).asText());
    }

    // ========== 不支持的平台 ==========

    @Test
    public void testUnsupportedPlatform() {
        // 对话：智谱走 Spring AI 自动配置的客户端，暂不支持自定义 Header，直接拒绝，不静默丢弃
        assertServiceException(() -> modelFactory.getOrCreateChatModel(AiPlatformEnum.ZHIPU, "sk", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), 1L), MODEL_PROVIDER_HEADERS_NOT_SUPPORTED,
                AiPlatformEnum.ZHIPU.getName());
        // 向量：通义
        assertServiceException(() -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.ALIBABA, "sk", baseUrl,
                ImmutableMap.of("X-Provider", "provider"), "text-embedding-v3"), MODEL_PROVIDER_HEADERS_NOT_SUPPORTED,
                AiPlatformEnum.ALIBABA.getName());
        assertTrue(requests.isEmpty());
    }

    // ========== 工具方法 ==========

    private List<String> paths() {
        return requests.stream().map(Request::path).collect(Collectors.toList());
    }

    private List<String> acceptEncodings() {
        return requests.stream().map(request -> String.valueOf(request.acceptEncoding())).collect(Collectors.toList());
    }

    private static Map<String, String> headers() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Provider", "provider");
        headers.put("X-Session", "{session}");
        return headers;
    }

    private static DeepSeekChatModel buildDeepSeekModel(DeepSeekApi api) {
        return DeepSeekChatModel.builder()
                .deepSeekApi(api)
                .options(DeepSeekChatOptions.builder().model("deepseek-chat").temperature(0.7).build())
                .toolCallingManager(DefaultToolCallingManager.builder().build())
                .retryTemplate(new RetryTemplate(org.springframework.core.retry.RetryPolicy.builder().maxRetries(0).build()))
                .build();
    }

    private static String thinking(List<ChatResponse> chunks) {
        StringBuilder builder = new StringBuilder();
        chunks.forEach(chunk -> {
            String value = AiChatUtils.getChatResponseReasoningContent(chunk);
            if (value != null) {
                builder.append(value);
            }
        });
        return builder.toString();
    }

    private static String content(List<ChatResponse> chunks) {
        StringBuilder builder = new StringBuilder();
        chunks.forEach(chunk -> {
            if (chunk.getResult() != null && chunk.getResult().getOutput().getText() != null) {
                builder.append(chunk.getResult().getOutput().getText());
            }
        });
        return builder.toString();
    }

    private static String reasoningStream() {
        return sse("test", "{\"role\":\"assistant\",\"reasoning_content\":\"想\"}")
                + sse("test", "{\"reasoning_content\":\"想\"}")
                + sse("test", "{\"reasoning_content\":\"想到\"}")
                + sse("test", "{\"content\":\"你好\"}")
                + "data: [DONE]\n\n";
    }

    private static String sse(String id, String delta) {
        return "data: {\"id\":\"" + id + "\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\","
                + "\"choices\":[{\"index\":0,\"delta\":" + delta + ",\"finish_reason\":null}]}\n\n";
    }

    private static String toolCallSse(String id, String name, String arguments) {
        String delta = JsonUtils.toJsonString(ImmutableMap.of("role", "assistant", "tool_calls", ImmutableList.of(ImmutableMap.of(
                "index", 0, "id", "call-probe", "type", "function", "function", ImmutableMap.of(
                        "name", name, "arguments", arguments)))));
        return sse(id, delta)
                + "data: {\"id\":\"" + id + "\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"test-model\","
                + "\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"tool_calls\"}]}\n\n"
                + "data: [DONE]\n\n";
    }

    @Value
    @Accessors(fluent = true)
    private static class Request {

        String path;
        String authorization;
        String provider;
        String session;
        String acceptEncoding;
        String apiKey;
        String query;
        String body;

        JsonNode json() {
            return JsonUtils.parseTree(body);
        }

    }

}
