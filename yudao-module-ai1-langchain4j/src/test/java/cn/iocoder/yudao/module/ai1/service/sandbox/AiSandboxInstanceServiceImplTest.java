package cn.iocoder.yudao.module.ai1.service.sandbox;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxConfigMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.sandbox.AiSandboxInstanceMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxInstanceStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxWorkspaceBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai1.util.AiSandboxWorkspaceUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.FileSystemUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxInstanceServiceImpl} 的单元测试：覆盖上传前创建工作目录（只分配实例、创建目录，不启动容器）与已删除会话的目录清理
 *
 * @author 芋道源码
 */
@Import({AiSandboxInstanceServiceImpl.class, AiSandboxConfigServiceImpl.class, AiSandboxSkillSnapshotManager.class})
public class AiSandboxInstanceServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;

    @Resource
    private AiSandboxInstanceServiceImpl sandboxInstanceService;
    @Resource
    private AiSandboxConfigServiceImpl sandboxConfigService;

    @Resource
    private AiSandboxConfigMapper sandboxConfigMapper;
    @Resource
    private AiSandboxInstanceMapper sandboxInstanceMapper;
    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    @MockitoBean
    private AiSandboxDockerClient dockerClient;
    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RedissonClient redissonClient;
    @MockitoBean
    private AiSkillService skillService;
    @MockitoBean
    private AiSkillFileService skillFileService;

    @TempDir
    Path tempDir;

    private Path root;

    @BeforeEach
    public void setUp() throws Exception {
        TenantContextHolder.setTenantId(TENANT_ID);
        root = Files.createDirectory(tempDir.resolve("root"));
        // 部署基准：tempDir；工作目录根为其下直属的 root
        ReflectionTestUtils.setField(sandboxConfigService, "workspaceBase", tempDir.toString());
        // Runner：默认关闭（Spring 上下文在测试间复用，需要重置）
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", false);
        // Docker：容器编号按调用次数生成
        when(dockerClient.prepareContainerUser(any())).thenReturn("501:20");
        when(dockerClient.listContainerIds(anyLong(), anyLong(), any())).thenReturn(Collections.emptyList());
        when(dockerClient.removeContainer(anyString())).thenReturn(true);
        when(dockerClient.createContainer(any())).thenReturn("cid-1", "cid-2", "cid-3");
        when(dockerClient.isContainerRunning(anyString())).thenReturn(true);
        when(dockerClient.isSkillsMounted(anyString())).thenReturn(true);
        // 执行锁：默认未持有
        when(redissonClient.getLock(anyString())).thenReturn(mock(RLock.class));
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    // ========== 工作目录 ==========

    @Test
    public void testGetSessionWorkspace_createWithoutContainer() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), false);
        AiSessionDO session = insertSession();

        // 调用：会话还没有使用过沙箱，上传前创建工作目录
        AiSandboxWorkspaceBO workspaceBO = sandboxInstanceService.getSessionWorkspace(session, buildAgent(config), true);
        // 断言：只分配实例、创建目录，实例保持「初始化」，不启动容器
        AiSessionDO dbSession = sessionMapper.selectById(session.getId());
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(dbSession.getSandboxInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), instance.getStatus());
        assertNull(instance.getContainerId());
        Path workspace = Paths.get(instance.getWorkspacePath());
        assertTrue(Files.isDirectory(workspace));
        assertEquals(workspace, workspaceBO.getSessionWorkspacePath());
        assertEquals("/workspace", workspaceBO.getWorkingDirectory());
        assertEquals(AiSandboxBackendTypeEnum.DOCKER.getType(), workspaceBO.getBackendType());
        verifyNoInteractions(dockerClient);

        // 调用：下一次执行接管「初始化」的实例，启动容器
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(dbSession, buildAgent(config));
        // 断言
        assertEquals("cid-1", runtime.getContainerId());
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
        verify(dockerClient).createContainer(any());
    }

    @Test
    public void testGetSessionWorkspace_createSharedWhileOtherInitializing() {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session1 = insertSession();
        AiSessionDO session2 = insertSession();
        // mock 数据：会话 1 上传后实例保持「初始化」，随后会话 1 开始执行（可能正在启动容器）
        sandboxInstanceService.getSessionWorkspace(session1, buildAgent(config), true);
        insertMessage(session1.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus());

        // 调用：会话 2 上传，复用同一共享实例
        AiSandboxWorkspaceBO workspaceBO = sandboxInstanceService.getSessionWorkspace(session2, buildAgent(config), true);
        // 断言：只补建会话 2 的子目录，不接管、不删除、不创建容器
        Long instanceId = sessionMapper.selectById(session2.getId()).getSandboxInstanceId();
        assertEquals(session1.getSandboxInstanceId(), instanceId);
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(instanceId);
        assertEquals(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus(), instance.getStatus());
        assertEquals(Paths.get(instance.getWorkspacePath()).resolve(String.valueOf(session2.getId())), workspaceBO.getSessionWorkspacePath());
        assertTrue(Files.isDirectory(workspaceBO.getSessionWorkspacePath()));
        assertEquals("/workspace/" + session2.getId(), workspaceBO.getWorkingDirectory());
        verify(dockerClient, never()).listContainerIds(anyLong(), anyLong(), any());
        verify(dockerClient, never()).removeContainer(anyString());
        verify(dockerClient, never()).createContainer(any());
    }

    @Test
    public void testGetSessionWorkspace_createConfigUnusable() {
        AiSessionDO session = insertSession();
        AiSandboxConfigDO otherUserConfig = insertConfig(Collections.singletonList(OTHER_USER_ID), false);
        AiSandboxConfigDO disabledConfig = insertConfig(Collections.singletonList(USER_ID), false);
        sandboxConfigMapper.updateById(new AiSandboxConfigDO().setId(disabledConfig.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：按会话的实际用户校验配置
        assertSandboxUnavailable(() -> sandboxInstanceService.getSessionWorkspace(session, buildAgent(otherUserConfig), true));
        // 调用，并断言异常：配置已停用
        ServiceException ex = assertSandboxUnavailable(
                () -> sandboxInstanceService.getSessionWorkspace(session, buildAgent(disabledConfig), true));
        assertEquals("沙箱不可用：沙箱配置已停用", ex.getMessage());
        // 断言：不分配实例
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        assertNull(sessionMapper.selectById(session.getId()).getSandboxInstanceId());
    }

    // ========== 已删除会话的目录清理 ==========

    @Test
    public void testClean_sharedWorkspaceMissing() throws Exception {
        AiSandboxConfigDO config = insertConfig(Collections.singletonList(USER_ID), true);
        AiSessionDO session = insertSession();
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        Path skillsDirectory = AiSandboxWorkspaceUtils.getSkillsDirectory(runtime.getWorkspacePath(), true);
        // mock 数据：实例目录已不存在（上次清理删除实例目录后中断），技能目录仍在
        FileSystemUtils.deleteRecursively(runtime.getWorkspacePath());
        sessionMapper.deleteById(session.getId());

        // 调用
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        // 断言：以工作目录根判断存储可访问，清理继续完成：技能目录删除、实例清空目录、会话清空实例关联
        assertFalse(Files.exists(skillsDirectory));
        AiSandboxInstanceDO instance = sandboxInstanceMapper.selectById(runtime.getInstanceId());
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), instance.getStatus());
        assertNull(instance.getWorkspacePath());
        assertTrue(sessionMapper.selectListByDeletedAndSandboxInstanceIdNotNull().isEmpty());
    }

    // ========== 远程 Runner ==========

    @Test
    public void testEnsure_runnerRemote() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        AiSandboxConfigDO config = insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), AiSandboxConfigDO.BackendConfig.builder()
                .host("10.0.0.2").port(22).username("runner").authType("password").password("secret-pwd").hostKeyFingerprint("SHA256:abc").build());
        AiSessionDO session = insertSession();

        // 调用：与本机 Runner 相同，没有容器，实例直接「使用中」；工作目录是本机的持久会话目录；配置的复用开关不生效
        AiSandboxRuntimeBO runtime = sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config));
        assertEquals(AiSandboxInstanceStatusEnum.ACTIVE.getStatus(), sandboxInstanceMapper.selectById(runtime.getInstanceId()).getStatus());
        assertNull(runtime.getContainerId());
        assertFalse(runtime.isShared());
        assertEquals(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), runtime.getBackendType());
        assertEquals(runtime.getSessionWorkspacePath().toString(), runtime.getContainerWorkingDirectory());
        // 断言：连接配置只放在运行信息中供装配执行器，不进入 toString
        assertEquals("10.0.0.2", runtime.getRemoteConfig().getHost());
        assertFalse(runtime.toString().contains("secret-pwd"), runtime.toString());
        // 断言：文件面板与上传使用同一个本机会话目录
        AiSandboxWorkspaceBO workspaceBO = sandboxInstanceService.getSessionWorkspace(sessionMapper.selectById(session.getId()),
                buildAgent(config), false);
        assertEquals(runtime.getSessionWorkspacePath(), workspaceBO.getSessionWorkspacePath());
        assertEquals(runtime.getSessionWorkspacePath().toString(), workspaceBO.getWorkingDirectory());
        // 断言：全程不访问 Docker
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testEnsure_runnerRemoteWithoutBackendConfig() {
        ReflectionTestUtils.setField(sandboxConfigService, "runnerEnabled", true);
        AiSandboxConfigDO config = insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), null);
        AiSessionDO session = insertSession();

        // 调用：缺少连接配置时不可用，不分配实例，也不改走本机或 Docker
        assertSandboxUnavailable(() -> sandboxInstanceService.ensureSandboxInitialized(session, buildAgent(config)));
        assertTrue(sandboxInstanceMapper.selectList().isEmpty());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testClean_runnerInitializing() {
        AiSandboxInstanceDO local = insertInitializingInstance(insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType(), null));
        AiSandboxInstanceDO remote = insertInitializingInstance(insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType(), null));
        insertDeletedSession(local.getId());
        insertDeletedSession(remote.getId());

        // 调用：本机、远程 Runner 初始化未完成的实例不再被引用，直接置为「已回收」并删除目录
        assertEquals(2, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        for (AiSandboxInstanceDO instance : ImmutableList.of(local, remote)) {
            AiSandboxInstanceDO dbInstance = sandboxInstanceMapper.selectById(instance.getId());
            assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), dbInstance.getStatus());
            assertNull(dbInstance.getWorkspacePath());
            assertFalse(Files.exists(Paths.get(instance.getWorkspacePath())));
        }
        // 断言：Runner 没有容器，不访问 Docker
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testClean_initializingConfigMissing() {
        AiSandboxConfigDO config = insertRunnerConfig(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType(), null);
        AiSandboxInstanceDO instance = insertInitializingInstance(config);
        sandboxConfigMapper.deleteById(config.getId());
        insertDeletedSession(instance.getId());

        // 调用：配置已删除，无法确认是 Runner，仍按标签核对残留容器后置为「已回收」
        assertEquals(1, sandboxInstanceService.cleanDeletedSessionSandboxWorkspaceList());
        verify(dockerClient).listContainerIds(TENANT_ID, instance.getId(), Paths.get(instance.getWorkspacePath()));
        assertEquals(AiSandboxInstanceStatusEnum.RECYCLED.getStatus(), sandboxInstanceMapper.selectById(instance.getId()).getStatus());
    }

    // ========== 辅助方法 ==========

    private AiSandboxConfigDO insertRunnerConfig(Integer backendType, AiSandboxConfigDO.BackendConfig backendConfig) {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setName("runner-" + System.nanoTime()).setReuseEnabled(true)
                .setBackendType(backendType).setBackendConfig(backendConfig)
                .setWorkspaceRoot(root.toString()).setUserIds(Collections.singletonList(USER_ID)).setStatus(CommonStatusEnum.ENABLE.getStatus());
        sandboxConfigMapper.insert(config);
        return config;
    }

    /**
     * 直接插入一个「初始化」的独立实例（目录已创建，容器编号为空）
     */
    private AiSandboxInstanceDO insertInitializingInstance(AiSandboxConfigDO config) {
        AiSandboxInstanceDO instance = AiSandboxInstanceDO.builder().sandboxConfigId(config.getId())
                .status(AiSandboxInstanceStatusEnum.INITIALIZING.getStatus()).lastActiveTime(LocalDateTime.now().withNano(0)).build();
        sandboxInstanceMapper.insert(instance);
        Path workspace = AiSandboxWorkspaceUtils.buildInstanceDirectory(root, TENANT_ID, instance.getId(), false);
        sandboxInstanceMapper.updateWorkspacePathById(instance.getId(), workspace.toString());
        try {
            Files.createDirectories(workspace);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return sandboxInstanceMapper.selectById(instance.getId());
    }

    /**
     * 插入关联实例的会话后删除：作为已删除会话的目录清理候选
     */
    private void insertDeletedSession(Long sandboxInstanceId) {
        AiSessionDO session = new AiSessionDO().setAgentId(1L).setUserId(USER_ID).setTitle("会话").setSandboxInstanceId(sandboxInstanceId);
        sessionMapper.insert(session);
        sessionMapper.deleteById(session.getId());
    }

    private AiSandboxConfigDO insertConfig(List<Long> userIds, boolean reuseEnabled) {
        AiSandboxConfigDO config = new AiSandboxConfigDO().setName("docker-" + System.nanoTime()).setReuseEnabled(reuseEnabled)
                .setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType())
                .setBackendConfig(AiSandboxConfigDO.BackendConfig.builder().image("alpine:3.20").build()).setWorkspaceRoot(root.toString())
                .setIdleTimeoutSeconds(AiSandboxConfigServiceImpl.DEFAULT_IDLE_TIMEOUT_SECONDS)
                .setUserIds(userIds).setStatus(CommonStatusEnum.ENABLE.getStatus());
        sandboxConfigMapper.insert(config);
        return config;
    }

    private AiSessionDO insertSession() {
        AiSessionDO session = new AiSessionDO().setAgentId(1L).setUserId(USER_ID).setTitle("会话");
        sessionMapper.insert(session);
        return session;
    }

    private void insertMessage(Long sessionId, Integer status) {
        sessionMessageMapper.insert(new AiSessionMessageDO().setSessionId(sessionId).setRole("assistant").setStatus(status));
    }

    /**
     * 构建 Agent，并作为库中的当前 Agent：共享实例同步技能时按编号重读
     */
    private AiAgentDO buildAgent(AiSandboxConfigDO config) {
        AiAgentDO agent = new AiAgentDO().setId(1L).setSkillEnabled(false).setSandboxConfigId(config.getId());
        when(agentService.getAgent(1L)).thenReturn(agent);
        return agent;
    }

    /**
     * 断言抛出「沙箱不可用」的业务异常
     */
    private static ServiceException assertSandboxUnavailable(Executable executable) {
        ServiceException ex = assertThrows(ServiceException.class, executable);
        assertEquals(SANDBOX_UNAVAILABLE.getCode(), ex.getCode());
        return ex;
    }

}
