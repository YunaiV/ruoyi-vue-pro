package cn.iocoder.yudao.module.ai1.service.mcp;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpConnectRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpTestReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.mcp.AiMcpMapper;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.sun.net.httpserver.HttpServer;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpTransportException;
import io.modelcontextprotocol.spec.McpTransportSessionClosedException;
import io.modelcontextprotocol.spec.McpTransportSessionNotFoundException;
import javax.annotation.Resource;
import javax.tools.ToolProvider;
import javax.validation.ConstraintViolationException;
import javax.validation.groups.Default;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiMcpServiceImpl} 的单元测试：覆盖配置归一化、STDIO 权限、连接配置变更清空、只更新允许的工具、归属与公开规则、Agent 可用性、连通测试，
 * 以及运行时的配置解析、传输构建、客户端并发、故障恢复、Streamable HTTP 与 STDIO 集成
 *
 * @author 芋道源码
 */
@Import(AiMcpServiceImpl.class)
public class AiMcpServiceImplTest extends BaseDbUnitTest {

    private static final Long OWNER_ID = 100L;
    private static final Long OTHER_ID = 200L;
    private static final Long ADMIN_ID = 300L;

    @SpyBean
    private AiMcpServiceImpl mcpService;

    @Resource
    private AiMcpMapper mcpMapper;

    @MockBean
    private AiAgentService agentService;
    @MockBean
    private YudaoAiProperties aiProperties;
    @MockBean
    private SecurityFrameworkService securityFrameworkService;

    private final YudaoAiProperties.Mcp mcpProperties = new YudaoAiProperties.Mcp();

    /**
     * 运行时用例使用的服务：直接 new，不走 Spring Bean（避免被 spy 打桩的 testConnect 影响），按需创建
     */
    private AiMcpServiceImpl runtimeService;
    private final YudaoAiProperties runtimeProperties = new YudaoAiProperties();
    private final McpSyncClient failedClient = mock(McpSyncClient.class);
    private final McpSyncClient readyClient = mock(McpSyncClient.class);

    @BeforeEach
    public void setUp() {
        mcpProperties.setStdioEnabled(false);
        when(aiProperties.getMcp()).thenReturn(mcpProperties);
        when(securityFrameworkService.hasPermission("ai1:mcp:stdio")).thenReturn(false);
        // 默认：实时测试连接成功，服务端返回 search、fetch 两个工具
        doReturn(buildConnectResult(true, "search", "fetch")).when(mcpService).testConnect(any());
    }

    @AfterEach
    public void tearDown() {
        // 释放运行时用例创建的客户端、工具缓存与 STDIO 子进程
        if (runtimeService != null) {
            runtimeService.destroy();
        }
    }

    // ========== 创建 ==========

    @Test
    public void testCreateMcpMy_http() {
        Long id = mcpService.createMcpMy(buildCreateReqVO().setHeaders(ImmutableMap.of("Authorization", "Bearer x")), OWNER_ID);

        AiMcpDO mcp = mcpMapper.selectById(id);
        assertEquals(OWNER_ID, mcp.getUserId());
        assertFalse(mcp.getPublicStatus());
        assertEquals("http://127.0.0.1:9/mcp", mcp.getUrl());
        assertEquals(60000L, mcp.getRequestTimeoutMs());
        // 允许的工具与服务端实时返回的工具快照一并保存
        assertEquals(ImmutableList.of("search"), mcp.getAllowedTools());
        assertEquals(ImmutableList.of("search", "fetch"), mcp.getToolSchemas().stream().map(AiMcpDO.Tool::getName).collect(Collectors.toList()));
        // 按提交的连接配置实时测试（而不是客户端提交的工具清单）
        verify(mcpService).testConnect(argThat(arg -> "http://127.0.0.1:9/mcp".equals(arg.getUrl())
                && ImmutableMap.of("Authorization", "Bearer x").equals(arg.getHeaders())));
        // 传输方式、地址、请求头统一写回 config
        Map<String, Object> config = JsonUtils.parseMap(mcp.getConfig());
        assertEquals("http", config.get("transport"));
        assertEquals("http://127.0.0.1:9/mcp", config.get("url"));
        assertEquals(ImmutableMap.of("Authorization", "Bearer x"), config.get("headers"));
    }

