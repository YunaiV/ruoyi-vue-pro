package cn.iocoder.yudao.module.ai1.framework.ai.core.model;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.baichuan.BaiChuanChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.doubao.DouBaoChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.gemini.GeminiChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.grok.GrokChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.hunyuan.HunYuanChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.mimo.MiMoChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.minimax.MiniMaxChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.moonshot.MoonshotChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow.SiliconFlowChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.stepfun.StepFunChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.xinghuo.XingHuoChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.yiyan.YiYanChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.zhipu.ZhiPuChatModel;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpRequest;
import io.agentscope.core.model.transport.HttpResponse;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.HttpTransportFactory;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：OpenAI 兼容协议的 13 家供应商封装为独立的 XxxChatModel 后，工厂的路由与实际发出的请求
 *
 * 替换 AgentScope 的默认传输层，记录请求，不发网络请求
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplChatModelTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final List<Msg> MESSAGES = ImmutableList.of(AiChatUtils.buildUserMsg("你好"));
    private static final String CHAT_COMPLETIONS_PATH = "/chat/completions";
    /**
     * 固定使用官方地址的平台：传入该地址时应被忽略
     */
    private static final String IGNORED_URL = "http://127.0.0.1:1/ignored";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

    private HttpTransport originalTransport;
    private RecordingHttpTransport recordingTransport;

    @BeforeEach
    public void setUp() {
        originalTransport = HttpTransportFactory.getDefault();
        recordingTransport = new RecordingHttpTransport();
        HttpTransportFactory.setDefault(recordingTransport);
    }

    @AfterEach
    public void tearDown() {
        HttpTransportFactory.setDefault(originalTransport);
        HttpTransportFactory.unregister(recordingTransport);
    }

    @Test
    public void testGetOrCreateChatModel_providerDefaultModel() throws IOException {
        // 准备参数：平台、地址（固定地址的平台传入应被忽略的地址）、期望的模型类、地址前缀、默认型号
        List<ProviderCase> cases = ImmutableList.of(
                new ProviderCase(AiPlatformEnum.BAICHUAN, IGNORED_URL, BaiChuanChatModel.class,
                        BaiChuanChatModel.BASE_URL, BaiChuanChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.BYTEDANCE, IGNORED_URL, DouBaoChatModel.class,
                        DouBaoChatModel.BASE_URL, DouBaoChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.GEMINI, null, GeminiChatModel.class,
                        GeminiChatModel.BASE_URL + CHAT_COMPLETIONS_PATH, GeminiChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.GROK, null, GrokChatModel.class,
                        GrokChatModel.BASE_URL, GrokChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.TENCENT, null, HunYuanChatModel.class,
                        HunYuanChatModel.BASE_URL, HunYuanChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.XIAOMI, null, MiMoChatModel.class,
                        MiMoChatModel.BASE_URL, MiMoChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.MINIMAX, null, MiniMaxChatModel.class,
                        MiniMaxChatModel.BASE_URL, MiniMaxChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.MOONSHOT, null, MoonshotChatModel.class,
                        MoonshotChatModel.BASE_URL, MoonshotChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.SILICONFLOW, IGNORED_URL, SiliconFlowChatModel.class,
                        SiliconFlowApiConstants.DEFAULT_BASE_URL, SiliconFlowApiConstants.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.STEPFUN, null, StepFunChatModel.class,
                        StepFunChatModel.BASE_URL, StepFunChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.IFLYTEK, IGNORED_URL, XingHuoChatModel.class,
                        XingHuoChatModel.BASE_URL_X2_FLASH + CHAT_COMPLETIONS_PATH, "spark-x"),
                new ProviderCase(AiPlatformEnum.BAIDU, IGNORED_URL, YiYanChatModel.class,
                        YiYanChatModel.BASE_URL, YiYanChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.ZHIPU, null, ZhiPuChatModel.class,
                        ZhiPuChatModel.BASE_URL, ZhiPuChatModel.MODEL_DEFAULT));

        for (ProviderCase providerCase : cases) {
            // 调用：请求不带型号（与供应商连通测试一致）
            Model model = modelFactory.getOrCreateChatModel(providerCase.platform(), fakeApiKey(), providerCase.url(),
                    null, null);
            stream(model, null);
            // 断言：路由到对应的模型类，地址为默认地址，型号为默认型号，不再是占位型号
            assertInstanceOf(providerCase.modelClass(), model, providerCase.platform().name());
            HttpRequest request = lastRequest();
            assertTrue(request.getUrl().startsWith(providerCase.urlPrefix()),
                    providerCase.platform() + " 的地址：" + request.getUrl());
            assertTrue(request.getUrl().endsWith(CHAT_COMPLETIONS_PATH), request.getUrl());
            assertEquals(providerCase.model(), body(request).path("model").asText(), providerCase.platform().name());
        }
        assertEquals(cases.size(), recordingTransport.requests.size());
    }

    @Test
    public void testGetOrCreateChatModel_requestModelFirst() throws IOException {
        // 准备参数
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.ZHIPU, fakeApiKey(), null, null, null);

        // 调用：每次请求指定型号
        stream(model, GenerateOptions.builder().modelName("glm-4.6").build());
        stream(model, GenerateOptions.builder().modelName("glm-4.5-air").build());
        // 断言：型号为每次请求的型号，同一个实例服务多个型号
        assertEquals("glm-4.6", body(recordingTransport.requests.get(0)).path("model").asText());
        assertEquals("glm-4.5-air", body(recordingTransport.requests.get(1)).path("model").asText());
    }

    @Test
    public void testGetOrCreateChatModel_customUrl() throws IOException {
        // 调用：混元、Gemini 使用供应商填写的地址（Gemini 去掉末尾斜杠）
        stream(modelFactory.getOrCreateChatModel(AiPlatformEnum.TENCENT, fakeApiKey(),
                "https://proxy.example.com/v1", null, null), null);
        stream(modelFactory.getOrCreateChatModel(AiPlatformEnum.GEMINI, fakeApiKey(),
                "https://gateway.example.com/openai/", null, null), null);
        // 断言
        String hunYuanUrl = recordingTransport.requests.get(0).getUrl();
        assertTrue(hunYuanUrl.startsWith("https://proxy.example.com/v1") && hunYuanUrl.endsWith(CHAT_COMPLETIONS_PATH),
                hunYuanUrl);
        assertEquals("https://gateway.example.com/openai/chat/completions", recordingTransport.requests.get(1).getUrl());
    }

    @Test
    public void testGetOrCreateChatModel_xingHuoRoute() throws IOException {
        // 准备参数
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.IFLYTEK, fakeApiKey(), null, null, null);

        // 调用：X2、X2 Flash 各一次
        stream(model, GenerateOptions.builder().modelName(XingHuoChatModel.MODEL_X2).build());
        stream(model, GenerateOptions.builder().modelName(XingHuoChatModel.MODEL_X2_FLASH).build());
        // 断言：按型号选择接口地址，传给厂商的型号统一为 spark-x
        HttpRequest x2 = recordingTransport.requests.get(0);
        assertEquals(XingHuoChatModel.BASE_URL_X2 + CHAT_COMPLETIONS_PATH, x2.getUrl());
        assertEquals("spark-x", body(x2).path("model").asText());
        HttpRequest flash = recordingTransport.requests.get(1);
        assertEquals(XingHuoChatModel.BASE_URL_X2_FLASH + CHAT_COMPLETIONS_PATH, flash.getUrl());
        assertEquals("spark-x", body(flash).path("model").asText());
        assertEquals("spark-x", model.getModelName());
    }

    @Test
    public void testGetOrCreateChatModel_xingHuoModelNormalize() throws IOException {
        // 准备参数
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.IFLYTEK, fakeApiKey(), null, null, null);

        // 调用：大写、带空白、空串、未知型号各一次
        stream(model, GenerateOptions.builder().modelName("X2-Flash").build());
        stream(model, GenerateOptions.builder().modelName(" X2 ").build());
        stream(model, GenerateOptions.builder().modelName("").build());
        stream(model, GenerateOptions.builder().modelName("spark-x").build());
        // 断言：业务型号忽略大小写与空白，空串按没有型号走 X2 Flash；未知型号走 X2 且原样发送
        String flashUrl = XingHuoChatModel.BASE_URL_X2_FLASH + CHAT_COMPLETIONS_PATH;
        String x2Url = XingHuoChatModel.BASE_URL_X2 + CHAT_COMPLETIONS_PATH;
        assertEquals(flashUrl, recordingTransport.requests.get(0).getUrl());
        assertEquals("spark-x", body(recordingTransport.requests.get(0)).path("model").asText());
        assertEquals(x2Url, recordingTransport.requests.get(1).getUrl());
        assertEquals("spark-x", body(recordingTransport.requests.get(1)).path("model").asText());
        assertEquals(flashUrl, recordingTransport.requests.get(2).getUrl());
        assertEquals("spark-x", body(recordingTransport.requests.get(2)).path("model").asText());
        assertEquals(x2Url, recordingTransport.requests.get(3).getUrl());
        assertEquals("spark-x", body(recordingTransport.requests.get(3)).path("model").asText());
    }

    @Test
    public void testGetOrCreateChatModel_xingHuoUnknownModel() throws IOException {
        // 准备参数
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.IFLYTEK, fakeApiKey(), null, null, null);

        // 调用
        stream(model, GenerateOptions.builder().modelName("4.0Ultra").build());
        // 断言：未知型号不改写为 spark-x
        HttpRequest request = lastRequest();
        assertEquals(XingHuoChatModel.BASE_URL_X2 + CHAT_COMPLETIONS_PATH, request.getUrl());
        assertEquals("4.0Ultra", body(request).path("model").asText());
    }

    @Test
    public void testGetOrCreateChatModel_mainstreamDefaultModel() throws IOException {
        // 调用：OpenAI、DeepSeek 请求不带型号（与供应商连通测试一致）
        stream(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, fakeApiKey(), null, null, null), null);
        stream(modelFactory.getOrCreateChatModel(AiPlatformEnum.DEEPSEEK, fakeApiKey(), null, null, null), null);
        // 断言：使用平台默认型号，不再发送占位型号 default
        assertEquals("gpt-5-mini", body(recordingTransport.requests.get(0)).path("model").asText());
        assertEquals("deepseek-v4-flash", body(recordingTransport.requests.get(1)).path("model").asText());

        // 调用：通义、Anthropic 按型号路由，没有型号时的客户端
        Model alibaba = modelFactory.getOrCreateChatModel(AiPlatformEnum.ALIBABA, fakeApiKey(), null, null, null);
        Model anthropic = modelFactory.getOrCreateChatModel(AiPlatformEnum.ANTHROPIC, fakeApiKey(), null, null, null);
        // 断言：没有型号时的客户端型号为平台默认型号
        assertEquals("qwen-plus", alibaba.getModelName());
        assertEquals("claude-haiku-4-5", anthropic.getModelName());
    }

    @Test
    public void testGetOrCreateChatModel_azureBlankUrl() {
        // 调用，并断言：Azure 未填写 endpoint 时直接拒绝，不回落到 OpenAI 官方地址
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), " ", null, null));
        // 断言：没有发出任何请求，密钥不会带到其它域名
        assertTrue(recordingTransport.requests.isEmpty());
    }

    @Test
    public void testGetOrCreateChatModel_openAiOfficialEndpoint() throws IOException {
        // 准备参数：未填写地址，即官方端点
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, fakeApiKey(), null, null, null);

        // 调用：不接受 temperature 的推理型号、接受 temperature 的型号各一次
        stream(model, GenerateOptions.builder().modelName("gpt-5").temperature(0.7).maxTokens(128).build());
        stream(model, GenerateOptions.builder().modelName("gpt-4.1").temperature(0.5).maxTokens(256).build());
        // 断言：官方端点经过包装；推理型号去掉 temperature，最大输出 Token 都以 max_completion_tokens 发送
        assertInstanceOf(OpenAiDelegateChatModel.class, model);
        HttpRequest reasoning = recordingTransport.requests.get(0);
        assertTrue(reasoning.getUrl().startsWith("https://api.openai.com/v1"), reasoning.getUrl());
        assertTrue(body(reasoning).path("temperature").isMissingNode());
        assertTrue(body(reasoning).path("max_tokens").isMissingNode());
        assertEquals(128, body(reasoning).path("max_completion_tokens").asInt());
        JsonNode plain = body(recordingTransport.requests.get(1));
        assertEquals(0.5, plain.path("temperature").asDouble());
        assertTrue(plain.path("max_tokens").isMissingNode());
        assertEquals(256, plain.path("max_completion_tokens").asInt());
    }

    @Test
    public void testGetOrCreateChatModel_openAiRelayUnchanged() throws IOException {
        // 准备参数：厂商中转地址
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, fakeApiKey(),
                "https://relay.example.com", null, null);

        // 调用
        stream(model, GenerateOptions.builder().modelName("gpt-5").temperature(0.7).maxTokens(128).build());
        // 断言：中转不经过官方端点的包装，请求参数原样发送
        assertFalse(model instanceof OpenAiDelegateChatModel);
        JsonNode body = body(lastRequest());
        assertEquals(0.7, body.path("temperature").asDouble());
        assertEquals(128, body.path("max_tokens").asInt());
        assertTrue(body.path("max_completion_tokens").isMissingNode());
    }

    @Test
    public void testGetOrCreateChatModel_reuseClient() {
        // 准备参数
        String apiKey = fakeApiKey();

        // 调用
        Model first = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, apiKey, null, null, null);
        Model second = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, apiKey, null, null, null);
        Model otherUrl = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, apiKey,
                "https://proxy.example.com", null, null);
        // 断言：同一配置复用同一实例（含持有的原生客户端），配置不同时新建
        assertSame(first, second);
        assertNotSame(first, otherUrl);
    }

    @Test
    public void testGetOrCreateChatModel_headersNotSupported() {
        // 调用，并断言：不支持自定义 Header 的平台仍直接拒绝
        assertThrows(RuntimeException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.ZHIPU,
                fakeApiKey(), null, ImmutableMap.of("X-Trace", "trace"), null));
    }

    // ========== 工具方法 ==========

    private static String fakeApiKey() {
        return "fake-" + IdUtil.fastSimpleUUID();
    }

    /**
     * 发送一次流式对话，断言完整收到模拟响应的正文；本地或解析抛出的异常直接让用例失败
     */
    private static void stream(Model model, GenerateOptions options) {
        List<String> texts = AiChatUtils.streamText(model, MESSAGES, options).collectList().block(Duration.ofSeconds(20));
        assertNotNull(texts);
        assertEquals("ok", String.join("", texts));
    }

    private HttpRequest lastRequest() {
        assertFalse(recordingTransport.requests.isEmpty());
        return recordingTransport.requests.get(recordingTransport.requests.size() - 1);
    }

    private static JsonNode body(HttpRequest request) throws IOException {
        return OBJECT_MAPPER.readTree(request.getBody());
    }

    /**
     * 供应商用例
     *
     * @param platform   平台
     * @param url        供应商填写的地址，可为空
     * @param modelClass 期望的模型类
     * @param urlPrefix  期望的请求地址前缀
     * @param model      期望的请求型号
     */
    @Value
    @Accessors(fluent = true)
    private static class ProviderCase {

        AiPlatformEnum platform;
        String url;
        Class<? extends Model> modelClass;
        String urlPrefix;
        String model;

    }

    /**
     * 记录请求的传输层：不发网络请求，固定返回一次完整的 Chat Completions 流式响应（正文 ok）
     *
     * 与 AgentScope 默认传输层的输出一致：每个元素是一条 SSE 事件去掉 data: 前缀后的内容，最后是 [DONE] 结束帧；
     * OpenAI 扩展要求流里有带 finish_reason 的 choice，并以 [DONE] 结束，否则视为不完整的流
     */
    private static class RecordingHttpTransport implements HttpTransport {

        private static final String CHUNK_CONTENT = "{\"id\":\"chatcmpl-1\",\"object\":\"chat.completion.chunk\","
                + "\"created\":1,\"model\":\"stub\",\"choices\":[{\"index\":0,"
                + "\"delta\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":null}]}";
        private static final String CHUNK_FINISH = "{\"id\":\"chatcmpl-1\",\"object\":\"chat.completion.chunk\","
                + "\"created\":1,\"model\":\"stub\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}";
        private static final String SSE_DONE = "[DONE]";

        private final List<HttpRequest> requests = new CopyOnWriteArrayList<>();

        @Override
        public HttpResponse execute(HttpRequest request) {
            throw new UnsupportedOperationException("单测只记录流式请求");
        }

        @Override
        public Flux<String> stream(HttpRequest request) {
            requests.add(request);
            return Flux.just(CHUNK_CONTENT, CHUNK_FINISH, SSE_DONE);
        }

        @Override
        public void close() {
        }

    }

}
