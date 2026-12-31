package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baichuan.BaiChuanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.gemini.GeminiStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan.HunYuanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.mimo.MiMoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot.MoonshotStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.stepfun.StepFunStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.xinghuo.XingHuoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan.YiYanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.zhipu.ZhiPuStreamingChatModel;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.DefaultChatRequestParameters;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：OpenAI 兼容协议的 13 家供应商封装为独立的 XxxStreamingChatModel 后，工厂的路由、
 * 默认型号与实际发出的请求
 *
 * 1. 路由与默认型号：断言模型类与原生客户端的默认请求参数，不发网络请求
 * 2. 实际请求：可自定义地址的供应商指向本机临时端口的 Chat Completions 流式接口，记录请求
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplChatModelTest {

    /**
     * JSON 解析器
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    /**
     * 测试用的对话消息
     */
    private static final List<ChatMessage> MESSAGES = ImmutableList.of(UserMessage.from("你好"));
    /**
     * 固定使用官方地址的平台：传入该地址时应被忽略
     */
    private static final String IGNORED_URL = "http://127.0.0.1:1/ignored";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

    @Test
    public void testGetOrCreateChatModel_providerDefaultModel() {
        // 准备参数：平台、地址（固定地址的平台传入应被忽略的地址）、期望的模型类、默认型号
        List<ProviderCase> cases = ImmutableList.of(
                new ProviderCase(AiPlatformEnum.BAICHUAN, IGNORED_URL, BaiChuanStreamingChatModel.class,
                        BaiChuanStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.BYTEDANCE, IGNORED_URL, DouBaoStreamingChatModel.class,
                        DouBaoStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.GEMINI, null, GeminiStreamingChatModel.class,
                        GeminiStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.GROK, null, GrokStreamingChatModel.class,
                        GrokStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.TENCENT, null, HunYuanStreamingChatModel.class,
                        HunYuanStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.XIAOMI, null, MiMoStreamingChatModel.class,
                        MiMoStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.MINIMAX, null, MiniMaxStreamingChatModel.class,
                        MiniMaxStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.MOONSHOT, null, MoonshotStreamingChatModel.class,
                        MoonshotStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.SILICONFLOW, IGNORED_URL, SiliconFlowStreamingChatModel.class,
                        SiliconFlowApiConstants.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.STEPFUN, null, StepFunStreamingChatModel.class,
                        StepFunStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.BAIDU, IGNORED_URL, YiYanStreamingChatModel.class,
                        YiYanStreamingChatModel.MODEL_DEFAULT),
                new ProviderCase(AiPlatformEnum.ZHIPU, null, ZhiPuStreamingChatModel.class,
                        ZhiPuStreamingChatModel.MODEL_DEFAULT),
                // 星火：默认请求参数取 X2 Flash 的客户端，型号为实际传给厂商的 spark-x
                new ProviderCase(AiPlatformEnum.IFLYTEK, IGNORED_URL, XingHuoStreamingChatModel.class, "spark-x"));

        for (ProviderCase providerCase : cases) {
            // 调用
            StreamingChatModel model = modelFactory.getOrCreateChatModel(providerCase.platform(), fakeApiKey(),
                    providerCase.url(), null, null);
            // 断言：路由到对应的模型类，默认请求参数带默认型号（请求没有型号时使用）
            assertInstanceOf(providerCase.modelClass(), model, providerCase.platform().name());
            assertEquals(providerCase.model(), model.defaultRequestParameters().modelName(), providerCase.platform().name());
        }
    }

    @Test
    public void testGetOrCreateChatModel_customUrlRequest() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startChatCompletionsServer(requests);
        try {
            // 准备参数：智谱使用供应商填写的地址（请求路径为地址 + /chat/completions）；月之暗面的地址不含 /v1 时补上
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            StreamingChatModel zhiPu = modelFactory.getOrCreateChatModel(AiPlatformEnum.ZHIPU, fakeApiKey(),
                    url + "/api/paas/v4", null, null);
            StreamingChatModel moonshot = modelFactory.getOrCreateChatModel(AiPlatformEnum.MOONSHOT, fakeApiKey(),
                    url, null, null);

            // 调用：不带型号、带型号各一次
            AiChatUtils.call(zhiPu, MESSAGES, null);
            AiChatUtils.call(zhiPu, MESSAGES, DefaultChatRequestParameters.builder().modelName("glm-4.6").build());
            AiChatUtils.call(moonshot, MESSAGES, null);
            // 断言：没有型号时使用默认型号，带型号时以请求为准；地址按供应商填写的拼接
            assertEquals(3, requests.size());
            assertEquals("/api/paas/v4/chat/completions", requests.get(0).path());
            assertEquals(ZhiPuStreamingChatModel.MODEL_DEFAULT, requests.get(0).body().path("model").asText());
            assertEquals("glm-4.6", requests.get(1).body().path("model").asText());
            assertEquals("/v1/chat/completions", requests.get(2).path());
            assertEquals(MoonshotStreamingChatModel.MODEL_DEFAULT, requests.get(2).body().path("model").asText());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testXingHuoStreamingChatModel_route() {
        // 准备参数：X2、X2 Flash 各一个记录请求的桩模型
        RecordingStreamingChatModel x2 = new RecordingStreamingChatModel();
        RecordingStreamingChatModel x2Flash = new RecordingStreamingChatModel();
        XingHuoStreamingChatModel model = new XingHuoStreamingChatModel(x2, x2Flash);

        // 调用：X2、X2 Flash、不带型号各一次
        model.chat(request(XingHuoStreamingChatModel.MODEL_X2), null);
        model.chat(request(XingHuoStreamingChatModel.MODEL_X2_FLASH), null);
        model.chat(ChatRequest.builder().messages(MESSAGES).build(), null);
        // 断言：X2 走 X2；X2 Flash 与不带型号（默认型号）走 X2 Flash；传给厂商的型号统一为 spark-x
        assertEquals(1, x2.requests.size());
        assertEquals(2, x2Flash.requests.size());
        assertEquals("spark-x", x2.requests.get(0).parameters().modelName());
        x2Flash.requests.forEach(request -> assertEquals("spark-x", request.parameters().modelName()));
    }

    @Test
    public void testXingHuoStreamingChatModel_modelNormalize() {
        // 准备参数：X2、X2 Flash 各一个记录请求的桩模型
        RecordingStreamingChatModel x2 = new RecordingStreamingChatModel();
        RecordingStreamingChatModel x2Flash = new RecordingStreamingChatModel();
        XingHuoStreamingChatModel model = new XingHuoStreamingChatModel(x2, x2Flash);

        // 调用：大写、带空白、空串、未知型号各一次
        model.chat(request("X2-Flash"), null);
        model.chat(request(" X2 "), null);
        model.chat(request(""), null);
        model.chat(request("4.0Ultra"), null);
        // 断言：业务型号忽略大小写与空白，空串按没有型号走 X2 Flash；未知型号走 X2 且原样发送
        assertEquals(2, x2Flash.requests.size());
        x2Flash.requests.forEach(request -> assertEquals("spark-x", request.parameters().modelName()));
        assertEquals(2, x2.requests.size());
        assertEquals("spark-x", x2.requests.get(0).parameters().modelName());
        assertEquals("4.0Ultra", x2.requests.get(1).parameters().modelName());
    }

    @Test
    public void testGetOrCreateChatModel_mainstreamDefaultModel() {
        // 调用
        StreamingChatModel openAi = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, fakeApiKey(), null, null, null);
        StreamingChatModel alibaba = modelFactory.getOrCreateChatModel(AiPlatformEnum.ALIBABA, fakeApiKey(), null, null, null);
        StreamingChatModel deepSeek = modelFactory.getOrCreateChatModel(AiPlatformEnum.DEEPSEEK, fakeApiKey(), null, null, null);
        StreamingChatModel anthropic = modelFactory.getOrCreateChatModel(AiPlatformEnum.ANTHROPIC, fakeApiKey(), null, null, null);
        StreamingChatModel azure = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, fakeApiKey(),
                "https://demo.openai.azure.com/openai/v1", null, null);
        // 断言：请求没有型号时使用平台默认型号；Azure 的部署名必须由请求指定，不设默认型号
        assertEquals("gpt-6-luna", openAi.defaultRequestParameters().modelName());
        assertEquals("qwen3.8-flash", alibaba.defaultRequestParameters().modelName());
        assertEquals("deepseek-flash", deepSeek.defaultRequestParameters().modelName());
        assertEquals("claude-haiku-5-5", anthropic.defaultRequestParameters().modelName());
        assertNull(azure.defaultRequestParameters().modelName());
        // 断言：OpenAI 官方端点的包装委托供应商标识
        assertInstanceOf(OpenAiDelegateStreamingChatModel.class, openAi);
        assertEquals(ModelProvider.OPEN_AI, openAi.provider());
    }

    @Test
    public void testOpenAiDelegateStreamingChatModel_defaultModel() {
        // 准备参数：原生客户端的默认型号不接受 temperature；请求不带型号
        RecordingStreamingChatModel delegate = new RecordingStreamingChatModel(
                DefaultChatRequestParameters.builder().modelName("gpt-5-mini").build());
        OpenAiDelegateStreamingChatModel model = new OpenAiDelegateStreamingChatModel(delegate);
        ChatRequest request = ChatRequest.builder().messages(MESSAGES).parameters(DefaultChatRequestParameters.builder()
                .temperature(0.7).maxOutputTokens(128).build()).build();

        // 调用
        model.chat(request, null);
        // 断言：按默认型号去掉 temperature，最大输出 Token 改用 max_completion_tokens，型号仍由原生客户端兜底
        OpenAiChatRequestParameters parameters = (OpenAiChatRequestParameters) delegate.requests.get(0).parameters();
        assertNull(parameters.temperature());
        assertNull(parameters.maxOutputTokens());
        assertEquals(128, parameters.maxCompletionTokens());
        assertNull(parameters.modelName());
        assertEquals("gpt-5-mini", model.defaultRequestParameters().modelName());
    }

    @Test
    public void testGetOrCreateChatModel_miniMaxUrl() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startChatCompletionsServer(requests);
        try {
            // 准备参数：只有域名、已有版本、网关路径三种地址
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            StreamingChatModel bare = modelFactory.getOrCreateChatModel(AiPlatformEnum.MINIMAX, fakeApiKey(),
                    url + "/", null, null);
            StreamingChatModel versioned = modelFactory.getOrCreateChatModel(AiPlatformEnum.MINIMAX, fakeApiKey(),
                    url + "/v1", null, null);
            StreamingChatModel proxy = modelFactory.getOrCreateChatModel(AiPlatformEnum.MINIMAX, fakeApiKey(),
                    url + "/minimax-proxy", null, null);

            // 调用
            AiChatUtils.call(bare, MESSAGES, null);
            AiChatUtils.call(versioned, MESSAGES, null);
            AiChatUtils.call(proxy, MESSAGES, null);
            // 断言：只有域名时补 /v1；已有版本、网关路径按填写的使用
            assertEquals(3, requests.size());
            assertEquals("/v1/chat/completions", requests.get(0).path());
            assertEquals("/v1/chat/completions", requests.get(1).path());
            assertEquals("/minimax-proxy/chat/completions", requests.get(2).path());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateChatModel_ollamaBlankUrl() {
        // 调用，并断言：未填写地址时使用默认地址，不在客户端构建阶段抛异常
        assertDoesNotThrow(() -> modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, fakeApiKey(), null, null, null));
        assertDoesNotThrow(() -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.OLLAMA, fakeApiKey(), null, null,
                "nomic-embed-text"));
    }

    @Test
    public void testGetOrCreateChatModel_reuseClient() {
        // 准备参数
        String apiKey = fakeApiKey();

        // 调用
        StreamingChatModel first = modelFactory.getOrCreateChatModel(AiPlatformEnum.STEPFUN, apiKey, null, null, null);
        StreamingChatModel second = modelFactory.getOrCreateChatModel(AiPlatformEnum.STEPFUN, apiKey, null, null, null);
        StreamingChatModel otherUrl = modelFactory.getOrCreateChatModel(AiPlatformEnum.STEPFUN, apiKey,
                "https://proxy.example.com", null, null);
        // 断言：同一配置复用同一实例（含持有的原生客户端），配置不同时新建
        assertSame(first, second);
        assertNotSame(first, otherUrl);
    }

    @Test
    public void testGetOrCreateChatModel_headersNotSupported() {
        // 调用，并断言异常：不支持自定义 Header 的平台仍直接拒绝
        assertThrows(RuntimeException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.ZHIPU,
                fakeApiKey(), null, ImmutableMap.of("X-Trace", "trace"), null));
    }

    private static String fakeApiKey() {
        return "fake-" + IdUtil.fastSimpleUUID();
    }

    private static ChatRequest request(String model) {
        return ChatRequest.builder().messages(MESSAGES)
                .parameters(DefaultChatRequestParameters.builder().modelName(model).build()).build();
    }

    /**
     * 启动本机临时端口的 Chat Completions 流式接口：记录请求，固定返回文本 ok
     */
    private static HttpServer startChatCompletionsServer(List<RecordedRequest> requests) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
            requests.add(new RecordedRequest(exchange.getRequestURI().getPath(),
                    OBJECT_MAPPER.readTree(new String(body, StandardCharsets.UTF_8))));
            String sse = "data: {\"id\":\"chatcmpl-1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"stub\","
                    + "\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":null}]}\n\n"
                    + "data: {\"id\":\"chatcmpl-1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"stub\","
                    + "\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                    + "data: [DONE]\n\n";
            byte[] response = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        return server;
    }

    /**
     * 供应商用例
     *
     * @param platform   平台
     * @param url        供应商填写的地址，可为空
     * @param modelClass 期望的模型类
     * @param model      期望的默认型号
     */
    @Value
    @Accessors(fluent = true)
    private static class ProviderCase {

        /**
         * 模型平台
         */
        AiPlatformEnum platform;
        /**
         * 平台的接口地址
         */
        String url;
        /**
         * 预期创建的模型类型
         */
        Class<? extends StreamingChatModel> modelClass;
        /**
         * 模型标识
         */
        String model;

    }

    /**
     * 本机接口记录的请求
     *
     * @param path 请求路径
     * @param body 请求体
     */
    @Value
    @Accessors(fluent = true)
    private static class RecordedRequest {

        /**
         * 请求路径
         */
        String path;
        /**
         * 请求内容
         */
        JsonNode body;

    }

    /**
     * 记录请求的桩模型：不回调 handler
     */
    private static class RecordingStreamingChatModel implements StreamingChatModel {

        /**
         * 收到的对话请求
         */
        private final List<ChatRequest> requests = new ArrayList<>();
        /**
         * 默认请求参数，为空时使用接口的默认值
         */
        private final ChatRequestParameters defaultParameters;

        RecordingStreamingChatModel() {
            this(null);
        }

        RecordingStreamingChatModel(ChatRequestParameters defaultParameters) {
            this.defaultParameters = defaultParameters;
        }

        @Override
        public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
            requests.add(request);
        }

        @Override
        public ChatRequestParameters defaultRequestParameters() {
            return defaultParameters != null ? defaultParameters : StreamingChatModel.super.defaultRequestParameters();
        }

    }

}
