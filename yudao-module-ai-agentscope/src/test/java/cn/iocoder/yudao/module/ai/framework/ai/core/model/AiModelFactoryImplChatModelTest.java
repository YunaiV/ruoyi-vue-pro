package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.baichuan.BaiChuanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.doubao.DouBaoChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.gemini.GeminiChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.grok.GrokChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.hunyuan.HunYuanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.mimo.MiMoChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.minimax.MiniMaxChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.moonshot.MoonshotChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowApiConstants;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.siliconflow.SiliconFlowChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.stepfun.StepFunChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.xinghuo.XingHuoChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.yiyan.YiYanChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.zhipu.ZhiPuChatModel;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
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
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl} 的单元测试类：OpenAI 兼容协议的 13 家供应商封装为独立的 XxxChatModel 后，工厂的路由与实际发出的请求
 *
 * 替换 AgentScope 的默认传输层，记录请求，不发网络请求；Azure 另有一个用例换回默认传输层，请求本机临时端口，核对实际发出的路径与 Header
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
    public void testGetOrCreateChatModel_azureInvalidUrl() {
        // 调用，并断言：Azure 未填写 endpoint、endpoint 带查询参数时直接拒绝，不回落到 OpenAI 官方地址
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), " ", null, null));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE,
                fakeApiKey(), "https://demo.openai.azure.com?api-version=2024-10-21", null, null));
        // 断言：没有发出任何请求，密钥不会带到其它域名
        assertTrue(recordingTransport.requests.isEmpty());
    }

    @Test
    public void testGetOrCreateChatModel_azureRootUrl() throws IOException {
        // 准备参数：根地址带 /openai 与末尾斜杠；供应商 Header 带同名（大小写不同）的 api-key，以密钥为准
        String apiKey = fakeApiKey();
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, apiKey, "https://demo.openai.azure.com/openai/",
                ImmutableMap.of("X-Trace", "trace-1", "API-KEY", "header-key"), null);

        // 调用：同一实例先后请求两个部署名，其中一个带首尾空白与空格
        stream(model, GenerateOptions.builder().modelName("gpt-4o-prod").build());
        stream(model, GenerateOptions.builder().modelName(" my deploy ").build());
        // 断言：按每次请求的部署名路由，去掉末尾的 /openai，带支持推理模型的 api-version；请求体的 model 为部署名
        assertEquals(2, recordingTransport.requests.size());
        HttpRequest first = recordingTransport.requests.get(0);
        assertEquals("https://demo.openai.azure.com/openai/deployments/gpt-4o-prod/chat/completions"
                + "?api-version=2025-04-01-preview", first.getUrl());
        assertEquals("gpt-4o-prod", body(first).path("model").asText());
        // 断言：部署名去掉首尾空白，空格只编码一次
        assertEquals("https://demo.openai.azure.com/openai/deployments/my%20deploy/chat/completions"
                + "?api-version=2025-04-01-preview", recordingTransport.requests.get(1).getUrl());
        // 断言：api-key 以密钥为准且只发一个，不发送 Authorization；自定义 Header 原样发送
        for (HttpRequest request : recordingTransport.requests) {
            assertEquals(apiKey, request.getHeaders().get("api-key"));
            assertFalse(request.getHeaders().containsKey("API-KEY"));
            assertEquals("trace-1", request.getHeaders().get("X-Trace"));
            assertNull(request.getHeaders().get("Authorization"));
        }
    }

    @Test
    public void testGetOrCreateChatModel_azureOpenAiHost() throws IOException {
        // 准备参数：主机名为 openai 的根地址，以及路径为 /v1 的根地址
        Model root = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, fakeApiKey(), "http://openai/", null, null);
        Model v1Like = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, fakeApiKey(), "http://openai/v1", null, null);

        // 调用
        stream(root, GenerateOptions.builder().modelName("gpt-4o").build());
        stream(v1Like, GenerateOptions.builder().modelName("gpt-4o").build());
        // 断言：只对路径匹配 /openai、/openai/v1：不裁主机名，http://openai/v1 仍按根地址走部署路径
        assertEquals("http://openai/openai/deployments/gpt-4o/chat/completions?api-version=2025-04-01-preview",
                recordingTransport.requests.get(0).getUrl());
        assertEquals("http://openai/v1/openai/deployments/gpt-4o/chat/completions?api-version=2025-04-01-preview",
                recordingTransport.requests.get(1).getUrl());
    }

    @Test
    public void testGetOrCreateChatModel_azureLocalServer() throws Exception {
        // 准备参数：换回默认传输层（模型构建时取用），请求发到本机临时端口
        HttpTransportFactory.setDefault(originalTransport);
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startChatCompletionsServer(requests);
        try {
            String apiKey = fakeApiKey();
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/";
            Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, apiKey, url,
                    ImmutableMap.of("X-Trace", "trace-1", "API-KEY", "header-key"), null);

            // 调用
            stream(model, GenerateOptions.builder().modelName(" my deploy ").build());
            // 断言：实际请求的路径里部署名只编码一次，带 api-version
            assertEquals(1, requests.size());
            RecordedRequest request = requests.get(0);
            assertEquals("/openai/deployments/my%20deploy/chat/completions", request.path());
            assertEquals("api-version=2025-04-01-preview", request.query());
            // 断言：api-key 以密钥为准且只发一个，不发送 Authorization；自定义 Header 原样发送
            assertEquals(Collections.singletonList(apiKey), request.headers().get("api-key"));
            assertEquals(Collections.singletonList("trace-1"), request.headers().get("x-trace"));
            assertNull(request.headers().get("authorization"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateChatModel_azureV1Url() throws IOException {
        // 准备参数：v1 接口地址
        String apiKey = fakeApiKey();
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, apiKey,
                "https://demo.openai.azure.com/openai/v1/", null, null);

        // 调用
        stream(model, GenerateOptions.builder().modelName("gpt-4o-prod").build());
        // 断言：请求发到 {endpoint}/chat/completions，不带 api-version，请求体的 model 为部署名；api-key 鉴权
        HttpRequest request = lastRequest();
        assertEquals("https://demo.openai.azure.com/openai/v1/chat/completions", request.getUrl());
        assertEquals("gpt-4o-prod", body(request).path("model").asText());
        assertEquals(apiKey, request.getHeaders().get("api-key"));
        assertNull(request.getHeaders().get("Authorization"));
    }

    @Test
    public void testGetOrCreateChatModel_azureInvalidDeployment() {
        // 准备参数
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.AZURE, fakeApiKey(),
                "https://demo.openai.azure.com", null, null);

        // 调用，并断言：根地址的请求没有部署名、部署名为相对路径或带斜杠时拒绝，不发出请求
        assertThrows(IllegalArgumentException.class, () -> AiChatUtils.streamText(model, MESSAGES, null)
                .collectList().block(Duration.ofSeconds(20)));
        assertThrows(IllegalArgumentException.class, () -> AiChatUtils.streamText(model, MESSAGES,
                GenerateOptions.builder().modelName(" ").build()).collectList().block(Duration.ofSeconds(20)));
        assertThrows(IllegalArgumentException.class, () -> AiChatUtils.streamText(model, MESSAGES,
                GenerateOptions.builder().modelName("..").build()).collectList().block(Duration.ofSeconds(20)));
        assertThrows(IllegalArgumentException.class, () -> AiChatUtils.streamText(model, MESSAGES,
                GenerateOptions.builder().modelName("a/b").build()).collectList().block(Duration.ofSeconds(20)));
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
    public void testGetOrCreateChatModel_ollamaSpecificTool() throws IOException {
        // 准备参数：两个工具，指定其中一个
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, fakeApiKey(), null, null, null);
        List<ToolSchema> tools = ImmutableList.of(ToolSchema.builder().name("order_query").description("测试").build(),
                ToolSchema.builder().name("weather").description("测试").build());
        GenerateOptions options = AiChatUtils.applyToolChoice(GenerateOptions.builder().modelName("qwen3").build(), tools,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query");

        // 调用：只核对发出的请求，桩响应不是 Ollama 格式，解析结果忽略
        model.stream(MESSAGES, tools, options).onErrorResume(e -> Flux.empty()).blockLast(Duration.ofSeconds(20));
        // 断言：Ollama 没有 tool_choice，只下发指定的工具，不发送 tool_choice
        JsonNode body = body(lastRequest());
        assertEquals(1, body.path("tools").size());
        assertEquals("order_query", body.path("tools").path(0).path("function").path("name").asText());
        assertTrue(body.path("tool_choice").isMissingNode());
    }

    @Test
    public void testGetOrCreateChatModel_ollamaNoneAndRequiredTool() throws IOException {
        // 准备参数：两个工具，不使用、必须使用各一次
        Model model = modelFactory.getOrCreateChatModel(AiPlatformEnum.OLLAMA, fakeApiKey(), null, null, null);
        List<ToolSchema> tools = ImmutableList.of(ToolSchema.builder().name("order_query").description("测试").build(),
                ToolSchema.builder().name("weather").description("测试").build());
        GenerateOptions none = AiChatUtils.applyToolChoice(GenerateOptions.builder().modelName("qwen3").build(), tools,
                AiToolChoiceStrategyEnum.NONE.getStrategy(), null);
        GenerateOptions required = AiChatUtils.applyToolChoice(GenerateOptions.builder().modelName("qwen3").build(), tools,
                AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);

        // 调用：只核对发出的请求，桩响应不是 Ollama 格式，解析结果忽略
        model.stream(MESSAGES, tools, none).onErrorResume(e -> Flux.empty()).blockLast(Duration.ofSeconds(20));
        model.stream(MESSAGES, tools, required).onErrorResume(e -> Flux.empty()).blockLast(Duration.ofSeconds(20));
        // 断言：不使用时不下发工具，也不发送 tool_choice
        JsonNode noneBody = body(recordingTransport.requests.get(0));
        assertTrue(noneBody.path("tools").isMissingNode());
        assertTrue(noneBody.path("tool_choice").isMissingNode());
        // 断言：必须使用保持原有行为，下发全部工具
        assertEquals(2, body(recordingTransport.requests.get(1)).path("tools").size());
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
     * 启动本机临时端口的 Chat Completions 流式接口：记录请求的路径、查询参数、Header（名称小写）与请求体，固定返回文本 ok
     */
    private static HttpServer startChatCompletionsServer(List<RecordedRequest> requests) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
            Map<String, List<String>> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values));
            requests.add(new RecordedRequest(exchange.getRequestURI().getRawPath(), exchange.getRequestURI().getRawQuery(),
                    headers, OBJECT_MAPPER.readTree(new String(body, StandardCharsets.UTF_8))));
            String sse = "data: " + RecordingHttpTransport.CHUNK_CONTENT + "\n\n"
                    + "data: " + RecordingHttpTransport.CHUNK_FINISH + "\n\n"
                    + "data: " + RecordingHttpTransport.SSE_DONE + "\n\n";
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

        String path;
        String query;
        Map<String, List<String>> headers;
        JsonNode body;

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
