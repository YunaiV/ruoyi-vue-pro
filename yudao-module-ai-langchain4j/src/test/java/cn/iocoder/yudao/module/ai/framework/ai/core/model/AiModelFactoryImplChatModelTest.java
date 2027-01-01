package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.anthropic.AnthropicReasoningChatRequestParameters;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.anthropic.AnthropicReasoningStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.azure.AzureDeploymentStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baichuan.BaiChuanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.gemini.GeminiStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan.HunYuanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.mimo.MiMoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot.MoonshotStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.ollama.OllamaThinkStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesSseFixture;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.stepfun.StepFunStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.xinghuo.XingHuoStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan.YiYanStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.zhipu.ZhiPuStreamingChatModel;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiReasoningUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.anthropic.AnthropicChatRequestParameters;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.DefaultChatRequestParameters;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：OpenAI 兼容协议的 13 家供应商封装为独立的 XxxStreamingChatModel 后，工厂的路由、
 * 默认型号与实际发出的请求
 *
 * 1. 路由与默认型号：断言模型类与原生客户端的默认请求参数，不发网络请求
 * 2. 实际请求：可自定义地址的供应商指向本机临时端口的 Chat Completions 流式接口，记录请求
 * 3. Azure OpenAI 对话、向量模型的根地址与 v1 地址，Anthropic 的 thinking.display、output_config.effort：同样指向本机临时端口，
 *    核对实际发出的路径、查询参数、请求 Header 与请求体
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
        // 断言：OpenAI 官方端点、Azure v1 接口地址走 Responses，包装委托供应商标识
        assertInstanceOf(OpenAiResponsesDelegateStreamingChatModel.class, openAi);
        assertInstanceOf(OpenAiResponsesDelegateStreamingChatModel.class, azure);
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
    public void testGetOrCreateChatModel_ollamaThink() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startOllamaServer(requests);
        try {
            // 准备参数：同一个客户端依次发送档位、布尔值、未配置思考、带工具的档位；供应商带自定义 Header
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            StreamingChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, fakeApiKey(), url,
                    ImmutableMap.of("X-Trace", "trace-1"), null);
            ChatRequestParameters high = ollamaParameters(Collections.<String, Object>singletonMap(
                    AiReasoningUtils.OLLAMA_THINK, "high"));
            ChatRequestParameters low = ollamaParameters(Collections.<String, Object>singletonMap(
                    AiReasoningUtils.OLLAMA_THINK, "low"));
            ChatRequestParameters disabled = ollamaParameters(Collections.<String, Object>singletonMap(
                    AiReasoningUtils.OLLAMA_THINK, false));
            ChatRequestParameters enabled = ollamaParameters(Collections.<String, Object>singletonMap(
                    AiReasoningUtils.OLLAMA_THINK, true));
            ChatRequestParameters unset = ollamaParameters(null);

            // 调用
            AiChatUtils.call(model, MESSAGES, high);
            AiChatUtils.call(model, MESSAGES, disabled);
            AiChatUtils.call(model, MESSAGES, unset);
            AiChatUtils.call(model, MESSAGES, low);
            AiChatUtils.call(model, MESSAGES, enabled);
            AiChatUtils.call(model, MESSAGES, AiChatUtils.applyTools(high, ImmutableList.of(weatherTool()), null, null));
            // 断言：档位按字符串发送，布尔值、未配置思考与原生客户端一致，请求之间互不影响
            assertInstanceOf(OllamaThinkStreamingChatModel.class, model);
            assertEquals(6, requests.size());
            assertEquals("high", requests.get(0).body().path("think").asText());
            assertTrue(requests.get(0).body().path("think").isTextual());
            assertTrue(requests.get(1).body().path("think").isBoolean());
            assertFalse(requests.get(1).body().path("think").asBoolean());
            assertTrue(requests.get(2).body().path("think").isMissingNode() || requests.get(2).body().path("think").isNull());
            assertEquals("low", requests.get(3).body().path("think").asText());
            assertTrue(requests.get(4).body().path("think").isBoolean());
            assertTrue(requests.get(4).body().path("think").asBoolean());
            // 断言：合并工具定义后仍保留档位；Ollama 不发送 tool_choice
            assertEquals("high", requests.get(5).body().path("think").asText());
            assertEquals("get_weather", requests.get(5).body().path("tools").path(0).path("function").path("name").asText());
            assertTrue(requests.get(5).body().path("tool_choice").isMissingNode());
            // 断言：请求发到 /api/chat，型号与其它字段照常，自定义 Header 原样发送
            for (RecordedRequest request : requests) {
                assertEquals("/api/chat", request.path());
                assertEquals("gpt-oss", request.body().path("model").asText());
                assertEquals("你好", request.body().path("messages").path(0).path("content").asText());
                assertEquals("trace-1", request.header("x-trace"));
            }
        } finally {
            server.stop(0);
        }
    }

    private static ChatRequestParameters ollamaParameters(Map<String, Object> reasoningOptions) {
        return AiChatUtils.buildChatRequestParameters(AiPlatformEnum.OLLAMA, "gpt-oss", null, null, reasoningOptions,
                null, null);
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

    @Test
    public void testGetOrCreateChatModel_azureRootUrl() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startChatCompletionsServer(requests);
        try {
            // 准备参数：根地址带 /openai 与末尾斜杠；供应商 Header 带同名（大小写不同）的 api-key，以密钥为准
            String apiKey = fakeApiKey();
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/";
            StreamingChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, apiKey, url,
                    ImmutableMap.of("X-Trace", "trace-1", "API-KEY", "header-key"), null);

            // 调用：两个部署名各一次，其中一个带空格
            AiChatUtils.call(model, MESSAGES, DefaultChatRequestParameters.builder().modelName("gpt-4o-prod").build());
            AiChatUtils.call(model, MESSAGES, DefaultChatRequestParameters.builder().modelName(" my deploy ").build());
            // 断言：按部署名路由（部署名去掉首尾空白、按路径段编码），带支持推理模型的 api-version；请求体的 model 为部署名
            assertInstanceOf(AzureDeploymentStreamingChatModel.class, model);
            assertEquals(2, requests.size());
            assertEquals("/openai/deployments/gpt-4o-prod/chat/completions", requests.get(0).path());
            assertEquals("gpt-4o-prod", requests.get(0).body().path("model").asText());
            assertEquals("/openai/deployments/my%20deploy/chat/completions", requests.get(1).path());
            // 断言：api-key 鉴权，不发送 Authorization；自定义 Header 原样发送
            for (RecordedRequest request : requests) {
                assertEquals("api-version=2025-04-01-preview", request.query());
                assertEquals(apiKey, request.header("api-key"));
                assertEquals("trace-1", request.header("x-trace"));
                assertNull(request.header("authorization"));
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateChatModel_azureV1Url() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startResponsesServer(requests);
        try {
            // 准备参数：v1 接口地址，以及带网关前缀的 v1 接口地址；供应商带自定义 Header
            String apiKey = fakeApiKey();
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            StreamingChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, apiKey,
                    baseUrl + "/openai/v1/", null, null);
            StreamingChatModel gateway = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, apiKey,
                    baseUrl + "/gateway/azure/openai/v1", ImmutableMap.of("X-Trace", "trace-1"), null);

            // 调用
            AiChatUtils.call(model, MESSAGES, AiChatUtils.buildChatRequestParameters(AiPlatformEnum.AZURE,
                    "gpt-4o-prod", 0.3, 128));
            AiChatUtils.call(gateway, MESSAGES, DefaultChatRequestParameters.builder().modelName("my-deploy").build());
            // 断言：走 Responses，请求发到 {endpoint}/responses，不带 api-version，请求体的 model 为部署名；无状态调用
            assertInstanceOf(OpenAiResponsesDelegateStreamingChatModel.class, model);
            assertEquals(2, requests.size());
            assertEquals("/openai/v1/responses", requests.get(0).path());
            assertEquals("/gateway/azure/openai/v1/responses", requests.get(1).path());
            assertEquals("gpt-4o-prod", requests.get(0).body().path("model").asText());
            assertEquals("my-deploy", requests.get(1).body().path("model").asText());
            // 断言：Azure 的温度已按 Azure 语义决定，原样发送；最大输出 Token 发送为 max_output_tokens
            assertEquals(0.3, requests.get(0).body().path("temperature").asDouble(), 1e-9);
            assertEquals(128, requests.get(0).body().path("max_output_tokens").asInt());
            for (RecordedRequest request : requests) {
                assertNull(request.query());
                assertFalse(request.body().path("store").asBoolean(true));
                assertEquals("reasoning.encrypted_content", request.body().path("include").path(0).asText());
                // 断言：api-key 鉴权，不发送 Authorization
                assertEquals(apiKey, request.header("api-key"));
                assertNull(request.header("authorization"));
            }
            // 断言：供应商的自定义 Header 原样发送
            assertEquals("trace-1", requests.get(1).header("x-trace"));
            // 断言：部署名必须由请求指定
            assertThrows(IllegalArgumentException.class, () -> AiChatUtils.call(model, MESSAGES, null));
            assertEquals(2, requests.size());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateChatModel_openAiRelayUrl() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startChatCompletionsServer(requests);
        try {
            // 准备参数：厂商中转地址
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            StreamingChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, fakeApiKey(), url, null, null);

            // 调用
            AiChatUtils.call(model, MESSAGES, AiChatUtils.buildChatRequestParameters(AiPlatformEnum.OPENAI,
                    "gpt-5-mini", null, 128));
            // 断言：中转地址保持 Chat Completions，不走 Responses
            assertFalse(model instanceof OpenAiResponsesDelegateStreamingChatModel);
            assertEquals(1, requests.size());
            assertEquals("/v1/chat/completions", requests.get(0).path());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testAzureUrl_matchPathOnly() {
        // 调用，并断言：主机名为 openai 时不裁主机名，http://openai/v1 不算 v1 接口地址
        assertEquals("http://openai", AiModelFactoryImpl.buildAzureRootUrl("http://openai/"));
        assertEquals("http://openai:8080", AiModelFactoryImpl.buildAzureRootUrl("http://openai:8080"));
        assertFalse(AiModelFactoryImpl.isAzureOpenAiV1Endpoint("http://openai/v1"));
        assertEquals("http://openai/v1", AiModelFactoryImpl.buildAzureRootUrl("http://openai/v1"));

        // 调用，并断言：路径以 /openai、/openai/v1 结尾时照常识别，可经网关前缀
        assertEquals("http://openai", AiModelFactoryImpl.buildAzureRootUrl("http://openai/openai"));
        assertEquals("https://gw.example.com/azure", AiModelFactoryImpl.buildAzureRootUrl("https://gw.example.com/azure/OpenAI/"));
        assertTrue(AiModelFactoryImpl.isAzureOpenAiV1Endpoint("http://openai/openai/v1/"));
    }

    @Test
    public void testGetOrCreateChatModel_azureInvalid() {
        // 调用，并断言异常：endpoint 为空、带查询参数时直接拒绝，不回落到 OpenAI 官方地址
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), "https://demo.openai.azure.com?api-version=2024-10-21", null, null));

        // 调用，并断言：根地址的请求没有部署名时拒绝，不发出请求
        StreamingChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, fakeApiKey(),
                "http://127.0.0.1:1", null, null);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> AiChatUtils.call(model, MESSAGES, null));
        assertThrows(IllegalArgumentException.class, () -> AiChatUtils.call(model, MESSAGES,
                DefaultChatRequestParameters.builder().modelName("..").build()));
    }

    @Test
    public void testAzureDeploymentStreamingChatModel_reuseClient() {
        // 准备参数：按部署名创建记录请求的桩模型
        Map<String, RecordingStreamingChatModel> clients = new HashMap<>();
        AtomicInteger created = new AtomicInteger();
        AzureDeploymentStreamingChatModel model = new AzureDeploymentStreamingChatModel(deployment -> {
            created.incrementAndGet();
            RecordingStreamingChatModel client = new RecordingStreamingChatModel();
            clients.put(deployment, client);
            return client;
        });

        // 调用：同一部署名两次（一次带空白），另一部署名一次
        model.chat(request("gpt-4o"), null);
        model.chat(request(" gpt-4o "), null);
        model.chat(request("gpt-4o-mini"), null);
        // 断言：同一部署名复用客户端，不同部署名各自创建
        assertEquals(2, created.get());
        assertEquals(2, clients.get("gpt-4o").requests.size());
        assertEquals(1, clients.get("gpt-4o-mini").requests.size());
    }

    @Test
    public void testGetOrCreateEmbeddingModel_azureRootUrl() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startEmbeddingsServer(requests);
        try {
            // 准备参数：根地址，带自定义 Header
            String apiKey = fakeApiKey();
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            EmbeddingModel model = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url,
                    ImmutableMap.of("X-Trace", "trace-1"), "text-embedding-3-small");

            // 调用
            Embedding embedding = model.embed("你好").content();
            // 断言：请求发到部署路径，带 api-version；请求体的 model 为部署名；api-key 鉴权，不发送 Authorization
            assertArrayEquals(new float[]{0.1F, 0.2F}, embedding.vector());
            assertEquals(1, requests.size());
            RecordedRequest request = requests.get(0);
            assertEquals("/openai/deployments/text-embedding-3-small/embeddings", request.path());
            assertEquals("api-version=2024-10-21", request.query());
            assertEquals("text-embedding-3-small", request.body().path("model").asText());
            assertEquals(apiKey, request.header("api-key"));
            assertEquals("trace-1", request.header("x-trace"));
            assertNull(request.header("authorization"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateEmbeddingModel_azureV1Url() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startEmbeddingsServer(requests);
        try {
            // 准备参数：v1 接口地址
            String apiKey = fakeApiKey();
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/v1";
            EmbeddingModel model = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null,
                    "text-embedding-3-small");

            // 调用
            model.embed("你好");
            // 断言：请求发到 {endpoint}/embeddings，不带 api-version，请求体的 model 为部署名
            assertEquals(1, requests.size());
            assertEquals("/openai/v1/embeddings", requests.get(0).path());
            assertNull(requests.get(0).query());
            assertEquals("text-embedding-3-small", requests.get(0).body().path("model").asText());
            assertEquals(apiKey, requests.get(0).header("api-key"));
            assertNull(requests.get(0).header("authorization"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateEmbeddingModel_azureCacheAndInvalid() {
        // 准备参数
        String apiKey = fakeApiKey();
        String url = "https://demo.openai.azure.com";

        // 调用
        EmbeddingModel first = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null, "emb-a");
        EmbeddingModel second = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null, "emb-a");
        EmbeddingModel otherDeployment = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null,
                "emb-b");
        EmbeddingModel otherHeaders = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url,
                ImmutableMap.of("X-Trace", "trace-1"), "emb-a");
        // 断言：同一配置复用；部署名、Header 不同时各自创建
        assertSame(first, second);
        assertNotSame(first, otherDeployment);
        assertNotSame(first, otherHeaders);
        // 断言：部署名为空、endpoint 为空或带查询参数时直接拒绝
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, url, null, " "));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, null, null, "emb-a"));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, url + "?api-version=2024-10-21", null, "emb-a"));
    }

    @Test
    public void testBuildChatRequestParameters_anthropicReasoning() {
        // 调用
        ChatRequestParameters plain = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                0.7, 2048, null, null, null);
        ChatRequestParameters typeOnly = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                0.7, 2048, anthropicReasoning(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, null, null), null, null);
        ChatRequestParameters effortOnly = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                0.7, 2048, anthropicReasoning(null, null, "high"), null, null);
        ChatRequestParameters both = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                0.7, 2048, anthropicReasoning(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, "summarized", "low"), null, null);
        // 断言：没有 display、effort 时仍是原生参数
        assertInstanceOf(AnthropicChatRequestParameters.class, plain);
        assertInstanceOf(AnthropicChatRequestParameters.class, typeOnly);
        assertEquals(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, ((AnthropicChatRequestParameters) typeOnly).thinkingType());
        // 断言：只有 effort 时同样携带
        AnthropicReasoningChatRequestParameters effortParameters = assertInstanceOf(
                AnthropicReasoningChatRequestParameters.class, effortOnly);
        assertNull(effortParameters.getThinkingDisplay());
        assertEquals("high", effortParameters.getEffort());
        assertNull(effortParameters.getDelegate().thinkingType());
        // 断言：已配置思考时不发送模型上的默认温度
        AnthropicReasoningChatRequestParameters bothParameters = assertInstanceOf(
                AnthropicReasoningChatRequestParameters.class, both);
        assertEquals("summarized", bothParameters.getThinkingDisplay());
        assertEquals("low", bothParameters.getEffort());
        assertEquals(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, bothParameters.getDelegate().thinkingType());
        assertNull(bothParameters.temperature());
        assertEquals("claude-opus-4-7", bothParameters.modelName());
        assertEquals(2048, bothParameters.maxOutputTokens());
    }

    @Test
    public void testApplyTools_anthropicReasoningKept() {
        // 准备参数
        ChatRequestParameters parameters = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                null, 2048, anthropicReasoning(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, "summarized", "low"), null, null);

        // 调用
        ChatRequestParameters result = AiChatUtils.applyTools(parameters, Collections.singletonList(weatherTool()), null, null);
        // 断言：合并工具定义后仍携带 display、effort 与原生参数
        AnthropicReasoningChatRequestParameters reasoning = assertInstanceOf(AnthropicReasoningChatRequestParameters.class, result);
        assertEquals("summarized", reasoning.getThinkingDisplay());
        assertEquals("low", reasoning.getEffort());
        assertEquals(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, reasoning.getDelegate().thinkingType());
        assertEquals(1, reasoning.toolSpecifications().size());
        assertEquals("get_weather", reasoning.getDelegate().toolSpecifications().get(0).name());
    }

    @Test
    public void testAnthropicReasoningStreamingChatModel_route() {
        // 准备参数：按 display、effort 创建记录请求的桩模型
        RecordingStreamingChatModel delegate = new RecordingStreamingChatModel();
        Map<AnthropicReasoningStreamingChatModel.ClientKey, RecordingStreamingChatModel> clients = new HashMap<>();
        AtomicInteger created = new AtomicInteger();
        AnthropicReasoningStreamingChatModel model = new AnthropicReasoningStreamingChatModel(delegate, key -> {
            created.incrementAndGet();
            RecordingStreamingChatModel client = new RecordingStreamingChatModel();
            clients.put(key, client);
            return client;
        });
        AnthropicChatRequestParameters adaptive = AnthropicChatRequestParameters.builder().modelName("claude-opus-4-7")
                .thinkingType(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE).build();
        AnthropicChatRequestParameters structured = AnthropicChatRequestParameters.builder().modelName("claude-opus-4-7")
                .responseFormat(ResponseFormat.builder().type(ResponseFormatType.JSON).jsonSchema(JsonSchema.builder()
                        .name("result").rootElement(JsonObjectSchema.builder().addStringProperty("answer").build())
                        .build()).build()).build();

        // 调用
        model.chat(reasoningRequest(adaptive, "summarized", "low"), null);
        model.chat(reasoningRequest(adaptive, "summarized", "low"), null);
        model.chat(reasoningRequest(adaptive, null, "high"), null);
        model.chat(reasoningRequest(structured, null, "high"), null);
        model.chat(request("claude-opus-4-7"), null);
        // 断言：同一组 display、effort 复用客户端，不同组合各自创建；客户端收到的是原生参数
        assertEquals(2, created.get());
        RecordingStreamingChatModel summarizedLow = clients.get(
                new AnthropicReasoningStreamingChatModel.ClientKey("summarized", "low"));
        assertEquals(2, summarizedLow.requests.size());
        AnthropicChatRequestParameters sent = assertInstanceOf(AnthropicChatRequestParameters.class,
                summarizedLow.requests.get(0).parameters());
        assertEquals(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, sent.thinkingType());
        assertEquals(MESSAGES, summarizedLow.requests.get(0).messages());
        assertEquals(1, clients.get(new AnthropicReasoningStreamingChatModel.ClientKey(null, "high")).requests.size());
        // 断言：结构化输出已占用 output_config 时不发送 effort，与普通请求一样交给不带 display、effort 的客户端
        assertEquals(2, delegate.requests.size());
        assertInstanceOf(AnthropicChatRequestParameters.class, delegate.requests.get(0).parameters());
        assertNotNull(delegate.requests.get(0).parameters().responseFormat());
    }

    @Test
    public void testGetOrCreateChatModel_anthropicReasoningRequest() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startAnthropicServer(requests);
        try {
            // 准备参数：同一模型实例交替发送不同的 display、effort 组合
            StreamingChatModel model = modelFactory.getOrCreateChatModel(AiPlatformEnum.ANTHROPIC, fakeApiKey(),
                    "http://127.0.0.1:" + server.getAddress().getPort(), null, null);
            ChatRequestParameters both = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                    0.7, 2048, anthropicReasoning(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, "summarized", "low"), null, null);
            ChatRequestParameters effortOnly = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                    0.7, 2048, anthropicReasoning(null, null, "high"), null, null);
            ChatRequestParameters plain = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                    0.7, 2048, null, null, null);
            ChatRequestParameters displayOnly = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.ANTHROPIC, "claude-opus-4-7",
                    0.7, 2048, anthropicReasoning(AiReasoningUtils.ANTHROPIC_THINKING_ADAPTIVE, "omitted", null), null, null);
            ChatRequestParameters bothWithTools = AiChatUtils.applyTools(both, Collections.singletonList(weatherTool()),
                    null, null);

            // 调用
            AiChatUtils.call(model, MESSAGES, both);
            AiChatUtils.call(model, MESSAGES, effortOnly);
            AiChatUtils.call(model, MESSAGES, plain);
            AiChatUtils.call(model, MESSAGES, displayOnly);
            AiChatUtils.call(model, MESSAGES, bothWithTools);
            // 断言：thinking.display 随 thinking 发出，output_config.effort 在请求体顶层
            assertEquals(5, requests.size());
            assertEquals("/v1/messages", requests.get(0).path());
            JsonNode bothBody = requests.get(0).body();
            assertEquals("adaptive", bothBody.path("thinking").path("type").asText());
            assertEquals("summarized", bothBody.path("thinking").path("display").asText());
            assertEquals("low", bothBody.path("output_config").path("effort").asText());
            assertFalse(bothBody.has("temperature"));
            // 断言：只有 effort 时同样发出，不带 thinking
            JsonNode effortBody = requests.get(1).body();
            assertFalse(effortBody.has("thinking"));
            assertEquals("high", effortBody.path("output_config").path("effort").asText());
            // 断言：不同请求互不影响，普通请求不带上一次的 display、effort
            JsonNode plainBody = requests.get(2).body();
            assertFalse(plainBody.has("thinking"));
            assertFalse(plainBody.has("output_config"));
            assertEquals(0.7, plainBody.path("temperature").asDouble(), 1e-9);
            JsonNode displayBody = requests.get(3).body();
            assertEquals("omitted", displayBody.path("thinking").path("display").asText());
            assertFalse(displayBody.has("output_config"));
            // 断言：合并工具定义后仍发送 display、effort
            JsonNode toolsBody = requests.get(4).body();
            assertEquals("get_weather", toolsBody.path("tools").path(0).path("name").asText());
            assertEquals("summarized", toolsBody.path("thinking").path("display").asText());
            assertEquals("low", toolsBody.path("output_config").path("effort").asText());
        } finally {
            server.stop(0);
        }
    }

    /**
     * 构建 Anthropic 的思考参数
     *
     * @param type    thinking.type，为空时不配置 thinking
     * @param display thinking.display，可为空
     * @param effort  output_config.effort，为空时不配置 output_config
     */
    private static Map<String, Object> anthropicReasoning(String type, String display, String effort) {
        Map<String, Object> reasoningOptions = new LinkedHashMap<>();
        if (type != null) {
            Map<String, Object> thinking = new LinkedHashMap<>();
            thinking.put(AiReasoningUtils.ANTHROPIC_THINKING_TYPE, type);
            if (display != null) {
                thinking.put(AiReasoningUtils.ANTHROPIC_THINKING_DISPLAY, display);
            }
            reasoningOptions.put(AiReasoningUtils.ANTHROPIC_THINKING, thinking);
        }
        if (effort != null) {
            reasoningOptions.put(AiReasoningUtils.ANTHROPIC_OUTPUT_CONFIG,
                    Collections.singletonMap(AiReasoningUtils.ANTHROPIC_EFFORT, effort));
        }
        return reasoningOptions;
    }

    private static ChatRequest reasoningRequest(AnthropicChatRequestParameters parameters, String display, String effort) {
        return ChatRequest.builder().messages(MESSAGES)
                .parameters(new AnthropicReasoningChatRequestParameters(parameters, display, effort)).build();
    }

    private static ToolSpecification weatherTool() {
        return ToolSpecification.builder().name("get_weather").description("查询天气")
                .parameters(JsonObjectSchema.builder().addStringProperty("city").required("city").build()).build();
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
        String sse = "data: {\"id\":\"chatcmpl-1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"stub\","
                + "\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"id\":\"chatcmpl-1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"stub\","
                + "\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: [DONE]\n\n";
        return startServer(requests, "text/event-stream", sse);
    }

    /**
     * 启动本机临时端口的 OpenAI Responses 流式接口：记录请求，固定返回文本 ok
     */
    private static HttpServer startResponsesServer(List<RecordedRequest> requests) throws IOException {
        return startServer(requests, "text/event-stream",
                OpenAiResponsesSseFixture.response("resp_1", "stub").text("msg_1", "ok").completed(1, 0, 1, 0));
    }

    /**
     * 启动本机临时端口的 Ollama /api/chat 流式接口（NDJSON）：记录请求，固定返回文本 ok
     */
    private static HttpServer startOllamaServer(List<RecordedRequest> requests) throws IOException {
        String ndjson = "{\"model\":\"stub\",\"created_at\":\"2026-01-01T00:00:00Z\","
                + "\"message\":{\"role\":\"assistant\",\"content\":\"ok\"},\"done\":false}\n"
                + "{\"model\":\"stub\",\"created_at\":\"2026-01-01T00:00:00Z\","
                + "\"message\":{\"role\":\"assistant\",\"content\":\"\"},\"done\":true,\"done_reason\":\"stop\","
                + "\"prompt_eval_count\":1,\"eval_count\":1}\n";
        return startServer(requests, "application/x-ndjson", ndjson);
    }

    /**
     * 启动本机临时端口的 Embeddings 接口：记录请求，固定返回一个二维向量
     */
    private static HttpServer startEmbeddingsServer(List<RecordedRequest> requests) throws IOException {
        return startServer(requests, "application/json", "{\"object\":\"list\",\"model\":\"stub\",\"data\":[{\"object\":"
                + "\"embedding\",\"index\":0,\"embedding\":[0.1,0.2]}],\"usage\":{\"prompt_tokens\":1,\"total_tokens\":1}}");
    }

    /**
     * 启动本机临时端口的 Anthropic Messages 流式接口：记录请求，固定返回文本 ok
     */
    private static HttpServer startAnthropicServer(List<RecordedRequest> requests) throws IOException {
        String sse = event("message_start", "{\"type\":\"message_start\",\"message\":{\"id\":\"msg_1\",\"type\":\"message\","
                + "\"role\":\"assistant\",\"model\":\"stub\",\"content\":[],\"stop_reason\":null,\"stop_sequence\":null,"
                + "\"usage\":{\"input_tokens\":3,\"output_tokens\":0}}}")
                + event("content_block_start", "{\"type\":\"content_block_start\",\"index\":0,"
                + "\"content_block\":{\"type\":\"text\",\"text\":\"\"}}")
                + event("content_block_delta", "{\"type\":\"content_block_delta\",\"index\":0,"
                + "\"delta\":{\"type\":\"text_delta\",\"text\":\"ok\"}}")
                + event("content_block_stop", "{\"type\":\"content_block_stop\",\"index\":0}")
                + event("message_delta", "{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\","
                + "\"stop_sequence\":null},\"usage\":{\"output_tokens\":1}}")
                + event("message_stop", "{\"type\":\"message_stop\"}");
        return startServer(requests, "text/event-stream", sse);
    }

    private static String event(String name, String data) {
        return "event: " + name + "\ndata: " + data + "\n\n";
    }

    /**
     * 启动本机临时端口的 HTTP 服务：记录请求的路径、查询参数、Header（名称小写）与请求体，固定返回给定内容
     */
    private static HttpServer startServer(List<RecordedRequest> requests, String contentType, String content)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
            Map<String, String> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values.get(0)));
            requests.add(new RecordedRequest(exchange.getRequestURI().getRawPath(), exchange.getRequestURI().getRawQuery(),
                    headers, OBJECT_MAPPER.readTree(new String(body, StandardCharsets.UTF_8))));
            byte[] response = content.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", contentType);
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
     * @param path    请求路径原文（未解码）
     * @param query   查询参数原文，没有时为空
     * @param headers 请求 Header，名称小写
     * @param body    请求体
     */
    @Value
    @Accessors(fluent = true)
    private static class RecordedRequest {

        /**
         * 请求路径
         */
        String path;
        /**
         * 查询参数
         */
        String query;
        /**
         * 请求头
         */
        Map<String, String> headers;
        /**
         * 请求内容
         */
        JsonNode body;

        String header(String name) {
            return headers.get(name);
        }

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
