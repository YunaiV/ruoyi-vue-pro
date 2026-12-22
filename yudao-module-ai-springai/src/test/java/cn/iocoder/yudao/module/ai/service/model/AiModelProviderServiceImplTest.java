package cn.iocoder.yudao.module.ai.service.model;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderImportModelsReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactory;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelProviderMapper;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.openai.core.http.Headers;
import com.openai.errors.UnauthorizedException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * {@link AiModelProviderServiceImpl} 的单元测试：重点覆盖密钥脱敏后的保存规则
 *
 * @author 芋道源码
 */
public class AiModelProviderServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROVIDER_ID = 1L;
    private static final String API_KEY = "sk-abcdefghijklmnopqrstuvwxyz";
    /**
     * 本机不可达的接口地址
     */
    private static final String UNREACHABLE_BASE_URL = "http://127.0.0.1:1/v1";

    @InjectMocks
    private AiModelProviderServiceImpl modelProviderService;

    @Mock
    private AiModelProviderMapper modelProviderMapper;
    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiModelFactory modelFactory;

    @Test
    public void testCreateModelProvider_success() {
        modelProviderService.createModelProvider(buildSaveReqVO(null).setApiKey(API_KEY));

        ArgumentCaptor<AiModelProviderDO> captor = ArgumentCaptor.forClass(AiModelProviderDO.class);
        verify(modelProviderMapper).insert(captor.capture());
        // 存储保持原文，不保存脱敏值
        assertEquals(API_KEY, captor.getValue().getApiKey());
    }

    @Test
    public void testCreateModelProvider_apiKeyRequired() {
        assertServiceException(() -> modelProviderService.createModelProvider(buildSaveReqVO(null).setApiKey("")),
                MODEL_PROVIDER_API_KEY_REQUIRED);
        verify(modelProviderMapper, never()).insert(any(AiModelProviderDO.class));
    }

    @Test
    public void testUpdateModelProvider_keepApiKeyWhenBlank() {
        mockProvider();
        modelProviderService.updateModelProvider(buildSaveReqVO(PROVIDER_ID).setApiKey(null));
        assertNull(captureUpdate().getApiKey()); // null 不更新该字段
    }

    @Test
    public void testUpdateModelProvider_keepApiKeyWhenMasked() {
        mockProvider();
        modelProviderService.updateModelProvider(buildSaveReqVO(PROVIDER_ID).setApiKey(AiCommonUtils.maskApiKey(API_KEY)));
        assertNull(captureUpdate().getApiKey());
    }

    @Test
    public void testUpdateModelProvider_changeApiKey() {
        mockProvider();
        modelProviderService.updateModelProvider(buildSaveReqVO(PROVIDER_ID).setApiKey("sk-new-key-0000"));
        assertEquals("sk-new-key-0000", captureUpdate().getApiKey());
    }

    @Test
    public void testUpdateModelProvider_syncPlatform() {
        mockProvider();
        modelProviderService.updateModelProvider(buildSaveReqVO(PROVIDER_ID).setPlatform("DeepSeek"));
        verify(modelMapper).updateByProviderId(eq(PROVIDER_ID), argThat(model -> "DeepSeek".equals(model.getPlatform())));
    }

    @Test
    public void testUpdateModelProvider_notExists() {
        assertServiceException(() -> modelProviderService.updateModelProvider(buildSaveReqVO(PROVIDER_ID)),
                MODEL_PROVIDER_NOT_EXISTS);
    }

    @Test
    public void testDeleteModelProvider_hasModel() {
        mockProvider();
        when(modelMapper.selectCountByProviderId(PROVIDER_ID)).thenReturn(1L);
        assertServiceException(() -> modelProviderService.deleteModelProvider(PROVIDER_ID), MODEL_PROVIDER_HAS_MODEL);
        verify(modelProviderMapper, never()).deleteById(anyLong());
    }

    @Test
    public void testDeleteModelProvider_success() {
        mockProvider();
        when(modelMapper.selectCountByProviderId(PROVIDER_ID)).thenReturn(0L);

        modelProviderService.deleteModelProvider(PROVIDER_ID);
        verify(modelProviderMapper).deleteById(PROVIDER_ID);
    }

    @Test
    public void testCreateAndUpdateModelProvider_headers() {
        // 创建：Header 去掉键两侧空白，保留顺序与占位符
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(" X-Z ", "${AI_HEADER_TOKEN}");
        headers.put("X-A", "{session}");
        modelProviderService.createModelProvider(buildSaveReqVO(null).setApiKey(API_KEY).setHeaders(headers));
        ArgumentCaptor<AiModelProviderDO> insertCaptor = ArgumentCaptor.forClass(AiModelProviderDO.class);
        verify(modelProviderMapper).insert(insertCaptor.capture());
        Map<String, String> created = insertCaptor.getValue().getHeaders();
        assertEquals(ImmutableList.of("X-Z", "X-A"), ImmutableList.copyOf(created.keySet()));
        assertEquals("${AI_HEADER_TOKEN}", created.get("X-Z"));
        assertEquals("{session}", created.get("X-A"));
    }

    @Test
    public void testTestModelProvider_notExists() {
        assertServiceException(() -> modelProviderService.testModelProvider(PROVIDER_ID), MODEL_PROVIDER_NOT_EXISTS);
    }

    @Test
    public void testTestModelProvider_urlEmptyUsesSdkDefault() {
        // mock 方法：未填写地址
        mockProvider();
        ChatModel chatModel = mock(ChatModel.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, null, null, null)).thenReturn(chatModel);

        // 调用：不要求地址，由 SDK 使用默认地址
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言
        assertTrue(result.getConnectable());
        assertEquals(200, result.getHttpCode());
        verify(chatModel).call(any(Prompt.class));
        // 拉取模型列表请求 GET /models，仍需要地址
        assertServiceException(() -> modelProviderService.getRemoteModelList(PROVIDER_ID), MODEL_PROVIDER_URL_EMPTY);
    }

    @Test
    public void testTestModelProvider_success() {
        // mock 方法
        Map<String, String> headers = ImmutableMap.of("X-App", "yudao", "X-Session", "{session}");
        mockProvider("https://api.example.com/v1", API_KEY, headers);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, "https://api.example.com/v1",
                headers, null)).thenReturn(chatModel);

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：用供应商自己的密钥、地址、Header 创建客户端，无会话
        assertTrue(result.getConnectable());
        assertEquals(200, result.getHttpCode());
        assertNotNull(result.getElapsedMs());
        assertEquals("连通正常：对话调用成功（SDK 默认模型）", result.getMessage());
        // 断言：按供应商查询启用的对话模型，没有时不指定模型，使用 SDK 默认模型
        verify(modelMapper).selectFirstByProviderIdAndTypeAndStatus(eq(PROVIDER_ID),
                eq(AiModelTypeEnum.CHAT.getType()), eq(CommonStatusEnum.ENABLE.getStatus()));
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        Prompt prompt = promptCaptor.getValue();
        assertEquals("hi", prompt.getContents());
        assertTrue(prompt.getOptions() == null || prompt.getOptions().getModel() == null);
    }

    @Test
    public void testTestModelProvider_enabledChatModel() {
        // mock 数据
        mockProvider("https://api.example.com/v1", API_KEY, null);
        // mock 方法：供应商下启用的对话模型
        mockEnabledChatModel("gpt-4o-mini");
        ChatModel chatModel = mock(ChatModel.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, "https://api.example.com/v1",
                null, null)).thenReturn(chatModel);

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：提示带上实际使用的模型
        assertTrue(result.getConnectable());
        assertEquals(200, result.getHttpCode());
        assertEquals("连通正常：对话调用成功（模型(gpt-4o-mini)）", result.getMessage());
        // 断言：Prompt 带上选定的模型，ChatOptions 是平台自己的类型
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        assertEquals("hi", promptCaptor.getValue().getContents());
        OpenAiChatOptions options = assertInstanceOf(OpenAiChatOptions.class, promptCaptor.getValue().getOptions());
        assertEquals("gpt-4o-mini", options.getModel());
    }

    @Test
    public void testTestModelProvider_enabledChatModelAllPlatforms() {
        // 准备参数：所有支持对话的平台
        List<AiPlatformEnum> platforms = ImmutableList.of(AiPlatformEnum.ALIBABA, AiPlatformEnum.DEEPSEEK, AiPlatformEnum.BYTEDANCE,
                AiPlatformEnum.TENCENT, AiPlatformEnum.SILICONFLOW, AiPlatformEnum.BAIDU, AiPlatformEnum.ZHIPU,
                AiPlatformEnum.IFLYTEK, AiPlatformEnum.MINIMAX, AiPlatformEnum.MOONSHOT, AiPlatformEnum.BAICHUAN,
                AiPlatformEnum.STEPFUN, AiPlatformEnum.XIAOMI, AiPlatformEnum.OPENAI, AiPlatformEnum.GEMINI,
                AiPlatformEnum.GROK, AiPlatformEnum.AZURE, AiPlatformEnum.ANTHROPIC, AiPlatformEnum.OLLAMA);
        for (AiPlatformEnum platform : platforms) {
            // mock 方法
            String modelName = "model-" + platform.getPlatform().toLowerCase();
            when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                    .setPlatform(platform.getPlatform()).setApiKey(API_KEY));
            mockEnabledChatModel(modelName);
            ChatModel chatModel = mock(ChatModel.class);
            when(modelFactory.getOrCreateChatModel(any(), any(), any(), any(), any())).thenReturn(chatModel);

            // 调用
            AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
            // 断言：每个平台的 Prompt 都带上选定的模型
            assertTrue(result.getConnectable(), platform.getPlatform());
            assertEquals("连通正常：对话调用成功（模型(" + modelName + ")）", result.getMessage());
            verify(modelFactory).getOrCreateChatModel(eq(platform), eq(API_KEY), isNull(), isNull(), isNull());
            ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
            verify(chatModel).call(promptCaptor.capture());
            assertNotNull(promptCaptor.getValue().getOptions(), platform.getPlatform());
            assertEquals(modelName, promptCaptor.getValue().getOptions().getModel(), platform.getPlatform());
        }
    }

    @Test
    public void testTestModelProvider_enabledChatModelFail() {
        // mock 数据
        mockProvider("https://api.example.com/v1", API_KEY, null);
        // mock 方法：选定的模型调用失败
        mockEnabledChatModel("gpt-x");
        ChatModel chatModel = mock(ChatModel.class);
        when(modelFactory.getOrCreateChatModel(any(), any(), any(), any(), any())).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenThrow(new NonTransientAiException("404 - model not found"));

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：提示指向实际使用的模型，而不是 SDK 默认模型
        assertFalse(result.getConnectable());
        assertEquals(404, result.getHttpCode());
        assertEquals("调用失败：HTTP 404，请检查服务地址、Header，以及模型(gpt-x)是否可用", result.getMessage());
    }

    @Test
    public void testGetRemoteModelList_success() throws IOException {
        // mock HTTP 服务
        List<Map<String, String>> received = new CopyOnWriteArrayList<>();
        HttpServer server = startModelsServer("/v1/models", received);
        try {
            // mock 数据
            mockProvider(baseUrl(server) + "/v1", API_KEY, null);

            // 调用，并断言
            assertEquals(ImmutableList.of("a", "b"), modelProviderService.getRemoteModelList(PROVIDER_ID));
            assertEquals(1, received.size());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testTestModelProvider_failWithoutHttpCode() {
        // mock 方法：调用失败，没有可信的状态码
        mockProvider(UNREACHABLE_BASE_URL, API_KEY, null);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, UNREACHABLE_BASE_URL, null, null))
                .thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("connect refused, key " + API_KEY));

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：状态码留空，不回传原文
        assertFalse(result.getConnectable());
        assertNull(result.getHttpCode());
        assertTrue(result.getMessage().contains("IllegalStateException"));
        assertTrue(result.getMessage().contains("SDK 默认模型"));
        assertFalse(result.getMessage().contains(API_KEY));
        assertNotNull(result.getElapsedMs());
    }

    @Test
    public void testGetRemoteModelList_unreachable() {
        // mock 数据
        mockProvider(UNREACHABLE_BASE_URL, null, null);

        // 调用，并断言异常
        assertServiceException(() -> modelProviderService.getRemoteModelList(PROVIDER_ID), MODEL_PROVIDER_REMOTE_MODEL_LOAD_FAIL);
    }

    @Test
    public void testGetRemoteModelList_staticHeaders() throws IOException {
        // mock HTTP 服务
        List<Map<String, String>> received = new CopyOnWriteArrayList<>();
        HttpServer server = startModelsServer("/proxy/v1/models", received);
        try {
            // mock 数据：地址末尾带 /；拉取模型不属于会话，带 {session} 的 Header 不发出
            mockProvider(baseUrl(server) + "/proxy/v1/", "synthetic-key", ImmutableMap.of("X-App", "a\"b\\c", "X-Session", "{session}"));

            // 调用
            List<String> models = modelProviderService.getRemoteModelList(PROVIDER_ID);
            // 断言
            assertEquals(ImmutableList.of("a", "b"), models);
            assertEquals(ImmutableList.of(ImmutableMap.of("auth", "Bearer synthetic-key", "app", "a\"b\\c", "session", "null")), received);
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testTestModelProvider_failNotLeaked() {
        // 准备参数：上游错误、异常信息中带有密钥、Header 原文
        String secret = "synthetic-private-token";
        mockProvider("https://api.example.com/v1", secret, ImmutableMap.of("X-Token", secret));
        ChatModel chatModel = mock(ChatModel.class);
        when(modelFactory.getOrCreateChatModel(any(), any(), any(), any(), any())).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class)))
                // Spring AI 错误处理器：“状态码 - 响应”
                .thenThrow(new NonTransientAiException("401 - {\"error\":\"invalid key " + secret + "\"}"))
                // OpenAI 官方 SDK：结构化的状态码
                .thenThrow(UnauthorizedException.builder().headers(Headers.builder().put("X-Token", secret).build()).build())
                // RestClient：被包装的状态码异常
                .thenThrow(new IllegalStateException(secret, HttpClientErrorException.create(HttpStatus.NOT_FOUND,
                        "Not Found", HttpHeaders.EMPTY, secret.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8)));

        // 调用，并断言：取到实际状态码，说明不含原文
        for (int expectedCode : ImmutableList.of(401, 401, 404)) {
            // 调用：依次返回 401、401、404
            AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
            assertFalse(result.getConnectable());
            assertEquals(expectedCode, result.getHttpCode());
            assertTrue(result.getMessage().contains("HTTP " + expectedCode));
            assertFalse(result.getMessage().contains(secret));
        }
    }

    @Test
    public void testTestModelProvider_serviceException() {
        // mock 方法：平台不支持自定义 Header，创建客户端时报业务异常
        mockProvider("https://api.example.com/v1", API_KEY, ImmutableMap.of("X-App", "yudao"));
        when(modelFactory.getOrCreateChatModel(any(), any(), any(), any(), any()))
                .thenThrow(new ServiceException(MODEL_PROVIDER_HEADERS_NOT_SUPPORTED.getCode(), "平台(OpenAI)不支持自定义 Header"));

        // 调用，并断言：业务提示可直接返回，状态码留空
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        assertFalse(result.getConnectable());
        assertNull(result.getHttpCode());
        assertEquals("连通失败：平台(OpenAI)不支持自定义 Header", result.getMessage());
    }

    @Test
    public void testParseRemoteModelList() {
        // 调用，并断言过滤无效模型
        assertEquals(ImmutableList.of("gpt-4o", "qwen3"), AiModelProviderServiceImpl.parseRemoteModelList(
                "{\"data\":[{\"id\":\"gpt-4o\"},{\"id\":\"\"},\"x\",{\"id\":\"qwen3\"}]}"));
        // 调用，并断言空列表
        assertTrue(AiModelProviderServiceImpl.parseRemoteModelList("{\"object\":\"list\"}").isEmpty());
        assertTrue(AiModelProviderServiceImpl.parseRemoteModelList("{\"data\":[]}").isEmpty());
        // 调用，并断言解析失败
        assertNull(AiModelProviderServiceImpl.parseRemoteModelList("{\"data\":{\"id\":\"gpt-4o\"}}"));
        assertNull(AiModelProviderServiceImpl.parseRemoteModelList("not json"));
    }

    @Test
    public void testImportRemoteModels_skipExisting() {
        // mock 方法：b 已存在
        mockProvider();
        when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(ImmutableList.of(new AiModelDO().setModel("b")));
        AiModelProviderImportModelsReqVO reqVO = new AiModelProviderImportModelsReqVO();
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setModels(ImmutableList.of("a", "b", "c", "a", " "));

        // 调用
        int count = modelProviderService.importRemoteModelList(reqVO);
        // 断言：只导入 a、c，默认对话模型、启用，平台随供应商
        assertEquals(2, count);
        ArgumentCaptor<List<AiModelDO>> captor = ArgumentCaptor.forClass(List.class);
        verify(modelMapper).insertBatch(captor.capture());
        List<AiModelDO> list = captor.getValue();
        assertEquals(ImmutableList.of("a", "c"), list.stream().map(AiModelDO::getModel).collect(Collectors.toList()));
        list.forEach(model -> {
            assertEquals(PROVIDER_ID, model.getProviderId());
            assertEquals(AiPlatformEnum.OPENAI.getPlatform(), model.getPlatform());
            assertEquals(AiModelTypeEnum.CHAT.getType(), model.getType());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), model.getStatus());
        });
    }

    @Test
    public void testImportRemoteModels_allExists() {
        // mock 方法
        mockProvider();
        when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(ImmutableList.of(new AiModelDO().setModel("a")));
        AiModelProviderImportModelsReqVO reqVO = new AiModelProviderImportModelsReqVO();
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setModels(ImmutableList.of("a"));

        // 调用，并断言异常
        assertServiceException(() -> modelProviderService.importRemoteModelList(reqVO), MODEL_IMPORT_ALL_EXISTS);
        verify(modelMapper, never()).insertBatch(any());
    }

    @Test
    public void testUpdateModelProvider_nullableFieldsCleared() {
        // 地址、请求头、备注、头像不提交表示清空：交给 updateForSave 显式置空
        mockProvider();
        modelProviderService.updateModelProvider(buildSaveReqVO(PROVIDER_ID));
        AiModelProviderDO updateObj = captureUpdate();
        assertNull(updateObj.getUrl());
        assertNull(updateObj.getHeaders());
        assertNull(updateObj.getRemark());
        assertNull(updateObj.getAvatar());
    }

    @Test
    public void testTestModelProvider_urlNotAllowed() {
        // 非 http(s) 的地址，不发起请求
        for (String url : ImmutableList.of("ftp://api.example.com/v1", "file:///etc/passwd")) {
            when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                    .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setUrl(url).setApiKey(API_KEY));
            assertErrorCode(() -> modelProviderService.testModelProvider(PROVIDER_ID), MODEL_PROVIDER_URL_NOT_ALLOWED);
            assertErrorCode(() -> modelProviderService.getRemoteModelList(PROVIDER_ID), MODEL_PROVIDER_URL_NOT_ALLOWED);
        }
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetRemoteModelList_localDeploymentAllowed() throws IOException {
        // 管理员配置的供应商允许内网：本地部署（127.0.0.1）可用，只有域名时补 /v1
        List<Map<String, String>> received = new CopyOnWriteArrayList<>();
        HttpServer server = startModelsServer("/v1/models", received);
        try {
            when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                    .setPlatform("Ollama").setUrl(baseUrl(server)).setApiKey(API_KEY));

            assertEquals(ImmutableList.of("a", "b"), modelProviderService.getRemoteModelList(PROVIDER_ID));
            assertEquals(1, received.size());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testImportRemoteModels_longModelIdKept() {
        mockProvider();
        when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(ImmutableList.of());
        // 服务层不校验长度：标识原样提交，名称取完整的模型标识，不截断
        String longId = StrUtil.repeat("m", 101);
        String nameLongId = StrUtil.repeat("n", 80);
        AiModelProviderImportModelsReqVO reqVO = new AiModelProviderImportModelsReqVO();
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setModels(ImmutableList.of(longId, nameLongId));

        assertEquals(2, modelProviderService.importRemoteModelList(reqVO));
        ArgumentCaptor<List<AiModelDO>> captor = ArgumentCaptor.forClass(List.class);
        verify(modelMapper).insertBatch(captor.capture());
        List<AiModelDO> list = captor.getValue();
        assertEquals(ImmutableList.of(longId, nameLongId), list.stream().map(AiModelDO::getModel).collect(Collectors.toList()));
        assertEquals(ImmutableList.of(longId, nameLongId), list.stream().map(AiModelDO::getName).collect(Collectors.toList()));
    }

    private void mockProvider() {
        when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                .setName("OpenAI").setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setApiKey(API_KEY).setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    private void mockEnabledChatModel(String model) {
        when(modelMapper.selectFirstByProviderIdAndTypeAndStatus(eq(PROVIDER_ID), eq(AiModelTypeEnum.CHAT.getType()),
                eq(CommonStatusEnum.ENABLE.getStatus()))).thenReturn(new AiModelDO().setModel(model));
    }

    private void mockProvider(String url, String apiKey, Map<String, String> headers) {
        when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                .setName("OpenAI").setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setUrl(url).setApiKey(apiKey).setHeaders(headers)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    /**
     * 启动本机 HTTP 服务：GET {path} 返回模型 a、b，并记录请求的鉴权与 Header
     */
    private static HttpServer startModelsServer(String path, List<Map<String, String>> received) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> {
            received.add(ImmutableMap.of("auth", String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")),
                    "app", String.valueOf(exchange.getRequestHeaders().getFirst("X-App")),
                    "session", String.valueOf(exchange.getRequestHeaders().getFirst("X-Session"))));
            byte[] body = "{\"data\":[{\"id\":\"a\"},{\"id\":\"b\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        return server;
    }

    private static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private AiModelProviderDO captureUpdate() {
        ArgumentCaptor<AiModelProviderDO> captor = ArgumentCaptor.forClass(AiModelProviderDO.class);
        verify(modelProviderMapper).updateForSave(captor.capture());
        return captor.getValue();
    }

    private static AiModelProviderSaveReqVO buildSaveReqVO(Long id) {
        AiModelProviderSaveReqVO reqVO = new AiModelProviderSaveReqVO();
        reqVO.setId(id);
        reqVO.setName("OpenAI");
        reqVO.setPlatform("OpenAI");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static void assertErrorCode(org.junit.jupiter.api.function.Executable executable, ErrorCode errorCode) {
        ServiceException ex = assertThrows(ServiceException.class, executable);
        assertEquals(errorCode.getCode(), ex.getCode());
    }

}