    @Test
    public void testCreateMcpMy_allowedToolsOnlyRejected() {
        // 只传允许的工具（名称、传输方式、状态都为空）不能用于创建：CreateGroup 要求完整表单
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(
                new AiMcpSaveReqVO().setAllowedTools(ImmutableList.of("search")), Default.class, AiMcpSaveReqVO.CreateGroup.class));
    }

    @ParameterizedTest
    @NullSource
    @MethodSource("emptyAllowedTools")
    public void testCreateMcpMy_allowedToolsRequired(List<String> allowedTools) {
        // 未勾选工具（未测试、未发现工具、发现了却没勾选）：创建入口的 VO 校验拒绝，不会走到 Service 发起连接
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(
                buildCreateReqVO().setAllowedTools(allowedTools), Default.class, AiMcpSaveReqVO.CreateGroup.class));
        ValidationUtils.validate(buildCreateReqVO(), Default.class, AiMcpSaveReqVO.CreateGroup.class);
    }

    static Stream<List<String>> emptyAllowedTools() {
        return Stream.of(Collections.emptyList());
    }

    @Test
    public void testCreateMcpMy_allowedToolNotFromServer() {
        // 服务端实际返回的工具里没有该名称：拒绝创建（不信任客户端提交的名称）
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setAllowedTools(ImmutableList.of("search", "unknown")),
                OWNER_ID), MCP_ALLOWED_TOOL_INVALID, "unknown");
        // 服务端没有发现任何工具：同样拒绝
        doReturn(buildConnectResult(true)).when(mcpService).testConnect(any());
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO(), OWNER_ID), MCP_ALLOWED_TOOL_INVALID, "search");
        assertEquals(0L, mcpMapper.selectCount());
    }

    @Test
    public void testCreateMcpMy_connectFailed() {
        // 当前连接配置连不上：拒绝创建，提示失败原因
        AiMcpConnectRespVO result = buildConnectResult(false);
        result.setMessage("Connection refused");
        doReturn(result).when(mcpService).testConnect(any());

        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO(), OWNER_ID),
                MCP_CONNECT_FAILED, "Connection refused");
        assertEquals(0L, mcpMapper.selectCount());
    }

    @Test
    public void testCreateMcpMy_urlFromConfig() {
        Long id = mcpService.createMcpMy(buildCreateReqVO().setUrl(null).setConfig("{\"url\":\"http://host/mcp\"}"), OWNER_ID);
        assertEquals("http://host/mcp", mcpMapper.selectById(id).getUrl());
    }

    @Test
    public void testCreateMcpMy_urlColumnWins() {
        Long id = mcpService.createMcpMy(buildCreateReqVO().setUrl("http://127.0.0.1:8081/mcp")
                .setConfig("{\"url\":\"http://127.0.0.1:8082/mcp\"}"), OWNER_ID);
        AiMcpDO mcp = mcpMapper.selectById(id);
        assertEquals("http://127.0.0.1:8081/mcp", mcp.getUrl());
        assertEquals("http://127.0.0.1:8081/mcp", JsonUtils.parseMap(mcp.getConfig()).get("url"));
    }

    @Test
    public void testCreateMcpMy_urlRequired() {
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setUrl(null), OWNER_ID), MCP_URL_REQUIRED);
    }

    @Test
    public void testCreateMcpMy_configInvalid() {
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setConfig("not-json"), OWNER_ID),
                MCP_CONFIG_INVALID);
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setConfig("[1,2]"), OWNER_ID),
                MCP_CONFIG_INVALID);
    }

    @Test
    public void testCreateMcpMy_headersColumnWins() {
        Long id = mcpService.createMcpMy(buildCreateReqVO().setHeaders(ImmutableMap.of("Authorization", "Bearer column"))
                .setConfig("{\"headers\":{\"Authorization\":\"Bearer config\"}}"), OWNER_ID);
        AiMcpDO mcp = mcpMapper.selectById(id);
        assertEquals(ImmutableMap.of("Authorization", "Bearer column"), mcp.getHeaders());
        assertEquals(mcp.getHeaders(), JsonUtils.parseMap(mcp.getConfig()).get("headers"));
    }

    @ParameterizedTest
    @NullSource
    @MethodSource("emptyHeaders")
    public void testCreateMcpMy_emptyHeadersRemoveConfigHeaders(Map<String, String> headers) {
        Long id = mcpService.createMcpMy(buildCreateReqVO().setHeaders(headers)
                .setConfig("{\"headers\":{\"Authorization\":\"Bearer old\"}}"), OWNER_ID);
        AiMcpDO mcp = mcpMapper.selectById(id);
        assertTrue(mcp.getHeaders().isEmpty());
        assertFalse(JsonUtils.parseMap(mcp.getConfig()).containsKey("headers"));
    }

    static Stream<Map<String, String>> emptyHeaders() {
        return Stream.of(Collections.emptyMap());
    }

    // ========== STDIO：平台开关 + ai1:mcp:stdio 权限（服务端校验） ==========

    @Test
    public void testCreateMcpMy_stdioDisabled() {
        // 平台开关关闭：即使有权限也不能登记
        when(securityFrameworkService.hasPermission("ai1:mcp:stdio")).thenReturn(true);
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setTransport("stdio")
                .setConfig("{\"command\":\"npx\"}"), OWNER_ID), MCP_STDIO_DISABLED);
    }

    @Test
    public void testCreateMcpMy_stdioForbidden() {
        // 开关开启但没有 ai1:mcp:stdio 权限：创建、修改为 STDIO 都报错
        mcpProperties.setStdioEnabled(true);
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setTransport("stdio")
                .setConfig("{\"command\":\"npx\"}"), OWNER_ID), MCP_STDIO_FORBIDDEN);

        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setTransport("stdio")
                .setConfig("{\"command\":\"npx\"}"), OWNER_ID), MCP_STDIO_FORBIDDEN);
        assertEquals("http", mcpMapper.selectById(mcp.getId()).getTransport());
    }

    @Test
    public void testCreateMcpMy_stdio() {
        mcpProperties.setStdioEnabled(true);
        when(securityFrameworkService.hasPermission("ai1:mcp:stdio")).thenReturn(true);
        assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setTransport("stdio").setConfig("{}"), OWNER_ID),
                MCP_COMMAND_REQUIRED);

        // 传输方式以列为准，地址被忽略并置空
        Long id = mcpService.createMcpMy(buildCreateReqVO().setTransport("stdio").setUrl("http://ignored")
                .setConfig("{\"transport\":\"http\",\"command\":\"npx\",\"args\":[\"-y\",\"server\"]}"), OWNER_ID);
        AiMcpDO mcp = mcpMapper.selectById(id);
        assertEquals("stdio", mcp.getTransport());
        assertNull(mcp.getUrl());
        assertEquals("stdio", JsonUtils.parseMap(mcp.getConfig()).get("transport"));
    }

    @Test
    public void testUpdateMcpMy_switchToStdioClearsUrl() {
        mcpProperties.setStdioEnabled(true);
        when(securityFrameworkService.hasPermission("ai1:mcp:stdio")).thenReturn(true);
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        mcpMapper.updateById(new AiMcpDO().setId(mcp.getId()).setHeaders(ImmutableMap.of("Authorization", "Bearer old-token")));
        recordFailure(mcp.getId());

        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setTransport("stdio")
                .setHeaders(ImmutableMap.of("X-Token", "new-token"))
                .setConfig("{\"command\":\"uvx\",\"headers\":{\"X-Token\":\"config-token\"}}"), OWNER_ID);

        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals("stdio", dbMcp.getTransport());
        assertNull(dbMcp.getUrl());
        // 本地进程不使用请求头：列置为空集合、config 去掉 headers，不残留远程的旧鉴权
        assertEquals(ImmutableMap.of(), dbMcp.getHeaders());
        assertFalse(JsonUtils.parseMap(dbMcp.getConfig()).containsKey("headers"));
        // 配置变更后释放本节点连接，失败跳过状态一并清除
        assertNoFailure(mcp.getId());
    }

    @Test
    public void testCreateMcpMy_blankName() {
        // 调用，并断言异常：全空格名称能通过 VO 的非空校验，由 Service 拒绝
        ServiceException exception = assertThrows(ServiceException.class,
                () -> mcpService.createMcpMy(buildCreateReqVO().setName("   "), OWNER_ID));
        // 断言
        assertEquals(BAD_REQUEST.getCode(), exception.getCode());
        assertEquals(0L, mcpMapper.selectCount());
        verify(mcpService, never()).testConnect(any());
    }

    @Test
    public void testUpdateMcpMy_blankName() {
        // mock 数据
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());

        // 调用，并断言异常：完整编辑同样拒绝全空格名称
        ServiceException exception = assertThrows(ServiceException.class,
                () -> mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setName(" "), OWNER_ID));
        // 断言
        assertEquals(BAD_REQUEST.getCode(), exception.getCode());
        assertEquals(mcp.getName(), mcpMapper.selectById(mcp.getId()).getName());
    }

    // ========== 更新 ==========

    @Test
    public void testUpdateMcpMy_notOwner() {
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()), OTHER_ID), MCP_NOT_OWNER);
    }

    @Test
    public void testUpdateMcpMy_publicStillEditable() {
        // 公开状态不影响本人修改，且修改后保持公开
        AiMcpDO mcp = insertMcp(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setName("公开后改名"), OWNER_ID);
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertTrue(dbMcp.getPublicStatus());
        assertEquals("公开后改名", dbMcp.getName());
    }

    @Test
    public void testUpdateMcpMy_connectionChangedClearsSnapshotAndAllowedTools() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        recordFailure(mcp.getId());

        // 改连接配置后未重新测试、未勾选，直接保存
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setUrl("http://new/mcp").setName("新名称")
                .setHeaders(ImmutableMap.of("Authorization", "Bearer new")).setAllowedTools(ImmutableList.of()), OWNER_ID);

        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals("新名称", dbMcp.getName());
        assertEquals("http://new/mcp", dbMcp.getUrl());
        assertEquals(OWNER_ID, dbMcp.getUserId()); // 归属不变
        assertNull(dbMcp.getToolSchemas());
        assertTrue(dbMcp.getAllowedTools().isEmpty());
        assertNoFailure(mcp.getId());
        verify(mcpService, never()).testConnect(any());
    }

    @Test
    public void testUpdateMcpMy_connectionChangedWithToolsRefreshSnapshot() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID); // 快照 search、fetch；允许 search
        doReturn(buildConnectResult(true, "fetch", "new_tool")).when(mcpService).testConnect(any());

        // 新配置下勾选了服务端不存在的工具：拒绝，库中不变
        assertServiceException(() -> mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setUrl("http://new/mcp")
                .setAllowedTools(ImmutableList.of("search")), OWNER_ID), MCP_ALLOWED_TOOL_INVALID, "search");
        assertEquals("http://127.0.0.1:9/mcp", mcpMapper.selectById(mcp.getId()).getUrl());

        // 用新配置测试并勾选：按新配置实时校验，同时保存新快照与允许的工具
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setUrl("http://new/mcp")
                .setAllowedTools(ImmutableList.of("new_tool")), OWNER_ID);
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals("http://new/mcp", dbMcp.getUrl());
        assertEquals(ImmutableList.of("fetch", "new_tool"), dbMcp.getToolSchemas().stream().map(AiMcpDO.Tool::getName).collect(Collectors.toList()));
        assertEquals(ImmutableList.of("new_tool"), dbMcp.getAllowedTools());
        verify(mcpService, times(2)).testConnect(argThat(arg -> "http://new/mcp".equals(arg.getUrl())));
    }

    @Test
    public void testUpdateMcpMy_connectionChangedConnectFailed() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        AiMcpConnectRespVO result = buildConnectResult(false);
        result.setMessage("Connection refused");
        doReturn(result).when(mcpService).testConnect(any());

        assertServiceException(() -> mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setUrl("http://new/mcp")
                .setAllowedTools(ImmutableList.of("search")), OWNER_ID), MCP_CONNECT_FAILED, "Connection refused");
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals("http://127.0.0.1:9/mcp", dbMcp.getUrl());
        assertEquals(ImmutableList.of("search"), dbMcp.getAllowedTools());
    }

    @Test
    public void testUpdateMcpMy_headersChangedClearsSnapshot() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);

        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setHeaders(ImmutableMap.of("Authorization", "Bearer new")), OWNER_ID);

        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertNull(dbMcp.getToolSchemas());
        assertTrue(dbMcp.getAllowedTools().isEmpty());
    }

    @Test
    public void testUpdateMcpMy_connectionUnchangedKeepsToolsAndTimeoutChangeDoesNotClear() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);

        // 只改名称、描述、超时：保留快照；allowedTools 为空（未传）时保留原值
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setName("改名").setDescription("描述")
                .setRequestTimeoutMs(30000L), OWNER_ID);
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals(2, dbMcp.getToolSchemas().size());
        assertEquals(ImmutableList.of("search"), dbMcp.getAllowedTools());
        assertEquals(30000L, dbMcp.getRequestTimeoutMs());

        // 调整允许的工具
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setAllowedTools(ImmutableList.of("search", "fetch")), OWNER_ID);
        assertEquals(ImmutableList.of("search", "fetch"), mcpMapper.selectById(mcp.getId()).getAllowedTools());
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setAllowedTools(ImmutableList.of()), OWNER_ID);
        assertTrue(mcpMapper.selectById(mcp.getId()).getAllowedTools().isEmpty());
        // 都在已保存的快照内：不需要实时测试
        verify(mcpService, never()).testConnect(any());
    }

    @Test
    public void testUpdateMcpMy_allowedToolInvalid() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        // 超出已保存快照：按当前连接配置实时校验，服务端也没有该工具时拒绝
        assertServiceException(() -> mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId())
                .setAllowedTools(ImmutableList.of("unknown")), OWNER_ID), MCP_ALLOWED_TOOL_INVALID, "unknown");
        assertEquals(ImmutableList.of("search"), mcpMapper.selectById(mcp.getId()).getAllowedTools());
    }

    @Test
    public void testUpdateMcpMy_connectionUnchangedNewToolRefreshSnapshot() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID); // 快照 search、fetch
        doReturn(buildConnectResult(true, "search", "new_tool")).when(mcpService).testConnect(any());

        // 连接配置不变，重新测试后勾选了新出现的工具：实时校验后刷新快照
        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setAllowedTools(ImmutableList.of("search", "new_tool")), OWNER_ID);
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals(ImmutableList.of("search", "new_tool"), dbMcp.getAllowedTools());
        assertEquals(ImmutableList.of("search", "new_tool"), dbMcp.getToolSchemas().stream().map(AiMcpDO.Tool::getName).collect(Collectors.toList()));
    }

    @Test
    public void testUpdateMcpMy_allowedToolsOnly() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        AiMcpDO oldMcp = mcpMapper.selectById(mcp.getId());
        recordFailure(mcp.getId());

        // 只传 id + allowedTools：只改允许的工具，连接配置、名称、快照都不变，也不释放连接
        mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId()).setAllowedTools(ImmutableList.of("search", "fetch")), OWNER_ID);
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals(ImmutableList.of("search", "fetch"), dbMcp.getAllowedTools());
        assertEquals(oldMcp.getName(), dbMcp.getName());
        assertEquals(oldMcp.getUrl(), dbMcp.getUrl());
        assertEquals(oldMcp.getConfig(), dbMcp.getConfig());
        assertEquals(oldMcp.getStatus(), dbMcp.getStatus());
        assertEquals(2, dbMcp.getToolSchemas().size());
        assertTrue(hasFailure(mcpService, mcp.getId()));

        // allowedTools 为空列表：清空
        mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId()).setAllowedTools(ImmutableList.of()), OWNER_ID);
        assertTrue(mcpMapper.selectById(mcp.getId()).getAllowedTools().isEmpty());

        // allowedTools 不传：保留原值
        mcpMapper.updateById(new AiMcpDO().setId(mcp.getId()).setAllowedTools(ImmutableList.of("search")));
        mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId()), OWNER_ID);
        assertEquals(ImmutableList.of("search"), mcpMapper.selectById(mcp.getId()).getAllowedTools());
    }

    @Test
    public void testAllowedToolsOnly_otherFieldSubmitted() {
        // 只传编号、允许的工具：只更新允许的工具
        assertTrue(new AiMcpSaveReqVO().setId(1L).isAllowedToolsOnly());
        assertTrue(new AiMcpSaveReqVO().setId(1L).setAllowedTools(ImmutableList.of("search")).isFormValid());
        // 额外提交了其它表单字段：按完整编辑校验，缺少名称、传输方式、状态时不通过
        for (AiMcpSaveReqVO reqVO : ImmutableList.of(new AiMcpSaveReqVO().setUrl("http://127.0.0.1:9/mcp"),
                new AiMcpSaveReqVO().setHeaders(ImmutableMap.of()), new AiMcpSaveReqVO().setConfig("{}"),
                new AiMcpSaveReqVO().setDescription("描述"), new AiMcpSaveReqVO().setRequestTimeoutMs(30000L))) {
            reqVO.setId(1L).setAllowedTools(ImmutableList.of("search"));
            assertFalse(reqVO.isAllowedToolsOnly(), reqVO.toString());
            assertFalse(reqVO.isFormValid(), reqVO.toString());
        }
    }

    @Test
    public void testUpdateMcpMy_allowedToolsOnlyInvalid() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        // 必须来自已发现的工具快照；非所有者不能修改
        assertServiceException(() -> mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId())
                .setAllowedTools(ImmutableList.of("unknown")), OWNER_ID), MCP_ALLOWED_TOOL_INVALID, "unknown");
        assertServiceException(() -> mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId())
                .setAllowedTools(ImmutableList.of("search")), OTHER_ID), MCP_NOT_OWNER);
        AiMcpDO noTools = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(noTools.getId())
                .setAllowedTools(ImmutableList.of("search")), OWNER_ID), MCP_ALLOWED_TOOL_INVALID, "search");
        assertEquals(ImmutableList.of("search"), mcpMapper.selectById(mcp.getId()).getAllowedTools());
    }

    @Test
    public void testUpdateMcpMy_confirmTools() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);

        // 需确认的工具必须在允许的工具内
        assertServiceException(() -> mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId())
                .setAllowedTools(ImmutableList.of("search")).setConfirmTools(ImmutableList.of("fetch")), OWNER_ID),
                MCP_CONFIRM_TOOL_INVALID, "fetch");
        // 允许的工具、需确认的工具一起更新
        mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId())
                .setAllowedTools(ImmutableList.of("search", "fetch")).setConfirmTools(ImmutableList.of("search", "fetch")), OWNER_ID);
        assertEquals(ImmutableList.of("search", "fetch"), mcpMapper.selectById(mcp.getId()).getConfirmTools());

        // 需确认的工具不传：沿用已保存的，并去掉不再允许的工具
        mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId()).setAllowedTools(ImmutableList.of("fetch")), OWNER_ID);
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals(ImmutableList.of("fetch"), dbMcp.getAllowedTools());
        assertEquals(ImmutableList.of("fetch"), dbMcp.getConfirmTools());

        // 需确认的工具为空列表：清空
        mcpService.updateMcpMy(new AiMcpSaveReqVO().setId(mcp.getId()).setConfirmTools(ImmutableList.of()), OWNER_ID);
        dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals(ImmutableList.of("fetch"), dbMcp.getAllowedTools());
        assertTrue(dbMcp.getConfirmTools().isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @MethodSource("emptyHeaders")
    public void testUpdateMcpMy_clearHeaders(Map<String, String> headers) {
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        mcpMapper.updateById(new AiMcpDO().setId(mcp.getId()).setHeaders(ImmutableMap.of("Authorization", "Bearer old")));

        mcpService.updateMcpMy(buildHttpReqVO().setId(mcp.getId()).setHeaders(headers)
                .setConfig("{\"headers\":{\"Authorization\":\"Bearer old\"}}"), OWNER_ID);

        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertTrue(dbMcp.getHeaders().isEmpty());
        assertFalse(JsonUtils.parseMap(dbMcp.getConfig()).containsKey("headers"));
    }

    // ========== 删除 ==========

    @Test
    public void testDeleteMcpMy_notOwner() {
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> mcpService.deleteMcpMy(mcp.getId(), OTHER_ID), MCP_NOT_OWNER);
        // 请求人为空不拥有任何 MCP
        assertServiceException(() -> mcpService.deleteMcpMy(mcp.getId(), null), MCP_NOT_OWNER);
    }

    @Test
    public void testDeleteMcpMy_usedByAgent() {
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        when(agentService.getAgentCountByMcpIds(Collections.singleton(mcp.getId()))).thenReturn(1L);

        assertServiceException(() -> mcpService.deleteMcpMy(mcp.getId(), OWNER_ID), MCP_USED_BY_AGENT);
        assertNotNull(mcpMapper.selectById(mcp.getId()));
    }

    @Test
    public void testDeleteMcpMy_success() {
        AiMcpDO mcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        recordFailure(mcp.getId());
        mcpService.deleteMcpMy(mcp.getId(), OWNER_ID);
        assertNull(mcpMapper.selectById(mcp.getId()));
        assertNoFailure(mcp.getId());
    }

    // ========== 公开、可用性 ==========

    @Test
    public void testUpdateMcpPublicStatus() {
        AiMcpDO noTools = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO disabled = insertMcpWithTools(OWNER_ID);
        mcpMapper.updateById(new AiMcpDO().setId(disabled.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        AiMcpDO ok = insertMcpWithTools(OWNER_ID);

        // 上架条件：启用 + 已勾选允许的工具
        assertServiceException(() -> mcpService.updateMcpPublicStatus(noTools.getId(), true), MCP_PUBLIC_CONDITION_NOT_MET);
        assertServiceException(() -> mcpService.updateMcpPublicStatus(disabled.getId(), true), MCP_PUBLIC_CONDITION_NOT_MET);
        assertServiceException(() -> mcpService.updateMcpPublicStatus(-1L, true), MCP_NOT_EXISTS);

        mcpService.updateMcpPublicStatus(ok.getId(), true);
        assertTrue(mcpMapper.selectById(ok.getId()).getPublicStatus());
        // 下架不受条件限制
        mcpService.updateMcpPublicStatus(noTools.getId(), false);
        mcpService.updateMcpPublicStatus(ok.getId(), false);
        assertFalse(mcpMapper.selectById(ok.getId()).getPublicStatus());
    }

    @Test
    public void testGetUsableMcpList_user() {
        AiMcpDO publicMcp = insertMcp(ADMIN_ID, true, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO ownMcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        insertMcp(OTHER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        insertMcp(OWNER_ID, true, CommonStatusEnum.DISABLE.getStatus());

        List<AiMcpDO> list = mcpService.getUsableMcpList(OWNER_ID);
        assertEquals(ImmutableSet.of(publicMcp.getId(), ownMcp.getId()), convertSet(list, AiMcpDO::getId));
    }

    @Test
    public void testValidateMcpListUsable() {
        AiMcpDO ownMcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO otherMcp = insertMcp(OTHER_ID, false, CommonStatusEnum.ENABLE.getStatus());

        mcpService.validateMcpListUsable(ImmutableList.of(ownMcp.getId()), OWNER_ID);
        assertServiceException(() -> mcpService.validateMcpListUsable(ImmutableList.of(ownMcp.getId(), otherMcp.getId()), OWNER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", otherMcp.getName());
        assertServiceException(() -> mcpService.validateMcpListUsable(ImmutableList.of(-1L), OWNER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", -1L);
        // 空用户不拥有私有 MCP
        assertServiceException(() -> mcpService.validateMcpListUsable(ImmutableList.of(ownMcp.getId()), null),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", ownMcp.getName());
    }

    @Test
    public void testValidateMcpListPublic() {
        AiMcpDO ownMcp = insertMcp(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO publicMcp = insertMcp(OTHER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO disabledMcp = insertMcp(OTHER_ID, true, CommonStatusEnum.DISABLE.getStatus());

        // 启用且公开：通过
        mcpService.validateMcpListPublic(ImmutableList.of(publicMcp.getId()));
        // 本人私有、公开但停用、不存在：拒绝
        assertServiceException(() -> mcpService.validateMcpListPublic(ImmutableList.of(ownMcp.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", ownMcp.getName());
        assertServiceException(() -> mcpService.validateMcpListPublic(ImmutableList.of(disabledMcp.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", disabledMcp.getName());
        assertServiceException(() -> mcpService.validateMcpListPublic(ImmutableList.of(-1L)),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", -1L);
        // 本人私有 MCP 仍可被本人的私有 Agent 绑定
        mcpService.validateMcpListUsable(ImmutableList.of(ownMcp.getId()), OWNER_ID);
    }

    @Test
    public void testGetUsableMcpListByAgent() {
        // 运行时按会话用户复查：他人的私有 MCP 被过滤；下架后（非公开）其他用户失去授权
        AiMcpDO publicMcp = insertMcp(ADMIN_ID, true, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO otherMcp = insertMcp(OTHER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiMcpDO disabledMcp = insertMcp(ADMIN_ID, true, CommonStatusEnum.DISABLE.getStatus());
        AiAgentDO agent = new AiAgentDO().setUserId(OWNER_ID)
                .setMcpIds(ImmutableList.of(publicMcp.getId(), otherMcp.getId(), disabledMcp.getId()));

        assertEquals(ImmutableSet.of(publicMcp.getId()), convertSet(mcpService.getUsableMcpList(agent, OWNER_ID), AiMcpDO::getId));
        // 会话用户是私有 MCP 的所有者时可用
        assertEquals(ImmutableSet.of(publicMcp.getId(), otherMcp.getId()),
                convertSet(mcpService.getUsableMcpList(agent, OTHER_ID), AiMcpDO::getId));
        assertTrue(mcpService.getUsableMcpList(null, OWNER_ID).isEmpty());
    }

    // ========== 测试连接 ==========

    @Test
    public void testTestMcpConnect() {
        // 新增：按连接配置测试，不创建记录
        AiMcpConnectRespVO result = mcpService.testMcpConnect(buildTestReqVO().setUrl("http://draft/mcp"));
        assertEquals(2, result.getToolCount());
        assertEquals(0L, mcpMapper.selectCount());
        verify(mcpService).testConnect(argThat(arg -> "http://draft/mcp".equals(arg.getUrl())));

        // 编辑：只按提交的未保存连接配置测试（不传编号），不更新库中的配置、快照、允许的工具
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        AiMcpDO oldMcp = mcpMapper.selectById(mcp.getId());
        mcpService.testMcpConnect(buildTestReqVO().setUrl("http://draft/mcp"));
        AiMcpDO dbMcp = mcpMapper.selectById(mcp.getId());
        assertEquals(oldMcp.getUrl(), dbMcp.getUrl());
        assertEquals(oldMcp.getToolSchemas(), dbMcp.getToolSchemas());
        assertEquals(oldMcp.getAllowedTools(), dbMcp.getAllowedTools());
    }

    @Test
    public void testTestMcpConnect_validation() {
        // 测试连接：只需连接字段，不要求名称、状态；传输方式必填
        ValidationUtils.validate(buildTestReqVO());
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildTestReqVO().setTransport(null)));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildTestReqVO().setTransport("ws")));
        // 编辑（Default）：仍支持只传 {id, allowedTools}
        ValidationUtils.validate(new AiMcpSaveReqVO().setId(1L).setAllowedTools(ImmutableList.of("search")), Default.class);
    }

    @Test
    public void testTestMcpConnect_rejected() {
        // 无 stdio 权限：与保存相同的校验
        mcpProperties.setStdioEnabled(true);
        assertServiceException(() -> mcpService.testMcpConnect(buildTestReqVO().setTransport("stdio")
                .setConfig("{\"command\":\"npx\"}")), MCP_STDIO_FORBIDDEN);
        verify(mcpService, never()).testConnect(any());
    }

    // ========== 远程地址防护 ==========

    @Test
    public void testCreateMcpMy_intranetAllowed() {
        // MCP 由有权限的用户登记，内网、本机地址正常保存
        for (String url : ImmutableList.of("http://127.0.0.1:9/mcp", "http://10.0.0.8/mcp", "http://[fd00::1]/mcp")) {
            Long id = mcpService.createMcpMy(buildCreateReqVO().setUrl(url), OWNER_ID);
            assertEquals(url, mcpMapper.selectById(id).getUrl());
        }
    }

    @Test
    public void testCreateMcpMy_remoteUrlInvalid() {
        // 非 http(s)、地址里携带用户名密码，拒绝
        for (String url : ImmutableList.of("ftp://example.com/mcp", "https://user:pass@example.com/mcp")) {
            assertServiceException(() -> mcpService.createMcpMy(buildCreateReqVO().setUrl(url), OWNER_ID),
                    MCP_URL_NOT_ALLOWED, url.startsWith("ftp") ? "只支持 http / https" : "地址不允许携带用户名、密码，请改用请求头");
        }
    }

    // ========== 调用前复查 ==========

    @Test
    public void testValidateToolCallable_success() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        AiAgentDO agent = new AiAgentDO().setId(1L).setUserId(OWNER_ID).setMcpEnabled(true).setMcpIds(ImmutableList.of(mcp.getId()));
        when(agentService.getAgent(1L)).thenReturn(agent);

        AiMcpDO result = mcpService.validateToolCallable(agent, OWNER_ID, mcp.getId(), "search");

        assertEquals(mcp.getId(), result.getId());
    }

    @Test
    public void testValidateToolCallable_rejected() {
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        Long id = mcp.getId();
        AiAgentDO agent = new AiAgentDO().setId(1L).setUserId(OWNER_ID).setMcpEnabled(true).setMcpIds(ImmutableList.of(id));
        // 会话启动后 Agent 被解绑 / 关闭 MCP：以库里最新的为准（传入的 agent 是旧快照）
        when(agentService.getAgent(1L)).thenReturn(new AiAgentDO().setId(1L).setMcpEnabled(true).setMcpIds(ImmutableList.of()));
        assertErrorCode(() -> mcpService.validateToolCallable(agent, OWNER_ID, id, "search"));
        when(agentService.getAgent(1L)).thenReturn(new AiAgentDO().setId(1L).setMcpEnabled(false).setMcpIds(ImmutableList.of(id)));
        assertErrorCode(() -> mcpService.validateToolCallable(agent, OWNER_ID, id, "search"));
        when(agentService.getAgent(1L)).thenReturn(agent);
        // 工具不在允许清单
        assertErrorCode(() -> mcpService.validateToolCallable(agent, OWNER_ID, id, "fetch"));
        // MCP 被禁用
        mcp.setStatus(CommonStatusEnum.DISABLE.getStatus());
        mcpMapper.updateById(mcp);
        assertErrorCode(() -> mcpService.validateToolCallable(agent, OWNER_ID, id, "search"));
        // MCP 启用但对会话用户不可见（他人未公开）
        mcp.setStatus(CommonStatusEnum.ENABLE.getStatus());
        mcpMapper.updateById(mcp);
        assertErrorCode(() -> mcpService.validateToolCallable(agent, OTHER_ID, id, "search"));
        // MCP 已删除
        mcpMapper.deleteById(id);
        assertErrorCode(() -> mcpService.validateToolCallable(agent, OWNER_ID, id, "search"));
    }

    @Test
    public void testValidateToolCallable_publicMcpOfOthersCallable() {
        // 公开且启用的他人 MCP，会话用户可调用
        AiMcpDO mcp = insertMcpWithTools(OWNER_ID);
        mcp.setPublicStatus(true);
        mcpMapper.updateById(mcp);
        AiAgentDO agent = new AiAgentDO().setId(2L).setUserId(OTHER_ID).setMcpEnabled(true).setMcpIds(ImmutableList.of(mcp.getId()));
        when(agentService.getAgent(2L)).thenReturn(agent);

        assertEquals(mcp.getId(), mcpService.validateToolCallable(agent, OTHER_ID, mcp.getId(), "search").getId());
    }

    private static void assertErrorCode(org.junit.jupiter.api.function.Executable executable) {
        ServiceException ex = assertThrows(
                ServiceException.class, executable);
        assertEquals(MCP_TOOL_NOT_CALLABLE.getCode(), ex.getCode());
    }

    // ========== 运行时：配置解析、传输构建 ==========

    @Test
    public void testParseConfig_argsArray() {
        // 准备参数
        AiMcpDO mcp = new AiMcpDO().setTransport("stdio")
                .setConfig("{\"command\":\"npx\",\"args\":[\"-y\",\"server\"]}");

        // 调用
        Object config = ReflectionTestUtils.invokeMethod(AiMcpServiceImpl.class, "parseConfig", mcp);
        // 断言
        assertNotNull(config);
        assertEquals(ImmutableList.of("-y", "server"), ReflectionTestUtils.getField(config, "args"));
    }

    @Test
    public void testParseConfig_argsNotArray() {
        // 准备参数
        List<String> argsValues = ImmutableList.of("\"-y,server\"", "123", "true", "{\"value\":\"server\"}", "null");

        for (String args : argsValues) {
            AiMcpDO mcp = new AiMcpDO().setTransport("stdio")
                    .setConfig("{\"command\":\"npx\",\"args\":" + args + "}");

            // 调用
            Object config = ReflectionTestUtils.invokeMethod(AiMcpServiceImpl.class, "parseConfig", mcp);
            // 断言
            assertNotNull(config);
            assertNull(ReflectionTestUtils.getField(config, "args"));
        }
    }

    @Test
    public void testParseConfig_argsEmptyOrMissing() {
        // 准备参数
        List<String> configs = ImmutableList.of("{\"command\":\"npx\",\"args\":[]}", "{\"command\":\"npx\"}");

        // 调用
        Object emptyConfig = ReflectionTestUtils.invokeMethod(AiMcpServiceImpl.class, "parseConfig",
                new AiMcpDO().setTransport("stdio").setConfig(configs.get(0)));
        Object missingConfig = ReflectionTestUtils.invokeMethod(AiMcpServiceImpl.class, "parseConfig",
                new AiMcpDO().setTransport("stdio").setConfig(configs.get(1)));
        // 断言
        assertNotNull(emptyConfig);
        assertEquals(ImmutableList.of(), ReflectionTestUtils.getField(emptyConfig, "args"));
        assertNotNull(missingConfig);
        assertNull(ReflectionTestUtils.getField(missingConfig, "args"));
    }

    @Test
    public void testBuildTransport_httpQuery() {
        // 准备参数
        AiMcpDO mcp = new AiMcpDO().setTransport("http")
                .setUrl("https://example.com/custom/mcp?token=a%2Bb%3D&tag=x&tag=y#ignored");

        // 调用
        McpClientTransport transport = ReflectionTestUtils.invokeMethod(createRuntimeService(), "buildTransport", mcp);
        // 断言
        assertNotNull(transport);
        try {
            assertEquals(URI.create("https://example.com"), ReflectionTestUtils.getField(transport, "baseUri"));
            assertEquals("/custom/mcp?token=a%2Bb%3D&tag=x&tag=y", ReflectionTestUtils.getField(transport, "endpoint"));
        } finally {
            transport.closeGracefully().block(Duration.ofSeconds(5));
        }
    }

    @Test
    public void testBuildTransport_httpDefaultEndpoint() {
        // 准备参数
        AiMcpDO mcp = new AiMcpDO().setTransport("http").setUrl("https://example.com?api_key=x");

        // 调用
        McpClientTransport transport = ReflectionTestUtils.invokeMethod(createRuntimeService(), "buildTransport", mcp);
        // 断言
        assertNotNull(transport);
        try {
            assertEquals("/mcp?api_key=x", ReflectionTestUtils.getField(transport, "endpoint"));
        } finally {
            transport.closeGracefully().block(Duration.ofSeconds(5));
        }
    }

    @Test
    public void testBuildTransport_httpRequestPreservesEncoding() throws Exception {
        // mock 数据
        AtomicReference<String> requestUri = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestUri.set(exchange.getRequestURI().toASCIIString());
            IoUtil.readBytes(exchange.getRequestBody(), false);
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
        });
        server.start();
        createRuntimeService();
        try {
            for (String endpoint : ImmutableList.of("/custom%2Fmcp?token=a%2Bb%3D&tag=x&tag=y", "?api_key=x")) {
                // 准备参数
                AiMcpDO mcp = new AiMcpDO().setTransport("http")
                        .setUrl("http://127.0.0.1:" + server.getAddress().getPort() + endpoint);
                McpClientTransport transport = ReflectionTestUtils.invokeMethod(runtimeService, "buildTransport", mcp);
                assertNotNull(transport);
                try {
                    // 调用
                    transport.sendMessage(new McpSchema.JSONRPCNotification("notifications/initialized"))
                            .block(Duration.ofSeconds(5));
                    // 断言
                    assertEquals(endpoint.startsWith("?") ? "/mcp" + endpoint : endpoint, requestUri.get());
                } finally {
                    transport.closeGracefully().block(Duration.ofSeconds(5));
                }
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testBuildTransport_placeholderNotAllowedAtConnect() {
        // 库里的配置（例如绕过保存校验的历史数据）在连接时同样被拒绝
        AiMcpDO mcp = new AiMcpDO().setId(1L).setTransport("http").setUrl("https://host.com/mcp")
                .setHeaders(ImmutableMap.of("Authorization", "${spring.datasource.password}"));

        assertThrows(ServiceException.class, () -> ReflectionTestUtils.invokeMethod(createRuntimeService(), "buildTransport", mcp));
    }

    @Test
    public void testDescribeMcpFailure_removeResolvedSecrets() {
        // 配置里的值是明文（模拟 ${MCP_X} 已解析后出现在异常消息里的情况）
        AiMcpDO mcp = new AiMcpDO().setId(1L).setTransport("http")
                .setUrl("https://host.com/mcp?access=urlsecret99")
                .setConfig("{\"headers\":{\"X-Custom\":\"headersecret88\"}}");

        String message = createRuntimeService().describeMcpFailure(mcp, new IllegalStateException(
                "connect https://host.com/mcp?access=urlsecret99 with X-Custom: headersecret88 failed"));

        assertFalse(message.contains("urlsecret99"), message);
        assertFalse(message.contains("headersecret88"), message);
        assertTrue(message.contains("failed"), message);
    }

    @Test
    public void testDescribeMcpFailure_bearerTokenOnly() {
        // 准备参数：错误信息只回显令牌，不带 Bearer 前缀与键名
        AiMcpDO mcp = buildMcp().setHeaders(ImmutableMap.of("Authorization", "Bearer tk-abcdef123"));

        // 调用
        String message = createRuntimeService().describeMcpFailure(mcp,
                new IllegalStateException("401 invalid credential tk-abcdef123"));
        // 断言
        assertFalse(message.contains("tk-abcdef123"), message);
        assertTrue(message.contains("invalid credential"), message);
    }

    @Test
    public void testCallTool_redactEchoedSecrets() {
        createRetryableService();
        // 准备参数：授权头、自定义密钥头、地址查询参数（URL 编码），以及公开的 Accept 头
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer tk-abcdef123");
        headers.put("X-Api-Key", "custom secret");
        headers.put("Accept", "application/json");
        AiMcpDO mcp = buildMcp().setUrl("http://127.0.0.1:8081/mcp?key=a%2Bb%2Fc123").setHeaders(headers);
        // mock 方法（readyClient）：工具结果回显令牌、编码或解码后的凭证
        when(readyClient.callTool(any())).thenReturn(McpSchema.CallToolResult.builder()
                .addTextContent("token tk-abcdef123, key a+b/c123, custom+secret, type application/json").build());

        // 调用
        String result = withClients(() -> runtimeService.callMcpTool(mcp, "echo", ImmutableMap.of()), readyClient);
        // 断言：凭证的等价写法都被替换，公开请求头的值不误伤正常结果
        assertEquals("token ***, key ***, ***, type application/json", result);
    }

    @Test
    public void testReadText() {
        // 多段文本、内嵌文本资源按段换行；图片、二进制资源、资源链接只给说明，不带 base64 数据
        McpSchema.CallToolResult result = McpSchema.CallToolResult.builder()
                .addTextContent("第一段").addTextContent("第二段")
                .addContent(new McpSchema.ImageContent(null, "iVBORw0KGgo=", "image/png"))
                .addContent(new McpSchema.EmbeddedResource(null,
                        new McpSchema.TextResourceContents("file:///a.txt", "text/plain", "资源文本")))
                .addContent(new McpSchema.EmbeddedResource(null,
                        new McpSchema.BlobResourceContents("file:///a.bin", "application/octet-stream", "AAECAw==")))
                .addContent(new McpSchema.ResourceLink("报告", null, "https://host.com/report.pdf", null,
                        "application/pdf", null, null, null))
                .build();
        assertEquals("第一段\n第二段\n资源文本\n[图片：image/png]\n[二进制资源：file:///a.bin，application/octet-stream]"
                + "\n[资源链接：报告 https://host.com/report.pdf]", readText(result));
        // 空文本、没有内容：返回空字符串，不输出协议对象
        assertEquals("", readText(McpSchema.CallToolResult.builder().addTextContent("").build()));
        assertEquals("", readText(McpSchema.CallToolResult.builder().content(ImmutableList.of()).build()));
        // 没有文本时取结构化内容
        assertEquals("{\"a\":1}", readText(McpSchema.CallToolResult.builder().content(ImmutableList.of())
                .structuredContent(ImmutableMap.of("a", 1)).build()));
    }

    @Test
    public void testBuildCacheKey() {
        // 准备参数："Aa"、"BB" 的 hashCode 相同，Objects.hash 指纹会碰撞
        assertEquals(Objects.hash("Aa"), Objects.hash("BB"));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("A", "1");
        headers.put("B", "2");
        Map<String, String> reversedHeaders = new LinkedHashMap<>();
        reversedHeaders.put("B", "2");
        reversedHeaders.put("A", "1");

        // 断言：不同配置得到不同的 key
        assertNotEquals(buildCacheKey(buildMcp().setUrl("Aa")), buildCacheKey(buildMcp().setUrl("BB")));
        // 断言：相同配置得到相同的 key，与请求头的插入顺序无关
        assertEquals(buildCacheKey(buildMcp().setHeaders(headers)), buildCacheKey(buildMcp().setHeaders(reversedHeaders)));
    }

    // ========== 运行时：客户端并发 ==========

    @Test
    public void testGetOrCreateClient_differentMcpConnectsIndependently() throws Exception {
        // mock 数据
        createRuntimeService();
        McpSyncClient slowClient = mock(McpSyncClient.class);
        CountDownLatch initializing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        // mock 方法（slowClient）
        when(slowClient.initialize()).thenAnswer(invocation -> {
            initializing.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            throw new IllegalStateException("连接失败");
        });
        // 准备参数
        AiMcpDO slowMcp = buildMcp();
        AiMcpDO readyMcp = buildMcp().setId(2L).setUrl("http://127.0.0.1:8082/mcp");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // 调用
            Future<McpSyncClient> slow = executor.submit(() -> getOrCreateClient(slowMcp, slowClient));
            assertTrue(initializing.await(5, TimeUnit.SECONDS));
            Future<McpSyncClient> ready = executor.submit(() -> getOrCreateClient(readyMcp, readyClient));
            // 断言
            assertSame(readyClient, ready.get(2, TimeUnit.SECONDS));
            assertFalse(slow.isDone());
            verify(readyClient).initialize();
            release.countDown();
            ExecutionException exception = assertThrows(ExecutionException.class, () -> slow.get(5, TimeUnit.SECONDS));
            assertEquals("连接失败", exception.getCause().getMessage());
        } finally {
            release.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void testGetOrCreateClient_sameMcpInitializesOnce() throws Exception {
        // mock 数据
        createRuntimeService();
        McpSyncClient firstClient = mock(McpSyncClient.class);
        McpSyncClient secondClient = mock(McpSyncClient.class);
        CountDownLatch initializing = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        AtomicReference<Thread> secondThread = new AtomicReference<>();
        CountDownLatch release = new CountDownLatch(1);
        // mock 方法（firstClient）
        when(firstClient.initialize()).thenAnswer(invocation -> {
            initializing.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return null;
        });
        // 准备参数
        AiMcpDO mcp = buildMcp();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // 调用
            Future<McpSyncClient> first = executor.submit(() -> getOrCreateClient(mcp, firstClient));
            assertTrue(initializing.await(5, TimeUnit.SECONDS));
            Future<McpSyncClient> second = executor.submit(() -> {
                secondThread.set(Thread.currentThread());
                secondStarted.countDown();
                return getOrCreateClient(mcp, secondClient);
            });
            assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                while (secondThread.get().getState() != Thread.State.BLOCKED
                        || Arrays.stream(secondThread.get().getStackTrace()).noneMatch(frame ->
                                frame.getClassName().equals(AiMcpServiceImpl.class.getName())
                                        && frame.getMethodName().equals("getOrCreateClient"))) {
                    Thread.sleep(5);
                }
            });
            release.countDown();
            // 断言
            assertSame(firstClient, first.get(5, TimeUnit.SECONDS));
            assertSame(firstClient, second.get(5, TimeUnit.SECONDS));
            verify(firstClient).initialize();
            verifyNoInteractions(secondClient);
        } finally {
            release.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void testCallTool_serializedWithListToolsAndEvictWaits() throws Exception {
        createRetryableService();
        // mock 方法（readyClient）：调用阻塞到放行
        CountDownLatch calling = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(readyClient.callTool(any())).thenAnswer(invocation -> {
            calling.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return buildCallToolResult(false);
        });
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(buildTools(), null, null));
        // mock 数据：先在主线程建好客户端（mockStatic 只对当前线程生效）
        AiMcpDO mcp = buildMcp();
        getOrCreateClient(mcp, readyClient);
        AtomicReference<Thread> listThread = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // 调用：调用进行中，再列举工具
            Future<String> call = executor.submit(() -> runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of()));
            assertTrue(calling.await(5, TimeUnit.SECONDS));
            Future<List<McpSchema.Tool>> list = executor.submit(() -> {
                listThread.set(Thread.currentThread());
                return runtimeService.getMcpToolList(mcp);
            });
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                while (listThread.get() == null || listThread.get().getState() != Thread.State.BLOCKED
                        || Arrays.stream(listThread.get().getStackTrace()).noneMatch(frame ->
                                frame.getMethodName().equals("executeWithClient"))) {
                    Thread.sleep(5);
                }
            });
            // 断言：列举等待在途调用，不并发使用同一客户端
            verify(readyClient, never()).listTools();

            // 调用：调用进行中淘汰客户端
            assertTimeoutPreemptively(Duration.ofSeconds(1), () -> runtimeService.evict(mcp.getId()));
            // 断言：淘汰方不阻塞，关闭等在途调用结束，不打断执行中的调用
            verify(readyClient, after(200).never()).closeGracefully();

            // 调用：放行
            release.countDown();
            // 断言
            assertEquals("工具结果", call.get(5, TimeUnit.SECONDS));
            assertEquals(buildTools(), list.get(5, TimeUnit.SECONDS));
            verify(readyClient, timeout(2000)).closeGracefully();
        } finally {
            release.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    // ========== 运行时：故障恢复 ==========

    @Test
    public void testListTools_initializeFailureCanRetry() {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        when(failedClient.initialize()).thenThrow(new IllegalStateException("建连失败"));
        List<McpSchema.Tool> tools = buildTools();
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        // 调用
        boolean result = listTools(mcp, failedClient).isEmpty();
        // 断言
        assertTrue(result);
        verify(failedClient).closeGracefully();
        assertEquals(tools, listTools(mcp, readyClient));
        assertEquals(tools, listTools(mcp, readyClient));
        verify(readyClient).initialize();
        verify(readyClient).listTools();
    }

    @Test
    public void testListTools_failureSkippedWithinWindow() {
        // 失败后进入跳过窗口：窗口内不再建连，避免每轮回复都等待超时
        runtimeProperties.getMcp().setFailureSkipSeconds(60);
        createRuntimeService();
        when(failedClient.initialize()).thenThrow(new IllegalStateException("建连失败"));
        AiMcpDO mcp = buildMcp();

        assertTrue(listTools(mcp, failedClient).isEmpty());
        assertTrue(listTools(mcp, readyClient).isEmpty());
        verifyNoInteractions(readyClient);

        // 配置变更（evict）或列举成功（clearFailure）清除跳过状态
        runtimeService.clearFailure(mcp.getId());
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(buildTools(), null, null));
        assertEquals(buildTools(), listTools(mcp, readyClient));
    }

    @Test
    public void testListTools_failureSkipWithoutQuery() {
        createRetryableService();
        // 失败进入跳过状态，且日志用的失败描述不带地址里的查询参数（可能含密钥）
        IllegalStateException ex = new IllegalStateException("连接 http://127.0.0.1:8081/mcp?api_key=secret 失败");
        when(failedClient.initialize()).thenThrow(ex);
        AiMcpDO mcp = buildMcp();

        assertTrue(listTools(mcp, failedClient).isEmpty());
        assertTrue(hasFailure(runtimeService, mcp.getId()));
        assertFalse(hasFailure(runtimeService, 99L));
        assertEquals("连接 http://127.0.0.1:8081/mcp 失败", runtimeService.describeMcpFailure(mcp, ex));

        // 成功后清除失败跳过状态
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(buildTools(), null, null));
        assertEquals(buildTools(), listTools(mcp, readyClient));
        assertFalse(hasFailure(runtimeService, mcp.getId()));
    }

    @Test
    public void testListTools_requestTimeoutChangeRebuildsClient() {
        createRetryableService();
        // 请求超时变化会改变配置指纹：旧客户端被替换，按新超时重建
        when(failedClient.listTools()).thenReturn(new McpSchema.ListToolsResult(buildTools(), null, null));
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(buildTools(), null, null));
        AiMcpDO mcp = buildMcp().setRequestTimeoutMs(10_000L);
        AiMcpDO changed = buildMcp().setRequestTimeoutMs(20_000L);

        withClients(() -> {
            assertEquals(buildTools(), runtimeService.getMcpToolList(mcp));
            assertEquals(buildTools(), runtimeService.getMcpToolList(changed));
            verify(failedClient).initialize();
            verify(readyClient).initialize();
            verify(failedClient, timeout(2000)).closeGracefully();
            return null;
        }, failedClient, readyClient);
    }

    @Test
    public void testListTools_listFailureRebuildsClient() {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        List<McpSchema.Tool> tools = buildTools();
        when(failedClient.listTools()).thenThrow(new IllegalStateException("列举失败"));
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        // 调用
        boolean result = listTools(mcp, failedClient).isEmpty();
        // 断言：列举失败的旧连接被移除并关闭，不再复用
        assertTrue(result);
        verify(failedClient, timeout(2000)).closeGracefully();

        // 调用：下次列举重新建连
        List<McpSchema.Tool> retryTools = listTools(mcp, readyClient);
        // 断言
        assertEquals(tools, retryTools);
        assertEquals(tools, listTools(mcp, readyClient));
        verify(readyClient).initialize();
        verify(readyClient).listTools();
    }

    @Test
    public void testListTools_successfulEmptyResultIsCached() {
        createRetryableService();
        // mock 方法（readyClient）
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(ImmutableList.of(), null, null));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        // 调用
        boolean result = listTools(mcp, readyClient).isEmpty();
        // 断言
        assertTrue(result);
        assertTrue(listTools(mcp, readyClient).isEmpty());
        verify(readyClient).initialize();
        verify(readyClient).listTools();
    }

    @Test
    public void testListTools_closeFailureDoesNotPreventRetry() {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        when(failedClient.initialize()).thenThrow(new IllegalStateException("建连失败"));
        doThrow(new IllegalStateException("关闭失败")).when(failedClient).closeGracefully();
        List<McpSchema.Tool> tools = buildTools();
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        // 调用
        boolean result = listTools(mcp, failedClient).isEmpty();
        // 断言
        assertTrue(result);
        assertEquals(tools, listTools(mcp, readyClient));
        verify(failedClient).closeGracefully();
        verify(readyClient).initialize();
    }

    @ParameterizedTest
    @MethodSource("callFailures")
    public void testCallTool_failureRebuildsClient(RuntimeException failure) {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        List<McpSchema.Tool> tools = buildTools();
        when(failedClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        when(failedClient.callTool(any())).thenAnswer(invocation -> {
            throw failure;
        });
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        when(readyClient.callTool(any())).thenReturn(buildCallToolResult(false));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        withClients(() -> {
            // 调用
            List<McpSchema.Tool> toolList = runtimeService.getMcpToolList(mcp);
            // 断言
            assertEquals(tools, toolList);

            // 调用，并断言异常：失败原样返回
            assertSame(failure, assertThrows(RuntimeException.class,
                    () -> runtimeService.callMcpTool(mcp, "calculator", null)));
            // 断言：本次不自动重跑
            verify(failedClient).callTool(any());
            verify(failedClient, timeout(2000)).closeGracefully();
            verify(readyClient, never()).callTool(any());

            // 调用：下次列举和调用
            List<McpSchema.Tool> retryToolList = runtimeService.getMcpToolList(mcp);
            String result = runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of());
            // 断言：工具缓存已清理，使用新客户端
            assertEquals(tools, retryToolList);
            assertEquals("工具结果", result);
            verify(readyClient).initialize();
            verify(readyClient).listTools();
            verify(readyClient).callTool(any());
            return null;
        }, failedClient, readyClient);
    }

    static Stream<RuntimeException> callFailures() {
        return Stream.of(new McpTransportSessionClosedException(), new McpTransportSessionNotFoundException("session"),
                new McpTransportException("HTTP 连接失败"), new RuntimeException("Failed to enqueue message"),
                new RuntimeException("MCP session with server terminated"),
                new RuntimeException(new IOException("管道已关闭")),
                reactor.core.Exceptions.propagate(new TimeoutException("工具调用超时")));
    }

    @Test
    public void testCallTool_businessErrorKeepsClient() {
        createRetryableService();
        // mock 方法（readyClient）
        McpError failure = McpError.builder(McpSchema.ErrorCodes.INVALID_PARAMS).message("参数错误").build();
        List<McpSchema.Tool> tools = buildTools();
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        when(readyClient.callTool(any())).thenThrow(failure).thenReturn(buildCallToolResult(false));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        withClients(() -> {
            // 调用
            List<McpSchema.Tool> toolList = runtimeService.getMcpToolList(mcp);
            // 断言
            assertEquals(tools, toolList);

            // 调用，并断言异常：业务错误
            assertSame(failure, assertThrows(McpError.class,
                    () -> runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of())));

            // 调用：再次列举和调用
            List<McpSchema.Tool> retryToolList = runtimeService.getMcpToolList(mcp);
            String result = runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of());
            // 断言：业务错误保留客户端和工具缓存
            assertEquals(tools, retryToolList);
            assertEquals("工具结果", result);
            verify(readyClient).initialize();
            verify(readyClient).listTools();
            verify(readyClient, never()).closeGracefully();
            return null;
        }, readyClient);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testCallTool_resultKeepsClient(boolean isError) {
        createRetryableService();
        // mock 方法（readyClient）
        when(readyClient.callTool(any())).thenReturn(buildCallToolResult(isError));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        withClients(() -> {
            // 调用：连续调用两次
            String first = runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of());
            String second = runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of());
            // 断言：工具结果（含 isError）均不会断开连接
            assertEquals("工具结果", first);
            assertEquals("工具结果", second);
            verify(readyClient).initialize();
            verify(readyClient, times(2)).callTool(any());
            verify(readyClient, never()).closeGracefully();
            return null;
        }, readyClient);
    }

    @Test
    public void testCallTool_closeFailureKeepsOriginalError() {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        McpTransportException failure = new McpTransportException("连接断开");
        when(failedClient.callTool(any())).thenThrow(failure);
        doThrow(new IllegalStateException("关闭失败")).when(failedClient).closeGracefully();
        when(readyClient.callTool(any())).thenReturn(buildCallToolResult(false));
        // 准备参数
        AiMcpDO mcp = buildMcp();

        withClients(() -> {
            // 调用，并断言异常：释放失败不掩盖调用错误
            assertSame(failure, assertThrows(McpTransportException.class,
                    () -> runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of())));

            // 调用：再次调用
            String result = runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of());
            // 断言：不妨碍下次重建
            assertEquals("工具结果", result);
            verify(failedClient, timeout(2000)).closeGracefully();
            verify(readyClient).initialize();
            return null;
        }, failedClient, readyClient);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testCallTool_lateFailureKeepsNewClient(boolean configChanged) {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        List<McpSchema.Tool> tools = buildTools();
        when(failedClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        when(readyClient.callTool(any())).thenReturn(buildCallToolResult(false));
        // 准备参数
        AiMcpDO mcp = buildMcp();
        AiMcpDO newMcp = buildMcp();
        if (configChanged) {
            newMcp.setUrl("http://127.0.0.1:8082/mcp");
        }
        McpTransportException failure = new McpTransportException("旧连接断开");
        when(failedClient.callTool(any())).thenAnswer(invocation -> {
            // mock 在途调用期间被配置更新或手动清理，随后已重建新客户端
            if (!configChanged) {
                runtimeService.evict(mcp.getId());
            }
            assertEquals(tools, runtimeService.getMcpToolList(newMcp));
            throw failure;
        });

        withClients(() -> {
            // 调用
            List<McpSchema.Tool> toolList = runtimeService.getMcpToolList(mcp);
            // 断言
            assertEquals(tools, toolList);

            // 调用，并断言异常：旧调用失败
            assertSame(failure, assertThrows(McpTransportException.class,
                    () -> runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of())));

            // 调用：使用新配置列举和调用
            List<McpSchema.Tool> newToolList = runtimeService.getMcpToolList(newMcp);
            String result = runtimeService.callMcpTool(newMcp, "calculator", ImmutableMap.of());
            // 断言：旧调用失败不能清理新客户端或新工具缓存
            assertEquals(tools, newToolList);
            assertEquals("工具结果", result);
            verify(failedClient, timeout(2000)).closeGracefully();
            verify(readyClient).initialize();
            verify(readyClient).listTools();
            verify(readyClient, never()).closeGracefully();
            return null;
        }, failedClient, readyClient);
    }

    @Test
    public void testCallTool_failureKeepsOtherMcpClient() {
        createRetryableService();
        // mock 方法（failedClient 和 readyClient）
        McpTransportException failure = new McpTransportException("连接断开");
        when(failedClient.callTool(any())).thenThrow(failure);
        List<McpSchema.Tool> tools = buildTools();
        when(readyClient.listTools()).thenReturn(new McpSchema.ListToolsResult(tools, null, null));
        when(readyClient.callTool(any())).thenReturn(buildCallToolResult(false));
        // 准备参数
        AiMcpDO mcp = buildMcp();
        AiMcpDO otherMcp = buildMcp().setId(2L);

        withClients(() -> {
            // 调用，并断言异常：某个 MCP 第一次失败
            assertThrows(McpTransportException.class, () -> runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of()));

            // 调用
            List<McpSchema.Tool> otherToolList = runtimeService.getMcpToolList(otherMcp);
            // 断言
            assertEquals(tools, otherToolList);

            // 调用，并断言异常：某个 MCP 第二次失败
            assertThrows(McpTransportException.class, () -> runtimeService.callMcpTool(mcp, "calculator", ImmutableMap.of()));

            // 调用：其他服务列举和调用
            List<McpSchema.Tool> retryOtherToolList = runtimeService.getMcpToolList(otherMcp);
            String result = runtimeService.callMcpTool(otherMcp, "calculator", ImmutableMap.of());
            // 断言：某个 MCP 失败不影响其他服务的连接与工具缓存
            assertEquals(tools, retryOtherToolList);
            assertEquals("工具结果", result);
            verify(readyClient).initialize();
            verify(readyClient).listTools();
            verify(readyClient, never()).closeGracefully();
            return null;
        }, failedClient, readyClient, failedClient);
    }

    // ========== 运行时：Streamable HTTP、STDIO 集成 ==========

    @Test
    @Timeout(15)
    public void testStreamableHttp_initializeListAndCall() throws Exception {
        // mock 方法：HTTP 服务
        List<String> methods = new CopyOnWriteArrayList<>();
        List<String> paths = new CopyOnWriteArrayList<>();
        List<String> headers = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/proxy/mcp", exchange -> {
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                exchange.close();
                return;
            }
            paths.add(exchange.getRequestURI().toString());
            headers.add(exchange.getRequestHeaders().getFirst("X-Probe"));
            JsonNode request = JsonUtils.parseTree(new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8));
            String method = request.get("method").asText();
            methods.add(method);
            if (!request.has("id")) {
                exchange.sendResponseHeaders(202, -1);
                exchange.close();
                return;
            }
            Object result;
            switch (method) {
                case "initialize":
                    result = ImmutableMap.of("protocolVersion", request.path("params").path("protocolVersion").asText(),
                        "capabilities", ImmutableMap.of("tools", ImmutableMap.of("listChanged", false)),
                        "serverInfo", ImmutableMap.of("name", "ai-probe", "version", "1.0"));
                    break;
                case "tools/list":
                    result = ImmutableMap.of("tools", ImmutableList.of(ImmutableMap.of("name", "echo", "description", "Echo tool",
                        "inputSchema", ImmutableMap.of("type", "object", "properties", ImmutableMap.of("value", ImmutableMap.of("type", "string"))))));
                    break;
                case "tools/call":
                    result = ImmutableMap.of("content", ImmutableList.of(ImmutableMap.of("type", "text",
                        "text", request.path("params").path("arguments").path("value").asText())), "isError", false);
                    break;
                default:
                    result = ImmutableMap.of();
                    break;
            }
            byte[] response = JsonUtils.toJsonByte(ImmutableMap.of("jsonrpc", "2.0", "id", request.get("id"), "result", result));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        createRuntimeService();
        try {
            // 准备参数
            AiMcpDO mcp = new AiMcpDO().setId(1L).setName("probe").setTransport("http")
                    .setUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/proxy/mcp?key=test")
                    .setHeaders(ImmutableMap.of("X-Probe", "compatibility"));

            // 调用：工具发现和调用
            List<McpSchema.Tool> toolList = runtimeService.getMcpToolList(mcp);
            String result = runtimeService.callMcpTool(mcp, "echo", ImmutableMap.of("value", "hello"));
            // 断言
            assertEquals(1, toolList.size());
            assertEquals("echo", toolList.get(0).name());
            assertEquals("hello", result);
            // 断言：HTTP 请求
            assertTrue(methods.containsAll(ImmutableList.of("initialize", "notifications/initialized", "tools/list", "tools/call")));
            assertTrue(paths.stream().allMatch("/proxy/mcp?key=test"::equals));
            assertTrue(headers.stream().allMatch("compatibility"::equals));
        } finally {
            // 先释放客户端，再停止 HTTP 服务
            runtimeService.destroy();
            server.stop(0);
        }
    }

    @Test
    @Timeout(60)
    public void testStdio_discoverAndCall(@TempDir Path tempDir) throws Exception {
        runtimeProperties.getMcp().setStdioEnabled(true);
        createRuntimeService();
        AiMcpDO mcp = buildStdioMcp(tempDir);

        // 测试连接：服务名称、版本、工具清单、耗时
        AiMcpConnectRespVO result = runtimeService.testConnect(mcp);
        assertTrue(result.getConnectable(), result.getMessage());
        assertEquals("stdio-probe", result.getServerName());
        assertEquals("2.0", result.getServerVersion());
        assertEquals(1, result.getToolCount());
        assertEquals("echo", result.getTools().get(0).getName());
        assertNotNull(result.getElapsedMs());

        // 运行时：列工具、调用（环境变量透传给子进程）
        assertEquals("echo", runtimeService.getMcpToolList(mcp).get(0).name());
        assertEquals("stdio-ok:hello", runtimeService.callMcpTool(mcp, "echo", ImmutableMap.of()));
    }

    @Test
    @Timeout(60)
    public void testStdio_disabled(@TempDir Path tempDir) throws Exception {
        // 平台开关关闭（默认）：运行时与测试连接都不会启动本地进程
        createRuntimeService();
        AiMcpDO mcp = buildStdioMcp(tempDir);

        assertThrows(ServiceException.class, () -> runtimeService.callMcpTool(mcp, "echo", ImmutableMap.of()));
        AiMcpConnectRespVO result = runtimeService.testConnect(mcp);
        assertFalse(result.getConnectable());
        assertTrue(runtimeService.getMcpToolList(mcp).isEmpty());
        assertTrue(hasFailure(runtimeService, mcp.getId()));
    }

    // ========== 测试数据 ==========

    private AiMcpDO insertMcp(Long userId, boolean publicStatus, Integer status) {
        AiMcpDO mcp = new AiMcpDO().setName("MCP-" + System.nanoTime()).setTransport("http")
                .setUrl("http://127.0.0.1:9/mcp").setConfig("{\"transport\":\"http\",\"url\":\"http://127.0.0.1:9/mcp\"}")
                .setUserId(userId).setPublicStatus(publicStatus).setStatus(status);
        mcpMapper.insert(mcp);
        return mcp;
    }

    /**
     * 已测试连接、已勾选 search 工具的 MCP
     */
    private AiMcpDO insertMcpWithTools(Long userId) {
        AiMcpDO mcp = insertMcp(userId, false, CommonStatusEnum.ENABLE.getStatus());
        mcp.setToolSchemas(ImmutableList.of(new AiMcpDO.Tool("search", "搜索"), new AiMcpDO.Tool("fetch", "抓取")))
                .setAllowedTools(ImmutableList.of("search"));
        mcpMapper.updateById(mcp);
        return mcp;
    }

    /**
     * 模拟一次列举工具失败后的跳过状态
     */
    private void recordFailure(Long id) {
        getFailureSkipUntil(mcpService).put(id, System.currentTimeMillis() + 60_000L);
    }

    private void assertNoFailure(Long id) {
        assertFalse(hasFailure(mcpService, id));
    }

    private static boolean hasFailure(AiMcpServiceImpl service, Long id) {
        return getFailureSkipUntil(service).containsKey(id);
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, Long> getFailureSkipUntil(AiMcpServiceImpl service) {
        return (Map<Long, Long>) ReflectionTestUtils.getField(service, "failureSkipUntil");
    }

    private static AiMcpConnectRespVO.Tool buildConnectTool(String name, String description) {
        AiMcpConnectRespVO.Tool tool = new AiMcpConnectRespVO.Tool();
        tool.setName(name);
        tool.setDescription(description);
        return tool;
    }

    private static AiMcpConnectRespVO buildConnectResult(boolean connectable, String... toolNames) {
        AiMcpConnectRespVO result = new AiMcpConnectRespVO();
        result.setConnectable(connectable);
        result.setTools(Stream.of(toolNames).map(name -> buildConnectTool(name, name)).collect(Collectors.toList()));
        result.setToolCount(toolNames.length);
        return result;
    }

    /**
     * 新建请求：已测试连接，并勾选了 search 工具
     */
    private static AiMcpSaveReqVO buildCreateReqVO() {
        return buildHttpReqVO().setAllowedTools(ImmutableList.of("search"));
    }

    /**
     * 测试连接请求：只含连接字段
     */
    private static AiMcpTestReqVO buildTestReqVO() {
        return new AiMcpTestReqVO().setTransport("http").setUrl("http://127.0.0.1:9/mcp");
    }

    private static AiMcpSaveReqVO buildHttpReqVO() {
        AiMcpSaveReqVO reqVO = new AiMcpSaveReqVO();
        reqVO.setName("测试 MCP");
        reqVO.setTransport("http");
        reqVO.setUrl("http://127.0.0.1:9/mcp");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    /**
     * 运行时用例的 MCP：HTTP 传输，不落库
     */
    private static AiMcpDO buildMcp() {
        return new AiMcpDO().setId(1L).setName("测试服务").setTransport("http")
                .setUrl("http://127.0.0.1:8081/mcp");
    }

    private static List<McpSchema.Tool> buildTools() {
        return ImmutableList.of(McpSchema.Tool.builder("calculator").description("计算器")
                .inputSchema(ImmutableMap.of("type", "object")).build());
    }

    private static McpSchema.CallToolResult buildCallToolResult(boolean isError) {
        return McpSchema.CallToolResult.builder().addTextContent("工具结果").isError(isError).build();
    }

    /**
     * 最小的 MCP stdio 服务：按行读取 JSON-RPC，只依赖 JDK
     */
    private static final String STDIO_SERVER_SOURCE = "import java.io.*;\n"
            + "import java.util.regex.*;\n"
            + "\n"
            + "public class StdioServer {\n"
            + "    public static void main(String[] args) throws Exception {\n"
            + "        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));\n"
            + "        String line;\n"
            + "        while ((line = in.readLine()) != null) {\n"
            + "            Matcher id = Pattern.compile(\"\\\"id\\\"\\\\s*:\\\\s*(\\\"[^\\\"]*\\\"|\\\\d+)\").matcher(line);\n"
            + "            Matcher method = Pattern.compile(\"\\\"method\\\"\\\\s*:\\\\s*\\\"([^\\\"]+)\\\"\").matcher(line);\n"
            + "            if (!id.find() || !method.find()) {\n"
            + "                continue; // 通知，不需要响应\n"
            + "            }\n"
            + "            String result;\n"
            + "            switch (method.group(1)) {\n"
            + "                case \"initialize\":\n"
            + "                    Matcher version = Pattern.compile(\"\\\"protocolVersion\\\"\\\\s*:\\\\s*\\\"([^\\\"]+)\\\"\").matcher(line);\n"
            + "                    version.find();\n"
            + "                    result = \"{\\\"protocolVersion\\\":\\\"\" + version.group(1) + \"\\\",\"\n"
            + "                            + \"\\\"capabilities\\\":{\\\"tools\\\":{\\\"listChanged\\\":false}},\"\n"
            + "                            + \"\\\"serverInfo\\\":{\\\"name\\\":\\\"stdio-probe\\\",\\\"version\\\":\\\"2.0\\\"}}\";\n"
            + "                    break;\n"
            + "                case \"tools/list\":\n"
            + "                    result = \"{\\\"tools\\\":[{\\\"name\\\":\\\"echo\\\",\\\"description\\\":\\\"Echo\\\",\"\n"
            + "                            + \"\\\"inputSchema\\\":{\\\"type\\\":\\\"object\\\"}}]}\";\n"
            + "                    break;\n"
            + "                case \"tools/call\":\n"
            + "                    result = \"{\\\"content\\\":[{\\\"type\\\":\\\"text\\\",\\\"text\\\":\\\"stdio-ok:\" + System.getenv(\"PROBE_ENV\") + \"\\\"}],\\\"isError\\\":false}\";\n"
            + "                    break;\n"
            + "                default:\n"
            + "                    result = \"{}\";\n"
            + "            }\n"
            + "            System.out.println(\"{\\\"jsonrpc\\\":\\\"2.0\\\",\\\"id\\\":\" + id.group(1) + \",\\\"result\\\":\" + result + \"}\");\n"
            + "            System.out.flush();\n"
            + "        }\n"
            + "    }\n"
            + "}\n";

    /**
     * 编译并启动 {@link #STDIO_SERVER_SOURCE} 的 STDIO MCP：JDK 8 不支持直接运行单文件源码，先用系统编译器编译
     */
    private static AiMcpDO buildStdioMcp(Path tempDir) throws Exception {
        Path source = tempDir.resolve("StdioServer.java");
        Files.write(source, STDIO_SERVER_SOURCE.getBytes(StandardCharsets.UTF_8));
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "-proc:none", "-encoding", "UTF-8", "-d", tempDir.toString(), source.toString()));
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        String config = JsonUtils.toJsonString(ImmutableMap.of("transport", "stdio", "command", java,
                "args", ImmutableList.of("-cp", tempDir.toString(), "StdioServer"), "env", ImmutableMap.of("PROBE_ENV", "hello")));
        return new AiMcpDO().setId(1L).setName("stdio-probe").setTransport("stdio").setConfig(config);
    }

    // ========== 运行时辅助 ==========

    /**
     * 创建运行时用例的服务，注入独立的 {@link #runtimeProperties}；在 {@link #tearDown()} 中释放
     */
    private AiMcpServiceImpl createRuntimeService() {
        runtimeService = new AiMcpServiceImpl();
        ReflectionTestUtils.setField(runtimeService, "aiProperties", runtimeProperties);
        return runtimeService;
    }

    /**
     * 创建故障恢复用例的服务：不跳过失败，保持「失败后下次可重试」的语义；跳过窗口单独在用例中验证
     */
    private AiMcpServiceImpl createRetryableService() {
        runtimeProperties.getMcp().setFailureSkipSeconds(0);
        return createRuntimeService();
    }

    private List<McpSchema.Tool> listTools(AiMcpDO mcp, McpSyncClient client) {
        return withClients(() -> runtimeService.getMcpToolList(mcp), client);
    }

    private McpSyncClient getOrCreateClient(AiMcpDO mcp, McpSyncClient client) {
        return withClients(() -> ReflectionTestUtils.invokeMethod(runtimeService, "getOrCreateClient", mcp), client);
    }

    private static String readText(McpSchema.CallToolResult result) {
        return ReflectionTestUtils.invokeMethod(AiMcpServiceImpl.class, "readText", result);
    }

    private static String buildCacheKey(AiMcpDO mcp) {
        return ReflectionTestUtils.invokeMethod(AiMcpServiceImpl.class, "buildCacheKey", mcp);
    }

    /**
     * mock {@link McpClient#sync} 依次构建出指定的客户端，执行结束后关闭期间创建的传输
     */
    private <T> T withClients(Supplier<T> action, McpSyncClient... clients) {
        List<McpClientTransport> transports = new ArrayList<>();
        McpClient.SyncSpec spec = mock(McpClient.SyncSpec.class, RETURNS_SELF);
        when(spec.build()).thenReturn(clients[0], Arrays.copyOfRange(clients, 1, clients.length));
        try (MockedStatic<McpClient> clientFactory = mockStatic(McpClient.class)) {
            clientFactory.when(() -> McpClient.sync(any(McpClientTransport.class))).thenAnswer(invocation -> {
                transports.add(invocation.getArgument(0));
                return spec;
            });
            return action.get();
        } finally {
            for (McpClientTransport transport : transports) {
                transport.closeGracefully().block(Duration.ofSeconds(5));
            }
        }
    }

}
